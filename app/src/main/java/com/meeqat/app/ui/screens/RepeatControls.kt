package com.meeqat.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.meeqat.app.R
import com.meeqat.app.domain.model.DEFAULT_REPEAT_MINUTES
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard

@Composable
internal fun intervalText(minutes: Int) =
    if (minutes == 1) stringResource(R.string.every_minute) else stringResource(R.string.every_n, minutes)

@Composable
internal fun RepeatControls(label: String, minutes: Int, onChange: (Int) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    ToggleSetting(label, minutes > 0) { enabled ->
        if (enabled) editing = true else onChange(0)
    }
    if (minutes > 0) {
        OutlinedButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) {
            Text(intervalText(minutes))
        }
        Text(
            stringResource(R.string.repeat_help),
            style = MeeqatTypography.labelMedium,
            color = MutedIvory,
        )
    }
    if (editing) {
        Dialog(onDismissRequest = { editing = false }) {
            Surface(color = ObsidianCard, shape = RoundedCornerShape(24.dp)) {
                IntervalEditor(label, minutes, onCancel = { editing = false }) { value ->
                    editing = false
                    onChange(value)
                }
            }
        }
    }
}

@Composable
internal fun IntervalEditor(label: String, minutes: Int, onCancel: () -> Unit, onApply: (Int) -> Unit) {
    var input by rememberSaveable { mutableStateOf((minutes.takeIf { it > 0 } ?: DEFAULT_REPEAT_MINUTES).toString()) }
    val value = input.toIntOrNull() ?: 0
    val valid = value in 1..MAX_REPEAT_MINUTES
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MeeqatTypography.headlineSerif)
        RepeatIntervalField(input, valid) { input = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            TextButton(enabled = valid, onClick = { onApply(value) }) { Text(stringResource(R.string.apply)) }
        }
    }
}

@Composable
internal fun RepeatIntervalField(input: String, valid: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = input,
        onValueChange = { if (it.all(Char::isDigit)) onChange(it) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        label = { Text(stringResource(R.string.interval_minutes)) },
        isError = !valid,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        if (valid) stringResource(R.string.repeat_ack)
        else stringResource(R.string.interval_error, MAX_REPEAT_MINUTES),
        style = MeeqatTypography.bodyMedium,
    )
}
