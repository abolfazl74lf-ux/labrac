package com.example.ui.calculators.ruler

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.MeasurementCanvasView
import com.example.ui.components.MeasurementMode
import com.example.ui.utils.ShareUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DigitalRulerScreen(
    onBack: () -> Unit,
    initialAutoMeasure: Boolean = false
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val xdpi = context.resources.displayMetrics.xdpi
    fun pxToMm(px: Float): Float = (px / xdpi) * 25.4f
    fun pxAreaToMm2(pxArea: Float): Float = pxArea * ((25.4f / xdpi) * (25.4f / xdpi))

    var selectedMode by remember { mutableStateOf(MeasurementMode.LINE) }
    var currentLengthMm by remember { mutableStateOf<Float?>(null) }
    var currentAreaMm2 by remember { mutableStateOf<Float?>(null) }
    var resetMaskTrigger by remember { mutableIntStateOf(0) }

    var backgroundImageBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val isImageLoaded = backgroundImageBitmap != null
    var canvasViewSize by remember { mutableStateOf(IntSize.Zero) }
    var customPixelsPerMm by remember { mutableStateOf<Float?>(null) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var pendingCalibrationPixelDistance by remember { mutableStateOf(0f) }
    var pendingCalibrationStart by remember { mutableStateOf<Offset?>(null) }
    var pendingCalibrationEnd by remember { mutableStateOf<Offset?>(null) }
    var scaleBarExclusionRect by remember { mutableStateOf<android.graphics.RectF?>(null) }
    var calibrationInputValue by remember { mutableStateOf("") }

    var isAxisLocked by remember { mutableStateOf(false) }
    var isShiftModifierActive by remember { mutableStateOf(false) }
    var imageRotation by remember { mutableFloatStateOf(0f) }
    var selectedUnit by remember { mutableStateOf("nm") }
    var zoomState by remember { mutableStateOf(ViewportZoomState()) }
    var zoomResetJob by remember { mutableStateOf<Job?>(null) }
    var measurementViewRef by remember { mutableStateOf<MeasurementCanvasView?>(null) }

    LaunchedEffect(backgroundImageBitmap, imageRotation) {
        zoomResetJob?.cancel()
        zoomState = ViewportZoomState()
    }

    fun resetZoomSmoothly() {
        val startState = zoomState
        if (startState.zoomScale <= RulerZoomTransform.MIN_ZOOM_SCALE + 0.001f && startState.panOffset == Offset.Zero) {
            zoomState = ViewportZoomState()
            return
        }
        zoomResetJob?.cancel()
        zoomResetJob = coroutineScope.launch {
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) {
                val t = value
                val interpZoom = startState.zoomScale + (RulerZoomTransform.MIN_ZOOM_SCALE - startState.zoomScale) * t
                val interpPan = Offset(
                    x = startState.panOffset.x * (1f - t),
                    y = startState.panOffset.y * (1f - t)
                )
                zoomState = ViewportZoomState(zoomScale = interpZoom, panOffset = interpPan)
            }
            zoomState = ViewportZoomState()
        }
    }

    // Particle detection and interactive tuning state
    var detectedParticles by remember { mutableStateOf<List<ParticleRecord>>(emptyList()) }
    var showParticleOverlay by remember { mutableStateOf(false) }
    var showParticleIds by remember { mutableStateOf(true) }
    var hasUserToggledShowIds by remember { mutableStateOf(false) }
    var particleLabelMode by remember { mutableStateOf(ParticleLabelMode.ID_ONLY) }
    var isAnalyzingParticles by remember { mutableStateOf(false) }
    var showParticleSummaryDialog by remember { mutableStateOf(false) }
    var showCalibrationRequiredDialog by remember { mutableStateOf(false) }
    var pendingCsvExport by remember { mutableStateOf("") }

    fun updateParticleLabelMode(mode: ParticleLabelMode, fromUser: Boolean = true) {
        particleLabelMode = mode
        showParticleIds = mode != ParticleLabelMode.NONE
        if (fromUser) {
            hasUserToggledShowIds = true
        }
    }

    var tuningParams by remember {
        mutableStateOf(
            ParticleDetectionParams(
                minRadiusPx = 6f,
                maxRadiusPx = 55f,
                darknessThreshold = 128,
                separationFactor = 0.50f,
                circularityThreshold = 0.55f,
                excludeEdges = true,
                detectBrightParticles = false
            )
        )
    }
    var isTuningPanelExpanded by remember { mutableStateOf(initialAutoMeasure) }
    var isTouchFixActive by remember { mutableStateOf(true) }
    var isLassoModeActive by remember { mutableStateOf(false) }
    val lassoScreenPoints = remember { mutableStateListOf<Offset>() }

    // Manual particle-by-particle logging state (ImageJ-style Line & Circle)
    var autoLogManualOnRelease by remember { mutableStateOf(false) }
    var draftLineStart by remember { mutableStateOf<Offset?>(null) }
    var draftLineEnd by remember { mutableStateOf<Offset?>(null) }
    var draftLineLengthPx by remember { mutableFloatStateOf(0f) }
    var draftCircleCenter by remember { mutableStateOf<Offset?>(null) }
    var draftCircleRadiusPx by remember { mutableFloatStateOf(0f) }
    var draftClearTrigger by remember { mutableIntStateOf(0) }

    // Organized dropdown menu state
    var showSetupMenu by remember { mutableStateOf(false) }
    var showManualMenu by remember { mutableStateOf(false) }
    var showAutoCvMenu by remember { mutableStateOf(false) }

    // Workspace persistence & non-destructive restoration state
    val lifecycleOwner = LocalLifecycleOwner.current
    var isRestoringWorkspace by remember { mutableStateOf(DigitalRulerWorkspaceStore.hasSavedProject(context)) }
    var workspaceReadyToSave by remember { mutableStateOf(false) }
    var userTriggeredTuningChange by remember { mutableIntStateOf(0) }
    var showCloseProjectDialog by remember { mutableStateOf(false) }

    fun recomputeDiameterForCalibration(p: ParticleRecord, ppu: Float): Float {
        if (ppu <= 0f) return p.diameterRealWorld
        return when (p.manualShapeType.uppercase(Locale.US)) {
            "LINE" -> {
                val s = p.lineStart
                val e = p.lineEnd
                if (s != null && e != null) {
                    hypot(e.x - s.x, e.y - s.y) / ppu
                } else {
                    (p.radiusPx * 2f) / ppu
                }
            }
            "CIRCLE" -> (p.radiusPx * 2f) / ppu
            else -> {
                val areaNm2 = p.areaPx.toDouble() / (ppu.toDouble() * ppu.toDouble())
                (2.0 * sqrt(areaNm2 / PI)).toFloat()
            }
        }
    }

    fun clearDraftShape() {
        draftLineStart = null
        draftLineEnd = null
        draftLineLengthPx = 0f
        draftCircleCenter = null
        draftCircleRadiusPx = 0f
        draftClearTrigger++
    }

    fun enterManualMode(mode: MeasurementMode) {
        val modeChanged = selectedMode != mode
        selectedMode = mode
        isTouchFixActive = false
        isLassoModeActive = false
        lassoScreenPoints.clear()
        if (modeChanged) {
            clearDraftShape()
        }
    }

    fun recordDraftLine(startBmp: Offset, endBmp: Offset) {
        val bmp = backgroundImageBitmap ?: return
        val ppu = customPixelsPerMm
        if (ppu == null || ppu <= 0f) {
            showCalibrationRequiredDialog = true
            return
        }
        val bmpW = bmp.width.toFloat()
        val bmpH = bmp.height.toFloat()
        val p1 = Offset(startBmp.x.coerceIn(0f, bmpW), startBmp.y.coerceIn(0f, bmpH))
        val p2 = Offset(endBmp.x.coerceIn(0f, bmpW), endBmp.y.coerceIn(0f, bmpH))
        val diameterPx = hypot(p2.x - p1.x, p2.y - p1.y)
        if (diameterPx < 0.5f) return

        val radiusPx = diameterPx / 2f
        val diameterRealWorld = diameterPx / ppu
        val areaPx = (PI * radiusPx * radiusPx).toFloat()
        val newId = (detectedParticles.maxOfOrNull { it.id } ?: 0) + 1
        val newRecord = ParticleRecord(
            id = newId,
            x = (p1.x + p2.x) / 2f,
            y = (p1.y + p2.y) / 2f,
            radiusPx = radiusPx,
            diameterRealWorld = diameterRealWorld,
            isManual = true,
            areaPx = areaPx,
            manualShapeType = "LINE",
            lineStart = p1,
            lineEnd = p2
        )
        detectedParticles = detectedParticles + newRecord
        showParticleOverlay = true
        clearDraftShape()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun recordDraftCircle(centerBmpRaw: Offset, radiusBmpPx: Float) {
        val bmp = backgroundImageBitmap ?: return
        val ppu = customPixelsPerMm
        if (ppu == null || ppu <= 0f) {
            showCalibrationRequiredDialog = true
            return
        }
        val bmpW = bmp.width.toFloat()
        val bmpH = bmp.height.toFloat()
        val centerBmp = Offset(centerBmpRaw.x.coerceIn(0f, bmpW), centerBmpRaw.y.coerceIn(0f, bmpH))
        val radiusPx = radiusBmpPx
        if (radiusPx < 0.5f) return

        val diameterRealWorld = (radiusPx * 2f) / ppu
        val areaPx = (PI * radiusPx * radiusPx).toFloat()
        val newId = (detectedParticles.maxOfOrNull { it.id } ?: 0) + 1
        val newRecord = ParticleRecord(
            id = newId,
            x = centerBmp.x,
            y = centerBmp.y,
            radiusPx = radiusPx,
            diameterRealWorld = diameterRealWorld,
            isManual = true,
            areaPx = areaPx,
            manualShapeType = "CIRCLE"
        )
        detectedParticles = detectedParticles + newRecord
        showParticleOverlay = true
        clearDraftShape()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun undoLastManualParticle() {
        val idx = detectedParticles.indexOfLast { it.isManual }
        if (idx >= 0) {
            val removed = detectedParticles[idx]
            detectedParticles = detectedParticles.filterIndexed { i, _ -> i != idx }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            Toast.makeText(context, "Removed #${removed.id}", Toast.LENGTH_SHORT).show()
        }
    }

    fun buildWorkspaceSnapshot(): RulerWorkspaceState {
        return RulerWorkspaceState(
            hasActiveImage = backgroundImageBitmap != null,
            imageFileName = DigitalRulerWorkspaceStore.ACTIVE_IMAGE_FILENAME,
            selectedModeName = selectedMode.name,
            imageRotation = imageRotation,
            customPixelsPerMm = customPixelsPerMm,
            selectedUnit = selectedUnit,
            isAxisLocked = isAxisLocked,
            isShiftModifierActive = isShiftModifierActive,
            showParticleOverlay = showParticleOverlay,
            isTuningPanelExpanded = isTuningPanelExpanded,
            isTouchFixActive = isTouchFixActive,
            isLassoModeActive = isLassoModeActive,
            showParticleIds = particleLabelMode != ParticleLabelMode.NONE,
            hasUserToggledShowIds = hasUserToggledShowIds,
            particleLabelModeName = particleLabelMode.name,
            scaleBarExclusionZone = scaleBarExclusionRect?.let { listOf(it.left, it.top, it.right, it.bottom) },
            tuningParams = tuningParams.toSaved(),
            detectedParticles = detectedParticles.map { it.toSaved() },
            autoLogManualOnRelease = autoLogManualOnRelease
        )
    }

    fun clearProjectWorkspace() {
        backgroundImageBitmap = null
        customPixelsPerMm = null
        detectedParticles = emptyList()
        showParticleOverlay = false
        isTuningPanelExpanded = false
        isTouchFixActive = true
        isLassoModeActive = false
        lassoScreenPoints.clear()
        clearDraftShape()
        autoLogManualOnRelease = false
        particleLabelMode = ParticleLabelMode.ID_ONLY
        showParticleIds = true
        hasUserToggledShowIds = false
        scaleBarExclusionRect = null
        pendingCalibrationStart = null
        pendingCalibrationEnd = null
        pendingCalibrationPixelDistance = 0f
        imageRotation = 0f
        zoomResetJob?.cancel()
        zoomState = ViewportZoomState()
        selectedMode = MeasurementMode.LINE
        selectedUnit = "nm"
        isAxisLocked = false
        isShiftModifierActive = false
        currentLengthMm = null
        currentAreaMm2 = null
        tuningParams = ParticleDetectionParams(
            minRadiusPx = 6f,
            maxRadiusPx = 55f,
            darknessThreshold = 128,
            separationFactor = 0.50f,
            circularityThreshold = 0.55f,
            excludeEdges = true,
            detectBrightParticles = false
        )
        showCloseProjectDialog = false
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            DigitalRulerWorkspaceStore.clearWorkspace(context)
        }
        Toast.makeText(context, "Project closed", Toast.LENGTH_SHORT).show()
    }

    fun loadSampleTemCluster() {
        val sampleBmp = ParticleAnalyzer.generateSampleTemBitmap()
        val otsu = ParticleAnalyzer.computeOtsuThreshold(sampleBmp)
        backgroundImageBitmap = sampleBmp
        customPixelsPerMm = 2.0f // 2 px per nm -> ~20-25 nm nanoparticles
        selectedUnit = "nm"
        scaleBarExclusionRect = null
        hasUserToggledShowIds = false
        particleLabelMode = ParticleLabelMode.ID_ONLY
        showParticleIds = true
        tuningParams = tuningParams.copy(
            minRadiusPx = 6f,
            maxRadiusPx = 50f,
            darknessThreshold = otsu,
            separationFactor = 0.50f,
            circularityThreshold = 0.55f,
            excludeEdges = true,
            detectBrightParticles = false,
            exclusionZones = emptyList()
        )
        showParticleOverlay = true
        isTuningPanelExpanded = true
        isTouchFixActive = true
        userTriggeredTuningChange++
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            DigitalRulerWorkspaceStore.saveWorkingImage(context, sampleBmp)
        }
    }

    // Restore saved project on open; only load sample cluster if no saved project exists
    LaunchedEffect(Unit) {
        var restored = false
        val saved = DigitalRulerWorkspaceStore.loadProject(context)
        if (saved != null && saved.hasActiveImage) {
            val savedBmp = DigitalRulerWorkspaceStore.loadWorkingImage(context, saved.imageFileName)
            if (savedBmp != null) {
                backgroundImageBitmap = savedBmp
                selectedMode = runCatching { MeasurementMode.valueOf(saved.selectedModeName) }
                    .getOrDefault(MeasurementMode.LINE)
                imageRotation = saved.imageRotation
                customPixelsPerMm = saved.customPixelsPerMm
                selectedUnit = saved.selectedUnit.ifBlank { "nm" }
                isAxisLocked = saved.isAxisLocked
                isShiftModifierActive = saved.isShiftModifierActive
                showParticleOverlay = saved.showParticleOverlay
                isTuningPanelExpanded = saved.isTuningPanelExpanded
                isTouchFixActive = saved.isTouchFixActive
                isLassoModeActive = saved.isLassoModeActive
                val parsedLabelMode = runCatching {
                    ParticleLabelMode.valueOf(saved.particleLabelModeName)
                }.getOrNull()
                particleLabelMode = when {
                    !saved.showParticleIds && (parsedLabelMode == null || parsedLabelMode == ParticleLabelMode.ID_ONLY) ->
                        ParticleLabelMode.NONE
                    parsedLabelMode != null -> parsedLabelMode
                    saved.showParticleIds -> ParticleLabelMode.ID_ONLY
                    else -> ParticleLabelMode.NONE
                }
                showParticleIds = particleLabelMode != ParticleLabelMode.NONE
                hasUserToggledShowIds = saved.hasUserToggledShowIds
                scaleBarExclusionRect = saved.scaleBarExclusionZone
                    ?.takeIf { it.size >= 4 }
                    ?.let { android.graphics.RectF(it[0], it[1], it[2], it[3]) }
                tuningParams = saved.tuningParams.toDomain()
                detectedParticles = saved.detectedParticles.map { it.toDomain() }
                autoLogManualOnRelease = saved.autoLogManualOnRelease
                restored = true
            }
        }
        if (!restored && initialAutoMeasure && backgroundImageBitmap == null) {
            loadSampleTemCluster()
        }
        isRestoringWorkspace = false
        workspaceReadyToSave = true
    }

    // Debounced real-time re-detection ONLY when user explicitly modifies tuning sliders/toggles
    LaunchedEffect(userTriggeredTuningChange) {
        if (userTriggeredTuningChange <= 0) return@LaunchedEffect
        val bmp = backgroundImageBitmap
        val ppu = customPixelsPerMm
        if (showParticleOverlay && bmp != null && ppu != null && ppu > 0f) {
            kotlinx.coroutines.delay(140)
            isAnalyzingParticles = true
            val autoResults = ParticleAnalyzer.autoDetectParticles(
                bitmap = bmp,
                pixelsPerUnit = ppu,
                params = tuningParams
            )
            var nextId = (autoResults.maxOfOrNull { it.id } ?: 0) + 1
            val manualAdditions = detectedParticles.filter { it.isManual }.map { manual ->
                manual.copy(
                    id = nextId++,
                    diameterRealWorld = recomputeDiameterForCalibration(manual, ppu)
                )
            }
            val combined = autoResults + manualAdditions
            detectedParticles = combined
            if (!hasUserToggledShowIds) {
                if (combined.size > 30) {
                    particleLabelMode = ParticleLabelMode.NONE
                    showParticleIds = false
                } else if (particleLabelMode == ParticleLabelMode.NONE) {
                    particleLabelMode = ParticleLabelMode.ID_ONLY
                    showParticleIds = true
                }
            }
            isAnalyzingParticles = false
        }
    }

    // Continuous 300ms debounced auto-save of project state
    val currentSnapshot by rememberUpdatedState(buildWorkspaceSnapshot())
    val currentReady by rememberUpdatedState(workspaceReadyToSave)
    val currentBitmap by rememberUpdatedState(backgroundImageBitmap)

    LaunchedEffect(workspaceReadyToSave, currentSnapshot) {
        if (!workspaceReadyToSave) return@LaunchedEffect
        kotlinx.coroutines.delay(300)
        if (currentSnapshot.hasActiveImage) {
            DigitalRulerWorkspaceStore.saveProject(context, currentSnapshot)
        }
    }

    // Immediate lifecycle persistence on pause/stop/dispose
    DisposableEffect(lifecycleOwner) {
        val saveImmediately: () -> Unit = {
            if (currentReady && currentSnapshot.hasActiveImage) {
                val snap = currentSnapshot
                val bmp = currentBitmap
                CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
                    if (bmp != null) {
                        val imgFile = java.io.File(
                            DigitalRulerWorkspaceStore.workspaceDir(context),
                            DigitalRulerWorkspaceStore.ACTIVE_IMAGE_FILENAME
                        )
                        if (!imgFile.exists()) {
                            DigitalRulerWorkspaceStore.saveWorkingImageSync(context, bmp)
                        }
                    }
                    DigitalRulerWorkspaceStore.saveProjectSync(context, snap)
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                saveImmediately()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            saveImmediately()
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {}

                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                val argbBmp = bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                backgroundImageBitmap = argbBmp
                val otsu = ParticleAnalyzer.computeOtsuThreshold(argbBmp)
                customPixelsPerMm = null
                scaleBarExclusionRect = null
                pendingCalibrationStart = null
                pendingCalibrationEnd = null
                pendingCalibrationPixelDistance = 0f
                hasUserToggledShowIds = false
                particleLabelMode = ParticleLabelMode.ID_ONLY
                showParticleIds = true
                tuningParams = tuningParams.copy(
                    darknessThreshold = otsu,
                    exclusionZones = emptyList()
                )
                selectedMode = MeasurementMode.CALIBRATE
                isTouchFixActive = false
                isLassoModeActive = false
                lassoScreenPoints.clear()
                clearDraftShape()
                // Reset particles for new image
                detectedParticles = emptyList()
                showParticleOverlay = false
                val newSnapshot = buildWorkspaceSnapshot()
                CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
                    DigitalRulerWorkspaceStore.saveWorkingImageSync(context, argbBmp)
                    DigitalRulerWorkspaceStore.saveProjectSync(context, newSnapshot)
                }
            }
        }
    )

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { targetUri ->
            try {
                context.contentResolver.openOutputStream(targetUri)?.use { output ->
                    output.write(pendingCsvExport.toByteArray())
                }
                Toast.makeText(context, "CSV exported successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun runAutoMeasure(showSummaryOnComplete: Boolean = true) {
        if (backgroundImageBitmap == null) {
            Toast.makeText(context, "Please load a TEM/SEM image", Toast.LENGTH_SHORT).show()
            return
        }
        val pixelsPerUnit = customPixelsPerMm
        if (pixelsPerUnit == null || pixelsPerUnit <= 0f) {
            showCalibrationRequiredDialog = true
            return
        }
        coroutineScope.launch {
            isAnalyzingParticles = true
            val autoResults = ParticleAnalyzer.autoDetectParticles(
                bitmap = backgroundImageBitmap!!,
                pixelsPerUnit = pixelsPerUnit,
                params = tuningParams
            )
            var nextId = (autoResults.maxOfOrNull { it.id } ?: 0) + 1
            val manualAdditions = detectedParticles.filter { it.isManual }.map { manual ->
                manual.copy(
                    id = nextId++,
                    diameterRealWorld = recomputeDiameterForCalibration(manual, pixelsPerUnit)
                )
            }
            val combined = autoResults + manualAdditions
            detectedParticles = combined
            if (!hasUserToggledShowIds) {
                if (combined.size > 30) {
                    particleLabelMode = ParticleLabelMode.NONE
                    showParticleIds = false
                } else if (particleLabelMode == ParticleLabelMode.NONE) {
                    particleLabelMode = ParticleLabelMode.ID_ONLY
                    showParticleIds = true
                }
            }
            showParticleOverlay = true
            isTuningPanelExpanded = true
            isTouchFixActive = true
            isLassoModeActive = false
            isAnalyzingParticles = false
            if (showSummaryOnComplete && combined.isNotEmpty()) {
                showParticleSummaryDialog = true
            }
        }
    }

    // Calibration Dialog
    if (showCalibrationDialog) {
        AlertDialog(
            onDismissRequest = { showCalibrationDialog = false },
            title = { Text("Calibrate Image Scale Bar") },
            text = {
                Column {
                    Text("Enter the real-world length of the line drawn along the scale bar:")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = calibrationInputValue,
                        onValueChange = { calibrationInputValue = it },
                        label = { Text("Scale Bar Length") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Select Physical Unit:")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("nm", "μm", "mm", "cm").forEach { unit ->
                            FilterChip(
                                selected = selectedUnit == unit,
                                onClick = { selectedUnit = unit },
                                label = { Text(unit) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val inputtedNanometers = calibrationInputValue.toFloatOrNull()
                    if (inputtedNanometers != null && inputtedNanometers > 0f) {
                        val bitmap = backgroundImageBitmap
                        val trueBitmapLineLength = pendingCalibrationPixelDistance
                        val pxPerNm = trueBitmapLineLength / inputtedNanometers
                        customPixelsPerMm = pxPerNm

                        // Auto-exclude the calibrated scale bar + adjacent text label from particle detection
                        val pStart = pendingCalibrationStart
                        val pEnd = pendingCalibrationEnd
                        if (bitmap != null && pStart != null && pEnd != null) {
                            val bmpWidth = bitmap.width.toFloat()
                            val bmpHeight = bitmap.height.toFloat()
                            val b0 = Offset(
                                x = pStart.x.coerceIn(0f, bmpWidth),
                                y = pStart.y.coerceIn(0f, bmpHeight)
                            )
                            val b1 = Offset(
                                x = pEnd.x.coerceIn(0f, bmpWidth),
                                y = pEnd.y.coerceIn(0f, bmpHeight)
                            )
                            val lineLenBmp = hypot(b1.x - b0.x, b1.y - b0.y)
                            val padX = max(8f, lineLenBmp * 0.08f)
                            val padY = max(14f, lineLenBmp * 0.28f)
                            val exclRect = android.graphics.RectF(
                                (min(b0.x, b1.x) - padX).coerceIn(0f, bmpWidth),
                                (min(b0.y, b1.y) - padY).coerceIn(0f, bmpHeight),
                                (max(b0.x, b1.x) + padX).coerceIn(0f, bmpWidth),
                                (max(b0.y, b1.y) + padY).coerceIn(0f, bmpHeight)
                            )
                            scaleBarExclusionRect = exclRect
                            tuningParams = tuningParams.copy(exclusionZones = listOf(exclRect))
                        }

                        if (detectedParticles.isNotEmpty()) {
                            detectedParticles = detectedParticles.map { p ->
                                p.copy(diameterRealWorld = recomputeDiameterForCalibration(p, pxPerNm))
                            }
                        }

                        showCalibrationDialog = false
                        enterManualMode(MeasurementMode.LINE)
                        clearDraftShape()
                        Toast.makeText(
                            context,
                            "Calibrated: ${"%.2f".format(pxPerNm)} px/$selectedUnit",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Set Calibration") }
            },
            dismissButton = {
                TextButton(onClick = { showCalibrationDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Calibration Required Dialog
    if (showCalibrationRequiredDialog) {
        AlertDialog(
            onDismissRequest = { showCalibrationRequiredDialog = false },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Scale Bar Calibration Required") },
            text = {
                Text(
                    "To accurately measure physical diameters in $selectedUnit and log particles, use the 'Calibrate' tool first: draw a line along the image scale bar and specify its real physical value."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showCalibrationRequiredDialog = false
                    enterManualMode(MeasurementMode.CALIBRATE)
                }) {
                    Text("Calibrate Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCalibrationRequiredDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Summary Statistics & Recorded Particles Dialog
    if (showParticleSummaryDialog && detectedParticles.isNotEmpty()) {
        val summary = remember(detectedParticles, selectedUnit, customPixelsPerMm) {
            ParticleAnalyzer.computeSummary(
                particles = detectedParticles,
                unit = selectedUnit,
                pixelsPerUnit = customPixelsPerMm ?: 1f
            )
        }

        AlertDialog(
            onDismissRequest = { showParticleSummaryDialog = false },
            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Particle Measurements") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Total: ${summary.count} particles (${detectedParticles.count { it.isManual }} manual)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Mean Diameter: ${"%.2f".format(summary.meanDiameter)} ${summary.unit}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Std Deviation: ±${"%.2f".format(summary.stdDevDiameter)} ${summary.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "Diameter Range: ${"%.2f".format(summary.minDiameter)} – ${"%.2f".format(summary.maxDiameter)} ${summary.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Particle Labels",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ParticleLabelMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = particleLabelMode == mode,
                                    onClick = { updateParticleLabelMode(mode) },
                                    label = {
                                        Text(
                                            text = mode.displayLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("results_label_mode_${mode.name.lowercase(Locale.US)}")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recorded List",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = {
                                detectedParticles = emptyList()
                                showParticleSummaryDialog = false
                                Toast.makeText(context, "Cleared all particle records", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("btn_clear_all_particles")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear All", color = MaterialTheme.colorScheme.error)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(detectedParticles, key = { "${it.id}_${it.manualShapeType}_${it.x}_${it.y}" }) { particle ->
                            val badgeLabel = if (!particle.isManual) {
                                "Auto"
                            } else {
                                when (particle.manualShapeType.uppercase(Locale.US)) {
                                    "LINE" -> "Line"
                                    "CIRCLE" -> "Circle"
                                    "LASSO" -> "Lasso"
                                    else -> "Manual"
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "#${particle.id}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (particle.isManual) Color(0xFF00838F) else MaterialTheme.colorScheme.primary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (particle.isManual) {
                                                Color(0xFF00E5FF).copy(alpha = 0.18f)
                                            } else {
                                                Color(0xFF00E676).copy(alpha = 0.18f)
                                            }
                                        ) {
                                            Text(
                                                text = badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = "Ø ${"%.2f".format(particle.diameterRealWorld)} ${summary.unit}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = detectedParticles.filterNot { it === particle }
                                            detectedParticles = updated
                                            if (updated.isEmpty()) {
                                                showParticleSummaryDialog = false
                                            }
                                        },
                                        modifier = Modifier.testTag("btn_delete_particle_${particle.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Delete particle #${particle.id}",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            pendingCsvExport = ParticleAnalyzer.generateCsv(summary)
                            csvExportLauncher.launch("Nanoparticles_${System.currentTimeMillis()}.csv")
                        }
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save CSV")
                    }

                    Button(
                        onClick = {
                            val report = buildString {
                                appendLine("--- Nanoparticle Analysis Report ---")
                                appendLine("Total Particles: ${summary.count}")
                                appendLine("Mean Diameter: ${"%.2f".format(summary.meanDiameter)} ${summary.unit}")
                                appendLine("Std Dev: ±${"%.2f".format(summary.stdDevDiameter)} ${summary.unit}")
                                appendLine("Range: ${"%.2f".format(summary.minDiameter)} – ${"%.2f".format(summary.maxDiameter)} ${summary.unit}")
                                appendLine("Calibration: ${"%.2f".format(summary.pixelsPerUnit)} px/${summary.unit}")
                            }
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Nanoparticle Report", report))
                            Toast.makeText(context, "Copied report to clipboard!", Toast.LENGTH_SHORT).show()
                            showParticleSummaryDialog = false
                        }
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Tape")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showParticleSummaryDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Close Project Confirmation Dialog
    if (showCloseProjectDialog) {
        AlertDialog(
            onDismissRequest = { showCloseProjectDialog = false },
            icon = { Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Close Current Project?") },
            text = { Text("Close current project? Unexported measurements will be cleared.") },
            confirmButton = {
                Button(
                    onClick = { clearProjectWorkspace() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Close Project")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseProjectDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Particle Ruler",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            imagePickerLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Default.AddAPhoto, contentDescription = "Load Image")
                        }
                    if (selectedMode == MeasurementMode.MASK_ERASER) {
                        IconButton(onClick = { resetMaskTrigger++ }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset Mask")
                        }
                    }
                    var showExportMenu by remember { mutableStateOf(false) }

                    Box {
                        IconButton(
                            onClick = { showExportMenu = true },
                            modifier = Modifier.testTag("btn_export_share_menu")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Export and Share Options")
                        }

                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Export Data to Excel (CSV)") },
                                onClick = {
                                    showExportMenu = false
                                    if (detectedParticles.isEmpty()) {
                                        Toast.makeText(context, "No detected particles to export", Toast.LENGTH_SHORT).show()
                                        return@DropdownMenuItem
                                    }
                                    val ppu = customPixelsPerMm ?: 1f
                                    val particlesList = detectedParticles.map { it.toParticle(ppu) }
                                    pendingCsvExport = generateCsvData(particlesList)
                                    csvExportLauncher.launch("Nanoparticles_Report.csv")
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.FileDownload, contentDescription = null)
                                },
                                modifier = Modifier.testTag("menu_export_csv")
                            )

                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Particle Labels: ${particleLabelMode.displayLabel}")
                                        Text(
                                            text = "Tap to cycle canvas & export labels",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        if (particleLabelMode == ParticleLabelMode.NONE) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    val modes = ParticleLabelMode.entries
                                    val nextMode = modes[(modes.indexOf(particleLabelMode) + 1) % modes.size]
                                    updateParticleLabelMode(nextMode)
                                },
                                modifier = Modifier.testTag("menu_export_cycle_labels")
                            )

                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Save Annotated Image")
                                        Text(
                                            text = "Labels: ${particleLabelMode.displayLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    showExportMenu = false
                                    val base = backgroundImageBitmap
                                    if (base == null) {
                                        Toast.makeText(context, "No image loaded to annotate", Toast.LENGTH_SHORT).show()
                                        return@DropdownMenuItem
                                    }
                                    if (detectedParticles.isEmpty()) {
                                        Toast.makeText(context, "No detected particles to annotate", Toast.LENGTH_SHORT).show()
                                        return@DropdownMenuItem
                                    }
                                    val ppu = customPixelsPerMm?.takeIf { it > 0f } ?: 1f
                                    val exportUnit = if (customPixelsPerMm != null && customPixelsPerMm!! > 0f) selectedUnit else "px"
                                    val particlesList = detectedParticles.map { it.toParticle(ppu) }
                                    val annotated = generateAnnotatedBitmap(
                                        baseBitmap = base,
                                        particles = particlesList,
                                        labelMode = particleLabelMode,
                                        unit = exportUnit
                                    )
                                    val saved = saveAnnotatedBitmapToGallery(context, annotated, "Nanoparticles_Annotated")
                                    if (saved) {
                                        Toast.makeText(context, "Annotated image saved to Pictures/Gallery!", Toast.LENGTH_LONG).show()
                                    } else {
                                        Toast.makeText(context, "Failed to save annotated image", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.AddAPhoto, contentDescription = null)
                                },
                                modifier = Modifier.testTag("menu_save_annotated_image")
                            )

                            DropdownMenuItem(
                                text = { Text("Share Measurement Text") },
                                onClick = {
                                    showExportMenu = false
                                    ShareUtils.shareMeasurementResult(
                                        context = context,
                                        mode = selectedMode.name,
                                        lengthMm = currentLengthMm,
                                        areaMm2 = currentAreaMm2
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Share, contentDescription = null)
                                }
                            )

                            if (isImageLoaded) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Close Project / Clear Workspace") },
                                    onClick = {
                                        showExportMenu = false
                                        showCloseProjectDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    },
                                    modifier = Modifier.testTag("menu_close_workspace")
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            // TODO: Connect audio guide for Particle Ruler
                        },
                        modifier = Modifier.testTag("particle_ruler_audio_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = "Audio Guide"
                        )
                    }
                    IconButton(
                        onClick = {
                            // TODO: Connect science info dialog/sheet for Particle Ruler
                        },
                        modifier = Modifier.testTag("particle_ruler_science_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Science Behind Particle Ruler"
                        )
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isRestoringWorkspace) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            // Organized Toolbar: 4-control Dropdown Bar when image loaded, simple row in Physical Screen Ruler mode
            if (isImageLoaded) {
                val isManualActive = !isTouchFixActive && (
                    selectedMode == MeasurementMode.LINE ||
                        selectedMode == MeasurementMode.CIRCLE ||
                        isLassoModeActive
                    )
                val isAutoCvActive = isAnalyzingParticles ||
                    isTuningPanelExpanded ||
                    isTouchFixActive ||
                    selectedMode == MeasurementMode.MASK_ERASER
                val isCalibrated = customPixelsPerMm != null && customPixelsPerMm!! > 0f

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Setup ▾
                    Box(modifier = Modifier.weight(1f)) {
                        ToolbarDropdownButton(
                            label = "Setup",
                            highlighted = selectedMode == MeasurementMode.CALIBRATE,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("toolbar_setup_dropdown"),
                            onClick = { showSetupMenu = true }
                        )
                        DropdownMenu(
                            expanded = showSetupMenu,
                            onDismissRequest = { showSetupMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Calibrate Scale Bar")
                                        if (isCalibrated) {
                                            Text(
                                                text = "${"%.2f".format(customPixelsPerMm)} px/$selectedUnit",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Straighten, contentDescription = null)
                                },
                                trailingIcon = if (isCalibrated) {
                                    {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Calibrated",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showSetupMenu = false
                                    enterManualMode(MeasurementMode.CALIBRATE)
                                },
                                modifier = Modifier.testTag("menu_setup_calibrate")
                            )
                            DropdownMenuItem(
                                text = { Text("Rotate 90°") },
                                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                onClick = {
                                    showSetupMenu = false
                                    imageRotation = (imageRotation + 90f) % 360f
                                },
                                modifier = Modifier.testTag("menu_setup_rotate")
                            )
                            HorizontalDivider()
                            Text(
                                text = "Particle Labels",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                            ParticleLabelMode.entries.forEach { mode ->
                                val isSelected = particleLabelMode == mode
                                DropdownMenuItem(
                                    text = { Text(mode.displayLabel) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (mode == ParticleLabelMode.NONE) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        updateParticleLabelMode(mode)
                                        showSetupMenu = false
                                    },
                                    modifier = Modifier.testTag("menu_setup_label_${mode.name.lowercase(Locale.US)}")
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Close Project / Clear Workspace", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                onClick = {
                                    showSetupMenu = false
                                    showCloseProjectDialog = true
                                },
                                modifier = Modifier.testTag("menu_setup_close_project")
                            )
                        }
                    }

                    // 2. Manual ▾
                    Box(modifier = Modifier.weight(1f)) {
                        ToolbarDropdownButton(
                            label = "Manual",
                            highlighted = isManualActive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("toolbar_manual_dropdown"),
                            onClick = { showManualMenu = true }
                        )
                        DropdownMenu(
                            expanded = showManualMenu,
                            onDismissRequest = { showManualMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Manual Line (Measure & Log)") },
                                leadingIcon = { Icon(Icons.Default.Straighten, contentDescription = null) },
                                trailingIcon = if (selectedMode == MeasurementMode.LINE && !isTouchFixActive && !isLassoModeActive) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showManualMenu = false
                                    enterManualMode(MeasurementMode.LINE)
                                },
                                modifier = Modifier.testTag("menu_manual_line")
                            )
                            DropdownMenuItem(
                                text = { Text("Manual Circle (Measure & Log)") },
                                leadingIcon = { Icon(Icons.Default.RadioButtonUnchecked, contentDescription = null) },
                                trailingIcon = if (selectedMode == MeasurementMode.CIRCLE && !isTouchFixActive && !isLassoModeActive) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showManualMenu = false
                                    enterManualMode(MeasurementMode.CIRCLE)
                                },
                                modifier = Modifier.testTag("menu_manual_circle")
                            )
                            DropdownMenuItem(
                                text = { Text("Freehand Lasso (Log)") },
                                leadingIcon = { Icon(Icons.Default.Gesture, contentDescription = null) },
                                trailingIcon = if (isLassoModeActive) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showManualMenu = false
                                    isLassoModeActive = true
                                    isTouchFixActive = false
                                    showParticleOverlay = true
                                    clearDraftShape()
                                },
                                modifier = Modifier.testTag("freehand_lasso_chip")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Auto-Log on Release") },
                                leadingIcon = {
                                    Icon(
                                        if (autoLogManualOnRelease) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (autoLogManualOnRelease) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    autoLogManualOnRelease = !autoLogManualOnRelease
                                },
                                modifier = Modifier.testTag("menu_manual_autolog")
                            )
                            DropdownMenuItem(
                                text = { Text("Lock Axis") },
                                leadingIcon = {
                                    Icon(
                                        if (isAxisLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = null,
                                        tint = if (isAxisLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingIcon = if (isAxisLocked) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    isAxisLocked = !isAxisLocked
                                },
                                modifier = Modifier.testTag("menu_manual_lock_axis")
                            )
                            DropdownMenuItem(
                                text = { Text("45° Snap") },
                                leadingIcon = {
                                    Icon(
                                        if (isShiftModifierActive) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (isShiftModifierActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    isShiftModifierActive = !isShiftModifierActive
                                },
                                modifier = Modifier.testTag("menu_manual_45_snap")
                            )
                        }
                    }

                    // 3. Auto CV ▾
                    Box(modifier = Modifier.weight(1f)) {
                        ToolbarDropdownButton(
                            label = if (isAnalyzingParticles) "CV..." else "Auto CV",
                            highlighted = isAutoCvActive,
                            showSpinner = isAnalyzingParticles,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("toolbar_autocv_dropdown"),
                            onClick = { showAutoCvMenu = true }
                        )
                        DropdownMenu(
                            expanded = showAutoCvMenu,
                            onDismissRequest = { showAutoCvMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isAnalyzingParticles) "Analyzing..." else "Run Auto Measure") },
                                leadingIcon = {
                                    if (isAnalyzingParticles) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    showAutoCvMenu = false
                                    runAutoMeasure(showSummaryOnComplete = true)
                                },
                                enabled = !isAnalyzingParticles,
                                modifier = Modifier.testTag("menu_autocv_run")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (showParticleOverlay) "Hide Overlay (${detectedParticles.size})" else "Show Overlay (${detectedParticles.size})")
                                },
                                leadingIcon = {
                                    Icon(
                                        if (showParticleOverlay) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = if (showParticleOverlay) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showAutoCvMenu = false
                                    showParticleOverlay = !showParticleOverlay
                                },
                                modifier = Modifier.testTag("menu_autocv_overlay")
                            )
                            DropdownMenuItem(
                                text = { Text("Real-Time Tuning Panel") },
                                leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                trailingIcon = if (isTuningPanelExpanded) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showAutoCvMenu = false
                                    isTuningPanelExpanded = !isTuningPanelExpanded
                                },
                                modifier = Modifier.testTag("menu_autocv_tuning")
                            )
                            DropdownMenuItem(
                                text = { Text("Touch Fix (Tap Add / Delete)") },
                                leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null) },
                                trailingIcon = if (isTouchFixActive && !isLassoModeActive) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showAutoCvMenu = false
                                    val next = !isTouchFixActive
                                    isTouchFixActive = next
                                    if (next) {
                                        isLassoModeActive = false
                                        lassoScreenPoints.clear()
                                        showParticleOverlay = true
                                        Toast.makeText(context, "Touch Fix: Tap particle to delete • Tap empty to add", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("menu_autocv_touchfix")
                            )
                            DropdownMenuItem(
                                text = { Text("Mask Eraser") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                trailingIcon = if (selectedMode == MeasurementMode.MASK_ERASER && !isTouchFixActive && !isLassoModeActive) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    showAutoCvMenu = false
                                    enterManualMode(MeasurementMode.MASK_ERASER)
                                },
                                modifier = Modifier.testTag("menu_autocv_eraser")
                            )
                        }
                    }

                    // 4. Results (N) Direct Button
                    FilledTonalButton(
                        onClick = {
                            if (detectedParticles.isNotEmpty()) {
                                showParticleSummaryDialog = true
                            } else {
                                Toast.makeText(
                                    context,
                                    "No particles logged yet. Use Manual Line/Circle or Run Auto Measure.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (detectedParticles.isNotEmpty()) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (detectedParticles.isNotEmpty()) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("toolbar_results_button")
                    ) {
                        Text(
                            text = "Results (${detectedParticles.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                // Physical Screen Ruler mode (no image loaded): clean compact 3-control row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedMode == MeasurementMode.LINE,
                        onClick = { selectedMode = MeasurementMode.LINE },
                        label = { Text("Line", maxLines = 1) },
                        modifier = Modifier.testTag("ruler_mode_line")
                    )
                    FilterChip(
                        selected = selectedMode == MeasurementMode.CIRCLE,
                        onClick = { selectedMode = MeasurementMode.CIRCLE },
                        label = { Text("Circle", maxLines = 1) },
                        modifier = Modifier.testTag("ruler_mode_circle")
                    )
                    if (selectedMode == MeasurementMode.LINE) {
                        FilterChip(
                            selected = isAxisLocked,
                            onClick = { isAxisLocked = !isAxisLocked },
                            label = { Text("Lock Axis", maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isAxisLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = "Lock Axis",
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier.testTag("ruler_mode_lock_axis")
                        )
                    }
                }
            }

            // Compact 1-line active tool hint
            Text(
                text = when {
                    isImageLoaded && isLassoModeActive -> "Lasso: Loop particle • Pinch with 2 fingers to zoom"
                    isImageLoaded && isTouchFixActive -> "Touch Fix: Tap remove/add • Pinch with 2 fingers to zoom"
                    selectedMode == MeasurementMode.CALIBRATE -> if (isImageLoaded) {
                        "Calibrate: Draw scale bar • Pinch with 2 fingers to zoom"
                    } else {
                        "Calibrate: Draw along the scale bar, then tap Done"
                    }
                    selectedMode == MeasurementMode.LINE -> if (isImageLoaded) {
                        if (autoLogManualOnRelease) {
                            "Auto-Log ON: Drag particle • Pinch with 2 fingers to zoom"
                        } else {
                            "Drag particle, then + Record • Pinch with 2 fingers to zoom"
                        }
                    } else {
                        if (isShiftModifierActive) "Physical Ruler (45° Snap ON): Hardware calibrated (${xdpi.roundToInt()} DPI)"
                        else "Physical Ruler: Place specimen on screen & drag calipers (mm/cm)"
                    }
                    selectedMode == MeasurementMode.CIRCLE -> if (isImageLoaded) {
                        if (autoLogManualOnRelease) {
                            "Auto-Log ON: Drag circle • Pinch with 2 fingers to zoom"
                        } else {
                            "Drag circle, then + Record • Pinch with 2 fingers to zoom"
                        }
                    } else {
                        "Physical Caliper: Measure circular object diameter & area (mm²/cm²)"
                    }
                    selectedMode == MeasurementMode.MASK_ERASER -> if (isImageLoaded) {
                        "Mask Eraser: Draw box • Pinch with 2 fingers to zoom"
                    } else {
                        "Mask Eraser: Draw box, then erase background around particles"
                    }
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    isImageLoaded && isLassoModeActive -> MaterialTheme.colorScheme.primary
                    isImageLoaded && isTouchFixActive -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            )

            // Keep live state references fresh for AndroidView & unified multi-touch gesture callbacks
            val latestAutoLog by rememberUpdatedState(autoLogManualOnRelease)
            val latestMode by rememberUpdatedState(selectedMode)
            val latestIsImageLoaded by rememberUpdatedState(isImageLoaded)
            val latestBitmap by rememberUpdatedState(backgroundImageBitmap)
            val latestRotation by rememberUpdatedState(imageRotation)
            val latestZoomState by rememberUpdatedState(zoomState)
            val latestViewRef by rememberUpdatedState(measurementViewRef)
            val latestShowOverlay by rememberUpdatedState(showParticleOverlay)
            val latestIsTouchFix by rememberUpdatedState(isTouchFixActive)
            val latestIsLasso by rememberUpdatedState(isLassoModeActive)
            val latestParticles by rememberUpdatedState(detectedParticles)
            val latestPixelsPerMm by rememberUpdatedState(customPixelsPerMm)
            val latestTuningParams by rememberUpdatedState(tuningParams)

            // Measurement Image View Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxSize(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            MeasurementCanvasView(ctx).apply {
                                measurementViewRef = this
                                currentMode = selectedMode
                                externalGestureHandlingEnabled = isImageLoaded
                                zoomState = if (isImageLoaded) zoomState else ViewportZoomState()
                                measurementUnit = if (isImageLoaded) selectedUnit else "mm"
                                onMeasurementUpdated = { length, area ->
                                    currentLengthMm = length
                                    currentAreaMm2 = area
                                }
                                onCalibrationLineDrawn = { pixelDistance ->
                                    pendingCalibrationPixelDistance = pixelDistance
                                }
                                onCalibrationLineCoords = { sx, sy, ex, ey ->
                                    pendingCalibrationStart = Offset(sx, sy)
                                    pendingCalibrationEnd = Offset(ex, ey)
                                }
                                onDraftLineChanged = { s, e, len ->
                                    draftLineStart = s
                                    draftLineEnd = e
                                    draftLineLengthPx = len
                                }
                                onDraftLineFinished = { s, e, len ->
                                    draftLineStart = s
                                    draftLineEnd = e
                                    draftLineLengthPx = len
                                    if (latestIsImageLoaded && latestMode == MeasurementMode.LINE && latestAutoLog) {
                                        recordDraftLine(s, e)
                                    }
                                }
                                onDraftCircleChanged = { c, r ->
                                    draftCircleCenter = c
                                    draftCircleRadiusPx = r
                                }
                                onDraftCircleFinished = { c, r ->
                                    draftCircleCenter = c
                                    draftCircleRadiusPx = r
                                    if (latestIsImageLoaded && latestMode == MeasurementMode.CIRCLE && latestAutoLog) {
                                        recordDraftCircle(c, r)
                                    }
                                }
                            }
                        },
                        update = { view ->
                            measurementViewRef = view
                            view.currentMode = selectedMode
                            view.backgroundImage = backgroundImageBitmap
                            view.externalGestureHandlingEnabled = isImageLoaded
                            view.zoomState = if (isImageLoaded) zoomState else ViewportZoomState()
                            view.customPixelsPerUnit = if (isImageLoaded) customPixelsPerMm else null
                            view.measurementUnit = if (isImageLoaded) selectedUnit else "mm"
                            view.imageRotation = imageRotation
                            view.isAxisLocked = isAxisLocked
                            view.isShiftModifierActive = isShiftModifierActive
                            view.onMeasurementUpdated = { length, area ->
                                currentLengthMm = length
                                currentAreaMm2 = area
                            }
                            view.onCalibrationLineDrawn = { pixelDistance ->
                                pendingCalibrationPixelDistance = pixelDistance
                            }
                            view.onCalibrationLineCoords = { sx, sy, ex, ey ->
                                pendingCalibrationStart = Offset(sx, sy)
                                pendingCalibrationEnd = Offset(ex, ey)
                            }
                            view.onDraftLineChanged = { s, e, len ->
                                draftLineStart = s
                                draftLineEnd = e
                                draftLineLengthPx = len
                            }
                            view.onDraftLineFinished = { s, e, len ->
                                draftLineStart = s
                                draftLineEnd = e
                                draftLineLengthPx = len
                                if (latestIsImageLoaded && latestMode == MeasurementMode.LINE && latestAutoLog) {
                                    recordDraftLine(s, e)
                                }
                            }
                            view.onDraftCircleChanged = { c, r ->
                                draftCircleCenter = c
                                draftCircleRadiusPx = r
                            }
                            view.onDraftCircleFinished = { c, r ->
                                draftCircleCenter = c
                                draftCircleRadiusPx = r
                                if (latestIsImageLoaded && latestMode == MeasurementMode.CIRCLE && latestAutoLog) {
                                    recordDraftCircle(c, r)
                                }
                            }
                            if (view.lastMaskResetTrigger != resetMaskTrigger) {
                                view.resetMaskArea()
                                view.lastMaskResetTrigger = resetMaskTrigger
                            }
                            if (view.lastDraftClearTrigger != draftClearTrigger) {
                                view.clearActiveDraftShape()
                                view.lastDraftClearTrigger = draftClearTrigger
                            }
                            view.invalidate()
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasViewSize = it }
                    )
                }

                // Floating Banner for Physical Screen Ruler Mode
                if (!isImageLoaded && (currentLengthMm != null || currentAreaMm2 != null)) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .testTag("physical_ruler_banner"),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Straighten,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val bannerText = when (selectedMode) {
                                MeasurementMode.LINE -> {
                                    val len = currentLengthMm ?: 0f
                                    if (len >= 10f) {
                                        "Screen Ruler: ${String.format(Locale.US, "%.1f mm (%.2f cm)", len, len / 10f)}"
                                    } else {
                                        "Screen Ruler: ${String.format(Locale.US, "%.1f mm", len)}"
                                    }
                                }
                                MeasurementMode.CIRCLE -> {
                                    val area = currentAreaMm2 ?: 0f
                                    if (area >= 100f) {
                                        "Screen Caliper Area: ${String.format(Locale.US, "%.1f mm² (%.2f cm²)", area, area / 100f)}"
                                    } else {
                                        "Screen Caliper Area: ${String.format(Locale.US, "%.1f mm²", area)}"
                                    }
                                }
                                else -> null
                            }
                            if (bannerText != null) {
                                Text(
                                    text = bannerText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // Fixed Top-Center Live Measurement HUD Pill (Image-Loaded Manual Mode — keeps nanoparticle unobstructed)
                val showManualHudPill = isImageLoaded &&
                    !isTouchFixActive &&
                    !isLassoModeActive &&
                    (
                        (selectedMode == MeasurementMode.LINE && draftLineStart != null && draftLineEnd != null && draftLineLengthPx > 0.5f) ||
                            (selectedMode == MeasurementMode.CIRCLE && draftCircleCenter != null && draftCircleRadiusPx > 0.5f)
                        )
                if (showManualHudPill) {
                    val bmp = backgroundImageBitmap
                    val fitScale = if (bmp != null) {
                        RulerZoomTransform.fitScale(
                            canvasViewSize.width.toFloat(),
                            canvasViewSize.height.toFloat(),
                            bmp.width.toFloat(),
                            bmp.height.toFloat(),
                            imageRotation
                        )
                    } else 1f
                    val ppu = customPixelsPerMm
                    val hudText = when {
                        selectedMode == MeasurementMode.LINE && ppu != null && ppu > 0f -> {
                            "Ø ${String.format(Locale.US, "%.1f", draftLineLengthPx / ppu)} $selectedUnit"
                        }
                        selectedMode == MeasurementMode.LINE -> {
                            "Uncalibrated · ${String.format(Locale.US, "%.1f", pxToMm(draftLineLengthPx * fitScale))} mm"
                        }
                        selectedMode == MeasurementMode.CIRCLE && ppu != null && ppu > 0f -> {
                            val rVal = draftCircleRadiusPx / ppu
                            val dVal = rVal * 2f
                            val areaVal = Math.PI.toFloat() * rVal * rVal
                            "Ø ${String.format(Locale.US, "%.1f", dVal)} $selectedUnit  ·  R ${String.format(Locale.US, "%.1f", rVal)}  ·  ${String.format(Locale.US, "%.1f", areaVal)} $selectedUnit²"
                        }
                        else -> {
                            val rMm = pxToMm(draftCircleRadiusPx * fitScale)
                            val areaMm2 = Math.PI.toFloat() * rMm * rMm
                            "Uncalibrated · R ${String.format(Locale.US, "%.1f", rMm)} mm  ·  A ${String.format(Locale.US, "%.1f", areaMm2)} mm²"
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(
                                top = 10.dp,
                                start = 16.dp,
                                end = if (zoomState.isZoomed) 96.dp else 16.dp
                            )
                            .testTag("manual_measurement_hud_pill"),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.90f),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedMode == MeasurementMode.CIRCLE) {
                                    Icons.Default.RadioButtonUnchecked
                                } else {
                                    Icons.Default.Straighten
                                },
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.inversePrimary
                            )
                            Text(
                                text = hudText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Interactive Particle Overlay with Irregular Contours, Manual Lines/Circles, and Lasso preview (zoom-invariant screen strokes)
                if (showParticleOverlay && backgroundImageBitmap != null) {
                    val bmp = backgroundImageBitmap
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(MaterialTheme.shapes.medium)
                    ) {
                        val currentBmp = bmp ?: return@Canvas
                        val viewWidth = size.width
                        val viewHeight = size.height
                        val bmpWidth = currentBmp.width.toFloat()
                        val bmpHeight = currentBmp.height.toFloat()
                        if (bmpWidth <= 0f || bmpHeight <= 0f) return@Canvas

                        val baseFit = RulerZoomTransform.fitScale(
                            viewWidth = viewWidth,
                            viewHeight = viewHeight,
                            bitmapWidth = bmpWidth,
                            bitmapHeight = bmpHeight,
                            imageRotation = imageRotation
                        )
                        val scale = baseFit * zoomState.zoomScale

                        fun bmpToScreen(bx: Float, by: Float): Offset =
                            RulerZoomTransform.bitmapToScreen(
                                bitmapPoint = Offset(bx, by),
                                viewWidth = viewWidth,
                                viewHeight = viewHeight,
                                bitmapWidth = bmpWidth,
                                bitmapHeight = bmpHeight,
                                imageRotation = imageRotation,
                                zoomState = zoomState
                            )

                        val haloPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.argb(230, 0, 0, 0)
                            style = android.graphics.Paint.Style.STROKE
                            strokeJoin = android.graphics.Paint.Join.ROUND
                            strokeCap = android.graphics.Paint.Cap.ROUND
                            isFakeBoldText = true
                        }
                        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.WHITE
                            style = android.graphics.Paint.Style.FILL
                            isFakeBoldText = true
                        }
                        val minIdPx = 9.sp.toPx()
                        val maxIdPx = 12.sp.toPx()
                        val activeDisplayUnit = if (customPixelsPerMm != null && customPixelsPerMm!! > 0f) selectedUnit else "px"
                        val hasCalibration = customPixelsPerMm != null && customPixelsPerMm!! > 0f
                        val nativeCanvas = drawContext.canvas.nativeCanvas

                        detectedParticles.forEach { particle ->
                            val centerScreen = bmpToScreen(particle.x, particle.y)
                            val screenRadius = particle.radiusPx * scale
                            val shapeType = particle.manualShapeType.uppercase(Locale.US)
                            val strokePx = if (detectedParticles.size > 40) 1.6.dp.toPx() else 2.2.dp.toPx()
                            val diameterVal = if (hasCalibration) particle.diameterRealWorld else particle.radiusPx * 2f

                            val outlineColor = if (particle.isManual) Color(0xFF00E5FF) else Color(0xFF00E676)
                            val centerColor = if (particle.isManual) Color(0xFFFF5252) else Color(0xFFFFD600)

                            when {
                                shapeType == "LINE" && particle.lineStart != null && particle.lineEnd != null -> {
                                    val p1 = bmpToScreen(particle.lineStart.x, particle.lineStart.y)
                                    val p2 = bmpToScreen(particle.lineEnd.x, particle.lineEnd.y)
                                    val dx = p2.x - p1.x
                                    val dy = p2.y - p1.y
                                    val len = hypot(dx, dy)
                                    val tickLen = 6.dp.toPx()

                                    // Dark halo behind cyan diameter line for contrast on bright/dark micrographs
                                    drawLine(
                                        color = Color.Black.copy(alpha = 0.45f),
                                        start = p1,
                                        end = p2,
                                        strokeWidth = strokePx + 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = Color(0xFF00E5FF),
                                        start = p1,
                                        end = p2,
                                        strokeWidth = strokePx,
                                        cap = StrokeCap.Round
                                    )
                                    if (len > 1f) {
                                        val px = -dy / len
                                        val py = dx / len
                                        // Perpendicular end ticks
                                        drawLine(
                                            color = Color(0xFF00E5FF),
                                            start = Offset(p1.x - px * tickLen, p1.y - py * tickLen),
                                            end = Offset(p1.x + px * tickLen, p1.y + py * tickLen),
                                            strokeWidth = strokePx,
                                            cap = StrokeCap.Round
                                        )
                                        drawLine(
                                            color = Color(0xFF00E5FF),
                                            start = Offset(p2.x - px * tickLen, p2.y - py * tickLen),
                                            end = Offset(p2.x + px * tickLen, p2.y + py * tickLen),
                                            strokeWidth = strokePx,
                                            cap = StrokeCap.Round
                                        )
                                    }
                                    val labelLines = formatParticleLabelLines(
                                        id = particle.id,
                                        diameterValue = diameterVal,
                                        unit = activeDisplayUnit,
                                        labelMode = particleLabelMode,
                                        isManual = particle.isManual,
                                        isContourOrLasso = false
                                    )
                                    if (labelLines.isNotEmpty()) {
                                        val scaledPx = (len * 0.35f).coerceIn(minIdPx, maxIdPx)
                                        val labelOffsetY = if (len > 1f) -10.dp.toPx() else -8.dp.toPx()
                                        drawParticleLabel(
                                            canvas = nativeCanvas,
                                            lines = labelLines,
                                            anchorX = centerScreen.x,
                                            anchorY = centerScreen.y + labelOffsetY,
                                            placement = ParticleLabelPlacement.CENTER_ABOVE,
                                            particleRadiusPx = len * 0.5f,
                                            primaryTextSizePx = scaledPx,
                                            containerWidth = viewWidth,
                                            containerHeight = viewHeight,
                                            haloPaint = haloPaint,
                                            fillPaint = fillPaint
                                        )
                                    }
                                }
                                shapeType == "CIRCLE" -> {
                                    // Crisp solid cyan manual circle + center dot + label
                                    drawCircle(
                                        color = Color(0xFF00E5FF).copy(alpha = 0.12f),
                                        center = centerScreen,
                                        radius = screenRadius,
                                        style = Fill
                                    )
                                    drawCircle(
                                        color = Color(0xFF00E5FF),
                                        center = centerScreen,
                                        radius = screenRadius,
                                        style = Stroke(width = strokePx)
                                    )
                                    drawCircle(
                                        color = Color(0xFF00E5FF),
                                        center = centerScreen,
                                        radius = if (particleLabelMode != ParticleLabelMode.NONE) 2.4.dp.toPx() else 2.dp.toPx()
                                    )
                                    val labelLines = formatParticleLabelLines(
                                        id = particle.id,
                                        diameterValue = diameterVal,
                                        unit = activeDisplayUnit,
                                        labelMode = particleLabelMode,
                                        isManual = particle.isManual,
                                        isContourOrLasso = false
                                    )
                                    if (labelLines.isNotEmpty()) {
                                        val scaledPx = (screenRadius * 0.7f).coerceIn(minIdPx, maxIdPx)
                                        val placement = if (screenRadius >= 14.dp.toPx()) {
                                            ParticleLabelPlacement.CENTER_INSIDE_OR_BESIDE
                                        } else {
                                            ParticleLabelPlacement.BESIDE
                                        }
                                        drawParticleLabel(
                                            canvas = nativeCanvas,
                                            lines = labelLines,
                                            anchorX = centerScreen.x,
                                            anchorY = centerScreen.y,
                                            placement = placement,
                                            particleRadiusPx = screenRadius,
                                            primaryTextSizePx = scaledPx,
                                            containerWidth = viewWidth,
                                            containerHeight = viewHeight,
                                            haloPaint = haloPaint,
                                            fillPaint = fillPaint
                                        )
                                    }
                                }
                                else -> {
                                    // Draw exact irregular OpenCV contour outline if available, otherwise fallback to circle
                                    if (particle.contourPoints.size >= 3) {
                                        val contourPath = Path().apply {
                                            val firstPt = bmpToScreen(particle.contourPoints[0].x, particle.contourPoints[0].y)
                                            moveTo(firstPt.x, firstPt.y)
                                            for (i in 1 until particle.contourPoints.size) {
                                                val pt = bmpToScreen(particle.contourPoints[i].x, particle.contourPoints[i].y)
                                                lineTo(pt.x, pt.y)
                                            }
                                            close()
                                        }
                                        drawPath(
                                            path = contourPath,
                                            color = outlineColor.copy(alpha = 0.16f),
                                            style = Fill
                                        )
                                        drawPath(
                                            path = contourPath,
                                            color = outlineColor,
                                            style = Stroke(
                                                width = if (detectedParticles.size > 40) 1.4.dp.toPx() else 2.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round,
                                                pathEffect = if (particle.isManual) PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f) else null
                                            )
                                        )
                                    } else {
                                        drawCircle(
                                            color = outlineColor,
                                            center = centerScreen,
                                            radius = screenRadius,
                                            style = Stroke(
                                                width = if (detectedParticles.size > 40) 1.4.dp.toPx() else 2.dp.toPx(),
                                                pathEffect = if (particle.isManual) PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f) else null
                                            )
                                        )
                                    }

                                    // Centroid dot (compact when labels are hidden or particles are dense)
                                    drawCircle(
                                        color = centerColor,
                                        center = centerScreen,
                                        radius = if (particleLabelMode != ParticleLabelMode.NONE) 2.2.dp.toPx() else 1.8.dp.toPx()
                                    )

                                    val labelLines = formatParticleLabelLines(
                                        id = particle.id,
                                        diameterValue = diameterVal,
                                        unit = activeDisplayUnit,
                                        labelMode = particleLabelMode,
                                        isManual = particle.isManual,
                                        isContourOrLasso = true
                                    )
                                    if (labelLines.isNotEmpty()) {
                                        val scaledPx = (screenRadius * 0.7f).coerceIn(minIdPx, maxIdPx)
                                        val placement = if (screenRadius >= 14.dp.toPx()) {
                                            ParticleLabelPlacement.CENTER_INSIDE_OR_BESIDE
                                        } else {
                                            ParticleLabelPlacement.BESIDE
                                        }
                                        drawParticleLabel(
                                            canvas = nativeCanvas,
                                            lines = labelLines,
                                            anchorX = centerScreen.x,
                                            anchorY = centerScreen.y,
                                            placement = placement,
                                            particleRadiusPx = screenRadius,
                                            primaryTextSizePx = scaledPx,
                                            containerWidth = viewWidth,
                                            containerHeight = viewHeight,
                                            haloPaint = haloPaint,
                                            fillPaint = fillPaint
                                        )
                                    }
                                }
                            }
                        }

                        // Draw active Freehand Lasso path while the user is dragging a closed loop
                        if (isLassoModeActive && lassoScreenPoints.size >= 2) {
                            val lassoPath = Path().apply {
                                moveTo(lassoScreenPoints.first().x, lassoScreenPoints.first().y)
                                for (i in 1 until lassoScreenPoints.size) {
                                    lineTo(lassoScreenPoints[i].x, lassoScreenPoints[i].y)
                                }
                                close()
                            }
                            drawPath(
                                path = lassoPath,
                                color = Color(0x3300E5FF),
                                style = Fill
                            )
                            drawPath(
                                path = lassoPath,
                                color = Color(0xFF00E5FF),
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f)
                                )
                            )
                        }
                    }
                }

                // Unified Multi-Touch Gesture Layer:
                // - 2+ fingers ALWAYS zoom & pan (1x–10x) anchored around the 2-finger centroid, canceling any tentative 1-finger action.
                // - 1 finger routes seamlessly to Freehand Lasso, Touch Fix, or MeasurementCanvasView (caliper handles, draw, drag).
                if (isImageLoaded && backgroundImageBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(MaterialTheme.shapes.medium)
                            .pointerInput(isImageLoaded) {
                                awaitEachGesture {
                                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                                    zoomResetJob?.cancel()
                                    val downPos = firstDown.position
                                    var lastPos = downPos
                                    var isMultiTouch = false
                                    var movedBeyondSlop = false
                                    val touchSlop = viewConfiguration.touchSlop

                                    val startedInLasso = latestShowOverlay && latestIsLasso
                                    val startedInTouchFix = latestShowOverlay && latestIsTouchFix && !startedInLasso
                                    val startedInCanvas = !startedInLasso && !startedInTouchFix

                                    if (startedInLasso) {
                                        lassoScreenPoints.clear()
                                        lassoScreenPoints.add(downPos)
                                    } else if (startedInCanvas) {
                                        latestViewRef?.beginSinglePointerGesture(downPos.x, downPos.y)
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressedChanges = event.changes.filter { it.pressed }
                                        if (pressedChanges.isEmpty()) break

                                        if (pressedChanges.size >= 2) {
                                            if (!isMultiTouch) {
                                                // Immediately cancel & revert any tentative 1-finger action before pinching
                                                isMultiTouch = true
                                                if (startedInCanvas) {
                                                    latestViewRef?.cancelAndRevertSinglePointerGesture()
                                                }
                                                if (startedInLasso) {
                                                    lassoScreenPoints.clear()
                                                }
                                                event.changes.forEach { it.consume() }
                                            } else {
                                                val currentBmp = latestBitmap
                                                val zoomFactor = event.calculateZoom()
                                                val panDelta = event.calculatePan()
                                                val centroid = event.calculateCentroid(useCurrent = true)
                                                if (currentBmp != null && centroid != Offset.Unspecified) {
                                                    zoomState = RulerZoomTransform.applyZoomPan(
                                                        current = latestZoomState,
                                                        centroid = centroid,
                                                        panDelta = panDelta,
                                                        zoomFactor = zoomFactor,
                                                        viewWidth = size.width.toFloat(),
                                                        viewHeight = size.height.toFloat(),
                                                        bitmapWidth = currentBmp.width.toFloat(),
                                                        bitmapHeight = currentBmp.height.toFloat(),
                                                        imageRotation = latestRotation
                                                    )
                                                }
                                                event.changes.forEach { it.consume() }
                                            }
                                        } else if (!isMultiTouch) {
                                            val activeChange = pressedChanges.first()
                                            lastPos = activeChange.position
                                            if (!movedBeyondSlop && hypot(lastPos.x - downPos.x, lastPos.y - downPos.y) > touchSlop) {
                                                movedBeyondSlop = true
                                            }
                                            if (startedInLasso) {
                                                activeChange.consume()
                                                val prev = lassoScreenPoints.lastOrNull()
                                                if (prev == null || hypot(lastPos.x - prev.x, lastPos.y - prev.y) >= 2.5f) {
                                                    lassoScreenPoints.add(lastPos)
                                                }
                                            } else if (startedInCanvas) {
                                                activeChange.consume()
                                                latestViewRef?.updateSinglePointerGesture(lastPos.x, lastPos.y)
                                            }
                                        } else {
                                            // Wait until all fingers lift after a 2-finger pinch before allowing a new 1-finger gesture
                                            event.changes.forEach { it.consume() }
                                        }
                                    }

                                    if (!isMultiTouch) {
                                        val currentBmp = latestBitmap
                                        val viewW = size.width.toFloat()
                                        val viewH = size.height.toFloat()
                                        when {
                                            startedInLasso -> {
                                                if (currentBmp != null && currentBmp.width > 0 && currentBmp.height > 0 && lassoScreenPoints.size >= 3) {
                                                    val bmpW = currentBmp.width.toFloat()
                                                    val bmpH = currentBmp.height.toFloat()
                                                    val lassoBitmapPoints = lassoScreenPoints.mapNotNull { pt ->
                                                        RulerZoomTransform.screenToBitmap(
                                                            screenPoint = pt,
                                                            viewWidth = viewW,
                                                            viewHeight = viewH,
                                                            bitmapWidth = bmpW,
                                                            bitmapHeight = bmpH,
                                                            imageRotation = latestRotation,
                                                            zoomState = latestZoomState,
                                                            coerceToBounds = true
                                                        )
                                                    }
                                                    if (lassoBitmapPoints.size >= 3) {
                                                        val ppu = latestPixelsPerMm ?: 1f
                                                        val newId = (latestParticles.maxOfOrNull { it.id } ?: 0) + 1
                                                        val lassoParticle = ParticleAnalyzer.createParticleFromLasso(
                                                            lassoBitmapPoints = lassoBitmapPoints,
                                                            nextId = newId,
                                                            pixelsPerUnit = ppu
                                                        )
                                                        if (lassoParticle != null) {
                                                            detectedParticles = latestParticles + lassoParticle
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        }
                                                    }
                                                }
                                                lassoScreenPoints.clear()
                                            }
                                            startedInTouchFix && !movedBeyondSlop -> {
                                                if (currentBmp != null && currentBmp.width > 0 && currentBmp.height > 0) {
                                                    val bmpW = currentBmp.width.toFloat()
                                                    val bmpH = currentBmp.height.toFloat()
                                                    val baseFit = RulerZoomTransform.fitScale(viewW, viewH, bmpW, bmpH, latestRotation)
                                                    val effScale = baseFit * latestZoomState.zoomScale
                                                    val hitPad = 14.dp.toPx()
                                                    val minHit = 26.dp.toPx()

                                                    var closestParticle: ParticleRecord? = null
                                                    var minTouchDist = Float.MAX_VALUE
                                                    for (p in latestParticles) {
                                                        val screenPt = RulerZoomTransform.bitmapToScreen(
                                                            bitmapPoint = Offset(p.x, p.y),
                                                            viewWidth = viewW,
                                                            viewHeight = viewH,
                                                            bitmapWidth = bmpW,
                                                            bitmapHeight = bmpH,
                                                            imageRotation = latestRotation,
                                                            zoomState = latestZoomState
                                                        )
                                                        val screenRadius = p.radiusPx * effScale
                                                        val touchDist = hypot(screenPt.x - lastPos.x, screenPt.y - lastPos.y)
                                                        val hitTolerance = max(screenRadius + hitPad, minHit)
                                                        if (touchDist <= hitTolerance && touchDist < minTouchDist) {
                                                            minTouchDist = touchDist
                                                            closestParticle = p
                                                        }
                                                    }

                                                    if (closestParticle != null) {
                                                        detectedParticles = latestParticles.filter { it.id != closestParticle.id }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    } else {
                                                        val bmpPt = RulerZoomTransform.screenToBitmap(
                                                            screenPoint = lastPos,
                                                            viewWidth = viewW,
                                                            viewHeight = viewH,
                                                            bitmapWidth = bmpW,
                                                            bitmapHeight = bmpH,
                                                            imageRotation = latestRotation,
                                                            zoomState = latestZoomState,
                                                            coerceToBounds = false
                                                        )
                                                        if (bmpPt != null && bmpPt.x in 0f..bmpW && bmpPt.y in 0f..bmpH) {
                                                            val tp = latestTuningParams
                                                            val defaultRadius = if (latestParticles.isNotEmpty()) {
                                                                latestParticles.map { it.radiusPx }.average().toFloat()
                                                                    .coerceIn(tp.minRadiusPx, tp.maxRadiusPx)
                                                            } else {
                                                                (tp.minRadiusPx + tp.maxRadiusPx) / 2f
                                                            }
                                                            val ppu = latestPixelsPerMm ?: 1f
                                                            val realWorldDia = (defaultRadius * 2f) / ppu
                                                            val newId = (latestParticles.maxOfOrNull { it.id } ?: 0) + 1
                                                            val newParticle = ParticleRecord(
                                                                id = newId,
                                                                x = bmpPt.x,
                                                                y = bmpPt.y,
                                                                radiusPx = defaultRadius,
                                                                diameterRealWorld = realWorldDia,
                                                                isManual = true
                                                            )
                                                            detectedParticles = latestParticles + newParticle
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }
                                            }
                                            startedInCanvas -> {
                                                latestViewRef?.finishSinglePointerGesture(lastPos.x, lastPos.y)
                                            }
                                        }
                                    }
                                }
                            }
                    )
                }

                // Compact Top-End Zoom Level Pill & 1x Reset Button (shown whenever zoomed past 1.05x)
                androidx.compose.animation.AnimatedVisibility(
                    visible = isImageLoaded && zoomState.isZoomed,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 4.dp)
                ) {
                    Surface(
                        onClick = { resetZoomSmoothly() },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("zoom_reset_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = RulerZoomTransform.formatZoomLabel(zoomState.zoomScale),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "Reset zoom to 1x",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.inversePrimary
                            )
                        }
                    }
                }

                // Loading Indicator
                if (isAnalyzingParticles) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Text("Splitting clusters & detecting...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                // Calibrate Done Action Button
                if (selectedMode == MeasurementMode.CALIBRATE) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (pendingCalibrationPixelDistance > 0) {
                                calibrationInputValue = ""
                                showCalibrationDialog = true
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp),
                        icon = { Icon(Icons.Default.Refresh, contentDescription = "Done") },
                        text = { Text("Done / Set Length") },
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                }

                // Determine whether the 45° Shift Lock FAB should be displayed
                val showShiftSnapFab = (selectedMode == MeasurementMode.LINE || selectedMode == MeasurementMode.CALIBRATE) &&
                    (!isImageLoaded || (!isTouchFixActive && !isLassoModeActive))

                // Floating Manual Logging Control Pill (ImageJ-style particle-by-particle logging)
                val showManualLoggingPill = isImageLoaded &&
                    (selectedMode == MeasurementMode.LINE || selectedMode == MeasurementMode.CIRCLE) &&
                    !isTouchFixActive &&
                    !isLassoModeActive
                if (showManualLoggingPill) {
                    val ppu = customPixelsPerMm
                    val hasDraft = if (selectedMode == MeasurementMode.LINE) {
                        draftLineStart != null && draftLineEnd != null && draftLineLengthPx > 0.5f
                    } else {
                        draftCircleCenter != null && draftCircleRadiusPx > 0.5f
                    }
                    val draftDisplayText = when {
                        !hasDraft -> "Draw on a particle"
                        ppu == null || ppu <= 0f -> "Calibrate first"
                        selectedMode == MeasurementMode.LINE -> {
                            "Ø ${String.format(Locale.US, "%.1f", draftLineLengthPx / ppu)} $selectedUnit"
                        }
                        else -> {
                            "Ø ${String.format(Locale.US, "%.1f", (draftCircleRadiusPx * 2f) / ppu)} $selectedUnit"
                        }
                    }
                    val hasManualToUndo = detectedParticles.any { it.isManual }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 8.dp, end = if (showShiftSnapFab) 76.dp else 8.dp, bottom = 12.dp)
                            .testTag("manual_logging_pill"),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = draftDisplayText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasDraft) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .widthIn(min = 48.dp, max = 104.dp)
                                    .padding(start = 4.dp)
                            )

                            FilledTonalButton(
                                onClick = {
                                    if (selectedMode == MeasurementMode.LINE) {
                                        val s = draftLineStart
                                        val e = draftLineEnd
                                        if (s != null && e != null) {
                                            recordDraftLine(s, e)
                                        }
                                    } else {
                                        val c = draftCircleCenter
                                        if (c != null && draftCircleRadiusPx > 0.5f) {
                                            recordDraftCircle(c, draftCircleRadiusPx)
                                        }
                                    }
                                },
                                enabled = hasDraft,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_record_manual_particle")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Record", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                            }

                            IconButton(
                                onClick = { undoLastManualParticle() },
                                enabled = hasManualToUndo,
                                modifier = Modifier.testTag("btn_undo_manual_particle")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Undo last manual particle",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Surface(
                                onClick = { autoLogManualOnRelease = !autoLogManualOnRelease },
                                shape = RoundedCornerShape(16.dp),
                                color = if (autoLogManualOnRelease) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (autoLogManualOnRelease) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chip_auto_log_toggle")
                            ) {
                                Text(
                                    text = "Auto",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (autoLogManualOnRelease) FontWeight.Bold else FontWeight.Medium,
                                    color = if (autoLogManualOnRelease) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Shift / Orthogonal Lock Floating Action Button (only in LINE or CALIBRATE mode)
                if (showShiftSnapFab) {
                    FloatingActionButton(
                        onClick = { isShiftModifierActive = !isShiftModifierActive },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .testTag("fab_shift_orthogonal_snap"),
                        containerColor = if (isShiftModifierActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isShiftModifierActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Icon(
                            imageVector = if (isShiftModifierActive) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = if (isShiftModifierActive) "Shift Snap ON (45° Orthogonal Lock)" else "Shift Snap OFF",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Interactive Real-Time Tuning Panel (Collapsible, below the image)
            if (backgroundImageBitmap != null && (detectedParticles.isNotEmpty() || showParticleOverlay || isTuningPanelExpanded)) {
                val liveSummary = remember(detectedParticles, selectedUnit, customPixelsPerMm) {
                    ParticleAnalyzer.computeSummary(
                        particles = detectedParticles,
                        unit = selectedUnit,
                        pixelsPerUnit = customPixelsPerMm ?: 1f
                    )
                }
                ParticleTuningPanel(
                    params = tuningParams,
                    onParamsChange = { updated ->
                        tuningParams = updated
                        userTriggeredTuningChange++
                    },
                    onAutoOtsu = {
                        backgroundImageBitmap?.let { bmp ->
                            val otsu = ParticleAnalyzer.computeOtsuThreshold(bmp)
                            tuningParams = tuningParams.copy(darknessThreshold = otsu)
                            userTriggeredTuningChange++
                        }
                    },
                    isExpanded = isTuningPanelExpanded,
                    onToggleExpand = { isTuningPanelExpanded = !isTuningPanelExpanded },
                    onReDetect = { runAutoMeasure(showSummaryOnComplete = false) },
                    onResetDefaults = {
                        val otsu = backgroundImageBitmap?.let { ParticleAnalyzer.computeOtsuThreshold(it) } ?: 128
                        tuningParams = ParticleDetectionParams(
                            minRadiusPx = 6f,
                            maxRadiusPx = 55f,
                            darknessThreshold = otsu,
                            separationFactor = 0.50f,
                            circularityThreshold = 0.55f,
                            excludeEdges = true,
                            detectBrightParticles = false,
                            exclusionZones = scaleBarExclusionRect?.let { listOf(it) } ?: emptyList()
                        )
                        userTriggeredTuningChange++
                    },
                    isTouchFixActive = isTouchFixActive,
                    onToggleTouchFix = {
                        isTouchFixActive = !isTouchFixActive
                        if (isTouchFixActive) {
                            isLassoModeActive = false
                            showParticleOverlay = true
                        }
                    },
                    showParticleIds = particleLabelMode != ParticleLabelMode.NONE,
                    onToggleShowIds = {
                        val nextMode = if (particleLabelMode == ParticleLabelMode.NONE) {
                            ParticleLabelMode.ID_ONLY
                        } else {
                            ParticleLabelMode.NONE
                        }
                        updateParticleLabelMode(nextMode)
                    },
                    summary = liveSummary,
                    unit = selectedUnit,
                    pixelsPerUnit = customPixelsPerMm,
                    isAnalyzing = isAnalyzingParticles
                )
            }
        }
    }
}

/**
 * Compact, collapsible real-time parameter tuning panel for nanoparticle auto-detection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParticleTuningPanel(
    params: ParticleDetectionParams,
    onParamsChange: (ParticleDetectionParams) -> Unit,
    onAutoOtsu: () -> Unit,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onReDetect: () -> Unit,
    onResetDefaults: () -> Unit,
    isTouchFixActive: Boolean,
    onToggleTouchFix: () -> Unit,
    showParticleIds: Boolean,
    onToggleShowIds: () -> Unit,
    summary: ParticleAnalysisSummary,
    unit: String,
    pixelsPerUnit: Float?,
    isAnalyzing: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            // Header Bar with Live Mean ± SD Statistics
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "Tuning",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Real-Time CV Tuning",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Text("N = ${summary.count}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (summary.count > 0) {
                        Text(
                            text = "Mean: ${"%.2f".format(summary.meanDiameter)} ± ${"%.2f".format(summary.stdDevDiameter)} $unit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onReDetect,
                        enabled = !isAnalyzing
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Re-detect",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleExpand
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Expandable Real-Time Sliders & Controls (Height-capped and scrollable so canvas stays large)
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Quick Mode & Display Chips: TEM/SEM Polarity, Exclude Edges, Show IDs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = params.detectBrightParticles,
                            onClick = {
                                onParamsChange(params.copy(detectBrightParticles = !params.detectBrightParticles))
                            },
                            label = {
                                Text(
                                    text = if (params.detectBrightParticles) "SEM (Bright)" else "TEM (Dark)",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                        FilterChip(
                            selected = params.excludeEdges,
                            onClick = {
                                onParamsChange(params.copy(excludeEdges = !params.excludeEdges))
                            },
                            label = {
                                Text(
                                    text = "Exclude Edges",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                        FilterChip(
                            selected = showParticleIds,
                            onClick = onToggleShowIds,
                            label = {
                                Text(
                                    text = "Show IDs",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }

                    // 1. Intensity Threshold (Darkness for TEM / Brightness for SEM: 0f..255f)
                    val currentDarkness = (params.darknessThreshold ?: 128).coerceIn(0, 255)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (params.detectBrightParticles) {
                                    "Brightness Threshold: $currentDarkness / 255"
                                } else {
                                    "Darkness Threshold: $currentDarkness / 255"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            TextButton(
                                onClick = onAutoOtsu,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 32.dp)
                            ) {
                                Text("Auto Otsu", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        Slider(
                            value = currentDarkness.toFloat(),
                            onValueChange = {
                                onParamsChange(params.copy(darknessThreshold = it.roundToInt().coerceIn(0, 255)))
                            },
                            valueRange = 0f..255f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 2. Particle Diameter Filter (RangeSlider: Min to Max Size)
                    val minDiaPx = (params.minRadiusPx * 2f).coerceIn(4f, 200f)
                    val maxDiaPx = (params.maxRadiusPx * 2f).coerceIn(minDiaPx + 2f, 240f)
                    val physicalRangeLabel = if (pixelsPerUnit != null && pixelsPerUnit > 0f) {
                        "${"%.1f".format(minDiaPx / pixelsPerUnit)}–${"%.1f".format(maxDiaPx / pixelsPerUnit)} $unit"
                    } else {
                        "Min–Max Filter"
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Particle Diameter: ${minDiaPx.toInt()}–${maxDiaPx.toInt()} px",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = physicalRangeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        RangeSlider(
                            value = minDiaPx..maxDiaPx,
                            onValueChange = { range ->
                                val newMinR = (range.start / 2f).coerceAtLeast(2f)
                                val newMaxR = (range.endInclusive / 2f).coerceAtLeast(newMinR + 1f)
                                onParamsChange(
                                    params.copy(
                                        minRadiusPx = newMinR,
                                        maxRadiusPx = newMaxR
                                    )
                                )
                            },
                            valueRange = 4f..240f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 3. Cluster Separation (0.1f..0.9f)
                    val clusterSeparationVal = params.separationFactor.coerceIn(0.1f, 0.9f)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cluster Separation: ${"%.2f".format(clusterSeparationVal)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = "0.1 (Split) – 0.9 (Merge)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Slider(
                            value = clusterSeparationVal,
                            onValueChange = { v ->
                                val coerced = v.coerceIn(0.1f, 0.9f)
                                onParamsChange(params.copy(separationFactor = coerced))
                            },
                            valueRange = 0.1f..0.9f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 4. Circularity Filter (0.20f..0.90f)
                    val circularityVal = params.circularityThreshold.coerceIn(0.20f, 0.90f)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Circularity Filter: ${"%.2f".format(circularityVal)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = "0.2 (Irregular) – 0.9 (Round)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Slider(
                            value = circularityVal,
                            onValueChange = { v ->
                                val coerced = v.coerceIn(0.20f, 0.90f)
                                onParamsChange(params.copy(circularityThreshold = coerced))
                            },
                            valueRange = 0.20f..0.90f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Compact single-line Action buttons row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onResetDefaults,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = isTouchFixActive,
                                onClick = onToggleTouchFix,
                                label = {
                                    Text(
                                        text = "Tap Edit",
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            )

                            Button(
                                onClick = onReDetect,
                                enabled = !isAnalyzing,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Detect",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Converts screen pixel distance to physical millimeters based on hardware display DPI.
 */
fun pxToMm(px: Float, xdpi: Float): Float = (px / xdpi) * 25.4f

/**
 * Converts screen pixel area to physical square millimeters based on hardware display DPI.
 */
fun pxAreaToMm2(pxArea: Float, xdpi: Float): Float = pxArea * ((25.4f / xdpi) * (25.4f / xdpi))

/**
 * Mathematically snaps the line endpoint from [start] to [current] to the nearest 45-degree angle
 * (horizontal, vertical, or perfect diagonals) while preserving the exact drag distance.
 *
 * @param start The fixed start point of the line or opposite handle
 * @param current The current raw touch position of the dragged endpoint
 * @return The 45-degree snapped endpoint [Offset]
 */
fun calculateSnappedEndPoint(start: Offset, current: Offset): Offset {
    val distance = hypot(current.x - start.x, current.y - start.y)
    val rawAngle = atan2(current.y - start.y, current.x - start.x)
    val snappedAngle = round(rawAngle / (PI / 4.0)) * (PI / 4.0)
    return Offset(
        x = start.x + distance * cos(snappedAngle).toFloat(),
        y = start.y + distance * sin(snappedAngle).toFloat()
    )
}

@Composable
private fun ToolbarDropdownButton(
    label: String,
    highlighted: Boolean,
    showSpinner: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (showSpinner) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (highlighted) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/**
 * Computes the uniform ContentScale.Fit scale factor mapping rotated bitmap space into canvas view space.
 */
fun calculateFitScale(
    viewWidth: Float,
    viewHeight: Float,
    bitmapWidth: Float,
    bitmapHeight: Float,
    imageRotation: Float = 0f
): Float {
    if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0f || bitmapHeight <= 0f) return 1f
    val rotatedBmpWidth = if (imageRotation % 180f != 0f) bitmapHeight else bitmapWidth
    val rotatedBmpHeight = if (imageRotation % 180f != 0f) bitmapWidth else bitmapHeight
    if (rotatedBmpWidth <= 0f || rotatedBmpHeight <= 0f) return 1f
    return min(viewWidth / rotatedBmpWidth, viewHeight / rotatedBmpHeight)
}

/**
 * Inverse-transforms a touch coordinate in View space back into original Bitmap pixel coordinates,
 * matching the exact rotation and ContentScale.Fit transform used by [MeasurementCanvasView] and Freehand Lasso.
 */
fun screenToBitmapOffset(
    pt: Offset,
    viewWidth: Float,
    viewHeight: Float,
    bitmapWidth: Float,
    bitmapHeight: Float,
    imageRotation: Float = 0f
): Offset? {
    if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0f || bitmapHeight <= 0f) return null
    val scale = calculateFitScale(viewWidth, viewHeight, bitmapWidth, bitmapHeight, imageRotation)
    if (scale <= 0f) return null
    val rotRad = Math.toRadians(imageRotation.toDouble())
    val cosRot = cos(rotRad).toFloat()
    val sinRot = sin(rotRad).toFloat()
    val rx = (pt.x - viewWidth / 2f) / scale
    val ry = (pt.y - viewHeight / 2f) / scale
    val dx0 = rx * cosRot + ry * sinRot
    val dy0 = -rx * sinRot + ry * cosRot
    return Offset(
        x = (dx0 + bitmapWidth / 2f).coerceIn(0f, bitmapWidth),
        y = (dy0 + bitmapHeight / 2f).coerceIn(0f, bitmapHeight)
    )
}

/**
 * Data model for nanoparticle measurement and statistical export.
 *
 * @param id Unique particle identifier
 * @param center 2D centroid offset in bitmap coordinate space
 * @param radius Fitted radius in pixel units
 * @param area Contour area in square pixels
 * @param diameterNm Scientifically calculated equivalent diameter in nanometers (or calibrated units)
 * @param areaNm2 Real-world cross-sectional area in square nanometers (or calibrated units squared)
 * @param contourPoints Irregular boundary vertices in bitmap space (if available from OpenCV contour tracing)
 * @param manualShapeType Origin shape type: `"CONTOUR"`, `"LASSO"`, `"LINE"`, or `"CIRCLE"`
 * @param lineStart Optional start endpoint in bitmap space for `"LINE"` measurements
 * @param lineEnd Optional end endpoint in bitmap space for `"LINE"` measurements
 */
data class Particle(
    val id: Int,
    val center: Offset,
    val radius: Float,
    val area: Float,
    val diameterNm: Float,
    val areaNm2: Float,
    val contourPoints: List<Offset> = emptyList(),
    val manualShapeType: String = "CONTOUR",
    val lineStart: Offset? = null,
    val lineEnd: Offset? = null
)

/**
 * Calculates the scaling factor between the drawn Canvas image (using ContentScale.Fit) and the actual Bitmap:
 * `imageScaleRatio = bitmap.width.toFloat() / renderedImageWidth`
 */
fun calculateImageScaleRatio(
    bitmapWidth: Int,
    bitmapHeight: Int,
    canvasWidth: Float,
    canvasHeight: Float,
    imageRotation: Float = 0f
): Float {
    val effectiveBmpWidth = if (imageRotation % 180f != 0f) bitmapHeight.toFloat() else bitmapWidth.toFloat()
    val effectiveBmpHeight = if (imageRotation % 180f != 0f) bitmapWidth.toFloat() else bitmapHeight.toFloat()
    if (effectiveBmpWidth <= 0f || effectiveBmpHeight <= 0f || canvasWidth <= 0f || canvasHeight <= 0f) {
        return 1f
    }
    val fitScale = min(canvasWidth / effectiveBmpWidth, canvasHeight / effectiveBmpHeight)
    val renderedImageWidth = effectiveBmpWidth * fitScale
    return if (renderedImageWidth > 0f) effectiveBmpWidth / renderedImageWidth else 1f
}

/**
 * Converts a calibration line drawn in Screen/Canvas pixels to true Bitmap pixel length
 * and computes the calibration factor (`px/nm`).
 */
fun calculateBitmapCalibrationFactor(
    screenLineLength: Float,
    inputtedNanometers: Float,
    bitmapWidth: Int,
    bitmapHeight: Int,
    canvasWidth: Float,
    canvasHeight: Float,
    imageRotation: Float = 0f
): Float {
    if (inputtedNanometers <= 0f) return 1f
    val imageScaleRatio = calculateImageScaleRatio(
        bitmapWidth = bitmapWidth,
        bitmapHeight = bitmapHeight,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        imageRotation = imageRotation
    )
    val trueBitmapLineLength = screenLineLength * imageScaleRatio
    return trueBitmapLineLength / inputtedNanometers
}

/**
 * Converts a [ParticleRecord] to an export-ready [Particle] using the Bitmap-space scale calibration [pixelsPerUnit] (`pxPerNm`).
 * - `Area_nm2 = contourArea / (pxPerNm * pxPerNm)`
 * - `Diameter_nm = 2 * sqrt(Area_nm2 / PI)`
 */
fun ParticleRecord.toParticle(pixelsPerUnit: Float = 1f): Particle {
    val pxPerNm = if (pixelsPerUnit > 0f) pixelsPerUnit.toDouble() else 1.0
    val contourArea = areaPx.toDouble()
    val areaNm2 = (contourArea / (pxPerNm * pxPerNm)).toFloat()
    val diameterNm = (2.0 * sqrt(areaNm2.toDouble() / PI)).toFloat()
    return Particle(
        id = id,
        center = Offset(x, y),
        radius = radiusPx,
        area = areaPx,
        diameterNm = diameterNm,
        areaNm2 = areaNm2,
        contourPoints = contourPoints,
        manualShapeType = manualShapeType,
        lineStart = lineStart,
        lineEnd = lineEnd
    )
}

/**
 * Generates an Excel-compatible CSV string containing individual particle metrics:
 * ID, Diameter (nm), and Area (nm^2).
 */
fun generateCsvData(particles: List<Particle>): String {
    val sb = StringBuilder()
    sb.append("Particle ID,Diameter (nm),Area (nm^2)\n")
    for (p in particles) {
        sb.append("${p.id},${String.format(Locale.US, "%.2f", p.diameterNm)},${String.format(Locale.US, "%.2f", p.areaNm2)}\n")
    }
    return sb.toString()
}

/**
 * Placement strategy for rendering particle labels cleanly relative to particle geometry.
 */
internal enum class ParticleLabelPlacement {
    CENTER_ABOVE,
    CENTER_INSIDE_OR_BESIDE,
    BESIDE
}

/**
 * Formats a calibrated particle diameter concisely for on-canvas and exported bitmap labels
 * (e.g., `18.4 nm`, `2.45 µm`, `124 px`).
 */
fun formatCompactDiameter(value: Float, unit: String): String {
    val cleanUnit = unit.trim().ifEmpty { "nm" }
    val safeVal = if (value.isFinite() && value >= 0f) value else 0f
    val formatted = when {
        cleanUnit == "px" -> if (safeVal >= 10f) "${safeVal.roundToInt()}" else String.format(Locale.US, "%.1f", safeVal)
        safeVal >= 10f -> String.format(Locale.US, "%.1f", safeVal)
        else -> String.format(Locale.US, "%.2f", safeVal)
    }
    return "$formatted $cleanUnit"
}

/**
 * Returns the 0, 1, or 2 label lines for a particle under [labelMode].
 */
fun formatParticleLabelLines(
    id: Int,
    diameterValue: Float,
    unit: String,
    labelMode: ParticleLabelMode,
    isManual: Boolean = false,
    isContourOrLasso: Boolean = false
): List<String> {
    val idText = if (isManual && isContourOrLasso) "#${id}M" else "#$id"
    return when (labelMode) {
        ParticleLabelMode.NONE -> emptyList()
        ParticleLabelMode.ID_ONLY -> listOf(idText)
        ParticleLabelMode.SIZE_ONLY -> listOf(formatCompactDiameter(diameterValue, unit))
        ParticleLabelMode.ID_AND_SIZE -> listOf(idText, formatCompactDiameter(diameterValue, unit))
    }
}

internal data class ParticleLabelBox(
    val left: Float,
    val top: Float,
    val maxLineWidth: Float,
    val totalHeight: Float,
    val lineGap: Float,
    val edgePad: Float,
    val lineSizes: List<Float>,
    val lineMetrics: List<Pair<android.graphics.Paint.FontMetrics, Float>>
)

internal fun computeParticleLabelBox(
    lines: List<String>,
    anchorX: Float,
    anchorY: Float,
    placement: ParticleLabelPlacement,
    particleRadiusPx: Float,
    primaryTextSizePx: Float,
    containerWidth: Float,
    containerHeight: Float,
    measurePaint: android.graphics.Paint
): ParticleLabelBox? {
    if (lines.isEmpty() || containerWidth <= 0f || containerHeight <= 0f) return null

    val lineSizes = lines.mapIndexed { idx, _ ->
        if (idx == 0) primaryTextSizePx else max(primaryTextSizePx * 0.84f, 8f)
    }
    val lineWidths = lines.mapIndexed { idx, text ->
        measurePaint.textSize = lineSizes[idx]
        max(measurePaint.measureText(text), text.length * lineSizes[idx] * 0.52f)
    }
    val maxLineW = lineWidths.maxOrNull() ?: 0f
    val lineMetrics = lines.mapIndexed { idx, _ ->
        measurePaint.textSize = lineSizes[idx]
        val fm = measurePaint.fontMetrics
        val rawH = fm.descent - fm.ascent
        val safeH = if (rawH > 1f) rawH else lineSizes[idx] * 1.15f
        val safeFm = if (rawH > 1f) fm else android.graphics.Paint.FontMetrics().apply {
            ascent = -lineSizes[idx] * 0.9f
            descent = lineSizes[idx] * 0.25f
        }
        safeFm to safeH
    }
    val lineGap = if (lines.size > 1) max(2f, primaryTextSizePx * 0.12f) else 0f
    val totalHeight = lineMetrics.sumOf { it.second.toDouble() }.toFloat() + lineGap * (lines.size - 1)
    val edgePad = max(4f, primaryTextSizePx * 0.25f)
    val sideGap = max(4f, primaryTextSizePx * 0.35f)

    val drawInside = placement == ParticleLabelPlacement.CENTER_INSIDE_OR_BESIDE &&
        maxLineW <= particleRadiusPx * 1.85f &&
        totalHeight <= particleRadiusPx * 1.85f

    var boxLeft = when {
        placement == ParticleLabelPlacement.CENTER_ABOVE || drawInside -> anchorX - maxLineW / 2f
        else -> {
            val rightLeft = anchorX + particleRadiusPx + sideGap
            if (rightLeft + maxLineW > containerWidth - edgePad && anchorX - particleRadiusPx - sideGap - maxLineW >= edgePad) {
                anchorX - particleRadiusPx - sideGap - maxLineW
            } else {
                rightLeft
            }
        }
    }

    var boxTop = when {
        placement == ParticleLabelPlacement.CENTER_ABOVE -> anchorY - totalHeight
        else -> anchorY - totalHeight / 2f
    }

    boxLeft = boxLeft.coerceIn(edgePad, max(edgePad, containerWidth - edgePad - maxLineW))
    boxTop = boxTop.coerceIn(edgePad, max(edgePad, containerHeight - edgePad - totalHeight))

    return ParticleLabelBox(
        left = boxLeft,
        top = boxTop,
        maxLineWidth = maxLineW,
        totalHeight = totalHeight,
        lineGap = lineGap,
        edgePad = edgePad,
        lineSizes = lineSizes,
        lineMetrics = lineMetrics
    )
}

/**
 * Draws crisp high-contrast white text with a dark outline halo, supporting stacked 2-line layouts
 * and clamping coordinates within [containerWidth] x [containerHeight] so edge particles never clip.
 */
internal fun drawParticleLabel(
    canvas: android.graphics.Canvas,
    lines: List<String>,
    anchorX: Float,
    anchorY: Float,
    placement: ParticleLabelPlacement,
    particleRadiusPx: Float,
    primaryTextSizePx: Float,
    containerWidth: Float,
    containerHeight: Float,
    haloPaint: android.graphics.Paint,
    fillPaint: android.graphics.Paint
) {
    val box = computeParticleLabelBox(
        lines = lines,
        anchorX = anchorX,
        anchorY = anchorY,
        placement = placement,
        particleRadiusPx = particleRadiusPx,
        primaryTextSizePx = primaryTextSizePx,
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        measurePaint = fillPaint
    ) ?: return

    val boxCenterX = box.left + box.maxLineWidth / 2f
    var cursorTop = box.top

    lines.forEachIndexed { idx, line ->
        val sz = box.lineSizes[idx]
        val (fm, lineH) = box.lineMetrics[idx]
        val baselineY = cursorTop - fm.ascent

        haloPaint.textSize = sz
        haloPaint.strokeWidth = max(2.2f, sz * 0.22f)
        haloPaint.textAlign = android.graphics.Paint.Align.CENTER

        fillPaint.textSize = sz
        fillPaint.textAlign = android.graphics.Paint.Align.CENTER

        canvas.drawText(line, boxCenterX, baselineY, haloPaint)
        canvas.drawText(line, boxCenterX, baselineY, fillPaint)

        cursorTop += lineH + box.lineGap
    }
}

/**
 * Generates an annotated high-resolution [Bitmap] copy of [baseBitmap] with outlines/contours,
 * center dots, and optional particle labels formatted according to [labelMode] and [unit],
 * scaled proportional to image resolution and clamped inside bitmap bounds.
 */
fun generateAnnotatedBitmap(
    baseBitmap: Bitmap,
    particles: List<Particle>,
    labelMode: ParticleLabelMode = ParticleLabelMode.ID_ONLY,
    unit: String = "nm"
): Bitmap {
    val annotated = Bitmap.createBitmap(baseBitmap.width, baseBitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(annotated)
    canvas.drawBitmap(baseBitmap, 0f, 0f, null)

    val width = baseBitmap.width.toFloat()
    val height = baseBitmap.height.toFloat()
    val baseDim = min(width, height)
    val strokeWidth = max(2f, baseDim / 200f)
    val dotRadius = max(3f, baseDim / 150f)
    val textSize = max(14f, baseDim / 35f)

    val contourPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#00E676") // High-contrast green
        style = android.graphics.Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }

    val manualCyanPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#00E5FF") // High-contrast cyan
        style = android.graphics.Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }

    val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#00E5FF") // High-contrast cyan
        style = android.graphics.Paint.Style.FILL
    }

    val haloPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(230, 0, 0, 0)
        style = android.graphics.Paint.Style.STROKE
        strokeJoin = android.graphics.Paint.Join.ROUND
        strokeCap = android.graphics.Paint.Cap.ROUND
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }

    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = android.graphics.Paint.Style.FILL
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }

    for (p in particles) {
        val shapeType = p.manualShapeType.uppercase(Locale.US)
        val labelLines = formatParticleLabelLines(
            id = p.id,
            diameterValue = p.diameterNm,
            unit = unit,
            labelMode = labelMode
        )

        when {
            shapeType == "LINE" && p.lineStart != null && p.lineEnd != null -> {
                val p1 = p.lineStart
                val p2 = p.lineEnd
                canvas.drawLine(p1.x, p1.y, p2.x, p2.y, manualCyanPaint)
                val dx = p2.x - p1.x
                val dy = p2.y - p1.y
                val len = hypot(dx, dy)
                if (len > 1f) {
                    val px = -dy / len
                    val py = dx / len
                    val tickLen = max(6f, strokeWidth * 3f)
                    canvas.drawLine(
                        p1.x - px * tickLen, p1.y - py * tickLen,
                        p1.x + px * tickLen, p1.y + py * tickLen,
                        manualCyanPaint
                    )
                    canvas.drawLine(
                        p2.x - px * tickLen, p2.y - py * tickLen,
                        p2.x + px * tickLen, p2.y + py * tickLen,
                        manualCyanPaint
                    )
                }
                if (labelLines.isNotEmpty()) {
                    drawParticleLabel(
                        canvas = canvas,
                        lines = labelLines,
                        anchorX = p.center.x,
                        anchorY = p.center.y - max(6f, textSize * 0.4f),
                        placement = ParticleLabelPlacement.CENTER_ABOVE,
                        particleRadiusPx = len * 0.5f,
                        primaryTextSizePx = textSize,
                        containerWidth = width,
                        containerHeight = height,
                        haloPaint = haloPaint,
                        fillPaint = textPaint
                    )
                }
            }
            shapeType == "CIRCLE" -> {
                canvas.drawCircle(p.center.x, p.center.y, p.radius, manualCyanPaint)
                canvas.drawCircle(p.center.x, p.center.y, dotRadius, dotPaint)
                if (labelLines.isNotEmpty()) {
                    drawParticleLabel(
                        canvas = canvas,
                        lines = labelLines,
                        anchorX = p.center.x,
                        anchorY = p.center.y,
                        placement = ParticleLabelPlacement.CENTER_INSIDE_OR_BESIDE,
                        particleRadiusPx = p.radius,
                        primaryTextSizePx = textSize,
                        containerWidth = width,
                        containerHeight = height,
                        haloPaint = haloPaint,
                        fillPaint = textPaint
                    )
                }
            }
            else -> {
                if (p.contourPoints.size >= 3) {
                    val path = android.graphics.Path()
                    path.moveTo(p.contourPoints[0].x, p.contourPoints[0].y)
                    for (i in 1 until p.contourPoints.size) {
                        path.lineTo(p.contourPoints[i].x, p.contourPoints[i].y)
                    }
                    path.close()
                    canvas.drawPath(path, contourPaint)
                } else {
                    canvas.drawCircle(p.center.x, p.center.y, p.radius, contourPaint)
                }

                // Draw center dot
                canvas.drawCircle(p.center.x, p.center.y, dotRadius, dotPaint)

                if (labelLines.isNotEmpty()) {
                    drawParticleLabel(
                        canvas = canvas,
                        lines = labelLines,
                        anchorX = p.center.x,
                        anchorY = p.center.y,
                        placement = ParticleLabelPlacement.CENTER_INSIDE_OR_BESIDE,
                        particleRadiusPx = p.radius,
                        primaryTextSizePx = textSize,
                        containerWidth = width,
                        containerHeight = height,
                        haloPaint = haloPaint,
                        fillPaint = textPaint
                    )
                }
            }
        }
    }

    return annotated
}

/**
 * Saves [bitmap] to the device's Pictures gallery using Android's MediaStore API (Android 10+ compatible).
 */
fun saveAnnotatedBitmapToGallery(
    context: Context,
    bitmap: Bitmap,
    filenamePrefix: String = "Nanoparticles_Annotated"
): Boolean {
    return try {
        val filename = "${filenamePrefix}_${System.currentTimeMillis()}.png"
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: return false

        val compressedOk = resolver.openOutputStream(imageUri)?.use { outputStream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        } ?: false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(imageUri, contentValues, null, null)
        }

        compressedOk
    } catch (e: Exception) {
        false
    }
}
