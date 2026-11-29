package com.example.ghichu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Một nét viết tay. Toạ độ tính bằng dp trong hệ toạ độ của trang (nên không phụ thuộc mật độ màn hình).
 * [pts] là dãy phẳng (x, y, độ nhấn 0..1) cho mỗi điểm. [color] = 0 nghĩa là "mực tự động" (đổi theo giao diện sáng/tối).
 */
class Stroke(val tool: Int, val color: Int, val width: Float, val pts: FloatArray) {
    val count get() = pts.size / 3
}

/** Nét đang được vẽ; [version] tăng mỗi khi thêm điểm để canvas vẽ lại. */
class LiveStroke(val tool: Int, val color: Int, val width: Float) {
    private val list = ArrayList<Float>()
    var version by mutableIntStateOf(0)
        private set

    fun add(x: Float, y: Float, p: Float) {
        val n = list.size
        if (n >= 3) {
            val dx = x - list[n - 3]; val dy = y - list[n - 2]
            if (dx * dx + dy * dy < 0.16f) return // bỏ điểm quá sát nhau
        }
        list.add(x); list.add(y); list.add(p)
        version++
    }

    /** Thay toàn bộ điểm (dùng cho hình đang kéo: đường thẳng, chữ nhật, elip). */
    fun set(points: FloatArray) {
        list.clear()
        points.forEach { list.add(it) }
        version++
    }

    fun points(): FloatArray = list.toFloatArray()
    fun toStroke() = Stroke(tool, color, width, points())
}

fun encodeInk(list: List<Stroke>): String = buildString {
    list.forEachIndexed { si, s ->
        if (si > 0) append('\n')
        append(s.tool).append('|').append(s.color).append('|').append((s.width * 10).roundToInt()).append('|')
        for (i in 0 until s.count) {
            if (i > 0) append(';')
            append((s.pts[3 * i] * 10).roundToInt()).append(',')
            append((s.pts[3 * i + 1] * 10).roundToInt()).append(',')
            append((s.pts[3 * i + 2] * 100).roundToInt())
        }
    }
}

fun decodeInk(text: String): List<Stroke> {
    if (text.isEmpty()) return emptyList()
    val out = ArrayList<Stroke>()
    for (line in text.split("\n")) {
        try {
            val parts = line.split("|")
            val pts = parts[3].split(";").flatMap {
                val v = it.split(",")
                listOf(v[0].toInt() / 10f, v[1].toInt() / 10f, v[2].toInt() / 100f)
            }.toFloatArray()
            out += Stroke(parts[0].toInt(), parts[1].toInt(), parts[2].toInt() / 10f, pts)
        } catch (_: Exception) { /* bỏ qua nét hỏng */ }
    }
    return out
}

/** Chiều sâu (dp) của nét thấp nhất, để trang tự dài ra khi viết gần đáy. */
fun inkBottom(list: List<Stroke>): Float {
    var m = 0f
    for (s in list) for (i in 0 until s.count) m = maxOf(m, s.pts[3 * i + 1])
    return m
}

private fun segDist2(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax; val dy = by - ay
    val len2 = dx * dx + dy * dy
    val t = if (len2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
    val cx = ax + t * dx - px; val cy = ay + t * dy - py
    return cx * cx + cy * cy
}

/** Điểm (x, y) với bán kính [r] có chạm vào nét này không (dùng cho tẩy). */
fun Stroke.hits(x: Float, y: Float, r: Float): Boolean {
    val rr = (r + width / 2).let { it * it }
    if (count == 1) return segDist2(x, y, pts[0], pts[1], pts[0], pts[1]) <= rr
    for (i in 1 until count) {
        if (segDist2(x, y, pts[3 * (i - 1)], pts[3 * (i - 1) + 1], pts[3 * i], pts[3 * i + 1]) <= rr) return true
    }
    return false
}

/** Khung bao (minX, minY, maxX, maxY) của các nét, có chừa lề. */
fun inkBounds(list: List<Stroke>): FloatArray {
    var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
    for (s in list) for (i in 0 until s.count) {
        x0 = minOf(x0, s.pts[3 * i]); x1 = maxOf(x1, s.pts[3 * i])
        y0 = minOf(y0, s.pts[3 * i + 1]); y1 = maxOf(y1, s.pts[3 * i + 1])
    }
    if (x0 > x1) return floatArrayOf(0f, 0f, 1f, 1f)
    return floatArrayOf(x0 - 4f, y0 - 4f, x1 + 4f, y1 + 4f)
}

/**
 * Sinh các điểm của hình kéo từ (x0,y0) tới (x1,y1). kind: 0 = đường thẳng, 1 = chữ nhật, 2 = elip.
 * Điểm được chia dày (~4dp) để đường vẫn thẳng và góc vẫn nhọn khi nét được làm mượt.
 */
fun shapePoints(kind: Int, x0: Float, y0: Float, x1: Float, y1: Float): FloatArray {
    val out = ArrayList<Float>()
    fun pt(x: Float, y: Float) { out.add(x); out.add(y); out.add(0.6f) }
    fun seg(ax: Float, ay: Float, bx: Float, by: Float) {
        val n = max(1, ceil(hypot(bx - ax, by - ay) / 4f).toInt())
        for (i in 0..n) { val t = i / n.toFloat(); pt(ax + (bx - ax) * t, ay + (by - ay) * t) }
    }
    when (kind) {
        0 -> seg(x0, y0, x1, y1)
        1 -> { seg(x0, y0, x1, y0); seg(x1, y0, x1, y1); seg(x1, y1, x0, y1); seg(x0, y1, x0, y0) }
        else -> {
            val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
            val rx = kotlin.math.abs(x1 - x0) / 2; val ry = kotlin.math.abs(y1 - y0) / 2
            val n = 72
            for (i in 0..n) { val a = 2 * PI * i / n; pt(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat()) }
        }
    }
    return out.toFloatArray()
}
