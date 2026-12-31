package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlaylistWithVideos
import com.example.data.VideoEntity
import androidx.compose.material3.HorizontalDivider
import com.example.ui.components.SaasAmbientBackground
import com.example.ui.components.SaasBentoStatTile
import com.example.ui.components.VideoListRowCard
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalFirstPlayColors
import java.text.DateFormat
import java.util.Date

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    favorites: List<VideoEntity>,
    playlists: List<PlaylistWithVideos>,
    history: List<VideoEntity>,
    isSensitiveRestricted: Boolean,
    onBack: () -> Unit,
    onPlayQueue: (List<VideoEntity>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onRequestAddToPlaylist: (VideoEntity) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onRemoveFromPlaylist: (Long, Long) -> Unit,
    onSharePlaylist: (PlaylistWithVideos) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extColors = LocalFirstPlayColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var expandedPlaylistId by remember { mutableStateOf<Long?>(null) }

    val tabs = listOf(
        stringResource(R.string.library_tab_favorites),
        stringResource(R.string.library_tab_playlists),
        stringResource(R.string.library_tab_history)
    )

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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("library_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = extColors.headerContent
                        )
                    }
                    Text(
                        text = stringResource(R.string.menu_library_vault),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = extColors.headerContent
                    )
                }
                HorizontalDivider(color = extColors.borderSubtle.copy(alpha = 0.8f), thickness = 1.dp)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SaasBentoStatTile(
                label = stringResource(R.string.library_tab_favorites),
                value = favorites.size.toString(),
                icon = Icons.Filled.Favorite,
                accentColor = extColors.accentPrimary,
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f)
            )
            SaasBentoStatTile(
                label = stringResource(R.string.library_tab_playlists),
                value = playlists.size.toString(),
                icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                accentColor = extColors.accentSecondary,
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f)
            )
            SaasBentoStatTile(
                label = stringResource(R.string.library_tab_history),
                value = history.size.toString(),
                icon = Icons.Filled.History,
                accentColor = extColors.accentPrimary,
                onClick = { selectedTab = 2 },
                modifier = Modifier.weight(1f)
            )
        }

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = extColors.cardSurface,
            contentColor = extColors.accentPrimary
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("library_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                if (favorites.isEmpty()) {
                    LibraryEmptyState(
                        icon = Icons.Filled.Favorite,
                        message = stringResource(R.string.library_empty_favorites)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 40.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(favorites, key = { _, v -> v.id }) { idx, video ->
                            VideoListRowCard(
                                video = video,
                                onPlay = { onPlayQueue(favorites, idx) },
                                onToggleFavorite = { onToggleFavorite(video.id) },
                                onAddToPlaylist = { onRequestAddToPlaylist(video) }
                            )
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 40.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_playlist_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.library_new_playlist))
                        }
                    }

                    if (playlists.isEmpty()) {
                        item {
                            LibraryEmptyState(
                                icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                message = stringResource(R.string.library_empty_playlists)
                            )
                        }
                    } else {
                        items(playlists, key = { it.playlist.id }) { playlistItem ->
                            val isExpanded = expandedPlaylistId == playlistItem.playlist.id
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = extColors.subtleSurface),
                                border = BorderStroke(1.dp, extColors.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                expandedPlaylistId =
                                                    if (isExpanded) null else playlistItem.playlist.id
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                            contentDescription = null,
                                            tint = extColors.accentDark,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlistItem.playlist.name,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.library_playlist_count,
                                                    playlistItem.videos.size
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (playlistItem.videos.isNotEmpty()) {
                                            IconButton(
                                                onClick = { onPlayQueue(playlistItem.videos, 0) }
                                            ) {
                                                Icon(
                                                    Icons.Filled.PlayArrow,
                                                    contentDescription = stringResource(R.string.action_play),
                                                    tint = extColors.accentPrimary
                                                )
                                            }
                                            IconButton(
                                                onClick = { onSharePlaylist(playlistItem) }
                                            ) {
                                                Icon(
                                                    Icons.Filled.Share,
                                                    contentDescription = stringResource(R.string.action_share_playlist),
                                                    tint = extColors.accentDark
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeletePlaylist(playlistItem.playlist.id) }) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = stringResource(R.string.action_delete),
                                                tint = DangerRed
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = null
                                        )
                                    }

                                    if (isExpanded && playlistItem.videos.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            playlistItem.videos.forEachIndexed { idx, video ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surface)
                                                        .clickable { onPlayQueue(playlistItem.videos, idx) }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = video.title,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = formatDurationMs(video.durationMs),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            onRemoveFromPlaylist(playlistItem.playlist.id, video.id)
                                                        }
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.DeleteOutline,
                                                            contentDescription = stringResource(R.string.action_delete),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (isSensitiveRestricted) {
                    LibraryEmptyState(
                        icon = Icons.Filled.Lock,
                        message = stringResource(R.string.security_strict_locked_desc)
                    )
                } else if (history.isEmpty()) {
                    LibraryEmptyState(
                        icon = Icons.Filled.History,
                        message = stringResource(R.string.library_empty_history)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 40.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onClearHistory,
                                    modifier = Modifier.testTag("clear_history_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = DangerRed)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.library_clear_history), color = DangerRed)
                                }
                            }
                        }
                        itemsIndexed(history, key = { _, v -> v.id }) { idx, video ->
                            val dateStr = video.lastPlayedAtMs?.let {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(it))
                            }.orEmpty()
                            VideoListRowCard(
                                video = video,
                                onPlay = { onPlayQueue(history, idx) },
                                onToggleFavorite = { onToggleFavorite(video.id) },
                                onAddToPlaylist = { onRequestAddToPlaylist(video) },
                                subtitleOverride = stringResource(R.string.library_last_played, dateStr)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var playlistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.library_new_playlist)) },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text(stringResource(R.string.library_playlist_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (playlistName.isNotBlank()) {
                            onCreatePlaylist(playlistName.trim())
                            showCreateDialog = false
                        }
                    },
                    enabled = playlistName.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    }
}

@Composable
private fun LibraryEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    val extColors = LocalFirstPlayColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = extColors.accentPrimary.copy(alpha = 0.48f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
