package com.meeqat.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.HijriConfig
import com.meeqat.app.domain.prayer.HijriCalendarEngine
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HijriCalendarBottomSheet(
    referenceDate: LocalDate,
    config: HijriConfig,
    onSelectMode: (HijriCalendarMode) -> Unit,
    onAdjustOffset: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.hijri_calendar),
                style = MeeqatTypography.headlineSerif,
                color = IvoryText,
            )
            Text(
                text = HijriCalendarEngine.formatGregorian(referenceDate, locale),
                style = MeeqatTypography.bodyMedium,
                color = MutedIvory,
            )

            HorizontalDivider(color = SubtleBorder)

            HijriCalendarMode.entries.forEach { mode ->
                val selected = mode == config.mode
                val preview = HijriCalendarEngine.formatHijri(referenceDate, mode, config.clampedOffset, locale)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) ObsidianElevated else ObsidianCard)
                        .border(1.dp, if (selected) ChampagneGold.copy(alpha = 0.5f) else SubtleBorder, RoundedCornerShape(14.dp))
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        colors = RadioButtonDefaults.colors(selectedColor = ChampagneGold),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(mode.labelRes),
                            style = MeeqatTypography.titleMedium,
                            color = IvoryText,
                        )
                        Text(
                            text = preview,
                            style = MeeqatTypography.bodyMedium,
                            color = ChampagneGold,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianElevated)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.hijri_adjust),
                        style = MeeqatTypography.titleMedium,
                        color = IvoryText,
                    )
                    Text(
                        text = stringResource(R.string.moon_adjust),
                        style = MeeqatTypography.labelSmall,
                        color = MutedIvory,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { if (config.clampedOffset > -2) onAdjustOffset(config.clampedOffset - 1) },
                        modifier = Modifier.clip(CircleShape).background(ObsidianCard),
                    ) {
                        Text("−", color = ChampagneGold, style = MeeqatTypography.titleMedium)
                    }
                    Text(
                        text = if (config.clampedOffset > 0) "+${config.clampedOffset}" else "${config.clampedOffset}",
                        style = MeeqatTypography.tabularTime,
                        color = IvoryText,
                    )
                    IconButton(
                        onClick = { if (config.clampedOffset < 2) onAdjustOffset(config.clampedOffset + 1) },
                        modifier = Modifier.clip(CircleShape).background(ObsidianCard),
                    ) {
                        Text("+", color = ChampagneGold, style = MeeqatTypography.titleMedium)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
