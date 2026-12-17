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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.meeqat.app.MainActivity
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class MediumMeeqatWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = SettingsRepository(context).getCurrent()
        val now = Instant.now()
        val zone = settings.location.zoneId
        val today = LocalDate.now(zone)
        val yTimes = PrayerCalculationEngine.calculateDay(today.minusDays(1), settings)
        val tTimes = PrayerCalculationEngine.calculateDay(today, settings)
        val tmTimes = PrayerCalculationEngine.calculateDay(today.plusDays(1), settings)
        val active = PrayerCalculationEngine.resolveActivePrayer(now, yTimes, tTimes, tmTimes)
        val isPostMidnightBeforeFajr = now.isBefore(tTimes.fajr)
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(zone)

        val rows = PrayerType.entries.map { p ->
            val label = settings.customNameOrNull(p) ?: context.getString(p.labelRes)
            Triple(p, label, timeFmt.format(tTimes.timeFor(p)))
        }

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(Color(0xFF090E20))
                    .cornerRadius(20.dp)
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(14.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically,
                ) {
                    Text(
                        text = settings.location.name.ifBlank { "Meeqat" },
                        style = TextStyle(color = ColorProvider(Color(0xFFDFC086)), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        rows.take(3).forEach { (p, name, t) ->
                            val isActive = !isPostMidnightBeforeFajr && p == active.currentPrayer
                            val color = if (isActive) Color(0xFFDFC086) else Color(0xE6FFFFFF)
                            Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(name, style = TextStyle(color = ColorProvider(color), fontSize = 12.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal), maxLines = 1)
                                Spacer(GlanceModifier.defaultWeight())
                                Text(t, style = TextStyle(color = ColorProvider(color), fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                            }
                        }
                    }
                    Spacer(GlanceModifier.width(12.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        rows.drop(3).forEach { (p, name, t) ->
                            val isActive = !isPostMidnightBeforeFajr && p == active.currentPrayer
                            val color = if (isActive) Color(0xFFDFC086) else Color(0xE6FFFFFF)
                            Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(name, style = TextStyle(color = ColorProvider(color), fontSize = 12.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal), maxLines = 1)
                                Spacer(GlanceModifier.defaultWeight())
                                Text(t, style = TextStyle(color = ColorProvider(color), fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

class MediumMeeqatWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MediumMeeqatWidget()
}
