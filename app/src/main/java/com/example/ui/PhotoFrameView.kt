package com.example.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ThemePalette
import com.example.api.GooglePhotosManager
import com.example.data.GooglePhotosAlbum
import com.example.data.GooglePhotosSyncState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PhotoFrameView(
    palette: ThemePalette,
    sharedPhotos: List<PhotoItem>? = null,
    sharedCurrentIndex: Int = 0,
    googlePhotosAlbums: List<GooglePhotosAlbum> = emptyList(),
    googlePhotosSyncState: GooglePhotosSyncState = GooglePhotosSyncState(),
    onLinkGooglePhotosAlbum: ((String, (Boolean, String) -> Unit) -> Unit)? = null,
    onSyncGooglePhotos: (() -> Unit)? = null,
    onToggleGooglePhotosAlbum: ((String) -> Unit)? = null,
    onRemoveGooglePhotosAlbum: ((String) -> Unit)? = null,
    onSelectPhotoIndex: ((Int) -> Unit)? = null,
    onAddCustomUris: ((List<Uri>) -> Unit)? = null,
    onRemovePhoto: ((PhotoItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onToggleFullScreen: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { GooglePhotosManager.getPhotoImageLoader(context) }

    var localPhotos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var localIndex by remember { mutableIntStateOf(0) }
    var showGooglePhotosDialog by remember { mutableStateOf(false) }

    val photos = sharedPhotos ?: localPhotos
    val currentIndex = if (sharedPhotos != null) {
        sharedCurrentIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    } else {
        localIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    }

    fun setIndex(idx: Int) {
        if (onSelectPhotoIndex != null) {
            onSelectPhotoIndex(idx)
        } else {
            localIndex = idx
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var slideIntervalSeconds by remember { mutableIntStateOf(10) }
    var showCaptionOverlay by remember { mutableStateOf(true) }

    // Live clock for overlay (Always visible)
    var overlayTime by remember { mutableStateOf("") }
    var overlayDate by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.JAPAN)
        val dateFormat = SimpleDateFormat("M月d日 (E)", Locale.JAPAN)
        while (true) {
            val now = Date()
            overlayTime = timeFormat.format(now)
            overlayDate = dateFormat.format(now)
            delay(1000)
        }
    }

    // Photo Picker launcher for adding user photos (supports local & Google Photos provider on supported Android)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            if (onAddCustomUris != null) {
                onAddCustomUris(uris)
            } else {
                val newItems = uris.mapIndexed { index, uri ->
                    PhotoItem(
                        id = System.currentTimeMillis() + index,
                        uriString = uri.toString(),
                        name = "マイフォト ${localPhotos.size + index + 1}",
                        subtitle = "選択した写真",
                        isSample = false
                    )
                }
                localPhotos = newItems + localPhotos
                localIndex = 0
            }
        }
    }

    // Automatic Slideshow loop
    LaunchedEffect(isPlaying, photos.size, slideIntervalSeconds, currentIndex) {
        if (isPlaying && photos.size > 1) {
            delay(slideIntervalSeconds * 1000L)
            setIndex((currentIndex + 1) % photos.size)
        }
    }

    val currentPhoto = photos.getOrNull(currentIndex) ?: photos.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        // Controls Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mode Title / Interval Chip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.buttonColor,
                border = BorderStroke(1.dp, palette.cardBorderColor)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isPlaying) Color(0xFF00E676) else Color(0xFFFFB74D),
                        modifier = Modifier.size(6.dp)
                    ) {}
                    Text(
                        text = if (isPlaying) "再生 (${slideIntervalSeconds}秒)" else "停止",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textColor
                    )
                }
            }

            // Quick Actions: Interval Switch, Google Photos Sync, Add Photo
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        slideIntervalSeconds = when (slideIntervalSeconds) {
                            5 -> 10
                            10 -> 30
                            30 -> 60
                            else -> 5
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("${slideIntervalSeconds}秒", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                if (onLinkGooglePhotosAlbum != null) {
                    Button(
                        onClick = { showGooglePhotosDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (googlePhotosAlbums.any { it.isEnabled }) Color(0xFF1A73E8) else palette.buttonColor,
                            contentColor = if (googlePhotosAlbums.any { it.isEnabled }) Color.White else palette.textColor
                        ),
                        border = BorderStroke(1.dp, Color(0xFF4285F4).copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(28.dp)
                            .testTag("drawer_google_photos_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = "Googleフォト連携",
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Gフォト", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Add Custom Photos button
                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentColor),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "写真追加",
                            tint = Color.Black,
                            modifier = Modifier.size(13.dp)
                        )
                        Text("追加", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    }
                }
            }
        }

        // Main Display Frame (No full-height multi-stop gradient overlay -> clean hardware-safe rendering)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0E14)),
            border = BorderStroke(1.dp, palette.cardBorderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                AnimatedContent(
                    targetState = currentPhoto,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(500)) togetherWith fadeOut(animationSpec = tween(500))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "photo_fade"
                ) { photo ->
                    val dataSource: Any? = when {
                        photo?.drawableResId != null -> photo.drawableResId
                        photo != null && photo.uriString.isNotBlank() -> Uri.parse(photo.uriString)
                        else -> null
                    }
                    if (dataSource != null) {
                        val req = remember(dataSource) {
                            ImageRequest.Builder(context)
                                .data(dataSource)
                                .size(1280, 800)
                                .allowHardware(false)
                                .bitmapConfig(Bitmap.Config.ARGB_8888)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            imageLoader = imageLoader,
                            contentDescription = photo?.name ?: "フォトフレーム",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = palette.accentColor,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "写真がまだありません",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "追加した写真やGoogleフォトの写真だけが表示されます",
                                fontSize = 11.sp,
                                color = Color(0xFFB0B8C4)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onLinkGooglePhotosAlbum != null) {
                                    Button(
                                        onClick = { showGooglePhotosDialog = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF1A73E8),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Googleフォト連携", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accentColor,
                                        contentColor = Color.Black
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("写真を追加", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Always-visible Smart Display Clock Pill (Top Start)
                if (overlayTime.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xB3000000),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = overlayTime,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color.White
                            )
                            Text(
                                text = overlayDate,
                                fontSize = 11.sp,
                                color = Color(0xFFE0E0E0)
                            )
                        }
                    }
                }

                // Photo Caption Pill (Bottom Left)
                if (showCaptionOverlay && currentPhoto != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xAA000000),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .widthIn(max = 210.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (currentPhoto.isGooglePhoto) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = "Googleフォト",
                                        tint = Color(0xFF8AB4F8),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = currentPhoto.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (currentPhoto.subtitle.isNotBlank()) {
                                Text(
                                    text = currentPhoto.subtitle,
                                    fontSize = 10.5.sp,
                                    color = Color(0xFFE0E0E0),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Slideshow Play/Pause & Nav Controls (Bottom Right Floating)
                if (photos.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xBB000000),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (photos.isNotEmpty()) {
                                        setIndex(if (currentIndex > 0) currentIndex - 1 else photos.size - 1)
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = "前の写真",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { isPlaying = !isPlaying },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "一時停止" else "再生",
                                    tint = palette.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (photos.isNotEmpty()) {
                                        setIndex((currentIndex + 1) % photos.size)
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "次の写真",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            if (currentPhoto != null && !currentPhoto.isSample && !currentPhoto.isGooglePhoto && onRemovePhoto != null) {
                                IconButton(
                                    onClick = { onRemovePhoto(currentPhoto) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "写真を削除",
                                        tint = Color(0xFFFF8A80),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (photos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))

            // Thumbnail Strip along the bottom
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(photos) { index, item ->
                    val isSelected = index == currentIndex
                    val thumbData: Any? = item.drawableResId ?: item.uriString.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(72.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) palette.accentColor else Color(0x44FFFFFF),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { setIndex(index) }
                    ) {
                        if (thumbData != null) {
                            val thumbReq = remember(thumbData) {
                                ImageRequest.Builder(context)
                                    .data(thumbData)
                                    .size(240, 160)
                                    .allowHardware(false)
                                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                                    .build()
                            }
                            AsyncImage(
                                model = thumbReq,
                                imageLoader = imageLoader,
                                contentDescription = item.name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        if (item.isGooglePhoto) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Googleフォト",
                                tint = Color(0xFF8AB4F8),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGooglePhotosDialog && onLinkGooglePhotosAlbum != null) {
        GooglePhotosConnectDialog(
            albums = googlePhotosAlbums,
            syncState = googlePhotosSyncState,
            palette = palette,
            onLinkAlbum = onLinkGooglePhotosAlbum,
            onSyncAll = { onSyncGooglePhotos?.invoke() },
            onToggleAlbum = { onToggleGooglePhotosAlbum?.invoke(it) },
            onRemoveAlbum = { onRemoveGooglePhotosAlbum?.invoke(it) },
            onAddFromDevicePicker = {
                showGooglePhotosDialog = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = { showGooglePhotosDialog = false }
        )
    }
}

/**
 * Google Photos Shared Album & Cloud Picker Integration Dialog.
 * Works on both modern Android devices and legacy Android 5.1 tablets (Challenge Pad 2).
 */
@Composable
fun GooglePhotosConnectDialog(
    albums: List<GooglePhotosAlbum>,
    syncState: GooglePhotosSyncState,
    palette: ThemePalette,
    onLinkAlbum: (String, (Boolean, String) -> Unit) -> Unit,
    onSyncAll: () -> Unit,
    onToggleAlbum: (String) -> Unit,
    onRemoveAlbum: (String) -> Unit,
    onAddFromDevicePicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    var albumUrlInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = palette.containerColor),
            border = BorderStroke(1.dp, palette.cardBorderColor),
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.88f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1A73E8).copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color(0xFF4285F4).copy(alpha = 0.5f)),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = Color(0xFF8AB4F8),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Googleフォト連携",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textColor
                            )
                            Text(
                                text = "共有アルバムを自動同期してフォトフレームに表示",
                                fontSize = 11.5.sp,
                                color = palette.secondaryTextColor
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (albums.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = onSyncAll,
                                enabled = !syncState.isSyncing,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = "同期",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("今すぐ同期", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(36.dp)
                                .background(palette.buttonColor, CircleShape)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "閉じる", tint = palette.textColor)
                        }
                    }
                }

                HorizontalDivider(color = palette.cardBorderColor)

                // Step-by-step How-to & Link Input Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.itemBackgroundColor,
                    border = BorderStroke(1.dp, palette.cardBorderColor)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "1. Googleフォトで「共有」→「リンクを作成」または「QRコード」を用意",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accentColor,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            val launchPhotos = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.photos")
                                                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://photos.google.com/"))
                                            launchPhotos.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(launchPhotos)
                                        } catch (_: Exception) {
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("Googleフォトを開く", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = onAddFromDevicePicker,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("ピッカーで選ぶ", fontSize = 11.sp)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = albumUrlInput,
                                onValueChange = { albumUrlInput = it },
                                placeholder = {
                                    Text("https://photos.app.goo.gl/...", fontSize = 12.sp)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        focusManager.clearFocus()
                                        if (albumUrlInput.isNotBlank() && !syncState.isSyncing) {
                                            onLinkAlbum(albumUrlInput) { ok, msg ->
                                                statusMessage = ok to msg
                                                if (ok) albumUrlInput = ""
                                            }
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("google_photos_url_input")
                            )

                            FilledTonalButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    showQrScanner = true
                                },
                                enabled = !syncState.isSyncing,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("google_photos_qr_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "QRコードを読み取る",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("QR", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val clipText = clipboard.getText()?.text.orEmpty()
                                    if (clipText.isNotBlank()) {
                                        albumUrlInput = clipText.trim()
                                    }
                                },
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("google_photos_paste_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "貼り付け", modifier = Modifier.size(16.dp))
                            }

                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onLinkAlbum(albumUrlInput) { ok, msg ->
                                        statusMessage = ok to msg
                                        if (ok) albumUrlInput = ""
                                    }
                                },
                                enabled = albumUrlInput.isNotBlank() && !syncState.isSyncing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF1A73E8),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("google_photos_link_submit")
                            ) {
                                if (syncState.isSyncing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text("連携する", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        val activeMsg = statusMessage ?: syncState.errorMessage?.let { false to it } ?: syncState.lastSyncMessage?.let { true to it }
                        if (activeMsg != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (activeMsg.first) Color(0x2200E676) else Color(0x22FF5252),
                                border = BorderStroke(
                                    1.dp,
                                    if (activeMsg.first) Color(0xFF00E676) else Color(0xFFFF5252)
                                )
                            ) {
                                Text(
                                    text = activeMsg.second,
                                    fontSize = 12.sp,
                                    color = if (activeMsg.first) Color(0xFF69F0AE) else Color(0xFFFF8A80),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Linked Albums List
                Text(
                    text = "連携済みアルバム (${albums.size}件)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textColor
                )

                if (albums.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(palette.itemBackgroundColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "まだ連携されたGoogleフォトアルバムはありません。\n上の入力欄に共有リンクを貼り付けるか、「QR」ボタンから読み取れます。",
                            fontSize = 12.5.sp,
                            color = palette.secondaryTextColor
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(albums, key = { it.id }) { album ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.itemBackgroundColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (album.isEnabled) Color(0xFF4285F4).copy(alpha = 0.6f) else palette.cardBorderColor
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoAlbum,
                                            contentDescription = null,
                                            tint = if (album.isEnabled) Color(0xFF8AB4F8) else palette.secondaryTextColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column {
                                            Text(
                                                text = album.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.textColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${album.photoCount}枚 ・ 最終同期: ${album.lastSyncedTime.ifBlank { "-" }}",
                                                fontSize = 11.5.sp,
                                                color = palette.secondaryTextColor
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Switch(
                                            checked = album.isEnabled,
                                            onCheckedChange = { onToggleAlbum(album.id) }
                                        )
                                        IconButton(onClick = { onRemoveAlbum(album.id) }) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "連携解除",
                                                tint = Color(0xFFFF8A80)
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

    if (showQrScanner) {
        QrCodeScannerDialog(
            palette = palette,
            onQrScanned = { rawText ->
                showQrScanner = false
                val extractedUrl = GooglePhotosManager.extractGooglePhotosUrl(rawText)
                albumUrlInput = extractedUrl
                if (GooglePhotosManager.isValidGooglePhotosUrl(extractedUrl)) {
                    if (!syncState.isSyncing) {
                        onLinkAlbum(extractedUrl) { ok, msg ->
                            statusMessage = ok to msg
                            if (ok) albumUrlInput = ""
                        }
                    }
                } else {
                    statusMessage = false to "Googleフォトの共有リンクではないQRコードです（読み取った内容を入力欄に入れました）"
                }
            },
            onDismiss = { showQrScanner = false }
        )
    }
}
