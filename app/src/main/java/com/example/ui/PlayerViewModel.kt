package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.GreenPlayApplication
import com.example.R
import com.example.data.VideoEntity
import com.example.player.AudioEqualizerManager
import com.example.player.EqualizerUiState
import com.example.player.PlaybackAudioBridge
import com.example.player.PlaybackService
import com.example.player.SubtitleCue
import com.example.player.SubtitleParser
import com.example.player.VoiceOverManager
import com.example.security.AppSettingsState
import com.example.security.AspectRatioMode
import com.example.security.UriSecurityValidator
import com.example.security.VoiceOverProvider
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class EmbeddedTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean,
    val trackGroup: TrackGroup
)

data class PlayerUiState(
    val currentVideo: VideoEntity? = null,
    val queue: List<VideoEntity> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val isKidsLocked: Boolean = false,
    val loopStartMs: Long? = null,
    val loopEndMs: Long? = null,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val activeSubtitleText: String? = null,
    val activeTranslatedSubtitleText: String? = null,
    val embeddedActiveSubtitleText: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val subtitleLabel: String? = null,
    val embeddedAudioTracks: List<EmbeddedTrackOption> = emptyList(),
    val embeddedSubtitleTracks: List<EmbeddedTrackOption> = emptyList(),
    val availableTtsVoices: List<String> = listOf("System"),
    val showOnlineTranslationConsentDialog: Boolean = false,
    val onlineTranslationApproved: Boolean = false,
    val errorMessage: String? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as GreenPlayApplication
    private val repository = app.container.repository
    private val securePrefs = app.container.securePreferences

    val settings: StateFlow<AppSettingsState> = securePrefs.settingsState

    private val equalizerManager = AudioEqualizerManager()
    val equalizerState: StateFlow<EqualizerUiState> = equalizerManager.state

    private val voiceOverManager = VoiceOverManager(app)

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            playbackSpeed = securePrefs.settingsState.value.defaultPlaybackSpeed,
            aspectRatioMode = securePrefs.settingsState.value.defaultAspectRatio
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingQueue: List<VideoEntity> = emptyList()
    private var pendingStartIndex: Int = 0
    private var progressTickerJob: Job? = null
    private var voiceOverJob: Job? = null

    private val _playerInstance = MutableStateFlow<Player?>(null)
    val playerInstance: StateFlow<Player?> = _playerInstance.asStateFlow()

    init {
        voiceOverManager.initialize()
        viewModelScope.launch {
            PlaybackAudioBridge.audioSessionId.collect { sessionId ->
                if (sessionId > 0) {
                    equalizerManager.attachToSession(sessionId)
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                persistCurrentProgress()
                voiceOverManager.stopSpeaking()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val uriStr = mediaItem?.localConfiguration?.uri?.toString() ?: return
            val controllerIdx = mediaController?.currentMediaItemIndex ?: _uiState.value.currentIndex
            viewModelScope.launch {
                val video = repository.getVideoByUri(uriStr)
                    ?: _uiState.value.queue.getOrNull(controllerIdx)
                if (video != null) {
                    _uiState.update {
                        it.copy(
                            currentVideo = video,
                            currentIndex = controllerIdx.coerceIn(0, it.queue.lastIndex.coerceAtLeast(0)),
                            loopStartMs = null,
                            loopEndMs = null,
                            subtitleOffsetMs = video.subtitleOffsetMs,
                            subtitleLabel = video.subtitleLabel,
                            activeTranslatedSubtitleText = null
                        )
                    }
                    loadAttachedSubtitleIfPresent(video)
                }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            extractEmbeddedTracks(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            val text = cueGroup.cues.mapNotNull { it.text?.toString() }
                .joinToString("\n")
                .trim()
                .takeIf { it.isNotEmpty() }
            _uiState.update { it.copy(embeddedActiveSubtitleText = text) }
        }
    }

    fun connectController() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                mediaController = controller
                _playerInstance.value = controller
                controller.addListener(playerListener)
                controller.playbackParameters = PlaybackParameters(_uiState.value.playbackSpeed)
                startProgressTicker()
                if (pendingQueue.isNotEmpty()) {
                    applyQueueToController(controller, pendingQueue, pendingStartIndex)
                    pendingQueue = emptyList()
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun startPlayback(items: List<VideoEntity>, startIndex: Int = 0) {
        val safeList = items.filter {
            UriSecurityValidator.isSupportedMediaUri(app, Uri.parse(it.uriString))
        }
        if (safeList.isEmpty()) {
            _uiState.update { it.copy(errorMessage = app.getString(R.string.player_invalid_uri)) }
            return
        }
        val clampedIndex = startIndex.coerceIn(0, safeList.lastIndex)
        val controller = mediaController
        if (controller == null) {
            pendingQueue = safeList
            pendingStartIndex = clampedIndex
            connectController()
        } else {
            applyQueueToController(controller, safeList, clampedIndex)
        }
    }

    private fun applyQueueToController(
        controller: MediaController,
        items: List<VideoEntity>,
        startIndex: Int
    ) {
        val targetItem = items[startIndex]
        val mediaItems = items.map { item ->
            MediaItem.Builder()
                .setUri(Uri.parse(item.uriString))
                .setMediaId(item.id.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(item.title)
                        .setArtist(item.artist.ifBlank { null })
                        .setAlbumTitle(item.album.ifBlank { null })
                        .build()
                )
                .build()
        }

        val resumePos = if (targetItem.lastPositionMs > 2000L &&
            (targetItem.durationMs == 0L || targetItem.lastPositionMs < targetItem.durationMs - 3000L)
        ) {
            targetItem.lastPositionMs
        } else {
            0L
        }

        controller.setMediaItems(mediaItems, startIndex, resumePos)
        controller.playbackParameters = PlaybackParameters(_uiState.value.playbackSpeed)
        controller.repeatMode = _uiState.value.repeatMode
        controller.shuffleModeEnabled = _uiState.value.shuffleEnabled
        controller.prepare()
        controller.play()

        _uiState.update {
            it.copy(
                currentVideo = targetItem,
                queue = items,
                currentIndex = startIndex,
                currentPositionMs = resumePos,
                durationMs = targetItem.durationMs,
                loopStartMs = null,
                loopEndMs = null,
                subtitleOffsetMs = targetItem.subtitleOffsetMs,
                subtitleLabel = targetItem.subtitleLabel,
                activeTranslatedSubtitleText = null,
                availableTtsVoices = voiceOverManager.getAvailableVoices(),
                errorMessage = null
            )
        }
        viewModelScope.launch { loadAttachedSubtitleIfPresent(targetItem) }
    }

    private suspend fun loadAttachedSubtitleIfPresent(video: VideoEntity) {
        val subUriStr = video.subtitleUriString
        if (subUriStr.isNullOrBlank()) {
            _uiState.update { it.copy(subtitleCues = emptyList(), activeSubtitleText = null) }
            return
        }
        val cues = SubtitleParser.parse(app, Uri.parse(subUriStr))
        _uiState.update { it.copy(subtitleCues = cues) }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                val controller = mediaController
                if (controller != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                        ?: _uiState.value.currentVideo?.durationMs
                        ?: 0L

                    val loopStart = _uiState.value.loopStartMs
                    val loopEnd = _uiState.value.loopEndMs
                    if (loopStart != null && loopEnd != null && loopEnd > loopStart && pos >= loopEnd) {
                        controller.seekTo(loopStart)
                    }

                    val extCue = SubtitleParser.findActiveCue(
                        _uiState.value.subtitleCues,
                        pos,
                        _uiState.value.subtitleOffsetMs
                    )
                    val effectiveCue = extCue ?: _uiState.value.embeddedActiveSubtitleText

                    _uiState.update {
                        it.copy(
                            currentPositionMs = pos,
                            durationMs = dur,
                            isPlaying = controller.isPlaying,
                            activeSubtitleText = effectiveCue
                        )
                    }

                    if (settings.value.voiceOverEnabled && controller.isPlaying && !effectiveCue.isNullOrBlank()) {
                        triggerVoiceOverForCue(effectiveCue)
                    }

                    tick++
                    if (tick % 10 == 0 && controller.isPlaying) {
                        persistCurrentProgress()
                    }
                }
                delay(150L)
            }
        }
    }

    private fun triggerVoiceOverForCue(cueText: String) {
        if (voiceOverJob?.isActive == true) return
        val prefs = settings.value
        val state = _uiState.value
        voiceOverJob = viewModelScope.launch {
            val translated = voiceOverManager.processSubtitleCue(
                cueText = cueText,
                targetLangCode = prefs.voiceOverLanguage,
                provider = prefs.voiceOverProvider,
                onlineSessionApproved = state.onlineTranslationApproved,
                voiceName = prefs.voiceOverVoiceName,
                originalVolPct = prefs.voiceOverOriginalVolumePct,
                translationVolPct = prefs.voiceOverTranslationVolumePct,
                speechRate = prefs.voiceOverSpeechRate
            )
            if (translated != null) {
                _uiState.update { it.copy(activeTranslatedSubtitleText = translated) }
            }
        }
    }

    fun persistCurrentProgress() {
        val video = _uiState.value.currentVideo ?: return
        val controller = mediaController ?: return
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: video.durationMs
        viewModelScope.launch {
            repository.updatePlaybackProgress(video.id, pos, dur)
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun playNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        }
    }

    fun playPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L && !controller.hasPreviousMediaItem()) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index in _uiState.value.queue.indices) {
            controller.seekTo(index, 0L)
            controller.play()
        }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        mediaController?.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mediaController?.repeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val dur = _uiState.value.durationMs
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        controller.seekTo(target)
        _uiState.update { it.copy(currentPositionMs = target) }
    }

    fun seekBy(deltaMs: Long) {
        val current = mediaController?.currentPosition ?: _uiState.value.currentPositionMs
        seekTo(current + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun cycleAspectRatio() {
        val modes = AspectRatioMode.entries
        val next = modes[(_uiState.value.aspectRatioMode.ordinal + 1) % modes.size]
        _uiState.update { it.copy(aspectRatioMode = next) }
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        _uiState.update { it.copy(aspectRatioMode = mode) }
    }

    fun toggleKidsLock() {
        _uiState.update { it.copy(isKidsLocked = !it.isKidsLocked) }
    }

    fun toggleAbLoopStep() {
        val state = _uiState.value
        val pos = mediaController?.currentPosition ?: state.currentPositionMs
        when {
            state.loopStartMs == null -> _uiState.update { it.copy(loopStartMs = pos, loopEndMs = null) }
            state.loopEndMs == null -> {
                if (pos > state.loopStartMs + 500L) {
                    _uiState.update { it.copy(loopEndMs = pos) }
                } else {
                    _uiState.update { it.copy(loopStartMs = null, loopEndMs = null) }
                }
            }
            else -> _uiState.update { it.copy(loopStartMs = null, loopEndMs = null) }
        }
    }

    fun toggleFavoriteCurrent() {
        val id = _uiState.value.currentVideo?.id ?: return
        viewModelScope.launch {
            repository.toggleFavorite(id)
            refreshVideoMetadata(id)
        }
    }

    fun refreshVideoMetadata(id: Long) {
        viewModelScope.launch {
            val updated = repository.getVideoById(id) ?: return@launch
            _uiState.update { state ->
                state.copy(
                    currentVideo = if (state.currentVideo?.id == id) updated else state.currentVideo,
                    queue = state.queue.map { if (it.id == id) updated else it }
                )
            }
        }
    }

    fun saveLyricsForCurrent(lyrics: String) {
        val id = _uiState.value.currentVideo?.id ?: return
        viewModelScope.launch {
            repository.updateLyrics(id, lyrics)
            val updated = repository.getVideoById(id)
            if (updated != null) {
                _uiState.update { it.copy(currentVideo = updated) }
            }
        }
    }

    fun loadExternalSubtitle(uri: Uri) {
        val video = _uiState.value.currentVideo ?: return
        viewModelScope.launch {
            val saved = repository.attachSubtitle(video.id, uri)
            if (!saved) {
                _uiState.update { it.copy(errorMessage = app.getString(R.string.player_invalid_uri)) }
                return@launch
            }
            val updated = repository.getVideoById(video.id) ?: video
            val cues = SubtitleParser.parse(app, uri)
            _uiState.update {
                it.copy(
                    currentVideo = updated,
                    subtitleCues = cues,
                    subtitleOffsetMs = 0L,
                    subtitleLabel = updated.subtitleLabel
                )
            }
        }
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        val video = _uiState.value.currentVideo ?: return
        val next = (_uiState.value.subtitleOffsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
        _uiState.update { it.copy(subtitleOffsetMs = next) }
        viewModelScope.launch {
            repository.updateSubtitleOffset(video.id, next)
        }
    }

    fun resetSubtitleOffset() {
        val video = _uiState.value.currentVideo ?: return
        _uiState.update { it.copy(subtitleOffsetMs = 0L) }
        viewModelScope.launch {
            repository.updateSubtitleOffset(video.id, 0L)
        }
    }

    fun setSubtitleFontSize(sizeSp: Int) = securePrefs.setSubtitleFontSizeSp(sizeSp)
    fun setSubtitleColor(colorHex: Long) = securePrefs.setSubtitleColorHex(colorHex)
    fun setSubtitleBgOpacity(percent: Int) = securePrefs.setSubtitleBgOpacityPercent(percent)
    fun setSubtitleBottomOffsetDp(offsetDp: Int) = securePrefs.setSubtitleBottomOffsetDp(offsetDp)
    fun toggleBackgroundAudio(enabled: Boolean) = securePrefs.setBackgroundAudioEnabled(enabled)

    // Equalizer actions
    fun setEqualizerEnabled(enabled: Boolean) = equalizerManager.setEnabled(enabled)
    fun selectEqualizerPreset(index: Int) = equalizerManager.selectPreset(index)
    fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) = equalizerManager.setBandLevel(bandIndex, levelMb)

    // Voice-Over Translation actions
    fun setVoiceOverEnabled(enabled: Boolean) {
        securePrefs.setVoiceOverEnabled(enabled)
        if (!enabled) {
            voiceOverManager.stopSpeaking()
            _uiState.update { it.copy(activeTranslatedSubtitleText = null) }
        } else {
            _uiState.update { it.copy(availableTtsVoices = voiceOverManager.getAvailableVoices()) }
        }
    }

    fun setVoiceOverLanguage(code: String) = securePrefs.setVoiceOverLanguage(code)

    fun setVoiceOverProvider(provider: VoiceOverProvider) {
        if (provider == VoiceOverProvider.GOOGLE_TRANSLATE && !_uiState.value.onlineTranslationApproved) {
            _uiState.update { it.copy(showOnlineTranslationConsentDialog = true) }
        } else {
            securePrefs.setVoiceOverProvider(provider)
        }
    }

    fun confirmOnlineTranslationConsent() {
        securePrefs.setVoiceOverProvider(VoiceOverProvider.GOOGLE_TRANSLATE)
        _uiState.update {
            it.copy(
                onlineTranslationApproved = true,
                showOnlineTranslationConsentDialog = false
            )
        }
    }

    fun dismissOnlineTranslationConsent() {
        securePrefs.setVoiceOverProvider(VoiceOverProvider.OFFLINE_ENGINE)
        _uiState.update {
            it.copy(
                onlineTranslationApproved = false,
                showOnlineTranslationConsentDialog = false
            )
        }
    }

    fun setVoiceOverVoiceName(name: String) = securePrefs.setVoiceOverVoiceName(name)
    fun setVoiceOverOriginalVolumePct(pct: Int) = securePrefs.setVoiceOverOriginalVolumePct(pct)
    fun setVoiceOverTranslationVolumePct(pct: Int) = securePrefs.setVoiceOverTranslationVolumePct(pct)
    fun setVoiceOverSpeechRate(rate: Float) = securePrefs.setVoiceOverSpeechRate(rate)

    fun testVoiceOverSample() {
        val prefs = settings.value
        val sampleText = _uiState.value.activeSubtitleText
            ?: app.getString(R.string.voice_over_sample_text)
        viewModelScope.launch {
            val translated = voiceOverManager.translateText(
                text = sampleText,
                targetLangCode = prefs.voiceOverLanguage,
                provider = prefs.voiceOverProvider,
                onlineSessionApproved = _uiState.value.onlineTranslationApproved
            )
            voiceOverManager.speakText(
                text = translated,
                targetLangCode = prefs.voiceOverLanguage,
                voiceName = prefs.voiceOverVoiceName,
                translationVolPct = prefs.voiceOverTranslationVolumePct,
                speechRate = prefs.voiceOverSpeechRate
            )
        }
    }

    fun selectEmbeddedTrack(option: EmbeddedTrackOption) {
        val controller = mediaController ?: return
        val params = controller.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(option.trackGroup, option.trackIndex))
            .build()
        controller.trackSelectionParameters = params
    }

    private fun extractEmbeddedTracks(tracks: Tracks) {
        val audioList = mutableListOf<EmbeddedTrackOption>()
        val subList = mutableListOf<EmbeddedTrackOption>()

        tracks.groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val format = group.getTrackFormat(tIdx)
                val label = listOfNotNull(
                    format.label,
                    format.language?.uppercase()
                ).distinct().joinToString(" • ").ifBlank { "Track ${tIdx + 1}" }

                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> audioList += EmbeddedTrackOption(
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        label = label,
                        isSelected = group.isTrackSelected(tIdx),
                        trackGroup = group.mediaTrackGroup
                    )
                    C.TRACK_TYPE_TEXT -> subList += EmbeddedTrackOption(
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        label = label,
                        isSelected = group.isTrackSelected(tIdx),
                        trackGroup = group.mediaTrackGroup
                    )
                }
            }
        }
        _uiState.update {
            it.copy(
                embeddedAudioTracks = audioList,
                embeddedSubtitleTracks = subList
            )
        }
    }

    fun handleStopIfBackgroundAudioDisabled() {
        persistCurrentProgress()
        if (!settings.value.backgroundAudioEnabled) {
            mediaController?.pause()
            voiceOverManager.stopSpeaking()
        }
    }

    fun releaseController() {
        persistCurrentProgress()
        progressTickerJob?.cancel()
        voiceOverJob?.cancel()
        voiceOverManager.release()
        equalizerManager.release()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        _playerInstance.value = null
    }

    override fun onCleared() {
        releaseController()
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                PlayerViewModel(app)
            }
        }
    }
}
