package com.meeqat.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.model.ActivePrayerSnapshot
import com.meeqat.app.domain.model.ResolvedAlarmOccurrence
import com.meeqat.app.domain.prayer.SunCalc
import com.meeqat.app.platform.alarm.ruleDescription
import com.meeqat.app.rememberClockFormat
import com.meeqat.app.ui.theme.CelestialPalettes
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.ObsidianDeep
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

private data class StarPoint(val nx: Float, val ny: Float, val radius: Float, val phase: Float)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LivingSkyHeroCard(
    active: ActivePrayerSnapshot,
    activePrayerLabel: String,
    nextPrayerLabel: String,
    countdownText: String,
    hijriDateText: String,
    gregorianDateText: String,
    activeWindowAlarms: List<ResolvedAlarmOccurrence>,
    zoneId: ZoneId,
    dynamicSky: Boolean,
    tiltRollDeg: Float,
    tiltPitchDeg: Float,
    onHijriPillClick: () -> Unit,
    onAlarmBarClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val targetPalette = CelestialPalettes.forPrayer(active.currentPrayer, dynamicSky)
    val zenith by animateColorAsState(targetPalette.zenith, tween(900), label = "zenith")
    val middle by animateColorAsState(targetPalette.middle, tween(900), label = "middle")
    val horizon by animateColorAsState(targetPalette.horizon, tween(900), label = "horizon")
    val accent by animateColorAsState(targetPalette.accent, tween(900), label = "accent")
    val duneBack by animateColorAsState(targetPalette.duneBack, tween(900), label = "duneBack")
    val duneFront by animateColorAsState(targetPalette.duneFront, tween(900), label = "duneFront")

    // Recompute lunar phase across midnight rollover
    val moonIllum = remember(gregorianDateText) { SunCalc.getMoonIllumination(Instant.now()) }
    val stars = remember {
        List(44) { i ->
            val seed = (i * 2654435761L) and 0xFFFFFFL
            val nx = ((seed % 997L) / 997f)
            val ny = (((seed / 997L) % 613L) / 613f) * 0.62f
            val r = 1.1f + ((i * 7) % 10) * 0.17f
            StarPoint(nx, ny, r, (i % 6) / 6f)
        }
    }

    val twinkleTransition = rememberInfiniteTransition(label = "twinkle")
    val twinklePhase by twinkleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "twinklePhase",
    )

    val timeFmt = rememberClockFormat(zoneId)

    val activeSpanMs = (active.nextPrayerStart.toEpochMilli() - active.currentPrayerStart.toEpochMilli()).coerceAtLeast(1L)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(30.dp)),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to zenith,
                        0.55f to middle,
                        1.0f to horizon,
                    ),
                ),
            )
            drawGirihFiligree(accent.copy(alpha = 0.048f))

            val orbCenter = Offset(
                x = size.width * (0.78f - active.progress * 0.14f),
                y = size.height * (0.24f + sin(active.progress * Math.PI).toFloat() * 0.06f),
            )
            if (targetPalette.isNightSky) {
                val parallaxX = (tiltRollDeg / 45f) * 14f
                val parallaxY = (tiltPitchDeg / 45f) * 10f
                stars.forEach { st ->
                    val alpha = (0.25f + 0.65f * kotlin.math.abs(sin((twinklePhase + st.phase) * Math.PI).toFloat()))
                    drawCircle(
                        color = IvoryText.copy(alpha = alpha * 0.78f),
                        radius = st.radius,
                        center = Offset(
                            x = (st.nx * size.width + parallaxX).coerceIn(4f, size.width - 4f),
                            y = (st.ny * size.height + parallaxY).coerceIn(4f, size.height * 0.66f),
                        ),
                    )
                }
                drawShadedLunarOrb(orbCenter, radius = 24.dp.toPx(), illumination = moonIllum, glowColor = accent)
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.65f), accent.copy(alpha = 0.28f), Color.Transparent),
                        center = orbCenter,
                        radius = 68.dp.toPx(),
                    ),
                    radius = 68.dp.toPx(),
                    center = orbCenter,
                )
                drawCircle(color = IvoryText.copy(alpha = 0.92f), radius = 14.dp.toPx(), center = orbCenter)
            }

            drawArchitecturalHorizon(duneBack, duneFront, accent)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ObsidianDeep.copy(alpha = 0.42f))
                    .border(1.dp, accent.copy(alpha = 0.28f), CircleShape)
                    .clickable(onClick = onHijriPillClick)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = stringResource(R.string.hijri_calendar),
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$hijriDateText  ·  $gregorianDateText",
                    style = MeeqatTypography.labelSmall,
                    color = IvoryText.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = active.currentPrayer.arabicName,
                style = MeeqatTypography.arabicCalligraphy,
                color = accent,
                fontSize = 24.sp,
            )
            Text(
                text = activePrayerLabel,
                style = MeeqatTypography.displaySerif,
                color = IvoryText,
                fontSize = 42.sp,
            )

            Spacer(Modifier.height(4.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = countdownText,
                    style = MeeqatTypography.tabularHero,
                    color = IvoryText,
                )
                Text(
                    text = "→ $nextPrayerLabel · ${timeFmt.format(active.nextPrayerStart)}",
                    style = MeeqatTypography.bodyMedium,
                    color = IvoryText.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Bottom).padding(bottom = 6.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            // Visual Prayer-Window Elapsed Bar with RTL-aware Brass Alarm Markers
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianDeep.copy(alpha = 0.45f))
                    .border(1.dp, accent.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onAlarmBarClick)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val compact = maxWidth < 235.dp * LocalDensity.current.fontScale
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = timeFmt.format(active.currentPrayerStart),
                            style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = IvoryText.copy(alpha = 0.75f),
                        )
                        Text(
                            text = if (compact) "${(active.progress * 100).toInt()}%" else stringResource(R.string.elapsed, (active.progress * 100).toInt()),
                            style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = accent,
                        )
                        Text(
                            text = timeFmt.format(active.nextPrayerStart),
                            style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = IvoryText.copy(alpha = 0.75f),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                ) {
                    val cy = size.height / 2f
                    val trackW = size.width
                    fun posX(fraction: Float): Float {
                        val f = fraction.coerceIn(0f, 1f)
                        return if (isRtl) trackW * (1f - f) else trackW * f
                    }

                    val startX = posX(0f)
                    val endX = posX(1f)
                    val progX = posX(active.progress)

                    drawLine(
                        color = IvoryText.copy(alpha = 0.18f),
                        start = Offset(startX, cy),
                        end = Offset(endX, cy),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            if (isRtl) listOf(IvoryText, accent.copy(alpha = 0.7f)) else listOf(accent.copy(alpha = 0.7f), IvoryText),
                        ),
                        start = Offset(startX, cy),
                        end = Offset(progX, cy),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    // Project each alarm's exact triggerAt onto the hero's [currentPrayerStart, nextPrayerStart] span
                    activeWindowAlarms.forEach { occ ->
                        val frac = ((occ.triggerAt.toEpochMilli() - active.currentPrayerStart.toEpochMilli()).toDouble() / activeSpanMs.toDouble())
                            .toFloat()
                            .coerceIn(0f, 1f)
                        val mx = posX(frac).coerceIn(6f, trackW - 6f)
                        drawCircle(color = ObsidianDeep, radius = 6.5.dp.toPx(), center = Offset(mx, cy))
                        drawCircle(color = ChampagneGold, radius = 4.8.dp.toPx(), center = Offset(mx, cy))
                    }
                    drawCircle(color = IvoryText, radius = 4.5.dp.toPx(), center = Offset(progX, cy))
                }

                if (activeWindowAlarms.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(13.dp),
                        )
                        val context = LocalContext.current
                        val markerText = activeWindowAlarms.joinToString("  ·  ") { occ ->
                            "${context.ruleDescription(occ.rule)} (${timeFmt.format(occ.triggerAt)})"
                        }
                        Text(
                            text = markerText,
                            style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = ChampagneGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawGirihFiligree(strokeColor: Color) {
    val cell = 64.dp.toPx()
    val cols = (size.width / cell).toInt() + 2
    val rows = (size.height / cell).toInt() + 2
    val r = cell * 0.34f
    for (gx in 0 until cols) {
        for (gy in 0 until rows) {
            val cx = gx * cell
            val cy = gy * cell
            drawRect(
                color = strokeColor,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 1f),
            )
            rotate(degrees = 45f, pivot = Offset(cx, cy)) {
                drawRect(
                    color = strokeColor,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 1f),
                )
            }
        }
    }
}

private fun DrawScope.drawShadedLunarOrb(
    center: Offset,
    radius: Float,
    illumination: SunCalc.MoonIllumination,
    glowColor: Color,
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(glowColor.copy(alpha = 0.25f), Color.Transparent),
            center = center,
            radius = radius * 2.4f,
        ),
        radius = radius * 2.4f,
        center = center,
    )
    drawCircle(color = Color(0xFF13192C), radius = radius, center = center)
    val k = illumination.fraction.toFloat().coerceIn(0f, 1f)
    val litPath = Path().apply {
        val steps = 40
        for (i in 0..steps) {
            val theta = -Math.PI / 2.0 + Math.PI * (i.toDouble() / steps)
            val x = center.x + (if (illumination.isWaxing) 1 else -1) * radius * cos(theta).toFloat()
            val y = center.y + radius * sin(theta).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        val terminatorScale = 1f - 2f * k
        for (i in steps downTo 0) {
            val theta = -Math.PI / 2.0 + Math.PI * (i.toDouble() / steps)
            val x = center.x + (if (illumination.isWaxing) 1 else -1) * radius * terminatorScale * cos(theta).toFloat()
            val y = center.y + radius * sin(theta).toFloat()
            lineTo(x, y)
        }
        close()
    }
    drawPath(
        path = litPath,
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF8E8), Color(0xFFE7D3AA)),
            center = Offset(center.x - radius * 0.2f, center.y - radius * 0.2f),
            radius = radius * 1.4f,
        ),
    )
    drawCircle(color = IvoryText.copy(alpha = 0.28f), radius = radius, center = center, style = Stroke(width = 1f))
}

private fun DrawScope.drawArchitecturalHorizon(
    duneBack: Color,
    duneFront: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    val backPath = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.78f)
        cubicTo(w * 0.28f, h * 0.68f, w * 0.62f, h * 0.85f, w, h * 0.72f)
        lineTo(w, h)
        close()
    }
    drawPath(backPath, color = duneBack.copy(alpha = 0.62f))

    val domeCx = w * 0.84f
    val domeBaseY = h * 0.80f
    val archPath = Path().apply {
        moveTo(domeCx - 28.dp.toPx(), domeBaseY)
        cubicTo(domeCx - 26.dp.toPx(), domeBaseY - 22.dp.toPx(), domeCx - 8.dp.toPx(), domeBaseY - 32.dp.toPx(), domeCx, domeBaseY - 38.dp.toPx())
        cubicTo(domeCx + 8.dp.toPx(), domeBaseY - 32.dp.toPx(), domeCx + 26.dp.toPx(), domeBaseY - 22.dp.toPx(), domeCx + 28.dp.toPx(), domeBaseY)
        close()
    }
    drawPath(archPath, color = duneFront.copy(alpha = 0.55f))
    drawPath(archPath, color = accent.copy(alpha = 0.14f), style = Stroke(width = 1f))

    val frontPath = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.86f)
        cubicTo(w * 0.35f, h * 0.94f, w * 0.68f, h * 0.78f, w, h * 0.87f)
        lineTo(w, h)
        close()
    }
    drawPath(frontPath, color = duneFront.copy(alpha = 0.72f))
}
