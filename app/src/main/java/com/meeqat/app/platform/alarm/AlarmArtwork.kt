package com.meeqat.app.platform.alarm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.UserManager
import android.util.AtomicFile
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.data.updater.NightSkyStore
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.platform.wallpaper.Background
import com.meeqat.app.platform.wallpaper.loadWallpaperImage
import com.meeqat.app.platform.wallpaper.writePhoto
import com.meeqat.app.ui.screens.TodayScene
import com.meeqat.app.ui.screens.decodeScene
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Context.alarmPhoto get() = AtomicFile(File(filesDir, "alarm-background.jpg"))

internal suspend fun Context.importAlarmPhoto(uri: Uri) = withContext(Dispatchers.IO) {
    alarmPhoto.writePhoto(requireNotNull(loadWallpaperImage(Background.PHOTO, null, uri)))
}

// Never require a network connection or unlock the user's private photo storage to ring.
internal suspend fun Context.alarmArtwork(payload: ActiveAlarmPayload, preview: Boolean): Bitmap? =
    withContext(Dispatchers.IO) {
        if (payload.background == AlarmBackground.CLASSIC) return@withContext null
        val custom = if (getSystemService(UserManager::class.java)?.isUserUnlocked == true) {
            runCatching {
                when (payload.background) {
                    AlarmBackground.PHOTO -> alarmPhoto.openRead().use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = if (preview) 4 else 1 })
                    }
                    AlarmBackground.SKY -> NightSky.entries.find { it.asset.name == payload.sky }
                        ?.let { NightSkyStore(this@alarmArtwork).load(it, preview) }
                    else -> null
                }
            }.getOrNull()
        } else null
        val scene = TodayScene(payload.theme, PrayerType.fromStorageKey(payload.prayerKey))
        custom ?: resources.decodeScene(scene.artwork, thumbnail = preview)
    }
