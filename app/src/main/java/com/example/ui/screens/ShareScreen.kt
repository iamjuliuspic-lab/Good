package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.VideoEntity
import com.example.security.SecureFileShareHelper
import com.example.sharing.DiscoveredPeer
import com.example.sharing.ShareSessionState
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalFirstPlayColors
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors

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
    onStartHosting: () -> Unit,
    onStopHosting: () -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onReceiveQrPayload: (String) -> Unit,
    onReceiveManualPeer: (String, Int, String) -> Unit,
    onPlayMediaUri: (String) -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom))
            .testTag("share_screen")
    ) {
        Surface(color = extColors.headerContainer, shadowElevation = 2.dp) {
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
                            color = extColors.headerContent.copy(alpha = 0.78f)
                        )
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = activeTab,
                    containerColor = Color.Transparent,
                    contentColor = extColors.accentPrimary
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text(stringResource(R.string.share_tab_send)) },
                        icon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
                        modifier = Modifier.testTag("share_tab_send")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text(stringResource(R.string.share_tab_receive)) },
                        icon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                        modifier = Modifier.testTag("share_tab_receive")
                    )
                }
            }
        }

        if (activeTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick Add Actions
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
                                .testTag("share_pick_any_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.share_pick_any_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Active Wi-Fi / QR Hosting Card
                if (shareState.isHosting) {
                    item {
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
                                    text = stringResource(R.string.share_qr_ready_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = extColors.accentDark
                                )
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
                                Text(
                                    text = shareState.transferStatusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onStopHosting,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(R.string.share_stop_btn))
                                }
                            }
                        }
                    }
                }

                // Selected files header & transfer triggers
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.share_selected_count, shareState.selectedFiles.size),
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
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.share_bluetooth_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (!shareState.errorText.isNullOrBlank()) {
                    item {
                        Text(
                            text = shareState.errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed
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
                                imageVector = Icons.Filled.InsertDriveFile,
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
            // RECEIVE TAB
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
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
                }

                if (shareState.isTransferring || shareState.transferStatusText.isNotBlank()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = extColors.subtleSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = shareState.transferStatusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (shareState.isTransferring) {
                                    LinearProgressIndicator(
                                        progress = { shareState.transferProgress },
                                        color = extColors.accentPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                if (!shareState.errorText.isNullOrBlank()) {
                    item {
                        Text(
                            text = shareState.errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed
                        )
                    }
                }

                // Auto-discovered nearby peers
                item {
                    Text(
                        text = stringResource(R.string.share_nearby_peers_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (shareState.discoveredPeers.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.share_nearby_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                                .clickable { pendingPeer = peer }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Devices, contentDescription = null, tint = extColors.accentPrimary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.serviceName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${peer.host}:${peer.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(stringResource(R.string.share_connect_btn), color = extColors.accentPrimary)
                            }
                        }
                    }
                }

                // Manual IP + Port + PIN connection card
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
                                    onValueChange = { manualIp = it },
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
                                enabled = manualIp.isNotBlank() && manualPort.isNotBlank() && manualPin.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.share_receive_now_btn))
                            }
                        }
                    }
                }

                if (shareState.receivedFiles.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.share_received_files_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(shareState.receivedFiles, key = { it.uriString }) { file ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, extColors.borderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayMediaUri(file.uriString) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.InsertDriveFile, contentDescription = null, tint = extColors.accentPrimary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMediaLibraryPicker) {
        val combined = remember(allVideos, allAudios) { allVideos + allAudios }
        val checkedUris = remember { mutableStateListOf<String>() }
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
                        Text(stringResource(R.string.action_done))
                    }
                }
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(combined, key = { it.id }) { item ->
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
                            Text(
                                text = item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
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
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.share_pin_label)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPeer = null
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QrCameraScannerDialog(
    onQrDetected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var alreadyHandled by remember { mutableStateOf(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraController = LifecycleCameraController(ctx).apply {
                        setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                    }
                    val qrReader = QRCodeReader()
                    val decodeHints = mapOf(DecodeHintType.TRY_HARDER to true)
                    val mainExecutor = ContextCompat.getMainExecutor(ctx)
                    cameraController.setImageAnalysisAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            if (alreadyHandled) return@setImageAnalysisAnalyzer
                            val yPlane = imageProxy.planes.firstOrNull() ?: return@setImageAnalysisAnalyzer
                            val width = imageProxy.width
                            val height = imageProxy.height
                            if (width <= 0 || height <= 0) return@setImageAnalysisAnalyzer
                            val rowStride = yPlane.rowStride
                            val buffer = yPlane.buffer
                            val yBytes = ByteArray(width * height)
                            if (rowStride == width && buffer.remaining() >= yBytes.size) {
                                buffer.get(yBytes)
                            } else {
                                val rowBuf = ByteArray(rowStride)
                                for (row in 0 until height) {
                                    val pos = row * rowStride
                                    if (pos >= buffer.limit()) break
                                    buffer.position(pos)
                                    val toRead = minOf(rowStride, buffer.remaining())
                                    buffer.get(rowBuf, 0, toRead)
                                    System.arraycopy(rowBuf, 0, yBytes, row * width, minOf(width, toRead))
                                }
                            }
                            val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
                            val bitmap = BinaryBitmap(HybridBinarizer(source))
                            val raw = runCatching { qrReader.decode(bitmap, decodeHints).text }
                                .also { qrReader.reset() }
                                .getOrNull()
                                ?.takeIf { it.startsWith("firstplay://share") }
                            if (raw != null) {
                                alreadyHandled = true
                                mainExecutor.execute { onQrDetected(raw) }
                            }
                        } finally {
                            imageProxy.close()
                        }
                    }
                    cameraController.bindToLifecycle(lifecycleOwner)
                    previewView.controller = cameraController
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.statusBarsIgnoringVisibility
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel), tint = Color.White)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.share_scan_qr_hint),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
