package com.example.ghichu.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.abs
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ghichu.PageImage
import com.example.ghichu.decodeImages
import com.example.ghichu.PageImages
import com.example.ghichu.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Các ảnh đặt trên trang. Khi [editable]: chạm để chọn, kéo để di chuyển, kéo góc dưới-phải để đổi cỡ
 * (giữ tỉ lệ), nút × để xóa ảnh khỏi trang. Phải đặt bên trong Box tờ giấy, ngay dưới lớp viết tay.
 */
@Composable
fun ImageLayer(
    images: List<PageImage>,
    selected: String?,
    editable: Boolean,
    onSelect: (String?) -> Unit,
    onChange: (List<PageImage>) -> Unit,
    onRotate: (String) -> Unit,
    onCrop: (String) -> Unit
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val cur by rememberUpdatedState(images)
    val change by rememberUpdatedState(onChange)

    fun edit(file: String, f: (PageImage) -> PageImage) {
        change(cur.map { if (it.file == file) f(it) else it })
    }

    images.forEach { im ->
        key(im.file) {
            val bmp by produceState<ImageBitmap?>(null, im.file) {
                value = withContext(Dispatchers.IO) { PageImages.load(ctx, im.file, 1200)?.asImageBitmap() }
            }
            val isSel = editable && selected == im.file
            Box(
                Modifier.offset(im.x.dp, im.y.dp).size(im.w.dp, im.h.dp)
                    .then(if (isSel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary) else Modifier)
                    .pointerInput(editable) {
                        if (editable) detectTapGestures(onTap = { onSelect(im.file) })
                    }
                    .pointerInput(editable) {
                        if (editable) detectDragGestures(onDragStart = { onSelect(im.file) }) { ch, d ->
                            ch.consume()
                            edit(im.file) { it.copy(x = (it.x + d.x / density).coerceAtLeast(0f), y = (it.y + d.y / density).coerceAtLeast(0f)) }
                        }
                    }
            ) {
                val b = bmp
                if (b != null) {
                    Image(b, null, Modifier.size(im.w.dp, im.h.dp), contentScale = ContentScale.FillBounds)
                } else {
                    Box(Modifier.size(im.w.dp, im.h.dp).background(MaterialTheme.colorScheme.surfaceVariant))
                }
                if (isSel) {
                    // nút xóa (góc trên-phải)
                    Box(
                        Modifier.align(Alignment.TopEnd).offset((-4).dp, 4.dp).size(28.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { onSelect(null); change(cur.filterNot { it.file == im.file }) },
                        Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, stringResource(R.string.remove_image), Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    // xoay 90° (góc trên-trái) và cắt (góc dưới-trái)
                    Box(
                        Modifier.align(Alignment.TopStart).offset(4.dp, 4.dp).size(28.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary).clickable { onRotate(im.file) },
                        Alignment.Center
                    ) { Text("↻", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium) }
                    Box(
                        Modifier.align(Alignment.BottomStart).offset(4.dp, (-4).dp).size(28.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary).clickable { onCrop(im.file) },
                        Alignment.Center
                    ) { Text("✂", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleSmall) }
                    // tay nắm đổi cỡ (góc dưới-phải)
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset((-4).dp, (-4).dp).size(28.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .pointerInput(im.file) {
                                detectDragGestures { ch, d ->
                                    ch.consume()
                                    edit(im.file) {
                                        val w = (it.w + d.x / density).coerceIn(60f, 1000f)
                                        it.copy(w = w, h = w * it.h / it.w)
                                    }
                                }
                            }
                    )
                }
            }
        }
    }
}

/** Hộp thoại cắt ảnh: kéo bốn góc để chọn vùng giữ lại, kéo bên trong để dời vùng chọn. */
@Composable
fun CropDialog(image: PageImage, onDismiss: () -> Unit, onApply: (Float, Float, Float, Float) -> Unit) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, image.file) {
        value = withContext(Dispatchers.IO) { PageImages.load(ctx, image.file, 1400)?.asImageBitmap() }
    }
    var l by androidx.compose.runtime.remember { mutableFloatStateOf(0f) }
    var t by androidx.compose.runtime.remember { mutableFloatStateOf(0f) }
    var r by androidx.compose.runtime.remember { mutableFloatStateOf(1f) }
    var b by androidx.compose.runtime.remember { mutableFloatStateOf(1f) }
    val accent = MaterialTheme.colorScheme.primary

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
                Text(stringResource(R.string.crop_title), style = MaterialTheme.typography.titleMedium)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), Alignment.Center) {
                    val bm = bmp
                    if (bm != null) {
                        val ar = bm.width.toFloat() / bm.height
                        val fitWidth = ar > maxWidth / maxHeight
                        val w = if (fitWidth) maxWidth else maxHeight * ar
                        val h = if (fitWidth) maxWidth / ar else maxHeight
                        Box(Modifier.size(w, h)) {
                            Image(bm, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            var mode = 0
                            Canvas(
                                Modifier.fillMaxSize().pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { o ->
                                            val sw = size.width.toFloat(); val sh = size.height.toFloat()
                                            val rad = 36.dp.toPx()
                                            fun near(cx: Float, cy: Float) = abs(o.x - cx * sw) < rad && abs(o.y - cy * sh) < rad
                                            mode = when {
                                                near(l, t) -> 1
                                                near(r, t) -> 2
                                                near(l, b) -> 3
                                                near(r, b) -> 4
                                                o.x in l * sw..r * sw && o.y in t * sh..b * sh -> 5
                                                else -> 0
                                            }
                                        },
                                        onDragEnd = { mode = 0 }, onDragCancel = { mode = 0 }
                                    ) { ch, d ->
                                        ch.consume()
                                        val dx = d.x / size.width; val dy = d.y / size.height
                                        val min = 0.1f
                                        when (mode) {
                                            1 -> { l = (l + dx).coerceIn(0f, r - min); t = (t + dy).coerceIn(0f, b - min) }
                                            2 -> { r = (r + dx).coerceIn(l + min, 1f); t = (t + dy).coerceIn(0f, b - min) }
                                            3 -> { l = (l + dx).coerceIn(0f, r - min); b = (b + dy).coerceIn(t + min, 1f) }
                                            4 -> { r = (r + dx).coerceIn(l + min, 1f); b = (b + dy).coerceIn(t + min, 1f) }
                                            5 -> {
                                                val cw = r - l; val chh = b - t
                                                l = (l + dx).coerceIn(0f, 1f - cw); r = l + cw
                                                t = (t + dy).coerceIn(0f, 1f - chh); b = t + chh
                                            }
                                        }
                                    }
                                }
                            ) {
                                val dim = Color.Black.copy(alpha = 0.55f)
                                val x0 = l * size.width; val x1 = r * size.width
                                val y0 = t * size.height; val y1 = b * size.height
                                drawRect(dim, Offset.Zero, Size(size.width, y0))
                                drawRect(dim, Offset(0f, y1), Size(size.width, size.height - y1))
                                drawRect(dim, Offset(0f, y0), Size(x0, y1 - y0))
                                drawRect(dim, Offset(x1, y0), Size(size.width - x1, y1 - y0))
                                drawRect(accent, Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(3.dp.toPx()))
                                for ((cx, cy) in listOf(x0 to y0, x1 to y0, x0 to y1, x1 to y1)) {
                                    drawCircle(accent, 10.dp.toPx(), Offset(cx, cy))
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton({ onApply(l, t, r, b) }, enabled = bmp != null) { Text(stringResource(R.string.crop_apply)) }
                }
            }
        }
    }
}

/** Hình thu nhỏ các ảnh của trang trong danh sách trang (tối đa 4, kèm "+N"). */
@Composable
fun ImageThumbs(images: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val list = androidx.compose.runtime.remember(images) { decodeImages(images) }
    if (list.isEmpty()) return
    Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        list.take(4).forEach { im ->
            val bmp by produceState<ImageBitmap?>(null, im.file) {
                value = withContext(Dispatchers.IO) { PageImages.load(ctx, im.file, 200)?.asImageBitmap() }
            }
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        if (list.size > 4) Text("+${list.size - 4}", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
