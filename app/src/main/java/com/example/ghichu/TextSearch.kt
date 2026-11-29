package com.example.ghichu

import java.text.Normalizer

/** Bản tóm tắt nhẹ của một trang (không có nét vẽ) dùng cho tìm kiếm toàn bộ sổ. */
data class NoteBrief(
    val id: Long, val notebookId: Long, val title: String, val content: String,
    val label: String, val checklist: Boolean, val pinned: Boolean, val updatedAt: Long, val color: Int
)

class SearchHit(val note: NoteBrief, val notebookName: String)

/**
 * Tìm kiếm không phân biệt hoa/thường và KHÔNG phân biệt dấu tiếng Việt
 * (gõ "toi" tìm được "tôi", "đường" tìm bằng "duong").
 */
object TextSearch {
    /** [text] đã bỏ dấu + chữ thường; [map][i] là vị trí của ký tự tương ứng trong chuỗi gốc. */
    class Folded(val text: String, val map: IntArray)

    private fun foldChar(c: Char): String {
        if (c == 'đ' || c == 'Đ') return "d"
        val sb = StringBuilder()
        for (x in Normalizer.normalize(c.toString(), Normalizer.Form.NFD)) {
            if (Character.getType(x) != Character.NON_SPACING_MARK.toInt()) sb.append(x.lowercaseChar())
        }
        return sb.toString()
    }

    fun fold(s: String): Folded {
        val sb = StringBuilder(s.length)
        val idx = ArrayList<Int>(s.length)
        for (i in s.indices) {
            val ch = s[i]
            if (ch.code < 128) { sb.append(ch.lowercaseChar()); idx.add(i) }
            else for (c in foldChar(ch)) { sb.append(c); idx.add(i) }
        }
        return Folded(sb.toString(), idx.toIntArray())
    }

    /** [q] là truy vấn đã qua [fold]. */
    fun matches(n: Note, q: String): Boolean =
        q.isEmpty() || fold(n.title).text.contains(q) || fold(n.plainText()).text.contains(q) ||
            fold(n.label).text.contains(q)

    fun matches(b: NoteBrief, q: String): Boolean {
        if (q.isEmpty()) return false
        val body = if (b.checklist) fromChecklist(b.content) else b.content
        return fold(b.title).text.contains(q) || fold(body).text.contains(q) || fold(b.label).text.contains(q)
    }

    /** Các đoạn trong [text] (theo chỉ số của chuỗi gốc) khớp với truy vấn đã fold [q]. */
    fun ranges(text: String, q: String): List<IntRange> {
        if (q.isEmpty()) return emptyList()
        val f = fold(text)
        val out = ArrayList<IntRange>()
        var from = 0
        while (true) {
            val i = f.text.indexOf(q, from)
            if (i < 0) break
            val start = f.map[i]
            var end = f.map[i + q.length - 1] + 1
            while (end < text.length && Character.getType(text[end]) == Character.NON_SPACING_MARK.toInt()) end++
            out += start until end
            from = i + q.length
        }
        return out
    }
}
