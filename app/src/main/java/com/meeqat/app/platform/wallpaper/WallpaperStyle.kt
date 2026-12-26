package com.meeqat.app.platform.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.exifinterface.media.ExifInterface
import com.meeqat.app.R
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.data.updater.NightSkyStore
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.ui.screens.TodayScene
import com.meeqat.app.ui.screens.decodeScene
import java.io.File
import java.io.Serializable
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal enum class Background(val label: Int) {
    NIGHT(R.string.wall_night), LAKE(R.string.theme_lakeside),
    ARCHES(R.string.theme_architecture), PHOTO(R.string.wall_photo),
    SKIES(R.string.wall_skies);

    fun artwork(period: PrayerType): Int? = when (this) {
        LAKE -> TodayScene(TodayTheme.LAKESIDE, period).artwork
        ARCHES -> TodayScene(TodayTheme.ARCHITECTURE, period).artwork
        NIGHT, PHOTO, SKIES -> null
    }
}

internal data class WallpaperStyle(
    val background: Background = Background.NIGHT,
    val x: Float = .03f,
    val y: Float = .34f,
    val crop: Int = 50,
    val size: Int = 19,
    val serif: Boolean = false,
    val gold: Boolean = false,
    val photoRevision: Int = 0,
    val inset: Float = .05f,
    val fitPhoto: Boolean = true,
    val skies: List<NightSky> = emptyList(),
    val firstSlot: Long = 0,
    val showText: Boolean = true,
) : Serializable {
    fun skyAt(slot: Long): NightSky? {
        if (background != Background.SKIES || skies.isEmpty()) return null
        return skies[Math.floorMod(slot - firstSlot, skies.size.toLong()).toInt()]
    }

    fun shuffledSkies(slot: Long, random: Random = Random.Default): WallpaperStyle {
        if (background != Background.SKIES || skies.size < 2) return this
        val current = skyAt(slot)
        val next = skies.shuffled(random).toMutableList()
        if (next.first() == current) {
            val swapIdx = random.nextInt(1, next.size)
            val tmp = next[0]
            next[0] = next[swapIdx]
            next[swapIdx] = tmp
        }
        if (next == skies && next.size >= 3) {
            val tmp = next[1]
            next[1] = next[2]
            next[2] = tmp
        }
        return copy(skies = next, firstSlot = slot)
    }
}

private val Context.wallpaperStore by preferencesDataStore("wallpaper")
private val sceneKey = stringPreferencesKey("scene")
private val skiesKey = stringPreferencesKey("night_skies")
private val firstSlotKey = longPreferencesKey("night_sky_start")
private val xKey = floatPreferencesKey("horizontal_bias")
private val yKey = floatPreferencesKey("vertical_center")
private val insetKey = floatPreferencesKey("horizontal_inset")
private val fitKey = booleanPreferencesKey("fit_photo")
private val cropKey = intPreferencesKey("crop")
private val sizeKey = intPreferencesKey("size")
private val serifKey = booleanPreferencesKey("serif")
private val goldKey = booleanPreferencesKey("gold")
private val showTextKey = booleanPreferencesKey("show_text")
private val revisionKey = intPreferencesKey("revision")
private val Context.photoFile get() = AtomicFile(File(filesDir, "wallpaper.jpg"))

internal fun Context.wallpaperStyles() = wallpaperStore.data.map { prefs ->
    val defaults = WallpaperStyle()
    val skies = prefs[skiesKey].orEmpty().split(',').mapNotNull { name ->
        NightSky.entries.find { it.asset.name == name || it.asset.name.replace("-hd.webp", ".webp") == name }
    }.distinct()
    WallpaperStyle(
        Background.entries.find { it.name == prefs[sceneKey] }
            ?.takeUnless { it == Background.SKIES && skies.isEmpty() } ?: defaults.background,
        // Version 1.0.10 stored integer percentages inside a five percent margin.
        (prefs[xKey] ?: prefs[intPreferencesKey("x")]?.div(100f) ?: defaults.x).coerceIn(0f, 1f),
        (prefs[yKey] ?: prefs[intPreferencesKey("y")]?.div(100f) ?: defaults.y).coerceIn(0f, 1f),
        (prefs[cropKey] ?: defaults.crop).coerceIn(0, 100),
        (prefs[sizeKey] ?: defaults.size).coerceIn(14, 30),
        serif = prefs[serifKey] ?: false, gold = prefs[goldKey] ?: false,
        photoRevision = prefs[revisionKey] ?: 0,
        inset = prefs[insetKey] ?: defaults.inset,
        skies = skies,
        firstSlot = prefs[firstSlotKey] ?: 0,
        // Keep the framing of a previously saved wallpaper until the user changes it.
        fitPhoto = prefs[fitKey] ?: (prefs[sceneKey] != Background.PHOTO.name),
        showText = prefs[showTextKey] ?: true,
    )
}

internal fun AtomicFile.writePhoto(photo: Bitmap) {
    val stream = startWrite()
    try {
        check(photo.compress(Bitmap.CompressFormat.JPEG, 98, stream))
        finishWrite(stream)
    } catch (error: Exception) {
        failWrite(stream)
        throw error
    }
}

// Keep a bounded private copy. The system picker only grants temporary access.
internal suspend fun Context.saveWallpaper(style: WallpaperStyle, photo: Bitmap?) = withContext(Dispatchers.IO) {
    require(style.background != Background.SKIES || style.skies.isNotEmpty())
    val file = photoFile
    if (style.background == Background.PHOTO && photo != null) {
        file.writePhoto(photo)
    }
    wallpaperStore.edit {
        it[sceneKey] = style.background.name
        if (style.background == Background.SKIES) {
            it[skiesKey] = style.skies.joinToString(",") { sky -> sky.asset.name }
            it[firstSlotKey] = style.firstSlot
        } else {
            it.remove(skiesKey)
            it.remove(firstSlotKey)
        }
        it[xKey] = style.x
        it[yKey] = style.y
        it[insetKey] = style.inset
        it[cropKey] = style.crop
        it[fitKey] = style.fitPhoto
        it[sizeKey] = style.size
        it[serifKey] = style.serif
        it[goldKey] = style.gold
        it[showTextKey] = style.showText
        // A replacement photo can have the same style.
        if (style.background == Background.PHOTO && photo != null) it[revisionKey] = (it[revisionKey] ?: 0) + 1
    }
    if (style.background != Background.PHOTO) file.delete()
}

internal suspend fun Context.loadWallpaperImage(
    background: Background, artwork: Int?, uri: Uri? = null, sky: NightSky? = null,
): Bitmap? = withContext(Dispatchers.IO) {
    when {
        background == Background.SKIES -> sky?.let { NightSkyStore(this@loadWallpaperImage).load(it) }
        artwork != null -> resources.decodeScene(artwork)
        background != Background.PHOTO -> null
        uri == null -> photoFile.openRead().use { BitmapFactory.decodeStream(it) }
        else -> decodePhoto(uri)
    }
}

private const val MAX_EDGE = 3840
private const val MAX_PIXELS = 6_000_000L

private fun Context.decodePhoto(uri: Uri): Bitmap {
    require(uri.scheme == "content")
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
            val (w, h) = info.size.let { it.width to it.height }
            val scale = minOf(MAX_EDGE.toDouble() / maxOf(w, h), kotlin.math.sqrt(MAX_PIXELS.toDouble() / w / h))
            if (scale < 1) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    fun decode() = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    decode()
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > MAX_EDGE ||
        (options.outWidth.toLong() / options.inSampleSize) * (options.outHeight / options.inSampleSize) > MAX_PIXELS
    ) options.inSampleSize *= 2
    val bitmap = requireNotNull(decode())
    val exif = contentResolver.openInputStream(uri)?.use { ExifInterface(it) } ?: return bitmap
    val transform = Matrix().apply {
        if (exif.isFlipped) setScale(-1f, 1f)
        postRotate(exif.rotationDegrees.toFloat())
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
}
