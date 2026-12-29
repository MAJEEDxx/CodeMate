package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.CodeLanguage
import com.example.data.ConsoleEntry
import com.example.data.ConsoleLevel
import com.example.data.OpenFileTab
import com.example.data.PythonTraceState
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PreviewPane(
    activeFile: OpenFileTab?,
    previewHtml: String,
    previewVersion: Int,
    consoleEntries: List<ConsoleEntry>,
    pythonTrace: PythonTraceState,
    onRefreshPreview: () -> Unit,
    onConsoleMessage: (ConsoleLevel, String, Int?) -> Unit,
    onRunPythonTrace: () -> Unit,
    onAskAiFixRuntimeError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (activeFile?.language == CodeLanguage.PYTHON) {
        PythonInspectorPane(
            activeFile = activeFile,
            traceState = pythonTrace,
            onRunTrace = onRunPythonTrace,
            onAskAiFix = onAskAiFixRuntimeError,
            modifier = modifier,
        )
    } else {
        WebPreviewPane(
            previewHtml = previewHtml,
            previewVersion = previewVersion,
            consoleEntries = consoleEntries,
            onRefreshPreview = onRefreshPreview,
            onConsoleMessage = onConsoleMessage,
            onAskAiFixError = onAskAiFixRuntimeError,
            modifier = modifier,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebPreviewPane(
    previewHtml: String,
    previewVersion: Int,
    consoleEntries: List<ConsoleEntry>,
    onRefreshPreview: () -> Unit,
    onConsoleMessage: (ConsoleLevel, String, Int?) -> Unit,
    onAskAiFixError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    val hasConsoleError = consoleEntries.any { it.level == ConsoleLevel.ERROR }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Live Web Preview",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onRefreshPreview,
                    modifier = Modifier.testTag("refresh_preview_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_preview),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (previewHtml.isBlank()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "No HTML page to preview yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Create an index.html file or use AI Imagine & Build to generate a live web page.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                val level = when (msg.messageLevel()) {
                                    ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                                    ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                                    else -> ConsoleLevel.LOG
                                }
                                onConsoleMessage(level, msg.message(), msg.lineNumber().takeIf { it > 0 })
                                return true
                            }
                        }
                        loadDataWithBaseURL("https://codemate.local/", previewHtml, "text/html", "UTF-8", null)
                        tag = previewVersion
                    }
                },
                update = { webView ->
                    if (webView.tag != previewVersion) {
                        webView.loadDataWithBaseURL("https://codemate.local/", previewHtml, "text/html", "UTF-8", null)
                        webView.tag = previewVersion
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }

        // Collapsible Live Console Strip
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Surface(
            color = syntax.gutterBg,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = if (hasConsoleError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Console (${consoleEntries.size})",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasConsoleError) {
                        val firstErr = consoleEntries.first { it.level == ConsoleLevel.ERROR }.message
                        Surface(
                            onClick = { onAskAiFixError("Fix this runtime console error: $firstErr") },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "AI Fix Error",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (consoleEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = "Interact with the page above to see console.log output and runtime errors.",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = syntax.comment,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(consoleEntries, key = { it.id }) { entry ->
                            val color = when (entry.level) {
                                ConsoleLevel.ERROR -> MaterialTheme.colorScheme.error
                                ConsoleLevel.WARN -> syntax.warning
                                ConsoleLevel.LOG -> syntax.success
                            }
                            Text(
                                text = "> ${entry.message}" + (entry.lineNumber?.let { "  (L$it)" } ?: ""),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = color,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PythonInspectorPane(
    activeFile: OpenFileTab,
    traceState: PythonTraceState,
    onRunTrace: () -> Unit,
    onAskAiFix: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    val outline = remember(activeFile.currentContent) {
        val defs = Regex("""^\s*(def|class)\s+([a-zA-Z_][a-zA-Z0-9_]*)""", RegexOption.MULTILINE)
            .findAll(activeFile.currentContent)
            .map { "${it.groupValues[1]} ${it.groupValues[2]}" }
            .toList()
        val imports = Regex("""^\s*(?:import|from)\s+(.+)$""", RegexOption.MULTILINE)
            .findAll(activeFile.currentContent)
            .map { it.groupValues[0].trim() }
            .toList()
        defs to imports
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LanguageBadge(CodeLanguage.PYTHON)
                    Text(
                        text = activeFile.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = stringResource(R.string.python_trace_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onRunTrace,
                    enabled = !traceState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = syntax.aiAccent,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("python_ai_trace_button"),
                ) {
                    if (traceState.isLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_ai_trace))
                }
            }
        }

        // Script Outline
        if (outline.first.isNotEmpty() || outline.second.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Script Outline", style = MaterialTheme.typography.titleSmall)
                    (outline.second + outline.first).forEach { sym ->
                        Text(
                            text = sym,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = syntax.function,
                        )
                    }
                }
            }
        }

        if (traceState.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = traceState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        if (traceState.predictedOutput != null) {
            Surface(
                color = syntax.editorBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Terminal, null, tint = syntax.success, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Predicted Output (AI Static Trace)",
                            style = MaterialTheme.typography.labelLarge,
                            color = syntax.success,
                        )
                    }
                    Text(
                        text = traceState.predictedOutput,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = syntax.plain,
                    )
                }
            }

            if (!traceState.stepExplanation.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = syntax.aiAccent, modifier = Modifier.size(16.dp))
                            Text("Trace Notes", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = traceState.stepExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (traceState.issuesFound.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Issues Flagged",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        traceState.issuesFound.forEach { issue ->
                            Text(
                                text = "• $issue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Button(
                            onClick = { onAskAiFix("Fix these Python issues: ${traceState.issuesFound.joinToString("; ")}") },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = syntax.success,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ask AI to Fix")
                        }
                    }
                }
            }
        }
    }
}
