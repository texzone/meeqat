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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.meeqat.app.R
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.localized
import com.meeqat.app.platform.notification.AthanPlaybackService
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveAlarmPayload(
    val ruleId: Long,
    val prayerKey: String,
    val prayerName: String,
    val ruleDesc: String,
    val windowEndText: String,
    val soundKey: String,
    val customPath: String?,
    val vibrate: Boolean,
    val crescendo: Boolean,
    val snoozeMinutes: Int,
    val repeat: RepeatSpec? = null,
)

class AlarmRingingService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentPayload: ActiveAlarmPayload? = null
    private var crescendoStep = 0

    private val safetyTimeoutRunnable = Runnable { stopAlarmAndSelf() }
    private val crescendoRunnable = object : Runnable {
        override fun run() {
            val mp = mediaPlayer ?: return
            crescendoStep++
            val vol = (0.15f + crescendoStep * 0.085f).coerceAtMost(1.0f)
            runCatching { mp.setVolume(vol, vol) }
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

        when (intent.action) {
            ACTION_DISMISS -> {
                currentPayload?.repeat?.let { RepeatScheduler.acknowledge(this, it.key) }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                currentPayload?.let { p ->
                    ScheduleCoordinator.scheduleSnooze(
                        context = this,
                        ruleId = p.ruleId,
                        prayerKey = p.prayerKey,
                        prayerName = p.prayerName,
                        ruleDesc = p.ruleDesc,
                        windowEndText = p.windowEndText,
                        soundKey = p.soundKey,
                        customPath = p.customPath,
                        vibrate = p.vibrate,
                        crescendo = p.crescendo,
                        snoozeMinutes = p.snoozeMinutes,
                        repeat = p.repeat,
                    )
                }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
        }

        AthanPlaybackService.stop(this)
        NotificationChannelRegistry.ensureAll(this)

        val payload = ActiveAlarmPayload(
            ruleId = intent.getLongExtra(EXTRA_RULE_ID, 0L),
            prayerKey = intent.getStringExtra(EXTRA_PRAYER_KEY) ?: "fajr",
            prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: localized().getString(R.string.alarm_title),
            ruleDesc = intent.getStringExtra(EXTRA_RULE_DESC).orEmpty(),
            windowEndText = intent.getStringExtra(EXTRA_WINDOW_END_TEXT).orEmpty(),
            soundKey = intent.getStringExtra(EXTRA_SOUND_KEY) ?: MeeqatSound.FAJR_HORIZON.storageKey,
            customPath = intent.getStringExtra(EXTRA_CUSTOM_PATH),
            vibrate = intent.getBooleanExtra(EXTRA_VIBRATE, true),
            crescendo = intent.getBooleanExtra(EXTRA_CRESCENDO, true),
            snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE_MIN, 5).coerceIn(1, 30),
            repeat = RepeatSpec.from(intent),
        )
        currentPayload = payload
        _activePayload.value = payload
        _isRinging.value = true

        acquireWakeLock()
        AlarmWakeLock.releaseHandoff()

        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_PRAYER_KEY, payload.prayerKey)
            putExtra(EXTRA_PRAYER_NAME, payload.prayerName)
            putExtra(EXTRA_RULE_DESC, payload.ruleDesc)
            putExtra(EXTRA_WINDOW_END_TEXT, payload.windowEndText)
            putExtra(EXTRA_SNOOZE_MIN, payload.snoozeMinutes)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            7100,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // BroadcastReceiver PendingIntents carrying full snooze payload — safe even if service was killed
        val dismissPi = PendingIntent.getBroadcast(
            this,
            7101,
            Intent(this, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_DISMISS_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozePi = PendingIntent.getBroadcast(
            this,
            7102,
            Intent(this, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_SNOOZE_ALARM
                payload.repeat?.putInto(this)
                putExtra(EXTRA_RULE_ID, payload.ruleId)
                putExtra(EXTRA_PRAYER_KEY, payload.prayerKey)
                putExtra(EXTRA_PRAYER_NAME, payload.prayerName)
                putExtra(EXTRA_RULE_DESC, payload.ruleDesc)
                putExtra(EXTRA_WINDOW_END_TEXT, payload.windowEndText)
                putExtra(EXTRA_SOUND_KEY, payload.soundKey)
                putExtra(EXTRA_CUSTOM_PATH, payload.customPath)
                putExtra(EXTRA_VIBRATE, payload.vibrate)
                putExtra(EXTRA_CRESCENDO, payload.crescendo)
                putExtra(EXTRA_SNOOZE_MIN, payload.snoozeMinutes)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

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
                else addAction(0, localized().getString(R.string.dismiss), dismissPi)
                if (payload.repeat == null || System.currentTimeMillis() + payload.snoozeMinutes * 60_000L < payload.repeat.endMillis) {
                    addAction(0, localized().getString(R.string.snooze) + " · " + localized().getString(R.string.minute_count, payload.snoozeMinutes), snoozePi)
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
        if (payload.vibrate) startVibration()

        mainHandler.removeCallbacks(safetyTimeoutRunnable)
        // Leave a quiet gap between unattended rings. A timeout is not an acknowledgement.
        val timeout = payload.repeat?.let {
            minOf(30_000L, (it.endMillis - System.currentTimeMillis()).takeIf { left -> left > 0 } ?: 30_000L)
        } ?: 8 * 60_000L
        mainHandler.postDelayed(safetyTimeoutRunnable, timeout)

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
        val mp = createAlarmPlayer(attrs, sound, payload.customPath, payload.crescendo)
            ?: createFallbackAlarmPlayer(attrs, payload.crescendo)

        mediaPlayer = mp
        if (mp != null && payload.crescendo) {
            crescendoStep = 0
            mainHandler.postDelayed(crescendoRunnable, 1_500L)
        }
    }

    private fun createAlarmPlayer(
        attrs: AudioAttributes,
        sound: MeeqatSound,
        customPath: String?,
        crescendo: Boolean,
    ): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            isLooping = true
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
                    val afd = resources.openRawResourceFd(sound.rawResId)
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                }
                else -> error("No audio source")
            }
            prepare()
            if (crescendo) setVolume(0.15f, 0.15f) else setVolume(1.0f, 1.0f)
            start()
        }
    }.getOrNull()

    /**
     * Guaranteed non-silent fallback if custom audio file is missing or device has no system alarm URI.
     */
    private fun createFallbackAlarmPlayer(attrs: AudioAttributes, crescendo: Boolean): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            isLooping = true
            val afd = resources.openRawResourceFd(R.raw.meeqat_fajr_horizon)
            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            prepare()
            if (crescendo) setVolume(0.15f, 0.15f) else setVolume(1.0f, 1.0f)
            start()
        }
    }.getOrNull()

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

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meeqat:alarm_ringing").apply {
            setReferenceCounted(false)
            acquire(10 * 60_000L)
        }
    }

    private fun releaseAudio() {
        mainHandler.removeCallbacks(crescendoRunnable)
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        abandonAudioFocus()
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun stopAlarmAndSelf() {
        mainHandler.removeCallbacks(safetyTimeoutRunnable)
        releaseAudio()
        _isRinging.value = false
        _activePayload.value = null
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
        AlarmWakeLock.releaseHandoff()
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.meeqat.app.action.ALARM_START"
        const val ACTION_DISMISS = "com.meeqat.app.action.ALARM_DISMISS"
        const val ACTION_SNOOZE = "com.meeqat.app.action.ALARM_SNOOZE"
        const val EXTRA_RULE_ID = "extra_rule_id"
        const val EXTRA_PRAYER_KEY = "extra_prayer_key"
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        const val EXTRA_RULE_DESC = "extra_rule_desc"
        const val EXTRA_WINDOW_END_TEXT = "extra_window_end_text"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_CUSTOM_PATH = "extra_custom_path"
        const val EXTRA_VIBRATE = "extra_vibrate"
        const val EXTRA_CRESCENDO = "extra_crescendo"
        const val EXTRA_SNOOZE_MIN = "extra_snooze_min"
        const val EXTRA_IS_TEST = "extra_is_test"
        private const val NOTIF_ID = 7201

        private val _isRinging = MutableStateFlow(false)
        val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

        private val _activePayload = MutableStateFlow<ActiveAlarmPayload?>(null)
        val activePayload: StateFlow<ActiveAlarmPayload?> = _activePayload.asStateFlow()

        fun stopActive(context: Context) {
            runCatching { context.stopService(Intent(context, AlarmRingingService::class.java)) }
            _isRinging.value = false
            _activePayload.value = null
        }

        fun dismiss(context: Context) {
            val spec = _activePayload.value?.repeat
            if (spec != null) RepeatScheduler.acknowledge(context, spec.key) else stopActive(context)
        }

        fun snooze(context: Context) {
            val payload = _activePayload.value
            if (payload != null) {
                ScheduleCoordinator.scheduleSnooze(
                    context = context,
                    ruleId = payload.ruleId,
                    prayerKey = payload.prayerKey,
                    prayerName = payload.prayerName,
                    ruleDesc = payload.ruleDesc,
                    windowEndText = payload.windowEndText,
                    soundKey = payload.soundKey,
                    customPath = payload.customPath,
                    vibrate = payload.vibrate,
                    crescendo = payload.crescendo,
                    snoozeMinutes = payload.snoozeMinutes,
                    repeat = payload.repeat,
                )
            }
            stopActive(context)
        }
    }
}
