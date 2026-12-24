package com.meeqat.app.platform.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.meeqat.app.R
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmPlaybackPlan
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.SnoozeKind
import com.meeqat.app.localized
import com.meeqat.app.platform.audio.AudioDuration
import com.meeqat.app.platform.audio.localAudioItem
import com.meeqat.app.platform.audio.soundUri
import com.meeqat.app.platform.notification.AthanPlaybackService
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AlarmRingingService : Service() {

    private var exoPlayer: ExoPlayer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var crescendoStep = 0

    private val safetyTimeoutRunnable = Runnable {
        Log.i(TAG, "Alarm ring timeout reached; stopping cleanly")
        finishRingingNaturally()
    }
    private val crescendoRunnable = object : Runnable {
        override fun run() {
            val exo = exoPlayer
            val mp = mediaPlayer
            if (exo == null && mp == null) return
            crescendoStep++
            val vol = (0.15f + crescendoStep * 0.085f).coerceAtMost(1.0f)
            runCatching { exo?.volume = vol }
            runCatching { mp?.setVolume(vol, vol) }
            if (vol < 1.0f) {
                mainHandler.postDelayed(this, 1_500L)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Guard against null restart intent — never ring a phantom alarm
        if (intent == null) {
            AlarmWakeLock.releaseHandoff()
            stopSelf()
            return START_NOT_STICKY
        }

        // Legacy pending alarms may not yet have an occurrence token after an update.
        val occurrence = RepeatSpec.from(intent) ?: RepeatSpec.alarm(
            intent.getLongExtra(EXTRA_RULE_ID, 0L), java.time.Instant.now(), 0,
            java.time.Instant.ofEpochMilli(Long.MAX_VALUE),
        )

        // Never interrupt an active ring if an overlapping follow-up fires for the same occurrence.
        if (_isRinging.value &&
            _activePayload.value?.occurrence?.key == occurrence.key &&
            RepeatScheduler.isFollowUp(intent)
        ) {
            AlarmWakeLock.releaseHandoff()
            return START_NOT_STICKY
        }

        AthanPlaybackService.stop(this)
        NotificationChannelRegistry.ensureAll(this)

        val payload = ActiveAlarmPayload(intent, occurrence)
        _activePayload.value = payload
        _isRinging.value = true

        acquireWakeLock(MIN_WAKELOCK_MS)
        AlarmWakeLock.releaseHandoff()

        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            7100,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun actionIntent(action: String): PendingIntent {
            val request = Intent(this, AlarmActionReceiver::class.java).apply {
                this.action = action
                data = Uri.parse("meeqat://ring/${occurrence.key}")
                occurrence.putInto(this)
            }
            return PendingIntent.getBroadcast(this, 0, request, PendingIntent.FLAG_IMMUTABLE)
        }

        val notif = NotificationCompat.Builder(this, NotificationChannelRegistry.CHANNEL_PRAYER_ALARM)
            .setSmallIcon(R.drawable.ic_notification_meeqat)
            .setContentTitle(payload.prayerName)
            .setContentText(payload.ruleDesc.ifBlank { localized().getString(R.string.alarm_title) })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .apply {
                if (payload.repeat != null) RepeatScheduler.addAction(this@AlarmRingingService, this, payload.repeat)
                else addAction(0, localized().getString(R.string.dismiss), actionIntent(AlarmActionReceiver.ACTION_DISMISS_ALARM))
                if (payload.deadline(SnoozeKind.STANDARD, System.currentTimeMillis()) != null) {
                    addAction(0, localized().getString(R.string.snooze) + " · " + localized().getString(R.string.minute_count, payload.snoozeMinutes), actionIntent(AlarmActionReceiver.ACTION_SNOOZE_ALARM))
                }
            }
            .build()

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

        runCatching { startActivity(fullScreenIntent) }

        startAlarmAudio(payload)
        if (payload.vibrate && _isRinging.value) startVibration()

        return START_NOT_STICKY
    }

    private fun startAlarmAudio(payload: ActiveAlarmPayload) {
        releaseAudio()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        requestAudioFocus(attrs)

        val sound = MeeqatSound.fromStorageKey(payload.soundKey)
        val playback = payload.playbackDuration.forSound(sound)
        startSourceAudio(payload, attrs, sound, payload.customPath, playback, allowFallback = true)
    }

    private fun startSourceAudio(
        payload: ActiveAlarmPayload,
        attrs: AudioAttributes,
        sound: MeeqatSound,
        customPath: String?,
        playback: AlarmPlaybackDuration,
        allowFallback: Boolean,
    ) {
        releasePlayersOnly()
        val uri = runCatching { soundUri(sound, customPath, alarm = true) }.getOrNull()
        if (uri == null) {
            if (allowFallback) {
                val fallback = MeeqatSound.FAJR_HORIZON
                startSourceAudio(payload, attrs, fallback, null, playback.forSound(fallback), allowFallback = false)
            } else {
                finishRingingNaturally()
            }
            return
        }

        val sourceDurationMs = AudioDuration.readMs(this, sound, customPath, alarm = true)
        val sourceDurationKnown = sourceDurationMs != null
        val plan = AlarmPlaybackPlan.resolve(playback, sourceDurationMs)
        val deferRepeatNow = !(playback == AlarmPlaybackDuration.Full && !sourceDurationKnown)
        applyPlaybackPlan(payload, plan, exactTimerCutoff = false, deferRepeat = deferRepeatNow)
        Log.i(
            TAG,
            "Alarm playback started: sound=${sound.storageKey}, policy=${playback.storageKey}, " +
                "sourceMs=$sourceDurationMs, repeats=${plan.repeatCount}, clip=${plan.clipRange}, expectedMs=${plan.expectedTotalMs}",
        )

        val startedExo = startExoPlayer(
            payload, attrs, sound, customPath, uri, playback, plan, sourceDurationKnown, allowFallback,
        )
        if (!startedExo) {
            val startedMp = startMediaPlayerFallback(
                payload, attrs, sound, customPath, playback, plan, sourceDurationKnown, allowFallback,
            )
            if (!startedMp) {
                if (allowFallback && sound != MeeqatSound.FAJR_HORIZON) {
                    val fallback = MeeqatSound.FAJR_HORIZON
                    startSourceAudio(payload, attrs, fallback, null, playback.forSound(fallback), allowFallback = false)
                } else {
                    finishRingingNaturally()
                }
            }
        }
    }

    private fun applyPlaybackPlan(
        payload: ActiveAlarmPayload,
        plan: AlarmPlaybackPlan,
        exactTimerCutoff: Boolean,
        timeoutOverrideMs: Long? = null,
        deferRepeat: Boolean = true,
    ) {
        _activePlaybackPlan.value = plan
        val effectiveRemainingMs = timeoutOverrideMs ?: plan.expectedTotalMs
        val wakeMs = (effectiveRemainingMs + 60_000L).coerceIn(MIN_WAKELOCK_MS, MAX_WAKELOCK_MS)
        acquireWakeLock(wakeMs)

        mainHandler.removeCallbacks(safetyTimeoutRunnable)
        val timeoutMs = if (plan.repeatCount == null || exactTimerCutoff) {
            effectiveRemainingMs
        } else {
            effectiveRemainingMs + WATCHDOG_BUFFER_MS
        }
        mainHandler.postDelayed(safetyTimeoutRunnable, timeoutMs.coerceAtLeast(100L))

        if (deferRepeat) {
            payload.repeat?.let { spec ->
                RepeatScheduler.ensureQuietGapAfter(
                    context = this,
                    source = payload.repeatIntent(),
                    spec = spec,
                    ringEndMillis = System.currentTimeMillis() + effectiveRemainingMs,
                )
            }
        }
    }

    private fun startExoPlayer(
        payload: ActiveAlarmPayload,
        attrs: AudioAttributes,
        sound: MeeqatSound,
        customPath: String?,
        uri: Uri,
        playback: AlarmPlaybackDuration,
        initialPlan: AlarmPlaybackPlan,
        sourceDurationKnown: Boolean,
        allowFallback: Boolean,
    ): Boolean = runCatching {
        val player = ExoPlayer.Builder(this).build()
        exoPlayer = player
        val media3Attrs = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(C.USAGE_ALARM)
            .setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION)
            .build()
        player.setAudioAttributes(media3Attrs, /* handleAudioFocus = */ false)
        player.volume = if (payload.crescendo) 0.15f else 1.0f

        val item = localAudioItem(uri, initialPlan.clipRange)
        var targetCycles: Int? = initialPlan.repeatCount
        var queuedCycles: Int
        var completedCycles = 0
        var durationResolved = sourceDurationKnown

        if (targetCycles != null) {
            player.repeatMode = Player.REPEAT_MODE_OFF
            val initialCount = minOf(2, targetCycles)
            player.setMediaItems(List(initialCount) { item })
            queuedCycles = initialCount
        } else {
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.setMediaItem(item)
            queuedCycles = 1
        }

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (exoPlayer !== player) return
                if (state == Player.STATE_READY && !durationResolved) {
                    durationResolved = true
                    val dur = player.duration
                    if (dur != C.TIME_UNSET && dur > 0L) {
                        val resolved = AlarmPlaybackPlan.resolve(playback, dur)
                        Log.i(
                            TAG,
                            "Resolved duration from player: sound=${sound.storageKey}, durMs=$dur, " +
                                "repeats=${resolved.repeatCount}, clip=${resolved.clipRange}, expectedMs=${resolved.expectedTotalMs}",
                        )
                        if (resolved.clipRange != null) {
                            player.repeatMode = Player.REPEAT_MODE_OFF
                            val remaining = (resolved.expectedTotalMs - player.currentPosition).coerceAtLeast(100L)
                            applyPlaybackPlan(payload, resolved, exactTimerCutoff = true, timeoutOverrideMs = remaining)
                        } else if (resolved.repeatCount != null) {
                            applyPlaybackPlan(payload, resolved, exactTimerCutoff = false)
                            targetCycles = resolved.repeatCount
                            queuedCycles = 1
                            player.repeatMode = Player.REPEAT_MODE_OFF
                            if (resolved.repeatCount >= 2) {
                                player.addMediaItem(item)
                                queuedCycles = 2
                            }
                        }
                    }
                } else if (state == Player.STATE_ENDED) {
                    Log.i(TAG, "Alarm audio completed naturally: sound=${sound.storageKey}, plays=${completedCycles + 1}")
                    finishRingingNaturally()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (exoPlayer !== player) return
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    completedCycles++
                    val target = targetCycles
                    Log.i(TAG, "Alarm audio cycle $completedCycles complete (target=$target)")
                    if (target != null && queuedCycles < target) {
                        player.addMediaItem(item)
                        queuedCycles++
                    }
                    if (player.currentMediaItemIndex > 1) {
                        player.removeMediaItem(0)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (exoPlayer !== player) return
                Log.w(TAG, "ExoPlayer failed for ${sound.storageKey}: ${error.message}")
                if (sound == MeeqatSound.SYSTEM_DEFAULT && allowFallback) {
                    val mpOk = startMediaPlayerFallback(
                        payload, attrs, sound, customPath, playback, initialPlan, sourceDurationKnown, allowFallback = true,
                    )
                    if (mpOk) return
                }
                if (allowFallback && sound != MeeqatSound.FAJR_HORIZON) {
                    val fallback = MeeqatSound.FAJR_HORIZON
                    startSourceAudio(payload, attrs, fallback, null, playback.forSound(fallback), allowFallback = false)
                } else {
                    val fallbackSound = MeeqatSound.FAJR_HORIZON
                    val fallbackPlayback = playback.forSound(fallbackSound)
                    val fallbackDur = AudioDuration.readMs(this@AlarmRingingService, fallbackSound, null, alarm = true)
                    val fallbackPlan = AlarmPlaybackPlan.resolve(fallbackPlayback, fallbackDur)
                    val mpOk = startMediaPlayerFallback(
                        payload, attrs, fallbackSound, null, fallbackPlayback, fallbackPlan,
                        sourceDurationKnown = fallbackDur != null, allowFallback = false,
                    )
                    if (!mpOk) finishRingingNaturally()
                }
            }
        })

        player.prepare()
        player.play()
        if (payload.crescendo) {
            crescendoStep = 0
            mainHandler.postDelayed(crescendoRunnable, 1_500L)
        }
        true
    }.getOrDefault(false)

    /**
     * Fallback playback via Android MediaPlayer when ExoPlayer cannot decode a system ringtone
     * or is unavailable, preserving exact cycle counting and non-silent fallback guarantees.
     */
    private fun startMediaPlayerFallback(
        payload: ActiveAlarmPayload,
        attrs: AudioAttributes,
        sound: MeeqatSound,
        customPath: String?,
        playback: AlarmPlaybackDuration,
        initialPlan: AlarmPlaybackPlan,
        sourceDurationKnown: Boolean,
        allowFallback: Boolean,
    ): Boolean {
        var created: MediaPlayer? = null
        return runCatching {
            releasePlayersOnly()
            val mp = MediaPlayer().also { created = it }.apply {
                setAudioAttributes(attrs)
                when {
                    sound == MeeqatSound.CUSTOM_IMPORTED && !customPath.isNullOrBlank() && File(customPath).exists() -> {
                        setDataSource(customPath)
                    }
                    sound == MeeqatSound.SYSTEM_DEFAULT -> {
                        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                            ?: error("No system alarm ringtone URI")
                        setDataSource(this@AlarmRingingService, uri)
                    }
                    sound.rawResId != null -> {
                        resources.openRawResourceFd(sound.rawResId).use { afd ->
                            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        }
                    }
                    else -> error("No audio source")
                }
                prepare()
            }
            mediaPlayer = mp

            val durMs = mp.duration.toLong().takeIf { it > 0L }
            val plan = if (!sourceDurationKnown && durMs != null) {
                AlarmPlaybackPlan.resolve(playback, durMs)
            } else {
                initialPlan
            }
            val needsTimerCut = plan.clipRange != null && (durMs == null || plan.clipRange.endMs < durMs)
            applyPlaybackPlan(
                payload, plan,
                exactTimerCutoff = needsTimerCut || plan.repeatCount == null,
                deferRepeat = !(playback == AlarmPlaybackDuration.Full && !sourceDurationKnown && durMs == null),
            )

            val clipStartMs = plan.clipRange?.startMs?.toInt() ?: 0
            if (clipStartMs > 0) runCatching { mp.seekTo(clipStartMs) }

            val targetCycles = plan.repeatCount
            if (targetCycles != null && !needsTimerCut) {
                mp.isLooping = false
                var completed = 0
                mp.setOnCompletionListener {
                    if (mediaPlayer !== mp) return@setOnCompletionListener
                    completed++
                    if (completed < targetCycles) {
                        if (clipStartMs > 0) runCatching { mp.seekTo(clipStartMs) }
                        runCatching { mp.start() }.onFailure { finishRingingNaturally() }
                    } else {
                        finishRingingNaturally()
                    }
                }
            } else {
                mp.isLooping = true
            }

            mp.setOnErrorListener { _, _, _ ->
                if (mediaPlayer !== mp) return@setOnErrorListener true
                if (allowFallback && sound != MeeqatSound.FAJR_HORIZON) {
                    val fallback = MeeqatSound.FAJR_HORIZON
                    startSourceAudio(payload, attrs, fallback, null, playback.forSound(fallback), allowFallback = false)
                } else {
                    finishRingingNaturally()
                }
                true
            }

            if (payload.crescendo) {
                mp.setVolume(0.15f, 0.15f)
                crescendoStep = 0
                mainHandler.postDelayed(crescendoRunnable, 1_500L)
            } else {
                mp.setVolume(1.0f, 1.0f)
            }
            mp.start()
            true
        }.getOrElse {
            if (mediaPlayer !== created) runCatching { created?.release() }
            false
        }
    }

    private fun requestAudioFocus(attrs: AudioAttributes) {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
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

    private fun startVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        vibrator = vib
        val pattern = longArrayOf(0L, 500L, 400L, 500L, 900L)
        vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meeqat:alarm_ringing").apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    private fun releasePlayersOnly() {
        mainHandler.removeCallbacks(crescendoRunnable)
        val oldExo = exoPlayer
        exoPlayer = null
        runCatching { oldExo?.release() }
        val oldMp = mediaPlayer
        mediaPlayer = null
        runCatching {
            oldMp?.stop()
            oldMp?.release()
        }
    }

    private fun releaseAudio() {
        mainHandler.removeCallbacks(safetyTimeoutRunnable)
        releasePlayersOnly()
        abandonAudioFocus()
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun finishRingingNaturally() {
        val payload = _activePayload.value
        payload?.repeat?.let { spec ->
            RepeatScheduler.ensureQuietGapAfter(this, payload.repeatIntent(), spec, System.currentTimeMillis())
        }
        stopAlarmAndSelf()
    }

    private fun stopAlarmAndSelf() {
        mainHandler.removeCallbacks(safetyTimeoutRunnable)
        releaseAudio()
        _isRinging.value = false
        _activePayload.value = null
        _activePlaybackPlan.value = null
        AlarmWakeLock.releaseHandoff()
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseAudio()
        _isRinging.value = false
        _activePayload.value = null
        _activePlaybackPlan.value = null
        AlarmWakeLock.releaseHandoff()
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MeeqatAlarm"
        const val ACTION_START = "com.meeqat.app.action.ALARM_START"
        const val EXTRA_RULE_ID = "extra_rule_id"
        const val EXTRA_PRAYER_KEY = "extra_prayer_key"
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        const val EXTRA_RULE_DESC = "extra_rule_desc"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_PLAYBACK_DURATION_KEY = "extra_alarm_duration_key"
        const val EXTRA_CUSTOM_PATH = "extra_custom_path"
        const val EXTRA_VIBRATE = "extra_vibrate"
        const val EXTRA_CRESCENDO = "extra_crescendo"
        const val EXTRA_SNOOZE_MIN = "extra_snooze_min"
        const val EXTRA_IS_TEST = "extra_is_test"
        private const val NOTIF_ID = 7201
        private const val WATCHDOG_BUFFER_MS = 15_000L
        private const val MIN_WAKELOCK_MS = 2 * 60_000L
        private const val MAX_WAKELOCK_MS = 30 * 60_000L

        private val _isRinging = MutableStateFlow(false)
        val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

        private val _activePayload = MutableStateFlow<ActiveAlarmPayload?>(null)
        val activePayload: StateFlow<ActiveAlarmPayload?> = _activePayload.asStateFlow()

        private val _activePlaybackPlan = MutableStateFlow<AlarmPlaybackPlan?>(null)
        val activePlaybackPlan: StateFlow<AlarmPlaybackPlan?> = _activePlaybackPlan.asStateFlow()

        fun stopActive(context: Context) {
            runCatching { context.stopService(Intent(context, AlarmRingingService::class.java)) }
            _isRinging.value = false
            _activePayload.value = null
            _activePlaybackPlan.value = null
        }

        fun dismiss(context: Context) {
            val spec = _activePayload.value?.repeat
            if (spec != null) RepeatScheduler.acknowledge(context, spec.key) else stopActive(context)
        }

        fun snooze(context: Context, kind: SnoozeKind = SnoozeKind.STANDARD): Boolean {
            val payload = _activePayload.value ?: return false
            if (!ScheduleCoordinator.scheduleSnooze(context, payload, kind)) return false
            stopActive(context)
            return true
        }
    }
}
