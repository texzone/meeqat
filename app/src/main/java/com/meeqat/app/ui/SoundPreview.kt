package com.meeqat.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.AudioAttributes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.platform.audio.localAudioItem
import com.meeqat.app.platform.audio.soundUri

internal val LocalSoundPreview = staticCompositionLocalOf<SoundPreview?> { null }

internal enum class Audition { SOUND, SELECTION, START, END }

/** A single foreground preview session. Never opens the notification or alarm audio stream. */
internal class SoundPreview(private val context: Context) {
    private var player: ExoPlayer? = null
    var sound by mutableStateOf<MeeqatSound?>(null)
        private set
    var alarm by mutableStateOf(false)
        private set
    var purpose by mutableStateOf<Audition?>(null)
        private set
    var range by mutableStateOf<ClipRange?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    val positionMs get() = (range?.startMs ?: 0L) + (player?.currentPosition ?: 0L)

    private fun newPlayer() = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(AudioAttributes.DEFAULT, true)
        addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (player === this@apply && state == Player.STATE_ENDED) this@SoundPreview.stop()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player === this@apply) {
                    this@SoundPreview.stop()
                    failed = true
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (player === this@apply) playing = playWhenReady
            }
        })
    }

    fun play(
        source: MeeqatSound, path: String?, isAlarm: Boolean = false, clip: ClipRange? = null,
        kind: Audition = Audition.SOUND, loop: Boolean = kind == Audition.SOUND, offsetMs: Long = 0,
    ) {
        failed = false
        alarm = isAlarm
        try {
            val item = localAudioItem(context.soundUri(source, path, isAlarm), clip)
            val audio = player ?: newPlayer().also { player = it }
            sound = source
            purpose = kind
            range = clip
            audio.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            audio.setMediaItem(item, offsetMs)
            audio.prepare()
            audio.play()
        } catch (_: Exception) {
            stop()
            failed = true
        }
    }

    fun pause() { player?.pause() }
    fun resume() { player?.play() }
    fun setLoop(loop: Boolean) {
        player?.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun stop() {
        val old = player
        player = null
        old?.release()
        playing = false
        sound = null
        range = null
        purpose = null
        failed = false
    }
}
