package com.example.ghichu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.ghichu.ui.LIGHT_NOTE_COLORS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/** Vẽ một trang thành ảnh PNG (giống bản PDF: chữ, loại giấy, màu trang, nét viết tay) để chia sẻ. */
object ImageExport {
    private const val PAD = 16f        // lề quanh trang (dp)
    private const val TARGET_W = 1080  // bề ngang ảnh mong muốn (px)
    private const val MAX_H = 8000     // giới hạn chiều cao ảnh để tránh thiếu bộ nhớ

    suspend fun renderToCache(ctx: Context, n: Note): Uri = withContext(Dispatchers.IO) {
        val l = PdfExport.layout(n)
        val wDp = l.maxX + 2 * PAD
        val hDp = l.headerH + l.bodyH + 2 * PAD
        var sc = TARGET_W / wDp
        if (hDp * sc > MAX_H) sc = MAX_H / hDp  // trang rất dài: thu nhỏ lại cho vừa

        val bmp = Bitmap.createBitmap(
            (wDp * sc).roundToInt().coerceAtLeast(1), (hDp * sc).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val imgs = PageImages.loadAll(ctx, l.images, 1600)
        try {
            val c = Canvas(bmp)
            c.drawColor(LIGHT_NOTE_COLORS.getOrNull(n.color - 1)?.toInt() ?: Color.WHITE)
            c.scale(sc, sc)
            c.translate(PAD, PAD)

            l.titleLayout?.draw(c)
            c.drawText(l.meta, 0f, l.titleH + 16f, l.metaPaint)

            c.save()
            c.translate(0f, l.headerH)
            PdfExport.drawPaper(c, n.paper, l.maxX, l.bodyH, -l.ascent + 4f, PdfExport.LINE, l.bodyH * 0.82f)
            c.save(); c.translate(l.padStart, 0f); l.bodyLayout.draw(c); c.restore()
            imgs.draw(c)
            l.strokes.forEach { PdfExport.drawStroke(c, it) }
            c.restore()

            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // dọn ảnh chia sẻ cũ
            val file = File(dir, "ghichu-${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        } finally { bmp.recycle(); imgs.recycle() }
    }
}
