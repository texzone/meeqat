package com.meeqat.app.domain.share

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.domain.model.AlarmBackground
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.ClipRange
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.MadhabOption
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.SnoozeOptions
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.UpdateCheckInterval
import com.meeqat.app.platform.wallpaper.Background
import com.meeqat.app.platform.wallpaper.WallpaperStyle
import com.meeqat.app.ui.ReliabilityStatus
import com.meeqat.app.ui.UpdaterUiState
import com.meeqat.app.ui.screens.SettingsScreen
import com.meeqat.app.ui.theme.MeeqatTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsShareCodecTest {

    @get:Rule
    val composeRule = createComposeRule()

    // Golden codes emitted directly by macOS MeeqatCore (Swift)
    private val macOsGoldenUncompressed = "MQ1-Af9qsSZGQNlfICGKWqyyAeVSjCyAOCCIjC7tyIbM"
    private val macOsGoldenWithMacExtras = "MQ1-Af9qsSZGQNlfICGKWqyyAeVSjCyAOCCIjC7tyBABsA1K"
    private val macOsGoldenCompressed =
        "MQ1-CfuftVHNzeFmvMLC5TM8BSWiouU8ZGRmxEXGdEhES8TM9pCZGR0VPVMypkN6bnTEzJgOHrF5iSouiZk5lQoFRYmVqUUKiTmJRbkKRam5mXkpQG5eaW4SkDKsqmyZKNi6dOOTxoMnW59OPdHYurH15JbGk1O3Lt05EcjdeXVr59QTDacynwm5uIlNOz6JnV1NfFq4EpvYMXG1S-xqYdemPXMDcp-HXVMLV2K2Js55vGzEOc80ijjn3XxJnPMqiXMenx5xzrOcwK81JTGF8b-oS2J5noJbYlaRQgBEQ0hmbqqIb35RXmZeukJwaV5RZnEqWFDCNzMlJbFSwSWjNANFtaRjWklqUV5-fp6CYzGKjBRQf3FqiYJvYnpGUWYSspSYX2Z6RomCZ3FGIrKwgwDjBgDPhw"

    @Test
    fun matchesMacOsGoldenUncompressedBitForBitAndDecodesMacOsExtrasAndCompressed() {
        val settings = AppSettings(
            calculationMethod = CalculationMethodOption.NORTH_AMERICA,
            madhab = MadhabOption.HANAFI,
            highLatitudeRule = HighLatitudeOption.SEVENTH_OF_THE_NIGHT,
            customNames = mapOf(PrayerType.FAJR to "Dawn"),
            notificationSound = MeeqatSound.HIJAZ_DAWN,
            alarmSound = MeeqatSound.BRASS_SANCTUARY,
            playbackDuration = AudioPlaybackDuration.THIRTY_SECONDS,
            alarmPlaybackDuration = AlarmPlaybackDuration.Timed(90),
            highReliabilityAthan = true,
            dynamicSkyTheme = false,
            todayTheme = TodayTheme.ARCHITECTURE,
            showSevenTimes = false,
            hijri = HijriConfig(HijriCalendarMode.ISLAMIC_CIVIL, 1),
            alarmsMasterEnabled = true,
            alarmBackground = AlarmBackground.SKY,
            alarmSky = NightSky.AURORA.asset.name,
            snoozeOptions = SnoozeOptions(superEnabled = true, finalEnabled = true, minutesBeforeEnd = 10),
            ishaWindowEndMode = IshaWindowEndMode.ISLAMIC_MIDNIGHT,
            updateCheckInterval = UpdateCheckInterval.EVERY_12H,
            updateWifiOnly = false,
        )
        val rules = listOf(
            PrayerAlarmRule(id = 1, prayer = PrayerType.FAJR, enabled = true, timingMode = AlarmTimingMode.OFFSET_FROM_START, value = -15),
            PrayerAlarmRule(id = 2, prayer = PrayerType.DHUHR, enabled = true, timingMode = AlarmTimingMode.PERCENT_ELAPSED, value = 50),
        )
        val wall = WallpaperStyle(
            background = Background.SKIES,
            size = 22,
            serif = true,
            gold = true,
            skies = listOf(NightSky.AURORA, NightSky.FOREST_CANOPY),
        )

        val androidCode = SettingsShareCodec.encode(
            settings = settings,
            alarmRules = rules,
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = wall,
            appLanguageCode = "tr",
            categories = ShareCategory.ALL,
        )
        assertEquals(macOsGoldenUncompressed, androidCode)
        assertTrue("Expected compact code <= 48 chars, got ${androidCode.length}", androidCode.length <= 48)

        // Decode macOS code containing macOS-only TLV extras -> Android skips extras cleanly
        val fromMac = SettingsShareCodec.decode(macOsGoldenWithMacExtras)
        assertEquals(ShareCategory.ALL, fromMac.includedCategories)
        assertEquals(1, fromMac.ignoredPlatformExtrasCount)
        assertEquals(CalculationMethodOption.NORTH_AMERICA, fromMac.calculation?.calculationMethod)
        assertEquals(MadhabOption.HANAFI, fromMac.calculation?.madhab)
        assertEquals(HijriConfig(HijriCalendarMode.ISLAMIC_CIVIL, 1), fromMac.calculation?.hijri)
        assertEquals(MeeqatSound.HIJAZ_DAWN, fromMac.sounds?.notificationSound)
        assertEquals(MeeqatSound.BRASS_SANCTUARY, fromMac.sounds?.alarmSound)
        assertEquals(AlarmPlaybackDuration.Timed(90), fromMac.sounds?.alarmPlaybackDuration)
        assertEquals(true, fromMac.notifications?.highReliabilityAthan)
        assertEquals(2, fromMac.alarms?.rules?.size)
        assertEquals(-15, fromMac.alarms?.rules?.get(0)?.value)
        assertEquals(NightSky.AURORA, fromMac.alarms?.alarmSky)
        assertEquals(TodayTheme.ARCHITECTURE, fromMac.themes?.todayTheme)
        assertEquals(listOf(NightSky.AURORA, NightSky.FOREST_CANOPY), fromMac.wallpaper?.style?.skies)
        assertEquals("tr", fromMac.personalization?.appLanguageCode)
        assertEquals(mapOf(PrayerType.FAJR to "Dawn"), fromMac.personalization?.customNames)
        assertEquals(UpdateCheckInterval.EVERY_12H, fromMac.appPreferences?.updateCheckInterval)
        assertEquals(false, fromMac.appPreferences?.updateWifiOnly)

        // Decode macOS raw-DEFLATE compressed code (Apple COMPRESSION_ZLIB -> JVM Inflater(true))
        val fromMacCompressed = SettingsShareCodec.decode(macOsGoldenCompressed)
        assertEquals(ShareCategory.ALL, fromMacCompressed.includedCategories)
        assertEquals(1, fromMacCompressed.ignoredPlatformExtrasCount)
        assertEquals(10, fromMacCompressed.alarms?.rules?.size)
        assertEquals("Daily prayer alarm reminder number 0", fromMacCompressed.alarms?.rules?.get(0)?.label)
        assertEquals(6, fromMacCompressed.personalization?.customNames?.size)
        assertEquals("Dawn Fajr Prayer Time", fromMacCompressed.personalization?.customNames?.get(PrayerType.FAJR))

        // Emit an Android-compressed code too and confirm round-trip
        val bigSettings = settings.copy(
            customNames = mapOf(
                PrayerType.FAJR to "Dawn Fajr Prayer Time",
                PrayerType.SUNRISE to "Morning Sunrise Time",
                PrayerType.DHUHR to "Midday Dhuhr Prayer Time",
                PrayerType.ASR to "Afternoon Asr Prayer Time",
                PrayerType.MAGHRIB to "Sunset Maghrib Prayer Time",
                PrayerType.ISHA to "Night Isha Prayer Time",
            ),
        )
        val bigRules = (0 until 10).map { i ->
            PrayerAlarmRule(
                id = (i + 1).toLong(),
                prayer = PrayerType.obligatoryPrayers[i % 5],
                enabled = true,
                timingMode = AlarmTimingMode.OFFSET_FROM_START,
                value = 15,
                label = "Daily prayer alarm reminder number $i",
            )
        }
        val androidCompressed = SettingsShareCodec.encode(
            settings = bigSettings,
            alarmRules = bigRules,
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = wall,
            appLanguageCode = "tr",
            categories = ShareCategory.ALL,
        )
        val decAndroidBig = SettingsShareCodec.decode(androidCompressed)
        assertEquals(10, decAndroidBig.alarms?.rules?.size)
        assertEquals(6, decAndroidBig.personalization?.customNames?.size)
    }

    @Test
    fun typicalFullSetupIsUltraCompact() {
        val baseSettings = AppSettings(
            calculationMethod = CalculationMethodOption.NORTH_AMERICA,
            madhab = MadhabOption.HANAFI,
            todayTheme = TodayTheme.ARCHITECTURE,
            showSevenTimes = false,
            snoozeOptions = SnoozeOptions(superEnabled = true, finalEnabled = false, minutesBeforeEnd = 15),
        )
        val rules = PrayerType.obligatoryPrayers.mapIndexed { idx, p ->
            AlarmProfile.BALANCED.applyTo(PrayerAlarmRule(id = (idx + 1).toLong(), prayer = p))
        }
        val code = SettingsShareCodec.encode(
            settings = baseSettings,
            alarmRules = rules,
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = WallpaperStyle(background = Background.ARCHES),
            appLanguageCode = null,
            categories = ShareCategory.ALL,
        )
        assertTrue(code.startsWith("MQ1-"))
        assertTrue("Expected compact code <= 50 chars, got ${code.length}: $code", code.length <= 50)

        val singleCat = SettingsShareCodec.encode(
            settings = baseSettings,
            alarmRules = rules,
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = WallpaperStyle(),
            appLanguageCode = null,
            categories = setOf(ShareCategory.CALCULATION),
        )
        assertTrue("Expected <= 16 chars for single category, got ${singleCat.length}: $singleCat", singleCat.length <= 16)
    }

    @Test
    fun selectiveImportPreservesLocationUnselectedCategoriesAndPerPrayerFields() {
        val senderNotifs = PrayerType.entries.associateWith { PerPrayerNotificationConfig.defaultFor(it) }.toMutableMap()
        senderNotifs[PrayerType.FAJR] = PerPrayerNotificationConfig(
            athanAlertEnabled = true,
            athanSoundEnabled = true,
            reminderEnabled = true,
            reminderMinutesBefore = 25,
            timeAdjustmentMinutes = -4,
            repeatMinutes = 10,
            soundOverride = MeeqatSound.ATHAN_AAQIB,
            playbackOverride = AudioPlaybackDuration.Custom(MeeqatSound.ATHAN_AAQIB, ClipRange(1_000L, 12_500L)),
        )
        val sender = AppSettings(
            location = LocationConfig("Cairo, EG", 30.04, 31.23, "Africa/Cairo", true, "EG"),
            calculationMethod = CalculationMethodOption.EGYPTIAN,
            madhab = MadhabOption.HANAFI,
            notificationSound = MeeqatSound.HIJAZ_DAWN,
            alarmSound = MeeqatSound.BRASS_SANCTUARY,
            prayerNotifications = senderNotifs,
            todayTheme = TodayTheme.ARCHITECTURE,
            showSevenTimes = false,
            travelerMode = true,
            homeBase = LocationConfig("Amman, JO", 31.95, 35.91, "Asia/Amman", false, "JO"),
            skippedAlarmDates = mapOf(1L to LocalDate.of(2026, 12, 25)),
        )
        val senderRules = listOf(
            PrayerAlarmRule(
                id = 1, prayer = PrayerType.FAJR, enabled = true,
                timingMode = AlarmTimingMode.OFFSET_FROM_START, value = -30,
                sound = MeeqatSound.ATHAN_CLASSIC,
                playbackDuration = AlarmPlaybackDuration.Timed(120),
                label = "الفجر",
            ),
        )

        val code = SettingsShareCodec.encode(
            settings = sender,
            alarmRules = senderRules,
            alarmDefaults = AlarmDefaults(weekdayMask = 0b0111110, repeatMinutes = 5),
            wallpaperStyle = WallpaperStyle(background = Background.LAKE, size = 25, gold = true),
            appLanguageCode = "ar",
            categories = ShareCategory.ALL,
        )
        val bundle = SettingsShareCodec.decode(code)

        // Recipient lives in London with custom Fajr time adjustment + sound override
        val london = LocationConfig("London, GB", 51.5074, -0.1278, "Europe/London", false, "GB")
        val recNotifs = PrayerType.entries.associateWith { PerPrayerNotificationConfig.defaultFor(it) }.toMutableMap()
        recNotifs[PrayerType.FAJR] = PerPrayerNotificationConfig(
            athanAlertEnabled = true, athanSoundEnabled = true, reminderEnabled = false,
            reminderMinutesBefore = 15, timeAdjustmentMinutes = 8, repeatMinutes = 0,
            soundOverride = MeeqatSound.MEDINA_BREEZE, playbackOverride = AudioPlaybackDuration.SHORT_10S,
        )
        val recipient = AppSettings(
            location = london,
            homeBase = london,
            travelerMode = false,
            calculationMethod = CalculationMethodOption.MOONSIGHTING_COMMITTEE,
            notificationSound = MeeqatSound.SOFT_PULSE,
            alarmSound = MeeqatSound.CRESCENT_ECHO,
            prayerNotifications = recNotifs,
            todayTheme = TodayTheme.LAKESIDE,
            availableUpdateTag = "v1.0.99",
        )

        // Import ONLY NOTIFICATIONS and ALARMS (unchecking CALCULATION, SOUNDS, THEMES, WALLPAPER, etc.)
        val applied = SettingsShareCodec.apply(
            bundle = bundle,
            selectedCategories = setOf(ShareCategory.NOTIFICATIONS, ShareCategory.ALARMS),
            currentSettings = recipient,
            currentAlarmRules = emptyList(),
            currentAlarmDefaults = AlarmDefaults(),
            currentWallpaperStyle = WallpaperStyle(background = Background.NIGHT),
            currentLanguageCode = "en",
            hasLocalCustomAudio = false,
            hasLocalAlarmPhoto = false,
            hasLocalWallpaperPhoto = false,
        )

        // Location, homeBase, travelerMode, updateTag never touched
        assertEquals(london, applied.settings.location)
        assertEquals(london, applied.settings.homeBase)
        assertFalse(applied.settings.travelerMode)
        assertEquals("v1.0.99", applied.settings.availableUpdateTag)

        // Unselected Calculation, Sounds, Themes, Wallpaper, Language preserved!
        assertEquals(CalculationMethodOption.MOONSIGHTING_COMMITTEE, applied.settings.calculationMethod)
        assertEquals(8, applied.settings.adjustmentFor(PrayerType.FAJR))
        assertEquals(MeeqatSound.SOFT_PULSE, applied.settings.notificationSound)
        assertEquals(MeeqatSound.MEDINA_BREEZE, applied.settings.prayerNotifications[PrayerType.FAJR]?.soundOverride)
        assertEquals(AudioPlaybackDuration.SHORT_10S, applied.settings.prayerNotifications[PrayerType.FAJR]?.playbackOverride)
        assertEquals(TodayTheme.LAKESIDE, applied.settings.todayTheme)
        assertEquals(Background.NIGHT, applied.wallpaperStyle.background)
        assertFalse(applied.languageChanged)

        // Selected Notifications & Alarms applied, and per-rule sound stripped because SOUNDS was unchecked!
        assertEquals(true, applied.settings.prayerNotifications[PrayerType.FAJR]?.reminderEnabled)
        assertEquals(25, applied.settings.prayerNotifications[PrayerType.FAJR]?.reminderMinutesBefore)
        assertEquals(10, applied.settings.prayerNotifications[PrayerType.FAJR]?.repeatMinutes)
        assertEquals(1, applied.alarmRules.size)
        assertEquals(-30, applied.alarmRules[0].value)
        assertEquals("الفجر", applied.alarmRules[0].label)
        assertNull(applied.alarmRules[0].sound)
        assertNull(applied.alarmRules[0].playbackDuration)
    }

    @Test
    fun customMediaFallbacksAndErrorValidationWorkCleanly() {
        val sender = AppSettings(
            notificationSound = MeeqatSound.CUSTOM_IMPORTED,
            alarmSound = MeeqatSound.CUSTOM_IMPORTED,
            playbackDuration = AudioPlaybackDuration.Custom(MeeqatSound.CUSTOM_IMPORTED, ClipRange(0L, 4_000L)),
            alarmPlaybackDuration = AlarmPlaybackDuration.Custom(MeeqatSound.CUSTOM_IMPORTED, ClipRange(100L, 6_000L), 60),
            alarmBackground = AlarmBackground.PHOTO,
        )
        val code = SettingsShareCodec.encode(
            settings = sender,
            alarmRules = listOf(PrayerAlarmRule(id = 1, prayer = PrayerType.FAJR, enabled = true, sound = MeeqatSound.CUSTOM_IMPORTED)),
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = WallpaperStyle(background = Background.PHOTO, size = 23, gold = true),
            appLanguageCode = null,
            categories = setOf(ShareCategory.SOUNDS, ShareCategory.ALARMS, ShareCategory.WALLPAPER),
        )
        val bundle = SettingsShareCodec.decode(code)
        val applied = SettingsShareCodec.apply(
            bundle = bundle,
            selectedCategories = setOf(ShareCategory.SOUNDS, ShareCategory.ALARMS, ShareCategory.WALLPAPER),
            currentSettings = AppSettings(),
            currentAlarmRules = emptyList(),
            currentAlarmDefaults = AlarmDefaults(),
            currentWallpaperStyle = WallpaperStyle(),
            currentLanguageCode = null,
            hasLocalCustomAudio = false,
            hasLocalAlarmPhoto = false,
            hasLocalWallpaperPhoto = false,
        )
        assertTrue(applied.fellBackCustomAudio)
        assertTrue(applied.fellBackCustomPhoto)
        assertEquals(MeeqatSound.ATHAN_CLASSIC, applied.settings.notificationSound)
        assertEquals(MeeqatSound.FAJR_HORIZON, applied.settings.alarmSound)
        assertEquals(AudioPlaybackDuration.FULL, applied.settings.playbackDuration)
        assertEquals(AlarmPlaybackDuration.DEFAULT, applied.settings.alarmPlaybackDuration)
        assertNull(applied.alarmRules[0].sound)
        assertEquals(AlarmBackground.PRAYER, applied.settings.alarmBackground)
        assertEquals(Background.NIGHT, applied.wallpaperStyle.background)
        assertEquals(23, applied.wallpaperStyle.size)
        assertTrue(applied.wallpaperStyle.gold)

        // Whitespace + lowercase prefix tolerance
        val wrapped = "  mq1-" + code.drop(4).chunked(10).joinToString("\n ")
        assertEquals(bundle, SettingsShareCodec.decode(wrapped))

        // Error cases
        fun expectError(expected: Class<out ShareCodeException>, block: () -> Unit) {
            try {
                block()
                fail("Expected ${expected.simpleName}")
            } catch (e: ShareCodeException) {
                assertTrue("Expected ${expected.simpleName} but got $e", expected.isInstance(e))
            }
        }
        expectError(ShareCodeException.Empty::class.java) { SettingsShareCodec.decode("   ") }
        expectError(ShareCodeException.InvalidPrefix::class.java) { SettingsShareCodec.decode("BAD-1234") }
        expectError(ShareCodeException.UnsupportedVersion::class.java) { SettingsShareCodec.decode("MQ2-AAAA") }
        expectError(ShareCodeException.InvalidBase64::class.java) { SettingsShareCodec.decode("MQ1-***bad***") }
        val tampered = code.dropLast(1) + if (code.last() == 'A') 'B' else 'A'
        expectError(ShareCodeException.InvalidChecksum::class.java) { SettingsShareCodec.decode(tampered) }
    }

    @Test
    fun shareAndImportUiAllowsChoosingCategoriesOnBothExportAndImport() {
        var importedCode: String? = null
        var importedMask = 0

        composeRule.setContent {
            MeeqatTheme {
                SettingsScreen(
                    settings = AppSettings(),
                    reliability = ReliabilityStatus(true, true, true, true, true),
                    updaterState = UpdaterUiState.Idle,
                    hasSavedToken = false,
                    focusUpdates = false,
                    onRefreshReliability = {},
                    onOpenLocation = {},
                    onSelectTheme = {},
                    onSelectLayout = {},
                    onUpdateSettings = {},
                    onUpdatePrayerNotification = { _, _ -> },
                    onToggleSilentMode = {},
                    onImportCustomAudio = {},
                    onSetLanguage = {},
                    onTestAlarm5s = {},
                    onTestAthan5s = {},
                    onSaveGithubToken = {},
                    onCheckUpdatesNow = {},
                    onDownloadUpdate = {},
                    bottomPadding = 86.dp,
                    onImportShareCode = { code, mask ->
                        importedCode = code
                        importedMask = mask
                    },
                )
            }
        }

        // Open Share & import setup
        composeRule.onNodeWithText("Share & import setup").performScrollTo().performClick()
        composeRule.onNodeWithText("MQ1-", substring = true).performScrollTo().assertIsDisplayed()

        // Switch to Import tab and paste a real macOS code containing macOS extras
        composeRule.onNodeWithText("Import").performScrollTo().performClick()
        composeRule.onNode(hasSetTextAction()).performScrollTo().performTextInput(macOsGoldenWithMacExtras)

        // Platform-specific ignored note is displayed
        composeRule.onNodeWithText("Some options specific to another platform will be ignored.")
            .performScrollTo().assertIsDisplayed()

        // Uncheck "Live wallpaper" so recipient opts out of wallpaper
        composeRule.onNodeWithText("Live wallpaper").performScrollTo().performClick()

        // Tap Import selected
        composeRule.onNodeWithText("Import selected").performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(macOsGoldenWithMacExtras, importedCode)
            assertEquals(0xFF and ShareCategory.WALLPAPER.bitMask.inv(), importedMask)
        }
    }

    @Test
    fun wallpaperShowTextFalseRoundTripsViaTlv12() {
        val hiddenCode = SettingsShareCodec.encode(
            settings = AppSettings(),
            alarmRules = emptyList(),
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = WallpaperStyle(background = Background.SKIES, skies = listOf(NightSky.AURORA), showText = false),
            appLanguageCode = null,
            categories = setOf(ShareCategory.WALLPAPER),
        )
        val visibleCode = SettingsShareCodec.encode(
            settings = AppSettings(),
            alarmRules = emptyList(),
            alarmDefaults = AlarmDefaults(),
            wallpaperStyle = WallpaperStyle(background = Background.SKIES, skies = listOf(NightSky.AURORA), showText = true),
            appLanguageCode = null,
            categories = setOf(ShareCategory.WALLPAPER),
        )
        assertTrue(hiddenCode != visibleCode)

        val decodedHidden = SettingsShareCodec.decode(hiddenCode)
        assertEquals(0, decodedHidden.ignoredPlatformExtrasCount)
        assertEquals(Background.SKIES, decodedHidden.wallpaper?.style?.background)
        assertEquals(listOf(NightSky.AURORA), decodedHidden.wallpaper?.style?.skies)
        assertFalse(decodedHidden.wallpaper?.style?.showText ?: true)

        val decodedVisible = SettingsShareCodec.decode(visibleCode)
        assertTrue(decodedVisible.wallpaper?.style?.showText ?: false)

        val applied = SettingsShareCodec.apply(
            bundle = decodedHidden,
            selectedCategories = setOf(ShareCategory.WALLPAPER),
            currentSettings = AppSettings(),
            currentAlarmRules = emptyList(),
            currentAlarmDefaults = AlarmDefaults(),
            currentWallpaperStyle = WallpaperStyle(showText = true),
            currentLanguageCode = null,
            hasLocalCustomAudio = false,
            hasLocalAlarmPhoto = false,
            hasLocalWallpaperPhoto = false,
        )
        assertFalse(applied.wallpaperStyle.showText)
    }
}
