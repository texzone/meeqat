package com.meeqat.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.model.PrayerType

// Celestial Architectural Craft Color Palette (100% Original)
val ObsidianDeep = Color(0xFF070912)
val ObsidianCard = Color(0xFF101526)
val ObsidianElevated = Color(0xFF171E34)
val ChampagneGold = Color(0xFFDFC086)
val WarmBrass = Color(0xFFC59B57)
val IvoryText = Color(0xFFF6F1E7)
val MutedIvory = Color(0xB8F6F1E7)
val SubtleBorder = Color(0x28DFC086)
val GlassSurface = Color(0xB80E1426)

data class CelestialSkyPalette(
    val zenith: Color,
    val middle: Color,
    val horizon: Color,
    val accent: Color,
    val duneBack: Color,
    val duneFront: Color,
    val isNightSky: Boolean,
)

object CelestialPalettes {
    fun forPrayer(prayer: PrayerType, dynamic: Boolean = true): CelestialSkyPalette {
        if (!dynamic) return isha
        return when (prayer) {
            PrayerType.FAJR -> fajr
            PrayerType.SUNRISE -> sunrise
            PrayerType.DHUHR -> dhuhr
            PrayerType.ASR -> asr
            PrayerType.MAGHRIB -> maghrib
            PrayerType.ISHA, PrayerType.QIYAM -> isha
        }
    }

    val fajr = CelestialSkyPalette(
        zenith = Color(0xFF090E24),
        middle = Color(0xFF1F2B52),
        horizon = Color(0xFF9A596B),
        accent = Color(0xFFEFBFA4),
        duneBack = Color(0xFF1C1730),
        duneFront = Color(0xFF0D0F1E),
        isNightSky = true,
    )
    val sunrise = CelestialSkyPalette(
        zenith = Color(0xFF0F313E),
        middle = Color(0xFF7D5540),
        horizon = Color(0xFFE5B16A),
        accent = Color(0xFFF7D794),
        duneBack = Color(0xFF332325),
        duneFront = Color(0xFF14131D),
        isNightSky = false,
    )
    val dhuhr = CelestialSkyPalette(
        zenith = Color(0xFF133868),
        middle = Color(0xFF2B6DA1),
        horizon = Color(0xFFB3C7D1),
        accent = Color(0xFFF5DFB2),
        duneBack = Color(0xFF18314F),
        duneFront = Color(0xFF0C182B),
        isNightSky = false,
    )
    val asr = CelestialSkyPalette(
        zenith = Color(0xFF1E273B),
        middle = Color(0xFF8C4C30),
        horizon = Color(0xFFD69853),
        accent = Color(0xFFF2CB8D),
        duneBack = Color(0xFF2E1E24),
        duneFront = Color(0xFF12131F),
        isNightSky = false,
    )
    val maghrib = CelestialSkyPalette(
        zenith = Color(0xFF180D24),
        middle = Color(0xFF68223C),
        horizon = Color(0xFFC85D4E),
        accent = Color(0xFFF5B79A),
        duneBack = Color(0xFF241022),
        duneFront = Color(0xFF0E0B18),
        isNightSky = true,
    )
    val isha = CelestialSkyPalette(
        zenith = Color(0xFF060811),
        middle = Color(0xFF111933),
        horizon = Color(0xFF21294A),
        accent = ChampagneGold,
        duneBack = Color(0xFF0D1326),
        duneFront = Color(0xFF070912),
        isNightSky = true,
    )
}

val CormorantFamily = FontFamily(
    Font(R.font.cormorant_regular, FontWeight.Normal),
    Font(R.font.cormorant_semibold, FontWeight.SemiBold),
    Font(R.font.cormorant_bold, FontWeight.Bold),
)

val AmiriFamily = FontFamily(
    Font(R.font.amiri_regular, FontWeight.Normal),
    Font(R.font.amiri_bold, FontWeight.Bold),
)

val PlusJakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_bold, FontWeight.Bold),
)

object MeeqatTypography {
    val displaySerif = TextStyle(
        fontFamily = CormorantFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = 0.2.sp,
    )
    val headlineSerif = TextStyle(
        fontFamily = CormorantFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
    )
    val arabicCalligraphy = TextStyle(
        fontFamily = AmiriFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 34.sp,
    )
    val tabularHero = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        fontFeatureSettings = "tnum",
        letterSpacing = (-0.5).sp,
    )
    val tabularTime = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        fontFeatureSettings = "tnum",
    )
    val titleMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    )
    val bodyMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    val labelLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    )
    val labelMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp,
    )
    val labelSmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.5.sp,
    )
}

private val MeeqatColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = ObsidianDeep,
    secondary = WarmBrass,
    onSecondary = ObsidianDeep,
    background = ObsidianDeep,
    onBackground = IvoryText,
    surface = ObsidianCard,
    onSurface = IvoryText,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = MutedIvory,
    outline = SubtleBorder,
)

private val MaterialTypography = Typography(
    displaySmall = MeeqatTypography.displaySerif,
    headlineSmall = MeeqatTypography.headlineSerif,
    titleMedium = MeeqatTypography.titleMedium,
    bodyMedium = MeeqatTypography.bodyMedium,
    labelLarge = MeeqatTypography.labelLarge,
    labelMedium = MeeqatTypography.labelMedium,
)

@Composable
fun MeeqatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MeeqatColorScheme,
        typography = MaterialTypography,
        content = content,
    )
}
