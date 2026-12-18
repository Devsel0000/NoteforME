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
    val b = StaticLayout.Builder.obtain(t.text, 0, t.text.length, paint, (t.w - 8).roundToInt().coerceAtLeast(1))
    if (t.lineHeight > 0f) {
        val fm = paint.fontMetrics
        b.setLineSpacing(t.lineHeight - (fm.descent - fm.ascent + fm.leading), 1f) // 줄 높이를 정확히 lineHeight로
    }
    val layout = b.build()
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

/** 필기와 글상자를 넣은 PDF. 원본 PDF 페이지와 연필 획은 그림, 나머지 필기·글상자·종이 무늬는 벡터. progress는 백그라운드 스레드에서 불림 */
suspend fun exportPdf(store: Store, meta: NoteMeta, pages: List<Page>, out: OutputStream, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
    writePdf(store, meta, pages, out, progress)
}

// forcePathRendering: 안드로이드 14+ 기본(메시 그리기)은 PDF 캔버스에 벡터로 안 남음. 공개 대체 API가 없어 내부용 API 사용
@SuppressLint("RestrictedApi")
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
    val vector = CanvasStrokeRenderer.create(forcePathRendering = true) // 경로로 그려야 PDF에 벡터로 남음 (확대해도 선명)
    val textured = InkTextures.createRenderer(store.resources) // 연필 질감은 경로로 못 그림 → 비트맵
    val identity = Matrix()
    val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    try {
        pages.forEachIndexed { i, p ->
            val pw = maxOf(1, p.w.roundToInt())
            val ph = maxOf(1, p.h.roundToInt())
            // 비트맵 부분(원본 PDF, 연필)만: 3배(216dpi), 무한 캔버스 같은 거대 페이지는 OOM 방지로 4096px 상한. 벡터 부분은 제한 없음
            val scale = minOf(3f, 4096f / maxOf(pw, ph))
            val bw = maxOf(1, (pw * scale).roundToInt())
            val bh = maxOf(1, (ph * scale).roundToInt())
            val dst = RectF(0f, 0f, pw.toFloat(), ph.toFloat())
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
            val c = page.canvas

            val currentSrc = src
            if (p.pdfPage >= 0 && currentSrc != null && p.pdfPage < currentSrc.pageCount) {
                // ponytail: 원본 페이지는 그림으로 들어감. 원본 벡터를 그대로 합치려면 PDF 편집 라이브러리(PDFBox 등)가 필요
                val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                try {
                    currentSrc.openPage(p.pdfPage).use {
                        it.render(bmp, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    }
                    c.drawBitmap(bmp, null, dst, bmpPaint)
                } catch (e: Exception) {
                    android.util.Log.w("NoteforME", "PDF 배경 렌더링 실패: $e")
                }
                bmp.recycle()
            }

            frozen {
                drawPaper(c, p)
                drawImages(c, p)
                val inks = p.inks.sortedBy { !it.under } // 형광펜은 글씨 아래
                for (k in inks) if (k.family != "pencil") vector.draw(c, k.stroke, identity)
                // ponytail: 연필 획은 투명 비트맵 한 장에 모아 일반 획 위에 올림 → 연필과 다른 펜이 겹친 곳은 앞뒤가 화면과 다를 수 있음.
                // 순서를 지켜야 하면 연속한 연필 획끼리 묶어 여러 장으로 나눠 올리면 됨
                val pencils = inks.filter { it.family == "pencil" }
                if (pencils.isNotEmpty()) {
                    val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    val bc = Canvas(bmp)
                    val m = Matrix().apply { setScale(scale, scale) } // 변환은 draw에 넘김 (캔버스에 또 걸면 배율이 두 번 적용됨)
                    for (k in pencils) textured.draw(bc, k.stroke, m)
                    c.drawBitmap(bmp, null, dst, bmpPaint)
                    bmp.recycle()
                }
                for (t in p.texts) drawTextBox(c, t) // 글자로 들어감 → 선택·검색 가능
                for (t in p.tapes) drawTape(c, t)
            }

            doc.finishPage(page)
            progress(i + 1)
        }
        doc.writeTo(out)
    } finally {
        doc.close()
        try { src?.close() } catch (_: Exception) {}
        try { srcFd?.close() } catch (_: Exception) {}
    }
}
