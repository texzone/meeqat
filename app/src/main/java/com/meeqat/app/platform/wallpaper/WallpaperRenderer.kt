package com.meeqat.app.platform.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.meeqat.app.R
import com.meeqat.app.platform.PrayerSchedule
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

internal class WallpaperCountdown(schedule: PrayerSchedule) {
    val prayer = schedule.upcoming
    private val start = schedule.starts.getValue(prayer)
    private val remaining = (start.toEpochMilli() - schedule.now.toEpochMilli()).coerceAtLeast(1)
    val minutes = (remaining + 59_999) / 60_000
    val refreshAt: Instant = minOf(schedule.refreshAt, start.minusSeconds((minutes - 1) * 60))
    private val customName = schedule.settings.customNameOrNull(prayer)

    fun label(context: Context): String {
        val locale = context.resources.configuration.locales[0]
        val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
        val duration = buildList {
            if (minutes >= 60) add(Measure(minutes / 60, MeasureUnit.HOUR))
            if (minutes % 60 != 0L) add(Measure(minutes % 60, MeasureUnit.MINUTE))
        }
        val name = customName ?: context.getString(prayer.labelRes)
        return context.getString(R.string.prayer_countdown, name, format.formatMeasures(*duration.toTypedArray()))
    }
}

internal fun cropRect(w: Float, h: Float, image: Bitmap, crop: Int): RectF {
    val scale = maxOf(w / image.width, h / image.height)
    val width = image.width * scale
    val height = image.height * scale
    val x = (w - width) * crop / 100
    val y = (h - height) * crop / 100
    return RectF(x, y, x + width, y + height)
}

// Use the same coordinates for touch placement, preview and the Android wallpaper surface.
// A horizontal bias keeps both ends of a changing label inside the screen.
internal fun WallpaperStyle.place(touchX: Float, touchY: Float, width: Float, height: Float, labelWidth: Float): WallpaperStyle {
    val margin = width * 0.05f
    val travel = (width - 2 * margin - labelWidth).coerceAtLeast(1f)
    return copy(
        x = (100 * (touchX - margin - labelWidth / 2) / travel).roundToInt().coerceIn(0, 100),
        y = (100 * touchY / height).roundToInt().coerceIn(4, 96),
    )
}

internal fun Canvas.drawWallpaper(style: WallpaperStyle, image: Bitmap?, label: String,
    w: Float = width.toFloat(), h: Float = height.toFloat(),
): RectF {
    val unit = minOf(w, h) / 390f
    if (image == null) {
        drawNight(w, h)
    } else {
        drawColor(Color.BLACK)
        drawBitmap(image, null, cropRect(w, h, image, style.crop), Paint(Paint.FILTER_BITMAP_FLAG))
        if (style.background != Background.PHOTO) drawColor(0x40000918)
    }

    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(if (style.serif) "serif" else "sans-serif-medium", Typeface.NORMAL)
        color = if (style.gold) 0xffffdc97.toInt() else Color.WHITE
        textSize = style.size * unit
        setShadowLayer(3f * unit, 0f, unit, Color.BLACK)
    }
    val text = label.replace('\n', ' ')
    val maxWidth = w * 0.90f
    val desired = Layout.getDesiredWidth(text, paint)
    if (desired > maxWidth) paint.textSize = maxOf(13 * unit, paint.textSize * maxWidth / desired)
    // Bound the layout itself. Shaping a truncated RTL string can change its width.
    val lineWidth = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtMost(maxWidth.toInt()).coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, lineWidth)
        .setIncludePad(false).setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build()
    val left = w * 0.05f + (maxWidth - lineWidth) * style.x / 100
    val top = (h * style.y / 100 - layout.height / 2f).coerceIn(0f, (h - layout.height).coerceAtLeast(0f))
    save()
    translate(left, top)
    layout.draw(this)
    restore()
    return RectF(left, top, left + lineWidth, top + layout.height)
}

private fun Canvas.drawNight(w: Float, h: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 0f, h,
        intArrayOf(0xff030717.toInt(), 0xff12284a.toInt(), 0xff456584.toInt(), 0xffe2a576.toInt()),
        floatArrayOf(0f, .57f, .77f, .90f), Shader.TileMode.CLAMP)
    drawRect(0f, 0f, w, h, paint)
    paint.shader = null
    val random = Random(379)
    val unit = minOf(w, h) / 390
    repeat(135) {
        paint.color = Color.argb(random.nextInt(45, 185), 240, 238, 224)
        drawCircle(w * random.nextFloat(), h * .78f * random.nextFloat(), unit * (.3f + random.nextFloat() * .6f), paint)
    }
    val cx = w * .79f
    val cy = h * .18f
    val moon = Path().apply {
        addCircle(cx, cy, 19 * unit, Path.Direction.CW)
        op(Path().apply { addCircle(cx + 7 * unit, cy - 6 * unit, 18 * unit, Path.Direction.CW) }, Path.Op.DIFFERENCE)
    }
    paint.color = 0xffffe8ba.toInt()
    drawPath(moon, paint)
    for ((index, color) in listOf(0xff2f3f59, 0xff16243c, 0xff080f20).withIndex()) {
        val y = h * (.84f + index * .04f)
        val rise = (if (index == 1) -1 else 1) * h * .08f
        paint.color = color.toInt()
        drawPath(Path().apply {
            moveTo(0f, y - rise)
            cubicTo(.38f * w, y - rise * .72f, .55f * w, y + rise, w, y - .4f * rise)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }, paint)
    }
}
