package com.meeqat.app.ui.screens

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.shortDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import kotlinx.coroutines.delay

internal enum class PreviewClock { SMALL, LARGE, HIDDEN }
internal enum class PreviewAlerts { ICONS, CARDS, HIDDEN }

// SystemUI's public resource table may include device overlays. Names are optional
// and vary by Android release. Fall back to AOSP's default clock dimensions in dp.
@SuppressLint("DiscouragedApi")
private class ClockMetrics(context: Context) {
    private val systemUi = runCatching {
        context.packageManager.getResourcesForApplication("com.android.systemui")
    }.getOrNull()

    private fun dimension(name: String, fallback: Int): Dp {
        val res = systemUi ?: return fallback.dp
        val id = res.getIdentifier(name, "dimen", "com.android.systemui")
        return try {
            if (id == 0) fallback.dp else (res.getDimension(id) / res.displayMetrics.density).dp
        } catch (_: Resources.NotFoundException) {
            fallback.dp
        }
    }

    val start = dimension("clock_padding_start", 28)
    val compactSize = dimension("small_clock_text_size", 86)
    val compactHeight = dimension("small_clock_height", 114)
    val compactPadding = dimension("small_clock_padding_top", 28)
    val largeSize = dimension("large_clock_text_size", 150)
    val dateHeight = dimension("date_weather_view_height", 24)
    val dateOffset = dimension("keyguard_smartspace_top_offset", 12)
    val lockMargin = dimension("lock_icon_margin_bottom", 74)
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
internal fun LockScreenGuide(clock: PreviewClock, notifications: PreviewAlerts) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val metrics = remember(context, config) { ClockMetrics(context) }
    val locale = Resources.getSystem().configuration.locales[0]
    val zone = ZoneId.systemDefault()
    val clock24 = DateFormat.is24HourFormat(context)
    val format = remember(locale, zone, clock24) {
        DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm", locale)
            .withDecimalStyle(DecimalStyle.of(locale)).withZone(zone)
    }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(60_000 - now.toEpochMilli() % 60_000)
        }
    }
    val alarm = remember(now) {
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.let {
            DateFormat.getTimeFormat(context).format(java.util.Date(it.triggerTime))
        }
    }
    val time = format.format(now)
    val date = shortDateFormat(locale).withZone(zone).format(now)
    val status = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val shadow = Shadow(color = Color.Black.copy(alpha = .65f), blurRadius = 5f)
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val large = clock == PreviewClock.LARGE
        val compact = clock == PreviewClock.SMALL
        val dateTop = status + (if (compact) metrics.compactHeight else 0.dp) + metrics.dateOffset
        if (clock != PreviewClock.HIDDEN) {
            val font = if (large) minOf(metrics.largeSize, maxHeight * .2f, maxWidth * .42f)
                else minOf(metrics.compactSize, maxWidth * .215f)
            val fontSize = with(LocalDensity.current) { font.toSp() }
            val placement = if (large) Modifier.align(Alignment.Center).offset(y = metrics.dateHeight * 1.25f)
                else Modifier.padding(start = metrics.start, top = status + metrics.compactPadding)
            val largeTime = time.padStart(5, DecimalStyle.of(locale).zeroDigit).replace(':', '\n')
            Text(if (large) largeTime else time, placement,
                style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light,
                    textAlign = TextAlign.Center, color = Color.White, fontSize = fontSize,
                    lineHeight = fontSize, shadow = shadow), softWrap = false)
            Row(Modifier.padding(start = metrics.start + 4.dp, top = dateTop).height(metrics.dateHeight),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(date, style = TextStyle(color = Color.White, fontSize = 16.sp, shadow = shadow))
                if (alarm != null) {
                    Icon(Icons.Rounded.Alarm, null, Modifier.size(17.dp), tint = Color.White)
                    Text(alarm, style = TextStyle(color = Color.White, fontSize = 16.sp, shadow = shadow))
                }
            }
            val bubble = Color(0xB02C263A)
            Icon(Icons.Rounded.Lock, null, Modifier.align(Alignment.BottomCenter)
                .padding(bottom = metrics.lockMargin).size(48.dp).background(bubble, CircleShape).padding(13.dp), Color.White)
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                for (icon in listOf(Icons.Rounded.FlashlightOn, Icons.Rounded.CameraAlt)) {
                    Icon(icon, null, Modifier.size(48.dp).background(bubble, CircleShape).padding(12.dp), Color.White)
                }
            }
        }
        val top = dateTop + (if (clock == PreviewClock.HIDDEN) 0.dp else metrics.dateHeight) + 18.dp
        when (notifications) {
            PreviewAlerts.ICONS -> Row(Modifier.offset(x = 16.dp, y = top)
                .background(Color(0xDB30243D), CircleShape).padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (icon in listOf(Icons.Rounded.Email, Icons.Rounded.Chat, Icons.Rounded.Notifications)) {
                    Icon(icon, null, Modifier.size(16.dp), Color.White)
                }
            }
            PreviewAlerts.CARDS -> Column(Modifier.padding(horizontal = 16.dp).offset(y = top),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SampleCard(Icons.Rounded.Chat, .76f)
                SampleCard(Icons.Rounded.Email, .53f)
            }
            PreviewAlerts.HIDDEN -> Unit
        }
    }
}

@Composable
private fun SampleCard(icon: ImageVector, fraction: Float) {
    Row(Modifier.fillMaxWidth().heightIn(min = 82.dp).background(Color(0xF0ECE9F4), RoundedCornerShape(22.dp))
        .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(34.dp).background(Color(0xFF62538B), CircleShape).padding(7.dp), Color.White)
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(stringResource(R.string.wall_sample), color = Color(0xFF272330), fontSize = 14.sp)
            Spacer(Modifier.fillMaxWidth(fraction).height(6.dp).background(Color(0x36312941), CircleShape))
        }
    }
}
