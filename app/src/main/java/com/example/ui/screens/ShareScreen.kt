package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.VideoEntity
import com.example.security.SecureFileShareHelper
import com.example.security.UriSecurityValidator
import com.example.sharing.DiscoveredPeer
import com.example.sharing.ShareNetworkUtils
import com.example.sharing.ShareSessionState
import com.example.sharing.ShareableFileItem
import com.example.ui.components.SaasAmbientBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalFirstPlayColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareScreen(
    shareState: ShareSessionState,
    allVideos: List<VideoEntity>,
    allAudios: List<VideoEntity>,
    onBack: () -> Unit,
    onAddFiles: (List<Uri>) -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearFiles: () -> Unit,
    onSelectHostIp: (String) -> Unit,
    onStartHosting: () -> Unit,
    onStartWebReceivePortal: () -> Unit,
    onStopHosting: () -> Unit,
    onStartDiscovery: () -> Unit,
    onRefreshDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onCancelTransfer: () -> Unit,
    onReceiveQrPayload: (String) -> Unit,
    onReceiveManualPeer: (String, Int, String) -> Unit,
    onPlayMediaUri: (String) -> Unit,
    onRemoveReceivedFile: (String) -> Unit = {},
    onClearReceivedFiles: () -> Unit = {}
) {
    val context = LocalContext.current
    val extColors = LocalFirstPlayColors.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Send, 1 = Receive
    var showMediaLibraryPicker by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var pendingPeer by remember { mutableStateOf<DiscoveredPeer?>(null) }

    var manualIp by rememberSaveable { mutableStateOf("") }
    var manualPort by rememberSaveable { mutableStateOf("") }
    var manualPin by rememberSaveable { mutableStateOf("") }

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddFiles(uris)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showQrScanner = true
    }

    LaunchedEffect(activeTab) {
        if (activeTab == 1) {
            onStartDiscovery()
        } else {
            onStopDiscovery()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopDiscovery()
        }
    }

    SaasAmbientBackground(
        modifier = Modifier
            .fillMaxSize()
            .testTag("share_screen")
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom))
            .imePadding()
    ) {
        Surface(
            color = extColors.headerContainer,
            shadowElevation = if (extColors.isDark) 0.dp else 2.dp
        ) {
            Column(
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.statusBarsIgnoringVisibility
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("share_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = extColors.headerContent
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.share_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = extColors.headerContent
                        )
                        Text(
                            text = stringResource(R.string.share_screen_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = extColors.subtleSurface,
                    border = BorderStroke(1.dp, extColors.borderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val sendSelected = activeTab == 0
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (sendSelected) Modifier.background(
                                        Brush.horizontalGradient(
                                            listOf(extColors.accentPrimary, extColors.accentSecondary)
                                        )
                                    ) else Modifier
                                )
                                .clickable { activeTab = 0 }
                                .testTag("share_tab_send"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FileUpload,
                                contentDescription = null,
                                tint = if (sendSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.share_tab_send),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (sendSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (sendSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val recvSelected = activeTab == 1
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (recvSelected) Modifier.background(
                                        Brush.horizontalGradient(
                                            listOf(extColors.accentPrimary, extColors.accentSecondary)
                                        )
                                    ) else Modifier
                                )
                                .clickable { activeTab = 1 }
                                .testTag("share_tab_receive"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FileDownload,
                                contentDescription = null,
                                tint = if (recvSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.share_tab_receive),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (recvSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (recvSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = extColors.borderSubtle.copy(alpha = 0.8f), thickness = 1.dp)
            }
        }

        if (activeTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showMediaLibraryPicker = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_pick_media_btn")
                        ) {
                            Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.share_pick_vault_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { anyFilePicker.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_pick_any_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.share_pick_any_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (shareState.isHosting && !shareState.hostingForReceiveOnly) {
                    item {
                        ActiveHostingQrCard(
                            shareState = shareState,
                            title = stringResource(R.string.share_qr_ready_title),
                            statusText = shareState.sendStatusText,
                            onSelectHostIp = onSelectHostIp,
                            onStopHosting = onStopHosting
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val totalBytes = shareState.selectedFiles.sumOf { it.sizeBytes }
                        Text(
                            text = if (totalBytes > 0L) {
                                "${stringResource(R.string.share_selected_count, shareState.selectedFiles.size)} • ${Formatter.formatShortFileSize(context, totalBytes)}"
                            } else {
                                stringResource(R.string.share_selected_count, shareState.selectedFiles.size)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (shareState.selectedFiles.isNotEmpty()) {
                            TextButton(onClick = onClearFiles) {
                                Text(stringResource(R.string.action_clear))
                            }
                        }
                    }
                }

                if (shareState.selectedFiles.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartHosting,
                                colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_start_wifi_btn")
                            ) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.share_wifi_qr_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    val uris = shareState.selectedFiles.map { Uri.parse(it.uriString) }
                                    val intent = SecureFileShareHelper.buildMultipleFilesShareIntent(context, uris)
                                    context.startActivity(
                                        Intent.createChooser(intent, context.getString(R.string.share_bluetooth_btn))
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.share_bluetooth_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (!shareState.sendError.isNullOrBlank()) {
                    item {
                        ShareErrorBanner(
                            message = shareState.sendError,
                            modifier = Modifier.testTag("share_send_error")
                        )
                    }
                }

                items(shareState.selectedFiles, key = { it.uriString }) { file ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, extColors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = fileIconForMime(file.mimeType, file.name),
                                contentDescription = null,
                                tint = extColors.accentPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatter.formatShortFileSize(context, file.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRemoveFile(file.uriString) }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("share_receive_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    showQrScanner = true
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("share_scan_qr_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.share_scan_qr_btn), fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = {
                                if (shareState.isHosting && shareState.hostingForReceiveOnly) {
                                    onStopHosting()
                                } else {
                                    onStartWebReceivePortal()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("share_web_drop_button")
                        ) {
                            Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (shareState.isHosting && shareState.hostingForReceiveOnly) {
                                    stringResource(R.string.share_stop_btn)
                                } else {
                                    stringResource(R.string.share_web_drop_btn)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (shareState.isHosting && shareState.hostingForReceiveOnly) {
                    item {
                        ActiveHostingQrCard(
                            shareState = shareState,
                            title = stringResource(R.string.share_web_drop_active),
                            statusText = shareState.sendStatusText,
                            onSelectHostIp = onSelectHostIp,
                            onStopHosting = onStopHosting
                        )
                    }
                }

                if (shareState.isTransferring || shareState.transferStatusText.isNotBlank()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = extColors.subtleSurface),
                            border = BorderStroke(1.dp, extColors.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = shareState.transferStatusText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val speedStr = ShareNetworkUtils.formatSpeed(shareState.transferSpeedBytesPerSec)
                                    if (speedStr.isNotEmpty() && shareState.isTransferring) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = speedStr,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = extColors.accentDark
                                        )
                                    }
                                }
                                if (shareState.isTransferring) {
                                    LinearProgressIndicator(
                                        progress = { shareState.transferProgress },
                                        color = extColors.accentPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val pct = (shareState.transferProgress * 100f).toInt().coerceIn(0, 100)
                                        val sizeInfo = if (shareState.totalBytes > 0L) {
                                            "${Formatter.formatShortFileSize(context, shareState.transferredBytes)} / ${Formatter.formatShortFileSize(context, shareState.totalBytes)} ($pct%)"
                                        } else "$pct%"
                                        Text(
                                            text = sizeInfo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = onCancelTransfer,
                                            modifier = Modifier.testTag("share_cancel_transfer_btn")
                                        ) {
                                            Text(stringResource(R.string.share_cancel_transfer), color = DangerRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!shareState.receiveError.isNullOrBlank()) {
                    item {
                        ShareErrorBanner(
                            message = shareState.receiveError,
                            modifier = Modifier.testTag("share_receive_error")
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.share_nearby_peers_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRefreshDiscovery,
                            modifier = Modifier.testTag("share_refresh_discovery_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.share_refresh_scan))
                        }
                    }
                }

                if (shareState.discoveredPeers.isEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.share_nearby_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = shareState.discoveryNotice ?: stringResource(R.string.share_nsd_unavailable),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                            )
                        }
                    }
                } else {
                    items(shareState.discoveredPeers, key = { "${it.host}:${it.port}" }) { peer ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extColors.subtleSurface,
                            border = BorderStroke(1.dp, extColors.borderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    manualIp = peer.host
                                    manualPort = peer.port.toString()
                                    if (manualPin.length == 6) {
                                        onReceiveManualPeer(peer.host, peer.port, manualPin)
                                    } else {
                                        pendingPeer = peer
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Devices, contentDescription = null, tint = extColors.accentPrimary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.serviceName, fontWeight = FontWeight.SemiBold)
                                    val sub = buildString {
                                        append("${peer.host}:${peer.port}")
                                        if (peer.fileCount > 0) {
                                            append("  •  ${peer.fileCount} file(s)")
                                        }
                                    }
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    stringResource(R.string.share_connect_btn),
                                    fontWeight = FontWeight.SemiBold,
                                    color = extColors.accentPrimary
                                )
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, extColors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.share_manual_connect_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = manualIp,
                                    onValueChange = { typed ->
                                        val parsed = ShareNetworkUtils.parseShareTarget(typed)
                                        if (parsed != null) {
                                            manualIp = parsed.host
                                            manualPort = parsed.port.toString()
                                            if (parsed.pin.isNotBlank()) manualPin = parsed.pin
                                        } else if (typed.contains(':') && typed.substringAfter(':').all { it.isDigit() } && typed.substringAfter(':').isNotEmpty()) {
                                            manualIp = typed.substringBefore(':').trim()
                                            manualPort = typed.substringAfter(':').trim()
                                        } else {
                                            manualIp = typed
                                        }
                                    },
                                    label = { Text(stringResource(R.string.share_ip_label)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = manualPort,
                                    onValueChange = { manualPort = it.filter { ch -> ch.isDigit() } },
                                    label = { Text(stringResource(R.string.share_port_label)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = manualPin,
                                onValueChange = { manualPin = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text(stringResource(R.string.share_pin_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onReceiveManualPeer(
                                        manualIp.trim(),
                                        manualPort.toIntOrNull() ?: 0,
                                        manualPin.trim()
                                    )
                                },
                                enabled = manualIp.isNotBlank() && manualPort.isNotBlank() && manualPin.isNotBlank() && !shareState.isTransferring,
                                colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("share_manual_connect_btn")
                            ) {
                                Text(stringResource(R.string.share_receive_now_btn))
                            }
                        }
                    }
                }

                if (shareState.receivedFiles.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.share_received_files_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onClearReceivedFiles,
                                modifier = Modifier.testTag("share_clear_received_btn")
                            ) {
                                Text(stringResource(R.string.share_clear_history))
                            }
                        }
                    }
                    itemsIndexed(shareState.receivedFiles, key = { idx, item -> "${idx}_${item.uriString}" }) { _, file ->
                        ReceivedFileRowCard(
                            file = file,
                            onOpen = { openReceivedFile(context, file, onPlayMediaUri) },
                            onShare = {
                                val uri = runCatching { Uri.parse(file.uriString) }.getOrNull() ?: return@ReceivedFileRowCard
                                val intent = SecureFileShareHelper.buildMultipleFilesShareIntent(context, listOf(uri))
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(intent, context.getString(R.string.action_share))
                                    )
                                }
                            },
                            onRemove = { onRemoveReceivedFile(file.uriString) }
                        )
                    }
                }
            }
        }
    }

    if (showMediaLibraryPicker) {
        val combined = remember(allVideos, allAudios) { allVideos + allAudios }
        val checkedUris = remember { mutableStateListOf<String>() }
        var pickerQuery by remember { mutableStateOf("") }
        val filtered = remember(combined, pickerQuery) {
            val q = pickerQuery.trim()
            if (q.isEmpty()) combined else combined.filter { it.title.contains(q, ignoreCase = true) }
        }
        ModalBottomSheet(
            onDismissRequest = { showMediaLibraryPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.share_pick_vault_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onAddFiles(checkedUris.map { Uri.parse(it) })
                            showMediaLibraryPicker = false
                        },
                        enabled = checkedUris.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${stringResource(R.string.action_done)} (${checkedUris.size})")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text(stringResource(R.string.share_search_media_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    if (filtered.isNotEmpty()) {
                        val allFilteredSelected = filtered.all { it.uriString in checkedUris }
                        TextButton(
                            onClick = {
                                if (allFilteredSelected) {
                                    filtered.forEach { checkedUris.remove(it.uriString) }
                                } else {
                                    filtered.forEach {
                                        if (it.uriString !in checkedUris) checkedUris.add(it.uriString)
                                    }
                                }
                            }
                        ) {
                            Text(
                                stringResource(
                                    if (allFilteredSelected) R.string.action_deselect_all
                                    else R.string.action_select_all
                                )
                            )
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val isSelected = item.uriString in checkedUris
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isSelected) checkedUris.remove(item.uriString)
                                    else checkedUris.add(item.uriString)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        if (item.uriString !in checkedUris) checkedUris.add(item.uriString)
                                    } else {
                                        checkedUris.remove(item.uriString)
                                    }
                                }
                            )
                            Icon(
                                imageVector = if (item.isAudio) Icons.Filled.LibraryMusic else Icons.Filled.VideoLibrary,
                                contentDescription = null,
                                tint = extColors.accentPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.fileSizeBytes > 0L) {
                                    Text(
                                        text = Formatter.formatShortFileSize(context, item.fileSizeBytes),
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
    }

    if (pendingPeer != null) {
        val peer = pendingPeer!!
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingPeer = null },
            title = { Text(peer.serviceName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${peer.host}:${peer.port}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.share_pin_label)) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPeer = null
                        manualPin = pinInput
                        onReceiveManualPeer(peer.host, peer.port, pinInput)
                    },
                    enabled = pinInput.length >= 4
                ) {
                    Text(stringResource(R.string.share_connect_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPeer = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showQrScanner) {
        QrCameraScannerDialog(
            onQrDetected = { raw ->
                showQrScanner = false
                onReceiveQrPayload(raw)
            },
            onDismiss = { showQrScanner = false }
        )
    }
    }
}

@Composable
private fun ActiveHostingQrCard(
    shareState: ShareSessionState,
    title: String,
    statusText: String,
    onSelectHostIp: (String) -> Unit,
    onStopHosting: () -> Unit
) {
    val context = LocalContext.current
    val extColors = LocalFirstPlayColors.current
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = extColors.subtleSurface),
        border = BorderStroke(1.dp, extColors.accentPrimary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = extColors.accentDark,
                textAlign = TextAlign.Center
            )
            if (shareState.availableHostIps.size > 1) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shareState.availableHostIps.forEach { ip ->
                        FilterChip(
                            selected = ip == shareState.hostIp,
                            onClick = { onSelectHostIp(ip) },
                            label = { Text(ip) }
                        )
                    }
                }
            }
            shareState.qrBitmap?.let { bmp ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 2.dp
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.share_qr_cd),
                        modifier = Modifier
                            .size(210.dp)
                            .padding(10.dp)
                    )
                }
            }
            Text(
                text = "${shareState.hostIp}:${shareState.hostPort}  •  PIN: ${shareState.pinCode}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (shareState.webPortalUrl.isNotBlank()) {
                Text(
                    text = shareState.webPortalUrl,
                    style = MaterialTheme.typography.labelMedium,
                    color = extColors.accentDark,
                    textAlign = TextAlign.Center
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        copyTextToClipboard(context, "FirstPlay Link", shareState.webPortalUrl)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.share_copy_link_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        copyTextToClipboard(context, "FirstPlay PIN", shareState.pinCode)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.75f)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.share_copy_pin_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                text = stringResource(R.string.share_web_portal_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (statusText.isNotBlank()) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = extColors.accentDark,
                    textAlign = TextAlign.Center
                )
            }
            OutlinedButton(
                onClick = onStopHosting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("share_stop_server_btn")
            ) {
                Text(stringResource(R.string.share_stop_btn))
            }
        }
    }
}

@Composable
private fun ShareErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DangerRed.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = DangerRed,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun ReceivedFileRowCard(
    file: ShareableFileItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val extColors = LocalFirstPlayColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extColors.borderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(fileIconForMime(file.mimeType, file.name), contentDescription = null, tint = extColors.accentPrimary)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (file.sizeBytes > 0L) {
                    Text(
                        text = Formatter.formatShortFileSize(context, file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier.testTag("received_file_share_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.action_share),
                    tint = extColors.accentPrimary
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("received_file_remove_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.share_remove_item),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun fileIconForMime(mimeType: String, name: String) = when {
    mimeType.startsWith("video/", ignoreCase = true) ||
        name.substringAfterLast('.', "").lowercase() in setOf("mp4", "mkv", "avi", "webm", "mov") ->
        Icons.Filled.VideoLibrary
    mimeType.startsWith("audio/", ignoreCase = true) ||
        name.substringAfterLast('.', "").lowercase() in setOf("mp3", "m4a", "flac", "wav", "aac", "ogg") ->
        Icons.Filled.LibraryMusic
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, context.getString(R.string.share_copied_toast), Toast.LENGTH_SHORT).show()
}

private fun openReceivedFile(
    context: Context,
    file: ShareableFileItem,
    onPlayMediaUri: (String) -> Unit
) {
    val uri = runCatching { Uri.parse(file.uriString) }.getOrNull() ?: return
    if (file.mimeType.startsWith("video/", ignoreCase = true) ||
        file.mimeType.startsWith("audio/", ignoreCase = true) ||
        UriSecurityValidator.isSupportedMediaUri(context, uri)
    ) {
        onPlayMediaUri(file.uriString)
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, file.mimeType.ifBlank { "*/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, file.name))
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.share_open_external_error), Toast.LENGTH_SHORT).show()
    }
}
