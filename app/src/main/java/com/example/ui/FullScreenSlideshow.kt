package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BatteryStatusIndicator
import com.example.CalendarWidget
import com.example.NetworkStatusIndicator
import com.example.TaskChecklistWidget
import com.example.ThemePalette
import com.example.api.GooglePhotosManager
import com.example.data.*
import com.example.getWeatherDescriptionJp
import com.example.getWeatherIconColorJp
import com.example.getWeatherIconJp
import kotlinx.coroutines.delay
import java.util.*

fun SlideEasingType.toComposeEasing(): Easing {
    return when (this) {
        SlideEasingType.SMOOTH -> FastOutSlowInEasing
        SlideEasingType.SPRING_BOUNCE -> CubicBezierEasing(0.34f, 1.38f, 0.64f, 1f)
        SlideEasingType.DECELERATE -> CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
        SlideEasingType.LINEAR -> LinearEasing
    }
}

fun DashboardSlideType.icon(): ImageVector {
    return when (this) {
        DashboardSlideType.CLOCK -> Icons.Default.Schedule
        DashboardSlideType.NEWS -> Icons.Default.Newspaper
        DashboardSlideType.PHOTO -> Icons.Default.PhotoLibrary
        DashboardSlideType.WEATHER -> Icons.Default.WbSunny
        DashboardSlideType.TRENDS -> Icons.Default.TrendingUp
        DashboardSlideType.ANNIVERSARY -> Icons.Default.Cake
        DashboardSlideType.CALENDAR_TASKS -> Icons.Default.CalendarMonth
    }
}

/**
 * Reusable Top-to-Bottom Flowing Transition Engine.
 * Renders outgoing and incoming states flowing sequentially from TOP to BOTTOM,
 * supporting customizable style, duration, easing curve, and visual accent overlays.
 */
@Composable
fun <T> TopToBottomFlowStage(
    targetKey: T,
    config: SlideTransitionConfig,
    palette: ThemePalette,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    var currentItem by remember { mutableStateOf(targetKey) }
    var previousItem by remember { mutableStateOf<T?>(null) }
    val progress = remember { Animatable(1f) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density

    LaunchedEffect(targetKey) {
        if (targetKey != currentItem) {
            previousItem = currentItem
            currentItem = targetKey
            try {
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = config.durationMs.coerceIn(250, 3000),
                        easing = config.easing.toComposeEasing()
                    )
                )
            } finally {
                previousItem = null
            }
        }
    }

    val p = progress.value
    val clampedP = p.coerceIn(0f, 1f)
    val heightPx = stageSize.height.toFloat().coerceAtLeast(1f)
    val isTransitioning = previousItem != null && p < 0.999f

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { stageSize = it }
    ) {
        // Outgoing Slide (flowing downward toward the bottom)
        val outItem = previousItem
        if (outItem != null && isTransitioning) {
            key(outItem) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            when (config.style) {
                                SlideTransitionStyle.WATERFALL_SLIDE -> {
                                    translationY = p * heightPx
                                    alpha = (1f - clampedP * 0.15f).coerceIn(0f, 1f)
                                }
                                SlideTransitionStyle.ZOOM_FLOW -> {
                                    translationY = p * heightPx * 0.7f
                                    val s = (1f - 0.16f * clampedP).coerceIn(0.75f, 1.1f)
                                    scaleX = s
                                    scaleY = s
                                    alpha = (1f - clampedP).coerceIn(0f, 1f)
                                }
                                SlideTransitionStyle.FLIP_CASCADE -> {
                                    cameraDistance = 16f * density
                                    rotationX = -82f * clampedP
                                    translationY = p * heightPx * 0.48f
                                    alpha = (1f - clampedP * 1.1f).coerceIn(0f, 1f)
                                }
                                SlideTransitionStyle.CURTAIN_WIPE -> {
                                    translationY = p * heightPx * 0.14f
                                    alpha = (1f - clampedP * 0.45f).coerceIn(0f, 1f)
                                }
                                SlideTransitionStyle.SOFT_DRIFT -> {
                                    translationY = p * heightPx * 0.28f
                                    alpha = (1f - clampedP).coerceIn(0f, 1f)
                                }
                            }
                        }
                ) {
                    content(outItem)
                }
            }
        }

        // Incoming Slide (entering from the TOP and flowing downward)
        val wipeShape = remember(clampedP) {
            GenericShape { size, _ ->
                addRect(Rect(0f, 0f, size.width, size.height * clampedP))
            }
        }

        key(currentItem) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isTransitioning && config.style == SlideTransitionStyle.CURTAIN_WIPE) {
                            Modifier.clip(wipeShape)
                        } else {
                            Modifier
                        }
                    )
                    .graphicsLayer {
                        if (isTransitioning) {
                            when (config.style) {
                                SlideTransitionStyle.WATERFALL_SLIDE -> {
                                    translationY = (p - 1f) * heightPx
                                }
                                SlideTransitionStyle.ZOOM_FLOW -> {
                                    translationY = (p - 1f) * heightPx * 0.7f
                                    val s = (0.84f + 0.16f * p).coerceIn(0.75f, 1.08f)
                                    scaleX = s
                                    scaleY = s
                                    alpha = clampedP.coerceIn(0f, 1f)
                                }
                                SlideTransitionStyle.FLIP_CASCADE -> {
                                    cameraDistance = 16f * density
                                    rotationX = 82f * (1f - clampedP)
                                    translationY = (p - 1f) * heightPx * 0.48f
                                    alpha = (clampedP * 1.25f).coerceIn(0f, 1f)
                                }
                                SlideTransitionStyle.CURTAIN_WIPE -> {
                                    // Clipped above; subtle depth settle
                                    val s = (1.03f - 0.03f * clampedP).coerceIn(1f, 1.05f)
                                    scaleX = s
                                    scaleY = s
                                }
                                SlideTransitionStyle.SOFT_DRIFT -> {
                                    translationY = (p - 1f) * heightPx * 0.28f
                                    alpha = clampedP.coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
            ) {
                content(currentItem)
            }
        }

        // Visual Transition Accent Overlay (synchronized with top-to-bottom progress)
        if (isTransitioning && config.accentEffect != SlideVisualAccent.NONE) {
            val seamY = heightPx * clampedP
            val fadeAlpha = (1f - kotlin.math.abs(clampedP * 2f - 1f)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = fadeAlpha }
            ) {
                when (config.accentEffect) {
                    SlideVisualAccent.GLOW_SCANLINE -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .graphicsLayer { translationY = (seamY - 3f).coerceIn(0f, heightPx) }
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            palette.accentColor.copy(alpha = 0.9f),
                                            Color.White.copy(alpha = 0.95f),
                                            palette.accentColor.copy(alpha = 0.9f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }
                    SlideVisualAccent.SHADOW_VEIL -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .graphicsLayer { translationY = (seamY - 24f).coerceIn(0f, heightPx) }
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color(0x99000000),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }
                    SlideVisualAccent.AURORA_RIPPLE -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .graphicsLayer { translationY = (seamY - 55f).coerceIn(-40f, heightPx) }
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            palette.accentColor.copy(alpha = 0.28f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }
                    SlideVisualAccent.NONE -> {}
                }
            }
        }
    }
}

/**
 * Full-Screen Sequential Vertical Flow Dashboard.
 * Displays Clock, News, Photo, and optional panels full-screen one by one,
 * flowing from top to bottom on a configurable timer and transition animation.
 */
@Composable
fun FullScreenFlowDashboard(
    enabledSlides: List<DashboardSlideType>,
    transitionConfig: SlideTransitionConfig,
    currentTime: String,
    currentDateJp: String,
    currentEraJp: String,
    lastUpdatedTime: String,
    weatherState: WeatherUiState,
    aiContentState: AiContentUiState,
    tasks: List<Task>,
    photos: List<PhotoItem>,
    currentPhotoIndex: Int,
    photoScaleMode: String,
    apiKeyWarning: Boolean,
    selectedRegion: RegionConfig,
    palette: ThemePalette,
    updateState: AppUpdateState,
    isCompactPhoneLandscape: Boolean,
    googlePhotosAlbums: List<GooglePhotosAlbum> = emptyList(),
    onOpenGooglePhotos: () -> Unit = {},
    onToggleAutoFlow: () -> Unit,
    onSelectPhotoIndex: (Int) -> Unit,
    onNextPhoto: () -> Unit,
    onPrevPhoto: () -> Unit,
    onAddPhotos: (List<Uri>) -> Unit,
    onTogglePhotoScaleMode: () -> Unit,
    onAddTask: (String) -> Unit,
    onToggleTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onItemClicked: (String, String) -> Unit
) {
    val activeSlides = remember(enabledSlides) {
        enabledSlides.ifEmpty { listOf(DashboardSlideType.CLOCK) }
    }
    var currentSlideIndex by remember { mutableIntStateOf(0) }
    var isPhotoControlsHidden by remember { mutableStateOf(false) }

    // Keep index within bounds when user toggles slides in Settings
    LaunchedEffect(activeSlides) {
        if (currentSlideIndex >= activeSlides.size) {
            currentSlideIndex = 0
        }
    }

    val safeIndex = currentSlideIndex.coerceIn(0, activeSlides.lastIndex)
    val activeSlide = activeSlides[safeIndex]

    // Reset clean mode when leaving Photo slide
    LaunchedEffect(activeSlide) {
        if (activeSlide != DashboardSlideType.PHOTO) {
            isPhotoControlsHidden = false
        }
    }

    // Countdown progress (0f -> 1f) for the subtle flow progress indicator
    var slideElapsedMs by remember { mutableLongStateOf(0L) }
    val intervalMs = (transitionConfig.slideIntervalSeconds.coerceIn(4, 120)) * 1000L

    fun advanceSlide(step: Int) {
        if (activeSlides.size <= 1) return
        val nextIdx = (safeIndex + step + activeSlides.size) % activeSlides.size
        // When flowing onto PHOTO slide, cycle to the next photo for variety
        if (activeSlides[nextIdx] == DashboardSlideType.PHOTO && photos.size > 1) {
            onNextPhoto()
        }
        currentSlideIndex = nextIdx
        slideElapsedMs = 0L
    }

    // Auto-flow sequential timer loop
    LaunchedEffect(activeSlides, safeIndex, transitionConfig.autoFlowEnabled, intervalMs) {
        slideElapsedMs = 0L
        if (transitionConfig.autoFlowEnabled && activeSlides.size > 1) {
            val tickMs = 100L
            while (true) {
                delay(tickMs)
                slideElapsedMs += tickMs
                if (slideElapsedMs >= intervalMs) {
                    advanceSlide(1)
                    break
                }
            }
        }
    }

    val flowProgress = if (transitionConfig.autoFlowEnabled && activeSlides.size > 1) {
        (slideElapsedMs.toFloat() / intervalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var accumulatedVerticalDrag by remember { mutableFloatStateOf(0f) }
    var dragTriggered by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundColor)
            .pointerInput(activeSlides) {
                detectVerticalDragGestures(
                    onDragStart = {
                        accumulatedVerticalDrag = 0f
                        dragTriggered = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (!dragTriggered) {
                            accumulatedVerticalDrag += dragAmount
                            if (accumulatedVerticalDrag > 70f) {
                                dragTriggered = true
                                advanceSlide(1)
                            } else if (accumulatedVerticalDrag < -70f) {
                                dragTriggered = true
                                advanceSlide(-1)
                            }
                        }
                    },
                    onDragEnd = {
                        accumulatedVerticalDrag = 0f
                        dragTriggered = false
                    }
                )
            }
    ) {
        // Full-Screen Flowing Transition Stage (Top to Bottom)
        TopToBottomFlowStage(
            targetKey = activeSlide,
            config = transitionConfig,
            palette = palette,
            modifier = Modifier.fillMaxSize()
        ) { slide ->
            when (slide) {
                DashboardSlideType.CLOCK -> {
                    FullScreenClockSlide(
                        currentTime = currentTime,
                        currentDateJp = currentDateJp,
                        currentEraJp = currentEraJp,
                        lastUpdatedTime = lastUpdatedTime,
                        weatherState = weatherState,
                        selectedRegion = selectedRegion,
                        palette = palette,
                        updateState = updateState,
                        apiKeyWarning = apiKeyWarning,
                        isCompact = isCompactPhoneLandscape,
                        onRefresh = onRefresh,
                        onOpenSettings = onOpenSettings,
                        onOpenUpdateDialog = onOpenUpdateDialog
                    )
                }
                DashboardSlideType.NEWS -> {
                    FullScreenNewsSlide(
                        aiContentState = aiContentState,
                        selectedRegion = selectedRegion,
                        palette = palette,
                        isCompact = isCompactPhoneLandscape,
                        onRefresh = onRefresh,
                        onItemClicked = onItemClicked
                    )
                }
                DashboardSlideType.PHOTO -> {
                    FullScreenPhotoSlide(
                        photos = photos,
                        currentPhotoIndex = currentPhotoIndex,
                        photoScaleMode = photoScaleMode,
                        palette = palette,
                        isCompact = isCompactPhoneLandscape,
                        isCleanMode = isPhotoControlsHidden,
                        hasGooglePhotosLinked = googlePhotosAlbums.any { it.isEnabled },
                        onToggleCleanMode = { isPhotoControlsHidden = !isPhotoControlsHidden },
                        onNextPhoto = onNextPhoto,
                        onPrevPhoto = onPrevPhoto,
                        onSelectPhotoIndex = onSelectPhotoIndex,
                        onAddPhotos = onAddPhotos,
                        onOpenGooglePhotos = onOpenGooglePhotos,
                        onToggleScaleMode = onTogglePhotoScaleMode
                    )
                }
                DashboardSlideType.WEATHER -> {
                    FullScreenWeatherSlide(
                        weatherState = weatherState,
                        selectedRegion = selectedRegion,
                        lastUpdatedTime = lastUpdatedTime,
                        palette = palette,
                        isCompact = isCompactPhoneLandscape,
                        onRefresh = onRefresh
                    )
                }
                DashboardSlideType.TRENDS -> {
                    FullScreenTrendsSlide(
                        aiContentState = aiContentState,
                        palette = palette,
                        isCompact = isCompactPhoneLandscape,
                        onItemClicked = onItemClicked
                    )
                }
                DashboardSlideType.ANNIVERSARY -> {
                    FullScreenAnniversarySlide(
                        aiContentState = aiContentState,
                        currentDateJp = currentDateJp,
                        palette = palette,
                        isCompact = isCompactPhoneLandscape,
                        onItemClicked = onItemClicked
                    )
                }
                DashboardSlideType.CALENDAR_TASKS -> {
                    FullScreenCalendarTasksSlide(
                        tasks = tasks,
                        palette = palette,
                        isCompact = isCompactPhoneLandscape,
                        onAddTask = onAddTask,
                        onToggleTask = onToggleTask,
                        onDeleteTask = onDeleteTask
                    )
                }
            }
        }

        // Always-On Persistent Clock Overlay across ALL non-CLOCK slides (News, Photo, Weather, Trends, etc.)
        if (activeSlide != DashboardSlideType.CLOCK) {
            val clockParts = currentTime.split(":")
            val clockHm = if (clockParts.size >= 2) "${clockParts[0]}:${clockParts[1]}" else currentTime.ifEmpty { "--:--" }
            val clockSec = if (clockParts.size >= 3) clockParts[2] else ""
            val currentTemp = (weatherState as? WeatherUiState.Success)?.response?.current?.temperature
            val currentWeatherCode = (weatherState as? WeatherUiState.Success)?.response?.current?.weatherCode
            val isPhotoSlide = activeSlide == DashboardSlideType.PHOTO

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isPhotoSlide) Color(0xAA000000) else palette.containerColor.copy(alpha = 0.92f),
                border = BorderStroke(
                    1.dp,
                    if (isPhotoSlide) Color(0x3DFFFFFF) else palette.cardBorderColor
                ),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = if (isCompactPhoneLandscape) 10.dp else 14.dp,
                        end = if (isCompactPhoneLandscape) 42.dp else 56.dp
                    )
                    .testTag("always_on_clock_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentTemp != null && currentWeatherCode != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = getWeatherIconJp(currentWeatherCode),
                                contentDescription = null,
                                tint = getWeatherIconColorJp(currentWeatherCode),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${currentTemp.toInt()}°",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPhotoSlide) Color.White else palette.textColor
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(if (isPhotoSlide) Color(0x44FFFFFF) else palette.cardBorderColor)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = clockHm,
                            fontSize = if (isCompactPhoneLandscape) 20.sp else 24.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = if (isPhotoSlide) Color.White else palette.textColor
                        )
                        if (clockSec.isNotEmpty()) {
                            Text(
                                text = ":$clockSec",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = palette.accentColor,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }

                    if (currentDateJp.isNotBlank()) {
                        Text(
                            text = currentDateJp.substringAfter("年"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isPhotoSlide) Color(0xFFE0E0E0) else palette.secondaryTextColor
                        )
                    }
                }
            }
        }

        // Sleek Ambient Flow HUD Pill at Bottom Center (auto-hides if Photo clean mode is active)
        AnimatedVisibility(
            visible = !(activeSlide == DashboardSlideType.PHOTO && isPhotoControlsHidden),
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(250)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isCompactPhoneLandscape) 8.dp else 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = palette.containerColor.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, palette.cardBorderColor.copy(alpha = 0.85f)),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("fullscreen_flow_hud")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Slide Chips / Quick Jump
                        activeSlides.forEachIndexed { idx, slideType ->
                            val isSelected = idx == safeIndex
                            Surface(
                                onClick = {
                                    currentSlideIndex = idx
                                    slideElapsedMs = 0L
                                },
                                shape = RoundedCornerShape(100.dp),
                                color = if (isSelected) palette.accentColor else Color.Transparent,
                                modifier = Modifier.height(28.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = if (isSelected) 10.dp else 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = slideType.icon(),
                                        contentDescription = slideType.title,
                                        tint = if (isSelected) Color.Black else palette.secondaryTextColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    if (isSelected) {
                                        Text(
                                            text = slideType.title,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black
                                        )
                                    }
                                }
                            }
                        }

                        if (activeSlides.size > 1) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(palette.cardBorderColor)
                            )

                            // Previous / Next Slide buttons
                            IconButton(
                                onClick = { advanceSlide(-1) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "前の画面",
                                    tint = palette.textColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = onToggleAutoFlow,
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(palette.buttonColor, CircleShape)
                                    .testTag("toggle_autoflow_button")
                            ) {
                                Icon(
                                    imageVector = if (transitionConfig.autoFlowEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (transitionConfig.autoFlowEnabled) "自動切替を一時停止" else "自動切替を再開",
                                    tint = palette.accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            IconButton(
                                onClick = { advanceSlide(1) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "次の画面",
                                    tint = palette.textColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(palette.cardBorderColor)
                        )

                        // Quick Refresh Button
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.size(28.dp).testTag("hud_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "情報更新",
                                tint = palette.textColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Quick Settings Button
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(28.dp)
                                .background(palette.buttonColor, CircleShape)
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "設定",
                                tint = palette.accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Thin auto-flow countdown bar
                    if (transitionConfig.autoFlowEnabled && activeSlides.size > 1) {
                        Box(
                            modifier = Modifier
                                .width(180.dp)
                                .height(2.5.dp)
                                .padding(bottom = 1.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .background(palette.cardBorderColor.copy(alpha = 0.5f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(flowProgress)
                                    .background(palette.accentColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 1. FULL-SCREEN CLOCK SLIDE
// =========================================================================
@Composable
fun FullScreenClockSlide(
    currentTime: String,
    currentDateJp: String,
    currentEraJp: String,
    lastUpdatedTime: String,
    weatherState: WeatherUiState,
    selectedRegion: RegionConfig,
    palette: ThemePalette,
    updateState: AppUpdateState,
    apiKeyWarning: Boolean,
    isCompact: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val timeParts = currentTime.split(":")
    val hourMin = if (timeParts.size >= 2) "${timeParts[0]}:${timeParts[1]}" else currentTime.ifEmpty { "--:--" }
    val secondsStr = if (timeParts.size >= 3) timeParts[2] else ""

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        palette.accentColor.copy(alpha = 0.14f),
                        palette.containerColor,
                        palette.backgroundColor
                    ),
                    radius = 1200f
                )
            )
            .padding(
                start = if (isCompact) 44.dp else 58.dp,
                end = if (isCompact) 44.dp else 58.dp,
                top = if (isCompact) 14.dp else 24.dp,
                bottom = if (isCompact) 56.dp else 68.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = palette.containerColor.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, palette.cardBorderColor)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = "地域",
                                tint = palette.accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = selectedRegion.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textColor
                            )
                        }
                    }

                    BatteryStatusIndicator()
                    NetworkStatusIndicator(palette = palette)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (updateState.status == UpdateCheckStatus.UPDATE_AVAILABLE) {
                        Surface(
                            onClick = onOpenUpdateDialog,
                            shape = RoundedCornerShape(100.dp),
                            color = palette.accentColor
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdate,
                                    contentDescription = "アップデート",
                                    tint = Color.Black,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "v${updateState.latestVersion} 更新あり",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black
                                )
                            }
                        }
                    }

                    if (lastUpdatedTime.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = palette.containerColor.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, palette.cardBorderColor)
                        ) {
                            Text(
                                text = "更新: ${lastUpdatedTime.takeLast(8)}",
                                fontSize = 11.sp,
                                color = palette.secondaryTextColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Center Hero Digital Clock & Date
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = palette.accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, palette.accentColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = currentEraJp.ifEmpty { "スマートディスプレイ" },
                        fontSize = if (isCompact) 13.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentColor,
                        letterSpacing = 1.5.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = hourMin,
                        fontSize = if (isCompact) 76.sp else 112.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        color = palette.textColor,
                        letterSpacing = (-2).sp,
                        lineHeight = if (isCompact) 80.sp else 116.sp
                    )
                    if (secondsStr.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.itemBackgroundColor.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, palette.cardBorderColor),
                            modifier = Modifier.padding(bottom = if (isCompact) 12.dp else 18.dp)
                        ) {
                            Text(
                                text = secondsStr,
                                fontSize = if (isCompact) 26.sp else 36.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = currentDateJp.ifEmpty { "日付を取得中..." },
                    fontSize = if (isCompact) 20.sp else 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.secondaryTextColor,
                    letterSpacing = 1.sp
                )
            }

            // Bottom Weather Summary Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.containerColor.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, palette.cardBorderColor),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
            ) {
                when (weatherState) {
                    is WeatherUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = palette.accentColor,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("天気情報を取得中...", fontSize = 13.sp, color = palette.secondaryTextColor)
                        }
                    }
                    is WeatherUiState.Success -> {
                        val current = weatherState.response.current
                        if (current != null) {
                            val code = current.weatherCode
                            val desc = getWeatherDescriptionJp(code)
                            val icon = getWeatherIconJp(code)
                            val iconColor = getWeatherIconColorJp(code)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = if (isCompact) 10.dp else 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = desc,
                                        tint = iconColor,
                                        modifier = Modifier.size(if (isCompact) 36.dp else 44.dp)
                                    )
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "${current.temperature}°C",
                                                fontSize = if (isCompact) 24.sp else 30.sp,
                                                fontWeight = FontWeight.Black,
                                                color = palette.textColor
                                            )
                                            Text(
                                                text = desc,
                                                fontSize = if (isCompact) 14.sp else 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.accentColor,
                                                modifier = Modifier.padding(bottom = 3.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 16.dp else 28.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ClockWeatherMetric("湿度", "${current.humidity?.toInt() ?: "--"}%", palette)
                                    ClockWeatherMetric("体感", "${current.apparentTemperature ?: "--"}°C", palette)
                                    ClockWeatherMetric("風速", "${current.windSpeed ?: "--"}m/s", palette)
                                }
                            }
                        }
                    }
                    is WeatherUiState.Error -> {
                        Text(
                            text = weatherState.message,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockWeatherMetric(label: String, value: String, palette: ThemePalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 11.sp, color = palette.secondaryTextColor)
        Text(text = value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textColor)
    }
}

// =========================================================================
// 2. FULL-SCREEN NEWS SLIDE
// =========================================================================
@Composable
fun FullScreenNewsSlide(
    aiContentState: AiContentUiState,
    selectedRegion: RegionConfig,
    palette: ThemePalette,
    isCompact: Boolean,
    onRefresh: () -> Unit,
    onItemClicked: (String, String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.backgroundColor,
                        palette.containerColor,
                        palette.backgroundColor
                    )
                )
            )
            .padding(
                start = if (isCompact) 44.dp else 58.dp,
                end = if (isCompact) 44.dp else 58.dp,
                top = if (isCompact) 14.dp else 24.dp,
                bottom = if (isCompact) 58.dp else 72.dp
            )
    ) {
        when (aiContentState) {
            is AiContentUiState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = palette.accentColor)
                    Text("最新ニュースを取得中...", fontSize = 14.sp, color = palette.secondaryTextColor)
                }
            }
            is AiContentUiState.Error -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(aiContentState.message, color = MaterialTheme.colorScheme.error)
                    Button(onClick = onRefresh) { Text("再読み込み") }
                }
            }
            is AiContentUiState.Success -> {
                val newsList = aiContentState.content.news
                if (newsList.isEmpty()) {
                    Text(
                        text = "最新のニュースはありません",
                        color = palette.secondaryTextColor,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    return@Box
                }

                var featuredIndex by remember(newsList) { mutableIntStateOf(0) }
                LaunchedEffect(newsList) {
                    if (newsList.size > 1) {
                        while (true) {
                            delay(4500)
                            featuredIndex = (featuredIndex + 1) % newsList.size
                        }
                    }
                }

                val safeIdx = featuredIndex.coerceIn(0, newsList.lastIndex)
                val featured = newsList[safeIdx]

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header (right-padded to stay clear of the Always-On Clock Pill)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (isCompact) 196.dp else 248.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.accentColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Newspaper,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "NEWS FLASH",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.Black
                                    )
                                }
                            }
                            Text(
                                text = "最新ニュース・ヘッドライン (${selectedRegion.regionPrefix}・全国)",
                                fontSize = if (isCompact) 14.sp else 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textColor
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = palette.itemBackgroundColor,
                            border = BorderStroke(1.dp, palette.cardBorderColor)
                        ) {
                            Text(
                                text = "${safeIdx + 1} / ${newsList.size}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 2-Column Editorial News Layout
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Left: Big Featured Headline Card
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.containerColor),
                            border = BorderStroke(1.5.dp, palette.accentColor.copy(alpha = 0.55f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .clickable {
                                    onItemClicked(featured.title, featured.url ?: "${featured.category} ${featured.title}")
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(if (isCompact) 18.dp else 26.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = categoryBadgeColor(featured.category)
                                    ) {
                                        Text(
                                            text = featured.category,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }

                                    Text(
                                        text = featured.time,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.secondaryTextColor
                                    )
                                }

                                Text(
                                    text = featured.title,
                                    fontSize = if (isCompact) 20.sp else 27.sp,
                                    fontWeight = FontWeight.Black,
                                    lineHeight = if (isCompact) 28.sp else 37.sp,
                                    color = palette.textColor,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCode2,
                                            contentDescription = "QR",
                                            tint = palette.accentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "タップしてQRコードで詳細を読む",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.accentColor
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = {
                                                featuredIndex = if (safeIdx > 0) safeIdx - 1 else newsList.lastIndex
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(palette.buttonColor, CircleShape)
                                        ) {
                                            Icon(Icons.Default.ChevronLeft, contentDescription = "前へ", tint = palette.textColor)
                                        }
                                        IconButton(
                                            onClick = {
                                                featuredIndex = (safeIdx + 1) % newsList.size
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(palette.buttonColor, CircleShape)
                                        ) {
                                            Icon(Icons.Default.ChevronRight, contentDescription = "次へ", tint = palette.textColor)
                                        }
                                    }
                                }
                            }
                        }

                        // Right: All Headlines List
                        LazyColumn(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(newsList) { index, item ->
                                val isCurrent = index == safeIdx
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isCurrent) palette.accentColor.copy(alpha = 0.16f) else palette.itemBackgroundColor
                                    ),
                                    border = BorderStroke(
                                        width = if (isCurrent) 1.5.dp else 1.dp,
                                        color = if (isCurrent) palette.accentColor else palette.cardBorderColor
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isCurrent) {
                                                onItemClicked(item.title, item.url ?: "${item.category} ${item.title}")
                                            } else {
                                                featuredIndex = index
                                            }
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = categoryBadgeColor(item.category),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = item.category,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = item.time,
                                                fontSize = 10.5.sp,
                                                color = palette.secondaryTextColor
                                            )
                                        }
                                        Text(
                                            text = item.title,
                                            fontSize = 13.sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            color = palette.textColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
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

private fun categoryBadgeColor(category: String): Color {
    return when (category) {
        "テクノロジー", "IT" -> Color(0xFF0288D1)
        "スポーツ" -> Color(0xFF2E7D32)
        "社会" -> Color(0xFFEF6C00)
        "エンタメ" -> Color(0xFFC2185B)
        "経済" -> Color(0xFF5E35B1)
        else -> Color(0xFF455A64)
    }
}

// =========================================================================
// 3. FULL-SCREEN PHOTO SLIDE (Hardware-safe rendering, zero horizontal line artifacts)
// =========================================================================
@Composable
fun FullScreenPhotoSlide(
    photos: List<PhotoItem>,
    currentPhotoIndex: Int,
    photoScaleMode: String,
    palette: ThemePalette,
    isCompact: Boolean,
    isCleanMode: Boolean,
    hasGooglePhotosLinked: Boolean,
    onToggleCleanMode: () -> Unit,
    onNextPhoto: () -> Unit,
    onPrevPhoto: () -> Unit,
    onSelectPhotoIndex: (Int) -> Unit,
    onAddPhotos: (List<Uri>) -> Unit,
    onOpenGooglePhotos: () -> Unit,
    onToggleScaleMode: () -> Unit
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { GooglePhotosManager.getPhotoImageLoader(context) }
    val safeIdx = currentPhotoIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    val currentPhoto = photos.getOrNull(safeIdx)
    val contentScale = if (photoScaleMode == "fit") ContentScale.Fit else ContentScale.Crop

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddPhotos(uris)
        }
    }

    val dataSource: Any? = when {
        currentPhoto?.drawableResId != null -> currentPhoto.drawableResId
        currentPhoto != null && currentPhoto.uriString.isNotBlank() -> Uri.parse(currentPhoto.uriString)
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color(0xFF080A0F))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onToggleCleanMode() }
    ) {
        // Full-Screen Photo Canvas (uses ARGB_8888 + allowHardware(false) + nodpi to prevent horizontal line artifacts)
        if (dataSource != null) {
            val imageRequest = remember(dataSource) {
                ImageRequest.Builder(context)
                    .data(dataSource)
                    .size(1280, 800)
                    .allowHardware(false)
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                imageLoader = imageLoader,
                contentDescription = currentPhoto?.name ?: "フォトフレーム",
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            )
        } else {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.containerColor,
                border = BorderStroke(1.dp, palette.cardBorderColor),
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = palette.accentColor,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "表示する写真がまだありません",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textColor
                    )
                    Text(
                        text = "ご自身で追加した写真やGoogleフォトの共有アルバムのみが流れます。",
                        fontSize = 12.5.sp,
                        color = palette.secondaryTextColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenGooglePhotos,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1A73E8),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Googleフォト連携", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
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
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("写真を追加", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Top-Left Quick Actions (placed on TopStart so TopEnd stays dedicated to the Always-On Clock Pill)
        AnimatedVisibility(
            visible = !isCleanMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = if (isCompact) 42.dp else 56.dp,
                    top = if (isCompact) 10.dp else 14.dp
                )
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onToggleScaleMode,
                    shape = RoundedCornerShape(100.dp),
                    color = Color(0xAA000000),
                    border = BorderStroke(1.dp, Color(0x33FFFFFF))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (photoScaleMode == "fit") Icons.Default.FitScreen else Icons.Default.Fullscreen,
                            contentDescription = "表示比率切替",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (photoScaleMode == "fit") "全体表示" else "全画面",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                Button(
                    onClick = onOpenGooglePhotos,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasGooglePhotosLinked) Color(0xFF1A73E8) else Color(0xBB1C222D),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color(0xFF8AB4F8).copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(100.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("fullscreen_google_photos_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = "Googleフォト連携",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (hasGooglePhotosLinked) "Googleフォト同期中" else "Googleフォト連携",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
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
                    shape = RoundedCornerShape(100.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "写真を追加",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("写真を追加", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bottom Left Caption Pill (above Flow HUD)
        AnimatedVisibility(
            visible = !isCleanMode && currentPhoto != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 52.dp, bottom = 68.dp)
        ) {
            currentPhoto?.let { photo ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xAA000000),
                    border = BorderStroke(1.dp, Color(0x28FFFFFF))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (photo.isGooglePhoto) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = "Googleフォト",
                                    tint = Color(0xFF8AB4F8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = photo.name,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        if (photo.subtitle.isNotBlank()) {
                            Text(
                                text = photo.subtitle,
                                fontSize = 11.5.sp,
                                color = Color(0xFFE0E0E0)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Right Photo Prev/Next Pill
        AnimatedVisibility(
            visible = !isCleanMode && photos.size > 1,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 52.dp, bottom = 68.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = Color(0xAA000000),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onPrevPhoto, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "前の写真", tint = Color.White)
                    }
                    Text(
                        text = "${safeIdx + 1} / ${photos.size}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    IconButton(onClick = onNextPhoto, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.SkipNext, contentDescription = "次の写真", tint = Color.White)
                    }
                }
            }
        }
    }
}

// =========================================================================
// 4. OPTIONAL SELECTABLE FULL-SCREEN SLIDES (Weather, Trends, Anniversary, Calendar/Tasks)
// =========================================================================
@Composable
fun FullScreenWeatherSlide(
    weatherState: WeatherUiState,
    selectedRegion: RegionConfig,
    lastUpdatedTime: String,
    palette: ThemePalette,
    isCompact: Boolean,
    onRefresh: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundColor)
            .padding(
                start = if (isCompact) 44.dp else 58.dp,
                end = if (isCompact) 44.dp else 58.dp,
                top = if (isCompact) 14.dp else 24.dp,
                bottom = if (isCompact) 58.dp else 72.dp
            )
    ) {
        when (weatherState) {
            is WeatherUiState.Loading -> {
                CircularProgressIndicator(color = palette.accentColor, modifier = Modifier.align(Alignment.Center))
            }
            is WeatherUiState.Error -> {
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(weatherState.message, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onRefresh) { Text("再取得") }
                }
            }
            is WeatherUiState.Success -> {
                val current = weatherState.response.current
                val daily = weatherState.response.daily
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (isCompact) 196.dp else 248.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "☀️ ${selectedRegion.name} の天気予報",
                            fontSize = if (isCompact) 16.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textColor
                        )
                        Text(
                            text = "更新: $lastUpdatedTime",
                            fontSize = 11.5.sp,
                            color = palette.secondaryTextColor
                        )
                    }

                    if (current != null) {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.containerColor),
                            border = BorderStroke(1.dp, palette.cardBorderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(if (isCompact) 16.dp else 24.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    Icon(
                                        imageVector = getWeatherIconJp(current.weatherCode),
                                        contentDescription = getWeatherDescriptionJp(current.weatherCode),
                                        tint = getWeatherIconColorJp(current.weatherCode),
                                        modifier = Modifier.size(if (isCompact) 54.dp else 72.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "${current.temperature}°C",
                                            fontSize = if (isCompact) 36.sp else 48.sp,
                                            fontWeight = FontWeight.Black,
                                            color = palette.textColor
                                        )
                                        Text(
                                            text = getWeatherDescriptionJp(current.weatherCode),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.accentColor
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                    ClockWeatherMetric("湿度", "${current.humidity?.toInt() ?: "--"}%", palette)
                                    ClockWeatherMetric("体感温度", "${current.apparentTemperature ?: "--"}°C", palette)
                                    ClockWeatherMetric("風速", "${current.windSpeed ?: "--"}m/s", palette)
                                    ClockWeatherMetric("降水量", "${current.precipitation ?: 0.0}mm", palette)
                                }
                            }
                        }
                    }

                    // Weekly Daily Forecast Row
                    if (daily != null && !daily.time.isNullOrEmpty()) {
                        val daysCount = minOf(daily.time.size, 7)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (i in 0 until daysCount) {
                                val dateStr = daily.time[i].takeLast(5).replace("-", "/")
                                val wCode = daily.weatherCode?.getOrNull(i) ?: 3
                                val tMax = daily.tempMax?.getOrNull(i)
                                val tMin = daily.tempMin?.getOrNull(i)
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = palette.itemBackgroundColor),
                                    border = BorderStroke(1.dp, palette.cardBorderColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        Text(
                                            text = if (i == 0) "今日" else dateStr,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (i == 0) palette.accentColor else palette.textColor
                                        )
                                        Icon(
                                            imageVector = getWeatherIconJp(wCode),
                                            contentDescription = null,
                                            tint = getWeatherIconColorJp(wCode),
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Text(
                                            text = getWeatherDescriptionJp(wCode),
                                            fontSize = 10.5.sp,
                                            color = palette.secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "${tMax?.toInt() ?: "--"}°",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFF8A65)
                                            )
                                            Text(
                                                text = "${tMin?.toInt() ?: "--"}°",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF4FC3F7)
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

@Composable
fun FullScreenTrendsSlide(
    aiContentState: AiContentUiState,
    palette: ThemePalette,
    isCompact: Boolean,
    onItemClicked: (String, String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundColor)
            .padding(
                start = if (isCompact) 44.dp else 58.dp,
                end = if (isCompact) 44.dp else 58.dp,
                top = if (isCompact) 14.dp else 24.dp,
                bottom = if (isCompact) 58.dp else 72.dp
            )
    ) {
        when (aiContentState) {
            is AiContentUiState.Success -> {
                val trends = aiContentState.content.trends.take(6)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "🔥 X (旧Twitter) リアルタイム急上昇トレンド",
                        fontSize = if (isCompact) 16.sp else 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textColor,
                        modifier = Modifier.padding(end = if (isCompact) 196.dp else 248.dp)
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(trends) { index, item ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.containerColor),
                                border = BorderStroke(1.dp, palette.cardBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onItemClicked(item.keyword, item.keyword) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(
                                                when (index) {
                                                    0 -> Color(0xFFFFD700)
                                                    1 -> Color(0xFFC0C0C0)
                                                    2 -> Color(0xFFCD7F32)
                                                    else -> palette.buttonColor
                                                },
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            fontWeight = FontWeight.Black,
                                            color = if (index < 3) Color.Black else palette.textColor
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.keyword,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textColor
                                        )
                                        if (item.description.isNotBlank()) {
                                            Text(
                                                text = item.description,
                                                fontSize = 12.sp,
                                                color = palette.secondaryTextColor,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Default.QrCode,
                                        contentDescription = "QR",
                                        tint = palette.accentColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
            is AiContentUiState.Loading -> {
                CircularProgressIndicator(color = palette.accentColor, modifier = Modifier.align(Alignment.Center))
            }
            is AiContentUiState.Error -> {
                Text(aiContentState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
fun FullScreenAnniversarySlide(
    aiContentState: AiContentUiState,
    currentDateJp: String,
    palette: ThemePalette,
    isCompact: Boolean,
    onItemClicked: (String, String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundColor)
            .padding(
                start = if (isCompact) 44.dp else 58.dp,
                end = if (isCompact) 44.dp else 58.dp,
                top = if (isCompact) 14.dp else 24.dp,
                bottom = if (isCompact) 58.dp else 72.dp
            )
    ) {
        when (aiContentState) {
            is AiContentUiState.Success -> {
                val annivs = aiContentState.content.anniversaries.take(5)
                val birthdays = aiContentState.content.famousBirthdays.take(5)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "🎉 今日は何の日・記念日 ($currentDateJp)",
                        fontSize = if (isCompact) 16.sp else 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textColor,
                        modifier = Modifier.padding(end = if (isCompact) 196.dp else 248.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.containerColor),
                            border = BorderStroke(1.dp, palette.cardBorderColor),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            LazyColumn(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    Text("記念日トピックス", fontWeight = FontWeight.Bold, color = palette.accentColor, fontSize = 14.sp)
                                }
                                itemsIndexed(annivs) { idx, text ->
                                    val cleanTitle = text.substringBefore(":").substringBefore("：")
                                    Surface(
                                        onClick = { onItemClicked(cleanTitle, cleanTitle) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = palette.itemBackgroundColor,
                                        border = BorderStroke(1.dp, palette.cardBorderColor)
                                    ) {
                                        Text(
                                            text = "${idx + 1}. $text",
                                            fontSize = 12.5.sp,
                                            color = palette.textColor,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.containerColor),
                            border = BorderStroke(1.dp, palette.cardBorderColor),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            LazyColumn(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    Text("今日誕生日の有名人", fontWeight = FontWeight.Bold, color = Color(0xFFFFB74D), fontSize = 14.sp)
                                }
                                itemsIndexed(birthdays) { _, text ->
                                    val cleanName = text.substringBefore("(").substringBefore(":").trim()
                                    Surface(
                                        onClick = { onItemClicked(cleanName, cleanName) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = palette.itemBackgroundColor,
                                        border = BorderStroke(1.dp, palette.cardBorderColor)
                                    ) {
                                        Text(
                                            text = "🎂 $text",
                                            fontSize = 12.5.sp,
                                            color = palette.textColor,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is AiContentUiState.Loading -> {
                CircularProgressIndicator(color = palette.accentColor, modifier = Modifier.align(Alignment.Center))
            }
            is AiContentUiState.Error -> {
                Text(aiContentState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
fun FullScreenCalendarTasksSlide(
    tasks: List<Task>,
    palette: ThemePalette,
    isCompact: Boolean,
    onAddTask: (String) -> Unit,
    onToggleTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundColor)
            .padding(
                start = if (isCompact) 44.dp else 58.dp,
                end = if (isCompact) 44.dp else 58.dp,
                top = if (isCompact) 62.dp else 72.dp,
                bottom = if (isCompact) 58.dp else 72.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            CalendarWidget(palette = palette)
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            TaskChecklistWidget(
                tasks = tasks,
                palette = palette,
                onAddTask = onAddTask,
                onToggleTask = onToggleTask,
                onDeleteTask = onDeleteTask
            )
        }
    }
}
