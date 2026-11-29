package com.example.ghichu

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NotebookDao {
    @Query(
        "SELECT n.*, (SELECT COUNT(*) FROM notes WHERE notebookId = n.id) AS pageCount " +
            "FROM notebooks n ORDER BY n.createdAt, n.id"
    )
    fun observeAll(): Flow<List<NotebookInfo>>

    @Query("SELECT * FROM notebooks WHERE id = :id")
    suspend fun get(id: Long): Notebook?

    @Query("SELECT * FROM notebooks ORDER BY createdAt, id")
    suspend fun all(): List<Notebook>

    @Upsert
    suspend fun upsert(notebook: Notebook): Long

    @Delete
    suspend fun delete(notebook: Notebook)
}
