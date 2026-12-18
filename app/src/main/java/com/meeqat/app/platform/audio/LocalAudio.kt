package com.meeqat.app.platform.audio

import android.content.ContentResolver
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import androidx.media3.common.MediaItem
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import java.io.File

/** The editor and scheduled player use exactly the same local source and media-time boundaries. */
internal fun Context.soundUri(sound: MeeqatSound, path: String?, alarm: Boolean = false): Uri =
    when (sound) {
        MeeqatSound.SYSTEM_DEFAULT -> RingtoneManager.getDefaultUri(
            if (alarm) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION,
        )
        MeeqatSound.CUSTOM_IMPORTED -> Uri.fromFile(File(requireNotNull(path)).also { require(it.isFile) })
        else -> Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(packageName)
            .appendPath(requireNotNull(sound.rawResId).toString()).build()
    }

internal fun localAudioItem(uri: Uri, range: ClipRange?): MediaItem {
    val item = MediaItem.Builder().setUri(uri)
    if (range != null) {
        item.setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(range.startMs)
                .setEndPositionMs(range.endMs)
                .build(),
        )
    }
    return item.build()
}
