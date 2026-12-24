package com.meeqat.app.platform.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.meeqat.app.R
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.localized
import com.meeqat.app.platform.notification.AthanPlaybackService
import com.meeqat.app.platform.notification.AthanTriggerReceiver
import java.time.Instant
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The first trigger identifies an occurrence, even if its window crosses midnight. */
data class RepeatSpec(val key: String, val minutes: Int, val endMillis: Long) {
    val isAlarm: Boolean get() = key.startsWith("alarm/")

    fun putInto(intent: Intent) {
        intent.putExtra(KEY, key)
        intent.putExtra(INTERVAL, minutes)
        intent.putExtra(END, endMillis)
    }

    companion object {
        private const val KEY = "repeat_key"
        private const val INTERVAL = "repeat_interval"
        private const val END = "repeat_end"

        fun from(intent: Intent): RepeatSpec? {
            val key = intent.getStringExtra(KEY) ?: return null
            val minutes = intent.getIntExtra(INTERVAL, 0)
            // Zero is a native alarm that can be snoozed but never repeats automatically.
            if (minutes !in 1..MAX_REPEAT_MINUTES && !(minutes == 0 && key.startsWith("alarm/"))) return null
            return RepeatSpec(key, minutes, intent.getLongExtra(END, 0L))
        }

        fun alarm(id: Long, start: Instant, minutes: Int, end: Instant) =
            RepeatSpec("alarm/$id/${start.toEpochMilli()}", minutes, end.toEpochMilli())

        fun notification(prayer: PrayerType, start: Instant, minutes: Int, end: Instant) =
            RepeatSpec("notification/${prayer.storageKey}/${start.toEpochMilli()}", minutes, end.toEpochMilli())
    }
}

data class PendingRepeat(val key: String, val at: Instant, val snoozed: Boolean = false) {
    fun forRule(id: Long) = key.startsWith("alarm/$id/")
    fun forNotification(prayer: PrayerType) = key.startsWith("notification/${prayer.storageKey}/")
}

/**
 * Only delivery of the first event can start a series. Persist one deadline per active
 * occurrence, separately from tomorrow's regular events. No catch-up after acknowledgement.
 */
object RepeatScheduler {
    private const val DUE = "repeat_due"
    private const val SNOOZED = "snoozed/"
    private const val PRIORITY = "repeat_priority"

    private fun prefs(context: Context) = context.applicationContext.createDeviceProtectedStorageContext()
        .getSharedPreferences("active_repeats", Context.MODE_PRIVATE)

    fun observe(context: Context) = callbackFlow {
        val storage = prefs(context)
        fun emitActive() {
            val entries = storage.all
            trySend(entries.mapNotNull { (key, due) ->
                if (due is Long) PendingRepeat(key, Instant.ofEpochMilli(due), entries[SNOOZED + key] == true)
                else null
            })
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> emitActive() }
        storage.registerOnSharedPreferenceChangeListener(listener)
        emitActive()
        awaitClose { storage.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun attach(intent: Intent, spec: RepeatSpec, highPriority: Boolean = false) {
        if (spec.minutes !in 1..MAX_REPEAT_MINUTES) return
        spec.putInto(intent)
        intent.putExtra(PRIORITY, highPriority)
    }

    fun isFollowUp(intent: Intent) = intent.hasExtra(DUE)

    /** Reject canceled, duplicate or expired deliveries, including ones already queued by Android. */
    @Synchronized
    fun onDelivery(context: Context, intent: Intent, now: Long = System.currentTimeMillis()): Boolean {
        val spec = RepeatSpec.from(intent) ?: return !isFollowUp(intent)
        val due = intent.getLongExtra(DUE, 0L)
        if (prefs(context).getLong(spec.key, 0L) != due) return false
        if (now >= spec.endMillis) {
            cancel(context, spec.key)
            // Do not suppress the original alarm if the user set an offset beyond the window.
            return !isFollowUp(intent)
        }
        if (spec.minutes == 0) {
            if (isFollowUp(intent)) cancel(context, spec.key)
            return true
        }
        val next = now + spec.minutes * 60_000L
        if (next >= spec.endMillis || !schedule(context, intent, spec, next)) {
            cancel(context, spec.key)
        }
        return true
    }

    @Synchronized
    fun snooze(context: Context, intent: Intent, spec: RepeatSpec, due: Long): Boolean {
        if (due >= spec.endMillis) return false
        spec.putInto(intent)
        return schedule(context, intent, spec, due, snoozed = true)
    }

    internal const val MIN_QUIET_GAP_MS = 15_000L

    /**
     * Prevents a repeating alarm's next trigger from cutting off the active ring mid-playback
     * when the ring duration (e.g. a 63 s short-clip loop or a 2:34 full Athan) reaches or
     * exceeds the repeat interval. Leaves the existing schedule untouched if there is already
     * at least [MIN_QUIET_GAP_MS] of quiet time after [ringEndMillis].
     */
    @Synchronized
    fun ensureQuietGapAfter(
        context: Context,
        source: Intent,
        spec: RepeatSpec,
        ringEndMillis: Long,
    ) {
        if (spec.minutes <= 0) return
        val store = prefs(context)
        val currentDue = store.getLong(spec.key, 0L)
        if (currentDue == 0L || store.getBoolean(SNOOZED + spec.key, false)) return
        if (currentDue >= ringEndMillis + MIN_QUIET_GAP_MS) return
        val deferred = ringEndMillis + spec.minutes * 60_000L
        if (deferred >= spec.endMillis) cancel(context, spec.key)
        else schedule(context, source, spec, deferred)
    }

    // Rebuild payloads from current settings, never from an arbitrary serialized intent.
    @Synchronized
    fun restore(
        context: Context, candidates: Map<String, Intent>, now: Long,
        testAlarm: (Long) -> Intent? = { null },
    ) {
        val entries = prefs(context).all
        for ((key, stored) in entries) {
            if (stored !is Long) continue
            val snoozed = entries[SNOOZED + key] == true
            val intent = if (key.startsWith("alarm/-1/")) {
                key.substringAfterLast('/').toLongOrNull()?.let(testAlarm)
            } else candidates[key]
            val spec = intent?.let(RepeatSpec::from)
            if (spec == null || spec.endMillis <= now || (!snoozed && spec.minutes == 0)) {
                cancel(context, key)
                continue
            }
            val due = stored
            // Keep the token if delivery is already queued. Android delivers a past deadline
            // once on reboot. onDelivery schedules the next one from the actual delivery time.
            if (due >= spec.endMillis) cancel(context, key)
            else schedule(context, intent, spec, due, snoozed)
        }
    }

    private fun trigger(context: Context, key: String) =
        Intent(context, if (key.startsWith("alarm/")) AlarmTriggerReceiver::class.java else AthanTriggerReceiver::class.java)
            .setData(Uri.parse("meeqat://repeat/$key"))

    private fun schedule(
        context: Context, source: Intent, spec: RepeatSpec, due: Long, snoozed: Boolean = false,
    ): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val intent = trigger(context, spec.key).putExtras(source).putExtra(DUE, due)
        val pi = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val scheduled = ScheduleCoordinator.scheduleExactOrClock(
            context, am, due, pi,
            useAlarmClock = spec.isAlarm || intent.getBooleanExtra(PRIORITY, false),
            canExact = ScheduleCoordinator.canScheduleExactAlarms(context),
        )
        if (!scheduled) return false
        val store = prefs(context)
        val wasSnoozed = store.getBoolean(SNOOZED + spec.key, false)
        store.edit().putLong(spec.key, due).apply {
            if (snoozed) putBoolean(SNOOZED + spec.key, true) else remove(SNOOZED + spec.key)
        }.apply()
        if (snoozed) {
            // A blocked notification must never prevent an alarm from being scheduled.
            runCatching { SnoozeNotice.show(context, ActiveAlarmPayload(intent, spec), due) }
        } else if (wasSnoozed) SnoozeNotice.clear(context, spec.key)
        return true
    }

    @Synchronized
    fun dismissSnooze(context: Context, key: String, due: Long) {
        val storage = prefs(context)
        if (storage.getBoolean(SNOOZED + key, false) && storage.getLong(key, 0) == due) cancel(context, key)
    }

    @Synchronized
    fun cancelForRule(context: Context, id: Long) {
        prefs(context).all.keys.filter { it.startsWith("alarm/$id/") }.forEach { cancel(context, it) }
    }

    @Synchronized
    private fun cancel(context: Context, key: String) {
        val storage = prefs(context)
        if (storage.getBoolean(SNOOZED + key, false)) SnoozeNotice.clear(context, key)
        storage.edit().remove(key).remove(SNOOZED + key).apply()
        val pi = PendingIntent.getBroadcast(
            context, 0, trigger(context, key), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        context.getSystemService(AlarmManager::class.java)?.cancel(pi)
        pi.cancel()
    }

    fun acknowledge(context: Context, key: String) {
        cancel(context, key)
        if (AlarmRingingService.activePayload.value?.occurrence?.key == key) AlarmRingingService.stopActive(context)
        if (AthanPlaybackService.activeRepeatKey == key) AthanPlaybackService.stop(context)
        NotificationManagerCompat.from(context).cancel(key, NOTIFICATION_ID)
    }

    const val NOTIFICATION_ID = 6100

    fun addAction(context: Context, builder: NotificationCompat.Builder, spec: RepeatSpec) {
        val intent = Intent(context, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_ACKNOWLEDGE
            data = Uri.parse("meeqat://ack/${spec.key}")
            spec.putInto(this)
        }
        val pi = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        builder.addAction(0, context.localized().getString(R.string.acknowledge), pi)
    }
}
