package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val TAG = "LocalProjectRepo"
private val IGNORED_DIRS = setOf(
    ".git", "node_modules", "__pycache__", ".venv", "venv", "build", ".gradle", "__MACOSX",
)
private const val MAX_DEPTH = 6
private const val MAX_FILES = 350
private const val MAX_FILE_BYTES = 2_000_000L
private const val MAX_ZIP_ENTRIES = 400
private const val MAX_ZIP_TOTAL_BYTES = 25_000_000L

private const val MAX_INLINE_IMAGE_BYTES = 1_500_000L

data class ZipImportOutcome(
    val displayName: String,
    val rootUriString: String,
    val nodes: List<ProjectNode>,
    val extractedFileCount: Int,
)

data class ImportedImageOutcome(
    val node: ProjectNode,
    val relativePath: String,
    val dataUri: String?,
)

data class SavedProjectOutcome(
    val project: SavedProject,
    val nodes: List<ProjectNode>,
)

class LocalProjectRepository(
    private val context: Context,
    private val preferencesManager: PreferencesManager = PreferencesManager(context),
) {

    private val sandboxDir: File
        get() = File(context.filesDir, "codemate_starter_workspace")

    private val zipProjectsDir: File
        get() = File(context.filesDir, "codemate_zip_projects")

    private val savedProjectsDir: File
        get() = File(context.filesDir, "codemate_saved_projects")

    fun ensureStarterWorkspace(forceReset: Boolean = false): File {
        val dir = sandboxDir
        if (forceReset && dir.exists()) {
            dir.deleteRecursively()
        }
        val shouldSeed = shouldSeedStarterWorkspace(
            dirExists = dir.exists(),
            hasInitializedFlag = preferencesManager.isStarterInitialized(),
            forceReset = forceReset,
        )
        if (!dir.exists()) {
            dir.mkdirs()
        }
        if (shouldSeed) {
            seedStarterFiles(dir)
            preferencesManager.setStarterInitialized(true)
        }
        return dir
    }

    private fun seedStarterFiles(dir: File) {
        File(dir, "index.html").writeText(STARTER_INDEX_HTML)
        File(dir, "styles.css").writeText(STARTER_STYLES_CSS)
        File(dir, "app.js").writeText(STARTER_APP_JS)
        File(dir, "calculator.py").writeText(STARTER_CALCULATOR_PY)
        val utilsDir = File(dir, "helpers")
        utilsDir.mkdirs()
        File(utilsDir, "formatter.js").writeText(STARTER_FORMATTER_JS)
        // Bundle real hero image so <img src="banner.jpg"> renders immediately offline & in preview
        runCatching {
            val targetImg = File(dir, "banner.jpg")
            context.resources.openRawResource(R.drawable.img_codemate_hero_1798507263469).use { input ->
                FileOutputStream(targetImg).use { output -> input.copyTo(output) }
            }
        }.onFailure { err ->
            Log.w(TAG, "Could not seed starter banner.jpg", err)
        }
    }

    fun getStarterWorkspaceUri(): String = Uri.fromFile(ensureStarterWorkspace()).toString()

    suspend fun loadStarterTree(): Pair<String, List<ProjectNode>> = withContext(Dispatchers.IO) {
        val dir = ensureStarterWorkspace()
        val counter = intArrayOf(0)
        val nodes = listLocalDirectory(dir, dir, "", 0, counter)
        "Starter Workspace" to nodes
    }

    suspend fun clearWorkspaceFiles(
        rootUriString: String,
        isLocalWorkspace: Boolean,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var deletedCount = 0
            if (isLocalWorkspace) {
                val rootDir = File(Uri.parse(rootUriString).path ?: error("Invalid workspace path"))
                rootDir.listFiles().orEmpty().forEach { child ->
                    if (child.deleteRecursively()) deletedCount++
                }
                if (rootDir == sandboxDir) {
                    preferencesManager.setStarterInitialized(true)
                }
            } else {
                val (_, nodes) = loadSafTree(Uri.parse(rootUriString)).getOrThrow()
                nodes.forEach { node ->
                    if (runCatching { DocumentsContract.deleteDocument(context.contentResolver, node.uri) }.getOrDefault(false)) {
                        deletedCount++
                    }
                }
            }
            deletedCount
        }
    }

    suspend fun loadLocalWorkspaceTree(
        folderUriString: String,
        fallbackName: String = "Imported ZIP",
    ): Result<Pair<String, List<ProjectNode>>> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(folderUriString)
            val dir = File(uri.path ?: error("Invalid local workspace path"))
            if (!dir.exists() || !dir.isDirectory) {
                error("Workspace folder is no longer available on disk.")
            }
            val counter = intArrayOf(0)
            val nodes = listLocalDirectory(dir, dir, "", 0, counter)
            val displayName = dir.name.substringBeforeLast("__").ifBlank { fallbackName }
            displayName to nodes
        }
    }

    suspend fun createBlankProject(projectName: String): Result<SavedProjectOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = projectName.trim().ifBlank { "Untitled Project" }
            val slug = cleanName.replace(Regex("""[^a-zA-Z0-9._ -]"""), "_").trim().ifBlank { "project" }
            if (!savedProjectsDir.exists()) savedProjectsDir.mkdirs()
            val dir = File(savedProjectsDir, "${slug}__${System.currentTimeMillis()}")
            if (!dir.mkdirs() && !dir.exists()) {
                error("Could not create project folder.")
            }
            val uriStr = Uri.fromFile(dir).toString()
            val counter = intArrayOf(0)
            val nodes = listLocalDirectory(dir, dir, "", 0, counter)
            SavedProjectOutcome(
                project = SavedProject(
                    id = uriStr,
                    name = cleanName,
                    uriString = uriStr,
                    source = ProjectSource.SAVED,
                    fileCount = 0,
                    lastModifiedMs = dir.lastModified(),
                ),
                nodes = nodes,
            )
        }
    }

    suspend fun saveCopyOfCurrentWorkspace(
        projectName: String,
        sourceRootUriString: String,
        isLocalFolder: Boolean,
    ): Result<SavedProjectOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = projectName.trim().ifBlank { "Saved Project" }
            val slug = cleanName.replace(Regex("""[^a-zA-Z0-9._ -]"""), "_").trim().ifBlank { "project" }
            if (!savedProjectsDir.exists()) savedProjectsDir.mkdirs()
            val targetDir = File(savedProjectsDir, "${slug}__${System.currentTimeMillis()}")
            if (!targetDir.mkdirs() && !targetDir.exists()) {
                error("Could not create project snapshot folder.")
            }
            if (isLocalFolder) {
                val srcDir = File(Uri.parse(sourceRootUriString).path ?: error("Invalid source workspace path"))
                if (srcDir.exists() && srcDir.isDirectory) {
                    copyDirRecursively(srcDir, targetDir)
                }
            } else {
                val (_, nodes) = loadSafTree(Uri.parse(sourceRootUriString)).getOrThrow()
                copySafNodesToDir(nodes, targetDir)
            }
            val counter = intArrayOf(0)
            val nodes = listLocalDirectory(targetDir, targetDir, "", 0, counter)
            val fileCount = nodes.sumOf { it.recursiveFileCount }
            val uriStr = Uri.fromFile(targetDir).toString()
            SavedProjectOutcome(
                project = SavedProject(
                    id = uriStr,
                    name = cleanName,
                    uriString = uriStr,
                    source = ProjectSource.SAVED,
                    fileCount = fileCount,
                    lastModifiedMs = System.currentTimeMillis(),
                ),
                nodes = nodes,
            )
        }
    }

    suspend fun listSavedProjects(recentFolders: List<RecentFolder>): List<SavedProject> = withContext(Dispatchers.IO) {
        val result = mutableListOf<SavedProject>()
        val seenUris = mutableSetOf<String>()

        fun addLocalDir(dir: File, source: ProjectSource, explicitName: String? = null) {
            if (!dir.exists() || !dir.isDirectory) return
            val uriStr = Uri.fromFile(dir).toString()
            if (!seenUris.add(uriStr)) return
            val stats = computeDirStats(dir)
            val displayName = explicitName
                ?: dir.name.substringBeforeLast("__").replace('_', ' ').trim().ifBlank { dir.name }
            result.add(
                SavedProject(
                    id = uriStr,
                    name = displayName,
                    uriString = uriStr,
                    source = source,
                    fileCount = stats.first,
                    lastModifiedMs = stats.second,
                )
            )
        }

        // 1. User-created & snapshotted saved projects
        savedProjectsDir.listFiles().orEmpty()
            .filter { it.isDirectory }
            .forEach { addLocalDir(it, ProjectSource.SAVED) }

        // 2. Extracted ZIP archive projects
        zipProjectsDir.listFiles().orEmpty()
            .filter { it.isDirectory }
            .forEach { container ->
                val entries = container.listFiles().orEmpty()
                    .filterNot { it.name in IGNORED_DIRS || it.name == ".DS_Store" }
                val effective = if (entries.size == 1 && entries[0].isDirectory) entries[0] else container
                val displayName = if (effective != container) {
                    effective.name
                } else {
                    container.name.substringBeforeLast("__").replace('_', ' ').trim().ifBlank { container.name }
                }
                addLocalDir(effective, ProjectSource.ZIP, explicitName = displayName)
            }

        // 3. Built-in starter workspace (if it exists and has any files or is initialized)
        if (sandboxDir.exists()) {
            val stats = computeDirStats(sandboxDir)
            if (stats.first > 0) {
                addLocalDir(sandboxDir, ProjectSource.STARTER, explicitName = "Starter Workspace")
            }
        }

        // 4. Linked SAF folders from recents history
        recentFolders
            .filter { it.uriString.startsWith("content://") }
            .forEach { recent ->
                if (seenUris.add(recent.uriString)) {
                    result.add(
                        SavedProject(
                            id = recent.uriString,
                            name = recent.displayName,
                            uriString = recent.uriString,
                            source = ProjectSource.LINKED_FOLDER,
                            fileCount = -1,
                            lastModifiedMs = recent.lastOpenedEpochMs,
                        )
                    )
                }
            }

        result.sortedByDescending { it.lastModifiedMs }
    }

    suspend fun deleteSavedProject(project: SavedProject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (project.source) {
                ProjectSource.SAVED, ProjectSource.ZIP -> {
                    val rawPath = Uri.parse(project.uriString).path ?: error("Invalid project path")
                    val target = File(rawPath).canonicalFile
                    val savedRoot = savedProjectsDir.canonicalFile
                    val zipRoot = zipProjectsDir.canonicalFile
                    val insideSaved = target.path.startsWith(savedRoot.path + File.separator)
                    val insideZip = target.path.startsWith(zipRoot.path + File.separator)
                    if (!insideSaved && !insideZip) {
                        error("Cannot delete directory outside CodeMate projects storage.")
                    }
                    // If this ZIP effectiveRoot sits directly inside its container folder, remove the container too
                    val toDelete = if (insideZip && target.parentFile?.parentFile == zipRoot) {
                        target.parentFile!!
                    } else {
                        target
                    }
                    if (toDelete.exists()) {
                        toDelete.deleteRecursively()
                    }
                    preferencesManager.removeRecentFolder(project.uriString)
                }
                ProjectSource.LINKED_FOLDER -> {
                    preferencesManager.removeRecentFolder(project.uriString)
                }
                ProjectSource.STARTER -> {
                    clearWorkspaceFiles(project.uriString, isLocalWorkspace = true).getOrThrow()
                }
                ProjectSource.CLOUD -> Unit
            }
            Unit
        }
    }

    private fun copyDirRecursively(src: File, dst: File) {
        src.listFiles().orEmpty().forEach { child ->
            if (child.name in IGNORED_DIRS || child.name == ".DS_Store") return@forEach
            val target = File(dst, child.name)
            if (child.isDirectory) {
                target.mkdirs()
                copyDirRecursively(child, target)
            } else if (child.isFile && child.length() <= MAX_FILE_BYTES) {
                runCatching { child.copyTo(target, overwrite = true) }
            }
        }
    }

    private fun copySafNodesToDir(nodes: List<ProjectNode>, dst: File) {
        nodes.forEach { node ->
            val target = File(dst, node.name)
            if (node.isDirectory) {
                target.mkdirs()
                copySafNodesToDir(node.children, target)
            } else {
                runCatching {
                    context.contentResolver.openInputStream(node.uri)?.use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                }
            }
        }
    }

    private fun computeDirStats(dir: File): Pair<Int, Long> {
        var count = 0
        var latest = dir.lastModified()
        fun walk(current: File, depth: Int) {
            if (depth > MAX_DEPTH) return
            current.listFiles().orEmpty().forEach { child ->
                if (child.name in IGNORED_DIRS || child.name == ".DS_Store") return@forEach
                if (child.lastModified() > latest) latest = child.lastModified()
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else {
                    count++
                }
            }
        }
        walk(dir, 0)
        return count to latest
    }

    suspend fun importZipArchive(zipUri: Uri): Result<ZipImportOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDocumentName(zipUri) ?: "project.zip"
            val baseName = rawName.removeSuffix(".zip").removeSuffix(".ZIP")
                .replace(Regex("""[^a-zA-Z0-9._ -]"""), "_")
                .trim()
                .ifBlank { "zip_project" }

            val targetDir = File(zipProjectsDir, "${baseName}__${System.currentTimeMillis()}")
            if (!targetDir.mkdirs() && !targetDir.exists()) {
                error("Could not prepare workspace folder for archive.")
            }

            val inputStream = context.contentResolver.openInputStream(zipUri)
                ?: error("Unable to open selected ZIP archive.")

            val extractedFiles = try {
                inputStream.use { stream ->
                    extractZipSafely(stream, targetDir)
                }
            } catch (e: Exception) {
                targetDir.deleteRecursively()
                throw e
            }

            if (extractedFiles == 0) {
                targetDir.deleteRecursively()
                error("No files found inside '$rawName'.")
            }

            // If archive wraps everything inside a single top-level directory, promote that root.
            val topLevelEntries = targetDir.listFiles().orEmpty()
                .filterNot { it.name in IGNORED_DIRS || it.name == ".DS_Store" }
            val effectiveRoot = if (topLevelEntries.size == 1 && topLevelEntries[0].isDirectory) {
                topLevelEntries[0]
            } else {
                targetDir
            }

            val displayName = if (effectiveRoot != targetDir) {
                effectiveRoot.name
            } else {
                baseName
            }

            val counter = intArrayOf(0)
            val nodes = listLocalDirectory(effectiveRoot, effectiveRoot, "", 0, counter)
            ZipImportOutcome(
                displayName = displayName,
                rootUriString = Uri.fromFile(effectiveRoot).toString(),
                nodes = nodes,
                extractedFileCount = extractedFiles,
            )
        }
    }

    suspend fun exportFolderAsZip(
        rootUriString: String,
        isLocalFolder: Boolean,
        outputUri: Uri,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val outStream = context.contentResolver.openOutputStream(outputUri)
                ?: error("Could not open destination for ZIP export.")
            var count = 0
            outStream.use { rawOut ->
                ZipOutputStream(rawOut).use { zipOut ->
                    if (isLocalFolder) {
                        val rootDir = File(Uri.parse(rootUriString).path ?: error("Invalid workspace path"))
                        count = writeLocalDirToZip(rootDir, rootDir, zipOut)
                    } else {
                        val treeUri = Uri.parse(rootUriString)
                        val (_, nodes) = loadSafTree(treeUri).getOrThrow()
                        count = writeNodesToZip(nodes, zipOut)
                    }
                }
            }
            count
        }
    }

    private fun writeLocalDirToZip(
        rootDir: File,
        currentDir: File,
        zipOut: ZipOutputStream,
    ): Int {
        var written = 0
        currentDir.listFiles().orEmpty().forEach { file ->
            if (file.isDirectory) {
                if (file.name in IGNORED_DIRS || file.name.startsWith(".")) return@forEach
                written += writeLocalDirToZip(rootDir, file, zipOut)
            } else {
                val entryName = file.relativeTo(rootDir).path.replace('\\', '/')
                zipOut.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { it.copyTo(zipOut) }
                zipOut.closeEntry()
                written++
            }
        }
        return written
    }

    private fun writeNodesToZip(
        nodes: List<ProjectNode>,
        zipOut: ZipOutputStream,
    ): Int {
        var written = 0
        for (node in nodes) {
            if (node.isDirectory) {
                written += writeNodesToZip(node.children, zipOut)
            } else {
                val entryName = node.relativePath.replace('\\', '/')
                context.contentResolver.openInputStream(node.uri)?.use { input ->
                    zipOut.putNextEntry(ZipEntry(entryName))
                    input.copyTo(zipOut)
                    zipOut.closeEntry()
                    written++
                }
            }
        }
        return written
    }

    private fun listLocalDirectory(
        rootDir: File,
        dir: File,
        parentRel: String,
        depth: Int,
        counter: IntArray,
    ): List<ProjectNode> {
        if (depth > MAX_DEPTH || counter[0] >= MAX_FILES) return emptyList()
        val children = dir.listFiles().orEmpty()
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })

        return buildList {
            for (file in children) {
                if (counter[0] >= MAX_FILES) break
                val rel = if (parentRel.isEmpty()) file.name else "$parentRel/${file.name}"
                if (file.isDirectory) {
                    if (file.name in IGNORED_DIRS || file.name.startsWith(".")) continue
                    val subChildren = listLocalDirectory(rootDir, file, rel, depth + 1, counter)
                    add(
                        ProjectNode(
                            id = file.absolutePath,
                            name = file.name,
                            relativePath = rel,
                            uriString = Uri.fromFile(file).toString(),
                            parentUriString = Uri.fromFile(dir).toString(),
                            isDirectory = true,
                            isLocalFile = true,
                            children = subChildren,
                            depth = depth,
                        )
                    )
                } else if (CodeLanguage.isSupportedExtension(file.name) || CodeLanguage.isImageExtension(file.name)) {
                    counter[0]++
                    add(
                        ProjectNode(
                            id = file.absolutePath,
                            name = file.name,
                            relativePath = rel,
                            uriString = Uri.fromFile(file).toString(),
                            parentUriString = Uri.fromFile(dir).toString(),
                            isDirectory = false,
                            isLocalFile = true,
                            language = CodeLanguage.fromFileName(file.name),
                            sizeBytes = file.length(),
                            depth = depth,
                        )
                    )
                }
            }
        }
    }

    fun persistTreePermission(treeUri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to persist full RW permission, trying read-only", e)
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    suspend fun loadSafTree(treeUri: Uri): Result<Pair<String, List<ProjectNode>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val folderName = queryDocumentName(
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
                ) ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Project Folder"

                val counter = intArrayOf(0)
                val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
                val children = querySafChildren(treeUri, rootDocId, rootDocUri.toString(), "", 0, counter)
                folderName to children
            }
        }

    private fun querySafChildren(
        treeUri: Uri,
        parentDocId: String,
        parentDocUriString: String,
        parentRel: String,
        depth: Int,
        counter: IntArray,
    ): List<ProjectNode> {
        if (depth > MAX_DEPTH || counter[0] >= MAX_FILES) return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )

        val dirs = mutableListOf<ProjectNode>()
        val files = mutableListOf<ProjectNode>()

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

            while (cursor.moveToNext() && counter[0] < MAX_FILES) {
                val docId = cursor.getString(idIdx) ?: continue
                val name = cursor.getString(nameIdx) ?: continue
                val mime = cursor.getString(mimeIdx) ?: ""
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val rel = if (parentRel.isEmpty()) name else "$parentRel/$name"

                if (isDir) {
                    if (name in IGNORED_DIRS || name.startsWith(".")) continue
                    val subChildren = querySafChildren(
                        treeUri = treeUri,
                        parentDocId = docId,
                        parentDocUriString = docUri.toString(),
                        parentRel = rel,
                        depth = depth + 1,
                        counter = counter,
                    )
                    dirs.add(
                        ProjectNode(
                            id = docUri.toString(),
                            name = name,
                            relativePath = rel,
                            uriString = docUri.toString(),
                            parentUriString = parentDocUriString,
                            isDirectory = true,
                            isLocalFile = false,
                            children = subChildren,
                            depth = depth,
                        )
                    )
                } else if (CodeLanguage.isSupportedExtension(name) || CodeLanguage.isImageExtension(name)) {
                    counter[0]++
                    files.add(
                        ProjectNode(
                            id = docUri.toString(),
                            name = name,
                            relativePath = rel,
                            uriString = docUri.toString(),
                            parentUriString = parentDocUriString,
                            isDirectory = false,
                            isLocalFile = false,
                            language = CodeLanguage.fromFileName(name),
                            sizeBytes = size,
                            depth = depth,
                        )
                    )
                }
            }
        }

        return dirs.sortedBy { it.name.lowercase() } + files.sortedBy { it.name.lowercase() }
    }

    suspend fun readFileContent(uriString: String, isLocalFile: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                if (isLocalFile) {
                    val file = File(uri.path ?: error("Invalid local file path"))
                    if (file.length() > MAX_FILE_BYTES) {
                        error("File exceeds 2 MB editing limit.")
                    }
                    file.readText(Charsets.UTF_8)
                } else {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        val text = reader.readText()
                        if (text.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
                            error("File exceeds 2 MB editing limit.")
                        }
                        text
                    } ?: error("Could not open file for reading.")
                }
            }
        }

    suspend fun writeFileContent(
        uriString: String,
        isLocalFile: Boolean,
        content: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (isLocalFile) {
                val file = File(uri.path ?: error("Invalid local file path"))
                file.writeText(content, Charsets.UTF_8)
            } else {
                val stream = runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")
                }.getOrNull() ?: context.contentResolver.openOutputStream(uri, "w")
                stream?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    writer.write(content)
                    writer.flush()
                } ?: error("Unable to save changes. Folder may be read-only.")
            }
        }
    }

    suspend fun createFile(
        parentUriString: String,
        workspaceRootUriString: String,
        isLocalParent: Boolean,
        fileName: String,
        language: CodeLanguage,
        initialContent: String = language.starterTemplate,
    ): Result<ProjectNode> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedName = ensureExtension(fileName.trim(), language)
            if (isLocalParent) {
                val parentDir = File(Uri.parse(parentUriString).path ?: error("Invalid folder path"))
                val rootDir = File(Uri.parse(workspaceRootUriString).path ?: parentDir.path)
                if (!parentDir.exists()) parentDir.mkdirs()
                val newFile = File(parentDir, normalizedName)
                if (newFile.exists()) error("A file named '$normalizedName' already exists.")
                newFile.writeText(initialContent, Charsets.UTF_8)
                val rel = newFile.relativeToOrSelf(rootDir).path
                ProjectNode(
                    id = newFile.absolutePath,
                    name = newFile.name,
                    relativePath = rel,
                    uriString = Uri.fromFile(newFile).toString(),
                    parentUriString = parentUriString,
                    isDirectory = false,
                    isLocalFile = true,
                    language = CodeLanguage.fromFileName(newFile.name),
                    sizeBytes = newFile.length(),
                )
            } else {
                val parentDocUri = Uri.parse(parentUriString)
                val newDocUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    language.mimeType,
                    normalizedName,
                ) ?: error("Could not create '$normalizedName' in the selected folder.")
                if (initialContent.isNotEmpty()) {
                    writeFileContent(newDocUri.toString(), isLocalFile = false, content = initialContent)
                        .getOrThrow()
                }
                ProjectNode(
                    id = newDocUri.toString(),
                    name = normalizedName,
                    relativePath = normalizedName,
                    uriString = newDocUri.toString(),
                    parentUriString = parentUriString,
                    isDirectory = false,
                    isLocalFile = false,
                    language = CodeLanguage.fromFileName(normalizedName),
                    sizeBytes = initialContent.length.toLong(),
                )
            }
        }
    }

    suspend fun renameFile(
        node: ProjectNode,
        workspaceRootUriString: String,
        newName: String,
    ): Result<ProjectNode> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = newName.trim()
            if (trimmed.isEmpty()) error("Name cannot be empty.")
            if (node.isLocalFile) {
                val oldFile = File(node.uri.path ?: error("Invalid path"))
                val rootDir = File(Uri.parse(workspaceRootUriString).path ?: oldFile.parentFile?.path.orEmpty())
                val targetFile = File(oldFile.parentFile, trimmed)
                if (targetFile.exists()) error("An item named '$trimmed' already exists.")
                if (!oldFile.renameTo(targetFile)) error("Rename failed.")
                node.copy(
                    id = targetFile.absolutePath,
                    name = targetFile.name,
                    relativePath = targetFile.relativeToOrSelf(rootDir).path,
                    uriString = Uri.fromFile(targetFile).toString(),
                    language = CodeLanguage.fromFileName(targetFile.name),
                )
            } else {
                val renamedUri = DocumentsContract.renameDocument(
                    context.contentResolver,
                    node.uri,
                    trimmed,
                ) ?: error("Unable to rename item.")
                val parentRel = node.relativePath.substringBeforeLast('/', "")
                val newRel = if (parentRel.isEmpty()) trimmed else "$parentRel/$trimmed"
                node.copy(
                    id = renamedUri.toString(),
                    name = trimmed,
                    relativePath = newRel,
                    uriString = renamedUri.toString(),
                    language = CodeLanguage.fromFileName(trimmed),
                )
            }
        }
    }

    suspend fun deleteNode(node: ProjectNode): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (node.isLocalFile) {
                val file = File(node.uri.path ?: error("Invalid local path"))
                if (file.exists() && !file.deleteRecursively()) {
                    error("Unable to delete '${node.name}'.")
                }
            } else {
                val deleted = DocumentsContract.deleteDocument(context.contentResolver, node.uri)
                if (!deleted) error("Unable to delete '${node.name}'.")
            }
        }
    }

    suspend fun importStandaloneFile(uri: Uri): Result<ProjectNode> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDocumentName(uri) ?: "imported.txt"
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            ProjectNode(
                id = uri.toString(),
                name = displayName,
                relativePath = displayName,
                uriString = uri.toString(),
                parentUriString = null,
                isDirectory = false,
                isLocalFile = false,
                language = CodeLanguage.fromFileName(displayName),
            )
        }
    }

    suspend fun importImageFromGallery(
        photoUri: Uri,
        workspaceRootUriString: String,
        isLocalWorkspace: Boolean,
    ): Result<ImportedImageOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDocumentName(photoUri) ?: "image_${System.currentTimeMillis()}.jpg"
            val guessedExt = run {
                val existingExt = rawName.substringAfterLast('.', "").lowercase()
                if (existingExt in setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")) {
                    existingExt
                } else {
                    when (context.contentResolver.getType(photoUri)?.lowercase()) {
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        "image/gif" -> "gif"
                        "image/bmp" -> "bmp"
                        else -> "jpg"
                    }
                }
            }
            val safeBase = rawName.substringBeforeLast('.')
                .replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
                .trim('_')
                .ifBlank { "gallery_photo" }
                .take(32)
            val fileName = "${safeBase}_${System.currentTimeMillis() % 10000}.$guessedExt"

            val bytes = context.contentResolver.openInputStream(photoUri)?.use { it.readBytes() }
                ?: error("Unable to read selected photo.")
            if (bytes.size > 8_000_000) {
                error("Selected image is larger than 8 MB. Please pick a smaller image.")
            }

            val dataUri = if (bytes.size <= MAX_INLINE_IMAGE_BYTES) {
                val mime = CodeLanguage.imageMimeType(fileName)
                "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
            } else {
                null
            }

            if (isLocalWorkspace) {
                val rootDir = File(Uri.parse(workspaceRootUriString).path ?: error("Invalid workspace folder"))
                val assetsDir = File(rootDir, "assets")
                if (!assetsDir.exists()) assetsDir.mkdirs()
                val outFile = File(assetsDir, fileName)
                outFile.writeBytes(bytes)
                val rel = "assets/$fileName"
                ImportedImageOutcome(
                    node = ProjectNode(
                        id = outFile.absolutePath,
                        name = fileName,
                        relativePath = rel,
                        uriString = Uri.fromFile(outFile).toString(),
                        parentUriString = Uri.fromFile(assetsDir).toString(),
                        isDirectory = false,
                        isLocalFile = true,
                        language = CodeLanguage.TEXT,
                        sizeBytes = outFile.length(),
                        depth = 1,
                    ),
                    relativePath = rel,
                    dataUri = dataUri,
                )
            } else {
                val rootDocUri = Uri.parse(getRootDocumentUriString(workspaceRootUriString, isLocal = false))
                val mime = CodeLanguage.imageMimeType(fileName)
                val targetUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    rootDocUri,
                    mime,
                    fileName,
                ) ?: error("Could not save image into the selected folder.")
                context.contentResolver.openOutputStream(targetUri, "w")?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Folder does not allow writing image files.")
                ImportedImageOutcome(
                    node = ProjectNode(
                        id = targetUri.toString(),
                        name = fileName,
                        relativePath = fileName,
                        uriString = targetUri.toString(),
                        parentUriString = rootDocUri.toString(),
                        isDirectory = false,
                        isLocalFile = false,
                        language = CodeLanguage.TEXT,
                        sizeBytes = bytes.size.toLong(),
                        depth = 0,
                    ),
                    relativePath = fileName,
                    dataUri = dataUri,
                )
            }
        }
    }

    suspend fun readImageAsDataUri(uriString: String, isLocalFile: Boolean, fileName: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val bytes = if (isLocalFile) {
                    val file = File(uri.path ?: return@runCatching null)
                    if (!file.exists() || file.length() > MAX_INLINE_IMAGE_BYTES) return@runCatching null
                    file.readBytes()
                } else {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val data = input.readBytes()
                        if (data.size > MAX_INLINE_IMAGE_BYTES) return@runCatching null
                        data
                    } ?: return@runCatching null
                }
                val mime = CodeLanguage.imageMimeType(fileName)
                "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
            }.getOrNull()
        }

    fun getRootDocumentUriString(treeUriString: String, isLocal: Boolean): String {
        return if (isLocal) {
            treeUriString
        } else {
            val treeUri = Uri.parse(treeUriString)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId).toString()
        }
    }

    private fun queryDocumentName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private fun ensureExtension(name: String, language: CodeLanguage): String {
        if (name.contains('.')) return name
        return "$name.${language.defaultExtension}"
    }

    companion object {
        /**
         * Safely extracts a ZIP InputStream into [destinationDir], blocking Zip Slip path traversal
         * and bounding total entries and extracted size.
         */
        internal fun extractZipSafely(inputStream: InputStream, destinationDir: File): Int {
            val canonicalRoot = destinationDir.canonicalPath + File.separator
            var entriesProcessed = 0
            var totalBytes = 0L
            var filesExtracted = 0
            val buffer = ByteArray(8192)

            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entriesProcessed++
                    if (entriesProcessed > MAX_ZIP_ENTRIES) {
                        throw IllegalArgumentException("ZIP archive exceeds $MAX_ZIP_ENTRIES entries limit.")
                    }

                    val normalizedEntryName = entry.name.replace('\\', '/').trimStart('/')
                    if (normalizedEntryName.isEmpty() ||
                        normalizedEntryName.startsWith("__MACOSX/") ||
                        normalizedEntryName.contains("/__MACOSX/") ||
                        normalizedEntryName.endsWith(".DS_Store")
                    ) {
                        zis.closeEntry()
                        continue
                    }

                    val segments = normalizedEntryName.split('/')
                    if (segments.any { it in setOf(".git", "node_modules", "__pycache__") }) {
                        zis.closeEntry()
                        continue
                    }

                    val outFile = File(destinationDir, normalizedEntryName)
                    val canonicalOut = outFile.canonicalPath
                    if (!canonicalOut.startsWith(canonicalRoot) && canonicalOut != destinationDir.canonicalPath) {
                        throw SecurityException("Blocked unsafe path in ZIP archive: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        var entryBytes = 0L
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                entryBytes += read
                                totalBytes += read
                                if (entryBytes > MAX_FILE_BYTES) {
                                    throw IllegalArgumentException("A file in the ZIP exceeds the 2 MB limit.")
                                }
                                if (totalBytes > MAX_ZIP_TOTAL_BYTES) {
                                    throw IllegalArgumentException("ZIP archive exceeds the 25 MB safety limit.")
                                }
                                fos.write(buffer, 0, read)
                            }
                        }
                        filesExtracted++
                    }
                    zis.closeEntry()
                }
            }
            return filesExtracted
        }

        internal fun shouldSeedStarterWorkspace(
            dirExists: Boolean,
            hasInitializedFlag: Boolean,
            forceReset: Boolean,
        ): Boolean = forceReset || (!hasInitializedFlag) || (!dirExists && !hasInitializedFlag)

        internal fun inlineLocalImageRefs(
            source: String,
            imageDataUrisByPath: Map<String, String>,
        ): String {
            if (imageDataUrisByPath.isEmpty()) return source
            val normalizedMap = buildMap {
                imageDataUrisByPath.forEach { (k, v) ->
                    val clean = k.replace('\\', '/').trimStart('/', '.').lowercase()
                    put(clean, v)
                    val baseName = clean.substringAfterLast('/')
                    if (baseName.isNotEmpty() && !containsKey(baseName)) {
                        put(baseName, v)
                    }
                }
            }
            fun resolve(rawRef: String): String? {
                val trimmed = rawRef.trim()
                if (trimmed.startsWith("http://", true) ||
                    trimmed.startsWith("https://", true) ||
                    trimmed.startsWith("data:", true) ||
                    trimmed.startsWith("content://", true) ||
                    trimmed.startsWith("file://", true)
                ) {
                    return null
                }
                val noQuery = trimmed.substringBefore('?').substringBefore('#')
                val clean = noQuery.replace('\\', '/').removePrefix("./").trimStart('/').lowercase()
                return normalizedMap[clean] ?: normalizedMap[clean.substringAfterLast('/')]
            }

            // Replace HTML src="..." and src='...'
            val afterSrc = Regex("""(src\s*=\s*)(["'])([^"']+)\2""", RegexOption.IGNORE_CASE)
                .replace(source) { match ->
                    val prefix = match.groupValues[1]
                    val quote = match.groupValues[2]
                    val ref = match.groupValues[3]
                    val dataUri = resolve(ref)
                    if (dataUri != null) "$prefix$quote$dataUri$quote" else match.value
                }

            // Replace CSS url(...)
            return Regex("""url\(\s*(["']?)([^"')]+)\1\s*\)""", RegexOption.IGNORE_CASE)
                .replace(afterSrc) { match ->
                    val ref = match.groupValues[2]
                    val dataUri = resolve(ref)
                    if (dataUri != null) "url(\"$dataUri\")" else match.value
                }
        }

        private val STARTER_INDEX_HTML = """
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>CodeMate Task Board</title>
  <link rel="stylesheet" href="styles.css">
</head>
<body>
  <main class="card">
    <img src="banner.jpg" alt="CodeMate workspace hero banner" class="hero">
    <h1>Welcome to CodeMate</h1>
    <p>Real-time HTML, CSS, JS, and Python checking is active.
    <button id="countBtn" type=button>Count: <span id="count">0</span></button>
    <p id="status"></p>
  </main>
  <script src="app.js"></script>
</body>
</html>
""".trimStart()

        private val STARTER_STYLES_CSS = """
body {
  font-family: system-ui, -apple-system, sans-serif;
  background: linear-gradient(135deg, #090c11, #13213c);
  color: #e6edf3;
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0;
  padding: 20px;
}

.card {
  background: rgba(20, 26, 36, 0.94);
  border: 1px solid #283347;
  border-radius: 18px;
  padding: 24px;
  max-width: 420px;
  width: 100%
  text-align: center;
}

.hero {
  width: 100%;
  max-height: 180px;
  object-fit: cover;
  border-radius: 12px;
  display: block;
  margin-bottom: 16px;
}

h1 {
  colr: #38bdf8;
  margin-bottom: 12px;
}

button {
  background: #38bdf8;
  color: #041c2c;
  border: none;
  border-radius: 10px;
  padding: 12px 20px;
  font-weight: 700;
  cursor: pointer;
  margin-top: 16px
}
""".trimStart()

        private val STARTER_APP_JS = """
const button = document.getElementById("countBtn");
const countEl = document.getElementById("count");
const statusEl = document.getElementById("status");

let clicks = 0;

funtion updateStatus(total) {
  if (total == 5) {
    statusEl.textContent = "Nice streak! Keep coding!";
  } else {
    statusEl.textContent = "Clicked " + total + " times";
  }
}

button.addEventListener("click", () => {
  clicks = clicks + 1;;
  countEl.textContent = clicks;
  updateStatus(clicks);
  consoel.log("Current count:", clicks);
});
""".trimStart()

        private val STARTER_FORMATTER_JS = """
export function formatLabel(name) {
  if (!name) return "Untitled";
  return name.trim().toUpperCase();
}
""".trimStart()

        private val STARTER_CALCULATOR_PY = """
def calculate_average(numbers)
    if len(numbers) = 0:
        retrun 0
    total = sum(numbers)
    return total / len(numbers)


scores = [88, 92, 79, 95, 86]
avg = calculate_average(scores)
print "Average score:", avg
is_passing = Ture
if is_passing
    print("Status: Passed")
""".trimStart()
    }
}
