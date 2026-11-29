package com.example.ghichu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/** Một ảnh đặt trên trang giấy. Vị trí và kích thước tính theo dp, gốc là góc trên-trái của tờ giấy. */
data class PageImage(val file: String, val x: Float, val y: Float, val w: Float, val h: Float) {
    val right get() = x + w
    val bottom get() = y + h
}

/** Chuỗi lưu trong cột `images`: "tệp|x|y|rộng|cao" ngăn cách bằng ';'. */
fun decodeImages(s: String): List<PageImage> = s.split(';').mapNotNull {
    val p = it.split('|')
    if (p.size != 5) return@mapNotNull null
    val v = p.drop(1).map { f -> f.toFloatOrNull() ?: return@mapNotNull null }
    PageImage(p[0], v[0], v[1], v[2], v[3])
}

fun encodeImages(list: List<PageImage>): String =
    list.joinToString(";") { "${it.file}|${it.x}|${it.y}|${it.w}|${it.h}" }

/** Ảnh cuối cùng nằm thấp tới đâu (dp), để trang tự dài ra. */
fun imagesBottom(list: List<PageImage>): Float = list.maxOfOrNull { it.bottom } ?: 0f

/**
 * Ảnh chèn vào trang (từ camera hoặc thư viện): được thu nhỏ (cạnh dài tối đa 1600 px), xoay đúng chiều
 * theo EXIF rồi lưu thành JPEG trong bộ nhớ riêng của app. Ghi chú chỉ giữ tên tệp.
 */
object PageImages {
    private const val MAX_DIM = 1600
    private const val DEFAULT_W = 260f

    fun dir(ctx: Context) = File(ctx.filesDir, "page_images").apply { mkdirs() }
    fun file(ctx: Context, name: String) = File(dir(ctx), File(name).name) // File(name).name chặn "../"

    /** Nhập ảnh từ [uri]; null nếu không đọc được. Gọi ngoài luồng chính. */
    fun import(ctx: Context, uri: Uri): PageImage? {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_DIM) sample *= 2
        var bmp = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        val rot = try {
            cr.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) { 0f }

        val m = Matrix()
        if (rot != 0f) m.postRotate(rot)
        val big = max(bmp.width, bmp.height)
        if (big > MAX_DIM) { val s = MAX_DIM.toFloat() / big; m.postScale(s, s) }
        // Nền trắng để ảnh PNG trong suốt không bị đen khi lưu JPEG.
        val out = Bitmap.createBitmap(
            bmp, 0, 0, bmp.width, bmp.height, m, true
        ).let { rotated ->
            val flat = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(rotated, 0f, 0f, null) }
            if (rotated !== bmp) rotated.recycle()
            flat
        }
        bmp.recycle()
        val name = UUID.randomUUID().toString() + ".jpg"
        FileOutputStream(file(ctx, name)).use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val aspect = out.height.toFloat() / out.width
        out.recycle()
        return PageImage(name, 16f, 16f, DEFAULT_W, DEFAULT_W * aspect)
    }

    private fun save(ctx: Context, bmp: Bitmap): String {
        val name = UUID.randomUUID().toString() + ".jpg"
        FileOutputStream(file(ctx, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return name
    }

    /** Xoay ảnh 90° theo chiều kim đồng hồ; trả về ảnh mới (tệp mới) cùng vị trí, rộng/cao đổi chỗ. */
    fun rotate(ctx: Context, im: PageImage): PageImage? {
        val src = load(ctx, im.file, MAX_DIM) ?: return null
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(90f) }, true)
        if (out !== src) src.recycle()
        val name = save(ctx, out); out.recycle()
        var w = im.h; var h = im.w
        if (w > 1000f) { h *= 1000f / w; w = 1000f }
        return PageImage(name, im.x, im.y, w, h)
    }

    /** Cắt ảnh theo tỉ lệ 0..1 (trái, trên, phải, dưới) của ảnh; phần còn lại giữ nguyên vị trí và tỉ lệ. */
    fun crop(ctx: Context, im: PageImage, l: Float, t: Float, r: Float, b: Float): PageImage? {
        val src = load(ctx, im.file, MAX_DIM) ?: return null
        val x = (l * src.width).toInt().coerceIn(0, src.width - 1)
        val y = (t * src.height).toInt().coerceIn(0, src.height - 1)
        val w = ((r - l) * src.width).toInt().coerceIn(1, src.width - x)
        val h = ((b - t) * src.height).toInt().coerceIn(1, src.height - y)
        val out = Bitmap.createBitmap(src, x, y, w, h)
        val name = save(ctx, out)
        if (out !== src) out.recycle()
        src.recycle()
        return PageImage(name, im.x + l * im.w, im.y + t * im.h, im.w * (r - l), im.h * (b - t))
    }

    /** Đọc ảnh đã lưu, cạnh dài không quá [maxDim] px; null nếu tệp không còn. */
    fun load(ctx: Context, name: String, maxDim: Int): Bitmap? {
        val f = file(ctx, name)
        if (!f.exists()) return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        var sample = 1
        while (max(b.outWidth, b.outHeight) / (sample * 2) >= maxDim) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Xóa các ảnh không còn trang nào dùng. */
    fun cleanup(ctx: Context, notes: List<Note>) {
        val used = notes.flatMap { decodeImages(it.images) }.map { it.file }.toSet()
        dir(ctx).listFiles()?.forEach { if (it.name !in used) it.delete() }
    }

    /** Các ảnh của một trang đã nạp sẵn để vẽ vào PDF / ảnh chia sẻ. */
    class Loaded(val items: List<Pair<PageImage, Bitmap>>) {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        fun draw(c: Canvas) = items.forEach { (i, b) -> c.drawBitmap(b, null, RectF(i.x, i.y, i.right, i.bottom), paint) }
        fun recycle() = items.forEach { it.second.recycle() }
    }

    fun loadAll(ctx: Context, images: List<PageImage>, maxDim: Int) =
        Loaded(images.mapNotNull { i -> load(ctx, i.file, maxDim)?.let { i to it } })
}
