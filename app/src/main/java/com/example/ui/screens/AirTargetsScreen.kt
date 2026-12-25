package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.Surface as AndroidSurface
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firebase.findActivity
import com.example.data.model.AppSettings
import com.example.data.model.GunConfig
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCatalog
import com.example.game.AirProjectedTarget
import com.example.game.AirProjectionMath
import com.example.game.OrientationSensorTracker
import com.example.game.WeaponAudioEngine
import com.example.ui.components.drawAirExplosionFx
import com.example.ui.components.drawAirTargetSprite
import com.example.ui.components.drawOffscreenArrow
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TacticalCrimson
import com.example.ui.viewmodel.AirTargetsViewModel
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val AIR_TAG = "AirTargetsScreen"

@Composable
fun AirTargetsScreen(
    profile: UserProfile,
    guns: Map<String, GunConfig>,
    settings: AppSettings,
    airViewModel: AirTargetsViewModel,
    onSelectGun: (String) -> Unit,
    onToggleSound: (Boolean) -> Unit = {},
    onToggleHaptics: (Boolean) -> Unit = {},
    onFinish: (score: Int, wave: Int, destroyed: Int, shots: Int, hits: Int, gunId: String, durationSec: Int) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val state by airViewModel.state.collectAsStateWithLifecycle()
    val sensorTracker = remember(context) { OrientationSensorTracker(context) }
    val orientation by sensorTracker.orientation.collectAsStateWithLifecycle()
    val audioEngine = remember { WeaponAudioEngine() }

    DisposableEffect(Unit) {
        onDispose { audioEngine.release() }
    }

    // Camera permission flow (matches GameHudScreen)
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var cameraBindRetryKey by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
        if (!granted) {
            val showRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: true
            permanentlyDenied = !showRationale
        } else {
            permanentlyDenied = false
            cameraBindRetryKey++
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Start sensor tracker & handle lifecycle pause/resume vs rotation
    DisposableEffect(lifecycleOwner) {
        sensorTracker.start()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    sensorTracker.start()
                    airViewModel.setAppBackgrounded(false)
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted && !hasCameraPermission) {
                        hasCameraPermission = true
                        permanentlyDenied = false
                        cameraBindRetryKey++
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    sensorTracker.stop()
                    val isRotating = activity?.isChangingConfigurations == true
                    if (!isRotating) {
                        airViewModel.setAppBackgrounded(true)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            sensorTracker.stop()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler { onExit() }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            permanentlyDenied = permanentlyDenied,
            onGrantClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettingsClick = {
                try {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Log.w(AIR_TAG, "Could not open app settings", e)
                    airViewModel.setCameraError("Open Android Settings → Apps → Sightline AR → Permissions → Camera.")
                }
            },
            onBackClick = onExit,
        )
        return
    }

    val activeGunId = profile.selectedGun.ifBlank { "pistol" }
    val activeGun = guns[activeGunId] ?: WeaponCatalog.defaults["pistol"]!!

    LaunchedEffect(activeGun.id) {
        airViewModel.startSessionIfNeeded(activeGun, durationSec = 150, baseAzimuthDeg = orientation.azimuthDeg)
        airViewModel.syncEquippedGun(activeGun)
    }

    // Smooth 60 FPS frame ticker driving air target flight & explosions
    var animTimeSec by remember { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize(1080, 1920)) }
    val aspect = if (viewportSize.height > 0) viewportSize.width.toFloat() / viewportSize.height.toFloat() else 0.56f
    val (fovH, fovV) = AirProjectionMath.computeFov(aspect, state.zoomLevel)

    LaunchedEffect(state.sessionActive, state.matchEnded) {
        if (!state.sessionActive || state.matchEnded) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    animTimeSec += dt
                    airViewModel.stepSimulation(dt, System.currentTimeMillis(), orientation.azimuthDeg)
                }
                lastNs = ns
            }
        }
    }

    // Auto-finish when timer reaches 0
    var finishedDispatched by remember { mutableStateOf(false) }
    LaunchedEffect(state.matchEnded) {
        if (state.matchEnded && !finishedDispatched) {
            finishedDispatched = true
            onFinish(
                state.score,
                state.wave,
                state.targetsDestroyed,
                state.shots,
                state.hits,
                activeGun.id,
                (state.matchDurationSec - state.timeRemainingSec).coerceAtLeast(1),
            )
        }
    }

    // CameraX Preview binding (NO ImageAnalysis — keeps Air Mode silky smooth on mid-range phones!)
    var previewCamera by remember { mutableStateOf<Camera?>(null) }
    var previewRef by remember { mutableStateOf<Preview?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val displayRotation = view.display?.rotation ?: sensorTracker.currentDisplayRotation()

    LaunchedEffect(displayRotation) {
        previewRef?.targetRotation = displayRotation
    }
    LaunchedEffect(state.zoomLevel, previewCamera) {
        previewCamera?.cameraControl?.setZoomRatio(state.zoomLevel.coerceIn(1f, 3f))
    }

    DisposableEffect(lifecycleOwner, previewViewRef, cameraBindRetryKey) {
        val pv = previewViewRef ?: return@DisposableEffect onDispose { }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    airViewModel.setCameraError(context.getString(R.string.air_sky_fallback))
                    return@addListener
                }
                val preview = Preview.Builder()
                    .setTargetRotation(displayRotation)
                    .build()
                    .also { it.surfaceProvider = pv.surfaceProvider }
                previewRef = preview
                provider.unbindAll()
                previewCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                )
                airViewModel.setCameraError(null)
            } catch (e: Exception) {
                Log.e(AIR_TAG, "Air mode camera bind failed", e)
                airViewModel.setCameraError(context.getString(R.string.air_sky_fallback))
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
                future.get().unbindAll()
            } catch (e: Exception) {
                Log.w(AIR_TAG, "Camera unbind error", e)
            }
        }
    }

    val fireAction: () -> Unit = {
        val outcome = airViewModel.fireAtCenter(
            gun = activeGun,
            camAzDeg = orientation.azimuthDeg,
            camElDeg = orientation.elevationDeg,
            fovHDeg = fovH,
            fovVDeg = fovV,
        )
        when (outcome) {
            is AirTargetsViewModel.FireOutcome.Empty -> audioEngine.playEmptyClick(settings.soundEnabled)
            is AirTargetsViewModel.FireOutcome.Miss -> {
                audioEngine.playFire(outcome.gunId, settings.soundEnabled)
                triggerHaptic(context, settings.hapticsEnabled, 22L)
            }
            is AirTargetsViewModel.FireOutcome.Hit -> {
                audioEngine.playFire(outcome.gunId, settings.soundEnabled)
                audioEngine.playHitMarker(false, settings.soundEnabled)
                triggerHaptic(context, settings.hapticsEnabled, 32L)
            }
            is AirTargetsViewModel.FireOutcome.Destroyed -> {
                audioEngine.playFire(outcome.gunId, settings.soundEnabled)
                audioEngine.playExplosion(outcome.isHeavy, settings.soundEnabled)
                if (outcome.waveCleared) {
                    audioEngine.playWaveClear(settings.soundEnabled)
                }
                triggerHaptic(context, settings.hapticsEnabled, if (outcome.isHeavy) 120L else 75L)
            }
            AirTargetsViewModel.FireOutcome.Blocked -> Unit
        }
    }

    val projectedTargets = remember(state.targets, orientation.azimuthDeg, orientation.elevationDeg, fovH, fovV, state.zoomLevel) {
        state.targets.map { t ->
            val p = AirProjectionMath.project(t.azimuthDeg, t.elevationDeg, orientation.azimuthDeg, orientation.elevationDeg, fovH, fovV)
            val lockRadius = t.type.angularRadiusDeg * (1f + (state.zoomLevel - 1f) * 0.25f)
            AirProjectedTarget(target = t, point = p, isReticleLocked = p.inFront && p.angularDistDeg <= lockRadius)
        }
    }
    val lockedTarget = projectedTargets.firstOrNull { it.isReticleLocked }?.target
    val nowMs = System.currentTimeMillis()
    val hitMarkerActive = nowMs - state.lastHitMarkerMs < 220L

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .onSizeChanged { viewportSize = it }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    // Smooth drag-aim always helps devices without gyro or quick adjustments
                    sensorTracker.applyManualPan(
                        deltaAzDeg = -dragAmount.x * 0.14f * settings.aimSensitivity.coerceIn(0.5f, 2.0f) / state.zoomLevel,
                        deltaElDeg = dragAmount.y * 0.14f * settings.aimSensitivity.coerceIn(0.5f, 2.0f) / state.zoomLevel,
                    )
                }
            },
    ) {
        val isLandscape = maxWidth > maxHeight

        // Layer 1: CameraX preview OR tactical sky radar backdrop if camera unavailable
        if (state.cameraError == null) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0A192F), Color(0xFF102A43), Color(0xFF070B14)),
                        ),
                    ),
            )
        }

        // Layer 2: Sky horizon grid, Air Target sprites, Explosions, Reticle & Off-screen Arrows
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            // Subtle horizon line matching phone elevation
            val horizonPt = AirProjectionMath.project(orientation.azimuthDeg, 0f, orientation.azimuthDeg, orientation.elevationDeg, fovH, fovV)
            if (horizonPt.screenY in -0.2f..1.2f) {
                val hy = horizonPt.screenY * h
                drawLine(
                    color = OpticalCyan.copy(alpha = 0.22f),
                    start = Offset(0f, hy),
                    end = Offset(w, hy),
                    strokeWidth = 1.6f,
                )
            }

            // Draw on-screen air targets
            for (item in projectedTargets) {
                if (!item.point.isOnScreen) continue
                val tx = item.point.screenX * w
                val ty = item.point.screenY * h
                val distScale = (44f / item.target.distanceM.toFloat()).coerceIn(0.65f, 1.35f) *
                    (0.95f + (state.zoomLevel - 1f) * 0.28f)
                drawAirTargetSprite(
                    target = item.target,
                    center = Offset(tx, ty),
                    scale = distScale,
                    animTimeSec = animTimeSec,
                    isHitFlashing = nowMs < item.target.hitFlashUntilMs,
                    isLocked = item.isReticleLocked,
                )
            }

            // Draw off-screen directional arrows
            val padX = w * 0.08f
            val padTop = h * (if (isLandscape) 0.18f else 0.16f)
            val padBot = h * (if (isLandscape) 0.22f else 0.22f)
            for (item in projectedTargets) {
                if (item.point.isOnScreen) continue
                val angle = item.point.edgeAngleRad
                val rx = (w * 0.5f - padX).coerceAtLeast(60f)
                val ry = ((h - padTop - padBot) * 0.5f).coerceAtLeast(60f)
                val centerY = padTop + ry
                val ax = (cx + cos(angle) * rx).coerceIn(padX, w - padX)
                val ay = (centerY + sin(angle) * ry).coerceIn(padTop, h - padBot)
                drawOffscreenArrow(
                    edgeCenter = Offset(ax, ay),
                    angleRad = angle,
                    color = item.target.type.accentColor,
                    isHeavy = item.target.type.isHeavy,
                )
            }

            // Draw explosion shockwaves & hit sparks
            for (boom in state.explosions) {
                val p = AirProjectionMath.project(boom.azimuthDeg, boom.elevationDeg, orientation.azimuthDeg, orientation.elevationDeg, fovH, fovV)
                if (!p.inFront) continue
                drawAirExplosionFx(
                    explosion = boom,
                    center = Offset(p.screenX * w, p.screenY * h),
                    nowMs = nowMs,
                    baseRadiusPx = w.coerceAtMost(h) * 0.11f,
                )
            }

            // Center optical targeting reticle
            val reticleColor = when {
                hitMarkerActive && state.lastHitWasKill -> AmberWarning
                lockedTarget != null -> SafeEmerald
                else -> OpticalCyan
            }
            val retR = if (lockedTarget != null) 28f else 22f
            drawCircle(reticleColor.copy(alpha = 0.85f), radius = retR, center = Offset(cx, cy), style = Stroke(2.2f))
            drawLine(reticleColor, Offset(cx - retR - 14f, cy), Offset(cx - retR + 4f, cy), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawLine(reticleColor, Offset(cx + retR - 4f, cy), Offset(cx + retR + 14f, cy), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawLine(reticleColor, Offset(cx, cy - retR - 14f), Offset(cx, cy - retR + 4f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawLine(reticleColor, Offset(cx, cy + retR - 4f), Offset(cx, cy + retR + 14f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawCircle(reticleColor, radius = 3.2f, center = Offset(cx, cy))

            if (hitMarkerActive) {
                val m = 13f
                val g = 30f
                val hc = if (state.lastHitWasKill) TacticalCrimson else Color.White
                drawLine(hc, Offset(cx - g, cy - g), Offset(cx - m, cy - m), strokeWidth = 3.4f, cap = StrokeCap.Round)
                drawLine(hc, Offset(cx + g, cy - g), Offset(cx + m, cy - m), strokeWidth = 3.4f, cap = StrokeCap.Round)
                drawLine(hc, Offset(cx - g, cy + g), Offset(cx - m, cy + m), strokeWidth = 3.4f, cap = StrokeCap.Round)
                drawLine(hc, Offset(cx + g, cy + g), Offset(cx + m, cy + m), strokeWidth = 3.4f, cap = StrokeCap.Round)
            }
        }

        // Layer 3: Floating HP bars & exact HP numbers above EVERY visible air target
        val wPx = viewportSize.width.toFloat()
        val hPx = viewportSize.height.toFloat()
        if (wPx > 0f && hPx > 0f) {
            for (item in projectedTargets) {
                if (!item.point.isOnScreen) continue
                val t = item.target
                val distScale = (44f / t.distanceM.toFloat()).coerceIn(0.65f, 1.35f) *
                    (0.95f + (state.zoomLevel - 1f) * 0.28f)
                val tx = (item.point.screenX * wPx).roundToInt()
                val ty = (item.point.screenY * hPx - (52f * distScale)).roundToInt()
                val hpColor = when {
                    t.hpFraction > 0.6f -> SafeEmerald
                    t.hpFraction > 0.3f -> AmberWarning
                    else -> TacticalCrimson
                }
                Box(
                    modifier = Modifier.offset {
                        IntOffset((tx - 110).coerceIn(8, (wPx.toInt() - 228).coerceAtLeast(8)), ty.coerceIn(72, (hPx.toInt() - 160).coerceAtLeast(72)))
                    },
                ) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, if (item.isReticleLocked) SafeEmerald else t.type.accentColor.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = t.type.displayName.substringBefore(' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "${t.hp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hpColor,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            LinearProgressIndicator(
                                progress = { t.hpFraction },
                                color = hpColor,
                                trackColor = SlateCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }
            }

            // Floating score popups from explosions
            for (boom in state.explosions) {
                val p = AirProjectionMath.project(boom.azimuthDeg, boom.elevationDeg, orientation.azimuthDeg, orientation.elevationDeg, fovH, fovV)
                if (!p.inFront) continue
                val progress = ((nowMs - boom.createdAtMs).toFloat() / boom.lifetimeMs.toFloat()).coerceIn(0f, 1f)
                val px = (p.screenX * wPx - 56f).roundToInt()
                val py = (p.screenY * hPx - 32f - progress * 72f).roundToInt()
                Box(modifier = Modifier.offset { IntOffset(px.coerceAtLeast(8), py.coerceAtLeast(56)) }) {
                    Text(
                        text = boom.scorePopup,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = boom.color.copy(alpha = (1f - progress * 0.7f).coerceIn(0f, 1f)),
                    )
                }
            }
        }

        // Layer 4: Adaptive HUD Controls (Portrait + Landscape safe insets)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.76f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.7f)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                            Text(stringResource(R.string.air_wave_label, state.wave), style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                            Text("${state.targets.size} LEFT", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.76f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("SCORE", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                                Text("${state.score}", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("TIME", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                                val m = state.timeRemainingSec / 60
                                val sec = state.timeRemainingSec % 60
                                Text(
                                    String.format(Locale.US, "%d:%02d", m, sec),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (state.timeRemainingSec <= 15) TacticalCrimson else Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.76f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        IconButton(
                            onClick = { sensorTracker.recenterYaw() },
                            modifier = Modifier.testTag("air_recenter_button"),
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.air_recenter), tint = OpticalCyan)
                        }
                    }

                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.76f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        IconButton(
                            onClick = { airViewModel.setPaused(!state.isPaused) },
                            modifier = Modifier.testTag("air_pause_button"),
                        ) {
                            Icon(
                                if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (state.isPaused) "Resume" else "Pause",
                                tint = AmberWarning,
                            )
                        }
                    }

                    Surface(
                        color = TacticalCrimson.copy(alpha = 0.85f),
                        shape = CircleShape,
                    ) {
                        IconButton(
                            onClick = {
                                if (!finishedDispatched && state.shots > 0) {
                                    finishedDispatched = true
                                    onFinish(
                                        state.score,
                                        state.wave,
                                        state.targetsDestroyed,
                                        state.shots,
                                        state.hits,
                                        activeGun.id,
                                        (state.matchDurationSec - state.timeRemainingSec).coerceAtLeast(1),
                                    )
                                } else {
                                    onExit()
                                }
                            },
                            modifier = Modifier.testTag("air_exit_button"),
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Finish Air Mode", tint = Color.White)
                        }
                    }
                }

                // Sky compass strip with live target blips
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cw = size.width
                        val ch = size.height
                        drawLine(OpticalCyan.copy(alpha = 0.65f), Offset(cw / 2f, 0f), Offset(cw / 2f, ch), strokeWidth = 2f)
                        for (t in state.targets) {
                            val rel = AirProjectionMath.wrapAngle180(t.azimuthDeg - orientation.azimuthDeg)
                            val bx = (0.5f + rel / 180f * 0.48f).coerceIn(0.03f, 0.97f) * cw
                            drawCircle(
                                color = t.type.accentColor,
                                radius = if (t.type.isHeavy) 6.5f else 4.5f,
                                center = Offset(bx, ch / 2f),
                            )
                        }
                    }
                }

                if (!orientation.hasLiveSensor) {
                    HudStatusAlertBanner(
                        message = stringResource(R.string.air_sensor_fallback),
                        accent = AmberWarning,
                        actionLabel = null,
                        onAction = null,
                        testTag = "air_sensor_banner",
                    )
                }
                state.cameraError?.let { camErr ->
                    HudStatusAlertBanner(
                        message = camErr,
                        accent = OpticalCyan,
                        actionLabel = stringResource(R.string.retry),
                        onAction = { cameraBindRetryKey++ },
                        testTag = "air_camera_banner",
                    )
                }
            }

            // Center banners (Wave Incoming / Lock-on / Paused)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(
                    visible = state.waveBannerText != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, AmberWarning),
                    ) {
                        Text(
                            text = state.waveBannerText.orEmpty(),
                            style = MaterialTheme.typography.titleLarge,
                            color = AmberWarning,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                }
                if (lockedTarget != null && !state.isPaused) {
                    Surface(
                        color = SafeEmerald.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SafeEmerald),
                    ) {
                        Text(
                            text = "${stringResource(R.string.air_target_locked)}: ${lockedTarget.type.displayName} (${lockedTarget.hp}/${lockedTarget.maxHp} HP)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Bottom control dock (weapon switcher + ammo + Zoom / Reload / Fire)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = state.lastDamageNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = OpticalCyan,
                                maxLines = 1,
                            )
                            Text(
                                text = if (state.reloading) "RELOADING…" else "${activeGun.name.uppercase()} • ${state.ammo}/${state.maxAmmo}  •  KO ${state.targetsDestroyed}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (state.reloading) AmberWarning else Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.ownedGuns.forEach { gunId ->
                            val selected = gunId == activeGun.id
                            Surface(
                                color = if (selected) OpticalCyan.copy(alpha = 0.25f) else ObsidianVoid.copy(alpha = 0.68f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) OpticalCyan else SlateBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectGun(gunId) }
                                    .testTag("air_gun_chip_$gunId"),
                            ) {
                                Text(
                                    text = WeaponCatalog.shortLabel(gunId),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) OpticalCyan else Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudZoomButton(
                        zoomLevel = state.zoomLevel,
                        onClick = { airViewModel.cycleZoom() },
                    )
                    HudReloadButton(
                        onClick = {
                            airViewModel.reload(activeGun) {
                                audioEngine.playReload(settings.soundEnabled)
                            }
                        },
                    )
                    HudFireButton(
                        onClick = fireAction,
                        sizeDp = if (isLandscape) 76 else 84,
                    )
                }
            }
        }

        if (state.isPaused) {
            MatchPauseOverlay(
                isMultiplayer = false,
                soundEnabled = settings.soundEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                onToggleSound = onToggleSound,
                onToggleHaptics = onToggleHaptics,
                onResume = { airViewModel.setPaused(false) },
                onEndMatch = {
                    airViewModel.setPaused(false)
                    if (!finishedDispatched && state.shots > 0) {
                        finishedDispatched = true
                        onFinish(
                            state.score,
                            state.wave,
                            state.targetsDestroyed,
                            state.shots,
                            state.hits,
                            activeGun.id,
                            (state.matchDurationSec - state.timeRemainingSec).coerceAtLeast(1),
                        )
                    } else {
                        onExit()
                    }
                },
            )
        }
    }
}
