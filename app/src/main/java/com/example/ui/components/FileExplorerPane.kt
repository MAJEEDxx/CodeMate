package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CodeLanguage
import com.example.data.ProjectNode
import com.example.data.RecentFolder
import com.example.data.SavedProject
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun FileExplorerPane(
    folderName: String,
    activeFolderUri: String,
    isStarterWorkspace: Boolean,
    isZipWorkspace: Boolean,
    fileTree: List<ProjectNode>,
    expandedFolderIds: Set<String>,
    recentFolders: List<RecentFolder>,
    savedProjects: List<SavedProject>,
    activeFileId: String?,
    fileErrorCounts: Map<String, Int>,
    searchQuery: String,
    languageFilter: CodeLanguage?,
    isLoading: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onLanguageFilterSelect: (CodeLanguage?) -> Unit,
    onImportFolder: () -> Unit,
    onOpenZip: () -> Unit,
    onExportZip: () -> Unit,
    onOpenSingleFile: () -> Unit,
    onPickImageFromGallery: () -> Unit,
    onClearWorkspace: () -> Unit,
    onCreateNewFile: (CodeLanguage, ProjectNode?) -> Unit,
    onRefresh: () -> Unit,
    onNodeClick: (ProjectNode) -> Unit,
    onRenameNode: (ProjectNode) -> Unit,
    onDeleteNode: (ProjectNode) -> Unit,
    onOpenRecentFolder: (RecentFolder) -> Unit,
    onOpenProject: (SavedProject) -> Unit,
    onNewProjectClick: () -> Unit,
    onDeleteProjectClick: (SavedProject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    val allFiles = remember(fileTree) {
        buildList {
            fun collect(nodes: List<ProjectNode>) {
                for (n in nodes) {
                    if (n.isDirectory) collect(n.children) else add(n)
                }
            }
            collect(fileTree)
        }
    }

    val totalIssues = remember(fileErrorCounts) { fileErrorCounts.values.sum() }
    val cleanFiles = remember(allFiles, fileErrorCounts) {
        allFiles.count { (fileErrorCounts[it.id] ?: 0) == 0 }
    }
    val folderCount = remember(fileTree) { fileTree.sumOf { if (it.isDirectory) 1 + it.recursiveFolderCount else 0 } }

    val isFiltering = searchQuery.isNotBlank() || languageFilter != null
    val displayedNodes = remember(fileTree, expandedFolderIds, searchQuery, languageFilter, allFiles) {
        if (isFiltering) {
            val q = searchQuery.trim().lowercase()
            allFiles.filter { node ->
                val matchesQuery = q.isEmpty() ||
                    node.name.lowercase().contains(q) ||
                    node.relativePath.lowercase().contains(q)
                val matchesLang = languageFilter == null || node.language == languageFilter
                matchesQuery && matchesLang
            }.map { it.copy(depth = 0) }
        } else {
            buildList {
                fun visit(nodes: List<ProjectNode>) {
                    for (node in nodes) {
                        add(node)
                        if (node.isDirectory && node.id in expandedFolderIds) {
                            visit(node.children)
                        }
                    }
                }
                visit(fileTree)
            }
        }
    }

    val folderErrorAggregates = remember(fileTree, fileErrorCounts) {
        val map = mutableMapOf<String, Int>()
        fun aggregate(node: ProjectNode): Int {
            if (!node.isDirectory) return fileErrorCounts[node.id] ?: 0
            val sum = node.children.sumOf { aggregate(it) }
            if (sum > 0) map[node.id] = sum
            return sum
        }
        fileTree.forEach { aggregate(it) }
        map
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Editorial Workspace Hero Dashboard
        item(key = "hero_dashboard") {
            WorkspaceHeroCard(
                folderName = folderName,
                isStarterWorkspace = isStarterWorkspace,
                isZipWorkspace = isZipWorkspace,
                totalFiles = allFiles.size,
                totalFolders = folderCount,
                totalIssues = totalIssues,
                cleanFiles = cleanFiles,
                onImportFolder = onImportFolder,
                onOpenZip = onOpenZip,
                onOpenSingleFile = onOpenSingleFile,
            )
        }

        // Projects shelf: quick view of all saved, ZIP, linked, starter & cloud projects
        item(key = "projects_section") {
            ProjectsSection(
                projects = savedProjects,
                activeFolderUri = activeFolderUri,
                onOpenProject = onOpenProject,
                onNewProjectClick = onNewProjectClick,
                onDeleteProjectClick = onDeleteProjectClick,
            )
        }

        // Quick-Create Templates Strip
        item(key = "quick_create") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "QUICK CREATE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp, top = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CodeLanguage.primaryLanguages.forEach { lang ->
                        Surface(
                            onClick = { onCreateNewFile(lang, null) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp),
                                )
                                .testTag("quick_create_${lang.shortBadge.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(lang.badgeColor)
                                )
                                Text(
                                    text = "+ ${lang.displayName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Explorer Header + Search + Language Filters
        item(key = "explorer_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isZipWorkspace) Icons.Rounded.FolderZip else Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = if (isZipWorkspace) syntax.aiAccent else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folderName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                isZipWorkspace -> "Extracted ZIP archive · ${allFiles.size} files"
                                isStarterWorkspace -> "Built-in starter workspace · ${allFiles.size} files"
                                else -> "Linked local folder · ${allFiles.size} files"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onPickImageFromGallery,
                        modifier = Modifier.testTag("files_pick_image_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Add image from gallery",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (allFiles.isNotEmpty()) {
                        IconButton(
                            onClick = onClearWorkspace,
                            modifier = Modifier.testTag("clear_workspace_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear all files",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onExportZip,
                        modifier = Modifier.testTag("export_zip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = stringResource(R.string.cd_export_zip),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_tree_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh project files",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { onCreateNewFile(CodeLanguage.HTML, null) },
                        modifier = Modifier.testTag("new_file_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_new_file),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Refined Compact Search Field
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search_files),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 8.dp),
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Filter files or folders…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("file_search_input"),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // Language Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterPill(
                        label = "All",
                        selected = languageFilter == null,
                        dotColor = MaterialTheme.colorScheme.primary,
                        onClick = { onLanguageFilterSelect(null) },
                    )
                    CodeLanguage.primaryLanguages.forEach { lang ->
                        FilterPill(
                            label = lang.shortBadge,
                            selected = languageFilter == lang,
                            dotColor = lang.badgeColor,
                            onClick = { onLanguageFilterSelect(lang) },
                        )
                    }
                }
            }
        }

        if (isLoading) {
            item(key = "loading") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Loading workspace…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else if (displayedNodes.isEmpty()) {
            item(key = "empty_tree") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .testTag("files_empty_state_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isFiltering) Icons.Rounded.Search else Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = if (isFiltering) "No matching files" else "No files in '$folderName'",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (isFiltering) {
                                "Try clearing your search or switching the language filter."
                            } else {
                                "Manage your workspace here — create files, link a folder from your phone, or extract a ZIP project."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isFiltering) {
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onImportFolder,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("empty_files_import_folder_button"),
                                ) {
                                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Folder", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenZip,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("empty_files_open_zip_button"),
                                ) {
                                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open ZIP", maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { onCreateNewFile(CodeLanguage.HTML, null) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("empty_files_new_file_button"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_new_file), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onPickImageFromGallery,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("empty_files_gallery_button"),
                                ) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Image", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(displayedNodes, key = { it.id }) { node ->
                ProjectNodeRow(
                    node = node,
                    isExpanded = node.id in expandedFolderIds,
                    isActive = node.id == activeFileId,
                    errorCount = if (node.isDirectory) {
                        folderErrorAggregates[node.id] ?: 0
                    } else {
                        fileErrorCounts[node.id] ?: 0
                    },
                    showRelativeHint = isFiltering,
                    onClick = { onNodeClick(node) },
                    onNewFileInside = { onCreateNewFile(CodeLanguage.HTML, node) },
                    onRename = { onRenameNode(node) },
                    onDelete = { onDeleteNode(node) },
                )
            }
        }
    }
}

@Composable
private fun WorkspaceHeroCard(
    folderName: String,
    isStarterWorkspace: Boolean,
    isZipWorkspace: Boolean,
    totalFiles: Int,
    totalFolders: Int,
    totalIssues: Int,
    cleanFiles: Int,
    onImportFolder: () -> Unit,
    onOpenZip: () -> Unit,
    onOpenSingleFile: () -> Unit,
) {
    val syntax = CodeMateThemeTokens.syntax
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_codemate_hero_1798507263469)
    } else null

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0F17)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_codemate_hero_1798507263469,
                contentDescription = stringResource(R.string.cd_hero_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(214.dp),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x59090C11),
                                Color(0xC9090C11),
                                Color(0xF8090C11),
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x9910141C))
                            .border(1.dp, Color(0x3338BDF8), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = when {
                                isZipWorkspace -> "ZIP WORKSPACE"
                                isStarterWorkspace -> "STARTER SANDBOX"
                                else -> "LOCAL PROJECT"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color(0xFF7DD3FC),
                        )
                    }
                    Text(
                        text = "v2.0",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (isStarterWorkspace) "CodeMate Studio" else folderName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color(0xFFF8FAFC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Folders, ZIP archives, real-time checks & one-click AI fixes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1),
                        maxLines = 2,
                    )
                }

                // Live Telemetry Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x9910141C))
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroStat(value = totalFiles.toString(), label = "FILES", color = Color(0xFFEDF2F7))
                    HeroStat(value = totalFolders.toString(), label = "FOLDERS", color = Color(0xFF7DD3FC))
                    HeroStat(
                        value = totalIssues.toString(),
                        label = "ISSUES",
                        color = if (totalIssues > 0) Color(0xFFFB7185) else Color(0xFF34D399),
                    )
                    HeroStat(value = cleanFiles.toString(), label = "CLEAN", color = syntax.success)
                }

                // Mature 3-action bar: Folder · Open ZIP · Open File
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onImportFolder,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("import_folder_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.action_import_folder), fontSize = 12.sp, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenZip,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF231942),
                            contentColor = Color(0xFFC4B5FD),
                        ),
                        modifier = Modifier
                            .weight(0.95f)
                            .border(1.dp, Color(0x558B5CF6), RoundedCornerShape(24.dp))
                            .testTag("open_zip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.action_open_zip), fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenSingleFile,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("open_single_file_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = stringResource(R.string.action_open_file),
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = color,
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 8.sp,
            letterSpacing = 0.8.sp,
            color = Color(0xFF94A3B8),
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    dotColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) dotColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = if (selected) dotColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(20.dp),
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp,
                color = if (selected) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProjectNodeRow(
    node: ProjectNode,
    isExpanded: Boolean,
    isActive: Boolean,
    errorCount: Int,
    showRelativeHint: Boolean,
    onClick: () -> Unit,
    onNewFileInside: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val bgColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isActive) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (node.depth * 16).dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag(if (node.isDirectory) "folder_row_${node.name}" else "file_row_${node.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (node.isDirectory) {
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_toggle_folder),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        } else if (CodeLanguage.isImageExtension(node.name)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = "Image file",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        } else {
            LanguageBadge(node.language)
        }

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.name,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (isActive || node.isDirectory) FontWeight.SemiBold else FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when {
                node.isDirectory -> {
                    val count = node.recursiveFileCount
                    "$count file${if (count == 1) "" else "s"}" +
                        if (errorCount > 0) " · $errorCount issue${if (errorCount == 1) "" else "s"}" else ""
                }
                showRelativeHint && node.relativePath.contains('/') -> node.relativePath
                errorCount > 0 -> "$errorCount issue${if (errorCount == 1) "" else "s"} detected"
                else -> null
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (errorCount > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (errorCount > 0) {
            ErrorCountDot(count = errorCount, hasError = true)
            Spacer(Modifier.width(4.dp))
        }

        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.testTag(if (node.isDirectory) "folder_menu_${node.name}" else "file_menu_${node.name}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(
                        if (node.isDirectory) R.string.cd_folder_options else R.string.cd_file_options
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                if (node.isDirectory) {
                    DropdownMenuItem(
                        text = { Text("New File Here") },
                        leadingIcon = { Icon(Icons.Rounded.NoteAdd, null) },
                        onClick = {
                            menuOpen = false
                            onNewFileInside()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_rename)) },
                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                    onClick = {
                        menuOpen = false
                        onRename()
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (node.isDirectory) {
                                stringResource(R.string.action_delete_folder)
                            } else {
                                stringResource(R.string.action_delete)
                            },
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}
