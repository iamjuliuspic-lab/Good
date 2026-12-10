package com.example.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.sharing.ShareNetworkUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrCameraScannerDialog(
    onQrDetected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var alreadyHandled by remember { mutableStateOf(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val cameraController = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }

    val galleryQrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { imageUri ->
        if (imageUri == null || alreadyHandled) return@rememberLauncherForActivityResult
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                decodeQrFromImageUri(context, imageUri)
            }
            if (decoded != null && ShareNetworkUtils.parseShareTarget(decoded) != null) {
                alreadyHandled = true
                onQrDetected(decoded)
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.share_qr_gallery_not_found),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraController.clearImageAnalysisAnalyzer() }
            runCatching { cameraController.unbind() }
            runCatching { analysisExecutor.shutdown() }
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
                    val qrReader = QRCodeReader()
                    val decodeHints = mapOf(
                        DecodeHintType.TRY_HARDER to true,
                        DecodeHintType.ALSO_INVERTED to true,
                        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
                    )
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
                            val raw = decodeQrYuv(qrReader, decodeHints, yBytes, width, height)
                                ?.takeIf { ShareNetworkUtils.parseShareTarget(it) != null }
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
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.share_scan_qr_hint),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        galleryQrPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.share_qr_from_gallery))
                }
            }
        }
    }
}

private fun decodeQrYuv(
    qrReader: QRCodeReader,
    hints: Map<DecodeHintType, Any>,
    yBytes: ByteArray,
    width: Int,
    height: Int
): String? {
    val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
    val direct = runCatching {
        qrReader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    }.also { qrReader.reset() }.getOrNull()
    if (direct != null) return direct

    // Rotated 90 degrees fallback for sensor orientations where QR matrix alignment needs rotation
    val rotated = ByteArray(yBytes.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            rotated[x * height + height - y - 1] = yBytes[y * width + x]
        }
    }
    val rotSource = PlanarYUVLuminanceSource(rotated, height, width, 0, 0, height, width, false)
    return runCatching {
        qrReader.decode(BinaryBitmap(HybridBinarizer(rotSource)), hints).text
    }.also { qrReader.reset() }.getOrNull()
}

private fun decodeQrFromImageUri(context: Context, uri: Uri): String? {
    val bmp = runCatching {
        context.contentResolver.openInputStream(uri)?.use { inp ->
            BitmapFactory.decodeStream(inp)
        }
    }.getOrNull() ?: return null

    return try {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.ALSO_INVERTED to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = QRCodeReader()
        runCatching {
            reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
        }.also { reader.reset() }.getOrNull()
    } finally {
        bmp.recycle()
    }
}
