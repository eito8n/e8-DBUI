package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Landscape-optimized QR Code Scanner Dialog using CameraX + offline ZXing decoding.
 * Also supports picking an image containing a QR code from the device gallery/screenshots
 * and automatically falls back to the front camera on front-only tablets (e.g. Challenge Pad 2).
 */
@Composable
fun QrCodeScannerDialog(
    palette: ThemePalette,
    title: String = "QRコードを読み取る",
    subtitle: String = "スマホで表示したGoogleフォト共有リンクのQRコードを枠内に映してください",
    onQrScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequestedOnce) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var scanErrorMessage by remember { mutableStateOf<String?>(null) }
    var isDecodingImage by remember { mutableStateOf(false) }
    val hasDeliveredResult = remember { AtomicBoolean(false) }

    val qrImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isDecodingImage = true
            scanErrorMessage = null
            coroutineScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    decodeQrFromUri(context, uri)
                }
                isDecodingImage = false
                if (!decoded.isNullOrBlank()) {
                    if (hasDeliveredResult.compareAndSet(false, true)) {
                        onQrScanned(decoded)
                    }
                } else {
                    scanErrorMessage = "選択した画像からQRコードを検出できませんでした"
                }
            }
        }
    }

    var hasBackCamera by remember { mutableStateOf(false) }
    var hasFrontCamera by remember { mutableStateOf(false) }
    var selectedLensFacing by remember { mutableStateOf<Int?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProvider?.unbindAll() }
            analysisExecutor.shutdownNow()
        }
    }

    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                val backAvailable = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val frontAvailable = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                hasBackCamera = backAvailable
                hasFrontCamera = frontAvailable

                if (selectedLensFacing == null) {
                    selectedLensFacing = when {
                        backAvailable -> CameraSelector.LENS_FACING_BACK
                        frontAvailable -> CameraSelector.LENS_FACING_FRONT
                        else -> null
                    }
                }
                if (!backAvailable && !frontAvailable) {
                    scanErrorMessage = "この端末で利用可能なカメラが見つかりませんでした。「画像からQR読取」をお試しください。"
                }
            }.onFailure {
                scanErrorMessage = "カメラの初期化に失敗しました。「画像からQR読取」をお試しください。"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(cameraProvider, selectedLensFacing, hasCameraPermission, lifecycleOwner) {
        val provider = cameraProvider
        val lensFacing = selectedLensFacing
        if (hasCameraPermission && provider != null && lensFacing != null) {
            runCatching {
                provider.unbindAll()
                val cameraSelector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    try {
                        if (!hasDeliveredResult.get()) {
                            val yPlane = imageProxy.planes.firstOrNull()
                            if (yPlane != null) {
                                val decoded = QrUtils.decodeQrFromYPlane(
                                    yBuffer = yPlane.buffer,
                                    width = imageProxy.width,
                                    height = imageProxy.height,
                                    rowStride = yPlane.rowStride,
                                    pixelStride = yPlane.pixelStride
                                )
                                if (!decoded.isNullOrBlank() &&
                                    hasDeliveredResult.compareAndSet(false, true)
                                ) {
                                    ContextCompat.getMainExecutor(context).execute {
                                        onQrScanned(decoded)
                                    }
                                }
                            }
                        }
                    } finally {
                        imageProxy.close()
                    }
                }

                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )
                boundCamera = camera
                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                isTorchOn = false
            }.onFailure {
                scanErrorMessage = "カメラの起動に失敗しました。他のアプリがカメラを使用中の可能性があります。"
            }
        }
        onDispose {
            isTorchOn = false
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { provider?.unbindAll() }
            boundCamera = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = palette.containerColor),
            border = BorderStroke(1.dp, palette.cardBorderColor),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.accentColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.45f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = null,
                                    tint = palette.accentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textColor
                            )
                            Text(
                                text = subtitle,
                                fontSize = 11.5.sp,
                                color = palette.secondaryTextColor
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .background(palette.buttonColor, CircleShape)
                            .testTag("qr_scanner_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "QRスキャナーを閉じる",
                            tint = palette.textColor
                        )
                    }
                }

                // Main Camera Viewfinder or Permission Prompt
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCameraPermission && selectedLensFacing != null) {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )
                        QrScannerReticleOverlay(
                            accentColor = palette.accentColor,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Floating top-right camera controls
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hasFlashUnit) {
                                FilledIconButton(
                                    onClick = {
                                        val next = !isTorchOn
                                        isTorchOn = next
                                        boundCamera?.cameraControl?.enableTorch(next)
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color.Black.copy(alpha = 0.6f),
                                        contentColor = if (isTorchOn) Color(0xFFFFD54F) else Color.White
                                    ),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("qr_scanner_torch_button")
                                ) {
                                    Icon(
                                        imageVector = if (isTorchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                        contentDescription = if (isTorchOn) "ライトを消す" else "ライトをつける"
                                    )
                                }
                            }
                            if (hasBackCamera && hasFrontCamera) {
                                FilledIconButton(
                                    onClick = {
                                        selectedLensFacing = if (selectedLensFacing == CameraSelector.LENS_FACING_BACK) {
                                            CameraSelector.LENS_FACING_FRONT
                                        } else {
                                            CameraSelector.LENS_FACING_BACK
                                        }
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color.Black.copy(alpha = 0.6f),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("qr_scanner_switch_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Cameraswitch,
                                        contentDescription = "カメラを切り替え"
                                    )
                                }
                            }
                        }

                        // Hint badge at bottom of viewfinder
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = "QRコードを中央の枠内に合わせてください（自動検出）",
                                fontSize = 12.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    } else if (!hasCameraPermission) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = palette.accentColor,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "QRコードを読み取るにはカメラ権限が必要です",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "カメラを使わずに「画像からQR読取」でスクリーンショットから読み取ることもできます。",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("qr_scanner_request_permission_button")
                                ) {
                                    Text("カメラを許可", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                            context.startActivity(intent)
                                        }
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("qr_scanner_open_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("アプリ設定")
                                }
                            }
                        }
                    } else {
                        CircularProgressIndicator(color = palette.accentColor)
                    }
                }

                // Error banner (e.g., no camera hardware or image had no QR)
                if (scanErrorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x22FF5252),
                        border = BorderStroke(1.dp, Color(0xFFFF5252))
                    ) {
                        Text(
                            text = scanErrorMessage.orEmpty(),
                            fontSize = 12.sp,
                            color = Color(0xFFFF8A80),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Bottom Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            qrImagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isDecodingImage,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("qr_scanner_pick_image_button")
                    ) {
                        if (isDecodingImage) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.ImageSearch,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("画像からQR読取", fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("キャンセル")
                    }
                }
            }
        }
    }
}

@Composable
private fun QrScannerReticleOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "qr_scan_line")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_scan_progress"
    )

    Canvas(modifier = modifier) {
        val boxSize = min(size.width, size.height) * 0.62f
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2f
        val right = left + boxSize
        val bottom = top + boxSize

        val scrimColor = Color.Black.copy(alpha = 0.45f)
        // Top, bottom, left, right scrim rectangles around the reticle cutout
        drawRect(color = scrimColor, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, top))
        drawRect(color = scrimColor, topLeft = Offset(0f, bottom), size = androidx.compose.ui.geometry.Size(size.width, size.height - bottom))
        drawRect(color = scrimColor, topLeft = Offset(0f, top), size = androidx.compose.ui.geometry.Size(left, boxSize))
        drawRect(color = scrimColor, topLeft = Offset(right, top), size = androidx.compose.ui.geometry.Size(size.width - right, boxSize))

        // Corner brackets
        val cornerLen = boxSize * 0.16f
        val strokeW = 4.dp.toPx()

        // Top-left
        drawLine(accentColor, Offset(left, top), Offset(left + cornerLen, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, top), Offset(left, top + cornerLen), strokeW, StrokeCap.Round)
        // Top-right
        drawLine(accentColor, Offset(right, top), Offset(right - cornerLen, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right, top), Offset(right, top + cornerLen), strokeW, StrokeCap.Round)
        // Bottom-left
        drawLine(accentColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeW, StrokeCap.Round)
        // Bottom-right
        drawLine(accentColor, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeW, StrokeCap.Round)

        // Animated horizontal laser line
        val scanY = top + (boxSize * 0.08f) + (boxSize * 0.84f * scanProgress)
        drawLine(
            color = accentColor.copy(alpha = 0.85f),
            start = Offset(left + 12.dp.toPx(), scanY),
            end = Offset(right - 12.dp.toPx(), scanY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun decodeQrFromUri(context: android.content.Context, uri: Uri): String? {
    return try {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null
        try {
            QrUtils.decodeQrFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    } catch (_: Exception) {
        null
    }
}
