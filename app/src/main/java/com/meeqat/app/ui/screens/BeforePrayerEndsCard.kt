package com.meeqat.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.alarm.BeforePrayerEndsConfig
import com.meeqat.app.domain.alarm.BeforePrayerEndsTarget
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.SubtleBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BeforePrayerEndsCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
) {
    val cfg = settings.beforePrayerEnds
    var showPrayers by rememberSaveable { mutableStateOf(false) }

    fun updateBpe(transform: (BeforePrayerEndsConfig) -> BeforePrayerEndsConfig) {
        onUpdateSettings { it.copy(beforePrayerEnds = transform(it.beforePrayerEnds)) }
    }

    Text(stringResource(R.string.bpe_section_title), style = MeeqatTypography.titleMedium, color = ChampagneGold)
    SettingsPanel {
        ToggleSetting(stringResource(R.string.bpe_toggle), cfg.enabled) { on ->
            updateBpe { current ->
                current.copy(
                    enabled = on,
                    enabledTargetsMask = if (on && current.sanitizedTargetsMask == 0) {
                        BeforePrayerEndsTarget.ALL_MASK
                    } else {
                        current.sanitizedTargetsMask
                    },
                )
            }
        }

        if (cfg.enabled) {
            HorizontalDivider(color = SubtleBorder)

            // Start before next prayer (presets + 1..120 stepper)
            NumberStepper(
                text = stringResource(R.string.bpe_start_before) + " · " +
                    stringResource(R.string.bpe_min_value, cfg.clampedLeadMinutes),
                value = cfg.clampedLeadMinutes,
                range = BeforePrayerEndsConfig.LEAD_RANGE,
            ) { delta ->
                updateBpe { it.copy(leadMinutes = (it.clampedLeadMinutes + delta).coerceIn(BeforePrayerEndsConfig.LEAD_RANGE)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BeforePrayerEndsConfig.LEAD_PRESETS.forEach { mins ->
                    FilterChip(
                        selected = cfg.clampedLeadMinutes == mins,
                        onClick = { updateBpe { it.copy(leadMinutes = mins) } },
                        label = { Text(stringResource(R.string.bpe_preset_min, mins)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ChampagneGold,
                            selectedLabelColor = ObsidianDeep,
                            labelColor = IvoryText,
                        ),
                    )
                }
            }

            HorizontalDivider(color = SubtleBorder)

            // Repeat until prayer time
            ToggleSetting(stringResource(R.string.bpe_repeat_toggle), cfg.repeatEnabled) { on ->
                updateBpe { it.copy(repeatEnabled = on) }
            }
            if (cfg.repeatEnabled) {
                NumberStepper(
                    text = stringResource(R.string.bpe_repeat_every) + " · " +
                        stringResource(R.string.bpe_min_value, cfg.clampedRepeatInterval),
                    value = cfg.clampedRepeatInterval,
                    range = BeforePrayerEndsConfig.REPEAT_RANGE,
                ) { delta ->
                    updateBpe {
                        it.copy(
                            repeatIntervalMinutes = (it.clampedRepeatInterval + delta).coerceIn(BeforePrayerEndsConfig.REPEAT_RANGE),
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BeforePrayerEndsConfig.REPEAT_PRESETS.forEach { mins ->
                        FilterChip(
                            selected = cfg.clampedRepeatInterval == mins,
                            onClick = { updateBpe { it.copy(repeatIntervalMinutes = mins) } },
                            label = { Text(stringResource(R.string.bpe_every_min, mins)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ChampagneGold,
                                selectedLabelColor = ObsidianDeep,
                                labelColor = IvoryText,
                            ),
                        )
                    }
                }
            }

            HorizontalDivider(color = SubtleBorder)

            ToggleSetting(stringResource(R.string.bpe_play_sound), cfg.playSound) { on ->
                updateBpe { it.copy(playSound = on) }
            }

            HorizontalDivider(color = SubtleBorder)

            // Expandable Apply to Prayers list (including Midnight (Isha ends))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showPrayers = !showPrayers }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.bpe_apply_to_prayers),
                    style = MeeqatTypography.titleMedium,
                    color = ChampagneGold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (showPrayers) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = ChampagneGold,
                )
            }
            if (showPrayers) {
                BeforePrayerEndsTarget.entries.forEach { target ->
                    ToggleSetting(
                        label = beforePrayerEndsTargetLabel(settings, target),
                        checked = cfg.isTargetEnabled(target),
                    ) { on ->
                        updateBpe { it.withTarget(target, on) }
                    }
                }
            }
        }

        // Dynamic preview footer (matching Athan-Utility PR #17)
        val summary = when {
            !cfg.enabled || cfg.sanitizedTargetsMask == 0 -> stringResource(R.string.bpe_footer_off)
            cfg.previewOffsets.size <= 1 -> stringResource(
                R.string.bpe_footer_single,
                cfg.previewOffsets.firstOrNull() ?: cfg.clampedLeadMinutes,
            )
            else -> stringResource(
                R.string.bpe_footer_repeating,
                cfg.previewOffsets.size,
                cfg.previewOffsets.joinToString(", "),
            )
        }
        Text(summary, style = MeeqatTypography.bodyMedium, color = MutedIvory)
    }
}

@Composable
private fun beforePrayerEndsTargetLabel(settings: AppSettings, target: BeforePrayerEndsTarget): String {
    val incoming = target.incomingPrayer
    return if (incoming != null) {
        val incomingName = settings.customNameOrNull(incoming) ?: stringResource(incoming.labelRes)
        val ending = target.endingPrayer
        if (ending != null) {
            val endingName = settings.customNameOrNull(ending) ?: stringResource(ending.labelRes)
            stringResource(R.string.bpe_prayer_ends_row, incomingName, endingName)
        } else {
            incomingName
        }
    } else {
        val midnight = stringResource(R.string.bpe_midnight_label)
        val isha = settings.customNameOrNull(com.meeqat.app.domain.model.PrayerType.ISHA)
            ?: stringResource(com.meeqat.app.domain.model.PrayerType.ISHA.labelRes)
        stringResource(R.string.bpe_prayer_ends_row, midnight, isha)
    }
}
