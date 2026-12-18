package com.meeqat.app.data.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class ReleaseAsset(
    val name: String,
    val sizeBytes: Long,
    val browserDownloadUrl: String,
    val apiUrl: String,
)

data class GitHubReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val apkAsset: ReleaseAsset?,
    val sha256Asset: ReleaseAsset?,
)

sealed class UpdateCheckOutcome {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckOutcome()
    data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateCheckOutcome()
    data class Error(val message: String, val httpCode: Int? = null, val isPermanent: Boolean = false) : UpdateCheckOutcome()
}

class GitHubHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

/**
 * Isolated HTTPS-only GitHub Releases client.
 * This package is the ONLY network-capable component in Meeqat.
 * Every request and every manual redirect is verified against [ALLOWED_HOSTS].
 */
object GitHubReleaseClient {

    val ALLOWED_HOSTS: Set<String> = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private val REPO_REGEX = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")

    fun isValidRepoSlug(repo: String): Boolean = REPO_REGEX.matches(repo.trim())

    /**
     * Enforces HTTPS-only, standard port 443, no userInfo, and strict GitHub host allowlist.
     */
    fun validateAllowedHttpsUrl(rawUrl: String): URL {
        val url = URL(rawUrl)
        if (!url.protocol.equals("https", ignoreCase = true)) {
            throw SecurityException("Blocked non-HTTPS URL scheme: ${url.protocol}")
        }
        if (!url.userInfo.isNullOrEmpty()) {
            throw SecurityException("Blocked URL containing userInfo credentials")
        }
        if (url.port != -1 && url.port != 443) {
            throw SecurityException("Blocked non-443 HTTPS port: ${url.port}")
        }
        val host = url.host.lowercase()
        if (host !in ALLOWED_HOSTS) {
            throw SecurityException("Blocked non-allowlisted host: $host")
        }
        return url
    }

    fun parseReleaseJson(jsonText: String): GitHubReleaseInfo {
        val obj = JSONObject(jsonText)
        val tag = obj.optString("tag_name", "").trim()
        val name = obj.optString("name", tag).ifBlank { tag }
        val body = obj.optString("body", "")
        val publishedAt = obj.optString("published_at", "")

        val assetsArr = obj.optJSONArray("assets")
        val assets = mutableListOf<ReleaseAsset>()
        if (assetsArr != null) {
            for (i in 0 until assetsArr.length()) {
                val a = assetsArr.getJSONObject(i)
                assets.add(
                    ReleaseAsset(
                        name = a.optString("name", ""),
                        sizeBytes = a.optLong("size", -1L),
                        browserDownloadUrl = a.optString("browser_download_url", ""),
                        apiUrl = a.optString("url", ""),
                    ),
                )
            }
        }

        val apkAsset = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        val shaAsset = if (apkAsset != null) {
            assets.firstOrNull {
                it.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                    it.name.endsWith(".sha256", ignoreCase = true)
            }
        } else {
            null
        }

        return GitHubReleaseInfo(
            tagName = tag,
            name = name,
            body = body,
            publishedAt = publishedAt,
            apkAsset = apkAsset,
            sha256Asset = shaAsset,
        )
    }

    fun resolveAssetDownloadTarget(asset: ReleaseAsset, token: String?): Pair<String, String> =
        if (!token.isNullOrBlank() && asset.apiUrl.isNotBlank()) {
            asset.apiUrl to "application/octet-stream"
        } else {
            asset.browserDownloadUrl to "application/octet-stream"
        }

    fun isPermanentHttpError(code: Int?): Boolean = code in setOf(400, 401, 403, 404, 422)

    suspend fun checkLatestRelease(
        repo: String,
        currentVersion: String,
        token: String?,
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        val cleanedRepo = repo.trim()
        if (!isValidRepoSlug(cleanedRepo)) {
            return@withContext UpdateCheckOutcome.Error(
                message = "Invalid GitHub repository format. Use owner/repo.",
                isPermanent = true,
            )
        }
        runCatching {
            val apiUrl = "https://api.github.com/repos/$cleanedRepo/releases/latest"
            val json = fetchString(apiUrl, accept = "application/vnd.github+json", token = token)
            val info = parseReleaseJson(json)
            if (info.tagName.isBlank()) {
                UpdateCheckOutcome.Error("Latest release did not contain a tag name.", isPermanent = true)
            } else if (SemVer.isNewer(info.tagName, currentVersion)) {
                UpdateCheckOutcome.UpdateAvailable(info)
            } else {
                UpdateCheckOutcome.UpToDate(currentVersion = currentVersion, latestTag = info.tagName)
            }
        }.getOrElse { err ->
            val code = (err as? GitHubHttpException)?.statusCode
            UpdateCheckOutcome.Error(
                message = err.message ?: "Unable to check GitHub Releases",
                httpCode = code,
                isPermanent = isPermanentHttpError(code),
            )
        }
    }

    data class DownloadedApkResult(
        val apkFile: File,
        val sha256Verified: Boolean,
    )

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: GitHubReleaseInfo,
        token: String?,
        expectedPackageName: String = context.packageName,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<DownloadedApkResult> = withContext(Dispatchers.IO) {
        runCatching {
            val apkAsset = release.apkAsset ?: error("Release ${release.tagName} has no .apk asset.")
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updateDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updateDir, "meeqat-update-${release.tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")

            try {
                val (downloadUrl, accept) = resolveAssetDownloadTarget(apkAsset, token)
                downloadToFile(
                    initialUrl = downloadUrl,
                    accept = accept,
                    token = token,
                    outFile = outFile,
                    knownTotalBytes = apkAsset.sizeBytes,
                    onProgress = onProgress,
                )

                var shaVerified = false
                release.sha256Asset?.let { shaAsset ->
                    val (shaUrl, shaAccept) = resolveAssetDownloadTarget(shaAsset, token)
                    val shaText = fetchString(shaUrl, accept = shaAccept, token = token)
                    val expectedHash = parseSha256Text(shaText)
                        ?: error("Could not parse SHA-256 checksum file.")
                    val actualHash = computeSha256(outFile)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        error("SHA-256 checksum mismatch! Download aborted for safety.")
                    }
                    shaVerified = true
                }

                val archiveError = validateApkArchive(context, outFile, expectedPackageName)
                if (archiveError != null) {
                    error(archiveError)
                }

                DownloadedApkResult(apkFile = outFile, sha256Verified = shaVerified)
            } catch (t: Throwable) {
                outFile.delete()
                throw t
            }
        }
    }

    fun parseSha256Text(raw: String): String? {
        val hexRegex = Regex("""\b([0-9a-fA-F]{64})\b""")
        return hexRegex.find(raw)?.groupValues?.get(1)?.lowercase()
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun validateApkArchive(context: Context, apkFile: File, expectedPackageName: String): String? {
        if (!apkFile.exists() || apkFile.length() < 10_000L) {
            return "Downloaded APK file is incomplete."
        }
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
        } ?: return "Downloaded file is not a valid Android APK archive."

        val baseExpected = expectedPackageName.removeSuffix(".debug")
        val actualPkg = info.packageName.orEmpty()
        if (actualPkg != expectedPackageName && actualPkg != baseExpected) {
            return "APK package ID ($actualPkg) does not match Meeqat ($baseExpected)."
        }
        return null
    }

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun fetchString(initialUrl: String, accept: String, token: String?): String {
        val conn = openAllowlistedConnection(initialUrl, accept, token)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw GitHubHttpException(code, "GitHub returned HTTP $code")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun downloadToFile(
        initialUrl: String,
        accept: String,
        token: String?,
        outFile: File,
        knownTotalBytes: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        val conn = openAllowlistedConnection(initialUrl, accept, token)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw GitHubHttpException(code, "Asset download failed with HTTP $code")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: knownTotalBytes
            conn.inputStream.use { input: InputStream ->
                outFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openAllowlistedConnection(
        initialUrl: String,
        accept: String,
        token: String?,
    ): HttpsURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val validated = validateAllowedHttpsUrl(currentUrl)
            val conn = (validated.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "Meeqat-Android-Updater")
                setRequestProperty("Accept", accept)
                if (!token.isNullOrBlank() && validated.host.equals("api.github.com", ignoreCase = true)) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            val status = conn.responseCode
            if (status in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308,
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(validated, location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while contacting GitHub Releases")
    }
}
