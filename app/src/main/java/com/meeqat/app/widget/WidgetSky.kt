package com.meeqat.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.meeqat.app.R
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.platform.PrayerSchedule
import com.meeqat.app.ui.theme.ChampagneGold
import kotlin.random.Random

/** Only scenery is rasterized. The launcher lays out native text and runs the clocks. */
internal object WidgetSky {
    private class Sky(
        val top: Int,
        val horizon: Int,
        val peak: Int,
        val valley: Int,
        val light: Int,
        val x: Float,
        val y: Float,
    )

    // The sky occupies 200 × 100 design units. Y increases downwards, through the ridgeline.
    private val skies = mapOf(
        PrayerType.FAJR to Sky(0xff7ab9f0.toInt(), 0xffcaeafd.toInt(), 0xff365f89.toInt(),
            0xff101c36.toInt(), 0xffffcac4.toInt(), 68f, 77f),
        PrayerType.SUNRISE to Sky(0xff578db7.toInt(), 0xffffbc77.toInt(), 0xff69516a.toInt(),
            0xff211a34.toInt(), 0xffffeeab.toInt(), 55f, 58f),
        PrayerType.DHUHR to Sky(0xff175b9b.toInt(), 0xffb4eaff.toInt(), 0xff1b5787.toInt(),
            0xff0a203e.toInt(), 0xffffefad.toInt(), 100f, 25f),
        PrayerType.ASR to Sky(0xff784b78.toInt(), 0xffffb453.toInt(), 0xff89402a.toInt(),
            0xff2b1624.toInt(), 0xffffdf88.toInt(), 130f, 44f),
        PrayerType.MAGHRIB to Sky(0xff4b2757.toInt(), 0xffff7654.toInt(), 0xff78253e.toInt(),
            0xff260e27.toInt(), 0xffffc86e.toInt(), 140f, 75f),
        PrayerType.ISHA to Sky(0xff10082b.toInt(), 0xff643d96.toInt(), 0xff38245c.toInt(),
            0xff100c24.toInt(), 0xffffe4ae.toInt(), 100f, 34f),
    )
    private val obsidian = Sky(0xff070912.toInt(), 0xff34436a.toInt(), 0xff202d49.toInt(),
        0xff070912.toInt(), ChampagneGold.toArgb(), 100f, 34f)

    fun draw(layout: Int, schedule: PrayerSchedule, aspect: Float?): Bitmap {
        val strip = layout == R.layout.widget_strip
        val small = layout == R.layout.widget_small
        val width = if (strip) 900 else if (small) 420 else 800
        val height = if (strip) 216 else if (small) 420 else 400
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val hostAspect = aspect ?: (width.toFloat() / height)
        val stretch = hostAspect * height / width
        val radius = if (strip) 50f else 44f
        canvas.clipPath(Path().apply {
            addRoundRect(0f, 0f, width.toFloat(), height.toFloat(),
                radius * minOf(1f, 1f / stretch), radius * minOf(1f, stretch), Path.Direction.CW)
        })
        val prayers = if (strip) PrayerType.obligatoryPrayers else listOf(schedule.active.currentPrayer)
        val cellWidth = width.toFloat() / prayers.size
        val artFraction = if (strip) 0.36f else if (small) 0.29f else 0.39f
        val artHeight = height * artFraction
        val medium = !small && !strip
        val dynamic = schedule.settings.dynamicSkyTheme
        prayers.forEachIndexed { i, prayer ->
            val scene = skies.getValue(prayer)
            val sky = if (dynamic) scene else obsidian
            canvas.save()
            canvas.translate(i * cellWidth, 0f)
            canvas.clipRect(0f, 0f, cellWidth, height.toFloat())
            canvas.save()
            canvas.scale(cellWidth / 200f, artHeight / 100f)
            val ratio = 2f * artFraction * prayers.size / hostAspect
            // The wide card reserves the outside edges of the scene for location and timer.
            val x = if (medium) 100f + (scene.x - 100f) * 0.45f else scene.x
            paint.shader = LinearGradient(0f, 0f, 0f, 78f, sky.top, sky.horizon, Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
            paint.shader = null
            if (dynamic && prayer != PrayerType.ISHA) {
                clouds(canvas, paint, prayer)
            } else if (prayer == PrayerType.ISHA) {
                stars(canvas, paint, medium)
            }
            canvas.save()
            canvas.translate(x, scene.y)
            // Compensate for launcher cell proportions so the disc stays circular after resizing.
            canvas.scale(minOf(ratio, 1f), minOf(1f, 1f / ratio))
            light(canvas, paint, prayer, sky.light)
            canvas.restore()
            mountains(canvas, paint, sky, prayer, medium, 100f / artFraction)
            canvas.restore()

            if (medium) {
                val sides = LinearGradient(0f, 0f, cellWidth, 0f,
                    intArrayOf(0xeb070912.toInt(), 0xbb070912.toInt(), 0, 0xbb070912.toInt(), 0xeb070912.toInt()),
                    floatArrayOf(0f, 0.32f, 0.5f, 0.68f, 1f), Shader.TileMode.CLAMP)
                val fade = LinearGradient(0f, artHeight * 0.72f, 0f, artHeight * 1.28f,
                    0xff000000.toInt(), 0, Shader.TileMode.CLAMP)
                paint.shader = ComposeShader(sides, fade, PorterDuff.Mode.DST_IN)
                canvas.drawRect(0f, 0f, cellWidth, artHeight * 1.28f, paint)
                paint.shader = null
                paint.color = 0x52dfc086
                canvas.drawLine(24f, artHeight, cellWidth - 24f, artHeight, paint)
                canvas.drawLine(24f, height * 0.68f, cellWidth - 24f, height * 0.68f, paint)
            }
            if (strip && schedule.upcoming == prayer) {
                paint.color = ChampagneGold.toArgb()
                canvas.drawRoundRect(0f, height - 7f, cellWidth, height.toFloat(), 4f, 4f, paint)
            }
            canvas.restore()
        }
        return image
    }

    private fun light(canvas: Canvas, paint: Paint, prayer: PrayerType, color: Int) {
        val moon = prayer == PrayerType.ISHA
        val dawn = prayer == PrayerType.FAJR
        val radius = if (dawn) 99f else if (moon) 47f else 76f
        paint.shader = RadialGradient(0f, 0f, radius,
            intArrayOf(if (moon) ColorUtils.setAlphaComponent(color, 50) else color,
                ColorUtils.setAlphaComponent(color, if (moon) 28 else 120),
                ColorUtils.setAlphaComponent(color, 0)), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, radius, paint)
        paint.shader = null
        if (dawn) return // Only the glow reaches above the ridge before sunrise.
        val size = when (prayer) {
            PrayerType.ISHA -> 17f
            PrayerType.MAGHRIB, PrayerType.SUNRISE -> 22f
            else -> 18f
        }
        val disc = Path().apply { addCircle(0f, 0f, size, Path.Direction.CW) }
        if (moon) {
            disc.op(Path().apply { addCircle(8f, -6f, 16f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        }
        paint.color = color
        canvas.drawPath(disc, paint)
    }

    private fun stars(canvas: Canvas, paint: Paint, wide: Boolean) {
        val random = Random(42)
        repeat(if (wide) 80 else 24) {
            val x = random.nextFloat() * 200
            val y = random.nextFloat() * 72
            paint.color = 0xfffff2d5.toInt()
            paint.alpha = random.nextInt(110, 245)
            canvas.drawCircle(x, y, random.nextFloat() * 1.55f + 0.6f, paint)
        }
        for ((x, y) in listOf(43f to 30f, 135f to 15f, 153f to 49f)) {
            paint.color = 0xffffedbb.toInt()
            canvas.drawPath(Path().apply {
                moveTo(x, y - 6f)
                quadTo(x + 0.6f, y - 0.6f, x + 5f, y)
                quadTo(x + 0.6f, y + 0.6f, x, y + 6f)
                quadTo(x - 0.6f, y + 0.6f, x - 5f, y)
                quadTo(x - 0.6f, y - 0.6f, x, y - 6f)
            }, paint)
        }
    }

    private fun clouds(canvas: Canvas, paint: Paint, prayer: PrayerType) {
        paint.color = 0x58fff0d8
        for ((x, y) in listOf(20f to 32f, 47f to 39f, 173f to 54f)) {
            canvas.drawPath(Path().apply {
                moveTo(x - 32f, y + 2f)
                quadTo(x - 6f, y - 2f, x + 2f, y - 1f)
                lineTo(x + 24f, y + 1f)
                close()
            }, paint)
        }
        if (prayer == PrayerType.FAJR) {
            paint.color = 0xff304a6b.toInt()
            for ((x, y) in listOf(80f to 29f, 101f to 19f)) {
                canvas.drawPath(Path().apply {
                    moveTo(x - 10f, y - 4f)
                    quadTo(x - 5f, y - 5f, x, y)
                    quadTo(x + 5f, y - 5f, x + 11f, y - 3f)
                    quadTo(x + 4f, y - 2f, x, y + 4f)
                    quadTo(x - 4f, y - 2f, x - 10f, y - 4f)
                }, paint)
            }
        }
    }

    // The edges of adjacent panels meet at the same elevation. The valley at sunset
    // crosses the disc just above its center. Sunrise uses the opposite slope.
    private val ridges = mapOf(
        PrayerType.FAJR to intArrayOf(53, 63, 58, 69, 63, 72, 75, 64, 50, 57, 45),
        PrayerType.DHUHR to intArrayOf(45, 57, 52, 67, 70, 59, 63, 53, 38, 51, 61),
        PrayerType.ASR to intArrayOf(61, 51, 39, 54, 50, 63, 68, 72, 64, 59, 54),
        PrayerType.MAGHRIB to intArrayOf(54, 48, 55, 64, 58, 67, 73, 71, 66, 56, 51),
        PrayerType.ISHA to intArrayOf(51, 40, 54, 52, 66, 71, 69, 58, 50, 63, 53),
        PrayerType.SUNRISE to intArrayOf(56, 65, 68, 70, 64, 56, 49, 51, 40, 49, 53),
    )

    private fun mountains(canvas: Canvas, paint: Paint, sky: Sky, prayer: PrayerType, wide: Boolean, bottom: Float) {
        val ridge = ridges.getValue(prayer)
        val random = Random(prayer.index * 97)
        val steps = if (wide) 60 else 40
        val dx = 200f / steps
        for (layer in 0..2) {
            val path = Path().apply { moveTo(0f, bottom) }
            val heights = FloatArray(steps + 1)
            for (j in 0..steps) {
                val x = dx * j
                // Shift the horizon with the sun on the wide card, where the text flanks the scene.
                val u = if (wide) {
                    val center = 100f + (skies.getValue(prayer).x - 100f) * 0.45f
                    ((x - center) * 1.4f + skies.getValue(prayer).x).coerceIn(0f, 200f)
                } else x
                val sample = (u / 20f).coerceIn(0f, 10f)
                val left = sample.toInt().coerceAtMost(9)
                val far = ridge[left] + (ridge[left + 1] - ridge[left]) * (sample - left)
                val valley = 1f - kotlin.math.abs(u - 100f) / 100f
                val jitter = if (j == 0 || j == steps) 0f else (random.nextFloat() - 0.5f) * (8f - layer)
                val y = when (layer) {
                    0 -> far
                    1 -> far * 0.46f + 38f + valley * 12f + 6f * kotlin.math.sin(u * 0.09f + prayer.index)
                    else -> 71f + 21f * valley + 5f * kotlin.math.sin(u * 0.054f + prayer.index)
                } + jitter
                heights[j] = y
                path.lineTo(x, y)
            }
            path.lineTo(200f, bottom)
            path.close()
            if (layer == 2) {
                paint.shader = LinearGradient(0f, 80f, 0f, bottom, sky.peak, sky.valley, Shader.TileMode.CLAMP)
            } else {
                paint.color = ColorUtils.blendARGB(sky.horizon, sky.peak, if (layer == 0) 0.49f else 0.76f)
            }
            canvas.drawPath(path, paint)
            paint.shader = null
            if (layer == 0 && prayer != PrayerType.ISHA) {
                // Pick out only the steep faces that catch the light.
                paint.color = ColorUtils.setAlphaComponent(sky.light, 88)
                for (j in 1 until steps - 1) {
                    val side = if (j * dx < sky.x) 1 else -1
                    if (heights[j + side] - heights[j] < 4f || heights[j - side] < heights[j]) continue
                    canvas.drawPath(Path().apply {
                        moveTo(j * dx, heights[j])
                        lineTo((j + side) * dx, heights[j + side])
                        lineTo((j + side * 0.25f) * dx, heights[j] + 8f)
                        close()
                    }, paint)
                }
            }
        }
    }
}
