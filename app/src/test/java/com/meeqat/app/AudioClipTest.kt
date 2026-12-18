package com.meeqat.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.prefs.DirectBootSnapshotStore
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.*
import com.meeqat.app.platform.alarm.RepeatScheduler
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import com.meeqat.app.platform.audio.localAudioItem
import com.meeqat.app.platform.notification.AthanPlaybackService
import com.meeqat.app.platform.notification.AthanTriggerReceiver
import java.io.DataInputStream
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioClipTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val sound = MeeqatSound.ATHAN_CLASSIC
    private val trim = AudioPlaybackDuration.Custom(sound, ClipRange(12_300, 21_400))
    private val other = AudioPlaybackDuration.Custom(MeeqatSound.ATHAN_AAQIB, ClipRange(7_500, 9_600))

    @Test fun boundaryPreviewsStayInTheSelectionAndEndAtTheChosenInstant() {
        val range = trim.range
        assertEquals(ClipRange(12_300, 15_300), range.audition(ClipEdge.START))
        assertEquals(ClipRange(18_400, 21_400), range.audition(ClipEdge.END))
        for (edge in ClipEdge.entries) assertEquals(other.range, other.range.audition(edge))
        val adjusted = range.adjust(ClipEdge.END, 20_938, 154_100)
        assertEquals(20_900L, adjusted.endMs)
        assertEquals(20_900L, adjusted.audition(ClipEdge.END).endMs)
        assertEquals(100L, range.adjust(ClipEdge.START, Long.MAX_VALUE, 154_100).lengthMs)
        assertEquals(100L, range.adjust(ClipEdge.END, -1, 154_100).lengthMs)
        assertEquals(ClipRange(0, 48), ClipRange(0, 48).adjust(ClipEdge.START, 800, 48))
        assertEquals(ClipRange(0, 3500), ClipRange(0, 3500).zoomWindow(3500))
        assertEquals(ClipRange(7_150, 9_950), other.range.zoomWindow(86_600))
    }

    @Test fun legacyLengthsAndInvalidInputAreSafe() {
        assertEquals(AudioPlaybackDuration.FULL, AudioPlaybackDuration.fromStorageKey(null))
        assertEquals(10_000L, AudioPlaybackDuration.fromStorageKey("short").maxMillis)
        assertEquals(30_000L, AudioPlaybackDuration.fromStorageKey("30s").maxMillis)
        val invalid = listOf("clip", "clip|bad|5|10", "clip|athan_classic|-1|3",
            "clip|athan_classic|5|4", "clip|system_default|0|30", "clip|athan_classic|0|99999999999")
        invalid.forEach { assertEquals(AudioPlaybackDuration.FULL, AudioPlaybackDuration.fromStorageKey(it)) }
        assertEquals(trim, AudioPlaybackDuration.fromStorageKey(trim.storageKey))
        assertEquals(9_100L, trim.maxMillis)
        assertEquals(AudioPlaybackDuration.FULL, trim.forSound(MeeqatSound.SOFT_PULSE))
    }

    @Test fun editorAndServiceUseTheSameClippingConfiguration() {
        val item = localAudioItem(Uri.parse("file:///local.ogg"), trim.range)
        assertEquals(trim.range.startMs, item.clippingConfiguration.startPositionMs)
        assertEquals(trim.range.endMs, item.clippingConfiguration.endPositionMs)
        assertTrue(AthanPlaybackService.start(context, "Fajr", "Test", sound, null, trim))
        val intent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(trim.storageKey, intent.getStringExtra(AthanPlaybackService.EXTRA_DURATION_KEY))
    }

    private fun configured() = AppSettings(playbackDuration = trim, notificationSound = sound,
        prayerNotifications = mapOf(
            PrayerType.FAJR to PerPrayerNotificationConfig(soundOverride = other.sound,
                playbackOverride = other, reminderEnabled = false, repeatMinutes = 7),
            PrayerType.ASR to PerPrayerNotificationConfig(soundOverride = MeeqatSound.SOFT_PULSE),
            PrayerType.MAGHRIB to PerPrayerNotificationConfig(playbackOverride = AudioPlaybackDuration.FULL),
        ))

    @Test fun perPrayerAndDefaultClipsSurviveDataStoreAndReboot() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { context.cacheDir.resolve("clip.preferences_pb") }
            SettingsRepository(store).save(configured())
            val saved = SettingsRepository(store).getCurrent()
            DirectBootSnapshotStore.save(context, saved, emptyList())
            for (settings in listOf(saved, requireNotNull(DirectBootSnapshotStore.load(context)).settings)) {
                assertEquals(other, settings.notificationPlaybackFor(PrayerType.FAJR))
                assertEquals(trim, settings.notificationPlaybackFor(PrayerType.DHUHR))
                assertEquals(AudioPlaybackDuration.FULL, settings.notificationPlaybackFor(PrayerType.ASR))
                assertEquals(AudioPlaybackDuration.FULL, settings.notificationPlaybackFor(PrayerType.MAGHRIB))
            }
        } finally {
            scope.cancel()
        }
    }

    @Test fun scheduledNotificationsTestButtonAndRepeatKeepTheirOwnRanges() {
        val now = Instant.parse("2027-03-05T01:00:00Z")
        val settings = configured()
        val manager = context.getSystemService(AlarmManager::class.java)
        fun payloads() = shadowOf(manager).scheduledAlarms.mapNotNull { a ->
            val intent = a.operation?.let { Intent(shadowOf(it).savedIntent) } ?: return@mapNotNull null
            if (intent.component?.className != AthanTriggerReceiver::class.java.name) return@mapNotNull null
            a.triggerAtMs to intent
        }
        ScheduleCoordinator.rescheduleWithState(context, settings, emptyList(), now)
        val (trigger, first) = payloads().first { it.second.getStringExtra(AthanTriggerReceiver.EXTRA_DURATION_KEY) == other.storageKey }
        assertTrue(RepeatScheduler.onDelivery(context, first, trigger))
        val repeat = payloads().first { RepeatScheduler.isFollowUp(it.second) }.second
        assertEquals(other.storageKey, repeat.getStringExtra(AthanTriggerReceiver.EXTRA_DURATION_KEY))
        ScheduleCoordinator.scheduleTestAthanIn5Seconds(context, settings)
        val test = payloads().single { it.second.getBooleanExtra(AthanTriggerReceiver.EXTRA_IS_TEST, false) }.second
        assertEquals(trim.storageKey, test.getStringExtra(AthanTriggerReceiver.EXTRA_DURATION_KEY))
    }

    @Test fun bundledSoundsHaveNonEmptyWaveformsAndKnownLengths() {
        val expected = listOf(154_100, 86_600, 9_000, 8_000, 10_000, 7_000, 7_500, 3_500)
        val durations = MeeqatSound.entries.filter { it.rawResId != null }.map {
            DataInputStream(context.assets.open("waveforms/meeqat_${it.storageKey}.wave")).use { stream ->
                val ms = stream.readInt()
                val levels = stream.readBytes()
                assertTrue(levels.size >= 256)
                assertTrue(levels.distinct().size > 10)
                ms
            }
        }
        assertEquals(expected, durations)
    }
}
