package com.example.ghichu

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notebooks")
data class Notebook(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 0 = màu mặc định, 1..7 = màu trong bảng màu. */
    @ColumnInfo(defaultValue = "0") val color: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /** Loại giấy mặc định cho trang mới của sổ (xem Note.paper). */
    @ColumnInfo(defaultValue = "0") val paper: Int = 0,
    /** Sổ bị khóa: phải xác thực (vân tay / khóa màn hình) để mở. */
    @ColumnInfo(defaultValue = "0") val locked: Boolean = false
)

data class NotebookInfo(
    @Embedded val notebook: Notebook,
    val pageCount: Int
)
