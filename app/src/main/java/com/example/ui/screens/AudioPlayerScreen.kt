package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.R
import com.example.data.VideoEntity
import com.example.player.EqualizerUiState
import com.example.security.AppSettingsState
import com.example.ui.PlayerUiState
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.SaasAmbientBackground
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalFirstPlayColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    uiState: PlayerUiState,
    settings: AppSettingsState,
    eqState: EqualizerUiState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRequestAddToPlaylist: (VideoEntity) -> Unit,
    onSaveLyrics: (String) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectEqPreset: (Int) -> Unit,
    onSetEqBand: (Int, Int) -> Unit,
    onShareCurrent: (VideoEntity) -> Unit = {}
) {
    val extColors = LocalFirstPlayColors.current
    var showEqualizer by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showEditLyricsDialog by remember { mutableStateOf(false) }
    var activeBottomTab by remember { mutableIntStateOf(1) } // 0 = LYRICS, 1 = PLAYING QUEUE
    var scrubMs by remember { mutableStateOf<Long?>(null) }

    BackHandler { onBack() }

    val track = uiState.currentVideo

    val infiniteTransition = rememberInfiniteTransition(label = "vinylSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylRotation"
    )
    val effectiveAngle = if (uiState.isPlaying) spinAngle else 0f

    SaasAmbientBackground(
        modifier = Modifier
            .fillMaxSize()
            .testTag("audio_player_screen")
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("audio_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track?.title ?: stringResource(R.string.tab_audio),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val artistLine = listOfNotNull(
                    track?.artist?.takeIf { it.isNotBlank() },
                    track?.album?.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { track?.folderName.orEmpty() }
                if (artistLine.isNotBlank()) {
                    Text(
                        text = artistLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = extColors.headerContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = null,
                        tint = extColors.accentPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.audio_bg_ready),
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.headerContent
                    )
                }
            }
        }

        // Vinyl Turntable Disc
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.45f),
            contentAlignment = Alignment.Center
        ) {
            VinylTurntableDisc(
                thumbnailPath = track?.thumbnailPath,
                rotationDeg = effectiveAngle,
                accentColor = extColors.accentPrimary,
                modifier = Modifier.size(216.dp)
            )
        }

        // 5-Icon Frosted Glass Action Tool Capsule (Equalizer, A-B Loop, Speed, Favorite, 3-Dot Menu)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = extColors.glassSurface,
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(listOf(extColors.glassBorderTop, extColors.glassBorderBottom))
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
            IconButton(
                onClick = { showEqualizer = true },
                modifier = Modifier.testTag("audio_eq_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = stringResource(R.string.player_equalizer_title),
                    tint = if (eqState.enabled) extColors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onToggleAbLoop,
                modifier = Modifier.testTag("audio_ab_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Repeat,
                    contentDescription = stringResource(R.string.player_ab_clear),
                    tint = if (uiState.loopStartMs != null) extColors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onCycleSpeed) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = extColors.accentPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "${uiState.playbackSpeed}x",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (track?.isFavorite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = stringResource(R.string.library_favorite_toggle),
                    tint = if (track?.isFavorite == true) extColors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options)
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    if (track != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_add_to_playlist)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onRequestAddToPlaylist(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share)) },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onShareCurrent(track)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.audio_edit_lyrics)) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = {
                            showMoreMenu = false
                            showEditLyricsDialog = true
                        }
                    )
                }
            }
        }
        }

        // Timeline Scrubber
        val duration = uiState.durationMs.coerceAtLeast(1L)
        val sliderPos = (scrubMs ?: uiState.currentPositionMs).toFloat().coerceIn(0f, duration.toFloat())
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Slider(
                value = sliderPos,
                onValueChange = { scrubMs = it.toLong() },
                onValueChangeFinished = {
                    scrubMs?.let { onSeekTo(it) }
                    scrubMs = null
                },
                valueRange = 0f..duration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = extColors.accentPrimary,
                    activeTrackColor = extColors.accentPrimary
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationMs(scrubMs ?: uiState.currentPositionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatDurationMs(uiState.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Main Transport Row (Shuffle, Previous, Play/Pause, Next, Repeat)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = stringResource(R.string.audio_shuffle),
                    tint = if (uiState.shuffleEnabled) extColors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPrevious) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.player_prev),
                    modifier = Modifier.size(34.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = extColors.accentPrimary,
                shadowElevation = 8.dp,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.5f)),
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(extColors.accentPrimary, extColors.accentDark))
                    )
                    .clickable(onClick = onTogglePlayPause)
                    .testTag("audio_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (uiState.isPlaying) R.string.action_pause else R.string.action_play),
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.player_next),
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (uiState.repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Filled.RepeatOne
                    } else {
                        Icons.Filled.Repeat
                    },
                    contentDescription = stringResource(R.string.audio_repeat),
                    tint = if (uiState.repeatMode != Player.REPEAT_MODE_OFF) {
                        extColors.accentPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        // Bottom Tabs: LYRICS | PLAYING QUEUE
        PrimaryTabRow(
            selectedTabIndex = activeBottomTab,
            containerColor = Color.Transparent,
            contentColor = extColors.accentPrimary
        ) {
            Tab(
                selected = activeBottomTab == 0,
                onClick = { activeBottomTab = 0 },
                text = { Text(stringResource(R.string.audio_tab_lyrics), fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = activeBottomTab == 1,
                onClick = { activeBottomTab = 1 },
                text = { Text(stringResource(R.string.audio_tab_queue), fontWeight = FontWeight.Bold) }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.35f)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (activeBottomTab == 0) {
                val lyricsText = track?.lyrics.orEmpty()
                if (lyricsText.isBlank()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.audio_no_lyrics),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = { showEditLyricsDialog = true }) {
                            Text(stringResource(R.string.audio_add_lyrics_btn))
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Text(
                                text = lyricsText,
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(uiState.queue, key = { idx, item -> "${item.id}_$idx" }) { idx, item ->
                        val isCurrent = idx == uiState.currentIndex
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) extColors.headerContainer else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onJumpToQueueIndex(idx) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = if (isCurrent) extColors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatDurationMs(item.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEqualizer) {
        EqualizerBottomSheet(
            eqState = eqState,
            onToggleEnabled = onToggleEqualizer,
            onSelectPreset = onSelectEqPreset,
            onSetBandLevel = onSetEqBand,
            onDismiss = { showEqualizer = false }
        )
    }

    if (showEditLyricsDialog) {
        var lyricsInput by remember(track?.id) { mutableStateOf(track?.lyrics.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditLyricsDialog = false },
            title = { Text(stringResource(R.string.audio_edit_lyrics)) },
            text = {
                OutlinedTextField(
                    value = lyricsInput,
                    onValueChange = { lyricsInput = it },
                    placeholder = { Text(stringResource(R.string.audio_lyrics_hint)) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveLyrics(lyricsInput)
                        showEditLyricsDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditLyricsDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    }
}

@Composable
private fun VinylTurntableDisc(
    thumbnailPath: String?,
    rotationDeg: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val artBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = thumbnailPath) {
        value = if (!thumbnailPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(thumbnailPath)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                }.getOrNull()
            }
        } else null
    }

    Box(
        modifier = modifier
            .rotate(rotationDeg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(color = Color(0xFF161A18), radius = radius)
            drawCircle(
                color = Color(0xFF2B322E),
                radius = radius * 0.88f,
                style = Stroke(width = 2.5f)
            )
            drawCircle(
                color = Color(0xFF2B322E),
                radius = radius * 0.75f,
                style = Stroke(width = 2f)
            )
            drawCircle(
                color = Color(0xFF2B322E),
                radius = radius * 0.62f,
                style = Stroke(width = 2f)
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.45f),
                radius = radius * 0.48f,
                style = Stroke(width = 3f)
            )
        }

        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(accentColor)
                .border(3.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val bmp = artBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
    }
}
