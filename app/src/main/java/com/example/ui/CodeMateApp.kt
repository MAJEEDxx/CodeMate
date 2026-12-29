package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.cloud.attemptAutoSignIn
import com.example.data.AiTaskState
import com.example.data.AppOverlayScreen
import com.example.data.CodeLanguage
import com.example.data.OpenFileTab
import com.example.data.WorkspaceTab
import com.example.ui.components.AiAssistantPane
import com.example.ui.components.ClearWorkspaceConfirmDialog
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DeleteProjectConfirmDialog
import com.example.ui.components.DiagnosticsPane
import com.example.ui.components.DiffPreviewDialog
import com.example.ui.components.EditorEmptyState
import com.example.ui.components.FileExplorerPane
import com.example.ui.components.ImagePreviewDialog
import com.example.ui.components.LanguageBadge
import com.example.ui.components.NewFileDialog
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.OnboardingPermissionsScreen
import com.example.ui.components.PracticeScreen
import com.example.ui.components.PreviewPane
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SettingsScreen
import com.example.ui.theme.CodeMateTheme
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeMateApp(
    viewModel: CodeMateViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Immediately flush any unsaved edits whenever the user leaves or backgrounds the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushAllDirtyFiles(silent = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { viewModel.refreshAuthStateAndListeners() },
            onUnauthenticated = {},
        )
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importSafFolder(uri)
        }
    }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importZipFolder(uri)
        }
    }

    val zipExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportProjectAsZip(uri)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importStandaloneFile(uri)
        }
    }

    // Zero-permission Android Photo Picker for importing gallery images straight into code
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importGalleryImageIntoCode(uri)
        }
    }

    val launchImagePicker: () -> Unit = {
        imagePicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchZipPicker: () -> Unit = {
        zipPicker.launch(
            arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*")
        )
    }

    val launchZipExporter: () -> Unit = {
        val suggested = state.folderName
            .lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
            .ifBlank { "codemate-project" }
        zipExporter.launch("$suggested.zip")
    }

    val launchFilePicker: () -> Unit = {
        filePicker.launch(
            arrayOf("text/*", "application/javascript", "application/json", "*/*")
        )
    }

    BackHandler(
        enabled = !state.showOnboarding &&
            state.overlayScreen == AppOverlayScreen.NONE &&
            state.activeTab != WorkspaceTab.FILES &&
            state.activeTab != WorkspaceTab.EDITOR
    ) {
        viewModel.selectTab(if (state.activeFile != null) WorkspaceTab.EDITOR else WorkspaceTab.FILES)
    }

    LaunchedEffect(state.statusBanner, state.lastUndoSnapshot) {
        val message = state.statusBanner ?: return@LaunchedEffect
        val hasUndo = state.lastUndoSnapshot != null
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = if (hasUndo) "Undo" else null,
            duration = if (hasUndo) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && hasUndo) {
            viewModel.undoLastAutoFix()
        } else {
            viewModel.dismissBanner()
        }
    }

    CodeMateTheme(darkTheme = state.settings.darkTheme) {
        val syntax = CodeMateThemeTokens.syntax

        if (state.showOnboarding) {
            OnboardingPermissionsScreen(
                folderGranted = state.folderUriString.startsWith("content://"),
                onRequestFolderAccess = { folderPicker.launch(null) },
                onGalleryPreviewClick = {
                    viewModel.completeOnboarding()
                    launchImagePicker()
                },
                onCompleteOnboarding = { viewModel.completeOnboarding() },
            )
            return@CodeMateTheme
        }

        if (state.overlayScreen == AppOverlayScreen.SETTINGS) {
            SettingsScreen(
                settings = state.settings,
                account = state.account,
                cloudProjects = state.cloudProjects,
                isSyncing = state.isCloudSyncing,
                stats = state.stats,
                onBack = { viewModel.setOverlayScreen(AppOverlayScreen.NONE) },
                onSettingsChange = { viewModel.updateSettings(it) },
                onSignInSuccess = { viewModel.refreshAuthStateAndListeners() },
                onBeforeSignOut = { viewModel.detachCloudListeners() },
                onSignOutComplete = { viewModel.refreshAuthStateAndListeners() },
                onSyncError = { viewModel.showSyncErrorBanner(it) },
                onBackupWorkspaceToCloud = { viewModel.backupWorkspaceToCloud() },
                onRestoreCloudProject = {
                    viewModel.restoreCloudProject(it)
                    viewModel.setOverlayScreen(AppOverlayScreen.NONE)
                },
                onDeleteCloudProject = { viewModel.deleteCloudProject(it) },
                onSyncSettingsNow = { viewModel.syncSettingsToCloud() },
                onClearWorkspace = { viewModel.setShowClearConfirmDialog(true) },
                onResetStarterWorkspace = {
                    viewModel.loadStarterWorkspace(forceReset = true)
                    viewModel.setOverlayScreen(AppOverlayScreen.NONE)
                },
                onExportZip = launchZipExporter,
                onOpenPermissionsSetup = { viewModel.reopenOnboardingPermissions() },
            )
            if (state.showClearConfirmDialog) {
                ClearWorkspaceConfirmDialog(
                    folderName = state.folderName,
                    fileCount = state.totalWorkspaceFiles,
                    onConfirm = {
                        viewModel.clearAllWorkspaceFiles()
                        viewModel.setOverlayScreen(AppOverlayScreen.NONE)
                    },
                    onDismiss = { viewModel.setShowClearConfirmDialog(false) },
                )
            }
            return@CodeMateTheme
        }

        if (state.overlayScreen == AppOverlayScreen.PRACTICE) {
            PracticeScreen(
                completedChallengeKeys = state.completedChallengeKeys,
                hasActiveFile = state.activeFile != null,
                stats = state.stats,
                onBack = { viewModel.setOverlayScreen(AppOverlayScreen.NONE) },
                onStartChallenge = {
                    viewModel.startChallenge(it)
                    viewModel.setOverlayScreen(AppOverlayScreen.NONE)
                },
                onCheckActiveChallenge = { viewModel.verifyActiveChallenge(it) },
                onInsertSnippet = {
                    viewModel.insertSnippetTemplate(it)
                    viewModel.setOverlayScreen(AppOverlayScreen.NONE)
                },
                onCreateSnippetFile = {
                    viewModel.createSnippetFile(it)
                    viewModel.setOverlayScreen(AppOverlayScreen.NONE)
                },
            )
            return@CodeMateTheme
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            val isExpanded = maxWidth >= 720.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // Crisp geometric brand monogram
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(
                                                        Color(0xFF38BDF8),
                                                        Color(0xFF10B981),
                                                    )
                                                )
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "<>",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = Color(0xFF061522),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.app_name),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (state.isZipWorkspace) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(syntax.aiAccentContainer)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = "ZIP",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = syntax.aiAccent,
                                                    )
                                                }
                                            }
                                        }
                                        val subtitle = state.activeFile?.name ?: state.folderName
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = subtitle,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (state.activeFile?.isDirty == true) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(syntax.warning)
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = launchImagePicker,
                                    modifier = Modifier.testTag("topbar_gallery_picker"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = "Pick image from gallery",
                                        tint = syntax.success,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.setOverlayScreen(AppOverlayScreen.PRACTICE) },
                                    modifier = Modifier.testTag("topbar_practice"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.School,
                                        contentDescription = "Practice & Snippets",
                                        tint = syntax.aiAccent,
                                    )
                                }
                                if (state.activeTab == WorkspaceTab.EDITOR && state.activeFile != null) {
                                    val isDirty = state.activeFile?.isDirty == true
                                    IconButton(
                                        onClick = { viewModel.saveActiveFile() },
                                        enabled = !state.isSaving,
                                        modifier = Modifier.testTag("topbar_save_file"),
                                    ) {
                                        if (state.isSaving) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (!isDirty && state.settings.autoSave) {
                                                    Icons.Rounded.CheckCircle
                                                } else {
                                                    Icons.Rounded.Save
                                                },
                                                contentDescription = if (!isDirty && state.settings.autoSave) {
                                                    "All changes auto-saved"
                                                } else {
                                                    stringResource(R.string.cd_save_file)
                                                },
                                                tint = when {
                                                    isDirty -> MaterialTheme.colorScheme.primary
                                                    state.settings.autoSave -> syntax.success
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.setOverlayScreen(AppOverlayScreen.SETTINGS) },
                                    modifier = Modifier.testTag("topbar_settings"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = stringResource(R.string.cd_settings),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                        if (state.aiTaskState is AiTaskState.Running) {
                            LinearProgressIndicator(
                                color = syntax.aiAccent,
                                trackColor = syntax.aiAccentContainer,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.openTabs.isNotEmpty() && state.activeTab != WorkspaceTab.FILES) {
                            OpenTabsStrip(
                                tabs = state.openTabs,
                                activeFileId = state.activeFileId,
                                onSelectTab = { viewModel.activateTab(it, switchToEditor = !isExpanded) },
                                onCloseTab = { viewModel.closeTab(it) },
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                },
                bottomBar = {
                    if (!isExpanded) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                WorkspaceTab.entries.forEach { tab ->
                                    val selected = state.activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            WorkspaceNavIcon(
                                                tab = tab,
                                                selected = selected,
                                                issueCount = if (state.activeTab == WorkspaceTab.FILES) {
                                                    state.totalWorkspaceIssues
                                                } else {
                                                    state.diagnosticSummary.totalCount
                                                },
                                                hasErrors = state.diagnosticSummary.hasErrors || state.totalWorkspaceIssues > 0,
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding(),
                ) {
                    if (isExpanded) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            WorkspaceTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        WorkspaceNavIcon(
                                            tab = tab,
                                            selected = selected,
                                            issueCount = state.diagnosticSummary.totalCount,
                                            hasErrors = state.diagnosticSummary.hasErrors,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }

                    val explorerContent: @Composable (Boolean) -> Unit = { switchToEditor ->
                        FileExplorerPane(
                            folderName = state.folderName,
                            activeFolderUri = state.folderUriString,
                            isStarterWorkspace = state.isStarterWorkspace,
                            isZipWorkspace = state.isZipWorkspace,
                            fileTree = state.fileTree,
                            expandedFolderIds = state.expandedFolderIds,
                            recentFolders = state.recentFolders,
                            savedProjects = state.savedProjects,
                            activeFileId = state.activeFileId,
                            fileErrorCounts = state.fileErrorCounts,
                            searchQuery = state.fileSearchQuery,
                            languageFilter = state.languageFilter,
                            isLoading = state.isLoadingFiles,
                            onSearchQueryChange = { viewModel.updateFileSearchQuery(it) },
                            onLanguageFilterSelect = { viewModel.selectLanguageFilter(it) },
                            onImportFolder = { folderPicker.launch(null) },
                            onOpenZip = launchZipPicker,
                            onExportZip = launchZipExporter,
                            onOpenSingleFile = launchFilePicker,
                            onPickImageFromGallery = launchImagePicker,
                            onClearWorkspace = { viewModel.setShowClearConfirmDialog(true) },
                            onCreateNewFile = { lang, parent -> viewModel.openNewFileDialog(lang, parent) },
                            onRefresh = { viewModel.refreshFileTree() },
                            onNodeClick = { viewModel.openFile(it, switchToEditor = switchToEditor) },
                            onRenameNode = { viewModel.setRenameTarget(it) },
                            onDeleteNode = { viewModel.setDeleteTarget(it) },
                            onOpenRecentFolder = { viewModel.openRecentFolder(it) },
                            onOpenProject = { viewModel.openSavedProject(it) },
                            onNewProjectClick = { viewModel.setShowNewProjectDialog(true) },
                            onDeleteProjectClick = { viewModel.setDeleteProjectTarget(it) },
                        )
                    }

                    if (isExpanded) {
                        Box(
                            modifier = Modifier
                                .weight(0.56f)
                                .fillMaxHeight(),
                        ) {
                            EditorOrExplorer(
                                state = state,
                                viewModel = viewModel,
                                switchToEditorOnOpen = false,
                                onPickImageFromGallery = launchImagePicker,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.44f)
                                .fillMaxHeight(),
                        ) {
                            when (state.activeTab) {
                                WorkspaceTab.FILES -> explorerContent(false)
                                WorkspaceTab.AI -> AiAssistantPane(
                                    activeFile = state.activeFile,
                                    diagnosticSummary = state.diagnosticSummary,
                                    messages = state.chatMessages,
                                    isStreaming = state.isChatStreaming,
                                    isGeneratingIdea = state.isGeneratingIdea,
                                    ideaResult = state.ideaResult,
                                    ideaError = state.ideaError,
                                    onGenerateFromIdea = { prompt, scope, lang ->
                                        viewModel.generateCodeFromIdea(prompt, scope, lang)
                                    },
                                    onCreateGeneratedProject = { result, openPreview ->
                                        viewModel.createGeneratedProject(result, openPreview)
                                    },
                                    onSendMessage = { viewModel.sendChatMessage(it) },
                                    onApplyCode = { viewModel.applyCodeFromChat(it) },
                                    onClearChat = { viewModel.clearChat() },
                                )
                                WorkspaceTab.PREVIEW -> PreviewPane(
                                    activeFile = state.activeFile,
                                    previewHtml = state.previewHtml,
                                    previewVersion = state.previewVersion,
                                    consoleEntries = state.consoleEntries,
                                    pythonTrace = state.pythonTrace,
                                    onRefreshPreview = { viewModel.refreshPreview() },
                                    onConsoleMessage = { lvl, msg, line -> viewModel.recordConsoleEntry(lvl, msg, line) },
                                    onRunPythonTrace = { viewModel.runPythonAiTrace() },
                                    onAskAiFixRuntimeError = { prompt ->
                                        viewModel.selectTab(WorkspaceTab.AI)
                                        viewModel.sendChatMessage(prompt)
                                    },
                                )
                                WorkspaceTab.EDITOR, WorkspaceTab.ISSUES -> DiagnosticsPane(
                                    activeFile = state.activeFile,
                                    diagnostics = state.diagnostics,
                                    summary = state.diagnosticSummary,
                                    aiTaskState = state.aiTaskState,
                                    onAutoFixAll = { viewModel.autoFixAllIssues() },
                                    onAiDeepFix = { viewModel.runAiDeepFix() },
                                    onFixSingle = { viewModel.fixSingleDiagnostic(it) },
                                    onJumpToLine = { viewModel.jumpToLine(it) },
                                    onDismissAiError = { viewModel.dismissAiError() },
                                )
                            }
                        }
                    } else {
                        when (state.activeTab) {
                            WorkspaceTab.FILES -> explorerContent(true)
                            WorkspaceTab.EDITOR -> EditorOrExplorer(
                                state = state,
                                viewModel = viewModel,
                                switchToEditorOnOpen = true,
                                onPickImageFromGallery = launchImagePicker,
                            )
                            WorkspaceTab.ISSUES -> DiagnosticsPane(
                                activeFile = state.activeFile,
                                diagnostics = state.diagnostics,
                                summary = state.diagnosticSummary,
                                aiTaskState = state.aiTaskState,
                                onAutoFixAll = { viewModel.autoFixAllIssues() },
                                onAiDeepFix = { viewModel.runAiDeepFix() },
                                onFixSingle = { viewModel.fixSingleDiagnostic(it) },
                                onJumpToLine = { viewModel.jumpToLine(it) },
                                onDismissAiError = { viewModel.dismissAiError() },
                            )
                            WorkspaceTab.AI -> AiAssistantPane(
                                activeFile = state.activeFile,
                                diagnosticSummary = state.diagnosticSummary,
                                messages = state.chatMessages,
                                isStreaming = state.isChatStreaming,
                                isGeneratingIdea = state.isGeneratingIdea,
                                ideaResult = state.ideaResult,
                                ideaError = state.ideaError,
                                onGenerateFromIdea = { prompt, scope, lang ->
                                    viewModel.generateCodeFromIdea(prompt, scope, lang)
                                },
                                onCreateGeneratedProject = { result, openPreview ->
                                    viewModel.createGeneratedProject(result, openPreview)
                                },
                                onSendMessage = { viewModel.sendChatMessage(it) },
                                onApplyCode = { viewModel.applyCodeFromChat(it) },
                                onClearChat = { viewModel.clearChat() },
                            )
                            WorkspaceTab.PREVIEW -> PreviewPane(
                                activeFile = state.activeFile,
                                previewHtml = state.previewHtml,
                                previewVersion = state.previewVersion,
                                consoleEntries = state.consoleEntries,
                                pythonTrace = state.pythonTrace,
                                onRefreshPreview = { viewModel.refreshPreview() },
                                onConsoleMessage = { lvl, msg, line -> viewModel.recordConsoleEntry(lvl, msg, line) },
                                onRunPythonTrace = { viewModel.runPythonAiTrace() },
                                onAskAiFixRuntimeError = { prompt ->
                                    viewModel.selectTab(WorkspaceTab.AI)
                                    viewModel.sendChatMessage(prompt)
                                },
                            )
                        }
                    }
                }
            }

            state.pendingFixProposal?.let { proposal ->
                DiffPreviewDialog(
                    proposal = proposal,
                    onApply = { viewModel.applyPendingFixProposal() },
                    onDismiss = { viewModel.dismissPendingFixProposal() },
                )
            }

            if (state.showNewFileDialog) {
                NewFileDialog(
                    initialLanguage = state.newFileDialogLanguage ?: CodeLanguage.HTML,
                    targetFolderName = state.newFileParentNode?.name,
                    onCreate = { name, lang -> viewModel.createNewFile(name, lang) },
                    onDismiss = { viewModel.setShowNewFileDialog(false) },
                )
            }

            state.renameTarget?.let { node ->
                RenameFileDialog(
                    node = node,
                    onRename = { viewModel.renameFile(node, it) },
                    onDismiss = { viewModel.setRenameTarget(null) },
                )
            }

            state.deleteTarget?.let { node ->
                DeleteConfirmDialog(
                    node = node,
                    onConfirm = { viewModel.deleteNode(node) },
                    onDismiss = { viewModel.setDeleteTarget(null) },
                )
            }

            if (state.showClearConfirmDialog) {
                ClearWorkspaceConfirmDialog(
                    folderName = state.folderName,
                    fileCount = state.totalWorkspaceFiles,
                    onConfirm = { viewModel.clearAllWorkspaceFiles() },
                    onDismiss = { viewModel.setShowClearConfirmDialog(false) },
                )
            }

            if (state.showNewProjectDialog) {
                NewProjectDialog(
                    currentFolderName = state.folderName,
                    currentFileCount = state.totalWorkspaceFiles,
                    onCreateBlankProject = { viewModel.createNewProject(it) },
                    onSaveCurrentCopy = { viewModel.saveCurrentWorkspaceAsProject(it) },
                    onDismiss = { viewModel.setShowNewProjectDialog(false) },
                )
            }

            state.deleteProjectTarget?.let { project ->
                DeleteProjectConfirmDialog(
                    project = project,
                    onConfirm = { viewModel.deleteSavedProject(project) },
                    onDismiss = { viewModel.setDeleteProjectTarget(null) },
                )
            }

            state.previewImageNode?.let { imgNode ->
                ImagePreviewDialog(
                    node = imgNode,
                    onInsertIntoCode = {
                        val ref = imgNode.relativePath.ifBlank { imgNode.name }
                        val alt = imgNode.name.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
                        val snippet = when (state.activeFile?.language) {
                            CodeLanguage.CSS -> "background-image: url('$ref');"
                            CodeLanguage.HTML -> "<img src=\"$ref\" alt=\"$alt\" style=\"max-width: 100%; border-radius: 12px;\">"
                            else -> ref
                        }
                        if (state.activeFile != null) {
                            viewModel.insertSnippet(snippet)
                            viewModel.selectTab(WorkspaceTab.EDITOR)
                        }
                        viewModel.dismissImagePreview()
                    },
                    onDismiss = { viewModel.dismissImagePreview() },
                )
            }
        }
    }
}

@Composable
private fun EditorOrExplorer(
    state: CodeMateUiState,
    viewModel: CodeMateViewModel,
    switchToEditorOnOpen: Boolean,
    onPickImageFromGallery: () -> Unit,
) {
    val active = state.activeFile
    if (active != null) {
        CodeEditorPane(
            activeFile = active,
            editorValue = state.editorValue,
            diagnostics = state.diagnostics,
            diagnosticSummary = state.diagnosticSummary,
            settings = state.settings,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            isAiRunning = state.aiTaskState is AiTaskState.Running,
            jumpToLineRequest = state.jumpToLineRequest,
            onValueChange = { viewModel.onEditorValueChange(it) },
            onInsertSnippet = { viewModel.insertSnippet(it) },
            onUndo = { viewModel.undo() },
            onRedo = { viewModel.redo() },
            onAutoFixAll = { viewModel.autoFixAllIssues() },
            onFormatCode = { viewModel.formatActiveFile() },
            onPickImageFromGallery = onPickImageFromGallery,
            onOpenSnippets = { viewModel.setOverlayScreen(AppOverlayScreen.PRACTICE) },
            onFindReplace = { find, replace -> viewModel.replaceInActiveFile(find, replace) },
            onJumpToNextIssue = { viewModel.jumpToNextIssue() },
            onOpenIssuesPanel = { viewModel.selectTab(WorkspaceTab.ISSUES) },
            onConsumeJumpRequest = { viewModel.consumeJumpToLine() },
        )
    } else {
        EditorEmptyState(
            folderName = state.folderName,
            fileTree = state.fileTree,
            onCreateLanguageFile = { lang -> viewModel.openNewFileDialog(lang, null) },
            onOpenExistingFile = { node -> viewModel.openFile(node, switchToEditor = switchToEditorOnOpen) },
            onOpenFilesTab = { viewModel.selectTab(WorkspaceTab.FILES) },
            onOpenAiBuilder = { viewModel.selectTab(WorkspaceTab.AI) },
            onOpenPractice = { viewModel.setOverlayScreen(AppOverlayScreen.PRACTICE) },
            onPickImageFromGallery = onPickImageFromGallery,
        )
    }
}

@Composable
private fun OpenTabsStrip(
    tabs: List<OpenFileTab>,
    activeFileId: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
) {
    val syntax = CodeMateThemeTokens.syntax
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = tab.id == activeFileId
            val bg = if (selected) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
            val border = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = bg,
                modifier = Modifier
                    .border(1.dp, border, RoundedCornerShape(10.dp))
                    .clickable { onSelectTab(tab.id) }
                    .testTag("open_tab_${tab.name}"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LanguageBadge(tab.language)
                    Text(
                        text = tab.name,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (tab.diagnostics.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    } else if (tab.isDirty) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(syntax.warning)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onCloseTab(tab.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_tab),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceNavIcon(
    tab: WorkspaceTab,
    selected: Boolean,
    issueCount: Int,
    hasErrors: Boolean,
) {
    val icon = when (tab) {
        WorkspaceTab.FILES -> if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder
        WorkspaceTab.EDITOR -> if (selected) Icons.Rounded.Code else Icons.Outlined.Code
        WorkspaceTab.ISSUES -> if (selected) Icons.Rounded.BugReport else Icons.Outlined.BugReport
        WorkspaceTab.AI -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
        WorkspaceTab.PREVIEW -> if (selected) Icons.Rounded.PlayCircle else Icons.Outlined.PlayCircle
    }

    if (tab == WorkspaceTab.ISSUES && issueCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (hasErrors) {
                        MaterialTheme.colorScheme.error
                    } else {
                        CodeMateThemeTokens.syntax.warning
                    }
                ) {
                    Text(if (issueCount > 99) "99+" else issueCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
