package com.meeqat.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.db.AlarmRepository
import com.meeqat.app.data.db.MeeqatDatabase
import com.meeqat.app.data.prefs.DirectBootSnapshotStore
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmPlaybackPlan
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.platform.alarm.ActiveAlarmPayload
import com.meeqat.app.platform.alarm.AlarmRingingService
import com.meeqat.app.platform.alarm.AlarmTriggerReceiver
import com.meeqat.app.platform.alarm.RepeatScheduler
import com.meeqat.app.platform.alarm.RepeatSpec
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import com.meeqat.app.platform.audio.AudioDuration
import com.meeqat.app.ui.screens.AlarmSoundPicker
import com.meeqat.app.ui.theme.MeeqatTheme
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-xxhdpi")
class AlarmPlaybackDurationTest {

    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun stopServiceIfRunning() {
        AlarmRingingService.stopActive(context)
    }

    @Test
    fun shortClipsRepeatInCompleteCyclesWithoutMidwayCutoff() {
        // Default is 1 minute (60s). A 7-second clip must repeat 9 times = 63 seconds.
        assertEquals(AlarmPlaybackDuration.Timed(60), AlarmPlaybackDuration.DEFAULT)
        val sevenSec = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.DEFAULT, 7_000L)
        assertNull(sevenSec.clipRange)
        assertEquals(9, sevenSec.repeatCount)
        assertEquals(63_000L, sevenSec.expectedTotalMs)

        // Check all short bundled & custom 2–10s clips against 60s and 90s targets.
        val shortLengthsMs = listOf(2_000L, 3_500L, 4_000L, 4_500L, 6_000L, 7_000L, 7_500L, 8_000L, 9_000L, 10_000L)
        for (targetSec in listOf(30, 60, 90, 120)) {
            val targetMs = targetSec * 1_000L
            for (len in shortLengthsMs) {
                val plan = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.Timed(targetSec), len)
                assertNull("Short clip $len ms must not be sliced", plan.clipRange)
                val count = requireNotNull(plan.repeatCount)
                assertEquals(count.toLong() * len, plan.expectedTotalMs)
                assertTrue("Total ${plan.expectedTotalMs} must be >= $targetMs", plan.expectedTotalMs >= targetMs)
                assertTrue("Previous cycle must be < $targetMs", (count - 1L) * len < targetMs)
            }
        }
    }

    @Test
    fun longClipsSupportTimedCutoffFullPlaybackAndTrimmedClips() {
        val classicMs = 154_100L
        val aaqibMs = 86_600L

        // Timed 1 min on long Athan stops cleanly at 60s via ClipRange.
        val timedClassic = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.Timed(60), classicMs)
        assertEquals(ClipRange(0L, 60_000L), timedClassic.clipRange)
        assertEquals(1, timedClassic.repeatCount)
        assertEquals(60_000L, timedClassic.expectedTotalMs)

        // Full clip plays the entire Athan once without cutting at 30s or 60s.
        val fullClassic = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.Full, classicMs)
        assertNull(fullClassic.clipRange)
        assertEquals(1, fullClassic.repeatCount)
        assertEquals(classicMs, fullClassic.expectedTotalMs)

        val fullAaqib = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.Full, aaqibMs)
        assertNull(fullAaqib.clipRange)
        assertEquals(1, fullAaqib.repeatCount)
        assertEquals(aaqibMs, fullAaqib.expectedTotalMs)

        // Full paired with a short 7s clip still loops complete cycles to reach at least 1 minute.
        val fullShort = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.Full, 7_000L)
        assertNull(fullShort.clipRange)
        assertEquals(9, fullShort.repeatCount)
        assertEquals(63_000L, fullShort.expectedTotalMs)

        // Custom trimmed clip plays exact bounds once by default.
        val trimmed = AlarmPlaybackDuration.Custom(MeeqatSound.ATHAN_CLASSIC, ClipRange(5_000L, 48_500L))
        val trimmedPlan = AlarmPlaybackPlan.resolve(trimmed, classicMs)
        assertEquals(ClipRange(5_000L, 48_500L), trimmedPlan.clipRange)
        assertEquals(1, trimmedPlan.repeatCount)
        assertEquals(43_500L, trimmedPlan.expectedTotalMs)

        // Custom short trimmed clip with loopToSeconds repeats complete cycles of the trimmed range.
        val loopedTrim = AlarmPlaybackDuration.Custom(
            MeeqatSound.CUSTOM_IMPORTED, ClipRange(10_000L, 17_000L), loopToSeconds = 60,
        )
        val loopedPlan = AlarmPlaybackPlan.resolve(loopedTrim, 120_000L)
        assertEquals(ClipRange(10_000L, 17_000L), loopedPlan.clipRange)
        assertEquals(9, loopedPlan.repeatCount)
        assertEquals(63_000L, loopedPlan.expectedTotalMs)

        // Out-of-bounds clip range is clamped safely to source duration.
        val clamped = AlarmPlaybackPlan.resolve(trimmed, 20_000L)
        assertEquals(ClipRange(5_000L, 20_000L), clamped.clipRange)
        assertEquals(15_000L, clamped.expectedTotalMs)

        // Unknown source duration (e.g. system ringtone) degrades safely.
        val unknownTimed = AlarmPlaybackPlan.resolve(AlarmPlaybackDuration.Timed(90), null)
        assertNull(unknownTimed.clipRange)
        assertNull(unknownTimed.repeatCount)
        assertEquals(90_000L, unknownTimed.expectedTotalMs)
    }

    @Test
    fun storageKeysValidateSafelyAndSoundCompatibilityIsEnforced() {
        val cases = listOf(
            AlarmPlaybackDuration.Timed(15),
            AlarmPlaybackDuration.Timed(60),
            AlarmPlaybackDuration.Timed(600),
            AlarmPlaybackDuration.Full,
            AlarmPlaybackDuration.Custom(MeeqatSound.ATHAN_CLASSIC, ClipRange(0L, 45_000L)),
            AlarmPlaybackDuration.Custom(MeeqatSound.CUSTOM_IMPORTED, ClipRange(1_200L, 8_200L), loopToSeconds = 90),
        )
        for (item in cases) {
            assertEquals(item, AlarmPlaybackDuration.fromStorageKey(item.storageKey))
        }

        val invalid = listOf(
            null, "", "bad", "timed|0", "timed|14", "timed|601", "timed|abc",
            "clip|athan_classic|-1|10", "clip|athan_classic|50|50", "clip|system_default|0|1000",
            "clip|athan_classic|0|5000|bad|60", "clip|athan_classic|0|5000|loop|5",
        )
        invalid.forEach { assertEquals(AlarmPlaybackDuration.DEFAULT, AlarmPlaybackDuration.fromStorageKey(it)) }
        assertNull(AlarmPlaybackDuration.overrideFromStorageKey(""))
        assertNull(AlarmPlaybackDuration.overrideFromStorageKey(null))

        val customClassic = AlarmPlaybackDuration.Custom(MeeqatSound.ATHAN_CLASSIC, ClipRange(0L, 45_000L))
        assertEquals(customClassic, customClassic.forSound(MeeqatSound.ATHAN_CLASSIC))
        assertEquals(AlarmPlaybackDuration.DEFAULT, customClassic.forSound(MeeqatSound.FAJR_HORIZON))
        assertEquals(AlarmPlaybackDuration.DEFAULT, customClassic.forSound(MeeqatSound.SYSTEM_DEFAULT))
        assertEquals(AlarmPlaybackDuration.DEFAULT, AlarmPlaybackDuration.Full.forSound(MeeqatSound.SYSTEM_DEFAULT))
        assertEquals(AlarmPlaybackDuration.Timed(120), AlarmPlaybackDuration.Timed(120).forSound(MeeqatSound.SYSTEM_DEFAULT))

        // Per-alarm Full override inheriting global SYSTEM_DEFAULT falls back to global Timed duration (not hardcoded 1 min).
        val sysSettings = AppSettings(
            alarmSound = MeeqatSound.SYSTEM_DEFAULT,
            alarmPlaybackDuration = AlarmPlaybackDuration.Timed(180),
        )
        val ruleWithFull = PrayerAlarmRule(prayer = PrayerType.FAJR, sound = null, playbackDuration = AlarmPlaybackDuration.Full)
        assertEquals(AlarmPlaybackDuration.Timed(180), sysSettings.alarmPlaybackFor(ruleWithFull))
    }

    @Test
    fun alarmDurationPersistsAcrossDataStoreRoomMigrationAndDirectBoot() = runBlocking {
        val trim = AlarmPlaybackDuration.Custom(MeeqatSound.ATHAN_CLASSIC, ClipRange(1_000L, 46_000L))
        val customImportTrim = AlarmPlaybackDuration.Custom(MeeqatSound.CUSTOM_IMPORTED, ClipRange(0L, 5_000L), loopToSeconds = 60)
        val settings = AppSettings(
            alarmSound = MeeqatSound.ATHAN_CLASSIC,
            alarmPlaybackDuration = AlarmPlaybackDuration.Full,
        )
        val ruleFajr = PrayerAlarmRule(
            id = 10L, prayer = PrayerType.FAJR, enabled = true,
            sound = MeeqatSound.ATHAN_CLASSIC, playbackDuration = trim,
        )
        val ruleDhuhr = PrayerAlarmRule(
            id = 11L, prayer = PrayerType.DHUHR, enabled = true,
            sound = MeeqatSound.CUSTOM_IMPORTED, playbackDuration = customImportTrim,
        )

        val scope = CoroutineScope(Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) {
                context.cacheDir.resolve("alarm-duration.preferences_pb")
            }
            SettingsRepository(store).save(settings)
            val savedSettings = SettingsRepository(store).getCurrent()
            assertEquals(AlarmPlaybackDuration.Full, savedSettings.alarmPlaybackDuration)

            DirectBootSnapshotStore.save(context, savedSettings, listOf(ruleFajr, ruleDhuhr))
            val snap = requireNotNull(DirectBootSnapshotStore.load(context))
            assertEquals(AlarmPlaybackDuration.Full, snap.settings.alarmPlaybackDuration)
            assertEquals(trim, snap.alarmRules[0].playbackDuration)
            assertEquals(customImportTrim, snap.alarmRules[1].playbackDuration)
        } finally {
            scope.cancel()
        }

        // Verify v4 -> v5 Room migration preserves rules and clearCustomImportedClips only clears custom_imported.
        val dbName = "migration-v4-v5-test.db"
        context.deleteDatabase(dbName)
        context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("""CREATE TABLE alarm_rules (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, prayerKey TEXT NOT NULL, enabled INTEGER NOT NULL,
                timingModeKey TEXT NOT NULL, value INTEGER NOT NULL, weekdayMask INTEGER NOT NULL,
                soundKey TEXT NOT NULL, vibrate INTEGER NOT NULL, crescendo INTEGER NOT NULL,
                snoozeMinutes INTEGER NOT NULL, label TEXT NOT NULL, repeatMinutes INTEGER NOT NULL DEFAULT 0)""")
            db.execSQL("CREATE TABLE alarm_defaults (id INTEGER NOT NULL PRIMARY KEY, weekdayMask INTEGER NOT NULL, repeatMinutes INTEGER NOT NULL)")
            db.execSQL("INSERT INTO alarm_rules VALUES (1, 'fajr', 1, 'offset_from_start', 0, 127, 'athan_classic', 1, 1, 5, 'Dawn', 5)")
            db.version = 4
        }
        val db = Room.databaseBuilder(context, MeeqatDatabase::class.java, dbName)
            .addMigrations(MeeqatDatabase.MIGRATION_4_5).build()
        try {
            val repo = AlarmRepository(db.alarmRuleDao())
            val migrated = requireNotNull(repo.getRule(1))
            assertNull(migrated.playbackDuration)
            repo.upsert(migrated.copy(playbackDuration = trim))
            val customId = repo.upsert(ruleDhuhr.copy(id = 0L))
            assertEquals(trim, repo.getRule(1)?.playbackDuration)
            assertEquals(customImportTrim, repo.getRule(customId)?.playbackDuration)

            repo.clearCustomImportedClips()
            assertEquals(trim, repo.getRule(1)?.playbackDuration)
            assertNull(repo.getRule(customId)?.playbackDuration)
        } finally {
            db.close()
        }
    }

    @Test
    fun schedulerAttachesAlarmPlaybackDurationAndRepeatQuietGapPreventsCutoff() {
        val now = Instant.parse("2027-06-10T01:00:00Z")
        val trim = AlarmPlaybackDuration.Custom(MeeqatSound.ATHAN_CLASSIC, ClipRange(0L, 48_000L))
        val settings = AppSettings(
            alarmSound = MeeqatSound.ATHAN_CLASSIC,
            alarmPlaybackDuration = AlarmPlaybackDuration.Full,
        )
        val rules = listOf(
            PrayerAlarmRule(id = 1, prayer = PrayerType.FAJR, enabled = true, repeatMinutes = 2),
            PrayerAlarmRule(
                id = 2, prayer = PrayerType.DHUHR, enabled = true,
                sound = MeeqatSound.ATHAN_CLASSIC, playbackDuration = trim,
            ),
            PrayerAlarmRule(
                id = 3, prayer = PrayerType.ASR, enabled = true,
                sound = MeeqatSound.CRESCENT_ECHO, playbackDuration = AlarmPlaybackDuration.Timed(60),
                repeatMinutes = 1,
            ),
        )

        val am = context.getSystemService(AlarmManager::class.java)
        ScheduleCoordinator.rescheduleWithState(context, settings, rules, now)
        val alarms = shadowOf(am).scheduledAlarms.mapNotNull { a ->
            val intent = a.operation?.let { Intent(shadowOf(it).savedIntent) } ?: return@mapNotNull null
            if (intent.component?.className != AlarmTriggerReceiver::class.java.name) return@mapNotNull null
            a.triggerAtMs to intent
        }

        val fajrIntent = alarms.single { it.second.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L) == 1L }
        val dhuhrIntent = alarms.single { it.second.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L) == 2L }
        val asrIntent = alarms.single { it.second.getLongExtra(AlarmRingingService.EXTRA_RULE_ID, 0L) == 3L }

        assertEquals(AlarmPlaybackDuration.Full.storageKey, fajrIntent.second.getStringExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY))
        assertEquals(trim.storageKey, dhuhrIntent.second.getStringExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY))
        assertEquals(AlarmPlaybackDuration.Timed(60).storageKey, asrIntent.second.getStringExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY))

        // Test alarm also inherits default alarm playback duration.
        ScheduleCoordinator.scheduleTestAlarmIn5Seconds(context, settings)
        val testIntent = shadowOf(am).scheduledAlarms.mapNotNull { a ->
            a.operation?.let { Intent(shadowOf(it).savedIntent) }
        }.single { it.getBooleanExtra(AlarmRingingService.EXTRA_IS_TEST, false) }
        assertEquals(AlarmPlaybackDuration.Full.storageKey, testIntent.getStringExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY))

        // Repeat overlap guard: 2-min repeat on Full Athan Classic (154.1s) must be deferred past ringEnd!
        val fajrStart = fajrIntent.first
        val fajrSpec = requireNotNull(RepeatSpec.from(fajrIntent.second))
        assertTrue(RepeatScheduler.onDelivery(context, fajrIntent.second, fajrStart))
        RepeatScheduler.ensureQuietGapAfter(context, fajrIntent.second, fajrSpec, fajrStart + 154_100L)
        val deferredFajr = shadowOf(am).scheduledAlarms.mapNotNull { a ->
            val i = a.operation?.let { Intent(shadowOf(it).savedIntent) } ?: return@mapNotNull null
            if (RepeatScheduler.isFollowUp(i) && RepeatSpec.from(i)?.key == fajrSpec.key) a.triggerAtMs else null
        }.last()
        assertEquals(fajrStart + 154_100L + 120_000L, deferredFajr)

        // Repeat overlap guard: 1-min repeat on 7s x 9 (63s) must be deferred past 63s!
        val asrStart = asrIntent.first
        val asrSpec = requireNotNull(RepeatSpec.from(asrIntent.second))
        assertTrue(RepeatScheduler.onDelivery(context, asrIntent.second, asrStart))
        RepeatScheduler.ensureQuietGapAfter(context, asrIntent.second, asrSpec, asrStart + 63_000L)
        val deferredAsr = shadowOf(am).scheduledAlarms.mapNotNull { a ->
            val i = a.operation?.let { Intent(shadowOf(it).savedIntent) } ?: return@mapNotNull null
            if (RepeatScheduler.isFollowUp(i) && RepeatSpec.from(i)?.key == asrSpec.key) a.triggerAtMs else null
        }.last()
        assertEquals(asrStart + 63_000L + 60_000L, deferredAsr)

        // When repeat interval is 5 min (300s) and ring is 154.1s, existing schedule stays untouched!
        val fiveMinSpec = RepeatSpec.alarm(99L, Instant.ofEpochMilli(fajrStart), 5, Instant.ofEpochMilli(fajrStart + 3_600_000L))
        val fiveMinIntent = Intent(fajrIntent.second).also { fiveMinSpec.putInto(it) }
        assertTrue(RepeatScheduler.onDelivery(context, fiveMinIntent, fajrStart))
        RepeatScheduler.ensureQuietGapAfter(context, fiveMinIntent, fiveMinSpec, fajrStart + 154_100L)
        val untouchedDue = shadowOf(am).scheduledAlarms.mapNotNull { a ->
            val i = a.operation?.let { Intent(shadowOf(it).savedIntent) } ?: return@mapNotNull null
            if (RepeatScheduler.isFollowUp(i) && RepeatSpec.from(i)?.key == fiveMinSpec.key) a.triggerAtMs else null
        }.last()
        assertEquals(fajrStart + 300_000L, untouchedDue)
    }

    @Test
    fun alarmRingingServiceResolvesFullAthanAndWholeCycleShortLoopPlans() {
        assertEquals(154_100L, AudioDuration.readMs(context, MeeqatSound.ATHAN_CLASSIC, null))
        assertEquals(7_000L, AudioDuration.readMs(context, MeeqatSound.CRESCENT_ECHO, null))

        val now = System.currentTimeMillis()
        val classicIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_START
            RepeatSpec.alarm(7L, Instant.ofEpochMilli(now), 5, Instant.ofEpochMilli(now + 3_600_000L)).putInto(this)
            putExtra(AlarmRingingService.EXTRA_RULE_ID, 7L)
            putExtra(AlarmRingingService.EXTRA_PRAYER_KEY, PrayerType.FAJR.storageKey)
            putExtra(AlarmRingingService.EXTRA_PRAYER_NAME, "Fajr")
            putExtra(AlarmRingingService.EXTRA_SOUND_KEY, MeeqatSound.ATHAN_CLASSIC.storageKey)
            putExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY, AlarmPlaybackDuration.Full.storageKey)
            putExtra(AlarmRingingService.EXTRA_VIBRATE, false)
            putExtra(AlarmRingingService.EXTRA_CRESCENDO, false)
        }
        val controller = Robolectric.buildService(AlarmRingingService::class.java).create()
        controller.get().onStartCommand(classicIntent, 0, 1)
        assertTrue(AlarmRingingService.isRinging.value)
        val classicPlan = requireNotNull(AlarmRingingService.activePlaybackPlan.value)
        assertEquals(1, classicPlan.repeatCount)
        assertNull(classicPlan.clipRange)
        assertEquals(154_100L, classicPlan.expectedTotalMs)

        // Overlapping repeat for the same occurrence must not overwrite or stop the active ring.
        val dupFollowUp = Intent(classicIntent).putExtra("repeat_due", now + 60_000L)
        controller.get().onStartCommand(dupFollowUp, 0, 2)
        assertEquals(classicPlan, AlarmRingingService.activePlaybackPlan.value)

        AlarmRingingService.stopActive(context)
        assertFalse(AlarmRingingService.isRinging.value)
        assertNull(AlarmRingingService.activePlaybackPlan.value)

        // Short 7s Crescent Echo with default 1 min target -> 9 full plays = 63s.
        val shortIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_START
            RepeatSpec.alarm(8L, Instant.ofEpochMilli(now), 5, Instant.ofEpochMilli(now + 3_600_000L)).putInto(this)
            putExtra(AlarmRingingService.EXTRA_RULE_ID, 8L)
            putExtra(AlarmRingingService.EXTRA_PRAYER_KEY, PrayerType.ASR.storageKey)
            putExtra(AlarmRingingService.EXTRA_PRAYER_NAME, "Asr")
            putExtra(AlarmRingingService.EXTRA_SOUND_KEY, MeeqatSound.CRESCENT_ECHO.storageKey)
            putExtra(AlarmRingingService.EXTRA_PLAYBACK_DURATION_KEY, AlarmPlaybackDuration.DEFAULT.storageKey)
            putExtra(AlarmRingingService.EXTRA_VIBRATE, false)
            putExtra(AlarmRingingService.EXTRA_CRESCENDO, false)
        }
        controller.get().onStartCommand(shortIntent, 0, 3)
        val shortPlan = requireNotNull(AlarmRingingService.activePlaybackPlan.value)
        assertEquals(9, shortPlan.repeatCount)
        assertNull(shortPlan.clipRange)
        assertEquals(63_000L, shortPlan.expectedTotalMs)
        controller.destroy()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun alarmSoundPickerShowsLiveLoopMathFullClipAndWaveformTrimmer() {
        var saved: Pair<MeeqatSound?, AlarmPlaybackDuration?>? = null
        compose.setContent {
            MeeqatTheme {
                AlarmSoundPicker(
                    settings = AppSettings(
                        alarmSound = MeeqatSound.CRESCENT_ECHO,
                        alarmPlaybackDuration = AlarmPlaybackDuration.DEFAULT,
                    ),
                    selected = MeeqatSound.CRESCENT_ECHO,
                    playback = AlarmPlaybackDuration.DEFAULT,
                ) { sound, duration ->
                    saved = sound to duration
                }
            }
        }
        fun inDialog(label: String, substring: Boolean = false) =
            compose.onNode(hasText(label, substring = substring) and hasAnyAncestor(isDialog()))

        compose.onNodeWithText("Alarm sound").performClick()
        inDialog("Ring duration").assertIsDisplayed()
        // Crescent Echo (7s) at default 1 min shows 9 full plays (1:03).
        inDialog("Repeats 9× in full (1:03)").assertIsDisplayed()

        // Stepping +15s changes duration to 1:15 (75s -> 11 x 7s = 77s = 1:17).
        compose.onNode(hasContentDescription("Increase") and hasAnyAncestor(isDialog())).performClick()
        compose.onAllNodes(hasText("1:15") and hasAnyAncestor(isDialog())).onFirst().assertIsDisplayed()
        inDialog("Repeats 11× in full (1:17)").assertIsDisplayed()

        // Selecting Athan — Classic shows long-clip hint; choosing Full switches to full 2:34 playback.
        inDialog("Athan — Classic").performScrollTo().performClick()
        inDialog("Stops at 1:15 of 2:34", substring = true).assertIsDisplayed()
        inDialog("Full").performClick()
        inDialog("Plays full recording (2:34)").assertIsDisplayed()

        // Cancel discards changes.
        compose.onNodeWithContentDescription("Cancel").performClick()
        assertNull(saved)

        // Open again, pick Athan — Classic, trim in waveform editor, save as one transaction.
        compose.onNodeWithText("Alarm sound").performClick()
        inDialog("Athan — Classic").performScrollTo().performClick()
        inDialog("Custom").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("clipWaveform").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Trim alarm").assertIsDisplayed()
        compose.onNodeWithContentDescription("Start +0.1").performClick()
        compose.onNodeWithContentDescription("End −0.1").performClick()
        compose.onNodeWithText("Use clip · 2:33.9").performClick()
        assertNull(saved)
        inDialog("Plays trimmed clip (2:33.9)").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        assertEquals(MeeqatSound.ATHAN_CLASSIC, saved?.first)
        assertEquals(
            AlarmPlaybackDuration.Custom(MeeqatSound.ATHAN_CLASSIC, ClipRange(100L, 154_000L), loopToSeconds = null),
            saved?.second,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun trimmingShortAlarmClipDefaultsToLoopingAndCanToggleToOnce() {
        var saved: Pair<MeeqatSound?, AlarmPlaybackDuration?>? = null
        compose.setContent {
            MeeqatTheme {
                AlarmSoundPicker(
                    settings = AppSettings(
                        alarmSound = MeeqatSound.CRESCENT_ECHO,
                        alarmPlaybackDuration = AlarmPlaybackDuration.DEFAULT,
                    ),
                    selected = MeeqatSound.CRESCENT_ECHO,
                    playback = AlarmPlaybackDuration.DEFAULT,
                ) { sound, duration ->
                    saved = sound to duration
                }
            }
        }
        fun inDialog(label: String, substring: Boolean = false) =
            compose.onNode(hasText(label, substring = substring) and hasAnyAncestor(isDialog()))

        compose.onNodeWithText("Alarm sound").performClick()
        inDialog("Custom").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("clipWaveform").fetchSemanticsNodes().isNotEmpty() }
        // Crescent Echo is 7.0s (< 15s), trimming to 6.9s defaults to looping to fill 1 min (9x = 1:02).
        compose.onNodeWithContentDescription("End −0.1").performClick()
        compose.onNodeWithText("Use clip · 0:06.9").performClick()
        inDialog("Repeats 9× in full (1:02)").assertIsDisplayed()
        inDialog("Repeat clip to fill", substring = true).assertIsOn().performClick()
        inDialog("Plays trimmed clip (0:06.9)").assertIsDisplayed()
        // Re-enable loop and save.
        inDialog("Repeat clip to fill", substring = true).performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(MeeqatSound.CRESCENT_ECHO, saved?.first)
        assertEquals(
            AlarmPlaybackDuration.Custom(MeeqatSound.CRESCENT_ECHO, ClipRange(0L, 6_900L), loopToSeconds = 60),
            saved?.second,
        )
    }
}
