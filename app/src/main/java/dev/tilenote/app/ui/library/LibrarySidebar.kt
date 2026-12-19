package dev.tilenote.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.theme.AppIcon
import dev.tilenote.app.ui.theme.AppIcons
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Metrics
import dev.tilenote.core.document.model.Notebook
import dev.tilenote.core.document.model.Page

/**
 * Redmi-style library column: clear folder navigation above a roomy searchable note list.
 * Folders are derived from notebook subjects, so the document schema stays untouched.
 */
@Composable
fun LibrarySidebar(
    state: UiState,
    vm: WorkspaceViewModel,
    searchRequest: Int = 0,
    modifier: Modifier = Modifier,
) {
    val query = state.search.trim()
    val subject = state.selectedSubject
    val groups = state.library.notebooks
        .groupBy { it.subject.ifBlank { "Unfiled" } }
        .toList()
        .sortedBy { it.first.lowercase() }
    val notebooks = state.library.notebooks.filter { notebook ->
        (subject == null || notebook.folder == subject) && notebook.matches(query)
    }
    var rename by remember { mutableStateOf<RenameTarget?>(null) }
    var deleting by remember { mutableStateOf<DeleteTarget?>(null) }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(searchRequest) {
        if (searchRequest > 0) runCatching { searchFocus.requestFocus() }
    }

    Column(
        modifier
            .fillMaxHeight()
            .background(Ink.Panel),
    ) {
        SidebarLabel(
            title = "Notes",
            detail = "${state.library.notebooks.size} notebooks, ${state.library.pageCount} pages",
            icon = AppIcons.NewFolder,
            iconDescription = "New notebook",
            onAction = vm::addNotebook,
            accent = Ink.Violet,
        )
        LazyColumn(
            Modifier.weight(0.30f),
            contentPadding = PaddingValues(bottom = 6.dp),
        ) {
            item {
                FolderRow(
                    label = "All notes",
                    count = state.library.notebooks.size,
                    selected = subject == null,
                    onClick = { vm.setSubject(null) },
                )
            }
            groups.forEach { (name, books) ->
                item(key = name) {
                    FolderRow(
                        label = name,
                        count = books.size,
                        selected = subject == name,
                        onClick = { vm.setSubject(name) },
                    )
                }
            }
            if (groups.isEmpty()) {
                item {
                    Text(
                        text = "No notebooks yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Ink.Faint,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = Ink.Hairline)

        SidebarLabel(
            title = "Pages",
            detail = state.notebook?.let { "${it.title} · ${it.pages.size} pages" }
                ?: "${state.library.notebooks.size} notebooks",
            icon = AppIcons.NewPage,
            iconDescription = "New page",
            onAction = vm::addPage,
            accent = Ink.Violet,
            actionEnabled = state.notebook != null,
            topPadding = 12.dp,
        )
        SearchField(
            query = state.search,
            onChange = vm::setSearch,
            modifier = Modifier.focusRequester(searchFocus),
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            notebooks.forEach { notebook ->
                item(key = "nb-${notebook.id}") {
                    NotebookHeader(
                        notebook = notebook,
                        selected = notebook.id == state.notebook?.id,
                        onOpen = { vm.selectNotebook(notebook.id) },
                        onAddPage = { vm.addPage(notebook.id) },
                        onRename = {
                            rename = RenameTarget(notebook.id, null, notebook.title)
                        },
                        onDelete = {
                            deleting = DeleteTarget(notebook.id, null, notebook.title)
                        },
                    )
                }
                val expanded = notebook.id == state.notebook?.id || query.isNotBlank()
                if (expanded) {
                    val pages = if (query.isBlank()) {
                        notebook.pages
                    } else {
                        notebook.pages.filter { it.title.contains(query, ignoreCase = true) }
                    }
                    if (pages.isEmpty()) {
                        item(key = "empty-${notebook.id}") {
                            Text(
                                text = "No pages in this notebook yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Ink.Faint,
                                modifier = Modifier.padding(
                                    start = 40.dp,
                                    end = 16.dp,
                                    top = 6.dp,
                                    bottom = 8.dp,
                                ),
                            )
                        }
                    }
                    pages.forEach { page ->
                        item(key = "page-${page.id}") {
                            val number = notebook.pages.indexOfFirst { it.id == page.id } + 1
                            PageRow(
                                page = page,
                                number = number,
                                selected = page.id == state.page?.id,
                                onOpen = { vm.openPage(notebook.id, page.id) },
                                onSplit = { vm.openInNewPanel(notebook.id, page.id) },
                                onRename = {
                                    rename = RenameTarget(notebook.id, page.id, page.title)
                                },
                                onDelete = {
                                    deleting = DeleteTarget(notebook.id, page.id, page.title)
                                },
                            )
                        }
                    }
                }
            }
            if (notebooks.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 20.dp)) {
                        Text(
                            text = if (query.isBlank() && subject == null) {
                                "No notebooks yet"
                            } else {
                                "Nothing matches “$query”"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink.Text,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = if (query.isBlank() && subject == null) {
                                "Create a notebook, then write on its pages."
                            } else {
                                "Try another folder or search term."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.Muted,
                        )
                        if (query.isBlank() && subject == null) {
                            Spacer(Modifier.height(10.dp))
                            TextButton(onClick = vm::addNotebook) {
                                Text("New notebook", color = Ink.Violet)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Ink.Hairline)
        LocalFooter(state)
    }

    rename?.let { target ->
        RenameDialog(
            target = target,
            isNotebook = target.pageId == null,
            onDismiss = { rename = null },
            onConfirm = { title ->
                if (target.pageId == null) {
                    vm.renameNotebook(target.notebookId, title)
                } else {
                    vm.renamePage(target.notebookId, target.pageId, title)
                }
                rename = null
            },
        )
    }

    deleting?.let { target ->
        val isNotebook = target.pageId == null
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = {
                Text(
                    if (isNotebook) "Delete this notebook?" else "Delete this page?",
                    color = Ink.Text,
                )
            },
            text = {
                Text(
                    if (isNotebook) {
                        "“${target.title}” and all its pages will be removed. This cannot be undone."
                    } else {
                        "“${target.title}” will be removed. This cannot be undone."
                    },
                    color = Ink.Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (target.pageId == null) {
                            vm.deleteNotebook(target.notebookId)
                        } else {
                            vm.deletePage(target.notebookId, target.pageId)
                        }
                        deleting = null
                    },
                ) {
                    Text("Delete", color = Ink.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text("Keep", color = Ink.Muted)
                }
            },
            containerColor = Ink.Panel,
        )
    }
}

@Composable
private fun SidebarLabel(
    title: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconDescription: String,
    onAction: () -> Unit,
    accent: Color,
    actionEnabled: Boolean = true,
    topPadding: androidx.compose.ui.unit.Dp = 14.dp,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = topPadding, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                color = Ink.Muted,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = Ink.Faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onAction,
            enabled = actionEnabled,
            modifier = Modifier
                .size(32.dp)
                .semantics { contentDescription = iconDescription },
        ) {
            AppIcon(
                icon = icon,
                description = null,
                tint = if (actionEnabled) accent else Ink.Faint,
                size = 18.dp,
            )
        }
    }
}

@Composable
private fun FolderRow(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            icon = if (label == "All notes") AppIcons.Notes else AppIcons.Folders,
            description = null,
            tint = if (selected) Ink.Violet else Ink.Muted,
            size = 17.dp,
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) Ink.Text else Ink.Text.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Ink.Violet else Ink.Faint,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions.Default,
        placeholder = {
            Text(
                text = "Search notes",
                style = MaterialTheme.typography.bodySmall,
                color = Ink.Faint,
            )
        },
        leadingIcon = {
            AppIcon(AppIcons.Search, null, Ink.Muted, size = 15.dp)
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }, modifier = Modifier.size(32.dp)) {
                    AppIcon(AppIcons.Close, "Clear search", Ink.Muted, size = 13.dp)
                }
            }
        },
        shape = RoundedCornerShape(9.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Ink.Raised,
            unfocusedContainerColor = Ink.Raised,
            focusedBorderColor = Ink.Violet.copy(alpha = 0.55f),
            unfocusedBorderColor = Ink.Hairline,
            cursorColor = Ink.Violet,
            focusedTextColor = Ink.Text,
            unfocusedTextColor = Ink.Text,
        ),
    )
}

@Composable
private fun NotebookHeader(
    notebook: Notebook,
    selected: Boolean,
    onOpen: () -> Unit,
    onAddPage: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Ink.Raised else Color.Transparent)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 8.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            icon = AppIcons.Layers,
            description = null,
            tint = if (selected) Ink.Violet else Ink.Muted,
            size = 17.dp,
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = notebook.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) Ink.Text else Ink.Text.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${notebook.folder} · ${notebook.pages.size} pages",
                style = MaterialTheme.typography.labelSmall,
                color = Ink.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(
                onClick = { menu = true },
                modifier = Modifier
                    .size(30.dp)
                    .semantics { contentDescription = "Notebook actions" },
            ) {
                AppIcon(AppIcons.More, null, Ink.Faint, size = 16.dp)
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = Ink.Raised,
                border = androidx.compose.foundation.BorderStroke(1.dp, Ink.Hairline),
            ) {
                DropdownMenuItem(
                    text = { Text("Rename notebook", color = Ink.Text) },
                    onClick = { menu = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text("New page", color = Ink.Text) },
                    onClick = { menu = false; onAddPage() },
                )
                DropdownMenuItem(
                    text = { Text("Delete notebook", color = Ink.Danger) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun PageRow(
    page: Page,
    number: Int,
    selected: Boolean,
    onOpen: () -> Unit,
    onSplit: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 21.dp, end = 8.dp, top = 1.dp, bottom = 1.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(role = Role.Button, onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = number.coerceAtLeast(1).toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Ink.Violet else Ink.Faint,
            modifier = Modifier.width(24.dp),
        )
        Text(
            text = page.title,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) Ink.Text else Ink.Text.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onSplit,
            modifier = Modifier
                .size(28.dp)
                .semantics { contentDescription = "Open in a new panel" },
        ) {
            AppIcon(AppIcons.Split, null, Ink.Faint, size = 14.dp)
        }
        Box {
            IconButton(
                onClick = { menu = true },
                modifier = Modifier
                    .size(28.dp)
                    .semantics { contentDescription = "Page actions" },
            ) {
                AppIcon(AppIcons.More, null, Ink.Faint, size = 14.dp)
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = Ink.Raised,
                border = androidx.compose.foundation.BorderStroke(1.dp, Ink.Hairline),
            ) {
                DropdownMenuItem(
                    text = { Text("Rename page", color = Ink.Text) },
                    onClick = { menu = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text("Open in a new panel", color = Ink.Text) },
                    onClick = { menu = false; onSplit() },
                )
                DropdownMenuItem(
                    text = { Text("Delete page", color = Ink.Danger) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun LocalFooter(state: UiState) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (state.saveError == null) Ink.Success else Ink.Danger),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = state.saveError ?: "Local files · no cloud",
            style = MaterialTheme.typography.labelSmall,
            color = if (state.saveError == null) Ink.Muted else Ink.Danger,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (state.notebook != null) {
            Text(
                text = "${state.pageIndex + 1}/${state.notebook?.pages?.size ?: 0}",
                style = MaterialTheme.typography.labelSmall,
                color = Ink.Faint,
            )
        }
    }
}

@Composable
private fun RenameDialog(
    target: RenameTarget,
    isNotebook: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(target) { mutableStateOf(target.current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNotebook) "Rename notebook" else "Rename page", color = Ink.Text) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(80) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink.Text,
                    unfocusedTextColor = Ink.Text,
                    cursorColor = Ink.Violet,
                    focusedBorderColor = Ink.Violet,
                    unfocusedBorderColor = Ink.Hairline,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text("Save", color = Ink.Violet)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Ink.Muted)
            }
        },
        containerColor = Ink.Panel,
    )
}

private data class RenameTarget(
    val notebookId: String,
    val pageId: String?,
    val current: String,
)

private data class DeleteTarget(
    val notebookId: String,
    val pageId: String?,
    val title: String,
)

private val Notebook.folder: String get() = subject.ifBlank { "Unfiled" }

private fun Notebook.matches(query: String): Boolean {
    if (query.isBlank()) return true
    return title.contains(query, ignoreCase = true) ||
        subject.contains(query, ignoreCase = true) ||
        pages.any { it.title.contains(query, ignoreCase = true) }
}
