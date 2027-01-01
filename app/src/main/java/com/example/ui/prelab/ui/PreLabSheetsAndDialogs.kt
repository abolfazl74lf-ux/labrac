package com.example.ui.prelab.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.LabTask
import com.example.ui.calculators.structure.SavedProject
import com.example.ui.prelab.bridge.PreLabSavedAsset
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.ReagentRow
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
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit,
    onSavePng: () -> Unit,
    onSharePng: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Export Pre-Lab Sheet",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = PreLabColors.SlateDark
                )
            )
            Text(
                text = "Exports your full flowchart tightly framed (auto portrait/landscape A4 PDF or crisp PNG).",
                style = MaterialTheme.typography.bodySmall.copy(color = PreLabColors.SlateMuted)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onDismiss(); onSavePdf() },
                    colors = ButtonDefaults.buttonColors(containerColor = PreLabColors.Purple),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save PDF")
                }
                OutlinedButton(
                    onClick = { onDismiss(); onSharePdf() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PDF")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onDismiss(); onSavePng() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save PNG")
                }
                OutlinedButton(
                    onClick = { onDismiss(); onSharePng() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PNG")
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
            val fontOptions = remember { listOf("S" to 12f, "M" to 14f, "L" to 18f) }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Text Box") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val nextWidth = if (text.length > 28 && element.width < 300f) 300f else element.width
                            val minNeededHeight = PreLabCanvasDefaults.estimateTextBoxHeight(
                                text = text,
                                width = nextWidth,
                                fontSizeSp = fontSizeSp,
                                isBold = isBold
                            )
                            onSave(
                                element.copy(
                                    text = text,
                                    isBold = isBold,
                                    fontSizeSp = fontSizeSp,
                                    width = nextWidth,
                                    height = maxOf(element.height, minNeededHeight)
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
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Step ${element.stepNumber}") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                    isChecked = checked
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
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Image Caption") },
                text = {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Caption (optional)") },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSave(element.copy(caption = caption.trim().takeIf { it.isNotEmpty() }))
                        }
                    ) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PreLabElement.ReagentTableElement -> {
            val editableRows = remember(element.id) {
                mutableStateListOf<ReagentRow>().apply { addAll(element.rows) }
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Edit Reagent Table") },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        editableRows.forEachIndexed { index, row ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PreLabColors.SurfaceSubtle, RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Row ${index + 1}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    IconButton(
                                        onClick = { if (editableRows.size > 1) editableRows.removeAt(index) }
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = "Remove row",
                                            modifier = Modifier.size(18.dp),
                                            tint = PreLabColors.SlateMuted
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = row.name,
                                    onValueChange = { editableRows[index] = row.copy(name = it) },
                                    label = { Text("Reagent") },
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = row.mw,
                                        onValueChange = { editableRows[index] = row.copy(mw = it) },
                                        label = { Text("MW") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.amount,
                                        onValueChange = { editableRows[index] = row.copy(amount = it) },
                                        label = { Text("Amount") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.equiv,
                                        onValueChange = { editableRows[index] = row.copy(equiv = it) },
                                        label = { Text("Eq.") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                        OutlinedButton(
                            onClick = { editableRows.add(ReagentRow(name = "New Reagent")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Row")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onSave(element.copy(rows = editableRows.toList())) }) {
                        Text("Apply", color = PreLabColors.Purple)
                    }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PreLabElement.SafetyBadgeElement -> {
            var picked by remember(element.id) { mutableStateOf(element.badgeType) }
            var note by remember(element.id) { mutableStateOf(element.resolvedNote) }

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
                                    height = if (note.isBlank()) element.height.coerceAtLeast(48f)
                                    else element.height.coerceAtLeast(88f)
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
