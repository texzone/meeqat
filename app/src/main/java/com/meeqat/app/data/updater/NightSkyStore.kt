package com.meeqat.app.data.updater

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Only the gallery downloads files. Rendering the wallpaper always works offline. */
internal class NightSkyStore(context: Context) {
    private val directory = File(context.filesDir, "night-skies-v1")

    private fun local(asset: SkyAsset) = File(directory, asset.name)

    fun load(sky: NightSky): Bitmap? {
        val file = local(sky.asset)
        if (!sky.asset.matches(file)) return null
        return BitmapFactory.decodeFile(file.path)
    }

    suspend fun installed(): List<NightSky> = withContext(Dispatchers.IO) {
        NightSky.entries.filter { it.asset.matches(local(it.asset)) }
    }

    suspend fun previews(): Bitmap = withContext(Dispatchers.IO) {
        val sheet = acquire(skyPreviews)
        requireNotNull(BitmapFactory.decodeFile(sheet.path))
    }

    suspend fun download(sky: NightSky, progress: (Float) -> Unit) = acquire(sky.asset, progress)

    suspend fun remove(sky: NightSky) = withContext(Dispatchers.IO) {
        fileLock.withLock {
            val file = local(sky.asset)
            check(!file.exists() || file.delete())
        }
    }

    private suspend fun acquire(asset: SkyAsset, progress: (Float) -> Unit = {}): File =
        withContext(Dispatchers.IO) {
            fileLock.withLock {
                asset.installIn(directory) { temp ->
                    GitHubReleaseClient.downloadToFile(
                        initialUrl = asset.url, accept = "application/octet-stream", token = null,
                        outFile = temp, knownTotalBytes = asset.bytes,
                    ) { bytes, _ ->
                        ensureActive()
                        check(bytes <= asset.bytes)
                        progress(bytes.toFloat() / asset.bytes)
                    }
                    ensureActive()
                }
            }
        }

    private companion object {
        val fileLock = Mutex()
    }
}

internal data class SkyAsset(val name: String, val bytes: Long, val sha256: String) {
    val url get() = "https://github.com/texzone/meeqat/releases/download/night-skies-v1/$name"

    // Only a complete, verified download can replace the local image.
    fun installIn(directory: File, transfer: (File) -> Unit): File {
        val destination = File(directory, name)
        if (matches(destination)) return destination
        check(directory.isDirectory || directory.mkdirs())
        val temp = File.createTempFile("sky-", ".part", directory)
        try {
            transfer(temp)
            check(matches(temp))
            check(temp.renameTo(destination))
            return destination
        } finally {
            temp.delete()
        }
    }

    fun matches(file: File): Boolean =
        file.isFile && file.length() == bytes && GitHubReleaseClient.computeSha256(file) == sha256
}
