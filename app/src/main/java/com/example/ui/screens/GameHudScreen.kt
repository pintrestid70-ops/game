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
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.model.GameRoom
import com.example.data.model.GunConfig
import com.example.data.model.HitZone
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCatalog
import com.example.game.DamagePopup
import com.example.game.DetectedPoseTarget
import com.example.game.HitParticle
import com.example.game.ParticleFxEngine
import com.example.game.PoseCoordinateMapper
import com.example.game.PoseHitDetector
import com.example.game.WeaponAudioEngine
import com.example.ui.components.ProfileAvatarBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TacticalCrimson
import com.example.ui.viewmodel.GameMatchViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "GameHudScreen"

@Composable
fun GameHudScreen(
    isMultiplayer: Boolean,
    isBotMatch: Boolean = false,
    room: GameRoom?,
    profile: UserProfile,
    guns: Map<String, GunConfig>,
    settings: AppSettings,
    isOnline: Boolean,
    matchViewModel: GameMatchViewModel,
    onRetryNetwork: () -> Unit,
    onSelectGun: (String) -> Unit,
    onToggleSound: (Boolean) -> Unit = {},
    onToggleHaptics: (Boolean) -> Unit = {},
    onSetConnected: (GameRoom, Boolean) -> Unit,
    onReportMultiplayerShot: (
        damage: Int,
        hitNote: String,
        gunId: String,
        shotsDelta: Int,
        hitsDelta: Int,
        onError: (String) -> Unit,
    ) -> Unit,
    onFinishPractice: (kills: Int, deaths: Int, shots: Int, hits: Int, gunId: String, durationSec: Int) -> Unit,
    onFinishBot: (kills: Int, deaths: Int, botKills: Int, shots: Int, hits: Int, gunId: String, durationSec: Int) -> Unit = { _, _, _, _, _, _, _ -> },
    onFinishMultiplayer: (GameRoom) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val hudState by matchViewModel.state.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraPermissionRequested by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var cameraBindRetryKey by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        cameraPermissionRequested = true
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
        if (!hasCameraPermission && !cameraPermissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Refresh permission and handle true backgrounding vs rotation config change
    DisposableEffect(lifecycleOwner, room?.code, isMultiplayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted && !hasCameraPermission) {
                        hasCameraPermission = true
                        permanentlyDenied = false
                        cameraBindRetryKey++
                    }
                    matchViewModel.setAppBackgrounded(false)
                    if (isMultiplayer && room != null) {
                        onSetConnected(room, true)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    val isRotating = activity?.isChangingConfigurations == true
                    if (!isRotating) {
                        matchViewModel.setAppBackgrounded(true)
                        if (isMultiplayer && room != null) {
                            onSetConnected(room, false)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        onExit()
    }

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
                    Log.w(TAG, "Could not open app settings", e)
                    matchViewModel.setCameraError("Open Android Settings → Apps → Sightline AR → Permissions → Camera.")
                }
            },
            onBackClick = onExit,
        )
        return
    }

    val isHost = room?.hostUid == profile.id
    val sessionKey = when {
        isMultiplayer && room != null -> "mp_${room.code}_${room.startedAtMillis}"
        isBotMatch -> "bot_match"
        else -> "practice"
    }
    val matchDuration = when {
        isMultiplayer && room != null -> room.durationSec.toInt()
        isBotMatch -> 120
        else -> 180
    }

    LaunchedEffect(sessionKey, room?.startedAtMillis, matchDuration) {
        matchViewModel.ensureSession(
            sessionKey = sessionKey,
            isMultiplayer = isMultiplayer,
            isBotMatch = isBotMatch,
            defaultGunId = profile.selectedGun,
            guns = guns,
            matchDurationSec = matchDuration,
            startedAtMillis = room?.startedAtMillis ?: 0L,
            onTimeUp = when {
                isMultiplayer && room != null -> { { onFinishMultiplayer(room) } }
                isBotMatch -> {
                    {
                        val s = matchViewModel.state.value
                        onFinishBot(
                            s.localKills,
                            s.localDeaths,
                            s.localBotKills,
                            s.localShots,
                            s.localHits,
                            s.activeGunId,
                            s.elapsedSec,
                        )
                    }
                }
                else -> null
            },
        )
    }

    val activeGunId = hudState.activeGunId
    val activeGun = guns[activeGunId] ?: WeaponCatalog.defaults[activeGunId] ?: WeaponCatalog.defaults["pistol"]!!

    val displayMyHealth = when {
        isMultiplayer && room != null -> (if (isHost) room.hostHealth else room.guestHealth).toInt()
        isBotMatch -> hudState.localPlayerHealth
        else -> 100
    }
    val displayOppHealth = if (isMultiplayer && room != null) {
        (if (isHost) room.guestHealth else room.hostHealth).toInt()
    } else hudState.localTargetHealth
    val displayMyKills = if (isMultiplayer && room != null) {
        (if (isHost) room.hostKills else room.guestKills).toInt()
    } else hudState.localKills
    val displayOppKills = when {
        isMultiplayer && room != null -> (if (isHost) room.guestKills else room.hostKills).toInt()
        isBotMatch -> hudState.localBotKills
        else -> 0
    }
    val oppName = when {
        isMultiplayer && room != null -> (if (isHost) room.guestName else room.hostName).ifBlank { "Opponent" }
        isBotMatch -> "RECON-9 [BOT]"
        else -> "Target Practice"
    }
    val myAvatar = profile.avatarConfig
    val oppAvatar = when {
        isMultiplayer && room != null -> if (isHost) room.guestAvatarConfig else room.hostAvatarConfig
        isBotMatch -> com.example.data.model.AvatarConfig(
            configured = true,
            faceShape = "square",
            skinTone = "deep",
            hairStyle = "none",
            eyeStyle = "sharp",
            eyeColor = "amber",
            glasses = "visor",
            outfit = "phantom",
            outfitColor = "crimson",
        )
        else -> com.example.data.model.AvatarConfig()
    }

    // Transient per-view rendering resources (rebuilt safely on rotation without losing match state!)
    val audioEngine = remember { WeaponAudioEngine() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var analysisUseCase by remember { mutableStateOf<ImageAnalysis?>(null) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var currentPose by remember { mutableStateOf<DetectedPoseTarget?>(null) }
    var particles by remember { mutableStateOf<List<HitParticle>>(emptyList()) }
    var damagePopups by remember { mutableStateOf<List<DamagePopup>>(emptyList()) }

    val recoilOffset = remember { Animatable(0f) }
    val muzzleFlashAlpha = remember { Animatable(0f) }
    val hitMarkerAlpha = remember { Animatable(0f) }
    val damageVignetteAlpha = remember { Animatable(0f) }

    // Detect incoming multiplayer or bot damage -> red screen edge flash + vibration
    LaunchedEffect(displayMyHealth) {
        if ((isMultiplayer || isBotMatch) && matchViewModel.updateObservedPlayerHealth(displayMyHealth)) {
            triggerHaptic(context, settings.hapticsEnabled, 90L)
            audioEngine.playDamageTaken(settings.soundEnabled)
            damageVignetteAlpha.snapTo(0.85f)
            damageVignetteAlpha.animateTo(0f, tween(600))
        }
    }

    // Show opponent kill feed updates in multiplayer
    LaunchedEffect(room?.lastHitNote) {
        val note = room?.lastHitNote
        if (isMultiplayer && !note.isNullOrBlank() && note != "Match live!") {
            matchViewModel.showKillFeed(note, 2200L)
        }
    }

    // Multiplayer finish listener
    LaunchedEffect(room?.status) {
        if (isMultiplayer && room?.status == "finished" && matchViewModel.markMatchFinished()) {
            onFinishMultiplayer(room)
        }
    }

    // Keep live room time-up callback fresh across room updates
    LaunchedEffect(room?.startedAtMillis, room?.durationSec) {
        if (isMultiplayer && room != null) {
            matchViewModel.updateMultiplayerClock(room.startedAtMillis, room.durationSec.toInt()) {
                onFinishMultiplayer(room)
            }
        }
    }

    // Particle physics loop (smooth per display frame so droplets follow moving pose!)
    LaunchedEffect(Unit) {
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                val dt = if (lastFrameNs == 0L) 0.016f else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastFrameNs = frameNs
                val now = System.currentTimeMillis()
                if (particles.isNotEmpty()) {
                    particles = ParticleFxEngine.stepParticles(particles, dt, now, currentPose)
                }
                if (damagePopups.isNotEmpty()) {
                    damagePopups = damagePopups.filter { now - it.createdAtMs < it.lifetimeMs }
                }
            }
        }
    }

    val poseDetector = remember {
        PoseHitDetector(
            onPoseUpdated = { pose -> currentPose = pose },
            onFpsMeasured = { measured -> matchViewModel.setFps(measured) },
            onError = { err -> matchViewModel.setPoseError(err) },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            poseDetector.close()
            audioEngine.release()
            analysisExecutor.shutdown()
            cameraRef = null
        }
    }

    // Apply zoom to CameraX whenever zoomLevel or camera binding changes
    LaunchedEffect(hudState.zoomLevel, cameraRef) {
        val cam = cameraRef ?: return@LaunchedEffect
        try {
            cam.cameraControl.setZoomRatio(hudState.zoomLevel)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply camera zoom ratio ${hudState.zoomLevel}", e)
        }
    }

    fun startReload() {
        matchViewModel.startReload(activeGun) {
            audioEngine.playReload(settings.soundEnabled)
        }
    }

    fun fireShot() {
        if (hudState.isReloading || hudState.matchFinishedTriggered) return
        if (hudState.ammo <= 0) {
            audioEngine.playEmptyClick(settings.soundEnabled)
            startReload()
            return
        }
        val now = System.currentTimeMillis()
        if (!matchViewModel.tryConsumeShot(activeGun, now)) return

        audioEngine.playFire(activeGun.id, settings.soundEnabled)
        triggerHaptic(context, settings.hapticsEnabled, (activeGun.recoil * 4).toLong().coerceIn(20L, 70L))
        scope.launch {
            muzzleFlashAlpha.snapTo(0.85f)
            muzzleFlashAlpha.animateTo(0f, tween(85))
        }
        scope.launch {
            recoilOffset.snapTo(activeGun.recoil.toFloat() * 2.1f)
            recoilOffset.animateTo(0f, tween(130))
        }

        // Convert screen-space crosshair center + spread into post-rotation image space matching FILL_CENTER
        val spreadNorm = (activeGun.spread.toFloat() / 120f) / hudState.zoomLevel.coerceAtLeast(1f)
        val jitterX = (Random.nextFloat() - 0.5f) * spreadNorm * 0.45f
        val jitterY = (Random.nextFloat() - 0.5f) * spreadNorm * 0.45f
        val pose = currentPose
        val hitPt = if (pose != null && previewSize.width > 0 && previewSize.height > 0) {
            val viewX = previewSize.width * (0.5f + jitterX)
            val viewY = previewSize.height * (0.5f + jitterY)
            PoseCoordinateMapper.viewToImage(
                vx = viewX,
                vy = viewY,
                imgW = pose.sourceWidth,
                imgH = pose.sourceHeight,
                viewW = previewSize.width.toFloat(),
                viewH = previewSize.height.toFloat(),
            )
        } else {
            android.graphics.PointF((0.5f + jitterX).coerceIn(0f, 1f), (0.5f + jitterY).coerceIn(0f, 1f))
        }

        val eval = if (pose != null && (now - pose.timestampMs) < 900L) {
            pose.hitTest(hitPt.x, hitPt.y, spreadNorm)
        } else null

        if (eval != null) {
            val dealt = (activeGun.damage.toFloat() * eval.zone.multiplier).roundToInt().coerceAtLeast(1)
            val isHead = eval.zone == HitZone.HEAD
            val killed = matchViewModel.recordHit(isHead, dealt, isMultiplayer)
            audioEngine.playHitMarker(isHead, settings.soundEnabled)
            if (killed) {
                audioEngine.playKill(settings.soundEnabled)
            }

            val burst = ParticleFxEngine.spawnSplash(
                anchorLandmarkId = eval.anchorLandmarkId,
                hitX = eval.hitX,
                hitY = eval.hitY,
                anchorX = eval.anchorX,
                anchorY = eval.anchorY,
                isHeadshot = isHead,
                bloodEnabled = settings.bloodEffects,
            )
            particles = (particles + burst).takeLast(90)
            damagePopups = (damagePopups + ParticleFxEngine.spawnDamagePopup(
                damage = dealt,
                zoneLabel = eval.zone.label,
                isHeadshot = isHead,
                x = eval.hitX,
                y = eval.hitY,
            )).takeLast(8)

            scope.launch {
                hitMarkerAlpha.snapTo(1f)
                hitMarkerAlpha.animateTo(0f, tween(220))
            }

            if (isMultiplayer && room != null) {
                matchViewModel.setSyncError(null)
                onReportMultiplayerShot(
                    dealt,
                    "${profile.name} hit ${eval.zone.label} (-$dealt)",
                    activeGun.id,
                    1,
                    1,
                ) { errMsg ->
                    matchViewModel.setSyncError(errMsg)
                }
            }
        } else if (isMultiplayer && room != null) {
            if (matchViewModel.state.value.localShots % 3 == 0) {
                onReportMultiplayerShot(0, "", activeGun.id, 3, 0) { errMsg ->
                    matchViewModel.setSyncError(errMsg)
                }
            }
        }

        // Check updated ammo (state update is immediate on main thread)
        if (matchViewModel.state.value.ammo == 0) {
            startReload()
        }
    }

    val hoveredZone = remember(currentPose, activeGun, hudState.zoomLevel, previewSize) {
        val p = currentPose
        if (p != null && (System.currentTimeMillis() - p.timestampMs) < 900L) {
            val pt = if (previewSize.width > 0 && previewSize.height > 0) {
                PoseCoordinateMapper.viewToImage(
                    vx = previewSize.width / 2f,
                    vy = previewSize.height / 2f,
                    imgW = p.sourceWidth,
                    imgH = p.sourceHeight,
                    viewW = previewSize.width.toFloat(),
                    viewH = previewSize.height.toFloat(),
                )
            } else {
                android.graphics.PointF(0.5f, 0.5f)
            }
            p.hitTest(
                pt.x,
                pt.y,
                ((activeGun.spread.toFloat() / 120f) * settings.aimSensitivity.coerceIn(0.5f, 2.0f)) / hudState.zoomLevel.coerceAtLeast(1f),
            )?.zone
        } else null
    }
    val reticleColor = when (hoveredZone) {
        HitZone.HEAD -> TacticalCrimson
        HitZone.TORSO -> AmberWarning
        HitZone.LIMB -> SafeEmerald
        null -> OpticalCyan
    }

    val remainingSec = (hudState.matchDurationSec - hudState.elapsedSec).coerceAtLeast(0)
    val timerText = String.format(Locale.US, "%02d:%02d", remainingSec / 60, remainingSec % 60)
    val displayRotation = view.display?.rotation ?: AndroidSurface.ROTATION_0

    val triggerEndMatch: () -> Unit = {
        if (isBotMatch && matchViewModel.markMatchFinished()) {
            onFinishBot(
                hudState.localKills,
                hudState.localDeaths,
                hudState.localBotKills,
                hudState.localShots,
                hudState.localHits,
                activeGunId,
                hudState.elapsedSec,
            )
        } else if (!isMultiplayer && matchViewModel.markMatchFinished()) {
            onFinishPractice(
                hudState.localKills,
                0,
                hudState.localShots,
                hudState.localHits,
                activeGunId,
                hudState.elapsedSec,
            )
        } else if (isMultiplayer && room != null && matchViewModel.markMatchFinished()) {
            onFinishMultiplayer(room)
        } else {
            onExit()
        }
    }

    // Rebind CameraX cleanly whenever user taps Retry after a camera error
    val bindCamera: (PreviewView) -> Unit = remember(lifecycleOwner, analysisExecutor, poseDetector) {
        { previewView ->
            val rot = previewView.display?.rotation ?: view.display?.rotation ?: AndroidSurface.ROTATION_0
            matchViewModel.setCameraError(null)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        matchViewModel.setCameraError("No rear camera found on this device.")
                        return@addListener
                    }
                    val preview = Preview.Builder()
                        .setTargetRotation(rot)
                        .build()
                        .also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                    val analysis = ImageAnalysis.Builder()
                        .setTargetRotation(rot)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also {
                            it.setAnalyzer(analysisExecutor, poseDetector)
                        }
                    cameraProvider.unbindAll()
                    previewUseCase = preview
                    analysisUseCase = analysis
                    cameraRef = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "CameraX bind failed", e)
                    matchViewModel.setCameraError(e.localizedMessage ?: "Failed to start rear camera.")
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    LaunchedEffect(cameraBindRetryKey) {
        if (cameraBindRetryKey > 0) {
            previewViewRef?.let { bindCamera(it) }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .offset { IntOffset(0, -recoilOffset.value.roundToInt()) },
    ) {
        val isLandscape = maxWidth > maxHeight

        // 1. Full-screen CameraX Preview + dynamically updated targetRotation
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    previewViewRef = this
                    bindCamera(this)
                }
            },
            update = { pv ->
                val rot = pv.display?.rotation ?: displayRotation
                previewUseCase?.targetRotation = rot
                analysisUseCase?.targetRotation = rot
            },
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { previewSize = it },
        )

        // 2. ML Kit Pose Wireframe + Particle Splash + Dynamic Crosshair (mapped to FILL_CENTER!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pose = currentPose

            if (settings.skeletonOverlay && pose != null && (System.currentTimeMillis() - pose.timestampMs) < 900L) {
                for ((aId, bId) in PoseHitDetector.SKELETON_CONNECTIONS) {
                    val a = pose.landmarks[aId] ?: continue
                    val b = pose.landmarks[bId] ?: continue
                    val pa = PoseCoordinateMapper.imageToView(a.x, a.y, pose.sourceWidth, pose.sourceHeight, w, h)
                    val pb = PoseCoordinateMapper.imageToView(b.x, b.y, pose.sourceWidth, pose.sourceHeight, w, h)
                    drawLine(
                        color = OpticalCyan.copy(alpha = 0.5f),
                        start = Offset(pa.x, pa.y),
                        end = Offset(pb.x, pb.y),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round,
                    )
                }
                pose.headCenter?.let { hc ->
                    val ph = PoseCoordinateMapper.imageToView(hc.x, hc.y, pose.sourceWidth, pose.sourceHeight, w, h)
                    val scale = maxOf(w / pose.sourceWidth.coerceAtLeast(1f), h / pose.sourceHeight.coerceAtLeast(1f))
                    val headPx = (pose.headRadius * pose.sourceWidth * scale).coerceAtLeast(22f)
                    drawCircle(
                        color = TacticalCrimson.copy(alpha = 0.55f),
                        radius = headPx,
                        center = Offset(ph.x, ph.y),
                        style = Stroke(width = 3f),
                    )
                }
            }

            // Anchored blood / green spark droplets
            val nowMs = System.currentTimeMillis()
            val imgW = pose?.sourceWidth ?: w
            val imgH = pose?.sourceHeight ?: h
            for (p in particles) {
                val ageFrac = ((nowMs - p.createdAtMs).toFloat() / p.lifetimeMs.toFloat()).coerceIn(0f, 1f)
                val alpha = (1f - ageFrac * ageFrac).coerceIn(0f, 1f)
                val mapped = PoseCoordinateMapper.imageToView(
                    nx = p.lastAnchorX + p.offsetX,
                    ny = p.lastAnchorY + p.offsetY,
                    imgW = imgW,
                    imgH = imgH,
                    viewW = w,
                    viewH = h,
                )
                drawCircle(
                    color = p.color.copy(alpha = alpha),
                    radius = p.radiusDp * density * (1f - ageFrac * 0.35f),
                    center = Offset(mapped.x, mapped.y),
                )
            }

            // Muzzle flash bloom
            if (muzzleFlashAlpha.value > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = muzzleFlashAlpha.value), AmberWarning.copy(alpha = muzzleFlashAlpha.value * 0.5f), Color.Transparent),
                        center = Offset(w / 2f, h * 0.68f),
                        radius = minOf(w, h) * 0.28f,
                    ),
                    radius = minOf(w, h) * 0.28f,
                    center = Offset(w / 2f, h * 0.68f),
                )
            }

            // Dynamic Optical Crosshair
            val cx = w / 2f
            val cy = h / 2f
            val gap = (16f + activeGun.spread.toFloat() * 1.8f + recoilOffset.value * 1.2f)
            val len = 26f
            drawLine(reticleColor, Offset(cx - gap - len, cy), Offset(cx - gap, cy), strokeWidth = 4f, cap = StrokeCap.Round)
            drawLine(reticleColor, Offset(cx + gap, cy), Offset(cx + gap + len, cy), strokeWidth = 4f, cap = StrokeCap.Round)
            drawLine(reticleColor, Offset(cx, cy - gap - len), Offset(cx, cy - gap), strokeWidth = 4f, cap = StrokeCap.Round)
            drawLine(reticleColor, Offset(cx, cy + gap), Offset(cx, cy + gap + len), strokeWidth = 4f, cap = StrokeCap.Round)
            drawCircle(reticleColor, radius = 4f, center = Offset(cx, cy))

            // Hit Marker X flash
            if (hitMarkerAlpha.value > 0.01f) {
                val hmColor = if (hudState.lastHitWasHead) TacticalCrimson else Color.White
                val d1 = 12f
                val d2 = 30f
                val a = hitMarkerAlpha.value
                drawLine(hmColor.copy(alpha = a), Offset(cx - d2, cy - d2), Offset(cx - d1, cy - d1), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(hmColor.copy(alpha = a), Offset(cx + d2, cy - d2), Offset(cx + d1, cy - d1), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(hmColor.copy(alpha = a), Offset(cx - d2, cy + d2), Offset(cx - d1, cy + d1), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(hmColor.copy(alpha = a), Offset(cx + d2, cy + d2), Offset(cx + d1, cy + d1), strokeWidth = 5f, cap = StrokeCap.Round)
            }
        }

        // 3. Red Screen Edge Vignette when hit
        if (damageVignetteAlpha.value > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, TacticalCrimson.copy(alpha = damageVignetteAlpha.value)),
                            radius = 900f,
                        ),
                    ),
            )
        }

        // 4. Floating Damage Numbers (mapped to FILL_CENTER!)
        val pose = currentPose
        if (previewSize.width > 0 && previewSize.height > 0) {
            val imgW = pose?.sourceWidth ?: previewSize.width.toFloat()
            val imgH = pose?.sourceHeight ?: previewSize.height.toFloat()
            damagePopups.forEach { pop ->
                val age = (System.currentTimeMillis() - pop.createdAtMs).toFloat() / pop.lifetimeMs.toFloat()
                val pt = PoseCoordinateMapper.imageToView(pop.x, pop.y, imgW, imgH, previewSize.width.toFloat(), previewSize.height.toFloat())
                val yRise = (age * 60f).roundToInt()
                Box(
                    modifier = Modifier.offset {
                        IntOffset((pt.x - 40f).roundToInt(), (pt.y - 36f).roundToInt() - yRise)
                    },
                ) {
                    Text(
                        text = pop.text,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (pop.isHeadshot) TacticalCrimson else AmberWarning,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // 5. Status / Error Banners (No Camera, Pose Error, Offline, Sync Error)
        val bannerTopPadding = if (isLandscape) 64.dp else 128.dp
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 12.dp, end = 12.dp, top = bannerTopPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            hudState.cameraError?.let { err ->
                HudStatusAlertBanner(
                    message = err,
                    accent = TacticalCrimson,
                    actionLabel = stringResource(R.string.retry),
                    onAction = { cameraBindRetryKey++ },
                    testTag = "hud_camera_error_banner",
                )
            }
            if (!isOnline && isMultiplayer) {
                HudStatusAlertBanner(
                    message = stringResource(R.string.offline_banner),
                    accent = AmberWarning,
                    actionLabel = stringResource(R.string.retry),
                    onAction = onRetryNetwork,
                    testTag = "hud_offline_banner",
                )
            }
            hudState.syncError?.let { err ->
                HudStatusAlertBanner(
                    message = err,
                    accent = AmberWarning,
                    actionLabel = "Dismiss",
                    onAction = { matchViewModel.setSyncError(null) },
                    testTag = "hud_sync_error_banner",
                )
            }
            hudState.poseError?.let { err ->
                HudStatusAlertBanner(
                    message = "Pose tracker: $err",
                    accent = AmberWarning,
                    actionLabel = "Dismiss",
                    onAction = { matchViewModel.setPoseError(null) },
                    testTag = "hud_pose_error_banner",
                )
            }
        }

        // 6. Adaptive HUD Layout (Portrait vs Landscape!)
        if (isLandscape) {
            // --- LANDSCAPE TOP STRIP ---
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    IconButton(
                        onClick = { matchViewModel.setPaused(!hudState.isPaused) },
                        modifier = Modifier.testTag("hud_pause_button"),
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = "Pause Match", tint = AmberWarning)
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    IconButton(
                        onClick = triggerEndMatch,
                        modifier = Modifier.testTag("hud_end_match_button"),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "End Match", tint = TacticalCrimson)
                    }
                }

                ProfileAvatarBadge(
                    avatar = myAvatar,
                    photoUrl = profile.photo,
                    name = profile.name,
                    sizeDp = 34,
                    ringColor = SafeEmerald,
                )
                HudHealthBar(
                    label = if (isMultiplayer) "YOU" else "PRACTICE",
                    health = displayMyHealth,
                    color = SafeEmerald,
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    color = ObsidianVoid.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("$displayMyKills", style = MaterialTheme.typography.titleMedium, color = OpticalCyan)
                        Text(timerText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground)
                        if (isMultiplayer || isBotMatch) {
                            Text("$displayOppKills", style = MaterialTheme.typography.titleMedium, color = TacticalCrimson)
                        }
                    }
                }

                HudHealthBar(
                    label = oppName.uppercase(),
                    health = displayOppHealth,
                    color = TacticalCrimson,
                    modifier = Modifier.weight(1f),
                )
                if (isMultiplayer || isBotMatch) {
                    ProfileAvatarBadge(
                        avatar = oppAvatar,
                        photoUrl = "",
                        name = oppName,
                        sizeDp = 34,
                        ringColor = if (isBotMatch) AmberWarning else TacticalCrimson,
                    )
                }

                Surface(
                    color = ObsidianVoid.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Text(
                        text = "${hudState.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hudState.fps >= 25) SafeEmerald else AmberWarning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }

            // Lock zone & kill feed center-top in landscape
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                hoveredZone?.let { zone ->
                    Surface(
                        color = reticleColor.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, reticleColor),
                    ) {
                        Text(
                            text = "LOCK: ${zone.label} (${zone.multiplier}x)",
                            style = MaterialTheme.typography.labelSmall,
                            color = reticleColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                AnimatedVisibility(visible = hudState.killFeedMessage != null, enter = fadeIn(), exit = fadeOut()) {
                    hudState.killFeedMessage?.let { msg ->
                        Surface(
                            color = TacticalCrimson.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // --- LANDSCAPE LEFT RAIL (Ammo + Weapons) ---
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 12.dp, top = 66.dp, bottom = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
            ) {
                profile.ownedGuns.forEach { gunId ->
                    val selected = gunId == activeGunId
                    Surface(
                        color = if (selected) OpticalCyan.copy(alpha = 0.25f) else ObsidianVoid.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, if (selected) OpticalCyan else SlateBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable {
                                matchViewModel.selectGun(gunId, guns)
                                onSelectGun(gunId)
                            }
                            .testTag("hud_gun_$gunId"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = WeaponCatalog.shortLabel(gunId).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) OpticalCyan else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (hudState.ammo <= 2) TacticalCrimson else SlateBorder),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(activeGun.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                        Text(
                            text = "${hudState.ammo} / ${activeGun.magSize}",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (hudState.ammo <= 2) TacticalCrimson else MaterialTheme.colorScheme.onBackground,
                        )
                        if (hudState.isReloading) {
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { hudState.reloadProgress },
                                color = AmberWarning,
                                trackColor = SlateCard,
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        }
                    }
                }
            }

            // --- LANDSCAPE RIGHT RAIL (Zoom, Reload, FIRE) ---
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 14.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HudZoomButton(zoomLevel = hudState.zoomLevel, onClick = matchViewModel::cycleZoom)
                    HudReloadButton(onClick = ::startReload)
                }
                HudFireButton(onClick = ::fireShot, sizeDp = 82)
            }
        } else {
            // --- PORTRAIT TOP HUD BAR ---
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = ObsidianVoid.copy(alpha = 0.68f),
                            border = BorderStroke(1.dp, SlateBorder),
                        ) {
                            IconButton(
                                onClick = { matchViewModel.setPaused(!hudState.isPaused) },
                                modifier = Modifier.testTag("hud_pause_button"),
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = "Pause Match", tint = AmberWarning)
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = ObsidianVoid.copy(alpha = 0.68f),
                            border = BorderStroke(1.dp, SlateBorder),
                        ) {
                            IconButton(
                                onClick = triggerEndMatch,
                                modifier = Modifier.testTag("hud_end_match_button"),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "End Match", tint = TacticalCrimson)
                            }
                        }
                    }

                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("$displayMyKills", style = MaterialTheme.typography.titleLarge, color = OpticalCyan)
                            Text(timerText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground)
                            if (isMultiplayer || isBotMatch) {
                                Text("$displayOppKills", style = MaterialTheme.typography.titleLarge, color = TacticalCrimson)
                            }
                        }
                    }

                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                    ) {
                        Text(
                            text = "${hudState.fps} FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hudState.fps >= 25) SafeEmerald else AmberWarning,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatarBadge(
                        avatar = myAvatar,
                        photoUrl = profile.photo,
                        name = profile.name,
                        sizeDp = 34,
                        ringColor = SafeEmerald,
                    )
                    HudHealthBar(
                        label = if (isMultiplayer || isBotMatch) "YOU" else "MODE: PRACTICE",
                        health = displayMyHealth,
                        color = SafeEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    HudHealthBar(
                        label = oppName.uppercase(),
                        health = displayOppHealth,
                        color = TacticalCrimson,
                        modifier = Modifier.weight(1f),
                    )
                    if (isMultiplayer || isBotMatch) {
                        ProfileAvatarBadge(
                            avatar = oppAvatar,
                            photoUrl = "",
                            name = oppName,
                            sizeDp = 34,
                            ringColor = if (isBotMatch) AmberWarning else TacticalCrimson,
                        )
                    }
                }

                hoveredZone?.let { zone ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            color = reticleColor.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, reticleColor),
                        ) {
                            Text(
                                text = "LOCK: ${zone.label} (${zone.multiplier}x)",
                                style = MaterialTheme.typography.labelSmall,
                                color = reticleColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = hudState.killFeedMessage != null, enter = fadeIn(), exit = fadeOut()) {
                    hudState.killFeedMessage?.let { msg ->
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            Surface(
                                color = TacticalCrimson.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // --- PORTRAIT BOTTOM CONTROLS ---
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hudState.isReloading) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text("RELOADING…", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { hudState.reloadProgress },
                                color = AmberWarning,
                                trackColor = SlateCard,
                                modifier = Modifier
                                    .width(140.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    profile.ownedGuns.forEach { gunId ->
                        val selected = gunId == activeGunId
                        Surface(
                            color = if (selected) OpticalCyan.copy(alpha = 0.25f) else ObsidianVoid.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, if (selected) OpticalCyan else SlateBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    matchViewModel.selectGun(gunId, guns)
                                    onSelectGun(gunId)
                                }
                                .testTag("hud_gun_$gunId"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = WeaponCatalog.shortLabel(gunId).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) OpticalCyan else MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (hudState.ammo <= 2) TacticalCrimson else SlateBorder),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(activeGun.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                            Text(
                                text = "${hudState.ammo} / ${activeGun.magSize}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (hudState.ammo <= 2) TacticalCrimson else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        HudZoomButton(zoomLevel = hudState.zoomLevel, onClick = matchViewModel::cycleZoom)
                        HudReloadButton(onClick = ::startReload)
                        HudFireButton(onClick = ::fireShot, sizeDp = 84)
                    }
                }
            }
        }

        if (hudState.isPaused) {
            MatchPauseOverlay(
                isMultiplayer = isMultiplayer,
                soundEnabled = settings.soundEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                onToggleSound = onToggleSound,
                onToggleHaptics = onToggleHaptics,
                onResume = { matchViewModel.setPaused(false) },
                onEndMatch = {
                    matchViewModel.setPaused(false)
                    triggerEndMatch()
                },
            )
        }
    }
}
