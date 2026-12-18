package com.meeqat.app.platform.notification

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.localized
import com.meeqat.app.platform.audio.localAudioItem
import com.meeqat.app.platform.audio.soundUri
import com.meeqat.app.platform.alarm.AlarmActionReceiver
import com.meeqat.app.platform.alarm.AlarmRingingService
import com.meeqat.app.platform.alarm.RepeatScheduler
import com.meeqat.app.platform.alarm.RepeatSpec
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground Service for reliable Athan / chime playback with AudioFocus, bounded WakeLock,
 * Android 12-15 FGS contract compliance, and BroadcastReceiver Stop action.
 */
class AthanPlaybackService : Service() {

    private var clipPlayer: ExoPlayer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastTitle: String = ""
    private var lastBody: String = ""
    private var repeat: RepeatSpec? = null

    private val autoStopRunnable = Runnable { finishNaturallyAndPostSummary() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationChannelRegistry.ensureAll(this)

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: localized().getString(R.string.app_name)
        val body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        repeat = intent?.let(RepeatSpec::from)
        activeRepeatKey = repeat?.key
        repeat?.let { NotificationManagerCompat.from(this).cancel(it.key, RepeatScheduler.NOTIFICATION_ID) }
        lastTitle = title
        lastBody = body

        // Android 12-15 FGS contract: ALWAYS promote to foreground immediately before any early exit
        val playingNotif = buildNotification(title, body, includeStopAction = true)
        promoteForeground(playingNotif)

        if (intent == null || intent.action == ACTION_STOP) {
            stopPlaybackAndRemove()
            return START_NOT_STICKY
        }

        // Never play over an active full-screen prayer alarm
        if (AlarmRingingService.isRinging.value) {
            stopPlaybackAndRemove()
            return START_NOT_STICKY
        }

        val sound = MeeqatSound.fromStorageKey(intent.getStringExtra(EXTRA_SOUND_KEY))
        val customPath = intent.getStringExtra(EXTRA_CUSTOM_PATH)
        val duration = AudioPlaybackDuration.fromStorageKey(intent.getStringExtra(EXTRA_DURATION_KEY))

        startAudio(sound, customPath, duration.forSound(sound))
        return START_NOT_STICKY
    }

    private fun promoteForeground(notif: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun buildNotification(title: String, body: String, includeStopAction: Boolean): android.app.Notification {
        val openPi = PendingIntent.getActivity(
            this,
            5101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, NotificationChannelRegistry.CHANNEL_ATHAN_ALERT)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(openPi)
            .setAutoCancel(true)

        repeat?.let { RepeatScheduler.addAction(this, builder, it) }
        if (includeStopAction) {
            val stopPi = PendingIntent.getBroadcast(
                this,
                5102,
                Intent(this, AlarmActionReceiver::class.java).apply {
                    action = AlarmActionReceiver.ACTION_STOP_ATHAN
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, localized().getString(R.string.stop_audio), stopPi)
        }
        if (!includeStopAction) builder.setSilent(true)
        return builder.build()
    }

    private fun startAudio(sound: MeeqatSound, customPath: String?, duration: AudioPlaybackDuration) {
        releasePlayer()
        // Custom clips stop on the media timeline. Keep the watchdog clear of decoder startup.
        val normalDuration = if (duration is AudioPlaybackDuration.Custom) duration.range.lengthMs + 15_000L
            else duration.maxMillis ?: 5 * 60_000L
        val maxMs = repeat?.let {
            minOf(normalDuration, it.minutes * 60_000L - 1000L, (it.endMillis - System.currentTimeMillis()).coerceAtLeast(1L))
        } ?: normalDuration
        acquireWakeLock(maxMs + 15_000L)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        requestAudioFocus(attrs)

        if (duration is AudioPlaybackDuration.Custom) {
            try {
                val item = localAudioItem(soundUri(sound, customPath), duration.range)
                val player = ExoPlayer.Builder(this).build()
                clipPlayer = player
                player.setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(attrs.usage).setContentType(attrs.contentType).build(), false)
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (clipPlayer === player && state == Player.STATE_ENDED) finishNaturallyAndPostSummary()
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        if (clipPlayer === player) finishNaturallyAndPostSummary()
                    }
                })
                _isPlaying.value = true
                mainHandler.postDelayed(autoStopRunnable, maxMs)
                player.setMediaItem(item)
                player.prepare()
                player.play()
            } catch (_: Exception) {
                // Never substitute an entire recitation if the selected clip is unavailable.
                finishNaturallyAndPostSummary()
            }
            return
        }

        val player = createPlayer(attrs, sound, customPath)
            ?: createFallbackPlayer(attrs)

        if (player == null) {
            finishNaturallyAndPostSummary()
            return
        }
        mediaPlayer = player
        _isPlaying.value = true
        mainHandler.postDelayed(autoStopRunnable, maxMs)
    }

    private fun createPlayer(attrs: AudioAttributes, sound: MeeqatSound, customPath: String?): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            when {
                sound == MeeqatSound.CUSTOM_IMPORTED && !customPath.isNullOrBlank() && File(customPath).exists() -> {
                    setDataSource(customPath)
                }
                sound == MeeqatSound.SYSTEM_DEFAULT -> {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        ?: error("No system notification sound URI")
                    setDataSource(this@AthanPlaybackService, uri)
                }
                sound.rawResId != null -> {
                    val afd = resources.openRawResourceFd(sound.rawResId)
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                }
                else -> error("Unresolvable sound")
            }
            setOnCompletionListener { finishNaturallyAndPostSummary() }
            setOnErrorListener { _, _, _ ->
                finishNaturallyAndPostSummary()
                true
            }
            prepare()
            start()
        }
    }.getOrNull()

    private fun createFallbackPlayer(attrs: AudioAttributes): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            val afd = resources.openRawResourceFd(R.raw.meeqat_athan_classic)
            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            setOnCompletionListener { finishNaturallyAndPostSummary() }
            setOnErrorListener { _, _, _ ->
                finishNaturallyAndPostSummary()
                true
            }
            prepare()
            start()
        }
    }.getOrNull()

    private fun acquireWakeLock(timeoutMs: Long) {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meeqat:athan_playback").apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    private fun requestAudioFocus(attrs: AudioAttributes) {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .build()
        audioFocusRequest = req
        runCatching { am.requestAudioFocus(req) }
    }

    private fun abandonAudioFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioFocusRequest?.let { runCatching { am.abandonAudioFocusRequest(it) } }
        audioFocusRequest = null
    }

    private fun releasePlayer() {
        mainHandler.removeCallbacks(autoStopRunnable)
        val oldClip = clipPlayer
        clipPlayer = null
        oldClip?.release()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _isPlaying.value = false
        abandonAudioFocus()
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
    }

    /**
     * When playback finishes naturally, replace the FGS notification with a clean dismissible
     * notification that has no lingering "Stop Audio" button.
     */
    private fun finishNaturallyAndPostSummary() {
        releasePlayer()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (lastTitle.isNotBlank() && canPostNotifications()) {
            val clean = buildNotification(lastTitle, lastBody, includeStopAction = false)
            val manager = NotificationManagerCompat.from(this)
            val spec = repeat
            try {
                if (spec != null) manager.notify(spec.key, RepeatScheduler.NOTIFICATION_ID, clean)
                else manager.notify(SUMMARY_NOTIF_ID, clean)
            } catch (_: SecurityException) {
                // The user can revoke permission while audio is playing.
            }
        }
        stopSelf()
    }

    private fun stopPlaybackAndRemove() {
        releasePlayer()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun canPostNotifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    override fun onDestroy() {
        activeRepeatKey = null
        mainHandler.removeCallbacks(autoStopRunnable)
        releasePlayer()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.meeqat.app.action.PLAY_ATHAN"
        const val ACTION_STOP = "com.meeqat.app.action.STOP_ATHAN"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_CUSTOM_PATH = "extra_custom_path"
        const val EXTRA_DURATION_KEY = "extra_duration_key"
        private const val NOTIF_ID = 5201
        private const val SUMMARY_NOTIF_ID = 5202

        var activeRepeatKey: String? = null
            private set
        private val _isPlaying = MutableStateFlow(false)
        val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

        /**
         * Returns true if the foreground service started cleanly; false if OS blocked background FGS start.
         */
        fun start(
            context: Context,
            title: String,
            body: String,
            sound: MeeqatSound,
            customAudioPath: String?,
            duration: AudioPlaybackDuration,
            repeat: RepeatSpec? = null,
        ): Boolean {
            val intent = Intent(context, AthanPlaybackService::class.java).apply {
                action = ACTION_PLAY
                repeat?.putInto(this)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_SOUND_KEY, sound.storageKey)
                putExtra(EXTRA_CUSTOM_PATH, customAudioPath)
                putExtra(EXTRA_DURATION_KEY, duration.storageKey)
            }
            return runCatching {
                context.startForegroundService(intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            if (!_isPlaying.value) return
            runCatching { context.stopService(Intent(context, AthanPlaybackService::class.java)) }
            _isPlaying.value = false
        }
    }
}
