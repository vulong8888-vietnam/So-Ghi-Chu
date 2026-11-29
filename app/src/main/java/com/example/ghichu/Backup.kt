package com.example.ghichu

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Sao lưu/khôi phục toàn bộ sổ và trang ra một tệp JSON.
 * Tệp được ghi qua Storage Access Framework nên người dùng có thể chọn bất kỳ nơi nào
 * (Google Drive, Dropbox, OneDrive, bộ nhớ máy…) mà không cần khóa API hay đăng nhập riêng trong app.
 */
object Backup {
    private const val APP = "ghichu"
    private const val VERSION = 1

    suspend fun export(ctx: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val db = AppDatabase.get(ctx)
        val notebooks = db.notebookDao().all()
        val byBook = db.noteDao().all().groupBy { it.notebookId }

        val root = JSONObject().put("app", APP).put("version", VERSION).put("exportedAt", System.currentTimeMillis())
        val arr = JSONArray()
        for (nb in notebooks) {
            val pages = JSONArray()
            for (n in byBook[nb.id].orEmpty().sortedWith(compareBy({ it.position }, { it.id }))) {
                val imgData = JSONObject()
                for (im in decodeImages(n.images)) {
                    val f = PageImages.file(ctx, im.file)
                    if (f.exists()) imgData.put(im.file, android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP))
                }
                pages.put(
                    JSONObject().put("images", n.images).put("imageData", imgData).put("title", n.title).put("content", n.content).put("pinned", n.pinned)
                        .put("updatedAt", n.updatedAt).put("color", n.color).put("label", n.label)
                        .put("checklist", n.checklist).put("reminderAt", n.reminderAt).put("paper", n.paper).put("ink", n.ink)
                )
            }
            arr.put(
                JSONObject().put("name", nb.name).put("color", nb.color)
                    .put("createdAt", nb.createdAt).put("paper", nb.paper).put("locked", nb.locked).put("pages", pages)
            )
        }
        root.put("notebooks", arr)

        var text = root.toString(1)
        if (BackupPrefs.read(ctx).encrypt) {
            // Đã bật mã hóa thì không bao giờ ghi bản không mã hóa: thiếu mật khẩu là báo lỗi.
            val pw = BackupPrefs.password(ctx) ?: throw MissingPasswordException()
            text = BackupCrypto.encrypt(text, pw)
        }
        val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri")
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /**
     * Khôi phục: sổ trong tệp chưa có trên máy thì được thêm mới; sổ đã có (cùng thời điểm tạo)
     * thì các trang của nó được thay bằng các trang trong bản sao lưu.
     */
    /** Tệp này là bản sao lưu đã mã hóa (cần mật khẩu) không. */
    suspend fun isEncrypted(ctx: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("Cannot open $uri")
        BackupCrypto.isEncrypted(text)
    }

    suspend fun import(ctx: Context, uri: Uri, password: String? = null) = withContext(Dispatchers.IO) {
        val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("Cannot open $uri")
        val plain = if (BackupCrypto.isEncrypted(text)) {
            if (password.isNullOrEmpty()) throw WrongPasswordException()
            BackupCrypto.decrypt(text, password)
        } else text
        val root = JSONObject(plain)
        require(root.optString("app") == APP) { "Not a backup file" }
        val arr = root.getJSONArray("notebooks")

        val db = AppDatabase.get(ctx)
        val nbDao = db.notebookDao()
        val noteDao = db.noteDao()
        val inserted = mutableListOf<Note>()

        db.withTransaction {
            val existing = nbDao.all()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val created = o.optLong("createdAt")
                val match = if (created > 0) existing.firstOrNull { it.createdAt == created } else null
                val color = o.optInt("color")
                val nbId = if (match != null) {
                    noteDao.withReminders(match.id).forEach { Reminders.cancel(ctx, it.id) }
                    noteDao.deleteAllIn(match.id)
                    nbDao.upsert(match.copy(name = o.getString("name"), color = color, paper = o.optInt("paper", match.paper)))
                    match.id
                } else {
                    nbDao.upsert(Notebook(name = o.getString("name"), color = color,
                        createdAt = if (created > 0) created else System.currentTimeMillis(),
                        paper = o.optInt("paper"), locked = o.optBoolean("locked")))
                }
                val pages = o.optJSONArray("pages") ?: JSONArray()
                for (j in 0 until pages.length()) {
                    val p = pages.getJSONObject(j)
                    val imgData = p.optJSONObject("imageData")
                    imgData?.keys()?.forEach { name ->
                        val f = PageImages.file(ctx, name)
                        if (!f.exists()) f.writeBytes(android.util.Base64.decode(imgData.getString(name), android.util.Base64.NO_WRAP))
                    }
                    val note = Note(
                        images = p.optString("images"),
                        title = p.optString("title"), content = p.optString("content"),
                        pinned = p.optBoolean("pinned"), updatedAt = p.optLong("updatedAt", System.currentTimeMillis()),
                        color = p.optInt("color"), label = p.optString("label"),
                        checklist = p.optBoolean("checklist"), reminderAt = p.optLong("reminderAt"),
                        paper = p.optInt("paper"), ink = p.optString("ink"),
                        notebookId = nbId, position = (j + 1).toLong()
                    )
                    inserted += note.copy(id = noteDao.upsert(note))
                }
            }
        }
        PageImages.cleanup(ctx, AppDatabase.get(ctx).noteDao().all())
        inserted.filter { it.reminderAt > System.currentTimeMillis() }.forEach { Reminders.schedule(ctx, it) }
    }
}

data class BackupState(val uri: String?, val auto: Boolean, val lastAt: Long, val lastOk: Boolean, val encrypt: Boolean)

object BackupPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)
    fun read(ctx: Context) = p(ctx).let {
        BackupState(it.getString("uri", null), it.getBoolean("auto", false),
            it.getLong("lastAt", 0), it.getBoolean("lastOk", true), it.getBoolean("encrypt", false))
    }
    fun uri(ctx: Context): String? = p(ctx).getString("uri", null)
    fun setUri(ctx: Context, uri: String?) = p(ctx).edit().putString("uri", uri).apply()
    fun setEncrypt(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("encrypt", on).apply()
    fun setPassword(ctx: Context, pw: String) = p(ctx).edit().putString("pw", SecretStore.wrap(pw)).apply()
    fun clearPassword(ctx: Context) = p(ctx).edit().remove("pw").apply()
    fun password(ctx: Context): String? = p(ctx).getString("pw", null)?.let { SecretStore.unwrap(it) }
    fun setAuto(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("auto", on).apply()
    fun mark(ctx: Context, ok: Boolean) =
        p(ctx).edit().putLong("lastAt", System.currentTimeMillis()).putBoolean("lastOk", ok).apply()
}

object BackupScheduler {
    private const val NAME = "auto_backup"
    fun apply(ctx: Context, on: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (on) wm.enqueueUniquePeriodicWork(
            NAME, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).build()
        ) else wm.cancelUniqueWork(NAME)
    }
}

class BackupWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val uri = BackupPrefs.uri(ctx) ?: return Result.success()
        try {
            Backup.export(ctx, Uri.parse(uri))
            BackupPrefs.mark(ctx, true)
        } catch (e: Exception) {
            BackupPrefs.mark(ctx, false) // lần chạy định kỳ kế tiếp sẽ thử lại
        }
        return Result.success()
    }
}
