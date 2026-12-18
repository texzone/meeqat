package com.meeqat.app.platform.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.PrayerSchedule
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings = AppSettings(
        location = LocationConfig("New York", 40.71, -74.01, "America/New_York"),
        customNames = mapOf(PrayerType.DHUHR to "Zuhr"),
        prayerNotifications = mapOf(PrayerType.ASR to PerPrayerNotificationConfig(timeAdjustmentMinutes = 13)),
    )
    private val date = LocalDate.of(2026, 3, 7)
    private val times = PrayerCalculationEngine.calculateDay(date, settings)
    private fun at(now: Instant) = WallpaperCountdown(PrayerSchedule(settings, now))

    @Test
    fun countdownRoundsUpAndNeverShowsZero() {
        val before = at(times.fajr.minusMillis(60_001))
        assertEquals(2L, before.minutes)
        assertEquals(times.fajr.minusSeconds(60), before.refreshAt)
        assertEquals(1L, at(before.refreshAt).minutes)
        val last = at(times.fajr.minusMillis(1))
        assertEquals(1L, last.minutes)
        assertEquals(times.fajr, last.refreshAt)
        assertEquals(PrayerType.DHUHR, at(last.refreshAt).prayer)
    }

    @Test
    fun transitionsUseTheFivePrayersAndRespectCustomNamesAndOffsets() {
        val prayers = PrayerType.obligatoryPrayers
        prayers.forEachIndexed { index, prayer ->
            val start = times.timeFor(prayer)
            assertEquals(prayer, at(start.minusSeconds(1)).prayer)
            assertEquals(prayers[(index + 1) % prayers.size], at(start).prayer)
        }
        val morning = at(times.sunrise.minusSeconds(1))
        assertTrue(morning.label(context).contains("Zuhr"))
        assertEquals(times.sunrise, morning.refreshAt)
        assertEquals(PrayerType.DHUHR, at(times.sunrise).prayer)
    }

    @Test
    fun midnightAndDaylightSavingUseElapsedTimeUntilTomorrowsFajr() {
        val midnight = date.plusDays(1).atStartOfDay(settings.location.zoneId).toInstant()
        val next = PrayerCalculationEngine.calculateDay(date.plusDays(1), settings).fajr
        assertEquals(midnight, at(midnight.minusMillis(1)).refreshAt)
        assertEquals(PrayerType.FAJR, at(midnight).prayer)
        assertEquals((next.epochSecond - midnight.epochSecond + 59) / 60, at(midnight).minutes)
        assertEquals(1L, at(next.minusSeconds(5)).minutes)
    }

    @Test
    fun touchPositionsStayInsideBothOrientationsForAllLanguages() {
        val countdown = at(times.dhuhr.minusSeconds(65 * 60))
        for ((w, h) in listOf(360 to 800, 800 to 360)) {
            val canvas = Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
            for (lang in listOf("ar", "ur", "de", "fr", "tr", "id", "es", "ms", "en")) {
                val local = context.createConfigurationContext(Configuration().apply { setLocale(Locale(lang)) })
                val title = countdown.label(local)
                assertTrue(title.contains("Zuhr"))
                for (position in listOf(0f, .5f, 1f)) {
                    val base = WallpaperStyle(serif = true, gold = true, size = 30)
                    val width = canvas.drawWallpaper(base, null, title).width()
                    val placed = base.place(w * position, h * position, w.toFloat(), h.toFloat(), width)
                    val bounds = canvas.drawWallpaper(placed, null, title)
                    assertTrue("$lang $bounds", RectF(0f, 0f, w.toFloat(), h.toFloat()).contains(bounds))
                    if (position == .5f) assertEquals(w / 2f, bounds.centerX(), 2f)
                }
            }
            val long = canvas.drawWallpaper(WallpaperStyle(), null, "صلاة الفجر ".repeat(30))
            assertTrue(long.width() <= w * .91f)
        }
    }

    @Test
    fun photoCropPansFromEdgeToEdgeWithoutStretching() {
        val photo = Bitmap.createBitmap(1280, 960, Bitmap.Config.ARGB_8888)
        assertEquals(RectF(0f, 0f, 1280f, 960f), cropRect(432f, 960f, photo, 0))
        assertEquals(RectF(-424f, 0f, 856f, 960f), cropRect(432f, 960f, photo, 50))
        assertEquals(RectF(-848f, 0f, 432f, 960f), cropRect(432f, 960f, photo, 100))
        assertEquals(RectF(0f, -280f, 640f, 200f), cropRect(640f, 200f, photo, 100))
    }

    @Test
    fun photoAndPositionSurviveReopeningAndReplacementAndClearOnPresetSave() = runBlocking {
        val style = WallpaperStyle(Background.PHOTO, 80, 45, 68, 22, serif = true, gold = true)
        val photo = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.RED)
        context.saveWallpaper(style, photo)
        val saved = context.wallpaperStyles().first()
        assertEquals(style, saved.copy(photoRevision = 0))
        val first = requireNotNull(context.loadWallpaperImage(saved.background, null))
        assertTrue(Color.red(first.getPixel(20, 20)) > 240)
        photo.eraseColor(Color.BLUE)
        context.saveWallpaper(style, photo)
        assertNotEquals(saved.photoRevision, context.wallpaperStyles().first().photoRevision)
        val replacement = requireNotNull(context.loadWallpaperImage(saved.background, null))
        assertTrue(Color.blue(replacement.getPixel(20, 20)) > 240)
        assertTrue(runCatching { context.loadWallpaperImage(saved.background, null, Uri.parse("file:///invalid")) }.isFailure)
        context.saveWallpaper(WallpaperStyle(), null)
        assertFalse(context.filesDir.resolve("wallpaper.jpg").exists())
    }

    @Test
    fun builtInScenesRenderAndPreviewTargetsTheProtectedService() = runBlocking {
        val intent = context.wallpaperPreviewIntent()
        val component = ComponentName(context, PrayerWallpaperService::class.java)
        assertEquals(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER, intent.action)
        assertEquals(component, intent.getParcelableExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName::class.java))
        val info = context.packageManager.getServiceInfo(component, 0)
        assertTrue(info.exported)
        assertEquals("android.permission.BIND_WALLPAPER", info.permission)
        val bitmap = Bitmap.createBitmap(360, 800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val colors = mutableSetOf<Int>()
        for (scene in Background.entries.filter { it != Background.PHOTO }) {
            val image = context.loadWallpaperImage(scene, scene.artwork(PrayerType.MAGHRIB))
            canvas.drawWallpaper(WallpaperStyle(background = scene), image, "Fajr in 33 min")
            colors.add(bitmap.getPixel(180, 200))
        }
        assertEquals(3, colors.size)
    }
}
