package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CodeMateAiService
import com.example.analyzer.CodeFormatter
import com.example.analyzer.RealTimeSyntaxAnalyzer
import com.example.cloud.CloudAccountInfo
import com.example.cloud.CloudFileEntry
import com.example.cloud.CloudProjectRecord
import com.example.cloud.CloudSyncRepository
import com.example.data.AiFixProposal
import com.example.data.AiProjectIdeaResult
import com.example.data.AiTaskState
import com.example.data.AppOverlayScreen
import com.example.data.ChatMessage
import com.example.data.ChatRole
import com.example.data.CodeDiagnostic
import com.example.data.CodeLanguage
import com.example.data.CodeSnippetTemplate
import com.example.data.CodingChallenge
import com.example.data.ConsoleEntry
import com.example.data.ConsoleLevel
import com.example.data.DiagnosticSummary
import com.example.data.EditorSettings
import com.example.data.GenerationScope
import com.example.data.LearningStats
import com.example.data.LocalProjectRepository
import com.example.data.OpenFileTab
import com.example.data.PreferencesManager
import com.example.data.ProjectNode
import com.example.data.ProjectSource
import com.example.data.PythonTraceState
import com.example.data.RecentFolder
import com.example.data.SavedProject
import com.example.data.WorkspaceTab
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "CodeMateViewModel"

data class CodeMateUiState(
    val activeTab: WorkspaceTab = WorkspaceTab.FILES,
    val folderName: String = "Starter Workspace",
    val folderUriString: String = "",
    val isStarterWorkspace: Boolean = true,
    val isZipWorkspace: Boolean = false,
    val fileTree: List<ProjectNode> = emptyList(),
    val expandedFolderIds: Set<String> = emptySet(),
    val recentFolders: List<RecentFolder> = emptyList(),
    val savedProjects: List<SavedProject> = emptyList(),
    val showNewProjectDialog: Boolean = false,
    val deleteProjectTarget: SavedProject? = null,
    val fileErrorCounts: Map<String, Int> = emptyMap(),
    val fileSearchQuery: String = "",
    val languageFilter: CodeLanguage? = null,
    val openTabs: List<OpenFileTab> = emptyList(),
    val activeFileId: String? = null,
    val editorValue: TextFieldValue = TextFieldValue(""),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val diagnostics: List<CodeDiagnostic> = emptyList(),
    val diagnosticSummary: DiagnosticSummary = DiagnosticSummary(),
    val isLoadingFiles: Boolean = false,
    val isSaving: Boolean = false,
    val statusBanner: String? = null,
    val lastUndoSnapshot: String? = null,
    val aiTaskState: AiTaskState = AiTaskState.Idle,
    val pendingFixProposal: AiFixProposal? = null,
    val chatMessages: List<ChatMessage> = emptyList(),
    val isChatStreaming: Boolean = false,
    val previewHtml: String = "",
    val previewVersion: Int = 0,
    val consoleEntries: List<ConsoleEntry> = emptyList(),
    val pythonTrace: PythonTraceState = PythonTraceState(),
    val settings: EditorSettings = EditorSettings(),
    val showSettingsDialog: Boolean = false,
    val overlayScreen: AppOverlayScreen = AppOverlayScreen.NONE,
    val showOnboarding: Boolean = false,
    val showClearConfirmDialog: Boolean = false,
    val newFileDialogLanguage: CodeLanguage? = null,
    val showNewFileDialog: Boolean = false,
    val newFileParentNode: ProjectNode? = null,
    val renameTarget: ProjectNode? = null,
    val deleteTarget: ProjectNode? = null,
    val previewImageNode: ProjectNode? = null,
    val jumpToLineRequest: Pair<Int, Long>? = null,
    val isGeneratingIdea: Boolean = false,
    val ideaResult: AiProjectIdeaResult? = null,
    val ideaError: String? = null,
    val stats: LearningStats = LearningStats(),
    val completedChallengeKeys: Set<String> = emptySet(),
    val account: CloudAccountInfo? = null,
    val cloudProjects: List<CloudProjectRecord> = emptyList(),
    val isCloudSyncing: Boolean = false,
) {
    val activeFile: OpenFileTab?
        get() = openTabs.firstOrNull { it.id == activeFileId }

    val totalWorkspaceFiles: Int
        get() = fileTree.sumOf { it.recursiveFileCount }

    val totalWorkspaceIssues: Int
        get() = fileErrorCounts.values.sum()

    val isLocalWorkspace: Boolean
        get() = isStarterWorkspace || isZipWorkspace || folderUriString.startsWith("file://")
}

class CodeMateViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesManager(application.applicationContext)
    private val repository = LocalProjectRepository(application.applicationContext, prefs)
    private val aiService = CodeMateAiService()
    private val cloudRepo = CloudSyncRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        CodeMateUiState(
            settings = prefs.loadSettings(),
            recentFolders = prefs.loadRecentFolders(),
            showOnboarding = !prefs.isOnboardingCompleted(),
            stats = prefs.loadStats(),
            completedChallengeKeys = prefs.loadCompletedChallenges(),
            chatMessages = listOf(
                ChatMessage(
                    id = "welcome",
                    role = ChatRole.ASSISTANT,
                    text = "I'm ready to help with your HTML, CSS, JavaScript, Python, and ZIP project files. Open a file or ask me to explain mistakes, fix bugs, or optimize code.",
                )
            ),
        )
    )
    val uiState: StateFlow<CodeMateUiState> = _uiState.asStateFlow()

    private val undoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val redoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val aiDiagnosticsByFile = mutableMapOf<String, List<CodeDiagnostic>>()
    private var analysisJob: Job? = null
    private var autoSaveJob: Job? = null
    private var chatJob: Job? = null
    private var profileSyncJob: Job? = null
    private var projectsSyncJob: Job? = null
    private var challengesSyncJob: Job? = null

    init {
        loadInitialWorkspace()
        refreshAuthStateAndListeners()
    }

    private fun loadInitialWorkspace() {
        val lastUri = prefs.getLastFolderUri()
        val matchingRecent = prefs.loadRecentFolders().firstOrNull { it.uriString == lastUri }
        viewModelScope.launch {
            when {
                !lastUri.isNullOrBlank() && lastUri.startsWith("content://") -> {
                    val result = repository.loadSafTree(Uri.parse(lastUri))
                    if (result.isSuccess) {
                        val (name, tree) = result.getOrThrow()
                        applyLoadedFolder(
                            uriString = lastUri,
                            folderName = name,
                            nodes = tree,
                            isStarter = false,
                            isZip = false,
                            openDefaultFile = false,
                            switchToEditorOnOpen = false,
                        )
                    } else {
                        loadStarterWorkspace(switchToEditor = false)
                    }
                }
                !lastUri.isNullOrBlank() && (matchingRecent?.isZipWorkspace == true || lastUri.startsWith("file://")) -> {
                    val isStarterPath = lastUri.contains("codemate_starter_workspace")
                    val fallbackName = matchingRecent?.displayName ?: if (isStarterPath) "Starter Workspace" else "Saved Project"
                    val isZip = matchingRecent?.isZipWorkspace == true || lastUri.contains("codemate_zip_projects")
                    val result = repository.loadLocalWorkspaceTree(lastUri, fallbackName)
                    if (result.isSuccess) {
                        val (name, tree) = result.getOrThrow()
                        applyLoadedFolder(
                            uriString = lastUri,
                            folderName = matchingRecent?.displayName?.ifBlank { name } ?: name,
                            nodes = tree,
                            isStarter = isStarterPath,
                            isZip = isZip,
                            openDefaultFile = false,
                            switchToEditorOnOpen = false,
                        )
                    } else {
                        loadStarterWorkspace(switchToEditor = false)
                    }
                }
                else -> loadStarterWorkspace(switchToEditor = false)
            }
        }
    }

    fun loadStarterWorkspace(forceReset: Boolean = false, switchToEditor: Boolean = false) {
        viewModelScope.launch {
            if (!forceReset) flushAllDirtyFilesNow()
            _uiState.update { it.copy(isLoadingFiles = true) }
            if (forceReset) {
                repository.ensureStarterWorkspace(forceReset = true)
            }
            val (name, nodes) = repository.loadStarterTree()
            val uri = repository.getStarterWorkspaceUri()
            prefs.setLastFolderUri(uri)
            prefs.saveRecentFolder(
                RecentFolder(
                    uriString = uri,
                    displayName = name,
                    isStarterSandbox = true,
                    isZipWorkspace = false,
                )
            )
            applyLoadedFolder(
                uriString = uri,
                folderName = name,
                nodes = nodes,
                isStarter = true,
                isZip = false,
                openDefaultFile = true,
                switchToEditorOnOpen = switchToEditor,
            )
        }
    }

    fun importSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            flushAllDirtyFilesNow()
            _uiState.update { it.copy(isLoadingFiles = true) }
            repository.persistTreePermission(treeUri)
            val result = repository.loadSafTree(treeUri)
            result.onSuccess { (name, nodes) ->
                val uriStr = treeUri.toString()
                prefs.setLastFolderUri(uriStr)
                prefs.saveRecentFolder(
                    RecentFolder(
                        uriString = uriStr,
                        displayName = name,
                        isStarterSandbox = false,
                        isZipWorkspace = false,
                    )
                )
                applyLoadedFolder(
                    uriString = uriStr,
                    folderName = name,
                    nodes = nodes,
                    isStarter = false,
                    isZip = false,
                    openDefaultFile = true,
                    switchToEditorOnOpen = true,
                )
                showBanner("Opened folder '$name'")
            }.onFailure { err ->
                Log.e(TAG, "Failed to open SAF folder", err)
                _uiState.update { it.copy(isLoadingFiles = false) }
                showBanner(err.localizedMessage ?: "Unable to read selected folder.")
            }
        }
    }

    fun importZipFolder(zipUri: Uri) {
        viewModelScope.launch {
            flushAllDirtyFilesNow()
            _uiState.update { it.copy(isLoadingFiles = true) }
            repository.importZipArchive(zipUri)
                .onSuccess { outcome ->
                    prefs.setLastFolderUri(outcome.rootUriString)
                    prefs.saveRecentFolder(
                        RecentFolder(
                            uriString = outcome.rootUriString,
                            displayName = outcome.displayName,
                            isStarterSandbox = false,
                            isZipWorkspace = true,
                        )
                    )
                    applyLoadedFolder(
                        uriString = outcome.rootUriString,
                        folderName = outcome.displayName,
                        nodes = outcome.nodes,
                        isStarter = false,
                        isZip = true,
                        openDefaultFile = true,
                        switchToEditorOnOpen = false,
                    )
                    showBanner("Extracted '${outcome.displayName}' (${outcome.extractedFileCount} files)")
                }
                .onFailure { err ->
                    Log.e(TAG, "Failed to import ZIP archive", err)
                    _uiState.update { it.copy(isLoadingFiles = false) }
                    showBanner(err.localizedMessage ?: "Unable to open ZIP archive.")
                }
        }
    }

    fun exportProjectAsZip(outputUri: Uri) {
        val state = _uiState.value
        if (state.folderUriString.isBlank()) {
            showBanner("No active workspace to export.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            repository.exportFolderAsZip(
                rootUriString = state.folderUriString,
                isLocalFolder = state.isLocalWorkspace,
                outputUri = outputUri,
            ).onSuccess { count ->
                _uiState.update { it.copy(isSaving = false) }
                showBanner("Exported $count file${if (count == 1) "" else "s"} to ZIP")
            }.onFailure { err ->
                Log.e(TAG, "Failed to export ZIP", err)
                _uiState.update { it.copy(isSaving = false) }
                showBanner(err.localizedMessage ?: "Failed to export ZIP archive.")
            }
        }
    }

    fun openRecentFolder(folder: RecentFolder) {
        when {
            folder.isStarterSandbox -> loadStarterWorkspace(switchToEditor = false)
            folder.isZipWorkspace || folder.uriString.startsWith("file://") -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoadingFiles = true) }
                    repository.loadLocalWorkspaceTree(folder.uriString, folder.displayName)
                        .onSuccess { (name, nodes) ->
                            prefs.setLastFolderUri(folder.uriString)
                            prefs.saveRecentFolder(folder)
                            applyLoadedFolder(
                                uriString = folder.uriString,
                                folderName = name,
                                nodes = nodes,
                                isStarter = false,
                                isZip = folder.isZipWorkspace,
                                openDefaultFile = true,
                                switchToEditorOnOpen = false,
                            )
                            showBanner(if (folder.isZipWorkspace) "Opened archive '$name'" else "Opened project '$name'")
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(isLoadingFiles = false) }
                            showBanner(err.localizedMessage ?: "Project folder is no longer available.")
                        }
                }
            }
            else -> importSafFolder(Uri.parse(folder.uriString))
        }
    }

    fun setShowNewProjectDialog(show: Boolean) {
        _uiState.update { it.copy(showNewProjectDialog = show) }
    }

    fun setDeleteProjectTarget(project: SavedProject?) {
        _uiState.update { it.copy(deleteProjectTarget = project) }
    }

    fun refreshSavedProjects() {
        viewModelScope.launch {
            val recent = prefs.loadRecentFolders()
            val local = repository.listSavedProjects(recent)
            val cloud = _uiState.value.cloudProjects.map { record ->
                SavedProject(
                    id = "cloud_${record.id}",
                    name = record.title.ifBlank { "Cloud Project" },
                    uriString = "",
                    source = ProjectSource.CLOUD,
                    fileCount = record.files.size,
                    lastModifiedMs = record.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                    cloudProjectId = record.id,
                )
            }
            val merged = (local + cloud).sortedByDescending { it.lastModifiedMs }
            _uiState.update { it.copy(recentFolders = recent, savedProjects = merged) }
        }
    }

    fun createNewProject(projectName: String) {
        viewModelScope.launch {
            flushAllDirtyFilesNow()
            _uiState.update { it.copy(showNewProjectDialog = false, isLoadingFiles = true) }
            repository.createBlankProject(projectName)
                .onSuccess { outcome ->
                    prefs.setLastFolderUri(outcome.project.uriString)
                    prefs.saveRecentFolder(
                        RecentFolder(
                            uriString = outcome.project.uriString,
                            displayName = outcome.project.name,
                            isStarterSandbox = false,
                            isZipWorkspace = false,
                        )
                    )
                    applyLoadedFolder(
                        uriString = outcome.project.uriString,
                        folderName = outcome.project.name,
                        nodes = outcome.nodes,
                        isStarter = false,
                        isZip = false,
                        openDefaultFile = true,
                        switchToEditorOnOpen = false,
                    )
                    showBanner("Created project '${outcome.project.name}'. Previous work stays in Projects.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingFiles = false) }
                    showBanner(err.localizedMessage ?: "Could not create project.")
                }
        }
    }

    fun saveCurrentWorkspaceAsProject(projectName: String) {
        val state = _uiState.value
        val sourceUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        viewModelScope.launch {
            _uiState.update { it.copy(showNewProjectDialog = false, isSaving = true) }
            repository.saveCopyOfCurrentWorkspace(
                projectName = projectName,
                sourceRootUriString = sourceUri,
                isLocalFolder = state.isLocalWorkspace,
            ).onSuccess { outcome ->
                prefs.saveRecentFolder(
                    RecentFolder(
                        uriString = outcome.project.uriString,
                        displayName = outcome.project.name,
                        isStarterSandbox = false,
                        isZipWorkspace = false,
                    )
                )
                _uiState.update { it.copy(isSaving = false) }
                refreshSavedProjects()
                showBanner("Saved copy '${outcome.project.name}' (${outcome.project.fileCount} files) to Projects")
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false) }
                showBanner(err.localizedMessage ?: "Could not save project copy.")
            }
        }
    }

    fun openSavedProject(project: SavedProject) {
        viewModelScope.launch {
            flushAllDirtyFilesNow()
            when (project.source) {
                ProjectSource.STARTER -> loadStarterWorkspace(switchToEditor = false)
                ProjectSource.CLOUD -> {
                    val record = _uiState.value.cloudProjects.firstOrNull { it.id == project.cloudProjectId }
                    if (record != null) {
                        restoreCloudProject(record)
                    } else {
                        showBanner("Cloud project is no longer available.")
                    }
                }
                ProjectSource.LINKED_FOLDER -> importSafFolder(Uri.parse(project.uriString))
                ProjectSource.SAVED, ProjectSource.ZIP -> {
                    _uiState.update { it.copy(isLoadingFiles = true) }
                    repository.loadLocalWorkspaceTree(project.uriString, project.name)
                        .onSuccess { (name, nodes) ->
                            prefs.setLastFolderUri(project.uriString)
                            prefs.saveRecentFolder(
                                RecentFolder(
                                    uriString = project.uriString,
                                    displayName = project.name.ifBlank { name },
                                    isStarterSandbox = false,
                                    isZipWorkspace = project.source == ProjectSource.ZIP,
                                )
                            )
                            applyLoadedFolder(
                                uriString = project.uriString,
                                folderName = project.name.ifBlank { name },
                                nodes = nodes,
                                isStarter = false,
                                isZip = project.source == ProjectSource.ZIP,
                                openDefaultFile = true,
                                switchToEditorOnOpen = false,
                            )
                            showBanner("Opened project '${project.name}'")
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(isLoadingFiles = false) }
                            showBanner(err.localizedMessage ?: "Could not open project.")
                        }
                }
            }
        }
    }

    fun deleteSavedProject(project: SavedProject) {
        if (project.source == ProjectSource.CLOUD) {
            val id = project.cloudProjectId ?: return
            _uiState.update { it.copy(deleteProjectTarget = null) }
            deleteCloudProject(id)
            return
        }
        viewModelScope.launch {
            val wasActive = _uiState.value.folderUriString == project.uriString
            repository.deleteSavedProject(project)
                .onSuccess {
                    _uiState.update { it.copy(deleteProjectTarget = null) }
                    if (wasActive && project.source != ProjectSource.STARTER) {
                        loadStarterWorkspace(switchToEditor = false)
                    } else {
                        if (wasActive) {
                            _uiState.update {
                                it.copy(
                                    openTabs = emptyList(),
                                    activeFileId = null,
                                    editorValue = TextFieldValue(""),
                                    diagnostics = emptyList(),
                                    diagnosticSummary = DiagnosticSummary(),
                                    fileErrorCounts = emptyMap(),
                                )
                            }
                        }
                        refreshFileTree()
                    }
                    refreshSavedProjects()
                    showBanner("Removed project '${project.name}'")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(deleteProjectTarget = null) }
                    showBanner(err.localizedMessage ?: "Could not delete project.")
                }
        }
    }

    fun importStandaloneFile(uri: Uri) {
        viewModelScope.launch {
            repository.importStandaloneFile(uri)
                .onSuccess { node ->
                    openFile(node, switchToEditor = true)
                    showBanner("Imported '${node.name}'")
                }
                .onFailure { err ->
                    Log.e(TAG, "Failed to import file", err)
                    showBanner(err.localizedMessage ?: "Unable to open file.")
                }
        }
    }

    private suspend fun applyLoadedFolder(
        uriString: String,
        folderName: String,
        nodes: List<ProjectNode>,
        isStarter: Boolean,
        isZip: Boolean,
        openDefaultFile: Boolean = false,
        switchToEditorOnOpen: Boolean = true,
    ) {
        val dirIds = collectDirectoryIds(nodes)
        _uiState.update {
            it.copy(
                folderName = folderName,
                folderUriString = uriString,
                isStarterWorkspace = isStarter,
                isZipWorkspace = isZip,
                fileTree = nodes,
                expandedFolderIds = dirIds,
                recentFolders = prefs.loadRecentFolders(),
                isLoadingFiles = false,
                fileSearchQuery = "",
                languageFilter = null,
                openTabs = if (openDefaultFile) emptyList() else it.openTabs,
                activeFileId = if (openDefaultFile) null else it.activeFileId,
            )
        }
        scanAllFileDiagnostics(nodes)
        refreshSavedProjects()
        if (openDefaultFile) {
            val firstFile = flattenFiles(nodes).let { files ->
                files.firstOrNull { it.name.equals("index.html", ignoreCase = true) }
                    ?: files.firstOrNull { it.language in CodeLanguage.primaryLanguages }
                    ?: files.firstOrNull()
            }
            if (firstFile != null) {
                openFile(firstFile, switchToEditor = switchToEditorOnOpen)
            } else {
                _uiState.update { it.copy(activeTab = WorkspaceTab.FILES) }
            }
        }
    }

    private fun scanAllFileDiagnostics(nodes: List<ProjectNode>) {
        viewModelScope.launch {
            val counts = mutableMapOf<String, Int>()
            flattenFiles(nodes).take(60).forEach { file ->
                if (file.language in listOf(
                        CodeLanguage.HTML,
                        CodeLanguage.CSS,
                        CodeLanguage.JAVASCRIPT,
                        CodeLanguage.PYTHON,
                        CodeLanguage.JSON,
                    )
                ) {
                    val content = repository.readFileContent(file.uriString, file.isLocalFile).getOrNull()
                    if (content != null) {
                        val diags = RealTimeSyntaxAnalyzer.analyze(content, file.language)
                        if (diags.isNotEmpty()) {
                            counts[file.id] = diags.size
                        }
                    }
                }
            }
            _uiState.update { it.copy(fileErrorCounts = counts) }
        }
    }

    fun updateFileSearchQuery(query: String) {
        _uiState.update { it.copy(fileSearchQuery = query) }
    }

    fun selectLanguageFilter(language: CodeLanguage?) {
        _uiState.update { state ->
            state.copy(languageFilter = if (state.languageFilter == language) null else language)
        }
    }

    fun selectTab(tab: WorkspaceTab) {
        if (_uiState.value.settings.autoSave) {
            flushAllDirtyFiles(silent = true)
        }
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == WorkspaceTab.PREVIEW) {
            refreshPreview()
        }
    }

    fun toggleFolderExpanded(folderId: String) {
        _uiState.update { state ->
            val next = if (folderId in state.expandedFolderIds) {
                state.expandedFolderIds - folderId
            } else {
                state.expandedFolderIds + folderId
            }
            state.copy(expandedFolderIds = next)
        }
    }

    fun openFile(node: ProjectNode, switchToEditor: Boolean = true) {
        if (node.isDirectory) {
            toggleFolderExpanded(node.id)
            return
        }
        if (CodeLanguage.isImageExtension(node.name) && !node.name.endsWith(".svg", ignoreCase = true)) {
            _uiState.update { it.copy(previewImageNode = node) }
            return
        }
        val existing = _uiState.value.openTabs.firstOrNull { it.id == node.id }
        if (existing != null) {
            activateTab(existing.id, switchToEditor)
            return
        }
        viewModelScope.launch {
            repository.readFileContent(node.uriString, node.isLocalFile)
                .onSuccess { content ->
                    val diags = if (_uiState.value.settings.realTimeCheck) {
                        RealTimeSyntaxAnalyzer.analyze(content, node.language)
                    } else emptyList()

                    val newTab = OpenFileTab(
                        id = node.id,
                        name = node.name,
                        relativePath = node.relativePath,
                        uriString = node.uriString,
                        isLocalFile = node.isLocalFile,
                        language = node.language,
                        originalContent = content,
                        currentContent = content,
                        diagnostics = diags,
                    )
                    _uiState.update { state ->
                        state.copy(
                            openTabs = state.openTabs + newTab,
                            activeFileId = newTab.id,
                            editorValue = TextFieldValue(content, TextRange(0)),
                            diagnostics = diags,
                            diagnosticSummary = DiagnosticSummary.from(diags),
                            canUndo = !undoStacks[newTab.id].isNullOrEmpty(),
                            canRedo = !redoStacks[newTab.id].isNullOrEmpty(),
                            activeTab = if (switchToEditor) WorkspaceTab.EDITOR else state.activeTab,
                            pythonTrace = PythonTraceState(),
                            fileErrorCounts = if (diags.isEmpty()) {
                                state.fileErrorCounts - newTab.id
                            } else {
                                state.fileErrorCounts + (newTab.id to diags.size)
                            },
                        )
                    }
                }
                .onFailure { err ->
                    Log.e(TAG, "Failed to read file ${node.name}", err)
                    showBanner(err.localizedMessage ?: "Failed to read '${node.name}'.")
                }
        }
    }

    fun activateTab(fileId: String, switchToEditor: Boolean = false) {
        val state = _uiState.value
        val target = state.openTabs.firstOrNull { it.id == fileId } ?: return
        if (state.settings.autoSave && state.activeFileId != fileId) {
            flushAllDirtyFiles(silent = true)
        }
        val mergedDiags = mergeDiagnostics(
            local = if (state.settings.realTimeCheck) {
                RealTimeSyntaxAnalyzer.analyze(target.currentContent, target.language)
            } else emptyList(),
            ai = aiDiagnosticsByFile[fileId].orEmpty(),
        )
        _uiState.update {
            it.copy(
                activeFileId = fileId,
                editorValue = TextFieldValue(
                    target.currentContent,
                    TextRange(target.cursorOffset.coerceIn(0, target.currentContent.length)),
                ),
                diagnostics = mergedDiags,
                diagnosticSummary = DiagnosticSummary.from(mergedDiags),
                canUndo = !undoStacks[fileId].isNullOrEmpty(),
                canRedo = !redoStacks[fileId].isNullOrEmpty(),
                activeTab = if (switchToEditor) WorkspaceTab.EDITOR else it.activeTab,
                pythonTrace = PythonTraceState(),
            )
        }
    }

    fun closeTab(fileId: String) {
        val tab = _uiState.value.openTabs.firstOrNull { it.id == fileId }
        if (tab != null && tab.isDirty && _uiState.value.settings.autoSave) {
            viewModelScope.launch {
                repository.writeFileContent(tab.uriString, tab.isLocalFile, tab.currentContent)
                closeTabsMatching(setOf(fileId))
            }
            return
        }
        closeTabsMatching(setOf(fileId))
    }

    private fun closeTabsMatching(idsToClose: Set<String>) {
        _uiState.update { state ->
            val remaining = state.openTabs.filterNot { it.id in idsToClose }
            if (remaining.size == state.openTabs.size) return@update state
            val nextActive = if (state.activeFileId in idsToClose) {
                remaining.lastOrNull()
            } else {
                remaining.firstOrNull { it.id == state.activeFileId } ?: remaining.lastOrNull()
            }
            val nextDiags = nextActive?.diagnostics.orEmpty()
            state.copy(
                openTabs = remaining,
                activeFileId = nextActive?.id,
                editorValue = TextFieldValue(nextActive?.currentContent.orEmpty()),
                diagnostics = nextDiags,
                diagnosticSummary = DiagnosticSummary.from(nextDiags),
                canUndo = nextActive != null && !undoStacks[nextActive.id].isNullOrEmpty(),
                canRedo = nextActive != null && !redoStacks[nextActive.id].isNullOrEmpty(),
            )
        }
    }

    fun onEditorValueChange(newValue: TextFieldValue) {
        val currentState = _uiState.value
        val active = currentState.activeFile ?: return
        val oldText = currentState.editorValue.text
        val newText = newValue.text

        if (newText != oldText) {
            pushUndo(active.id, oldText)
            redoStacks[active.id]?.clear()
            aiDiagnosticsByFile.remove(active.id)
        }

        _uiState.update { state ->
            val updatedTabs = state.openTabs.map { tab ->
                if (tab.id == active.id) {
                    tab.copy(
                        currentContent = newText,
                        isDirty = tab.originalContent != newText,
                        cursorOffset = newValue.selection.start,
                    )
                } else tab
            }
            state.copy(
                editorValue = newValue,
                openTabs = updatedTabs,
                canUndo = !undoStacks[active.id].isNullOrEmpty(),
                canRedo = !redoStacks[active.id].isNullOrEmpty(),
            )
        }

        if (newText != oldText) {
            if (currentState.settings.realTimeCheck) {
                scheduleRealTimeAnalysis(active.id, newText, active.language)
            }
            if (currentState.settings.autoSave) {
                scheduleAutoSave()
            }
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(600L)
            flushAllDirtyFilesNow()
        }
    }

    fun flushAllDirtyFiles(silent: Boolean = true) {
        if (!_uiState.value.settings.autoSave && silent) return
        autoSaveJob?.cancel()
        viewModelScope.launch {
            flushAllDirtyFilesNow(showSavedBanner = !silent)
        }
    }

    private suspend fun flushAllDirtyFilesNow(showSavedBanner: Boolean = false) {
        val dirtyTabs = _uiState.value.openTabs.filter { it.isDirty }
        if (dirtyTabs.isEmpty()) return
        _uiState.update { it.copy(isSaving = true) }
        val savedIds = mutableMapOf<String, String>()
        var hadError = false
        for (tab in dirtyTabs) {
            val result = repository.writeFileContent(tab.uriString, tab.isLocalFile, tab.currentContent)
            if (result.isSuccess) {
                savedIds[tab.id] = tab.currentContent
            } else {
                hadError = true
                Log.e(TAG, "Auto-save failed for ${tab.name}", result.exceptionOrNull())
            }
        }
        _uiState.update { state ->
            val updatedTabs = state.openTabs.map { tab ->
                val savedContent = savedIds[tab.id]
                if (savedContent != null && tab.currentContent == savedContent) {
                    tab.copy(originalContent = savedContent, isDirty = false)
                } else if (savedContent != null) {
                    tab.copy(originalContent = savedContent, isDirty = true)
                } else {
                    tab
                }
            }
            state.copy(
                openTabs = updatedTabs,
                isSaving = false,
                statusBanner = when {
                    hadError -> "Auto-save had trouble writing a file."
                    showSavedBanner && savedIds.isNotEmpty() -> "All changes saved"
                    else -> state.statusBanner
                },
            )
        }
    }

    fun insertSnippet(snippet: String) {
        val current = _uiState.value.editorValue
        val actual = if (snippet == "\t") {
            " ".repeat(_uiState.value.settings.tabSize)
        } else snippet
        val start = current.selection.min.coerceIn(0, current.text.length)
        val end = current.selection.max.coerceIn(start, current.text.length)
        val updated = current.text.replaceRange(start, end, actual)
        val cursor = start + actual.length
        onEditorValueChange(TextFieldValue(updated, TextRange(cursor)))
    }

    fun undo() {
        val active = _uiState.value.activeFile ?: return
        val stack = undoStacks[active.id] ?: return
        if (stack.isEmpty()) return
        val previous = stack.removeLast()
        pushRedo(active.id, _uiState.value.editorValue.text)
        applyCodeContent(active.id, previous, pushToUndo = false)
    }

    fun redo() {
        val active = _uiState.value.activeFile ?: return
        val stack = redoStacks[active.id] ?: return
        if (stack.isEmpty()) return
        val next = stack.removeLast()
        pushUndo(active.id, _uiState.value.editorValue.text)
        applyCodeContent(active.id, next, pushToUndo = false)
    }

    private fun pushUndo(fileId: String, text: String) {
        val stack = undoStacks.getOrPut(fileId) { ArrayDeque() }
        if (stack.lastOrNull() == text) return
        if (stack.size >= 40) stack.removeFirst()
        stack.addLast(text)
    }

    private fun pushRedo(fileId: String, text: String) {
        val stack = redoStacks.getOrPut(fileId) { ArrayDeque() }
        if (stack.size >= 40) stack.removeFirst()
        stack.addLast(text)
    }

    private fun scheduleRealTimeAnalysis(fileId: String, code: String, language: CodeLanguage) {
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            delay(180)
            val local = RealTimeSyntaxAnalyzer.analyze(code, language)
            val merged = mergeDiagnostics(local, aiDiagnosticsByFile[fileId].orEmpty())
            _uiState.update { state ->
                if (state.activeFileId != fileId) return@update state
                val updatedTabs = state.openTabs.map { tab ->
                    if (tab.id == fileId) tab.copy(diagnostics = merged) else tab
                }
                state.copy(
                    openTabs = updatedTabs,
                    diagnostics = merged,
                    diagnosticSummary = DiagnosticSummary.from(merged),
                    fileErrorCounts = if (merged.isEmpty()) {
                        state.fileErrorCounts - fileId
                    } else {
                        state.fileErrorCounts + (fileId to merged.size)
                    },
                )
            }
        }
    }

    private fun applyCodeContent(fileId: String, newCode: String, pushToUndo: Boolean = true) {
        val active = _uiState.value.openTabs.firstOrNull { it.id == fileId } ?: return
        if (pushToUndo) {
            pushUndo(fileId, active.currentContent)
            redoStacks[fileId]?.clear()
        }
        aiDiagnosticsByFile.remove(fileId)
        val localDiags = if (_uiState.value.settings.realTimeCheck) {
            RealTimeSyntaxAnalyzer.analyze(newCode, active.language)
        } else emptyList()

        _uiState.update { state ->
            val updatedTabs = state.openTabs.map { tab ->
                if (tab.id == fileId) {
                    tab.copy(
                        currentContent = newCode,
                        isDirty = tab.originalContent != newCode,
                        diagnostics = localDiags,
                    )
                } else tab
            }
            val isActive = state.activeFileId == fileId
            state.copy(
                openTabs = updatedTabs,
                editorValue = if (isActive) {
                    TextFieldValue(
                        newCode,
                        TextRange(state.editorValue.selection.start.coerceIn(0, newCode.length)),
                    )
                } else state.editorValue,
                diagnostics = if (isActive) localDiags else state.diagnostics,
                diagnosticSummary = if (isActive) DiagnosticSummary.from(localDiags) else state.diagnosticSummary,
                canUndo = !undoStacks[fileId].isNullOrEmpty(),
                canRedo = !redoStacks[fileId].isNullOrEmpty(),
                fileErrorCounts = if (localDiags.isEmpty()) {
                    state.fileErrorCounts - fileId
                } else {
                    state.fileErrorCounts + (fileId to localDiags.size)
                },
            )
        }
        if (_uiState.value.settings.autoSave || _uiState.value.settings.autoSaveOnFix) {
            scheduleAutoSave()
        }
    }

    fun autoFixAllIssues() {
        val active = _uiState.value.activeFile ?: return
        val before = active.currentContent
        val result = RealTimeSyntaxAnalyzer.applyAllAutoFixes(before, active.language)

        if (result.fixedCode != before) {
            applyCodeContent(active.id, result.fixedCode, pushToUndo = true)
            val remaining = RealTimeSyntaxAnalyzer.analyze(result.fixedCode, active.language)
            val summary = if (remaining.isEmpty()) {
                "Fixed ${result.changes.size} issue${if (result.changes.size == 1) "" else "s"} — code is clean!"
            } else {
                "Applied ${result.changes.size} auto-fix${if (result.changes.size == 1) "" else "es"} · ${remaining.size} remaining (try AI Deep Fix)"
            }
            _uiState.update { it.copy(statusBanner = summary, lastUndoSnapshot = before) }
            bumpStat(bugsDelta = result.changes.size.coerceAtLeast(1))
        } else if (_uiState.value.diagnostics.isNotEmpty()) {
            runAiDeepFix()
        } else {
            showBanner("No issues found to fix in ${active.name}.")
        }
    }

    fun fixSingleDiagnostic(diagnostic: CodeDiagnostic) {
        val active = _uiState.value.activeFile ?: return
        if (diagnostic.isFromAi) {
            runAiDeepFix()
            return
        }
        val before = active.currentContent
        val fixed = RealTimeSyntaxAnalyzer.applySingleFix(before, active.language, diagnostic)
        if (fixed != before) {
            applyCodeContent(active.id, fixed, pushToUndo = true)
            showBanner("Fixed line ${diagnostic.line}: ${diagnostic.fixLabel ?: "applied"}")
        } else {
            runAiDeepFix()
        }
    }

    fun undoLastAutoFix() {
        val active = _uiState.value.activeFile ?: return
        val snapshot = _uiState.value.lastUndoSnapshot ?: return
        applyCodeContent(active.id, snapshot, pushToUndo = false)
        _uiState.update { it.copy(lastUndoSnapshot = null, statusBanner = "Reverted last fix") }
    }

    fun jumpToLine(lineNumber: Int) {
        val active = _uiState.value.activeFile ?: return
        val text = active.currentContent
        val lines = text.split('\n')
        val safeLine = lineNumber.coerceIn(1, lines.size.coerceAtLeast(1))
        var offset = 0
        for (i in 0 until safeLine - 1) {
            offset += lines[i].length + 1
        }
        _uiState.update {
            it.copy(
                activeTab = WorkspaceTab.EDITOR,
                editorValue = TextFieldValue(text, TextRange(offset.coerceIn(0, text.length))),
                jumpToLineRequest = safeLine to System.currentTimeMillis(),
            )
        }
    }

    fun jumpToNextIssue() {
        val diags = _uiState.value.diagnostics
        if (diags.isEmpty()) return
        val cursorOffset = _uiState.value.editorValue.selection.start
        val currentLine = _uiState.value.editorValue.text.take(cursorOffset).count { it == '\n' } + 1
        val next = diags.firstOrNull { it.line > currentLine } ?: diags.first()
        jumpToLine(next.line)
    }

    fun runAiDeepFix() {
        val active = _uiState.value.activeFile ?: return
        if (_uiState.value.aiTaskState is AiTaskState.Running) return
        viewModelScope.launch {
            _uiState.update { it.copy(aiTaskState = AiTaskState.Running("Analyzing ${active.name} with AI…")) }
            try {
                val outcome = aiService.analyzeAndFix(
                    fileName = active.name,
                    language = active.language,
                    code = active.currentContent,
                    localDiagnostics = RealTimeSyntaxAnalyzer.analyze(active.currentContent, active.language),
                )
                aiDiagnosticsByFile[active.id] = outcome.aiDiagnostics
                val localDiags = RealTimeSyntaxAnalyzer.analyze(active.currentContent, active.language)
                val merged = mergeDiagnostics(localDiags, outcome.aiDiagnostics)
                _uiState.update { state ->
                    state.copy(
                        aiTaskState = AiTaskState.Idle,
                        diagnostics = merged,
                        diagnosticSummary = DiagnosticSummary.from(merged),
                        pendingFixProposal = outcome.fixProposal,
                        fileErrorCounts = if (merged.isEmpty()) {
                            state.fileErrorCounts - active.id
                        } else {
                            state.fileErrorCounts + (active.id to merged.size)
                        },
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI deep fix timed out", e)
                _uiState.update {
                    it.copy(
                        aiTaskState = AiTaskState.Error("AI analysis timed out. Please try again."),
                        statusBanner = "AI analysis timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI deep fix failed", e)
                val msg = e.localizedMessage ?: "AI analysis failed."
                _uiState.update {
                    it.copy(
                        aiTaskState = AiTaskState.Error(msg),
                        statusBanner = msg,
                    )
                }
            }
        }
    }

    fun applyPendingFixProposal() {
        val proposal = _uiState.value.pendingFixProposal ?: return
        val active = _uiState.value.activeFile ?: return
        val before = active.currentContent
        applyCodeContent(active.id, proposal.proposedCode, pushToUndo = true)
        _uiState.update {
            it.copy(
                pendingFixProposal = null,
                lastUndoSnapshot = before,
                statusBanner = "Applied ${proposal.changes.size.coerceAtLeast(1)} AI fix${if (proposal.changes.size == 1) "" else "es"}",
            )
        }
    }

    fun dismissPendingFixProposal() {
        _uiState.update { it.copy(pendingFixProposal = null) }
    }

    fun applyCodeFromChat(code: String) {
        val active = _uiState.value.activeFile ?: return
        val before = active.currentContent
        applyCodeContent(active.id, code, pushToUndo = true)
        _uiState.update {
            it.copy(
                activeTab = WorkspaceTab.EDITOR,
                lastUndoSnapshot = before,
                statusBanner = "Applied code snippet to ${active.name}",
            )
        }
    }

    fun sendChatMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _uiState.value.isChatStreaming) return
        val userMsg = ChatMessage(id = UUID.randomUUID().toString(), role = ChatRole.USER, text = trimmed)
        val assistantId = UUID.randomUUID().toString()
        val placeholder = ChatMessage(
            id = assistantId,
            role = ChatRole.ASSISTANT,
            text = "",
            isStreaming = true,
        )
        val historySnapshot = _uiState.value.chatMessages
        val active = _uiState.value.activeFile
        val activeDiags = _uiState.value.diagnostics

        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg + placeholder,
                isChatStreaming = true,
            )
        }

        chatJob = viewModelScope.launch {
            try {
                val fullReply = aiService.streamChatReply(
                    history = historySnapshot,
                    userMessage = trimmed,
                    activeFileName = active?.name,
                    activeLanguage = active?.language,
                    activeCode = active?.currentContent,
                    activeDiagnostics = activeDiags,
                    onDelta = { partial ->
                        _uiState.update { state ->
                            state.copy(
                                chatMessages = state.chatMessages.map { msg ->
                                    if (msg.id == assistantId) msg.copy(text = partial, isStreaming = true) else msg
                                }
                            )
                        }
                    },
                )
                _uiState.update { state ->
                    state.copy(
                        isChatStreaming = false,
                        chatMessages = state.chatMessages.map { msg ->
                            if (msg.id == assistantId) {
                                msg.copy(
                                    text = fullReply.ifBlank { "AI returned an empty reply." },
                                    isStreaming = false,
                                )
                            } else msg
                        },
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                markChatError(assistantId, "AI reply timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                markChatError(assistantId, e.localizedMessage ?: "AI request failed.")
            }
        }
    }

    private fun markChatError(assistantId: String, message: String) {
        _uiState.update { state ->
            state.copy(
                isChatStreaming = false,
                chatMessages = state.chatMessages.map { msg ->
                    if (msg.id == assistantId) {
                        msg.copy(text = message, isStreaming = false, isError = true)
                    } else msg
                },
            )
        }
    }

    fun clearChat() {
        chatJob?.cancel()
        _uiState.update {
            it.copy(
                isChatStreaming = false,
                chatMessages = listOf(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = ChatRole.ASSISTANT,
                        text = "Chat cleared. Ask anything about your open code file or errors.",
                    )
                ),
            )
        }
    }

    fun saveActiveFile() {
        autoSaveJob?.cancel()
        val active = _uiState.value.activeFile ?: return
        val contentToSave = active.currentContent
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            repository.writeFileContent(active.uriString, active.isLocalFile, contentToSave)
                .onSuccess {
                    _uiState.update { state ->
                        val updatedTabs = state.openTabs.map { tab ->
                            if (tab.id == active.id) {
                                tab.copy(
                                    originalContent = contentToSave,
                                    isDirty = tab.currentContent != contentToSave,
                                )
                            } else tab
                        }
                        state.copy(
                            openTabs = updatedTabs,
                            isSaving = false,
                            statusBanner = "Saved ${active.name}",
                        )
                    }
                }
                .onFailure { err ->
                    Log.e(TAG, "Save failed for ${active.name}", err)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            statusBanner = err.localizedMessage ?: "Failed to save ${active.name}.",
                        )
                    }
                }
        }
    }

    fun openNewFileDialog(initialLanguage: CodeLanguage = CodeLanguage.HTML, parentNode: ProjectNode? = null) {
        _uiState.update {
            it.copy(
                showNewFileDialog = true,
                newFileDialogLanguage = initialLanguage,
                newFileParentNode = parentNode,
            )
        }
    }

    fun createNewFile(fileName: String, language: CodeLanguage) {
        val state = _uiState.value
        val workspaceRootUri = if (state.folderUriString.isBlank()) {
            repository.getStarterWorkspaceUri()
        } else {
            repository.getRootDocumentUriString(state.folderUriString, state.isLocalWorkspace)
        }
        val parentUri = state.newFileParentNode?.uriString ?: workspaceRootUri
        val isLocal = state.newFileParentNode?.isLocalFile ?: state.isLocalWorkspace
        viewModelScope.launch {
            repository.createFile(
                parentUriString = parentUri,
                workspaceRootUriString = workspaceRootUri,
                isLocalParent = isLocal,
                fileName = fileName,
                language = language,
            ).onSuccess { newNode ->
                _uiState.update { it.copy(showNewFileDialog = false, newFileParentNode = null) }
                refreshFileTree()
                openFile(newNode, switchToEditor = true)
                bumpStat(filesDelta = 1)
                showBanner("Created '${newNode.name}'")
            }.onFailure { err ->
                showBanner(err.localizedMessage ?: "Failed to create file.")
            }
        }
    }

    fun renameFile(node: ProjectNode, newName: String) {
        val state = _uiState.value
        val workspaceRootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        viewModelScope.launch {
            repository.renameFile(node, workspaceRootUri, newName)
                .onSuccess { renamed ->
                    _uiState.update { s ->
                        val updatedTabs = s.openTabs.map { tab ->
                            if (tab.id == node.id) {
                                tab.copy(
                                    id = renamed.id,
                                    name = renamed.name,
                                    relativePath = renamed.relativePath,
                                    uriString = renamed.uriString,
                                    language = renamed.language,
                                )
                            } else tab
                        }
                        s.copy(
                            renameTarget = null,
                            openTabs = updatedTabs,
                            activeFileId = if (s.activeFileId == node.id) renamed.id else s.activeFileId,
                        )
                    }
                    refreshFileTree()
                    showBanner("Renamed to '${renamed.name}'")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(renameTarget = null) }
                    showBanner(err.localizedMessage ?: "Rename failed.")
                }
        }
    }

    fun deleteNode(node: ProjectNode) {
        val affectedIds = node.collectDescendantIds()
        viewModelScope.launch {
            repository.deleteNode(node)
                .onSuccess {
                    closeTabsMatching(affectedIds)
                    _uiState.update { state ->
                        state.copy(
                            deleteTarget = null,
                            fileErrorCounts = state.fileErrorCounts - affectedIds,
                        )
                    }
                    refreshFileTree()
                    val label = if (node.isDirectory) "Deleted folder '${node.name}'" else "Deleted '${node.name}'"
                    showBanner(label)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(deleteTarget = null) }
                    showBanner(err.localizedMessage ?: "Delete failed.")
                }
        }
    }

    fun refreshFileTree() {
        val state = _uiState.value
        viewModelScope.launch {
            when {
                state.isStarterWorkspace -> {
                    val (name, nodes) = repository.loadStarterTree()
                    _uiState.update { it.copy(folderName = name, fileTree = nodes) }
                    scanAllFileDiagnostics(nodes)
                }
                state.isLocalWorkspace && state.folderUriString.isNotBlank() -> {
                    repository.loadLocalWorkspaceTree(state.folderUriString, state.folderName)
                        .onSuccess { (name, nodes) ->
                            _uiState.update { it.copy(folderName = name, fileTree = nodes) }
                            scanAllFileDiagnostics(nodes)
                        }
                }
                state.folderUriString.startsWith("content://") -> {
                    repository.loadSafTree(Uri.parse(state.folderUriString))
                        .onSuccess { (name, nodes) ->
                            _uiState.update { it.copy(folderName = name, fileTree = nodes) }
                            scanAllFileDiagnostics(nodes)
                        }
                }
            }
            refreshSavedProjects()
        }
    }

    fun refreshPreview() {
        viewModelScope.launch {
            val state = _uiState.value
            val files = flattenFiles(state.fileTree)
            val htmlTab = state.activeFile?.takeIf { it.language == CodeLanguage.HTML }
                ?: state.openTabs.firstOrNull { it.language == CodeLanguage.HTML }
            val htmlContent = htmlTab?.currentContent ?: run {
                val htmlNode = files.firstOrNull { it.name.equals("index.html", ignoreCase = true) }
                    ?: files.firstOrNull { it.language == CodeLanguage.HTML }
                if (htmlNode != null) {
                    repository.readFileContent(htmlNode.uriString, htmlNode.isLocalFile).getOrNull()
                } else null
            } ?: ""

            var bundled = htmlContent
            if (bundled.isNotBlank()) {
                val cssRegex = Regex("""<link\b[^>]*href=["']([^"']+\.css)["'][^>]*>""", RegexOption.IGNORE_CASE)
                val cssMatches = cssRegex.findAll(bundled).toList()
                val cssContents = mutableMapOf<String, String>()
                for (m in cssMatches) {
                    val href = m.groupValues[1].substringAfterLast('/')
                    if (href in cssContents) continue
                    val openCss = state.openTabs.firstOrNull { it.name.equals(href, ignoreCase = true) }?.currentContent
                    val diskCss = if (openCss == null) {
                        files.firstOrNull { it.name.equals(href, ignoreCase = true) }?.let {
                            repository.readFileContent(it.uriString, it.isLocalFile).getOrNull()
                        }
                    } else null
                    val css = openCss ?: diskCss
                    if (css != null) cssContents[href] = css
                }
                bundled = cssRegex.replace(bundled) { m ->
                    val href = m.groupValues[1].substringAfterLast('/')
                    val css = cssContents[href]
                    if (css != null) "<style>\n$css\n</style>" else m.value
                }

                val jsRegex = Regex("""<script\b[^>]*src=["']([^"']+\.js)["'][^>]*>\s*</script>""", RegexOption.IGNORE_CASE)
                val jsMatches = jsRegex.findAll(bundled).toList()
                val jsContents = mutableMapOf<String, String>()
                for (m in jsMatches) {
                    val src = m.groupValues[1].substringAfterLast('/')
                    if (src in jsContents) continue
                    val openJs = state.openTabs.firstOrNull { it.name.equals(src, ignoreCase = true) }?.currentContent
                    val diskJs = if (openJs == null) {
                        files.firstOrNull { it.name.equals(src, ignoreCase = true) }?.let {
                            repository.readFileContent(it.uriString, it.isLocalFile).getOrNull()
                        }
                    } else null
                    val js = openJs ?: diskJs
                    if (js != null) jsContents[src] = js
                }
                bundled = jsRegex.replace(bundled) { m ->
                    val src = m.groupValues[1].substringAfterLast('/')
                    val js = jsContents[src]
                    if (js != null) "<script>\n$js\n</script>" else m.value
                }

                // Inline local/gallery workspace images as Base64 data URIs so WebView renders them reliably!
                val imageFiles = files.filter { CodeLanguage.isImageExtension(it.name) }.take(20)
                if (imageFiles.isNotEmpty()) {
                    val imageMap = mutableMapOf<String, String>()
                    for (img in imageFiles) {
                        val dataUri = repository.readImageAsDataUri(img.uriString, img.isLocalFile, img.name)
                        if (dataUri != null) {
                            imageMap[img.relativePath] = dataUri
                            imageMap[img.name] = dataUri
                        }
                    }
                    bundled = LocalProjectRepository.inlineLocalImageRefs(bundled, imageMap)
                }
            }

            _uiState.update {
                it.copy(
                    previewHtml = bundled,
                    previewVersion = it.previewVersion + 1,
                    consoleEntries = emptyList(),
                )
            }
        }
    }

    fun recordConsoleEntry(level: ConsoleLevel, message: String, lineNumber: Int? = null) {
        _uiState.update { state ->
            val entry = ConsoleEntry(
                id = UUID.randomUUID().toString(),
                level = level,
                message = message,
                lineNumber = lineNumber,
            )
            state.copy(consoleEntries = (state.consoleEntries + entry).takeLast(50))
        }
    }

    fun runPythonAiTrace() {
        val active = _uiState.value.activeFile ?: return
        if (active.language != CodeLanguage.PYTHON) return
        viewModelScope.launch {
            _uiState.update { it.copy(pythonTrace = PythonTraceState(isLoading = true)) }
            try {
                val outcome = aiService.tracePythonScript(active.name, active.currentContent)
                _uiState.update {
                    it.copy(
                        pythonTrace = PythonTraceState(
                            isLoading = false,
                            predictedOutput = outcome.predictedOutput,
                            stepExplanation = outcome.explanation,
                            issuesFound = outcome.issues,
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Python trace timed out", e)
                _uiState.update {
                    it.copy(pythonTrace = PythonTraceState(errorMessage = "Trace timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Python trace failed", e)
                _uiState.update {
                    it.copy(
                        pythonTrace = PythonTraceState(
                            errorMessage = e.localizedMessage ?: "Failed to trace Python script."
                        )
                    )
                }
            }
        }
    }

    fun updateSettings(newSettings: EditorSettings) {
        prefs.saveSettings(newSettings)
        _uiState.update { state ->
            val active = state.activeFile
            val diags = if (active != null && newSettings.realTimeCheck) {
                mergeDiagnostics(
                    RealTimeSyntaxAnalyzer.analyze(active.currentContent, active.language),
                    aiDiagnosticsByFile[active.id].orEmpty(),
                )
            } else emptyList()
            state.copy(
                settings = newSettings,
                diagnostics = diags,
                diagnosticSummary = DiagnosticSummary.from(diags),
            )
        }
    }

    fun setShowSettingsDialog(show: Boolean) {
        _uiState.update {
            it.copy(
                overlayScreen = if (show) AppOverlayScreen.SETTINGS else AppOverlayScreen.NONE,
                showSettingsDialog = false,
            )
        }
    }

    fun setOverlayScreen(screen: AppOverlayScreen) {
        _uiState.update { it.copy(overlayScreen = screen) }
    }

    fun completeOnboarding() {
        prefs.setOnboardingCompleted(true)
        _uiState.update { it.copy(showOnboarding = false) }
    }

    fun reopenOnboardingPermissions() {
        _uiState.update { it.copy(showOnboarding = true, overlayScreen = AppOverlayScreen.NONE) }
    }

    fun setShowClearConfirmDialog(show: Boolean) {
        _uiState.update { it.copy(showClearConfirmDialog = show) }
    }

    fun dismissImagePreview() {
        _uiState.update { it.copy(previewImageNode = null) }
    }

    fun clearAllWorkspaceFiles() {
        val state = _uiState.value
        val rootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        viewModelScope.launch {
            _uiState.update { it.copy(showClearConfirmDialog = false, isLoadingFiles = true) }
            repository.clearWorkspaceFiles(rootUri, state.isLocalWorkspace)
                .onSuccess { removed ->
                    _uiState.update {
                        it.copy(
                            openTabs = emptyList(),
                            activeFileId = null,
                            editorValue = TextFieldValue(""),
                            diagnostics = emptyList(),
                            diagnosticSummary = DiagnosticSummary(),
                            fileErrorCounts = emptyMap(),
                            previewHtml = "",
                            isLoadingFiles = false,
                        )
                    }
                    refreshFileTree()
                    showBanner("Cleared workspace ($removed item${if (removed == 1) "" else "s"} removed). Ready for fresh code!")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingFiles = false) }
                    showBanner(err.localizedMessage ?: "Could not clear workspace.")
                }
        }
    }

    fun importGalleryImageIntoCode(photoUri: Uri) {
        val state = _uiState.value
        val rootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            repository.importImageFromGallery(
                photoUri = photoUri,
                workspaceRootUriString = rootUri,
                isLocalWorkspace = state.isLocalWorkspace,
            ).onSuccess { outcome ->
                val relPath = outcome.relativePath
                val active = _uiState.value.activeFile
                val snippet = when (active?.language) {
                    CodeLanguage.HTML -> "<img src=\"$relPath\" alt=\"Gallery photo\" class=\"hero\">"
                    CodeLanguage.CSS -> "background-image: url(\"$relPath\");"
                    CodeLanguage.JAVASCRIPT -> "const imageSrc = \"$relPath\";"
                    CodeLanguage.PYTHON -> "image_path = \"$relPath\""
                    else -> "<img src=\"$relPath\" alt=\"Gallery photo\">"
                }
                if (active != null) {
                    insertSnippet(snippet)
                    refreshPreview()
                    showBanner("Added '${outcome.node.name}' & inserted code!")
                } else {
                    showBanner("Saved '${outcome.node.name}' into workspace!")
                }
                refreshFileTree()
                _uiState.update { it.copy(isSaving = false) }
            }.onFailure { err ->
                Log.e(TAG, "Failed to import gallery image", err)
                _uiState.update { it.copy(isSaving = false) }
                showBanner(err.localizedMessage ?: "Unable to add photo from gallery.")
            }
        }
    }

    fun formatActiveFile() {
        val active = _uiState.value.activeFile ?: return
        val formatted = CodeFormatter.format(active.currentContent, active.language, _uiState.value.settings.tabSize)
        if (formatted != active.currentContent) {
            applyCodeContent(active.id, formatted, pushToUndo = true)
            showBanner("Formatted ${active.name}")
        } else {
            showBanner("${active.name} is already neatly formatted.")
        }
    }

    fun replaceInActiveFile(find: String, replace: String): Int {
        val active = _uiState.value.activeFile ?: return 0
        if (find.isEmpty()) return 0
        val regex = Regex(Regex.escape(find), RegexOption.IGNORE_CASE)
        val count = regex.findAll(active.currentContent).count()
        if (count > 0) {
            val updated = regex.replace(active.currentContent) { replace }
            applyCodeContent(active.id, updated, pushToUndo = true)
            showBanner("Replaced $count occurrence${if (count == 1) "" else "s"}")
        }
        return count
    }

    fun generateCodeFromIdea(prompt: String, scope: GenerationScope, language: CodeLanguage) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _uiState.value.isGeneratingIdea) return
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingIdea = true, ideaError = null) }
            try {
                val result = aiService.generateFromIdea(clean, scope, language)
                _uiState.update { it.copy(isGeneratingIdea = false, ideaResult = result) }
                bumpStat(aiBuildsDelta = 1)
                showBanner("AI built '${result.title}'!")
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        isGeneratingIdea = false,
                        ideaError = "Generation timed out. Try a shorter idea description.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI idea generation failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingIdea = false,
                        ideaError = e.localizedMessage ?: "Failed to generate code. Please try again.",
                    )
                }
            }
        }
    }

    fun createGeneratedProject(result: AiProjectIdeaResult, openPreviewAfter: Boolean) {
        val state = _uiState.value
        val workspaceRootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        val isLocal = state.isLocalWorkspace
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            var firstNode: ProjectNode? = null
            var htmlNode: ProjectNode? = null
            for (spec in result.files) {
                val existingFile = flattenFiles(_uiState.value.fileTree)
                    .firstOrNull { it.name.equals(spec.name, ignoreCase = true) }
                if (existingFile != null) {
                    repository.writeFileContent(existingFile.uriString, existingFile.isLocalFile, spec.content)
                    if (firstNode == null) firstNode = existingFile
                    if (existingFile.language == CodeLanguage.HTML) htmlNode = existingFile
                } else {
                    val created = repository.createFile(
                        parentUriString = workspaceRootUri,
                        workspaceRootUriString = workspaceRootUri,
                        isLocalParent = isLocal,
                        fileName = spec.name,
                        language = spec.language,
                        initialContent = spec.content,
                    ).getOrNull()
                    if (created != null) {
                        if (firstNode == null) firstNode = created
                        if (created.language == CodeLanguage.HTML) htmlNode = created
                    }
                }
            }
            refreshFileTree()
            bumpStat(filesDelta = result.files.size)
            val toOpen = htmlNode ?: firstNode
            if (toOpen != null) {
                openFile(toOpen, switchToEditor = !openPreviewAfter)
                if (openPreviewAfter) {
                    _uiState.update { it.copy(activeTab = WorkspaceTab.PREVIEW) }
                    refreshPreview()
                }
            }
            _uiState.update { it.copy(isSaving = false) }
            showBanner("Saved ${result.files.size} file${if (result.files.size == 1) "" else "s"} from '${result.title}'")
        }
    }

    fun startChallenge(challenge: CodingChallenge) {
        val state = _uiState.value
        val rootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        viewModelScope.launch {
            val existing = flattenFiles(state.fileTree)
                .firstOrNull { it.name.equals(challenge.starterFileName, ignoreCase = true) }
            if (existing != null) {
                openFile(existing, switchToEditor = true)
            } else {
                repository.createFile(
                    parentUriString = rootUri,
                    workspaceRootUriString = rootUri,
                    isLocalParent = state.isLocalWorkspace,
                    fileName = challenge.starterFileName,
                    language = challenge.language,
                    initialContent = challenge.starterCode,
                ).onSuccess { node ->
                    refreshFileTree()
                    openFile(node, switchToEditor = true)
                }.onFailure { err ->
                    showBanner(err.localizedMessage ?: "Unable to start challenge.")
                }
            }
            _uiState.update { it.copy(overlayScreen = AppOverlayScreen.NONE) }
        }
    }

    fun verifyActiveChallenge(challenge: CodingChallenge) {
        val active = _uiState.value.activeFile ?: run {
            showBanner("Open the challenge file in the Editor first.")
            return
        }
        val code = active.currentContent
        val diags = RealTimeSyntaxAnalyzer.analyze(code, challenge.language)
        val missing = challenge.requiredSubstrings.filterNot { code.contains(it, ignoreCase = true) }
        if (diags.isEmpty() && missing.isEmpty()) {
            val updatedKeys = _uiState.value.completedChallengeKeys + challenge.key
            prefs.saveCompletedChallenges(updatedKeys)
            _uiState.update { it.copy(completedChallengeKeys = updatedKeys) }
            bumpStat(challengesDelta = 1)
            showBanner("Challenge passed! Great job on '${challenge.title}'!")
            viewModelScope.launch {
                if (_uiState.value.account != null) {
                    cloudRepo.recordChallengeCompleted(
                        challengeKey = challenge.key,
                        title = challenge.title,
                        language = challenge.language.defaultExtension,
                        score = 100,
                    )
                }
            }
        } else {
            val msg = if (missing.isNotEmpty()) {
                "Almost there! Still missing: ${missing.joinToString(", ")}"
            } else {
                "Fix the ${diags.size} remaining syntax mistake${if (diags.size == 1) "" else "s"} to pass!"
            }
            showBanner(msg)
        }
    }

    fun insertSnippetTemplate(snippet: CodeSnippetTemplate) {
        insertSnippet("\n" + snippet.code + "\n")
        _uiState.update { it.copy(overlayScreen = AppOverlayScreen.NONE, activeTab = WorkspaceTab.EDITOR) }
        showBanner("Inserted '${snippet.title}'")
    }

    fun createSnippetFile(snippet: CodeSnippetTemplate) {
        val state = _uiState.value
        val rootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        val fileName = "${snippet.id}.${snippet.language.defaultExtension}"
        viewModelScope.launch {
            repository.createFile(
                parentUriString = rootUri,
                workspaceRootUriString = rootUri,
                isLocalParent = state.isLocalWorkspace,
                fileName = fileName,
                language = snippet.language,
                initialContent = snippet.code,
            ).onSuccess { node ->
                refreshFileTree()
                openFile(node, switchToEditor = true)
                bumpStat(filesDelta = 1)
                _uiState.update { it.copy(overlayScreen = AppOverlayScreen.NONE) }
                showBanner("Created '${node.name}'")
            }.onFailure { err ->
                showBanner(err.localizedMessage ?: "Failed to create snippet file.")
            }
        }
    }

    private fun bumpStat(
        bugsDelta: Int = 0,
        filesDelta: Int = 0,
        aiBuildsDelta: Int = 0,
        challengesDelta: Int = 0,
    ) {
        val current = _uiState.value.stats
        val next = current.copy(
            bugsFixed = current.bugsFixed + bugsDelta,
            filesCreated = current.filesCreated + filesDelta,
            aiBuilds = current.aiBuilds + aiBuildsDelta,
            challengesCompleted = current.challengesCompleted + challengesDelta,
        )
        prefs.saveStats(next)
        _uiState.update { it.copy(stats = next) }
        if (_uiState.value.account != null) {
            viewModelScope.launch {
                if (bugsDelta > 0) cloudRepo.incrementStat("bugsFixed", bugsDelta.toLong())
                if (filesDelta > 0) cloudRepo.incrementStat("filesCreated", filesDelta.toLong())
                if (aiBuildsDelta > 0) cloudRepo.incrementStat("aiBuilds", aiBuildsDelta.toLong())
            }
        }
    }

    // --- Cloud Sync & Firebase Auth ---

    fun refreshAuthStateAndListeners() {
        val user = Firebase.auth.currentUser
        if (user == null || user.uid.isBlank()) {
            detachCloudListeners()
            _uiState.update { it.copy(account = null, cloudProjects = emptyList(), isCloudSyncing = false) }
            refreshSavedProjects()
            return
        }
        val info = CloudAccountInfo(
            uid = user.uid,
            displayName = user.displayName?.ifBlank { null } ?: "Coder",
            email = user.email,
        )
        _uiState.update { it.copy(account = info) }
        startCloudListeners(user.uid)
        syncSettingsToCloud(silent = true)
    }

    fun detachCloudListeners() {
        profileSyncJob?.cancel()
        projectsSyncJob?.cancel()
        challengesSyncJob?.cancel()
        profileSyncJob = null
        projectsSyncJob = null
        challengesSyncJob = null
    }

    private fun startCloudListeners(uid: String) {
        detachCloudListeners()
        profileSyncJob = viewModelScope.launch {
            cloudRepo.observeProfile(uid)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile sync error: ${fsErr?.message ?: error.message}")
                }
                .collect { profile ->
                    if (profile != null) {
                        val mergedStats = LearningStats(
                            bugsFixed = maxOf(_uiState.value.stats.bugsFixed, profile.bugsFixed.toInt()),
                            filesCreated = maxOf(_uiState.value.stats.filesCreated, profile.filesCreated.toInt()),
                            aiBuilds = maxOf(_uiState.value.stats.aiBuilds, profile.aiBuilds.toInt()),
                            challengesCompleted = maxOf(_uiState.value.stats.challengesCompleted, profile.challengesCompleted.toInt()),
                        )
                        prefs.saveStats(mergedStats)
                        _uiState.update { it.copy(stats = mergedStats) }
                    }
                }
        }
        projectsSyncJob = viewModelScope.launch {
            cloudRepo.observeCloudProjects(uid)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Cloud projects sync error: ${fsErr?.message ?: error.message}")
                }
                .collect { projects ->
                    _uiState.update { it.copy(cloudProjects = projects) }
                    refreshSavedProjects()
                }
        }
        challengesSyncJob = viewModelScope.launch {
            cloudRepo.observeCompletedChallenges(uid)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Challenges sync error: ${fsErr?.message ?: error.message}")
                }
                .collect { completed ->
                    val cloudKeys = completed.map { it.challengeKey }.toSet()
                    if (cloudKeys.isNotEmpty()) {
                        val merged = _uiState.value.completedChallengeKeys + cloudKeys
                        prefs.saveCompletedChallenges(merged)
                        _uiState.update { it.copy(completedChallengeKeys = merged) }
                    }
                }
        }
    }

    fun syncSettingsToCloud(silent: Boolean = false) {
        val account = _uiState.value.account ?: return
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isCloudSyncing = true) }
            cloudRepo.ensureOrSyncProfile(account.displayName, _uiState.value.settings)
                .onSuccess {
                    if (!silent) showBanner("Synced settings to CodeMate Cloud!")
                }
                .onFailure { err ->
                    if (!silent) showBanner(err.localizedMessage ?: "Cloud sync failed.")
                }
            if (!silent) _uiState.update { it.copy(isCloudSyncing = false) }
        }
    }

    fun backupWorkspaceToCloud() {
        if (_uiState.value.account == null) {
            showBanner("Sign in with Google first to back up your project.")
            return
        }
        val state = _uiState.value
        val codeFiles = flattenFiles(state.fileTree)
            .filter { CodeLanguage.isSupportedExtension(it.name) && !CodeLanguage.isImageExtension(it.name) }
            .take(25)
        if (codeFiles.isEmpty()) {
            showBanner("No code files found to back up.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCloudSyncing = true) }
            val entries = mutableListOf<CloudFileEntry>()
            for (file in codeFiles) {
                val content = state.openTabs.firstOrNull { it.id == file.id }?.currentContent
                    ?: repository.readFileContent(file.uriString, file.isLocalFile).getOrNull()
                    ?: continue
                entries.add(
                    CloudFileEntry(
                        name = file.name,
                        relativePath = file.relativePath,
                        language = file.language.defaultExtension,
                        content = content.take(32_000),
                    )
                )
            }
            val primaryLang = when {
                entries.any { it.language == "html" } -> "web"
                entries.isNotEmpty() -> entries.first().language
                else -> "web"
            }
            cloudRepo.saveCloudProject(
                title = state.folderName,
                description = "${entries.size} file backup from CodeMate",
                primaryLanguage = primaryLang,
                files = entries,
            ).onSuccess {
                showBanner("Backed up '${state.folderName}' to Cloud!")
            }.onFailure { err ->
                showBanner(err.localizedMessage ?: "Cloud backup failed.")
            }
            _uiState.update { it.copy(isCloudSyncing = false) }
        }
    }

    fun restoreCloudProject(record: CloudProjectRecord) {
        val state = _uiState.value
        val rootUri = state.folderUriString.ifBlank { repository.getStarterWorkspaceUri() }
        viewModelScope.launch {
            _uiState.update { it.copy(isCloudSyncing = true) }
            var restored = 0
            var firstNode: ProjectNode? = null
            for (entry in record.files) {
                val lang = CodeLanguage.fromFileName(entry.name)
                val existing = flattenFiles(_uiState.value.fileTree)
                    .firstOrNull { it.name.equals(entry.name, ignoreCase = true) }
                if (existing != null) {
                    if (repository.writeFileContent(existing.uriString, existing.isLocalFile, entry.content).isSuccess) {
                        restored++
                        if (firstNode == null) firstNode = existing
                    }
                } else {
                    val created = repository.createFile(
                        parentUriString = rootUri,
                        workspaceRootUriString = rootUri,
                        isLocalParent = state.isLocalWorkspace,
                        fileName = entry.name,
                        language = lang,
                        initialContent = entry.content,
                    ).getOrNull()
                    if (created != null) {
                        restored++
                        if (firstNode == null) firstNode = created
                    }
                }
            }
            refreshFileTree()
            firstNode?.let { openFile(it, switchToEditor = true) }
            _uiState.update { it.copy(isCloudSyncing = false, overlayScreen = AppOverlayScreen.NONE) }
            showBanner("Restored $restored file${if (restored == 1) "" else "s"} from '${record.title}'")
        }
    }

    fun deleteCloudProject(projectId: String) {
        viewModelScope.launch {
            cloudRepo.deleteCloudProject(projectId)
                .onSuccess { showBanner("Deleted cloud backup.") }
                .onFailure { err -> showBanner(err.localizedMessage ?: "Delete failed.") }
        }
    }

    fun showSyncErrorBanner(message: String) {
        showBanner(message)
    }

    override fun onCleared() {
        autoSaveJob?.cancel()
        val dirtySnapshot = _uiState.value.openTabs.filter { it.isDirty }
        if (dirtySnapshot.isNotEmpty() && _uiState.value.settings.autoSave) {
            // Best-effort non-blocking flush to disk when ViewModel is cleared
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                dirtySnapshot.forEach { tab ->
                    repository.writeFileContent(tab.uriString, tab.isLocalFile, tab.currentContent)
                }
            }
        }
        detachCloudListeners()
        super.onCleared()
    }

    fun setShowNewFileDialog(show: Boolean) {
        _uiState.update {
            it.copy(
                showNewFileDialog = show,
                newFileParentNode = if (show) it.newFileParentNode else null,
                newFileDialogLanguage = if (show) it.newFileDialogLanguage else null,
            )
        }
    }

    fun setRenameTarget(node: ProjectNode?) {
        _uiState.update { it.copy(renameTarget = node) }
    }

    fun setDeleteTarget(node: ProjectNode?) {
        _uiState.update { it.copy(deleteTarget = node) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null, lastUndoSnapshot = null) }
    }

    fun dismissAiError() {
        _uiState.update { it.copy(aiTaskState = AiTaskState.Idle) }
    }

    fun consumeJumpToLine() {
        _uiState.update { it.copy(jumpToLineRequest = null) }
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message, lastUndoSnapshot = null) }
    }

    private fun mergeDiagnostics(
        local: List<CodeDiagnostic>,
        ai: List<CodeDiagnostic>,
    ): List<CodeDiagnostic> {
        val localLines = local.map { it.line to it.severity }.toSet()
        val extraAi = ai.filterNot { (it.line to it.severity) in localLines }
        return (local + extraAi).sortedWith(
            compareBy<CodeDiagnostic> { it.line }
                .thenBy { it.severity.ordinal }
                .thenBy { it.column }
        )
    }

    private fun flattenFiles(nodes: List<ProjectNode>): List<ProjectNode> = buildList {
        for (node in nodes) {
            if (node.isDirectory) addAll(flattenFiles(node.children)) else add(node)
        }
    }

    private fun collectDirectoryIds(nodes: List<ProjectNode>): Set<String> = buildSet {
        for (node in nodes) {
            if (node.isDirectory) {
                add(node.id)
                addAll(collectDirectoryIds(node.children))
            }
        }
    }
}
