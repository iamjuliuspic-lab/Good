package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.player.EqualizerUiState
import com.example.player.VoiceOverLanguageCatalog
import com.example.security.AppSettingsState
import com.example.security.VoiceOverProvider
import com.example.ui.theme.FirstPlayThemeCatalog
import com.example.ui.theme.LocalFirstPlayColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemePickerSheet(
    currentColorKey: String,
    isDarkMode: Boolean,
    onSelectColorKey: (String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Palette,
                    contentDescription = null,
                    tint = extColors.accentPrimary
                )
                Text(
                    text = stringResource(R.string.theme_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("theme_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_done)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extColors.subtleSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.DarkMode,
                        contentDescription = null,
                        tint = extColors.accentPrimary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.theme_dark_mode_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.theme_dark_mode_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = onToggleDarkMode,
                        colors = SwitchDefaults.colors(checkedTrackColor = extColors.accentPrimary),
                        modifier = Modifier.testTag("theme_dark_mode_switch")
                    )
                }
            }

            Text(
                text = stringResource(R.string.theme_color_swatches),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                FirstPlayThemeCatalog.presets.forEach { preset ->
                    val selected = preset.key == currentColorKey
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(58.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectColorKey(preset.key) }
                            .padding(vertical = 4.dp)
                            .testTag("theme_swatch_${preset.key}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(preset.primary)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = preset.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerBottomSheet(
    eqState: EqualizerUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onSetBandLevel: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = extColors.accentPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.player_equalizer_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = extColors.accentPrimary)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                eqState.presets.forEachIndexed { idx, name ->
                    FilterChip(
                        selected = eqState.selectedPresetIndex == idx && eqState.enabled,
                        onClick = { onSelectPreset(idx) },
                        label = { Text(name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extColors.headerContainer,
                            selectedLabelColor = extColors.headerContent
                        )
                    )
                }
            }

            HorizontalDivider(color = extColors.borderSubtle)

            eqState.bands.forEach { band ->
                val freqLabel = if (band.centerFreqHz >= 1000) {
                    "${band.centerFreqHz / 1000} kHz"
                } else {
                    "${band.centerFreqHz} Hz"
                }
                val db = band.levelMb / 100f
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(freqLabel, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = String.format(Locale.US, "%+.1f dB", db),
                            style = MaterialTheme.typography.labelMedium,
                            color = extColors.accentPrimary
                        )
                    }
                    Slider(
                        value = band.levelMb.toFloat(),
                        onValueChange = { onSetBandLevel(band.index, it.roundToInt()) },
                        valueRange = eqState.minLevelMb.toFloat()..eqState.maxLevelMb.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = extColors.accentPrimary,
                            activeTrackColor = extColors.accentPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceOverTranslationSheet(
    settings: AppSettingsState,
    availableVoices: List<String>,
    onToggleVoiceOver: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectProvider: (VoiceOverProvider) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSetOriginalVolumePct: (Int) -> Unit,
    onSetTranslationVolumePct: (Int) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.RecordVoiceOver,
                    contentDescription = null,
                    tint = extColors.accentPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.voice_over_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.voice_over_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.voiceOverEnabled,
                    onCheckedChange = onToggleVoiceOver,
                    colors = SwitchDefaults.colors(checkedTrackColor = extColors.accentPrimary),
                    modifier = Modifier.testTag("voice_over_enable_switch")
                )
            }

            HorizontalDivider(color = extColors.borderSubtle)

            // Language picker
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.voice_over_language_label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceOverLanguageCatalog.supportedLanguages.forEach { lang ->
                    FilterChip(
                        selected = settings.voiceOverLanguage == lang.code,
                        onClick = { onSelectLanguage(lang.code) },
                        label = { Text(lang.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extColors.headerContainer,
                            selectedLabelColor = extColors.headerContent
                        )
                    )
                }
            }

            // Translation provider
            Text(
                text = stringResource(R.string.voice_over_provider_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.voiceOverProvider == VoiceOverProvider.OFFLINE_ENGINE,
                    onClick = { onSelectProvider(VoiceOverProvider.OFFLINE_ENGINE) },
                    label = { Text(stringResource(R.string.voice_over_provider_offline)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extColors.headerContainer,
                        selectedLabelColor = extColors.headerContent
                    )
                )
                FilterChip(
                    selected = settings.voiceOverProvider == VoiceOverProvider.GOOGLE_TRANSLATE,
                    onClick = { onSelectProvider(VoiceOverProvider.GOOGLE_TRANSLATE) },
                    label = { Text(stringResource(R.string.voice_over_provider_google)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extColors.headerContainer,
                        selectedLabelColor = extColors.headerContent
                    )
                )
            }

            // Voice selector
            Text(
                text = stringResource(R.string.voice_over_voice_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableVoices.take(6).forEach { voiceName ->
                    val shortLabel = if (voiceName == "System") {
                        stringResource(R.string.voice_over_voice_system)
                    } else {
                        voiceName.take(18)
                    }
                    FilterChip(
                        selected = settings.voiceOverVoiceName == voiceName,
                        onClick = { onSelectVoice(voiceName) },
                        label = { Text(shortLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extColors.headerContainer,
                            selectedLabelColor = extColors.headerContent
                        )
                    )
                }
            }

            // Original audio volume slider (30% default)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.voice_over_original_volume),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${settings.voiceOverOriginalVolumePct}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = extColors.accentPrimary
                    )
                }
                Slider(
                    value = settings.voiceOverOriginalVolumePct.toFloat(),
                    onValueChange = { onSetOriginalVolumePct(it.roundToInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = extColors.accentPrimary,
                        activeTrackColor = extColors.accentPrimary
                    )
                )
            }

            // Translation volume slider (90% default)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.voice_over_translation_volume),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${settings.voiceOverTranslationVolumePct}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = extColors.accentPrimary
                    )
                }
                Slider(
                    value = settings.voiceOverTranslationVolumePct.toFloat(),
                    onValueChange = { onSetTranslationVolumePct(it.roundToInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = extColors.accentPrimary,
                        activeTrackColor = extColors.accentPrimary
                    )
                )
            }

            // Max speech rate slider (1.5x default)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.voice_over_speech_rate),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = String.format(Locale.US, "%.1fx", settings.voiceOverSpeechRate),
                        style = MaterialTheme.typography.labelLarge,
                        color = extColors.accentPrimary
                    )
                }
                Slider(
                    value = settings.voiceOverSpeechRate,
                    onValueChange = { onSetSpeechRate((it * 10f).roundToInt() / 10f) },
                    valueRange = 0.8f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = extColors.accentPrimary,
                        activeTrackColor = extColors.accentPrimary
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onTestVoice,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.voice_over_test_btn))
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_done))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun OnlineTranslationConsentDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Wifi,
                contentDescription = null,
                tint = LocalFirstPlayColors.current.accentPrimary
            )
        },
        title = { Text(stringResource(R.string.voice_over_online_consent_title)) },
        text = { Text(stringResource(R.string.voice_over_online_consent_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.voice_over_online_consent_allow))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
