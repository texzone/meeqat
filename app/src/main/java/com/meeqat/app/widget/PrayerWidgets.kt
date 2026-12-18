package com.meeqat.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.meeqat.app.MainActivity
import com.meeqat.app.R
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.localized
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Keep the original receiver names so existing home screen placements survive updates.
class SmallMeeqatWidgetReceiver : MeeqatWidgetProvider()
class MediumMeeqatWidgetReceiver : MeeqatWidgetProvider()
class PrayerStripWidgetReceiver : MeeqatWidgetProvider()

abstract class MeeqatWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAsync(context)
    override fun onDisabled(context: Context) = refreshAsync(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refreshAsync(context)
}

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshAsync(context)
}

private fun BroadcastReceiver.refreshAsync(context: Context) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            PrayerWidgets.refresh(context.applicationContext.localized())
        } finally {
            pending.finish()
        }
    }
}

internal class WidgetSchedule(val settings: AppSettings, val now: Instant) {
    val elapsedAtCalculation = SystemClock.elapsedRealtime()
    val zone = settings.location.zoneId
    private val date = now.atZone(zone).toLocalDate()
    private val yesterday = PrayerCalculationEngine.calculateDay(date.minusDays(1), settings)
    val today = PrayerCalculationEngine.calculateDay(date, settings)
    private val tomorrow = PrayerCalculationEngine.calculateDay(date.plusDays(1), settings)
    val active = PrayerCalculationEngine.resolveActivePrayer(now, yesterday, today, tomorrow)

    // Pair each clock with the very same occurrence as its timer, including after Isha.
    private val dayAfter by lazy { PrayerCalculationEngine.calculateDay(date.plusDays(2), settings) }
    val starts = PrayerType.obligatoryPrayers.associateWith { prayer ->
        listOf(yesterday, today, tomorrow).firstOrNull { it.timeFor(prayer) > now }?.timeFor(prayer)
            ?: dayAfter.timeFor(prayer)
    }
    val upcoming = starts.minBy { it.value }.key
    val refreshAt = (starts.values + active.nextPrayerStart + tomorrow.localDate.atStartOfDay(zone).toInstant())
        .filter { it > now }.min()
}

internal object PrayerWidgets {
    private val lock = Mutex()
    private val layouts = mapOf(
        SmallMeeqatWidgetReceiver::class.java to R.layout.widget_small,
        MediumMeeqatWidgetReceiver::class.java to R.layout.widget_medium,
        PrayerStripWidgetReceiver::class.java to R.layout.widget_strip,
    )

    suspend fun refresh(context: Context) = lock.withLock {
        try {
            val manager = AppWidgetManager.getInstance(context) ?: return@withLock
            val installed = layouts.mapNotNull { (provider, layout) ->
                val ids = manager.getAppWidgetIds(ComponentName(context, provider))
                if (ids.isEmpty()) null else ids to layout
            }
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return@withLock
            val change = PendingIntent.getBroadcast(
                context, 0, Intent(context, WidgetRefreshReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            if (installed.isEmpty()) {
                alarms.cancel(change)
                return@withLock
            }
            val schedule = WidgetSchedule(SettingsRepository(context).getCurrent(), Instant.now())
            // Native chronometers tick in the launcher. Only refresh the data at a transition.
            val at = schedule.refreshAt.toEpochMilli()
            if (ScheduleCoordinator.canScheduleExactAlarms(context)) {
                alarms.setExact(AlarmManager.RTC, at, change)
            } else {
                alarms.set(AlarmManager.RTC, at, change)
            }
            installed.forEach { (ids, layout) ->
                ids.forEach { id ->
                    val options = manager.getAppWidgetOptions(id)
                    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val width = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    val height = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    val aspect = if (width > 0 && height > 0) width.toFloat() / height else null
                    manager.updateAppWidget(id, render(context, layout, schedule, aspect))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("MeeqatWidgets", "Could not refresh widgets", error)
        }
    }

    internal fun render(
        context: Context,
        layout: Int,
        schedule: WidgetSchedule,
        aspect: Float? = null,
    ): RemoteViews = with(schedule) {
        val strip = layout == R.layout.widget_strip
        val small = layout == R.layout.widget_small
        val pattern = if (strip || DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        val clock = DateTimeFormatter.ofPattern(pattern, context.resources.configuration.locales[0]).withZone(zone)
        fun label(p: PrayerType) = settings.customNameOrNull(p) ?: context.getString(p.labelRes)
        fun RemoteViews.countdown(start: Instant) {
            val base = elapsedAtCalculation + start.toEpochMilli() - now.toEpochMilli()
            setChronometerCountDown(R.id.widget_remaining, true)
            setChronometer(R.id.widget_remaining, base, if (strip) null else context.getString(R.string.widget_in), true)
        }

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        RemoteViews(context.packageName, layout).apply {
            setOnClickPendingIntent(R.id.widget_root, open)
            setImageViewBitmap(R.id.widget_sky, WidgetSky.draw(layout, schedule, aspect))
            if (!strip) {
                setTextViewText(R.id.widget_city, settings.location.name)
                val next = label(active.nextPrayer)
                val heading = if (small) next else "$next  ${clock.format(active.nextPrayerStart)}"
                setTextViewText(R.id.widget_label, context.getString(R.string.widget_next, heading))
                countdown(active.nextPrayerStart)
            }
            if (small) {
                setTextViewText(R.id.widget_time, clock.format(active.nextPrayerStart))
                setTextViewText(R.id.widget_current, context.getString(R.string.widget_now, label(active.currentPrayer)))
                return@apply
            }
            removeAllViews(R.id.widget_prayers)
            if (!strip) removeAllViews(R.id.widget_evening)
            val prayers = if (strip) PrayerType.obligatoryPrayers else PrayerType.dailyPrayers
            prayers.forEachIndexed { index, prayer ->
                val start = if (strip) starts.getValue(prayer) else today.timeFor(prayer)
                val cell = RemoteViews(context.packageName, R.layout.widget_prayer).apply {
                    setTextViewText(R.id.widget_label, label(prayer))
                    setTextViewText(R.id.widget_time, clock.format(start))
                    if (strip) {
                        val tomorrow = start.atZone(zone).toLocalDate() > today.localDate
                        setTextViewText(R.id.widget_icon_space, if (tomorrow) "+1" else "")
                        if ((prayer == PrayerType.FAJR || prayer == PrayerType.DHUHR) && settings.dynamicSkyTheme) {
                            setTextColor(R.id.widget_icon_space, 0xff142e53.toInt())
                        }
                        countdown(start)
                    } else {
                        setViewVisibility(R.id.widget_icon_space, View.GONE)
                        setViewVisibility(R.id.widget_remaining, View.GONE)
                        val current = prayer == active.currentPrayer && now >= today.fajr
                        setTextColor(R.id.widget_label, if (current) 0xffffda93.toInt() else 0xffcacad6.toInt())
                        if (current) setTextColor(R.id.widget_time, 0xffffda93.toInt())
                    }
                }
                addView(if (strip || index < 3) R.id.widget_prayers else R.id.widget_evening, cell)
            }
        }
    }
}
