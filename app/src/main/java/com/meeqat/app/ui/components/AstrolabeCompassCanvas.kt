package com.meeqat.app.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.WarmBrass
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object CompassMath {
    /**
     * Unwraps [targetAngleDeg] relative to [currentUnwrappedDeg] along the shortest angular arc
     * in [-180, 180] so crossing 359° -> 1° never whips the compass rose backwards in a full circle.
     */
    fun shortestUnwrappedTarget(currentUnwrappedDeg: Float, targetAngleDeg: Float): Float {
        var delta = ((targetAngleDeg - currentUnwrappedDeg) % 360f + 540f) % 360f - 180f
        if (delta < -180f) delta += 360f
        return currentUnwrappedDeg + delta
    }
}

/**
 * Full-Screen Brass & Obsidian Astrolabe Qibla Compass with shortest-arc unwrapped rotation,
 * cardinal N/E/S/W ring labels, and hysteresis haptic alignment (±3° hit, ±6° exit).
 */
@Composable
fun AstrolabeCompassCanvas(
    headingDegrees: Float,
    qiblaBearingDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val signedDelta = remember(headingDegrees, qiblaBearingDegrees) {
        var d = ((qiblaBearingDegrees - headingDegrees) % 360f + 540f) % 360f - 180f
        if (d < -180f) d += 360f
        d
    }
    val absDelta = abs(signedDelta)
    val isAligned = absDelta <= 3.0f

    var inHitWindow by remember { mutableStateOf(false) }
    var lastHapticMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(absDelta) {
        if (inHitWindow) {
            if (absDelta > 6.0f) inHitWindow = false
        } else if (absDelta <= 3.0f) {
            val now = System.currentTimeMillis()
            if (now - lastHapticMs >= 1_000L) {
                triggerAlignmentHaptic(context)
                lastHapticMs = now
            }
            inHitWindow = true
        }
    }

    // Continuous unwrapped target prevents 359° -> 1° 360° whip spin
    var unwrappedRoseTarget by remember { mutableFloatStateOf(-headingDegrees) }
    LaunchedEffect(headingDegrees) {
        unwrappedRoseTarget = CompassMath.shortestUnwrappedTarget(unwrappedRoseTarget, -headingDegrees)
    }

    val animatedRoseRotation by animateFloatAsState(
        targetValue = unwrappedRoseTarget,
        animationSpec = spring(stiffness = 220f, dampingRatio = 0.85f),
        label = "rose",
    )

    val northPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color(0xFFE07A5F).toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }
    val cardinalPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ChampagneGold.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }

    val directions = stringArrayResource(R.array.compass_points)
    val accessibilityText = if (isAligned) {
        stringResource(R.string.qibla_aligned)
    } else {
        val dir = if (signedDelta > 0f) stringResource(R.string.qibla_turn_right) else stringResource(R.string.qibla_turn_left)
        "${absDelta.toInt()}° · $dir"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = accessibilityText },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.45f

            if (isAligned) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ChampagneGold.copy(alpha = 0.34f), Color.Transparent),
                        center = center,
                        radius = outerR * 1.18f,
                    ),
                    radius = outerR * 1.18f,
                    center = center,
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ObsidianCard, ObsidianDeep),
                    center = center,
                    radius = outerR,
                ),
                radius = outerR,
                center = center,
            )

            drawCircle(
                color = if (isAligned) ChampagneGold else WarmBrass.copy(alpha = 0.65f),
                radius = outerR,
                center = center,
                style = Stroke(width = if (isAligned) 3.dp.toPx() else 1.8.dp.toPx()),
            )
            drawCircle(
                color = ChampagneGold.copy(alpha = 0.22f),
                radius = outerR * 0.80f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            rotate(degrees = animatedRoseRotation, pivot = center) {
                for (deg in 0 until 360 step 5) {
                    val rad = Math.toRadians((deg - 90).toDouble())
                    val isCardinal = deg % 90 == 0
                    val isMajor = deg % 30 == 0
                    val tickLen = when {
                        isCardinal -> 14.dp.toPx()
                        isMajor -> 10.dp.toPx()
                        deg % 15 == 0 -> 7.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val start = Offset(
                        center.x + (outerR - 6.dp.toPx()) * cos(rad).toFloat(),
                        center.y + (outerR - 6.dp.toPx()) * sin(rad).toFloat(),
                    )
                    val end = Offset(
                        center.x + (outerR - 6.dp.toPx() - tickLen) * cos(rad).toFloat(),
                        center.y + (outerR - 6.dp.toPx() - tickLen) * sin(rad).toFloat(),
                    )
                    drawLine(
                        color = when {
                            deg == 0 -> Color(0xFFE07A5F)
                            isCardinal -> ChampagneGold
                            isMajor -> IvoryText.copy(alpha = 0.62f)
                            else -> IvoryText.copy(alpha = 0.22f)
                        },
                        start = start,
                        end = end,
                        strokeWidth = if (isCardinal) 2.2.dp.toPx() else 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Cardinal N / E / S / W labels around the inner bezel
                val labelRadius = outerR * 0.70f
                val textSizePx = 15.dp.toPx()
                northPaint.textSize = textSizePx
                cardinalPaint.textSize = textSizePx
                val cardinals = listOf(0 to directions[0], 90 to directions[2], 180 to directions[4], 270 to directions[6])
                cardinals.forEach { (deg, letter) ->
                    val rad = Math.toRadians((deg - 90).toDouble())
                    val lx = center.x + labelRadius * cos(rad).toFloat()
                    val ly = center.y + labelRadius * sin(rad).toFloat() + textSizePx * 0.35f
                    drawContext.canvas.nativeCanvas.drawText(
                        letter,
                        lx,
                        ly,
                        if (deg == 0) northPaint else cardinalPaint,
                    )
                }

                drawLine(
                    color = ChampagneGold.copy(alpha = 0.14f),
                    start = Offset(center.x, center.y - outerR * 0.56f),
                    end = Offset(center.x, center.y + outerR * 0.56f),
                    strokeWidth = 1f,
                )
                drawLine(
                    color = ChampagneGold.copy(alpha = 0.14f),
                    start = Offset(center.x - outerR * 0.56f, center.y),
                    end = Offset(center.x + outerR * 0.56f, center.y),
                    strokeWidth = 1f,
                )

                // Qibla golden astrolabe pointer anchored at qiblaBearingDegrees
                rotate(degrees = qiblaBearingDegrees, pivot = center) {
                    val needleTip = Offset(center.x, center.y - outerR * 0.78f)
                    val needlePath = Path().apply {
                        moveTo(needleTip.x, needleTip.y)
                        lineTo(center.x - 10.dp.toPx(), center.y - 16.dp.toPx())
                        lineTo(center.x, center.y - 26.dp.toPx())
                        lineTo(center.x + 10.dp.toPx(), center.y - 16.dp.toPx())
                        close()
                    }
                    drawPath(needlePath, color = ChampagneGold)
                    drawLine(
                        color = ChampagneGold,
                        start = center,
                        end = Offset(center.x, center.y - outerR * 0.66f),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    val kCenter = Offset(center.x, center.y - outerR * 0.46f)
                    val kSize = 9.dp.toPx()
                    drawRect(
                        color = ObsidianDeep,
                        topLeft = Offset(kCenter.x - kSize, kCenter.y - kSize),
                        size = Size(kSize * 2, kSize * 2),
                    )
                    drawRect(
                        color = ChampagneGold,
                        topLeft = Offset(kCenter.x - kSize, kCenter.y - kSize),
                        size = Size(kSize * 2, kSize * 2),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                    drawLine(
                        color = ChampagneGold,
                        start = Offset(kCenter.x - kSize, kCenter.y - kSize * 0.35f),
                        end = Offset(kCenter.x + kSize, kCenter.y - kSize * 0.35f),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }

            // Fixed top Lubber-Line (phone forward direction)
            val topY = center.y - outerR - 8.dp.toPx()
            val lubberPath = Path().apply {
                moveTo(center.x, topY + 11.dp.toPx())
                lineTo(center.x - 6.dp.toPx(), topY)
                lineTo(center.x + 6.dp.toPx(), topY)
                close()
            }
            drawPath(lubberPath, color = if (isAligned) ChampagneGold else IvoryText)

            drawCircle(color = ObsidianDeep, radius = 9.dp.toPx(), center = center)
            drawCircle(color = ChampagneGold, radius = 5.dp.toPx(), center = center)
        }
    }
}

private fun triggerAlignmentHaptic(context: android.content.Context) {
    runCatching {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vib?.vibrate(VibrationEffect.createOneShot(32L, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
