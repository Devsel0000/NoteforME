package com.noteforme

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import androidx.ink.strokes.StrokeInput
import androidx.input.motionprediction.MotionEventPredictor
import androidx.lifecycle.lifecycleScope
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PaperInk = Color(0xFF1C1C1E) // 글상자 글씨. 종이가 늘 흰색이라 고정
private val Swatches = listOf(0xFF1C1C1E, 0xFF1A3A8A, 0xFF3048C4, 0xFFD63B2F, 0xFF2E8B6E, 0xFFD9772B, 0xFFFFD600, 0xFF8E5BD0, 0xFFE05C9A, 0xFF7A7A80)
    .map { it.toInt() }
val BACKGROUNDS = listOf("plain" to "무지", "lined" to "줄", "grid" to "모눈", "dots" to "점")

sealed interface Tool {
    data class P(val i: Int) : Tool
    data object Eraser : Tool
    data object Text : Tool
    data object Lasso : Tool
}

// ---------- PDF: 보이는 영역만 현재 배율로 렌더링 → 확대해도 원본 화질, 메모리는 화면 크기만큼 ----------
class Tile(val page: Page, val region: RectF, val bmp: Bitmap)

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
/** 되돌리기 한 칸: 이미 적용된 변경을 되돌리는 법과 다시 하는 법. 페이지는 번호가 아니라 객체로 잡아서 순서가 바뀌어도 안전 */
class Change(val undo: () -> Unit, val redo: () -> Unit)

/** 올가미 선택: 한 페이지 안의 획, 글상자, 이미지 */
class Sel(val page: Page, val inks: List<Ink>, val texts: List<TextBox>, val images: List<PageImage>, val box: RectF)

class EditorState(val pages: MutableList<Page>, val pens: MutableList<Pen>) {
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
    var editing by mutableStateOf<Pair<Page, TextBox>?>(null) // 키보드로 입력 중인 글상자
    private val undos = mutableStateListOf<Change>()
    private val redos = mutableStateListOf<Change>()
    val canUndo get() = undos.isNotEmpty()
    val canRedo get() = redos.isNotEmpty()
    var accent = 0 // 선택 표시 색 (테마에서)
    var onPageDown: () -> Unit = {} // 페이지 영역을 누르면: 펜 설정, 페이지 창 닫기

    private val gap = 16f
    var spread by mutableStateOf(false) // 두 쪽 보기: 두 장씩 나란히
    var eraserAt by mutableStateOf<Offset?>(null) // 지우개 커서 (화면 좌표)
    var eraserR by mutableFloatStateOf(12f) // 지우개 반지름 (화면 px)
    var eraserPartial by mutableStateOf(false) // true: 닿은 부분만 / false: 획 통째로
    var readOnly by mutableStateOf(false) // 읽기 모드: 필기/편집 막고 보기만
    var startPage = 0 // 처음 보여줄 페이지 (마지막에 본 곳)
    /** 페이지 배치. xs/ys = 페이지별 왼쪽 위(ys 마지막 = 전체 높이), w = 전체 너비. 두 쪽 보기면 한 줄에 2장 */
    private class Layout(val xs: List<Float>, val ys: List<Float>, val w: Float)
    private val lay by derivedStateOf {
        val step = if (spread) 2 else 1
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val rw = ArrayList<Float>()
        var y = gap; var w = 0f
        for (i in pages.indices step step) {
            val row = pages.subList(i, minOf(i + step, pages.size))
            val width = row.sumOf { it.w.toDouble() }.toFloat() + gap * (row.size - 1)
            var x = 0f
            for (p in row) { xs += x; ys += y; rw += width; x += p.w + gap }
            w = max(w, width); y += row.maxOf { it.h } + gap
        }
        Layout(xs.mapIndexed { i, x -> x + (w - rw[i]) / 2 }, ys + y, w)
    }
    val contentW get() = lay.w
    val tops get() = lay.ys // 마지막 = 전체 높이
    fun left(p: Page) = lay.xs[pages.indexOf(p)]
    fun top(p: Page) = tops[pages.indexOf(p)]

    fun showSpread(on: Boolean) {
        val c = current
        spread = on
        fitZoom = viewW * 0.96f / contentW
        zoom = fitZoom
        offX = 0f
        goTo(c)
    }

    /** 화면 가운데에 걸친 페이지 */
    val current by derivedStateOf {
        val mid = (viewH / 2 - offY) / zoom
        pages.indices.firstOrNull { tops[it] + pages[it].h + gap / 2 > mid } ?: pages.lastIndex
    }

    fun changed() {
        version++
        growPages()
        if (viewW > 0) clamp()
    }

    fun setView(w: Float, h: Float) {
        val first = viewW == 0f
        viewW = w; viewH = h
        fitZoom = w * 0.96f / contentW
        if (first) zoom = fitZoom
        clamp()
        reveal()
        if (first) goTo(startPage)
    }

    private fun clamp() {
        val cw = contentW * zoom
        val extra = if (editing != null) viewH / 2 else 0f // 맨 아래 글상자도 키보드 위로 올릴 수 있게
        val ch = tops.last() * zoom + extra
        offX = if (cw <= viewW) (viewW - cw) / 2 else offX.coerceIn(viewW - cw, 0f)
        offY = if (ch <= viewH) 0f else offY.coerceIn(viewH - ch, 0f)
    }

    /** 입력 중인 글상자가 (키보드로 줄어든) 화면 안에 보이게 */
    fun reveal() {
        val (p, t) = editing ?: return
        if (p !in pages) return
        val y0 = (top(p) + t.y) * zoom + offY - 24
        val y1 = y0 + (t.size * 4 + 24) * zoom + 48
        if (y1 > viewH) offY -= y1 - viewH
        else if (y0 < 0) offY -= y0
        clamp()
    }

    fun zoomBy(f: Float, fx: Float, fy: Float) {
        val nz = (zoom * f).coerceIn(fitZoom * 0.4f, fitZoom * 8f)
        val k = nz / zoom
        offX = fx - (fx - offX) * k
        offY = fy - (fy - offY) * k
        zoom = nz
        clamp()
    }

    fun goTo(i: Int) {
        offY = -(tops[i.coerceIn(pages.indices)] - gap / 2) * zoom
        clamp()
    }

    /** 화면 좌표 → (페이지, 페이지 안 좌표) */
    private fun hit(x: Float, y: Float): Triple<Page, Float, Float>? {
        val cy = (y - offY) / zoom
        val cx = (x - offX) / zoom
        val xs = lay.xs
        val i = pages.indices.firstOrNull { cy >= tops[it] && cy < tops[it] + pages[it].h && cx - xs[it] in 0f..pages[it].w } ?: return null
        return Triple(pages[i], cx - xs[i], cy - tops[i])
    }

    fun pageToScreen(p: Page) = Matrix().apply {
        setTranslate(left(p), top(p))
        postScale(zoom, zoom)
        postTranslate(offX, offY)
    }

    // --- 되돌리기 ---
    fun record(c: Change) { undos += c; redos.clear(); changed() }
    fun undo() { clearSel(); undos.removeLastOrNull()?.let { it.undo(); redos += it; changed() } }
    fun redo() { clearSel(); redos.removeLastOrNull()?.let { it.redo(); undos += it; changed() } }

    // --- 페이지 ---
    fun insertPage(at: Int, bg: String) {
        val ref = pages.getOrNull(at - 1) ?: pages[0]
        val p = Page(ref.w, if (ref.grow) 842f else ref.h, -1, bg)
        pages.add(at, p)
        record(Change({ pages.remove(p) }, { pages.add(at.coerceAtMost(pages.size), p) }))
    }

    fun deletePage(p: Page) {
        if (pages.size == 1) return
        val at = pages.indexOf(p)
        pages.removeAt(at)
        clearSel()
        record(Change({ pages.add(at.coerceAtMost(pages.size), p) }, { pages.remove(p) }))
    }

    fun movePage(p: Page, dir: Int) {
        val a = pages.indexOf(p)
        val b = a + dir
        if (b !in pages.indices) return
        val swap = { val i = pages.indexOf(p); val j = i + dir; pages[i] = pages[j]; pages[j] = p }
        val back = { val i = pages.indexOf(p); val j = i - dir; pages[i] = pages[j]; pages[j] = p }
        swap()
        record(Change(back, swap))
    }

    fun addImage(file: String, iw: Int, ih: Int) {
        val p = pages.getOrNull(current) ?: return
        var w = p.w * 0.6f
        var h = w * ih / iw
        if (h > p.h * 0.7f) { h = p.h * 0.7f; w = h * iw / ih }
        val im = PageImage(file, (p.w - w) / 2, (p.h - h) / 2, w, h)
        p.images += im
        record(Change({ p.images.remove(im) }, { p.images += im }))
        tool = Tool.Lasso // 바로 옮기고 키울 수 있게 선택 상태로
        sel = Sel(p, emptyList(), emptyList(), listOf(im), RectF(im.x, im.y, im.x + w, im.y + h))
    }

    /** 무한 스크롤 페이지: 내용이 아래쪽 300pt 안으로 들어오면 900pt 늘림. ponytail: 늘리기만 함(지우거나 되돌려도 안 줄어듦) */
    private fun growPages() {
        for (p in pages) if (p.grow) {
            var y = 0f
            for (k in p.inks) k.stroke.shape.computeBoundingBox()?.let { y = max(y, it.yMax) }
            for (t in p.texts) y = max(y, t.y + t.size * 3)
            for (im in p.images) y = max(y, im.y + im.h)
            if (y + 300 > p.h) p.h = y + 900
        }
    }

    fun setGrow(p: Page, on: Boolean) {
        if (p.grow == on) return
        p.grow = on
        record(Change({ p.grow = !on }, { p.grow = on }))
    }

    fun toggleMark(p: Page) { p.mark = !p.mark; changed() }

    fun setBg(targets: List<Page>, bg: String) {
        val old = targets.map { it.bg }
        targets.forEach { it.bg = bg }
        record(Change({ targets.forEachIndexed { i, p -> p.bg = old[i] } }, { targets.forEach { it.bg = bg } }))
    }

    // --- 필기 ---
    lateinit var inkView: InProgressStrokesView
    private lateinit var predictor: MotionEventPredictor
    private val strokeInfo = HashMap<InProgressStrokeId, Pair<Page, Pen>>()

    fun attach(v: InProgressStrokesView) {
        inkView = v
        predictor = MotionEventPredictor.newInstance(v)
        v.eagerInit()
        v.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
            override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
                for ((id, s) in strokes) {
                    val (page, pen) = strokeInfo.remove(id) ?: continue
                    val raw = Ink(s, pen.family, pen.under)
                    val ink = if (snapIds.remove(id)) raw.snapped() ?: raw else raw // 멈춘 채로 뗀 획은 반듯하게
                    page.inks += ink
                    record(Change({ page.inks.remove(ink) }, { page.inks += ink }))
                }
                v.removeFinishedStrokes(strokes.keys)
            }
        })
    }

    private var penId = -1 // 지금 필기 중인 포인터. 이 동안 다른 터치(손바닥)는 무시
    private var strokeId: InProgressStrokeId? = null
    private var erased: MutableList<Triple<Page, Ink, List<Ink>>>? = null // (페이지, 지워진 획, 대신 남은 조각들)
    private var holdX = 0f // 펜이 거의 안 움직인 채 머문 자리와 시작 시각 → 떼면 도형 보정
    private var holdY = 0f
    private var holdAt = 0L
    private val snapIds = HashSet<InProgressStrokeId>()
    private var gesture: Triple<Float, Float, Float>? = null // 손가락 중심 x, y, 벌어진 정도
    private var gStart: Triple<Float, Float, Float>? = null
    private var mode = 0 // 두 손가락: 0 아직 모름, 1 이동, 2 확대. 손가락 수가 바뀔 때까지 고정 → 떨림 없음
    private var blockFingers = false
    private var tap: Pair<Float, Float>? = null

    private fun resetGesture(ev: MotionEvent, skip: Int) {
        gesture = fingers(ev, skip)
        gStart = gesture
        mode = if ((gesture?.third ?: 0f) == 0f) 1 else 0 // 한 손가락은 항상 이동
    }

    fun onTouch(ev: MotionEvent): Boolean {
        predictor.record(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) onPageDown()
        val i = ev.actionIndex
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    blockFingers = false
                    tap = if (tool == Tool.Text && !readOnly) ev.x to ev.y else null
                } else tap = null
                if (penId != -1) return true
                val t = ev.getToolType(i)
                val finger = t == MotionEvent.TOOL_TYPE_FINGER
                val stylus = !readOnly && (!finger || fingerDraw) // 읽기 모드: 펜도 손가락처럼 이동/확대만
                val x = ev.getX(i)
                val y = ev.getY(i)
                when {
                    // 선택 영역은 손가락으로도 옮길 수 있음
                    !readOnly && tool == Tool.Lasso && ev.actionMasked == MotionEvent.ACTION_DOWN && grabSel(x, y) -> {
                        penId = ev.getPointerId(i); blockFingers = true; gesture = null
                    }
                    !readOnly && (t == MotionEvent.TOOL_TYPE_ERASER || (stylus && tool == Tool.Eraser)) -> {
                        penId = ev.getPointerId(i); erased = mutableListOf(); blockFingers = true; gesture = null
                        eraseAt(x, y)
                    }
                    stylus && tool == Tool.Lasso -> {
                        penId = ev.getPointerId(i); blockFingers = true; gesture = null
                        clearSel()
                        lassoPage = hit(x, y)?.first
                        lasso.clear(); lasso += Offset(x, y)
                    }
                    stylus && tool is Tool.P -> {
                        penId = ev.getPointerId(i); blockFingers = true; gesture = null
                        val (page) = hit(x, y) ?: return true // 페이지 밖: 손바닥 차단만
                        val pen = pens[(tool as Tool.P).i]
                        val toPage = Matrix().also { pageToScreen(page).invert(it) }
                        strokeId = inkView.startStroke(ev, penId, pen.brush(), toPage, Matrix()).also { strokeInfo[it] = page to pen }
                        holdX = x; holdY = y; holdAt = ev.eventTime
                    }
                    !blockFingers -> resetGesture(ev, -1)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                tap?.let { (x, y) -> if (hypot(ev.x - x, ev.y - y) > 16) tap = null }
                if (penId != -1) {
                    val pi = ev.findPointerIndex(penId)
                    if (pi < 0) return true
                    if (strokeId != null && hypot(ev.getX(pi) - holdX, ev.getY(pi) - holdY) > 10f) {
                        holdX = ev.getX(pi); holdY = ev.getY(pi); holdAt = ev.eventTime
                    }
                    strokeId?.let { inkView.addToStroke(ev, penId, it, predictor.predict()) }
                    if (erased != null) {
                        for (h in 0 until ev.historySize) eraseAt(ev.getHistoricalX(pi, h), ev.getHistoricalY(pi, h))
                        eraseAt(ev.getX(pi), ev.getY(pi))
                    }
                    if (lassoPage != null && grab == 0) {
                        val o = Offset(ev.getX(pi), ev.getY(pi))
                        if ((o - lasso.last()).getDistance() > 4) lasso += o
                    }
                    if (grab != 0) dragSel(ev.getX(pi), ev.getY(pi))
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
                    strokeId?.let { if (ev.eventTime - holdAt >= 450) snapIds += it; inkView.finishStroke(ev, penId, it) }
                    finishErase()
                    if (grab != 0) commitSel() else finishLasso()
                    penId = -1; strokeId = null
                } else if (!blockFingers) resetGesture(ev, i)
                if (ev.actionMasked == MotionEvent.ACTION_UP) tap?.let { (x, y) -> addText(x, y) }
            }
            MotionEvent.ACTION_CANCEL -> {
                strokeId?.let { inkView.cancelStroke(it, ev); strokeInfo.remove(it) }
                finishErase()
                if (grab != 0) commitSel()
                lasso.clear(); lassoPage = null
                penId = -1; strokeId = null; gesture = null; tap = null
            }
        }
        return true
    }

    private fun fingers(ev: MotionEvent, skip: Int): Triple<Float, Float, Float>? {
        val idx = (0 until ev.pointerCount).filter { it != skip && (readOnly || ev.getToolType(it) == MotionEvent.TOOL_TYPE_FINGER) }
        if (idx.isEmpty()) return null
        val cx = idx.map { ev.getX(it) }.average().toFloat()
        val cy = idx.map { ev.getY(it) }.average().toFloat()
        val span = if (idx.size < 2) 0f else idx.map { hypot(ev.getX(it) - cx, ev.getY(it) - cy) }.average().toFloat()
        return Triple(cx, cy, span)
    }

    private fun eraseAt(x: Float, y: Float) {
        val (p, px, py) = hit(x, y) ?: return
        val r = eraserR / zoom
        val box = ImmutableBox.fromCenterAndDimensions(ImmutableVec(px, py), 2 * r, 2 * r)
        var any = false
        for (k in p.inks.filter { it.stroke.shape.computeCoverageIsGreaterThan(box, 0f) }) {
            val pieces = if (eraserPartial) k.cut(px, py, r) ?: continue else emptyList()
            p.inks.remove(k)
            p.inks += pieces
            erased!! += Triple(p, k, pieces)
            any = true
        }
        if (any) changed()
    }

    private fun finishErase() {
        val e = erased ?: return
        erased = null
        if (e.isNotEmpty()) record(Change(
            { e.asReversed().forEach { (p, k, add) -> p.inks.removeAll(add); p.inks += k } },
            { e.forEach { (p, k, add) -> p.inks.remove(k); p.inks += add } },
        ))
    }

    // --- 글상자 ---
    private fun addText(x: Float, y: Float) {
        val (p, px, py) = hit(x, y) ?: return
        val t = TextBox(px, py, (p.w - px).coerceIn(60f, 260f), "", 12f)
        t.fresh = true
        p.texts += t
        focusText = t
        changed()
    }

    /** 입력을 마쳤을 때(포커스가 빠질 때) 한 번에 기록. 비면 지움 */
    fun textDone(p: Page, t: TextBox, before: String) {
        if (editing?.second === t) editing = null
        when {
            t.text.isBlank() -> {
                p.texts.remove(t)
                if (t.fresh) changed()
                else record(Change({ t.text = before; p.texts += t }, { p.texts.remove(t) }))
            }
            t.fresh -> {
                t.fresh = false
                record(Change({ p.texts.remove(t) }, { p.texts += t }))
            }
            t.text != before -> {
                val after = t.text
                record(Change({ t.text = before }, { t.text = after }))
            }
        }
    }

    /** 글상자 이동/너비 조절을 마쳤을 때 */
    fun textMoved(t: TextBox, before: FloatArray) {
        val after = floatArrayOf(t.x, t.y, t.w)
        if (before.contentEquals(after)) return
        val set = { v: FloatArray -> t.x = v[0]; t.y = v[1]; t.w = v[2] }
        record(Change({ set(before) }, { set(after) }))
    }

    // --- 올가미 ---
    val lasso = mutableStateListOf<Offset>() // 화면 좌표
    private var lassoPage: Page? = null
    var sel by mutableStateOf<Sel?>(null)
    var selM by mutableStateOf<Matrix?>(null) // 끄는 동안 미리보기 변환(페이지 좌표)
    private var grab = 0 // 1 이동, 2 크기
    private var grabAt = Offset.Zero
    private var selK = 1f
    private var textStart = emptyList<FloatArray>()
    private var imageStart = emptyList<FloatArray>()

    fun clearSel() { sel = null; selM = null; grab = 0 }

    fun selScreenRect(): RectF? {
        val s = sel ?: return null
        if (s.page !in pages) return null
        return RectF(s.box).also { r -> pageToScreen(s.page).also { m -> selM?.let { m.preConcat(it) } }.mapRect(r) }
    }

    private fun grabSel(x: Float, y: Float): Boolean {
        val r = selScreenRect() ?: return false
        grab = when {
            hypot(x - r.right, y - r.bottom) < 36 -> 2
            RectF(r).apply { inset(-16f, -16f) }.contains(x, y) -> 1
            else -> 0
        }
        if (grab == 0) return false
        grabAt = Offset(x, y)
        textStart = sel!!.texts.map { floatArrayOf(it.x, it.y, it.w, it.size) }
        imageStart = sel!!.images.map { floatArrayOf(it.x, it.y, it.w, it.h) }
        return true
    }

    private fun dragSel(x: Float, y: Float) {
        val s = sel ?: return
        val dx = (x - grabAt.x) / zoom
        val dy = (y - grabAt.y) / zoom
        val m = Matrix()
        if (grab == 1) {
            selK = 1f
            m.setTranslate(dx, dy)
        } else {
            val b = s.box
            selK = (max((b.width() + dx) / b.width(), (b.height() + dy) / b.height())).coerceIn(0.2f, 8f)
            m.setScale(selK, selK, b.left, b.top)
        }
        selM = m
        val pt = FloatArray(2)
        s.texts.forEachIndexed { i, t -> // 글상자는 바로 옮김 (기록은 놓을 때)
            val o = textStart[i]
            pt[0] = o[0]; pt[1] = o[1]; m.mapPoints(pt)
            t.x = pt[0]; t.y = pt[1]; t.w = o[2] * selK; t.size = o[3] * selK
        }
        s.images.forEachIndexed { i, im ->
            val o = imageStart[i]
            pt[0] = o[0]; pt[1] = o[1]; m.mapPoints(pt)
            im.x = pt[0]; im.y = pt[1]; im.w = o[2] * selK; im.h = o[3] * selK
        }
    }

    private fun commitSel() {
        val s = sel
        val m = selM
        grab = 0
        if (s == null || m == null || m.isIdentity) { selM = null; return }
        val k = selK
        val old = s.inks
        val new = old.map { it.transformed(m, k) }
        val p = s.page
        val swap = { from: List<Ink>, to: List<Ink> -> from.forEachIndexed { i, ink -> val at = p.inks.indexOf(ink); if (at >= 0) p.inks[at] = to[i] } }
        swap(old, new)
        val tBefore = textStart
        val tAfter = s.texts.map { floatArrayOf(it.x, it.y, it.w, it.size) }
        val setT = { v: List<FloatArray> -> s.texts.forEachIndexed { i, t -> t.x = v[i][0]; t.y = v[i][1]; t.w = v[i][2]; t.size = v[i][3] } }
        val iBefore = imageStart
        val iAfter = s.images.map { floatArrayOf(it.x, it.y, it.w, it.h) }
        val setI = { v: List<FloatArray> -> s.images.forEachIndexed { i, im -> im.x = v[i][0]; im.y = v[i][1]; im.w = v[i][2]; im.h = v[i][3] } }
        record(Change({ swap(new, old); setT(tBefore); setI(iBefore) }, { swap(old, new); setT(tAfter); setI(iAfter) }))
        sel = Sel(p, new, s.texts, s.images, RectF(s.box).also { m.mapRect(it) })
        selM = null
    }

    private fun finishLasso() {
        val p = lassoPage
        lassoPage = null
        val pts = lasso.toList()
        lasso.clear()
        if (p == null || pts.isEmpty()) return
        val inv = Matrix().also { pageToScreen(p).invert(it) }
        if (pts.size < 3) { // 올가미가 아니라 탭: 눌린 이미지를 선택
            val q = floatArrayOf(pts[0].x, pts[0].y)
            inv.mapPoints(q)
            p.images.lastOrNull { q[0] in it.x..it.x + it.w && q[1] in it.y..it.y + it.h }?.let {
                sel = Sel(p, emptyList(), emptyList(), listOf(it), RectF(it.x, it.y, it.x + it.w, it.y + it.h))
            }
            return
        }
        val poly = FloatArray(pts.size * 2).also { a -> pts.forEachIndexed { i, o -> a[2 * i] = o.x; a[2 * i + 1] = o.y } }
        inv.mapPoints(poly)
        val si = StrokeInput()
        val inks = p.inks.filter { ink -> // 입력점 절반 이상이 올가미 안
            val inp = ink.stroke.inputs
            val step = max(1, inp.size / 24)
            var n = 0; var hits = 0
            for (j in 0 until inp.size step step) { inp.populate(j, si); n++; if (insidePolygon(si.x, si.y, poly)) hits++ }
            hits * 2 >= n
        }
        val texts = p.texts.filter { insidePolygon(it.x + it.w / 2, it.y + it.size, poly) }
        val images = p.images.filter { insidePolygon(it.x + it.w / 2, it.y + it.h / 2, poly) }
        if (inks.isEmpty() && texts.isEmpty() && images.isEmpty()) return
        val box = RectF()
        for (ink in inks) ink.stroke.shape.computeBoundingBox()?.let { box.union(it.xMin, it.yMin, it.xMax, it.yMax) }
        for (t in texts) box.union(t.x, t.y, t.x + t.w, t.y + t.size * 2)
        for (im in images) box.union(im.x, im.y, im.x + im.w, im.y + im.h)
        sel = Sel(p, inks, texts, images, box)
    }

    fun deleteSel() {
        val s = sel ?: return
        val p = s.page
        p.inks.removeAll(s.inks); p.texts.removeAll(s.texts); p.images.removeAll(s.images)
        record(Change({ p.inks += s.inks; p.texts += s.texts; p.images += s.images }, { p.inks.removeAll(s.inks); p.texts.removeAll(s.texts); p.images.removeAll(s.images) }))
        clearSel()
    }

    // --- 그리기 ---
    private val renderer = CanvasStrokeRenderer.create()
    private val pagePaint = Paint().apply { color = android.graphics.Color.WHITE }
    private val edgePaint = Paint().apply { color = 0x22000000; style = Paint.Style.STROKE; strokeWidth = 1f }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f) }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; color = 0xCC555555.toInt() }

    fun draw(c: android.graphics.Canvas, tiles: List<Tile>, bases: Map<Page, Bitmap>) {
        val dst = RectF()
        val m = Matrix()
        val s = sel
        val moving = s != null && selM != null
        // 1) 종이 + PDF + 배경 무늬
        pages.forEachIndexed { i, p ->
            val top = tops[i] * zoom + offY
            val bottom = top + p.h * zoom
            if (bottom < 0 || top > viewH) return@forEachIndexed
            val l = lay.xs[i] * zoom + offX
            dst.set(l, top, l + p.w * zoom, bottom)
            c.drawRect(dst, pagePaint)
            bases[p]?.let { c.drawBitmap(it, null, dst, bmpPaint) } // 저해상도 전체 페이지: 선명한 조각이 오기 전까지 빈칸 대신
            c.drawRect(dst, edgePaint)
            for (t in tiles) if (t.page === p) {
                dst.set(l + t.region.left * zoom, top + t.region.top * zoom, l + t.region.right * zoom, top + t.region.bottom * zoom)
                c.drawBitmap(t.bmp, null, dst, bmpPaint)
            }
            if (p.bg != "plain" && p.pdfPage < 0) {
                c.save()
                c.clipRect(l, top, l + p.w * zoom, bottom)
                c.translate(l, top); c.scale(zoom, zoom)
                drawPaper(c, p)
                c.restore()
            }
            if (p.images.isNotEmpty()) {
                c.save()
                c.translate(l, top); c.scale(zoom, zoom)
                drawImages(c, p)
                c.restore()
            }
        }
        // 2) 필기는 모든 종이 위에 → 페이지 경계를 넘어간 획이 다음 페이지에 가려지지 않음
        pages.forEachIndexed { i, p ->
            val top = tops[i] * zoom + offY
            if (top + p.h * zoom < -viewH || top > 2 * viewH) return@forEachIndexed // 넘친 획까지 고려해 한 화면 여유
            m.setScale(zoom, zoom)
            m.postTranslate(lay.xs[i] * zoom + offX, top)
            // 렌더러는 변환을 캔버스에 적용하지 않음(정밀도 계산용) → 직접 concat
            c.save()
            c.concat(m)
            val hidden = if (moving && s.page === p) s.inks.toSet() else emptySet()
            // 화면 밖 획은 그리지 않음 (획이 많아도 끌 때 부드럽게)
            val vl = -offX / zoom - lay.xs[i]; val vt = -offY / zoom - tops[i]
            val vr = vl + viewW / zoom; val vb = vt + viewH / zoom
            fun vis(k: Ink) = k.stroke.shape.computeBoundingBox()?.let { it.xMax >= vl && it.xMin <= vr && it.yMax >= vt && it.yMin <= vb } ?: true
            for (k in p.inks) if (k.under && k !in hidden && vis(k)) renderer.draw(c, k.stroke, m) // 형광펜은 글씨 아래
            for (k in p.inks) if (!k.under && k !in hidden && vis(k)) renderer.draw(c, k.stroke, m)
            if (hidden.isNotEmpty()) {
                c.concat(selM)
                val mm = Matrix(m).apply { preConcat(selM) }
                for (k in hidden) renderer.draw(c, k.stroke, mm)
            }
            c.restore()
        }
        // 3) 올가미 선, 선택 상자
        selPaint.color = accent
        handlePaint.color = accent
        if (lasso.size > 1) {
            val path = Path().apply { moveTo(lasso[0].x, lasso[0].y); for (o in lasso) lineTo(o.x, o.y) }
            c.drawPath(path, selPaint)
        }
        selScreenRect()?.let { r ->
            c.drawRect(r, selPaint)
            c.drawCircle(r.right, r.bottom, 14f, handlePaint)
        }
        eraserAt?.let { c.drawCircle(it.x, it.y, eraserR, eraserPaint) }
    }

    /** 화면에 보이는 페이지 앞뒤 2쪽 */
    fun nearPages(): List<Page> {
        val y0 = -offY / zoom
        val y1 = (viewH - offY) / zoom
        val first = pages.indices.firstOrNull { tops[it] + pages[it].h >= y0 } ?: 0
        val last = pages.indices.lastOrNull { tops[it] <= y1 } ?: first
        return pages.subList((first - 2).coerceAtLeast(0), (last + 3).coerceAtMost(pages.size)).toList()
    }

    /** 화면 위아래 반 화면씩 여유를 둔 영역 중 PDF가 있는 부분 (페이지 좌표) */
    fun visiblePdfRegions(): List<Pair<Page, RectF>> {
        val y0 = (-offY - viewH / 2) / zoom
        val y1 = (viewH * 1.5f - offY) / zoom
        val x0 = -offX / zoom
        val x1 = (viewW - offX) / zoom
        return pages.indices.mapNotNull { i ->
            val p = pages[i]
            if (p.pdfPage < 0) return@mapNotNull null
            val l = lay.xs[i]
            val r = RectF(max(x0, l) - l, max(y0, tops[i]) - tops[i], minOf(x1, l + p.w) - l, minOf(y1, tops[i] + p.h) - tops[i])
            if (r.width() > 0 && r.height() > 0) p to r else null
        }
    }
}

// ---------- 화면 ----------
@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun EditorScreen(store: Store, meta0: NoteMeta, onBack: () -> Unit) {
    var meta by remember { mutableStateOf(meta0) }
    val ctx = LocalContext.current
    val activity = ctx as MainActivity
    val prefs = remember { activity.getPreferences(Context.MODE_PRIVATE) }
    val ed = remember {
        EditorState(store.loadNote(meta0).toMutableStateList(), store.pens).apply {
            // 노트마다 마지막에 본 쪽, 두 쪽 보기, 읽기 모드를 기억. 지우개 설정은 공통
            startPage = prefs.getInt("page_${meta0.id}", 0)
            spread = prefs.getBoolean("spread_${meta0.id}", false)
            readOnly = prefs.getBoolean("read_${meta0.id}", false)
            eraserR = prefs.getFloat("eraserR", 12f)
            eraserPartial = prefs.getBoolean("eraserPartial", false)
        }
    }
    fun savePrefs() = prefs.edit().putInt("page_${meta0.id}", ed.current)
        .putBoolean("spread_${meta0.id}", ed.spread).putBoolean("read_${meta0.id}", ed.readOnly)
        .putFloat("eraserR", ed.eraserR).putBoolean("eraserPartial", ed.eraserPartial).apply()
    ed.accent = pal.accent.toArgb()
    val pdf = remember { meta0.pdfId?.let { PdfDoc(File(store.pdfDir, "$it.pdf")) } }
    var tiles by remember { mutableStateOf(emptyList<Tile>()) }
    val bases = remember { mutableStateMapOf<Page, Bitmap>() }
    var penSettings by remember { mutableStateOf(false) }
    var pagePanel by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<Int?>(null) }
    val compact = LocalConfiguration.current.screenWidthDp < 600
    val scope = rememberCoroutineScope()
    // 휴대폰은 엄지 닿는 아래쪽, 태블릿은 위쪽이 기본
    var barPos by remember { mutableStateOf(Offset(prefs.getFloat("barX", 0.5f), prefs.getFloat("barY", if (compact) 1f else 0f))) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    var renaming by remember { mutableStateOf(false) }
    ed.onPageDown = {
        if (penSettings) store.saveIndex()
        penSettings = false
        pagePanel = false
    }

    var saved by remember { mutableIntStateOf(0) } // 마지막으로 파일에 쓴 version
    fun saved(v: Int) {
        saved = v
        meta = meta.copy(updated = System.currentTimeMillis(), pages = ed.pages.size)
        store.update(meta)
    }
    fun saveNow() {
        if (ed.version == saved) return
        store.writeNote(meta, ed.pages)
        saved(ed.version)
    }
    LaunchedEffect(ed.version) {
        if (ed.version == saved) return@LaunchedEffect
        delay(800)
        val v = ed.version
        withContext(Dispatchers.IO) { frozen { store.writeNote(meta, ed.pages) } }
        saved(v)
    }
    DisposableEffect(Unit) {
        activity.onStopSave = { saveNow(); savePrefs() } // 백그라운드로 갈 때 바로 저장
        onDispose { // 뒤로 가기(버튼이든 제스처든)로 닫힐 때
            activity.onStopSave = null
            savePrefs()
            pdf?.close()
            if (ed.version > 0) {
                saveNow()
                val m = meta
                val first = ed.pages[0]
                activity.lifecycleScope.launch {
                    withContext(Dispatchers.IO) { store.writeThumb(m, first) }
                    store.thumbTick++
                }
            }
        }
    }
    // 페이지 목록이 바뀌면(추가/삭제/순서) 보이는 페이지도 바뀜
    // 값을 composition에서 읽으면 끌 때마다 화면 전체가 다시 구성됨 → snapshotFlow로 composition 밖에서 지켜봄
    if (pdf != null) LaunchedEffect(Unit) {
        snapshotFlow { listOf(ed.zoom, ed.offX, ed.offY, ed.viewH, ed.pages.toList()) }.collectLatest {
        delay(120) // 움직임이 멈추면 그 배율로 다시 렌더링
        val z = ed.zoom
        tiles = ed.visiblePdfRegions().map { (p, r) -> Tile(p, r, pdf.render(p.pdfPage, r, z)) }
        // ponytail: 바탕 해상도 고정(가로 1200px) + 주변 5쪽만 유지. 메모리 여유 있으면 범위를 넓힘
        val near = ed.nearPages()
        bases.keys.retainAll(near.toSet())
        for (p in near) if (p.pdfPage >= 0 && p !in bases) bases[p] = pdf.render(p.pdfPage, RectF(0f, 0f, p.w, p.h), 1200f / p.w)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exporting = 0
            try {
                ctx.contentResolver.openOutputStream(uri)!!.use { exportPdf(store, meta, ed.pages.toList(), it) { n -> exporting = n } }
                Toast.makeText(ctx, "PDF로 내보냈습니다", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "내보내기 실패: ${e.message}", Toast.LENGTH_LONG).show()
            }
            exporting = null
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val (file, w, h) = store.importImage(ctx.contentResolver, uri)
                ed.addImage(file, w, h)
            } catch (e: Exception) {
                Toast.makeText(ctx, "이미지를 열 수 없습니다: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(pal.editorBg)) {
        TopBar(ed, meta, compact, onBack = onBack, rename = { renaming = true },
            pages = { pagePanel = !pagePanel }, export = { exportLauncher.launch("${meta.title}.pdf") }, image = { imagePicker.launch("image/*") })

        // clipToBounds: 캔버스는 기본적으로 자기 영역 밖에도 그림 → 페이지가 위쪽 메뉴 막대를 덮던 문제
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { ed.setView(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(Unit) { // 지우개 커서: 펜을 대고 있거나 띄워 둔(hover) 동안만 보임. 이벤트는 소비하지 않음
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.first()
                            val erasing = !ed.readOnly && (c.type == PointerType.Eraser || (ed.tool == Tool.Eraser && (c.type == PointerType.Stylus || ed.fingerDraw)))
                            ed.eraserAt = when (e.type) {
                                PointerEventType.Press, PointerEventType.Move, PointerEventType.Enter -> if (erasing) c.position else null
                                else -> null
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) { ed.draw(drawContext.canvas.nativeCanvas, tiles, bases) }
            AndroidView(
                factory = { c -> InProgressStrokesView(c).also(ed::attach) },
                modifier = Modifier.fillMaxSize().pointerInteropFilter { ed.onTouch(it) },
            )
            ed.pages.forEach { p -> for (t in p.texts) key(t) { TextBoxView(ed, p, t) } }

            ed.selScreenRect()?.let { r ->
                if (ed.selM == null && !ed.readOnly) Row(
                    Modifier.offset { IntOffset(r.left.roundToInt(), (r.bottom + 20).roundToInt()) }
                        .shadow(6.dp, RoundedCornerShape(12.dp)).background(pal.surface, RoundedCornerShape(12.dp)).padding(4.dp),
                ) {
                    TextButton(onClick = ed::deleteSel) { LineIcon(Ico.TRASH, pal.danger, size = 18.dp); Spacer(Modifier.width(6.dp)); Text("삭제", color = pal.danger) }
                    TextButton(onClick = ed::clearSel) { Text("선택 해제") }
                }
            }

            // 도구 막대: 왼쪽 손잡이로 끌어서 옮김. 위치는 화면 비율로 저장 → 회전해도 비슷한 자리
            val margin = with(LocalDensity.current) { 12.dp.toPx() }
            fun place(fx: Float, fy: Float) = IntOffset(
                ((ed.viewW - barSize.width) * fx).coerceIn(0f, max(0f, ed.viewW - barSize.width)).roundToInt(),
                ((ed.viewH - barSize.height) * fy).coerceIn(0f, max(0f, ed.viewH - barSize.height)).roundToInt(),
            )
            val barAt = place(barPos.x, barPos.y)
            if (!ed.readOnly) ToolPalette(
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
            if (penSettings && !ed.readOnly && ((sel is Tool.P && sel.i < ed.pens.size) || sel == Tool.Eraser)) {
                // 막대가 위쪽 절반이면 아래로, 아래쪽 절반이면 위로 펼침
                val below = barAt.y + barSize.height / 2 < ed.viewH / 2
                val x = (barAt.x + barSize.width / 2 - panelSize.width / 2).coerceIn(0, max(0, ed.viewW.toInt() - panelSize.width))
                val y = if (below) barAt.y + barSize.height + margin.toInt() else barAt.y - margin.toInt() - panelSize.height
                val mod = Modifier.offset { IntOffset(x, max(0, y)) }.onSizeChanged { panelSize = it }
                if (sel is Tool.P) PenSettings(ed, sel.i, mod) { penSettings = false; store.saveIndex() }
                else EraserSettings(ed, mod) { penSettings = false }
            }

            if (pagePanel) PagePanel(ed, pdf, Modifier.align(Alignment.CenterEnd)) { pagePanel = false }
        }
    }
    if (renaming) NameDialog("노트 이름", meta.title, { renaming = false }) { meta = meta.copy(title = it); store.update(meta) }
    exporting?.let { n ->
        AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text("PDF 만드는 중") }, text = { Text("$n / ${ed.pages.size}쪽") })
    }
}

@Composable
private fun TopBar(ed: EditorState, meta: NoteMeta, compact: Boolean, onBack: () -> Unit, rename: () -> Unit, pages: () -> Unit, export: () -> Unit, image: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(pal.bar).padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { LineIcon(Ico.BACK, pal.text, size = 22.dp, weight = 2f) }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = rename).padding(6.dp, 4.dp)) {
            Text(meta.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${ed.current + 1} / ${ed.pages.size}쪽 · 자동 저장", fontSize = 12.sp, color = pal.muted)
        }
        ed.pages.getOrNull(ed.current)?.let { cp ->
            IconButton(onClick = { ed.toggleMark(cp) }) { LineIcon(Ico.BOOKMARK, if (cp.mark) pal.accent else pal.muted, size = 22.dp, weight = if (cp.mark) 2.8f else 1.8f) }
        }
        val read = { ed.readOnly = !ed.readOnly; ed.clearSel() }
        if (!ed.readOnly) {
            IconButton(onClick = ed::undo, enabled = ed.canUndo) { LineIcon(Ico.UNDO, if (ed.canUndo) pal.text else pal.line, size = 22.dp) }
            IconButton(onClick = ed::redo, enabled = ed.canRedo) { LineIcon(Ico.REDO, if (ed.canRedo) pal.text else pal.line, size = 22.dp) }
        }
        if (ed.readOnly) {
            BarButton(Ico.PAGES, "두 쪽 보기", on = ed.spread) { ed.showSpread(!ed.spread) }
            BarButton(Ico.EDIT, "편집", onClick = read)
        } else if (!compact) {
            Text("${(ed.zoom / ed.fitZoom * 100).roundToInt()}%", fontSize = 14.sp, color = pal.muted, modifier = Modifier.padding(horizontal = 8.dp))
            BarButton(Ico.PAGES, "두 쪽", on = ed.spread) { ed.showSpread(!ed.spread) }
            BarButton(Ico.PAGES, "페이지", onClick = pages)
            BarButton(Ico.IMAGE, "이미지", onClick = image)
            BarButton(Ico.EDIT, "읽기", onClick = read)
            BarButton(Ico.EXPORT, "PDF 내보내기", onClick = export)
            BarButton(Ico.HAND, "손가락 필기", on = ed.fingerDraw) { ed.fingerDraw = !ed.fingerDraw }
        } else Box {
            IconButton(onClick = { more = true }) { LineIcon(Ico.MORE, pal.text, size = 22.dp, weight = 2.6f) }
            Menu(more, { more = false }) {
                MenuItem("읽기 모드", Ico.EDIT, onClick = read)
                MenuItem(if (ed.spread) "한 쪽 보기" else "두 쪽 보기", Ico.PAGES) { ed.showSpread(!ed.spread) }
                MenuItem("페이지", Ico.PAGES, onClick = pages)
                MenuItem("이미지", Ico.IMAGE, onClick = image)
                MenuItem("PDF 내보내기", Ico.EXPORT, onClick = export)
                MenuItem(if (ed.fingerDraw) "손가락 필기 끄기" else "손가락 필기 켜기", Ico.HAND) { ed.fingerDraw = !ed.fingerDraw }
            }
        }
    }
}

@Composable
private fun BarButton(icon: String, label: String, on: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) pal.accentSoft else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LineIcon(icon, if (on) pal.accent else pal.text, size = 20.dp)
        Text(label, fontSize = 14.sp, color = if (on) pal.accent else pal.text)
    }
}

// ---------- 도구 막대: 시안의 펜 그림 (40×112 격자) ----------
private val svgCache = HashMap<String, androidx.compose.ui.graphics.Path>()
private fun svg(d: String) = svgCache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** kind: pen 브러시 / marker 볼펜 / hl 형광펜 / eraser / text / lasso */
private fun DrawScope.toolGlyph(kind: String, ink: Color, body: Color, line: Color, accent: Color) {
    val k = size.width / 40f
    withTransform({ scale(k, k, Offset.Zero) }) {
        val outline = DrawStroke(1.6f)
        fun barrel(x: Float, w: Float, top: Float, r: Float) {
            drawRoundRect(body, Offset(x, top), Size(w, 120f - top), CornerRadius(r))
            drawRoundRect(line, Offset(x, top), Size(w, 120f - top), CornerRadius(r), style = outline)
        }
        fun shape(d: String, fill: Color) { drawPath(svg(d), fill); drawPath(svg(d), line, style = outline) }
        when (kind) {
            "pen" -> {
                drawPath(svg("M14.5 30C14 19 18 10 20 3 22 10 26 19 25.5 30Z"), ink)
                shape("M13 40L14 30H26L27 40Z", Color(0xFFB8B8B2))
                barrel(10f, 20f, 40f, 3f)
                drawRect(ink, Offset(10f, 50f), Size(20f, 9f))
            }
            "hl" -> {
                shape("M11 40L12 22 29 12V40Z", ink.copy(alpha = 1f))
                barrel(7f, 26f, 40f, 4f)
                drawRect(ink.copy(alpha = 1f), Offset(7f, 50f), Size(26f, 12f))
            }
            "eraser" -> {
                shape("M8 34C8 26 12 22 20 22S32 26 32 34V48H8Z", Color(0xFFF4B6C2))
                barrel(8f, 24f, 48f, 2f)
                drawRect(accent, Offset(8f, 48f), Size(24f, 6f))
            }
            "text" -> {
                barrel(6f, 28f, 20f, 6f)
                drawPath(svg("M15 33H25M20 33V42"), line, style = DrawStroke(2.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            "lasso" -> {
                barrel(6f, 28f, 20f, 6f)
                drawPath(svg("M14 40C9 34 12 27 20 27S31 32 28 38 18 44 15 41L14 47"), accent, style = DrawStroke(1.6f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2.5f, 2f))))
            }
            else -> { // marker = 볼펜
                drawRoundRect(ink, Offset(18f, 7f), Size(4f, 7f), CornerRadius(1.5f))
                shape("M12 40L17 14H23L28 40Z", body)
                barrel(10f, 20f, 40f, 3f)
                drawRect(ink, Offset(10f, 50f), Size(20f, 9f))
            }
        }
    }
}

@Composable
private fun ToolGlyph(kind: String, ink: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    val body = if (pal.dark) Color(0xFF3A3D44) else Color.White
    val line = if (pal.dark) Color(0xFFECECEE) else Color(0xFF2A2A2E)
    val accent = pal.accent
    val lift by animateDpAsState(if (selected) 0.dp else 8.dp, label = "lift") // 고른 도구는 쟁반 위로 올라옴
    Box(
        Modifier.size(if (kind == "hl") 48.dp else 42.dp, 50.dp).clipToBounds() // 펜 윗부분(촉 + 색 띠)만 보임
            .clickable(onClick = onClick).semantics { contentDescription = label },
    ) {
        Canvas(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (2.dp + lift).roundToPx()) }.size(if (kind == "hl") 34.dp else 28.dp, 78.dp)) {
            toolGlyph(kind, ink, body, line, accent)
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(20.dp, 3.dp).background(accent, RoundedCornerShape(2.dp)))
    }
}

@Composable
private fun ToolPalette(ed: EditorState, modifier: Modifier, onDrag: (Offset) -> Unit, onDragEnd: () -> Unit, toggleSettings: () -> Unit) {
    val grip = pal.muted
    Row(
        modifier.shadow(8.dp, RoundedCornerShape(16.dp)).background(pal.surface, RoundedCornerShape(16.dp)).padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(
            Modifier.size(24.dp, 50.dp)
                .semantics { contentDescription = "도구 막대 옮기기" }
                .pointerInput(Unit) { detectDragGestures(onDragEnd = onDragEnd) { c, d -> c.consume(); onDrag(d) } }
        ) {
            for (r in 0..2) for (col in 0..1) {
                drawCircle(grip, 2.dp.toPx(), Offset(size.width / 2 + (col - 0.5f) * 7.dp.toPx(), size.height / 2 + (r - 1) * 7.dp.toPx()))
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()), // 휴대폰처럼 좁으면 밀어서 봄
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ed.pens.forEachIndexed { i, pen ->
                ToolGlyph(pen.family, Color(pen.color), ed.tool == Tool.P(i), pen.name) {
                    if (ed.tool == Tool.P(i)) toggleSettings() else ed.tool = Tool.P(i)
                }
            }
            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(32.dp).background(pal.line))
            ToolGlyph("eraser", Color.Unspecified, ed.tool == Tool.Eraser, "지우개") { if (ed.tool == Tool.Eraser) toggleSettings() else ed.tool = Tool.Eraser }
            ToolGlyph("lasso", Color.Unspecified, ed.tool == Tool.Lasso, "올가미 선택") { ed.tool = Tool.Lasso }
            ToolGlyph("text", Color.Unspecified, ed.tool == Tool.Text, "글상자") { ed.tool = Tool.Text }
            Box(
                Modifier.padding(start = 6.dp).size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, pal.line, RoundedCornerShape(10.dp))
                    .clickable {
                        val base = (ed.tool as? Tool.P)?.let { ed.pens.getOrNull(it.i) } ?: ed.pens[0]
                        ed.pens += base.copy(name = "커스텀 ${ed.pens.size + 1}")
                        ed.tool = Tool.P(ed.pens.lastIndex)
                        toggleSettings()
                    }
                    .semantics { contentDescription = "커스텀 펜 추가" },
                contentAlignment = Alignment.Center,
            ) { LineIcon(Ico.PLUS, pal.muted, size = 18.dp) }
        }
    }
}

@Composable
private fun PenSettings(ed: EditorState, i: Int, modifier: Modifier, close: () -> Unit) {
    val pen = ed.pens[i]
    fun set(p: Pen) { ed.pens[i] = p }
    val maxH = with(LocalDensity.current) { (ed.viewH - 24.dp.toPx()).toDp() }
    val alpha = (pen.color ushr 24) / 255f
    Column(
        modifier.width(300.dp).heightIn(max = maxH).shadow(12.dp, RoundedCornerShape(16.dp)).background(pal.surface, RoundedCornerShape(16.dp))
            .pointerInput(Unit) { detectTapGestures { } } // 패널 안을 눌러도 아래 필기 화면으로 전달되지 않게 (펜 설정이 꺼지던 문제)
            .verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(pen.name, { set(pen.copy(name = it)) }, singleLine = true, modifier = Modifier.weight(1f), textStyle = TextStyle(fontSize = 15.sp))
            Button(onClick = close) { Text("완료") }
        }
        PenPreview(pen)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("marker" to "볼펜", "pen" to "브러시", "hl" to "형광펜").forEach { (f, label) ->
                FilterChip(pen.family == f, { set(pen.copy(family = f, under = f == "hl")) }, label = { Text(label) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Swatches.forEach { c ->
                val same = (c and 0xFFFFFF) == (pen.color and 0xFFFFFF)
                Box(
                    Modifier.size(24.dp).background(Color(c), CircleShape)
                        .border(if (same) 3.dp else 1.dp, if (same) pal.accent else pal.line, CircleShape)
                        .clickable { set(pen.copy(color = (pen.color and 0xFF000000.toInt()) or (c and 0xFFFFFF))) }
                )
            }
        }
        Column {
            Row { Text("굵기", Modifier.weight(1f), fontSize = 13.sp); Text("%.1f".format(pen.size), fontSize = 13.sp, color = pal.muted) }
            Slider(pen.size, { set(pen.copy(size = it)) }, valueRange = 0.5f..40f)
        }
        Column {
            Row { Text("투명도", Modifier.weight(1f), fontSize = 13.sp); Text("${(alpha * 100).roundToInt()}%", fontSize = 13.sp, color = pal.muted) }
            Slider(alpha, { set(pen.copy(color = ((it * 255).roundToInt() shl 24) or (pen.color and 0xFFFFFF))) }, valueRange = 0.05f..1f)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("글씨 아래에 칠하기", Modifier.weight(1f), fontSize = 13.sp)
            Switch(pen.under, { set(pen.copy(under = it)) })
        }
        if (ed.pens.size > 1) TextButton(onClick = { ed.pens.removeAt(i); ed.tool = Tool.P(0); close() }) { Text("이 펜 삭제", color = pal.danger) }
    }
}

@Composable
private fun EraserSettings(ed: EditorState, modifier: Modifier, close: () -> Unit) {
    Column(
        modifier.width(260.dp).shadow(12.dp, RoundedCornerShape(16.dp)).background(pal.surface, RoundedCornerShape(16.dp))
            .pointerInput(Unit) { detectTapGestures { } }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("지우개", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Button(onClick = close) { Text("완료") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!ed.eraserPartial, { ed.eraserPartial = false }, label = { Text("획 지우개") })
            FilterChip(ed.eraserPartial, { ed.eraserPartial = true }, label = { Text("부분 지우개") })
        }
        Column {
            Row { Text("크기", Modifier.weight(1f), fontSize = 13.sp); Text("${ed.eraserR.roundToInt()}", fontSize = 13.sp, color = pal.muted) }
            Slider(ed.eraserR, { ed.eraserR = it }, valueRange = 6f..60f)
        }
        Canvas(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) { // 실제 화면 px 크기 그대로
            drawCircle(Color(0xCC555555), ed.eraserR, center, style = DrawStroke(2.5f))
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

// ---------- 페이지 목록: 이동, 순서, 삭제, 추가, 배경 ----------
@Composable
private fun PagePanel(ed: EditorState, pdf: PdfDoc?, modifier: Modifier, close: () -> Unit) {
    val list = rememberLazyListState(ed.current)
    val cur = ed.pages.getOrNull(ed.current) ?: ed.pages[0]
    var bgMenu by remember { mutableStateOf(false) }
    var marksOnly by remember { mutableStateOf(false) }
    Column(
        modifier.width(280.dp).fillMaxHeight().shadow(16.dp).background(pal.surface).pointerInput(Unit) { detectTapGestures { } }.padding(top = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("페이지", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            FilterChip(marksOnly, { marksOnly = !marksOnly }, label = { Text("북마크") })
            IconButton(onClick = close) { LineIcon(Ico.CLOSE, pal.text) }
        }
        if (cur.pdfPage < 0) Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${ed.current + 1}쪽 배경", fontSize = 12.sp, color = pal.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BACKGROUNDS.forEach { (id, label) -> FilterChip(cur.bg == id, { ed.setBg(listOf(cur), id) }, label = { Text(label) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("무한 스크롤 (아래로 계속 늘어남)", Modifier.weight(1f), fontSize = 13.sp)
                Switch(cur.grow, { ed.setGrow(cur, it) })
            }
            Box {
                TextButton(onClick = { bgMenu = true }) { Text("모든 빈 페이지에 적용…", fontSize = 13.sp) }
                Menu(bgMenu, { bgMenu = false }) {
                    BACKGROUNDS.forEach { (id, label) -> MenuItem(label) { ed.setBg(ed.pages.filter { it.pdfPage < 0 }, id) } }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), list, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            itemsIndexed(ed.pages.withIndex().filter { !marksOnly || it.value.mark }, key = { _, e -> e.value.id }) { _, e -> PageItem(ed, pdf, e.value, e.index) }
            item(key = "add") {
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, pal.line, RoundedCornerShape(10.dp))
                        .clickable { ed.insertPage(ed.pages.size, ed.pages.last().bg.takeIf { ed.pages.last().pdfPage < 0 } ?: "lined"); ed.goTo(ed.pages.lastIndex) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    LineIcon(Ico.PAGE_PLUS, pal.muted, size = 18.dp)
                    Text("맨 뒤에 페이지 추가", fontSize = 14.sp, color = pal.muted)
                }
            }
        }
    }
}

@Composable
private fun PageItem(ed: EditorState, pdf: PdfDoc?, p: Page, i: Int) {
    val renderer = remember { CanvasStrokeRenderer.create() }
    val bmp by produceState<Bitmap?>(null, p) { if (pdf != null && p.pdfPage >= 0) value = pdf.render(p.pdfPage, RectF(0f, 0f, p.w, p.h), 240f / p.w) }
    val isCur = i == ed.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(p.w / minOf(p.h, p.w * 1.5f)).clip(RoundedCornerShape(4.dp)).background(Color.White)
                .border(if (isCur) 3.dp else 1.dp, if (isCur) pal.accent else pal.line, RoundedCornerShape(4.dp))
                .clickable { ed.goTo(i) },
        ) {
            val k = size.width / p.w
            val c = drawContext.canvas.nativeCanvas
            bmp?.let { c.drawBitmap(it, null, RectF(0f, 0f, size.width, size.height), null) }
            val m = Matrix().apply { setScale(k, k) }
            c.save(); c.concat(m)
            drawPaper(c, p)
            drawImages(c, p)
            for (ink in p.inks) renderer.draw(c, ink.stroke, m)
            c.restore()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}", Modifier.weight(1f), fontSize = 13.sp, fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal, color = if (isCur) pal.accent else pal.muted)
            IconButton(onClick = { ed.toggleMark(p) }, Modifier.size(36.dp)) { LineIcon(Ico.BOOKMARK, if (p.mark) pal.accent else pal.muted, size = 18.dp, weight = if (p.mark) 2.8f else 1.8f) }
            IconButton(onClick = { ed.movePage(p, -1) }, Modifier.size(36.dp), enabled = i > 0) { LineIcon(Ico.UP, if (i > 0) pal.text else pal.line, size = 18.dp) }
            IconButton(onClick = { ed.movePage(p, 1) }, Modifier.size(36.dp), enabled = i < ed.pages.lastIndex) { LineIcon(Ico.DOWN, if (i < ed.pages.lastIndex) pal.text else pal.line, size = 18.dp) }
            IconButton(onClick = { ed.insertPage(i + 1, p.bg.takeIf { p.pdfPage < 0 } ?: "lined") }, Modifier.size(36.dp)) { LineIcon(Ico.PAGE_PLUS, pal.text, size = 18.dp) }
            IconButton(onClick = { ed.deletePage(p) }, Modifier.size(36.dp), enabled = ed.pages.size > 1) { LineIcon(Ico.TRASH, if (ed.pages.size > 1) pal.danger else pal.line, size = 18.dp) }
        }
    }
}

/** 원노트식 글상자: 글상자 도구일 때만 편집, 위쪽 막대로 이동, 오른쪽 손잡이로 너비 조절. 비우면 사라짐 */
@Composable
private fun TextBoxView(ed: EditorState, p: Page, t: TextBox) {
    val d = LocalDensity.current
    val z = ed.zoom
    val style = TextStyle(fontSize = with(d) { (t.size * z).toSp() }, color = PaperInk)
    val pos = Modifier
        .offset { IntOffset(((ed.left(p) + t.x) * ed.zoom + ed.offX).roundToInt(), ((ed.top(p) + t.y) * ed.zoom + ed.offY).roundToInt() - with(d) { 14.dp.roundToPx() }) }
        .width(with(d) { (t.w * z).toDp() })
    if (ed.tool != Tool.Text || ed.readOnly) {
        Column(pos) {
            Spacer(Modifier.height(14.dp))
            Text(t.text, Modifier.padding(4.dp), style = style)
        }
        return
    }
    val fr = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf("") }
    var dragStart by remember { mutableStateOf(floatArrayOf()) }
    Box(pos) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(14.dp).background(if (focused) pal.accent else Color(0x22000000), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .pointerInput(t) {
                        detectDragGestures(
                            onDragStart = { dragStart = floatArrayOf(t.x, t.y, t.w) },
                            onDragEnd = { if (!t.fresh) ed.textMoved(t, dragStart) },
                        ) { c, drag -> c.consume(); t.x += drag.x / ed.zoom; t.y += drag.y / ed.zoom; ed.changed() }
                    }
            )
            BasicTextField(
                t.text, { t.text = it; ed.changed() },
                Modifier.fillMaxWidth().background(Color(0x08000000)).border(1.dp, if (focused) pal.accent else Color(0x33000000)).padding(4.dp)
                    .focusRequester(fr)
                    .onFocusChanged {
                        if (it.isFocused && !focused) { before = t.text; ed.editing = p to t; ed.reveal() }
                        if (focused && !it.isFocused) ed.textDone(p, t, before)
                        focused = it.isFocused
                    },
                textStyle = style,
            )
        }
        Box(
            Modifier.align(Alignment.CenterEnd).offset(x = 6.dp).size(12.dp, 32.dp).background(pal.accent, RoundedCornerShape(6.dp))
                .pointerInput(t) {
                    detectDragGestures(
                        onDragStart = { dragStart = floatArrayOf(t.x, t.y, t.w) },
                        onDragEnd = { if (!t.fresh) ed.textMoved(t, dragStart) },
                    ) { c, drag -> c.consume(); t.w = (t.w + drag.x / ed.zoom).coerceAtLeast(40f); ed.changed() }
                }
        )
    }
    LaunchedEffect(Unit) { if (ed.focusText === t) { ed.focusText = null; fr.requestFocus() } }
}
