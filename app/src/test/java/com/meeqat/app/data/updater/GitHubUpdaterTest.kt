package com.meeqat.app.data.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubUpdaterTest {

    @Test
    fun semVerParsesAndComparesCorrectly() {
        assertTrue(SemVer.isNewer("v1.0.1", "1.0.0"))
        assertTrue(SemVer.isNewer("v2.0.0", "1.9.9"))
        assertTrue(SemVer.isNewer("1.2.0", "1.2.0-rc.1"))
        assertFalse(SemVer.isNewer("v1.0.0", "1.0.0"))
        assertFalse(SemVer.isNewer("v0.9.9", "1.0.0"))
        assertFalse(SemVer.isNewer("not-a-version", "1.0.0"))
    }

    @Test
    fun hostAllowlistAcceptsOnlyOfficialGitHubHttpsHosts() {
        val allowed = listOf(
            "https://api.github.com/repos/ali/meeqat/releases/latest",
            "https://github.com/ali/meeqat/releases/download/v1.1.0/meeqat.apk",
            "https://objects.githubusercontent.com/github-production-release-asset-2e65be/123",
            "https://release-assets.githubusercontent.com/assets/meeqat.apk",
        )
        allowed.forEach { url ->
            assertNotNull(GitHubReleaseClient.validateAllowedHttpsUrl(url))
        }

        val blocked = listOf(
            "http://api.github.com/repos/ali/meeqat/releases/latest", // Cleartext HTTP
            "https://evil.example.com/meeqat.apk",
            "https://api.github.com.evil.com/repos/a/b",
            "https://raw.githubusercontent.com/a/b/main/x.apk",
            "ftp://github.com/file.apk",
        )
        blocked.forEach { badUrl ->
            try {
                GitHubReleaseClient.validateAllowedHttpsUrl(badUrl)
                fail("Expected SecurityException for $badUrl")
            } catch (_: SecurityException) {
                // expected
            }
        }
    }

    @Test
    fun parsesReleaseJsonAndResolvesPublicVsPrivateAssetUrls() {
        val sampleJson = """
            {
              "tag_name": "v1.2.0",
              "name": "Meeqat v1.2.0",
              "body": "- Improved Qibla astrolabe\n- Faster offline search",
              "published_at": "2026-12-17T10:00:00Z",
              "assets": [
                {
                  "name": "meeqat-1.2.0.apk",
                  "size": 8388608,
                  "browser_download_url": "https://github.com/ali/meeqat/releases/download/v1.2.0/meeqat-1.2.0.apk",
                  "url": "https://api.github.com/repos/ali/meeqat/releases/assets/998877"
                },
                {
                  "name": "meeqat-1.2.0.apk.sha256",
                  "size": 90,
                  "browser_download_url": "https://github.com/ali/meeqat/releases/download/v1.2.0/meeqat-1.2.0.apk.sha256",
                  "url": "https://api.github.com/repos/ali/meeqat/releases/assets/998878"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseClient.parseReleaseJson(sampleJson)
        assertEquals("v1.2.0", info.tagName)
        assertNotNull(info.apkAsset)
        assertNotNull(info.sha256Asset)

        val (pubUrl, _) = GitHubReleaseClient.resolveAssetDownloadTarget(info.apkAsset!!, token = null)
        assertEquals(info.apkAsset!!.browserDownloadUrl, pubUrl)

        val (privUrl, privAccept) = GitHubReleaseClient.resolveAssetDownloadTarget(info.apkAsset!!, token = "github_pat_secret")
        assertEquals(info.apkAsset!!.apiUrl, privUrl)
        assertEquals("application/octet-stream", privAccept)
    }

    @Test
    fun sha256ParserAndDigestVerifyRealFile() {
        val tmp = File.createTempFile("meeqat-sha-test", ".bin")
        try {
            tmp.writeText("meeqat-release-payload", Charsets.UTF_8)
            val computed = GitHubReleaseClient.computeSha256(tmp)
            assertEquals(64, computed.length)
            val sumLine = "$computed  meeqat-1.2.0.apk\n"
            assertEquals(computed, GitHubReleaseClient.parseSha256Text(sumLine))
        } finally {
            tmp.delete()
        }
    }
}
