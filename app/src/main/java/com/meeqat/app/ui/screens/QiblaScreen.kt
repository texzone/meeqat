package com.meeqat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.prayer.PrayerCalculationEngine
import com.meeqat.app.locationLabel
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.ui.components.AstrolabeCompassCanvas
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.SubtleBorder
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun QiblaScreen(
    settings: AppSettings,
    compassReading: CompassReading,
    bottomPadding: Dp,
) {
    val qiblaBearing = remember(settings.location.latitude, settings.location.longitude) {
        PrayerCalculationEngine.qiblaDirection(settings.location.latitude, settings.location.longitude).toFloat()
    }
    val distanceKm = remember(settings.location.latitude, settings.location.longitude) {
        CalculationMethodOption.distanceToMakkahKm(settings.location.latitude, settings.location.longitude).roundToInt()
    }

    val signedDelta = remember(compassReading.trueHeadingDegrees, qiblaBearing) {
        var d = ((qiblaBearing - compassReading.trueHeadingDegrees) % 360f + 540f) % 360f - 180f
        if (d < -180f) d += 360f
        d
    }
    val isAligned = abs(signedDelta) <= 3.0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(ObsidianDeep, Color(0xFF0E1428), ObsidianDeep)),
            )
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = bottomPadding + 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("القبلة", style = MeeqatTypography.arabicCalligraphy, color = ChampagneGold, fontSize = 24.sp)
            Text(stringResource(R.string.qibla_astrolabe_title), style = MeeqatTypography.displaySerif, fontSize = 34.sp, color = IvoryText)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(14.dp))
                Text(
                    text = LocalContext.current.locationLabel(settings.location) + "  · " + stringResource(R.string.qibla_distance, distanceKm),
                    style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MutedIvory,
                )
            }
        }

        // Full-Screen Brass & Obsidian Astrolabe Compass
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            AstrolabeCompassCanvas(
                headingDegrees = compassReading.trueHeadingDegrees,
                qiblaBearingDegrees = qiblaBearing,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Alignment Status Pill
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isAligned) ChampagneGold else ObsidianCard)
                    .border(1.dp, ChampagneGold.copy(alpha = 0.5f), CircleShape)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                val statusMsg = when {
                    !compassReading.sensorAvailable -> stringResource(R.string.no_compass) + " · ${qiblaBearing.roundToInt()}°"
                    isAligned -> stringResource(R.string.qibla_aligned) + " (${qiblaBearing.roundToInt()}°)"
                    signedDelta > 0 -> stringResource(R.string.qibla_turn_right) + " ${abs(signedDelta).roundToInt()}°"
                    else -> stringResource(R.string.qibla_turn_left) + " ${abs(signedDelta).roundToInt()}°"
                }
                Text(
                    text = statusMsg,
                    style = MeeqatTypography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = if (isAligned) ObsidianDeep else IvoryText,
                )
            }

            // Bearing & Heading Telemetry Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(stringResource(R.string.bearing), style = MeeqatTypography.labelSmall, color = MutedIvory)
                    Text("${qiblaBearing.roundToInt()}° ${cardinalFor(qiblaBearing)}", style = MeeqatTypography.tabularTime, color = ChampagneGold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.heading), style = MeeqatTypography.labelSmall, color = MutedIvory)
                    Text("${compassReading.trueHeadingDegrees.roundToInt()}°", style = MeeqatTypography.tabularTime, color = IvoryText)
                }
            }

            if (compassReading.sensorAvailable && compassReading.needsCalibration) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x22F0B45B))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFF0B45B), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.calibrate),
                        style = MeeqatTypography.labelSmall,
                        color = IvoryText.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun cardinalFor(deg: Float): String {
    val dirs = stringArrayResource(R.array.compass_points)
    val idx = (((deg % 360f + 360f) % 360f + 22.5f) / 45f).toInt() % 8
    return dirs[idx]
}
