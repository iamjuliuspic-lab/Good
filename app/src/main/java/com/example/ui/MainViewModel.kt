package com.example.ui

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.GreenPlayApplication
import com.example.R
import com.example.data.DeleteMode
import com.example.data.FolderEntity
import com.example.data.MediaDestination
import com.example.data.MediaFileManager
import com.example.data.MediaFileOpResult
import com.example.data.PendingMediaConfirmation
import com.example.data.PlaylistWithVideos
import com.example.data.VideoEntity
import com.example.downloader.DownloadFormatOption
import com.example.downloader.DownloadTaskItem
import com.example.downloader.LinkInspectionResult
import com.example.downloader.MediaDownloadManager
import com.example.security.AppSettingsState
import com.example.security.AspectRatioMode
import com.example.security.DeviceSecurityChecker
import com.example.security.MediaSortField
import com.example.security.SecurityPosture
import com.example.sharing.NearbyShareEngine
import com.example.sharing.ShareSessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

object MediaSorter {
    fun sort(
        items: List<VideoEntity>,
        field: MediaSortField,
        ascending: Boolean
    ): List<VideoEntity> {
        val comparator: Comparator<VideoEntity> = when (field) {
            MediaSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            MediaSortField.DATE -> compareBy { it.addedAtMs }
            MediaSortField.SIZE -> compareBy { it.fileSizeBytes }
            MediaSortField.DURATION -> compareBy { it.durationMs }
        }
        return if (ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as GreenPlayApplication
    private val repository = app.container.repository
    private val securePrefs = app.container.securePreferences
    private val downloadManager = MediaDownloadManager(app)
    private val shareEngine = NearbyShareEngine(app)
    private val fileManager = MediaFileManager(app)
    private var rescanJob: Job? = null
    private var lastAutoClipboardUrl: String? = null

    private val _autoFilledDownloadUrl = MutableStateFlow<String?>(null)
    val autoFilledDownloadUrl: StateFlow<String?> = _autoFilledDownloadUrl.asStateFlow()

    private val _pendingSharedDownloadUrl = MutableStateFlow<String?>(null)
    val pendingSharedDownloadUrl: StateFlow<String?> = _pendingSharedDownloadUrl.asStateFlow()

    private val _pendingExternalMediaUris = MutableStateFlow<List<Uri>>(emptyList())
    val pendingExternalMediaUris: StateFlow<List<Uri>> = _pendingExternalMediaUris.asStateFlow()

    val settings: StateFlow<AppSettingsState> = securePrefs.settingsState

    private val _securityPosture = MutableStateFlow(
        SecurityPosture(
            isRooted = false,
            isEmulator = DeviceSecurityChecker.isEmulatorEnvironment(),
            hasInternetPermission = true,
            keystoreActive = true,
            rootIndicators = emptyList(),
            emulatorIndicators = emptyList()
        )
    )
    val securityPosture: StateFlow<SecurityPosture> = _securityPosture.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _securityPosture.value = app.container.evaluateSecurityPosture(app)
        }
    }

    private val _securityBannerDismissed = MutableStateFlow(false)
    val securityBannerDismissed: StateFlow<Boolean> = _securityBannerDismissed.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedVideoFolderUri = MutableStateFlow<String?>(null)
    val selectedVideoFolderUri: StateFlow<String?> = _selectedVideoFolderUri.asStateFlow()

    private val _selectedAudioFolderUri = MutableStateFlow<String?>(null)
    val selectedAudioFolderUri: StateFlow<String?> = _selectedAudioFolderUri.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val uiMessages = _uiMessages.asSharedFlow()

    // Downloader UI state
    val downloadTasks: StateFlow<List<DownloadTaskItem>> = downloadManager.downloads
    private val _isInspectingLink = MutableStateFlow(false)
    val isInspectingLink: StateFlow<Boolean> = _isInspectingLink.asStateFlow()
    private val _inspectionResult = MutableStateFlow<LinkInspectionResult?>(null)
    val inspectionResult: StateFlow<LinkInspectionResult?> = _inspectionResult.asStateFlow()
    private val _linkInspectError = MutableStateFlow<String?>(null)
    val linkInspectError: StateFlow<String?> = _linkInspectError.asStateFlow()

    // Nearby File Sharing UI state
    val shareState: StateFlow<ShareSessionState> = shareEngine.state

    // Pending Scoped Storage system confirmation (MediaStore Trash / Delete / Rename)
    private val _pendingIntentSender = MutableStateFlow<Pair<IntentSender, PendingMediaConfirmation>?>(null)
    val pendingIntentSender: StateFlow<Pair<IntentSender, PendingMediaConfirmation>?> = _pendingIntentSender.asStateFlow()

    private val sortPreference = settings
        .map { it.sortField to it.sortAscending }
        .distinctUntilChanged()

    val allVideos: StateFlow<List<VideoEntity>> = combine(
        repository.allVideos,
        sortPreference
    ) { items, (field, asc) ->
        MediaSorter.sort(items, field, asc)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAudioTracks: StateFlow<List<VideoEntity>> = combine(
        repository.allAudioTracks,
        sortPreference
    ) { items, (field, asc) ->
        MediaSorter.sort(items, field, asc)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val continueWatching: StateFlow<List<VideoEntity>> = repository.continueWatching
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<VideoEntity>> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<VideoEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lastPlayedMedia: StateFlow<VideoEntity?> = repository.history
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val videoFolders: StateFlow<List<FolderEntity>> = repository.videoFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audioFolders: StateFlow<List<FolderEntity>> = repository.audioFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithVideos>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videoSearchResults: StateFlow<List<VideoEntity>> = combine(
        _searchQuery.flatMapLatest { q ->
            if (q.isBlank()) repository.allVideos else repository.searchMediaByType(VideoEntity.MEDIA_TYPE_VIDEO, q)
        },
        sortPreference
    ) { items, (field, asc) ->
        MediaSorter.sort(items, field, asc)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audioSearchResults: StateFlow<List<VideoEntity>> = combine(
        _searchQuery.flatMapLatest { q ->
            if (q.isBlank()) repository.allAudioTracks else repository.searchMediaByType(VideoEntity.MEDIA_TYPE_AUDIO, q)
        },
        sortPreference
    ) { items, (field, asc) ->
        MediaSorter.sort(items, field, asc)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folderVideos: StateFlow<List<VideoEntity>> = combine(
        _selectedVideoFolderUri.flatMapLatest { folderUri ->
            if (folderUri == null) repository.allVideos
            else repository.observeMediaInFolder(folderUri, VideoEntity.MEDIA_TYPE_VIDEO)
        },
        sortPreference
    ) { items, (field, asc) ->
        MediaSorter.sort(items, field, asc)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folderAudios: StateFlow<List<VideoEntity>> = combine(
        _selectedAudioFolderUri.flatMapLatest { folderUri ->
            if (folderUri == null) repository.allAudioTracks
            else repository.observeMediaInFolder(folderUri, VideoEntity.MEDIA_TYPE_AUDIO)
        },
        sortPreference
    ) { items, (field, asc) ->
        MediaSorter.sort(items, field, asc)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    override fun onCleared() {
        shareEngine.release()
        super.onCleared()
    }

    fun scanDeviceMedia() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            runCatching {
                repository.scanDeviceMedia()
            }
            _isScanning.value = false
        }
    }

    fun scheduleDeviceRescan() {
        rescanJob?.cancel()
        rescanJob = viewModelScope.launch {
            delay(850L)
            scanDeviceMedia()
        }
    }

    fun queueSharedDownloadUrl(url: String) {
        val cleanUrl = MediaDownloadManager.extractFirstPublicUrl(url) ?: return
        _pendingSharedDownloadUrl.value = cleanUrl
    }

    fun consumePendingSharedDownloadUrl(): String? {
        val current = _pendingSharedDownloadUrl.value
        _pendingSharedDownloadUrl.value = null
        return current
    }

    fun queueExternalMediaUris(uris: List<Uri>) {
        if (uris.isNotEmpty()) {
            _pendingExternalMediaUris.value = uris
        }
    }

    fun consumePendingExternalMediaUris(): List<Uri> {
        val current = _pendingExternalMediaUris.value
        _pendingExternalMediaUris.value = emptyList()
        return current
    }

    fun claimAutoClipboardUrl(url: String): Boolean {
        val normalized = MediaDownloadManager.extractFirstPublicUrl(url) ?: return false
        if (normalized == lastAutoClipboardUrl) return false
        lastAutoClipboardUrl = normalized
        return true
    }

    fun inspectDownloadLink(rawUrl: String) {
        val cleanUrl = MediaDownloadManager.extractFirstPublicUrl(rawUrl) ?: rawUrl.trim()
        if (cleanUrl.isNotBlank()) {
            lastAutoClipboardUrl = cleanUrl
            _autoFilledDownloadUrl.value = cleanUrl
        }
        viewModelScope.launch {
            _isInspectingLink.value = true
            _linkInspectError.value = null
            _inspectionResult.value = null
            val res = downloadManager.inspectLink(cleanUrl)
            res.onSuccess { info ->
                _inspectionResult.value = info
            }.onFailure { err ->
                _linkInspectError.value = err.message ?: app.getString(R.string.download_inspect_failed)
            }
            _isInspectingLink.value = false
        }
    }

    fun dismissInspectionSheet() {
        _inspectionResult.value = null
    }

    fun clearLinkInspectError() {
        _linkInspectError.value = null
    }

    fun resolveDetectedWebStreams(sourceUrl: String, title: String, detectedUrls: List<String>) {
        if (detectedUrls.isEmpty()) return
        viewModelScope.launch {
            _isInspectingLink.value = true
            _linkInspectError.value = null
            val info = downloadManager.enrichSniffedStreams(sourceUrl, title, detectedUrls)
            if (info.options.isNotEmpty()) {
                _inspectionResult.value = info
            } else {
                _linkInspectError.value = app.getString(R.string.download_inspect_failed)
            }
            _isInspectingLink.value = false
        }
    }

    fun startMediaDownload(result: LinkInspectionResult, option: DownloadFormatOption) {
        _inspectionResult.value = null
        downloadManager.startDownload(
            title = result.title,
            sourceUrl = result.sourceUrl,
            option = option
        ) { savedUri ->
            repository.importVideoUris(listOf(savedUri))
            runCatching { repository.scanDeviceMedia() }
            _uiMessages.tryEmit(app.getString(R.string.download_saved_toast, result.title))
        }
    }

    fun cancelDownload(taskId: String) = downloadManager.cancelDownload(taskId)
    fun removeDownload(taskId: String) = downloadManager.removeDownload(taskId)
    fun retryDownload(task: DownloadTaskItem) {
        downloadManager.retryDownload(task) { savedUri ->
            repository.importVideoUris(listOf(savedUri))
            runCatching { repository.scanDeviceMedia() }
            _uiMessages.tryEmit(app.getString(R.string.download_saved_toast, task.title))
        }
    }

    fun openDownloadedMedia(uriString: String, onReady: (VideoEntity) -> Unit) {
        viewModelScope.launch {
            val existing = repository.getVideoByUri(uriString)
            if (existing != null) {
                onReady(existing)
            } else {
                val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@launch
                val imported = repository.importVideoUris(listOf(uri))
                imported.firstOrNull()?.let(onReady)
            }
        }
    }

    fun addShareFiles(uris: List<Uri>) = shareEngine.addFilesFromUris(uris)
    fun queueShareFilesFromMedia(items: List<VideoEntity>) {
        val uris = items.mapNotNull { runCatching { Uri.parse(it.uriString) }.getOrNull() }
        if (uris.isNotEmpty()) {
            shareEngine.addFilesFromUris(uris)
        }
    }
    fun removeShareFile(uriString: String) = shareEngine.removeSelectedFile(uriString)
    fun clearShareFiles() = shareEngine.clearSelectedFiles()
    fun removeReceivedShareFile(uriString: String) = shareEngine.removeReceivedFile(uriString)
    fun clearReceivedShareFiles() = shareEngine.clearReceivedFiles()
    fun selectShareHostIp(ip: String) = shareEngine.selectHostIp(ip)
    fun startShareHosting() {
        shareEngine.startHosting(allowEmptySelection = false) { uris ->
            repository.importVideoUris(uris)
        }
    }
    fun startWebReceivePortal() {
        shareEngine.startHosting(allowEmptySelection = true) { uris ->
            repository.importVideoUris(uris)
        }
    }
    fun stopShareHosting() = shareEngine.stopHosting()
    fun startPeerDiscovery() = shareEngine.startDiscovery()
    fun refreshPeerDiscovery() = shareEngine.refreshDiscovery()
    fun stopPeerDiscovery() = shareEngine.stopDiscovery()
    fun cancelShareTransfer() = shareEngine.cancelTransfer()

    fun receiveFromQr(payload: String) {
        shareEngine.connectAndReceiveFromQrPayload(payload) { uris ->
            repository.importVideoUris(uris)
        }
    }

    fun receiveFromManualPeer(ip: String, port: Int, pin: String) {
        shareEngine.receiveFromPeer(ip, port, pin) { uris ->
            repository.importVideoUris(uris)
        }
    }

    fun isSensitiveRestricted(): Boolean {
        return _securityPosture.value.areSensitiveFeaturesRestricted(settings.value)
    }

    fun refreshSecurityPosture() {
        viewModelScope.launch(Dispatchers.IO) {
            _securityPosture.value = DeviceSecurityChecker.evaluate(
                app,
                app.container.keystoreKeyManager.isKeystoreKeyPresent()
            )
        }
    }

    fun dismissSecurityBanner() {
        _securityBannerDismissed.value = true
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectVideoFolder(folderUri: String?) {
        _selectedVideoFolderUri.value = folderUri
    }

    fun selectAudioFolder(folderUri: String?) {
        _selectedAudioFolderUri.value = folderUri
    }

    fun importVideos(uris: List<Uri>, onImportedFirst: (VideoEntity) -> Unit = {}) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importVideoUris(uris)
            if (imported.isEmpty()) {
                _uiMessages.tryEmit(app.getString(R.string.player_invalid_uri))
            } else {
                onImportedFirst(imported.first())
            }
        }
    }

    fun importMediaQueue(uris: List<Uri>, onImportedQueue: (List<VideoEntity>) -> Unit = {}) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importVideoUris(uris)
            if (imported.isEmpty()) {
                _uiMessages.tryEmit(app.getString(R.string.player_invalid_uri))
            } else {
                onImportedQueue(imported)
            }
        }
    }

    fun addMediaFilesToLibrary(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importVideoUris(uris)
            if (imported.isEmpty()) {
                _uiMessages.tryEmit(app.getString(R.string.player_invalid_uri))
            } else {
                _uiMessages.tryEmit(app.getString(R.string.added_files_toast, imported.size))
            }
        }
    }

    fun standardDestinations(isAudioTab: Boolean): List<MediaDestination.StandardFolder> =
        fileManager.standardDestinations(isAudioTab)

    fun deleteSelectedMedia(ids: Set<Long>, mode: DeleteMode, onCompleted: () -> Unit = {}) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val items = repository.getVideosByIds(ids.toList())
            if (items.isEmpty()) return@launch
            when (val res = fileManager.requestDelete(items, mode)) {
                is MediaFileOpResult.Success -> {
                    repository.deleteVideosFromDb(items.map { it.id })
                    runCatching { repository.scanDeviceMedia() }
                    val msgRes = if (mode == DeleteMode.TRASH) R.string.file_op_success_trash else R.string.file_op_success_delete
                    _uiMessages.tryEmit(app.getString(msgRes, items.size))
                    onCompleted()
                }
                is MediaFileOpResult.RequiresConfirmation -> {
                    _pendingIntentSender.value = res.intentSender to res.pending
                }
                is MediaFileOpResult.Failure -> {
                    _uiMessages.tryEmit(app.getString(R.string.file_op_failed))
                }
            }
        }
    }

    fun renameMediaItem(videoId: Long, newBaseName: String, onCompleted: () -> Unit = {}) {
        if (newBaseName.isBlank()) return
        viewModelScope.launch {
            val video = repository.getVideoById(videoId) ?: return@launch
            when (val res = fileManager.renameMedia(video, newBaseName)) {
                is MediaFileOpResult.Success -> {
                    applyRenameSuccess(video, res.primaryLabel)
                    onCompleted()
                }
                is MediaFileOpResult.RequiresConfirmation -> {
                    _pendingIntentSender.value = res.intentSender to res.pending
                }
                is MediaFileOpResult.Failure -> {
                    _uiMessages.tryEmit(app.getString(R.string.file_op_failed))
                }
            }
        }
    }

    fun copyOrMoveSelectedMedia(
        ids: Set<Long>,
        destination: MediaDestination,
        isMove: Boolean,
        onCompleted: () -> Unit = {}
    ) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val items = repository.getVideosByIds(ids.toList())
            if (items.isEmpty()) return@launch
            val copiedPairs = fileManager.copyMediaToDestination(items, destination)
            if (copiedPairs.isEmpty()) {
                _uiMessages.tryEmit(app.getString(R.string.file_op_failed))
                return@launch
            }
            repository.importVideoUris(copiedPairs.map { it.second })

            if (!isMove) {
                runCatching { repository.scanDeviceMedia() }
                _uiMessages.tryEmit(app.getString(R.string.file_op_success_copy, copiedPairs.size, destination.displayName))
                onCompleted()
            } else {
                val movedOriginals = copiedPairs.map { it.first }
                when (
                    val res = fileManager.requestDelete(
                        items = movedOriginals,
                        mode = DeleteMode.PERMANENT,
                        postCopySuccessCount = copiedPairs.size,
                        destinationName = destination.displayName
                    )
                ) {
                    is MediaFileOpResult.Success -> {
                        repository.deleteVideosFromDb(movedOriginals.map { it.id })
                        runCatching { repository.scanDeviceMedia() }
                        _uiMessages.tryEmit(
                            app.getString(R.string.file_op_success_move, copiedPairs.size, destination.displayName)
                        )
                        onCompleted()
                    }
                    is MediaFileOpResult.RequiresConfirmation -> {
                        _pendingIntentSender.value = res.intentSender to res.pending
                    }
                    is MediaFileOpResult.Failure -> {
                        runCatching { repository.scanDeviceMedia() }
                        _uiMessages.tryEmit(app.getString(R.string.file_op_failed))
                    }
                }
            }
        }
    }

    fun onMediaConfirmationResult(granted: Boolean, onCompleted: () -> Unit = {}) {
        val pending = _pendingIntentSender.value?.second
        _pendingIntentSender.value = null
        if (pending == null || !granted) return
        viewModelScope.launch {
            when (pending) {
                is PendingMediaConfirmation.DeleteItems -> {
                    val nonMedia = pending.items.filterNot { it.uriString.startsWith("content://media/") }
                    if (nonMedia.isNotEmpty()) {
                        fileManager.deleteNonMediaStoreItems(nonMedia, pending.mode)
                    }
                    repository.deleteVideosFromDb(pending.items.map { it.id })
                    runCatching { repository.scanDeviceMedia() }
                    if (pending.destinationName != null) {
                        _uiMessages.tryEmit(
                            app.getString(
                                R.string.file_op_success_move,
                                pending.postCopySuccessCount,
                                pending.destinationName
                            )
                        )
                    } else {
                        val msgRes = if (pending.mode == DeleteMode.TRASH) {
                            R.string.file_op_success_trash
                        } else {
                            R.string.file_op_success_delete
                        }
                        _uiMessages.tryEmit(app.getString(msgRes, pending.items.size))
                    }
                    onCompleted()
                }
                is PendingMediaConfirmation.RenameItem -> {
                    val res = fileManager.renameMedia(pending.item, pending.newBaseName, allowConfirmationPrompt = false)
                    if (res is MediaFileOpResult.Success) {
                        applyRenameSuccess(pending.item, res.primaryLabel)
                        onCompleted()
                    } else {
                        _uiMessages.tryEmit(app.getString(R.string.file_op_failed))
                    }
                }
            }
        }
    }

    private suspend fun applyRenameSuccess(video: VideoEntity, resultPayload: String) {
        val parts = resultPayload.split("||", limit = 2)
        val cleanTitle = parts[0]
        val updatedUri = parts.getOrNull(1) ?: video.uriString
        repository.applyRenamedMediaInDb(
            videoId = video.id,
            newTitle = cleanTitle,
            newUriString = updatedUri,
            folderName = video.folderName,
            folderUriString = video.folderUriString
        )
        runCatching { repository.scanDeviceMedia() }
        _uiMessages.tryEmit(app.getString(R.string.file_op_success_rename, cleanTitle))
    }

    fun importFolder(treeUri: Uri?) {
        if (treeUri == null) return
        viewModelScope.launch {
            val count = repository.importFolderTree(treeUri)
            if (count == 0) {
                _uiMessages.tryEmit(app.getString(R.string.home_folder_empty))
            }
        }
    }

    fun removeFolder(uriString: String) {
        viewModelScope.launch {
            if (_selectedVideoFolderUri.value == uriString) _selectedVideoFolderUri.value = null
            if (_selectedAudioFolderUri.value == uriString) _selectedAudioFolderUri.value = null
            repository.removeFolder(uriString)
        }
    }

    fun toggleFavorite(videoId: Long) {
        viewModelScope.launch {
            repository.toggleFavorite(videoId)
        }
    }

    fun deleteVideo(videoId: Long) {
        viewModelScope.launch {
            repository.deleteVideo(videoId)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            repository.createPlaylist(name)
        }
    }

    fun createPlaylistAndAddVideo(name: String, videoId: Long) {
        viewModelScope.launch {
            val playlistId = repository.createPlaylist(name)
            if (playlistId > 0L) {
                repository.addVideoToPlaylist(playlistId, videoId)
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun addVideoToPlaylist(playlistId: Long, videoId: Long) {
        viewModelScope.launch {
            repository.addVideoToPlaylist(playlistId, videoId)
        }
    }

    fun removeVideoFromPlaylist(playlistId: Long, videoId: Long) {
        viewModelScope.launch {
            repository.removeVideoFromPlaylist(playlistId, videoId)
        }
    }

    fun clearHistory() {
        if (isSensitiveRestricted()) {
            _uiMessages.tryEmit(app.getString(R.string.security_restricted_toast))
            return
        }
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun updateLocalProfileId(profileId: String) {
        if (isSensitiveRestricted()) {
            _uiMessages.tryEmit(app.getString(R.string.security_restricted_toast))
            return
        }
        securePrefs.setLocalProfileId(profileId)
    }

    fun updateLanguage(tag: String) {
        securePrefs.setLanguageTag(tag)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    fun updateThemeColorKey(key: String) = securePrefs.setThemeColorKey(key)
    fun updateDarkMode(enabled: Boolean) = securePrefs.setDarkMode(enabled)
    fun updateShowFoldersView(showFolders: Boolean) = securePrefs.setShowFoldersView(showFolders)
    fun updateGridLayout(isGrid: Boolean) = securePrefs.setGridLayout(isGrid)
    fun updateSorting(field: MediaSortField, ascending: Boolean) = securePrefs.setSorting(field, ascending)

    fun updateDefaultSpeed(speed: Float) = securePrefs.setDefaultPlaybackSpeed(speed)
    fun updateDefaultAspectRatio(mode: AspectRatioMode) = securePrefs.setDefaultAspectRatio(mode)
    fun updateBackgroundAudio(enabled: Boolean) = securePrefs.setBackgroundAudioEnabled(enabled)
    fun updateAutoPlayNext(enabled: Boolean) = securePrefs.setAutoPlayNext(enabled)
    fun updateFlagSecure(enabled: Boolean) = securePrefs.setScreenCaptureProtectionEnabled(enabled)
    fun updateRootRestrict(enabled: Boolean) = securePrefs.setRestrictSensitiveOnRooted(enabled)
    fun updateStrictEnvironmentLock(enabled: Boolean) = securePrefs.setStrictEnvironmentLock(enabled)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                MainViewModel(app)
            }
        }
    }
}
