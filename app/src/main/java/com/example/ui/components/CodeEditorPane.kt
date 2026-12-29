package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextRange
import com.example.R
import com.example.analyzer.CodeFormatter
import com.example.analyzer.CodeSyntaxVisualTransformation
import com.example.data.CodeDiagnostic
import com.example.data.DiagnosticSeverity
import com.example.data.DiagnosticSummary
import com.example.data.EditorSettings
import com.example.data.OpenFileTab
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CodeEditorPane(
    activeFile: OpenFileTab,
    editorValue: TextFieldValue,
    diagnostics: List<CodeDiagnostic>,
    diagnosticSummary: DiagnosticSummary,
    settings: EditorSettings,
    canUndo: Boolean,
    canRedo: Boolean,
    isAiRunning: Boolean,
    jumpToLineRequest: Pair<Int, Long>?,
    onValueChange: (TextFieldValue) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAutoFixAll: () -> Unit,
    onFormatCode: () -> Unit,
    onPickImageFromGallery: () -> Unit,
    onOpenSnippets: () -> Unit,
    onFindReplace: (find: String, replace: String) -> Int,
    onJumpToNextIssue: () -> Unit,
    onOpenIssuesPanel: () -> Unit,
    onConsumeJumpRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val density = LocalDensity.current
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    val lineHeightSp = (settings.fontSizeSp * 1.55f)
    val lineHeightPx = with(density) { lineHeightSp.sp.toPx() }

    LaunchedEffect(jumpToLineRequest) {
        val (line, _) = jumpToLineRequest ?: return@LaunchedEffect
        val targetPx = ((line - 2).coerceAtLeast(0) * lineHeightPx).toInt()
        verticalScroll.animateScrollTo(targetPx)
        onConsumeJumpRequest()
    }

    val visualTransformation = remember(activeFile.language, diagnostics, syntax) {
        CodeSyntaxVisualTransformation(
            language = activeFile.language,
            diagnostics = diagnostics,
            palette = syntax,
        )
    }

    val lines = remember(editorValue.text) {
        editorValue.text.split('\n').ifEmpty { listOf("") }
    }

    val lineSeverityMap = remember(diagnostics) {
        buildMap<Int, DiagnosticSeverity> {
            for (d in diagnostics) {
                val existing = get(d.line)
                if (existing == null || d.severity.ordinal < existing.ordinal) {
                    put(d.line, d.severity)
                }
            }
        }
    }

    val cursorLine = remember(editorValue.selection, editorValue.text) {
        val offset = editorValue.selection.start.coerceIn(0, editorValue.text.length)
        editorValue.text.take(offset).count { it == '\n' } + 1
    }

    val activeLineDiagnostic = remember(cursorLine, diagnostics) {
        diagnostics.firstOrNull { it.line == cursorLine } ?: diagnostics.firstOrNull()
    }

    val codeTextStyle = remember(settings.fontSizeSp, lineHeightSp, syntax.plain) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = settings.fontSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            color = syntax.plain,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(syntax.editorBg),
    ) {
        // Real-time Diagnostic & One-Click Correction Bar
        LiveMistakeStatusBar(
            summary = diagnosticSummary,
            activeDiagnostic = activeLineDiagnostic,
            isAiRunning = isAiRunning,
            onAutoFixAll = onAutoFixAll,
            onJumpToNextIssue = onJumpToNextIssue,
            onOpenIssuesPanel = onOpenIssuesPanel,
        )

        // Optional Find & Replace Bar
        AnimatedVisibility(visible = showFindBar) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            placeholder = { Text("Find…", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("find_input"),
                        )
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text("Replace…", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("replace_input"),
                        )
                        IconButton(onClick = { showFindBar = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find bar", modifier = Modifier.size(18.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val matches = remember(editorValue.text, findQuery) {
                            if (findQuery.isEmpty()) 0
                            else Regex(Regex.escape(findQuery), RegexOption.IGNORE_CASE)
                                .findAll(editorValue.text).count()
                        }
                        Text(
                            text = if (findQuery.isEmpty()) "Enter text to find" else "$matches match${if (matches == 1) "" else "es"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = { onFindReplace(findQuery, replaceQuery) },
                            enabled = findQuery.isNotEmpty() && matches > 0,
                        ) {
                            Text("Replace All")
                        }
                    }
                }
            }
        }

        // Editor Surface: Gutter + Syntax-Highlighted Editable Code
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll),
            ) {
                if (settings.showLineNumbers) {
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .fillMaxHeight()
                            .background(syntax.gutterBg)
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        lines.forEachIndexed { index, _ ->
                            val lineNo = index + 1
                            val sev = lineSeverityMap[lineNo]
                            val isActive = lineNo == cursorLine
                            val rowBg = when {
                                sev == DiagnosticSeverity.ERROR -> syntax.errorLineBg
                                sev == DiagnosticSeverity.WARNING -> syntax.warningLineBg
                                isActive -> syntax.activeLineBg
                                else -> syntax.gutterBg
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(with(density) { lineHeightPx.toDp() })
                                    .background(rowBg)
                                    .padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                            ) {
                                if (sev != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when (sev) {
                                                    DiagnosticSeverity.ERROR -> MaterialTheme.colorScheme.error
                                                    DiagnosticSeverity.WARNING -> syntax.warning
                                                    DiagnosticSeverity.INFO -> MaterialTheme.colorScheme.primary
                                                }
                                            )
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = lineNo.toString(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = (settings.fontSizeSp - 2).coerceAtLeast(10).sp,
                                    lineHeight = lineHeightSp.sp,
                                    color = when {
                                        sev == DiagnosticSeverity.ERROR -> MaterialTheme.colorScheme.error
                                        sev == DiagnosticSeverity.WARNING -> syntax.warning
                                        isActive -> MaterialTheme.colorScheme.onSurface
                                        else -> syntax.lineNumber
                                    },
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }

                val fieldModifier = Modifier
                    .weight(1f)
                    .then(
                        if (!settings.wordWrap) Modifier.horizontalScroll(horizontalScroll) else Modifier
                    )
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("code_editor_input")

                BasicTextField(
                    value = editorValue,
                    onValueChange = { next ->
                        val transformed = applySmartEditingAssists(
                            previous = editorValue,
                            next = next,
                            language = activeFile.language,
                            settings = settings,
                        )
                        onValueChange(transformed)
                    },
                    textStyle = codeTextStyle,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = visualTransformation,
                    modifier = fieldModifier,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (editorValue.text.isEmpty()) {
                                Text(
                                    text = "Start writing ${activeFile.language.displayName} code…",
                                    style = codeTextStyle.copy(color = syntax.comment),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
        }

        // Developer Symbol Quick-Insert Toolbar + Gallery Image + Format + Find + Snippets
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DeveloperSymbolToolbar(
            canUndo = canUndo,
            canRedo = canRedo,
            onUndo = onUndo,
            onRedo = onRedo,
            onPickImageFromGallery = onPickImageFromGallery,
            onFormatCode = onFormatCode,
            onToggleFind = { showFindBar = !showFindBar },
            onOpenSnippets = onOpenSnippets,
            onInsertSnippet = onInsertSnippet,
        )
    }
}

private fun applySmartEditingAssists(
    previous: TextFieldValue,
    next: TextFieldValue,
    language: com.example.data.CodeLanguage,
    settings: EditorSettings,
): TextFieldValue {
    val diffLen = next.text.length - previous.text.length
    if (diffLen != 1 || next.selection.start != next.selection.end) return next
    val insertedIdx = next.selection.start - 1
    if (insertedIdx !in next.text.indices) return next
    val insertedChar = next.text[insertedIdx]

    // Smart Auto-Indent on Enter
    if (settings.autoIndent && insertedChar == '\n') {
        val lineStart = next.text.lastIndexOf('\n', startIndex = (insertedIdx - 1).coerceAtLeast(0))
            .let { if (it < 0) 0 else it + 1 }
        val lineBefore = next.text.substring(lineStart, insertedIdx)
        val indent = CodeFormatter.computeAutoIndent(lineBefore, language, settings.tabSize)
        if (indent.isNotEmpty()) {
            val updated = next.text.substring(0, insertedIdx + 1) + indent + next.text.substring(insertedIdx + 1)
            val newCursor = insertedIdx + 1 + indent.length
            return next.copy(text = updated, selection = TextRange(newCursor))
        }
    }

    // Auto-Close Brackets & Quotes
    if (settings.autoCloseBrackets) {
        val closing = when (insertedChar) {
            '(' -> ')'
            '{' -> '}'
            '[' -> ']'
            '"' -> '"'
            '\'' -> '\''
            else -> null
        }
        if (closing != null) {
            val updated = next.text.substring(0, insertedIdx + 1) + closing + next.text.substring(insertedIdx + 1)
            return next.copy(text = updated, selection = TextRange(insertedIdx + 1))
        }
    }
    return next
}

@Composable
private fun LiveMistakeStatusBar(
    summary: DiagnosticSummary,
    activeDiagnostic: CodeDiagnostic?,
    isAiRunning: Boolean,
    onAutoFixAll: () -> Unit,
    onJumpToNextIssue: () -> Unit,
    onOpenIssuesPanel: () -> Unit,
) {
    val syntax = CodeMateThemeTokens.syntax
    val bg = when {
        summary.hasErrors -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        summary.warningCount > 0 -> syntax.warningContainer.copy(alpha = 0.72f)
        else -> syntax.successContainer.copy(alpha = 0.5f)
    }
    val accent = when {
        summary.hasErrors -> MaterialTheme.colorScheme.error
        summary.warningCount > 0 -> syntax.warning
        else -> syntax.success
    }

    Surface(
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_mistake_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = when {
                    summary.hasErrors -> Icons.Rounded.ErrorOutline
                    summary.warningCount > 0 -> Icons.Rounded.WarningAmber
                    else -> Icons.Rounded.CheckCircle
                },
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_issues_from_bar"),
            ) {
                val titleText = when {
                    summary.hasErrors -> "${summary.errorCount} error${if (summary.errorCount == 1) "" else "s"}" +
                        if (summary.warningCount > 0) " · ${summary.warningCount} warn" else ""
                    summary.warningCount > 0 -> "${summary.warningCount} warning${if (summary.warningCount == 1) "" else "s"}"
                    summary.infoCount > 0 -> "${summary.infoCount} hint${if (summary.infoCount == 1) "" else "s"}"
                    else -> "No syntax mistakes"
                }
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedVisibility(
                    visible = activeDiagnostic != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    if (activeDiagnostic != null) {
                        Text(
                            text = "L${activeDiagnostic.line}: ${activeDiagnostic.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (summary.hasIssues) {
                IconButton(
                    onClick = onJumpToNextIssue,
                    modifier = Modifier.testTag("next_issue_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_next_issue),
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                FilledTonalButton(
                    onClick = onAutoFixAll,
                    enabled = !isAiRunning,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = syntax.success,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("one_click_autofix_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.action_auto_fix),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onOpenIssuesPanel,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("issues_panel_button"),
                ) {
                    Text(
                        text = "AI Check",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeveloperSymbolToolbar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPickImageFromGallery: () -> Unit,
    onFormatCode: () -> Unit,
    onToggleFind: () -> Unit,
    onOpenSnippets: () -> Unit,
    onInsertSnippet: (String) -> Unit,
) {
    val symbols = listOf(
        "Tab" to "\t",
        "<" to "<",
        ">" to ">",
        "/" to "/",
        "{" to "{",
        "}" to "}",
        "(" to "(",
        ")" to ")",
        "[" to "[",
        "]" to "]",
        ":" to ":",
        ";" to ";",
        "\"" to "\"",
        "'" to "'",
        "=" to "=",
        "=>" to " => ",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPickImageFromGallery,
            modifier = Modifier.testTag("editor_pick_image_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.AddPhotoAlternate,
                contentDescription = "Add image from gallery",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = onFormatCode,
            modifier = Modifier.testTag("editor_format_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.FormatAlignLeft,
                contentDescription = "Format code",
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onToggleFind,
            modifier = Modifier.testTag("editor_find_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Find and replace",
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onOpenSnippets,
            modifier = Modifier.testTag("editor_snippets_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Code,
                contentDescription = "Open snippets and practice",
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier.testTag("editor_undo_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = stringResource(R.string.action_undo),
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onRedo,
            enabled = canRedo,
            modifier = Modifier.testTag("editor_redo_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Redo,
                contentDescription = stringResource(R.string.action_redo),
                modifier = Modifier.size(19.dp),
            )
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(22.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            symbols.forEach { (label, value) ->
                Surface(
                    onClick = { onInsertSnippet(value) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(
                            width = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                        ),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
