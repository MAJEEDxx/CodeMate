package com.example

import com.example.analyzer.RealTimeSyntaxAnalyzer
import com.example.data.CodeLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealTimeSyntaxAnalyzerTest {

    @Test
    fun htmlDetectsAndFixesCommonMistakes() {
        val buggy = """
            <html lang="en">
            <body>
              <img src="banner.png">
              <p>Hello world
              <button type=button>Click</button>
            </body>
            </html>
        """.trimIndent()

        val diags = RealTimeSyntaxAnalyzer.analyze(buggy, CodeLanguage.HTML)
        assertTrue("Expected HTML diagnostics", diags.isNotEmpty())

        val fixed = RealTimeSyntaxAnalyzer.applyAllAutoFixes(buggy, CodeLanguage.HTML)
        assertTrue(fixed.fixedCode.startsWith("<!DOCTYPE html>"))
        assertTrue(fixed.fixedCode.contains("alt=\"image\""))
        assertTrue(fixed.fixedCode.contains("type=\"button\""))
        assertTrue(fixed.fixedCode.contains("</p>"))

        val remaining = RealTimeSyntaxAnalyzer.analyze(fixed.fixedCode, CodeLanguage.HTML)
        assertEquals("Expected zero remaining HTML issues, got: $remaining", 0, remaining.size)
    }

    @Test
    fun cssDetectsAndFixesTypoAndMissingSemicolon() {
        val buggy = """
            h1 {
              colr: #38bdf8
              margin: 0
            }
        """.trimIndent()

        val diags = RealTimeSyntaxAnalyzer.analyze(buggy, CodeLanguage.CSS)
        assertTrue(diags.any { it.ruleId == "css-property-typo" })
        assertTrue(diags.any { it.ruleId == "css-missing-semicolon" })

        val fixed = RealTimeSyntaxAnalyzer.applyAllAutoFixes(buggy, CodeLanguage.CSS)
        assertTrue(fixed.fixedCode.contains("color: #38bdf8;"))
        assertTrue(fixed.fixedCode.contains("margin: 0;"))
        assertEquals(0, RealTimeSyntaxAnalyzer.analyze(fixed.fixedCode, CodeLanguage.CSS).size)
    }

    @Test
    fun javascriptDetectsAndFixesTyposAndEquality() {
        val buggy = """
            funtion test(x) {
              if (x == 5) {
                consoel.log("hi");;
              }
            }
        """.trimIndent()

        val diags = RealTimeSyntaxAnalyzer.analyze(buggy, CodeLanguage.JAVASCRIPT)
        assertTrue(diags.any { it.ruleId == "js-keyword-typo" })
        assertTrue(diags.any { it.ruleId == "js-loose-equality" })
        assertTrue(diags.any { it.ruleId == "js-double-semicolon" })

        val fixed = RealTimeSyntaxAnalyzer.applyAllAutoFixes(buggy, CodeLanguage.JAVASCRIPT)
        assertTrue(fixed.fixedCode.contains("function test(x)"))
        assertTrue(fixed.fixedCode.contains("x === 5"))
        assertTrue(fixed.fixedCode.contains("console.log(\"hi\");"))
        assertEquals(0, RealTimeSyntaxAnalyzer.analyze(fixed.fixedCode, CodeLanguage.JAVASCRIPT).size)
    }

    @Test
    fun pythonDetectsAndFixesSyntaxErrors() {
        val buggy = """
            def greet(name)
                if name = "admin":
                    retrun Ture
                print name
        """.trimIndent()

        val diags = RealTimeSyntaxAnalyzer.analyze(buggy, CodeLanguage.PYTHON)
        assertTrue(diags.any { it.ruleId == "py-missing-colon" })
        assertTrue(diags.any { it.ruleId == "py-assign-in-condition" })
        assertTrue(diags.any { it.ruleId == "py-keyword-typo" })
        assertTrue(diags.any { it.ruleId == "py-print-parens" })

        val fixed = RealTimeSyntaxAnalyzer.applyAllAutoFixes(buggy, CodeLanguage.PYTHON)
        assertTrue(fixed.fixedCode.contains("def greet(name):"))
        assertTrue(fixed.fixedCode.contains("if name == \"admin\":"))
        assertTrue(fixed.fixedCode.contains("return True"))
        assertTrue(fixed.fixedCode.contains("print(name)"))
        assertEquals(0, RealTimeSyntaxAnalyzer.analyze(fixed.fixedCode, CodeLanguage.PYTHON).size)
    }
}
