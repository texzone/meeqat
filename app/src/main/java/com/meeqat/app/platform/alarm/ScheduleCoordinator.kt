package com.meeqat.app.platform.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.text.format.DateFormat
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.clockFormat
import com.meeqat.app.data.db.AlarmRepository
import com.meeqat.app.data.db.MeeqatDatabase
import com.meeqat.app.data.prefs.DirectBootSnapshotStore
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.alarm.BeforePrayerEndsScheduler
import com.meeqat.app.domain.alarm.PrayerAlarmCalculator
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.ResolvedAlarmOccurrence
import com.meeqat.app.domain.model.SnoozeKind
import com.meeqat.app.domain.model.TravelerAlarms
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.localized
import com.meeqat.app.locationLabel
import com.meeqat.app.platform.notification.AthanTriggerReceiver
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import com.meeqat.app.widget.PrayerWidgets
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Mutex-serialized, idempotent coordinator for all native Android Alarm Clock alarms,
 * Athan alerts, pre-prayer reminders, snoozes, daily 00:05 rollover, and widget refreshes.
 */
object ScheduleCoordinator {

    private const val PREFS_NAME = "meeqat_scheduled_codes"
    private const val KEY_SKIPS = "skipped_occurrences"
    private const val EXTRA_OCCURRENCE = "occurrence_date"
    private const val KEY_ALARM_CODES = "alarm_codes"
    private const val KEY_ATHAN_CODES = "athan_codes"
    private const val KEY_BPE_CODES = "bpe_codes"
    private const val KEY_SNOOZE_CODES = "snooze_codes"
    private const val REQ_DAILY_ROLLOVER = 40_001
    private const val REQ_TEST_ALARM = 49_001
    private const val REQ_TEST_ATHAN = 49_002
    private const val REQ_SNOOZE_BASE = 45_000
    private const val REQ_BPE_BASE = 50_000

    private val rescheduleMutex = Mutex()

    private fun codePrefs(context: Context) =
        context.applicationContext
            .createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    suspend fun rescheduleAll(
        context: Context,
        reason: String = "manual",
        now: Instant = Instant.now(),
    ): ScheduleSummary = withContext(Dispatchers.IO) {
        rescheduleMutex.withLock {
            val appCtx = context.applicationContext
            val localized = appCtx.localized()
            NotificationChannelRegistry.ensureAll(localized)

            val um = appCtx.getSystemService(Context.USER_SERVICE) as? UserManager
            val isUnlocked = um?.isUserUnlocked ?: true

            val summary = if (isUnlocked) {
                val s = SettingsRepository(appCtx).getCurrent()
                val repo = AlarmRepository(MeeqatDatabase.getInstance(appCtx).alarmRuleDao())
                repo.seedDefaultsIfEmpty()
                if (s.travelerMode) repo.ensureTravelerTargets()
                rescheduleWithState(localized, s, repo.getAllRules(), now, repo.getDefaults(), saveSnapshot = true)
            } else {
                val snap = DirectBootSnapshotStore.load(appCtx)
                    ?: return@withLock ScheduleSummary(0, 0)
                rescheduleWithState(localized, snap.settings, snap.alarmRules, now)
            }

            if (isUnlocked) {
                runCatching { RescheduleWorker.ensureScheduled(appCtx) }
                PrayerWidgets.refresh(localized)
            }
            summary
        }
    }

    fun rescheduleWithState(
        context: Context,
        settings: AppSettings,
        rules: List<PrayerAlarmRule>,
        now: Instant = Instant.now(),
        defaults: AlarmDefaults = AlarmDefaults(),
        saveSnapshot: Boolean = false,
    ): ScheduleSummary {
        val effective = TravelerAlarms.effective(rules, defaults, settings.travelerMode)
        // Direct boot needs the resolved alarms, never the user's home coordinates.
        if (saveSnapshot) DirectBootSnapshotStore.save(context, settings, effective)
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return ScheduleSummary(0, 0)

        // Cancellation alone cannot retract a broadcast already queued for delivery.
        val skips = settings.skippedAlarmDates.map { (id, date) -> "$id/$date" }.toSet()
        codePrefs(context).edit().putStringSet(KEY_SKIPS, skips).apply()
        cancelPreviouslyScheduled(context, am, cancelSnoozes = !settings.alarmsMasterEnabled)

        val alarmCount = scheduleNativePrayerAlarms(context, am, settings, effective, now)
        val candidates = mutableMapOf<String, Intent>()
        val athanCount = scheduleAthanAndReminders(context, am, settings, effective, now, candidates)
        val bpeCount = scheduleBeforePrayerEnds(context, am, settings, now)
        RepeatScheduler.restore(context, candidates, now.toEpochMilli()) { trigger ->
            if (settings.alarmsMasterEnabled) testAlarmIntent(context, settings, trigger) else null
        }
        scheduleDailyRollover(context, am, settings, now)

        return ScheduleSummary(
            scheduledAlarmCount = alarmCount,
            scheduledNotificationCount = athanCount + bpeCount,
        )
    }

    internal fun isSkipped(context: Context, intent: Intent): Boolean {
        val occurrence = intent.getStringExtra(EXTRA_OCCURRENCE) ?: return false
        return occurrence in codePrefs(context).getStringSet(KEY_SKIPS, emptySet()).orEmpty()
    }

    fun cancelSnoozeForRule(context: Context, ruleId: Long) {
        RepeatScheduler.cancelForRule(context, ruleId)
        // Also cancel any legacy snooze scheduled before the app update.
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val reqCode = REQ_SNOOZE_BASE + ((ruleId.coerceAtLeast(0L) % 3_999L).toInt())
        cancelBroadcastIntent(context, am, reqCode, AlarmTriggerReceiver::class.java)
        val prefs = codePrefs(context)
        val updated = prefs.getStringSet(KEY_SNOOZE_CODES, emptySet()).orEmpty().toMutableSet()
        updated.remove(reqCode.toString())
        prefs.edit().putStringSet(KEY_SNOOZE_CODES, updated).apply()
    }

    private fun cancelBroadcastIntent(
        context: Context,
        am: AlarmManager,
        reqCode: Int,
        receiverClass: Class<*>,
    ) {
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            Intent(context, receiverClass),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun cancelPreviouslyScheduled(context: Context, am: AlarmManager, cancelSnoozes: Boolean) {
        val prefs = codePrefs(context)
        prefs.getStringSet(KEY_ALARM_CODES, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .forEach { cancelBroadcastIntent(context, am, it, AlarmTriggerReceiver::class.java) }

        prefs.getStringSet(KEY_ATHAN_CODES, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .forEach { cancelBroadcastIntent(context, am, it, AthanTriggerReceiver::class.java) }

        prefs.getStringSet(KEY_BPE_CODES, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .forEach { cancelBroadcastIntent(context, am, it, AthanTriggerReceiver::class.java) }

        if (cancelSnoozes) {
            prefs.getStringSet(KEY_SNOOZE_CODES, emptySet()).orEmpty()
                .mapNotNull { it.toIntOrNull() }
                .forEach { cancelBroadcastIntent(context, am, it, AlarmTriggerReceiver::class.java) }
            prefs.edit().putStringSet(KEY_SNOOZE_CODES, emptySet()).apply()
        }
    }

    private fun scheduleNativePrayerAlarms(
        context: Context,
        am: AlarmManager,
        settings: AppSettings,
        rules: List<PrayerAlarmRule>,
        now: Instant,
    ): Int {
        if (!settings.alarmsMasterEnabled || !settings.location.isConfigured) {
            codePrefs(context).edit().putStringSet(KEY_ALARM_CODES, emptySet()).apply()
            return 0
        }

        val occurrences = PrayerAlarmCalculator.findNextOccurrences(rules, settings, now)
        val newCodes = mutableSetOf<String>()
        val canExact = canScheduleExactAlarms(context)

        for (occ in occurrences) {
            // Strictly keep native alarm request codes in 10_000..19_998
            val reqCode = 10_000 + ((occ.rule.id.coerceAtLeast(0L) % 9_999L).toInt())
            val triggerIntent = alarmIntent(context, settings, occ)
            val triggerPi = PendingIntent.getBroadcast(
                context,
                reqCode,
                triggerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val showPi = PendingIntent.getActivity(
                context,
                reqCode,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_ALARMS, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val scheduled = scheduleAlarmClockSafe(am, occ.triggerAt.toEpochMilli(), showPi, triggerPi, canExact)
            if (scheduled) newCodes.add(reqCode.toString())
        }
        codePrefs(context).edit().putStringSet(KEY_ALARM_CODES, newCodes).apply()
        return newCodes.size
    }

    private fun alarmIntent(
        context: Context,
        settings: AppSettings,
        occ: ResolvedAlarmOccurrence,
    ): Intent {
        val prayerLabel = settings.customNameOrNull(occ.rule.prayer)
            ?: context.getString(occ.rule.prayer.labelRes)
        val ruleDesc = occ.rule.label.ifBlank { context.ruleDescription(occ.rule) }

        return Intent(context, AlarmTriggerReceiver::class.java).apply {
            ActiveAlarmPayload.attach(this, settings, RepeatSpec.alarm(
                occ.rule.id, occ.triggerAt, occ.rule.repeatMinutes, occ.windowEnd,
            ))
            putExtra(AlarmTriggerReceiver.EXTRA_DELIVERY_MODE, settings.alarmDeliveryMode.storageKey)
            putExtra(AlarmTriggerReceiver.EXTRA_SILENT_POPUP, settings.isSilentMode)
            putExtra(EXTRA_OCCURRENCE, "${occ.rule.id}/${occ.prayerLocalDate}")
            putExtra(AlarmRingingService.EXTRA_RULE_ID, occ.rule.id)
            putExtra(AlarmRingingService.EXTRA_PRAYER_KEY, occ.rule.prayer.storageKey)
            putExtra(AlarmRingingService.EXTRA_PRAYER_NAME, prayerLabel)
            putExtra(AlarmRingingService.EXTRA_RULE_DESC, ruleDesc)
            putExtra(AlarmRingingService.EXTRA_SOUND_KEY, settings.alarmSoundFor(occ.rule).storageKey)
            putExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY, settings.alarmPlaybackFor(occ.rule).storageKey)
            putExtra(AlarmRingingService.EXTRA_CUSTOM_PATH, settings.customAudioFilePath)
            putExtra(AlarmRingingService.EXTRA_VIBRATE, occ.rule.vibrate)
            putExtra(AlarmRingingService.EXTRA_CRESCENDO, occ.rule.crescendo)
            putExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, occ.rule.snoozeMinutes)
        }
    }

    private fun scheduleAthanAndReminders(
        context: Context,
        am: AlarmManager,
        settings: AppSettings,
        rules: List<PrayerAlarmRule>,
        now: Instant,
        candidates: MutableMap<String, Intent>,
    ): Int {
        if (!settings.location.isConfigured) {
            codePrefs(context).edit().putStringSet(KEY_ATHAN_CODES, emptySet()).apply()
            return 0
        }

        val zone = settings.location.zoneId
        val today = now.atZone(zone).toLocalDate()
        val timeFmt = clockFormat(zone, context.resources.configuration.locales[0], DateFormat.is24HourFormat(context))
        val newCodes = mutableSetOf<String>()
        val canExact = canScheduleExactAlarms(context)

        // Include yesterday for Isha after midnight and tomorrow for alarms before Fajr.
        val days = (-1..2).associateWith { PrayerCalculationEngine.calculateDay(today.plusDays(it.toLong()), settings) }
        // A one-time snooze can also belong to a rule with automatic repeats off.
        val activeRules = rules.filter { settings.alarmsMasterEnabled && it.enabled }
        for (dayOffset in -1..1) {
            val dayTimes = days.getValue(dayOffset)
            val nextDay = days.getValue(dayOffset + 1)
            for (rule in activeRules) {
                val occ = PrayerAlarmCalculator.evaluateForDay(rule, dayTimes, nextDay, settings.ishaWindowEndMode)
                if (settings.skippedAlarmDates[rule.id] == occ.prayerLocalDate) continue
                if (now < occ.windowEnd && WeekdayMask.isEnabled(rule.weekdayMask, occ.ringLocalDate.dayOfWeek)) {
                    val trigger = alarmIntent(context, settings, occ)
                    RepeatSpec.from(trigger)?.let { candidates[it.key] = trigger }
                }
            }

            for (prayer in PrayerType.dailyPrayers) {
                val cfg = settings.prayerNotifications[prayer] ?: PerPrayerNotificationConfig.defaultFor(prayer)
                val prayerInstant = dayTimes.timeFor(prayer)
                val prayerLabel = settings.customNameOrNull(prayer) ?: context.getString(prayer.labelRes)
                val timeStr = timeFmt.format(prayerInstant)

                if (cfg.athanAlertEnabled && (prayerInstant > now || cfg.repeatMinutes > 0)) {
                    val sound = settings.notificationSoundFor(prayer)
                    val reqCode = 20_000 + dayOffset * 100 + prayer.index
                    val intent = Intent(context, AthanTriggerReceiver::class.java).apply {
                        putExtra(AthanTriggerReceiver.EXTRA_IS_REMINDER, false)
                        putExtra(AthanTriggerReceiver.EXTRA_PLAY_AUDIO, cfg.athanSoundEnabled && sound != MeeqatSound.SYSTEM_DEFAULT)
                        putExtra(AthanTriggerReceiver.EXTRA_SYSTEM_SOUND, cfg.athanSoundEnabled && sound == MeeqatSound.SYSTEM_DEFAULT)
                        putExtra(AthanTriggerReceiver.EXTRA_TITLE, context.getString(R.string.notif_athan_title, prayerLabel))
                        putExtra(
                            AthanTriggerReceiver.EXTRA_BODY,
                            context.getString(R.string.notif_athan_body, prayerLabel, context.locationLabel(settings.location), timeStr),
                        )
                        putExtra(AthanTriggerReceiver.EXTRA_NOTIF_ID, reqCode)
                        putExtra(AthanTriggerReceiver.EXTRA_SOUND_KEY, sound.storageKey)
                        putExtra(AthanTriggerReceiver.EXTRA_CUSTOM_PATH, settings.customAudioFilePath)
                        putExtra(AthanTriggerReceiver.EXTRA_DURATION_KEY, settings.notificationPlaybackFor(prayer).storageKey)
                    }
                    if (cfg.repeatMinutes > 0) {
                        val window = PrayerAlarmCalculator.resolveWindow(prayer, dayTimes, nextDay, settings.ishaWindowEndMode)
                        val spec = RepeatSpec.notification(prayer, prayerInstant, cfg.repeatMinutes, window.end)
                        RepeatScheduler.attach(intent, spec, settings.highReliabilityAthan)
                        candidates[spec.key] = intent
                    }
                    if (prayerInstant > now) {
                        val pi = PendingIntent.getBroadcast(
                            context, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        scheduleExactOrClock(context, am, prayerInstant.toEpochMilli(), pi, settings.highReliabilityAthan, canExact)
                        newCodes.add(reqCode.toString())
                    }
                }

                if (cfg.reminderEnabled) {
                    var offsetMin = cfg.reminderMinutesBefore.coerceIn(1, 120)
                    if (prayer != PrayerType.FAJR) {
                        val prevInstant = dayTimes.timeFor(prayer.previous())
                        val gapMin = ((prayerInstant.toEpochMilli() - prevInstant.toEpochMilli()) / 60_000L).toInt()
                        if (gapMin in 1 until offsetMin) {
                            offsetMin = if (gapMin > 15) 15 else (gapMin / 2).coerceAtLeast(1)
                        }
                    }
                    val remInstant = prayerInstant.minusSeconds(offsetMin * 60L)
                    if (remInstant.isAfter(now)) {
                        val reqCode = 30_000 + dayOffset * 100 + prayer.index
                        val intent = Intent(context, AthanTriggerReceiver::class.java).apply {
                            putExtra(AthanTriggerReceiver.EXTRA_IS_REMINDER, true)
                            putExtra(AthanTriggerReceiver.EXTRA_PLAY_AUDIO, false)
                            putExtra(AthanTriggerReceiver.EXTRA_TITLE, context.getString(R.string.notif_reminder_title, prayerLabel))
                            putExtra(
                                AthanTriggerReceiver.EXTRA_BODY,
                                context.getString(
                                    R.string.notif_reminder_body,
                                    offsetMin,
                                    prayerLabel,
                                    context.locationLabel(settings.location),
                                    timeStr,
                                ),
                            )
                            putExtra(AthanTriggerReceiver.EXTRA_NOTIF_ID, reqCode)
                        }
                        val pi = PendingIntent.getBroadcast(
                            context,
                            reqCode,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        scheduleExactOrClock(context, am, remInstant.toEpochMilli(), pi, useAlarmClock = false, canExact = canExact)
                        newCodes.add(reqCode.toString())
                    }
                }
            }
        }
        codePrefs(context).edit().putStringSet(KEY_ATHAN_CODES, newCodes).apply()
        return newCodes.size
    }

    private fun scheduleBeforePrayerEnds(
        context: Context,
        am: AlarmManager,
        settings: AppSettings,
        now: Instant,
    ): Int {
        val cfg = settings.beforePrayerEnds
        val events = BeforePrayerEndsScheduler.upcomingEvents(
            config = cfg,
            settings = settings,
            now = now,
            horizonDays = 2,
            maxEvents = 48,
        )
        if (events.isEmpty()) {
            codePrefs(context).edit().putStringSet(KEY_BPE_CODES, emptySet()).apply()
            return 0
        }

        val zone = settings.location.zoneId
        val timeFmt = clockFormat(zone, context.resources.configuration.locales[0], DateFormat.is24HourFormat(context))
        val locName = context.locationLabel(settings.location)
        val canExact = canScheduleExactAlarms(context)
        val playSound = cfg.playSound && !settings.isSilentMode
        val newCodes = mutableSetOf<String>()

        events.forEachIndexed { idx, event ->
            val reqCode = REQ_BPE_BASE + idx
            val timeStr = timeFmt.format(event.targetTime)
            val ending = event.target.endingPrayer
            val incoming = event.target.incomingPrayer
            val targetName = if (incoming != null) {
                settings.customNameOrNull(incoming) ?: context.getString(incoming.labelRes)
            } else {
                context.getString(R.string.bpe_midnight_label)
            }
            val title = if (ending != null) {
                val endingName = settings.customNameOrNull(ending) ?: context.getString(ending.labelRes)
                context.getString(R.string.bpe_notif_ends_title, endingName, event.minutesRemaining)
            } else {
                context.getString(R.string.bpe_notif_incoming_title, targetName, event.minutesRemaining)
            }
            val body = context.getString(R.string.bpe_notif_body, event.minutesRemaining, targetName, locName, timeStr)

            val intent = Intent(context, AthanTriggerReceiver::class.java).apply {
                putExtra(AthanTriggerReceiver.EXTRA_IS_REMINDER, true)
                putExtra(AthanTriggerReceiver.EXTRA_IS_POPUP, true)
                putExtra(AthanTriggerReceiver.EXTRA_POPUP_SOUND, playSound)
                putExtra(AthanTriggerReceiver.EXTRA_PLAY_AUDIO, false)
                putExtra(AthanTriggerReceiver.EXTRA_TITLE, title)
                putExtra(AthanTriggerReceiver.EXTRA_BODY, body)
                putExtra(AthanTriggerReceiver.EXTRA_NOTIF_ID, reqCode)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (scheduleExactOrClock(context, am, event.fireAt.toEpochMilli(), pi, useAlarmClock = false, canExact = canExact)) {
                newCodes.add(reqCode.toString())
            }
        }
        codePrefs(context).edit().putStringSet(KEY_BPE_CODES, newCodes).apply()
        return newCodes.size
    }

    private fun scheduleDailyRollover(
        context: Context,
        am: AlarmManager,
        settings: AppSettings,
        now: Instant,
    ) {
        val zone = settings.location.zoneId
        val nextRollover = now.atZone(zone).toLocalDate().plusDays(1).atTime(0, 5).atZone(zone).toInstant()
        val triggerMs = if (nextRollover.isAfter(now)) {
            nextRollover.toEpochMilli()
        } else {
            now.plusSeconds(6 * 3600L).toEpochMilli()
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_DAILY_ROLLOVER,
            Intent(context, DailyRolloverReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrClock(context, am, triggerMs, pi, useAlarmClock = false, canExact = canScheduleExactAlarms(context))
    }

    private fun scheduleAlarmClockSafe(
        am: AlarmManager,
        triggerAtMillis: Long,
        showPi: PendingIntent,
        triggerPi: PendingIntent,
        canExact: Boolean,
    ): Boolean = runCatching {
        // Always attempt setAlarmClock() first (auto-granted via USE_EXACT_ALARM on API 33+);
        // catch SecurityException on API 31-32 if user revoked SCHEDULE_EXACT_ALARM and degrade safely.
        if (canExact || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showPi), triggerPi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, triggerPi)
        }
        true
    }.getOrElse {
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, triggerPi)
            true
        }.getOrDefault(false)
    }

    internal fun scheduleExactOrClock(
        context: Context,
        am: AlarmManager,
        triggerAtMillis: Long,
        pi: PendingIntent,
        useAlarmClock: Boolean,
        canExact: Boolean,
    ): Boolean = runCatching {
        when {
            useAlarmClock && canExact -> {
                val showPi = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showPi), pi)
            }
            canExact -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
        true
    }.getOrElse {
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }.isSuccess
    }

    fun scheduleSnooze(
        context: Context,
        payload: ActiveAlarmPayload,
        kind: SnoozeKind,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val due = payload.deadline(kind, now) ?: return false
        val intent = payload.snoozeIntent(context.localized().getString(R.string.snoozed))
        return RepeatScheduler.snooze(context, intent, payload.occurrence, due)
    }

    internal fun testAlarmIntent(context: Context, settings: AppSettings, triggerMs: Long): Intent =
        Intent(context, AlarmTriggerReceiver::class.java).apply {
            // Give the five-second tester a simulated window for previewing both controls.
            val start = Instant.ofEpochMilli(triggerMs)
            ActiveAlarmPayload.attach(this, settings, RepeatSpec.alarm(-1L, start, 0, start.plusSeconds(5400)))
            putExtra(AlarmTriggerReceiver.EXTRA_DELIVERY_MODE, settings.alarmDeliveryMode.storageKey)
            putExtra(AlarmTriggerReceiver.EXTRA_SILENT_POPUP, settings.isSilentMode)
            putExtra(AlarmRingingService.EXTRA_RULE_ID, -1L)
            putExtra(AlarmRingingService.EXTRA_PRAYER_KEY, PrayerType.FAJR.storageKey)
            putExtra(AlarmRingingService.EXTRA_PRAYER_NAME, context.getString(R.string.test_alarm))
            putExtra(AlarmRingingService.EXTRA_RULE_DESC, context.getString(R.string.alarm_title))
            putExtra(AlarmRingingService.EXTRA_SOUND_KEY, settings.alarmSound.storageKey)
            putExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY, settings.alarmPlaybackFor(settings.alarmSound, null).storageKey)
            putExtra(AlarmRingingService.EXTRA_CUSTOM_PATH, settings.customAudioFilePath)
            putExtra(AlarmRingingService.EXTRA_VIBRATE, true)
            putExtra(AlarmRingingService.EXTRA_CRESCENDO, true)
            putExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, 1)
            putExtra(AlarmRingingService.EXTRA_IS_TEST, true)
        }

    fun scheduleTestAlarmIn5Seconds(context: Context, settings: AppSettings): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        NotificationChannelRegistry.ensureAll(context)
        val triggerMs = System.currentTimeMillis() + 5_000L
        val intent = testAlarmIntent(context, settings, triggerMs)
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_TEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showPi = PendingIntent.getActivity(
            context,
            REQ_TEST_ALARM,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return scheduleAlarmClockSafe(am, triggerMs, showPi, pi, canScheduleExactAlarms(context))
    }

    fun scheduleTestAthanIn5Seconds(context: Context, settings: AppSettings) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        NotificationChannelRegistry.ensureAll(context)
        val triggerMs = System.currentTimeMillis() + 5_000L
        val intent = Intent(context, AthanTriggerReceiver::class.java).apply {
            putExtra(AthanTriggerReceiver.EXTRA_IS_REMINDER, false)
            putExtra(AthanTriggerReceiver.EXTRA_PLAY_AUDIO, settings.notificationSound != MeeqatSound.SYSTEM_DEFAULT)
            putExtra(AthanTriggerReceiver.EXTRA_SYSTEM_SOUND, settings.notificationSound == MeeqatSound.SYSTEM_DEFAULT)
            putExtra(AthanTriggerReceiver.EXTRA_TITLE, context.getString(R.string.test_athan))
            putExtra(AthanTriggerReceiver.EXTRA_BODY, context.getString(R.string.prayer_notification))
            putExtra(AthanTriggerReceiver.EXTRA_NOTIF_ID, REQ_TEST_ATHAN)
            putExtra(AthanTriggerReceiver.EXTRA_SOUND_KEY, settings.notificationSound.storageKey)
            putExtra(AthanTriggerReceiver.EXTRA_CUSTOM_PATH, settings.customAudioFilePath)
            putExtra(AthanTriggerReceiver.EXTRA_DURATION_KEY, settings.playbackDuration.forSound(settings.notificationSound).storageKey)
            putExtra(AthanTriggerReceiver.EXTRA_IS_TEST, true)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_TEST_ATHAN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrClock(context, am, triggerMs, pi, useAlarmClock = false, canExact = canScheduleExactAlarms(context))
    }

    data class ScheduleSummary(
        val scheduledAlarmCount: Int,
        val scheduledNotificationCount: Int,
    )
}
