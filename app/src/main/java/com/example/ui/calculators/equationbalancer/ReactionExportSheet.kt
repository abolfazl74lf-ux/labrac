package com.example.ui.calculators.equationbalancer

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sleek Material 3 Export High-Quality Reaction bottom sheet featuring:
 * - Live thumbnail preview (with checkerboard when Transparent PNG is active)
 * - Style, Content Scope, Resolution badge (`HD • 2400 px • 300 DPI ready`), and Watermark toggle
 * - 4 actions: Save HD PNG, Share HD PNG, Copy for Word (Unicode), Copy LaTeX (`\ce{...}`)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReactionExportSheet(
    payload: ReactionExportPayload,
    initialScope: ReactionExportScope,
    onCopyText: (text: String, label: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedStyle by remember { mutableStateOf(ReactionExportStyle.PUBLICATION_WHITE) }
    var selectedScope by remember(initialScope) { mutableStateOf(initialScope) }
    var showWatermark by remember { mutableStateOf(true) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    val availableScopes = remember(payload) {
        buildList {
            add(ReactionExportScope.EQUATION_ONLY)
            if (payload.ionicResult?.isApplicable == true) {
                add(ReactionExportScope.MOLECULAR_AND_IONIC)
            }
            if (payload.algebraResult?.isSuccess == true) {
                add(ReactionExportScope.FULL_DERIVATION)
            }
        }
    }

    LaunchedEffect(availableScopes) {
        if (selectedScope !in availableScopes) {
            selectedScope = availableScopes.first()
        }
    }

    // Re-render thumbnail preview smoothly on background thread when options change
    LaunchedEffect(payload, selectedStyle, selectedScope, showWatermark) {
        val oldBitmap = previewBitmap
        val fresh = withContext(Dispatchers.Default) {
            ReactionExportRenderer.renderBitmap(
                payload = payload,
                style = selectedStyle,
                scope = selectedScope,
                showWatermark = showWatermark,
                targetWidthPx = 1080
            )
        }
        previewBitmap = fresh
        if (oldBitmap != null && !oldBitmap.isRecycled) {
            oldBitmap.recycle()
        }
    }

    // Recycle preview bitmap cleanly on dismiss to avoid memory leaks
    DisposableEffect(Unit) {
        onDispose {
            val bmp = previewBitmap
            previewBitmap = null
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            isWorking = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    val hdBitmap = ReactionExportRenderer.renderBitmap(
                        payload = payload,
                        style = selectedStyle,
                        scope = selectedScope,
                        showWatermark = showWatermark,
                        targetWidthPx = 2400
                    )
                    try {
                        ReactionExportRenderer.savePngToUri(context, uri, hdBitmap)
                    } finally {
                        if (!hdBitmap.isRecycled) hdBitmap.recycle()
                    }
                }
                isWorking = false
                if (res.isSuccess) {
                    onShowMessage("Saved HD PNG (2400 px • 300 DPI ready)")
                } else {
                    onShowMessage("Save failed: ${res.exceptionOrNull()?.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("reaction_export_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export High-Quality Reaction",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Publication PNG, Word Unicode & LaTeX mhchem",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("export_sheet_close_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close Export Sheet")
                }
            }

            // Live Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp, max = 240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selectedStyle == ReactionExportStyle.TRANSPARENT_PNG) {
                    TransparencyCheckerboard(modifier = Modifier.matchParentSize())
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                if (selectedStyle == ReactionExportStyle.DARK_SLIDE) Color(0xFF12141D) else Color.White
                            )
                    )
                }

                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Live reaction export preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp)
                    )
                }
            }

            // Resolution Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HighQuality,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "HD Output: 2400 px wide • 300 DPI ready",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Style Selector
            Text(
                text = "STYLE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReactionExportStyle.entries.forEach { style ->
                    FilterChip(
                        selected = selectedStyle == style,
                        onClick = { selectedStyle = style },
                        label = { Text(style.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("export_style_${style.name.lowercase()}")
                    )
                }
            }

            // Content Scope Selector
            if (availableScopes.size > 1) {
                Text(
                    text = "CONTENT SCOPE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.8.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableScopes.forEach { sc ->
                        FilterChip(
                            selected = selectedScope == sc,
                            onClick = { selectedScope = sc },
                            label = { Text(sc.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("export_scope_${sc.name.lowercase()}")
                        )
                    }
                }
            }

            // Watermark Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Include subtle \"LabRAC\" watermark",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = showWatermark,
                    onCheckedChange = { showWatermark = it },
                    modifier = Modifier.testTag("export_watermark_switch")
                )
            }

            // 4 Clean Export Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        saveLauncher.launch("LabRAC_Reaction_${System.currentTimeMillis()}.png")
                    },
                    enabled = !isWorking,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_save_png_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save HD PNG", maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = {
                        isWorking = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val hdBitmap = ReactionExportRenderer.renderBitmap(
                                    payload = payload,
                                    style = selectedStyle,
                                    scope = selectedScope,
                                    showWatermark = showWatermark,
                                    targetWidthPx = 2400
                                )
                                try {
                                    ReactionExportRenderer.sharePngViaFileProvider(context, hdBitmap)
                                } finally {
                                    if (!hdBitmap.isRecycled) hdBitmap.recycle()
                                }
                            }
                            isWorking = false
                            if (res.isFailure) {
                                onShowMessage("Share failed: ${res.exceptionOrNull()?.localizedMessage ?: "Unknown error"}")
                            }
                        }
                    },
                    enabled = !isWorking,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_share_png_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share HD PNG", maxLines = 1, softWrap = false)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val unicodeOut = when (selectedScope) {
                            ReactionExportScope.MOLECULAR_AND_IONIC -> payload.ionicResult?.let {
                                buildString {
                                    appendLine("Molecular: ${it.molecularUnicode}")
                                    appendLine("Complete Ionic: ${it.completeIonicUnicode}")
                                    if (it.spectatorIons.isNotEmpty()) {
                                        appendLine("Spectators: ${it.spectatorIonsUnicode.joinToString(", ")}")
                                    }
                                    append("Net Ionic: ${it.netIonicUnicode}")
                                }
                            } ?: payload.unicodeText
                            else -> payload.unicodeText
                        }
                        onCopyText(unicodeOut, "Word Unicode Equation")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_copy_unicode_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Word (Unicode)", maxLines = 1, softWrap = false, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        onCopyText(payload.latexText, "LaTeX (\\ce{...})")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_copy_latex_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("LaTeX (\\ce)", maxLines = 1, softWrap = false, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun TransparencyCheckerboard(modifier: Modifier = Modifier) {
    val light = Color(0xFFEAEAF0)
    val dark = Color(0xFFD4D4DF)
    Canvas(modifier = modifier) {
        val tile = 14.dp.toPx()
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * tile, r * tile),
                    size = Size(tile, tile)
                )
            }
        }
    }
}
