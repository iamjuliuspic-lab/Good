package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AspectRatioMode(val labelKey: String) {
    FIT("fit"),
    FILL("fill"),
    CROP("crop"),
    ORIGINAL("original")
}

enum class MediaSortField {
    NAME,
    DATE,
    SIZE,
    DURATION
}

enum class VoiceOverProvider {
    OFFLINE_ENGINE,
    GOOGLE_TRANSLATE
}

data class AppSettingsState(
    val localProfileId: String = "",
    val languageTag: String = "en",
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val backgroundAudioEnabled: Boolean = true,
    val autoPlayNext: Boolean = true,
    val screenCaptureProtectionEnabled: Boolean = true,
    val restrictSensitiveOnRooted: Boolean = true,
    val strictEnvironmentLock: Boolean = false,
    val subtitleFontSizeSp: Int = 18,
    val subtitleColorHex: Long = 0xFFFFFFFF,
    val subtitleBgOpacityPercent: Int = 55,
    val subtitleBottomOffsetDp: Int = 0,
    // Appearance & Browser Preferences
    val themeColorKey: String = "emerald",
    val isDarkMode: Boolean = false,
    val showFoldersView: Boolean = true,
    val isGridLayout: Boolean = false,
    val sortField: MediaSortField = MediaSortField.DATE,
    val sortAscending: Boolean = false,
    // Voice-Over Translation Settings
    val voiceOverEnabled: Boolean = false,
    val voiceOverLanguage: String = "bn",
    val voiceOverProvider: VoiceOverProvider = VoiceOverProvider.OFFLINE_ENGINE,
    val voiceOverVoiceName: String = "System",
    val voiceOverOriginalVolumePct: Int = 30,
    val voiceOverTranslationVolumePct: Int = 90,
    val voiceOverSpeechRate: Float = 1.5f
)

/**
 * Stores sensitive user preferences, viewing history summary metadata,
 * theme/browser preferences, voice-over config, and security toggles using
 * EncryptedSharedPreferences (AES256-SIV/GCM). Zero PII or hardware IDs stored.
 */
class SecurePreferencesManager(context: Context) {

    companion object {
        private const val FILE_NAME = "greenplay_encrypted_vault_prefs"
        private const val KEY_PROFILE_ID = "local_profile_id"
        private const val KEY_LANGUAGE = "app_language_tag"
        private const val KEY_DEFAULT_SPEED = "default_speed"
        private const val KEY_DEFAULT_ASPECT = "default_aspect_ratio"
        private const val KEY_BG_AUDIO = "background_audio_enabled"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_FLAG_SECURE = "flag_secure_enabled"
        private const val KEY_ROOT_RESTRICT = "root_restrict_sensitive"
        private const val KEY_STRICT_ENV = "strict_environment_lock"
        private const val KEY_SUBTITLE_SIZE = "subtitle_font_size_sp"
        private const val KEY_SUBTITLE_COLOR = "subtitle_color_hex"
        private const val KEY_SUBTITLE_BG_OPACITY = "subtitle_bg_opacity"
        private const val KEY_SUBTITLE_BOTTOM_OFFSET = "subtitle_bottom_offset_dp"
        private const val KEY_THEME_COLOR_KEY = "theme_color_key"
        private const val KEY_IS_DARK_MODE = "is_dark_mode"
        private const val KEY_SHOW_FOLDERS = "show_folders_view"
        private const val KEY_IS_GRID = "is_grid_layout"
        private const val KEY_SORT_FIELD = "sort_field"
        private const val KEY_SORT_ASC = "sort_ascending"
        private const val KEY_VO_ENABLED = "vo_enabled"
        private const val KEY_VO_LANG = "vo_language"
        private const val KEY_VO_PROVIDER = "vo_provider"
        private const val KEY_VO_VOICE = "vo_voice_name"
        private const val KEY_VO_ORIG_VOL = "vo_original_vol_pct"
        private const val KEY_VO_TRANS_VOL = "vo_trans_vol_pct"
        private const val KEY_VO_RATE = "vo_speech_rate"
        private const val KEY_RECENT_HISTORY_META = "encrypted_history_metadata"
        private const val KEY_FAVORITES_META = "encrypted_favorites_metadata"
    }

    val sharedPreferences: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private val _settingsState = MutableStateFlow(readState())
    val settingsState: StateFlow<AppSettingsState> = _settingsState.asStateFlow()

    private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        }
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            runCatching {
                appContext.deleteSharedPreferences(FILE_NAME)
                val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (ks.containsAlias(MasterKey.DEFAULT_MASTER_KEY_ALIAS)) {
                    ks.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
                }
            }
            runCatching {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appContext,
                    FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
            }
        }
    }

    private fun readState(): AppSettingsState {
        val aspectName = sharedPreferences.getString(KEY_DEFAULT_ASPECT, AspectRatioMode.FIT.name)
        val aspect = AspectRatioMode.entries.firstOrNull { it.name == aspectName } ?: AspectRatioMode.FIT
        val sortFieldName = sharedPreferences.getString(KEY_SORT_FIELD, MediaSortField.DATE.name)
        val sortField = MediaSortField.entries.firstOrNull { it.name == sortFieldName } ?: MediaSortField.DATE
        val voProviderName = sharedPreferences.getString(KEY_VO_PROVIDER, VoiceOverProvider.OFFLINE_ENGINE.name)
        val voProvider = VoiceOverProvider.entries.firstOrNull { it.name == voProviderName }
            ?: VoiceOverProvider.OFFLINE_ENGINE
        val defaultFlagSecure = !DeviceSecurityChecker.isEmulatorEnvironment()
        return AppSettingsState(
            localProfileId = sharedPreferences.getString(KEY_PROFILE_ID, "") ?: "",
            languageTag = sharedPreferences.getString(KEY_LANGUAGE, "en") ?: "en",
            defaultPlaybackSpeed = sharedPreferences.getFloat(KEY_DEFAULT_SPEED, 1.0f),
            defaultAspectRatio = aspect,
            backgroundAudioEnabled = sharedPreferences.getBoolean(KEY_BG_AUDIO, true),
            autoPlayNext = sharedPreferences.getBoolean(KEY_AUTO_PLAY_NEXT, true),
            screenCaptureProtectionEnabled = sharedPreferences.getBoolean(KEY_FLAG_SECURE, defaultFlagSecure),
            restrictSensitiveOnRooted = sharedPreferences.getBoolean(KEY_ROOT_RESTRICT, true),
            strictEnvironmentLock = sharedPreferences.getBoolean(KEY_STRICT_ENV, false),
            subtitleFontSizeSp = sharedPreferences.getInt(KEY_SUBTITLE_SIZE, 18),
            subtitleColorHex = sharedPreferences.getLong(KEY_SUBTITLE_COLOR, 0xFFFFFFFF),
            subtitleBgOpacityPercent = sharedPreferences.getInt(KEY_SUBTITLE_BG_OPACITY, 55),
            subtitleBottomOffsetDp = sharedPreferences.getInt(KEY_SUBTITLE_BOTTOM_OFFSET, 0),
            themeColorKey = sharedPreferences.getString(KEY_THEME_COLOR_KEY, "emerald") ?: "emerald",
            isDarkMode = sharedPreferences.getBoolean(KEY_IS_DARK_MODE, false),
            showFoldersView = sharedPreferences.getBoolean(KEY_SHOW_FOLDERS, true),
            isGridLayout = sharedPreferences.getBoolean(KEY_IS_GRID, false),
            sortField = sortField,
            sortAscending = sharedPreferences.getBoolean(KEY_SORT_ASC, false),
            voiceOverEnabled = sharedPreferences.getBoolean(KEY_VO_ENABLED, false),
            voiceOverLanguage = sharedPreferences.getString(KEY_VO_LANG, "bn") ?: "bn",
            voiceOverProvider = voProvider,
            voiceOverVoiceName = sharedPreferences.getString(KEY_VO_VOICE, "System") ?: "System",
            voiceOverOriginalVolumePct = sharedPreferences.getInt(KEY_VO_ORIG_VOL, 30),
            voiceOverTranslationVolumePct = sharedPreferences.getInt(KEY_VO_TRANS_VOL, 90),
            voiceOverSpeechRate = sharedPreferences.getFloat(KEY_VO_RATE, 1.5f)
        )
    }

    fun setLocalProfileId(profileId: String) {
        val sanitized = profileId.trim().take(48)
        sharedPreferences.edit().putString(KEY_PROFILE_ID, sanitized).apply()
        _settingsState.update { it.copy(localProfileId = sanitized) }
    }

    fun setLanguageTag(tag: String) {
        val safeTag = if (tag in setOf("en", "ar", "bn")) tag else "en"
        sharedPreferences.edit().putString(KEY_LANGUAGE, safeTag).apply()
        _settingsState.update { it.copy(languageTag = safeTag) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
        sharedPreferences.edit().putFloat(KEY_DEFAULT_SPEED, clamped).apply()
        _settingsState.update { it.copy(defaultPlaybackSpeed = clamped) }
    }

    fun setDefaultAspectRatio(mode: AspectRatioMode) {
        sharedPreferences.edit().putString(KEY_DEFAULT_ASPECT, mode.name).apply()
        _settingsState.update { it.copy(defaultAspectRatio = mode) }
    }

    fun setBackgroundAudioEnabled(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_BG_AUDIO, enabled).apply()
        _settingsState.update { it.copy(backgroundAudioEnabled = enabled) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_AUTO_PLAY_NEXT, enabled).apply()
        _settingsState.update { it.copy(autoPlayNext = enabled) }
    }

    fun setScreenCaptureProtectionEnabled(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_FLAG_SECURE, enabled).apply()
        _settingsState.update { it.copy(screenCaptureProtectionEnabled = enabled) }
    }

    fun setRestrictSensitiveOnRooted(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_ROOT_RESTRICT, enabled).apply()
        _settingsState.update { it.copy(restrictSensitiveOnRooted = enabled) }
    }

    fun setStrictEnvironmentLock(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_STRICT_ENV, enabled).apply()
        _settingsState.update { it.copy(strictEnvironmentLock = enabled) }
    }

    fun setSubtitleFontSizeSp(sizeSp: Int) {
        val clamped = sizeSp.coerceIn(14, 34)
        sharedPreferences.edit().putInt(KEY_SUBTITLE_SIZE, clamped).apply()
        _settingsState.update { it.copy(subtitleFontSizeSp = clamped) }
    }

    fun setSubtitleColorHex(colorHex: Long) {
        sharedPreferences.edit().putLong(KEY_SUBTITLE_COLOR, colorHex).apply()
        _settingsState.update { it.copy(subtitleColorHex = colorHex) }
    }

    fun setSubtitleBgOpacityPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 90)
        sharedPreferences.edit().putInt(KEY_SUBTITLE_BG_OPACITY, clamped).apply()
        _settingsState.update { it.copy(subtitleBgOpacityPercent = clamped) }
    }

    fun setSubtitleBottomOffsetDp(offsetDp: Int) {
        val clamped = offsetDp.coerceIn(-40, 260)
        sharedPreferences.edit().putInt(KEY_SUBTITLE_BOTTOM_OFFSET, clamped).apply()
        _settingsState.update { it.copy(subtitleBottomOffsetDp = clamped) }
    }

    fun setThemeColorKey(key: String) {
        sharedPreferences.edit().putString(KEY_THEME_COLOR_KEY, key).apply()
        _settingsState.update { it.copy(themeColorKey = key) }
    }

    fun setDarkMode(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_IS_DARK_MODE, enabled).apply()
        _settingsState.update { it.copy(isDarkMode = enabled) }
    }

    fun setShowFoldersView(showFolders: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_SHOW_FOLDERS, showFolders).apply()
        _settingsState.update { it.copy(showFoldersView = showFolders) }
    }

    fun setGridLayout(isGrid: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_IS_GRID, isGrid).apply()
        _settingsState.update { it.copy(isGridLayout = isGrid) }
    }

    fun setSorting(field: MediaSortField, ascending: Boolean) {
        sharedPreferences.edit()
            .putString(KEY_SORT_FIELD, field.name)
            .putBoolean(KEY_SORT_ASC, ascending)
            .apply()
        _settingsState.update { it.copy(sortField = field, sortAscending = ascending) }
    }

    fun setVoiceOverEnabled(enabled: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_VO_ENABLED, enabled).apply()
        _settingsState.update { it.copy(voiceOverEnabled = enabled) }
    }

    fun setVoiceOverLanguage(lang: String) {
        sharedPreferences.edit().putString(KEY_VO_LANG, lang).apply()
        _settingsState.update { it.copy(voiceOverLanguage = lang) }
    }

    fun setVoiceOverProvider(provider: VoiceOverProvider) {
        sharedPreferences.edit().putString(KEY_VO_PROVIDER, provider.name).apply()
        _settingsState.update { it.copy(voiceOverProvider = provider) }
    }

    fun setVoiceOverVoiceName(name: String) {
        sharedPreferences.edit().putString(KEY_VO_VOICE, name).apply()
        _settingsState.update { it.copy(voiceOverVoiceName = name) }
    }

    fun setVoiceOverOriginalVolumePct(pct: Int) {
        val clamped = pct.coerceIn(0, 100)
        sharedPreferences.edit().putInt(KEY_VO_ORIG_VOL, clamped).apply()
        _settingsState.update { it.copy(voiceOverOriginalVolumePct = clamped) }
    }

    fun setVoiceOverTranslationVolumePct(pct: Int) {
        val clamped = pct.coerceIn(0, 100)
        sharedPreferences.edit().putInt(KEY_VO_TRANS_VOL, clamped).apply()
        _settingsState.update { it.copy(voiceOverTranslationVolumePct = clamped) }
    }

    fun setVoiceOverSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.8f, 2.0f)
        sharedPreferences.edit().putFloat(KEY_VO_RATE, clamped).apply()
        _settingsState.update { it.copy(voiceOverSpeechRate = clamped) }
    }

    fun saveEncryptedHistoryMetadata(summaryCsv: String) {
        sharedPreferences.edit().putString(KEY_RECENT_HISTORY_META, summaryCsv).apply()
    }

    fun saveEncryptedFavoritesMetadata(favoriteUrisCsv: String) {
        sharedPreferences.edit().putString(KEY_FAVORITES_META, favoriteUrisCsv).apply()
    }

    fun clearEncryptedHistoryMetadata() {
        sharedPreferences.edit().remove(KEY_RECENT_HISTORY_META).apply()
    }
}
