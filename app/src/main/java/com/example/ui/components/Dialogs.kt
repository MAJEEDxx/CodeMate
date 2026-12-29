package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.analyzer.DiffUtils
import com.example.data.AiFixProposal
import com.example.data.CodeLanguage
import com.example.data.DiffLineType
import com.example.data.EditorSettings
import com.example.data.ProjectNode
import com.example.data.ProjectSource
import com.example.data.SavedProject
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DiffPreviewDialog(
    proposal: AiFixProposal,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val syntax = CodeMateThemeTokens.syntax
    val diffLines = remember(proposal.originalCode, proposal.proposedCode) {
        DiffUtils.computeLineDiff(proposal.originalCode, proposal.proposedCode)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 640.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(syntax.aiAccentContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = syntax.aiAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = proposal.title,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Review changes before applying",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Text(
                    text = proposal.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (proposal.changes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        proposal.changes.take(5).forEach { change ->
                            Text(
                                text = "• $change",
                                style = MaterialTheme.typography.bodySmall,
                                color = syntax.success,
                            )
                        }
                    }
                }

                Surface(
                    color = syntax.editorBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 340.dp)
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                    ) {
                        items(diffLines) { line ->
                            val bg = when (line.type) {
                                DiffLineType.ADDED -> syntax.diffAddedBg
                                DiffLineType.REMOVED -> syntax.diffRemovedBg
                                DiffLineType.UNCHANGED -> syntax.editorBg
                            }
                            val fg = when (line.type) {
                                DiffLineType.ADDED -> syntax.diffAddedText
                                DiffLineType.REMOVED -> syntax.diffRemovedText
                                DiffLineType.UNCHANGED -> syntax.plain.copy(alpha = 0.72f)
                            }
                            val prefix = when (line.type) {
                                DiffLineType.ADDED -> "+"
                                DiffLineType.REMOVED -> "-"
                                DiffLineType.UNCHANGED -> " "
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bg)
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "$prefix ${line.text}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = fg,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = onApply,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = syntax.success,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("apply_ai_diff_button"),
                    ) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_apply_fix))
                    }
                }
            }
        }
    }
}

@Composable
fun NewFileDialog(
    initialLanguage: CodeLanguage = CodeLanguage.HTML,
    targetFolderName: String? = null,
    onCreate: (String, CodeLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedLang by remember(initialLanguage) { mutableStateOf(initialLanguage) }
    var fileName by remember(initialLanguage) {
        mutableStateOf(
            when (initialLanguage) {
                CodeLanguage.HTML -> "page.html"
                CodeLanguage.CSS -> "styles.css"
                CodeLanguage.JAVASCRIPT -> "script.js"
                CodeLanguage.PYTHON -> "main.py"
                else -> "notes.txt"
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.action_new_file))
                if (targetFolderName != null) {
                    Text(
                        text = "Inside /$targetFolderName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Choose language template",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CodeLanguage.primaryLanguages.forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = {
                                selectedLang = lang
                                val base = fileName.substringBeforeLast('.').ifBlank { "main" }
                                fileName = "$base.${lang.defaultExtension}"
                            },
                            label = { Text(lang.displayName) },
                        )
                    }
                }
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_file_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fileName.isNotBlank()) onCreate(fileName, selectedLang)
                },
                enabled = fileName.isNotBlank(),
                modifier = Modifier.testTag("create_file_confirm_button"),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun RenameFileDialog(
    node: ProjectNode,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember(node.id) { mutableStateOf(node.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (node.isDirectory) "Rename Folder" else "Rename File") },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("New name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (newName.isNotBlank()) onRename(newName) },
                enabled = newName.isNotBlank() && newName != node.name,
            ) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun DeleteConfirmDialog(
    node: ProjectNode,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isFolder = node.isDirectory
    val fileCount = node.recursiveFileCount
    val subFolderCount = node.recursiveFolderCount
    val syntax = CodeMateThemeTokens.syntax

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(22.dp),
                )
                .testTag(if (isFolder) "confirm_delete_folder_dialog" else "confirm_delete_file_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFolder) Icons.Rounded.FolderDelete else Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFolder) "Delete this folder?" else "Delete this file?",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = node.name,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                if (isFolder) {
                    Surface(
                        color = syntax.warningContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, syntax.warning.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = syntax.warning,
                                modifier = Modifier.size(18.dp),
                            )
                            val contentsSummary = buildString {
                                append("Contains $fileCount file${if (fileCount == 1) "" else "s"}")
                                if (subFolderCount > 0) {
                                    append(" and $subFolderCount subfolder${if (subFolderCount == 1) "" else "s"}")
                                }
                            }
                            Text(
                                text = contentsSummary,
                                style = MaterialTheme.typography.labelLarge,
                                color = syntax.warning,
                            )
                        }
                    }
                }

                Text(
                    text = if (isFolder) {
                        "Are you sure you want to permanently delete '${node.name}' and all files inside it? Open tabs inside this folder will be closed and this action cannot be undone."
                    } else {
                        "Are you sure you want to permanently remove '${node.name}' from your local workspace? This action cannot be undone."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_delete_button"),
                    ) {
                        Text(
                            text = stringResource(
                                if (isFolder) R.string.action_keep_folder else R.string.action_keep_file
                            ),
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_delete_button"),
                    ) {
                        Text(
                            text = stringResource(
                                if (isFolder) R.string.action_delete_folder else R.string.action_delete
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    settings: EditorSettings,
    onUpdateSettings: (EditorSettings) -> Unit,
    onResetStarterWorkspace: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_settings)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SettingsToggleRow(
                    title = "Dark IDE Theme",
                    subtitle = "Graphite-obsidian canvas optimized for coding",
                    checked = settings.darkTheme,
                    onCheckedChange = { onUpdateSettings(settings.copy(darkTheme = it)) },
                )
                SettingsToggleRow(
                    title = "Real-time Error Checking",
                    subtitle = "Highlight HTML, CSS, JS & Python mistakes as you type",
                    checked = settings.realTimeCheck,
                    onCheckedChange = { onUpdateSettings(settings.copy(realTimeCheck = it)) },
                )
                SettingsToggleRow(
                    title = "Show Line Numbers",
                    subtitle = "Display gutter with red/amber error markers",
                    checked = settings.showLineNumbers,
                    onCheckedChange = { onUpdateSettings(settings.copy(showLineNumbers = it)) },
                )
                SettingsToggleRow(
                    title = "Word Wrap",
                    subtitle = "Wrap long lines inside the editor viewport",
                    checked = settings.wordWrap,
                    onCheckedChange = { onUpdateSettings(settings.copy(wordWrap = it)) },
                )
                SettingsToggleRow(
                    title = "Auto-Save on Fix",
                    subtitle = "Write file to disk after applying Auto-Fix",
                    checked = settings.autoSaveOnFix,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoSaveOnFix = it)) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Editor Font Size", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "${settings.fontSizeSp} sp",
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                        )
                    }
                    Slider(
                        value = settings.fontSizeSp.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(fontSizeSp = it.toInt())) },
                        valueRange = 11f..22f,
                        steps = 10,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Tab Width", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.tabSize == 2,
                            onClick = { onUpdateSettings(settings.copy(tabSize = 2)) },
                            label = { Text("2 spaces") },
                        )
                        FilterChip(
                            selected = settings.tabSize == 4,
                            onClick = { onUpdateSettings(settings.copy(tabSize = 4)) },
                            label = { Text("4 spaces") },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        onResetStarterWorkspace()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reset Starter Sample Files")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ClearWorkspaceConfirmDialog(
    folderName: String,
    fileCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(22.dp),
                )
                .testTag("clear_workspace_confirm_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Clear all files?",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$folderName • $fileCount file${if (fileCount == 1) "" else "s"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Text(
                    text = "This removes all files inside '$folderName' so you can start completely fresh. Deleted starter files will NOT come back automatically unless you tap Restore Starter Files in Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_clear_workspace_button"),
                    ) {
                        Text("Keep Files", maxLines = 1)
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_clear_workspace_button"),
                    ) {
                        Text("Clear All", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun ImagePreviewDialog(
    node: ProjectNode,
    onInsertIntoCode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val syntax = CodeMateThemeTokens.syntax
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .testTag("image_preview_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = node.relativePath,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(syntax.editorBg)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = node.uri,
                        contentDescription = node.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .padding(8.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = onInsertIntoCode,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("insert_image_tag_button"),
                    ) {
                        Text("Insert into Code", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun NewProjectDialog(
    currentFolderName: String,
    currentFileCount: Int,
    onCreateBlankProject: (String) -> Unit,
    onSaveCurrentCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var saveCopyMode by remember { mutableStateOf(false) }
    var projectName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.CreateNewFolder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = if (saveCopyMode) "Save Copy to Projects" else "Start New Project",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (saveCopyMode) {
                        "Saves a snapshot of '$currentFolderName' ($currentFileCount file${if (currentFileCount == 1) "" else "s"}) in Projects so you can always return to it."
                    } else {
                        "Creates a fresh empty project folder. Your previous projects stay safely inside Projects."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilterChip(
                        selected = !saveCopyMode,
                        onClick = {
                            saveCopyMode = false
                            if (projectName == "$currentFolderName Copy") projectName = ""
                        },
                        label = { Text("New Blank") },
                        modifier = Modifier.testTag("project_mode_blank_chip"),
                    )
                    FilterChip(
                        selected = saveCopyMode,
                        onClick = {
                            saveCopyMode = true
                            if (projectName.isBlank()) projectName = "$currentFolderName Copy"
                        },
                        enabled = currentFileCount > 0,
                        label = { Text("Save Copy") },
                        modifier = Modifier.testTag("project_mode_copy_chip"),
                    )
                }
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project name") },
                    placeholder = { Text("e.g. Portfolio Site") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = projectName.trim()
                    if (trimmed.isNotEmpty()) {
                        if (saveCopyMode) onSaveCurrentCopy(trimmed) else onCreateBlankProject(trimmed)
                    }
                },
                enabled = projectName.isNotBlank(),
                modifier = Modifier.testTag("confirm_new_project_button"),
            ) {
                Text(if (saveCopyMode) "Save Copy" else "Create Project")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DeleteProjectConfirmDialog(
    project: SavedProject,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isLinked = project.source == ProjectSource.LINKED_FOLDER
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.FolderDelete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = {
            Text(if (isLinked) "Remove from Projects?" else "Delete '${project.name}'?")
        },
        text = {
            Text(
                text = when (project.source) {
                    ProjectSource.LINKED_FOLDER -> "Removes '${project.name}' from the Projects list. The original folder on your phone will NOT be deleted."
                    ProjectSource.CLOUD -> "Permanently removes cloud backup '${project.name}' from your account."
                    else -> "Are you sure you want to delete '${project.name}' and its saved files from CodeMate?"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("confirm_delete_project_button"),
            ) {
                Text(if (isLinked) "Remove" else "Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep Project")
            }
        },
    )
}


