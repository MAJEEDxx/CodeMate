package com.example.ai

import android.util.Log
import com.example.data.AiFixProposal
import com.example.data.AiProjectIdeaResult
import com.example.data.ChatMessage
import com.example.data.ChatRole
import com.example.data.CodeDiagnostic
import com.example.data.CodeLanguage
import com.example.data.DiagnosticSeverity
import com.example.data.GeneratedFileSpec
import com.example.data.GenerationScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CodeMateAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiAnalysisOutcome(
    val fixProposal: AiFixProposal,
    val aiDiagnostics: List<CodeDiagnostic>,
)

data class PythonTraceOutcome(
    val predictedOutput: String,
    val explanation: String,
    val issues: List<String>,
)

class CodeMateAiService {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "One-sentence summary of the bugs found and fixes applied"),
            "fixedCode" to Schema.string(description = "Complete corrected source code ready to replace the file"),
            "changes" to Schema.array(
                items = Schema.string(),
                description = "Short bullet descriptions of every fix applied",
            ),
            "diagnostics" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "line" to Schema.integer(description = "1-based line number of the issue"),
                        "severity" to Schema.enumeration(
                            values = listOf("ERROR", "WARNING", "INFO"),
                            description = "Issue severity level",
                        ),
                        "message" to Schema.string(description = "Clear explanation of the mistake"),
                        "suggestion" to Schema.string(description = "How to fix the mistake"),
                    ),
                ),
                description = "List of detected mistakes and semantic issues",
            ),
        ),
    )

    private val pythonTraceSchema = Schema.obj(
        properties = mapOf(
            "predictedOutput" to Schema.string(description = "Expected stdout output when running the Python script, or traceback if it fails"),
            "explanation" to Schema.string(description = "Concise step-by-step trace of what the script does"),
            "issues" to Schema.array(
                items = Schema.string(),
                description = "Any runtime or syntax errors that would block execution",
            ),
        ),
    )

    private val projectGenSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short friendly title for the generated app or script"),
            "summary" to Schema.string(description = "Plain-English summary of what was created"),
            "walkthroughSteps" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 beginner-friendly steps explaining how the code works and how to customize it",
            ),
            "files" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Filename with proper extension (e.g. index.html, styles.css, app.js, main.py)"),
                        "language" to Schema.enumeration(
                            values = listOf("HTML", "CSS", "JAVASCRIPT", "PYTHON", "JSON"),
                            description = "Programming language of this file",
                        ),
                        "content" to Schema.string(description = "Complete, clean, runnable, bug-free source code"),
                    ),
                ),
                description = "Generated code files ready to save and open",
            ),
        ),
    )

    private val chatSystemInstruction = content {
        text(
            "You are CodeMate, an expert coding assistant specialized in HTML, CSS, JavaScript, and Python. " +
                "Help developers quickly diagnose mistakes, explain why they happen, and provide clean corrected code. " +
                "Keep explanations concise, direct, and practical. When providing a full file replacement, put it in a single fenced code block."
        )
    }

    private fun createAnalysisModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private fun createTraceModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = pythonTraceSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private fun createProjectGenModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = projectGenSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = chatSystemInstruction,
        )

    private val primaryAnalysisModel by lazy { createAnalysisModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackAnalysisModel by lazy { createAnalysisModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryTraceModel by lazy { createTraceModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackTraceModel by lazy { createTraceModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryGenModel by lazy { createProjectGenModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackGenModel by lazy { createProjectGenModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryChatModel by lazy { createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackChatModel by lazy { createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeAndFix(
        fileName: String,
        language: CodeLanguage,
        code: String,
        localDiagnostics: List<CodeDiagnostic>,
    ): AiAnalysisOutcome {
        val localIssuesSummary = if (localDiagnostics.isEmpty()) {
            "None flagged by local analyzer."
        } else {
            localDiagnostics.joinToString("\n") {
                "- Line ${it.line} [${it.severity}]: ${it.message}"
            }
        }

        val prompt = """
            Analyze the following ${language.displayName} file named "$fileName".
            Find ALL syntax mistakes, typos, accessibility issues, logical bugs, and runtime errors.
            Then return the complete, clean, working corrected file in fixedCode without removing intended features.

            Local analyzer findings:
            $localIssuesSummary

            Source code:
            $code
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty analysis response.")
        }

        val json = JSONObject(jsonString)
        val summary = json.optString("summary", "Reviewed $fileName and prepared fixes.")
        val fixedCode = json.optString("fixedCode", code)
        val changesArray = json.optJSONArray("changes")
        val changes = buildList {
            if (changesArray != null) {
                for (i in 0 until changesArray.length()) {
                    add(changesArray.optString(i))
                }
            }
        }

        val diagsArray = json.optJSONArray("diagnostics")
        val lines = code.split('\n')
        val aiDiagnostics = buildList {
            if (diagsArray != null) {
                for (i in 0 until diagsArray.length()) {
                    val obj = diagsArray.optJSONObject(i) ?: continue
                    val line = obj.optInt("line", 1).coerceIn(1, lines.size.coerceAtLeast(1))
                    val severity = when (obj.optString("severity").uppercase()) {
                        "ERROR" -> DiagnosticSeverity.ERROR
                        "WARNING" -> DiagnosticSeverity.WARNING
                        else -> DiagnosticSeverity.INFO
                    }
                    val message = obj.optString("message").takeIf { it.isNotBlank() } ?: continue
                    val suggestion = obj.optString("suggestion").takeIf { it.isNotBlank() }
                    val lineLen = (lines.getOrNull(line - 1)?.length ?: 1).coerceAtLeast(1)
                    add(
                        CodeDiagnostic(
                            id = "ai-$line-$i",
                            ruleId = "ai-insight",
                            severity = severity,
                            line = line,
                            column = 1,
                            endColumn = lineLen + 1,
                            message = message,
                            suggestion = suggestion,
                            fixLabel = "AI Fix",
                            isAutoFixable = fixedCode != code,
                            isFromAi = true,
                        )
                    )
                }
            }
        }

        return AiAnalysisOutcome(
            fixProposal = AiFixProposal(
                title = "AI Deep Fix · $fileName",
                summary = summary,
                originalCode = code,
                proposedCode = fixedCode,
                changes = changes,
                isFromAi = true,
            ),
            aiDiagnostics = aiDiagnostics,
        )
    }

    suspend fun tracePythonScript(
        fileName: String,
        code: String,
    ): PythonTraceOutcome {
        val prompt = """
            Statically trace this Python script ("$fileName") step-by-step.
            If there are syntax or runtime errors, list them clearly and show the expected Python traceback in predictedOutput.
            If valid, predict the exact stdout output line-by-line.

            Script:
            $code
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryTraceModel,
            fallback = fallbackTraceModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty trace response.")
        }

        val json = JSONObject(jsonString)
        val output = json.optString("predictedOutput", "(no output)")
        val explanation = json.optString("explanation", "")
        val issuesArray = json.optJSONArray("issues")
        val issues = buildList {
            if (issuesArray != null) {
                for (i in 0 until issuesArray.length()) {
                    val item = issuesArray.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        }
        return PythonTraceOutcome(
            predictedOutput = output,
            explanation = explanation,
            issues = issues,
        )
    }

    suspend fun generateFromIdea(
        ideaPrompt: String,
        scope: GenerationScope,
        language: CodeLanguage,
    ): AiProjectIdeaResult {
        val scopeInstructions = when (scope) {
            GenerationScope.WEB_PROJECT ->
                "Create a complete, modern, visually polished linked web project with index.html, styles.css, and app.js. " +
                    "Ensure index.html links styles.css and app.js with relative filenames, uses <!DOCTYPE html>, meta viewport, " +
                    "accessible alt text on any <img>, and responsive mobile-friendly styling."
            GenerationScope.SINGLE_FILE ->
                "Create exactly ONE complete, clean, working ${language.displayName} file (with extension .${language.defaultExtension}). " +
                    "Make it easy for a beginner to read, run, and learn from, with brief helpful comments."
        }

        val prompt = """
            You are CodeMate's creative AI coding mentor. A learner wants to build something from their imagination:
            "$ideaPrompt"

            Instructions:
            $scopeInstructions
            - Write zero syntax errors, typos, missing semicolons, or unclosed tags.
            - Include 3 to 5 short beginner-friendly walkthroughSteps explaining how the code works and ideas to customize it.
            - Keep file contents clean, readable, and complete (never use "..." placeholders).
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryGenModel,
            fallback = fallbackGenModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty code generation response.")
        }

        val json = JSONObject(jsonString)
        val title = json.optString("title", "AI Starter Project").ifBlank { "AI Starter Project" }
        val summary = json.optString("summary", "Generated code based on your description.")
        val stepsArray = json.optJSONArray("walkthroughSteps")
        val steps = buildList {
            if (stepsArray != null) {
                for (i in 0 until stepsArray.length()) {
                    val step = stepsArray.optString(i).trim()
                    if (step.isNotBlank()) add(step)
                }
            }
        }
        val filesArray = json.optJSONArray("files")
        val files = buildList {
            if (filesArray != null) {
                for (i in 0 until filesArray.length()) {
                    val obj = filesArray.optJSONObject(i) ?: continue
                    val rawLang = obj.optString("language", language.name).uppercase()
                    val parsedLang = when (rawLang) {
                        "HTML" -> CodeLanguage.HTML
                        "CSS" -> CodeLanguage.CSS
                        "JAVASCRIPT", "JS" -> CodeLanguage.JAVASCRIPT
                        "PYTHON", "PY" -> CodeLanguage.PYTHON
                        "JSON" -> CodeLanguage.JSON
                        else -> language
                    }
                    val rawName = obj.optString("name", "").trim()
                        .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
                    val safeName = if (rawName.contains('.')) rawName else "${rawName.ifBlank { "generated" }}.${parsedLang.defaultExtension}"
                    val content = obj.optString("content", "")
                    if (content.isNotBlank()) {
                        add(
                            GeneratedFileSpec(
                                name = safeName,
                                language = CodeLanguage.fromFileName(safeName).takeIf { it != CodeLanguage.TEXT } ?: parsedLang,
                                content = content,
                            )
                        )
                    }
                }
            }
        }

        if (files.isEmpty()) {
            throw IllegalStateException("AI did not return any code files. Try refining your description.")
        }

        return AiProjectIdeaResult(
            title = title,
            summary = summary,
            walkthroughSteps = steps,
            files = files,
            promptUsed = ideaPrompt,
        )
    }

    suspend fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        activeFileName: String?,
        activeLanguage: CodeLanguage?,
        activeCode: String?,
        activeDiagnostics: List<CodeDiagnostic>,
        onDelta: (String) -> Unit,
    ): String {
        val contextHeader = if (activeFileName != null && activeCode != null) {
            val diagText = if (activeDiagnostics.isEmpty()) {
                "No errors detected."
            } else {
                activeDiagnostics.take(12).joinToString("\n") {
                    "- Line ${it.line} [${it.severity}]: ${it.message}"
                }
            }
            """
            [Current File: $activeFileName (${activeLanguage?.displayName ?: "Text"})]
            [Active Diagnostics]
            $diagText
            [Code]
            ```${activeLanguage?.defaultExtension ?: ""}
            $activeCode
            ```
            
            User question: $userMessage
            """.trimIndent()
        } else {
            userMessage
        }

        val chatHistory: List<Content> = history
            .filterNot { it.isError || it.isStreaming || it.text.isBlank() }
            .takeLast(10)
            .map { msg ->
                val role = if (msg.role == ChatRole.USER) "user" else "model"
                content(role) { text(msg.text) }
            }

        return runWithFallback(
            primary = primaryChatModel,
            fallback = fallbackChatModel,
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(contextHeader).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }
}
