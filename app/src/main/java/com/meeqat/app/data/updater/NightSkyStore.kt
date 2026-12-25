package com.meeqat.app.data.updater

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Only the gallery downloads files. Rendering the wallpaper always works offline. */
internal class NightSkyStore(context: Context) {
    // Keep existing downloads when a new collection ships.
    private val directory = File(context.filesDir, "night-skies-v1")
    private val sheets = LruCache<SkyAlbum, Bitmap>(2)
    private val previewLock = Mutex()

    private fun local(asset: SkyAsset) = File(directory, asset.name)

    fun load(sky: NightSky, thumbnail: Boolean = false): Bitmap? {
        val file = local(sky.asset)
        if (!sky.asset.matches(file)) return null
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = if (thumbnail) 4 else 1 })
    }

    suspend fun installed(): List<NightSky> = withContext(Dispatchers.IO) {
        NightSky.entries.filter { it.asset.matches(local(it.asset)) }
    }

    // Cards share one decode per album. Keep just two sheets for scrolling across a boundary.
    suspend fun preview(sky: NightSky): Bitmap = withContext(Dispatchers.IO) {
        val album = sky.album
        val sheet = previewLock.withLock {
            sheets.get(album) ?: run {
                val file = acquire(album.preview)
                requireNotNull(BitmapFactory.decodeFile(file.path)).also { sheets.put(album, it) }
            }
        }
        val width = sheet.width / 5
        val height = sheet.height / 2
        val cell = album.skies.indexOf(sky)
        Bitmap.createBitmap(sheet, cell % 5 * width, cell / 5 * height, width, height)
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

internal data class SkyAsset(val name: String, val bytes: Long, val sha256: String, val version: Int = 1) {
    val url get() = "https://github.com/texzone/meeqat-android/releases/download/night-skies-v$version/$name"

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
