package com.example

import com.example.data.LocalProjectRepository
import com.example.data.ProjectNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipAndFolderTest {

    @Test
    fun extractZipSafelyExtractsNestedFoldersAndSkipsJunk() {
        val bytes = buildZipBytes(
            mapOf(
                "my-site/index.html" to "<h1>Hello</h1>",
                "my-site/assets/app.js" to "console.log('ok');",
                "__MACOSX/._index.html" to "junk",
                "my-site/.DS_Store" to "junk",
            )
        )
        val tempDir = Files.createTempDirectory("codemate_zip_test").toFile()
        try {
            val extracted = LocalProjectRepository.extractZipSafely(ByteArrayInputStream(bytes), tempDir)
            assertEquals(2, extracted)
            assertTrue(File(tempDir, "my-site/index.html").exists())
            assertTrue(File(tempDir, "my-site/assets/app.js").exists())
            assertFalse(File(tempDir, "__MACOSX/._index.html").exists())
            assertFalse(File(tempDir, "my-site/.DS_Store").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun extractZipSafelyBlocksZipSlipTraversal() {
        val bytes = buildZipBytes(
            mapOf("../../escape.txt" to "bad")
        )
        val tempDir = Files.createTempDirectory("codemate_zip_slip").toFile()
        try {
            LocalProjectRepository.extractZipSafely(ByteArrayInputStream(bytes), tempDir)
            fail("Expected SecurityException for Zip Slip entry")
        } catch (expected: SecurityException) {
            assertTrue(expected.message.orEmpty().contains("unsafe path", ignoreCase = true))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun projectNodeCountsNestedFilesAndFoldersRecursively() {
        val nestedFile = ProjectNode(
            id = "f2",
            name = "util.js",
            relativePath = "src/utils/util.js",
            uriString = "file:///src/utils/util.js",
            parentUriString = "file:///src/utils",
            isDirectory = false,
            isLocalFile = true,
        )
        val utilsDir = ProjectNode(
            id = "d2",
            name = "utils",
            relativePath = "src/utils",
            uriString = "file:///src/utils",
            parentUriString = "file:///src",
            isDirectory = true,
            isLocalFile = true,
            children = listOf(nestedFile),
        )
        val indexFile = ProjectNode(
            id = "f1",
            name = "index.html",
            relativePath = "src/index.html",
            uriString = "file:///src/index.html",
            parentUriString = "file:///src",
            isDirectory = false,
            isLocalFile = true,
        )
        val srcDir = ProjectNode(
            id = "d1",
            name = "src",
            relativePath = "src",
            uriString = "file:///src",
            parentUriString = "file:///",
            isDirectory = true,
            isLocalFile = true,
            children = listOf(utilsDir, indexFile),
        )

        assertEquals(2, srcDir.recursiveFileCount)
        assertEquals(1, srcDir.recursiveFolderCount)
        assertEquals(setOf("d1", "d2", "f1", "f2"), srcDir.collectDescendantIds())
    }

    private fun buildZipBytes(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
