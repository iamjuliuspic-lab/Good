package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.AppSettingsState
import com.example.security.AspectRatioMode
import com.example.security.SecurityPosture
import com.example.ui.components.SaasAmbientBackground
import com.example.ui.components.SaasGlassCard
import com.example.ui.components.SaasIconBadge
import com.example.ui.theme.LocalFirstPlayColors
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    securityPosture: SecurityPosture,
    isSensitiveRestricted: Boolean,
    onBack: () -> Unit,
    onOpenThemes: () -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSaveProfileId: (String) -> Unit,
    onSelectDefaultSpeed: (Float) -> Unit,
    onSelectDefaultAspect: (AspectRatioMode) -> Unit,
    onToggleBackgroundAudio: (Boolean) -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleRootRestrict: (Boolean) -> Unit,
    onToggleStrictEnvLock: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalFirstPlayColors.current
    var profileInput by remember(settings.localProfileId) {
        mutableStateOf(settings.localProfileId)
    }

    SaasAmbientBackground(
        modifier = modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom))
    ) {
        Surface(
            color = extColors.headerContainer,
            shadowElevation = if (extColors.isDark) 0.dp else 2.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBarsIgnoringVisibility
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = extColors.headerContent
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extColors.cardSurface,
                        border = BorderStroke(1.dp, extColors.accentPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(id = R.drawable.img_icon_fg),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = extColors.headerContent
                    )
                }
                HorizontalDivider(color = extColors.borderSubtle.copy(alpha = 0.8f), thickness = 1.dp)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_list"),
            contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Theme & Dark Mode Card
            item {
                SettingsCard(
                    title = stringResource(R.string.menu_themes),
                    icon = Icons.Filled.Palette
                ) {
                    SettingsToggleRow(
                        title = stringResource(R.string.theme_dark_mode_title),
                        subtitle = stringResource(R.string.theme_dark_mode_desc),
                        checked = settings.isDarkMode,
                        onCheckedChange = onToggleDarkMode,
                        testTag = "settings_dark_mode_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onOpenThemes,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.theme_open_picker_btn))
                    }
                }
            }

            // Multilingual Switcher (English, Arabic RTL, Bengali)
            item {
                SettingsCard(
                    title = stringResource(R.string.settings_section_language),
                    icon = Icons.Filled.Language
                ) {
                    val languages = listOf(
                        "en" to stringResource(R.string.settings_lang_en),
                        "ar" to stringResource(R.string.settings_lang_ar),
                        "bn" to stringResource(R.string.settings_lang_bn)
                    )
                    languages.forEach { (tag, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectLanguage(tag) }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("lang_$tag"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.languageTag == tag,
                                onClick = { onSelectLanguage(tag) },
                                colors = RadioButtonDefaults.colors(selectedColor = extColors.accentPrimary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            // Local Profile ID
            item {
                SettingsCard(
                    title = stringResource(R.string.settings_section_profile),
                    icon = Icons.Filled.Person
                ) {
                    OutlinedTextField(
                        value = profileInput,
                        onValueChange = { profileInput = it },
                        label = { Text(stringResource(R.string.settings_profile_id_label)) },
                        placeholder = { Text(stringResource(R.string.settings_profile_id_placeholder)) },
                        enabled = !isSensitiveRestricted,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_id_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_profile_id_helper),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onSaveProfileId(profileInput) },
                        enabled = !isSensitiveRestricted,
                        colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("profile_save_button")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }

            // Playback Preferences
            item {
                SettingsCard(
                    title = stringResource(R.string.settings_section_playback),
                    icon = Icons.Filled.PlayCircleOutline
                ) {
                    Text(text = stringResource(R.string.settings_default_speed), style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            FilterChip(
                                selected = settings.defaultPlaybackSpeed == speed,
                                onClick = { onSelectDefaultSpeed(speed) },
                                label = { Text("${speed}x") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extColors.headerContainer,
                                    selectedLabelColor = extColors.headerContent
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(text = stringResource(R.string.settings_default_aspect), style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AspectRatioMode.entries.forEach { mode ->
                            val label = when (mode) {
                                AspectRatioMode.FIT -> stringResource(R.string.player_aspect_fit)
                                AspectRatioMode.FILL -> stringResource(R.string.player_aspect_fill)
                                AspectRatioMode.CROP -> stringResource(R.string.player_aspect_crop)
                                AspectRatioMode.ORIGINAL -> stringResource(R.string.player_aspect_original)
                            }
                            FilterChip(
                                selected = settings.defaultAspectRatio == mode,
                                onClick = { onSelectDefaultAspect(mode) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extColors.headerContainer,
                                    selectedLabelColor = extColors.headerContent
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = extColors.borderSubtle)
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_bg_audio_title),
                        subtitle = stringResource(R.string.settings_bg_audio_desc),
                        checked = settings.backgroundAudioEnabled,
                        onCheckedChange = onToggleBackgroundAudio
                    )
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_autoplay_title),
                        subtitle = stringResource(R.string.settings_autoplay_desc),
                        checked = settings.autoPlayNext,
                        onCheckedChange = onToggleAutoPlayNext
                    )
                }
            }

            // Security & Privacy Hardening
            item {
                SettingsCard(
                    title = stringResource(R.string.settings_section_security),
                    icon = Icons.Filled.Security
                ) {
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_flag_secure_title),
                        subtitle = stringResource(R.string.settings_flag_secure_desc),
                        checked = settings.screenCaptureProtectionEnabled,
                        onCheckedChange = onToggleFlagSecure,
                        testTag = "flag_secure_switch"
                    )
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_root_restrict_title),
                        subtitle = stringResource(R.string.settings_root_restrict_desc),
                        checked = settings.restrictSensitiveOnRooted,
                        onCheckedChange = onToggleRootRestrict
                    )
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_strict_env_title),
                        subtitle = stringResource(R.string.settings_strict_env_desc),
                        checked = settings.strictEnvironmentLock,
                        onCheckedChange = onToggleStrictEnvLock
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.security_status_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = extColors.accentDark
                            )
                            SecurityStatusRow(
                                ok = !securityPosture.isRooted,
                                label = if (securityPosture.isRooted) {
                                    stringResource(R.string.security_root_detected)
                                } else {
                                    stringResource(R.string.security_root_clean)
                                }
                            )
                            SecurityStatusRow(
                                ok = !securityPosture.isEmulator,
                                label = if (securityPosture.isEmulator) {
                                    stringResource(R.string.security_emulator_detected)
                                } else {
                                    stringResource(R.string.security_emulator_clean)
                                }
                            )
                            SecurityStatusRow(
                                ok = securityPosture.keystoreActive,
                                label = stringResource(R.string.security_db_encrypted)
                            )
                            SecurityStatusRow(
                                ok = true,
                                label = stringResource(R.string.security_offline_first_mode)
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    SaasGlassCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = 18.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SaasIconBadge(
                icon = icon,
                tint = extColors.accentPrimary,
                size = 34.dp,
                iconSize = 18.dp,
                shape = RoundedCornerShape(10.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val extColors = LocalFirstPlayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = extColors.accentPrimary
            ),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun SecurityStatusRow(ok: Boolean, label: String) {
    val extColors = LocalFirstPlayColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (ok) extColors.accentPrimary else WarningAmber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
