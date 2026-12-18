package com.meeqat.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.db.AlarmRepository
import com.meeqat.app.data.db.MeeqatDatabase
import com.meeqat.app.data.prefs.DirectBootSnapshotStore
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.*
import com.meeqat.app.domain.model.PrayerType.*
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TravelerModeTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val store by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { context.cacheDir.resolve("traveler.preferences_pb") }
    }
    private val home = LocationConfig("Home", 0.0, 0.0, "UTC", false, "GH")
    private fun north(meters: Double) = home.copy(name = "Away", latitude = Math.toDegrees(meters / 6371000.0))
    private val defaults = AlarmDefaults(weekdayMask = 62, repeatMinutes = 10)
    private fun rule(prayer: PrayerType) = defaults.newRule(prayer).copy(id = prayer.index + 1L)

    @After fun close() = scope.cancel()

    @Test fun exactlyEightyKilometersSuggestsButNeverEnablesAndBypassesTheGpsMovementFilter() {
        val initial = AppSettings().withPrayerLocation(home)
        val near = initial.withPrayerLocation(north(79_999.0))
        assertFalse(near.suggestTravelerMode)
        assertFalse(near.shouldRefreshLocation(north(79_990.0)))
        assertTrue(near.shouldRefreshLocation(north(80_000.0)))
        val at = near.withPrayerLocation(north(80_000.0))
        assertTrue(at.suggestTravelerMode)
        assertTrue(at.shouldRefreshLocation(near.location))
        assertFalse(at.travelerMode)
        assertFalse(at.copy(travelerMode = true).suggestTravelerMode)
        assertTrue(at.copy(travelerMode = true).withPrayerLocation(home).travelerMode)
        assertFalse(initial.copy(homeBase = null).suggestTravelerMode)
    }

    @Test fun homeIsFixedAcrossLocationChangesAndSuggestionResetsAfterReturning() = runBlocking {
        val repo = SettingsRepository(store)
        assertTrue(repo.getCurrent().needsLocationSetup)
        repo.update { it.copy(needsLocationSetup = false) }
        assertNull(repo.getCurrent().homeBase)
        repo.update { it.withPrayerLocation(home.copy(useCurrentLocation = true)) }
        val first = repo.update { it.withPrayerLocation(north(93_000.0)) }
        assertEquals(home, first.homeBase)
        assertTrue(first.suggestTravelerMode)
        repo.update { it.copy(travelPromptSeen = true) }
        val reopened = SettingsRepository(store)
        assertFalse(reopened.getCurrent().suggestTravelerMode)
        assertFalse(reopened.update { it.withPrayerLocation(north(120_000.0)) }.suggestTravelerMode)
        reopened.update { it.withPrayerLocation(north(50_000.0)) }
        assertTrue(reopened.update { it.withPrayerLocation(north(110_000.0)) }.suggestTravelerMode)
        val changed = reopened.update { it.withHomeBase(north(112_000.0)) }
        assertEquals(north(110_000.0), changed.location)
        assertEquals(north(112_000.0), changed.homeBase)
        assertFalse(changed.suggestTravelerMode)
        reopened.update { it.copy(travelerMode = true) }
        assertTrue(SettingsRepository(store).getCurrent().travelerMode)
    }

    @Test fun upgradeUsesThePreviouslySavedCityBeforeTheFirstGpsUpdate() = runBlocking {
        store.edit {
            it[stringPreferencesKey("loc_name")] = home.name
            it[doublePreferencesKey("loc_lat")] = home.latitude
            it[doublePreferencesKey("loc_lon")] = home.longitude
            it[stringPreferencesKey("loc_tz")] = home.timeZoneId
        }
        val repo = SettingsRepository(store)
        val first = repo.update { it.withPrayerLocation(north(100_000.0)) }
        assertEquals(home.name, first.homeBase?.name)
        assertTrue(first.suggestTravelerMode)
        assertFalse(first.travelerMode)
    }

    @Test fun blankTargetsBorrowAllSettingsAndKeepTheirOwnIds() {
        val earlier = rule(DHUHR).copy(enabled = true, timingMode = AlarmTimingMode.PERCENT_ELAPSED,
            value = 73, weekdayMask = 22, sound = MeeqatSound.FAJR_HORIZON, vibrate = false,
            crescendo = false, snoozeMinutes = 12, label = "Midday", repeatMinutes = 26)
        val evening = rule(MAGHRIB).copy(value = 44, repeatMinutes = 6)
        val saved = listOf(earlier, rule(ASR), evening, rule(ISHA))
        val effective = TravelerAlarms.effective(saved, defaults, true)
        assertEquals(earlier.copy(enabled = false), effective[0])
        assertEquals(earlier.copy(prayer = ASR, id = rule(ASR).id), effective[1])
        assertFalse(effective[2].enabled)
        assertEquals(evening.copy(prayer = ISHA, id = rule(ISHA).id, enabled = true), effective[3])
        assertSame(saved, TravelerAlarms.effective(saved, defaults, false))
        assertFalse(saved[1].enabled)
        assertTrue(saved[0].enabled)
    }

    @Test fun customTargetsOtherPrayersAndExtraAlarmsKeepTheirSchedules() {
        val custom = rule(ASR).copy(value = 46, repeatMinutes = 13)
        val saved = listOf(rule(FAJR).copy(enabled = true), rule(SUNRISE), rule(QIYAM),
            rule(DHUHR).copy(enabled = true), rule(MAGHRIB).copy(enabled = true),
            custom, rule(ISHA).copy(label = "custom"), rule(DHUHR).copy(id = 42, enabled = true),
            rule(ASR).copy(id = 43), rule(ISHA).copy(id = 44, enabled = true))
        val result = TravelerAlarms.effective(saved, defaults, true)
        assertEquals(saved.take(3), result.take(3))
        assertEquals(custom.copy(enabled = true), result[5])
        assertEquals(saved[6].copy(enabled = true), result[6])
        assertTrue(result.filter { it.prayer in setOf(DHUHR, MAGHRIB) }.none { it.enabled })
        assertEquals(saved.takeLast(2), result.takeLast(2))
    }

    @Test fun partialDatabaseGetsRealTargetIdsAndRegularRulesRemainUnchanged() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, MeeqatDatabase::class.java).build()
        try {
            val repo = AlarmRepository(db.alarmRuleDao())
            repo.applyDefaults(defaults)
            repo.upsert(rule(DHUHR).copy(id = 0, value = 31, enabled = true))
            repo.ensureTravelerTargets()
            repo.ensureTravelerTargets()
            val rules = repo.getAllRules()
            assertEquals(3, rules.size)
            assertTrue(rules.all { it.id > 0 })
            val active = TravelerAlarms.effective(rules, repo.getDefaults(), true)
            assertEquals(setOf(ASR, ISHA), active.filter { it.enabled }.map { it.prayer }.toSet())
            assertEquals(31, active.single { it.prayer == ASR }.value)
            assertEquals(rules, repo.getAllRules())
        } finally {
            db.close()
        }
    }

    @Test fun deviceAlarmsAndRebootUseTheSameRulesAndMasterPauseWins() {
        val now = Instant.parse("2026-12-17T01:00:00Z")
        val settings = AppSettings(travelerMode = true, homeBase = home)
        val rules = PrayerType.obligatoryPrayers.map { rule(it).copy(enabled = it == DHUHR || it == MAGHRIB) }
        val summary = ScheduleCoordinator.rescheduleWithState(context, settings, rules, now, defaults, saveSnapshot = true)
        val boot = requireNotNull(DirectBootSnapshotStore.load(context))
        assertEquals(2, summary.scheduledAlarmCount)
        assertEquals(listOf(ASR, ISHA), boot.alarmRules.filter { it.enabled }.map { it.prayer })
        assertNull(boot.settings.homeBase)
        val restored = ScheduleCoordinator.rescheduleWithState(context, boot.settings, boot.alarmRules, now)
        assertEquals(summary.scheduledAlarmCount, restored.scheduledAlarmCount)
        val regular = ScheduleCoordinator.rescheduleWithState(context, settings.copy(travelerMode = false), rules, now)
        assertEquals(regular.scheduledNotificationCount, summary.scheduledNotificationCount)
        val paused = ScheduleCoordinator.rescheduleWithState(context, settings.copy(alarmsMasterEnabled = false), rules, now)
        assertEquals(0, paused.scheduledAlarmCount)
    }
}
