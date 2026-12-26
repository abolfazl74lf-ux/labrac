package com.example.ui.databases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.databases.ChemicalDatabaseItem
import com.example.data.databases.DatabaseAccessType
import com.example.data.databases.DatabaseCategory
import com.example.data.databases.isValidHttpUrl
import com.example.data.databases.normalizeDatabaseUrl

@Composable
internal fun DirectCompoundSearchDialog(
    database: ChemicalDatabaseItem,
    onDismiss: () -> Unit,
    onLaunchSearch: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val submit = {
        val url = database.buildDirectSearchUrl(query)
        if (url != null) {
            onLaunchSearch(url)
        } else {
            showError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Search in ${database.name}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a compound name, molecular formula, or CAS number to jump straight to results on ${database.domain}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (showError) showError = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("database_quick_search_input"),
                    label = { Text("Compound, formula, or CAS") },
                    placeholder = { Text("e.g., caffeine, C8H10N4O2, 58-08-2") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null)
                    },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("Please enter a valid search term.") }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = submit,
                modifier = Modifier.testTag("database_quick_search_submit")
            ) {
                Icon(
                    imageVector = Icons.Default.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier
                        .heightIn(max = 18.dp)
                )
                Text(text = "  Search")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomDatabaseDialog(
    initialItem: ChemicalDatabaseItem?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        url: String,
        category: DatabaseCategory,
        tagsRaw: String,
        description: String,
        accessType: DatabaseAccessType,
        searchUrlTemplateRaw: String
    ) -> Boolean
) {
    var name by remember(initialItem) { mutableStateOf(initialItem?.name.orEmpty()) }
    var url by remember(initialItem) { mutableStateOf(initialItem?.mainUrl.orEmpty()) }
    var category by remember(initialItem) { mutableStateOf(initialItem?.category ?: DatabaseCategory.Properties) }
    var accessType by remember(initialItem) { mutableStateOf(initialItem?.accessType ?: DatabaseAccessType.OPEN) }
    var tags by remember(initialItem) { mutableStateOf(initialItem?.supportTags?.joinToString(", ").orEmpty()) }
    var description by remember(initialItem) { mutableStateOf(initialItem?.description.orEmpty()) }
    var searchTemplate by remember(initialItem) { mutableStateOf(initialItem?.searchUrlTemplate.orEmpty()) }

    var nameError by remember { mutableStateOf<String?>(null) }
    var urlError by remember { mutableStateOf<String?>(null) }
    var searchTemplateError by remember { mutableStateOf<String?>(null) }

    val isEditing = initialItem != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Edit Custom Database" else "Add Custom Database",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_db_name_input"),
                    label = { Text("Database Name *") },
                    placeholder = { Text("e.g., Lab ELN Portal") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_db_url_input"),
                    label = { Text("Website URL *") },
                    placeholder = { Text("https://example.edu/chemistry") },
                    singleLine = true,
                    isError = urlError != null,
                    supportingText = urlError?.let { msg -> { Text(msg) } },
                    shape = RoundedCornerShape(12.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DatabaseCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.displayName, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Access Type",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DatabaseAccessType.entries.forEach { type ->
                            FilterChip(
                                selected = accessType == type,
                                onClick = { accessType = type },
                                label = { Text(type.label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_db_tags_input"),
                    label = { Text("Tags (comma-separated)") },
                    placeholder = { Text("e.g., NMR, Inventory, SDS") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_db_description_input"),
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Short note about what this portal provides") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = searchTemplate,
                    onValueChange = {
                        searchTemplate = it
                        searchTemplateError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_db_search_template_input"),
                    label = { Text("Direct Search URL (optional)") },
                    placeholder = { Text("https://example.edu/search?q=%s") },
                    singleLine = true,
                    isError = searchTemplateError != null,
                    supportingText = {
                        Text(
                            text = searchTemplateError ?: "Include %s where the compound query should go."
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val normalizedUrl = normalizeDatabaseUrl(url)
                    val trimmedSearch = searchTemplate.trim()
                    val normalizedSearch = if (trimmedSearch.isEmpty()) "" else normalizeDatabaseUrl(trimmedSearch)

                    var valid = true
                    if (trimmedName.isEmpty()) {
                        nameError = "Please enter a database name."
                        valid = false
                    }
                    if (!isValidHttpUrl(normalizedUrl)) {
                        urlError = "Enter a valid http:// or https:// URL."
                        valid = false
                    }
                    if (normalizedSearch.isNotEmpty() &&
                        (!normalizedSearch.contains("%s") ||
                            !isValidHttpUrl(normalizedSearch.replace("%s", "aspirin")))
                    ) {
                        searchTemplateError = "Must be a valid URL containing %s."
                        valid = false
                    }

                    if (valid) {
                        val saved = onSave(
                            initialItem?.id,
                            trimmedName,
                            normalizedUrl,
                            category,
                            tags,
                            description,
                            accessType,
                            normalizedSearch
                        )
                        if (saved) onDismiss()
                    }
                },
                modifier = Modifier.testTag("custom_db_save_button")
            ) {
                Text(if (isEditing) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun DeleteCustomDatabaseDialog(
    database: ChemicalDatabaseItem,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Remove Custom Link?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Text(
                text = "Remove \"${database.name}\" (${database.domain}) from your Reference Databases list?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("custom_db_confirm_delete_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
