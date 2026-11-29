package com.example.ghichu

/** Danh sách việc lưu trong `content`: mỗi dòng bắt đầu bằng "[ ] " hoặc "[x] ". */
data class CheckItem(val text: String, val checked: Boolean)

fun parseChecklist(c: String): List<CheckItem> =
    if (c.isEmpty()) emptyList() else c.split("\n").map {
        if (it.startsWith("[x] ")) CheckItem(it.removePrefix("[x] "), true)
        else CheckItem(it.removePrefix("[ ] "), false)
    }

fun serializeChecklist(l: List<CheckItem>): String =
    l.joinToString("\n") { (if (it.checked) "[x] " else "[ ] ") + it.text }

fun toChecklist(text: String): String {
    val lines = text.lines().filter { it.isNotBlank() }
    return serializeChecklist(
        if (lines.isEmpty()) listOf(CheckItem("", false)) else lines.map { CheckItem(it.trim(), false) }
    )
}

fun fromChecklist(c: String): String = parseChecklist(c).joinToString("\n") { it.text }

fun Note.plainText(): String = if (checklist) fromChecklist(content) else content
fun Note.isEmptyNote(): Boolean = title.isBlank() && plainText().isBlank() && ink.isEmpty() && images.isEmpty()
