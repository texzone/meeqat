package com.meeqat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianElevated

@Composable
internal fun SettingLink(
    title: String,
    summary: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ObsidianCard)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.background(ObsidianElevated, CircleShape).padding(9.dp).size(20.dp), tint = ChampagneGold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MeeqatTypography.titleMedium, color = IvoryText)
            Text(summary, style = MeeqatTypography.bodyMedium, color = MutedIvory)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ChampagneGold, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun <T> ChoiceSetting(
    title: String,
    selected: T,
    values: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingLink(title, label(selected)) { open = true }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = ObsidianCard,
            title = { Text(title, style = MeeqatTypography.headlineSerif) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    values.forEach { value ->
                        Row(
                            modifier = Modifier.fillMaxWidth().selectable(
                                selected = value == selected, role = Role.RadioButton,
                                onClick = {
                                    open = false
                                    onSelect(value)
                                },
                            ).heightIn(min = 48.dp).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = value == selected, onClick = null)
                            Text(label(value), style = MeeqatTypography.bodyMedium, color = IvoryText)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
internal fun ToggleSetting(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MeeqatTypography.bodyMedium, color = IvoryText)
            if (hint != null) Text(hint, style = MeeqatTypography.labelMedium, color = MutedIvory)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
internal fun NumberStepper(text: String, value: Int, range: IntRange, onStep: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(ObsidianElevated, RoundedCornerShape(14.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = IconButtonDefaults.iconButtonColors(contentColor = ChampagneGold, disabledContentColor = MutedIvory)
        IconButton(onClick = { onStep(-1) }, enabled = value > range.first, colors = colors) {
            Icon(Icons.Rounded.Remove, stringResource(R.string.decrease))
        }
        Text(
            text, modifier = Modifier.weight(1f), style = MeeqatTypography.tabularTime, color = ChampagneGold,
            textAlign = TextAlign.Center, maxLines = 1,
        )
        IconButton(onClick = { onStep(1) }, enabled = value < range.last, colors = colors) {
            Icon(Icons.Rounded.Add, stringResource(R.string.increase))
        }
    }
}
