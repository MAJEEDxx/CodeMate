package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class DiagnosticSeverity {
    ERROR,
    WARNING,
    INFO,
}

@Immutable
data class CodeDiagnostic(
    val id: String,
    val ruleId: String,
    val severity: DiagnosticSeverity,
    val line: Int, // 1-based line number
    val column: Int, // 1-based column number
    val endColumn: Int, // 1-based exclusive end column
    val message: String,
    val suggestion: String? = null,
    val fixLabel: String? = null,
    val isAutoFixable: Boolean = false,
    val isFromAi: Boolean = false,
    val replacementLine: String? = null,
)

@Immutable
data class DiagnosticSummary(
    val errorCount: Int = 0,
    val warningCount: Int = 0,
    val infoCount: Int = 0,
    val fixableCount: Int = 0,
) {
    val totalCount: Int get() = errorCount + warningCount + infoCount
    val hasIssues: Boolean get() = totalCount > 0
    val hasErrors: Boolean get() = errorCount > 0

    companion object {
        fun from(diagnostics: List<CodeDiagnostic>): DiagnosticSummary = DiagnosticSummary(
            errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR },
            warningCount = diagnostics.count { it.severity == DiagnosticSeverity.WARNING },
            infoCount = diagnostics.count { it.severity == DiagnosticSeverity.INFO },
            fixableCount = diagnostics.count { it.isAutoFixable },
        )
    }
}

@Immutable
data class ProjectNode(
    val id: String,
    val name: String,
    val relativePath: String,
    val uriString: String,
    val parentUriString: String?,
    val isDirectory: Boolean,
    val isLocalFile: Boolean,
    val language: CodeLanguage = CodeLanguage.fromFileName(name),
    val sizeBytes: Long = 0L,
    val children: List<ProjectNode> = emptyList(),
    val depth: Int = 0,
) {
    val uri: Uri get() = Uri.parse(uriString)

    val recursiveFileCount: Int
        get() = if (!isDirectory) 1 else children.sumOf { it.recursiveFileCount }

    val recursiveFolderCount: Int
        get() = if (!isDirectory) 0 else children.count { it.isDirectory } + children.sumOf { it.recursiveFolderCount }

    fun collectDescendantIds(): Set<String> = buildSet {
        add(id)
        children.forEach { addAll(it.collectDescendantIds()) }
    }
}

@Immutable
data class OpenFileTab(
    val id: String,
    val name: String,
    val relativePath: String,
    val uriString: String,
    val isLocalFile: Boolean,
    val language: CodeLanguage,
    val originalContent: String,
    val currentContent: String,
    val isDirty: Boolean = originalContent != currentContent,
    val cursorOffset: Int = 0,
    val diagnostics: List<CodeDiagnostic> = emptyList(),
)

@Immutable
data class RecentFolder(
    val uriString: String,
    val displayName: String,
    val isStarterSandbox: Boolean = false,
    val isZipWorkspace: Boolean = false,
    val lastOpenedEpochMs: Long = System.currentTimeMillis(),
)

enum class ProjectSource(val label: String) {
    SAVED("Saved"),
    ZIP("ZIP"),
    LINKED_FOLDER("Folder"),
    STARTER("Starter"),
    CLOUD("Cloud"),
}

@Immutable
data class SavedProject(
    val id: String,
    val name: String,
    val uriString: String,
    val source: ProjectSource,
    val fileCount: Int,
    val lastModifiedMs: Long,
    val cloudProjectId: String? = null,
)


@Immutable
data class AiFixProposal(
    val title: String,
    val summary: String,
    val originalCode: String,
    val proposedCode: String,
    val changes: List<String>,
    val isFromAi: Boolean,
)

@Immutable
data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

enum class ChatRole {
    USER,
    ASSISTANT,
}

@Immutable
data class ConsoleEntry(
    val id: String,
    val level: ConsoleLevel,
    val message: String,
    val lineNumber: Int? = null,
)

enum class ConsoleLevel {
    LOG,
    WARN,
    ERROR,
}

@Immutable
data class EditorSettings(
    val darkTheme: Boolean = true,
    val fontSizeSp: Int = 14,
    val tabSize: Int = 2,
    val wordWrap: Boolean = false,
    val realTimeCheck: Boolean = true,
    val autoSave: Boolean = true,
    val autoSaveOnFix: Boolean = true,
    val showLineNumbers: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val autoIndent: Boolean = true,
    val showBeginnerHints: Boolean = true,
)

enum class WorkspaceTab(val label: String) {
    FILES("Files"),
    EDITOR("Editor"),
    ISSUES("Issues"),
    AI("AI"),
    PREVIEW("Preview"),
}

enum class AppOverlayScreen {
    NONE,
    SETTINGS,
    PRACTICE,
}

enum class AiModeTab(val label: String) {
    BUILD("Imagine & Build"),
    CHAT("Ask AI"),
}

enum class GenerationScope(val label: String) {
    SINGLE_FILE("Single File"),
    WEB_PROJECT("Full Web Project"),
}

@Immutable
data class GeneratedFileSpec(
    val name: String,
    val language: CodeLanguage,
    val content: String,
)

@Immutable
data class AiProjectIdeaResult(
    val title: String,
    val summary: String,
    val walkthroughSteps: List<String>,
    val files: List<GeneratedFileSpec>,
    val promptUsed: String,
)

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val label: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

@Immutable
data class PythonTraceState(
    val isLoading: Boolean = false,
    val predictedOutput: String? = null,
    val stepExplanation: String? = null,
    val issuesFound: List<String> = emptyList(),
    val errorMessage: String? = null,
)

@Immutable
data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val text: String,
)

enum class DiffLineType {
    UNCHANGED,
    REMOVED,
    ADDED,
}

@Immutable
data class LearningStats(
    val bugsFixed: Int = 0,
    val filesCreated: Int = 0,
    val aiBuilds: Int = 0,
    val challengesCompleted: Int = 0,
)

@Immutable
data class CodeSnippetTemplate(
    val id: String,
    val title: String,
    val description: String,
    val language: CodeLanguage,
    val code: String,
)

@Immutable
data class CodingChallenge(
    val key: String,
    val title: String,
    val difficulty: String,
    val language: CodeLanguage,
    val goal: String,
    val starterFileName: String,
    val starterCode: String,
    val hint: String,
    val requiredSubstrings: List<String>,
)

