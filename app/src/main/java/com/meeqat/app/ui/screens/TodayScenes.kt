package com.meeqat.app.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianDeep

internal val todayOrder = PrayerType.dailyPrayers + PrayerType.QIYAM

internal data class TodayScene(val theme: TodayTheme, val prayer: PrayerType) {
    private val lake get() = theme == TodayTheme.LAKESIDE

    @get:DrawableRes
    val artwork: Int get() = when (prayer) {
        PrayerType.FAJR -> if (lake) R.drawable.lakeside_fajr else R.drawable.architecture_fajr
        PrayerType.SUNRISE -> if (lake) R.drawable.lakeside_sunrise else R.drawable.architecture_sunrise
        PrayerType.DHUHR -> if (lake) R.drawable.lakeside_dhuhr else R.drawable.architecture_dhuhr
        PrayerType.ASR -> if (lake) R.drawable.lakeside_asr else R.drawable.architecture_asr
        PrayerType.MAGHRIB -> if (lake) R.drawable.lakeside_maghrib else R.drawable.architecture_maghrib
        PrayerType.ISHA -> if (lake) R.drawable.lakeside_isha else R.drawable.architecture_isha
        PrayerType.QIYAM -> if (lake) R.drawable.lakeside_qiyam else R.drawable.architecture_qiyam
    }

    val brightSky get() = prayer == PrayerType.SUNRISE || prayer == PrayerType.ASR ||
        (!lake && prayer == PrayerType.DHUHR)

    val ink: Color get() = when {
        brightSky && prayer == PrayerType.DHUHR -> Color(0xFF062935)
        brightSky -> Color(0xFF391D19)
        else -> IvoryText
    }
}

@Composable
internal fun SceneBackground(scene: TodayScene, modifier: Modifier = Modifier) {
    Crossfade(targetState = scene, modifier = modifier, animationSpec = tween(650), label = "Prayer scene") { target ->
        Image(
            painter = painterResource(target.artwork),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun ThemePicker(selected: TodayTheme, onSelect: (TodayTheme) -> Unit) {
    var preview by rememberSaveable { mutableStateOf(PrayerType.MAGHRIB) }
    fun move(delta: Int) {
        preview = todayOrder[(todayOrder.indexOf(preview) + delta + todayOrder.size) % todayOrder.size]
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.preview_scene), Modifier.weight(1f), style = MeeqatTypography.labelLarge, color = MutedIvory)
        IconButton(onClick = { move(-1) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_scene), tint = ChampagneGold)
        }
        Text(stringResource(preview.labelRes), style = MeeqatTypography.titleMedium, color = IvoryText)
        IconButton(onClick = { move(1) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_scene), tint = ChampagneGold)
        }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier.widthIn(max = 540.dp).fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TodayTheme.entries.forEach { theme ->
                val active = theme == selected
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier.weight(1f).clip(shape)
                        .selectable(active, role = Role.RadioButton) { if (!active) onSelect(theme) }
                        .padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.57f).clip(shape)
                            .then(if (active) Modifier.border(2.dp, ChampagneGold, shape) else Modifier),
                    ) {
                        SceneBackground(TodayScene(theme, preview), Modifier.matchParentSize())
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                            0.65f to Color.Transparent, 1f to ObsidianDeep.copy(alpha = 0.4f),
                        )))
                    }
                    Row(
                        Modifier.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RadioButton(selected = active, onClick = null, modifier = Modifier.size(22.dp))
                        Text(stringResource(theme.labelRes), style = MeeqatTypography.titleMedium, color = if (active) ChampagneGold else IvoryText)
                    }
                    Text(
                        stringResource(if (theme == TodayTheme.LAKESIDE) R.string.theme_lakeside_summary else R.string.theme_architecture_summary),
                        style = MeeqatTypography.bodyMedium, color = MutedIvory,
                    )
                }
            }
        }
    }
}
