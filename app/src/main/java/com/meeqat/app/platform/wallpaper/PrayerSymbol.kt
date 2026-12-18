package com.meeqat.app.platform.wallpaper

import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.PathParser
import androidx.core.graphics.withSave
import com.meeqat.app.domain.model.PrayerType

// Each symbol uses the same 24-unit grid and rounded strokes as the other symbols.
private val dawn = PathParser.createPathFromPathData(
    "M2 17H22 M6 21H18 M6 17a6 6 0 0 1 12 0 M12 7V3 M8.8 6.2L12 3l3.2 3.2 " +
        "M3 9l2 2 M21 9l-2 2",
)
private val noon = PathParser.createPathFromPathData(
    "M17 12a5 5 0 1 1 -10 0a5 5 0 1 1 10 0Z M12 2V4 M12 20V22 M2 12H4 M20 12H22 " +
        "M5 5l1.5 1.5 M17.5 17.5L19 19 M5 19l1.5 -1.5 M17.5 6.5L19 5",
)
private val afternoon = PathParser.createPathFromPathData(
    "M6 20a4 4 0 0 1 -.4 -8a5.5 5.5 0 0 1 10.6 1H18a3.5 3.5 0 0 1 0 7Z " +
        "M12.5 8a4 4 0 0 1 7 5 M16 2V4 M9 4l1.5 1.5 M21 5.5L22 4",
)
private val dusk = PathParser.createPathFromPathData(
    "M2 13H22 M6 13a6 6 0 0 1 12 0 M12 2V3.5 M3 5l1.8 1.8 M21 5l-1.8 1.8 " +
        "M12 16V22 M8.5 18.5L12 22l3.5 -3.5",
)
private val night = PathParser.createPathFromPathData(
    "M20.8 15.4A9.5 9.5 0 1 1 9 3a9 9 0 0 0 11.8 12.4Z",
)
private val star = PathParser.createPathFromPathData(
    "M17 1Q17.7 5.3 22 6Q17.7 6.7 17 11Q16.3 6.7 12 6Q16.3 5.3 17 1Z",
)

internal fun Canvas.drawPrayerSymbol(prayer: PrayerType, size: Float, paint: Paint) {
    val symbol = when (prayer) {
        PrayerType.FAJR, PrayerType.SUNRISE -> dawn
        PrayerType.DHUHR -> noon
        PrayerType.ASR -> afternoon
        PrayerType.MAGHRIB -> dusk
        PrayerType.ISHA, PrayerType.QIYAM -> night
    }
    val stroke = Paint(paint).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.1f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    withSave {
        scale(size / 24f, size / 24f)
        drawPath(symbol, stroke)
        if (symbol === night) drawPath(star, paint)
    }
}
