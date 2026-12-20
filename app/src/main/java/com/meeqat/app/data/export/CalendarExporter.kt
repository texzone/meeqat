package com.meeqat.app.data.export

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.CalendarContract
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.domain.prayer.TIMETABLE_MONTHS
import com.meeqat.app.domain.prayer.timetableDays
import com.meeqat.app.locationLabel
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CalendarExporter {

    private const val DEDICATED_CALENDAR_NAME = "Meeqat — Prayer Times"
    private const val LOCAL_ACCOUNT_NAME = "MeeqatLocal"

    fun generateCsvString(
        settings: AppSettings,
        prayerNameResolver: (PrayerType) -> String,
        startMonth: YearMonth = YearMonth.now(settings.location.zoneId),
        monthCount: Int = TIMETABLE_MONTHS,
        locale: Locale = Locale.getDefault(),
        title: String = "Meeqat Prayer Timetable - ${settings.location.name}",
        dayLabel: String = "Day",
        hijriLabel: String = "Hijri",
    ): String {
        val zone = settings.location.zoneId
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
        val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
        val sb = StringBuilder()
        sb.appendLine(title)

        for (mOffset in 0 until monthCount) {
            val ym = startMonth.plusMonths(mOffset.toLong())
            sb.appendLine(ym.atDay(1).format(monthFmt))
            val headers = listOf(dayLabel, hijriLabel) + PrayerType.dailyPrayers.map(prayerNameResolver)
            sb.appendLine(headers.joinToString(","))

            for (day in timetableDays(ym, settings, locale)) {
                val cols = listOf(day.date.dayOfMonth.toString(), "${day.hijri.day}/${day.hijri.month}") +
                    PrayerType.dailyPrayers.map { p -> timeFmt.format(day.times.timeFor(p)) }
                sb.appendLine(cols.joinToString(","))
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    suspend fun writeCsvFile(
        context: Context,
        settings: AppSettings,
        prayerNameResolver: (PrayerType) -> String,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "meeqat-timetable.csv")
        file.writeText(generateCsvString(
            settings, prayerNameResolver,
            locale = context.resources.configuration.locales[0],
            title = context.getString(R.string.timetable_title) + " · " + context.locationLabel(settings.location),
            dayLabel = context.getString(R.string.day),
            hijriLabel = context.getString(R.string.hijri_calendar),
        ), Charsets.UTF_8)
        file
    }

    suspend fun writePdfFile(
        context: Context,
        settings: AppSettings,
        prayerNameResolver: (PrayerType) -> String,
        startMonth: YearMonth = YearMonth.now(settings.location.zoneId),
        monthCount: Int = TIMETABLE_MONTHS,
        locale: Locale = context.resources.configuration.locales[0],
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "meeqat-timetable.pdf")
        val zone = settings.location.zoneId
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
        val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", locale)

        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 24, 48)
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 96, 70)
            textSize = 10f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 232, 200)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerBgPaint = Paint().apply { color = Color.rgb(12, 18, 38) }
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(28, 30, 38)
            textSize = 9.2f
        }
        val altRowBgPaint = Paint().apply { color = Color.rgb(246, 244, 239) }
        val linePaint = Paint().apply {
            color = Color.rgb(218, 212, 198)
            strokeWidth = 0.5f
        }

        val margin = 36f
        val colX = floatArrayOf(margin + 6f, 78f, 124f, 197f, 270f, 343f, 416f, 489f)

        try {
            for (mOffset in 0 until monthCount) {
                val ym = startMonth.plusMonths(mOffset.toLong())
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, mOffset + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                val monthTitle = ym.atDay(1).format(monthFmt)
                canvas.drawText(monthTitle, margin, 46f, titlePaint)
                canvas.drawText(
                    "${settings.location.name}  •  Meeqat",
                    margin,
                    62f,
                    subtitlePaint,
                )

                var y = 78f
                canvas.drawRect(margin, y, pageWidth - margin, y + 22f, headerBgPaint)
                val headers = listOf(context.getString(R.string.day), context.getString(R.string.hijri_day)) +
                    PrayerType.dailyPrayers.map(prayerNameResolver)
                headers.forEachIndexed { idx, label -> canvas.drawText(label, colX[idx], y + 15f, headerPaint) }
                y += 22f

                // Leave room for 31 days and up to three Hijri headings on one page.
                val rowHeight = 21f
                for (day in timetableDays(ym, settings, locale)) {
                    day.hijriHeading?.let { heading ->
                        canvas.drawText(heading, colX[0], y + 13f, subtitlePaint)
                        y += 18f
                    }
                    val number = day.date.dayOfMonth
                    if (number % 2 == 0) canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, altRowBgPaint)
                    canvas.drawText(number.toString(), colX[0], y + 15f, rowPaint)
                    canvas.drawText(day.hijri.day.toString(), colX[1], y + 15f, rowPaint)
                    PrayerType.dailyPrayers.forEachIndexed { idx, p ->
                        canvas.drawText(timeFmt.format(day.times.timeFor(p)), colX[idx + 2], y + 15f, rowPaint)
                    }
                    canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, linePaint)
                    y += rowHeight
                }
                pdf.finishPage(page)
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        file
    }

    suspend fun syncToDeviceCalendar(
        context: Context,
        settings: AppSettings,
        prayers: Set<PrayerType>,
        monthsAhead: Int,
        alertMinutesBefore: Int?,
        prayerNameResolver: (PrayerType) -> String,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val calendarId = findDedicatedCalendarId(context) ?: createDedicatedCalendar(context)
                ?: error("Unable to create local calendar")

            resolver.delete(
                CalendarContract.Events.CONTENT_URI,
                "${CalendarContract.Events.CALENDAR_ID} = ?",
                arrayOf(calendarId.toString()),
            )

            val zone = settings.location.zoneId
            val startDate = LocalDate.now(zone)
            val endDate = startDate.plusMonths(monthsAhead.toLong())
            var date = startDate
            var created = 0

            while (!date.isAfter(endDate)) {
                val times = PrayerCalculationEngine.calculateDay(date, settings)
                for (prayer in PrayerType.dailyPrayers) {
                    if (prayer !in prayers) continue
                    val startMs = times.timeFor(prayer).toEpochMilli()
                    val values = ContentValues().apply {
                        put(CalendarContract.Events.CALENDAR_ID, calendarId)
                        put(CalendarContract.Events.TITLE, prayerNameResolver(prayer))
                        put(CalendarContract.Events.DESCRIPTION, context.getString(R.string.prayer_notification))
                        put(CalendarContract.Events.EVENT_LOCATION, context.locationLabel(settings.location))
                        put(CalendarContract.Events.DTSTART, startMs)
                        put(CalendarContract.Events.DTEND, startMs + 25 * 60_000L)
                        put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
                    }
                    val eventUri = resolver.insert(CalendarContract.Events.CONTENT_URI, values)
                    if (eventUri != null) {
                        created++
                        if (alertMinutesBefore != null) {
                            val eventId = ContentUris.parseId(eventUri)
                            val remValues = ContentValues().apply {
                                put(CalendarContract.Reminders.EVENT_ID, eventId)
                                put(CalendarContract.Reminders.MINUTES, alertMinutesBefore)
                                put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                            }
                            resolver.insert(CalendarContract.Reminders.CONTENT_URI, remValues)
                        }
                    }
                }
                date = date.plusDays(1)
            }
            created
        }
    }

    suspend fun removeDeviceCalendar(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val id = findDedicatedCalendarId(context) ?: return@runCatching
            val deleteUri = asSyncAdapter(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, id))
            context.contentResolver.delete(deleteUri, null, null)
            Unit
        }
    }

    fun hasDedicatedCalendar(context: Context): Boolean =
        runCatching { findDedicatedCalendarId(context) != null }.getOrDefault(false)

    private fun findDedicatedCalendarId(context: Context): Long? {
        val projection = arrayOf(CalendarContract.Calendars._ID)
        val selection = "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} = ?"
        return context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            arrayOf(DEDICATED_CALENDAR_NAME),
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    private fun createDedicatedCalendar(context: Context): Long? {
        val values = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT_NAME)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, DEDICATED_CALENDAR_NAME)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, DEDICATED_CALENDAR_NAME)
            put(CalendarContract.Calendars.CALENDAR_COLOR, Color.rgb(212, 175, 106))
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, LOCAL_ACCOUNT_NAME)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
        }
        val uri = context.contentResolver.insert(asSyncAdapter(CalendarContract.Calendars.CONTENT_URI), values)
        return uri?.let { ContentUris.parseId(it) }
    }

    private fun asSyncAdapter(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT_NAME)
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()
}
