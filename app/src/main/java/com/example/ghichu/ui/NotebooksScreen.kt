package com.example.ghichu.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ghichu.*
import com.example.ghichu.R

@Composable
fun NotebooksScreen(vm: NotesViewModel) {
    val list by vm.notebooks.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<Notebook?>(null) }
    var showAppearance by remember { mutableStateOf(false) }
    val themeIndex by vm.themeIndex.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    if (showAppearance) {
        AppearanceDialog(themeIndex, themeMode, vm::setTheme, vm::setThemeMode) { showAppearance = false }
    }
    var deleteTarget by remember { mutableStateOf<Notebook?>(null) }
    val searchQuery by vm.globalQuery.collectAsStateWithLifecycle()
    val hits by vm.searchResults.collectAsStateWithLifecycle()
    val searching = searchQuery.isNotBlank()
    val snackbar = remember { SnackbarHostState() }
    val msg by vm.message.collectAsStateWithLifecycle()
    val msgText = msg?.let { stringResource(it) }
    LaunchedEffect(msgText) { if (msgText != null) { snackbar.showSnackbar(msgText); vm.message.value = null } }
    var pendingExport by remember { mutableStateOf<ExportRequest?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val req = pendingExport
        pendingExport = null
        if (uri != null && req != null) vm.exportPdf(uri, req)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp, 8.dp, 8.dp, 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.notebooks_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
                )
                IconButton({ showAppearance = true }) { Text("🎨", style = MaterialTheme.typography.titleLarge) }
                IconButton({ vm.showBackup.value = true }) {
                    Icon(Icons.Default.Settings, stringResource(R.string.backup_title))
                }
            }
            OutlinedTextField(
                value = searchQuery, onValueChange = vm::setGlobalQuery,
                modifier = Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp),
                placeholder = { Text(stringResource(R.string.search_all_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) IconButton({ vm.setGlobalQuery("") }) {
                        Icon(Icons.Default.Close, stringResource(R.string.clear))
                    }
                },
                singleLine = true
            )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.new_notebook)) }
            )
        }
    ) { pad ->
        if (searching) {
            SearchResults(hits, searchQuery, pad, onOpen = vm::openFromSearch)
        } else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) {
                Text(stringResource(R.string.empty_notebooks), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                GridCells.Fixed(2), Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(list, key = { it.notebook.id }) { info ->
                    NotebookCard(
                        info,
                        onOpen = { vm.openNotebook(info.notebook) },
                        onEdit = { editTarget = info.notebook },
                        onDelete = { vm.requireAccess(info.notebook) { deleteTarget = info.notebook } },
                        onToggleLock = { vm.toggleLock(info.notebook) },
                        onExport = {
                            vm.requireAccess(info.notebook) {
                                pendingExport = ExportRequest(null, info.notebook.id)
                                exportLauncher.launch(exportFileName(info.notebook.name) + ".pdf")
                            }
                        }
                    )
                }
            }
        }
    }

    if (creating || editTarget != null) {
        val initial = editTarget
        NotebookDialog(
            initial = initial,
            onDismiss = { creating = false; editTarget = null },
            onSave = { name, color, paper ->
                vm.saveNotebook(
                    initial?.copy(name = name, color = color, paper = paper)
                        ?: Notebook(name = name, color = color, paper = paper)
                )
                creating = false; editTarget = null
            }
        )
    }
    deleteTarget?.let { nb ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_notebook_title)) },
            text = { Text(stringResource(R.string.delete_notebook_msg, nb.name)) },
            confirmButton = {
                TextButton({ vm.deleteNotebook(nb); deleteTarget = null }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ deleteTarget = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun NotebookCard(
    info: NotebookInfo, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onExport: () -> Unit,
    onToggleLock: () -> Unit
) {
    val nb = info.notebook
    val cover = noteColor(nb.color, MaterialTheme.colorScheme.primaryContainer)
    var menu by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().aspectRatio(0.8f).clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = cover)
    ) {
        Row(Modifier.fillMaxSize()) {
            // gáy sổ
            Box(Modifier.fillMaxHeight().width(10.dp).background(Color.Black.copy(alpha = 0.15f)))
            Column(Modifier.weight(1f).padding(12.dp, 12.dp, 4.dp, 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        nb.name, Modifier.weight(1f).padding(top = 4.dp),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 4, overflow = TextOverflow.Ellipsis
                    )
                    Box {
                        IconButton({ menu = true }, Modifier.size(32.dp)) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.more))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.edit_notebook)) },
                                onClick = { menu = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(if (nb.locked) R.string.unlock_notebook else R.string.lock_notebook)) },
                                onClick = { menu = false; onToggleLock() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_pdf)) },
                                onClick = { menu = false; onExport() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.delete)) },
                                onClick = { menu = false; onDelete() }
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (nb.locked) {
                        Icon(Icons.Default.Lock, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        pluralStringResource(R.plurals.page_count, info.pageCount, info.pageCount),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun NotebookDialog(initial: Notebook?, onDismiss: () -> Unit, onSave: (String, Int, Int) -> Unit) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var color by remember(initial) { mutableIntStateOf(initial?.color ?: 0) }
    var paper by remember(initial) { mutableIntStateOf(initial?.paper ?: 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.new_notebook else R.string.edit_notebook)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40).replace("\n", "") },
                    singleLine = true, label = { Text(stringResource(R.string.notebook_name)) },
                    modifier = Modifier.fillMaxWidth()
                )
                ColorRow(color) { color = it }
                Text(stringResource(R.string.notebook_paper), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PAPER_NAMES.forEachIndexed { i, res ->
                        FilterChip(selected = paper == i, onClick = { paper = i }, label = { Text(stringResource(res)) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onSave(name.trim(), color, paper) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Kết quả tìm kiếm trong tất cả các sổ: tên sổ, tiêu đề và đoạn trích có tô chỗ khớp. */
@Composable
private fun SearchResults(hits: List<SearchHit>, query: String, pad: PaddingValues, onOpen: (SearchHit) -> Unit) {
    if (hits.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) {
            Text(stringResource(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val q = remember(query) { TextSearch.fold(query.trim()).text }
    val hl = MaterialTheme.colorScheme.tertiaryContainer
    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(hits, key = { it.note.id }) { h ->
            val body = if (h.note.checklist) fromChecklist(h.note.content) else h.note.content
            ElevatedCard(
                Modifier.fillMaxWidth().clickable { onOpen(h) },
                colors = CardDefaults.elevatedCardColors(
                    containerColor = noteColor(h.note.color, MaterialTheme.colorScheme.surfaceContainerLow)
                )
            ) {
                Column(Modifier.padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(h.notebookName, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        highlightText(h.note.title.ifBlank { stringResource(R.string.untitled) }, q, hl),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val snip = snippet(body, q, hl)
                        ?: if (body.isNotBlank()) AnnotatedString(body) else null
                    if (snip != null) {
                        Text(snip, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (h.note.label.isNotBlank()) {
                        Text("#${h.note.label}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
