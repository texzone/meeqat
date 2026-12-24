package com.meeqat.app.platform.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import com.meeqat.app.domain.model.MeeqatSound
import java.io.DataInputStream
import java.io.File

/** Fast duration lookup for built-in recordings, imported audio files, and system tones. */
internal object AudioDuration {
    fun readMs(
        context: Context,
        sound: MeeqatSound,
        customPath: String?,
        alarm: Boolean = true,
    ): Long? {
        if (sound.rawResId != null) {
            val cached = runCatching {
                DataInputStream(context.assets.open("waveforms/meeqat_${sound.storageKey}.wave")).use { input ->
                    input.readInt().toLong().takeIf { it > 0L }
                }
            }.getOrNull()
            if (cached != null) return cached
            return readRetrieverDuration { retriever ->
                context.resources.openRawResourceFd(sound.rawResId).use { afd ->
                    retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            }
        }
        return when (sound) {
            MeeqatSound.CUSTOM_IMPORTED -> {
                val file = customPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isFile } ?: return null
                readRetrieverDuration { it.setDataSource(file.absolutePath) }
            }
            MeeqatSound.SYSTEM_DEFAULT -> {
                val uri = RingtoneManager.getDefaultUri(
                    if (alarm) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION,
                ) ?: return null
                readRetrieverDuration { it.setDataSource(context, uri) }
            }
            else -> null
        }
    }

    private inline fun readRetrieverDuration(configure: (MediaMetadataRetriever) -> Unit): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            configure(retriever)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
