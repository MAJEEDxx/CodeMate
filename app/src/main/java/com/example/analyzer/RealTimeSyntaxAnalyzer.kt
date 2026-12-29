package com.example.analyzer

import com.example.data.CodeDiagnostic
import com.example.data.CodeLanguage
import com.example.data.DiagnosticSeverity

data class AutoFixResult(
    val fixedCode: String,
    val changes: List<String>,
)

object RealTimeSyntaxAnalyzer {

    private val HTML_VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )

    private val CSS_TYPOS = mapOf(
        "colr" to "color",
        "clor" to "color",
        "backround" to "background",
        "backgroud" to "background",
        "backgorund" to "background",
        "heigth" to "height",
        "widht" to "width",
        "margn" to "margin",
        "maring" to "margin",
        "pading" to "padding",
        "paddng" to "padding",
        "font-siz" to "font-size",
        "disply" to "display",
        "diplay" to "display",
        "postion" to "position",
        "positon" to "position",
        "algin-items" to "align-items",
        "justfy-content" to "justify-content",
        "borer" to "border",
        "bordr" to "border",
        "text-algin" to "text-align",
    )

    private val JS_TYPOS = mapOf(
        "funtion" to "function",
        "funciton" to "function",
        "retrun" to "return",
        "retunr" to "return",
        "cosnt" to "const",
        "conts" to "const",
        "consoel" to "console",
        "cosole" to "console",
        "documnet" to "document",
        "docuemnt" to "document",
        "windwo" to "window",
        "undefiend" to "undefined",
        "flase" to "false",
        "ture" to "true",
        "asycn" to "async",
        "awiat" to "await",
        "lengh" to "length",
        "lenght" to "length",
    )

    private val PYTHON_TYPOS = mapOf(
        "prnit" to "print",
        "pritn" to "print",
        "pirnt" to "print",
        "improt" to "import",
        "ipmort" to "import",
        "retunr" to "return",
        "retrun" to "return",
        "dfe" to "def",
        "esle" to "else",
        "whlie" to "while",
        "clss" to "class",
        "Ture" to "True",
        "Fals" to "False",
        "Flase" to "False",
        "Nnoe" to "None",
        "fomr" to "from",
        "excep" to "except",
    )

    fun analyze(code: String, language: CodeLanguage): List<CodeDiagnostic> {
        if (code.isEmpty()) return emptyList()
        val raw = when (language) {
            CodeLanguage.HTML -> analyzeHtml(code)
            CodeLanguage.CSS -> analyzeCss(code)
            CodeLanguage.JAVASCRIPT -> analyzeJavaScript(code)
            CodeLanguage.PYTHON -> analyzePython(code)
            CodeLanguage.JSON -> analyzeJson(code)
            CodeLanguage.TEXT -> emptyList()
        }
        return raw.sortedWith(
            compareBy<CodeDiagnostic> { it.line }
                .thenBy { it.severity.ordinal }
                .thenBy { it.column }
        )
    }

    fun applyAllAutoFixes(code: String, language: CodeLanguage): AutoFixResult {
        var current = code
        val changes = mutableListOf<String>()

        when (language) {
            CodeLanguage.HTML -> fixHtml(current, changes).also { current = it }
            CodeLanguage.CSS -> fixCss(current, changes).also { current = it }
            CodeLanguage.JAVASCRIPT -> fixJavaScript(current, changes).also { current = it }
            CodeLanguage.PYTHON -> fixPython(current, changes).also { current = it }
            CodeLanguage.JSON -> fixJson(current, changes).also { current = it }
            CodeLanguage.TEXT -> Unit
        }

        return AutoFixResult(fixedCode = current, changes = changes.distinct())
    }

    fun applySingleFix(code: String, language: CodeLanguage, diagnostic: CodeDiagnostic): String {
        val lines = code.split('\n').toMutableList()
        val lineIndex = diagnostic.line - 1
        if (diagnostic.replacementLine != null && lineIndex in lines.indices) {
            lines[lineIndex] = diagnostic.replacementLine
            return lines.joinToString("\n")
        }
        // Fallback: handle structural fixes directly
        return when (diagnostic.ruleId) {
            "html-missing-doctype" -> "<!DOCTYPE html>\n$code"
            "html-unclosed-tag",
            "html-unclosed-bracket",
            "css-unclosed-brace",
            "css-unclosed-comment",
            "js-unbalanced-bracket",
            "py-unbalanced-bracket" -> applyAllAutoFixes(code, language).fixedCode
            else -> applyAllAutoFixes(code, language).fixedCode
        }
    }

    // region HTML

    private fun analyzeHtml(code: String): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        val lines = code.split('\n')

        val trimmedStart = code.trimStart()
        if (trimmedStart.contains("<html", ignoreCase = true) &&
            !trimmedStart.startsWith("<!DOCTYPE html>", ignoreCase = true)
        ) {
            diagnostics.add(
                CodeDiagnostic(
                    id = "html-doctype-1",
                    ruleId = "html-missing-doctype",
                    severity = DiagnosticSeverity.WARNING,
                    line = 1,
                    column = 1,
                    endColumn = (lines.firstOrNull()?.length ?: 1) + 1,
                    message = "Missing <!DOCTYPE html> declaration at the top of the document.",
                    suggestion = "Add <!DOCTYPE html> so browsers render in standards mode.",
                    fixLabel = "Add DOCTYPE",
                    isAutoFixable = true,
                )
            )
        }

        val tagRegex = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9-]*)((?:[^>"']|"[^"]*"|'[^']*')*)(/?)>""")
        val unquotedAttrRegex = Regex("""\b([a-zA-Z_:][a-zA-Z0-9_.:-]*)\s*=\s*([^\s"'=<>`]+)""")
        val idRegex = Regex("""\bid\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

        val stack = ArrayDeque<Triple<String, Int, Int>>() // tagName, line, col
        val seenIds = mutableMapOf<String, Int>()
        var inScript = false
        var inStyle = false
        var inComment = false

        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            var workingLine = line

            if (inComment) {
                val endIdx = workingLine.indexOf("-->")
                if (endIdx == -1) return@forEachIndexed
                workingLine = " ".repeat(endIdx + 3) + workingLine.substring(endIdx + 3)
                inComment = false
            }

            // Strip inline comments on this line while keeping offsets
            val commentStart = workingLine.indexOf("<!--")
            if (commentStart >= 0) {
                val commentEnd = workingLine.indexOf("-->", commentStart + 4)
                if (commentEnd == -1) {
                    workingLine = workingLine.substring(0, commentStart)
                    inComment = true
                } else {
                    val blank = " ".repeat(commentEnd + 3 - commentStart)
                    workingLine = workingLine.replaceRange(commentStart, commentEnd + 3, blank)
                }
            }

            // Skip checking tag syntax inside script/style content except closing tag
            if (inScript) {
                if (workingLine.contains("</script>", ignoreCase = true)) {
                    inScript = false
                    while (stack.isNotEmpty() && stack.last().first == "script") {
                        stack.removeLast()
                    }
                }
                return@forEachIndexed
            }
            if (inStyle) {
                if (workingLine.contains("</style>", ignoreCase = true)) {
                    inStyle = false
                    while (stack.isNotEmpty() && stack.last().first == "style") {
                        stack.removeLast()
                    }
                }
                return@forEachIndexed
            }

            // Check unclosed tag bracket on the line
            val lastOpen = workingLine.lastIndexOf('<')
            val lastClose = workingLine.lastIndexOf('>')
            if (lastOpen > lastClose && !workingLine.substring(lastOpen).startsWith("<!--")) {
                diagnostics.add(
                    CodeDiagnostic(
                        id = "html-bracket-$lineNo-$lastOpen",
                        ruleId = "html-unclosed-bracket",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = lastOpen + 1,
                        endColumn = workingLine.length + 1,
                        message = "Tag is missing a closing '>'.",
                        suggestion = "Append '>' to close the HTML tag.",
                        fixLabel = "Add '>'",
                        isAutoFixable = true,
                        replacementLine = "$line>",
                    )
                )
            }

            for (match in tagRegex.findAll(workingLine)) {
                val isClosing = match.groupValues[1] == "/"
                val tagName = match.groupValues[2].lowercase()
                val attrs = match.groupValues[3]
                val isSelfClosing = match.groupValues[4] == "/" || tagName in HTML_VOID_TAGS
                val col = match.range.first + 1

                if (isClosing) {
                    if (stack.isEmpty() || stack.none { it.first == tagName }) {
                        diagnostics.add(
                            CodeDiagnostic(
                                id = "html-extra-$lineNo-$col-$tagName",
                                ruleId = "html-stray-closing-tag",
                                severity = DiagnosticSeverity.ERROR,
                                line = lineNo,
                                column = col,
                                endColumn = match.range.last + 2,
                                message = "Stray closing tag </$tagName> with no matching opening tag.",
                                suggestion = "Remove </$tagName> or add its opening <$tagName> tag.",
                                fixLabel = "Remove tag",
                                isAutoFixable = true,
                                replacementLine = line.removeRange(match.range),
                            )
                        )
                    } else {
                        while (stack.isNotEmpty()) {
                            val top = stack.removeLast()
                            if (top.first == tagName) break
                            diagnostics.add(
                                CodeDiagnostic(
                                    id = "html-mismatch-${top.second}-${top.first}",
                                    ruleId = "html-unclosed-tag",
                                    severity = DiagnosticSeverity.ERROR,
                                    line = top.second,
                                    column = top.third,
                                    endColumn = top.third + top.first.length + 2,
                                    message = "Opening tag <${top.first}> was never closed before </$tagName>.",
                                    suggestion = "Add </${top.first}> to close the element properly.",
                                    fixLabel = "Close <${top.first}>",
                                    isAutoFixable = true,
                                )
                            )
                        }
                    }
                } else {
                    if (!isSelfClosing) {
                        stack.addLast(Triple(tagName, lineNo, col))
                        if (tagName == "script" && !workingLine.substring(match.range.last + 1).contains("</script>", ignoreCase = true)) {
                            inScript = true
                        }
                        if (tagName == "style" && !workingLine.substring(match.range.last + 1).contains("</style>", ignoreCase = true)) {
                            inStyle = true
                        }
                    }

                    // Check <img> missing alt
                    if (tagName == "img" && !Regex("""\balt\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)) {
                        val fixedLine = line.replaceRange(
                            match.range,
                            match.value.replace(Regex("""\s*/?>$""")) { suffix -> " alt=\"image\"${suffix.value}" }
                        )
                        diagnostics.add(
                            CodeDiagnostic(
                                id = "html-img-alt-$lineNo-$col",
                                ruleId = "html-missing-alt",
                                severity = DiagnosticSeverity.WARNING,
                                line = lineNo,
                                column = col,
                                endColumn = match.range.last + 2,
                                message = "<img> tag is missing an alt attribute for accessibility.",
                                suggestion = "Add alt=\"description\" to the image tag.",
                                fixLabel = "Add alt",
                                isAutoFixable = true,
                                replacementLine = fixedLine,
                            )
                        )
                    }

                    // Check unquoted attributes
                    for (attrMatch in unquotedAttrRegex.findAll(attrs)) {
                        val attrName = attrMatch.groupValues[1]
                        val attrValue = attrMatch.groupValues[2]
                        val attrCol = col + 1 + tagName.length + attrMatch.range.first
                        val fixedLine = line.replace(
                            "$attrName=$attrValue",
                            "$attrName=\"$attrValue\"",
                        )
                        diagnostics.add(
                            CodeDiagnostic(
                                id = "html-quote-$lineNo-$attrCol-$attrName",
                                ruleId = "html-unquoted-attr",
                                severity = DiagnosticSeverity.WARNING,
                                line = lineNo,
                                column = attrCol,
                                endColumn = attrCol + attrMatch.value.length,
                                message = "Attribute '$attrName' value should be wrapped in quotes.",
                                suggestion = "Change to $attrName=\"$attrValue\".",
                                fixLabel = "Quote value",
                                isAutoFixable = true,
                                replacementLine = fixedLine,
                            )
                        )
                    }

                    // Duplicate ID check
                    idRegex.find(attrs)?.let { idMatch ->
                        val idVal = idMatch.groupValues[1]
                        val prevLine = seenIds[idVal]
                        if (prevLine != null) {
                            diagnostics.add(
                                CodeDiagnostic(
                                    id = "html-dupid-$lineNo-$idVal",
                                    ruleId = "html-duplicate-id",
                                    severity = DiagnosticSeverity.WARNING,
                                    line = lineNo,
                                    column = col,
                                    endColumn = match.range.last + 2,
                                    message = "Duplicate id=\"$idVal\" (already used on line $prevLine).",
                                    suggestion = "HTML id attributes must be unique across the page.",
                                    isAutoFixable = false,
                                )
                            )
                        } else {
                            seenIds[idVal] = lineNo
                        }
                    }

                    // Empty href/src info
                    if (Regex("""\b(src|href)\s*=\s*["']\s*["']""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)) {
                        diagnostics.add(
                            CodeDiagnostic(
                                id = "html-empty-ref-$lineNo-$col",
                                ruleId = "html-empty-link",
                                severity = DiagnosticSeverity.INFO,
                                line = lineNo,
                                column = col,
                                endColumn = match.range.last + 2,
                                message = "Empty src or href attribute found.",
                                suggestion = "Provide a valid URL or relative file path.",
                                isAutoFixable = false,
                            )
                        )
                    }
                }
            }
        }

        while (stack.isNotEmpty()) {
            val unclosed = stack.removeLast()
            diagnostics.add(
                CodeDiagnostic(
                    id = "html-eof-unclosed-${unclosed.second}-${unclosed.first}",
                    ruleId = "html-unclosed-tag",
                    severity = DiagnosticSeverity.ERROR,
                    line = unclosed.second,
                    column = unclosed.third,
                    endColumn = unclosed.third + unclosed.first.length + 2,
                    message = "Unclosed <${unclosed.first}> tag — missing </${unclosed.first}>.",
                    suggestion = "Add </${unclosed.first}> at the end of its block.",
                    fixLabel = "Close <${unclosed.first}>",
                    isAutoFixable = true,
                )
            )
        }

        return diagnostics
    }

    private fun fixHtml(code: String, changes: MutableList<String>): String {
        var result = code
        if (result.contains("<html", ignoreCase = true) &&
            !result.trimStart().startsWith("<!DOCTYPE html>", ignoreCase = true)
        ) {
            result = "<!DOCTYPE html>\n$result"
            changes.add("Added missing <!DOCTYPE html> declaration")
        }

        // Fix unquoted attributes & missing alt on <img> & unclosed '>'
        val lines = result.split('\n').toMutableList()
        val unquotedAttrRegex = Regex("""\b([a-zA-Z_:][a-zA-Z0-9_.:-]*)=([^\s"'=<>`]+)""")
        val imgRegex = Regex("""<img\b([^>]*)>""", RegexOption.IGNORE_CASE)
        val openTagRegex = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9-]*)((?:[^>"']|"[^"]*"|'[^']*')*)(/?)>""")

        var inScript = false
        var inStyle = false
        val stack = ArrayDeque<String>()

        for (i in lines.indices) {
            var line = lines[i]
            if (inScript) {
                if (line.contains("</script>", ignoreCase = true)) {
                    inScript = false
                    while (stack.isNotEmpty() && stack.last() == "script") stack.removeLast()
                }
                continue
            }
            if (inStyle) {
                if (line.contains("</style>", ignoreCase = true)) {
                    inStyle = false
                    while (stack.isNotEmpty() && stack.last() == "style") stack.removeLast()
                }
                continue
            }

            // Close missing '>'
            val lastOpen = line.lastIndexOf('<')
            val lastClose = line.lastIndexOf('>')
            if (lastOpen > lastClose && !line.substring(lastOpen).startsWith("<!--")) {
                line = "$line>"
                changes.add("Closed missing '>' on line ${i + 1}")
            }

            // Add alt on <img>
            line = imgRegex.replace(line) { m ->
                val attrs = m.groupValues[1]
                if (!Regex("""\balt\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(attrs)) {
                    changes.add("Added alt attribute to <img> on line ${i + 1}")
                    val cleaned = attrs.trimEnd().removeSuffix("/").trimEnd()
                    val ending = if (attrs.trimEnd().endsWith("/")) " />" else ">"
                    "<img$cleaned alt=\"image\"$ending"
                } else {
                    m.value
                }
            }

            // Quote unquoted attributes inside tags
            line = openTagRegex.replace(line) { m ->
                if (m.groupValues[1] == "/") return@replace m.value
                val tag = m.groupValues[2]
                val attrs = m.groupValues[3]
                val selfClose = m.groupValues[4]
                val fixedAttrs = unquotedAttrRegex.replace(attrs) { am ->
                    changes.add("Wrapped attribute '${am.groupValues[1]}' value in quotes")
                    "${am.groupValues[1]}=\"${am.groupValues[2]}\""
                }
                "<$tag$fixedAttrs$selfClose>"
            }

            // Track open tags and auto-close mismatches inline (common <p> before <button> case)
            val updatedBuilder = StringBuilder()
            var cursor = 0
            for (m in openTagRegex.findAll(line)) {
                updatedBuilder.append(line, cursor, m.range.first)
                val isClosing = m.groupValues[1] == "/"
                val tag = m.groupValues[2].lowercase()
                val isSelfClosing = m.groupValues[4] == "/" || tag in HTML_VOID_TAGS
                if (isClosing) {
                    if (stack.contains(tag)) {
                        while (stack.isNotEmpty()) {
                            val top = stack.removeLast()
                            if (top == tag) break
                            updatedBuilder.append("</$top>")
                            changes.add("Closed unclosed <$top> before </$tag>")
                        }
                        updatedBuilder.append(m.value)
                    } else {
                        changes.add("Removed stray closing tag </$tag>")
                    }
                } else {
                    // Common mistake: unclosed <p> right before another block element
                    if (tag in setOf("p", "button", "div", "h1", "h2", "h3", "main", "section") &&
                        stack.lastOrNull() == "p"
                    ) {
                        stack.removeLast()
                        updatedBuilder.append("</p>")
                        changes.add("Closed unclosed <p> tag before <$tag>")
                    }
                    updatedBuilder.append(m.value)
                    if (!isSelfClosing) {
                        stack.addLast(tag)
                        if (tag == "script" && !line.substring(m.range.last + 1).contains("</script>", ignoreCase = true)) {
                            inScript = true
                        }
                        if (tag == "style" && !line.substring(m.range.last + 1).contains("</style>", ignoreCase = true)) {
                            inStyle = true
                        }
                    }
                }
                cursor = m.range.last + 1
            }
            updatedBuilder.append(line, cursor, line.length)
            lines[i] = updatedBuilder.toString()
        }

        // Close remaining open tags at EOF
        if (stack.isNotEmpty()) {
            val closingSuffix = buildString {
                while (stack.isNotEmpty()) {
                    val tag = stack.removeLast()
                    appendLine("</$tag>")
                    changes.add("Added missing closing tag </$tag>")
                }
            }.trimEnd()
            lines.add(closingSuffix)
        }

        return lines.joinToString("\n")
    }

    // endregion

    // region CSS

    private fun analyzeCss(code: String): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        val lines = code.split('\n')
        var braceBalance = 0
        var lastOpenBraceLine = 1
        var inComment = false
        var commentStartLine = 1

        val propRegex = Regex("""^(\s*)([a-zA-Z-]+)\s*:\s*(.+?)\s*(;?)\s*$""")

        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            val trimmed = line.trim()

            if (inComment) {
                if (trimmed.contains("*/")) {
                    inComment = false
                }
                return@forEachIndexed
            }

            if (trimmed.startsWith("/*")) {
                if (!trimmed.contains("*/")) {
                    inComment = true
                    commentStartLine = lineNo
                }
                return@forEachIndexed
            }

            val withoutComment = line.replace(Regex("""/\*.*?\*/"""), "")

            for (ch in withoutComment) {
                when (ch) {
                    '{' -> {
                        braceBalance++
                        lastOpenBraceLine = lineNo
                    }
                    '}' -> {
                        braceBalance--
                        if (braceBalance < 0) {
                            diagnostics.add(
                                CodeDiagnostic(
                                    id = "css-extra-brace-$lineNo",
                                    ruleId = "css-extra-brace",
                                    severity = DiagnosticSeverity.ERROR,
                                    line = lineNo,
                                    column = line.indexOf('}') + 1,
                                    endColumn = line.indexOf('}') + 2,
                                    message = "Unexpected closing brace '}' with no matching '{'.",
                                    suggestion = "Remove the extra '}' or add the missing opening brace.",
                                    fixLabel = "Remove '}'",
                                    isAutoFixable = true,
                                    replacementLine = line.replaceFirst("}", ""),
                                )
                            )
                            braceBalance = 0
                        }
                    }
                }
            }

            // Inside a rule block, check property typos & missing semicolons
            if (braceBalance > 0 && !trimmed.contains('{') && !trimmed.contains('}') &&
                trimmed.isNotEmpty() && !trimmed.startsWith("@") && !trimmed.startsWith("/*")
            ) {
                val propMatch = propRegex.matchEntire(withoutComment)
                if (propMatch != null) {
                    val indent = propMatch.groupValues[1]
                    val prop = propMatch.groupValues[2]
                    val value = propMatch.groupValues[3]
                    val semi = propMatch.groupValues[4]
                    val fixedProp = CSS_TYPOS[prop.lowercase()]
                    if (fixedProp != null) {
                        val fixedLine = "$indent$fixedProp: $value${if (semi.isEmpty()) ";" else semi}"
                        diagnostics.add(
                            CodeDiagnostic(
                                id = "css-typo-$lineNo-$prop",
                                ruleId = "css-property-typo",
                                severity = DiagnosticSeverity.ERROR,
                                line = lineNo,
                                column = indent.length + 1,
                                endColumn = indent.length + prop.length + 1,
                                message = "Unknown CSS property '$prop' — did you mean '$fixedProp'?",
                                suggestion = "Replace '$prop' with '$fixedProp'.",
                                fixLabel = "Use $fixedProp",
                                isAutoFixable = true,
                                replacementLine = fixedLine,
                            )
                        )
                    }
                    if (semi.isEmpty() && !value.endsWith(",")) {
                        val col = line.trimEnd().length + 1
                        diagnostics.add(
                            CodeDiagnostic(
                                id = "css-semi-$lineNo",
                                ruleId = "css-missing-semicolon",
                                severity = DiagnosticSeverity.ERROR,
                                line = lineNo,
                                column = (indent.length + 1),
                                endColumn = col,
                                message = "Missing semicolon ';' at the end of '$prop' declaration.",
                                suggestion = "Add ';' after '$value'.",
                                fixLabel = "Add ';'",
                                isAutoFixable = true,
                                replacementLine = "${line.trimEnd()};",
                            )
                        )
                    }
                } else if (!trimmed.contains(':') && !trimmed.endsWith(",")) {
                    diagnostics.add(
                        CodeDiagnostic(
                            id = "css-colon-$lineNo",
                            ruleId = "css-missing-colon",
                            severity = DiagnosticSeverity.ERROR,
                            line = lineNo,
                            column = 1,
                            endColumn = line.length + 1,
                            message = "CSS declaration is missing a colon ':' between property and value.",
                            suggestion = "Format as 'property: value;'.",
                            isAutoFixable = false,
                        )
                    )
                }
            }

            // Unbalanced parens on line
            if (withoutComment.count { it == '(' } != withoutComment.count { it == ')' }) {
                diagnostics.add(
                    CodeDiagnostic(
                        id = "css-paren-$lineNo",
                        ruleId = "css-unbalanced-paren",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = 1,
                        endColumn = line.length + 1,
                        message = "Unbalanced parentheses '(' / ')' in CSS expression.",
                        suggestion = "Match every opening '(' with a closing ')'.",
                        fixLabel = "Balance ')'",
                        isAutoFixable = true,
                    )
                )
            }
        }

        if (inComment) {
            diagnostics.add(
                CodeDiagnostic(
                    id = "css-unclosed-comment-$commentStartLine",
                    ruleId = "css-unclosed-comment",
                    severity = DiagnosticSeverity.ERROR,
                    line = commentStartLine,
                    column = 1,
                    endColumn = (lines.getOrNull(commentStartLine - 1)?.length ?: 1) + 1,
                    message = "Unclosed CSS block comment '/*' — missing '*/'.",
                    suggestion = "Close the comment with '*/'.",
                    fixLabel = "Close comment",
                    isAutoFixable = true,
                )
            )
        }

        if (braceBalance > 0) {
            diagnostics.add(
                CodeDiagnostic(
                    id = "css-unclosed-brace-$lastOpenBraceLine",
                    ruleId = "css-unclosed-brace",
                    severity = DiagnosticSeverity.ERROR,
                    line = lastOpenBraceLine,
                    column = 1,
                    endColumn = (lines.getOrNull(lastOpenBraceLine - 1)?.length ?: 1) + 1,
                    message = "Missing $braceBalance closing brace${if (braceBalance > 1) "s" else ""} '}'.",
                    suggestion = "Add '}' to close the CSS rule block.",
                    fixLabel = "Add '}'",
                    isAutoFixable = true,
                )
            )
        }

        return diagnostics
    }

    private fun fixCss(code: String, changes: MutableList<String>): String {
        val lines = code.split('\n').toMutableList()
        var braceBalance = 0
        var inComment = false
        val propRegex = Regex("""^(\s*)([a-zA-Z-]+)\s*:\s*(.+?)\s*(;?)\s*$""")

        for (i in lines.indices) {
            var line = lines[i]
            val trimmed = line.trim()
            if (inComment) {
                if (trimmed.contains("*/")) inComment = false
                continue
            }
            if (trimmed.startsWith("/*")) {
                if (!trimmed.contains("*/")) inComment = true
                continue
            }

            // Inside block fixes
            if (braceBalance > 0 && !trimmed.contains('{') && !trimmed.contains('}') &&
                trimmed.isNotEmpty() && !trimmed.startsWith("@")
            ) {
                val propMatch = propRegex.matchEntire(line)
                if (propMatch != null) {
                    val indent = propMatch.groupValues[1]
                    var prop = propMatch.groupValues[2]
                    val value = propMatch.groupValues[3]
                    var semi = propMatch.groupValues[4]

                    val correction = CSS_TYPOS[prop.lowercase()]
                    if (correction != null) {
                        changes.add("Fixed CSS typo '$prop' → '$correction'")
                        prop = correction
                    }
                    if (semi.isEmpty() && !value.endsWith(",")) {
                        semi = ";"
                        changes.add("Added missing ';' on line ${i + 1}")
                    }
                    line = "$indent$prop: $value$semi"
                }
            }

            // Balance parens on single line
            val opens = line.count { it == '(' }
            val closes = line.count { it == ')' }
            if (opens > closes) {
                val extra = ")".repeat(opens - closes)
                line = if (line.trimEnd().endsWith(";")) {
                    line.trimEnd().removeSuffix(";") + "$extra;"
                } else {
                    line + extra
                }
                changes.add("Closed missing ')' on line ${i + 1}")
            }

            braceBalance += line.count { it == '{' } - line.count { it == '}' }
            if (braceBalance < 0) {
                line = line.replaceFirst("}", "")
                braceBalance = 0
                changes.add("Removed extra '}' on line ${i + 1}")
            }
            lines[i] = line
        }

        if (inComment) {
            lines.add("*/")
            changes.add("Closed unclosed CSS comment")
        }
        if (braceBalance > 0) {
            repeat(braceBalance) {
                lines.add("}")
            }
            changes.add("Added $braceBalance missing closing brace(s)")
        }

        return lines.joinToString("\n")
    }

    // endregion

    // region JavaScript

    private fun analyzeJavaScript(code: String): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        val lines = code.split('\n')
        val bracketStack = ArrayDeque<Triple<Char, Int, Int>>() // char, line, col
        var inBlockComment = false
        var blockCommentLine = 1

        val wordRegex = Regex("""\b([a-zA-Z_][a-zA-Z0-9_]*)\b""")
        val looseEqRegex = Regex("""(?<![=!<>])==(?!=)|(?<!=)!=(?!=)""")
        val assignInIfRegex = Regex("""\bif\s*\(\s*[a-zA-Z_]\w*\s*=\s*[^=][^)]*\)""")

        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            var i = 0
            var inSingle = false
            var inDouble = false
            var inTemplate = false

            while (i < line.length) {
                val ch = line[i]
                val next = line.getOrNull(i + 1)

                if (inBlockComment) {
                    if (ch == '*' && next == '/') {
                        inBlockComment = false
                        i += 2
                        continue
                    }
                    i++
                    continue
                }

                if (!inSingle && !inDouble && !inTemplate) {
                    if (ch == '/' && next == '/') break
                    if (ch == '/' && next == '*') {
                        inBlockComment = true
                        blockCommentLine = lineNo
                        i += 2
                        continue
                    }
                }

                if (ch == '\\' && (inSingle || inDouble || inTemplate)) {
                    i += 2
                    continue
                }

                when {
                    ch == '\'' && !inDouble && !inTemplate -> inSingle = !inSingle
                    ch == '"' && !inSingle && !inTemplate -> inDouble = !inDouble
                    ch == '`' && !inSingle && !inDouble -> inTemplate = !inTemplate
                    !inSingle && !inDouble && !inTemplate -> {
                        when (ch) {
                            '(', '{', '[' -> bracketStack.addLast(Triple(ch, lineNo, i + 1))
                            ')', '}', ']' -> {
                                val expected = when (ch) {
                                    ')' -> '('
                                    '}' -> '{'
                                    else -> '['
                                }
                                if (bracketStack.isEmpty() || bracketStack.last().first != expected) {
                                    diagnostics.add(
                                        CodeDiagnostic(
                                            id = "js-unmatched-$lineNo-$i",
                                            ruleId = "js-unbalanced-bracket",
                                            severity = DiagnosticSeverity.ERROR,
                                            line = lineNo,
                                            column = i + 1,
                                            endColumn = i + 2,
                                            message = "Unexpected closing '$ch' with no matching '$expected'.",
                                            suggestion = "Remove '$ch' or add its matching opening '$expected'.",
                                            fixLabel = "Remove '$ch'",
                                            isAutoFixable = true,
                                            replacementLine = line.removeRange(i, i + 1),
                                        )
                                    )
                                } else {
                                    bracketStack.removeLast()
                                }
                            }
                        }
                    }
                }
                i++
            }

            if (inSingle || inDouble) {
                val quote = if (inSingle) "'" else "\""
                diagnostics.add(
                    CodeDiagnostic(
                        id = "js-str-$lineNo",
                        ruleId = "js-unclosed-string",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = line.indexOf(quote).coerceAtLeast(0) + 1,
                        endColumn = line.length + 1,
                        message = "Unclosed string literal — missing closing $quote.",
                        suggestion = "Add closing $quote at the end of the string.",
                        fixLabel = "Close string",
                        isAutoFixable = true,
                        replacementLine = "$line$quote",
                    )
                )
            }

            val codeOnly = stripJsCommentsAndStrings(line)

            // Keyword typos
            for (wm in wordRegex.findAll(codeOnly)) {
                val word = wm.groupValues[1]
                val fixed = JS_TYPOS[word]
                if (fixed != null) {
                    val col = wm.range.first + 1
                    diagnostics.add(
                        CodeDiagnostic(
                            id = "js-typo-$lineNo-$col-$word",
                            ruleId = "js-keyword-typo",
                            severity = DiagnosticSeverity.ERROR,
                            line = lineNo,
                            column = col,
                            endColumn = col + word.length,
                            message = "Possible typo '$word' — did you mean '$fixed'?",
                            suggestion = "Replace '$word' with '$fixed'.",
                            fixLabel = "Use $fixed",
                            isAutoFixable = true,
                            replacementLine = line.replace(Regex("""\b$word\b"""), fixed),
                        )
                    )
                }
            }

            // Double semicolon
            if (codeOnly.contains(";;")) {
                val col = codeOnly.indexOf(";;") + 1
                diagnostics.add(
                    CodeDiagnostic(
                        id = "js-double-semi-$lineNo",
                        ruleId = "js-double-semicolon",
                        severity = DiagnosticSeverity.WARNING,
                        line = lineNo,
                        column = col,
                        endColumn = col + 2,
                        message = "Unnecessary double semicolon ';;'.",
                        suggestion = "Replace ';;' with a single ';'.",
                        fixLabel = "Remove extra ';'",
                        isAutoFixable = true,
                        replacementLine = line.replace(";;", ";"),
                    )
                )
            }

            // Loose equality
            looseEqRegex.find(codeOnly)?.let { em ->
                val op = em.value
                val strictOp = if (op == "==") "===" else "!=="
                diagnostics.add(
                    CodeDiagnostic(
                        id = "js-eq-$lineNo-${em.range.first}",
                        ruleId = "js-loose-equality",
                        severity = DiagnosticSeverity.WARNING,
                        line = lineNo,
                        column = em.range.first + 1,
                        endColumn = em.range.last + 2,
                        message = "Use strict equality '$strictOp' instead of '$op' to avoid type coercion bugs.",
                        suggestion = "Replace '$op' with '$strictOp'.",
                        fixLabel = "Use $strictOp",
                        isAutoFixable = true,
                        replacementLine = line.replaceFirst(op, strictOp),
                    )
                )
            }

            // Assignment inside if condition
            assignInIfRegex.find(codeOnly)?.let { im ->
                diagnostics.add(
                    CodeDiagnostic(
                        id = "js-if-assign-$lineNo",
                        ruleId = "js-assign-in-condition",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = im.range.first + 1,
                        endColumn = im.range.last + 2,
                        message = "Assignment '=' used inside if condition instead of comparison '==='.",
                        suggestion = "Change '=' to '===' unless assignment was intentional.",
                        fixLabel = "Use ===",
                        isAutoFixable = true,
                        replacementLine = line.replaceFirst(Regex("""(?<=\bif\s*\(\s*\w+)\s*=\s*(?=[^=])"""), " === "),
                    )
                )
            }
        }

        if (inBlockComment) {
            diagnostics.add(
                CodeDiagnostic(
                    id = "js-comment-$blockCommentLine",
                    ruleId = "js-unclosed-comment",
                    severity = DiagnosticSeverity.ERROR,
                    line = blockCommentLine,
                    column = 1,
                    endColumn = (lines.getOrNull(blockCommentLine - 1)?.length ?: 1) + 1,
                    message = "Unclosed block comment '/*'.",
                    suggestion = "Add '*/' to close the comment.",
                    fixLabel = "Close comment",
                    isAutoFixable = true,
                )
            )
        }

        while (bracketStack.isNotEmpty()) {
            val open = bracketStack.removeLast()
            val expected = when (open.first) {
                '(' -> ')'
                '{' -> '}'
                else -> ']'
            }
            diagnostics.add(
                CodeDiagnostic(
                    id = "js-unclosed-${open.second}-${open.third}",
                    ruleId = "js-unbalanced-bracket",
                    severity = DiagnosticSeverity.ERROR,
                    line = open.second,
                    column = open.third,
                    endColumn = open.third + 1,
                    message = "Unclosed '${open.first}' — missing matching '$expected'.",
                    suggestion = "Add '$expected' to close the block/expression.",
                    fixLabel = "Add '$expected'",
                    isAutoFixable = true,
                )
            )
        }

        return diagnostics
    }

    private fun fixJavaScript(code: String, changes: MutableList<String>): String {
        val lines = code.split('\n').toMutableList()
        val looseEqRegex = Regex("""(?<![=!<>])==(?!=)|(?<!=)!=(?!=)""")
        val bracketStack = ArrayDeque<Char>()
        var inBlockComment = false

        for (i in lines.indices) {
            var line = lines[i]
            val trimmed = line.trim()
            if (inBlockComment) {
                if (trimmed.contains("*/")) inBlockComment = false
                continue
            }
            if (trimmed.startsWith("/*") && !trimmed.contains("*/")) {
                inBlockComment = true
                continue
            }
            if (trimmed.startsWith("//")) continue

            // Fix JS keyword typos
            for ((typo, fixed) in JS_TYPOS) {
                val regex = Regex("""\b$typo\b""")
                if (regex.containsMatchIn(stripJsCommentsAndStrings(line))) {
                    line = regex.replace(line, fixed)
                    changes.add("Fixed JS typo '$typo' → '$fixed'")
                }
            }

            // Double semicolons
            if (line.contains(";;")) {
                line = line.replace(Regex(";{2,}"), ";")
                changes.add("Removed duplicate semicolon on line ${i + 1}")
            }

            // Loose equality -> strict equality
            if (looseEqRegex.containsMatchIn(stripJsCommentsAndStrings(line))) {
                line = looseEqRegex.replace(line) { m ->
                    if (m.value == "==") "===" else "!=="
                }
                changes.add("Upgraded loose equality to strict equality on line ${i + 1}")
            }

            // Assignment inside if (...)
            val ifAssign = Regex("""\bif\s*\(\s*(\w+)\s*=\s*([^=)][^)]*)\)""")
            if (ifAssign.containsMatchIn(stripJsCommentsAndStrings(line))) {
                line = ifAssign.replace(line) { m -> "if (${m.groupValues[1]} === ${m.groupValues[2]})" }
                changes.add("Changed '=' to '===' inside if condition on line ${i + 1}")
            }

            // Balance quotes on single line
            val unescapedSingle = countUnescapedQuotes(line, '\'')
            val unescapedDouble = countUnescapedQuotes(line, '"')
            if (unescapedSingle % 2 != 0 && unescapedDouble % 2 == 0) {
                line += "'"
                changes.add("Closed string quote on line ${i + 1}")
            } else if (unescapedDouble % 2 != 0 && unescapedSingle % 2 == 0) {
                line += "\""
                changes.add("Closed string quote on line ${i + 1}")
            }

            // Track brackets
            val codeOnly = stripJsCommentsAndStrings(line)
            for (ch in codeOnly) {
                when (ch) {
                    '(', '{', '[' -> bracketStack.addLast(ch)
                    ')', '}', ']' -> {
                        val expected = when (ch) {
                            ')' -> '('
                            '}' -> '{'
                            else -> '['
                        }
                        if (bracketStack.lastOrNull() == expected) {
                            bracketStack.removeLast()
                        }
                    }
                }
            }

            lines[i] = line
        }

        if (inBlockComment) {
            lines.add("*/")
            changes.add("Closed unclosed block comment")
        }
        while (bracketStack.isNotEmpty()) {
            val open = bracketStack.removeLast()
            val close = when (open) {
                '(' -> ')'
                '{' -> '}'
                else -> ']'
            }
            lines.add(close.toString())
            changes.add("Added missing closing '$close'")
        }

        return lines.joinToString("\n")
    }

    // endregion

    // region Python

    private fun analyzePython(code: String): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        val lines = code.split('\n')
        val blockHeaderRegex = Regex("""^\s*(def|class|if|elif|else|for|while|try|except|finally|with)\b.*$""")
        val assignInCondRegex = Regex("""^\s*(if|elif|while)\b.*\b\w+\s*=\s*[^=]+""")
        val py2PrintRegex = Regex("""^(\s*)print\s+(?!\()(['"].*|[a-zA-Z0-9_].*)$""")
        val wordRegex = Regex("""\b([a-zA-Z_][a-zA-Z0-9_]*)\b""")

        val bracketStack = ArrayDeque<Triple<Char, Int, Int>>()
        var expectIndentLine: Int? = null
        var expectIndentCol = 0

        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            val trimmed = line.trim()
            val codeOnly = line.substringBefore('#')
            val codeTrimmed = codeOnly.trim()

            if (line.startsWith("\t") && lines.any { it.startsWith("    ") }) {
                diagnostics.add(
                    CodeDiagnostic(
                        id = "py-tabs-$lineNo",
                        ruleId = "py-mixed-indent",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = 1,
                        endColumn = line.indexOfFirst { it != '\t' && it != ' ' }.coerceAtLeast(1) + 1,
                        message = "Mixed tabs and spaces used for indentation.",
                        suggestion = "Convert leading tabs to 4 spaces (PEP 8).",
                        fixLabel = "Convert to spaces",
                        isAutoFixable = true,
                        replacementLine = line.replace("\t", "    "),
                    )
                )
            }

            if (codeTrimmed.isEmpty()) return@forEachIndexed

            val currentIndent = line.takeWhile { it == ' ' || it == '\t' }.replace("\t", "    ").length

            // Check expected indentation after previous colon line
            if (expectIndentLine != null && currentIndent <= expectIndentCol) {
                val fixedLine = " ".repeat(expectIndentCol + 4) + trimmed
                diagnostics.add(
                    CodeDiagnostic(
                        id = "py-indent-$lineNo",
                        ruleId = "py-missing-indent",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = 1,
                        endColumn = line.length + 1,
                        message = "Expected an indented block after ':' on line $expectIndentLine.",
                        suggestion = "Indent this line by ${expectIndentCol + 4} spaces.",
                        fixLabel = "Indent line",
                        isAutoFixable = true,
                        replacementLine = fixedLine,
                    )
                )
            }
            expectIndentLine = null

            // Keyword typos
            val strippedLine = stripPythonStrings(codeOnly)
            for (wm in wordRegex.findAll(strippedLine)) {
                val word = wm.groupValues[1]
                val fixed = PYTHON_TYPOS[word]
                if (fixed != null) {
                    val col = wm.range.first + 1
                    diagnostics.add(
                        CodeDiagnostic(
                            id = "py-typo-$lineNo-$col-$word",
                            ruleId = "py-keyword-typo",
                            severity = DiagnosticSeverity.ERROR,
                            line = lineNo,
                            column = col,
                            endColumn = col + word.length,
                            message = "Possible typo '$word' — did you mean '$fixed'?",
                            suggestion = "Replace '$word' with '$fixed'.",
                            fixLabel = "Use $fixed",
                            isAutoFixable = true,
                            replacementLine = line.replace(Regex("""\b$word\b"""), fixed),
                        )
                    )
                }
            }

            // Missing colon after control/def/class header
            if (blockHeaderRegex.matches(codeOnly) && !codeTrimmed.endsWith(":") &&
                !codeTrimmed.endsWith("\\") && !codeTrimmed.endsWith(",")
            ) {
                val fixedLine = codeOnly.trimEnd() + ":" +
                    if (line.contains('#')) " #" + line.substringAfter('#') else ""
                diagnostics.add(
                    CodeDiagnostic(
                        id = "py-colon-$lineNo",
                        ruleId = "py-missing-colon",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = codeOnly.trimEnd().length.coerceAtLeast(1),
                        endColumn = codeOnly.trimEnd().length + 1,
                        message = "SyntaxError: expected ':' at the end of block statement.",
                        suggestion = "Append ':' to the end of this line.",
                        fixLabel = "Add ':'",
                        isAutoFixable = true,
                        replacementLine = fixedLine,
                    )
                )
                expectIndentLine = lineNo
                expectIndentCol = currentIndent
            } else if (codeTrimmed.endsWith(":")) {
                expectIndentLine = lineNo
                expectIndentCol = currentIndent
            }

            // Assignment '=' inside if / elif / while condition
            if (assignInCondRegex.containsMatchIn(strippedLine) && !strippedLine.contains("==")) {
                val fixedLine = line.replaceFirst(Regex("""(?<!=)\s*=\s*(?!=)"""), " == ")
                diagnostics.add(
                    CodeDiagnostic(
                        id = "py-eq-$lineNo",
                        ruleId = "py-assign-in-condition",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = strippedLine.indexOf('=').coerceAtLeast(0) + 1,
                        endColumn = strippedLine.indexOf('=').coerceAtLeast(0) + 2,
                        message = "SyntaxError: cannot use '=' assignment inside a condition. Did you mean '=='?",
                        suggestion = "Replace '=' with '==' for comparison.",
                        fixLabel = "Use '=='",
                        isAutoFixable = true,
                        replacementLine = fixedLine,
                    )
                )
            }

            // Python 2 print statement
            py2PrintRegex.matchEntire(codeOnly)?.let { pm ->
                val indent = pm.groupValues[1]
                val args = pm.groupValues[2].trim()
                diagnostics.add(
                    CodeDiagnostic(
                        id = "py-print2-$lineNo",
                        ruleId = "py-print-parens",
                        severity = DiagnosticSeverity.ERROR,
                        line = lineNo,
                        column = indent.length + 1,
                        endColumn = codeOnly.trimEnd().length + 1,
                        message = "Missing parentheses in call to 'print'.",
                        suggestion = "Use Python 3 syntax: print($args).",
                        fixLabel = "Wrap in print()",
                        isAutoFixable = true,
                        replacementLine = "${indent}print($args)",
                    )
                )
            }

            // Trailing semicolon info
            if (codeTrimmed.endsWith(";") && !strippedLine.contains("\"")) {
                diagnostics.add(
                    CodeDiagnostic(
                        id = "py-semi-$lineNo",
                        ruleId = "py-unnecessary-semicolon",
                        severity = DiagnosticSeverity.INFO,
                        line = lineNo,
                        column = codeOnly.lastIndexOf(';') + 1,
                        endColumn = codeOnly.lastIndexOf(';') + 2,
                        message = "Trailing semicolon is unnecessary in Python.",
                        suggestion = "Remove the trailing ';'.",
                        fixLabel = "Remove ';'",
                        isAutoFixable = true,
                        replacementLine = line.replace(Regex(""";\s*$"""), ""),
                    )
                )
            }

            // Unclosed quotes (ignoring triple quotes handled simply)
            if (!codeOnly.contains("\"\"\"") && !codeOnly.contains("'''")) {
                if (countUnescapedQuotes(codeOnly, '\'') % 2 != 0) {
                    diagnostics.add(
                        CodeDiagnostic(
                            id = "py-str-s-$lineNo",
                            ruleId = "py-unclosed-string",
                            severity = DiagnosticSeverity.ERROR,
                            line = lineNo,
                            column = codeOnly.indexOf('\'').coerceAtLeast(0) + 1,
                            endColumn = codeOnly.length + 1,
                            message = "Unterminated string literal (missing ').",
                            suggestion = "Close the string with '''.",
                            fixLabel = "Close string",
                            isAutoFixable = true,
                            replacementLine = "$line'",
                        )
                    )
                } else if (countUnescapedQuotes(codeOnly, '"') % 2 != 0) {
                    diagnostics.add(
                        CodeDiagnostic(
                            id = "py-str-d-$lineNo",
                            ruleId = "py-unclosed-string",
                            severity = DiagnosticSeverity.ERROR,
                            line = lineNo,
                            column = codeOnly.indexOf('"').coerceAtLeast(0) + 1,
                            endColumn = codeOnly.length + 1,
                            message = "Unterminated string literal (missing \").",
                            suggestion = "Close the string with \".",
                            fixLabel = "Close string",
                            isAutoFixable = true,
                            replacementLine = "$line\"",
                        )
                    )
                }
            }

            // Bracket balance
            for ((pos, ch) in strippedLine.withIndex()) {
                when (ch) {
                    '(', '{', '[' -> bracketStack.addLast(Triple(ch, lineNo, pos + 1))
                    ')', '}', ']' -> {
                        val expected = when (ch) {
                            ')' -> '('
                            '}' -> '{'
                            else -> '['
                        }
                        if (bracketStack.isEmpty() || bracketStack.last().first != expected) {
                            diagnostics.add(
                                CodeDiagnostic(
                                    id = "py-bracket-$lineNo-$pos",
                                    ruleId = "py-unbalanced-bracket",
                                    severity = DiagnosticSeverity.ERROR,
                                    line = lineNo,
                                    column = pos + 1,
                                    endColumn = pos + 2,
                                    message = "Unmatched closing '$ch'.",
                                    suggestion = "Remove '$ch' or add its opening '$expected'.",
                                    fixLabel = "Remove '$ch'",
                                    isAutoFixable = true,
                                    replacementLine = line.removeRange(pos, pos + 1),
                                )
                            )
                        } else {
                            bracketStack.removeLast()
                        }
                    }
                }
            }
        }

        while (bracketStack.isNotEmpty()) {
            val open = bracketStack.removeLast()
            val expected = when (open.first) {
                '(' -> ')'
                '{' -> '}'
                else -> ']'
            }
            diagnostics.add(
                CodeDiagnostic(
                    id = "py-unclosed-${open.second}-${open.third}",
                    ruleId = "py-unbalanced-bracket",
                    severity = DiagnosticSeverity.ERROR,
                    line = open.second,
                    column = open.third,
                    endColumn = open.third + 1,
                    message = "SyntaxError: '${open.first}' was never closed.",
                    suggestion = "Add '$expected' to close the expression.",
                    fixLabel = "Add '$expected'",
                    isAutoFixable = true,
                )
            )
        }

        return diagnostics
    }

    private fun fixPython(code: String, changes: MutableList<String>): String {
        val lines = code.split('\n').toMutableList()
        val blockHeaderRegex = Regex("""^\s*(def|class|if|elif|else|for|while|try|except|finally|with)\b.*$""")
        val assignInCondRegex = Regex("""^\s*(if|elif|while)\b.*\b\w+\s*=\s*[^=]+""")
        val py2PrintRegex = Regex("""^(\s*)print\s+(?!\()(['"].*|[a-zA-Z0-9_].*)$""")

        var expectIndent = false
        var expectedParentIndent = 0
        val bracketStack = ArrayDeque<Char>()

        for (i in lines.indices) {
            var line = lines[i]
            if (line.contains('\t')) {
                line = line.replace("\t", "    ")
                changes.add("Converted tabs to 4 spaces on line ${i + 1}")
            }

            val codeOnly = line.substringBefore('#')
            val commentPart = if (line.contains('#')) " #" + line.substringAfter('#') else ""
            val trimmed = codeOnly.trim()
            if (trimmed.isEmpty()) {
                expectIndent = expectIndent
                continue
            }

            // Indentation fix
            val currentIndent = codeOnly.takeWhile { it == ' ' }.length
            if (expectIndent && currentIndent <= expectedParentIndent) {
                line = " ".repeat(expectedParentIndent + 4) + trimmed + commentPart
                changes.add("Fixed missing indentation on line ${i + 1}")
            }
            expectIndent = false

            // Keyword typos
            var updatedCode = line.substringBefore('#')
            val updatedComment = if (line.contains('#')) " #" + line.substringAfter('#') else ""
            for ((typo, fixed) in PYTHON_TYPOS) {
                val regex = Regex("""\b$typo\b""")
                if (regex.containsMatchIn(stripPythonStrings(updatedCode))) {
                    updatedCode = regex.replace(updatedCode, fixed)
                    changes.add("Fixed Python typo '$typo' → '$fixed'")
                }
            }

            // Assignment inside if/elif/while condition
            if (assignInCondRegex.containsMatchIn(stripPythonStrings(updatedCode)) &&
                !stripPythonStrings(updatedCode).contains("==")
            ) {
                updatedCode = updatedCode.replaceFirst(Regex("""(?<!=)\s*=\s*(?!=)"""), " == ")
                changes.add("Changed '=' to '==' in condition on line ${i + 1}")
            }

            // Python 2 print -> Python 3 print()
            val pm = py2PrintRegex.matchEntire(updatedCode)
            if (pm != null) {
                updatedCode = "${pm.groupValues[1]}print(${pm.groupValues[2].trim()})"
                changes.add("Added parentheses to print() on line ${i + 1}")
            }

            // Missing trailing colon
            val trimmedUpdated = updatedCode.trim()
            if (blockHeaderRegex.matches(updatedCode) && !trimmedUpdated.endsWith(":") &&
                !trimmedUpdated.endsWith("\\") && !trimmedUpdated.endsWith(",")
            ) {
                updatedCode = updatedCode.trimEnd() + ":"
                changes.add("Added missing ':' on line ${i + 1}")
            }

            // Trailing semicolon
            if (trimmedUpdated.endsWith(";")) {
                updatedCode = updatedCode.replace(Regex(""";\s*$"""), "")
                changes.add("Removed unnecessary ';' on line ${i + 1}")
            }

            // Close unclosed quotes
            if (!updatedCode.contains("\"\"\"") && !updatedCode.contains("'''")) {
                if (countUnescapedQuotes(updatedCode, '\'') % 2 != 0) {
                    updatedCode += "'"
                    changes.add("Closed string quote on line ${i + 1}")
                } else if (countUnescapedQuotes(updatedCode, '"') % 2 != 0) {
                    updatedCode += "\""
                    changes.add("Closed string quote on line ${i + 1}")
                }
            }

            // Track brackets
            for (ch in stripPythonStrings(updatedCode)) {
                when (ch) {
                    '(', '{', '[' -> bracketStack.addLast(ch)
                    ')', '}', ']' -> {
                        val expected = when (ch) {
                            ')' -> '('
                            '}' -> '{'
                            else -> '['
                        }
                        if (bracketStack.lastOrNull() == expected) {
                            bracketStack.removeLast()
                        }
                    }
                }
            }

            val finalIndent = updatedCode.takeWhile { it == ' ' }.length
            if (updatedCode.trim().endsWith(":")) {
                expectIndent = true
                expectedParentIndent = finalIndent
            }

            lines[i] = updatedCode + updatedComment
        }

        if (bracketStack.isNotEmpty() && lines.isNotEmpty()) {
            val suffix = buildString {
                while (bracketStack.isNotEmpty()) {
                    val open = bracketStack.removeLast()
                    append(
                        when (open) {
                            '(' -> ')'
                            '{' -> '}'
                            else -> ']'
                        }
                    )
                }
            }
            lines[lines.lastIndex] = lines.last() + suffix
            changes.add("Added missing closing bracket(s): $suffix")
        }

        return lines.joinToString("\n")
    }

    // endregion

    // region JSON

    private fun analyzeJson(code: String): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        val lines = code.split('\n')
        val trailingComma = Regex(""",\s*[}\]]""")
        trailingComma.findAll(code).forEach { m ->
            val lineNo = code.substring(0, m.range.first).count { it == '\n' } + 1
            diagnostics.add(
                CodeDiagnostic(
                    id = "json-trailing-$lineNo",
                    ruleId = "json-trailing-comma",
                    severity = DiagnosticSeverity.ERROR,
                    line = lineNo,
                    column = 1,
                    endColumn = (lines.getOrNull(lineNo - 1)?.length ?: 1) + 1,
                    message = "Trailing comma is not allowed in strict JSON.",
                    suggestion = "Remove the comma before '}' or ']'.",
                    fixLabel = "Remove comma",
                    isAutoFixable = true,
                )
            )
        }
        val opens = code.count { it == '{' } - code.count { it == '}' }
        if (opens != 0) {
            diagnostics.add(
                CodeDiagnostic(
                    id = "json-brace",
                    ruleId = "json-unbalanced-brace",
                    severity = DiagnosticSeverity.ERROR,
                    line = lines.size,
                    column = 1,
                    endColumn = (lines.lastOrNull()?.length ?: 1) + 1,
                    message = if (opens > 0) "Missing $opens closing '}'." else "Extra closing '}'.",
                    suggestion = "Balance all curly braces in the JSON object.",
                    fixLabel = "Balance braces",
                    isAutoFixable = opens > 0,
                )
            )
        }
        return diagnostics
    }

    private fun fixJson(code: String, changes: MutableList<String>): String {
        var result = code
        val trailingComma = Regex(""",(\s*[}\]])""")
        if (trailingComma.containsMatchIn(result)) {
            result = trailingComma.replace(result, "$1")
            changes.add("Removed trailing comma(s) from JSON")
        }
        val diff = result.count { it == '{' } - result.count { it == '}' }
        if (diff > 0) {
            result += "\n" + "}".repeat(diff)
            changes.add("Added $diff missing closing brace(s)")
        }
        return result
    }

    // endregion

    // region Helpers

    private fun stripJsCommentsAndStrings(line: String): String {
        val out = StringBuilder(line.length)
        var i = 0
        var inSingle = false
        var inDouble = false
        while (i < line.length) {
            val ch = line[i]
            val next = line.getOrNull(i + 1)
            if (!inSingle && !inDouble && ch == '/' && next == '/') {
                out.append(" ".repeat(line.length - i))
                break
            }
            if (ch == '\\' && (inSingle || inDouble)) {
                out.append("  ")
                i += 2
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                out.append(' ')
            } else if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                out.append(' ')
            } else if (inSingle || inDouble) {
                out.append(' ')
            } else {
                out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private fun stripPythonStrings(line: String): String {
        val out = StringBuilder(line.length)
        var i = 0
        var inSingle = false
        var inDouble = false
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\\' && (inSingle || inDouble)) {
                out.append("  ")
                i += 2
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                out.append(' ')
            } else if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                out.append(' ')
            } else if (inSingle || inDouble) {
                out.append(' ')
            } else {
                out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private fun countUnescapedQuotes(line: String, quote: Char): Int {
        var count = 0
        var i = 0
        val other = if (quote == '\'') '"' else '\''
        var inOther = false
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (ch == other) {
                inOther = !inOther
            } else if (ch == quote && !inOther) {
                count++
            }
            i++
        }
        return count
    }

    // endregion
}
