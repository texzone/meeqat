package com.meeqat.app.platform.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.db.AlarmRepository
import com.meeqat.app.data.db.MeeqatDatabase
import com.meeqat.app.data.prefs.DirectBootSnapshotStore
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.SnoozeOptions
import com.meeqat.app.domain.model.SnoozeKind
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.notification.AthanTriggerReceiver
import com.meeqat.app.platform.notification.NotificationChannelRegistry
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepeatSchedulerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val manager: AlarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val settings = AppSettings(
        prayerNotifications = PrayerType.entries.associateWith {
            PerPrayerNotificationConfig(
                athanAlertEnabled = it == PrayerType.ISHA,
                soundOverride = MeeqatSound.SYSTEM_DEFAULT,
                reminderEnabled = false,
                repeatMinutes = 7,
            )
        },
    )
    private val rule = PrayerAlarmRule(
        id = 44, prayer = PrayerType.ISHA, enabled = true, repeatMinutes = 5,
        timingMode = AlarmTimingMode.OFFSET_FROM_START, value = 0,
    )
    private val day = PrayerCalculationEngine.calculateDay(LocalDate.of(2029, 1, 10), settings)
    private val start = day.isha.toEpochMilli()

    private fun scheduled() = shadowOf(manager).scheduledAlarms.mapNotNull { alarm ->
        val pi = alarm.operation ?: return@mapNotNull null
        alarm.triggerAtMs to Intent(shadowOf(pi).savedIntent)
    }

    private fun repeats() = scheduled().filter { RepeatScheduler.isFollowUp(it.second) }
        .associate { (time, intent) -> RepeatSpec.from(intent)!!.key to time }

    @Test
    fun skipSurvivesReschedulingAndDirectBootWithoutChangingAnotherAlarmOrAthan() {
        val rules = listOf(rule, rule.copy(id = 45))
        val config = settings.copy(skippedAlarmDates = mapOf(rule.id to day.localDate))
        val now = day.isha.minusSeconds(60)
        ScheduleCoordinator.rescheduleWithState(context, settings, rules, now)
        val queued = scheduled().single { it.second.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L) == rule.id }.second
        ScheduleCoordinator.rescheduleWithState(context, config, rules, now, saveSnapshot = true)
        assertTrue(ScheduleCoordinator.isSkipped(context, queued))
        val saved = DirectBootSnapshotStore.load(context)!!
        assertEquals(config.skippedAlarmDates, saved.settings.skippedAlarmDates)
        ScheduleCoordinator.rescheduleWithState(context, saved.settings, saved.alarmRules, now)
        fun alarms(id: Long) = scheduled().filter { it.second.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L) == id }
        val tomorrow = PrayerCalculationEngine.calculateDay(day.localDate.plusDays(1), settings)
        assertEquals(tomorrow.isha.toEpochMilli(), alarms(44).single().first)
        assertEquals(start, alarms(45).single().first)
        assertTrue(scheduled().any { it.first == start && it.second.component?.className == AthanTriggerReceiver::class.java.name })
        ScheduleCoordinator.rescheduleWithState(context, settings, rules, now)
        assertEquals(start, alarms(44).single().first)
        assertFalse(ScheduleCoordinator.isSkipped(context, queued))
    }

    @Test
    fun snoozedOneTimeAlarmCanBeDismissedWithoutCancelingTomorrow() {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        NotificationChannelRegistry.ensureAll(context)
        val one = rule.copy(repeatMinutes = 0)
        val config = settings.copy(snoozeOptions = SnoozeOptions(true, true, 17), todayTheme = TodayTheme.ARCHITECTURE)
        ScheduleCoordinator.rescheduleWithState(context, config, listOf(one), day.isha.minusSeconds(1))
        val first = scheduled().single { it.first == start && RepeatSpec.from(it.second)?.isAlarm == true }.second
        val spec = RepeatSpec.from(first)!!
        val payload = ActiveAlarmPayload(first, spec)
        assertEquals(config.todayTheme, payload.theme)
        assertTrue(RepeatScheduler.onDelivery(context, first, start))
        assertTrue(repeats().isEmpty())
        assertTrue(ScheduleCoordinator.scheduleSnooze(context, payload, SnoozeKind.FINAL, start))
        val due = spec.endMillis - 17 * 60_000L
        assertEquals(mapOf(spec.key to due), repeats())
        ScheduleCoordinator.rescheduleWithState(context, config, listOf(one), day.isha.plusSeconds(1))
        val snoozed = scheduled().single { it.first == due }.second
        val nm = context.getSystemService(NotificationManager::class.java)
        val notice = nm.activeNotifications.single { it.tag == spec.key }.notification
        assertEquals(NotificationChannelRegistry.CHANNEL_SNOOZED, notice.channelId)
        assertTrue(notice.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        val action = shadowOf(notice.actions.single().actionIntent).savedIntent
        assertEquals(due, action.getLongExtra(SnoozeNotice.DEADLINE, -1L))
        AlarmActionReceiver().onReceive(context, action)
        assertTrue(repeats().isEmpty())
        assertFalse(RepeatScheduler.onDelivery(context, snoozed, due))
        assertTrue(nm.activeNotifications.none { it.tag == spec.key })
        assertTrue(scheduled().any { it.first > due && it.second.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L) == one.id })
    }

    @Test
    fun deniedNotificationsDoNotPreventSnoozingAndDisablingTheRuleCancelsTheSnooze() {
        shadowOf(context as android.app.Application).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val one = rule.copy(repeatMinutes = 0)
        ScheduleCoordinator.rescheduleWithState(context, settings, listOf(one), day.isha.minusSeconds(1))
        val first = scheduled().single { it.first == start && RepeatSpec.from(it.second)?.isAlarm == true }.second
        val spec = RepeatSpec.from(first)!!
        val payload = ActiveAlarmPayload(first, spec)
        assertTrue(ScheduleCoordinator.scheduleSnooze(context, payload, SnoozeKind.STANDARD, start))
        val due = start + 5 * 60_000L
        assertEquals(mapOf(spec.key to due), repeats())
        val snoozed = scheduled().single { it.first == due }.second
        assertTrue(RepeatScheduler.onDelivery(context, snoozed, due))
        assertTrue(repeats().isEmpty())
        assertTrue(ScheduleCoordinator.scheduleSnooze(context, payload, SnoozeKind.STANDARD, due))
        ScheduleCoordinator.rescheduleWithState(context, settings, listOf(one.copy(enabled = false)), day.isha.plusSeconds(301))
        assertTrue(repeats().isEmpty())
    }

    @Test
    fun superSnoozeReplacesPendingRepeatThenResumesItsOriginalInterval() {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        NotificationChannelRegistry.ensureAll(context)
        val config = settings.copy(snoozeOptions = SnoozeOptions(superEnabled = true))
        ScheduleCoordinator.rescheduleWithState(context, config, listOf(rule), day.isha.minusSeconds(1))
        val first = scheduled().single { it.first == start && RepeatSpec.from(it.second)?.isAlarm == true }.second
        val spec = RepeatSpec.from(first)!!
        assertTrue(RepeatScheduler.onDelivery(context, first, start))
        val payload = ActiveAlarmPayload(first, spec)
        assertTrue(ScheduleCoordinator.scheduleSnooze(context, payload, SnoozeKind.SUPER, start))
        val due = start + 10 * 60_000L
        assertEquals(mapOf(spec.key to due), repeats())
        val nm = context.getSystemService(NotificationManager::class.java)
        val action = nm.activeNotifications.single { it.tag == spec.key }.notification.actions.single()
        val ring = scheduled().single { it.first == due }.second
        assertEquals(5, ActiveAlarmPayload(ring, spec).snoozeMinutes)
        assertTrue(RepeatScheduler.onDelivery(context, ring, due))
        assertTrue(nm.activeNotifications.none { it.tag == spec.key })
        AlarmActionReceiver().onReceive(context, shadowOf(action.actionIntent).savedIntent)
        assertEquals(mapOf(spec.key to due + 5 * 60_000L), repeats())
        RepeatScheduler.acknowledge(context, spec.key)
        assertTrue(repeats().isEmpty())
    }

    @Test
    fun independentSeriesSurviveReschedulingAndAcknowledgeOnlyThisOccurrence() {
        val rules = listOf(rule, rule.copy(id = 45, repeatMinutes = 9))
        ScheduleCoordinator.rescheduleWithState(context, settings, rules, day.isha.minusSeconds(1))
        val first = scheduled().filter { it.first == start }.map { it.second }
        assertEquals(3, first.size)
        val specs = first.map { RepeatSpec.from(it)!! }
        val ordinary = first.single { !RepeatSpec.from(it)!!.isAlarm }
        assertFalse(ordinary.getBooleanExtra(AthanTriggerReceiver.EXTRA_PLAY_AUDIO, true))
        assertTrue(ordinary.getBooleanExtra(AthanTriggerReceiver.EXTRA_SYSTEM_SOUND, false))
        assertTrue(repeats().isEmpty())
        first.forEach { assertTrue(RepeatScheduler.onDelivery(context, it, start)) }
        val expected = specs.associate { it.key to start + it.minutes * 60_000L }
        assertEquals(expected, repeats())

        val justAfter = day.isha.plusSeconds(10)
        ScheduleCoordinator.rescheduleWithState(context, settings, rules, justAfter)
        assertEquals(expected, repeats())
        val alarm = specs.single { it.minutes == 5 }
        val stale = scheduled().single { it.first == start + 5 * 60_000 }.second
        RepeatScheduler.acknowledge(context, alarm.key)
        assertFalse(RepeatScheduler.onDelivery(context, stale, start + 5 * 60_000))
        ScheduleCoordinator.rescheduleWithState(context, settings, rules, justAfter)
        assertEquals(expected - alarm.key, repeats())
        assertTrue(scheduled().any { (_, intent) ->
            val next = RepeatSpec.from(intent)
            next != null && next.isAlarm && next.minutes == 5 && next.key != alarm.key
        })

        ScheduleCoordinator.rescheduleWithState(context, settings.copy(alarmsMasterEnabled = false), rules, justAfter)
        assertEquals(expected.filterKeys { it.startsWith("notification/") }, repeats())
        val off = settings.copy(prayerNotifications = settings.prayerNotifications.mapValues { it.value.copy(athanAlertEnabled = false) })
        ScheduleCoordinator.rescheduleWithState(context, off, rules, justAfter)
        assertTrue(repeats().isEmpty())
    }

    @Test
    fun snoozePostponesOneRepeatAndTheWindowEndsAfterMidnight() {
        ScheduleCoordinator.rescheduleWithState(context, settings, listOf(rule), day.isha.minusSeconds(1))
        val first = scheduled().first { it.first == start && RepeatSpec.from(it.second)?.isAlarm == true }.second
        val spec = RepeatSpec.from(first)!!
        assertTrue(RepeatScheduler.onDelivery(context, first, start))
        val beforeSnooze = scheduled().first { it.first == start + 5 * 60_000 }.second
        val later = start + 12 * 60_000
        assertTrue(RepeatScheduler.snooze(context, first, spec, later))
        assertFalse(RepeatScheduler.onDelivery(context, beforeSnooze, start + 5 * 60_000))
        assertEquals(mapOf(spec.key to later), repeats())
        val snoozed = scheduled().first { it.first == later }.second
        assertTrue(RepeatScheduler.onDelivery(context, snoozed, later))
        assertEquals(mapOf(spec.key to later + 5 * 60_000), repeats())
        val midnight = day.localDate.plusDays(1).atStartOfDay(day.zoneId).toInstant()
        val afterMidnight = midnight.toEpochMilli() + 5 * 60_000
        RepeatScheduler.snooze(context, first, spec, afterMidnight)
        ScheduleCoordinator.rescheduleWithState(context, settings, listOf(rule), midnight)
        assertEquals(mapOf(spec.key to afterMidnight), repeats())
        val late = scheduled().first { it.first == afterMidnight }.second
        assertFalse(RepeatScheduler.onDelivery(context, late, spec.endMillis))
        assertTrue(repeats().isEmpty())
    }

    @Test
    fun ordinaryNotificationIncludesActionThatStopsFutureDeliveries() {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val now = System.currentTimeMillis()
        val spec = RepeatSpec.notification(PrayerType.FAJR, Instant.ofEpochMilli(now), 3, Instant.ofEpochMilli(now + 900_000))
        val intent = Intent(context, AthanTriggerReceiver::class.java)
            .putExtra(AthanTriggerReceiver.EXTRA_PLAY_AUDIO, false)
            .putExtra(AthanTriggerReceiver.EXTRA_SYSTEM_SOUND, true)
            .putExtra(AthanTriggerReceiver.EXTRA_IS_TEST, true)
        RepeatScheduler.attach(intent, spec)
        AthanTriggerReceiver().onReceive(context, intent)
        val nm = context.getSystemService(NotificationManager::class.java)
        val notification = nm.activeNotifications.single { it.tag == spec.key }.notification
        assertEquals(NotificationChannelRegistry.CHANNEL_SYSTEM_ALERT, notification.channelId)
        assertEquals(1, repeats().size)
        val action = notification.actions.single()
        val ack = shadowOf(action.actionIntent).savedIntent
        assertEquals(AlarmActionReceiver.ACTION_ACKNOWLEDGE, ack.action)
        AlarmActionReceiver().onReceive(context, ack)
        assertTrue(repeats().isEmpty())
        assertTrue(nm.activeNotifications.none { it.tag == spec.key })
    }

    @Test
    fun selectingAProfileEnablesOnlyPrimaryAlarmsAndPreservesOtherSettings() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, MeeqatDatabase::class.java).build()
        try {
            val repo = AlarmRepository(db.alarmRuleDao())
            repo.seedDefaultsIfEmpty()
            val seeded = repo.getAllRules()
            assertEquals(5, seeded.size)
            assertEquals(AlarmProfile.PUNCTUAL, AlarmProfile.selected(seeded))
            assertTrue(seeded.all { !it.enabled && it.sound == null })
            val fajr = seeded.first().copy(enabled = true, sound = MeeqatSound.MEDINA_BREEZE,
                label = "Wake up", repeatMinutes = 7, weekdayMask = 62, vibrate = false)
            repo.upsert(fajr)
            val extra = fajr.copy(id = 0, value = -10, label = "Extra")
            repo.upsert(extra)
            repo.upsert(extra.copy(prayer = PrayerType.SUNRISE, value = 0))
            val before = repo.getAllRules()
            for (profile in listOf(AlarmProfile.BALANCED, AlarmProfile.DELAYED, AlarmProfile.PUNCTUAL)) {
                repo.applyProfile(profile)
                val after = repo.getAllRules()
                assertEquals(profile, AlarmProfile.selected(after))
                assertTrue(after.take(5).all { it.enabled })
                assertEquals(before.take(5).map(profile::applyTo) + before.drop(5), after)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun highlightedPresetEnablesFiveAlarmsAndUndoRestoresTheSwitches() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, MeeqatDatabase::class.java).build()
        try {
            val repo = AlarmRepository(db.alarmRuleDao())
            repo.seedDefaultsIfEmpty()
            repo.upsert(PrayerAlarmRule(prayer = PrayerType.SUNRISE))
            repo.upsert(PrayerAlarmRule(prayer = PrayerType.QIYAM))
            repo.upsert(PrayerAlarmRule(prayer = PrayerType.FAJR, value = -10))
            val original = repo.getAllRules()
            val changes = repo.applyProfile(AlarmProfile.PUNCTUAL)
            assertEquals(5, changes.size)
            assertEquals(PrayerType.obligatoryPrayers, repo.getAllRules().filter { it.enabled }.map { it.prayer })
            val scheduled = ScheduleCoordinator.rescheduleWithState(context, settings, repo.getAllRules(), day.fajr)
            assertEquals(5, scheduled.scheduledAlarmCount)
            assertTrue(repo.applyProfile(AlarmProfile.PUNCTUAL).isEmpty())
            assertTrue(repo.undoProfile(changes))
            assertEquals(original, repo.getAllRules())
        } finally {
            db.close()
        }
    }

    @Test
    fun defaultsSurviveReopeningAndIndividualEditsSurviveProfileChanges() = runBlocking {
        val weekdays = AlarmDefaults(62, 5)
        fun open() = Room.databaseBuilder(context, MeeqatDatabase::class.java, "alarm-defaults.db").build()
        val first = open()
        try {
            val repo = AlarmRepository(first.alarmRuleDao())
            repo.seedDefaultsIfEmpty()
            repo.upsert(rule.copy(id = 0L, prayer = PrayerType.QIYAM))
            repo.upsert(rule.copy(id = 0L, prayer = PrayerType.FAJR, value = -30))
            val before = repo.getAllRules()
            repo.applyDefaults(weekdays)
            assertEquals(before.map { it.copy(weekdayMask = 62, repeatMinutes = 5) }, repo.getAllRules())
        } finally {
            first.close()
        }
        val reopened = open()
        try {
            val repo = AlarmRepository(reopened.alarmRuleDao())
            val saved = reopened.alarmRuleDao().getDefaults()!!
            assertEquals(weekdays, saved)
            val sunrise = saved.newRule(PrayerType.SUNRISE)
            assertFalse(sunrise.enabled)
            assertEquals(5, sunrise.repeatMinutes)
            assertEquals(62, sunrise.weekdayMask)
            repo.upsert(sunrise)
            val fajr = repo.getAllRules().first()
            repo.upsert(fajr.copy(weekdayMask = 1, repeatMinutes = 17))
            repo.applyProfile(AlarmProfile.BALANCED)
            assertEquals(17, repo.getRule(fajr.id)!!.repeatMinutes)
            assertEquals(1, repo.getRule(fajr.id)!!.weekdayMask)
            assertTrue(repo.getAllRules().drop(1).all { it.repeatMinutes == 5 && it.weekdayMask == 62 })
            repo.applyDefaults(AlarmDefaults())
            assertTrue(repo.getAllRules().all { it.repeatMinutes == 0 && it.weekdayMask == WeekdayMask.ALL })
        } finally {
            reopened.close()
        }
    }

    @Test
    fun undoRestoresCustomTimesWithoutChangingOptionalAlarmsOrLaterSwitchEdits() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, MeeqatDatabase::class.java).build()
        try {
            val repo = AlarmRepository(db.alarmRuleDao())
            repo.seedDefaultsIfEmpty()
            val primary = repo.getAllRules().first()
            repo.upsert(primary.copy(value = -22, enabled = true))
            repo.upsert(rule.copy(id = 0, prayer = PrayerType.QIYAM, value = 0))
            val custom = repo.getAllRules()
            assertEquals(null, AlarmProfile.selected(custom))
            val first = repo.applyProfile(AlarmProfile.BALANCED)
            val second = repo.applyProfile(AlarmProfile.DELAYED)
            assertEquals(custom.last(), repo.getAllRules().last())
            repo.setEnabled(primary, false)
            assertTrue(repo.undoProfile(second))
            assertEquals(AlarmProfile.BALANCED, AlarmProfile.selected(repo.getAllRules()))
            assertTrue(repo.undoProfile(first))
            assertEquals(custom.map { if (it.id == primary.id) it.copy(enabled = false) else it }, repo.getAllRules())

            val stale = repo.applyProfile(AlarmProfile.PUNCTUAL)
            repo.upsert(primary.copy(value = 12))
            val edited = repo.getAllRules()
            assertFalse(repo.undoProfile(stale))
            assertEquals(edited, repo.getAllRules())
        } finally {
            db.close()
        }
    }

    @Test
    fun qiyamIsAnOptionalNativeAlarmWithoutAthanAndSurvivesDirectBoot() {
        val config = AppSettings()
        val now = day.lastThirdOfTheNight.minusSeconds(10)
        val qiyam = rule.copy(prayer = PrayerType.QIYAM)
        val off = ScheduleCoordinator.rescheduleWithState(context, config, emptyList(), now)
        assertEquals(0, off.scheduledAlarmCount)
        assertFalse(config.prayerNotifications.getValue(PrayerType.QIYAM).athanAlertEnabled)
        assertFalse(config.prayerNotifications.getValue(PrayerType.QIYAM).reminderEnabled)
        assertFalse(config.prayerNotifications.getValue(PrayerType.QIYAM).athanSoundEnabled)
        assertEquals(6, day.allOrdered().size)
        DirectBootSnapshotStore.save(context, config, listOf(qiyam))
        val snapshot = DirectBootSnapshotStore.load(context)!!
        assertEquals(qiyam, snapshot.alarmRules.single())
        val on = ScheduleCoordinator.rescheduleWithState(context, snapshot.settings, snapshot.alarmRules, now)
        assertEquals(1, on.scheduledAlarmCount)
        assertEquals(off.scheduledNotificationCount, on.scheduledNotificationCount)
        val intent = scheduled().single { it.first == day.lastThirdOfTheNight.toEpochMilli() }.second
        assertEquals("qiyam", intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_KEY))
        assertEquals("Qiyam", intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_NAME))
        val tomorrow = PrayerCalculationEngine.calculateDay(day.localDate.plusDays(1), config)
        assertEquals(tomorrow.fajr.toEpochMilli(), RepeatSpec.from(intent)!!.endMillis)
    }

    @Test
    fun scheduledAlarmsAndNotificationsUseSeparateDefaultsAndOverrides() {
        val config = AppSettings(
            notificationSound = MeeqatSound.HIJAZ_DAWN,
            alarmSound = MeeqatSound.BRASS_SANCTUARY,
            prayerNotifications = PrayerType.entries.associateWith { prayer ->
                PerPrayerNotificationConfig(soundOverride = MeeqatSound.MEDINA_BREEZE.takeIf { prayer == PrayerType.FAJR })
            },
        )
        val fajr = rule.copy(id = 1, prayer = PrayerType.FAJR, sound = MeeqatSound.SOFT_PULSE)
        val dhuhr = rule.copy(id = 2, prayer = PrayerType.DHUHR)
        fun verify(current: AppSettings, rules: List<PrayerAlarmRule>, prayerTime: Instant, alarm: MeeqatSound, alert: MeeqatSound) {
            ScheduleCoordinator.rescheduleWithState(context, current, rules, day.fajr.minusSeconds(60))
            val triggers = scheduled().filter { it.first == prayerTime.toEpochMilli() }.map { it.second }
            val ring = triggers.single { it.component?.className == AlarmTriggerReceiver::class.java.name }
            val notification = triggers.single { it.component?.className == AthanTriggerReceiver::class.java.name }
            assertEquals(alarm.storageKey, ring.getStringExtra(AlarmRingingService.EXTRA_SOUND_KEY))
            assertEquals(alert.storageKey, notification.getStringExtra(AthanTriggerReceiver.EXTRA_SOUND_KEY))
        }
        val rules = listOf(fajr, dhuhr)
        verify(config, rules, day.fajr, MeeqatSound.SOFT_PULSE, MeeqatSound.MEDINA_BREEZE)
        verify(config, rules, day.dhuhr, config.alarmSound, config.notificationSound)
        val changed = config.copy(alarmSound = MeeqatSound.CRESCENT_ECHO, notificationSound = MeeqatSound.ATHAN_AAQIB)
        verify(changed, rules, day.fajr, MeeqatSound.SOFT_PULSE, MeeqatSound.MEDINA_BREEZE)
        verify(changed, rules, day.dhuhr, changed.alarmSound, changed.notificationSound)
        verify(changed.copy(prayerNotifications = emptyMap()), listOf(fajr.copy(sound = null)), day.fajr,
            changed.alarmSound, changed.notificationSound)
    }

    @Test
    fun databaseMigrationPreservesExistingAlarmsAndDefaultsRepeatsToOff() = runBlocking {
        val name = "migration-test.db"
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("""CREATE TABLE alarm_rules (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, prayerKey TEXT NOT NULL, enabled INTEGER NOT NULL,
                timingModeKey TEXT NOT NULL, value INTEGER NOT NULL, weekdayMask INTEGER NOT NULL,
                soundKey TEXT NOT NULL, vibrate INTEGER NOT NULL, crescendo INTEGER NOT NULL,
                snoozeMinutes INTEGER NOT NULL, label TEXT NOT NULL)""")
            db.execSQL("INSERT INTO alarm_rules VALUES (44, 'isha', 1, 'offset_from_start', 0, 127, 'fajr_horizon', 1, 1, 5, 'Evening')")
            db.version = 1
        }
        val db = Room.databaseBuilder(context, MeeqatDatabase::class.java, name)
            .addMigrations(
                MeeqatDatabase.MIGRATION_1_2,
                MeeqatDatabase.MIGRATION_2_3,
                MeeqatDatabase.MIGRATION_3_4,
                MeeqatDatabase.MIGRATION_4_5,
            ).build()
        try {
            val repo = AlarmRepository(db.alarmRuleDao())
            val saved = repo.getRule(44)!!
            assertEquals("Evening", saved.label)
            assertTrue(saved.enabled)
            assertEquals(0, saved.repeatMinutes)
            assertEquals(null, saved.sound)
            repo.upsert(saved.copy(repeatMinutes = 11))
            assertEquals(11, repo.getRule(44)!!.repeatMinutes)
        } finally {
            db.close()
        }
    }

    @Test
    fun preferencesAndDirectBootPreserveBothIntervals() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) {
            context.cacheDir.resolve("repeats.preferences_pb")
        })
        val customized = settings.copy(alarmSound = MeeqatSound.MEDINA_BREEZE, notificationSound = MeeqatSound.HIJAZ_DAWN,
            snoozeOptions = SnoozeOptions(true, true, 23), skippedAlarmDates = mapOf(rule.id to day.localDate),
            todayTheme = TodayTheme.ARCHITECTURE, alarmBackground = AlarmBackground.SKY, alarmSky = "aurora-hd.webp")
        repo.save(customized)
        val current = repo.getCurrent()
        assertEquals(customized, current)
        DirectBootSnapshotStore.save(context, current, listOf(rule))
        val snapshot = DirectBootSnapshotStore.load(context)
        assertNotNull(snapshot)
        assertEquals(settings.prayerNotifications, snapshot!!.settings.prayerNotifications)
        assertEquals(customized.alarmSound, snapshot.settings.alarmSound)
        assertEquals(customized.skippedAlarmDates, snapshot.settings.skippedAlarmDates)
        assertEquals(customized.snoozeOptions, snapshot.settings.snoozeOptions)
        assertEquals(customized.todayTheme, snapshot.settings.todayTheme)
        assertEquals(customized.alarmBackground, snapshot.settings.alarmBackground)
        assertEquals(customized.alarmSky, snapshot.settings.alarmSky)
        assertEquals(customized.notificationSound, snapshot.settings.notificationSound)
        assertEquals(rule, snapshot.alarmRules.single())
    }
}
