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
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.firebase.findActivity
import com.example.data.model.AvatarCatalog
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarOption
import com.example.game.FaceScanAnalyzer
import com.example.game.FaceScanStep
import com.example.game.FaceScanUiState
import com.example.ui.components.CartoonAvatarView
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TacticalCrimson
import java.util.concurrent.Executors

private const val AVATAR_TAG = "AvatarCreatorScreen"

private enum class AvatarStage {
    CONSENT,
    SCAN,
    CUSTOMIZE,
}

private enum class AvatarCategory(val label: String) {
    FACE("Face"),
    SKIN("Skin"),
    HAIR("Hair"),
    EYES("Eyes"),
    GLASSES("Glasses"),
    BEARD("Beard"),
    OUTFIT("Outfit"),
}

@Composable
fun AvatarCreatorScreen(
    initialAvatar: AvatarConfig,
    isSaving: Boolean,
    onSaveAvatar: (AvatarConfig) -> Unit,
    onBack: () -> Unit,
) {
    var stageName by rememberSaveable {
        mutableStateOf(if (initialAvatar.configured) AvatarStage.CUSTOMIZE.name else AvatarStage.CONSENT.name)
    }
    var categoryName by rememberSaveable { mutableStateOf(AvatarCategory.FACE.name) }

    // Draft options saved across rotation via simple rememberSaveable strings
    var faceShape by rememberSaveable { mutableStateOf(initialAvatar.faceShape) }
    var skinTone by rememberSaveable { mutableStateOf(initialAvatar.skinTone) }
    var hairStyle by rememberSaveable { mutableStateOf(initialAvatar.hairStyle) }
    var hairColor by rememberSaveable { mutableStateOf(initialAvatar.hairColor) }
    var eyeStyle by rememberSaveable { mutableStateOf(initialAvatar.eyeStyle) }
    var eyeColor by rememberSaveable { mutableStateOf(initialAvatar.eyeColor) }
    var glasses by rememberSaveable { mutableStateOf(initialAvatar.glasses) }
    var beard by rememberSaveable { mutableStateOf(initialAvatar.beard) }
    var outfit by rememberSaveable { mutableStateOf(initialAvatar.outfit) }
    var outfitColor by rememberSaveable { mutableStateOf(initialAvatar.outfitColor) }

    val draft = AvatarConfig(
        configured = true,
        faceShape = faceShape,
        skinTone = skinTone,
        hairStyle = hairStyle,
        hairColor = hairColor,
        eyeStyle = eyeStyle,
        eyeColor = eyeColor,
        glasses = glasses,
        beard = beard,
        outfit = outfit,
        outfitColor = outfitColor,
    )

    val applyConfig: (AvatarConfig) -> Unit = { cfg ->
        faceShape = cfg.faceShape
        skinTone = cfg.skinTone
        hairStyle = cfg.hairStyle
        hairColor = cfg.hairColor
        eyeStyle = cfg.eyeStyle
        eyeColor = cfg.eyeColor
        glasses = cfg.glasses
        beard = cfg.beard
        outfit = cfg.outfit
        outfitColor = cfg.outfitColor
    }

    val stage = AvatarStage.entries.firstOrNull { it.name == stageName } ?: AvatarStage.CONSENT
    val category = AvatarCategory.entries.firstOrNull { it.name == categoryName } ?: AvatarCategory.FACE

    BackHandler {
        when (stage) {
            AvatarStage.SCAN -> stageName = if (initialAvatar.configured) AvatarStage.CUSTOMIZE.name else AvatarStage.CONSENT.name
            AvatarStage.CUSTOMIZE -> onBack()
            AvatarStage.CONSENT -> onBack()
        }
    }

    when (stage) {
        AvatarStage.CONSENT -> AvatarConsentStage(
            previewAvatar = draft,
            onAgreeScan = { stageName = AvatarStage.SCAN.name },
            onCreateManual = { stageName = AvatarStage.CUSTOMIZE.name },
            onBack = onBack,
        )
        AvatarStage.SCAN -> AvatarScanStage(
            onScanComplete = { generated ->
                applyConfig(generated)
                stageName = AvatarStage.CUSTOMIZE.name
            },
            onSwitchToManual = { stageName = AvatarStage.CUSTOMIZE.name },
            onBack = {
                stageName = if (initialAvatar.configured) AvatarStage.CUSTOMIZE.name else AvatarStage.CONSENT.name
            },
        )
        AvatarStage.CUSTOMIZE -> AvatarCustomizeStage(
            draft = draft,
            category = category,
            isSaving = isSaving,
            onSelectCategory = { categoryName = it.name },
            onUpdate = applyConfig,
            onRandomize = { applyConfig(AvatarConfig.random()) },
            onRescan = { stageName = AvatarStage.CONSENT.name },
            onSave = { onSaveAvatar(draft.copy(configured = true)) },
            onBack = onBack,
        )
    }
}

@Composable
private fun AvatarConsentStage(
    previewAvatar: AvatarConfig,
    onAgreeScan: () -> Unit,
    onCreateManual: () -> Unit,
    onBack: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val isWide = maxWidth >= 640.dp

        val previewPane: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(2.5.dp, OpticalCyan),
                    color = SlateCard,
                    modifier = Modifier.size(if (isWide) 180.dp else 156.dp),
                ) {
                    CartoonAvatarView(
                        config = previewAvatar,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.avatar_consent_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
            }
        }

        val infoAndActions: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.Face, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.avatar_consent_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.avatar_consent_privacy),
                                style = MaterialTheme.typography.bodySmall,
                                color = SafeEmerald,
                            )
                        }
                    }
                }

                Button(
                    onClick = onAgreeScan,
                    colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("avatar_agree_scan_button"),
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.avatar_agree_scan), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onCreateManual,
                    border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("avatar_create_manual_button"),
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = OpticalCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.avatar_create_manual), color = OpticalCyan, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .widthIn(max = if (isWide) 880.dp else 520.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("avatar_consent_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(stringResource(R.string.avatar_studio_title), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (isWide) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.weight(0.9f), contentAlignment = Alignment.Center) { previewPane() }
                    Box(modifier = Modifier.weight(1.1f)) { infoAndActions() }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    previewPane()
                    infoAndActions()
                }
            }
        }
    }
}

@Composable
private fun AvatarScanStage(
    onScanComplete: (AvatarConfig) -> Unit,
    onSwitchToManual: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (!granted && activity != null) {
            permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            permanentlyDenied = permanentlyDenied,
            onGrantClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettingsClick = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Log.w(AVATAR_TAG, "Unable to open app settings", e)
                }
            },
            onBackClick = onSwitchToManual,
        )
        return
    }

    var scanState by remember { mutableStateOf(FaceScanUiState()) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var detectorError by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var analysisUseCase by remember { mutableStateOf<ImageAnalysis?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        FaceScanAnalyzer(
            onStateChanged = { next ->
                scanState = next
                next.generatedAvatar?.let { onScanComplete(it) }
            },
            onError = { err -> detectorError = err },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            executor.shutdown()
        }
    }

    val displayRotation = view.display?.rotation ?: AndroidSurface.ROTATION_0

    val bindFrontCamera: (PreviewView) -> Unit = remember(lifecycleOwner, executor, analyzer) {
        { pv ->
            val rot = pv.display?.rotation ?: view.display?.rotation ?: AndroidSurface.ROTATION_0
            cameraError = null
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    if (!provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        cameraError = context.getString(R.string.avatar_scan_no_front_cam)
                        return@addListener
                    }
                    val preview = Preview.Builder()
                        .setTargetRotation(rot)
                        .build()
                        .also { it.surfaceProvider = pv.surfaceProvider }
                    val analysis = ImageAnalysis.Builder()
                        .setTargetRotation(rot)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { it.setAnalyzer(executor, analyzer) }
                    provider.unbindAll()
                    previewUseCase = preview
                    analysisUseCase = analysis
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (e: Exception) {
                    Log.e(AVATAR_TAG, "Front camera bind failed", e)
                    cameraError = e.localizedMessage ?: "Failed to open front camera."
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    LaunchedEffect(retryKey) {
        if (retryKey > 0) {
            previewViewRef?.let { bindFrontCamera(it) }
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (scanState.step.index.toFloat() + scanState.holdProgress) / 3f,
        label = "faceScanProgress",
    )

    val instructionText = when {
        !scanState.faceDetected -> stringResource(R.string.avatar_scan_no_face)
        scanState.hintMatchesTarget -> stringResource(R.string.avatar_scan_hold)
        scanState.step == FaceScanStep.FRONT -> stringResource(R.string.avatar_scan_front)
        scanState.step == FaceScanStep.LEFT -> stringResource(R.string.avatar_scan_left)
        scanState.step == FaceScanStep.RIGHT -> stringResource(R.string.avatar_scan_right)
        else -> stringResource(R.string.avatar_scan_hold)
    }

    val ringAccent = when {
        scanState.hintMatchesTarget -> SafeEmerald
        scanState.faceDetected -> OpticalCyan
        else -> AmberWarning
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
    ) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    previewViewRef = this
                    bindFrontCamera(this)
                }
            },
            update = { pv ->
                val rot = pv.display?.rotation ?: displayRotation
                previewUseCase?.targetRotation = rot
                analysisUseCase?.targetRotation = rot
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Face framing oval + 3-segment progress arc
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ovalH = minOf(size.width * 0.72f, size.height * 0.50f) * 1.18f
            val ovalW = ovalH * 0.76f
            val topLeft = Offset((size.width - ovalW) / 2f, (size.height - ovalH) / 2f - size.height * 0.03f)
            val ovalSize = Size(ovalW, ovalH)

            drawOval(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = topLeft,
                size = ovalSize,
                style = Stroke(width = 4f),
            )
            drawArc(
                color = ringAccent,
                startAngle = -90f,
                sweepAngle = (animatedProgress * 360f).coerceIn(0f, 360f),
                useCenter = false,
                topLeft = topLeft,
                size = ovalSize,
                style = Stroke(width = 10f, cap = StrokeCap.Round),
            )
        }

        // Top controls
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("avatar_scan_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                }

                // 3-step indicator pills
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(FaceScanStep.FRONT, FaceScanStep.LEFT, FaceScanStep.RIGHT).forEach { s ->
                            val done = scanState.step.index > s.index
                            val active = scanState.step == s
                            Text(
                                text = if (done) "✓ ${s.label}" else s.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    done -> SafeEmerald
                                    active -> OpticalCyan
                                    else -> Color.White.copy(alpha = 0.45f)
                                },
                                fontWeight = if (active || done) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onSwitchToManual,
                    modifier = Modifier.testTag("avatar_skip_to_manual_button"),
                ) {
                    Text("Manual", color = OpticalCyan)
                }
            }

            cameraError?.let { err ->
                HudStatusAlertBanner(
                    message = err,
                    accent = TacticalCrimson,
                    actionLabel = stringResource(R.string.avatar_create_manual),
                    onAction = onSwitchToManual,
                    testTag = "avatar_camera_error_banner",
                )
            }
            detectorError?.let { err ->
                HudStatusAlertBanner(
                    message = err,
                    accent = AmberWarning,
                    actionLabel = stringResource(R.string.retry),
                    onAction = {
                        detectorError = null
                        analyzer.reset()
                        retryKey++
                    },
                    testTag = "avatar_detector_error_banner",
                )
            }
        }

        // Bottom live guidance pill
        Surface(
            color = ObsidianVoid.copy(alpha = 0.85f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, ringAccent.copy(alpha = 0.8f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = instructionText,
                    style = MaterialTheme.typography.titleLarge,
                    color = ringAccent,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Processed strictly on this device • Frames discarded immediately",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AvatarCustomizeStage(
    draft: AvatarConfig,
    category: AvatarCategory,
    isSaving: Boolean,
    onSelectCategory: (AvatarCategory) -> Unit,
    onUpdate: (AvatarConfig) -> Unit,
    onRandomize: () -> Unit,
    onRescan: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val isLandscape = maxWidth >= 640.dp

        val previewColumn: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = SlateCard,
                    border = BorderStroke(3.dp, OpticalCyan),
                    modifier = Modifier
                        .size(if (isLandscape) 188.dp else 168.dp)
                        .aspectRatio(1f),
                ) {
                    CartoonAvatarView(
                        config = draft,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .testTag("avatar_studio_preview"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRescan,
                        border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("avatar_rescan_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.avatar_rescan), color = OpticalCyan)
                    }
                    OutlinedButton(
                        onClick = onRandomize,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("avatar_randomize_button"),
                    ) {
                        Icon(Icons.Filled.Casino, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.avatar_randomize), color = AmberWarning)
                    }
                }
            }
        }

        val editorColumn: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Category tab strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AvatarCategory.entries.forEach { cat ->
                        val selected = cat == category
                        Surface(
                            color = if (selected) OpticalCyan.copy(alpha = 0.2f) else SlateCard,
                            border = BorderStroke(1.dp, if (selected) OpticalCyan else SlateBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onSelectCategory(cat) }
                                .testTag("avatar_cat_${cat.name.lowercase()}"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = cat.label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) OpticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                // Active category options card
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateCard),
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (category) {
                            AvatarCategory.FACE -> {
                                OptionGroupLabel("FACE SHAPE")
                                OptionChipGrid(AvatarCatalog.faceShapes, draft.faceShape) {
                                    onUpdate(draft.copy(faceShape = it))
                                }
                            }
                            AvatarCategory.SKIN -> {
                                OptionGroupLabel("SKIN TONE")
                                ColorSwatchRow(AvatarCatalog.skinTones, draft.skinTone) {
                                    onUpdate(draft.copy(skinTone = it))
                                }
                            }
                            AvatarCategory.HAIR -> {
                                OptionGroupLabel("HAIR STYLE")
                                OptionChipGrid(AvatarCatalog.hairStyles, draft.hairStyle) {
                                    onUpdate(draft.copy(hairStyle = it))
                                }
                                OptionGroupLabel("HAIR COLOR")
                                ColorSwatchRow(AvatarCatalog.hairColors, draft.hairColor) {
                                    onUpdate(draft.copy(hairColor = it))
                                }
                            }
                            AvatarCategory.EYES -> {
                                OptionGroupLabel("EYE STYLE")
                                OptionChipGrid(AvatarCatalog.eyeStyles, draft.eyeStyle) {
                                    onUpdate(draft.copy(eyeStyle = it))
                                }
                                OptionGroupLabel("EYE COLOR")
                                ColorSwatchRow(AvatarCatalog.eyeColors, draft.eyeColor) {
                                    onUpdate(draft.copy(eyeColor = it))
                                }
                            }
                            AvatarCategory.GLASSES -> {
                                OptionGroupLabel("EYEWEAR & AR VISOR")
                                OptionChipGrid(AvatarCatalog.glassesOptions, draft.glasses) {
                                    onUpdate(draft.copy(glasses = it))
                                }
                            }
                            AvatarCategory.BEARD -> {
                                OptionGroupLabel("FACIAL HAIR")
                                OptionChipGrid(AvatarCatalog.beardOptions, draft.beard) {
                                    onUpdate(draft.copy(beard = it))
                                }
                            }
                            AvatarCategory.OUTFIT -> {
                                OptionGroupLabel("TACTICAL GEAR")
                                OptionChipGrid(AvatarCatalog.outfits, draft.outfit) {
                                    onUpdate(draft.copy(outfit = it))
                                }
                                OptionGroupLabel("ACCENT COLOR")
                                ColorSwatchRow(AvatarCatalog.outfitColors, draft.outfitColor) {
                                    onUpdate(draft.copy(outfitColor = it))
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("avatar_save_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isSaving) "Saving…" else stringResource(R.string.avatar_save), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("avatar_editor_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(
                    stringResource(R.string.avatar_studio_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    previewColumn(Modifier.weight(0.8f))
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        editorColumn(Modifier.fillMaxWidth().padding(bottom = 12.dp))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    previewColumn(Modifier.fillMaxWidth())
                    editorColumn(Modifier.fillMaxWidth().padding(bottom = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun OptionGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = OpticalCyan,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionChipGrid(
    options: List<AvatarOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val selected = option.id == selectedId
            Surface(
                color = if (selected) OpticalCyan.copy(alpha = 0.22f) else SlateElevated,
                border = BorderStroke(1.dp, if (selected) OpticalCyan else SlateBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onSelect(option.id) }
                    .testTag("avatar_opt_${option.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (selected) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OpticalCyan, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) OpticalCyan else MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(
    options: List<AvatarOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEach { option ->
            val selected = option.id == selectedId
            val color = option.swatch ?: OpticalCyan
            Surface(
                color = color,
                shape = CircleShape,
                border = BorderStroke(if (selected) 3.dp else 1.5.dp, if (selected) OpticalCyan else SlateBorder),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(option.id) }
                    .testTag("avatar_swatch_${option.id}"),
            ) {
                if (selected) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Check, contentDescription = option.label, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
