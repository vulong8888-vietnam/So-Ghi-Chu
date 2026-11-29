package com.example.ghichu

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Yêu cầu xuất PDF: một trang ([note]) hoặc cả sổ ([notebookId]). */
class ExportRequest(val note: Note?, val notebookId: Long?)

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val dao = db.noteDao()
    private val notebookDao = db.notebookDao()
    private val ctx = app.applicationContext
    private val lock = Mutex()
    private var currentId = 0L
    private var currentPosition = 0L
    private var lastDeleted: Note? = null

    // ---- Giao diện (màu chủ đề, sáng / tối)
    private val appearancePrefs = app.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
    val themeIndex = MutableStateFlow(appearancePrefs.getInt("theme", 0))
    val themeMode = MutableStateFlow(appearancePrefs.getInt("mode", 0))
    fun setTheme(i: Int) { themeIndex.value = i; appearancePrefs.edit().putInt("theme", i).apply() }
    fun setThemeMode(m: Int) { themeMode.value = m; appearancePrefs.edit().putInt("mode", m).apply() }

    // ---- Sao lưu đám mây
    val showBackup = MutableStateFlow(false)
    val backup = MutableStateFlow(BackupPrefs.read(app))
    val busy = MutableStateFlow(false)
    /** Id chuỗi thông báo kết quả (hiện một lần rồi xóa). */
    val message = MutableStateFlow<Int?>(null)

    /** Ảnh vừa tạo, chờ MainActivity mở bảng chia sẻ. */
    val shareImage = MutableStateFlow<Uri?>(null)

    fun sharePageImage(note: Note) {
        viewModelScope.launch {
            busy.value = true
            try {
                shareImage.value = ImageExport.renderToCache(ctx, note)
            } catch (e: Exception) {
                message.value = R.string.share_failed
            } finally { busy.value = false }
        }
    }

    fun refreshBackup() { backup.value = BackupPrefs.read(ctx) }

    /** Người dùng chọn nơi lưu: ghi bản sao lưu đầu tiên và nhớ vị trí đó. */
    fun backupTo(uri: Uri) {
        viewModelScope.launch {
            busy.value = true
            try {
                try {
                    ctx.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: Exception) { }
                Backup.export(ctx, uri)
                BackupPrefs.setUri(ctx, uri.toString())
                BackupPrefs.mark(ctx, true)
                message.value = R.string.backup_done
            } catch (e: Exception) {
                message.value = R.string.backup_failed
            } finally { busy.value = false; refreshBackup() }
        }
    }

    fun backupNow() {
        val uri = BackupPrefs.read(ctx).uri ?: return
        viewModelScope.launch {
            busy.value = true
            try {
                Backup.export(ctx, Uri.parse(uri))
                BackupPrefs.mark(ctx, true)
                message.value = R.string.backup_done
            } catch (e: MissingPasswordException) {
                BackupPrefs.mark(ctx, false)
                message.value = R.string.backup_password_missing
            } catch (e: Exception) {
                BackupPrefs.mark(ctx, false)
                message.value = R.string.backup_failed
            } finally { busy.value = false; refreshBackup() }
        }
    }

    fun setAutoBackup(on: Boolean) {
        BackupPrefs.setAuto(ctx, on)
        BackupScheduler.apply(ctx, on)
        refreshBackup()
    }

    /** Bật mã hóa: lưu mật khẩu và ghi đè ngay tệp sao lưu hiện có bằng bản đã mã hóa. */
    fun setBackupPassword(pw: String) {
        try {
            BackupPrefs.setPassword(ctx, pw)
        } catch (e: Exception) {
            message.value = R.string.backup_failed
            return
        }
        BackupPrefs.setEncrypt(ctx, true)
        refreshBackup()
        if (BackupPrefs.read(ctx).uri != null) backupNow() else message.value = R.string.encryption_on
    }

    fun disableEncryption() {
        BackupPrefs.setEncrypt(ctx, false)
        BackupPrefs.clearPassword(ctx)
        refreshBackup()
    }

    suspend fun isBackupEncrypted(uri: Uri): Boolean = try { Backup.isEncrypted(ctx, uri) } catch (e: Exception) { false }

    fun restore(uri: Uri, password: String? = null) {
        viewModelScope.launch {
            busy.value = true
            try {
                Backup.import(ctx, uri, password)
                QuickNoteWidget.refresh(ctx)
                message.value = R.string.restore_done
            } catch (e: WrongPasswordException) {
                message.value = R.string.restore_wrong_password
            } catch (e: Exception) {
                message.value = R.string.restore_failed
            } finally { busy.value = false }
        }
    }

    // ---- Sổ
    val notebooks: StateFlow<List<NotebookInfo>> = notebookDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Sổ đang mở; null = đang ở màn hình danh sách sổ. */
    val currentNotebook = MutableStateFlow<Notebook?>(null)

    // ---- Khóa sổ (vân tay / khóa màn hình) & hành động từ widget
    val authRequest = MutableStateFlow<AuthRequest?>(null)
    private val unlocked = MutableStateFlow<Set<Long>>(emptySet())   // chỉ giữ trong bộ nhớ
    private var stoppedAt = 0L
    private var startInDraw = false

    /** True khi đang ở trong sổ đã khóa: chặn chụp màn hình. */
    val secure: StateFlow<Boolean> = currentNotebook.map { it?.locked == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ---- Tìm kiếm trong tất cả các sổ (bỏ qua sổ đã khóa chưa mở khóa)
    val globalQuery = MutableStateFlow("")

    val searchResults: StateFlow<List<SearchHit>> =
        combine(globalQuery, unlocked, notebooks) { q, un, nbs -> Triple(TextSearch.fold(q.trim()).text, un, nbs) }
            .flatMapLatest { (q, un, nbs) ->
                if (q.isEmpty()) flowOf(emptyList())
                else {
                    val byId = nbs.associateBy { it.notebook.id }
                    dao.briefs().map { list ->
                        list.mapNotNull { b ->
                            val nb = byId[b.notebookId]?.notebook ?: return@mapNotNull null
                            if (nb.locked && nb.id !in un) null
                            else if (TextSearch.matches(b, q)) SearchHit(b, nb.name) else null
                        }.take(100)
                    }.flowOn(Dispatchers.Default)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setGlobalQuery(q: String) { globalQuery.value = q }

    fun openFromSearch(hit: SearchHit) {
        viewModelScope.launch {
            val nb = notebookDao.get(hit.note.notebookId) ?: return@launch
            val note = dao.get(hit.note.id) ?: return@launch
            requireAccess(nb) { enter(nb); open(note) }
        }
    }

    fun consumeStartInDraw(): Boolean { val v = startInDraw; startInDraw = false; return v }

    /** Chạy [action] ngay nếu sổ không khóa / đã mở khóa, ngược lại yêu cầu xác thực trước. */
    fun requireAccess(nb: Notebook, action: () -> Unit) {
        if (!nb.locked || nb.id in unlocked.value) { action(); return }
        if (!Biometrics.available(ctx)) { message.value = R.string.lock_unavailable_open; return }
        authRequest.value = AuthRequest(nb.name) { unlocked.value = unlocked.value + nb.id; action() }
    }

    fun toggleLock(nb: Notebook) {
        if (nb.locked) {
            requireAccess(nb) {
                viewModelScope.launch {
                    notebookDao.upsert(nb.copy(locked = false))
                    unlocked.value = unlocked.value - nb.id
                    QuickNoteWidget.refresh(ctx)
                }
            }
        } else {
            if (!Biometrics.available(ctx)) { message.value = R.string.lock_unavailable; return }
            // Yêu cầu xác thực ngay lúc bật khóa để chắc chắn người dùng mở lại được.
            authRequest.value = AuthRequest(nb.name) {
                unlocked.value = unlocked.value + nb.id
                viewModelScope.launch {
                    notebookDao.upsert(nb.copy(locked = true))
                    QuickNoteWidget.refresh(ctx)
                }
            }
        }
    }

    fun onAppStopped() { stoppedAt = System.currentTimeMillis() }

    /** Rời app quá 30 giây thì khóa lại tất cả sổ và thoát khỏi sổ khóa đang mở. */
    fun onAppStarted() {
        if (stoppedAt != 0L && System.currentTimeMillis() - stoppedAt > 30_000) {
            unlocked.value = emptySet()
            if (currentNotebook.value?.locked == true) { editing.value = null; currentNotebook.value = null }
        }
    }

    /** Xử lý hành động từ widget: ghi nhanh, vẽ nhanh, mở một trang. */
    fun handleIntent(action: String?, pageId: Long) {
        when (action) {
            AppIntents.NEW_NOTE, AppIntents.NEW_DRAW -> viewModelScope.launch {
                // Ghi nhanh vào sổ đầu tiên chưa khóa; chưa có thì tạo sổ "Ghi nhanh".
                val nb = notebookDao.all().firstOrNull { !it.locked }
                    ?: Notebook(name = ctx.getString(R.string.quick_notebook)).let { it.copy(id = notebookDao.upsert(it)) }
                startInDraw = action == AppIntents.NEW_DRAW
                editing.value = null
                enter(nb)
                newNote()
            }
            AppIntents.OPEN_PAGE -> viewModelScope.launch {
                val note = dao.get(pageId) ?: return@launch
                val nb = notebookDao.get(note.notebookId) ?: return@launch
                requireAccess(nb) { enter(nb); open(note) }
            }
        }
    }

    // ---- Trang trong sổ đang mở
    val query = MutableStateFlow("")
    val labelFilter = MutableStateFlow("")

    val notes: StateFlow<List<Note>> =
        combine(currentNotebook, query, labelFilter) { nb, q, l -> Triple(nb, q.trim(), l) }
            .flatMapLatest { (nb, q, l) ->
                if (nb == null) flowOf(emptyList())
                else dao.observe(nb.id, l).map { list ->
                    val f = TextSearch.fold(q).text   // tìm không phân biệt hoa/thường và dấu
                    if (f.isEmpty()) list else list.filter { TextSearch.matches(it, f) }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val labels: StateFlow<List<String>> = currentNotebook
        .flatMapLatest { nb -> if (nb == null) flowOf(emptyList()) else dao.labels(nb.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Trang đang mở; null = đang ở danh sách trang / danh sách sổ. */
    val editing = MutableStateFlow<Note?>(null)

    init {
        Reminders.ensureChannel(ctx)
        // Dọn các ảnh mồ côi (trang đã xóa).
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try { PageImages.cleanup(ctx, dao.all()) } catch (_: Exception) {}
        }
        // Nếu nhãn đang lọc không còn trang nào dùng thì bỏ lọc.
        viewModelScope.launch {
            labels.collect { if (labelFilter.value.isNotEmpty() && labelFilter.value !in it) labelFilter.value = "" }
        }
    }

    private fun enter(nb: Notebook) {
        query.value = ""; labelFilter.value = ""
        currentNotebook.value = nb
    }

    fun openNotebook(nb: Notebook) = requireAccess(nb) { enter(nb) }

    fun closeNotebook() {
        currentNotebook.value = null
        query.value = ""; labelFilter.value = ""
    }

    fun saveNotebook(nb: Notebook) {
        viewModelScope.launch { notebookDao.upsert(nb.copy(name = nb.name.trim())) }
    }

    /** Xóa sổ cùng toàn bộ trang bên trong (và hủy các nhắc nhở của chúng). */
    fun deleteNotebook(nb: Notebook) {
        viewModelScope.launch {
            dao.withReminders(nb.id).forEach { Reminders.cancel(ctx, it.id) }
            dao.deleteAllIn(nb.id)
            notebookDao.delete(nb)
            QuickNoteWidget.refresh(ctx)
            if (currentNotebook.value?.id == nb.id) currentNotebook.value = null
        }
    }

    fun setQuery(q: String) { query.value = q }
    fun toggleLabel(l: String) { labelFilter.value = if (labelFilter.value == l) "" else l }

    fun newNote() {
        currentId = 0
        currentPosition = 0
        editing.value = Note(notebookId = currentNotebook.value?.id ?: 0, paper = currentNotebook.value?.paper ?: 0)
    }
    fun open(note: Note) { currentId = note.id; currentPosition = note.position; editing.value = note }
    fun close() { editing.value = null }

    /** Lưu bản nháp (tự tạo mới nếu chưa có). Trang trống hoàn toàn thì bỏ qua / xóa. */
    fun save(d: Note) {
        viewModelScope.launch {
            lock.withLock {
                if (d.isEmptyNote()) {
                    if (currentId != 0L) {
                        Reminders.cancel(ctx, currentId)
                        dao.delete(Note(id = currentId))
                    }
                    currentId = 0
                    return@withLock
                }
                val nbId = if (d.notebookId != 0L) d.notebookId else currentNotebook.value?.id ?: 0
                if (currentPosition == 0L) currentPosition = dao.maxPosition(nbId) + 1
                val n = d.copy(id = currentId, notebookId = nbId, position = currentPosition, title = d.title.trim(), label = d.label.trim(),
                    updatedAt = System.currentTimeMillis())
                val id = dao.upsert(n)
                if (currentId == 0L) currentId = id
                val saved = n.copy(id = currentId)
                if (saved.reminderAt > System.currentTimeMillis()) Reminders.schedule(ctx, saved)
                else Reminders.cancel(ctx, saved.id)
            }
            QuickNoteWidget.refresh(ctx)
        }
    }

    /** Đổi tên sổ đang mở. */
    fun renameCurrentNotebook(name: String) {
        val nb = currentNotebook.value ?: return
        val updated = nb.copy(name = name.trim())
        if (updated.name.isEmpty()) return
        currentNotebook.value = updated
        viewModelScope.launch { notebookDao.upsert(updated) }
    }

    /** Chuyển một trang sang sổ khác (nằm cuối sổ đó). */
    fun movePage(note: Note, targetNotebookId: Long) {
        viewModelScope.launch {
            dao.upsert(note.copy(notebookId = targetNotebookId, position = dao.maxPosition(targetNotebookId) + 1))
            message.value = R.string.page_moved
        }
    }

    /** Lưu thứ tự mới sau khi kéo thả (danh sách đầy đủ của sổ đang mở). */
    fun reorder(list: List<Note>) {
        viewModelScope.launch {
            list.forEachIndexed { i, n ->
                val p = i + 1L
                if (n.position != p) dao.setPosition(n.id, p)
            }
        }
    }

    fun exportPdf(uri: Uri, req: ExportRequest) {
        viewModelScope.launch {
            busy.value = true
            try {
                val list = req.note?.let { listOf(it) } ?: dao.inNotebook(req.notebookId ?: 0)
                PdfExport.write(ctx, uri, list)
                message.value = R.string.export_done
            } catch (e: Exception) {
                message.value = R.string.export_failed
            } finally { busy.value = false }
        }
    }

    fun delete(note: Note) {
        lastDeleted = note
        Reminders.cancel(ctx, note.id)
        viewModelScope.launch { dao.delete(note); QuickNoteWidget.refresh(ctx) }
    }

    fun undoDelete() {
        val n = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            dao.upsert(n)
            Reminders.schedule(ctx, n)
        }
    }
}
