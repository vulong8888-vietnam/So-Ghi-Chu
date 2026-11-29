package com.example.ghichu

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    /** Các trang của một sổ, theo thứ tự trang (ghim lên đầu, rồi theo thứ tự tạo). */
    @Query(
        "SELECT * FROM notes WHERE notebookId = :notebookId AND (:label = '' OR label = :label) " +
            "ORDER BY pinned DESC, position ASC, id ASC"
    )
    fun observe(notebookId: Long, label: String): Flow<List<Note>>

    /** Bản nhẹ (không có nét vẽ) của mọi trang, để tìm kiếm trong tất cả các sổ. */
    @Query("SELECT id, notebookId, title, content, label, checklist, pinned, updatedAt, color FROM notes ORDER BY updatedAt DESC")
    fun briefs(): Flow<List<NoteBrief>>

    @Query("SELECT DISTINCT label FROM notes WHERE notebookId = :notebookId AND label != '' ORDER BY label")
    fun labels(notebookId: Long): Flow<List<String>>

    @Query("SELECT * FROM notes WHERE notebookId = :notebookId ORDER BY pinned DESC, position ASC, id ASC")
    suspend fun inNotebook(notebookId: Long): List<Note>

    @Query("SELECT COALESCE(MAX(position), 0) FROM notes WHERE notebookId = :notebookId")
    suspend fun maxPosition(notebookId: Long): Long

    @Query("UPDATE notes SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Long)

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: Long): Note?

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<Note>

    /** Trang này có thuộc sổ đã khóa không (dùng để ẩn nội dung thông báo nhắc nhở). */
    @Query("SELECT COALESCE((SELECT locked FROM notebooks WHERE id = (SELECT notebookId FROM notes WHERE id = :noteId)), 0)")
    suspend fun isLocked(noteId: Long): Boolean

    @Query("SELECT * FROM notes WHERE reminderAt > :now")
    suspend fun upcoming(now: Long): List<Note>

    @Query("SELECT * FROM notes WHERE notebookId = :notebookId AND reminderAt > 0")
    suspend fun withReminders(notebookId: Long): List<Note>

    @Query("DELETE FROM notes WHERE notebookId = :notebookId")
    suspend fun deleteAllIn(notebookId: Long)

    @Query("SELECT * FROM notes ORDER BY id")
    suspend fun all(): List<Note>

    @Upsert
    suspend fun upsert(note: Note): Long

    @Delete
    suspend fun delete(note: Note)
}
