package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import com.example.R
import com.example.data.AiModeTab
import com.example.data.AiProjectIdeaResult
import com.example.data.ChatMessage
import com.example.data.ChatRole
import com.example.data.CodeLanguage
import com.example.data.DiagnosticSummary
import com.example.data.GenerationScope
import com.example.data.LearningContent
import com.example.data.OpenFileTab
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

private sealed interface MessageSegment {
    data class Plain(val text: String) : MessageSegment
    data class CodeBlock(val language: String, val code: String) : MessageSegment
}

@Composable
fun AiAssistantPane(
    activeFile: OpenFileTab?,
    diagnosticSummary: DiagnosticSummary,
    messages: List<ChatMessage>,
    isStreaming: Boolean,
    isGeneratingIdea: Boolean,
    ideaResult: AiProjectIdeaResult?,
    ideaError: String?,
    onGenerateFromIdea: (prompt: String, scope: GenerationScope, language: CodeLanguage) -> Unit,
    onCreateGeneratedProject: (AiProjectIdeaResult, Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onApplyCode: (String) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    var modeTab by remember { mutableStateOf(AiModeTab.BUILD) }
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (modeTab == AiModeTab.CHAT && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickPrompts = listOf(
        "Fix all mistakes",
        "Explain the errors",
        "Optimize this code",
        "Add helpful comments",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Active File Context Header + Mode Switch
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(syntax.aiAccentContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = syntax.aiAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CodeMate AI Studio",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (modeTab == AiModeTab.BUILD) {
                                "Describe your idea & AI writes the full code"
                            } else if (activeFile != null) {
                                "Context: ${activeFile.name} · ${diagnosticSummary.totalCount} issue${if (diagnosticSummary.totalCount == 1) "" else "s"}"
                            } else {
                                "Open a file to share code context"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (modeTab == AiModeTab.CHAT) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("clear_chat_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = stringResource(R.string.cd_clear_chat),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AiModeTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = modeTab == tab,
                            onClick = { modeTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(idx, AiModeTab.entries.size),
                            modifier = Modifier.testTag("ai_mode_${tab.name.lowercase()}"),
                        ) {
                            Text(tab.label, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (modeTab == AiModeTab.BUILD) {
            IdeaBuilderPane(
                isGenerating = isGeneratingIdea,
                ideaResult = ideaResult,
                ideaError = ideaError,
                onGenerate = onGenerateFromIdea,
                onCreateGeneratedProject = onCreateGeneratedProject,
                modifier = Modifier.weight(1f),
            )
            return@Column
        }

        // Messages
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    hasActiveFile = activeFile != null,
                    onApplyCode = onApplyCode,
                )
            }
        }

        // Quick Prompts Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickPrompts.forEach { prompt ->
                Surface(
                    onClick = { onSendMessage(prompt) },
                    enabled = !isStreaming,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.border(
                        1.dp,
                        syntax.aiAccent.copy(alpha = 0.35f),
                        RoundedCornerShape(20.dp),
                    ),
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.labelMedium,
                        color = syntax.aiAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Input Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask about bugs, logic, or improvements…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input"),
                )
                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val toSend = inputText
                            inputText = ""
                            onSendMessage(toSend)
                        }
                    },
                    enabled = !isStreaming && inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = syntax.aiAccent,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_chat_send_button"),
                ) {
                    if (isStreaming) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_prompt),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdeaBuilderPane(
    isGenerating: Boolean,
    ideaResult: AiProjectIdeaResult?,
    ideaError: String?,
    onGenerate: (String, GenerationScope, CodeLanguage) -> Unit,
    onCreateGeneratedProject: (AiProjectIdeaResult, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    var promptText by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(GenerationScope.WEB_PROJECT) }
    var selectedLang by remember { mutableStateOf(CodeLanguage.PYTHON) }
    var previewFileIndex by remember { mutableStateOf(0) }

    LaunchedEffect(ideaResult) {
        previewFileIndex = 0
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    text = "Describe what you imagine",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text("Example: A bright quiz game about space with a score counter and restart button…") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("idea_prompt_input"),
                )

                // Surprise Me + starter ideas
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { promptText = LearningContent.ideaPrompts.random() },
                        shape = RoundedCornerShape(20.dp),
                        color = syntax.aiAccentContainer,
                        modifier = Modifier.testTag("surprise_idea_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Casino, null, tint = syntax.aiAccent, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Surprise Me",
                                style = MaterialTheme.typography.labelMedium,
                                color = syntax.aiAccent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    LearningContent.ideaPrompts.take(4).forEach { suggestion ->
                        Surface(
                            onClick = { promptText = suggestion },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // Scope toggle: Full Web Project vs Single File
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GenerationScope.entries.forEachIndexed { idx, option ->
                        SegmentedButton(
                            selected = scope == option,
                            onClick = { scope = option },
                            shape = SegmentedButtonDefaults.itemShape(idx, GenerationScope.entries.size),
                        ) {
                            Text(option.label, maxLines = 1)
                        }
                    }
                }

                if (scope == GenerationScope.SINGLE_FILE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CodeLanguage.primaryLanguages.forEach { lang ->
                            Surface(
                                onClick = { selectedLang = lang },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selectedLang == lang) lang.badgeColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.border(
                                    1.dp,
                                    if (selectedLang == lang) lang.badgeColor else Color.Transparent,
                                    RoundedCornerShape(10.dp),
                                ),
                            ) {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selectedLang == lang) lang.badgeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (promptText.isNotBlank()) {
                            onGenerate(promptText.trim(), scope, selectedLang)
                        }
                    },
                    enabled = !isGenerating && promptText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = syntax.aiAccent,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_code_from_idea_button"),
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Writing your code…")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Code from Idea")
                    }
                }
            }
        }

        if (ideaError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = ideaError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        if (ideaResult != null) {
            val safeIdx = previewFileIndex.coerceIn(0, ideaResult.files.lastIndex)
            val previewFile = ideaResult.files[safeIdx]

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, syntax.success.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = syntax.success, modifier = Modifier.size(20.dp))
                        Text(
                            text = ideaResult.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = ideaResult.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onCreateGeneratedProject(ideaResult, false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_generated_open_editor"),
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create & Edit", maxLines = 1)
                        }
                        if (ideaResult.files.any { it.language == CodeLanguage.HTML }) {
                            OutlinedButton(
                                onClick = { onCreateGeneratedProject(ideaResult, true) },
                                modifier = Modifier.testTag("create_generated_preview"),
                            ) {
                                Icon(Icons.Rounded.Visibility, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Preview", maxLines = 1)
                            }
                        }
                    }

                    // File Preview Selector Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ideaResult.files.forEachIndexed { idx, f ->
                            Surface(
                                onClick = { previewFileIndex = idx },
                                shape = RoundedCornerShape(10.dp),
                                color = if (idx == safeIdx) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = f.name,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (idx == safeIdx) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Surface(
                        color = syntax.editorBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = previewFile.content,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                                color = syntax.plain,
                            )
                        }
                    }

                    if (ideaResult.walkthroughSteps.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "HOW IT WORKS",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            ideaResult.walkthroughSteps.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. $step",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    hasActiveFile: Boolean,
    onApplyCode: (String) -> Unit,
) {
    val isUser = message.role == ChatRole.USER
    val syntax = CodeMateThemeTokens.syntax
    val clipboard = LocalClipboardManager.current

    val alignment = if (isUser) Alignment.End else Alignment.Start
    val bubbleBg = when {
        message.isError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        message.isError -> MaterialTheme.colorScheme.onErrorContainer
        isUser -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val segments = remember(message.text) { parseMessageSegments(message.text) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Surface(
            color = bubbleBg,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .border(
                    width = 0.75.dp,
                    color = if (isUser) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp,
                    ),
                ),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (message.isStreaming && message.text.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = syntax.aiAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Thinking…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    segments.forEach { seg ->
                        when (seg) {
                            is MessageSegment.Plain -> {
                                if (seg.text.isNotBlank()) {
                                    Text(
                                        text = seg.text.trim(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textColor,
                                    )
                                }
                            }
                            is MessageSegment.CodeBlock -> {
                                Surface(
                                    color = syntax.editorBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(syntax.gutterBg)
                                                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Code,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = seg.language.ifBlank { "code" }.uppercase(),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(Modifier.weight(1f))
                                            IconButton(
                                                onClick = { clipboard.setText(AnnotatedString(seg.code)) },
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = "Copy code",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            if (hasActiveFile) {
                                                FilledTonalButton(
                                                    onClick = { onApplyCode(seg.code) },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = syntax.successContainer,
                                                        contentColor = syntax.success,
                                                    ),
                                                    modifier = Modifier.height(32.dp),
                                                ) {
                                                    Text("Apply", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(10.dp),
                                        ) {
                                            Text(
                                                text = seg.code,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp,
                                                color = syntax.plain,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val CODE_BLOCK_REGEX = Regex("""```([a-zA-Z0-9_-]*)\n([\s\S]*?)```""")

private fun parseMessageSegments(text: String): List<MessageSegment> {
    if (!text.contains("```")) return listOf(MessageSegment.Plain(text))
    val result = mutableListOf<MessageSegment>()
    var cursor = 0
    for (match in CODE_BLOCK_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            result.add(MessageSegment.Plain(text.substring(cursor, match.range.first)))
        }
        result.add(
            MessageSegment.CodeBlock(
                language = match.groupValues[1],
                code = match.groupValues[2].trimEnd('\n'),
            )
        )
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        result.add(MessageSegment.Plain(text.substring(cursor)))
    }
    return result
}
