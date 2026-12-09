package dev.tilenote.app.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.core.document.model.Notebook
import dev.tilenote.core.document.model.Page

/**
 * The pages column. A notebook expands to show its pages; the split action opens a page
 * in a new tile without losing the current one.
 */
@Composable
fun PagesPanel(
    state: UiState,
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val query = state.search.trim()
    val subject = state.selectedSubject
    val notebooks = state.library.notebooks.filter { notebook ->
        (subject == null || notebook.folder == subject) && notebook.matches(query)
    }
    var rename by remember { mutableStateOf<RenameTarget?>(null) }

    Column(modifier.fillMaxHeight().background(Ink.Panel)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 18.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Pages",
                    style = MaterialTheme.typography.titleLarge,
                    color = Ink.Text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = state.notebook?.let { "${it.title} · ${it.pages.size} pages" }
                        ?: "${state.library.notebooks.size} notebooks",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlyphButton(
                glyph = Glyph.NOTEBOOK,
                description = "New notebook",
                onClick = vm::addNotebook,
                size = 36.dp,
                tint = Ink.Muted,
            )
            GlyphButton(
                glyph = Glyph.PAGE,
                description = "New page",
                onClick = vm::addPage,
                enabled = state.notebook != null,
                size = 36.dp,
                tint = Ink.Violet,
            )
        }
        SearchField(query = state.search, onChange = vm::setSearch)
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Ink.Hairline)

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 6.dp),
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
                                modifier = Modifier.padding(start = 44.dp, end = 18.dp, top = 8.dp, bottom = 10.dp),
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
                            )
                        }
                    }
                }
            }
            if (notebooks.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                        Text(
                            text = if (query.isBlank() && subject == null) {
                                "No notebooks yet"
                            } else {
                                "Nothing matches “$query”"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink.Text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (query.isBlank() && subject == null) {
                                "Create a notebook, then write on its pages."
                            } else {
                                "Try another folder or search term."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.Muted,
                        )
                        Spacer(Modifier.height(14.dp))
                        if (query.isBlank() && subject == null) {
                            TextButton(onClick = vm::addNotebook) {
                                Text("New notebook", color = Ink.Violet)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Ink.Hairline)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (state.notebook != null) {
                    "Page ${state.pageIndex + 1} of ${state.notebook?.pages?.size ?: 0}"
                } else {
                    "No page open"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Ink.Muted,
            )
            if (state.saveError != null) {
                Text(
                    text = "Save failed",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink.Danger,
                )
            }
        }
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
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions.Default,
        placeholder = {
            Text(
                text = "Search notebooks and pages",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink.Faint,
            )
        },
        leadingIcon = {
            GlyphIcon(Glyph.SEARCH, Ink.Muted, Modifier.size(16.dp))
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }, modifier = Modifier.size(40.dp)) {
                    GlyphIcon(Glyph.CLOSE, Ink.Muted, Modifier.size(14.dp))
                }
            }
        },
        shape = RoundedCornerShape(10.dp),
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
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(if (selected) Ink.Raised else Color.Transparent)
            .clickable(role = Role.Button, onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(if (selected) Ink.Violet else Color.Transparent),
        )
        Spacer(Modifier.width(11.dp))
        GlyphIcon(
            glyph = Glyph.NOTEBOOK,
            tint = if (selected) Ink.Violet else Ink.Muted,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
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
            GlyphButton(
                glyph = Glyph.MORE,
                description = "Notebook actions",
                onClick = { menu = true },
                size = 36.dp,
                tint = Ink.Faint,
            )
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
            }
        }
        Spacer(Modifier.width(4.dp))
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
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(role = Role.Button, onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(if (selected) Ink.Violet else Color.Transparent),
        )
        Text(
            text = number.coerceAtLeast(1).toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Ink.Violet else Ink.Faint,
            modifier = Modifier.width(38.dp).padding(start = 12.dp),
        )
        Text(
            text = page.title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) Ink.Text else Ink.Text.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        GlyphButton(
            glyph = Glyph.SPLIT,
            description = "Open in a new panel",
            onClick = onSplit,
            size = 32.dp,
            tint = Ink.Faint,
        )
        Box {
            GlyphButton(
                glyph = Glyph.MORE,
                description = "Page actions",
                onClick = { menu = true },
                size = 32.dp,
                tint = Ink.Faint,
            )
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
            }
        }
        Spacer(Modifier.width(4.dp))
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

private val Notebook.folder: String get() = subject.ifBlank { "Unfiled" }

private fun Notebook.matches(query: String): Boolean {
    if (query.isBlank()) return true
    return title.contains(query, ignoreCase = true) ||
        subject.contains(query, ignoreCase = true) ||
        pages.any { it.title.contains(query, ignoreCase = true) }
}
