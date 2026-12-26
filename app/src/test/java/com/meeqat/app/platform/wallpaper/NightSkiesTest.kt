package com.meeqat.app.platform.wallpaper

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.data.updater.GitHubReleaseClient
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.data.updater.NightSkyStore
import com.meeqat.app.data.updater.SkyAsset
import com.meeqat.app.data.updater.SkyAlbum
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.platform.PrayerSchedule
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class NightSkiesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val settings = AppSettings(location = LocationConfig("New York", 40.71, -74.01, "America/New_York"))
    private val date = LocalDate.of(2026, 3, 7)
    private val today = PrayerCalculationEngine.calculateDay(date, settings)
    private fun slot(at: Instant) = PrayerSchedule(settings, at).prayerSlot

    @Test
    fun sixAlbumsHaveUniqueWallpapersAndSmallSheetsOutsideAndroidResources() {
        assertEquals(60, NightSky.entries.size)
        assertEquals(NightSky.entries.toList(), SkyAlbum.entries.flatMap { it.skies })
        for (album in SkyAlbum.entries) {
            val version = if (album == SkyAlbum.ORIGINALS) 1 else 2
            assertEquals(10, album.skies.size)
            assertTrue(album.skies.all { it.asset.version == version })
            assertEquals(version, album.preview.version)
            assertTrue(album.preview.bytes < 750_000)
        }
        val assets = NightSky.entries.map { it.asset } + SkyAlbum.entries.map { it.preview }
        assertEquals(66, assets.map { it.name }.distinct().size)
        assertEquals(66, assets.map { it.sha256 }.distinct().size)
        for (asset in assets) {
            val url = GitHubReleaseClient.validateAllowedHttpsUrl(asset.url)
            assertEquals("github.com", url.host)
            assertEquals("/texzone/meeqat-android/releases/download/night-skies-v${asset.version}/" + asset.name, url.path)
            assertTrue(asset.sha256.matches(Regex("[0-9a-f]{64}")))
            assertTrue(asset.bytes in 1..5_000_000L)
        }
        val paths = File("src/main").walkTopDown().filter { it.isFile }.map { it.name }.toSet()
        assertTrue(assets.none { it.name in paths })
    }

    @Test
    fun incompleteAndCorruptDownloadsAreDiscardedAndVerifiedFilesWorkOffline() {
        val folder = context.cacheDir.resolve("test-night-skies")
        val data = "sky".toByteArray()
        val source = context.cacheDir.resolve("fixture").apply { writeBytes(data) }
        val asset = SkyAsset("test.webp", 3L, GitHubReleaseClient.computeSha256(source))
        assertThrows(IllegalStateException::class.java) { asset.installIn(folder) { it.writeText("s") } }
        assertThrows(IllegalStateException::class.java) { asset.installIn(folder) { it.writeText("bad") } }
        assertThrows(IllegalStateException::class.java) { asset.installIn(folder) { error("interrupted") } }
        assertTrue(folder.listFiles()!!.isEmpty())
        val output = asset.installIn(folder) { it.writeBytes(data) }
        assertArrayEquals(data, output.readBytes())
        assertEquals(output, asset.installIn(folder) { error("offline cache must not call the network") })
        output.writeText("bad")
        assertTrue(asset.matches(asset.installIn(folder) { it.writeBytes(data) }))
    }

    @Test
    fun rotationUsesOnlyTheFivePrayersAcrossMidnightAndDaylightSaving() {
        val start = slot(today.fajr.minusSeconds(1))
        val style = WallpaperStyle(background = Background.SKIES, skies = NightSky.entries.toList(), firstSlot = start)
        val observed = mutableListOf<NightSky?>()
        repeat(12) { offset ->
            val day = PrayerCalculationEngine.calculateDay(date.plusDays(offset.toLong()), settings)
            for (p in PrayerType.obligatoryPrayers) {
                val time = day.timeFor(p)
                val before = slot(time.minusSeconds(1))
                observed += style.skyAt(before)
                assertEquals(before + 1, slot(time))
            }
            assertEquals(slot(day.fajr), slot(day.sunrise))
            assertEquals(slot(day.isha), slot(day.lastThirdOfTheNight))
        }
        assertEquals(NightSky.entries.toList(), observed)
        assertEquals(NightSky.FOREST_CANOPY, style.skyAt(start + 60))
        assertEquals(NightSky.TIDE, style.skyAt(start - 1))
    }

    @Test
    fun selectionSurvivesReopeningAndMissingSkiesNeverDownloadFromTheRenderer() = runBlocking {
        val style = WallpaperStyle(background = Background.SKIES,
            skies = listOf(NightSky.SANCTUARY, NightSky.STARFALL, NightSky.ECLIPSE), firstSlot = slot(today.dhuhr))
        context.saveWallpaper(style, null)
        assertEquals(style, context.wallpaperStyles().first())
        val fixed = style.copy(skies = listOf(NightSky.TIDE))
        context.saveWallpaper(fixed, null)
        assertEquals(NightSky.TIDE, context.wallpaperStyles().first().skyAt(slot(today.isha)))
        assertNull(context.loadWallpaperImage(Background.SKIES, null, sky = NightSky.TIDE))
        assertTrue(NightSkyStore(context).installed().isEmpty())
        context.saveWallpaper(WallpaperStyle(), null)
        assertTrue(context.wallpaperStyles().first().skies.isEmpty())
    }

    @Test
    fun shuffledSkiesPreservesSelectionChangesCurrentSkyAndNoOpsForSingleSky() {
        val five = listOf(NightSky.FOREST_CANOPY, NightSky.PERSEIDS, NightSky.STAR_TRAILS, NightSky.POLAR_NIGHT, NightSky.AURORA)
        val multi = WallpaperStyle(background = Background.SKIES, skies = five, firstSlot = 100L)
        val shuffled = multi.shuffledSkies(102L, kotlin.random.Random(42))
        assertEquals(five.toSet(), shuffled.skies.toSet())
        assertEquals(five.size, shuffled.skies.size)
        assertNotEquals(five, shuffled.skies)
        assertEquals(102L, shuffled.firstSlot)
        assertNotEquals(multi.skyAt(102L), shuffled.skyAt(102L))

        val two = WallpaperStyle(background = Background.SKIES, skies = listOf(NightSky.AURORA, NightSky.ECLIPSE), firstSlot = 50L)
        val shuffledTwo = two.shuffledSkies(50L, kotlin.random.Random(1))
        assertEquals(NightSky.ECLIPSE, shuffledTwo.skyAt(50L))
        assertEquals(listOf(NightSky.ECLIPSE, NightSky.AURORA), shuffledTwo.skies)

        val single = WallpaperStyle(background = Background.SKIES, skies = listOf(NightSky.AURORA), firstSlot = 50L)
        assertEquals(single, single.shuffledSkies(55L))
    }
}
