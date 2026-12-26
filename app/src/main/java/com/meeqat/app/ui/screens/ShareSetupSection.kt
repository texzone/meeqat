package com.meeqat.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meeqat.app.R
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.share.SettingsShareCodec
import com.meeqat.app.domain.share.ShareCategory
import com.meeqat.app.domain.share.ShareCodeException
import com.meeqat.app.domain.share.ShareableSettingsBundle
import com.meeqat.app.platform.wallpaper.Background
import com.meeqat.app.platform.wallpaper.WallpaperStyle
import com.meeqat.app.platform.wallpaper.wallpaperStyles
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder
import java.io.File

private const val ALL_CATEGORIES_MASK = 0xFF

private val LANGUAGE_LABELS = mapOf(
    "en" to "English",
    "ar" to "العربية",
    "tr" to "Türkçe",
    "id" to "Bahasa Indonesia",
    "ms" to "Bahasa Melayu",
    "ur" to "اردو",
    "fr" to "Français",
    "de" to "Deutsch",
    "es" to "Español",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareSetupSection(
    settings: AppSettings,
    alarmRules: List<PrayerAlarmRule>,
    alarmDefaults: AlarmDefaults,
    appLanguageCode: String?,
    onImportShareCode: (String, Int) -> Unit,
    onShowToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val wallpaperStyle by remember(context) { context.wallpaperStyles() }.collectAsState(initial = WallpaperStyle())

    var isImportTab by rememberSaveable { mutableStateOf(false) }
    var shareMask by rememberSaveable { mutableIntStateOf(ALL_CATEGORIES_MASK) }
    var importInput by rememberSaveable { mutableStateOf("") }
    var importMask by rememberSaveable { mutableIntStateOf(0) }
    var lastDecodedNormalized by rememberSaveable { mutableStateOf("") }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !isImportTab,
            onClick = { isImportTab = false },
            label = { Text(stringResource(R.string.share_tab)) },
            modifier = Modifier.weight(1f),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ChampagneGold,
                selectedLabelColor = ObsidianDeep,
                labelColor = IvoryText,
            ),
        )
        FilterChip(
            selected = isImportTab,
            onClick = { isImportTab = true },
            label = { Text(stringResource(R.string.import_tab)) },
            modifier = Modifier.weight(1f),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ChampagneGold,
                selectedLabelColor = ObsidianDeep,
                labelColor = IvoryText,
            ),
        )
    }

    if (!isImportTab) {
        val selectedShare = remember(shareMask) {
            ShareCategory.entries.filter { (shareMask and it.bitMask) != 0 }.toSet()
        }
        val generatedCode = remember(settings, alarmRules, alarmDefaults, wallpaperStyle, appLanguageCode, selectedShare) {
            if (selectedShare.isEmpty()) null
            else runCatching {
                SettingsShareCodec.encode(
                    settings = settings,
                    alarmRules = alarmRules,
                    alarmDefaults = alarmDefaults,
                    wallpaperStyle = wallpaperStyle,
                    appLanguageCode = appLanguageCode,
                    categories = selectedShare,
                )
            }.getOrNull()
        }

        SettingsPanel {
            Text(stringResource(R.string.share_intro), style = MeeqatTypography.bodyMedium, color = MutedIvory)
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.share_choose_categories),
                style = MeeqatTypography.titleMedium,
                color = ChampagneGold,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { shareMask = ALL_CATEGORIES_MASK },
                enabled = shareMask != ALL_CATEGORIES_MASK,
            ) { Text(stringResource(R.string.share_select_all)) }
            TextButton(
                onClick = { shareMask = 0 },
                enabled = shareMask != 0,
            ) { Text(stringResource(R.string.share_clear_selection)) }
        }

        ShareCategory.entries.forEach { category ->
            val checked = (shareMask and category.bitMask) != 0
            CategoryCheckboxRow(
                title = stringResource(category.titleRes),
                subtitle = stringResource(category.descRes),
                badge = currentCategorySummary(settings, alarmRules, wallpaperStyle, appLanguageCode, category),
                checked = checked,
                onToggle = {
                    shareMask = if (checked) shareMask and category.bitMask.inv() else shareMask or category.bitMask
                },
            )
        }

        val copiedToast = stringResource(R.string.share_copied)
        val shareTitle = stringResource(R.string.share_settings_title)
        SettingsPanel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.share_code_label),
                    style = MeeqatTypography.titleMedium,
                    color = ChampagneGold,
                    modifier = Modifier.weight(1f),
                )
                if (generatedCode != null) {
                    Text(
                        stringResource(R.string.share_code_chars, generatedCode.length),
                        style = MeeqatTypography.labelMedium,
                        color = MutedIvory,
                    )
                }
            }

            if (generatedCode != null) {
                SelectionContainer {
                    Text(
                        text = generatedCode,
                        style = MeeqatTypography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = IvoryText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianDeep)
                            .border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("Meeqat Setup Code", generatedCode))
                            onShowToast(copiedToast)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = ObsidianDeep,
                        ),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.share_copy_code))
                    }
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, generatedCode)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(send, shareTitle))
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.share_send_code))
                    }
                }
            } else {
                Text(
                    stringResource(R.string.share_select_at_least_one),
                    style = MeeqatTypography.bodyMedium,
                    color = MutedIvory,
                )
            }
        }
    } else {
        fun updateImportInput(raw: String) {
            importInput = raw
            val normalized = raw.filterNot { it.isWhitespace() }
            if (normalized != lastDecodedNormalized) {
                val decoded = runCatching { SettingsShareCodec.decode(raw) }.getOrNull()
                if (decoded != null) {
                    var mask = 0
                    for (cat in decoded.includedCategories) mask = mask or cat.bitMask
                    importMask = mask
                    lastDecodedNormalized = normalized
                } else {
                    lastDecodedNormalized = ""
                }
            }
        }

        SettingsPanel {
            Text(stringResource(R.string.import_intro), style = MeeqatTypography.bodyMedium, color = MutedIvory)
            OutlinedTextField(
                value = importInput,
                onValueChange = ::updateImportInput,
                placeholder = { Text(stringResource(R.string.import_code_placeholder)) },
                textStyle = MeeqatTypography.bodyMedium.copy(fontFamily = FontFamily.Monospace, color = IvoryText),
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!text.isNullOrBlank()) updateImportInput(text)
                    },
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.import_paste))
                }
                if (importInput.isNotEmpty()) {
                    TextButton(onClick = {
                        importInput = ""
                        importMask = 0
                        lastDecodedNormalized = ""
                    }) { Text(stringResource(R.string.share_clear_selection)) }
                }
            }
        }

        val trimmed = importInput.trim()
        if (trimmed.isEmpty()) {
            Text(stringResource(R.string.import_error_empty), style = MeeqatTypography.bodyMedium, color = MutedIvory)
        } else {
            val decodedResult = remember(trimmed) { runCatching { SettingsShareCodec.decode(trimmed) } }
            val bundle = decodedResult.getOrNull()
            val error = decodedResult.exceptionOrNull()
            if (bundle == null) {
                val errText = when (error) {
                    is ShareCodeException.InvalidPrefix -> stringResource(R.string.import_error_prefix)
                    is ShareCodeException.UnsupportedVersion -> stringResource(R.string.import_error_version)
                    else -> stringResource(R.string.import_error_invalid)
                }
                SettingsPanel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = ChampagneGold, modifier = Modifier.size(20.dp))
                        Text(errText, style = MeeqatTypography.bodyMedium, color = ChampagneGold)
                    }
                }
            } else {
                val available = bundle.orderedIncludedCategories
                val availableMask = remember(bundle) {
                    var m = 0
                    for (cat in available) m = m or cat.bitMask
                    m
                }
                val effectiveMask = importMask and availableMask
                val effectiveSet = remember(effectiveMask) {
                    ShareCategory.entries.filter { (effectiveMask and it.bitMask) != 0 }.toSet()
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.import_choose_categories),
                        style = MeeqatTypography.titleMedium,
                        color = ChampagneGold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { importMask = availableMask },
                        enabled = effectiveMask != availableMask,
                    ) { Text(stringResource(R.string.share_select_all)) }
                    TextButton(
                        onClick = { importMask = 0 },
                        enabled = effectiveMask != 0,
                    ) { Text(stringResource(R.string.share_clear_selection)) }
                }

                available.forEach { category ->
                    val checked = (effectiveMask and category.bitMask) != 0
                    CategoryCheckboxRow(
                        title = stringResource(category.titleRes),
                        subtitle = bundleCategorySummary(bundle, category),
                        badge = null,
                        checked = checked,
                        onToggle = {
                            importMask = if (checked) effectiveMask and category.bitMask.inv() else effectiveMask or category.bitMask
                        },
                    )
                }

                val hasCustomAudio = remember(settings.customAudioFilePath) {
                    settings.customAudioFilePath?.let { File(it).isFile } == true
                }
                val hasAlarmPhoto = remember(context) { File(context.filesDir, "alarm-background.jpg").isFile }
                val hasWallPhoto = remember(context) { File(context.filesDir, "wallpaper.jpg").isFile }
                val notes = buildList {
                    if (bundle.referencesCustomAudio(effectiveSet) && !hasCustomAudio) {
                        add(stringResource(R.string.import_note_custom_audio))
                    }
                    if (bundle.referencesCustomPhoto(effectiveSet) && (!hasAlarmPhoto || !hasWallPhoto)) {
                        add(stringResource(R.string.import_note_custom_photo))
                    }
                    if (bundle.referencesNightSkies(effectiveSet)) {
                        add(stringResource(R.string.import_note_night_skies))
                    }
                    if (bundle.ignoredPlatformExtrasCount > 0) {
                        add(stringResource(R.string.import_note_platform_ignored))
                    }
                }
                if (notes.isNotEmpty()) {
                    SettingsPanel {
                        notes.forEach { note ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Rounded.Info, null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                                Text(note, style = MeeqatTypography.bodyMedium, color = MutedIvory)
                            }
                        }
                    }
                }

                Button(
                    onClick = { onImportShareCode(trimmed, effectiveMask) },
                    enabled = effectiveMask != 0,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = ObsidianDeep,
                    ),
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.import_apply))
                }
            }
        }
    }
}

@Composable
private fun CategoryCheckboxRow(
    title: String,
    subtitle: String,
    badge: String?,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (checked) ObsidianElevated else ObsidianCard)
            .border(1.dp, if (checked) ChampagneGold.copy(alpha = 0.7f) else SubtleBorder, shape)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = ChampagneGold,
                checkmarkColor = ObsidianDeep,
                uncheckedColor = MutedIvory,
            ),
        )
        Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MeeqatTypography.titleMedium,
                    color = IvoryText,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!badge.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        badge,
                        style = MeeqatTypography.labelMedium,
                        color = ChampagneGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                subtitle,
                style = MeeqatTypography.bodyMedium,
                color = if (badge == null) ChampagneGold else MutedIvory,
            )
        }
    }
}

@Composable
private fun currentCategorySummary(
    settings: AppSettings,
    alarmRules: List<PrayerAlarmRule>,
    wallpaperStyle: WallpaperStyle,
    appLanguageCode: String?,
    category: ShareCategory,
): String = when (category) {
    ShareCategory.CALCULATION ->
        stringResource(settings.calculationMethod.labelRes) + " · " + stringResource(settings.madhab.labelRes)
    ShareCategory.SOUNDS ->
        stringResource(settings.notificationSound.labelRes)
    ShareCategory.NOTIFICATIONS ->
        stringResource(if (settings.isSilentMode) R.string.summary_silent else R.string.summary_alerts)
    ShareCategory.ALARMS ->
        stringResource(R.string.share_preview_alarms_count, alarmRules.count { it.enabled })
    ShareCategory.THEMES ->
        stringResource(settings.todayTheme.labelRes)
    ShareCategory.WALLPAPER ->
        if (wallpaperStyle.background == Background.SKIES) {
            stringResource(R.string.share_preview_skies_count, wallpaperStyle.skies.size)
        } else {
            stringResource(wallpaperStyle.background.label)
        }
    ShareCategory.PERSONALIZATION -> {
        val norm = if (appLanguageCode == "in") "id" else appLanguageCode
        LANGUAGE_LABELS[norm] ?: stringResource(R.string.system_language)
    }
    ShareCategory.APP_PREFERENCES ->
        stringResource(settings.updateCheckInterval.labelRes)
}

@Composable
private fun bundleCategorySummary(bundle: ShareableSettingsBundle, category: ShareCategory): String = when (category) {
    ShareCategory.CALCULATION -> {
        val c = bundle.calculation ?: return ""
        buildList {
            add(stringResource(c.calculationMethod.labelRes))
            add(stringResource(c.madhab.labelRes))
            add(stringResource(c.hijri.mode.labelRes))
            if (c.hijri.clampedOffset != 0) add("%+d d".format(c.hijri.clampedOffset))
        }.joinToString(" · ")
    }
    ShareCategory.SOUNDS -> {
        val s = bundle.sounds ?: return ""
        stringResource(s.notificationSound.labelRes) + " · " + stringResource(s.alarmSound.labelRes)
    }
    ShareCategory.NOTIFICATIONS -> {
        val n = bundle.notifications ?: return ""
        val allMuted = PrayerType.obligatoryPrayers.none { n.perPrayer[it]?.athanSoundEnabled ?: true }
        stringResource(if (allMuted) R.string.summary_silent else R.string.summary_alerts)
    }
    ShareCategory.ALARMS -> {
        val a = bundle.alarms ?: return ""
        buildList {
            add(stringResource(R.string.share_preview_alarms_count, a.rules.size))
            add(stringResource(a.ishaWindowEndMode.labelRes))
            add(stringResource(a.alarmBackground.label))
            if (a.snoozeOptions.superEnabled) add(stringResource(R.string.super_snooze))
            if (a.snoozeOptions.finalEnabled) add(stringResource(R.string.final_reminder))
        }.joinToString(" · ")
    }
    ShareCategory.THEMES -> {
        val t = bundle.themes ?: return ""
        stringResource(t.todayTheme.labelRes) + " · " +
            stringResource(if (t.showSevenTimes) R.string.seven_times else R.string.swipe_up)
    }
    ShareCategory.WALLPAPER -> {
        val w = bundle.wallpaper ?: return ""
        buildList {
            add(
                if (w.style.background == Background.SKIES) {
                    stringResource(R.string.share_preview_skies_count, w.style.skies.size)
                } else {
                    stringResource(w.style.background.label)
                },
            )
            if (w.style.showText) {
                add("${w.style.size}sp")
                if (w.style.gold) add(stringResource(R.string.wall_gold))
            } else {
                add("${stringResource(R.string.wall_show_text)}: ${stringResource(R.string.off_state)}")
            }
        }.joinToString(" · ")
    }
    ShareCategory.PERSONALIZATION -> {
        val p = bundle.personalization ?: return ""
        val langLabel = LANGUAGE_LABELS[p.appLanguageCode] ?: stringResource(R.string.system_language)
        if (p.customNames.isEmpty()) langLabel
        else "$langLabel · " + stringResource(R.string.share_preview_custom_names_count, p.customNames.size)
    }
    ShareCategory.APP_PREFERENCES -> {
        val a = bundle.appPreferences ?: return ""
        stringResource(a.updateCheckInterval.labelRes)
    }
}
