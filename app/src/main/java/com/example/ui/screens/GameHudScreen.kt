package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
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
import com.example.game.PoseHitDetector
import com.example.game.WeaponAudioEngine
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TacticalCrimson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun GameHudScreen(
    isMultiplayer: Boolean,
    room: GameRoom?,
    profile: UserProfile,
    guns: Map<String, GunConfig>,
    settings: AppSettings,
    onSelectGun: (String) -> Unit,
    onReportMultiplayerShot: (damage: Int, hitNote: String, gunId: String, shotsDelta: Int, hitsDelta: Int) -> Unit,
    onFinishPractice: (kills: Int, deaths: Int, shots: Int, hits: Int, gunId: String, durationSec: Int) -> Unit,
    onFinishMultiplayer: (GameRoom) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler {
        if (isMultiplayer && room != null) {
            onExit()
        } else {
            onExit()
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onGrantClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onBackClick = onExit,
        )
        return
    }

    val isHost = room?.hostUid == profile.id
    val audioEngine = remember { WeaponAudioEngine() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var activeGunId by remember(profile.selectedGun) { mutableStateOf(profile.selectedGun) }
    val activeGun = guns[activeGunId] ?: WeaponCatalog.defaults[activeGunId] ?: WeaponCatalog.defaults["pistol"]!!

    var ammo by remember(activeGunId) { mutableIntStateOf(activeGun.magSize.toInt()) }
    var isReloading by remember { mutableStateOf(false) }
    var reloadProgress by remember { mutableFloatStateOf(0f) }
    var lastShotMs by remember { mutableLongStateOf(0L) }
    var zoomLevel by remember { mutableFloatStateOf(1f) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }

    var currentPose by remember { mutableStateOf<DetectedPoseTarget?>(null) }
    var fps by remember { mutableIntStateOf(30) }
    var particles by remember { mutableStateOf<List<HitParticle>>(emptyList()) }
    var damagePopups by remember { mutableStateOf<List<DamagePopup>>(emptyList()) }

    // Combat stats
    var localTargetHealth by remember { mutableIntStateOf(100) }
    var localKills by remember { mutableIntStateOf(0) }
    var localShots by remember { mutableIntStateOf(0) }
    var localHits by remember { mutableIntStateOf(0) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var matchFinishedTriggered by remember { mutableStateOf(false) }

    val displayMyHealth = if (isMultiplayer && room != null) {
        (if (isHost) room.hostHealth else room.guestHealth).toInt()
    } else 100
    val displayOppHealth = if (isMultiplayer && room != null) {
        (if (isHost) room.guestHealth else room.hostHealth).toInt()
    } else localTargetHealth
    val displayMyKills = if (isMultiplayer && room != null) {
        (if (isHost) room.hostKills else room.guestKills).toInt()
    } else localKills
    val displayOppKills = if (isMultiplayer && room != null) {
        (if (isHost) room.guestKills else room.hostKills).toInt()
    } else 0
    val oppName = if (isMultiplayer && room != null) {
        (if (isHost) room.guestName else room.hostName).ifBlank { "Opponent" }
    } else "Target Bot"

    // Visual FX Animatables
    val recoilOffset = remember { Animatable(0f) }
    val muzzleFlashAlpha = remember { Animatable(0f) }
    val hitMarkerAlpha = remember { Animatable(0f) }
    val damageVignetteAlpha = remember { Animatable(0f) }
    var lastHitWasHead by remember { mutableStateOf(false) }
    var killFeedMessage by remember { mutableStateOf<String?>(null) }

    // Detect incoming multiplayer damage -> red screen edge flash + vibration
    var prevMyHealth by remember { mutableIntStateOf(displayMyHealth) }
    LaunchedEffect(displayMyHealth) {
        if (isMultiplayer && displayMyHealth < prevMyHealth) {
            triggerHaptic(context, settings.hapticsEnabled, 90L)
            audioEngine.playDamageTaken(settings.soundEnabled)
            damageVignetteAlpha.snapTo(0.85f)
            damageVignetteAlpha.animateTo(0f, tween(600))
        }
        prevMyHealth = displayMyHealth
    }

    // Show opponent kill feed updates in multiplayer
    LaunchedEffect(room?.lastHitNote) {
        val note = room?.lastHitNote
        if (isMultiplayer && !note.isNullOrBlank() && note != "Match live!") {
            killFeedMessage = note
            delay(2200L)
            if (killFeedMessage == note) killFeedMessage = null
        }
    }

    // Multiplayer finish listener
    LaunchedEffect(room?.status) {
        if (isMultiplayer && room?.status == "finished" && !matchFinishedTriggered) {
            matchFinishedTriggered = true
            onFinishMultiplayer(room)
        }
    }

    // Match timer
    val matchDuration = if (isMultiplayer && room != null) room.durationSec.toInt() else 180
    LaunchedEffect(isMultiplayer, room?.startedAtMillis) {
        while (!matchFinishedTriggered) {
            delay(1000L)
            if (isMultiplayer && room != null && room.startedAtMillis > 0L) {
                elapsedSec = ((System.currentTimeMillis() - room.startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
                if (elapsedSec >= matchDuration) {
                    matchFinishedTriggered = true
                    onFinishMultiplayer(room)
                }
            } else {
                elapsedSec++
            }
        }
    }

    // Particle physics loop (runs smoothly per display frame so droplets follow moving pose!)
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

    // Dispose audio & executor cleanly
    val poseDetector = remember {
        PoseHitDetector(
            onPoseUpdated = { pose -> currentPose = pose },
            onFpsMeasured = { measured -> fps = measured },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            poseDetector.close()
            audioEngine.release()
            analysisExecutor.shutdown()
        }
    }

    // Apply zoom to CameraX whenever zoomLevel changes
    LaunchedEffect(zoomLevel, cameraRef) {
        try {
            cameraRef?.cameraControl?.setZoomRatio(zoomLevel)
        } catch (_: Exception) {
        }
    }

    fun startReload() {
        if (isReloading || ammo >= activeGun.magSize.toInt()) return
        isReloading = true
        reloadProgress = 0f
        audioEngine.playReload(settings.soundEnabled)
        scope.launch {
            val steps = 20
            val stepDelay = (activeGun.reloadTimeMs / steps).coerceAtLeast(15L)
            for (i in 1..steps) {
                delay(stepDelay)
                reloadProgress = i.toFloat() / steps.toFloat()
            }
            ammo = activeGun.magSize.toInt()
            isReloading = false
            reloadProgress = 0f
        }
    }

    fun fireShot() {
        val now = System.currentTimeMillis()
        if (isReloading || now - lastShotMs < activeGun.fireRateMs) return
        if (ammo <= 0) {
            audioEngine.playEmptyClick(settings.soundEnabled)
            startReload()
            return
        }
        lastShotMs = now
        ammo--
        localShots++

        // Fire sound, recoil shake, muzzle flash, haptic kick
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

        // Crosshair hit detection against ML Kit Pose skeleton
        val spreadNorm = (activeGun.spread.toFloat() / 120f) / zoomLevel.coerceAtLeast(1f)
        val jitterX = (Random.nextFloat() - 0.5f) * spreadNorm * 0.45f
        val jitterY = (Random.nextFloat() - 0.5f) * spreadNorm * 0.45f
        val cx = (0.5f + jitterX).coerceIn(0f, 1f)
        val cy = (0.5f + jitterY).coerceIn(0f, 1f)

        val pose = currentPose
        val eval = if (pose != null && (now - pose.timestampMs) < 900L) {
            pose.hitTest(cx, cy, spreadNorm)
        } else null

        if (eval != null) {
            val dealt = (activeGun.damage.toFloat() * eval.zone.multiplier).roundToInt().coerceAtLeast(1)
            val isHead = eval.zone == HitZone.HEAD
            localHits++
            lastHitWasHead = isHead
            audioEngine.playHitMarker(isHead, settings.soundEnabled)

            // Spawn blood splash OR green optical sparks anchored to the hit body landmark!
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
                onReportMultiplayerShot(
                    dealt,
                    "${profile.name} hit ${eval.zone.label} (-$dealt)",
                    activeGun.id,
                    1,
                    1,
                )
            } else {
                val nextHp = (localTargetHealth - dealt).coerceAtLeast(0)
                if (nextHp <= 0) {
                    localKills++
                    localTargetHealth = 100
                    audioEngine.playKill(settings.soundEnabled)
                    killFeedMessage = if (isHead) "HEADSHOT ELIMINATION! ★" else "TARGET ELIMINATED"
                    scope.launch {
                        delay(1800L)
                        killFeedMessage = null
                    }
                } else {
                    localTargetHealth = nextHp
                }
            }
        } else {
            if (isMultiplayer && room != null) {
                // Batch miss reporting or lightweight sync on fire
                if (localShots % 3 == 0) {
                    onReportMultiplayerShot(0, "", activeGun.id, 3, 0)
                }
            }
        }

        if (ammo == 0) {
            startReload()
        }
    }

    // Live crosshair lock indicator color
    val hoveredZone = remember(currentPose, activeGun) {
        val p = currentPose
        if (p != null && (System.currentTimeMillis() - p.timestampMs) < 900L) {
            p.hitTest(0.5f, 0.5f, (activeGun.spread.toFloat() / 120f) / zoomLevel)?.zone
        } else null
    }
    val reticleColor = when (hoveredZone) {
        HitZone.HEAD -> TacticalCrimson
        HitZone.TORSO -> AmberWarning
        HitZone.LIMB -> SafeEmerald
        null -> OpticalCyan
    }

    val remainingSec = (matchDuration - elapsedSec).coerceAtLeast(0)
    val timerText = String.format("%02d:%02d", remainingSec / 60, remainingSec % 60)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .offset { IntOffset(0, -recoilOffset.value.roundToInt()) },
    ) {
        // 1. Full-screen CameraX Preview + off-main-thread ML Kit Analyzer
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also {
                                it.setAnalyzer(analysisExecutor, poseDetector)
                            }
                        cameraProvider.unbindAll()
                        cameraRef = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                    } catch (_: Exception) {
                        // Headless preview or camera unavailable
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. ML Kit Pose Wireframe + Blood/Spark Particle Layer + Dynamic Crosshair
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Optional pose tracking wireframe
            val pose = currentPose
            if (settings.skeletonOverlay && pose != null && (System.currentTimeMillis() - pose.timestampMs) < 900L) {
                for ((aId, bId) in PoseHitDetector.SKELETON_CONNECTIONS) {
                    val a = pose.landmarks[aId] ?: continue
                    val b = pose.landmarks[bId] ?: continue
                    drawLine(
                        color = OpticalCyan.copy(alpha = 0.45f),
                        start = Offset(a.x * w, a.y * h),
                        end = Offset(b.x * w, b.y * h),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round,
                    )
                }
                pose.headCenter?.let { hc ->
                    drawCircle(
                        color = TacticalCrimson.copy(alpha = 0.5f),
                        radius = (pose.headRadius * w).coerceAtLeast(24f),
                        center = Offset(hc.x * w, hc.y * h),
                        style = Stroke(width = 3f),
                    )
                }
            }

            // Anchored blood splash / green spark droplets following detected body point!
            val nowMs = System.currentTimeMillis()
            for (p in particles) {
                val ageFrac = ((nowMs - p.createdAtMs).toFloat() / p.lifetimeMs.toFloat()).coerceIn(0f, 1f)
                val alpha = (1f - ageFrac * ageFrac).coerceIn(0f, 1f)
                val px = (p.lastAnchorX + p.offsetX) * w
                val py = (p.lastAnchorY + p.offsetY) * h
                drawCircle(
                    color = p.color.copy(alpha = alpha),
                    radius = p.radiusDp * density * (1f - ageFrac * 0.35f),
                    center = Offset(px, py),
                )
            }

            // Muzzle flash center bloom
            if (muzzleFlashAlpha.value > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = muzzleFlashAlpha.value), AmberWarning.copy(alpha = muzzleFlashAlpha.value * 0.5f), Color.Transparent),
                        center = Offset(w / 2f, h * 0.68f),
                        radius = w * 0.24f,
                    ),
                    radius = w * 0.24f,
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
                val hmColor = if (lastHitWasHead) TacticalCrimson else Color.White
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

        // 4. Floating Damage Numbers
        damagePopups.forEach { pop ->
            val age = (System.currentTimeMillis() - pop.createdAtMs).toFloat() / pop.lifetimeMs.toFloat()
            val yRise = (age * 60f).roundToInt()
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(((pop.x - 0.5f) * 320f).roundToInt(), ((pop.y - 0.5f) * 320f).roundToInt() - 40 - yRise) },
            ) {
                Text(
                    text = pop.text,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (pop.isHeadshot) TacticalCrimson else AmberWarning,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // 5. Top HUD Bar (Health, Opponent, Timer, FPS, Exit)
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
                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    IconButton(
                        onClick = {
                            if (!isMultiplayer && !matchFinishedTriggered) {
                                matchFinishedTriggered = true
                                onFinishPractice(localKills, 0, localShots, localHits, activeGunId, elapsedSec)
                            } else if (isMultiplayer && room != null && !matchFinishedTriggered) {
                                matchFinishedTriggered = true
                                onFinishMultiplayer(room)
                            } else {
                                onExit()
                            }
                        },
                        modifier = Modifier.testTag("hud_end_match_button"),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "End Match", tint = TacticalCrimson)
                    }
                }

                // Match Score & Timer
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
                        if (isMultiplayer) {
                            Text("$displayOppKills", style = MaterialTheme.typography.titleLarge, color = TacticalCrimson)
                        }
                    }
                }

                // FPS telemetry pill
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Text(
                        text = "$fps FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (fps >= 25) SafeEmerald else AmberWarning,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Dual Health Bars (Target + Self)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HudHealthBar(
                    label = if (isMultiplayer) "YOU" else "MODE: PRACTICE",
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
            }

            // Lock zone pill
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

            // Kill feed banner
            AnimatedVisibility(visible = killFeedMessage != null, enter = fadeIn(), exit = fadeOut()) {
                killFeedMessage?.let { msg ->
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

        // 6. Bottom Controls (Weapon Switcher, Ammo/Reload, Zoom, Fire Button)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Reload progress bar
            if (isReloading) {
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
                            progress = { reloadProgress },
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

            // Owned Weapons Strip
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
                                activeGunId = gunId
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

            // Tactical Action Row: Ammo / Zoom / Reload / FIRE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Ammo Counter
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (ammo <= 2) TacticalCrimson else SlateBorder),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(activeGun.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                        Text(
                            text = "$ammo / ${activeGun.magSize}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (ammo <= 2) TacticalCrimson else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Zoom Toggle
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (zoomLevel > 1f) OpticalCyan else SlateBorder),
                        modifier = Modifier.size(54.dp),
                    ) {
                        IconButton(
                            onClick = {
                                zoomLevel = when (zoomLevel) {
                                    1f -> 2f
                                    2f -> 3f
                                    else -> 1f
                                }
                            },
                            modifier = Modifier.testTag("hud_zoom_button"),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom", tint = OpticalCyan, modifier = Modifier.size(18.dp))
                                Text("${zoomLevel.toInt()}x", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                            }
                        }
                    }

                    // Reload Button
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.8f)),
                        modifier = Modifier.size(54.dp),
                    ) {
                        IconButton(
                            onClick = { startReload() },
                            modifier = Modifier.testTag("hud_reload_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reload", tint = AmberWarning)
                        }
                    }

                    // Primary FIRE Trigger
                    Surface(
                        shape = CircleShape,
                        color = TacticalCrimson.copy(alpha = 0.9f),
                        border = BorderStroke(3.dp, Color.White.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .clickable { fireShot() }
                            .testTag("hud_fire_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.fire_label),
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudHealthBar(label: String, health: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ObsidianVoid.copy(alpha = 0.68f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text("$health HP", style = MaterialTheme.typography.labelSmall, color = color)
            }
            Spacer(modifier = Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { (health / 100f).coerceIn(0f, 1f) },
                color = color,
                trackColor = SlateCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun CameraPermissionGate(
    onGrantClick: () -> Unit,
    onBackClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = SlateCard,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "Camera", tint = OpticalCyan, modifier = Modifier.size(52.dp))
                Spacer(modifier = Modifier.height(14.dp))
                Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.camera_permission_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = onGrantClick,
                    colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("grant_camera_button"),
                ) {
                    Text(stringResource(R.string.grant_camera), style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.height(10.dp))
                IconButton(onClick = onBackClick, modifier = Modifier.testTag("camera_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun triggerHaptic(context: Context, enabled: Boolean, durationMs: Long) {
    if (!enabled) return
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(durationMs)
        }
    } catch (_: Exception) {
    }
}
