package com.example.analyzer

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.example.data.CodeDiagnostic
import com.example.data.CodeLanguage
import com.example.data.DiagnosticSeverity
import com.example.ui.theme.SyntaxPalette

class CodeSyntaxVisualTransformation(
    private val language: CodeLanguage,
    private val diagnostics: List<CodeDiagnostic>,
    private val palette: SyntaxPalette,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annotated = highlightCode(
            code = text.text,
            language = language,
            diagnostics = diagnostics,
            palette = palette,
        )
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

fun highlightCode(
    code: String,
    language: CodeLanguage,
    diagnostics: List<CodeDiagnostic>,
    palette: SyntaxPalette,
): AnnotatedString {
    if (code.isEmpty()) return AnnotatedString("")

    val builder = AnnotatedString.Builder(code)
    builder.addStyle(SpanStyle(color = palette.plain), 0, code.length)

    when (language) {
        CodeLanguage.HTML -> applyHtmlHighlighting(code, builder, palette)
        CodeLanguage.CSS -> applyCssHighlighting(code, builder, palette)
        CodeLanguage.JAVASCRIPT -> applyJsHighlighting(code, builder, palette)
        CodeLanguage.PYTHON -> applyPythonHighlighting(code, builder, palette)
        CodeLanguage.JSON -> applyJsonHighlighting(code, builder, palette)
        CodeLanguage.TEXT -> Unit
    }

    // Apply real-time diagnostic highlights & underlines directly over mistake spans
    if (diagnostics.isNotEmpty()) {
        val lineStarts = computeLineStarts(code)
        val totalLen = code.length
        for (diag in diagnostics) {
            val lineIdx = diag.line - 1
            if (lineIdx !in lineStarts.indices) continue
            val lineStart = lineStarts[lineIdx]
            val lineEnd = if (lineIdx + 1 < lineStarts.size) {
                (lineStarts[lineIdx + 1] - 1).coerceAtLeast(lineStart)
            } else {
                totalLen
            }
            val start = (lineStart + (diag.column - 1).coerceAtLeast(0)).coerceIn(0, totalLen)
            val rawEnd = (lineStart + (diag.endColumn - 1).coerceAtLeast(diag.column)).coerceIn(start, totalLen)
            val end = when {
                rawEnd > start -> rawEnd
                lineEnd > start -> lineEnd
                else -> (start + 1).coerceAtMost(totalLen)
            }
            if (end > start) {
                val isError = diag.severity == DiagnosticSeverity.ERROR
                val bg = if (isError) palette.errorLineBg else palette.warningLineBg
                val underlineColor = if (isError) palette.errorUnderline else palette.warningUnderline
                builder.addStyle(
                    SpanStyle(
                        background = bg,
                        color = if (isError) underlineColor else palette.plain,
                        textDecoration = TextDecoration.Underline,
                    ),
                    start,
                    end,
                )
            }
        }
    }

    return builder.toAnnotatedString()
}

private fun computeLineStarts(code: String): IntArray {
    val starts = mutableListOf(0)
    for (i in code.indices) {
        if (code[i] == '\n') starts.add(i + 1)
    }
    return starts.toIntArray()
}

private val HTML_TAG_REGEX = Regex("""</?([a-zA-Z!][a-zA-Z0-9-]*)""")
private val HTML_ATTR_REGEX = Regex("""\s([a-zA-Z_:][a-zA-Z0-9_.:-]*)(?=\s*=)""")
private val STRING_DOUBLE_REGEX = Regex(""""([^"\\]|\\.)*"""")
private val STRING_SINGLE_REGEX = Regex("""'([^'\\]|\\.)*'""")
private val STRING_BACKTICK_REGEX = Regex("""`([^`\\]|\\.)*`""")
private val NUMBER_REGEX = Regex("""\b\d+(\.\d+)?\b""")
private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
private val BLOCK_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/""")
private val LINE_COMMENT_REGEX = Regex("""//.*""")
private val PY_COMMENT_REGEX = Regex("""#.*""")

private val CSS_PROP_REGEX = Regex("""([a-zA-Z-]+)(?=\s*:)""")
private val CSS_SELECTOR_REGEX = Regex("""([.#]?[a-zA-Z_-][a-zA-Z0-9_-]*)(?=[^{]*\{)""")
private val CSS_HEX_REGEX = Regex("""#[0-9a-fA-F]{3,8}\b""")

private val JS_KEYWORD_REGEX = Regex(
    """\b(const|let|var|function|return|if|else|for|while|do|switch|case|break|continue|class|extends|new|this|super|import|export|from|default|async|await|try|catch|finally|throw|typeof|instanceof|true|false|null|undefined|of|in)\b"""
)
private val JS_CALL_REGEX = Regex("""\b([a-zA-Z_][a-zA-Z0-9_]*)(?=\s*\()""")

private val PY_KEYWORD_REGEX = Regex(
    """\b(def|class|return|if|elif|else|for|while|break|continue|import|from|as|pass|try|except|finally|raise|with|yield|lambda|and|or|not|in|is|True|False|None|async|await|global|nonlocal)\b"""
)
private val PY_BUILTIN_REGEX = Regex(
    """\b(print|len|sum|range|int|float|str|list|dict|set|tuple|bool|enumerate|zip|map|filter|sorted|min|max|abs|open|type|isinstance|input)\b"""
)
private val JSON_KEY_REGEX = Regex(""""[^"]*"(?=\s*:)""")

private fun applyHtmlHighlighting(
    code: String,
    builder: AnnotatedString.Builder,
    palette: SyntaxPalette,
) {
    HTML_TAG_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
    }
    HTML_ATTR_REGEX.findAll(code).forEach { m ->
        val g = m.groups[1] ?: return@forEach
        builder.addStyle(SpanStyle(color = palette.attribute), g.range.first, g.range.last + 1)
    }
    STRING_DOUBLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    STRING_SINGLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    HTML_COMMENT_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
    }
}

private fun applyCssHighlighting(
    code: String,
    builder: AnnotatedString.Builder,
    palette: SyntaxPalette,
) {
    CSS_SELECTOR_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.tag), m.range.first, m.range.last + 1)
    }
    CSS_PROP_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.function), m.range.first, m.range.last + 1)
    }
    NUMBER_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.number), m.range.first, m.range.last + 1)
    }
    CSS_HEX_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.attribute, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
    }
    STRING_DOUBLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    STRING_SINGLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    BLOCK_COMMENT_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
    }
}

private fun applyJsHighlighting(
    code: String,
    builder: AnnotatedString.Builder,
    palette: SyntaxPalette,
) {
    JS_CALL_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.function), m.range.first, m.range.last + 1)
    }
    JS_KEYWORD_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
    }
    NUMBER_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.number), m.range.first, m.range.last + 1)
    }
    STRING_DOUBLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    STRING_SINGLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    STRING_BACKTICK_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    BLOCK_COMMENT_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
    }
    LINE_COMMENT_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
    }
}

private fun applyPythonHighlighting(
    code: String,
    builder: AnnotatedString.Builder,
    palette: SyntaxPalette,
) {
    PY_BUILTIN_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.function), m.range.first, m.range.last + 1)
    }
    PY_KEYWORD_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
    }
    NUMBER_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.number), m.range.first, m.range.last + 1)
    }
    STRING_DOUBLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    STRING_SINGLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    PY_COMMENT_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
    }
}

private fun applyJsonHighlighting(
    code: String,
    builder: AnnotatedString.Builder,
    palette: SyntaxPalette,
) {
    STRING_DOUBLE_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.string), m.range.first, m.range.last + 1)
    }
    JSON_KEY_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.function), m.range.first, m.range.last + 1)
    }
    NUMBER_REGEX.findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.number), m.range.first, m.range.last + 1)
    }
    Regex("""\b(true|false|null)\b""").findAll(code).forEach { m ->
        builder.addStyle(SpanStyle(color = palette.keyword), m.range.first, m.range.last + 1)
    }
}
