package com.example.analyzer

import com.example.data.CodeLanguage
import org.json.JSONArray
import org.json.JSONObject

object CodeFormatter {

    fun format(code: String, language: CodeLanguage, tabSize: Int = 2): String {
        val indentUnit = " ".repeat(if (tabSize == 4) 4 else 2)
        return when (language) {
            CodeLanguage.JSON -> formatJson(code, indentUnit)
            CodeLanguage.HTML -> formatHtml(code, indentUnit)
            CodeLanguage.CSS, CodeLanguage.JAVASCRIPT -> formatBraced(code, indentUnit)
            CodeLanguage.PYTHON -> formatPython(code)
            CodeLanguage.TEXT -> code.trimEnd()
        }
    }

    private fun formatJson(code: String, indentUnit: String): String {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return ""
        val spaces = indentUnit.length
        return runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(spaces)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(spaces)
                else -> code
            }
        }.getOrElse { code }
    }

    private fun formatBraced(code: String, indentUnit: String): String {
        val lines = code.replace("\r\n", "\n").split('\n')
        var depth = 0
        val out = StringBuilder()
        lines.forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                if (idx != lines.lastIndex) out.append('\n')
                return@forEachIndexed
            }
            if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")) {
                depth = (depth - 1).coerceAtLeast(0)
            }
            out.append(indentUnit.repeat(depth)).append(trimmed)
            if (idx != lines.lastIndex) out.append('\n')
            val opens = trimmed.count { it == '{' }
            val closes = trimmed.count { it == '}' }
            val delta = opens - closes
            if (trimmed.startsWith("}")) {
                depth = (depth + delta + 1).coerceAtLeast(0)
            } else {
                depth = (depth + delta).coerceAtLeast(0)
            }
        }
        return out.toString()
    }

    private fun formatHtml(code: String, indentUnit: String): String {
        val voidTags = setOf(
            "area", "base", "br", "col", "embed", "hr", "img",
            "input", "link", "meta", "param", "source", "track", "wbr",
        )
        val lines = code.replace("\r\n", "\n").split('\n')
        var depth = 0
        val out = StringBuilder()
        val openTagRegex = Regex("""^<([a-zA-Z][a-zA-Z0-9-]*)\b[^>]*>$""")
        lines.forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                if (idx != lines.lastIndex) out.append('\n')
                return@forEachIndexed
            }
            val isClosing = trimmed.startsWith("</")
            if (isClosing) {
                depth = (depth - 1).coerceAtLeast(0)
            }
            out.append(indentUnit.repeat(depth)).append(trimmed)
            if (idx != lines.lastIndex) out.append('\n')

            val lower = trimmed.lowercase()
            if (!isClosing && !lower.startsWith("<!") && !lower.endsWith("/>")) {
                val match = openTagRegex.find(trimmed)
                if (match != null) {
                    val tag = match.groupValues[1].lowercase()
                    if (tag !in voidTags && !lower.contains("</$tag>")) {
                        depth++
                    }
                }
            }
        }
        return out.toString()
    }

    private fun formatPython(code: String): String {
        return code.replace("\r\n", "\n")
            .split('\n')
            .joinToString("\n") { line ->
                val expanded = line.replace("\t", "    ")
                expanded.trimEnd()
            }
            .trimEnd() + if (code.endsWith("\n")) "\n" else ""
    }

    /**
     * Generates an auto-indented newline insertion string for the given code line prefix.
     */
    fun computeAutoIndent(lineBeforeCursor: String, language: CodeLanguage, tabSize: Int): String {
        val leadingSpaces = lineBeforeCursor.takeWhile { it == ' ' || it == '\t' }
        val trimmed = lineBeforeCursor.trimEnd()
        val step = " ".repeat(if (tabSize == 4) 4 else 2)
        val shouldIncrease = when (language) {
            CodeLanguage.PYTHON -> trimmed.endsWith(":")
            CodeLanguage.HTML -> Regex("""<[a-zA-Z][^/>]*>$""").containsMatchIn(trimmed) &&
                !Regex("""^<(img|br|hr|meta|link|input)\b""", RegexOption.IGNORE_CASE).containsMatchIn(trimmed.trimStart())
            CodeLanguage.CSS, CodeLanguage.JAVASCRIPT, CodeLanguage.JSON ->
                trimmed.endsWith("{") || trimmed.endsWith("[") || trimmed.endsWith("(")
            CodeLanguage.TEXT -> false
        }
        return if (shouldIncrease) leadingSpaces + step else leadingSpaces
    }
}
