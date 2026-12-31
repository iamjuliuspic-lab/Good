package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.downloader.DownloadFormatOption
import com.example.downloader.DownloadItemStatus
import com.example.downloader.DownloadTaskItem
import com.example.downloader.LinkInspectionResult
import com.example.downloader.MediaDownloadManager
import com.example.ui.components.SaasAmbientBackground
import com.example.ui.components.SaasBentoStatTile
import com.example.ui.components.SaasIconBadge
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalFirstPlayColors
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloaderScreen(
    downloads: List<DownloadTaskItem>,
    isInspecting: Boolean,
    inspectionResult: LinkInspectionResult?,
    inspectError: String?,
    autoFilledUrl: String? = null,
    onInspectLink: (String) -> Unit,
    onDismissInspection: () -> Unit,
    onResolveDetectedStreams: (String, String, List<String>) -> Unit,
    onStartDownload: (LinkInspectionResult, DownloadFormatOption) -> Unit,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (DownloadTaskItem) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onPlayDownloaded: (String) -> Unit,
    onClearInspectError: () -> Unit = {},
    onShareDownloaded: (DownloadTaskItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val extColors = LocalFirstPlayColors.current
    var urlInput by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableIntStateOf(0) } // 0=All, 1=Complete, 2=Active/Failed
    var detectorTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(autoFilledUrl) {
        if (!autoFilledUrl.isNullOrBlank() && autoFilledUrl != urlInput) {
            urlInput = autoFilledUrl
        }
    }

    val filteredDownloads = when (activeFilter) {
        1 -> downloads.filter { it.status == DownloadItemStatus.COMPLETED }
        2 -> downloads.filter { it.status != DownloadItemStatus.COMPLETED }
        else -> downloads
    }

    SaasAmbientBackground(
        modifier = modifier
            .fillMaxSize()
            .testTag("downloader_screen")
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Glassmorphic SaaS Topbar
        Surface(
            color = extColors.headerContainer,
            shadowElevation = if (extColors.isDark) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                extColors.headerContainer,
                                extColors.headerContainer.copy(alpha = 0.90f)
                            )
                        )
                    )
                    .windowInsetsPadding(
                        WindowInsets.statusBarsIgnoringVisibility
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    SaasIconBadge(
                        icon = Icons.Filled.Download,
                        tint = extColors.accentPrimary,
                        size = 40.dp,
                        iconSize = 20.dp,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.download_header_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = extColors.headerContent
                        )
                        Text(
                            text = stringResource(R.string.download_header_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = extColors.borderSubtle.copy(alpha = 0.8f), thickness = 1.dp)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("downloader_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Bento KPI Stats Row
            item {
                val completeCount = downloads.count { it.status == DownloadItemStatus.COMPLETED }
                val issueCount = downloads.count {
                    it.status == DownloadItemStatus.FAILED || it.status == DownloadItemStatus.CANCELED
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SaasBentoStatTile(
                        label = stringResource(R.string.download_filter_all),
                        value = downloads.size.toString(),
                        icon = Icons.Filled.Download,
                        accentColor = extColors.accentSecondary,
                        onClick = { activeFilter = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    SaasBentoStatTile(
                        label = stringResource(R.string.download_filter_complete),
                        value = completeCount.toString(),
                        icon = Icons.Filled.CheckCircle,
                        accentColor = extColors.accentPrimary,
                        onClick = { activeFilter = 1 },
                        modifier = Modifier.weight(1f)
                    )
                    SaasBentoStatTile(
                        label = stringResource(R.string.download_filter_failed),
                        value = issueCount.toString(),
                        icon = Icons.Filled.ErrorOutline,
                        accentColor = WarningAmber,
                        onClick = { activeFilter = 2 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Link Paste & Inspection Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = extColors.cardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (extColors.isDark) 0.dp else 2.dp),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                extColors.accentPrimary.copy(alpha = 0.35f),
                                extColors.accentSecondary.copy(alpha = 0.25f)
                            )
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { nextValue ->
                                val isBulkPaste = nextValue.length - urlInput.length >= 8
                                urlInput = nextValue
                                if (isBulkPaste && !isInspecting) {
                                    val pastedUrl = MediaDownloadManager.extractFirstPublicUrl(nextValue)
                                    if (pastedUrl != null) {
                                        urlInput = pastedUrl
                                        onInspectLink(pastedUrl)
                                    }
                                }
                            },
                            label = { Text(stringResource(R.string.download_url_label)) },
                            placeholder = { Text(stringResource(R.string.download_url_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = extColors.accentPrimary
                                )
                            },
                            trailingIcon = {
                                if (urlInput.isNotEmpty()) {
                                    IconButton(onClick = { urlInput = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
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
                                .testTag("download_url_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val clipText = clipboard.getText()?.text.orEmpty().trim()
                                    val resolved = MediaDownloadManager.extractFirstPublicUrl(clipText) ?: clipText
                                    if (resolved.isNotEmpty()) {
                                        urlInput = resolved
                                        if (!isInspecting) {
                                            onInspectLink(resolved)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(0.42f)
                                    .testTag("download_paste_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = null,
                                    tint = extColors.accentPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.download_paste_btn),
                                    color = extColors.accentDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = { onInspectLink(urlInput) },
                                enabled = urlInput.isNotBlank() && !isInspecting,
                                colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(0.58f)
                                    .testTag("download_fetch_button")
                            ) {
                                if (isInspecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.download_analyzing))
                                } else {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.download_fetch_formats),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.download_supported_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!inspectError.isNullOrBlank()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = WarningAmberContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = WarningAmber)
                            Text(
                                text = inspectError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onClearInspectError,
                                modifier = Modifier.testTag("download_dismiss_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_dismiss),
                                    tint = WarningAmber
                                )
                            }
                        }
                    }
                }
            }

            // Downloads Queue Header + Filter Pills
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.download_queue_title, downloads.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to R.string.download_filter_all,
                            1 to R.string.download_filter_complete,
                            2 to R.string.download_filter_failed
                        ).forEach { (idx, labelRes) ->
                            val selected = activeFilter == idx
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) extColors.accentPrimary else extColors.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) extColors.accentPrimary else extColors.borderSubtle
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { activeFilter = idx }
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (filteredDownloads.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface),
                        border = BorderStroke(
                            1.dp,
                            Brush.verticalGradient(listOf(extColors.glassBorderTop, extColors.borderSubtle))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                tint = extColors.accentPrimary.copy(alpha = 0.72f),
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = stringResource(R.string.download_empty_state),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredDownloads, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onCancel = { onCancelDownload(task.id) },
                        onRetry = { onRetryDownload(task) },
                        onRemove = { onRemoveDownload(task.id) },
                        onPlay = { task.savedUriString?.let(onPlayDownloaded) },
                        onShare = { onShareDownloaded(task) }
                    )
                }
            }
        }
    }
    }

    if (inspectionResult != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissInspection,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = inspectionResult.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = inspectionResult.hostLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = extColors.accentPrimary
                )
                HorizontalDivider(color = extColors.borderSubtle)

                if (!inspectionResult.warningMessage.isNullOrBlank()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = WarningAmberContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = WarningAmber)
                                Text(
                                    text = stringResource(R.string.download_protected_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = inspectionResult.warningMessage,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = {
                                    val target = inspectionResult.sourceUrl to inspectionResult.title
                                    onDismissInspection()
                                    detectorTarget = target
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("download_detect_in_app_button")
                            ) {
                                Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.download_detect_in_app))
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismissInspection()
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(inspectionResult.sourceUrl))
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.download_open_browser))
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.download_choose_quality),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val videoOptions = inspectionResult.options.filter { !it.isAudio }
                    val audioOptions = inspectionResult.options.filter { it.isAudio }

                    if (videoOptions.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VideoFile,
                                contentDescription = null,
                                tint = extColors.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.download_section_video),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = extColors.accentDark
                            )
                        }
                        videoOptions.forEach { option ->
                            FormatOptionRow(
                                option = option,
                                accentColor = extColors.accentPrimary,
                                surfaceColor = extColors.subtleSurface,
                                borderColor = extColors.borderSubtle,
                                onClick = { onStartDownload(inspectionResult, option) }
                            )
                        }
                    }

                    if (audioOptions.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = if (videoOptions.isNotEmpty()) 6.dp else 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                tint = extColors.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.download_section_audio),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = extColors.accentDark
                            )
                        }
                        audioOptions.forEach { option ->
                            FormatOptionRow(
                                option = option,
                                accentColor = extColors.accentPrimary,
                                surfaceColor = extColors.subtleSurface,
                                borderColor = extColors.borderSubtle,
                                onClick = { onStartDownload(inspectionResult, option) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    detectorTarget?.let { (targetUrl, initialTitle) ->
        InAppWebDetectorDialog(
            url = targetUrl,
            initialTitle = initialTitle,
            onDismiss = { detectorTarget = null },
            onCaptured = { pageTitle, urls ->
                detectorTarget = null
                onResolveDetectedStreams(targetUrl, pageTitle, urls)
            }
        )
    }
}

@Composable
private fun FormatOptionRow(
    option: DownloadFormatOption,
    accentColor: Color,
    surfaceColor: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("download_option_${option.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (option.isAudio) Icons.Filled.AudioFile else Icons.Filled.VideoFile,
                contentDescription = null,
                tint = accentColor
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val sizeLabel = if (option.estimatedBytes > 0L) {
                    Formatter.formatShortFileSize(context, option.estimatedBytes)
                } else {
                    option.fileExtension.uppercase()
                }
                Text(
                    text = "${option.qualityBadge} • $sizeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = stringResource(R.string.tab_download),
                tint = accentColor
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
private fun InAppWebDetectorDialog(
    url: String,
    initialTitle: String,
    onDismiss: () -> Unit,
    onCaptured: (String, List<String>) -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    val capturedUrls = remember { mutableStateListOf<String>() }
    var currentTitle by remember { mutableStateOf(initialTitle) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.statusBarsIgnoringVisibility
                        .union(WindowInsets.navigationBarsIgnoringVisibility)
                        .union(WindowInsets.displayCutout)
                )
                .padding(12.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extColors.headerContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.download_detector_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = extColors.headerContent
                        )
                        Text(
                            text = stringResource(R.string.download_detector_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = extColors.headerContent.copy(alpha = 0.8f),
                            maxLines = 2
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = extColors.headerContent
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                fun recordUrlOnUi(raw: String?) {
                                    if (raw.isNullOrBlank()) return
                                    val rawLower = raw.lowercase()
                                    if ((rawLower.contains("googlevideo.com") || rawLower.contains("videoplayback")) &&
                                        (rawLower.contains("sabr=1") || rawLower.contains("ump=1"))
                                    ) {
                                        return
                                    }
                                    val cleanUrl = MediaDownloadManager.sanitizeCapturedMediaUrl(raw)
                                    if (MediaDownloadManager.isLikelyMediaNetworkUrl(cleanUrl)) {
                                        post {
                                            if (!capturedUrls.contains(cleanUrl)) {
                                                if (cleanUrl.contains(".m3u8", true) || cleanUrl.contains("/manifest/video", true)) {
                                                    capturedUrls.add(0, cleanUrl)
                                                } else {
                                                    capturedUrls.add(cleanUrl)
                                                }
                                            }
                                        }
                                    }
                                }

                                runCatching {
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, true)
                                }
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                }
                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onStreamDetected(detectedUrl: String?) {
                                            recordUrlOnUi(detectedUrl)
                                        }
                                    },
                                    "FirstPlaySniffer"
                                )
                                webChromeClient = object : WebChromeClient() {
                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) currentTitle = title
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val u = request?.url?.toString() ?: return true
                                        return MediaDownloadManager.normalizeAndValidatePublicUrl(u) == null
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        if (request?.method.equals("GET", ignoreCase = true)) {
                                            recordUrlOnUi(request?.url?.toString())
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                        view?.evaluateJavascript(
                                            MediaDownloadManager.buildSnifferHookJavaScript(autoPlayHint = false),
                                            null
                                        )
                                    }

                                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                        view?.evaluateJavascript(
                                            MediaDownloadManager.buildSnifferHookJavaScript(autoPlayHint = false),
                                            null
                                        )
                                    }
                                }
                                loadUrl(url)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.35f)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = { onCaptured(currentTitle, capturedUrls.toList()) },
                        enabled = capturedUrls.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.65f)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.download_capture_now, capturedUrls.size))
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskItem,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val extColors = LocalFirstPlayColors.current
    val isRunning = task.status == DownloadItemStatus.DOWNLOADING ||
        task.status == DownloadItemStatus.QUEUED ||
        task.status == DownloadItemStatus.CONVERTING_AUDIO ||
        task.status == DownloadItemStatus.MUXING_AV

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (extColors.isDark) 0.dp else 2.dp),
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(
                listOf(
                    extColors.glassBorderTop.copy(alpha = if (extColors.isDark) 0.30f else 1f),
                    extColors.borderSubtle
                )
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extColors.headerContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (task.isAudio) Icons.Filled.AudioFile else Icons.Filled.VideoFile,
                            contentDescription = null,
                            tint = extColors.accentPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val dlStr = Formatter.formatShortFileSize(context, task.downloadedBytes)
                    val totalStr = if (task.totalBytes > 0L) {
                        Formatter.formatShortFileSize(context, task.totalBytes)
                    } else "?"
                    val statusLine = when (task.status) {
                        DownloadItemStatus.QUEUED -> stringResource(R.string.download_status_queued)
                        DownloadItemStatus.DOWNLOADING -> {
                            val speed = if (task.speedBytesPerSec > 0L) {
                                " • ${Formatter.formatShortFileSize(context, task.speedBytesPerSec)}/s"
                            } else ""
                            "$dlStr / $totalStr$speed"
                        }
                        DownloadItemStatus.CONVERTING_AUDIO -> stringResource(R.string.download_status_converting)
                        DownloadItemStatus.MUXING_AV -> stringResource(R.string.download_status_muxing)
                        DownloadItemStatus.COMPLETED -> "${task.qualityBadge} • $dlStr"
                        DownloadItemStatus.FAILED -> task.errorMessage ?: stringResource(R.string.download_status_failed)
                        DownloadItemStatus.CANCELED -> stringResource(R.string.download_status_canceled)
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (task.status == DownloadItemStatus.FAILED) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (task.status) {
                    DownloadItemStatus.COMPLETED -> {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("download_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.action_share),
                                tint = extColors.accentPrimary
                            )
                        }
                        IconButton(onClick = onPlay) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.action_play),
                                tint = extColors.accentPrimary
                            )
                        }
                    }
                    DownloadItemStatus.FAILED, DownloadItemStatus.CANCELED -> {
                        IconButton(onClick = onRetry) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.download_retry),
                                tint = extColors.accentPrimary
                            )
                        }
                    }
                    else -> {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel)
                            )
                        }
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isRunning) {
                if (task.totalBytes > 0L && task.status == DownloadItemStatus.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { task.progressFraction },
                        color = extColors.accentPrimary,
                        trackColor = extColors.headerContainer,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(
                        color = extColors.accentPrimary,
                        trackColor = extColors.headerContainer,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else if (task.status == DownloadItemStatus.COMPLETED) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = extColors.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.download_status_ready_offline),
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.accentPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onPlay) {
                        Text(stringResource(R.string.action_play))
                    }
                }
            }
        }
    }
}
