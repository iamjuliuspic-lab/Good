package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DeleteMode
import com.example.data.FolderEntity
import com.example.data.MediaDestination
import com.example.data.VideoEntity
import com.example.security.AppSettingsState
import com.example.security.MediaSortField
import com.example.security.SecurityPosture
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.FolderGridCard
import com.example.ui.components.FolderRowCard
import com.example.ui.components.MediaGridCard
import com.example.ui.components.VideoListRowCard
import com.example.ui.theme.LocalFirstPlayColors
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

@Composable
fun MediaBrowserScreen(
    isAudioTab: Boolean,
    allMediaItems: List<VideoEntity>,
    continueWatching: List<VideoEntity>,
    folders: List<FolderEntity>,
    folderMediaItems: List<VideoEntity>,
    selectedFolderUri: String?,
    searchQuery: String,
    searchResults: List<VideoEntity>,
    hasMediaPermission: Boolean,
    isScanning: Boolean,
    settings: AppSettingsState,
    securityPosture: SecurityPosture,
    securityBannerDismissed: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onToggleShowFolders: (Boolean) -> Unit,
    onToggleGridLayout: (Boolean) -> Unit,
    onChangeSort: (MediaSortField, Boolean) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onRescanMedia: () -> Unit,
    onPickFiles: () -> Unit,
    onAddFolder: () -> Unit,
    onPlayQueue: (List<VideoEntity>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onRequestAddToPlaylist: (VideoEntity) -> Unit,
    onOpenThemes: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSecurityBanner: () -> Unit,
    selectedIds: Set<Long> = emptySet(),
    onSelectionChange: (Set<Long>) -> Unit = {},
    standardDestinations: List<MediaDestination.StandardFolder> = emptyList(),
    onDeleteSelected: (Set<Long>, DeleteMode) -> Unit = { _, _ -> },
    onRenameSelected: (Long, String) -> Unit = { _, _ -> },
    onCopyOrMoveSelected: (Set<Long>, MediaDestination, Boolean) -> Unit = { _, _, _ -> },
    onPickCustomCopyMoveFolder: (Set<Long>, Boolean) -> Unit = { _, _ -> },
    onAddFilesToLibrary: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extColors = LocalFirstPlayColors.current
    var searchExpanded by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<VideoEntity?>(null) }
    var pendingCopyMoveIsMove by remember { mutableStateOf<Boolean?>(null) }

    val isSelectionMode = selectedIds.isNotEmpty()

    BackHandler(enabled = isSelectionMode || selectedFolderUri != null || searchExpanded) {
        when {
            isSelectionMode -> onSelectionChange(emptySet())
            searchExpanded -> {
                searchExpanded = false
                onSearchQueryChange("")
            }
            else -> onSelectFolder(null)
        }
    }

    val activeFolder = folders.firstOrNull { it.uriString == selectedFolderUri }

    val displayedItems = when {
        searchQuery.isNotBlank() -> searchResults
        selectedFolderUri != null -> folderMediaItems
        else -> allMediaItems
    }

    val showingFoldersList = settings.showFoldersView &&
        selectedFolderUri == null &&
        searchQuery.isBlank() &&
        folders.isNotEmpty() &&
        !isSelectionMode

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Luminous Translucent Gradient Header Bar
        Surface(
            color = extColors.headerContainer,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                extColors.headerContainer,
                                extColors.headerContainer.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .statusBarsPadding()
            ) {
                if (isSelectionMode) {
                    val allVisibleSelected = displayedItems.isNotEmpty() &&
                        displayedItems.all { it.id in selectedIds }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSelectionChange(emptySet()) },
                            modifier = Modifier.testTag("selection_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = extColors.headerContent
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.selection_count, selectedIds.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = extColors.headerContent,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("selection_count")
                        )
                        TextButton(
                            onClick = {
                                if (allVisibleSelected) {
                                    onSelectionChange(emptySet())
                                } else {
                                    onSelectionChange(selectedIds + displayedItems.map { it.id })
                                }
                            },
                            modifier = Modifier.testTag("selection_select_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = null,
                                tint = extColors.headerContent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (allVisibleSelected) R.string.action_deselect_all
                                    else R.string.action_select_all
                                ),
                                color = extColors.headerContent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedFolderUri != null) {
                        IconButton(
                            onClick = { onSelectFolder(null) },
                            modifier = Modifier.testTag("folder_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = extColors.headerContent
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, extColors.accentPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_icon_fg),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(1.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeFolder?.displayName ?: stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = extColors.headerContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isAudioTab) {
                                stringResource(R.string.header_audio_count, allMediaItems.size)
                            } else {
                                stringResource(R.string.header_video_count, allMediaItems.size)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = extColors.headerContent.copy(alpha = 0.80f),
                            maxLines = 1
                        )
                    }

                    // View Toggle: Folders <-> Flat All Files
                    IconButton(
                        onClick = { onToggleShowFolders(!settings.showFoldersView) },
                        modifier = Modifier.testTag("toggle_folders_view")
                    ) {
                        Icon(
                            imageVector = if (settings.showFoldersView) Icons.Filled.FolderOpen else Icons.Filled.ViewAgenda,
                            contentDescription = stringResource(R.string.cd_toggle_folders),
                            tint = extColors.headerContent
                        )
                    }

                    // Layout Toggle: List <-> 2-Column Grid
                    IconButton(
                        onClick = { onToggleGridLayout(!settings.isGridLayout) },
                        modifier = Modifier.testTag("toggle_grid_layout")
                    ) {
                        Icon(
                            imageVector = if (settings.isGridLayout) Icons.AutoMirrored.Filled.FormatListBulleted else Icons.Filled.GridView,
                            contentDescription = stringResource(R.string.cd_toggle_grid),
                            tint = extColors.headerContent
                        )
                    }

                    // Sort Menu Button (MX Player style)
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("sort_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = stringResource(R.string.cd_sort),
                                tint = extColors.headerContent
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            val sortOptions = listOf(
                                Triple(MediaSortField.NAME, true, R.string.sort_name_az),
                                Triple(MediaSortField.NAME, false, R.string.sort_name_za),
                                Triple(MediaSortField.DATE, false, R.string.sort_date_newest),
                                Triple(MediaSortField.DATE, true, R.string.sort_date_oldest),
                                Triple(MediaSortField.SIZE, false, R.string.sort_size_largest),
                                Triple(MediaSortField.DURATION, false, R.string.sort_duration_longest)
                            )
                            sortOptions.forEach { (field, asc, labelRes) ->
                                val selected = settings.sortField == field && settings.sortAscending == asc
                                DropdownMenuItem(
                                    text = { Text(stringResource(labelRes)) },
                                    trailingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, contentDescription = null) }
                                    } else null,
                                    onClick = {
                                        onChangeSort(field, asc)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Search Toggle Button
                    IconButton(
                        onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) onSearchQueryChange("")
                        },
                        modifier = Modifier.testTag("toggle_search_button")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = extColors.headerContent
                        )
                    }

                    // 3-Dot Overflow Menu
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.testTag("top_more_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = extColors.headerContent
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_add_file)) },
                                leadingIcon = { Icon(Icons.Filled.AddCircleOutline, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onAddFilesToLibrary()
                                },
                                modifier = Modifier.testTag("menu_item_add_file")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_select_items)) },
                                leadingIcon = { Icon(Icons.Filled.Checklist, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    val firstCandidate = displayedItems.firstOrNull() ?: allMediaItems.firstOrNull()
                                    if (firstCandidate != null) {
                                        if (settings.showFoldersView && selectedFolderUri == null && searchQuery.isBlank()) {
                                            onToggleShowFolders(false)
                                        }
                                        onSelectionChange(setOf(firstCandidate.id))
                                    }
                                },
                                enabled = displayedItems.isNotEmpty() || allMediaItems.isNotEmpty(),
                                modifier = Modifier.testTag("menu_item_select_items")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_themes)) },
                                leadingIcon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenThemes()
                                },
                                modifier = Modifier.testTag("menu_item_themes")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_library_vault)) },
                                leadingIcon = { Icon(Icons.Filled.Bookmarks, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenLibrary()
                                },
                                modifier = Modifier.testTag("menu_item_library")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_file_sharing)) },
                                leadingIcon = { Icon(Icons.Filled.WifiTethering, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenShare()
                                },
                                modifier = Modifier.testTag("menu_item_share")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_rescan_media)) },
                                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    if (hasMediaPermission) onRescanMedia() else onRequestMediaPermission()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isAudioTab) stringResource(R.string.action_pick_audio)
                                        else stringResource(R.string.action_pick_video)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isAudioTab) Icons.Filled.LibraryMusic else Icons.Filled.VideoFile,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onPickFiles()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_add_folder)) },
                                leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onAddFolder()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.nav_settings)) },
                                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.testTag("menu_item_settings")
                            )
                        }
                    }
                }
                }

                AnimatedVisibility(visible = searchExpanded) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(stringResource(R.string.action_search_hint)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = extColors.accentPrimary
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.action_clear)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = extColors.accentPrimary,
                            unfocusedBorderColor = extColors.borderSubtle
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                            .testTag("home_search_input")
                    )
                }

                if (isScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = extColors.accentPrimary,
                        trackColor = extColors.headerContainer
                    )
                }
            }
        }

        // Main Center Area (White by default in Light Mode, Unified Dark in Dark Mode)
        if (settings.isGridLayout) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 120.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if ((securityPosture.isRooted || securityPosture.isEmulator) && !securityBannerDismissed) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SecurityIntegrityBanner(
                            isRooted = securityPosture.isRooted,
                            onInspectSecurity = onOpenSettings,
                            onDismiss = onDismissSecurityBanner
                        )
                    }
                }

                if (!isAudioTab && searchQuery.isBlank() && selectedFolderUri == null && continueWatching.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ContinueWatchingStrip(
                            continueWatching = continueWatching,
                            onPlayQueue = onPlayQueue
                        )
                    }
                }

                if (allMediaItems.isEmpty() && folders.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyOrPermissionCard(
                            isAudioTab = isAudioTab,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = onRequestMediaPermission
                        )
                    }
                } else if (showingFoldersList) {
                    items(folders, key = { it.uriString }) { folder ->
                        FolderGridCard(
                            folder = folder,
                            isAudio = isAudioTab,
                            onClick = { onSelectFolder(folder.uriString) }
                        )
                    }
                } else if (displayedItems.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptySearchOrFolderMessage(searchQuery = searchQuery, isAudioTab = isAudioTab)
                    }
                } else {
                    itemsIndexed(displayedItems, key = { _, item -> item.id }) { idx, item ->
                        val isSelected = item.id in selectedIds
                        MediaGridCard(
                            item = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onLongClick = { onSelectionChange(selectedIds + item.id) },
                            onPlay = {
                                if (isSelectionMode) {
                                    onSelectionChange(if (isSelected) selectedIds - item.id else selectedIds + item.id)
                                } else {
                                    onPlayQueue(displayedItems, idx)
                                }
                            },
                            onToggleFavorite = { onToggleFavorite(item.id) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if ((securityPosture.isRooted || securityPosture.isEmulator) && !securityBannerDismissed) {
                    item {
                        SecurityIntegrityBanner(
                            isRooted = securityPosture.isRooted,
                            onInspectSecurity = onOpenSettings,
                            onDismiss = onDismissSecurityBanner
                        )
                    }
                }

                if (!isAudioTab && searchQuery.isBlank() && selectedFolderUri == null && continueWatching.isNotEmpty()) {
                    item {
                        ContinueWatchingStrip(
                            continueWatching = continueWatching,
                            onPlayQueue = onPlayQueue
                        )
                    }
                }

                if (allMediaItems.isEmpty() && folders.isEmpty()) {
                    item {
                        EmptyOrPermissionCard(
                            isAudioTab = isAudioTab,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = onRequestMediaPermission
                        )
                    }
                } else if (showingFoldersList) {
                    items(folders, key = { it.uriString }) { folder ->
                        FolderRowCard(
                            folder = folder,
                            isAudio = isAudioTab,
                            onClick = { onSelectFolder(folder.uriString) }
                        )
                    }
                } else if (displayedItems.isEmpty()) {
                    item {
                        EmptySearchOrFolderMessage(searchQuery = searchQuery, isAudioTab = isAudioTab)
                    }
                } else {
                    itemsIndexed(displayedItems, key = { _, item -> item.id }) { idx, item ->
                        val isSelected = item.id in selectedIds
                        VideoListRowCard(
                            video = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onLongClick = { onSelectionChange(selectedIds + item.id) },
                            onPlay = {
                                if (isSelectionMode) {
                                    onSelectionChange(if (isSelected) selectedIds - item.id else selectedIds + item.id)
                                } else {
                                    onPlayQueue(displayedItems, idx)
                                }
                            },
                            onToggleFavorite = { onToggleFavorite(item.id) },
                            onAddToPlaylist = { onRequestAddToPlaylist(item) }
                        )
                    }
                }
            }
        }
    }

        // Bottom Frosted Selection Action Dock (Rename, Copy, Move, Delete)
        if (isSelectionMode) {
            val singleSelectedItem = if (selectedIds.size == 1) {
                val targetId = selectedIds.first()
                displayedItems.firstOrNull { it.id == targetId }
                    ?: allMediaItems.firstOrNull { it.id == targetId }
            } else null

            SelectionActionDock(
                canRename = singleSelectedItem != null,
                onRename = { if (singleSelectedItem != null) itemToRename = singleSelectedItem },
                onCopy = { pendingCopyMoveIsMove = false },
                onMove = { pendingCopyMoveIsMove = true },
                onDelete = { showDeleteDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }

    if (showDeleteDialog && selectedIds.isNotEmpty()) {
        DeleteChoiceDialog(
            count = selectedIds.size,
            onStandardTrash = {
                showDeleteDialog = false
                onDeleteSelected(selectedIds, DeleteMode.TRASH)
            },
            onPermanentDelete = {
                showDeleteDialog = false
                onDeleteSelected(selectedIds, DeleteMode.PERMANENT)
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    itemToRename?.let { target ->
        RenameMediaDialog(
            initialName = target.title,
            onConfirm = { newName ->
                val id = target.id
                itemToRename = null
                onRenameSelected(id, newName)
            },
            onDismiss = { itemToRename = null }
        )
    }

    pendingCopyMoveIsMove?.let { isMove ->
        CopyMoveDestinationDialog(
            isMove = isMove,
            destinations = standardDestinations,
            onSelectDestination = { dest ->
                pendingCopyMoveIsMove = null
                onCopyOrMoveSelected(selectedIds, dest, isMove)
            },
            onPickCustomFolder = {
                pendingCopyMoveIsMove = null
                onPickCustomCopyMoveFolder(selectedIds, isMove)
            },
            onDismiss = { pendingCopyMoveIsMove = null }
        )
    }
}

@Composable
private fun ContinueWatchingStrip(
    continueWatching: List<VideoEntity>,
    onPlayQueue: (List<VideoEntity>, Int) -> Unit
) {
    Column {
        Text(
            text = stringResource(R.string.home_continue_watching),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(continueWatching, key = { _, v -> v.id }) { idx, video ->
                ContinueWatchingCard(
                    video = video,
                    onClick = { onPlayQueue(continueWatching, idx) }
                )
            }
        }
    }
}

@Composable
private fun SecurityIntegrityBanner(
    isRooted: Boolean,
    onInspectSecurity: () -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("security_warning_banner"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = WarningAmberContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = WarningAmber
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isRooted) {
                    stringResource(R.string.security_banner_rooted)
                } else {
                    stringResource(R.string.security_banner_emulator)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onInspectSecurity) {
                Text(stringResource(R.string.action_inspect), color = extColors.accentDark)
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_dismiss),
                    tint = WarningAmber
                )
            }
        }
    }
}

@Composable
private fun EmptyOrPermissionCard(
    isAudioTab: Boolean,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = extColors.accentPrimary.copy(alpha = 0.10f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isAudioTab) Icons.Filled.LibraryMusic else Icons.Filled.VideoFile,
                    contentDescription = null,
                    tint = extColors.accentPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isAudioTab) {
                stringResource(R.string.audio_empty_title)
            } else {
                stringResource(R.string.home_empty_title)
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (!hasMediaPermission) {
                stringResource(R.string.permission_media_prompt_desc)
            } else if (isAudioTab) {
                stringResource(R.string.audio_empty_subtitle)
            } else {
                stringResource(R.string.home_empty_subtitle)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (!hasMediaPermission) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onRequestMediaPermission,
                colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("grant_media_permission_button")
            ) {
                Icon(Icons.Filled.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.permission_media_allow_btn))
            }
        }
    }
}

@Composable
private fun EmptySearchOrFolderMessage(searchQuery: String, isAudioTab: Boolean) {
    Text(
        text = when {
            searchQuery.isNotBlank() -> stringResource(R.string.home_no_search_results, searchQuery)
            isAudioTab -> stringResource(R.string.audio_folder_empty)
            else -> stringResource(R.string.home_folder_empty)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)
    )
}

@Composable
private fun SelectionActionDock(
    canRename: Boolean,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalFirstPlayColors.current
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = extColors.glassSurface,
        shadowElevation = 12.dp,
        border = BorderStroke(
            1.2.dp,
            Brush.verticalGradient(listOf(extColors.glassBorderTop, extColors.glassBorderBottom))
        ),
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("selection_action_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionActionButton(
                label = stringResource(R.string.action_rename),
                icon = Icons.Filled.DriveFileRenameOutline,
                enabled = canRename,
                onClick = onRename,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_action_rename")
            )
            SelectionActionButton(
                label = stringResource(R.string.action_copy),
                icon = Icons.Filled.FileCopy,
                enabled = true,
                onClick = onCopy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_action_copy")
            )
            SelectionActionButton(
                label = stringResource(R.string.action_move),
                icon = Icons.Filled.DriveFileMove,
                enabled = true,
                onClick = onMove,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_action_move")
            )
            SelectionActionButton(
                label = stringResource(R.string.action_delete),
                icon = Icons.Filled.Delete,
                enabled = true,
                isDestructive = true,
                onClick = onDelete,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_action_delete")
            )
        }
    }
}

@Composable
private fun SelectionActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDestructive: Boolean = false
) {
    val extColors = LocalFirstPlayColors.current
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
        isDestructive -> MaterialTheme.colorScheme.error
        else -> extColors.accentPrimary
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeleteChoiceDialog(
    count: Int,
    onStandardTrash: () -> Unit,
    onPermanentDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_dialog_title, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.delete_dialog_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onStandardTrash,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_standard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = extColors.accentPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.delete_standard_trash))
                }
                Button(
                    onClick = onPermanentDelete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_permanent_button")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.delete_permanent_btn))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun RenameMediaDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_dialog_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.rename_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_input")
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("rename_confirm_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun CopyMoveDestinationDialog(
    isMove: Boolean,
    destinations: List<MediaDestination.StandardFolder>,
    onSelectDestination: (MediaDestination) -> Unit,
    onPickCustomFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isMove) R.string.move_to_title else R.string.copy_to_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                destinations.forEach { dest ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extColors.subtleSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectDestination(dest) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = extColors.accentPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(dest.displayName, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                OutlinedButton(
                    onClick = onPickCustomFolder,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("folder_pick_custom_button")
                ) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.folder_pick_custom))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
