package com.meeqat.app.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.meeqat.app.MainActivity
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class SmallMeeqatWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = SettingsRepository(context).getCurrent()
        val now = Instant.now()
        val zone = settings.location.zoneId
        val today = LocalDate.now(zone)
        val yTimes = PrayerCalculationEngine.calculateDay(today.minusDays(1), settings)
        val tTimes = PrayerCalculationEngine.calculateDay(today, settings)
        val tmTimes = PrayerCalculationEngine.calculateDay(today.plusDays(1), settings)
        val active = PrayerCalculationEngine.resolveActivePrayer(now, yTimes, tTimes, tmTimes)

        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)
        val currentName = settings.customNameOrNull(active.currentPrayer) ?: context.getString(active.currentPrayer.labelRes)
        val nextName = settings.customNameOrNull(active.nextPrayer) ?: context.getString(active.nextPrayer.labelRes)
        val nextTimeStr = timeFmt.format(active.nextPrayerStart)

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(Color(0xFF0B1024))
                    .cornerRadius(20.dp)
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(14.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Text(
                    text = settings.location.name.ifBlank { "Meeqat" },
                    style = TextStyle(color = ColorProvider(Color(0xFFDFC086)), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = currentName,
                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 21.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = "Next · $nextName",
                    style = TextStyle(color = ColorProvider(Color(0xCCFFFFFF)), fontSize = 11.sp),
                    maxLines = 1,
                )
                Text(
                    text = nextTimeStr,
                    style = TextStyle(color = ColorProvider(Color(0xFFDFC086)), fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

class SmallMeeqatWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallMeeqatWidget()
}
