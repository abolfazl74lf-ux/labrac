package com.example.ui.components.imageprep

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Controller returned by [rememberLabImageImporter] so any screen can route Gallery picks,
 * Camera captures, or already-loaded images through the universal LabRAC crop & straighten flow.
 */
class LabImageImportController(
    val launchGallery: () -> Unit,
    val reviewImage: (Uri) -> Unit,
    val openEditorDirectly: (Uri) -> Unit
)

/**
 * Zero-permission Android Photo Picker launcher paired with the optional
 * "Edit Image Before Analyzing?" review bottom sheet and [LabImageEditorDialog].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberLabImageImporter(
    mode: ImagePrepMode = ImagePrepMode.GENERAL,
    onImageReady: (Uri) -> Unit
): LabImageImportController {
    val context = LocalContext.current
    val currentOnImageReady by rememberUpdatedState(onImageReady)
    val currentMode by rememberUpdatedState(mode)

    var pendingReviewUri by remember { mutableStateOf<Uri?>(null) }
    var activeEditorUri by remember { mutableStateOf<Uri?>(null) }
    var askBeforeImport by remember {
        mutableStateOf(LabImageProcessor.isAskBeforeImportEnabled(context))
    }

    val handleIncomingUri: (Uri) -> Unit = { uri ->
        val shouldAsk = LabImageProcessor.isAskBeforeImportEnabled(context)
        askBeforeImport = shouldAsk
        if (shouldAsk) {
            pendingReviewUri = uri
        } else {
            currentOnImageReady(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            handleIncomingUri(uri)
        }
    }

    val controller = remember(photoPickerLauncher, context) {
        LabImageImportController(
            launchGallery = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            reviewImage = { uri -> handleIncomingUri(uri) },
            openEditorDirectly = { uri ->
                pendingReviewUri = null
                activeEditorUri = uri
            }
        )
    }

    // Pre-import / Post-camera review bottom sheet
    val reviewUri = pendingReviewUri
    if (reviewUri != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isDark = LocalIsDarkTheme.current
        val badgeBg = if (isDark) Color(0xFF064E3B) else Color(0xFFE8F5E9)
        val badgeFg = if (isDark) Color(0xFFA7F3D0) else Color(0xFF2E7D32)

        ModalBottomSheet(
            onDismissRequest = { pendingReviewUri = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .testTag("lab_image_review_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        AsyncImage(
                            model = reviewUri,
                            contentDescription = "Selected image preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Edit Image Before Analyzing?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentMode.importReviewSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentMode == ImagePrepMode.COLOR_ACCURATE) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "True Color Locked · Lossless PNG",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = badgeFg,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            pendingReviewUri = null
                            activeEditorUri = reviewUri
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("review_crop_straighten_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Crop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Crop & Straighten",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            pendingReviewUri = null
                            currentOnImageReady(reviewUri)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("review_use_original_button")
                    ) {
                        Text(
                            text = "Use Original",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Ask before importing",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = askBeforeImport,
                        onCheckedChange = { checked ->
                            askBeforeImport = checked
                            LabImageProcessor.setAskBeforeImportEnabled(context, checked)
                        },
                        modifier = Modifier.testTag("review_ask_before_importing_switch")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }

    // Full-screen perspective & crop editor
    val editorUri = activeEditorUri
    if (editorUri != null) {
        LabImageEditorDialog(
            sourceUri = editorUri,
            mode = currentMode,
            onDismiss = { activeEditorUri = null },
            onApplied = { processedUri ->
                activeEditorUri = null
                currentOnImageReady(processedUri)
            }
        )
    }

    return controller
}
