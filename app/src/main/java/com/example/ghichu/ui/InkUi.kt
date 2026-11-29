package com.example.ghichu.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ghichu.LiveStroke
import com.example.ghichu.R
import com.example.ghichu.Stroke
import com.example.ghichu.decodeInk
import com.example.ghichu.inkBounds
import kotlin.math.sqrt

const val TOOL_BALLPOINT = 0
const val TOOL_FOUNTAIN = 1
const val TOOL_PENCIL = 2
const val TOOL_MARKER = 3
const val TOOL_HIGHLIGHTER = 4
const val TOOL_ERASER = 5
const val TOOL_HAND = 6
const val TOOL_LINE = 7
const val TOOL_RECT = 8
const val TOOL_OVAL = 9
const val PEN_COUNT = 5

private class PenSpec(val widthDp: Float, val alpha: Float, val variable: Boolean, val flat: Boolean)

private val SPECS = listOf(
    PenSpec(2f, 1f, false, false),     // bút bi: nét đều, mảnh
    PenSpec(3.5f, 1f, true, false),    // bút mực: nét to nhỏ theo lực nhấn / tốc độ
    PenSpec(2.5f, 0.7f, false, false), // bút chì: hơi trong
    PenSpec(7f, 0.9f, false, false),   // bút lông: nét dày
    PenSpec(18f, 0.35f, false, true)   // bút dạ quang: bản to, trong suốt, đầu bằng
)

fun penWidth(tool: Int) = SPECS[tool].widthDp

val INK_COLORS: List<Int> = listOf(
    0, // tự động: đen ở nền sáng, trắng ở nền tối
    0xFF1565C0, 0xFFD32F2F, 0xFF2E7D32, 0xFFEF6C00, 0xFF6A1B9A, 0xFF00838F,
    0xFFD81B60, 0xFF5D4037, 0xFF757575, 0xFFFDD835, 0xFFC0CA33, 0xFFFFFFFF
).map { it.toInt() }

/** Vẽ một nét lên canvas. [auto] là màu dùng cho mực tự động. */
fun DrawScope.drawInk(tool: Int, colorInt: Int, widthDp: Float, p: FloatArray, auto: Color) {
    val n = p.size / 3
    if (n == 0) return
    val spec = SPECS[tool.coerceIn(0, PEN_COUNT - 1)]
    val base = if (colorInt == 0) auto else Color(colorInt)
    val c = base.copy(alpha = base.alpha * spec.alpha)
    val w = widthDp.dp.toPx()
    fun x(i: Int) = p[3 * i].dp.toPx()
    fun y(i: Int) = p[3 * i + 1].dp.toPx()
    if (n == 1) {
        drawCircle(c, w * (if (spec.variable) 0.5f * (0.35f + 0.9f * p[2]) else 0.5f), Offset(x(0), y(0)))
        return
    }
    if (spec.variable) {
        for (i in 1 until n) {
            val pr = (p[3 * i + 2] + p[3 * i - 1]) / 2
            drawLine(c, Offset(x(i - 1), y(i - 1)), Offset(x(i), y(i)), w * (0.35f + 0.9f * pr), StrokeCap.Round)
        }
    } else {
        val path = Path()
        path.moveTo(x(0), y(0))
        for (i in 1 until n) {
            path.quadraticTo(x(i - 1), y(i - 1), (x(i - 1) + x(i)) / 2, (y(i - 1) + y(i)) / 2)
        }
        path.lineTo(x(n - 1), y(n - 1))
        drawPath(
            path, c,
            style = DrawStroke(w, cap = if (spec.flat) StrokeCap.Butt else StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Lớp viết tay phủ lên trang. Khi [interactive] = true nó nhận thao tác chạm và báo qua
 * [onDown]/[onMove]/[onUp] (toạ độ dp, độ nhấn 0..1); ngược lại để cảm ứng xuyên qua (cuộn / gõ chữ).
 */
@Composable
fun InkLayer(
    strokes: List<Stroke>,
    live: State<LiveStroke?>,
    interactive: Boolean,
    gestureKey: Any,
    onDown: (Float, Float, Float) -> Unit,
    onMove: (Float, Float, Float) -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val auto = MaterialTheme.colorScheme.onSurface
    val input = if (!interactive) Modifier else Modifier.pointerInput(gestureKey) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val d = density
            var lastX = down.position.x
            var lastY = down.position.y
            var lastT = down.uptimeMillis
            var smooth = 0.6f
            onDown(lastX / d, lastY / d, smooth)
            while (true) {
                val event = awaitPointerEvent()
                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) { ch.consume(); break }
                val pos = ch.position
                val dt = (ch.uptimeMillis - lastT).coerceAtLeast(1L)
                val speed = sqrt((pos.x - lastX) * (pos.x - lastX) + (pos.y - lastY) * (pos.y - lastY)) / dt
                smooth = if (ch.type == PointerType.Stylus && ch.pressure > 0f) ch.pressure.coerceIn(0.1f, 1f)
                else smooth * 0.8f + (1f - (speed / 3f).coerceIn(0f, 1f)).coerceIn(0.15f, 1f) * 0.2f
                lastX = pos.x; lastY = pos.y; lastT = ch.uptimeMillis
                onMove(pos.x / d, pos.y / d, smooth)
                ch.consume()
            }
            onUp()
        }
    }
    Canvas(modifier.then(input)) {
        strokes.forEach { drawInk(it.tool, it.color, it.width, it.pts, auto) }
        live.value?.let { l ->
            if (l.version >= 0) drawInk(l.tool, l.color, l.width, l.points(), auto)
        }
    }
}

@Composable
private fun Swatch(color: Int, selected: Boolean, onClick: () -> Unit, desc: String) {
    val fill = if (color == 0) MaterialTheme.colorScheme.onSurface else Color(color)
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(fill)
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                CircleShape
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc }
    )
}

/** Thanh công cụ viết tay: chọn bút, màu mực, cỡ nét, hoàn tác/làm lại. */
@Composable
fun PenPanel(
    tool: Int, onTool: (Int) -> Unit,
    color: Int, onColor: (Int) -> Unit,
    custom: Int, onCustom: (Int) -> Unit,
    sizeMul: Float, onSize: (Float) -> Unit,
    canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    val names = listOf(
        R.string.pen_ballpoint, R.string.pen_fountain, R.string.pen_pencil, R.string.pen_marker,
        R.string.pen_highlighter, R.string.pen_eraser, R.string.pen_hand,
        R.string.shape_line, R.string.shape_rect, R.string.shape_oval
    )
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, r ->
                FilterChip(selected = tool == i, onClick = { onTool(i) }, label = { Text(stringResource(r)) })
            }
        }
        if (tool in 0 until PEN_COUNT || tool >= TOOL_LINE) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                if (color !in INK_COLORS) Swatch(color, true, {}, stringResource(R.string.ink_custom))
                INK_COLORS.forEachIndexed { i, c ->
                    Swatch(c, color == c, { onColor(c) }, stringResource(R.string.ink_color_n, i + 1))
                }
                Box(
                    Modifier.size(32.dp).clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                            )
                        )
                        .clickable { showPicker = true }
                        .semantics { contentDescription = "" }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pen_size), style = MaterialTheme.typography.labelMedium)
            Slider(sizeMul, onSize, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = 0.5f..3f)
            TextButton(onUndo, enabled = canUndo) { Text("↶", style = MaterialTheme.typography.titleLarge) }
            TextButton(onRedo, enabled = canRedo) { Text("↷", style = MaterialTheme.typography.titleLarge) }
        }
    }
    if (showPicker) {
        ColorPickerDialog(
            initial = if (color != 0) color else custom,
            onDismiss = { showPicker = false },
            onPick = { onCustom(it); onColor(it); showPicker = false }
        )
    }
}

@Composable
private fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val init = Color(initial)
    var r by remember { mutableFloatStateOf(init.red * 255) }
    var g by remember { mutableFloatStateOf(init.green * 255) }
    var b by remember { mutableFloatStateOf(init.blue * 255) }
    val current = Color(r.toInt(), g.toInt(), b.toInt())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ink_custom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(40.dp).clip(CircleShape).background(current))
                Row(verticalAlignment = Alignment.CenterVertically) { Text("R"); Slider(r, { r = it }, valueRange = 0f..255f) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("G"); Slider(g, { g = it }, valueRange = 0f..255f) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("B"); Slider(b, { b = it }, valueRange = 0f..255f) }
            }
        },
        confirmButton = { TextButton({ onPick(current.toArgb()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Hình thu nhỏ của nét viết tay, co vừa khung và căn giữa. */
@Composable
fun InkThumbnail(ink: String, modifier: Modifier = Modifier) {
    val strokes = remember(ink) { decodeInk(ink) }
    if (strokes.isEmpty()) return
    val b = remember(strokes) { inkBounds(strokes) }
    val auto = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val bw = (b[2] - b[0]).coerceAtLeast(1f).dp.toPx()
        val bh = (b[3] - b[1]).coerceAtLeast(1f).dp.toPx()
        val s = minOf(size.width / bw, size.height / bh, 1.5f)
        val ox = (size.width - bw * s) / 2
        val oy = (size.height - bh * s) / 2
        val tx = -b[0].dp.toPx()
        val ty = -b[1].dp.toPx()
        withTransform({
            translate(ox, oy)
            scale(s, s, pivot = Offset.Zero)
            translate(tx, ty)
        }) {
            strokes.forEach { drawInk(it.tool, it.color, it.width, it.pts, auto) }
        }
    }
}
