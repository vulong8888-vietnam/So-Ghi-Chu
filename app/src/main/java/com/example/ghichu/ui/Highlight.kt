package com.example.ghichu.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.example.ghichu.TextSearch

/** Tô nền các đoạn khớp với truy vấn [q] (đã fold bằng [TextSearch.fold]). */
fun highlightText(text: String, q: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    TextSearch.ranges(text, q).forEach { addStyle(SpanStyle(background = color), it.first, it.last + 1) }
}

/** Đoạn trích quanh chỗ khớp đầu tiên, có tô nền; null nếu không có chỗ nào khớp. */
fun snippet(text: String, q: String, color: Color, before: Int = 40, after: Int = 110): AnnotatedString? {
    val ranges = TextSearch.ranges(text, q)
    val first = ranges.firstOrNull() ?: return null
    val start = maxOf(0, first.first - before)
    val end = minOf(text.length, first.last + 1 + after)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < text.length) "…" else ""
    val body = text.substring(start, end).replace('\n', ' ')
    return buildAnnotatedString {
        append(prefix + body + suffix)
        for (r in ranges) {
            if (r.first >= start && r.last < end) {
                addStyle(SpanStyle(background = color), r.first - start + prefix.length, r.last + 1 - start + prefix.length)
            }
        }
    }
}
