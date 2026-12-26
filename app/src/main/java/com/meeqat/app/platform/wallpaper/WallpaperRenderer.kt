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
import androidx.core.graphics.withTranslation
import com.meeqat.app.R
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.platform.PrayerSchedule
import java.time.Instant
import kotlin.math.ceil
import kotlin.random.Random

internal data class WallpaperLabel(val prayer: PrayerType, val text: String)

internal class WallpaperCountdown(schedule: PrayerSchedule) {
    val prayer = schedule.upcoming
    private val start = schedule.starts.getValue(prayer)
    private val remaining = (start.toEpochMilli() - schedule.now.toEpochMilli()).coerceAtLeast(1)
    val minutes = (remaining + 59_999) / 60_000
    val sceneRefreshAt: Instant = minOf(schedule.refreshAt, schedule.sceneRefreshAt ?: schedule.refreshAt)
    val refreshAt: Instant = minOf(sceneRefreshAt, start.minusSeconds((minutes - 1) * 60))
    fun nextRefreshAt(showText: Boolean): Instant = if (showText) refreshAt else sceneRefreshAt
    private val customName = schedule.settings.customNameOrNull(prayer)

    fun label(context: Context): WallpaperLabel {
        val locale = context.resources.configuration.locales[0]
        val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE)
        val duration = buildList {
            if (minutes >= 60) add(Measure(minutes / 60, MeasureUnit.HOUR))
            if (minutes % 60 != 0L) add(Measure(minutes % 60, MeasureUnit.MINUTE))
        }
        val name = customName ?: context.getString(prayer.labelRes)
        val text = context.getString(R.string.prayer_countdown, name, format.formatMeasures(*duration.toTypedArray()))
        return WallpaperLabel(prayer, text)
    }
}

internal fun fitRect(w: Float, h: Float, image: Bitmap): RectF {
    val scale = minOf(w / image.width, h / image.height)
    val x = ((w - image.width * scale) / 2).coerceAtLeast(0f)
    val y = ((h - image.height * scale) / 2).coerceAtLeast(0f)
    return RectF(x, y, w - x, h - y)
}

internal fun cropRect(w: Float, h: Float, image: Bitmap, crop: Int): RectF {
    val scale = maxOf(w / image.width, h / image.height)
    val width = image.width * scale
    val height = image.height * scale
    val x = (w - width) * crop / 100
    val y = (h - height) * crop / 100
    return RectF(x, y, x + width, y + height)
}

// The same geometry drives the service, editor, taps and one-pixel nudges.
// Keep a small allowance for text bearings. The full label can reach every edge.
internal data class LabelPlacement(val width: Float, val height: Float, val lineWidth: Float, val lineHeight: Float) {
    private val padding = minOf(width, height) * .005f
    private val minY = (lineHeight / 2 + padding).coerceAtMost(height / 2)

    fun bounds(style: WallpaperStyle): RectF {
        val margin = style.inset * width
        val left = (margin + (width - 2 * margin - lineWidth) * style.x)
            .coerceIn(padding, (width - lineWidth - padding).coerceAtLeast(padding))
        val top = (height * style.y).coerceIn(minY, height - minY) - lineHeight / 2
        return RectF(left, top, left + lineWidth, top + lineHeight)
    }

    fun place(style: WallpaperStyle, centerX: Float, centerY: Float): WallpaperStyle {
        // Anchor the nearer edge, so changing the length of the prayer name or
        // duration only grows the line away from that edge. Center stays centered.
        val edge = when {
            centerX < width / 2 - .01f -> 0f
            centerX > width / 2 + .01f -> 1f
            else -> .5f
        }
        val margin = minOf(centerX, width - centerX) - lineWidth / 2
        return style.copy(
            x = edge,
            y = centerY.coerceIn(minY, height - minY) / height,
            inset = margin.coerceAtLeast(padding) / width,
        )
    }

    fun move(style: WallpaperStyle, dx: Float, dy: Float): WallpaperStyle {
        val current = bounds(style)
        val moved = place(style, current.centerX() + dx, current.centerY() + dy)
        return if (dx == 0f) style.copy(y = moved.y) else moved
    }
}

internal fun Canvas.drawWallpaper(style: WallpaperStyle, image: Bitmap?, label: WallpaperLabel?,
    w: Float = width.toFloat(), h: Float = height.toFloat(),
): RectF {
    drawBackground(style, image, w, h)
    if (!style.showText || label == null) return RectF()
    return WallpaperLine(style, label, w, h).draw(this, style)
}

internal fun Canvas.drawBackground(style: WallpaperStyle, image: Bitmap?, w: Float, h: Float) {
    if (image == null) {
        drawNight(w, h)
    } else {
        drawColor(Color.BLACK)
        val fit = style.background == Background.PHOTO && style.fitPhoto
        val rect = if (fit) fitRect(w, h, image) else cropRect(w, h, image, style.crop)
        if (fit && (rect.top > .5f || rect.left > .5f)) {
            // Extend a subdued color sampled from each edge into the unused space.
            // Draw the complete photo once, without stretching or clipping it.
            val tall = rect.top > rect.left
            fun edge(far: Boolean): Int {
                val end = if (far) 1 else 0
                var r = 0
                var g = 0
                var b = 0
                for (i in 0 until 16) {
                    val x = if (tall) image.width * i / 16 else (image.width - 1) * end
                    val y = if (tall) (image.height - 1) * end else image.height * i / 16
                    val color = image.getPixel(x, y)
                    r += Color.red(color)
                    g += Color.green(color)
                    b += Color.blue(color)
                }
                return Color.rgb(r / 32, g / 32, b / 32)
            }
            val backdrop = Paint(Paint.DITHER_FLAG).apply {
                shader = LinearGradient(0f, 0f, if (tall) 0f else w, if (tall) h else 0f,
                    edge(false), edge(true), Shader.TileMode.CLAMP)
            }
            drawRect(0f, 0f, w, h, backdrop)
        }
        drawBitmap(image, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
        if (style.background != Background.PHOTO) drawColor(0x40000918)
    }
}

// Measure once per label or size change. Moving it only translates the same graphics.
internal class WallpaperLine(style: WallpaperStyle, private val label: WallpaperLabel, w: Float, h: Float) {
    val frame: LabelPlacement
    private val layout: StaticLayout
    private val symbolSize: Float
    private val textOffset: Float

    init {
        val unit = minOf(w, h) / 390f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(if (style.serif) "serif" else "sans-serif-medium", Typeface.NORMAL)
            color = if (style.gold) 0xffffdc97.toInt() else Color.WHITE
            textSize = style.size * unit
            setShadowLayer(3f * unit, 0f, unit, Color.BLACK)
        }
        val text = label.text.replace('\n', ' ')
        val maxWidth = w * 0.90f
        // Fit, position and drag the symbol and text as one line.
        val symbolEm = 1.08f
        val gapEm = .32f
        val desired = Layout.getDesiredWidth(text, paint) + paint.textSize * (symbolEm + gapEm)
        if (desired > maxWidth) paint.textSize = maxOf(13 * unit, paint.textSize * maxWidth / desired)
        symbolSize = paint.textSize * symbolEm
        textOffset = symbolSize + paint.textSize * gapEm
        val textWidth = ceil(Layout.getDesiredWidth(text, paint)).toInt()
            .coerceAtMost((maxWidth - textOffset).toInt()).coerceAtLeast(1)
        layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
            .setIncludePad(false).setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build()
        val lineWidth = textOffset + textWidth
        val lineHeight = maxOf(layout.height.toFloat(), symbolSize)
        frame = LabelPlacement(w, h, lineWidth, lineHeight)
    }

    fun draw(canvas: Canvas, style: WallpaperStyle): RectF {
        val bounds = frame.bounds(style)
        canvas.withTranslation(bounds.left, bounds.centerY() - symbolSize / 2) {
            drawPrayerSymbol(label.prayer, symbolSize, layout.paint)
        }
        canvas.withTranslation(bounds.left + textOffset, bounds.centerY() - layout.height / 2) {
            layout.draw(this)
        }
        return bounds
    }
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
