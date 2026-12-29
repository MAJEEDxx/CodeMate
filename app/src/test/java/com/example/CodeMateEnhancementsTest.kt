package com.example

import com.example.analyzer.CodeFormatter
import com.example.data.CodeLanguage
import com.example.data.LocalProjectRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeMateEnhancementsTest {

    @Test
    fun shouldSeedStarterWorkspace_neverResurrectsAfterInitialization() {
        assertTrue(
            LocalProjectRepository.shouldSeedStarterWorkspace(
                dirExists = false,
                hasInitializedFlag = false,
                forceReset = false,
            )
        )
        assertTrue(
            LocalProjectRepository.shouldSeedStarterWorkspace(
                dirExists = true,
                hasInitializedFlag = false,
                forceReset = false,
            )
        )
        // Once initialized, deleting all starter files must NOT resurrect them
        assertFalse(
            LocalProjectRepository.shouldSeedStarterWorkspace(
                dirExists = true,
                hasInitializedFlag = true,
                forceReset = false,
            )
        )
        assertFalse(
            LocalProjectRepository.shouldSeedStarterWorkspace(
                dirExists = false,
                hasInitializedFlag = true,
                forceReset = false,
            )
        )
        // Explicit user reset always seeds starter files again
        assertTrue(
            LocalProjectRepository.shouldSeedStarterWorkspace(
                dirExists = true,
                hasInitializedFlag = true,
                forceReset = true,
            )
        )
    }

    @Test
    fun inlineLocalImageRefs_inlinesLocalPathsAndPreservesExternalUrls() {
        val sampleHtml = """
            <div>
              <img src="banner.jpg" alt="Banner">
              <img src="./assets/photo.png" alt="Gallery">
              <img src="https://example.com/remote.jpg" alt="Remote">
              <img src="data:image/png;base64,AAAA" alt="Inline">
              <style>.box { background-image: url('assets/photo.png'); }</style>
            </div>
        """.trimIndent()

        val imageMap = mapOf(
            "banner.jpg" to "data:image/jpeg;base64,BANNER_DATA",
            "assets/photo.png" to "data:image/png;base64,PHOTO_DATA",
        )

        val result = LocalProjectRepository.inlineLocalImageRefs(sampleHtml, imageMap)

        assertTrue(result.contains("src=\"data:image/jpeg;base64,BANNER_DATA\""))
        assertTrue(result.contains("src=\"data:image/png;base64,PHOTO_DATA\""))
        assertTrue(result.contains("url(\"data:image/png;base64,PHOTO_DATA\")"))
        assertTrue(result.contains("src=\"https://example.com/remote.jpg\""))
        assertTrue(result.contains("src=\"data:image/png;base64,AAAA\""))
    }

    @Test
    fun codeFormatter_formatsHtmlCssJsPythonAndComputesAutoIndent() {
        val messyHtml = "<div>\n<p>Hello</p>\n<img src=\"a.png\">\n</div>"
        val formattedHtml = CodeFormatter.format(messyHtml, CodeLanguage.HTML, tabSize = 2)
        assertEquals("<div>\n  <p>Hello</p>\n  <img src=\"a.png\">\n</div>", formattedHtml)

        val messyJs = "function hi() {\nconsole.log(1);\n}"
        val formattedJs = CodeFormatter.format(messyJs, CodeLanguage.JAVASCRIPT, tabSize = 4)
        assertEquals("function hi() {\n    console.log(1);\n}", formattedJs)

        val messyPy = "def add(a, b):\n\treturn a + b   "
        val formattedPy = CodeFormatter.format(messyPy, CodeLanguage.PYTHON, tabSize = 4)
        assertEquals("def add(a, b):\n    return a + b", formattedPy)

        assertEquals("    ", CodeFormatter.computeAutoIndent("def greet():", CodeLanguage.PYTHON, 4))
        assertEquals("  ", CodeFormatter.computeAutoIndent("if (ok) {", CodeLanguage.JAVASCRIPT, 2))
        assertEquals("    ", CodeFormatter.computeAutoIndent("  <div>", CodeLanguage.HTML, 2))
        assertEquals("  ", CodeFormatter.computeAutoIndent("  <img src=\"x.jpg\">", CodeLanguage.HTML, 2))
    }
}
