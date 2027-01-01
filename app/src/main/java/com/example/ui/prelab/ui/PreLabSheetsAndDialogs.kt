package com.example.ui.prelab.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.LabTask
import com.example.ui.calculators.structure.SavedProject
import com.example.ui.prelab.bridge.PreLabSavedAsset
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCardStylePresets
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.PreLabTableHeaderPresets
import com.example.ui.prelab.data.PreLabTableTemplates
import com.example.ui.prelab.data.SafetyBadgeType

/**
 * Compact horizontal safety card picker strip shown right above the bottom dock.
 */
@Composable
fun SafetyBadgeQuickStrip(
    onPickBadge: (SafetyBadgeType) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = PreLabColors.PaperWhite,
        border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SafetyBadgeType.entries.forEach { badge ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(badge.colorHex),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onPickBadge(badge) }
                        .testTag("safety_pick_${badge.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = Color(badge.textColorHex),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badge.displayLabel,
                            color = Color(badge.textColorHex),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean Import BottomSheet with both **Create New** round-trip actions
 * (`Draw New in MolSketch`, `Build New in LabSetup`) and secondary **Pick Saved (N)** options,
 * plus zero-permission Phone Gallery upload.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreLabImportBottomSheet(
    molSketchProjects: List<SavedProject>,
    labSetupAssets: List<PreLabSavedAsset>,
    onDrawNewInMolSketch: () -> Unit,
    onBuildNewInLabSetup: () -> Unit,
    onImportMolSketch: (SavedProject) -> Unit,
    onImportLabSetup: (PreLabSavedAsset) -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var subMode by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PreLabColors.PaperWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when (subMode) {
                    "molsketch" -> "Pick Saved MolSketch Structure"
                    "labsetup" -> "Pick Saved LabSetup Apparatus"
                    else -> "Import Diagram or Photo"
                },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = PreLabColors.SlateDark
                )
            )

            when (subMode) {
                "molsketch" -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(molSketchProjects, key = { it.id }) { project ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PreLabColors.SurfaceSubtle,
                                border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onImportMolSketch(project)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Hexagon,
                                        contentDescription = null,
                                        tint = PreLabColors.Purple
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = project.name.ifBlank { "Untitled Structure" },
                                        fontWeight = FontWeight.SemiBold,
                                        color = PreLabColors.SlateDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = { subMode = null }) {
                        Text("Back to Import Options")
                    }
                }

                "labsetup" -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(labSetupAssets, key = { it.filePath }) { asset ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PreLabColors.SurfaceSubtle,
                                border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onImportLabSetup(asset)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Biotech,
                                        contentDescription = null,
                                        tint = PreLabColors.Purple
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = asset.displayName,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PreLabColors.SlateDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = { subMode = null }) {
                        Text("Back to Import Options")
                    }
                }

                else -> {
                    // 1. MolSketch Section
                    ImportToolSectionCard(
                        icon = Icons.Outlined.Hexagon,
                        sectionTitle = "MolSketch",
                        subtitle = "Chemical structures & reaction schemes",
                        primaryLabel = "Draw New in MolSketch",
                        primaryTestTag = "import_draw_new_molsketch",
                        onPrimaryClick = {
                            onDismiss()
                            onDrawNewInMolSketch()
                        },
                        secondaryLabel = if (molSketchProjects.isNotEmpty()) {
                            "Pick Saved Structure (${molSketchProjects.size})"
                        } else null,
                        secondaryTestTag = "import_pick_saved_molsketch",
                        onSecondaryClick = { subMode = "molsketch" }
                    )

                    // 2. LabSetup Section
                    ImportToolSectionCard(
                        icon = Icons.Outlined.Biotech,
                        sectionTitle = "LabSetup",
                        subtitle = "Glassware & bench apparatus diagrams",
                        primaryLabel = "Build New in LabSetup",
                        primaryTestTag = "import_build_new_labsetup",
                        onPrimaryClick = {
                            onDismiss()
                            onBuildNewInLabSetup()
                        },
                        secondaryLabel = if (labSetupAssets.isNotEmpty()) {
                            "Pick Saved Apparatus (${labSetupAssets.size})"
                        } else null,
                        secondaryTestTag = "import_pick_saved_labsetup",
                        onSecondaryClick = { subMode = "labsetup" }
                    )

                    // 3. Device Photo Section
                    ImportBigOptionCard(
                        icon = Icons.Outlined.Image,
                        title = "Upload from Gallery",
                        subtitle = "Pick a photo, TLC snap, or scheme safely",
                        testTag = "import_gallery_option",
                        onClick = {
                            onDismiss()
                            onPickFromGallery()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportToolSectionCard(
    icon: ImageVector,
    sectionTitle: String,
    subtitle: String,
    primaryLabel: String,
    primaryTestTag: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String?,
    secondaryTestTag: String,
    onSecondaryClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PreLabColors.SurfaceSubtle,
        border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(PreLabColors.PurpleSoft, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PreLabColors.Purple,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = PreLabColors.SlateDark
                        )
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(color = PreLabColors.SlateMuted)
                    )
                }
            }

            Button(
                onClick = onPrimaryClick,
                colors = ButtonDefaults.buttonColors(containerColor = PreLabColors.Purple),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(primaryTestTag)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = primaryLabel,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (secondaryLabel != null) {
                OutlinedButton(
                    onClick = onSecondaryClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PreLabColors.PurpleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(secondaryTestTag)
                ) {
                    Text(
                        text = secondaryLabel,
                        color = PreLabColors.Purple,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportBigOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PreLabColors.SurfaceSubtle,
        border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(PreLabColors.PurpleSoft, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = PreLabColors.Purple,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = PreLabColors.SlateDark
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = PreLabColors.SlateMuted)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreLabExportBottomSheet(
    includeGrid: Boolean,
    includeFooter: Boolean,
    onToggleIncludeGrid: (Boolean) -> Unit,
    onToggleIncludeFooter: (Boolean) -> Unit,
    onSavePng: (includeGrid: Boolean, includeFooter: Boolean) -> Unit,
    onSharePng: (includeGrid: Boolean, includeFooter: Boolean) -> Unit,
    onSavePdf: (includeGrid: Boolean, includeFooter: Boolean) -> Unit,
    onSharePdf: (includeGrid: Boolean, includeFooter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PreLabColors.PaperWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Export Pre-Lab Sheet",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = PreLabColors.SlateDark
                )
            )
            Text(
                text = "Captures an exact 1:1 high-resolution snapshot of your sheet in exact layer order.",
                style = MaterialTheme.typography.bodySmall.copy(color = PreLabColors.SlateMuted)
            )

            // Export appearance toggles
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PreLabColors.SurfaceSubtle,
                border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleIncludeGrid(!includeGrid) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("export_toggle_grid"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Include Grid Background",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PreLabColors.SlateDark
                            )
                            Text(
                                text = "Off by default for clean printable output",
                                fontSize = 11.5.sp,
                                color = PreLabColors.SlateMuted
                            )
                        }
                        Switch(
                            checked = includeGrid,
                            onCheckedChange = onToggleIncludeGrid
                        )
                    }
                    HorizontalDivider(color = PreLabColors.BorderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleIncludeFooter(!includeFooter) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("export_toggle_footer"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Include Footer Watermark",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PreLabColors.SlateDark
                            )
                            Text(
                                text = "Adds sheet title below content bounds",
                                fontSize = 11.5.sp,
                                color = PreLabColors.SlateMuted
                            )
                        }
                        Switch(
                            checked = includeFooter,
                            onCheckedChange = onToggleIncludeFooter
                        )
                    }
                }
            }

            // High-Res PNG
            Text(
                text = "High-Res PNG",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = PreLabColors.SlateDark
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onDismiss(); onSavePng(includeGrid, includeFooter) },
                    colors = ButtonDefaults.buttonColors(containerColor = PreLabColors.Purple),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_save_png")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save PNG", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onDismiss(); onSharePng(includeGrid, includeFooter) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_share_png")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PNG", maxLines = 1)
                }
            }

            // PDF Document
            Text(
                text = "PDF Document (Auto A4)",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = PreLabColors.SlateDark
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onDismiss(); onSavePdf(includeGrid, includeFooter) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, PreLabColors.PurpleBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_save_pdf")
                ) {
                    Icon(
                        Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        tint = PreLabColors.Purple,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Save PDF", color = PreLabColors.Purple, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onDismiss(); onSharePdf(includeGrid, includeFooter) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_share_pdf")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PDF", maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun PreLabTitleDialog(
    initialTitle: String,
    linkedTaskId: String?,
    availableTasks: List<LabTask>,
    onConfirm: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var selectedTaskId by remember(linkedTaskId) { mutableStateOf(linkedTaskId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sheet Title & Linked Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Sheet Title") },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth()
                )
                if (availableTasks.isNotEmpty()) {
                    Text(
                        text = "Link to Lab Task (Optional)",
                        style = MaterialTheme.typography.labelMedium.copy(color = PreLabColors.SlateMuted)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTaskId == null,
                            onClick = { selectedTaskId = null },
                            label = { Text("None") }
                        )
                        availableTasks.forEach { task ->
                            FilterChip(
                                selected = selectedTaskId == task.id,
                                onClick = { selectedTaskId = task.id },
                                label = { Text(task.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(title.trim().ifBlank { "Untitled Pre-Lab Sheet" }, selectedTaskId) }) {
                Text("Save", color = PreLabColors.Purple)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreLabElementEditorDialog(
    element: PreLabElement,
    onSave: (PreLabElement) -> Unit,
    onDismiss: () -> Unit
) {
    when (element) {
        is PreLabElement.TextBoxElement -> {
            var text by remember(element.id) { mutableStateOf(element.text) }
            var isBold by remember(element.id) { mutableStateOf(element.isBold) }
            var fontSizeSp by remember(element.id) { mutableFloatStateOf(element.fontSizeSp) }
            var isTransparent by remember(element.id) { mutableStateOf(element.isTransparent) }
            var bgHex by remember(element.id) { mutableLongStateOf(element.backgroundColor) }
            var borderHex by remember(element.id) { mutableLongStateOf(element.borderColor) }
            var showBorder by remember(element.id) { mutableStateOf(element.showBorder) }
            val fontOptions = remember { listOf("S" to 12f, "M" to 14f, "L" to 18f) }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Text Box") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("Text (English / فارسی)") },
                            minLines = 3,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_textbox_input")
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Font size",
                                style = MaterialTheme.typography.labelMedium.copy(color = PreLabColors.SlateMuted)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                fontOptions.forEach { (label, spVal) ->
                                    val isSelected = kotlin.math.abs(fontSizeSp - spVal) < 1f
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { fontSizeSp = spVal },
                                        label = { Text(label, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.testTag("textbox_size_${label.lowercase()}")
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Bold text")
                            Switch(checked = isBold, onCheckedChange = { isBold = it })
                        }
                        HorizontalDivider(color = PreLabColors.BorderSubtle)
                        CardStylePickerSection(
                            isTransparent = isTransparent,
                            selectedBgHex = bgHex,
                            showBorder = showBorder,
                            onSelectPreset = { preset ->
                                isTransparent = preset.isTransparent
                                bgHex = preset.bgColorHex
                                borderHex = preset.borderColorHex
                            },
                            onToggleBorder = { showBorder = it }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val nextWidth = if (text.length > 28 && element.width < 300f) 300f else element.width
                            onSave(
                                element.copy(
                                    text = text,
                                    isBold = isBold,
                                    fontSizeSp = fontSizeSp,
                                    width = nextWidth,
                                    backgroundColor = bgHex,
                                    borderColor = borderHex,
                                    isTransparent = isTransparent,
                                    showBorder = showBorder
                                )
                            )
                        }
                    ) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PreLabElement.StepCardElement -> {
            var title by remember(element.id) { mutableStateOf(element.title) }
            var details by remember(element.id) { mutableStateOf(element.details) }
            var duration by remember(element.id) { mutableStateOf(element.durationHint.orEmpty()) }
            var checked by remember(element.id) { mutableStateOf(element.isChecked) }
            var isTransparent by remember(element.id) { mutableStateOf(element.isTransparent) }
            var bgHex by remember(element.id) { mutableLongStateOf(element.backgroundColor) }
            var borderHex by remember(element.id) { mutableLongStateOf(element.borderColor) }
            var showBorder by remember(element.id) { mutableStateOf(element.showBorder) }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Step ${element.stepNumber}") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Step Title") },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = details,
                            onValueChange = { details = it },
                            label = { Text("Details / Conditions") },
                            minLines = 3,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = duration,
                            onValueChange = { duration = it },
                            label = { Text("Duration hint (e.g., 30 min)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = { checked = it })
                            Text("Mark completed (Bench Mode)")
                        }
                        HorizontalDivider(color = PreLabColors.BorderSubtle)
                        CardStylePickerSection(
                            isTransparent = isTransparent,
                            selectedBgHex = bgHex,
                            showBorder = showBorder,
                            onSelectPreset = { preset ->
                                isTransparent = preset.isTransparent
                                bgHex = preset.bgColorHex
                                borderHex = preset.borderColorHex
                            },
                            onToggleBorder = { showBorder = it }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSave(
                                element.copy(
                                    title = title.ifBlank { "Step ${element.stepNumber}" },
                                    details = details,
                                    durationHint = duration.trim().takeIf { it.isNotEmpty() },
                                    isChecked = checked,
                                    backgroundColor = bgHex,
                                    borderColor = borderHex,
                                    isTransparent = isTransparent,
                                    showBorder = showBorder
                                )
                            )
                        }
                    ) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PreLabElement.ArrowConnectorElement -> {
            var label by remember(element.id) { mutableStateOf(element.label) }
            var style by remember(element.id) { mutableStateOf(element.arrowStyle) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Arrow Connector") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("Optional label (e.g., Reflux 2h)") },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            trailingIcon = {
                                if (label.isNotEmpty()) {
                                    IconButton(
                                        onClick = { label = "" },
                                        modifier = Modifier.testTag("clear_arrow_label_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Clear arrow label",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = style == ArrowStyle.STRAIGHT,
                                onClick = { style = ArrowStyle.STRAIGHT },
                                label = { Text("Straight") }
                            )
                            FilterChip(
                                selected = style == ArrowStyle.CURVED,
                                onClick = { style = ArrowStyle.CURVED },
                                label = { Text("Curved") }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSave(
                                element.copy(
                                    label = label.trim(),
                                    arrowStyle = style,
                                    hasCustomControl = if (style == ArrowStyle.STRAIGHT) false
                                    else element.hasCustomControl
                                )
                            )
                        }
                    ) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PreLabElement.ImageElement -> {
            var caption by remember(element.id) { mutableStateOf(element.caption.orEmpty()) }
            var isTransparent by remember(element.id) { mutableStateOf(element.isTransparent) }
            var bgHex by remember(element.id) { mutableLongStateOf(element.backgroundColor) }
            var borderHex by remember(element.id) { mutableLongStateOf(element.borderColor) }
            var showBorder by remember(element.id) { mutableStateOf(element.showBorder) }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Diagram / Image") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            label = { Text("Caption (optional)") },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider(color = PreLabColors.BorderSubtle)
                        CardStylePickerSection(
                            isTransparent = isTransparent,
                            selectedBgHex = bgHex,
                            showBorder = showBorder,
                            onSelectPreset = { preset ->
                                isTransparent = preset.isTransparent
                                bgHex = preset.bgColorHex
                                borderHex = preset.borderColorHex
                            },
                            onToggleBorder = { showBorder = it }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSave(
                                element.copy(
                                    caption = caption.trim().takeIf { it.isNotEmpty() },
                                    backgroundColor = bgHex,
                                    borderColor = borderHex,
                                    isTransparent = isTransparent,
                                    showBorder = showBorder
                                )
                            )
                        }
                    ) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PreLabElement.ReagentTableElement -> {
            DynamicTableEditorDialog(
                element = element,
                onSave = onSave,
                onDismiss = onDismiss
            )
        }

        is PreLabElement.SafetyBadgeElement -> {
            var picked by remember(element.id) { mutableStateOf(element.badgeType) }
            var note by remember(element.id) { mutableStateOf(element.resolvedNote) }
            var isTransparent by remember(element.id) { mutableStateOf(element.isTransparent) }
            var bgHex by remember(element.id) { mutableLongStateOf(element.backgroundColor) }
            var showBorder by remember(element.id) { mutableStateOf(element.showBorder) }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Safety Card") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SafetyBadgeType.entries.forEach { badge ->
                                FilterChip(
                                    selected = picked == badge,
                                    onClick = {
                                        val wasDefaultOrBlank = note.isBlank() || note == picked.defaultPrecaution
                                        picked = badge
                                        if (wasDefaultOrBlank) {
                                            note = badge.defaultPrecaution
                                        }
                                    },
                                    label = { Text(badge.displayLabel) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Precaution note (English / فارسی)") },
                            minLines = 2,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            trailingIcon = {
                                if (note.isNotEmpty()) {
                                    IconButton(
                                        onClick = { note = "" },
                                        modifier = Modifier.testTag("clear_safety_note_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Clear precaution note",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { note = picked.defaultPrecaution }
                            ) {
                                Text("Reset default", color = PreLabColors.Purple)
                            }
                        }

                        HorizontalDivider(color = PreLabColors.BorderSubtle)
                        CardStylePickerSection(
                            isTransparent = isTransparent,
                            selectedBgHex = bgHex,
                            showBorder = showBorder,
                            onSelectPreset = { preset ->
                                isTransparent = preset.isTransparent
                                bgHex = preset.bgColorHex
                            },
                            onToggleBorder = { showBorder = it }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSave(
                                element.copy(
                                    badgeType = picked,
                                    note = note.trim(),
                                    width = element.width.coerceAtLeast(180f),
                                    backgroundColor = bgHex,
                                    borderColor = picked.colorHex,
                                    isTransparent = isTransparent,
                                    showBorder = showBorder
                                )
                            )
                        }
                    ) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }
    }
}

/**
 * Reusable background swatch picker (Transparent checkerboard, White, 6 soft lab presets)
 * + compact `Show Border` switch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardStylePickerSection(
    isTransparent: Boolean,
    selectedBgHex: Long,
    showBorder: Boolean,
    onSelectPreset: (com.example.ui.prelab.data.PreLabCardColorPreset) -> Unit,
    onToggleBorder: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Card background",
            style = MaterialTheme.typography.labelMedium.copy(color = PreLabColors.SlateMuted)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            PreLabCardStylePresets.all.forEach { preset ->
                val isSelected = if (preset.isTransparent) {
                    isTransparent
                } else {
                    !isTransparent && selectedBgHex == preset.bgColorHex
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .semantics { contentDescription = "${preset.label} background" }
                        .clickable { onSelectPreset(preset) }
                        .testTag("style_bg_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.2.dp else 1.2.dp,
                                    color = if (isSelected) PreLabColors.Purple else PreLabColors.BorderLight,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (preset.isTransparent) {
                                CheckerboardCircleFill(modifier = Modifier.matchParentSize())
                            } else {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(Color(preset.bgColorHex))
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = PreLabColors.Purple,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = preset.label,
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) PreLabColors.Purple else PreLabColors.SlateMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Show border",
                style = MaterialTheme.typography.bodyMedium.copy(color = PreLabColors.SlateDark)
            )
            Switch(
                checked = showBorder,
                onCheckedChange = onToggleBorder,
                modifier = Modifier.testTag("style_show_border_switch")
            )
        }
    }
}

@Composable
private fun CheckerboardCircleFill(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cells = 4
        val stepW = size.width / cells
        val stepH = size.height / cells
        val light = Color(0xFFFFFFFF)
        val gray = Color(0xFFCBD5E1)
        for (r in 0 until cells) {
            for (c in 0 until cells) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else gray,
                    topLeft = Offset(c * stepW, r * stepH),
                    size = Size(stepW + 0.5f, stepH + 0.5f)
                )
            }
        }
    }
}

@Composable
private fun TableHeaderColorPickerRow(
    isHeaderTransparent: Boolean,
    selectedHeaderHex: Long,
    onSelect: (Long, Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Header color",
            style = MaterialTheme.typography.labelMedium.copy(color = PreLabColors.SlateMuted)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreLabTableHeaderPresets.all.forEach { preset ->
                val isSelected = if (preset.isTransparent) {
                    isHeaderTransparent
                } else {
                    !isHeaderTransparent && selectedHeaderHex == preset.colorHex
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSelected) PreLabColors.PurpleSoft else PreLabColors.SurfaceSubtle,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) PreLabColors.Purple else PreLabColors.BorderSubtle
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onSelect(preset.colorHex, preset.isTransparent) }
                        .testTag("table_header_${preset.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .border(1.dp, PreLabColors.BorderLight, CircleShape)
                        ) {
                            if (preset.isTransparent) {
                                CheckerboardCircleFill(modifier = Modifier.matchParentSize())
                            } else {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(Color(preset.colorHex))
                                )
                            }
                        }
                        Text(
                            text = preset.label,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) PreLabColors.Purple else PreLabColors.SlateDark
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact, horizontally & vertically scrollable spreadsheet-style Table Editor dialog.
 * Supports adding/renaming/deleting columns, adding/deleting rows, 1-tap preset templates,
 * header accent colors, and transparent/colored table body styles.
 */
@Composable
private fun DynamicTableEditorDialog(
    element: PreLabElement.ReagentTableElement,
    onSave: (PreLabElement) -> Unit,
    onDismiss: () -> Unit
) {
    val editableColumns = remember(element.id) {
        mutableStateListOf<String>().apply { addAll(element.safeColumns) }
    }
    val editableRows = remember(element.id) {
        mutableStateListOf<List<String>>().apply {
            val initial = element.normalizedRows()
            if (initial.isEmpty()) add(List(element.safeColumns.size) { "" })
            else addAll(initial)
        }
    }
    var isTransparent by remember(element.id) { mutableStateOf(element.isTransparent) }
    var bgHex by remember(element.id) { mutableLongStateOf(element.backgroundColor) }
    var borderHex by remember(element.id) { mutableLongStateOf(element.borderColor) }
    var showBorder by remember(element.id) { mutableStateOf(element.showBorder) }
    var headerHex by remember(element.id) { mutableLongStateOf(element.headerColorHex) }
    var isHeaderTransparent by remember(element.id) { mutableStateOf(element.isHeaderTransparent) }

    val horizontalScroll = rememberScrollState()
    val colWidth = 128.dp
    val headerBgColor = if (isHeaderTransparent) PreLabColors.SurfaceSubtle else Color(headerHex)
    val headerTextColor = if (!isHeaderTransparent && headerBgColor.luminance() < 0.48f) {
        PreLabColors.PaperWhite
    } else {
        PreLabColors.SlateDark
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(20.dp),
            color = PreLabColors.PaperWhite,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Edit Table",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = PreLabColors.SlateDark
                        )
                    )
                    Text(
                        text = "${editableColumns.size} × ${editableRows.size}",
                        style = MaterialTheme.typography.labelMedium.copy(color = PreLabColors.SlateMuted)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Top Action Bar: + Column, + Row, and 1-tap Templates
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            editableColumns.add("Col ${editableColumns.size + 1}")
                            for (i in editableRows.indices) {
                                editableRows[i] = editableRows[i] + ""
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PreLabColors.PurpleBorder),
                        modifier = Modifier.testTag("table_add_column_button")
                    ) {
                        Icon(Icons.Outlined.ViewColumn, contentDescription = null, modifier = Modifier.size(16.dp), tint = PreLabColors.Purple)
                        Spacer(Modifier.width(4.dp))
                        Text("+ Column", fontSize = 12.sp, color = PreLabColors.Purple)
                    }
                    OutlinedButton(
                        onClick = {
                            editableRows.add(List(editableColumns.size) { "" })
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PreLabColors.PurpleBorder),
                        modifier = Modifier.testTag("table_add_row_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = PreLabColors.Purple)
                        Spacer(Modifier.width(4.dp))
                        Text("+ Row", fontSize = 12.sp, color = PreLabColors.Purple)
                    }
                    PreLabTableTemplates.all.forEach { tpl ->
                        FilterChip(
                            selected = editableColumns.toList() == tpl.columns,
                            onClick = {
                                editableColumns.clear()
                                editableColumns.addAll(tpl.columns)
                                editableRows.clear()
                                editableRows.addAll(tpl.rows)
                            },
                            label = { Text(tpl.label, fontSize = 11.5.sp) },
                            modifier = Modifier.testTag("table_template_${tpl.id}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable editor body containing Spreadsheet Grid + Style controls
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Horizontally scrollable Spreadsheet Grid
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PreLabColors.BorderLight),
                        color = PreLabColors.PaperWhite
                    ) {
                        Column(
                            modifier = Modifier.horizontalScroll(horizontalScroll)
                        ) {
                            // Editable Header Row
                            Row(
                                modifier = Modifier
                                    .background(headerBgColor)
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                editableColumns.forEachIndexed { colIdx, colName ->
                                    Row(
                                        modifier = Modifier
                                            .width(colWidth)
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BasicTextField(
                                            value = colName,
                                            onValueChange = { editableColumns[colIdx] = it },
                                            singleLine = true,
                                            cursorBrush = SolidColor(headerTextColor),
                                            textStyle = LocalTextStyle.current.copy(
                                                color = headerTextColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                textDirection = TextDirection.Content
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 8.dp, horizontal = 4.dp)
                                                .testTag("table_header_input_$colIdx")
                                        )
                                        if (editableColumns.size > 1) {
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        editableColumns.removeAt(colIdx)
                                                        for (r in editableRows.indices) {
                                                            editableRows[r] = editableRows[r].filterIndexed { i, _ -> i != colIdx }
                                                        }
                                                    }
                                                    .semantics { contentDescription = "Delete column ${colIdx + 1}" }
                                                    .testTag("table_delete_col_$colIdx"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = null,
                                                    tint = headerTextColor.copy(alpha = 0.8f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (colIdx < editableColumns.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(26.dp)
                                                .background(headerTextColor.copy(alpha = 0.2f))
                                        )
                                    }
                                }
                                // Spacer aligned above row delete buttons
                                Spacer(modifier = Modifier.width(48.dp))
                            }

                            HorizontalDivider(color = PreLabColors.BorderLight)

                            // Compact Data Rows
                            editableRows.forEachIndexed { rowIdx, rowCells ->
                                val rowBg = if (rowIdx % 2 == 1) PreLabColors.SurfaceSubtle else PreLabColors.PaperWhite
                                Row(
                                    modifier = Modifier
                                        .background(rowBg)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    for (colIdx in editableColumns.indices) {
                                        val cellVal = rowCells.getOrElse(colIdx) { "" }
                                        Box(
                                            modifier = Modifier
                                                .width(colWidth)
                                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                        ) {
                                            BasicTextField(
                                                value = cellVal,
                                                onValueChange = { next ->
                                                    val updated = List(editableColumns.size) { c ->
                                                        if (c == colIdx) next else rowCells.getOrElse(c) { "" }
                                                    }
                                                    editableRows[rowIdx] = updated
                                                },
                                                singleLine = true,
                                                cursorBrush = SolidColor(PreLabColors.Purple),
                                                textStyle = LocalTextStyle.current.copy(
                                                    color = PreLabColors.SlateDark,
                                                    fontSize = 12.sp,
                                                    textDirection = TextDirection.Content
                                                ),
                                                decorationBox = { innerTextField ->
                                                    Box {
                                                        if (cellVal.isEmpty()) {
                                                            Text(
                                                                text = "—",
                                                                color = PreLabColors.SlateMuted.copy(alpha = 0.5f),
                                                                fontSize = 12.sp
                                                            )
                                                        }
                                                        innerTextField()
                                                    }
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                                    .testTag("table_cell_${rowIdx}_$colIdx")
                                            )
                                        }
                                        if (colIdx < editableColumns.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(28.dp)
                                                    .background(PreLabColors.BorderSubtle)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (editableRows.size > 1) editableRows.removeAt(rowIdx)
                                        },
                                        enabled = editableRows.size > 1,
                                        modifier = Modifier.testTag("table_delete_row_$rowIdx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete row ${rowIdx + 1}",
                                            tint = if (editableRows.size > 1) PreLabColors.SlateMuted
                                            else PreLabColors.SlateMuted.copy(alpha = 0.3f),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (rowIdx < editableRows.lastIndex) {
                                    HorizontalDivider(color = PreLabColors.BorderSubtle)
                                }
                            }
                        }
                    }

                    TableHeaderColorPickerRow(
                        isHeaderTransparent = isHeaderTransparent,
                        selectedHeaderHex = headerHex,
                        onSelect = { colorHex, transparent ->
                            headerHex = colorHex
                            isHeaderTransparent = transparent
                        }
                    )

                    HorizontalDivider(color = PreLabColors.BorderSubtle)

                    CardStylePickerSection(
                        isTransparent = isTransparent,
                        selectedBgHex = bgHex,
                        showBorder = showBorder,
                        onSelectPreset = { preset ->
                            isTransparent = preset.isTransparent
                            bgHex = preset.bgColorHex
                            borderHex = preset.borderColorHex
                        },
                        onToggleBorder = { showBorder = it }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanCols = editableColumns.mapIndexed { idx, name ->
                                name.trim().ifBlank { "Col ${idx + 1}" }
                            }
                            val cleanRows = editableRows.map { row ->
                                List(cleanCols.size) { c -> row.getOrElse(c) { "" } }
                            }
                            onSave(
                                element.copy(
                                    columns = cleanCols,
                                    rows = cleanRows,
                                    backgroundColor = bgHex,
                                    borderColor = borderHex,
                                    isTransparent = isTransparent,
                                    showBorder = showBorder,
                                    headerColorHex = headerHex,
                                    isHeaderTransparent = isHeaderTransparent
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PreLabColors.Purple),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("table_apply_button")
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}
