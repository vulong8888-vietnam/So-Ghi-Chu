package com.example.ghichu.ui

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.ghichu.R

const val PAPER_BLANK = 0
const val PAPER_LINES = 1
const val PAPER_GRID = 2
const val PAPER_DOTS = 3
const val PAPER_MARGIN = 4   // giấy học sinh: dòng kẻ + lề đỏ bên trái
const val PAPER_CORNELL = 5  // Cornell: cột gợi ý bên trái + vùng tóm tắt phía dưới
const val PAPER_COUNT = 6

val PAPER_NAMES = listOf(
    R.string.paper_blank, R.string.paper_lines, R.string.paper_grid,
    R.string.paper_dots, R.string.paper_margin, R.string.paper_cornell
)

private val ACCENT = Color(0xFFE57373).copy(alpha = 0.65f)

/**
 * Vẽ nền giấy phía sau nội dung. [step] là khoảng cách giữa các dòng/ô (px),
 * [offsetY] là vị trí dòng đầu tiên để dòng kẻ khớp với dòng chữ,
 * [anchor] là chiều cao màn hình soạn (px), dùng để đặt vùng tóm tắt của giấy Cornell.
 */
fun Modifier.paper(style: Int, step: Float, offsetY: Float, color: Color, anchor: Float = 0f): Modifier =
    if (style !in PAPER_LINES until PAPER_COUNT || step <= 0f) this else drawBehind {
        val stroke = 1.dp.toPx()
        val w = size.width
        val h = size.height
        val y0 = offsetY % step
        val x0 = step / 2
        fun hLines(until: Float) {
            var y = y0
            while (y < until) { drawLine(color, Offset(0f, y), Offset(w, y), stroke); y += step }
        }
        when (style) {
            PAPER_LINES -> hLines(h)
            PAPER_GRID -> {
                hLines(h)
                var x = x0
                while (x < w) { drawLine(color, Offset(x, 0f), Offset(x, h), stroke); x += step }
            }
            PAPER_DOTS -> {
                var y = y0
                while (y < h) {
                    var x = x0
                    while (x < w) { drawCircle(color, 1.4.dp.toPx(), Offset(x, y)); x += step }
                    y += step
                }
            }
            PAPER_MARGIN -> {
                hLines(h)
                val mx = 36.dp.toPx()
                drawLine(ACCENT, Offset(mx, 0f), Offset(mx, h), 1.5.dp.toPx())
            }
            PAPER_CORNELL -> {
                val sumY = (if (anchor > 0f) anchor else h) * 0.82f
                hLines(sumY)
                val cx = w * 0.28f
                drawLine(ACCENT, Offset(cx, 0f), Offset(cx, sumY), 1.5.dp.toPx())
                drawLine(ACCENT, Offset(0f, sumY), Offset(w, sumY), 1.5.dp.toPx())
            }
        }
    }
