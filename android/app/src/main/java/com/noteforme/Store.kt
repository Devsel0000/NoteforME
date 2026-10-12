package com.noteforme

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.graphics.Bitmap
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
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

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
data class NoteMeta(val id: String, val title: String, val folderId: String?, val updated: Long, val pages: Int, val pdfId: String?)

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
class Page(val w: Float, val h: Float, val pdfPage: Int, bg: String = "plain") {
    val id = uid() // 화면 목록 키 (저장 안 함)
    val inks = mutableStateListOf<Ink>()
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
    private val notesDir = File(dir, "notes").apply { mkdirs() }
    private val thumbDir = File(dir, "thumbs").apply { mkdirs() }
    fun thumbFile(id: String) = File(thumbDir, "$id.png")
    var thumbTick by mutableIntStateOf(0) // 썸네일이 새로 써질 때마다 +1 → 카드가 다시 읽음

    /** 첫 페이지(PDF + 필기 + 글상자)를 가로 360px PNG로. 백그라운드 스레드에서 호출 */
    fun writeThumb(meta: NoteMeta, page: Page) = synchronized(thumbDir) { // PDF 렌더러를 동시에 여럿 쓰면 실패
        val k = 360f / page.w
        val bmp = Bitmap.createBitmap(360, max(1, (page.h * k).roundToInt()), Bitmap.Config.ARGB_8888)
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
        if (index.baseFile.exists()) {
            val o = JSONObject(index.readFully().decodeToString())
            o.getJSONArray("folders").objs().forEach { folders += Folder(it.getString("id"), it.getString("name"), it.optString("parentId").ifEmpty { null }) }
            o.getJSONArray("notes").objs().forEach {
                notes += NoteMeta(
                    it.getString("id"), it.getString("title"), it.optString("folderId").ifEmpty { null },
                    it.getLong("updated"), it.getInt("pages"), it.optString("pdfId").ifEmpty { null },
                )
            }
            o.getJSONArray("pens").objs().forEach {
                pens += Pen(it.getString("name"), it.getString("family"), it.getInt("color"), it.getDouble("size").toFloat(), it.getBoolean("under"))
            }
        }
        if (pens.isEmpty()) pens += DEFAULT_PENS
    }

    fun saveIndex() = write(
        index, JSONObject()
            .put("folders", JSONArray(folders.map { JSONObject().put("id", it.id).put("name", it.name).put("parentId", it.parentId) }))
            .put("notes", JSONArray(notes.map {
                JSONObject().put("id", it.id).put("title", it.title).put("folderId", it.folderId)
                    .put("updated", it.updated).put("pages", it.pages).put("pdfId", it.pdfId)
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
                p.getJSONArray("inks").objs().forEach {
                    // 획 하나가 깨져도 노트 전체는 열리게. 깨진 획은 파일에 남아 있지만 다음 저장 때 빠짐
                    try { inks += inkFromJson(it) } catch (e: Exception) { Log.w("NoteforME", "획 불러오기 실패", e) }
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
        JSONObject().put("w", p.w.toDouble()).put("h", p.h.toDouble()).put("pdfPage", p.pdfPage).put("bg", p.bg)
            .put("inks", JSONArray(p.inks.map(::inkToJson)))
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
