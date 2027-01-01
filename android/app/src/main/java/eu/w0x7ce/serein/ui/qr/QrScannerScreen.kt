package eu.w0x7ce.serein.ui.qr

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.Manifest
import android.content.pm.PackageManager
import android.util.Size as AndroidSize
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerScreen(
    onCancel: () -> Unit,
    onDecoded: (String) -> Unit,
    onGalleryError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val strings = LocalSereinStrings.current
    val palette = LocalSereinPalette.current
    val view = LocalView.current

    // Keep system status bar icons crisp white while the dark full-screen scanner is visible.
    DisposableEffect(view, palette.isDark) {
        val activity = view.context.findActivity()
        val controller = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !palette.isDark
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchOn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var focusRingPoint by remember { mutableStateOf<Offset?>(null) }
    val handledOnce = remember { AtomicBoolean(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    QrCodeUtils.decodeFromUri(context, uri)
                }
                if (!decoded.isNullOrBlank()) {
                    if (handledOnce.compareAndSet(false, true)) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDecoded(decoded)
                    }
                } else {
                    onGalleryError(strings.qr.galleryError)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(focusRingPoint) {
        if (focusRingPoint != null) {
            delay(850L)
            focusRingPoint = null
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "qrScan")
    val beamProgress by infiniteTransition.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.94f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam"
    )
    val cornerBreath by infiniteTransition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val focusScale by animateFloatAsState(
        targetValue = if (focusRingPoint != null) 1f else 1.35f,
        animationSpec = tween(220),
        label = "focusScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07080B))
            .pointerInput(cameraRef, previewViewRef) {
                detectTapGestures { offset ->
                    val pv = previewViewRef ?: return@detectTapGestures
                    val cam = cameraRef ?: return@detectTapGestures
                    focusRingPoint = offset
                    runCatching {
                        val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(point)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cam.cameraControl.startFocusAndMetering(action)
                    }
                }
            }
            .pointerInput(cameraRef) {
                detectTransformGestures { _, _, gestureZoom, _ ->
                    val cam = cameraRef ?: return@detectTransformGestures
                    val zoomState = cam.cameraInfo.zoomState.value ?: return@detectTransformGestures
                    val maxZ = zoomState.maxZoomRatio.coerceAtMost(5f)
                    val minZ = zoomState.minZoomRatio
                    val next = (zoomRatio * gestureZoom).coerceIn(minZ, maxZ)
                    zoomRatio = next
                    cam.cameraControl.setZoomRatio(next)
                }
            }
    ) {
        if (hasPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                    }
                    previewViewRef = previewView
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        runCatching {
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val resolutionSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        AndroidSize(1280, 720),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()
                            val analysis = ImageAnalysis.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                try {
                                    if (!handledOnce.get()) {
                                        val result = QrCodeUtils.decodeFromImageProxy(imageProxy)
                                        if (!result.isNullOrBlank() && handledOnce.compareAndSet(false, true)) {
                                            previewView.post {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onDecoded(result)
                                            }
                                        }
                                    }
                                } finally {
                                    imageProxy.close()
                                }
                            }
                            provider.unbindAll()
                            cameraRef = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Crystal-clear offscreen-composited scrim cutout + animated scan beam + crisp corner brackets
            val accentColor = palette.accent
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                val boxSize = (size.minDimension * 0.68f).coerceAtMost(290.dp.toPx())
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f - 28.dp.toPx()
                val corner = 26.dp.toPx()
                val arm = 30.dp.toPx()
                val right = left + boxSize
                val bottom = top + boxSize

                // Frosted dark scrim with clean transparent window cutout
                drawRect(Color.Black.copy(alpha = 0.56f))
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(corner, corner),
                    blendMode = BlendMode.Clear
                )

                // Subtle hairline inner rim
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(left, top),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = 0.8.dp.toPx())
                )

                // Graceful animated scan beam inside viewfinder
                val beamInset = 18.dp.toPx()
                val beamY = top + beamInset + (boxSize - beamInset * 2f) * beamProgress
                val glowHeight = 32.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            accentColor.copy(alpha = 0.22f),
                            accentColor.copy(alpha = 0.04f)
                        ),
                        startY = beamY - glowHeight,
                        endY = beamY + 4.dp.toPx()
                    ),
                    topLeft = Offset(left + 14.dp.toPx(), beamY - glowHeight),
                    size = Size(boxSize - 28.dp.toPx(), glowHeight)
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.92f),
                            accentColor.copy(alpha = 0.95f),
                            Color.White.copy(alpha = 0.92f),
                            Color.Transparent
                        ),
                        startX = left + beamInset,
                        endX = right - beamInset
                    ),
                    start = Offset(left + beamInset, beamY),
                    end = Offset(right - beamInset, beamY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Breathing rounded corner brackets
                val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val c = Color.White.copy(alpha = cornerBreath)

                drawPath(Path().apply {
                    moveTo(left, top + arm); lineTo(left, top + corner)
                    quadraticTo(left, top, left + corner, top); lineTo(left + arm, top)
                }, c, style = stroke)
                drawPath(Path().apply {
                    moveTo(right - arm, top); lineTo(right - corner, top)
                    quadraticTo(right, top, right, top + corner); lineTo(right, top + arm)
                }, c, style = stroke)
                drawPath(Path().apply {
                    moveTo(left, bottom - arm); lineTo(left, bottom - corner)
                    quadraticTo(left, bottom, left + corner, bottom); lineTo(left + arm, bottom)
                }, c, style = stroke)
                drawPath(Path().apply {
                    moveTo(right - arm, bottom); lineTo(right - corner, bottom)
                    quadraticTo(right, bottom, right, bottom - corner); lineTo(right, bottom - arm)
                }, c, style = stroke)
            }

            // Tap-to-focus indicator ring
            focusRingPoint?.let { pt ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = 28.dp.toPx() * focusScale
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = r,
                        center = pt,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.35f),
                        radius = r * 0.2f,
                        center = pt
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    ScannerGlyphCamera(color = Color.White, size = 28.dp)
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = strings.qr.permissionTitle,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.qr.permissionBody,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, bottom = 22.dp)
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier.clickable { permissionLauncher.launch(Manifest.permission.CAMERA) }
                ) {
                    Text(
                        text = strings.qr.grantCamera,
                        color = Color(0xFF121316),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp)
                    )
                }
            }
        }

        // Refined Frosted Top Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                ScannerGlyphClose(color = Color.White, size = 15.dp)
            }

            Text(
                text = strings.qr.scannerTitle,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )

            AnimatedVisibility(
                visible = zoomRatio > 1.05f,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.46f)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f×", zoomRatio),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Bottom Frosted Hint Pill & Balanced Circular Action Deck
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 38.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.44f),
                border = androidx.compose.foundation.BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Text(
                    text = strings.qr.scannerHint,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScannerActionButton(
                    label = if (torchOn) strings.qr.torchOff else strings.qr.torchOn,
                    active = torchOn,
                    onClick = {
                        torchOn = !torchOn
                        cameraRef?.cameraControl?.enableTorch(torchOn)
                    }
                ) { color ->
                    ScannerGlyphTorch(color = color, size = 22.dp)
                }

                ScannerActionButton(
                    label = strings.qr.pickFromGallery,
                    active = false,
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) { color ->
                    ScannerGlyphGallery(color = color, size = 22.dp)
                }
            }
        }
    }
}

@Composable
private fun ScannerActionButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val bg = if (active) Color.White else Color.Black.copy(alpha = 0.44f)
    val fg = if (active) Color(0xFF121316) else Color.White
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(bg)
                .border(
                    width = 0.7.dp,
                    color = if (active) Color.White else Color.White.copy(alpha = 0.24f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            icon(fg)
        }
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ScannerGlyphClose(color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val s = 2.dp.toPx()
        drawLine(color, Offset(0f, 0f), Offset(this.size.width, this.size.height), s, StrokeCap.Round)
        drawLine(color, Offset(this.size.width, 0f), Offset(0f, this.size.height), s, StrokeCap.Round)
    }
}

@Composable
private fun ScannerGlyphTorch(color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.56f, h * 0.08f)
            lineTo(w * 0.22f, h * 0.54f)
            lineTo(w * 0.49f, h * 0.54f)
            lineTo(w * 0.42f, h * 0.92f)
            lineTo(w * 0.78f, h * 0.44f)
            lineTo(w * 0.51f, h * 0.44f)
            close()
        }
        drawPath(path, color = color, style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
}

@Composable
private fun ScannerGlyphGallery(color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.1f, h * 0.16f),
            size = Size(w * 0.8f, h * 0.68f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = s
        )
        drawCircle(color = color, radius = w * 0.08f, center = Offset(w * 0.34f, h * 0.38f))
        val mtn = Path().apply {
            moveTo(w * 0.16f, h * 0.76f)
            lineTo(w * 0.42f, h * 0.52f)
            lineTo(w * 0.58f, h * 0.66f)
            lineTo(w * 0.72f, h * 0.48f)
            lineTo(w * 0.86f, h * 0.76f)
        }
        drawPath(mtn, color = color, style = s)
    }
}

@Composable
private fun ScannerGlyphCamera(color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.1f, h * 0.28f),
            size = Size(w * 0.8f, h * 0.56f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = s
        )
        drawLine(color, Offset(w * 0.34f, h * 0.28f), Offset(w * 0.41f, h * 0.18f), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(w * 0.41f, h * 0.18f), Offset(w * 0.59f, h * 0.18f), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(w * 0.59f, h * 0.18f), Offset(w * 0.66f, h * 0.28f), 1.8.dp.toPx(), StrokeCap.Round)
        drawCircle(color = color, radius = w * 0.15f, center = Offset(w * 0.5f, h * 0.56f), style = s)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
