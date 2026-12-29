package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.cloud.CloudAccountInfo
import com.example.cloud.CloudProjectRecord
import com.example.cloud.onGoogleSignInClicked
import com.example.cloud.signOutFromCodeMate
import com.example.data.EditorSettings
import com.example.data.LearningStats
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: EditorSettings,
    account: CloudAccountInfo?,
    cloudProjects: List<CloudProjectRecord>,
    isSyncing: Boolean,
    stats: LearningStats,
    onBack: () -> Unit,
    onSettingsChange: (EditorSettings) -> Unit,
    onSignInSuccess: () -> Unit,
    onBeforeSignOut: () -> Unit,
    onSignOutComplete: () -> Unit,
    onSyncError: (String) -> Unit,
    onBackupWorkspaceToCloud: () -> Unit,
    onRestoreCloudProject: (CloudProjectRecord) -> Unit,
    onDeleteCloudProject: (String) -> Unit,
    onSyncSettingsNow: () -> Unit,
    onClearWorkspace: () -> Unit,
    onResetStarterWorkspace: () -> Unit,
    onExportZip: () -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val syntax = CodeMateThemeTokens.syntax
    var authBusy by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Settings & Cloud", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Customize comfort, backend sync & learning tools",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Account & Cloud Backend Card
                item(key = "cloud_account") {
                    SettingsSectionCard(title = "ACCOUNT & CLOUD BACKEND") {
                        if (account == null) {
                            Text(
                                text = "Sign in with Google to back up your projects, sync editor settings, and save coding challenge progress to your CodeMate cloud account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    authBusy = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            authBusy = false
                                            onSignInSuccess()
                                        },
                                        onAuthError = { msg ->
                                            authBusy = false
                                            onSyncError(msg)
                                        },
                                        scope = scope,
                                        onAuthCancelled = { authBusy = false },
                                    )
                                },
                                enabled = !authBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("google_sign_in_button"),
                            ) {
                                if (authBusy) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("Sign in with Google")
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(syntax.successContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = syntax.success,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = account.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!account.email.isNullOrBlank()) {
                                        Text(
                                            text = account.email,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        signOutFromCodeMate(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onBeforeSignOut = onBeforeSignOut,
                                            onSignOutComplete = onSignOutComplete,
                                        )
                                    },
                                    modifier = Modifier.testTag("google_sign_out_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = "Sign out",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onBackupWorkspaceToCloud,
                                    enabled = !isSyncing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cloud_backup_button"),
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Back Up Project")
                                }
                                OutlinedButton(
                                    onClick = onSyncSettingsNow,
                                    enabled = !isSyncing,
                                    modifier = Modifier.testTag("cloud_sync_settings_button"),
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync")
                                }
                            }
                        }
                    }
                }

                // Cloud Backups List (only when signed in)
                if (account != null) {
                    item(key = "cloud_projects_header") {
                        Text(
                            text = "CLOUD PROJECT BACKUPS (${cloudProjects.size})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    if (cloudProjects.isEmpty()) {
                        item(key = "cloud_projects_empty") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                            ) {
                                Text(
                                    text = "No cloud backups yet. Tap \"Back Up Project\" above to save a snapshot of your current workspace.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    } else {
                        items(cloudProjects, key = { it.id }) { proj ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = proj.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${proj.fileCount} file${if (proj.fileCount == 1L) "" else "s"} · ${proj.primaryLanguage.uppercase()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onRestoreCloudProject(proj) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Load", fontSize = 12.sp)
                                    }
                                    IconButton(onClick = { onDeleteCloudProject(proj.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete cloud backup",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Learning Progress Stats
                item(key = "stats") {
                    SettingsSectionCard(title = "LEARNING PROGRESS") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MiniStat("BUGS FIXED", stats.bugsFixed.toString(), syntax.success)
                            MiniStat("FILES MADE", stats.filesCreated.toString(), MaterialTheme.colorScheme.primary)
                            MiniStat("AI BUILDS", stats.aiBuilds.toString(), syntax.aiAccent)
                            MiniStat("CHALLENGES", stats.challengesCompleted.toString(), syntax.warning)
                        }
                    }
                }

                // Editor Comfort & Live Font Preview
                item(key = "editor_comfort") {
                    SettingsSectionCard(title = "EDITOR COMFORT") {
                        // Live monospace preview
                        Surface(
                            color = syntax.editorBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                        ) {
                            Text(
                                text = "function greet(name) {\n${" ".repeat(settings.tabSize)}return \"Hello, \" + name;\n}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = settings.fontSizeSp.sp,
                                lineHeight = (settings.fontSizeSp * 1.45f).sp,
                                color = syntax.plain,
                                modifier = Modifier.padding(12.dp),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Font Size", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${settings.fontSizeSp} sp",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Slider(
                                value = settings.fontSizeSp.toFloat(),
                                onValueChange = { onSettingsChange(settings.copy(fontSizeSp = it.toInt())) },
                                valueRange = 11f..22f,
                                steps = 10,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tab Indentation Width", style = MaterialTheme.typography.bodyMedium)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                listOf(2, 4).forEachIndexed { idx, width ->
                                    SegmentedButton(
                                        selected = settings.tabSize == width,
                                        onClick = { onSettingsChange(settings.copy(tabSize = width)) },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                    ) {
                                        Text("$width spaces")
                                    }
                                }
                            }
                        }

                        SettingSwitchRow(
                            label = "Dark Mode Theme",
                            subtitle = "Use obsidian dark editor theme",
                            checked = settings.darkTheme,
                            onCheckedChange = { onSettingsChange(settings.copy(darkTheme = it)) },
                        )
                        SettingSwitchRow(
                            label = "Show Line Numbers",
                            subtitle = "Display line gutter beside code",
                            checked = settings.showLineNumbers,
                            onCheckedChange = { onSettingsChange(settings.copy(showLineNumbers = it)) },
                        )
                        SettingSwitchRow(
                            label = "Word Wrap",
                            subtitle = "Wrap long lines inside screen width",
                            checked = settings.wordWrap,
                            onCheckedChange = { onSettingsChange(settings.copy(wordWrap = it)) },
                        )
                        SettingSwitchRow(
                            label = "Auto-Close Brackets & Quotes",
                            subtitle = "Automatically insert matching ), }, ], \"",
                            checked = settings.autoCloseBrackets,
                            onCheckedChange = { onSettingsChange(settings.copy(autoCloseBrackets = it)) },
                        )
                        SettingSwitchRow(
                            label = "Smart Auto-Indent",
                            subtitle = "Keep indentation when pressing Enter",
                            checked = settings.autoIndent,
                            onCheckedChange = { onSettingsChange(settings.copy(autoIndent = it)) },
                        )
                    }
                }

                // Syntax & Learning Assistance
                item(key = "syntax_learning") {
                    SettingsSectionCard(title = "SYNTAX & LEARNING") {
                        SettingSwitchRow(
                            label = "Real-Time Error Checking",
                            subtitle = "Detect HTML, CSS, JS & Python mistakes as you type",
                            checked = settings.realTimeCheck,
                            onCheckedChange = { onSettingsChange(settings.copy(realTimeCheck = it)) },
                        )
                        SettingSwitchRow(
                            label = "Auto-Save Projects",
                            subtitle = "Save edits automatically as you type or leave the app",
                            checked = settings.autoSave,
                            onCheckedChange = { onSettingsChange(settings.copy(autoSave = it)) },
                        )
                        SettingSwitchRow(
                            label = "Auto-Save on One-Click Fix",
                            subtitle = "Write fixed code straight to disk automatically",
                            checked = settings.autoSaveOnFix,
                            onCheckedChange = { onSettingsChange(settings.copy(autoSaveOnFix = it)) },
                        )
                        SettingSwitchRow(
                            label = "Show Beginner Hints",
                            subtitle = "Display helpful explanations under mistakes & tips",
                            checked = settings.showBeginnerHints,
                            onCheckedChange = { onSettingsChange(settings.copy(showBeginnerHints = it)) },
                        )
                    }
                }

                // Workspace & Security Controls
                item(key = "workspace_actions") {
                    SettingsSectionCard(title = "WORKSPACE & PERMISSIONS") {
                        OutlinedButton(
                            onClick = onOpenPermissionsSetup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_permissions_button"),
                        ) {
                            Icon(Icons.Rounded.Security, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Review App Permissions & Folder Access")
                        }
                        OutlinedButton(
                            onClick = onExportZip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_export_zip_button"),
                        ) {
                            Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export Current Workspace as ZIP")
                        }
                        OutlinedButton(
                            onClick = onResetStarterWorkspace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_reset_starter_button"),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Restore Sample Starter Files")
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Button(
                            onClick = onClearWorkspace,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_clear_workspace_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Clear All Files in Workspace")
                        }
                    }
                }

                item(key = "footer_space") {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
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
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = color,
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
