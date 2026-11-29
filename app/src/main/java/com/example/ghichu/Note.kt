package com.example.ghichu

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "notes", indices = [Index("notebookId")])
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val content: String = "",
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    /** 0 = mặc định, 1..7 = màu trong bảng màu. */
    @ColumnInfo(defaultValue = "0") val color: Int = 0,
    @ColumnInfo(defaultValue = "''") val label: String = "",
    @ColumnInfo(defaultValue = "0") val checklist: Boolean = false,
    /** Thời điểm nhắc (epoch ms); 0 = không nhắc. */
    @ColumnInfo(defaultValue = "0") val reminderAt: Long = 0,
    /** Sổ chứa trang này. */
    @ColumnInfo(defaultValue = "1") val notebookId: Long = 0,
    /** Loại giấy: 0 trắng, 1 kẻ dòng, 2 kẻ ô, 3 chấm. */
    @ColumnInfo(defaultValue = "0") val paper: Int = 0,
    /** Nét viết tay (xem Ink.kt); rỗng = không có. */
    @ColumnInfo(defaultValue = "''") val ink: String = "",
    /** Thứ tự trang trong sổ (nhỏ trước). */
    @ColumnInfo(defaultValue = "0") val position: Long = 0,
    /** Ảnh đặt trên trang (xem PageImages.kt); rỗng = không có. */
    @ColumnInfo(defaultValue = "''") val images: String = ""
)
