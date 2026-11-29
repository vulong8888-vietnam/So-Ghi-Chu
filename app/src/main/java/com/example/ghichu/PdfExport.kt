package com.example.ghichu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import com.example.ghichu.ui.LIGHT_NOTE_COLORS
import com.example.ghichu.ui.PAPER_CORNELL
import com.example.ghichu.ui.PAPER_DOTS
import com.example.ghichu.ui.PAPER_GRID
import com.example.ghichu.ui.PAPER_LINES
import com.example.ghichu.ui.PAPER_MARGIN
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Xuất các trang ra PDF (khổ A4). Mỗi trang giấy được vẽ như trên màn hình (chữ, loại giấy, nét viết tay)
 * rồi phóng cho vừa bề ngang A4; trang dài sẽ được cắt sang nhiều trang PDF.
 */
object PdfExport {
    private const val PW = 595
    private const val PH = 842
    private const val M = 36f
    private const val BASE_W = 340f   // bề ngang trang giấy trên điện thoại (dp)
    internal const val LINE = 28f      // khoảng cách dòng (dp), khớp với màn hình soạn
    private val ALPHA = floatArrayOf(1f, 1f, 0.7f, 0.9f, 0.35f)

    suspend fun write(ctx: Context, uri: Uri, notes: List<Note>) = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            var pageNo = 1
            for (n in notes) pageNo = renderNote(ctx, doc, n, pageNo)
            if (notes.isEmpty()) doc.finishPage(doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, 1).create()))
            val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri")
            out.use { doc.writeTo(it) }
        } finally { doc.close() }
    }

    /** Kết quả dàn trang một ghi chú theo đơn vị dp (dùng chung cho PDF và ảnh chia sẻ). */
    internal class PageLayout(
        val strokes: List<Stroke>, val images: List<PageImage>, val maxX: Float,
        val titleLayout: StaticLayout?, val titleH: Float, val headerH: Float,
        val meta: String, val metaPaint: TextPaint,
        val bodyLayout: StaticLayout, val padStart: Float, val bodyH: Float, val ascent: Float
    )

    internal fun layout(n: Note): PageLayout {
        val strokes = decodeInk(n.ink)
        var maxX = BASE_W
        for (s in strokes) for (i in 0 until s.count) maxX = max(maxX, s.pts[3 * i] + 8f)
        val images = decodeImages(n.images)
        for (im in images) maxX = max(maxX, im.right + 8f)
        val padStart = if (n.paper == PAPER_MARGIN) 44f else 0f

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = 0xFF666666.toInt() }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; color = Color.BLACK }

        val titleLayout = if (n.title.isNotBlank())
            StaticLayout.Builder.obtain(n.title, 0, n.title.length, titlePaint, maxX.toInt()).build() else null
        val meta = buildString {
            append(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(n.updatedAt)))
            if (n.label.isNotBlank()) append("   #").append(n.label)
        }
        val titleH = titleLayout?.height?.toFloat() ?: 0f
        val headerH = titleH + 30f

        val text = if (n.checklist) parseChecklist(n.content)
            .joinToString("\n") { (if (it.checked) "☑ " else "☐ ") + it.text } else n.content
        val fm = bodyPaint.fontMetrics
        val bodyLayout = StaticLayout.Builder
            .obtain(text, 0, text.length, bodyPaint, (maxX - padStart).toInt().coerceAtLeast(50))
            .setLineSpacing(LINE - (fm.descent - fm.ascent), 1f).setIncludePad(false).build()

        val bodyH = max(max(bodyLayout.height.toFloat(), max(inkBottom(strokes), imagesBottom(images)) + 40f), 160f)
        return PageLayout(strokes, images, maxX, titleLayout, titleH, headerH, meta, metaPaint, bodyLayout, padStart, bodyH, fm.ascent)
    }

    private fun renderNote(ctx: Context, doc: PdfDocument, n: Note, firstPageNo: Int): Int {
        var pageNo = firstPageNo
        val l = layout(n)
        val imgs = PageImages.loadAll(ctx, l.images, 1400)
        val contentW = PW - 2 * M
        val sc = contentW / l.maxX                 // dp -> pt
        val contentH = (PH - 2 * M) / sc           // chiều cao nội dung mỗi trang PDF (dp)
        val slices = ceil((l.headerH + l.bodyH) / contentH).toInt().coerceAtLeast(1)
        val paperH = slices * contentH - l.headerH
        val sumY = (slices - 1) * contentH + 0.82f * contentH - l.headerH
        val bg = LIGHT_NOTE_COLORS.getOrNull(n.color - 1)?.toInt()

        for (k in 0 until slices) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNo++).create())
            val c = page.canvas
            if (bg != null) c.drawColor(bg)
            c.save()
            c.translate(M, M)
            c.clipRect(0f, 0f, contentW, PH - 2 * M)
            c.scale(sc, sc)
            c.translate(0f, -k * contentH)

            l.titleLayout?.draw(c)
            c.drawText(l.meta, 0f, l.titleH + 16f, l.metaPaint)

            c.save()
            c.translate(0f, l.headerH)
            drawPaper(c, n.paper, l.maxX, paperH, -l.ascent + 4f, LINE, sumY)
            c.save(); c.translate(l.padStart, 0f); l.bodyLayout.draw(c); c.restore()
            imgs.draw(c)
            l.strokes.forEach { drawStroke(c, it) }
            c.restore()

            c.restore()
            doc.finishPage(page)
        }
        imgs.recycle()
        return pageNo
    }

    internal fun drawPaper(c: Canvas, kind: Int, w: Float, h: Float, y0: Float, step: Float, sumY: Float) {
        if (kind !in PAPER_LINES..PAPER_CORNELL) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000; strokeWidth = 1f; style = Paint.Style.STROKE }
        val accent = Paint(p).apply { color = 0xA6E57373.toInt(); strokeWidth = 1.5f }
        val endY = if (kind == PAPER_CORNELL) sumY else h
        fun hLines() { var y = y0; while (y < endY) { c.drawLine(0f, y, w, y, p); y += step } }
        when (kind) {
            PAPER_LINES -> hLines()
            PAPER_GRID -> {
                hLines()
                var x = step / 2
                while (x < w) { c.drawLine(x, 0f, x, h, p); x += step }
            }
            PAPER_DOTS -> {
                val dot = Paint(p).apply { style = Paint.Style.FILL }
                var y = y0
                while (y < h) {
                    var x = step / 2
                    while (x < w) { c.drawCircle(x, y, 1.4f, dot); x += step }
                    y += step
                }
            }
            PAPER_MARGIN -> { hLines(); c.drawLine(36f, 0f, 36f, h, accent) }
            PAPER_CORNELL -> {
                hLines()
                c.drawLine(w * 0.28f, 0f, w * 0.28f, sumY, accent)
                c.drawLine(0f, sumY, w, sumY, accent)
            }
        }
    }

    internal fun drawStroke(c: Canvas, s: Stroke) {
        val n = s.count
        if (n == 0) return
        val t = s.tool.coerceIn(0, 4)
        val base = if (s.color == 0) Color.BLACK else s.color
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = base
            alpha = (Color.alpha(base) * ALPHA[t]).roundToInt()
            style = Paint.Style.STROKE
            strokeWidth = s.width
            strokeCap = if (t == 4) Paint.Cap.BUTT else Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val p = s.pts
        if (n == 1) {
            paint.style = Paint.Style.FILL
            c.drawCircle(p[0], p[1], s.width / 2, paint)
            return
        }
        if (t == 1) { // bút mực: bề ngang nét thay đổi theo lực nhấn
            for (i in 1 until n) {
                paint.strokeWidth = s.width * (0.35f + 0.9f * (p[3 * i + 2] + p[3 * i - 1]) / 2)
                c.drawLine(p[3 * i - 3], p[3 * i - 2], p[3 * i], p[3 * i + 1], paint)
            }
        } else {
            val path = Path()
            path.moveTo(p[0], p[1])
            for (i in 1 until n) {
                path.quadTo(
                    p[3 * i - 3], p[3 * i - 2],
                    (p[3 * i - 3] + p[3 * i]) / 2, (p[3 * i - 2] + p[3 * i + 1]) / 2
                )
            }
            path.lineTo(p[3 * (n - 1)], p[3 * (n - 1) + 1])
            c.drawPath(path, paint)
        }
    }
}
