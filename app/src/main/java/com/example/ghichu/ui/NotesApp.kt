package com.example.ghichu.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ghichu.*
import com.example.ghichu.R
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

private fun fmt(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

@Composable
fun NotesApp(vm: NotesViewModel) {
    val editing by vm.editing.collectAsStateWithLifecycle()
    val notebook by vm.currentNotebook.collectAsStateWithLifecycle()
    val showBackup by vm.showBackup.collectAsStateWithLifecycle()
    val note = editing
    val nb = notebook
    when {
        note != null -> EditScreen(vm, note)
        showBackup -> BackupScreen(vm)
        nb != null -> PagesScreen(vm, nb)
        else -> NotebooksScreen(vm)
    }
}

// ---------------------------------------------------------------- Danh sách trang

internal fun exportFileName(s: String): String =
    s.filter { it.isLetterOrDigit() || it in " -_" }.trim().ifEmpty { "notes" }.take(60)

@Composable
private fun PagesScreen(vm: NotesViewModel, notebook: Notebook) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val labels by vm.labels.collectAsStateWithLifecycle()
    val labelFilter by vm.labelFilter.collectAsStateWithLifecycle()
    val notebooks by vm.notebooks.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedMsg = stringResource(R.string.deleted)
    val undoLabel = stringResource(R.string.undo)
    BackHandler { vm.closeNotebook() }
    var renaming by remember { mutableStateOf(false) }

    val msg by vm.message.collectAsStateWithLifecycle()
    val msgText = msg?.let { stringResource(it) }
    LaunchedEffect(msgText) { if (msgText != null) { snackbar.showSnackbar(msgText); vm.message.value = null } }

    // --- chuyển trang sang sổ khác / xuất PDF
    var moveTarget by remember { mutableStateOf<Note?>(null) }
    var pendingExport by remember { mutableStateOf<ExportRequest?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val req = pendingExport
        pendingExport = null
        if (uri != null && req != null) vm.exportPdf(uri, req)
    }

    // --- kéo thả đổi thứ tự (nhấn giữ một trang rồi kéo); chỉ khi không tìm kiếm / lọc nhãn
    val canReorder = query.isBlank() && labelFilter.isEmpty()
    val items = remember { notes.toMutableStateList() }
    var dragKey by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()
    LaunchedEffect(notes) { if (dragKey == null) { items.clear(); items.addAll(notes) } }

    fun onDragMove() {
        val key = dragKey ?: return
        val info = listState.layoutInfo
        val cur = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        val center = cur.offset + dragOffset + cur.size / 2f
        val target = info.visibleItemsInfo.firstOrNull {
            it.key != key && center >= it.offset && center <= it.offset + it.size
        }
        if (target != null) {
            val from = items.indexOfFirst { it.id == key }
            val to = items.indexOfFirst { it.id == target.key }
            if (from >= 0 && to >= 0) {
                items.add(to, items.removeAt(from))
                val newOffset = if (to > from) target.offset + target.size - cur.size else target.offset
                dragOffset += cur.offset - newOffset
            }
        }
        // cuộn tự động khi kéo sát mép trên / dưới
        if (center < info.viewportStartOffset + 120) {
            scope.launch { dragOffset += listState.scrollBy(-28f) }
        } else if (center > info.viewportEndOffset - 120) {
            scope.launch { dragOffset += listState.scrollBy(28f) }
        }
    }
    fun finishDrag() {
        if (dragKey != null) {
            dragKey = null
            dragOffset = 0f
            vm.reorder(items.toList())
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.statusBarsPadding().padding(8.dp, 8.dp, 16.dp, 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(vm::closeNotebook) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                    // Chạm vào tên sổ để đổi tên
                    Row(
                        Modifier.clickable { renaming = true }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(notebook.name, Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.Edit, stringResource(R.string.edit_notebook), Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                SearchPill(query, vm::setQuery, stringResource(R.string.search_hint), { vm.setQuery("") },
                    Modifier.padding(start = 8.dp))
                if (labels.isNotEmpty()) {
                    LazyRow(Modifier.padding(start = 8.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(labels) { l ->
                            FilterChip(selected = l == labelFilter, onClick = { vm.toggleLabel(l) }, label = { Text(l) })
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = vm::newNote) { Icon(Icons.Default.Add, stringResource(R.string.add_note)) }
        }
    ) { pad ->
        if (notes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) {
                Text(
                    stringResource(if (query.isBlank() && labelFilter.isEmpty()) R.string.empty_hint else R.string.no_results),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(pad), state = listState,
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(items, key = { _, n -> n.id }) { index, n ->
                    val dragging = dragKey == n.id
                    NoteCard(
                        n, if (canReorder) index + 1 else null,
                        onClick = { vm.open(n) },
                        onDelete = {
                            vm.delete(n)
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val r = snackbar.showSnackbar(deletedMsg, undoLabel)
                                if (r == SnackbarResult.ActionPerformed) vm.undoDelete()
                            }
                        },
                        onMove = { moveTarget = n },
                        onExport = {
                            pendingExport = ExportRequest(n, null)
                            exportLauncher.launch(exportFileName(n.title.ifBlank { notebook.name }) + ".pdf")
                        },
                        onShare = { vm.sharePageImage(n) },
                        query = query,
                        modifier = Modifier
                            .then(
                                if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = dragOffset }
                                else Modifier.animateItem()
                            )
                            .then(
                                if (canReorder) Modifier.pointerInput(n.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { dragKey = n.id; dragOffset = 0f },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            onDragMove()
                                        },
                                        onDragEnd = { finishDrag() },
                                        onDragCancel = { finishDrag() }
                                    )
                                } else Modifier
                            )
                    )
                }
            }
        }
    }

    if (renaming) {
        RenameDialog(notebook.name, onDismiss = { renaming = false }) { vm.renameCurrentNotebook(it); renaming = false }
    }

    moveTarget?.let { page ->
        val others = notebooks.filter { it.notebook.id != notebook.id }
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text(stringResource(R.string.move_to)) },
            text = {
                if (others.isEmpty()) Text(stringResource(R.string.no_other_notebook))
                else Column(Modifier.verticalScroll(rememberScrollState())) {
                    others.forEach { info ->
                        TextButton({ vm.movePage(page, info.notebook.id); moveTarget = null }, Modifier.fillMaxWidth()) {
                            Text(info.notebook.name, Modifier.fillMaxWidth(), textAlign = TextAlign.Start,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ moveTarget = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_notebook)) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40).replace("\n", "") },
                singleLine = true, label = { Text(stringResource(R.string.notebook_name)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton({ onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun NoteCard(
    n: Note, number: Int?, onClick: () -> Unit, onDelete: () -> Unit,
    onMove: () -> Unit, onExport: () -> Unit, onShare: () -> Unit, query: String = "", modifier: Modifier = Modifier
) {
    val bg = noteColor(n.color, MaterialTheme.colorScheme.surfaceContainerLow)
    var menu by remember { mutableStateOf(false) }
    val q = remember(query) { TextSearch.fold(query.trim()).text }
    val hl = MaterialTheme.colorScheme.tertiaryContainer
    Card(
        modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Row(Modifier.padding(16.dp, 12.dp, 4.dp, 12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (n.pinned) {
                        Icon(Icons.Default.Star, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        highlightText(n.title.ifBlank { stringResource(R.string.untitled) }, q, hl),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (n.checklist) {
                    val list = parseChecklist(n.content)
                    Spacer(Modifier.height(4.dp))
                    list.take(4).forEach {
                        Text(
                            highlightText((if (it.checked) "☑ " else "☐ ") + it.text, q, hl),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (it.checked) TextDecoration.LineThrough else null
                        )
                    }
                    if (list.size > 4) Text("…", style = MaterialTheme.typography.bodyMedium)
                } else if (n.content.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(snippet(n.content, q, hl) ?: AnnotatedString(n.content),
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium)
                }
                if (n.ink.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    InkThumbnail(
                        n.ink,
                        Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                    )
                }
                if (n.images.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    ImageThumbs(n.images)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (number != null) {
                        Text(stringResource(R.string.page_n, number), style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(fmt(n.updatedAt), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (n.label.isNotBlank()) {
                        Text("#${n.label}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (n.reminderAt > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Icon(Icons.Default.Notifications, null, Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(fmt(n.reminderAt), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.move_page)) },
                        onClick = { menu = false; onMove() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_image)) },
                        onClick = { menu = false; onShare() }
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
    }
}

// ---------------------------------------------------------------- Soạn ghi chú

private class FindHit(val item: Int, val range: IntRange)

/** Thanh tìm trong trang: ô nhập, số kết quả (vd 2/5), nút lên/xuống và đóng. */
@Composable
private fun FindBar(
    query: String, onQuery: (String) -> Unit, count: Int, current: Int,
    onPrev: () -> Unit, onNext: () -> Unit, onClose: () -> Unit
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query, onValueChange = onQuery,
            modifier = Modifier.weight(1f).focusRequester(focus),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.find_in_page)) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    Text(if (count == 0) "0" else "${current + 1}/$count", Modifier.padding(end = 12.dp),
                        style = MaterialTheme.typography.labelMedium)
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext() })
        )
        IconButton(onPrev, enabled = count > 0) { Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.find_prev)) }
        IconButton(onNext, enabled = count > 0) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.find_next)) }
        IconButton(onClose) { Icon(Icons.Default.Close, stringResource(R.string.find_close)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditScreen(vm: NotesViewModel, note: Note) {
    val ctx = LocalContext.current
    var title by rememberSaveable(note.id) { mutableStateOf(note.title) }
    var content by rememberSaveable(note.id) { mutableStateOf(note.content) }
    var pinned by rememberSaveable(note.id) { mutableStateOf(note.pinned) }
    var color by rememberSaveable(note.id) { mutableIntStateOf(note.color) }
    var label by rememberSaveable(note.id) { mutableStateOf(note.label) }
    var checklist by rememberSaveable(note.id) { mutableStateOf(note.checklist) }
    var reminderAt by rememberSaveable(note.id) { mutableLongStateOf(note.reminderAt) }
    var paper by rememberSaveable(note.id) { mutableIntStateOf(note.paper) }
    var showStyle by remember { mutableStateOf(false) }

    // --- viết tay
    var inkText by rememberSaveable(note.id) { mutableStateOf(note.ink) }
    var drawMode by rememberSaveable { mutableStateOf(vm.consumeStartInDraw()) }
    // Bảng chọn bút tự ẩn sau khi chọn xong hoặc khi bắt đầu viết; mở lại bằng nút nổi.
    var penPanel by rememberSaveable { mutableStateOf(true) }
    var tool by rememberSaveable { mutableIntStateOf(TOOL_BALLPOINT) }
    var inkColor by rememberSaveable { mutableIntStateOf(0) }
    var customInk by rememberSaveable { mutableIntStateOf(0xFF6A1B9A.toInt()) }
    var sizeMul by rememberSaveable { mutableFloatStateOf(1f) }
    var strokes by remember(note.id) { mutableStateOf(decodeInk(inkText)) }
    var undoStack by remember(note.id) { mutableStateOf(listOf<List<Stroke>>()) }
    var redoStack by remember(note.id) { mutableStateOf(listOf<List<Stroke>>()) }
    val liveState = remember { mutableStateOf<LiveStroke?>(null) }
    var eraseBefore by remember { mutableStateOf<List<Stroke>?>(null) }
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val penActive = drawMode && tool != TOOL_HAND

    // --- ảnh trên trang (camera / thư viện)
    var imagesText by rememberSaveable(note.id) { mutableStateOf(note.images) }
    val images = remember(imagesText) { decodeImages(imagesText) }
    var selImage by remember(note.id) { mutableStateOf<String?>(null) }
    var showAddImage by remember { mutableStateOf(false) }
    var cropTarget by remember { mutableStateOf<PageImage?>(null) }
    fun replaceImage(old: String, new: PageImage) {
        imagesText = encodeImages(decodeImages(imagesText).map { if (it.file == old) new else it })
        selImage = new.file
    }
    val imgScope = rememberCoroutineScope()
    val imgFail = stringResource(R.string.image_failed)
    val imgDensity = LocalDensity.current.density
    fun addImageFrom(uri: Uri) {
        imgScope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { PageImages.import(ctx, uri) } }
            val img = res.getOrNull()
            if (img == null) {
                val why = res.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: ""
                Toast.makeText(ctx, "$imgFail\n$why", Toast.LENGTH_LONG).show()
                return@launch
            }
            val placed = img.copy(y = scrollState.value / imgDensity + 16f)
            imagesText = encodeImages(decodeImages(imagesText) + placed)
            selImage = placed.file
            drawMode = false
        }
    }
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) addImageFrom(uri)
    }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile?.let { File(it) }
        cameraFile = null
        if (f != null) {
            if (ok && f.exists()) {
                addImageFrom(Uri.fromFile(f))
                // tệp tạm sẽ được dọn khi app khởi động lại; xóa luôn sau khi nhập xong
                imgScope.launch(Dispatchers.IO) { kotlinx.coroutines.delay(5000); f.delete() }
            } else f.delete()
        }
    }
    fun takePhoto() {
        try {
            val f = File(File(ctx.cacheDir, "camera").apply { mkdirs() }, "cam-${System.currentTimeMillis()}.jpg")
            cameraFile = f.path
            cameraLauncher.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f))
        } catch (e: Exception) {
            Toast.makeText(ctx, "$imgFail\n${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // --- tìm trong trang
    var findOpen by rememberSaveable { mutableStateOf(false) }
    var findQuery by rememberSaveable { mutableStateOf("") }
    var findIndex by rememberSaveable { mutableIntStateOf(0) }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var viewportPx by remember { mutableFloatStateOf(0f) }
    val dens = LocalDensity.current
    val fq = remember(findQuery) { TextSearch.fold(findQuery.trim()).text }
    val hits = remember(content, checklist, fq) {
        when {
            fq.isEmpty() -> emptyList()
            checklist -> parseChecklist(content).flatMapIndexed { i, it ->
                TextSearch.ranges(it.text, fq).map { r -> FindHit(i, r) }
            }
            else -> TextSearch.ranges(content, fq).map { r -> FindHit(0, r) }
        }
    }
    val cur = if (hits.isEmpty()) -1 else findIndex.mod(hits.size)
    val findHl = MaterialTheme.colorScheme.tertiaryContainer
    val findActive = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    fun findTransform(item: Int): VisualTransformation {
        val mine = hits.withIndex().filter { it.value.item == item }
        if (mine.isEmpty()) return VisualTransformation.None
        return VisualTransformation { t ->
            TransformedText(
                buildAnnotatedString {
                    append(t)
                    for ((idx, h) in mine) {
                        val end = minOf(h.range.last + 1, t.length)
                        if (h.range.first < end) addStyle(SpanStyle(background = if (idx == cur) findActive else findHl), h.range.first, end)
                    }
                },
                OffsetMapping.Identity
            )
        }
    }
    // cuộn tới kết quả đang chọn
    LaunchedEffect(findOpen, cur, fq) {
        if (!findOpen || cur < 0) return@LaunchedEffect
        val hit = hits[cur]
        val y = if (checklist) hit.item * with(dens) { 48.dp.toPx() }
        else textLayout?.let { tl ->
            tl.getLineTop(tl.getLineForOffset(hit.range.first.coerceIn(0, tl.layoutInput.text.length)))
        } ?: 0f
        scrollState.animateScrollTo((y - viewportPx / 3f).coerceAtLeast(0f).toInt())
    }

    fun commit(newList: List<Stroke>) {
        undoStack = (undoStack + listOf(strokes)).takeLast(60)
        redoStack = emptyList()
        strokes = newList
        inkText = encodeInk(newList)
    }
    fun undo() {
        val prev = undoStack.lastOrNull() ?: return
        undoStack = undoStack.dropLast(1); redoStack = redoStack + listOf(strokes)
        strokes = prev; inkText = encodeInk(prev)
    }
    fun redo() {
        val next = redoStack.lastOrNull() ?: return
        redoStack = redoStack.dropLast(1); undoStack = undoStack + listOf(strokes)
        strokes = next; inkText = encodeInk(next)
    }
    fun eraseAt(x: Float, y: Float) {
        val r = 10f * sizeMul + 6f
        val keep = strokes.filterNot { it.hits(x, y, r) }
        if (keep.size != strokes.size) strokes = keep
    }
    val shapeStart = remember { FloatArray(2) }
    val onInkDown: (Float, Float, Float) -> Unit = { x, y, p ->
        penPanel = false
        when {
            tool < PEN_COUNT ->
                liveState.value = LiveStroke(tool, inkColor, penWidth(tool) * sizeMul).also { it.add(x, y, p) }
            tool == TOOL_ERASER -> { eraseBefore = strokes; eraseAt(x, y) }
            else -> { // đường thẳng / chữ nhật / elip: dùng nét bút bi
                shapeStart[0] = x; shapeStart[1] = y
                liveState.value = LiveStroke(TOOL_BALLPOINT, inkColor, 2.5f * sizeMul)
            }
        }
    }
    val onInkMove: (Float, Float, Float) -> Unit = { x, y, p ->
        when {
            tool < PEN_COUNT -> liveState.value?.add(x, y, p)
            tool == TOOL_ERASER -> eraseAt(x, y)
            else -> liveState.value?.set(shapePoints(tool - TOOL_LINE, shapeStart[0], shapeStart[1], x, y))
        }
    }
    val onInkUp: () -> Unit = {
        if (tool == TOOL_ERASER) {
            eraseBefore?.let { b ->
                if (strokes.size != b.size) {
                    undoStack = (undoStack + listOf(b)).takeLast(60); redoStack = emptyList()
                    inkText = encodeInk(strokes)
                }
            }
            eraseBefore = null
        } else {
            liveState.value?.let { l ->
                val st = l.toStroke()
                if (st.count >= 2) commit(strokes + st)
            }
            liveState.value = null
        }
    }

    fun draft() = Note(notebookId = note.notebookId, title = title, content = content, pinned = pinned,
        color = color, label = label, checklist = checklist, reminderAt = reminderAt, paper = paper, ink = inkText,
        images = imagesText)
    fun leave() { vm.save(draft()); vm.close() }
    BackHandler { leave() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.save(draft()) }

    val textColor = MaterialTheme.colorScheme.onSurface
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bg = noteColor(color, MaterialTheme.colorScheme.background)

    // --- chọn ngày / giờ nhắc
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<Long?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun startReminder() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        showDate = true
    }
    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton({
                    pickedDate = st.selectedDateMillis; showDate = false
                    if (pickedDate != null) showTime = true
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ showDate = false }) { Text(stringResource(R.string.cancel)) } }
        ) { DatePicker(st) }
    }
    if (showTime) {
        val now = Calendar.getInstance()
        val ts = rememberTimePickerState(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton({
                    val d = pickedDate
                    if (d != null) {
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = d }
                        reminderAt = Calendar.getInstance().apply {
                            clear()
                            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), ts.hour, ts.minute)
                        }.timeInMillis
                    }
                    showTime = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ showTime = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(ts) }
        )
    }

    cropTarget?.let { target ->
        CropDialog(target, onDismiss = { cropTarget = null }) { l, t, r, b ->
            cropTarget = null
            imgScope.launch {
                val res = withContext(Dispatchers.IO) { try { PageImages.crop(ctx, target, l, t, r, b) } catch (_: Exception) { null } }
                if (res == null) Toast.makeText(ctx, imgFail, Toast.LENGTH_SHORT).show() else replaceImage(target.file, res)
            }
        }
    }

    if (showAddImage) {
        ModalBottomSheet(onDismissRequest = { showAddImage = false }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.add_image), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    { showAddImage = false; takePhoto() }, Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.take_photo)) }
                OutlinedButton(
                    { showAddImage = false; pickLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.choose_photo)) }
            }
        }
    }

    if (showStyle) {
        ModalBottomSheet(onDismissRequest = { showStyle = false }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.color_title), style = MaterialTheme.typography.titleSmall)
                ColorRow(color) { color = it; showStyle = false }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.paper_title), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PAPER_NAMES
                        .forEachIndexed { i, res ->
                            FilterChip(selected = paper == i, onClick = { paper = i; showStyle = false }, label = { Text(stringResource(res)) })
                        }
                OutlinedButton(
                    onClick = { showStyle = false; vm.sharePageImage(draft()) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.share_image)) }
                }
            }
        }
    }

    Scaffold(
        containerColor = bg,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bg),
                navigationIcon = {
                    IconButton(::leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    IconButton({ findOpen = !findOpen; if (!findOpen) { findQuery = ""; findIndex = 0 } }) {
                        Icon(Icons.Default.Search, stringResource(R.string.find_in_page),
                            tint = if (findOpen) MaterialTheme.colorScheme.primary else hintColor)
                    }
                    IconButton({ drawMode = !drawMode; if (drawMode) penPanel = true; focusManager.clearFocus() }) {
                        Icon(Icons.Default.Edit, stringResource(R.string.ink_mode),
                            tint = if (drawMode) MaterialTheme.colorScheme.primary else hintColor)
                    }
                    IconButton({ showStyle = true }) {
                        Icon(Icons.Default.Settings, stringResource(R.string.page_style), tint = hintColor)
                    }
                    IconButton({
                        content = if (checklist) fromChecklist(content) else toChecklist(content)
                        checklist = !checklist
                    }) {
                        Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.checklist_mode),
                            tint = if (checklist) MaterialTheme.colorScheme.primary else hintColor)
                    }
                    IconButton({ pinned = !pinned }) {
                        Icon(Icons.Default.Star, stringResource(if (pinned) R.string.unpin else R.string.pin),
                            tint = if (pinned) MaterialTheme.colorScheme.primary else hintColor)
                    }
                }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().padding(horizontal = 20.dp)) {
            if (findOpen) {
                FindBar(
                    query = findQuery, onQuery = { findQuery = it; findIndex = 0 },
                    count = hits.size, current = cur,
                    onPrev = { if (hits.isNotEmpty()) findIndex = (cur - 1 + hits.size) % hits.size },
                    onNext = { if (hits.isNotEmpty()) findIndex = (cur + 1) % hits.size },
                    onClose = { findOpen = false; findQuery = ""; findIndex = 0 }
                )
            }
            BasicTextField(
                value = title, onValueChange = { title = it },
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = textColor, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(textColor),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (title.isEmpty()) Text(stringResource(R.string.title_hint),
                        style = MaterialTheme.typography.headlineSmall, color = hintColor)
                    inner()
                }
            )
            Spacer(Modifier.height(12.dp))

            val lh = 28.sp
            val density = LocalDensity.current
            val lineStepPx = with(density) { lh.toPx() }
            val rowPx = with(density) { 48.dp.toPx() }
            val ink = textColor.copy(alpha = 0.18f)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).onSizeChanged { viewportPx = it.height.toFloat() }) {
                val inkEnd = remember(strokes) { inkBottom(strokes) }
                val viewH = maxHeight
                val minH = maxOf(maxHeight, (maxOf(inkEnd, imagesBottom(images)) + 180f).dp)
                Column(Modifier.fillMaxSize().verticalScroll(scrollState, enabled = !penActive)) {
                    // Nền giấy nằm trong vùng cuộn nên dòng kẻ cuộn cùng chữ.
                    val step = when {
                        !checklist -> lineStepPx
                        paper == PAPER_LINES || paper >= PAPER_MARGIN -> rowPx
                        else -> rowPx / 2
                    }
                    val offsetY = if (checklist) rowPx - 1f else lineStepPx * 0.86f
                    Box(Modifier.fillMaxWidth().heightIn(min = minH).paper(paper, step, offsetY, ink, with(density) { viewH.toPx() })) {
                        if (checklist) {
                            val items = parseChecklist(content)
                            fun update(list: List<CheckItem>) {
                                content = serializeChecklist(list.ifEmpty { listOf(CheckItem("", false)) })
                            }
                            Column {
                                items.forEachIndexed { i, item ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(item.checked, {
                                            update(items.toMutableList().also { l -> l[i] = item.copy(checked = it) })
                                        })
                                        BasicTextField(
                                            value = item.text,
                                            visualTransformation = findTransform(i),
                                            onValueChange = { t ->
                                                update(items.toMutableList().also { l -> l[i] = item.copy(text = t.replace("\n", "")) })
                                            },
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = if (item.checked) hintColor else textColor,
                                                textDecoration = if (item.checked) TextDecoration.LineThrough else null
                                            ),
                                            cursorBrush = SolidColor(textColor),
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton({ update(items.toMutableList().also { l -> l.removeAt(i) }) }) {
                                            Icon(Icons.Default.Close, stringResource(R.string.remove_item), tint = hintColor)
                                        }
                                    }
                                }
                                TextButton({ update(items + CheckItem("", false)) }) {
                                    Icon(Icons.Default.Add, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.add_item))
                                }
                            }
                        } else {
                            BasicTextField(
                                value = content, onValueChange = { content = it }, enabled = !drawMode,
                                visualTransformation = findTransform(0),
                                onTextLayout = { textLayout = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor, lineHeight = lh),
                                cursorBrush = SolidColor(textColor),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.fillMaxWidth().heightIn(min = minH)
                                    .padding(start = if (paper == PAPER_MARGIN) 44.dp else 0.dp),
                                decorationBox = { inner ->
                                    if (content.isEmpty()) Text(stringResource(R.string.content_hint),
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = lh), color = hintColor)
                                    inner()
                                }
                            )
                        }
                        ImageLayer(
                            images, selImage, editable = !drawMode,
                            onSelect = { selImage = it },
                            onChange = { imagesText = encodeImages(it) },
                            onRotate = { f ->
                                val im = decodeImages(imagesText).firstOrNull { it.file == f }
                                if (im != null) imgScope.launch {
                                    val r = withContext(Dispatchers.IO) { try { PageImages.rotate(ctx, im) } catch (_: Exception) { null } }
                                    if (r == null) Toast.makeText(ctx, imgFail, Toast.LENGTH_SHORT).show() else replaceImage(f, r)
                                }
                            },
                            onCrop = { f -> cropTarget = decodeImages(imagesText).firstOrNull { it.file == f } }
                        )
                        InkLayer(
                            strokes, liveState, interactive = penActive,
                            gestureKey = listOf(tool, inkColor, sizeMul),
                            onDown = onInkDown, onMove = onInkMove, onUp = onInkUp,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
                // Thanh nhỏ nổi khi bảng bút đã ẩn: hoàn tác / làm lại / mở lại bảng bút
                if (drawMode && !penPanel && liveState.value == null) {
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(12.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f))
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(::undo, enabled = undoStack.isNotEmpty()) { Text("↶", style = MaterialTheme.typography.titleLarge) }
                        IconButton(::redo, enabled = redoStack.isNotEmpty()) { Text("↷", style = MaterialTheme.typography.titleLarge) }
                        IconButton({ penPanel = true }) {
                            Icon(Icons.Default.Edit, stringResource(R.string.ink_mode), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // --- thanh công cụ dưới: màu, nhãn, nhắc nhở
            if (drawMode) {
                if (penPanel) PenPanel(
                    tool, { tool = it; penPanel = false }, inkColor, { inkColor = it; penPanel = false }, customInk, { customInk = it },
                    sizeMul, { sizeMul = it },
                    canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty(),
                    onUndo = ::undo, onRedo = ::redo
                )
            } else {
            Surface(
                Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = label, onValueChange = { label = it.take(24).replace("\n", "") },
                        singleLine = true, modifier = Modifier.width(150.dp),
                        shape = RoundedCornerShape(24.dp),
                        placeholder = { Text(stringResource(R.string.label_hint)) },
                        leadingIcon = { Text("#") },
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    AssistChip(
                        onClick = { showAddImage = true },
                        label = { Text(stringResource(R.string.add_image) + if (images.isNotEmpty()) " (${images.size})" else "") },
                        leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) },
                        border = null, shape = RoundedCornerShape(20.dp),
                        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    AssistChip(
                        onClick = ::startReminder,
                        label = {
                            Text(if (reminderAt > 0) stringResource(R.string.reminder_at, fmt(reminderAt))
                            else stringResource(R.string.add_reminder))
                        },
                        leadingIcon = { Icon(Icons.Default.Notifications, null, Modifier.size(18.dp)) },
                        border = null, shape = RoundedCornerShape(20.dp),
                        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    if (reminderAt > 0) {
                        IconButton({ reminderAt = 0 }) {
                            Icon(Icons.Default.Close, stringResource(R.string.remove_reminder))
                        }
                    }
                }
            }
            }
        }
    }
}
