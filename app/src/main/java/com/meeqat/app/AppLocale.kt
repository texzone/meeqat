package com.meeqat.app

import android.content.Context
import android.os.Build
import android.os.UserManager
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.meeqat.app.domain.model.LocationConfig
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

// AppCompat applies per-app locales only to activities on older Android releases.
// Before first unlock, avoid reading credential-protected language preferences.
fun Context.localized(): Context =
    if (Build.VERSION.SDK_INT >= 33 || getSystemService(UserManager::class.java)?.isUserUnlocked != true) this
    else ContextCompat.getContextForLanguage(this)

fun Context.locationLabel(location: LocationConfig): String =
    if (location.name == "Makkah, SA" && location.countryCode == "SA") getString(R.string.makkah) else location.name

fun clockFormat(zone: ZoneId, locale: Locale, is24h: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (is24h) "Hm" else "hm"), locale)
        .withDecimalStyle(DecimalStyle.of(locale)).withZone(zone)

fun shortDateFormat(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMEd"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))

@Composable
fun rememberClockFormat(zone: ZoneId): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    val is24h = DateFormat.is24HourFormat(LocalContext.current)
    return remember(zone, locale, is24h) { clockFormat(zone, locale, is24h) }
}
