package com.noteforme

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.StaticLayout
import android.text.TextPaint
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 페이지 좌표(pt)로 맞춘 캔버스에 그리는 공용 함수들: 화면, 페이지 목록, 썸네일, 내보내기가 같이 씀

private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.6f; color = 0xFFD5DBE6.toInt() }
private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC3C9D4.toInt() }

/** 무지가 아닌 빈 페이지의 줄/모눈/점 */
fun drawPaper(c: Canvas, p: Page) {
    if (p.pdfPage >= 0) return
    when (p.bg) {
        "lined" -> {
            var y = 72f
            while (y < p.h - 24) { c.drawLine(36f, y, p.w - 36f, y, bgPaint); y += 24f }
        }
        "grid" -> {
            var x = 18f
            while (x < p.w) { c.drawLine(x, 0f, x, p.h, bgPaint); x += 18f }
            var y = 18f
            while (y < p.h) { c.drawLine(0f, y, p.w, y, bgPaint); y += 18f }
        }
        "dots" -> {
            var y = 18f
            while (y < p.h) {
                var x = 18f
                while (x < p.w) { c.drawCircle(x, y, 0.9f, dotPaint); x += 18f }
                y += 18f
            }
        }
    }
}

private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG)

fun drawImages(c: Canvas, p: Page) {
    for (im in p.images) Pics.get(im.file)?.let { c.drawBitmap(it, null, RectF(im.x, im.y, im.x + im.w, im.y + im.h), imgPaint) }
}

/** 글상자 글씨. 화면의 BasicTextField와 같은 자리(안쪽 여백 4)와 크기 */
fun drawTextBox(c: Canvas, t: TextBox) {
    if (t.text.isEmpty()) return
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = t.size; color = 0xFF1C1C1E.toInt() }
    val layout = StaticLayout.Builder.obtain(t.text, 0, t.text.length, paint, (t.w - 8).roundToInt().coerceAtLeast(1)).build()
    c.save()
    c.translate(t.x + 4, t.y + 4)
    layout.draw(c)
    c.restore()
}

/** 필기와 글상자를 넣은 PDF. PDF 원본 페이지는 그림으로 들어감. progress는 백그라운드 스레드에서 불림 */
suspend fun exportPdf(store: Store, meta: NoteMeta, pages: List<Page>, out: OutputStream, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
    frozen { writePdf(store, meta, pages, out, progress) }
}

// forcePathRendering: 안드로이드 14+ 기본(메시 그리기)은 PDF 캔버스에 벡터로 안 남음. 공개 대체 API가 없어 내부용 API 사용
@SuppressLint("RestrictedApi")
private fun writePdf(store: Store, meta: NoteMeta, pages: List<Page>, out: OutputStream, progress: (Int) -> Unit) {
    val doc = PdfDocument()
    val src = meta.pdfId?.let { PdfRenderer(ParcelFileDescriptor.open(File(store.pdfDir, "$it.pdf"), ParcelFileDescriptor.MODE_READ_ONLY)) }
    val ink = CanvasStrokeRenderer.create(forcePathRendering = true) // 경로로 그려야 PDF에 벡터로 남음
    val identity = Matrix()
    val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    try {
        pages.forEachIndexed { i, p ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(p.w.roundToInt(), p.h.roundToInt(), i + 1).create())
            val c = page.canvas
            if (p.pdfPage >= 0 && src != null) {
                // ponytail: 원본 페이지는 3배(216dpi) 그림. 원본 벡터를 그대로 합치려면 PDF 편집 라이브러리(PDFBox 등)가 필요
                val k = 3f
                val bmp = Bitmap.createBitmap((p.w * k).roundToInt(), (p.h * k).roundToInt(), Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                src.openPage(p.pdfPage).use { it.render(bmp, null, Matrix().apply { setScale(k, k) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT) }
                c.drawBitmap(bmp, null, RectF(0f, 0f, p.w, p.h), bmpPaint)
                bmp.recycle()
            }
            drawPaper(c, p)
            drawImages(c, p)
            for (k in p.inks.sortedBy { !it.under }) ink.draw(c, k.stroke, identity)
            for (t in p.texts) drawTextBox(c, t)
            doc.finishPage(page)
            progress(i + 1)
        }
        doc.writeTo(out)
    } finally {
        doc.close()
        src?.close()
    }
}
