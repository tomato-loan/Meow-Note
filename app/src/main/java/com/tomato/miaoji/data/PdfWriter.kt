package com.tomato.miaoji.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 导出 PDF：A4 纸张，按 Markdown 块排版，标题、列表、引用、代码、表格和图片分别处理，超页自动分页
class PdfWriter(private val imageFile: (String) -> File) {
    private val pageW = 595
    private val pageH = 842
    private val margin = 56f
    private val width = (pageW - margin * 2).toInt()

    private val body =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11.5f
            color = 0xFF1F2328.toInt()
        }
    private val dim =
        TextPaint(body).apply {
            color = 0xFF6A7178.toInt()
            textSize = 9.5f
        }
    private val mono =
        TextPaint(body).apply {
            typeface = Typeface.MONOSPACE
            textSize = 9.5f
        }
    private val accent = 0xFF2F5FA8.toInt()

    private lateinit var doc: PdfDocument
    private var page: PdfDocument.Page? = null
    private var y = 0f
    private var pageNo = 0
    private var footer = ""

    private fun heading(level: Int) =
        TextPaint(body).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize =
                when (level) {
                    1 -> 20f
                    2 -> 16.5f
                    3 -> 14f
                    else -> 12.5f
                }
        }

    private fun layout(text: CharSequence, paint: TextPaint, w: Int = width): StaticLayout =
        if (Build.VERSION.SDK_INT >= 23)
            StaticLayout.Builder.obtain(text, 0, text.length, paint, w)
                .setLineSpacing(0f, 1.35f)
                .setIncludePad(false)
                .build()
        else
            @Suppress("DEPRECATION")
            StaticLayout(text, paint, w, Layout.Alignment.ALIGN_NORMAL, 1.35f, 0f, false)

    private fun newPage() {
        page?.let { finishPage(it) }
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        y = margin
    }

    private fun finishPage(p: PdfDocument.Page) {
        p.canvas.drawText("$footer    $pageNo", margin, pageH - 28f, dim)
        doc.finishPage(p)
    }

    private val canvas: Canvas
        get() = page!!.canvas

    private fun room(h: Float) {
        if (y + h > pageH - margin) newPage()
    }

    // 逐行绘制，跨页时在行边界断开
    private fun draw(
        l: StaticLayout,
        x: Float = margin,
        before: Float = 0f,
        bar: Int? = null,
        box: Int? = null,
    ) {
        y += before
        var line = 0
        while (line < l.lineCount) {
            room((l.getLineBottom(line) - l.getLineTop(line)).toFloat())
            val top = l.getLineTop(line)
            var last = line
            while (
                last + 1 < l.lineCount && y + (l.getLineBottom(last + 1) - top) <= pageH - margin
            ) last++
            val h = (l.getLineBottom(last) - top).toFloat()
            if (box != null)
                canvas.drawRoundRect(
                    RectF(x - 8f, y - 4f, x + l.width + 8f, y + h + 4f),
                    6f,
                    6f,
                    Paint().apply { color = box },
                )
            if (bar != null)
                canvas.drawRect(x - 12f, y, x - 9f, y + h, Paint().apply { color = bar })
            canvas.save()
            canvas.translate(x, y - top)
            canvas.clipRect(0f, top.toFloat(), l.width.toFloat(), (top + h))
            l.draw(canvas)
            canvas.restore()
            y += h
            line = last + 1
        }
    }

    fun write(note: Note, out: OutputStream) {
        doc = PdfDocument()
        pageNo = 0
        page = null
        footer = note.title.ifBlank { "喵记笔记" }.take(30)
        newPage()
        if (note.title.isNotBlank()) draw(layout(note.title, heading(1).apply { textSize = 24f }))
        draw(
            layout(
                "修改于 " +
                    SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(Date(note.updated)) +
                    "    ${Blocks.wordCount(note)} 字",
                dim,
            ),
            before = 6f,
        )
        y += 14f
        for (b in note.md) {
            when (b) {
                is Md.Heading ->
                    draw(layout(Markdown.strip(b.text), heading(b.level)), before = 12f)
                is Md.Para -> draw(layout(Markdown.strip(b.text), body), before = 6f)
                is Md.Quote ->
                    draw(
                        layout(
                            Markdown.strip(b.text),
                            TextPaint(body).apply { color = 0xFF4A5058.toInt() },
                            width - 16,
                        ),
                        x = margin + 16f,
                        before = 6f,
                        bar = accent,
                    )
                is Md.Item -> {
                    val mark =
                        when {
                            b.task -> if (b.done) "☑ " else "☐ "
                            b.ordered -> "${b.number}. "
                            else -> "•  "
                        }
                    draw(
                        layout(mark + Markdown.strip(b.text), body, width - 14 * (b.indent + 1)),
                        x = margin + 14f * b.indent,
                        before = 3f,
                    )
                }
                is Md.Code ->
                    draw(
                            layout(b.text.ifEmpty { " " }, mono, width - 16),
                            x = margin + 8f,
                            before = 10f,
                            box = 0xFFF2F4F7.toInt(),
                        )
                        .also { y += 6f }
                is Md.Table ->
                    draw(
                        layout(
                            (listOf(b.head) + b.rows).joinToString("\n") { r ->
                                r.joinToString("    ") { Markdown.strip(it) }
                            },
                            mono,
                        ),
                        before = 8f,
                    )
                is Md.Rule -> {
                    room(16f)
                    y += 8f
                    canvas.drawLine(
                        margin,
                        y,
                        pageW - margin,
                        y,
                        Paint().apply {
                            color = 0xFFD0D5DB.toInt()
                            strokeWidth = 0.8f
                        },
                    )
                    y += 8f
                }
                is Md.Image -> image(b.src)
            }
        }
        page?.let { finishPage(it) }
        page = null
        try {
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    private fun image(src: String) {
        val f = imageFile(src)
        if (!f.exists()) return
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) return
        var s = 1
        while (o.outWidth / (s * 2) >= 1200) s *= 2
        val bmp: Bitmap =
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
                ?: return
        val w = width.toFloat()
        var h = w * bmp.height / bmp.width
        val maxH = pageH - margin * 2
        val dw = if (h > maxH) w * maxH / h else w
        h = h.coerceAtMost(maxH)
        y += 8f
        room(h)
        canvas.drawBitmap(
            bmp,
            null,
            RectF(margin, y, margin + dw, y + h),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        y += h + 8f
        bmp.recycle()
    }
}
