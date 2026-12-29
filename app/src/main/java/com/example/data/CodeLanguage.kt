package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.LangCssColor
import com.example.ui.theme.LangHtmlColor
import com.example.ui.theme.LangJsColor
import com.example.ui.theme.LangJsonColor
import com.example.ui.theme.LangPythonColor
import com.example.ui.theme.LangTextColor

enum class CodeLanguage(
    val displayName: String,
    val shortBadge: String,
    val defaultExtension: String,
    val mimeType: String,
    val badgeColor: Color,
    val supportsWebPreview: Boolean,
    val starterTemplate: String,
) {
    HTML(
        displayName = "HTML",
        shortBadge = "HTML",
        defaultExtension = "html",
        mimeType = "text/html",
        badgeColor = LangHtmlColor,
        supportsWebPreview = true,
        starterTemplate = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>New Page</title>
  <link rel="stylesheet" href="styles.css">
</head>
<body>
  <main class="container">
    <h1>Hello CodeMate</h1>
    <p>Edit this file and watch live syntax checks run as you type.</p>
  </main>
  <script src="app.js"></script>
</body>
</html>
""",
    ),
    CSS(
        displayName = "CSS",
        shortBadge = "CSS",
        defaultExtension = "css",
        mimeType = "text/css",
        badgeColor = LangCssColor,
        supportsWebPreview = true,
        starterTemplate = """* {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}

body {
  font-family: system-ui, sans-serif;
  background: #0f172a;
  color: #f8fafc;
  padding: 24px;
}

.container {
  max-width: 640px;
  margin: 0 auto;
}
""",
    ),
    JAVASCRIPT(
        displayName = "JavaScript",
        shortBadge = "JS",
        defaultExtension = "js",
        mimeType = "application/javascript",
        badgeColor = LangJsColor,
        supportsWebPreview = true,
        starterTemplate = """function greet(name) {
  return `Hello, ${'$'}{name}!`;
}

document.addEventListener("DOMContentLoaded", () => {
  const message = greet("Developer");
  console.log(message);
});
""",
    ),
    PYTHON(
        displayName = "Python",
        shortBadge = "PY",
        defaultExtension = "py",
        mimeType = "text/x-python",
        badgeColor = LangPythonColor,
        supportsWebPreview = false,
        starterTemplate = """def greet(name: str) -> str:
    return f"Hello, {name}!"


if __name__ == "__main__":
    print(greet("CodeMate"))
""",
    ),
    JSON(
        displayName = "JSON",
        shortBadge = "JSON",
        defaultExtension = "json",
        mimeType = "application/json",
        badgeColor = LangJsonColor,
        supportsWebPreview = false,
        starterTemplate = """{
  "name": "codemate-project",
  "version": "1.0.0"
}
""",
    ),
    TEXT(
        displayName = "Plain Text",
        shortBadge = "TXT",
        defaultExtension = "txt",
        mimeType = "text/plain",
        badgeColor = LangTextColor,
        supportsWebPreview = false,
        starterTemplate = "",
    );

    companion object {
        val primaryLanguages: List<CodeLanguage> = listOf(HTML, CSS, JAVASCRIPT, PYTHON)

        fun fromFileName(fileName: String): CodeLanguage {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "html", "htm", "xhtml" -> HTML
                "css", "scss" -> CSS
                "js", "mjs", "cjs", "jsx" -> JAVASCRIPT
                "py", "pyw" -> PYTHON
                "json" -> JSON
                else -> TEXT
            }
        }

        fun isSupportedExtension(fileName: String): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return ext in setOf(
                "html", "htm", "xhtml", "css", "scss",
                "js", "mjs", "cjs", "jsx", "py", "pyw",
                "json", "txt", "md", "svg", "xml",
            )
        }

        fun isImageExtension(fileName: String): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return ext in setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "ico")
        }

        fun imageMimeType(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase()) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "svg" -> "image/svg+xml"
                "bmp" -> "image/bmp"
                "ico" -> "image/x-icon"
                else -> "application/octet-stream"
            }
        }
    }
}
