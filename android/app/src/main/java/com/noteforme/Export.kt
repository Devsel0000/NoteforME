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
import android.util.LruCache
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 페이지 좌표(pt)로 맞춘 캔버스에 그리는 공용 함수들: 화면, 페이지 목록, 썸네일, 내보내기가 같이 씀

private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.6f; color = 0xFFD5DBE6.toInt() }
private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFFC3C9D4.toInt()
    strokeWidth = 1.8f
    strokeCap = Paint.Cap.ROUND
}

private data class PaperKey(val bg: String, val w: Int, val h: Int)
private val paperCache = object : LruCache<PaperKey, FloatArray>(24) {}

private fun getOrBuildPaperArray(bg: String, pw: Float, ph: Float): FloatArray? {
    val normBg = if (bg == "dot") "dots" else bg
    if (normBg != "lined" && normBg != "grid" && normBg != "dots") return null
    val key = PaperKey(normBg, pw.roundToInt(), ph.roundToInt())
    synchronized(paperCache) { paperCache.get(key) }?.let { return it }

    val coords = ArrayList<Float>(if (normBg == "dots") 3200 else 256)
    when (normBg) {
        "lined" -> {
            var y = 72f
            val rx = pw - 36f
            while (y < ph - 24) {
                coords.add(36f); coords.add(y); coords.add(rx); coords.add(y)
                y += 24f
            }
        }
        "grid" -> {
            var x = 18f
            while (x < pw) {
                coords.add(x); coords.add(0f); coords.add(x); coords.add(ph)
                x += 18f
            }
            var y = 18f
            while (y < ph) {
                coords.add(0f); coords.add(y); coords.add(pw); coords.add(y)
                y += 18f
            }
        }
        "dots" -> {
            var y = 18f
            while (y < ph) {
                var x = 18f
                while (x < pw) {
                    coords.add(x); coords.add(y)
                    x += 18f
                }
                y += 18f
            }
        }
    }
    val arr = coords.toFloatArray()
    synchronized(paperCache) { paperCache.put(key, arr) }
    return arr
}

/** 무지가 아닌 빈 페이지의 줄/모눈/점 (좌표 배열 캐시로 1회 drawLines/drawPoints 처리) */
fun drawPaper(c: Canvas, p: Page) {
    if (p.pdfPage >= 0 || p.bg == "plain") return
    val arr = getOrBuildPaperArray(p.bg, p.w, p.h) ?: return
    if (arr.isEmpty()) return
    if (p.bg == "dots" || p.bg == "dot") {
        c.drawPoints(arr, dotPaint)
    } else {
        c.drawLines(arr, bgPaint)
    }
}

private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
private val imgTmpRect = ThreadLocal.withInitial { RectF() }
private val textBoxPaintPool = ThreadLocal.withInitial { TextPaint(Paint.ANTI_ALIAS_FLAG) }

fun drawImages(c: Canvas, p: Page, blockingDecode: Boolean = true, onMissing: ((String) -> Unit)? = null) {
    val dst = imgTmpRect.get()!!
    for (im in p.images) {
        val bmp = if (blockingDecode) {
            Pics.get(im.file)
        } else {
            Pics.getCached(im.file) ?: run {
                onMissing?.invoke(im.file)
                null
            }
        }
        if (bmp == null) continue
        dst.set(im.x, im.y, im.x + im.w, im.y + im.h)
        if (im.rot != 0f) {
            c.save()
            c.rotate(im.rot, im.x + im.w / 2f, im.y + im.h / 2f)
            c.drawBitmap(bmp, null, dst, imgPaint)
            c.restore()
        } else {
            c.drawBitmap(bmp, null, dst, imgPaint)
        }
    }
}

/** 글상자 글씨. 화면의 BasicTextField와 같은 자리(안쪽 여백 4)와 크기 */
fun drawTextBox(c: Canvas, t: TextBox) {
    if (t.text.isEmpty()) return
    val paint = textBoxPaintPool.get()!!.apply {
        textSize = t.size
        color = 0xFF1C1C1E.toInt()
        AppFonts.applyToPaint(this, t.fontFamily, t.bold, t.italic)
    }
    val layout = StaticLayout.Builder.obtain(t.text, 0, t.text.length, paint, (t.w - 8).roundToInt().coerceAtLeast(1)).build()
    c.save()
    c.translate(t.x + 4, t.y + 4)
    layout.draw(c)
    c.restore()
}

private val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
private val tapeBrushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = 24f
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}
private val tapeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = 1.8f
    pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 4f), 0f)
}
private val tapeTmpRect = ThreadLocal.withInitial { RectF() }

fun drawTape(c: Canvas, t: Tape) {
    if (t.pts.size >= 4) {
        val (strokePath, outlinePath) = t.ensureRenderPaths(tapeBrushPaint)
        if (t.filled) {
            tapeBrushPaint.color = t.color or (0xFF shl 24)
            tapeBrushPaint.strokeWidth = 24f
            c.drawPath(strokePath, tapeBrushPaint)
        } else {
            tapeBorderPaint.color = (t.color and 0x00FFFFFF) or (0x99000000L).toInt()
            c.drawPath(outlinePath, tapeBorderPaint)
            tapePaint.color = (t.color and 0x00FFFFFF) or 0x1A000000
            c.drawPath(outlinePath, tapePaint)
        }
    } else {
        val rect = tapeTmpRect.get()!!.apply { set(t.x, t.y, t.x + t.w, t.y + t.h) }
        val r = 4f
        if (t.filled) {
            tapePaint.color = t.color or (0xFF shl 24)
            c.drawRoundRect(rect, r, r, tapePaint)
        } else {
            tapePaint.color = (t.color and 0x00FFFFFF) or 0x1A000000
            c.drawRoundRect(rect, r, r, tapePaint)
            tapeBorderPaint.color = (t.color and 0x00FFFFFF) or (0x99000000L).toInt()
            c.drawRoundRect(rect, r, r, tapeBorderPaint)
        }
    }
}

/** 필기와 글상자를 넣은 PDF. PDF 원본 페이지는 그림으로 들어감. progress는 백그라운드 스레드에서 불림 */
suspend fun exportPdf(store: Store, meta: NoteMeta, pages: List<Page>, out: OutputStream, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
    writePdf(store, meta, pages, out, progress)
}

private fun writePdf(store: Store, meta: NoteMeta, pages: List<Page>, out: OutputStream, progress: (Int) -> Unit) {
    val doc = PdfDocument()
    var srcFd: ParcelFileDescriptor? = null
    var src: PdfRenderer? = null
    meta.pdfId?.let {
        val f = File(store.pdfDir, "$it.pdf")
        if (f.exists() && f.length() > 0) {
            try {
                val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                srcFd = fd
                src = PdfRenderer(fd)
            } catch (e: Exception) {
                srcFd?.close(); srcFd = null; src = null
            }
        }
    }
    val renderer = InkTextures.createRenderer(store.resources)
    val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    try {
        pages.forEachIndexed { i, p ->
            val pw = maxOf(1, p.w.roundToInt())
            val ph = maxOf(1, p.h.roundToInt())
            // 무한 캔버스 등 거대 페이지에서 OOM 방지를 위해 최대 해상도를 4096px로 제한
            val scale = minOf(2f, 4096f / maxOf(pw, ph))
            val bw = maxOf(1, (pw * scale).roundToInt())
            val bh = maxOf(1, (ph * scale).roundToInt())
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(android.graphics.Color.WHITE)

            val currentSrc = src
            if (p.pdfPage >= 0 && currentSrc != null && p.pdfPage < currentSrc.pageCount) {
                try {
                    currentSrc.openPage(p.pdfPage).use {
                        it.render(bmp, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("NoteforME", "PDF 배경 렌더링 실패: $e")
                }
            }

            frozen {
                c.save()
                c.scale(scale, scale)
                drawPaper(c, p)
                drawImages(c, p)
                val identity = Matrix()
                for (k in p.inks.sortedBy { !it.under }) renderer.draw(c, k.stroke, identity)
                for (t in p.texts) drawTextBox(c, t)
                for (t in p.tapes) drawTape(c, t)
                c.restore()
            }

            val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
            page.canvas.drawBitmap(bmp, null, RectF(0f, 0f, pw.toFloat(), ph.toFloat()), bmpPaint)
            doc.finishPage(page)
            bmp.recycle()
            progress(i + 1)
        }
        doc.writeTo(out)
    } finally {
        doc.close()
        try { src?.close() } catch (_: Exception) {}
        try { srcFd?.close() } catch (_: Exception) {}
    }
}
