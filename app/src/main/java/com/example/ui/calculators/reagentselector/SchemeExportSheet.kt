package com.example.ui.calculators.reagentselector

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Interactive high-DPI PNG export sheet for any ChemDraw-style reaction scheme.
 * Supports White publication background vs Transparent PNG, optional LabRAC corner mark,
 * Save PNG (CreateDocument), and Share PNG (FileProvider).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchemeExportSheet(
    title: String,
    spec: ReactionSchemeSpec,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var transparentBg by remember { mutableStateOf(false) }
    var showWatermark by remember { mutableStateOf(true) }
    var isWorking by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(title, spec, transparentBg, showWatermark) {
        val old = previewBitmap
        val fresh = withContext(Dispatchers.Default) {
            SchemeExportRenderer.renderSchemeBitmap(
                title = title,
                spec = spec,
                transparentBackground = transparentBg,
                showWatermark = showWatermark,
                targetWidthPx = 1000
            )
        }
        previewBitmap = fresh
        if (old != null && !old.isRecycled) old.recycle()
    }

    DisposableEffect(Unit) {
        onDispose {
            val bmp = previewBitmap
            previewBitmap = null
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    val suggestedFileName = remember(title) {
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40).ifBlank { "reaction_scheme" }
        "labrac_$slug.png"
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            isWorking = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    val hd = SchemeExportRenderer.renderSchemeBitmap(
                        title = title,
                        spec = spec,
                        transparentBackground = transparentBg,
                        showWatermark = showWatermark,
                        targetWidthPx = 2000
                    )
                    try {
                        SchemeExportRenderer.savePngToUri(context, uri, hd)
                    } finally {
                        if (!hd.isRecycled) hd.recycle()
                    }
                }
                isWorking = false
                if (res.isSuccess) {
                    onShowMessage("Saved high-DPI PNG (2000 px)")
                } else {
                    onShowMessage("Save failed: ${res.exceptionOrNull()?.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Export Reaction Scheme",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "2000 px publication-grade PNG • Word / PowerPoint / Thesis ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close export sheet")
                }
            }

            // Live preview box (checkerboard backing when transparent)
            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2000f / 980f)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (transparentBg) {
                        CheckerboardBackdrop(modifier = Modifier.fillMaxSize())
                    }
                    val bmp = previewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Preview of reaction scheme PNG",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }

            // Background toggle
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "BACKGROUND",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !transparentBg,
                        onClick = { transparentBg = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("export_bg_white")
                    ) {
                        Text("White Background", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = transparentBg,
                        onClick = { transparentBg = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("export_bg_transparent")
                    ) {
                        Text("Transparent PNG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Corner mark toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Include \"LabRAC\" corner mark",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Subtle bottom-right attribution on exported image",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showWatermark,
                    onCheckedChange = { showWatermark = it },
                    modifier = Modifier.testTag("export_watermark_switch")
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Primary export actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { saveLauncher.launch(suggestedFileName) },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_save_scheme_png")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PNG", fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Button(
                    onClick = {
                        isWorking = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val hd = SchemeExportRenderer.renderSchemeBitmap(
                                    title = title,
                                    spec = spec,
                                    transparentBackground = transparentBg,
                                    showWatermark = showWatermark,
                                    targetWidthPx = 2000
                                )
                                try {
                                    SchemeExportRenderer.sharePngViaFileProvider(
                                        context = context,
                                        bitmap = hd,
                                        fileNamePrefix = title
                                    )
                                } finally {
                                    if (!hd.isRecycled) hd.recycle()
                                }
                            }
                            isWorking = false
                            if (res.isFailure) {
                                onShowMessage("Share failed: ${res.exceptionOrNull()?.localizedMessage ?: "Unknown error"}")
                            }
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_share_scheme_png")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share PNG", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
    val light = Color(0xFFF3F4F6)
    val dark = Color(0xFFDCDFE4)
    Canvas(modifier = modifier) {
        val cell = 12.dp.toPx()
        var row = 0
        var y = 0f
        while (y < size.height) {
            var col = 0
            var x = 0f
            while (x < size.width) {
                drawRect(
                    color = if ((row + col) % 2 == 0) light else dark,
                    topLeft = Offset(x, y),
                    size = Size(cell, cell)
                )
                x += cell
                col++
            }
            y += cell
            row++
        }
    }
}
