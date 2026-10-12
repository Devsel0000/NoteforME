package com.noteforme

import androidx.compose.ui.draw.clipToBounds
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.InputToolType
import androidx.ink.geometry.ImmutableBox
import androidx.ink.geometry.ImmutableVec
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private val PaperInk = Color(0xFF1C1C1E) // 글상자 글씨. 종이가 늘 흰색이라 고정
private val Swatches = listOf(0xFF1C1C1E, 0xFF1A3A8A, 0xFF3048C4, 0xFFD63B2F, 0xFF2E8B6E, 0xFFD9772B, 0xFFFFD600, 0xFF8E5BD0, 0xFFE05C9A, 0xFF7A7A80)
    .map { it.toInt() }

sealed interface Tool {
    data class P(val i: Int) : Tool
    data object Eraser : Tool
    data object Text : Tool
}

// ---------- PDF: 보이는 영역만 현재 배율로 렌더링 → 확대해도 원본 화질, 메모리는 화면 크기만큼 ----------
class Tile(val page: Int, val region: RectF, val bmp: Bitmap)

class PdfDoc(file: File) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher() // PdfRenderer는 스레드 하나에서만

    suspend fun render(page: Int, region: RectF, scale: Float): Bitmap = withContext(thread) {
        val bmp = Bitmap.createBitmap(max(1, (region.width() * scale).roundToInt()), max(1, (region.height() * scale).roundToInt()), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        renderer.openPage(page).use {
            it.render(bmp, null, Matrix().apply { setTranslate(-region.left, -region.top); postScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
        bmp
    }

    fun close() {
        thread.executor.execute { renderer.close(); fd.close() }
        thread.close()
    }
}

// ---------- 편집 상태 + 입력 처리 ----------
private sealed interface Action
private class Added(val page: Int, val ink: Ink) : Action
private class Removed(val items: List<Pair<Int, Ink>>) : Action

class EditorState(val pages: List<Page>, val pens: MutableList<Pen>) {
    var zoom by mutableFloatStateOf(1f) // 화면 px / 페이지 단위(pt)
    var offX by mutableFloatStateOf(0f)
    var offY by mutableFloatStateOf(0f)
    var viewW by mutableFloatStateOf(0f)
    var viewH by mutableFloatStateOf(0f)
    var fitZoom = 1f
    var tool by mutableStateOf<Tool>(Tool.P(0))
    var fingerDraw by mutableStateOf(false)
    var version by mutableIntStateOf(0) // 바뀔 때마다 +1 → 자동 저장
    var focusText: TextBox? = null
    private val undos = mutableStateListOf<Action>()
    private val redos = mutableStateListOf<Action>()
    val canUndo get() = undos.isNotEmpty()
    val canRedo get() = redos.isNotEmpty()

    private val gap = 16f
    val contentW by derivedStateOf { pages.maxOf { it.w } }
    val tops by derivedStateOf { pages.runningFold(gap) { acc, p -> acc + p.h + gap } } // 마지막 = 전체 높이
    fun left(p: Page) = (contentW - p.w) / 2

    fun changed() { version++ }

    fun setView(w: Float, h: Float) {
        val first = viewW == 0f
        viewW = w; viewH = h
        fitZoom = w * 0.96f / contentW
        if (first) zoom = fitZoom
        clamp()
    }

    private fun clamp() {
        val cw = contentW * zoom
        val ch = tops.last() * zoom
        offX = if (cw <= viewW) (viewW - cw) / 2 else offX.coerceIn(viewW - cw, 0f)
        offY = if (ch <= viewH) 0f else offY.coerceIn(viewH - ch, 0f)
    }

    fun zoomBy(f: Float, fx: Float, fy: Float) {
        val nz = (zoom * f).coerceIn(fitZoom * 0.4f, fitZoom * 8f)
        val k = nz / zoom
        offX = fx - (fx - offX) * k
        offY = fy - (fy - offY) * k
        zoom = nz
        clamp()
    }

    /** 화면 좌표 → (페이지 번호, 페이지 안 좌표) */
    private fun hit(x: Float, y: Float): Triple<Int, Float, Float>? {
        val cy = (y - offY) / zoom
        val cx = (x - offX) / zoom
        val i = pages.indices.firstOrNull { cy >= tops[it] && cy < tops[it] + pages[it].h } ?: return null
        val px = cx - left(pages[i])
        return if (px in 0f..pages[i].w) Triple(i, px, cy - tops[i]) else null
    }

    fun pageToScreen(i: Int) = Matrix().apply {
        setTranslate(left(pages[i]), tops[i])
        postScale(zoom, zoom)
        postTranslate(offX, offY)
    }

    fun addPage() {
        val last = pages.last()
        (pages as MutableList<Page>) += Page(last.w, last.h, -1)
        changed()
    }

    // --- undo ---
    private fun push(a: Action) { undos += a; redos.clear(); changed() }
    private fun apply(a: Action, reverse: Boolean) {
        when (a) {
            is Added -> if (reverse) pages[a.page].inks.remove(a.ink) else pages[a.page].inks += a.ink
            is Removed -> a.items.forEach { (i, k) -> if (reverse) pages[i].inks += k else pages[i].inks.remove(k) }
        }
        changed()
    }
    fun undo() { undos.removeLastOrNull()?.let { apply(it, true); redos += it } }
    fun redo() { redos.removeLastOrNull()?.let { apply(it, false); undos += it } }

    // --- ink ---
    lateinit var inkView: InProgressStrokesView
    private lateinit var predictor: MotionEventPredictor
    private val strokeInfo = HashMap<InProgressStrokeId, Pair<Int, Pen>>()

    fun attach(v: InProgressStrokesView) {
        inkView = v
        predictor = MotionEventPredictor.newInstance(v)
        v.eagerInit()
        v.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
            override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
                for ((id, s) in strokes) {
                    val (page, pen) = strokeInfo.remove(id) ?: continue
                    val ink = Ink(s, pen.family, pen.under)
                    pages[page].inks += ink
                    push(Added(page, ink))
                }
                v.removeFinishedStrokes(strokes.keys)
            }
        })
    }

    private var penId = -1 // 지금 필기 중인 포인터. 이 동안 다른 터치(손바닥)는 무시
    private var strokeId: InProgressStrokeId? = null
    private var erased: MutableList<Pair<Int, Ink>>? = null
    private var gesture: Triple<Float, Float, Float>? = null // 손가락 중심 x, y, 벌어진 정도
    private var gStart: Triple<Float, Float, Float>? = null
    private var mode = 0 // 두 손가락: 0 아직 모름, 1 이동, 2 확대. 손가락 수가 바뀔 때까지 고정 → 떨림 없음

    private fun resetGesture(ev: MotionEvent, skip: Int) {
        gesture = fingers(ev, skip)
        gStart = gesture
        mode = if ((gesture?.third ?: 0f) == 0f) 1 else 0 // 한 손가락은 항상 이동
    }
    private var blockFingers = false
    private var tap: Pair<Float, Float>? = null

    fun onTouch(ev: MotionEvent): Boolean {
        predictor.record(ev)
        val i = ev.actionIndex
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    blockFingers = false
                    tap = if (tool == Tool.Text) ev.x to ev.y else null
                } else tap = null
                if (penId != -1) return true
                val t = ev.getToolType(i)
                val stylus = t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_MOUSE || (fingerDraw && t == MotionEvent.TOOL_TYPE_FINGER)
                when {
                    t == MotionEvent.TOOL_TYPE_ERASER || (stylus && tool == Tool.Eraser) -> {
                        penId = ev.getPointerId(i); erased = mutableListOf(); blockFingers = true; gesture = null
                        eraseAt(ev.getX(i), ev.getY(i))
                    }
                    stylus && tool is Tool.P -> {
                        penId = ev.getPointerId(i); blockFingers = true; gesture = null
                        val (page) = hit(ev.getX(i), ev.getY(i)) ?: return true // 페이지 밖: 손바닥 차단만
                        val pen = pens[(tool as Tool.P).i]
                        val toPage = Matrix().also { pageToScreen(page).invert(it) }
                        strokeId = inkView.startStroke(ev, penId, pen.brush(), toPage, Matrix()).also { strokeInfo[it] = page to pen }
                    }
                    !blockFingers -> resetGesture(ev, -1)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                tap?.let { (x, y) -> if (hypot(ev.x - x, ev.y - y) > 16) tap = null }
                if (penId != -1) {
                    val pi = ev.findPointerIndex(penId)
                    if (pi < 0) return true
                    strokeId?.let { inkView.addToStroke(ev, penId, it, predictor.predict()) }
                    if (erased != null) {
                        for (h in 0 until ev.historySize) eraseAt(ev.getHistoricalX(pi, h), ev.getHistoricalY(pi, h))
                        eraseAt(ev.getX(pi), ev.getY(pi))
                    }
                } else if (!blockFingers) {
                    val s = fingers(ev, -1) ?: return true
                    val g = gesture ?: s
                    val st = gStart ?: s
                    if (mode == 0) {
                        val dSpan = abs(s.third - st.third)
                        val dMove = hypot(s.first - st.first, s.second - st.second)
                        if (max(dSpan, dMove) > 24) mode = if (dSpan > dMove) 2 else 1
                    }
                    if (mode == 2 && g.third > 0 && s.third > 0) zoomBy(s.third / g.third, st.first, st.second)
                    if (mode == 1) {
                        offX += s.first - g.first
                        offY += s.second - g.second
                        clamp()
                    }
                    gesture = s
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (ev.getPointerId(i) == penId) {
                    strokeId?.let { inkView.finishStroke(ev, penId, it) }
                    erased?.let { if (it.isNotEmpty()) push(Removed(it)) }
                    penId = -1; strokeId = null; erased = null
                } else if (!blockFingers) resetGesture(ev, i)
                if (ev.actionMasked == MotionEvent.ACTION_UP) tap?.let { (x, y) -> addText(x, y) }
            }
            MotionEvent.ACTION_CANCEL -> {
                strokeId?.let { inkView.cancelStroke(it, ev) }
                erased?.let { if (it.isNotEmpty()) push(Removed(it)) }
                penId = -1; strokeId = null; erased = null; gesture = null; tap = null
            }
        }
        return true
    }

    private fun fingers(ev: MotionEvent, skip: Int): Triple<Float, Float, Float>? {
        val idx = (0 until ev.pointerCount).filter { it != skip && ev.getToolType(it) == MotionEvent.TOOL_TYPE_FINGER }
        if (idx.isEmpty()) return null
        val cx = idx.map { ev.getX(it) }.average().toFloat()
        val cy = idx.map { ev.getY(it) }.average().toFloat()
        val span = if (idx.size < 2) 0f else idx.map { hypot(ev.getX(it) - cx, ev.getY(it) - cy) }.average().toFloat()
        return Triple(cx, cy, span)
    }

    private fun eraseAt(x: Float, y: Float) {
        val (i, px, py) = hit(x, y) ?: return
        val r = 12f / zoom
        val box = ImmutableBox.fromCenterAndDimensions(ImmutableVec(px, py), 2 * r, 2 * r)
        val gone = pages[i].inks.filter { it.stroke.shape.computeCoverageIsGreaterThan(box, 0f) }
        if (gone.isEmpty()) return
        pages[i].inks.removeAll(gone)
        gone.forEach { erased!! += i to it }
        changed()
    }

    private fun addText(x: Float, y: Float) {
        val (i, px, py) = hit(x, y) ?: return
        val p = pages[i]
        val t = TextBox(px, py, (p.w - px).coerceIn(60f, 260f), "", 12f)
        p.texts += t
        focusText = t
        changed()
    }

    // --- 그리기 ---
    private val renderer = CanvasStrokeRenderer.create()
    private val pagePaint = Paint().apply { color = android.graphics.Color.WHITE }
    private val edgePaint = Paint().apply { color = 0x22000000; style = Paint.Style.STROKE; strokeWidth = 1f }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(c: android.graphics.Canvas, tiles: List<Tile>, bases: Map<Int, Bitmap>) {
        val dst = RectF()
        val m = Matrix()
        // 1) 종이 + PDF
        pages.forEachIndexed { i, p ->
            val top = tops[i] * zoom + offY
            val bottom = top + p.h * zoom
            if (bottom < 0 || top > viewH) return@forEachIndexed
            val l = left(p) * zoom + offX
            dst.set(l, top, l + p.w * zoom, bottom)
            c.drawRect(dst, pagePaint)
            bases[i]?.let { c.drawBitmap(it, null, dst, bmpPaint) } // 저해상도 전체 페이지: 선명한 조각이 오기 전까지 빈칸 대신
            c.drawRect(dst, edgePaint)
            for (t in tiles) if (t.page == i) {
                dst.set(l + t.region.left * zoom, top + t.region.top * zoom, l + t.region.right * zoom, top + t.region.bottom * zoom)
                c.drawBitmap(t.bmp, null, dst, bmpPaint)
            }
        }
        // 2) 필기는 모든 종이 위에 → 페이지 경계를 넘어간 획이 다음 페이지에 가려지지 않음
        pages.forEachIndexed { i, p ->
            val top = tops[i] * zoom + offY
            if (top + p.h * zoom < -viewH || top > 2 * viewH) return@forEachIndexed // 넘친 획까지 고려해 한 화면 여유
            m.setScale(zoom, zoom)
            m.postTranslate(left(p) * zoom + offX, top)
            // 렌더러는 변환을 캔버스에 적용하지 않음(정밀도 계산용) → 직접 concat
            c.save()
            c.concat(m)
            for (k in p.inks) if (k.under) renderer.draw(c, k.stroke, m) // 형광펜은 글씨 아래
            for (k in p.inks) if (!k.under) renderer.draw(c, k.stroke, m)
            c.restore()
        }
    }

    /** 화면에 보이는 페이지 앞뒤 2쪽 */
    fun nearPages(): IntRange {
        val y0 = -offY / zoom
        val y1 = (viewH - offY) / zoom
        val first = pages.indices.firstOrNull { tops[it] + pages[it].h >= y0 } ?: 0
        val last = pages.indices.lastOrNull { tops[it] <= y1 } ?: first
        return (first - 2).coerceAtLeast(0)..(last + 2).coerceAtMost(pages.lastIndex)
    }

    /** 화면 위아래 반 화면씩 여유를 둔 영역 중 PDF가 있는 부분 (페이지 좌표) */
    fun visiblePdfRegions(): List<Pair<Int, RectF>> {
        val y0 = (-offY - viewH / 2) / zoom
        val y1 = (viewH * 1.5f - offY) / zoom
        val x0 = -offX / zoom
        val x1 = (viewW - offX) / zoom
        return pages.indices.mapNotNull { i ->
            val p = pages[i]
            if (p.pdfPage < 0) return@mapNotNull null
            val l = left(p)
            val r = RectF(max(x0, l) - l, max(y0, tops[i]) - tops[i], minOf(x1, l + p.w) - l, minOf(y1, tops[i] + p.h) - tops[i])
            if (r.width() > 0 && r.height() > 0) i to r else null
        }
    }
}

// ---------- 화면 ----------
@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun EditorScreen(store: Store, meta0: NoteMeta, onBack: () -> Unit) {
    var meta by remember { mutableStateOf(meta0) }
    val ed = remember { EditorState(store.loadNote(meta0).toMutableStateList(), store.pens) }
    val pdf = remember { meta0.pdfId?.let { PdfDoc(File(store.pdfDir, "$it.pdf")) } }
    var tiles by remember { mutableStateOf(emptyList<Tile>()) }
    val bases = remember { mutableStateMapOf<Int, Bitmap>() }
    var penSettings by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val prefs = remember { (ctx as MainActivity).getPreferences(Context.MODE_PRIVATE) }
    var barPos by remember { mutableStateOf(Offset(prefs.getFloat("barX", 0.5f), prefs.getFloat("barY", 0f))) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    var renaming by remember { mutableStateOf(false) }
    val activity = LocalContext.current as MainActivity

    fun saveNow() {
        store.writeNote(meta, ed.pages)
        meta = meta.copy(updated = System.currentTimeMillis(), pages = ed.pages.size)
        store.update(meta)
    }
    LaunchedEffect(ed.version) {
        if (ed.version == 0) return@LaunchedEffect
        delay(800)
        withContext(Dispatchers.IO) { store.writeNote(meta, ed.pages) }
        meta = meta.copy(updated = System.currentTimeMillis(), pages = ed.pages.size)
        store.update(meta)
    }
    DisposableEffect(Unit) {
        activity.onStopSave = { if (ed.version > 0) saveNow() } // 백그라운드로 갈 때 바로 저장
        onDispose {
            activity.onStopSave = null
            pdf?.close()
            if (ed.version > 0) {
                val first = ed.pages[0]
                val inks = first.inks.toList()
                val m = meta
                activity.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { store.writeThumb(m, first, inks) }
                    store.thumbTick++
                }
            }
        }
    }
    if (pdf != null) LaunchedEffect(ed.zoom, ed.offX, ed.offY, ed.viewH) {
        delay(120) // 움직임이 멈추면 그 배율로 다시 렌더링
        val z = ed.zoom
        tiles = ed.visiblePdfRegions().map { (i, r) -> Tile(i, r, pdf.render(ed.pages[i].pdfPage, r, z)) }
        // ponytail: 바탕 해상도 고정(가로 1200px) + 주변 5쪽만 유지. 메모리 여유 있으면 범위를 넓힘
        val near = ed.nearPages()
        bases.keys.retainAll(near.toSet())
        for (i in near) {
            val p = ed.pages[i]
            if (p.pdfPage >= 0 && i !in bases) bases[i] = pdf.render(p.pdfPage, RectF(0f, 0f, p.w, p.h), 1200f / p.w)
        }
    }

    Column(Modifier.fillMaxSize().background(pal.editorBg)) {
        Row(
            Modifier.fillMaxWidth().background(pal.bar).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(onClick = { if (ed.version > 0) saveNow(); onBack() }) { Text("← 목록") }
            Column(Modifier.weight(1f).clickable { renaming = true }.padding(4.dp)) {
                Text(meta.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                Text("${ed.pages.size}쪽 · 자동 저장", fontSize = 12.sp, color = pal.muted)
            }
            TextButton(onClick = ed::undo, enabled = ed.canUndo) { Text("↶ 되돌리기") }
            TextButton(onClick = ed::redo, enabled = ed.canRedo) { Text("↷ 다시") }
            Text("${(ed.zoom / ed.fitZoom * 100).roundToInt()}%", fontSize = 14.sp, color = pal.muted)
            TextButton(onClick = ed::addPage) { Text("+ 페이지") }
            FilterChip(ed.fingerDraw, { ed.fingerDraw = !ed.fingerDraw }, label = { Text("손가락 필기") })
        }

        // clipToBounds: 캔버스는 기본적으로 자기 영역 밖에도 그림 → 페이지가 위쪽 메뉴 막대를 덮던 문제
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { ed.setView(it.width.toFloat(), it.height.toFloat()) }) {
            Canvas(Modifier.fillMaxSize()) { ed.draw(drawContext.canvas.nativeCanvas, tiles, bases) }
            AndroidView(
                factory = { ctx -> InProgressStrokesView(ctx).also(ed::attach) },
                modifier = Modifier.fillMaxSize().pointerInteropFilter { ed.onTouch(it) },
            )
            ed.pages.forEachIndexed { i, p -> for (t in p.texts) key(t) { TextBoxView(ed, i, p, t) } }

            // 도구 막대: 왼쪽 손잡이로 끌어서 옮김. 위치는 화면 비율로 저장 → 회전해도 비슷한 자리
            val margin = with(LocalDensity.current) { 12.dp.toPx() }
            fun place(fx: Float, fy: Float) = IntOffset(
                ((ed.viewW - barSize.width) * fx).coerceIn(0f, max(0f, ed.viewW - barSize.width)).roundToInt(),
                ((ed.viewH - barSize.height) * fy).coerceIn(0f, max(0f, ed.viewH - barSize.height)).roundToInt(),
            )
            val barAt = place(barPos.x, barPos.y)
            ToolPalette(
                ed,
                Modifier.offset { barAt }.onSizeChanged { barSize = it }
                    .widthIn(max = with(LocalDensity.current) { max(0f, ed.viewW - 2 * margin).toDp() }),
                onDrag = { d ->
                    val free = Offset(max(1f, ed.viewW - barSize.width), max(1f, ed.viewH - barSize.height))
                    val now = place(barPos.x, barPos.y)
                    barPos = Offset(((now.x + d.x) / free.x).coerceIn(0f, 1f), ((now.y + d.y) / free.y).coerceIn(0f, 1f))
                },
                onDragEnd = { prefs.edit().putFloat("barX", barPos.x).putFloat("barY", barPos.y).apply() },
            ) { penSettings = !penSettings }

            val sel = ed.tool
            if (penSettings && sel is Tool.P && sel.i < ed.pens.size) {
                // 막대가 위쪽 절반이면 아래로, 아래쪽 절반이면 위로 펼침
                val below = barAt.y + barSize.height / 2 < ed.viewH / 2
                val x = (barAt.x + barSize.width / 2 - panelSize.width / 2).coerceIn(0, max(0, ed.viewW.toInt() - panelSize.width))
                val y = if (below) barAt.y + barSize.height + margin.toInt() else barAt.y - margin.toInt() - panelSize.height
                PenSettings(ed, sel.i, Modifier.offset { IntOffset(x, max(0, y)) }.onSizeChanged { panelSize = it }) { penSettings = false; store.saveIndex() }
            }
        }
    }
    if (renaming) NameDialog("노트 이름", meta.title, { renaming = false }) { meta = meta.copy(title = it); store.update(meta) }
}

@Composable
private fun ToolPalette(ed: EditorState, modifier: Modifier, onDrag: (Offset) -> Unit, onDragEnd: () -> Unit, toggleSettings: () -> Unit) {
    val grip = pal.muted
    Row(
        modifier.shadow(8.dp, RoundedCornerShape(16.dp)).background(pal.surface, RoundedCornerShape(16.dp)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(
            Modifier.size(24.dp, 56.dp)
                .semantics { contentDescription = "도구 막대 옮기기" }
                .pointerInput(Unit) { detectDragGestures(onDragEnd = onDragEnd) { c, d -> c.consume(); onDrag(d) } }
        ) {
            for (r in 0..2) for (col in 0..1) {
                drawCircle(grip, 2.dp.toPx(), Offset(size.width / 2 + (col - 0.5f) * 7.dp.toPx(), size.height / 2 + (r - 1) * 7.dp.toPx()))
            }
        }
        ToolItems(ed, toggleSettings)
    }
}

@Composable
private fun ToolItems(ed: EditorState, toggleSettings: () -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()), // 휴대폰처럼 좁으면 밀어서 봄
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ed.pens.forEachIndexed { i, pen ->
            ToolButton(pen.name, ed.tool == Tool.P(i), Color(pen.color)) { if (ed.tool == Tool.P(i)) toggleSettings() else ed.tool = Tool.P(i) }
        }
        Box(Modifier.width(1.dp).height(36.dp).background(pal.line))
        ToolButton("지우개", ed.tool == Tool.Eraser, null) { ed.tool = Tool.Eraser }
        ToolButton("글상자", ed.tool == Tool.Text, null) { ed.tool = Tool.Text }
        ToolButton("+ 펜", false, null) {
            val base = (ed.tool as? Tool.P)?.let { ed.pens.getOrNull(it.i) } ?: ed.pens[0]
            ed.pens += base.copy(name = "커스텀 ${ed.pens.size + 1}")
            ed.tool = Tool.P(ed.pens.lastIndex)
            toggleSettings()
        }
    }
}

@Composable
private fun ToolButton(label: String, selected: Boolean, color: Color?, onClick: () -> Unit) {
    Column(
        Modifier.size(60.dp, 56.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) pal.accentSoft else Color.Transparent)
            .border(2.dp, if (selected) pal.accent else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (color != null) Box(Modifier.size(18.dp).background(color, CircleShape).border(1.dp, Color(0x22000000), CircleShape))
        Text(label, fontSize = 11.sp, maxLines = 1, color = pal.text)
    }
}

@Composable
private fun PenSettings(ed: EditorState, i: Int, modifier: Modifier, close: () -> Unit) {
    val pen = ed.pens[i]
    fun set(p: Pen) { ed.pens[i] = p }
    Column(
        modifier.width(320.dp).shadow(12.dp, RoundedCornerShape(16.dp)).background(pal.surface, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(pen.name, { set(pen.copy(name = it)) }, label = { Text("이름") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PenPreview(pen)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("marker" to "볼펜", "pen" to "브러시(필압)", "hl" to "형광펜").forEach { (f, label) ->
                FilterChip(pen.family == f, { set(pen.copy(family = f, under = f == "hl")) }, label = { Text(label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Swatches.forEach { c ->
                val same = (c and 0xFFFFFF) == (pen.color and 0xFFFFFF)
                Box(
                    Modifier.size(24.dp).background(Color(c), CircleShape)
                        .border(if (same) 3.dp else 0.dp, pal.accent, CircleShape)
                        .clickable { set(pen.copy(color = (pen.color and 0xFF000000.toInt()) or (c and 0xFFFFFF))) }
                )
            }
        }
        Text("굵기 ${"%.1f".format(pen.size)}", fontSize = 13.sp)
        Slider(pen.size, { set(pen.copy(size = it)) }, valueRange = 0.5f..40f)
        val alpha = (pen.color ushr 24) / 255f
        Text("투명도 ${(alpha * 100).roundToInt()}%", fontSize = 13.sp)
        Slider(alpha, { set(pen.copy(color = ((it * 255).roundToInt() shl 24) or (pen.color and 0xFFFFFF))) }, valueRange = 0.05f..1f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("글씨 아래에 칠하기", Modifier.weight(1f), fontSize = 13.sp)
            Switch(pen.under, { set(pen.copy(under = it)) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ed.pens.size > 1) TextButton(onClick = { ed.pens.removeAt(i); ed.tool = Tool.P(0); close() }) { Text("이 펜 삭제", color = pal.danger) }
            Spacer(Modifier.weight(1f))
            Button(onClick = close) { Text("완료") }
        }
    }
}

@Composable
private fun PenPreview(pen: Pen) {
    val renderer = remember { CanvasStrokeRenderer.create() }
    val stroke = remember(pen) {
        val b = MutableStrokeInputBatch()
        for (k in 0..40) {
            val t = k / 40f
            b.add(InputToolType.STYLUS, 10 + t * 220, 22 + sin(t * 9) * 10, (k * 8).toLong(), pressure = 0.25f + 0.7f * sin(t * 3.14f))
        }
        Stroke(pen.brush(), b)
    }
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
        // 획(가로 220, 세로 ±10 + 굵기)이 상자 안에 들어오게 맞추고 가운데 정렬. 아주 굵은 펜은 잘림
        val k = minOf(size.width / 250f, size.height / 50f)
        val m = Matrix().apply { setScale(k, k); postTranslate(size.width / 2 - 120 * k, size.height / 2 - 22 * k) }
        val c = drawContext.canvas.nativeCanvas
        c.save(); c.concat(m)
        renderer.draw(c, stroke, m)
        c.restore()
    }
}

/** 원노트식 글상자: 글상자 도구일 때만 편집, 위쪽 막대로 이동, 오른쪽 손잡이로 너비 조절. 비우면 사라짐 */
@Composable
private fun TextBoxView(ed: EditorState, i: Int, p: Page, t: TextBox) {
    val d = LocalDensity.current
    val z = ed.zoom
    val style = TextStyle(fontSize = with(d) { (t.size * z).toSp() }, color = PaperInk)
    val pos = Modifier
        .offset { IntOffset(((ed.left(p) + t.x) * ed.zoom + ed.offX).roundToInt(), ((ed.tops[i] + t.y) * ed.zoom + ed.offY).roundToInt() - with(d) { 14.dp.roundToPx() }) }
        .width(with(d) { (t.w * z).toDp() })
    if (ed.tool != Tool.Text) {
        Column(pos) {
            Spacer(Modifier.height(14.dp))
            Text(t.text, Modifier.padding(4.dp), style = style)
        }
        return
    }
    val fr = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    Box(pos) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(14.dp).background(if (focused) pal.accent else Color(0x22000000), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .pointerInput(t) { detectDragGestures { c, drag -> c.consume(); t.x += drag.x / ed.zoom; t.y += drag.y / ed.zoom; ed.changed() } }
            )
            BasicTextField(
                t.text, { t.text = it; ed.changed() },
                Modifier.fillMaxWidth().background(Color(0x08000000)).border(1.dp, if (focused) pal.accent else Color(0x33000000)).padding(4.dp)
                    .focusRequester(fr)
                    .onFocusChanged {
                        if (focused && !it.isFocused && t.text.isBlank()) { p.texts.remove(t); ed.changed() }
                        focused = it.isFocused
                    },
                textStyle = style,
            )
        }
        Box(
            Modifier.align(Alignment.CenterEnd).offset(x = 6.dp).size(12.dp, 32.dp).background(pal.accent, RoundedCornerShape(6.dp))
                .pointerInput(t) { detectDragGestures { c, drag -> c.consume(); t.w = (t.w + drag.x / ed.zoom).coerceAtLeast(40f); ed.changed() } }
        )
    }
    LaunchedEffect(Unit) { if (ed.focusText === t) { ed.focusText = null; fr.requestFocus() } }
}
