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
    fun countdownUsesFullWordsAndThePrayerIdentityEvenWithCustomNames() {
        fun beforeFajr(minutes: Long) = at(times.fajr.minusSeconds(minutes * 60)).label(context)
        assertEquals(WallpaperLabel(PrayerType.FAJR, "Fajr in 33 minutes"), beforeFajr(33))
        assertEquals("Fajr in 1 minute", beforeFajr(1).text)
        assertEquals("Fajr in 1 hour", beforeFajr(60).text)
        val mixed = beforeFajr(121).text
        assertTrue(mixed, mixed.contains("2 hours") && mixed.contains("1 minute"))
        assertEquals(WallpaperLabel(PrayerType.DHUHR, "Zuhr in 33 minutes"),
            at(times.dhuhr.minusSeconds(33 * 60)).label(context))
    }

    @Test
    fun fiveDistinctSymbolsRenderToTheLeftAndFollowTheTextColor() {
        val black = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val style = WallpaperStyle(background = Background.PHOTO, gold = true, x = 0f, y = .5f, size = 24)
        val icons = PrayerType.obligatoryPrayers.map { prayer ->
            val bitmap = Bitmap.createBitmap(390, 800, Bitmap.Config.ARGB_8888)
            val label = at(times.timeFor(prayer).minusSeconds(60)).label(context)
            val bounds = Canvas(bitmap).drawWallpaper(style, black, label)
            val symbol = Bitmap.createBitmap(bitmap, bounds.left.toInt(), 385, 27, 30)
            val pixels = IntArray(symbol.width * symbol.height)
            symbol.getPixels(pixels, 0, symbol.width, 0, 0, symbol.width, symbol.height)
            assertTrue(prayer.name, pixels.any { Color.red(it) > 200 && Color.blue(it) < 180 })
            symbol
        }
        icons.forEachIndexed { i, symbol -> assertFalse(icons.take(i).any { it.sameAs(symbol) }) }
    }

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
        assertTrue(morning.label(context).text.contains("Zuhr"))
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
                assertTrue(title.text.contains("Zuhr"))
                for (position in listOf(0f, .5f, 1f)) {
                    val base = WallpaperStyle(serif = true, gold = true, size = 30)
                    val rect = canvas.drawWallpaper(base, null, title)
                    val frame = LabelPlacement(w.toFloat(), h.toFloat(), rect.width(), rect.height())
                    val placed = frame.place(base, w * position, h * position)
                    val bounds = canvas.drawWallpaper(placed, null, title)
                    assertTrue("$lang $bounds", RectF(0f, 0f, w.toFloat(), h.toFloat()).contains(bounds))
                    if (position == .5f) assertEquals(w / 2f, bounds.centerX(), 2f)
                }
            }
            val long = canvas.drawWallpaper(WallpaperStyle(), null, WallpaperLabel(PrayerType.FAJR, "صلاة الفجر ".repeat(30)))
            assertTrue(long.width() <= w * .91f)
        }
    }

    @Test
    fun onePixelMovementReachesAllEdgesAndPreservesTheOtherAxis() {
        for ((w, h) in listOf(1080f to 2400f, 1440f to 3200f, 2400f to 1080f)) {
            val frame = LabelPlacement(w, h, 620f, 62f)
            val saved = WallpaperStyle(x = .12f, y = .31f)
            val before = frame.bounds(saved)
            assertEquals(.05f * w + (w * .90f - frame.lineWidth) * saved.x, before.left, .001f)
            val after = frame.bounds(frame.move(saved, 1f, -1f))
            assertEquals(before.left + 1, after.left, .001f)
            assertEquals(before.top - 1, after.top, .001f)
            for (dx in listOf(-1f, 1f)) for (dy in listOf(-1f, 1f)) {
                val edge = frame.move(saved, dx * w * 2, dy * h * 2)
                val rect = frame.bounds(edge)
                assertTrue(RectF(0f, 0f, w, h).contains(rect))
                assertTrue((if (dx < 0) rect.left else w - rect.right) < w * .01f)
                assertTrue((if (dy < 0) rect.top else h - rect.bottom) < h * .01f)
                val moved = frame.bounds(frame.move(edge, -dx, 0f))
                assertEquals(rect.left - dx, moved.left, .001f)
                assertEquals(rect.top, moved.top, .001f)
            }
        }
    }

    @Test
    fun changingCountdownWidthKeepsTheChosenEdgeOrCenterInPlace() {
        val frame = LabelPlacement(1080f, 2400f, 460f, 56f)
        val longer = frame.copy(lineWidth = 690f)
        val left = frame.place(WallpaperStyle(), 312f, 500f)
        val right = frame.place(WallpaperStyle(), 768f, 500f)
        val centered = frame.place(WallpaperStyle(), 540f, 500f)
        assertEquals(82f, longer.bounds(left).left, .001f)
        assertEquals(998f, longer.bounds(right).right, .001f)
        assertEquals(540f, longer.bounds(centered).centerX(), .001f)
        val maxLength = frame.copy(lineWidth = 972f)
        assertTrue(maxLength.bounds(frame.place(left, 475f, 500f)).right <= 1080f)
    }

    @Test
    fun lockScreenTrialLeavesSavedPhotoAndCropIntactAndExpires() {
        val saved = WallpaperStyle(background = Background.PHOTO, crop = 12)
        val draft = WallpaperStyle(x = .932f, y = .7831f, size = 23, gold = true)
        val trial = PositionTrial(draft, 300L)
        assertEquals(draft.copy(background = saved.background, crop = saved.crop), trial.applyTo(saved, 299L))
        assertEquals(saved, trial.applyTo(saved, 300L))
    }

    @Test
    fun completePhotoFitsAtNativeResolutionAndAcrossAspectRatios() {
        val pixel = Bitmap.createBitmap(1280, 2856, Bitmap.Config.ARGB_8888)
        assertEquals(RectF(0f, 0f, 1280f, 2856f), fitRect(1280f, 2856f, pixel))
        val photo = Bitmap.createBitmap(1280, 960, Bitmap.Config.ARGB_8888)
        assertEquals(RectF(0f, 318f, 432f, 642f), fitRect(432f, 960f, photo))
        assertEquals(RectF(300f, 0f, 700f, 300f), fitRect(1000f, 300f, photo))
        val result = Bitmap.createBitmap(432, 960, Bitmap.Config.ARGB_8888)
        Canvas(photo).apply {
            drawColor(Color.RED)
            drawRect(640f, 0f, 1280f, 960f, android.graphics.Paint().apply { color = Color.GREEN })
        }
        val style = WallpaperStyle(background = Background.PHOTO)
        Canvas(result).drawBackground(style, photo, 432f, 960f)
        assertEquals(Color.RED, result.getPixel(1, 319))
        assertEquals(Color.GREEN, result.getPixel(430, 640))
        assertNotEquals(Color.RED, result.getPixel(0, 10))
        Canvas(result).drawBackground(style.copy(fitPhoto = false), photo, 432f, 960f)
        assertEquals(Color.RED, result.getPixel(0, 10))
    }

    @Test
    fun wallpaperArtworkFollowsTheLastThirdOfTheNightWhileCountdownTargetsFajr() {
        val third = times.lastThirdOfTheNight
        val before = PrayerSchedule(settings, third.minusMillis(1))
        val after = PrayerSchedule(settings, third)
        assertEquals(PrayerType.ISHA, before.scenePeriod)
        assertEquals(third, WallpaperCountdown(before).refreshAt)
        assertEquals(PrayerType.QIYAM, after.scenePeriod)
        assertEquals(PrayerType.FAJR, WallpaperCountdown(after).prayer)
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
        val style = WallpaperStyle(Background.PHOTO, .80017f, .45587f, 68, 22, serif = true, gold = true)
        val photo = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.RED)
        context.saveWallpaper(style, photo)
        val saved = context.wallpaperStyles().first()
        assertEquals(style, saved.copy(photoRevision = 0))
        val first = requireNotNull(context.loadWallpaperImage(saved.background, null))
        assertTrue(Color.red(first.getPixel(20, 20)) > 240)
        photo.eraseColor(Color.BLUE)
        context.saveWallpaper(style.copy(fitPhoto = false), photo)
        assertFalse(context.wallpaperStyles().first().fitPhoto)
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
        for (scene in listOf(Background.NIGHT, Background.LAKE, Background.ARCHES)) {
            val image = context.loadWallpaperImage(scene, scene.artwork(PrayerType.MAGHRIB))
            canvas.drawWallpaper(WallpaperStyle(background = scene), image, at(times.fajr.minusSeconds(33 * 60)).label(context))
            colors.add(bitmap.getPixel(180, 200))
        }
        assertEquals(3, colors.size)
    }

    @Test
    fun hidingTextSkipsDrawingLabelPersistsAndSkipsMinuteTicks() = runBlocking {
        val label = at(times.dhuhr.minusSeconds(33 * 60)).label(context)
        val hiddenBitmap = Bitmap.createBitmap(360, 800, Bitmap.Config.ARGB_8888)
        val pureBitmap = Bitmap.createBitmap(360, 800, Bitmap.Config.ARGB_8888)
        val bounds = Canvas(hiddenBitmap).drawWallpaper(WallpaperStyle(background = Background.NIGHT, showText = false), null, label)
        Canvas(pureBitmap).drawWallpaper(WallpaperStyle(background = Background.NIGHT, showText = true), null, null)
        assertTrue(bounds.isEmpty)
        assertTrue(hiddenBitmap.sameAs(pureBitmap))

        val countdown = at(times.dhuhr.minusSeconds(33 * 60))
        assertEquals(countdown.sceneRefreshAt, countdown.nextRefreshAt(false))
        assertEquals(countdown.refreshAt, countdown.nextRefreshAt(true))
        assertTrue(countdown.nextRefreshAt(false).isAfter(countdown.nextRefreshAt(true)))

        context.saveWallpaper(WallpaperStyle(background = Background.ARCHES, showText = false), null)
        val saved = context.wallpaperStyles().first()
        assertEquals(Background.ARCHES, saved.background)
        assertFalse(saved.showText)
    }
}
