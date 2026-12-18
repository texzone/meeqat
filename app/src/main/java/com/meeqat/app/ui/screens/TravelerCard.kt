package com.meeqat.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.distanceTo
import com.meeqat.app.locationLabel
import com.meeqat.app.ui.theme.*

// A few gentle pulses, then a steady accent. The hint also works with animations disabled.
@Composable
internal fun travelerPulse(active: Boolean): Float {
    if (!active) return 0f
    val pulse = remember { Animatable(.25f) }
    LaunchedEffect(Unit) {
        repeat(5) {
            pulse.animateTo(1f, tween(650))
            pulse.animateTo(.25f, tween(650))
        }
    }
    return pulse.value
}

@Composable
internal fun TravelerCard(
    settings: AppSettings, highlighted: Boolean, expanded: Boolean,
    showInfo: () -> Unit, toggle: (Boolean) -> Unit, editHome: () -> Unit,
) {
    val context = LocalContext.current
    val title = stringResource(R.string.traveler_mode)
    val home = settings.homeBase
    val distance = home?.distanceTo(settings.location)?.div(1000)?.toInt()
    val shape = RoundedCornerShape(18.dp)
    val pulse = travelerPulse(highlighted)
    val accent = if (settings.travelerMode) .6f else pulse
    Column(Modifier.fillMaxWidth().clip(shape).background(lerp(ObsidianCard, ChampagneGold, pulse * .16f))
        .border(1.dp, lerp(SubtleBorder, ChampagneGold, accent), shape)) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FlightTakeoff, null, Modifier.size(22.dp), tint = ChampagneGold)
            Spacer(Modifier.width(10.dp))
            Text(title, Modifier.weight(1f), style = MeeqatTypography.titleMedium, color = IvoryText)
            IconButton(showInfo) {
                Icon(Icons.Outlined.Info, stringResource(R.string.traveler_info),
                    modifier = Modifier.size(22.dp), tint = if (expanded) ChampagneGold else MutedIvory)
            }
            Switch(settings.travelerMode, toggle, Modifier.semantics { contentDescription = title })
        }
        if (expanded) {
            Text(stringResource(R.string.traveler_explanation), Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                color = IvoryText, style = MeeqatTypography.bodyMedium)
        }
        if (highlighted || settings.travelerMode) {
            val message = when {
                highlighted -> stringResource(R.string.traveler_suggestion)
                !settings.alarmsMasterEnabled -> stringResource(R.string.alarms_paused)
                else -> stringResource(R.string.traveler_active)
            }
            Text(message, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                color = ChampagneGold, style = MeeqatTypography.labelMedium)
        }
        HorizontalDivider(color = SubtleBorder)
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = editHome)
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Home, null, Modifier.size(18.dp), tint = MutedIvory)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (home == null) R.string.set_home else R.string.home_base),
                    style = MeeqatTypography.labelMedium, color = MutedIvory)
                if (home != null) Text(context.locationLabel(home), style = MeeqatTypography.bodyMedium, color = IvoryText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (distance != null) Text(stringResource(R.string.home_distance, distance),
                style = MeeqatTypography.labelMedium, color = if (highlighted) ChampagneGold else MutedIvory)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = ChampagneGold)
        }
    }
}
