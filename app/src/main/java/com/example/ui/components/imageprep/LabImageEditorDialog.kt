package com.example.ui.components.imageprep

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private val WorkspaceBg = Color(0xFF111827)
private val WorkspaceSurface = Color(0xFF1F2937)
private val WorkspaceBorder = Color(0xFF374151)
private val WorkspaceTextPrimary = Color(0xFFF9FAFB)
private val WorkspaceTextSecondary = Color(0xFF9CA3AF)
private val TrueColorGreenBg = Color(0xFF064E3B)
private val TrueColorGreenFg = Color(0xFFA7F3D0)
private val TrueColorGreenBorder = Color(0xFF10B981)
private val MaskScrim = Color(0xAA030712)

private enum class DragHandle {
    TL, TR, BR, BL,
    TOP_EDGE, RIGHT_EDGE, BOTTOM_EDGE, LEFT_EDGE
}

/**
 * Full-screen LabRAC document/spectrum crop & 4-corner perspective straightener dialog.
 */
@Composable
fun LabImageEditorDialog(
    sourceUri: Uri,
    mode: ImagePrepMode,
    onDismiss: () -> Unit,
    onApplied: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(sourceUri) { mutableStateOf(true) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    var cropMode by remember { mutableStateOf(ImageCropMode.PERSPECTIVE) }
    var quad by remember { mutableStateOf(NormQuad.DEFAULT) }
    var rotate90Steps by remember { mutableIntStateOf(0) }
    var fineTiltDeg by remember { mutableFloatStateOf(0f) }
    var enhanceScan by remember(mode) { mutableStateOf(false) }

    val displayBitmap = remember(sourceBitmap, rotate90Steps) {
        val base = sourceBitmap ?: return@remember null
        if (rotate90Steps % 4 == 0) base else LabImageProcessor.rotateBitmap90(base, rotate90Steps)
    }

    LaunchedEffect(sourceUri) {
        isLoading = true
        loadError = null
        val loaded = LabImageProcessor.loadBitmapUpright(context, sourceUri)
        if (loaded == null) {
            loadError = "Unable to decode selected image."
        }
        sourceBitmap = loaded
        isLoading = false
    }

    // Recycle temporary rotated bitmaps on change/dispose without recycling the base bitmap early
    DisposableEffect(displayBitmap, sourceBitmap) {
        onDispose {
            if (displayBitmap != null && displayBitmap !== sourceBitmap && !displayBitmap.isRecycled) {
                displayBitmap.recycle()
            }
        }
    }
    DisposableEffect(sourceBitmap) {
        onDispose {
            if (sourceBitmap != null && !sourceBitmap!!.isRecycled) {
                sourceBitmap!!.recycle()
            }
        }
    }

    val effectiveEnhance = mode.allowsScanEnhance && enhanceScan
    val enhanceColorFilter = remember(effectiveEnhance) {
        if (effectiveEnhance) {
            val cm = LabImageProcessor.buildScanEnhanceColorMatrix()
            ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(cm.array))
        } else {
            null
        }
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(WorkspaceBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("lab_image_editor_dialog")
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    enabled = !isProcessing,
                    modifier = Modifier.testTag("image_editor_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = WorkspaceTextPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "Crop & Straighten",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = WorkspaceTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (mode == ImagePrepMode.COLOR_ACCURATE) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TrueColorGreenBg,
                            border = BorderStroke(1.dp, TrueColorGreenBorder.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = TrueColorGreenFg,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "True Color Locked · Lossless PNG",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.sp
                                    ),
                                    color = TrueColorGreenFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val base = sourceBitmap ?: return@Button
                        if (isProcessing) return@Button
                        isProcessing = true
                        scope.launch {
                            val params = ImagePrepParams(
                                mode = mode,
                                cropMode = cropMode,
                                quad = if (cropMode == ImageCropMode.RECT_CROP) quad.toBoundingRectQuad() else quad,
                                rotate90Steps = rotate90Steps,
                                fineTiltDeg = if (cropMode == ImageCropMode.RECT_CROP) fineTiltDeg else 0f,
                                enhanceScan = effectiveEnhance
                            )
                            val savedUri = LabImageProcessor.processAndSave(context, base, params)
                            isProcessing = false
                            if (savedUri != null) {
                                onApplied(savedUri)
                            } else {
                                loadError = "Failed to save processed image."
                            }
                        }
                    },
                    enabled = sourceBitmap != null && !isLoading && !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("image_editor_apply_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = "Apply",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Segmented Mode Switch
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = WorkspaceSurface,
                border = BorderStroke(1.dp, WorkspaceBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EditorSegmentButton(
                        label = "Perspective (4-Corner)",
                        icon = Icons.Default.GridOn,
                        selected = cropMode == ImageCropMode.PERSPECTIVE,
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("editor_mode_perspective"),
                        onClick = { cropMode = ImageCropMode.PERSPECTIVE }
                    )
                    EditorSegmentButton(
                        label = "Rect Crop",
                        icon = Icons.Default.Crop,
                        selected = cropMode == ImageCropMode.RECT_CROP,
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("editor_mode_rect_crop"),
                        onClick = {
                            if (cropMode != ImageCropMode.RECT_CROP) {
                                quad = quad.toBoundingRectQuad()
                                cropMode = ImageCropMode.RECT_CROP
                            }
                        }
                    )
                }
            }

            // Interactive Dark Canvas Workspace
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    loadError != null && displayBitmap == null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = loadError ?: "Unable to load image",
                                color = WorkspaceTextSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = onDismiss) {
                                Text("Close", color = WorkspaceTextPrimary)
                            }
                        }
                    }
                    displayBitmap != null -> {
                        PerspectiveCropCanvas(
                            bitmap = displayBitmap,
                            cropMode = cropMode,
                            quad = quad,
                            fineTiltDeg = if (cropMode == ImageCropMode.RECT_CROP) fineTiltDeg else 0f,
                            colorFilter = enhanceColorFilter,
                            accentColor = if (mode == ImagePrepMode.COLOR_ACCURATE) TrueColorGreenBorder else MaterialTheme.colorScheme.primary,
                            onQuadChange = { quad = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Bottom Tool Strip
            Surface(
                color = WorkspaceSurface,
                border = BorderStroke(1.dp, WorkspaceBorder),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (cropMode == ImageCropMode.RECT_CROP) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Fine Tilt",
                                style = MaterialTheme.typography.labelLarge,
                                color = WorkspaceTextSecondary
                            )
                            Slider(
                                value = fineTiltDeg,
                                onValueChange = { fineTiltDeg = it.coerceIn(-15f, 15f) },
                                valueRange = -15f..15f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = WorkspaceBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("image_editor_tilt_slider")
                            )
                            Surface(
                                onClick = { fineTiltDeg = 0f },
                                shape = RoundedCornerShape(8.dp),
                                color = WorkspaceBg,
                                border = BorderStroke(1.dp, WorkspaceBorder),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%+.1f°", fineTiltDeg),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = WorkspaceTextPrimary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorToolButton(
                            label = "Rotate 90°",
                            icon = Icons.AutoMirrored.Filled.RotateRight,
                            selected = false,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("image_editor_rotate_button"),
                            onClick = {
                                rotate90Steps = (rotate90Steps + 1) % 4
                                quad = NormQuad.DEFAULT
                            }
                        )
                        EditorToolButton(
                            label = "Reset",
                            icon = Icons.Default.Refresh,
                            selected = false,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("image_editor_reset_button"),
                            onClick = {
                                quad = NormQuad.DEFAULT
                                rotate90Steps = 0
                                fineTiltDeg = 0f
                                enhanceScan = false
                            }
                        )
                        if (mode.allowsScanEnhance) {
                            EditorToolButton(
                                label = "Scan Enhance",
                                icon = Icons.Default.AutoFixHigh,
                                selected = enhanceScan,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("image_editor_enhance_chip"),
                                onClick = { enhanceScan = !enhanceScan }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSegmentButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else WorkspaceTextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else WorkspaceTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EditorToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else WorkspaceBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else WorkspaceBorder
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else WorkspaceTextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else WorkspaceTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PerspectiveCropCanvas(
    bitmap: Bitmap,
    cropMode: ImageCropMode,
    quad: NormQuad,
    fineTiltDeg: Float,
    colorFilter: ColorFilter?,
    accentColor: Color,
    onQuadChange: (NormQuad) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 36.dp.toPx() }
    val loupeRadiusPx = with(density) { 48.dp.toPx() }
    val loupeOffsetPx = with(density) { 78.dp.toPx() }
    val paddingPx = with(density) { 20.dp.toPx() }

    var activeHandle by remember { mutableStateOf<DragHandle?>(null) }
    var activeNormPoint by remember { mutableStateOf<Offset?>(null) }
    var dragQuad by remember { mutableStateOf<NormQuad?>(null) }
    val currentQuad by rememberUpdatedState(quad)
    val currentOnQuadChange by rememberUpdatedState(onQuadChange)
    val currentCropMode by rememberUpdatedState(cropMode)
    var latestRect by remember { mutableStateOf(Rect.Zero) }

    Canvas(
        modifier = modifier
            .pointerInput(bitmap.width, bitmap.height) {
                detectDragGestures(
                    onDragStart = { startPos ->
                        val rect = latestRect
                        if (rect.width <= 0f || rect.height <= 0f) return@detectDragGestures
                        val q = currentQuad
                        val handle = findNearestHandle(startPos, rect, q, currentCropMode, hitRadiusPx)
                        activeHandle = handle
                        if (handle != null) {
                            dragQuad = q
                            activeNormPoint = handleNormPoint(q, handle)
                        }
                    },
                    onDragEnd = {
                        activeHandle = null
                        activeNormPoint = null
                        dragQuad = null
                    },
                    onDragCancel = {
                        activeHandle = null
                        activeNormPoint = null
                        dragQuad = null
                    },
                    onDrag = { change, _ ->
                        val handle = activeHandle ?: return@detectDragGestures
                        val rect = latestRect
                        if (rect.width <= 0f || rect.height <= 0f) return@detectDragGestures
                        change.consume()

                        val nx = ((change.position.x - rect.left) / rect.width).coerceIn(0f, 1f)
                        val ny = ((change.position.y - rect.top) / rect.height).coerceIn(0f, 1f)
                        val baseQ = dragQuad ?: currentQuad
                        val nextQuad = updateQuadForDrag(baseQ, handle, Offset(nx, ny), currentCropMode)
                        if (nextQuad.isStrictlyConvex()) {
                            dragQuad = nextQuad
                            activeNormPoint = handleNormPoint(nextQuad, handle)
                            currentOnQuadChange(nextQuad)
                        }
                    }
                )
            }
    ) {
        val availW = (size.width - paddingPx * 2f).coerceAtLeast(1f)
        val availH = (size.height - paddingPx * 2f).coerceAtLeast(1f)
        val bmpAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = availW / availH

        val drawW: Float
        val drawH: Float
        if (bmpAspect > boxAspect) {
            drawW = availW
            drawH = availW / bmpAspect
        } else {
            drawH = availH
            drawW = availH * bmpAspect
        }

        val left = (size.width - drawW) * 0.5f
        val top = (size.height - drawH) * 0.5f
        val imgRect = Rect(left, top, left + drawW, top + drawH)
        latestRect = imgRect

        // Draw source bitmap (optionally fine-tilted in Rect Crop mode + Scan Enhance preview)
        val dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt())
        val dstSize = IntSize(imgRect.width.roundToInt().coerceAtLeast(1), imgRect.height.roundToInt().coerceAtLeast(1))

        if (cropMode == ImageCropMode.RECT_CROP && abs(fineTiltDeg) > 0.05f) {
            withTransform({
                clipRect(imgRect.left, imgRect.top, imgRect.right, imgRect.bottom)
                rotate(degrees = fineTiltDeg, pivot = imgRect.center)
            }) {
                drawImage(
                    image = imageBitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    colorFilter = colorFilter
                )
            }
        } else {
            drawImage(
                image = imageBitmap,
                dstOffset = dstOffset,
                dstSize = dstSize,
                colorFilter = colorFilter
            )
        }

        val q = dragQuad ?: quad
        fun toScreen(n: Offset): Offset = Offset(
            x = imgRect.left + n.x * imgRect.width,
            y = imgRect.top + n.y * imgRect.height
        )

        val pTL = toScreen(q.tl)
        val pTR = toScreen(q.tr)
        val pBR = toScreen(q.br)
        val pBL = toScreen(q.bl)

        // Darkened mask outside selected quad
        val maskPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(imgRect)
            moveTo(pTL.x, pTL.y)
            lineTo(pTR.x, pTR.y)
            lineTo(pBR.x, pBR.y)
            lineTo(pBL.x, pBL.y)
            close()
        }
        drawPath(maskPath, color = MaskScrim)

        // Internal 3×3 perspective gridlines (interpolated across quad)
        val gridStroke = 1.dp.toPx()
        val gridColor = Color.White.copy(alpha = 0.55f)
        for (i in 1..2) {
            val t = i / 3f
            val hStart = toScreen(q.bilerp(0f, t))
            val hEnd = toScreen(q.bilerp(1f, t))
            drawLine(gridColor, hStart, hEnd, strokeWidth = gridStroke)

            val vStart = toScreen(q.bilerp(t, 0f))
            val vEnd = toScreen(q.bilerp(t, 1f))
            drawLine(gridColor, vStart, vEnd, strokeWidth = gridStroke)
        }

        // Quad border outline
        val outlinePath = Path().apply {
            moveTo(pTL.x, pTL.y)
            lineTo(pTR.x, pTR.y)
            lineTo(pBR.x, pBR.y)
            lineTo(pBL.x, pBL.y)
            close()
        }
        drawPath(
            path = outlinePath,
            color = accentColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Edge midpoint grip bars in Rect Crop mode
        if (cropMode == ImageCropMode.RECT_CROP) {
            val barHalf = 14.dp.toPx()
            val barThickness = 4.dp.toPx()
            val topMid = (pTL + pTR) * 0.5f
            val botMid = (pBL + pBR) * 0.5f
            val leftMid = (pTL + pBL) * 0.5f
            val rightMid = (pTR + pBR) * 0.5f
            drawLine(Color.White, Offset(topMid.x - barHalf, topMid.y), Offset(topMid.x + barHalf, topMid.y), barThickness, StrokeCap.Round)
            drawLine(Color.White, Offset(botMid.x - barHalf, botMid.y), Offset(botMid.x + barHalf, botMid.y), barThickness, StrokeCap.Round)
            drawLine(Color.White, Offset(leftMid.x, leftMid.y - barHalf), Offset(leftMid.x, leftMid.y + barHalf), barThickness, StrokeCap.Round)
            drawLine(Color.White, Offset(rightMid.x, rightMid.y - barHalf), Offset(rightMid.x, rightMid.y + barHalf), barThickness, StrokeCap.Round)
        }

        // Corner handles (large crisp ring + center dot)
        val corners = listOf(
            DragHandle.TL to pTL,
            DragHandle.TR to pTR,
            DragHandle.BR to pBR,
            DragHandle.BL to pBL
        )
        val outerR = 11.dp.toPx()
        val innerR = 4.5.dp.toPx()
        corners.forEach { (h, pt) ->
            val isActive = activeHandle == h
            drawCircle(
                color = if (isActive) accentColor else Color.White,
                radius = if (isActive) outerR + 3.dp.toPx() else outerR,
                center = pt,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = if (isActive) Color.White else accentColor,
                radius = innerR,
                center = pt
            )
        }

        // Circular 2.5× Magnifier Loupe above the dragged finger
        val loupeNorm = activeNormPoint
        if (activeHandle != null && loupeNorm != null) {
            drawPrecisionLoupe(
                imageBitmap = imageBitmap,
                imgRect = imgRect,
                targetNorm = loupeNorm,
                quad = q,
                fineTiltDeg = if (cropMode == ImageCropMode.RECT_CROP) fineTiltDeg else 0f,
                colorFilter = colorFilter,
                accentColor = accentColor,
                loupeRadiusPx = loupeRadiusPx,
                loupeOffsetPx = loupeOffsetPx
            )
        }
    }
}

private fun DrawScope.drawPrecisionLoupe(
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap,
    imgRect: Rect,
    targetNorm: Offset,
    quad: NormQuad,
    fineTiltDeg: Float,
    colorFilter: ColorFilter?,
    accentColor: Color,
    loupeRadiusPx: Float,
    loupeOffsetPx: Float
) {
    val targetScreen = Offset(
        x = imgRect.left + targetNorm.x * imgRect.width,
        y = imgRect.top + targetNorm.y * imgRect.height
    )
    val preferredY = targetScreen.y - loupeOffsetPx
    val loupeY = if (preferredY - loupeRadiusPx < 8f) {
        (targetScreen.y + loupeOffsetPx).coerceAtMost(size.height - loupeRadiusPx - 8f)
    } else {
        preferredY
    }
    val loupeX = targetScreen.x.coerceIn(loupeRadiusPx + 8f, size.width - loupeRadiusPx - 8f)
    val center = Offset(loupeX, loupeY)
    val zoom = 2.5f

    val circlePath = Path().apply {
        addOval(
            Rect(
                left = center.x - loupeRadiusPx,
                top = center.y - loupeRadiusPx,
                right = center.x + loupeRadiusPx,
                bottom = center.y + loupeRadiusPx
            )
        )
    }

    // Shadow halo
    drawCircle(
        color = Color.Black.copy(alpha = 0.5f),
        radius = loupeRadiusPx + 3.dp.toPx(),
        center = center
    )

    clipPath(circlePath) {
        drawRect(color = WorkspaceBg)
        withTransform({
            translate(left = center.x, top = center.y)
            scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
            translate(left = -targetScreen.x, top = -targetScreen.y)
        }) {
            val dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt())
            val dstSize = IntSize(imgRect.width.roundToInt().coerceAtLeast(1), imgRect.height.roundToInt().coerceAtLeast(1))
            if (abs(fineTiltDeg) > 0.05f) {
                withTransform({
                    clipRect(imgRect.left, imgRect.top, imgRect.right, imgRect.bottom)
                    rotate(degrees = fineTiltDeg, pivot = imgRect.center)
                }) {
                    drawImage(imageBitmap, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
                }
            } else {
                drawImage(imageBitmap, dstOffset = dstOffset, dstSize = dstSize, colorFilter = colorFilter)
            }

            fun toScreen(n: Offset) = Offset(
                x = imgRect.left + n.x * imgRect.width,
                y = imgRect.top + n.y * imgRect.height
            )
            val quadPath = Path().apply {
                val tl = toScreen(quad.tl)
                val tr = toScreen(quad.tr)
                val br = toScreen(quad.br)
                val bl = toScreen(quad.bl)
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }
            drawPath(quadPath, color = accentColor, style = Stroke(width = 1.2.dp.toPx()))
        }

        // Precision center crosshair inside loupe
        val chLen = 14.dp.toPx()
        drawLine(Color.Black.copy(alpha = 0.65f), Offset(center.x - chLen, center.y), Offset(center.x + chLen, center.y), 2.5.dp.toPx())
        drawLine(Color.Black.copy(alpha = 0.65f), Offset(center.x, center.y - chLen), Offset(center.x, center.y + chLen), 2.5.dp.toPx())
        drawLine(Color.White, Offset(center.x - chLen, center.y), Offset(center.x + chLen, center.y), 1.2.dp.toPx())
        drawLine(Color.White, Offset(center.x, center.y - chLen), Offset(center.x, center.y + chLen), 1.2.dp.toPx())
    }

    drawCircle(
        color = accentColor,
        radius = loupeRadiusPx,
        center = center,
        style = Stroke(width = 2.5.dp.toPx())
    )
}

private fun findNearestHandle(
    pos: Offset,
    imgRect: Rect,
    quad: NormQuad,
    cropMode: ImageCropMode,
    hitRadiusPx: Float
): DragHandle? {
    fun toScreen(n: Offset) = Offset(
        x = imgRect.left + n.x * imgRect.width,
        y = imgRect.top + n.y * imgRect.height
    )

    val candidates = buildList {
        add(DragHandle.TL to toScreen(quad.tl))
        add(DragHandle.TR to toScreen(quad.tr))
        add(DragHandle.BR to toScreen(quad.br))
        add(DragHandle.BL to toScreen(quad.bl))
        if (cropMode == ImageCropMode.RECT_CROP) {
            add(DragHandle.TOP_EDGE to ((toScreen(quad.tl) + toScreen(quad.tr)) * 0.5f))
            add(DragHandle.RIGHT_EDGE to ((toScreen(quad.tr) + toScreen(quad.br)) * 0.5f))
            add(DragHandle.BOTTOM_EDGE to ((toScreen(quad.bl) + toScreen(quad.br)) * 0.5f))
            add(DragHandle.LEFT_EDGE to ((toScreen(quad.tl) + toScreen(quad.bl)) * 0.5f))
        }
    }

    val best = candidates.minByOrNull { (_, pt) -> hypot(pos.x - pt.x, pos.y - pt.y) } ?: return null
    val dist = hypot(pos.x - best.second.x, pos.y - best.second.y)
    return if (dist <= hitRadiusPx * 1.4f) best.first else null
}

private fun handleNormPoint(quad: NormQuad, handle: DragHandle): Offset = when (handle) {
    DragHandle.TL -> quad.tl
    DragHandle.TR -> quad.tr
    DragHandle.BR -> quad.br
    DragHandle.BL -> quad.bl
    DragHandle.TOP_EDGE -> Offset((quad.tl.x + quad.tr.x) * 0.5f, quad.tl.y)
    DragHandle.RIGHT_EDGE -> Offset(quad.tr.x, (quad.tr.y + quad.br.y) * 0.5f)
    DragHandle.BOTTOM_EDGE -> Offset((quad.bl.x + quad.br.x) * 0.5f, quad.bl.y)
    DragHandle.LEFT_EDGE -> Offset(quad.tl.x, (quad.tl.y + quad.bl.y) * 0.5f)
}

private fun updateQuadForDrag(
    current: NormQuad,
    handle: DragHandle,
    normPos: Offset,
    cropMode: ImageCropMode
): NormQuad {
    val minSpan = 0.10f
    return if (cropMode == ImageCropMode.PERSPECTIVE) {
        when (handle) {
            DragHandle.TL -> current.copy(tl = normPos)
            DragHandle.TR -> current.copy(tr = normPos)
            DragHandle.BR -> current.copy(br = normPos)
            DragHandle.BL -> current.copy(bl = normPos)
            else -> current
        }
    } else {
        var left = current.tl.x
        var top = current.tl.y
        var right = current.br.x
        var bottom = current.br.y
        when (handle) {
            DragHandle.TL -> {
                left = min(normPos.x, right - minSpan)
                top = min(normPos.y, bottom - minSpan)
            }
            DragHandle.TR -> {
                right = maxOf(normPos.x, left + minSpan)
                top = min(normPos.y, bottom - minSpan)
            }
            DragHandle.BR -> {
                right = maxOf(normPos.x, left + minSpan)
                bottom = maxOf(normPos.y, top + minSpan)
            }
            DragHandle.BL -> {
                left = min(normPos.x, right - minSpan)
                bottom = maxOf(normPos.y, top + minSpan)
            }
            DragHandle.TOP_EDGE -> top = min(normPos.y, bottom - minSpan)
            DragHandle.RIGHT_EDGE -> right = maxOf(normPos.x, left + minSpan)
            DragHandle.BOTTOM_EDGE -> bottom = maxOf(normPos.y, top + minSpan)
            DragHandle.LEFT_EDGE -> left = min(normPos.x, right - minSpan)
        }
        NormQuad(
            tl = Offset(left.coerceIn(0f, 1f), top.coerceIn(0f, 1f)),
            tr = Offset(right.coerceIn(0f, 1f), top.coerceIn(0f, 1f)),
            br = Offset(right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f)),
            bl = Offset(left.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f))
        )
    }
}
