package com.noteforme

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.util.LruCache
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import java.io.File
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

const val TRASH_DAYS = 30
private const val DAY = 86_400_000L

fun uid() = UUID.randomUUID().toString().replace("-", "").take(12)

/** 화면이 계속 바꾸는 상태(필기, 글상자)를 다른 스레드에서 읽을 때: 그 순간의 읽기 전용 사본 안에서 실행 */
fun <T> frozen(block: () -> T): T {
    val s = Snapshot.takeSnapshot()
    try {
        return s.enter(block)
    } finally {
        s.dispose()
    }
}

data class Folder(val id: String, val name: String, val parentId: String? = null)
data class NoteMeta(val id: String, val title: String, val folderId: String?, val updated: Long, val pages: Int, val pdfId: String?, val trashed: Long = 0L) // trashed: 휴지통에 넣은 시각 (0 = 아님)

// family: "pen" 필압 브러시 / "marker" 균일한 굵기(볼펜) / "hl" 형광펜.  under: 글씨 아래에 칠하기
data class Pen(val name: String, val family: String, val color: Int, val size: Float, val under: Boolean)

val DEFAULT_PENS = listOf(
    Pen("기본 펜", "marker", 0xFF1C1C1E.toInt(), 2f, false),
    Pen("파란 펜", "marker", 0xFF3048C4.toInt(), 2f, false),
    Pen("빨간 펜", "marker", 0xFFD63B2F.toInt(), 2f, false),
    Pen("브러시", "pen", 0xFF1C1C1E.toInt(), 4f, false),
    Pen("강조 마커", "marker", 0xFFD9772B.toInt(), 3.5f, false),
    Pen("노랑 형광펜", "hl", 0x73FFD600.toInt(), 12f, true),
    Pen("연두 형광펜", "hl", 0x807CE0A3.toInt(), 12f, true),
)

// 좌표 단위 = PDF 포인트(1/72인치). 가장 확대해도 0.1px 수준의 오차
const val EPSILON = 0.05f

// 기본 pressurePen은 필압 0.8~1.0 구간에서만 굵어짐 → 가볍게 쓰는 펜(최대 ~0.6)에선 변화가 없음.
// 필압 0~0.7 전체를 굵기 0.25~1.5배로 매핑. 손가락/마우스는 필압이 없으니 그대로
// ponytail: 직접 만든 브러시는 ink 1.0.0에서 라이브러리 내부용 API(RestrictedApi). 버전 올릴 때 이 브러시부터 확인
@OptIn(ExperimentalInkCustomBrushApi::class)
private val pressureBrush by lazy @SuppressLint("RestrictedApi") {
    BrushFamily(
        listOf(BrushCoat(BrushTip(behaviors = listOf(
            StockBrushes.predictionFadeOutBehavior,
            BrushBehavior(
                BrushBehavior.Source.NORMALIZED_PRESSURE, BrushBehavior.Target.SIZE_MULTIPLIER,
                sourceValueRangeStart = 0f, sourceValueRangeEnd = 0.7f,
                targetModifierRangeStart = 0.25f, targetModifierRangeEnd = 1.5f,
                responseTimeMillis = 20L,
                enabledToolTypes = setOf(InputToolType.STYLUS),
            ),
        )), BrushPaint())),
        clientBrushFamilyId = "noteforme:pressure",
    )
}

fun familyOf(f: String): BrushFamily = when (f) {
    "marker" -> StockBrushes.marker()
    "hl" -> StockBrushes.highlighter(SelfOverlap.DISCARD) // 한 획 안에서 겹쳐도 진해지지 않음
    else -> pressureBrush
}

fun Pen.brush(): Brush = Brush.createWithColorIntArgb(familyOf(family), color, size, EPSILON)

class Ink(val stroke: Stroke, val family: String, val under: Boolean)

class TextBox(x: Float, y: Float, w: Float, text: String, size: Float) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var w by mutableFloatStateOf(w)
    var size by mutableFloatStateOf(size)
    var text by mutableStateOf(text)
    var fresh = false // 방금 만들어서 아직 되돌리기 기록 전
}

// bg: "plain" 무지 / "lined" 줄 / "grid" 모눈 / "dots" 점. PDF 페이지는 무시
class PageImage(val file: String, x: Float, y: Float, w: Float, h: Float) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var w by mutableFloatStateOf(w)
    var h by mutableFloatStateOf(h)
}

/** 이미지 파일 → 비트맵 (용량 기준 캐시). ponytail: 노트를 지워도 이미지 파일은 안 지움. 용량이 문제되면 정리 */
object Pics {
    lateinit var dir: File
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    fun get(name: String): Bitmap? = cache.get(name) ?: BitmapFactory.decodeFile(File(dir, name).path)?.also { cache.put(name, it) }
}

class Page(val w: Float, h: Float, val pdfPage: Int, bg: String = "plain") {
    val id = uid() // 화면 목록 키 (저장 안 함)
    var h by mutableFloatStateOf(h) // 무한 스크롤 페이지는 쓰는 만큼 늘어남
    var grow by mutableStateOf(false)
    var mark by mutableStateOf(false) // 북마크
    val inks = mutableStateListOf<Ink>()
    val images = mutableStateListOf<PageImage>()
    val texts = mutableStateListOf<TextBox>()
    var bg by mutableStateOf(bg)
}

/** 점 (x, y)가 다각형 [x0, y0, x1, y1, ...] 안에 있는지 (반직선 교차 횟수) */
fun insidePolygon(x: Float, y: Float, poly: FloatArray): Boolean {
    var inside = false
    var j = poly.size - 2
    for (i in 0 until poly.size step 2) {
        val xi = poly[i]; val yi = poly[i + 1]; val xj = poly[j]; val yj = poly[j + 1]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

/** 올가미로 옮기거나 키운 획: 입력점을 옮겨 다시 만듦 (획 메시는 불변) */
fun Ink.transformed(m: Matrix, k: Float): Ink {
    val inp = stroke.inputs
    val si = StrokeInput()
    val pt = FloatArray(2)
    val b = MutableStrokeInputBatch()
    var last: Pair<Float, Float>? = null
    for (i in 0 until inp.size) {
        inp.populate(i, si)
        pt[0] = si.x; pt[1] = si.y
        m.mapPoints(pt)
        if (last == pt[0] to pt[1]) continue
        last = pt[0] to pt[1]
        b.add(si.toolType, pt[0], pt[1], si.elapsedTimeMillis, pressure = si.pressure, tiltRadians = si.tiltRadians, orientationRadians = si.orientationRadians)
    }
    val brush = stroke.brush.copy(size = (stroke.brush.size * k).coerceAtLeast(EPSILON * 2))
    return Ink(Stroke(brush, b), family, under)
}

private class Pt(val x: Float, val y: Float, val t: Long, val p: Float, val tilt: Float, val o: Float)

private fun Ink.points(): List<Pt> {
    val inp = stroke.inputs
    val si = StrokeInput()
    return List(inp.size) { inp.populate(it, si); Pt(si.x, si.y, si.elapsedTimeMillis, si.pressure, si.tiltRadians, si.orientationRadians) }
}

private fun Ink.rebuild(run: List<Pt>): Ink {
    val b = MutableStrokeInputBatch()
    val tool = stroke.inputs.getToolType()
    val t0 = run[0].t
    var last: Pt? = null
    for (q in run) {
        if (last != null && last.x == q.x && last.y == q.y) continue // 같은 자리 점은 라이브러리가 거부
        last = q
        b.add(tool, q.x, q.y, q.t - t0, pressure = q.p, tiltRadians = q.tilt, orientationRadians = q.o)
    }
    return Ink(Stroke(stroke.brush, b), family, under)
}

private fun lerp(a: Pt, b: Pt, s: Float) = Pt(
    a.x + (b.x - a.x) * s, a.y + (b.y - a.y) * s, a.t + ((b.t - a.t) * s).toLong(),
    if (a.p >= 0f && b.p >= 0f) a.p + (b.p - a.p) * s else a.p, a.tilt, a.o,
)

/** 부분 지우개: 중심 (cx, cy) 반지름 r 안을 지나는 부분을 잘라내고 남은 조각들. 닿지 않으면 null */
fun Ink.cut(cx: Float, cy: Float, r: Float): List<Ink>? {
    val pt = points()
    if (pt.size == 1) return if (hypot(pt[0].x - cx, pt[0].y - cy) < r) emptyList() else null
    val runs = ArrayList<List<Pt>>()
    var run = ArrayList<Pt>().apply { add(pt[0]) }
    fun add(q: Pt) { val l = run.lastOrNull(); if (l == null || l.x != q.x || l.y != q.y) run.add(q) }
    var cutAny = false
    for (i in 0 until pt.size - 1) {
        val a = pt[i]; val b = pt[i + 1]
        val dx = b.x - a.x; val dy = b.y - a.y; val fx = a.x - cx; val fy = a.y - cy
        val qa = dx * dx + dy * dy
        val qb = 2 * (dx * fx + dy * fy)
        val qc = fx * fx + fy * fy - r * r
        var s0 = 0f; var s1 = 1f; var hit = false
        if (qa > 0f) { // 선분과 원이 겹치는 구간 [s0, s1]
            val disc = qb * qb - 4 * qa * qc
            if (disc > 0f) {
                val sq = sqrt(disc)
                val t0 = (-qb - sq) / (2 * qa); val t1 = (-qb + sq) / (2 * qa)
                if (t1 > 0f && t0 < 1f) { hit = true; s0 = max(t0, 0f); s1 = min(t1, 1f) }
            }
        } else hit = qc < 0f
        if (!hit) { if (run.isEmpty()) add(a); add(b); continue }
        cutAny = true
        if (s0 > 0f) add(lerp(a, b, s0))
        runs += run
        run = ArrayList()
        if (s1 < 1f) { add(lerp(a, b, s1)); add(b) }
    }
    runs += run
    if (!cutAny) return null
    return runs.filter { it.size >= 2 }.map { rebuild(it) }
}

/** 직선이나 타원에 가까운 획이면 반듯한 도형으로. 아니면 null. ponytail: 직선/타원만 (사각형·화살표는 필요하면 추가) */
fun Ink.snapped(): Ink? {
    val pt = points()
    if (pt.size < 4) return null
    val f = pt.first(); val l = pt.last()
    val chord = hypot(l.x - f.x, l.y - f.y)
    val pr = pt.map { it.p }.filter { it >= 0f }.let { if (it.isEmpty()) f.p else it.average().toFloat() }
    fun shape(xy: List<Pair<Float, Float>>) = rebuild(xy.mapIndexed { i, (x, y) -> Pt(x, y, i * 8L, pr, f.tilt, f.o) })
    if (chord >= 24f) {
        val dev = pt.maxOf { abs((l.x - f.x) * (f.y - it.y) - (f.x - it.x) * (l.y - f.y)) / chord }
        if (dev <= max(3f, chord * 0.05f)) return shape(List(17) { f.x + (l.x - f.x) * it / 16f to f.y + (l.y - f.y) * it / 16f })
    }
    val x0 = pt.minOf { it.x }; val x1 = pt.maxOf { it.x }; val y0 = pt.minOf { it.y }; val y1 = pt.maxOf { it.y }
    var a = (x1 - x0) / 2; var b = (y1 - y0) / 2
    val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
    if (a < 10f || b < 10f || chord > 0.35f * (a + b)) return null // 너무 작거나 안 닫힘
    val rho = pt.map { hypot((it.x - cx) / a, (it.y - cy) / b) }
    if (rho.map { abs(it - 1f) }.average() > 0.15 || rho.maxOf { abs(it - 1f) } > 0.35f) return null
    if (abs(a - b) < 0.15f * max(a, b)) { a = (a + b) / 2; b = a } // 거의 원이면 원
    return shape(List(49) { val th = 2 * PI * it / 48; (cx + a * cos(th)).toFloat() to (cy + b * sin(th)).toFloat() })
}

private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }
private fun r2(v: Float) = (v * 100).roundToInt() / 100.0

private fun write(f: AtomicFile, o: JSONObject) {
    val s = f.startWrite()
    try {
        s.write(o.toString().toByteArray())
        f.finishWrite(s) // 다 쓴 뒤에 교체 → 쓰다가 앱이 죽어도 이전 파일이 남음
    } catch (e: Exception) {
        f.failWrite(s)
        throw e
    }
}

class Store(dir: File) {
    val folders = mutableStateListOf<Folder>()
    val notes = mutableStateListOf<NoteMeta>()
    val pens = mutableStateListOf<Pen>()
    val pdfDir = File(dir, "pdfs").apply { mkdirs() }
    private val imgDir = File(dir, "images").apply { mkdirs() }
    private val notesDir = File(dir, "notes").apply { mkdirs() }
    private val thumbDir = File(dir, "thumbs").apply { mkdirs() }
    fun thumbFile(id: String) = File(thumbDir, "$id.png")
    var thumbTick by mutableIntStateOf(0) // 썸네일이 새로 써질 때마다 +1 → 카드가 다시 읽음

    /** 첫 페이지(PDF + 필기 + 글상자)를 가로 360px PNG로. 백그라운드 스레드에서 호출 */
    fun writeThumb(meta: NoteMeta, page: Page) = synchronized(thumbDir) { // PDF 렌더러를 동시에 여럿 쓰면 실패
        val k = 360f / page.w
        val bmp = Bitmap.createBitmap(360, max(1, min(page.h * k, 540f).roundToInt()), Bitmap.Config.ARGB_8888) // 아주 긴 페이지는 위쪽만
        bmp.eraseColor(android.graphics.Color.WHITE)
        val m = Matrix().apply { setScale(k, k) }
        if (page.pdfPage >= 0 && meta.pdfId != null) {
            PdfRenderer(ParcelFileDescriptor.open(File(pdfDir, "${meta.pdfId}.pdf"), ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
                r.openPage(page.pdfPage).use { it.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
            }
        }
        val c = Canvas(bmp)
        c.concat(m)
        val renderer = CanvasStrokeRenderer.create()
        frozen {
            drawPaper(c, page)
            drawImages(c, page)
            for (ink in page.inks.sortedBy { !it.under }) renderer.draw(c, ink.stroke, m)
            for (t in page.texts) drawTextBox(c, t)
        }
        val f = AtomicFile(thumbFile(meta.id))
        val out = f.startWrite()
        try {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            f.finishWrite(out)
        } catch (e: Exception) {
            f.failWrite(out)
        }
        bmp.recycle()
    }
    private val index = AtomicFile(File(dir, "index.json"))
    private fun noteFile(id: String) = AtomicFile(File(notesDir, "$id.json"))

    init {
        Pics.dir = imgDir
        if (index.baseFile.exists()) {
            val o = JSONObject(index.readFully().decodeToString())
            o.getJSONArray("folders").objs().forEach { folders += Folder(it.getString("id"), it.getString("name"), it.optString("parentId").ifEmpty { null }) }
            o.getJSONArray("notes").objs().forEach {
                notes += NoteMeta(
                    it.getString("id"), it.getString("title"), it.optString("folderId").ifEmpty { null },
                    it.getLong("updated"), it.getInt("pages"), it.optString("pdfId").ifEmpty { null }, it.optLong("trashed"),
                )
            }
            o.getJSONArray("pens").objs().forEach {
                pens += Pen(it.getString("name"), it.getString("family"), it.getInt("color"), it.getDouble("size").toFloat(), it.getBoolean("under"))
            }
        }
        if (pens.isEmpty()) pens += DEFAULT_PENS
        val now = System.currentTimeMillis()
        notes.filter { it.trashed > 0 && now - it.trashed > TRASH_DAYS * DAY }.forEach(::delete) // 30일 지난 휴지통
    }

    val live get() = notes.filter { it.trashed == 0L }
    val trashedNotes get() = notes.filter { it.trashed > 0L }

    fun trash(meta: NoteMeta) = update(meta.copy(trashed = System.currentTimeMillis()))
    fun restore(meta: NoteMeta) = update(meta.copy(trashed = 0L, folderId = meta.folderId?.takeIf { f -> folders.any { it.id == f } }))
    fun emptyTrash() = trashedNotes.forEach(::delete)

    fun saveIndex() = write(
        index, JSONObject()
            .put("folders", JSONArray(folders.map { JSONObject().put("id", it.id).put("name", it.name).put("parentId", it.parentId) }))
            .put("notes", JSONArray(notes.map {
                JSONObject().put("id", it.id).put("title", it.title).put("folderId", it.folderId)
                    .put("updated", it.updated).put("pages", it.pages).put("pdfId", it.pdfId).put("trashed", it.trashed)
            }))
            .put("pens", JSONArray(pens.map {
                JSONObject().put("name", it.name).put("family", it.family).put("color", it.color)
                    .put("size", it.size.toDouble()).put("under", it.under)
            }))
    )

    fun update(meta: NoteMeta) {
        val i = notes.indexOfFirst { it.id == meta.id }
        if (i >= 0) notes[i] = meta
        saveIndex()
    }

    private fun create(title: String, folderId: String?, pdfId: String?, pages: List<Page>): NoteMeta {
        val meta = NoteMeta(uid(), title, folderId, System.currentTimeMillis(), pages.size, pdfId)
        writeNote(meta, pages)
        notes += meta
        saveIndex()
        return meta
    }

    fun newNote(folderId: String?) = create("새 노트", folderId, null, listOf(Page(595f, 842f, -1, "lined")))

    suspend fun importPdf(resolver: ContentResolver, uri: Uri, title: String, folderId: String?): NoteMeta {
        val pdfId = uid()
        val f = File(pdfDir, "$pdfId.pdf")
        val pages = withContext(Dispatchers.IO) {
            // 원본 파일을 그대로 보관 → 화면 배율에 맞춰 매번 다시 렌더링
            resolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
            try {
                PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
                    (0 until r.pageCount).map { i -> r.openPage(i).use { Page(it.width.toFloat(), it.height.toFloat(), i) } }
                }.also { check(it.isNotEmpty()) { "페이지가 없는 PDF" } } // 빈 노트는 편집 화면이 못 염
            } catch (e: Exception) {
                f.delete()
                throw e
            }
        }
        val meta = create(title, folderId, pdfId, pages)
        withContext(Dispatchers.IO) { writeThumb(meta, pages[0]) }
        thumbTick++
        return meta
    }

    /** 사진을 줄여서(긴 변 1600px) 보관하고 (파일명, 가로, 세로) 반환. 카메라 사진의 회전 정보도 반영 */
    suspend fun importImage(resolver: ContentResolver, uri: Uri): Triple<String, Int, Int> = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2
        var bmp = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: error("이미지를 읽을 수 없음")
        val rot = resolver.openInputStream(uri)!!.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        }
        val k = min(1f, 1600f / max(bmp.width, bmp.height))
        val m = Matrix().apply { postRotate(rot); postScale(k, k) }
        if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        val png = bmp.hasAlpha()
        val name = uid() + if (png) ".png" else ".jpg"
        File(imgDir, name).outputStream().use { bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it) }
        Triple(name, bmp.width, bmp.height)
    }

    /** 사본: 노트 파일, PDF 원본, 썸네일을 새 id로 복사. PDF는 노트마다 따로 (지울 때 서로 영향 없게) */
    suspend fun copyNote(meta: NoteMeta, folderId: String?): NoteMeta {
        val id = uid()
        val pdfId = meta.pdfId?.let { uid() }
        withContext(Dispatchers.IO) {
            if (pdfId != null) File(pdfDir, "${meta.pdfId}.pdf").copyTo(File(pdfDir, "$pdfId.pdf"))
            noteFile(meta.id).baseFile.copyTo(noteFile(id).baseFile)
            thumbFile(meta.id).takeIf { it.exists() }?.copyTo(thumbFile(id))
        }
        val copy = meta.copy(id = id, title = "${meta.title} (사본)", folderId = folderId, updated = System.currentTimeMillis(), pdfId = pdfId)
        notes += copy
        saveIndex()
        return copy
    }

    fun delete(meta: NoteMeta) {
        thumbFile(meta.id).delete()
        noteFile(meta.id).delete()
        meta.pdfId?.let { File(pdfDir, "$it.pdf").delete() }
        notes.removeAll { it.id == meta.id }
        saveIndex()
    }

    /** 폴더만 지움. 안의 노트와 하위 폴더는 한 단계 위로 올라감 */
    fun deleteFolder(f: Folder) {
        notes.replaceAll { if (it.folderId == f.id) it.copy(folderId = f.parentId) else it }
        folders.replaceAll { if (it.parentId == f.id) it.copy(parentId = f.parentId) else it }
        folders.removeAll { it.id == f.id }
        saveIndex()
    }

    fun children(parentId: String?) = folders.filter { it.parentId == parentId } // 목록 순서 = 화면 순서

    /** 트리 순서로 펼친 폴더 목록 (폴더, 깊이) */
    fun tree(parentId: String? = null, depth: Int = 0): List<Pair<Folder, Int>> =
        children(parentId).flatMap { listOf(it to depth) + tree(it.id, depth + 1) }

    fun path(id: String?): String =
        generateSequence(folders.find { it.id == id }) { f -> folders.find { it.id == f.parentId } }
            .map { it.name }.toList().reversed().joinToString(" / ")

    /** 이 폴더와 그 아래 모든 폴더의 id */
    fun subtree(id: String): Set<String> = setOf(id) + children(id).flatMap { subtree(it.id) }

    /** 끌어 놓기: target 앞(-1) / 안(0, 마지막 하위 폴더로) / 뒤(1). target null = 최상위 맨 끝 */
    fun placeFolder(id: String, target: Folder?, where: Int) {
        val f = folders.find { it.id == id } ?: return
        if (target?.id == id) return
        val parent = if (target == null || where == 0) target?.id else target.parentId
        if (parent != null && parent in subtree(id)) return // 자기 아래로는 못 옮김
        folders.removeAll { it.id == id }
        val at = if (target == null || where == 0) folders.size else folders.indexOfFirst { it.id == target.id } + if (where > 0) 1 else 0
        folders.add(at, f.copy(parentId = parent))
        saveIndex()
    }

    fun loadNote(meta: NoteMeta): List<Page> =
        JSONObject(noteFile(meta.id).readFully().decodeToString()).getJSONArray("pages").objs().map { p ->
            Page(p.getDouble("w").toFloat(), p.getDouble("h").toFloat(), p.getInt("pdfPage"), p.optString("bg", "plain")).apply {
                grow = p.optBoolean("grow"); mark = p.optBoolean("mark")
                p.getJSONArray("inks").objs().forEach {
                    // 획 하나가 깨져도 노트 전체는 열리게. 깨진 획은 파일에 남아 있지만 다음 저장 때 빠짐
                    try { inks += inkFromJson(it) } catch (e: Exception) { Log.w("NoteforME", "획 불러오기 실패", e) }
                }
                p.optJSONArray("images")?.objs()?.forEach {
                    images += PageImage(it.getString("f"), it.getDouble("x").toFloat(), it.getDouble("y").toFloat(), it.getDouble("w").toFloat(), it.getDouble("h").toFloat())
                }
                p.getJSONArray("texts").objs().forEach {
                    texts += TextBox(
                        it.getDouble("x").toFloat(), it.getDouble("y").toFloat(), it.getDouble("w").toFloat(),
                        it.getString("text"), it.getDouble("size").toFloat(),
                    )
                }
            }
        }

    fun writeNote(meta: NoteMeta, pages: List<Page>) = write(noteFile(meta.id), JSONObject().put("pages", JSONArray(pages.map { p ->
        JSONObject().put("w", p.w.toDouble()).put("h", p.h.toDouble()).put("pdfPage", p.pdfPage).put("bg", p.bg).put("grow", p.grow).put("mark", p.mark)
            .put("inks", JSONArray(p.inks.map(::inkToJson)))
            .put("images", JSONArray(p.images.map { JSONObject().put("f", it.file).put("x", r2(it.x)).put("y", r2(it.y)).put("w", r2(it.w)).put("h", r2(it.h)) }))
            .put("texts", JSONArray(p.texts.filter { it.text.isNotBlank() }.map {
                JSONObject().put("x", r2(it.x)).put("y", r2(it.y)).put("w", r2(it.w)).put("text", it.text).put("size", r2(it.size))
            }))
    })))

    private fun inkToJson(k: Ink): JSONObject {
        val b = k.stroke.brush
        val inp = k.stroke.inputs
        val hasP = inp.hasPressure()
        val si = StrokeInput()
        val a = JSONArray()
        for (i in 0 until inp.size) {
            inp.populate(i, si)
            a.put(r2(si.x)).put(r2(si.y)).put(si.elapsedTimeMillis).put(if (hasP) r2(si.pressure) else -1.0)
        }
        return JSONObject().put("f", k.family).put("u", k.under).put("c", b.colorIntArgb).put("s", b.size.toDouble())
            .put("t", inp.getToolType().value).put("p", a)
    }

    private fun inkFromJson(o: JSONObject): Ink {
        val tool = when (o.getInt("t")) {
            InputToolType.MOUSE.value -> InputToolType.MOUSE
            InputToolType.TOUCH.value -> InputToolType.TOUCH
            else -> InputToolType.STYLUS
        }
        val a = o.getJSONArray("p")
        val batch = MutableStrokeInputBatch()
        var last: Triple<Float, Float, Long>? = null
        for (i in 0 until a.length() step 4) {
            val x = a.getDouble(i).toFloat()
            val y = a.getDouble(i + 1).toFloat()
            val t = a.getLong(i + 2)
            val cur = Triple(x, y, t)
            if (cur == last) continue // 저장 때 소수 둘째 자리로 반올림 → 이웃한 점이 똑같아질 수 있음. 라이브러리는 중복 점을 거부
            last = cur
            val p = a.getDouble(i + 3).toFloat()
            batch.add(tool, x, y, t, pressure = if (p < 0) StrokeInput.NO_PRESSURE else p)
        }
        val f = o.getString("f")
        val brush = Brush.createWithColorIntArgb(familyOf(f), o.getInt("c"), o.getDouble("s").toFloat(), EPSILON)
        return Ink(Stroke(brush, batch), f, o.getBoolean("u"))
    }
}
