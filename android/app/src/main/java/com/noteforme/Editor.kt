package com.noteforme

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import android.view.VelocityTracker
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import android.graphics.DashPathEffect
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.InputToolType
import androidx.ink.geometry.ImmutableBox
import androidx.ink.geometry.ImmutableVec
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import androidx.input.motionprediction.MotionEventPredictor
import androidx.lifecycle.lifecycleScope
import java.io.File
import java.util.IdentityHashMap
import java.util.concurrent.Executors
import android.util.LruCache
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.yield
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.asImageBitmap
import androidx.ink.brush.StockTextureBitmapStore
import kotlinx.coroutines.withContext

private val PaperInk = Color(0xFF1C1C1E) // 글상자 글씨. 야간 모드에서는 TextBoxView가 nightColor로 바꿔 보여 줌
private val Swatches = listOf(0xFF1C1C1E, 0xFF1A3A8A, 0xFF3048C4, 0xFFD63B2F, 0xFF2E8B6E, 0xFFC86214, 0xFFFFD600, 0xFF8E5BD0, 0xFFFFFFFF, 0xFF7A7A80)
    .map { it.toInt() }
val BACKGROUNDS: List<Pair<String, String>> get() = listOf("plain" to S.get(R.string.ed_plain), "lined" to S.get(R.string.ed_lined), "grid" to S.get(R.string.ed_grid), "dots" to S.get(R.string.ed_dots))

enum class PageAlign { CENTER, LEFT, RIGHT }
enum class DockMode { FLOAT, TOP, BOTTOM, LEFT, RIGHT, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

sealed interface Tool {
    data class P(val i: Int) : Tool
    data object Eraser : Tool
    data object Text : Tool
    data object Lasso : Tool
}

// ---------- PDF: 보이는 영역만 현재 배율로 렌더링 → 확대해도 원본 화질, 메모리는 화면 크기만큼 ----------
class Tile(val page: Page, val region: RectF, val bmp: Bitmap)
// layout = 페이지 위치 목록. 필기할 때마다 바뀌는 version 대신 이걸 키로 써서, 획 하나 쓸 때마다 PDF 타일을 다시 그리지 않음
private data class TileViewportKey(val zoom: Float, val offX: Float, val offY: Float, val viewW: Float, val viewH: Float, val pageCount: Int, val spread: Boolean, val layout: List<Float>)

class PdfDoc(file: File) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher() // PdfRenderer는 스레드 하나에서만

    val pageCount: Int get() = renderer.pageCount

    // 페이지 목록 시트용 작은 PDF 썸네일 캐시 (스크롤 재진입 시 0ms 표시)
    private val thumbCache = object : LruCache<Int, Bitmap>(32) {}

    private val tilePending = java.util.concurrent.atomic.AtomicInteger(0)
    val hasTileWork: Boolean get() = tilePending.get() > 0

    suspend fun render(page: Int, region: RectF, scale: Float): Bitmap? = withContext(thread) {
        if (!coroutineContext.isActive) return@withContext null
        runCatching {
            val w = max(1, (region.width() * scale).roundToInt())
            val h = max(1, (region.height() * scale).roundToInt())
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            renderer.openPage(page).use {
                it.render(bmp, null, Matrix().apply { setTranslate(-region.left, -region.top); postScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
            bmp
        }.getOrNull()
    }

    /** 화면에 보이는 고화질 타일 렌더링 (고배율 확대 시 비트맵 픽셀 수 상한 적용 + 대기 카운트 추적) */
    suspend fun renderTile(page: Int, region: RectF, scale: Float): Bitmap? {
        val rawW = region.width() * scale
        val rawH = region.height() * scale
        var s = scale
        val maxDim = 2400f
        if (rawW > maxDim || rawH > maxDim) {
            s *= minOf(maxDim / rawW, maxDim / rawH)
        }
        val maxPixels = 3_500_000f
        val area = (region.width() * s) * (region.height() * s)
        if (area > maxPixels) {
            s *= sqrt(maxPixels / area)
        }
        tilePending.incrementAndGet()
        return try {
            render(page, region, s)
        } finally {
            tilePending.decrementAndGet()
        }
    }

    suspend fun getOrRenderThumb(page: Int, pageWidth: Float, pageHeight: Float): Bitmap? {
        synchronized(thumbCache) { thumbCache.get(page)?.takeUnless { it.isRecycled } }?.let { return it }
        val bmp = render(page, RectF(0f, 0f, pageWidth, pageHeight), 240f / pageWidth) ?: return null
        synchronized(thumbCache) { thumbCache.put(page, bmp) }
        return bmp
    }

    fun close() {
        thread.executor.execute {
            synchronized(thumbCache) {
                thumbCache.evictAll()
            }
            runCatching { renderer.close() }
            runCatching { fd.close() }
        }
        thread.close()
    }
}

// ---------- 편집 상태 + 입력 처리 ----------
/** 되돌리기 한 칸: 이미 적용된 변경을 되돌리는 법과 다시 하는 법. 페이지는 번호가 아니라 객체로 잡아서 순서가 바뀌어도 안전 */
class Change(val undo: () -> Unit, val redo: () -> Unit)

/** 올가미 선택: 한 페이지 안의 획, 글상자, 이미지 */
class Sel(val page: Page, val inks: List<Ink>, val texts: List<TextBox>, val images: List<PageImage>, val box: RectF)
class SelData(val inks: List<Ink>, val texts: List<TextBox>, val images: List<PageImage>, val box: RectF)

/** 문서 내부 단어 검색 결과 (페이지 인덱스, 텍스트 미리보기, 위치 영역) */
class SearchResult(val pageIndex: Int, val text: String, val bounds: RectF)

class EditorState(val pages: MutableList<Page>, val pens: MutableList<Pen>) {
    var zoom by mutableFloatStateOf(1f) // 화면 px / 페이지 단위(pt)
    var offX by mutableFloatStateOf(0f)
    var offY by mutableFloatStateOf(0f)
    var viewW by mutableFloatStateOf(0f)
    var viewH by mutableFloatStateOf(0f)
    var fitZoom = 1f
    var tool by mutableStateOf<Tool>(Tool.P(0))
    var fingerDraw by mutableStateOf(false)
    var reduceMotion by mutableStateOf(false) // 움직임 줄이기: 도구 팔레트의 관성·흔들림·젤리 끔 (앱 공통 설정)
    var version by mutableIntStateOf(0) // 바뀔 때마다 +1 → 자동 저장
    var focusText: TextBox? = null
    var editing by mutableStateOf<Pair<Page, TextBox>?>(null) // 키보드로 입력 중인 글상자
    private val undos = mutableStateListOf<Change>()
    private val redos = mutableStateListOf<Change>()
    val canUndo get() = undos.isNotEmpty()
    val canRedo get() = redos.isNotEmpty()
    var accent = 0 // 선택 표시 색 (테마에서)
    var onPageDown: () -> Unit = {} // 페이지 영역을 누르면: 펜 설정, 페이지 창 닫기

    var nightMode by mutableStateOf(false) // 야간 독서/필기 모드 (종이 및 PDF 지능형 흑백 반전)
    var searchOpen by mutableStateOf(false) // 문서 내부 검색창 열림 여부
    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf(emptyList<SearchResult>())
    var searchIndex by mutableIntStateOf(0)

    fun performSearch(q: String) {
        searchQuery = q
        if (q.isBlank()) {
            searchResults = emptyList()
            searchIndex = 0
            return
        }
        val results = mutableListOf<SearchResult>()
        // 1) 모든 글상자 텍스트 검색
        pages.forEachIndexed { i, p ->
            for (t in p.texts) {
                if (t.text.contains(q, ignoreCase = true)) {
                    results += SearchResult(i, t.text, RectF(t.x, t.y, t.x + t.w, t.y + max(24f, t.size * 1.5f)))
                }
            }
        }
        // 2) 쪽수 직접 점프 (예: "3", "3쪽", "p.3")
        val pageNum = q.trim().removePrefix("p.").removePrefix("p").removeSuffix("쪽").toIntOrNull()
        if (pageNum != null && pageNum in 1..pages.size) {
            val targetIdx = pageNum - 1
            val p = pages[targetIdx]
            results += SearchResult(targetIdx, S.get(R.string.ed_p_2, pageNum), RectF(0f, 0f, p.w, 48f))
        }
        searchResults = results
        searchIndex = 0
        if (results.isNotEmpty()) {
            goTo(results[0].pageIndex)
        }
    }

    fun nextSearchResult() {
        if (searchResults.isEmpty()) return
        searchIndex = (searchIndex + 1) % searchResults.size
        goTo(searchResults[searchIndex].pageIndex)
    }

    fun prevSearchResult() {
        if (searchResults.isEmpty()) return
        searchIndex = if (searchIndex > 0) searchIndex - 1 else searchResults.lastIndex
        goTo(searchResults[searchIndex].pageIndex)
    }

    private val gap = 16f
    var spread by mutableStateOf(false) // 두 쪽 보기: 두 장씩 나란히
    var eraserAt by mutableStateOf<Offset?>(null) // 지우개 커서 (화면 좌표)
    var eraserR by mutableFloatStateOf(12f) // 지우개 반지름 (화면 px)
    var eraserPartial by mutableStateOf(false) // true: 닿은 부분만 / false: 획 통째로
    var readOnly by mutableStateOf(false) // 읽기 모드: 필기/편집 막고 보기만
    var startPage = 0 // 처음 보여줄 페이지 (마지막에 본 곳)
    var pageAlign by mutableStateOf(PageAlign.CENTER)
    var overDragY by mutableFloatStateOf(0f)
    var overDragProgress by mutableFloatStateOf(0f)
    private var holdJob: Job? = null
    var clipboard by mutableStateOf<SelData?>(null)
    val canPaste get() = clipboard != null
    var textFontFamily by mutableStateOf("sans")
    var textSize by mutableFloatStateOf(14f)
    var textBold by mutableStateOf(false)
    var textItalic by mutableStateOf(false)
    var textLineHeight by mutableFloatStateOf(24f) // 새 글상자 기본 줄 간격 = 줄 노트 바탕줄 간격
    var hideInks by mutableStateOf(false)
    var showRuler by mutableStateOf(false)
    var rulerCenter by mutableStateOf(Offset.Zero)
    var rulerAngle by mutableFloatStateOf(0f)
    var rulerWPx by mutableFloatStateOf(0f)
    var rulerHPx by mutableFloatStateOf(0f)
    var rulerLockedEdge = 0
    private var rulerId = -1 // 자 본체를 끌고 있는 포인터
    private var rulerAt = Offset.Zero

    private fun onRuler(x: Float, y: Float): Boolean {
        val rad = Math.toRadians(rulerAngle.toDouble())
        val dx = x - rulerCenter.x; val dy = y - rulerCenter.y
        return showRuler && abs(dx * cos(rad) + dy * sin(rad)) <= rulerWPx / 2 && abs(-dx * sin(rad) + dy * cos(rad)) <= rulerHPx / 2
    }
    private var isDraggingScroll = false
    private var isFlingableScroll = false
    private var penScroll = false
    private var penScrollLastX = 0f
    private var penScrollLastY = 0f
    private var velocityTracker: VelocityTracker? = null
    var flingScope: CoroutineScope? = null
    private var flingJob: Job? = null
    /** 페이지 배치. xs/ys = 페이지별 왼쪽 위(ys 마지막 = 전체 높이), w = 전체 너비. 두 쪽 보기면 한 줄에 2장 */
    private class Layout(val xs: List<Float>, val ys: List<Float>, val w: Float, val idxMap: IdentityHashMap<Page, Int>)
    private val lay by derivedStateOf {
        val step = if (spread) 2 else 1
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val rw = ArrayList<Float>()
        val idxMap = IdentityHashMap<Page, Int>(pages.size * 2)
        var y = gap; var w = 0f
        for (i in pages.indices step step) {
            val row = pages.subList(i, minOf(i + step, pages.size))
            val width = row.sumOf { it.w.toDouble() }.toFloat() + gap * (row.size - 1)
            var x = 0f
            for (p in row) {
                idxMap[p] = xs.size
                xs += x; ys += y; rw += width; x += p.w + gap
            }
            w = max(w, width); y += row.maxOf { it.h } + gap
        }
        Layout(xs.mapIndexed { i, x -> x + (w - rw[i]) / 2 }, ys + y, w, idxMap)
    }
    val contentW get() = lay.w
    val tops get() = lay.ys // 마지막 = 전체 높이
    fun left(p: Page): Float = lay.idxMap[p]?.let { lay.xs[it] } ?: 0f
    fun top(p: Page): Float = lay.idxMap[p]?.let { tops[it] } ?: 0f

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
        if (w <= 0f) return
        val first = viewW == 0f
        val widthChanged = w != viewW
        val rel = zoom / fitZoom
        val midX = (viewW / 2 - offX) / zoom
        val midY = (viewH / 2 - offY) / zoom
        val atTop = offY >= -gap * zoom // 노트를 열면 첫 쪽 위 여백의 절반이 접힌 자리에서 시작
        viewW = w; viewH = h
        fitZoom = w * 0.96f / contentW
        if (first) zoom = fitZoom
        else if (widthChanged) { // 회전, 화면 분할: 화면 너비에 대한 배율(%)과 가운데 보던 곳을 유지. 맨 위였으면 맨 위 그대로
            zoom = fitZoom * rel
            offX = w / 2 - midX * zoom
            offY = if (atTop) 0f else h / 2 - midY * zoom
        }
        clamp()
        reveal()
        if (first) goTo(startPage)
    }

    fun setAlignment(align: PageAlign) {
        pageAlign = align
        clamp()
    }

    fun clamp() {
        val hasInfinite = pages.any { it.grow }
        val extraX = if (hasInfinite) viewW * 0.7f else 0f
        val extraY = if (hasInfinite) viewH * 0.7f else (if (editing != null) viewH / 2 else 0f)
        val cw = contentW * zoom + extraX
        val ch = tops.last() * zoom + extraY
        offX = if (cw <= viewW && !hasInfinite) {
            when (pageAlign) {
                PageAlign.CENTER -> (viewW - cw) / 2
                PageAlign.LEFT -> 0f
                PageAlign.RIGHT -> viewW - cw
            }
        } else {
            offX.coerceIn(viewW - cw, extraX)
        }
        val minY = if (ch <= viewH && !hasInfinite) 0f else viewH - ch
        offY = if (overDragY > 0f) {
            minY - overDragY
        } else {
            if (ch <= viewH && !hasInfinite) 0f else offY.coerceIn(minY, if (hasInfinite) extraY else 0f)
        }
    }

    fun updateOverDrag(dy: Float) {
        val ch = tops.last() * zoom + (if (editing != null) viewH / 2 else 0f)
        val minY = if (ch <= viewH) 0f else viewH - ch
        if (offY <= minY && dy < 0) {
            overDragY += -dy * 0.5f
        } else if (overDragY > 0f && dy > 0) {
            overDragY = max(0f, overDragY - dy * 0.5f)
        } else {
            offY += dy
        }
        clamp()
        checkOverDragHold()
    }

    private fun checkOverDragHold() {
        val scope = flingScope ?: return
        if (overDragY >= 90f && !readOnly) { // 읽기 모드에서는 페이지를 늘리지 않음
            if (holdJob == null && overDragProgress < 1f) {
                holdJob = scope.launch {
                    val start = android.os.SystemClock.uptimeMillis()
                    val duration = 1000f
                    while (true) {
                        val now = android.os.SystemClock.uptimeMillis()
                        val fraction = ((now - start) / duration).coerceIn(0f, 1f)
                        overDragProgress = fraction
                        if (fraction >= 1f) break
                        delay(16)
                    }
                }
            }
        } else {
            cancelOverDragHold()
        }
    }

    fun cancelOverDragHold() {
        holdJob?.cancel()
        holdJob = null
        overDragProgress = 0f
    }

    fun copySel() {
        val s = sel ?: return
        val m = Matrix()
        val copiedInks = s.inks.map { it.transformed(m, 1f) }
        val copiedTexts = s.texts.map {
            TextBox(it.x, it.y, it.w, it.text, it.size, it.fontFamily, it.bold, it.italic, it.lineHeight)
        }
        val copiedImages = s.images.map {
            PageImage(it.file, it.x, it.y, it.w, it.h, it.rot)
        }
        clipboard = SelData(copiedInks, copiedTexts, copiedImages, RectF(s.box))
    }

    fun pasteSel() {
        val clip = clipboard ?: return
        val curPage = pages.getOrNull(current) ?: pages.first()
        val pIdx = pages.indexOf(curPage)
        val screenCenterX = (viewW / 2 - offX) / zoom - lay.xs[pIdx]
        val screenCenterY = (viewH / 2 - offY) / zoom - tops[pIdx]
        val halfW = clip.box.width() / 2f
        val halfH = clip.box.height() / 2f
        val targetCenterX = screenCenterX.coerceIn(halfW, max(halfW, curPage.w - halfW))
        val targetCenterY = screenCenterY.coerceIn(halfH, max(halfH, curPage.h - halfH))
        val dx = targetCenterX - clip.box.centerX()
        val dy = targetCenterY - clip.box.centerY()
        val m = Matrix().apply { setTranslate(dx, dy) }

        val newInks = clip.inks.map { it.transformed(m, 1f) }
        val newTexts = clip.texts.map {
            TextBox(it.x + dx, it.y + dy, it.w, it.text, it.size, it.fontFamily, it.bold, it.italic, it.lineHeight)
        }
        val newImages = clip.images.map {
            PageImage(it.file, it.x + dx, it.y + dy, it.w, it.h, it.rot)
        }
        val newBox = RectF(clip.box).also { it.offset(dx, dy) }

        curPage.inks.addAll(newInks)
        curPage.texts.addAll(newTexts)
        curPage.images.addAll(newImages)
        record(Change(
            { curPage.inks.removeAll(newInks); curPage.texts.removeAll(newTexts); curPage.images.removeAll(newImages) },
            { curPage.inks.addAll(newInks); curPage.texts.addAll(newTexts); curPage.images.addAll(newImages) }
        ))
        tool = Tool.Lasso
        sel = Sel(curPage, newInks, newTexts, newImages, newBox)
        selM = null
        changed()
    }

    fun animateGoTo(i: Int) {
        val targetY = -(tops[i.coerceIn(pages.indices)] - gap / 2) * zoom
        val scope = flingScope ?: run { goTo(i); return }
        flingJob?.cancel()
        flingJob = scope.launch {
            val startY = offY
            val dist = targetY - startY
            val startTime = android.os.SystemClock.uptimeMillis()
            val duration = 280f
            while (true) {
                val elapsed = android.os.SystemClock.uptimeMillis() - startTime
                val progress = (elapsed / duration).coerceIn(0f, 1f)
                val ease = 1f - (1f - progress) * (1f - progress) * (1f - progress)
                offY = startY + dist * ease
                clamp()
                if (progress >= 1f) break
                withFrameNanos { }
            }
        }
    }

    fun startFling(vx: Float, vy: Float) {
        if (overDragY > 0f) return
        if (hypot(vx, vy) < 300f) return
        val scope = flingScope ?: return
        flingJob?.cancel()
        flingJob = scope.launch {
            var curVy = vy
            var curVx = if (contentW * zoom > viewW) vx else 0f
            var lastTime = android.os.SystemClock.uptimeMillis()
            while (abs(curVy) > 40f || abs(curVx) > 40f) {
                withFrameNanos { _ ->
                    val now = android.os.SystemClock.uptimeMillis()
                    val dt = ((now - lastTime).coerceIn(1, 40)) / 1000f
                    lastTime = now
                    offY += curVy * dt
                    if (contentW * zoom > viewW) offX += curVx * dt
                    clamp()
                    // 주사율(60Hz/120Hz)과 무관하게 동일한 감속 곡선 적용 (exp(-5 * 1/60) ≈ 0.92)
                    val factor = exp(-5.0f * dt)
                    curVy *= factor
                    curVx *= factor
                }
            }
        }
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
        val nz = (zoom * f).coerceIn(fitZoom * 0.4f, fitZoom * 20f)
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
    fun record(c: Change) {
        undos += c
        if (undos.size > 100) undos.removeAt(0) // removeFirst()는 Android 14 이하에서 NoSuchMethodError
        redos.clear()
        changed()
    }
    fun undo() { clearSel(); undos.removeLastOrNull()?.let { it.undo(); redos += it; changed() } }
    fun redo() { clearSel(); redos.removeLastOrNull()?.let { it.redo(); undos += it; changed() } }

    // --- 페이지 ---
    fun insertPage(at: Int, bg: String) {
        val ref = pages.getOrNull(at - 1) ?: pages[0]
        val p = Page(ref.w, if (ref.grow) 842f else ref.h, -1, bg)
        pages.add(at, p)
        record(Change({ pages.remove(p) }, { pages.add(at.coerceAtMost(pages.size), p) }))
    }

    fun insertPage(at: Int, page: Page) {
        val target = at.coerceIn(0, pages.size)
        pages.add(target, page)
        record(Change({ pages.remove(page) }, { pages.add(target.coerceAtMost(pages.size), page) }))
    }

    fun deletePage(p: Page): Change? {
        if (pages.size == 1) return null
        val at = pages.indexOf(p)
        pages.removeAt(at)
        clearSel()
        val ch = Change({ pages.add(at.coerceAtMost(pages.size), p) }, { pages.remove(p) })
        record(ch)
        return ch
    }

    /** 방금 한 편집(c)이 맨 위 기록일 때만 되돌림. 그 사이 다른 편집이 있으면 하지 않고 false */
    fun undoIfLast(c: Change): Boolean {
        if (undos.lastOrNull() !== c) return false
        undo()
        return true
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

    fun rotateSelectedImage90() {
        val s = sel ?: return
        val im = s.images.firstOrNull() ?: return
        val origBmp = Pics.get(im.file) ?: return

        val matrix = Matrix().apply { postRotate(90f) }
        val rotated = Bitmap.createBitmap(origBmp, 0, 0, origBmp.width, origBmp.height, matrix, true)
        val isPng = rotated.hasAlpha()
        val newFile = uid() + if (isPng) ".png" else ".jpg"
        File(Pics.dir, newFile).outputStream().use {
            rotated.compress(if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
        }
        Pics.put(newFile, rotated)

        val oldFile = im.file
        val oldX = im.x
        val oldY = im.y
        val oldW = im.w
        val oldH = im.h

        val cx = oldX + oldW / 2f
        val cy = oldY + oldH / 2f
        val newW = oldH
        val newH = oldW
        val newX = cx - newW / 2f
        val newY = cy - newH / 2f

        fun applyState(file: String, x: Float, y: Float, w: Float, h: Float) {
            im.file = file
            im.x = x
            im.y = y
            im.w = w
            im.h = h
            val newBox = RectF(x, y, x + w, y + h)
            sel = Sel(s.page, s.inks, s.texts, s.images, newBox)
            changed()
        }

        applyState(newFile, newX, newY, newW, newH)
        record(Change(
            { applyState(oldFile, oldX, oldY, oldW, oldH) },
            { applyState(newFile, newX, newY, newW, newH) }
        ))
    }

    fun applyCroppedImage(im: PageImage, newFile: String, newX: Float, newY: Float, newW: Float, newH: Float) {
        val s = sel ?: return
        val oldFile = im.file
        val oldX = im.x
        val oldY = im.y
        val oldW = im.w
        val oldH = im.h

        fun applyState(file: String, x: Float, y: Float, w: Float, h: Float) {
            im.file = file
            im.x = x
            im.y = y
            im.w = w
            im.h = h
            val newBox = RectF(x, y, x + w, y + h)
            sel = Sel(s.page, s.inks, s.texts, s.images, newBox)
            changed()
        }

        applyState(newFile, newX, newY, newW, newH)
        record(Change(
            { applyState(oldFile, oldX, oldY, oldW, oldH) },
            { applyState(newFile, newX, newY, newW, newH) }
        ))
    }

    /** 무한 캔버스: 내용이 아래/오른쪽 경계 근처로 들어오면 상하좌우 무제한 확장. 지워졌을 때는 히스테리시스를 두고 부드럽게 축소 */
    private fun growPages() {
        for (p in pages) if (p.grow) {
            var y = 0f
            var x = 0f
            for (k in p.inks) k.bounds?.let {
                y = max(y, it.yMax)
                x = max(x, it.xMax)
            }
            for (t in p.texts) {
                y = max(y, t.y + t.size * 3)
                x = max(x, t.x + t.w)
            }
            for (im in p.images) {
                y = max(y, im.y + im.h)
                x = max(x, im.x + im.w)
            }
            // 확장
            if (y + 400 > p.h) p.h = y + 1200
            if (x + 400 > p.w) p.w = x + 1200
            // 축소: 지우개 등으로 내용이 대폭 줄어들었을 때 여유(800)를 두고 영역 회수
            val neededH = max(842f, y + 1200f)
            val neededW = max(595f, x + 1200f)
            if (p.h > neededH + 800f) p.h = neededH
            if (p.w > neededW + 800f) p.w = neededW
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

    @SuppressLint("RestrictedApi") // 연필 질감용 StockTextureBitmapStore (androidx.ink 내부용 API)
    fun attach(v: InProgressStrokesView) {
        inkView = v
        predictor = MotionEventPredictor.newInstance(v)
        v.textureBitmapStore = InkTextures.get(v.resources) ?: StockTextureBitmapStore(v.resources)
        v.eagerInit()
        v.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
            override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
                for ((id, s) in strokes) {
                    val (page, pen) = strokeInfo.remove(id) ?: continue
                    // 야간 모드에서 바꿔 그린 색을 원래 펜 색으로 되돌려 저장 (저장되는 색은 야간 모드와 무관)
                    val orig = if (s.brush.colorIntArgb != pen.color) s.copy(s.brush.copyWithColorIntArgb(pen.color)) else s
                    val raw = Ink(orig, pen.family, pen.under)
                    val rulerSnapped = if (showRuler) {
                        val m = pageToScreen(page)
                        val invM = Matrix().apply { m.invert(this) }
                        val pToS = { x: Float, y: Float -> val pts = floatArrayOf(x, y); m.mapPoints(pts); pts[0] to pts[1] }
                        val sToP = { x: Float, y: Float -> val pts = floatArrayOf(x, y); invM.mapPoints(pts); pts[0] to pts[1] }
                        val rw = if (rulerWPx > 0f) rulerWPx else 1000f
                        val rh = if (rulerHPx > 0f) rulerHPx else 180f
                        raw.snappedToRuler(rulerCenter.x, rulerCenter.y, rulerAngle, rw, rh, pToS, sToP)
                    } else null
                    val snapped = rulerSnapped ?: if (snapIds.remove(id)) raw.snapped() else null
                    val ink = snapped ?: if (pen.smoothing > 0.02f) raw.smoothed(pen.smoothing) else raw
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
    private var twoFingerTapCandidate = false
    private var twoFingerTapTime = 0L
    private var twoFingerTapPos0 = Offset.Zero
    private var twoFingerTapPos1 = Offset.Zero

    private fun resetGesture(ev: MotionEvent, skip: Int) {
        gesture = fingers(ev, skip)
        gStart = gesture
        mode = 0 // 움직임이 24px 이상 발생하기 전에는 0 유지 (터치 시 화면 튀는 현상 방지)
    }

    fun onTouch(ev: MotionEvent): Boolean {
        predictor.record(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            flingJob?.cancel()
            isDraggingScroll = false
            isFlingableScroll = false
            velocityTracker?.recycle()
            velocityTracker = null
            onPageDown()
        }
        val i = ev.actionIndex
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    blockFingers = false
                    rulerId = -1
                    tap = if (tool == Tool.Text && !readOnly) ev.x to ev.y else null
                    twoFingerTapCandidate = false
                } else {
                    tap = null
                    if (ev.pointerCount == 2 && ev.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER && ev.getToolType(1) == MotionEvent.TOOL_TYPE_FINGER) {
                        twoFingerTapCandidate = true
                        twoFingerTapTime = ev.eventTime
                        twoFingerTapPos0 = Offset(ev.getX(0), ev.getY(0))
                        twoFingerTapPos1 = Offset(ev.getX(1), ev.getY(1))
                    } else {
                        twoFingerTapCandidate = false
                    }
                }
                if (penId != -1) return true
                val t = ev.getToolType(i)
                val finger = t == MotionEvent.TOOL_TYPE_FINGER
                val stylus = !readOnly && (!finger || fingerDraw) // 읽기 모드: 펜도 손가락처럼 이동/확대만
                val x = ev.getX(i)
                val y = ev.getY(i)
                // 자 본체: 끌면 자가 움직임. 필기 도구로 댄 펜만 지나가서 가까운 가장자리를 따라 그려짐
                if (rulerId == -1 && gesture == null && !(t == MotionEvent.TOOL_TYPE_STYLUS && !readOnly && tool is Tool.P) && onRuler(x, y)) {
                    rulerId = ev.getPointerId(i); rulerAt = Offset(x, y)
                    blockFingers = true; tap = null; twoFingerTapCandidate = false
                    return true
                }
                if (rulerId != -1) twoFingerTapCandidate = false
                val isStylusButton = (ev.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY)) != 0
                when {
                    // 선택 영역은 손가락으로도 옮길 수 있음
                    !readOnly && tool == Tool.Lasso && ev.actionMasked == MotionEvent.ACTION_DOWN && grabSel(x, y) -> {
                        penId = ev.getPointerId(i); blockFingers = true; gesture = null
                    }
                    !readOnly && (t == MotionEvent.TOOL_TYPE_ERASER || (stylus && (tool == Tool.Eraser || isStylusButton))) -> {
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
                        var curX = x
                        var curY = y
                        if (showRuler) {
                            val rw = if (rulerWPx > 0f) rulerWPx else 1000f
                            val rh = if (rulerHPx > 0f) rulerHPx else 180f
                            val snapped = projectToRulerEdge(curX, curY, rulerCenter.x, rulerCenter.y, rulerAngle, rw / 2f, rh / 2f, 0)
                            if (snapped != null) {
                                rulerLockedEdge = snapped.third
                                val dx = snapped.first - curX
                                val dy = snapped.second - curY
                                ev.offsetLocation(dx, dy)
                                curX = snapped.first
                                curY = snapped.second
                            } else {
                                rulerLockedEdge = 0
                            }
                        }
                        val hitResult = hit(curX, curY)
                        if (hitResult == null) {
                            // 페이지 여백 공간을 펜으로 드래그하면 위아래 이동 (스크롤 모드 활성화)
                            // 펜 입력이므로 관성 스크롤(Fling)은 절대 적용하지 않음
                            penScroll = true
                            isDraggingScroll = true
                            isFlingableScroll = false
                            velocityTracker?.recycle()
                            velocityTracker = null
                            penScrollLastX = curX
                            penScrollLastY = curY
                            return true
                        }
                        // 실제 펜 필기 시작: 관성 스크롤 절대 비활성화
                        penScroll = false
                        isDraggingScroll = false
                        isFlingableScroll = false
                        val (page) = hitResult
                        val pen = pens[(tool as Tool.P).i]
                        val toPage = Matrix().also { pageToScreen(page).invert(it) }
                        val brush = if (nightMode) pen.copy(color = nightColor(pen.color)).brush() else pen.brush() // 완료된 획의 야간 필터와 같은 색으로
                        strokeId = inkView.startStroke(ev, penId, brush, toPage, Matrix()).also { strokeInfo[it] = page to pen }
                        holdX = curX; holdY = curY; holdAt = ev.eventTime
                    }
                    !blockFingers -> resetGesture(ev, -1)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val ri = if (rulerId == -1) -1 else ev.findPointerIndex(rulerId)
                if (ri >= 0) {
                    val o = Offset(ev.getX(ri), ev.getY(ri))
                    if (penId == -1) rulerCenter += o - rulerAt // 자를 누른 채 긋는 동안에는 자를 고정
                    rulerAt = o
                }
                tap?.let { (x, y) -> if (hypot(ev.x - x, ev.y - y) > 16) tap = null }
                if (twoFingerTapCandidate) {
                    if (ev.pointerCount != 2 || mode != 0 ||
                        hypot(ev.getX(0) - twoFingerTapPos0.x, ev.getY(0) - twoFingerTapPos0.y) > 20f ||
                        hypot(ev.getX(1) - twoFingerTapPos1.x, ev.getY(1) - twoFingerTapPos1.y) > 20f) {
                        twoFingerTapCandidate = false
                    }
                }
                if (penId != -1) {
                    val pi = ev.findPointerIndex(penId)
                    if (pi < 0) return true
                    if (penScroll) {
                        val curX = ev.getX(pi)
                        val curY = ev.getY(pi)
                        val dx = curX - penScrollLastX
                        val dy = curY - penScrollLastY
                        updateOverDrag(dy)
                        offX += dx
                        clamp()
                        penScrollLastX = curX
                        penScrollLastY = curY
                        return true
                    }
                    if (strokeId != null && hypot(ev.getX(pi) - holdX, ev.getY(pi) - holdY) > 10f) {
                        holdX = ev.getX(pi); holdY = ev.getY(pi); holdAt = ev.eventTime
                    }
                    if (showRuler && strokeId != null) {
                        val rawX = ev.getX(pi)
                        val rawY = ev.getY(pi)
                        val rw = if (rulerWPx > 0f) rulerWPx else 1000f
                        val rh = if (rulerHPx > 0f) rulerHPx else 180f
                        val snapped = projectToRulerEdge(rawX, rawY, rulerCenter.x, rulerCenter.y, rulerAngle, rw / 2f, rh / 2f, rulerLockedEdge)
                        if (snapped != null) {
                            rulerLockedEdge = snapped.third
                            val dx = snapped.first - rawX
                            val dy = snapped.second - rawY
                            ev.offsetLocation(dx, dy)
                        } else if (rulerLockedEdge != 0) {
                            rulerLockedEdge = 0
                        }
                    }
                    // 자에 붙어 있는 동안은 예측 안 함: 예측기는 자에 맞추기 전 좌표를 기록해서 꼬리가 자 밖으로 튐
                    val prediction = if (showRuler && rulerLockedEdge != 0) null else predictor.predict()
                    strokeId?.let { inkView.addToStroke(ev, penId, it, prediction) }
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
                    if (twoFingerTapCandidate && ev.pointerCount == 2) {
                        val d0 = hypot(ev.getX(0) - twoFingerTapPos0.x, ev.getY(0) - twoFingerTapPos0.y)
                        val d1 = hypot(ev.getX(1) - twoFingerTapPos1.x, ev.getY(1) - twoFingerTapPos1.y)
                        if (max(d0, d1) > 20f) twoFingerTapCandidate = false
                    }
                    val s = fingers(ev, -1) ?: return true
                    val g = gesture ?: s
                    val st = gStart ?: s

                    // 순수 손가락 입력이면서 손가락 필기 모드가 아닐 때만 관성(Fling) 적용
                    val isFingerOnly = (0 until ev.pointerCount).all { ev.getToolType(it) == MotionEvent.TOOL_TYPE_FINGER }
                    val canFling = !fingerDraw && isFingerOnly

                    if (mode == 0) {
                        val dSpan = abs(s.third - st.third)
                        val dMove = hypot(s.first - st.first, s.second - st.second)
                        if (max(dSpan, dMove) > 24) {
                            mode = if (dSpan > dMove) 2 else 1
                            if (mode == 1) {
                                isDraggingScroll = true
                                if (canFling) {
                                    isFlingableScroll = true
                                    velocityTracker?.recycle()
                                    velocityTracker = VelocityTracker.obtain()
                                }
                            }
                        }
                    }
                    if (mode == 2 && g.third > 0 && s.third > 0) {
                        zoomBy(s.third / g.third, s.first, s.second)
                        offX += s.first - g.first
                        offY += s.second - g.second
                        clamp()
                    }
                    if (mode == 1) {
                        isDraggingScroll = true
                        if (canFling) {
                            isFlingableScroll = true
                            if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
                            velocityTracker?.addMovement(ev)
                        }
                        val dy = s.second - g.second
                        updateOverDrag(dy)
                        offX += s.first - g.first
                        clamp()
                    }
                    gesture = s
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val isUp = ev.actionMasked == MotionEvent.ACTION_UP
                if (ev.actionMasked == MotionEvent.ACTION_POINTER_UP && twoFingerTapCandidate && ev.pointerCount == 2) {
                    val elapsed = ev.eventTime - twoFingerTapTime
                    twoFingerTapCandidate = false
                    val d0 = hypot(ev.getX(0) - twoFingerTapPos0.x, ev.getY(0) - twoFingerTapPos0.y)
                    val d1 = hypot(ev.getX(1) - twoFingerTapPos1.x, ev.getY(1) - twoFingerTapPos1.y)
                    if (elapsed in 30..350 && mode == 0 && max(d0, d1) <= 20f) {
                        if (strokeId != null) {
                            strokeId?.let { inkView.cancelStroke(it, ev); strokeInfo.remove(it) }
                            penId = -1; strokeId = null
                        }
                        tap = null
                        blockFingers = true
                        gesture = null
                        gStart = null
                        mode = 0
                        isDraggingScroll = false
                        isFlingableScroll = false
                        velocityTracker?.recycle()
                        velocityTracker = null
                        flingJob?.cancel()
                        if (!readOnly && canUndo) undo()
                        return true
                    }
                }
                if (ev.getPointerId(i) == rulerId) rulerId = -1
                if (isUp) {
                    blockFingers = false
                    twoFingerTapCandidate = false
                    gesture = null
                    gStart = null
                    mode = 0
                }
                if (ev.getPointerId(i) == penId) {
                    if (penScroll) {
                        penScroll = false
                    } else {
                        if (showRuler && strokeId != null && rulerLockedEdge != 0) {
                            val pi = ev.findPointerIndex(penId)
                            if (pi >= 0) {
                                val rawX = ev.getX(pi)
                                val rawY = ev.getY(pi)
                                val rw = if (rulerWPx > 0f) rulerWPx else 1000f
                                val rh = if (rulerHPx > 0f) rulerHPx else 180f
                                val snapped = projectToRulerEdge(rawX, rawY, rulerCenter.x, rulerCenter.y, rulerAngle, rw / 2f, rh / 2f, rulerLockedEdge)
                                if (snapped != null) {
                                    val dx = snapped.first - rawX
                                    val dy = snapped.second - rawY
                                    ev.offsetLocation(dx, dy)
                                }
                            }
                        }
                        rulerLockedEdge = 0
                        strokeId?.let { if (ev.eventTime - holdAt >= 450) snapIds += it; inkView.finishStroke(ev, penId, it) }
                        finishErase()
                        if (grab != 0) commitSel() else finishLasso()
                    }
                    penId = -1; strokeId = null
                } else if (!blockFingers) resetGesture(ev, i)
                if (isUp) {
                    if (isDraggingScroll) {
                        if (overDragProgress >= 1f) {
                            val lastBg = pages.lastOrNull()?.bg?.takeIf { pages.last().pdfPage < 0 } ?: "lined"
                            insertPage(pages.size, lastBg)
                            animateGoTo(pages.lastIndex)
                        }
                        cancelOverDragHold()
                        overDragY = 0f
                        clamp()
                        // 손가락 필기모드가 아니고 순수 손가락 입력일 때만 Fling 발동
                        if (isFlingableScroll) {
                            velocityTracker?.let { vt ->
                                vt.addMovement(ev)
                                vt.computeCurrentVelocity(1000)
                                startFling(vt.xVelocity, vt.yVelocity)
                            }
                        }
                    }
                    velocityTracker?.recycle()
                    velocityTracker = null
                    isDraggingScroll = false
                    isFlingableScroll = false
                    tap?.let { (x, y) ->
                        addText(x, y)
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                strokeId?.let { inkView.cancelStroke(it, ev); strokeInfo.remove(it) }
                finishErase()
                if (grab != 0) commitSel()
                lasso.clear(); lassoPage = null
                penId = -1; rulerId = -1; strokeId = null; gesture = null; gStart = null; mode = 0; blockFingers = false; tap = null; penScroll = false; overDragY = 0f; cancelOverDragHold(); twoFingerTapCandidate = false
                isDraggingScroll = false
                isFlingableScroll = false
                flingJob?.cancel()
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return true
    }

    private fun fingers(ev: MotionEvent, skip: Int): Triple<Float, Float, Float>? {
        var count = 0
        var sumX = 0f
        var sumY = 0f
        val ptrCount = ev.pointerCount
        for (idx in 0 until ptrCount) {
            if (idx != skip && (readOnly || ev.getToolType(idx) == MotionEvent.TOOL_TYPE_FINGER)) {
                sumX += ev.getX(idx)
                sumY += ev.getY(idx)
                count++
            }
        }
        if (count == 0) return null
        val cx = sumX / count
        val cy = sumY / count
        if (count < 2) return Triple(cx, cy, 0f)
        var sumSpan = 0f
        for (idx in 0 until ptrCount) {
            if (idx != skip && (readOnly || ev.getToolType(idx) == MotionEvent.TOOL_TYPE_FINGER)) {
                sumSpan += hypot(ev.getX(idx) - cx, ev.getY(idx) - cy)
            }
        }
        return Triple(cx, cy, sumSpan / count)
    }

    private fun eraseAt(x: Float, y: Float) {
        val (p, px, py) = hit(x, y) ?: return
        val r = eraserR / zoom
        val box = ImmutableBox.fromCenterAndDimensions(ImmutableVec(px, py), 2 * r, 2 * r)
        var any = false
        val x0 = px - r; val x1 = px + r; val y0 = py - r; val y1 = py + r
        // 바깥 상자가 안 겹치는 획은 네이티브 검사를 건너뜀 (획이 많은 페이지에서 지우개 이동마다 전체를 훑던 비용)
        val hitInks = p.inks.filter { k ->
            val b = k.bounds
            (b == null || (b.xMax >= x0 && b.xMin <= x1 && b.yMax >= y0 && b.yMin <= y1)) &&
                k.stroke.shape.computeCoverageIsGreaterThan(box, 0f)
        }
        for (k in hitInks) {
            val pieces = if (eraserPartial) k.cut(px, py, r) ?: continue else emptyList()
            p.inks.remove(k)
            p.inks += pieces
            erased!! += Triple(p, k, pieces)
            any = true
        }
        val remTapes = p.tapes.filter { t -> t.containsPoint(px, py) }
        if (remTapes.isNotEmpty()) {
            p.tapes.removeAll(remTapes)
            record(Change({ p.tapes.addAll(remTapes) }, { p.tapes.removeAll(remTapes) }))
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
        val t = TextBox(px, py, (p.w - px).coerceIn(60f, 260f), "", textSize, textFontFamily, textBold, textItalic, textLineHeight)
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
        val pIdx = pages.indexOf(p)
        val newBox = RectF(s.box).also { m.mapRect(it) }

        // 이동된 위치가 어느 페이지에 속하는지 판별
        val docX = (lay.xs.getOrNull(pIdx) ?: 0f) + newBox.centerX()
        val docY = (tops.getOrNull(pIdx) ?: 0f) + newBox.centerY()
        var targetIdx = pIdx
        for (idx in pages.indices) {
            val page = pages[idx]
            val px = lay.xs[idx]
            val py = tops[idx]
            if (docX >= px && docX <= px + page.w && docY >= py && docY <= py + page.h) {
                targetIdx = idx
                break
            }
        }
        val targetPage = pages[targetIdx]

        val tBefore = textStart
        val tAfter = s.texts.map { floatArrayOf(it.x, it.y, it.w, it.size) }
        val iBefore = imageStart
        val iAfter = s.images.map { floatArrayOf(it.x, it.y, it.w, it.h) }

        if (targetPage === p) {
            val swap = { from: List<Ink>, to: List<Ink> -> from.forEachIndexed { i, ink -> val at = p.inks.indexOf(ink); if (at >= 0) p.inks[at] = to[i] } }
            swap(old, new)
            val setT = { v: List<FloatArray> -> s.texts.forEachIndexed { i, t -> t.x = v[i][0]; t.y = v[i][1]; t.w = v[i][2]; t.size = v[i][3] } }
            val setI = { v: List<FloatArray> -> s.images.forEachIndexed { i, im -> im.x = v[i][0]; im.y = v[i][1]; im.w = v[i][2]; im.h = v[i][3] } }
            record(Change({ swap(new, old); setT(tBefore); setI(iBefore) }, { swap(old, new); setT(tAfter); setI(iAfter) }))
            sel = Sel(p, new, s.texts, s.images, newBox)
        } else {
            val shiftX = lay.xs[pIdx] - lay.xs[targetIdx]
            val shiftY = tops[pIdx] - tops[targetIdx]
            val shiftM = Matrix().apply { setTranslate(shiftX, shiftY) }
            val finalInks = new.map { it.transformed(shiftM, 1f) }
            s.texts.forEach { it.x += shiftX; it.y += shiftY }
            s.images.forEach { it.x += shiftX; it.y += shiftY }
            newBox.offset(shiftX, shiftY)

            val tTarget = s.texts.map { floatArrayOf(it.x, it.y, it.w, it.size) }
            val iTarget = s.images.map { floatArrayOf(it.x, it.y, it.w, it.h) }

            val setT = { v: List<FloatArray> -> s.texts.forEachIndexed { i, t -> t.x = v[i][0]; t.y = v[i][1]; t.w = v[i][2]; t.size = v[i][3] } }
            val setI = { v: List<FloatArray> -> s.images.forEachIndexed { i, im -> im.x = v[i][0]; im.y = v[i][1]; im.w = v[i][2]; im.h = v[i][3] } }

            p.inks.removeAll(old); p.texts.removeAll(s.texts); p.images.removeAll(s.images)
            targetPage.inks.addAll(finalInks); targetPage.texts.addAll(s.texts); targetPage.images.addAll(s.images)

            record(Change(
                {
                    targetPage.inks.removeAll(finalInks); targetPage.texts.removeAll(s.texts); targetPage.images.removeAll(s.images)
                    p.inks.addAll(old); p.texts.addAll(s.texts); p.images.addAll(s.images)
                    setT(tBefore); setI(iBefore)
                },
                {
                    p.inks.removeAll(old); p.texts.removeAll(s.texts); p.images.removeAll(s.images)
                    targetPage.inks.addAll(finalInks); targetPage.texts.addAll(s.texts); targetPage.images.addAll(s.images)
                    setT(tTarget); setI(iTarget)
                }
            ))
            sel = Sel(targetPage, finalInks, s.texts, s.images, newBox)
        }
        selM = null
        changed()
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
        for (ink in inks) ink.bounds?.let { box.union(it.xMin, it.yMin, it.xMax, it.yMax) }
        for (t in texts) box.union(t.x, t.y, t.x + t.w, t.y + max(t.shownH, t.size * 2))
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
    private val renderer = InkTextures.createRenderer()
    private val pagePaint = Paint().apply { color = android.graphics.Color.WHITE }
    private val edgePaint = Paint().apply { color = 0x22000000; style = Paint.Style.STROKE; strokeWidth = 1f }
    private val skeletonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x0A000000; style = Paint.Style.FILL }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f) }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; color = 0xCC555555.toInt() }

    // 야간 독서/필기 모드: 밝기만 뒤집음(NIGHT_MATRIX). PDF 바탕, 종이 무늬, 필기 레이어에 같은 필터
    private val invertColorFilter = ColorMatrixColorFilter(ColorMatrix(NIGHT_MATRIX))
    private val nightLayerPaint = Paint().apply { colorFilter = invertColorFilter }
    private val searchHlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFD600.toInt(); style = Paint.Style.FILL }
    private val searchBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF9800.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f }
    var imageTick by mutableIntStateOf(0)
    var imageLoadScope: CoroutineScope? = null
    private val drawDst = RectF()
    private val drawMat = Matrix()
    private val drawSelMat = Matrix()
    private val searchHlRect = RectF()
    private val lassoPath = Path()
    private val hiddenInkSet = HashSet<Ink>()

    fun draw(c: android.graphics.Canvas, tiles: List<Tile>, bases: Map<Page, Bitmap>) {
        @Suppress("UNUSED_VARIABLE")
        val imgTick = imageTick
        val dst = drawDst
        val m = drawMat
        val s = sel
        val moving = s != null && selM != null

        val night = nightMode
        pagePaint.color = if (night) 0xFF1C1C1E.toInt() else android.graphics.Color.WHITE
        // 야간 종이(#1C1C1E)와 편집 배경(#101113)은 대비 1.11:1이라 경계선을 더 밝고 굵게. 화면 전용(내보내기와 무관)
        edgePaint.color = if (night) 0x70FFFFFF.toInt() else 0x22000000
        edgePaint.strokeWidth = if (night) 2.5f else 1f
        skeletonPaint.color = if (night) 0x1AFFFFFF.toInt() else 0x0A000000
        bmpPaint.colorFilter = if (night) invertColorFilter else null
        eraserPaint.color = if (night) 0xCCAAAAAA.toInt() else 0xCC555555.toInt()

        // 1) 종이 + PDF + 배경 무늬
        pages.forEachIndexed { i, p ->
            val top = tops[i] * zoom + offY
            val bottom = top + p.h * zoom
            if (bottom < 0 || top > viewH) return@forEachIndexed
            val l = lay.xs[i] * zoom + offX
            dst.set(l, top, l + p.w * zoom, bottom)
            val visL = (-l / zoom).coerceAtLeast(0f)
            val visT = (-top / zoom).coerceAtLeast(0f)
            val visR = ((viewW - l) / zoom).coerceAtMost(p.w)
            val visB = ((viewH - top) / zoom).coerceAtMost(p.h)
            val tileCoversVisible = p.pdfPage >= 0 && tiles.any { t ->
                t.page === p && !t.bmp.isRecycled &&
                    t.region.left <= visL + 1f && t.region.top <= visT + 1f &&
                    t.region.right >= visR - 1f && t.region.bottom >= visB - 1f
            }
            if (!tileCoversVisible) {
                c.drawRect(dst, pagePaint)
                val baseBmp = bases[p]
                if (baseBmp != null) {
                    c.drawBitmap(baseBmp, null, dst, bmpPaint) // 미리 그려 둔 페이지 통째 (현재 배율, 상한 6MP)
                } else if (p.pdfPage >= 0) {
                    // 베이스가 로드되기 전 극히 짧은 순간(0.01초): 눈부신 완전 백색 대신 은은한 스켈레톤 플레이스홀더
                    val sh = bottom - top
                    val sw = dst.right - dst.left
                    val padX = sw * 0.08f
                    val lineH = (sh * 0.015f).coerceIn(4f, 16f)
                    val lineGap = lineH * 2.2f
                    var ly = top + sh * 0.08f
                    for (li in 0..4) {
                        val rw = if (li == 0) sw * 0.35f else if (li == 4) sw * 0.55f else sw * 0.84f
                        c.drawRoundRect(l + padX, ly, l + padX + rw, ly + lineH, 4f, 4f, skeletonPaint)
                        ly += lineGap
                    }
                }
            }
            for (t in tiles) if (t.page === p && !t.bmp.isRecycled) {
                dst.set(l + t.region.left * zoom, top + t.region.top * zoom, l + t.region.right * zoom, top + t.region.bottom * zoom)
                c.drawBitmap(t.bmp, null, dst, bmpPaint)
            }
            dst.set(l, top, l + p.w * zoom, bottom)
            c.drawRect(dst, edgePaint)
            if (p.bg != "plain" && p.pdfPage < 0) {
                if (night) c.saveLayer(l, top, l + p.w * zoom, bottom, nightLayerPaint) else c.save() // 밝은 줄이 어두운 종이에서 눈부시지 않게
                c.clipRect(l, top, l + p.w * zoom, bottom)
                c.translate(l, top); c.scale(zoom, zoom)
                drawPaper(c, p)
                c.restore()
            }
            if (p.images.isNotEmpty()) {
                c.save()
                c.translate(l, top); c.scale(zoom, zoom)
                drawImages(c, p, blockingDecode = false) { missingFile ->
                    if (Pics.tryBeginAsyncLoad(missingFile)) {
                        imageLoadScope?.launch(Dispatchers.IO) {
                            Pics.finishAsyncLoad(missingFile)
                            withContext(Dispatchers.Main) { imageTick++ }
                        }
                    }
                }
                c.restore()
            }
            // 문서 내부 검색 결과 하이라이트 (현재 선택된 검색 결과)
            val curResult = searchResults.getOrNull(searchIndex)
            if (curResult != null && curResult.pageIndex == i) {
                val r = curResult.bounds
                searchHlRect.set(l + r.left * zoom, top + r.top * zoom, l + r.right * zoom, top + r.bottom * zoom)
                c.drawRoundRect(searchHlRect, 6f, 6f, searchHlPaint)
                c.drawRoundRect(searchHlRect, 6f, 6f, searchBorderPaint)
            }
        }
        // 2) 필기는 모든 종이 위에 → 페이지 경계를 넘어간 획이 다음 페이지에 가려지지 않음
        // 야간 모드: 필기 전체를 한 레이어로 그린 뒤 밝기 반전 필터를 씌움 (획 데이터는 그대로)
        if (night) c.saveLayer(null, nightLayerPaint)
        pages.forEachIndexed { i, p ->
            val top = tops[i] * zoom + offY
            if (top + p.h * zoom < -viewH || top > 2 * viewH) return@forEachIndexed // 넘친 획까지 고려해 한 화면 여유
            m.setScale(zoom, zoom)
            m.postTranslate(lay.xs[i] * zoom + offX, top)
            // 렌더러는 변환을 캔버스에 적용하지 않음(정밀도 계산용) → 직접 concat
            c.save()
            c.concat(m)
            hiddenInkSet.clear()
            if (moving && s.page === p) hiddenInkSet.addAll(s.inks)
            // 화면 밖 획은 그리지 않음 (획이 많아도 끌 때 부드럽게)
            val vl = -offX / zoom - lay.xs[i]; val vt = -offY / zoom - tops[i]
            val vr = vl + viewW / zoom; val vb = vt + viewH / zoom
            fun vis(k: Ink) = k.bounds?.let { it.xMax >= vl && it.xMin <= vr && it.yMax >= vt && it.yMin <= vb } ?: true
            if (!hideInks) {
                for (k in p.inks) if (k.under && k !in hiddenInkSet && vis(k)) renderer.draw(c, k.stroke, m) // 형광펜은 글씨 아래
                for (k in p.inks) if (!k.under && k !in hiddenInkSet && vis(k)) renderer.draw(c, k.stroke, m)
                if (hiddenInkSet.isNotEmpty()) {
                    c.concat(selM)
                    drawSelMat.set(m)
                    drawSelMat.preConcat(selM)
                    for (k in hiddenInkSet) renderer.draw(c, k.stroke, drawSelMat)
                }
            }
            for (t in p.tapes) drawTape(c, t)
            c.restore()
        }
        if (night) c.restore()
        // 3) 올가미 선, 선택 상자
        selPaint.color = accent
        handlePaint.color = accent
        if (lasso.size > 1) {
            lassoPath.rewind()
            lassoPath.moveTo(lasso[0].x, lasso[0].y)
            for (i in 1 until lasso.size) lassoPath.lineTo(lasso[i].x, lasso[i].y)
            c.drawPath(lassoPath, selPaint)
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

    /** 현재 보고 있는 페이지 중심으로 가까운 순서대로 앞뒤 lookahead 범위 페이지 목록 반환 (사전 렌더링용) */
    fun lookaheadPages(radius: Int = 3): List<Page> {
        val cur = current.coerceIn(0, pages.lastIndex)
        val result = mutableListOf<Page>()
        pages.getOrNull(cur)?.let { result += it }
        for (d in 1..radius) {
            pages.getOrNull(cur + d)?.let { result += it }
            pages.getOrNull(cur - d)?.let { result += it }
        }
        return result
    }

    /** 화면 위아래 30% 여유를 둔 영역 중 PDF가 있는 부분 (페이지 좌표) */
    fun visiblePdfRegions(): List<Pair<Page, RectF>> {
        val y0 = (-offY - viewH * 0.30f) / zoom
        val y1 = (viewH * 1.30f - offY) / zoom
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
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val snacker = remember { Snacker(host, scope) }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSnacker provides snacker) {
            val ctx = LocalContext.current
            var attempt by remember { mutableIntStateOf(0) }
            val load = remember(attempt) {
                InkTextures.get(ctx.resources)
                store.loadNote(meta0)
            }
            when (load) {
                is NoteLoad.Ok -> EditorScreenContent(store, meta0, load, onBack)
                is NoteLoad.Failed -> NoteLoadFailed(meta0, load.error, { attempt++ }, onBack)
            }
        }
        AppSnackHost(host, Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
    }
}

/** 노트를 못 읽었을 때. 빈 노트를 열지 않으므로 원본 파일은 그대로 남음 */
@Composable
private fun NoteLoadFailed(meta: NoteMeta, error: Throwable, retry: () -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    Column(
        Modifier.fillMaxSize().background(pal.bg).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LineIcon(Ico.WARN, pal.danger, size = 40.dp)
        Text(S.get(R.string.ed_note_wont_open, meta.title), fontSize = Type.title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            S.get(if (error is OutOfMemoryError) R.string.ed_note_wont_open_memory else R.string.ed_note_wont_open_damaged),
            Modifier.widthIn(max = 480.dp), fontSize = Type.body, color = pal.muted, textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = retry) { Text(S.get(R.string.ed_try_again)) }
            Button(onClick = onBack) { Text(S.get(R.string.ed_back_to_notes)) }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EditorScreenContent(store: Store, meta0: NoteMeta, load: NoteLoad.Ok, onBack: () -> Unit) {
    var meta by remember { mutableStateOf(meta0) }
    val ctx = LocalContext.current
    val snack = LocalSnacker.current
    val activity = ctx as MainActivity
    val prefs = remember { activity.getPreferences(Context.MODE_PRIVATE) }
    val ed = remember {
        EditorState(load.pages.toMutableStateList(), store.pens).apply {
            // 노트마다 마지막에 본 쪽, 두 쪽 보기, 읽기 모드를 기억. 지우개 설정은 공통
            startPage = prefs.getInt("page_${meta0.id}", 0)
            spread = prefs.getBoolean("spread_${meta0.id}", false)
            readOnly = prefs.getBoolean("read_${meta0.id}", false)
            nightMode = prefs.getBoolean("night_${meta0.id}", false)
            reduceMotion = prefs.getBoolean("reduceMotion", false)
            eraserR = prefs.getFloat("eraserR", 12f)
            eraserPartial = prefs.getBoolean("eraserPartial", false)
            val alignName = prefs.getString("align_${meta0.id}", PageAlign.CENTER.name) ?: PageAlign.CENTER.name
            pageAlign = runCatching { PageAlign.valueOf(alignName) }.getOrDefault(PageAlign.CENTER)
        }
    }
    fun savePrefs() = prefs.edit().putInt("page_${meta0.id}", ed.current)
        .putBoolean("spread_${meta0.id}", ed.spread).putBoolean("read_${meta0.id}", ed.readOnly)
        .putBoolean("night_${meta0.id}", ed.nightMode)
        .putString("align_${meta0.id}", ed.pageAlign.name)
        .putFloat("eraserR", ed.eraserR).putBoolean("eraserPartial", ed.eraserPartial).apply()
    ed.accent = pal.accent.toArgb()
    val pdf = remember {
        meta0.pdfId?.let { id ->
            val f = File(store.pdfDir, "$id.pdf")
            if (f.exists() && f.length() > 0) {
                runCatching { PdfDoc(f) }.getOrNull()
            } else null
        }
    }
    var tiles by remember { mutableStateOf(emptyList<Tile>()) }
    val bases = remember { mutableStateMapOf<Page, Bitmap>() }
    var penSettings by remember { mutableStateOf(false) }
    var pagePanel by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var showSaveTemplate by remember { mutableStateOf(false) }
    var targetTemplatePage by remember { mutableStateOf<Page?>(null) }
    var showTemplatePicker by remember { mutableStateOf(false) }
    var templateInsertIndex by remember { mutableIntStateOf(-1) }
    var exporting by remember { mutableStateOf<Int?>(null) }
    val compact = LocalConfiguration.current.screenWidthDp < 600
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val scope = rememberCoroutineScope()
    ed.flingScope = scope
    ed.imageLoadScope = scope
    val defaultDock = if (compact || isPortrait) DockMode.BOTTOM else DockMode.TOP
    var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var cropTargetImage by remember { mutableStateOf<PageImage?>(null) }
    var renaming by remember { mutableStateOf(false) }
    BackHandler {
        when {
            showTemplatePicker -> showTemplatePicker = false
            showSaveTemplate -> { showSaveTemplate = false; targetTemplatePage = null }
            cropTargetImage != null -> cropTargetImage = null
            ed.searchOpen -> { ed.searchOpen = false; ed.performSearch("") }
            ed.sel != null -> ed.clearSel()
            ed.editing != null -> { ed.editing = null; ed.focusText = null }
            penSettings -> penSettings = false
            pagePanel -> pagePanel = false
            settingsOpen -> settingsOpen = false
            else -> onBack()
        }
    }
    ed.onPageDown = {
        if (penSettings) store.saveIndex()
        penSettings = false
        pagePanel = false
        settingsOpen = false
    }

    var saved by remember { mutableIntStateOf(0) } // 마지막으로 저장 요청한 version
    fun markSavedMeta(v: Int): NoteMeta {
        saved = v
        val m = meta.copy(updated = System.currentTimeMillis(), pages = ed.pages.size)
        meta = m
        return m
    }
    fun saveNowAsync() {
        val v = ed.version
        if (v == saved) return
        val m = markSavedMeta(v)
        val snap = snapshotPages(ed.pages)
        store.writeNoteAndIndexAsync(m, snap)
    }
    // version을 composition에서 읽으면 획·지우개 이동·글상자 끌기마다 화면 전체가 다시 구성됨 → snapshotFlow로 밖에서 지켜봄
    LaunchedEffect(Unit) {
        snapshotFlow { ed.version }.collectLatest { v ->
            if (v == saved) return@collectLatest
            delay(800)
            saveNowAsync() // 앱을 내릴 때/닫을 때와 같은 직렬 큐 → 늦게 끝난 옛 스냅샷이 새 저장을 덮어쓰지 않음
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { store.saveStatus }.collectLatest { st ->
            if (st == SaveStatus.Failed) snack.show(S.get(R.string.ed_couldn_t_save_please), error = true, actionLabel = S.get(R.string.ed_try_again)) { store.retrySave() }
        }
    }
    LaunchedEffect(Unit) { if (load.lost > 0) snack.show(S.get(R.string.ed_note_partly_damaged, load.lost), error = true) }
    DisposableEffect(Unit) {
        activity.onStopSave = { saveNowAsync(); savePrefs() } // 백그라운드로 갈 때 비동기 저장 (UI 블로킹 없음)
        onDispose { // 뒤로 가기(버튼이든 제스처든)로 닫힐 때
            activity.onStopSave = null
            savePrefs()
            pdf?.close()
            tiles.forEach { it.bmp.recycle() }
            tiles = emptyList()
            bases.clear()
            if (ed.version > 0) {
                saveNowAsync()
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
    // 1) PDF 페이지 통째 선명 렌더링(현재 배율, 앞뒤 3쪽) + 주변 이미지 비동기 프리로드
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(ed.zoom, ed.nearPages(), ed.lookaheadPages(radius = 3)) }.collectLatest { (z, nearList, ring) ->
            val near = nearList.toSet()

            // 화면 인접 페이지 이미지 비동기 프리로드 (draw 중 UI 스레드 디코딩 차단 방지)
            for (p in near) {
                for (im in p.images) {
                    if (Pics.tryBeginAsyncLoad(im.file)) {
                        scope.launch(Dispatchers.IO) {
                            Pics.finishAsyncLoad(im.file)
                            withContext(Dispatchers.Main) { ed.imageTick++ }
                        }
                    }
                }
            }

            if (pdf != null) {
                // 범위: 화면 앞뒤 2쪽 + 현재 쪽 앞뒤 3쪽. 멀어진 쪽은 버림(recycle은 GC에 맡김: 그리는 중일 수 있음)
                val keep = near + ring
                bases.keys.filter { it !in keep }.forEach { bases.remove(it) }
                if (bases.isNotEmpty()) delay(100) // 확대/축소 중에는 매 프레임 다시 그리지 않게. 처음 열 때는 바로
                // ponytail: 쪽당 6MP(약 24MB) 상한 → 7쪽이면 최대 약 170MB. 가로 화면 꽉 찬 폭 등에서는
                // 상한에 걸려 약간 흐려지고, 멈추면 아래 2)의 타일이 화면 부분만 원본 배율로 덮음
                fun scaleFor(p: Page) = minOf(z, sqrt(6_000_000f / (p.w * p.h)))
                for (p in (ring + nearList).distinct()) { // ring은 현재 쪽부터 가까운 순서
                    if (p.pdfPage < 0) continue
                    val s = scaleFor(p)
                    val have = bases[p]
                    if (have != null && abs(have.width - p.w * s) <= p.w * s * 0.08f) continue // 이미 이 배율로 있음
                    // 화면에 보일 타일이 기다리면 화면 밖 쪽은 양보
                    if (p !in near) while (pdf.hasTileWork) delay(35)
                    pdf.render(p.pdfPage, RectF(0f, 0f, p.w, p.h), s)?.let { bases[p] = it }
                    yield()
                }
            }
        }
    }

    // 2) 고화질 타일: 1)의 통째 렌더링이 화면 배율보다 낮을 때(크게 확대, 상한에 걸린 쪽)만 보이는 부분을 원본 배율로
    if (pdf != null) LaunchedEffect(Unit) {
        snapshotFlow {
            TileViewportKey(ed.zoom, ed.offX, ed.offY, ed.viewW, ed.viewH, ed.pages.size, ed.spread, ed.tops)
        }.collectLatest {
            delay(120) // 움직임이 멈추면 선명한 타일 렌더링
            val z = ed.zoom
            val newTiles = ed.visiblePdfRegions().mapNotNull { (p, r) ->
                if ((bases[p]?.width ?: 0) >= p.w * z * 0.95f) return@mapNotNull null // 통째 렌더링으로 충분
                pdf.renderTile(p.pdfPage, r, z)?.let { bmp -> Tile(p, r, bmp) }
            }
            tiles = newTiles
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exporting = 0
            try {
                ctx.contentResolver.openOutputStream(uri)!!.use { exportPdf(store, meta, ed.pages.toList(), it) { n -> scope.launch(Dispatchers.Main) { exporting = n } } }
                snack.show(S.get(R.string.ed_exported_as_pdf))
            } catch (e: OutOfMemoryError) { // 큰 페이지의 비트맵(원본 PDF, 연필): 앱이 꺼지지 않고 오류 알림
                snack.show(S.get(R.string.ed_export_failed_not_enough), error = true)
            } catch (e: Exception) {
                snack.show(S.get(R.string.ed_export_failed, e.message), error = true)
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
            } catch (e: OutOfMemoryError) {
                snack.show(S.get(R.string.ed_can_t_open_the), error = true)
            } catch (e: Exception) {
                snack.show(S.get(R.string.ed_can_t_open_the_2, e.message), error = true)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(pal.editorBg)) {
        TopBar(ed, store, meta, compact, onBack = onBack, rename = { renaming = true },
            pages = { pagePanel = !pagePanel; if (pagePanel) settingsOpen = false },
            settings = { settingsOpen = !settingsOpen; if (settingsOpen) pagePanel = false },
            export = { exportLauncher.launch("${meta.title}.pdf") }, image = { imagePicker.launch("image/*") })

        if (ed.searchOpen) {
            InNoteSearchBar(ed)
        }

        // clipToBounds: 캔버스는 기본적으로 자기 영역 밖에도 그림 → 페이지가 위쪽 메뉴 막대를 덮던 문제
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds()
                .onGloballyPositioned { viewportCoords = it }
                .onSizeChanged { ed.setView(it.width.toFloat(), it.height.toFloat()) }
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
            TextBoxesLayer(ed)
            if (ed.showRuler) RulerView(ed) // 도구바와 펜 설정창보다 아래: 자가 설정창을 가리지 않게

            cropTargetImage?.let { targetImg ->
                ImageCropDialog(
                    im = targetImg,
                    onDismiss = { cropTargetImage = null },
                    onCropApplied = { newFile, newX, newY, newW, newH ->
                        ed.applyCroppedImage(targetImg, newFile, newX, newY, newW, newH)
                    }
                )
            }

            LassoPasteChip(ed, Modifier.align(Alignment.BottomCenter))

            DraggableToolPaletteOverlay(
                ed = ed,
                store = store,
                prefs = prefs,
                defaultDock = defaultDock,
                compact = compact,
                penSettings = penSettings,
                setPenSettings = { penSettings = it },
                viewportCoords = viewportCoords,
            )
            SelectionActionBar(ed, onCrop = { cropTargetImage = it }) // 도구바보다 위: 가장자리에서 골라도 버튼이 가려지지 않게

            OverDragFooter(ed, Modifier.align(Alignment.BottomCenter))

            if (pagePanel) PagePanel(
                ed = ed,
                pdf = pdf,
                openTemplates = { at ->
                    templateInsertIndex = at
                    showTemplatePicker = true
                    pagePanel = false
                },
                savePageAsTemplate = { p ->
                    targetTemplatePage = p
                    showSaveTemplate = true
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) { pagePanel = false }

            if (settingsOpen) SettingsPanel(
                ed = ed,
                export = { exportLauncher.launch("${meta.title}.pdf") },
                saveTemplate = {
                    targetTemplatePage = ed.pages.getOrNull(ed.current)
                    showSaveTemplate = true
                    settingsOpen = false
                },
                openTemplates = {
                    templateInsertIndex = ed.pages.size
                    showTemplatePicker = true
                    settingsOpen = false
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) { settingsOpen = false }
        }
    }
    if (renaming) NameDialog(S.get(R.string.lib_note_name), meta.title, { renaming = false }) { meta = meta.copy(title = it); store.update(meta) }
    if (showSaveTemplate) {
        val targetP = targetTemplatePage ?: ed.pages.getOrNull(ed.current) ?: ed.pages[0]
        NameDialog(S.get(R.string.ed_save_as_page_template), S.get(R.string.ed_layout, meta.title), dismiss = { showSaveTemplate = false; targetTemplatePage = null }) { name ->
            scope.launch(Dispatchers.IO) {
                store.savePageAsTemplate(name, targetP)
                withContext(Dispatchers.Main) {
                    snack.show(S.get(R.string.ed_template_saved, name))
                }
            }
        }
    }
    if (showTemplatePicker) {
        TemplatePickerDialog(
            store = store,
            onSelect = { tpl ->
                scope.launch(Dispatchers.IO) {
                    val newPage = store.createPageFromTemplate(tpl)
                    withContext(Dispatchers.Main) {
                        val at = if (templateInsertIndex in 0..ed.pages.size) templateInsertIndex else ed.pages.size
                        ed.insertPage(at, newPage)
                        ed.animateGoTo(at)
                        snack.show(S.get(R.string.ed_page_added, tpl.name))
                    }
                }
            },
            onDismiss = { showTemplatePicker = false }
        )
    }
    exporting?.let { n ->
        AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text(S.get(R.string.ed_creating_pdf)) }, text = { Text(S.get(R.string.ed_text, n, ed.pages.size)) })
    }
}

@Composable
private fun TextBoxesLayer(ed: EditorState) {
    val visiblePages by remember {
        derivedStateOf {
            val y0 = (-ed.offY - ed.viewH * 0.5f) / ed.zoom
            val y1 = (ed.viewH * 1.5f - ed.offY) / ed.zoom
            val editPage = ed.editing?.first
            val focusTb = ed.focusText
            val tops = ed.tops
            ed.pages.indices.mapNotNull { i ->
                val p = ed.pages[i]
                if (p.texts.isEmpty()) return@mapNotNull null
                val vis = (tops[i] + p.h >= y0 && tops[i] <= y1) || p === editPage || (focusTb != null && focusTb in p.texts)
                if (vis) p else null
            }
        }
    }
    for (p in visiblePages) {
        for (t in p.texts) {
            key(t) { TextBoxView(ed, p, t) }
        }
    }
}

@Composable
private fun SelectionActionBar(ed: EditorState, onCrop: (PageImage) -> Unit) {
    val s = ed.sel ?: return
    if (ed.selM != null || ed.readOnly) return
    val ctx = LocalContext.current
    val snack = LocalSnacker.current
    val selSingleImg = if (s.images.size == 1 && s.inks.isEmpty() && s.texts.isEmpty()) s.images.first() else null
    Row(
        Modifier.layout { measurable, constraints -> // 막대의 실제 크기로 자리를 잡아 화면 밖으로 잘리지 않게
            val m = 12.dp.roundToPx()
            val bar = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = max(0, constraints.maxWidth - 2 * m)))
            layout(bar.width, bar.height) {
                val r = ed.selScreenRect() ?: return@layout
                if (r.bottom < 0f || r.top > ed.viewH) return@layout // 선택한 곳이 화면 밖이면 막대도 숨김
                val maxX = max(m, ed.viewW.roundToInt() - bar.width - m)
                val maxY = max(m, ed.viewH.roundToInt() - bar.height - m)
                val below = r.bottom.roundToInt() + m
                val above = r.top.roundToInt() - bar.height - m
                bar.place(r.left.roundToInt().coerceIn(m, maxX), if (below <= maxY) below else if (above >= m) above else maxY)
            }
        }
            .shadow(8.dp, RoundedCornerShape(Radius.medium))
            .background(pal.surface, RoundedCornerShape(Radius.medium))
            .border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
            .horizontalScroll(rememberScrollState()) // 좁은 화면에서 버튼이 다 안 들어가면 옆으로 밀어서
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (selSingleImg != null) {
            TextButton(onClick = { onCrop(selSingleImg) }) {
                LineIcon(Ico.CROP, pal.accent, size = Dim.iconMedium)
                Spacer(Modifier.width(4.dp))
                Text(S.get(R.string.ed_crop), color = pal.accent, fontSize = Type.body)
            }
            TextButton(onClick = { ed.rotateSelectedImage90() }) {
                LineIcon(Ico.ROTATE, pal.text, size = Dim.iconMedium)
                Spacer(Modifier.width(4.dp))
                Text(S.get(R.string.ed_rotate), color = pal.text, fontSize = Type.body)
            }
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(pal.line))
        }
        TextButton(onClick = {
            ed.copySel()
            snack.show(S.get(R.string.ed_copied))
        }) {
            LineIcon(Ico.COPY, pal.text, size = Dim.iconMedium)
            Spacer(Modifier.width(4.dp))
            Text(S.get(R.string.ed_copy), color = pal.text, fontSize = Type.body)
        }
        if (ed.canPaste) {
            TextButton(onClick = { ed.pasteSel() }) {
                LineIcon(Ico.PASTE, pal.accent, size = Dim.iconMedium)
                Spacer(Modifier.width(4.dp))
                Text(S.get(R.string.ed_paste), color = pal.accent, fontSize = Type.body)
            }
        }
        TextButton(onClick = ed::deleteSel) {
            LineIcon(Ico.TRASH, pal.danger, size = Dim.iconMedium)
            Spacer(Modifier.width(4.dp))
            Text(S.get(R.string.lib_delete), color = pal.danger, fontSize = Type.body)
        }
        IconBtn(Ico.CLOSE, S.get(R.string.ed_clear_selection), ed::clearSel, modifier = Modifier.size(32.dp), tint = pal.muted, size = Dim.iconSmall)
    }
}

@Composable
private fun LassoPasteChip(ed: EditorState, modifier: Modifier) {
    if (ed.tool != Tool.Lasso || ed.sel != null || !ed.canPaste || ed.readOnly) return
    Box(
        modifier.padding(bottom = 76.dp)
            .shadow(6.dp, RoundedCornerShape(Radius.large))
            .clip(RoundedCornerShape(Radius.large))
            .background(pal.surface)
            .border(1.dp, pal.accent, RoundedCornerShape(Radius.large))
            .clickable(role = Role.Button) { ed.pasteSel() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LineIcon(Ico.PASTE, pal.accent, size = Dim.iconMedium)
            Text(S.get(R.string.ed_paste), color = pal.accent, fontSize = Type.body, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OverDragFooter(ed: EditorState, modifier: Modifier) {
    val overDragVisible by remember { derivedStateOf { ed.overDragY > 10f } }
    val overDragAlpha by animateFloatAsState(
        if (overDragVisible) 1f else 0f,
        animationSpec = tween(if (overDragVisible) 220 else 100),
        label = "overDragAlpha"
    )
    val overDragScale by animateFloatAsState(
        if (overDragVisible) 1f else 0.88f,
        animationSpec = tween(if (overDragVisible) 220 else 100),
        label = "overDragScale"
    )
    if (overDragAlpha <= 0.01f || ed.readOnly) return
    val arcLine = pal.line
    val arcAccent = pal.accent
    val ready = ed.overDragProgress >= 1f
    val holding = ed.overDragY >= 90f
    Box(
        modifier.padding(bottom = 28.dp)
            .graphicsLayer {
                alpha = overDragAlpha
                scaleX = overDragScale
                scaleY = overDragScale
            }
            .shadow(8.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(pal.surface)
            .border(1.5.dp, if (ready) pal.accent else pal.line, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val strokeW = 3.dp.toPx()
                    drawCircle(color = arcLine, style = DrawStroke(strokeW))
                    if (ed.overDragProgress > 0f) {
                        drawArc(
                            color = arcAccent,
                            startAngle = -90f,
                            sweepAngle = 360f * ed.overDragProgress,
                            useCenter = false,
                            style = DrawStroke(strokeW, cap = StrokeCap.Round)
                        )
                    }
                }
                LineIcon(
                    if (ready) Ico.CHECK else Ico.PAGE_PLUS,
                    if (ready) pal.accent else pal.muted,
                    size = 14.dp,
                    weight = if (ready) 2.5f else 1.8f
                )
            }
            Text(
                when {
                    ready -> S.get(R.string.ed_release_to_create_a)
                    holding -> S.get(R.string.ed_hold_for_1_second)
                    else -> S.get(R.string.ed_pull_up_to_add)
                },
                color = if (ready) pal.accent else pal.text,
                fontSize = Type.body,
                fontWeight = if (ready) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun DraggableToolPaletteOverlay(
    ed: EditorState,
    store: Store,
    prefs: android.content.SharedPreferences,
    defaultDock: DockMode,
    compact: Boolean,
    penSettings: Boolean,
    setPenSettings: (Boolean) -> Unit,
    viewportCoords: LayoutCoordinates?,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val margin = with(density) { 12.dp.toPx() }
    val bubblePx = with(density) { 56.dp.toPx() }

    var dockMode by remember {
        val saved = prefs.getString("dockMode", defaultDock.name) ?: defaultDock.name
        mutableStateOf(runCatching { DockMode.valueOf(saved) }.getOrDefault(defaultDock))
    }
    var isBarDragging by remember { mutableStateOf(false) }
    var dragCenter by remember { mutableStateOf(Offset.Zero) }
    var dragVel by remember { mutableStateOf(Offset.Zero) }
    var dragStartOffset by remember { mutableStateOf(Offset.Zero) }
    var dragStartP by remember { mutableFloatStateOf(0f) }
    var dropStartOffset by remember { mutableStateOf(Offset.Zero) }
    var dropStartP by remember { mutableFloatStateOf(0f) }
    // 움직임 줄이기: 앱 설정이 켜져 있거나 시스템 애니메이션 배율이 0이면 관성·흔들림·젤리를 끈다 (필기 입력과는 무관)
    val ctxMotion = LocalContext.current
    val systemNoAnim = remember { android.provider.Settings.Global.getFloat(ctxMotion.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val calm = ed.reduceMotion || systemNoAnim
    val menuSlideAnim = remember { Animatable(1f) }
    val inertiaX = remember { Animatable(0f) }
    val inertiaY = remember { Animatable(0f) }
    val wobbleRot = remember { Animatable(0f) }
    val jellyAnim = remember { Animatable(0f) }
    // 휴대폰은 엄지 닿는 아래쪽, 태블릿은 위쪽이 기본
    var barPos by remember { mutableStateOf(Offset(prefs.getFloat("barX", 0.5f), prefs.getFloat("barY", if (compact) 1f else 0f))) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }

    val collapseAnim = animateFloatAsState(
        targetValue = if (isBarDragging) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (isBarDragging) 0.80f else 0.70f,
            stiffness = if (isBarDragging) 460f else 260f
        ),
        label = "bar_collapse"
    )
    val tiltAnim = animateFloatAsState(
        targetValue = if (isBarDragging && !calm) (dragVel.x / 1600f).coerceIn(-1f, 1f) * 7f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
        label = "drag_tilt"
    )
    val swayXAnim = animateFloatAsState(
        targetValue = if (isBarDragging && !calm) (-dragVel.x / 240f).coerceIn(-3f, 3f) else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "drag_sway_x"
    )
    val swayYAnim = animateFloatAsState(
        targetValue = if (isBarDragging && !calm) (-dragVel.y / 240f).coerceIn(-3f, 3f) else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "drag_sway_y"
    )

    fun clampDragCenter(pos: Offset): Offset {
        val minC = margin + bubblePx / 2f
        val maxCx = max(minC, ed.viewW - margin - bubblePx / 2f)
        val maxCy = max(minC, ed.viewH - margin - bubblePx / 2f)
        return Offset(pos.x.coerceIn(minC, maxCx), pos.y.coerceIn(minC, maxCy))
    }

    fun dockOffsetFor(mode: DockMode, w: Int, h: Int): Offset {
        if (ed.viewW <= 0f || ed.viewH <= 0f) return Offset(margin, margin)
        val maxX = max(margin, ed.viewW - w - margin)
        val maxY = max(margin, ed.viewH - h - margin)
        return when (mode) {
            DockMode.TOP -> Offset(((ed.viewW - w) / 2f).coerceIn(margin, maxX), margin)
            DockMode.BOTTOM -> Offset(((ed.viewW - w) / 2f).coerceIn(margin, maxX), maxY)
            DockMode.LEFT -> Offset(margin, ((ed.viewH - h) / 2f).coerceIn(margin, maxY))
            DockMode.RIGHT -> Offset(maxX, ((ed.viewH - h) / 2f).coerceIn(margin, maxY))
            DockMode.TOP_LEFT -> Offset(margin, margin)
            DockMode.TOP_RIGHT -> Offset(maxX, margin)
            DockMode.BOTTOM_LEFT -> Offset(margin, maxY)
            DockMode.BOTTOM_RIGHT -> Offset(maxX, maxY)
            DockMode.FLOAT -> {
                val cx = ed.viewW * barPos.x
                val cy = ed.viewH * barPos.y
                Offset(
                    (cx - w / 2f).coerceIn(margin, maxX),
                    (cy - h / 2f).coerceIn(margin, maxY)
                )
            }
        }
    }

    fun computeSnapDock(cx: Float, cy: Float): DockMode {
        if (ed.viewW <= 0f || ed.viewH <= 0f) return DockMode.FLOAT
        val eSnap = minOf(with(density) { 68.dp.toPx() }, minOf(ed.viewW, ed.viewH) * 0.14f)
        val cSnapX = minOf(with(density) { 145.dp.toPx() }, ed.viewW * 0.24f)
        val cSnapY = minOf(with(density) { 145.dp.toPx() }, ed.viewH * 0.24f)

        val nearTop = cy <= eSnap
        val nearBottom = cy >= ed.viewH - eSnap
        val nearLeft = cx <= eSnap
        val nearRight = cx >= ed.viewW - eSnap

        val inLeftCorner = cx <= cSnapX
        val inRightCorner = cx >= ed.viewW - cSnapX
        val inTopCorner = cy <= cSnapY
        val inBottomCorner = cy >= ed.viewH - cSnapY

        return when {
            (nearTop && inLeftCorner) || (nearLeft && inTopCorner) -> DockMode.TOP_LEFT
            (nearTop && inRightCorner) || (nearRight && inTopCorner) -> DockMode.TOP_RIGHT
            (nearBottom && inLeftCorner) || (nearLeft && inBottomCorner) -> DockMode.BOTTOM_LEFT
            (nearBottom && inRightCorner) || (nearRight && inBottomCorner) -> DockMode.BOTTOM_RIGHT
            nearTop -> DockMode.TOP
            nearBottom -> DockMode.BOTTOM
            nearLeft -> DockMode.LEFT
            nearRight -> DockMode.RIGHT
            else -> DockMode.FLOAT
        }
    }

    fun computeRenderedBarOffset(): Offset {
        val targetDocked = dockOffsetFor(dockMode, barSize.width, barSize.height)
        val dockedWithMenuSlide = if (!isBarDragging && menuSlideAnim.value < 0.999f) {
            lerp(dropStartOffset, targetDocked, menuSlideAnim.value.coerceIn(0f, 1f))
        } else {
            targetDocked
        }
        val bubbleTopLeft = Offset(
            (dragCenter.x - bubblePx / 2f).coerceIn(margin, max(margin, ed.viewW - bubblePx - margin)),
            (dragCenter.y - bubblePx / 2f).coerceIn(margin, max(margin, ed.viewH - bubblePx - margin))
        )
        val p = collapseAnim.value.coerceIn(0f, 1f)
        return when {
            isBarDragging -> {
                val t = if (dragStartP >= 0.99f) 1f else ((p - dragStartP) / (1f - dragStartP)).coerceIn(0f, 1f)
                lerp(dragStartOffset, bubbleTopLeft, t)
            }
            p > 0.001f -> {
                val t = if (dropStartP <= 0.01f) 0f else (p / dropStartP).coerceIn(0f, 1f)
                lerp(dockedWithMenuSlide, dropStartOffset, t)
            }
            else -> dockedWithMenuSlide
        }
    }

    val previewDock by remember {
        derivedStateOf { if (isBarDragging) computeSnapDock(dragCenter.x, dragCenter.y) else DockMode.FLOAT }
    }
    var lastGhostDock by remember { mutableStateOf(DockMode.TOP) }
    LaunchedEffect(previewDock, isBarDragging) {
        if (isBarDragging && previewDock != DockMode.FLOAT) {
            lastGhostDock = previewDock
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val ghostAlphaAnim = animateFloatAsState(
        targetValue = if (isBarDragging && previewDock != DockMode.FLOAT) 1f else 0f,
        animationSpec = tween(160),
        label = "dock_ghost_alpha"
    )

    if (!ed.readOnly && barSize.width > 0 && barSize.height > 0 && ghostAlphaAnim.value > 0.01f) {
        val curIsVert = dockMode == DockMode.LEFT || dockMode == DockMode.RIGHT
        val destIsVert = lastGhostDock == DockMode.LEFT || lastGhostDock == DockMode.RIGHT
        val shortSide = minOf(barSize.width, barSize.height).coerceAtLeast(with(density) { 48.dp.roundToPx() })
        val longSide = max(barSize.width, barSize.height)
        val ghostW = if (curIsVert == destIsVert) barSize.width else if (destIsVert) shortSide else minOf(longSide, max(shortSide, (ed.viewW - 2 * margin).roundToInt()))
        val ghostH = if (curIsVert == destIsVert) barSize.height else if (destIsVert) minOf(longSide, max(shortSide, (ed.viewH - 2 * margin).roundToInt())) else shortSide
        val ghostPos = dockOffsetFor(lastGhostDock, ghostW, ghostH)
        Box(
            Modifier
                .offset { IntOffset(ghostPos.x.roundToInt(), ghostPos.y.roundToInt()) }
                .size(with(density) { ghostW.toDp() }, with(density) { ghostH.toDp() })
                .graphicsLayer { alpha = ghostAlphaAnim.value }
                .background(pal.accent.copy(alpha = 0.14f), RoundedCornerShape(Radius.large))
                .border(1.5.dp, pal.accent.copy(alpha = 0.55f), RoundedCornerShape(Radius.large))
        )
    }

    if (!ed.readOnly) ToolPalette(
        ed = ed,
        store = store,
        dockMode = dockMode,
        compact = compact,
        collapseProgress = { collapseAnim.value },
        isSnapping = { isBarDragging && previewDock != DockMode.FLOAT },
        viewportCoords = viewportCoords,
        dragTilt = { tiltAnim.value },
        dragSwayX = { swayXAnim.value },
        dragSwayY = { swayYAnim.value },
        maxBarWidthPx = max(0f, ed.viewW - 2 * margin),
        maxBarHeightPx = max(0f, ed.viewH - 2 * margin),
        onExpandedSize = { barSize = it },
        modifier = Modifier
            .offset {
                val o = computeRenderedBarOffset()
                IntOffset(o.x.roundToInt(), o.y.roundToInt())
            }
            .graphicsLayer {
                if (!isBarDragging) {
                    translationX = inertiaX.value
                    translationY = inertiaY.value
                    rotationZ = wobbleRot.value
                    val j = jellyAnim.value
                    scaleX = 1f + j * 0.02f
                    scaleY = 1f - j * 0.015f
                }
            },
        onDragStart = { posInVp ->
            setPenSettings(false)
            scope.launch {
                inertiaX.snapTo(0f)
                inertiaY.snapTo(0f)
                wobbleRot.snapTo(0f)
                jellyAnim.snapTo(0f)
            }
            dragStartOffset = computeRenderedBarOffset()
            dragStartP = collapseAnim.value.coerceIn(0f, 0.98f)
            dragCenter = clampDragCenter(posInVp)
            dragVel = Offset.Zero
            isBarDragging = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        },
        onDragMove = { posInVp, vx, vy ->
            dragCenter = clampDragCenter(posInVp)
            dragVel = Offset(vx, vy)
        },
        onDragEnd = { vx, vy ->
            dropStartOffset = computeRenderedBarOffset()
            dropStartP = collapseAnim.value.coerceIn(0.02f, 1f)
            val newDock = computeSnapDock(dragCenter.x, dragCenter.y)
            dockMode = newDock
            if (newDock == DockMode.FLOAT && ed.viewW > 0f && ed.viewH > 0f) {
                barPos = Offset(
                    (dragCenter.x / ed.viewW).coerceIn(0f, 1f),
                    (dragCenter.y / ed.viewH).coerceIn(0f, 1f)
                )
            }
            dragVel = Offset.Zero
            isBarDragging = false
            prefs.edit()
                .putString("dockMode", newDock.name)
                .putFloat("barX", barPos.x)
                .putFloat("barY", barPos.y)
                .apply()

            // 놓은 뒤 관성·흔들림·젤리: 감쇠를 올리고 진폭을 줄임(예전 0.36~0.48 → 0.65~0.75). 움직임 줄이기면 건너뜀
            if (!calm) {
                val launchVx = vx.coerceIn(-2200f, 2200f) * 0.08f
                val launchVy = vy.coerceIn(-2200f, 2200f) * 0.08f
                val rotVel = (vx / 28f).coerceIn(-50f, 50f).let {
                    if (abs(it) < 14f) (if (it >= 0f) 14f else -14f) else it
                }
                val speed = hypot(vx, vy).coerceIn(0f, 2400f)
                val jellyVel = 0.6f + (speed / 2400f) * 0.6f
                scope.launch {
                    inertiaX.snapTo(0f)
                    inertiaX.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 240f), initialVelocity = launchVx)
                }
                scope.launch {
                    inertiaY.snapTo(0f)
                    inertiaY.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 240f), initialVelocity = launchVy)
                }
                scope.launch {
                    wobbleRot.snapTo((vx / 520f).coerceIn(-2f, 2f))
                    wobbleRot.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 220f), initialVelocity = rotVel)
                }
                scope.launch {
                    jellyAnim.snapTo(0f)
                    jellyAnim.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 260f), initialVelocity = jellyVel)
                }
            }
        },
        onDockChange = { mode ->
            dropStartOffset = computeRenderedBarOffset()
            dockMode = mode
            prefs.edit().putString("dockMode", mode.name).apply()
            scope.launch {
                menuSlideAnim.snapTo(0f)
                menuSlideAnim.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 320f))
            }
            if (!calm) {
                scope.launch {
                    wobbleRot.snapTo(0f)
                    wobbleRot.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 220f), initialVelocity = 16f)
                }
                scope.launch {
                    jellyAnim.snapTo(0f)
                    jellyAnim.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 260f), initialVelocity = 0.6f)
                }
            }
        },
        toggleSettings = { setPenSettings(!penSettings) }
    )

    val sel = ed.tool
    if (penSettings && !ed.readOnly && ((sel is Tool.P && sel.i < ed.pens.size) || sel == Tool.Eraser || sel == Tool.Text)) {
        val mod = Modifier.offset {
            val o = computeRenderedBarOffset()
            val bx = o.x.roundToInt()
            val by = o.y.roundToInt()
            val mInt = margin.toInt()
            val x: Int
            val y: Int
            when (dockMode) {
                DockMode.TOP, DockMode.TOP_LEFT, DockMode.TOP_RIGHT -> {
                    x = (bx + barSize.width / 2 - panelSize.width / 2).coerceIn(mInt, max(mInt, ed.viewW.toInt() - panelSize.width - mInt))
                    y = by + barSize.height + mInt
                }
                DockMode.BOTTOM, DockMode.BOTTOM_LEFT, DockMode.BOTTOM_RIGHT -> {
                    x = (bx + barSize.width / 2 - panelSize.width / 2).coerceIn(mInt, max(mInt, ed.viewW.toInt() - panelSize.width - mInt))
                    y = by - mInt - panelSize.height
                }
                DockMode.LEFT -> {
                    x = bx + barSize.width + mInt
                    y = (by + barSize.height / 2 - panelSize.height / 2).coerceIn(mInt, max(mInt, ed.viewH.toInt() - panelSize.height - mInt))
                }
                DockMode.RIGHT -> {
                    x = bx - mInt - panelSize.width
                    y = (by + barSize.height / 2 - panelSize.height / 2).coerceIn(mInt, max(mInt, ed.viewH.toInt() - panelSize.height - mInt))
                }
                DockMode.FLOAT -> {
                    val below = by + barSize.height / 2 < ed.viewH / 2
                    x = (bx + barSize.width / 2 - panelSize.width / 2).coerceIn(mInt, max(mInt, ed.viewW.toInt() - panelSize.width - mInt))
                    y = if (below) by + barSize.height + mInt else by - mInt - panelSize.height
                }
            }
            IntOffset(x, max(0, y))
        }.onSizeChanged { panelSize = it }
        // 패널이 도구바·상단 바를 덮지 않게: 도구바를 뺀 남은 높이만 쓰고, 넘치면 안에서 스크롤
        val dn = LocalDensity.current
        val sideDock = dockMode == DockMode.LEFT || dockMode == DockMode.RIGHT
        val availPx = ed.viewH - (if (sideDock) 2 * margin else barSize.height + 3 * margin)
        val panelMaxH = with(dn) { availPx.coerceAtLeast(160f).toDp() }
        val wideOk = !sideDock && ed.viewW >= with(dn) { 640.dp.toPx() }
        if (sel is Tool.P) PenSettings(ed, sel.i, mod, panelMaxH, wideOk) { setPenSettings(false); store.saveIndex() }
        else if (sel == Tool.Eraser) EraserSettings(ed, mod) { setPenSettings(false) }
        else if (sel == Tool.Text) TextSettings(ed, mod, panelMaxH) { setPenSettings(false) }
    }
}

@Composable
private fun PageProgressLabel(ed: EditorState, store: Store) {
    val st = store.saveStatus
    val failed = st == SaveStatus.Failed
    val savedTime = java.text.SimpleDateFormat("HH:mm", LocalConfiguration.current.locales[0]).format(java.util.Date(store.lastSavedAt))
    val status = when {
        failed -> S.get(R.string.ed_save_failed_tap_to)
        st == SaveStatus.Saving -> S.get(R.string.ed_saving)
        store.lastSavedAt > 0 -> S.get(R.string.ed_saved_3, savedTime)
        else -> S.get(R.string.ed_saved_2)
    }
    Row(
        Modifier.then(if (failed) Modifier.clickable(role = Role.Button) { store.retrySave() } else Modifier),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (failed) LineIcon(Ico.WARN, pal.danger, size = 14.dp, weight = 2.2f)
        Text(S.get(R.string.ed_text_2, ed.current + 1, ed.pages.size, status), fontSize = Type.caption, color = if (failed) pal.danger else pal.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PageBookmarkButton(ed: EditorState, iconSize: androidx.compose.ui.unit.Dp) {
    ed.pages.getOrNull(ed.current)?.let { cp ->
        IconBtn(Ico.BOOKMARK, S.get(R.string.ed_bookmark), { ed.toggleMark(cp) }, tint = if (cp.mark) pal.accent else pal.muted, size = iconSize, weight = if (cp.mark) 2.8f else 1.8f, state = onOff(cp.mark), on = cp.mark)
    }
}

@Composable
private fun ZoomMenuBox(ed: EditorState) {
    var zoomMenu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(Radius.small)).clickable(role = Role.Button) { zoomMenu = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${(ed.zoom / ed.fitZoom * 100).roundToInt()}%", fontSize = Type.body, color = pal.text, fontWeight = FontWeight.SemiBold)
        }
        Menu(zoomMenu, { zoomMenu = false }) {
            MenuItem(S.get(R.string.ed_fit_page_width), Ico.PAGES) {
                val target = ed.viewW * 0.98f / ed.contentW
                ed.zoomBy(target / ed.zoom, ed.viewW / 2f, ed.viewH / 2f)
            }
            MenuItem(S.get(R.string.ed_fit_whole_page_100), Ico.CHECK) {
                ed.zoomBy(ed.fitZoom / ed.zoom, ed.viewW / 2f, ed.viewH / 2f)
            }
            MenuItem("50%") { ed.zoomBy((ed.fitZoom * 0.5f) / ed.zoom, ed.viewW / 2f, ed.viewH / 2f) }
            MenuItem("100%") { ed.zoomBy((ed.fitZoom * 1.0f) / ed.zoom, ed.viewW / 2f, ed.viewH / 2f) }
            MenuItem("200%") { ed.zoomBy((ed.fitZoom * 2.0f) / ed.zoom, ed.viewW / 2f, ed.viewH / 2f) }
            MenuItem("500%") { ed.zoomBy((ed.fitZoom * 5.0f) / ed.zoom, ed.viewW / 2f, ed.viewH / 2f) }
            MenuItem("1000%") { ed.zoomBy((ed.fitZoom * 10.0f) / ed.zoom, ed.viewW / 2f, ed.viewH / 2f) }
            MenuItem("2000%") { ed.zoomBy((ed.fitZoom * 20.0f) / ed.zoom, ed.viewW / 2f, ed.viewH / 2f) }
        }
    }
}

// ---- 상단 바: 글자 크기(fontScale)·폭에 맞춰 단계적으로 줄인다 ----
// 단계 0 = 전부 표시, 1 = 버튼 글자 숨김(아이콘만), 2 = 읽기/설정/페이지/필기 숨기기를 ⋯로,
// 3 = 야간·북마크·이미지·손가락 필기도 ⋯로. 실행 취소·다시 실행·검색·제목은 항상 노출.
private fun barBtnW(chars: Int, level: Int, fs: Float) = if (level == 0) 46f + chars * 14f * 0.95f * fs else 48f
private fun zoomBoxW(fs: Float) = 16f + 44f * fs
private const val TITLE_MIN_DP = 120f

/** 한 줄(또는 세로 모드 두 줄 중 더 넓은 줄)에 필요한 폭 추정(dp). 실측이 아니라 글자 수 × fontScale 계산 */
internal fun topBarNeed(level: Int, fs: Float, readOnly: Boolean, portrait: Boolean): Float {
    val undoRedo = if (readOnly) 0f else 96f
    val imgFinger = if (readOnly || level > 2) 0f else barBtnW(3, level, fs) + barBtnW(6, level, fs)
    val hide = if (level <= 1) 48f else 0f
    val bmNight = if (level <= 2) 96f else 0f
    val pgSet = if (level <= 1) barBtnW(3, level, fs) + barBtnW(2, level, fs) else 0f
    val read = if (level <= 1) barBtnW(2, level, fs) else 0f
    val menu = if (level >= 2) 48f else 0f
    return if (!portrait) {
        8f + 48f + TITLE_MIN_DP + zoomBoxW(fs) + 48f + undoRedo + imgFinger + hide + bmNight + pgSet + read + menu
    } else {
        val row1 = 12f + 48f + TITLE_MIN_DP + read + zoomBoxW(fs) + menu
        val row2 = 12f + undoRedo + imgFinger + hide + bmNight + 48f + pgSet
        maxOf(row1, row2)
    }
}

internal fun topBarLevel(widthDp: Float, fs: Float, readOnly: Boolean, portrait: Boolean): Int {
    for (lv in 0..2) if (topBarNeed(lv, fs, readOnly, portrait) <= widthDp) return lv
    return 3
}

@Composable
private fun TopBarMore(ed: EditorState, level: Int, expanded: Boolean, onDismiss: () -> Unit, read: () -> Unit, pages: () -> Unit, settings: () -> Unit, image: () -> Unit) {
    Menu(expanded, onDismiss) {
        MenuItem(if (ed.readOnly) S.get(R.string.ed_edit_mode) else S.get(R.string.ed_read_mode), Ico.EDIT, onClick = read)
        MenuItem(S.get(R.string.ed_settings), Ico.SETTINGS, onClick = settings)
        MenuItem(S.get(R.string.ed_pages), Ico.PAGES, onClick = pages)
        MenuItem(if (ed.hideInks) S.get(R.string.ed_show_ink) else S.get(R.string.ed_hide_ink), if (ed.hideInks) Ico.EYE else Ico.EYE_OFF) { ed.hideInks = !ed.hideInks }
        if (level >= 3) {
            MenuItem(if (ed.nightMode) S.get(R.string.ed_turn_night_mode_off) else S.get(R.string.ed_turn_night_mode_on), Ico.MOON) { ed.nightMode = !ed.nightMode }
            ed.pages.getOrNull(ed.current)?.let { cp -> MenuItem(if (cp.mark) S.get(R.string.ed_remove_bookmark) else S.get(R.string.ed_bookmark), Ico.BOOKMARK) { ed.toggleMark(cp) } }
            if (!ed.readOnly) {
                MenuItem(S.get(R.string.ed_image), Ico.IMAGE, onClick = image)
                MenuItem(if (ed.fingerDraw) S.get(R.string.ed_turn_finger_drawing_off) else S.get(R.string.ed_turn_finger_drawing_on), Ico.HAND) { ed.fingerDraw = !ed.fingerDraw }
            }
        }
    }
}

@Composable
private fun TopBar(ed: EditorState, store: Store, meta: NoteMeta, compact: Boolean, onBack: () -> Unit, rename: () -> Unit, pages: () -> Unit, settings: () -> Unit, export: () -> Unit, image: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    val read = { ed.readOnly = !ed.readOnly; ed.clearSel() }
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val fs = LocalDensity.current.fontScale

    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val level = if (compact) 0 else topBarLevel(maxWidth.value, fs, ed.readOnly, isPortrait)
    val labels = level == 0
    val sz = if (isPortrait) 20.dp else 22.dp

    if (!compact && isPortrait) {
        // [태블릿 세로 모드 2줄 배치]
        Column(
            Modifier.fillMaxWidth().background(pal.bar)
        ) {
            // 1행: 뒤로가기 + 제목/페이지 정보 + 읽기/편집 모드 + 줌 배율 (+ 넘치면 ⋯)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBtn(Ico.BACK, S.get(R.string.lib_back), onBack, size = Dim.iconLarge, weight = 2f)

                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(Radius.small)).clickable(role = Role.Button, onClick = rename).padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(meta.title, fontWeight = FontWeight.SemiBold, fontSize = Type.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PageProgressLabel(ed, store)
                }

                if (level <= 1) BarButton(Ico.EDIT, if (ed.readOnly) S.get(R.string.ed_edit) else S.get(R.string.ed_read), on = ed.readOnly, showLabel = labels, onClick = read)
                ZoomMenuBox(ed)
                if (level >= 2) Box {
                    IconBtn(Ico.MORE, S.get(R.string.ed_more), { more = true }, size = Dim.iconLarge, weight = 2.6f)
                    TopBarMore(ed, level, more, { more = false }, read, pages, settings, image)
                }
            }

            // 가로 구분선
            Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line.copy(alpha = 0.5f)))

            // 2행: 도구바 액션들
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // 좌측: 편집 모드 전용 도구
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!ed.readOnly) {
                        IconBtn(Ico.UNDO, S.get(R.string.ed_undo), ed::undo, enabled = ed.canUndo, tint = if (ed.canUndo) pal.text else pal.disabled, size = Dim.icon)
                        IconBtn(Ico.REDO, S.get(R.string.ed_redo), ed::redo, enabled = ed.canRedo, tint = if (ed.canRedo) pal.text else pal.disabled, size = Dim.icon)
                        if (level <= 2) {
                            BarButton(Ico.IMAGE, S.get(R.string.ed_image), showLabel = labels, onClick = image)
                            BarButton(Ico.HAND, S.get(R.string.ed_finger_drawing), on = ed.fingerDraw, state = onOff(ed.fingerDraw), showLabel = labels) { ed.fingerDraw = !ed.fingerDraw }
                        }
                    }
                }

                // 우측: 공통 문서 도구
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (level <= 1) IconBtn(if (ed.hideInks) Ico.EYE_OFF else Ico.EYE, S.get(R.string.ed_hide_ink), { ed.hideInks = !ed.hideInks }, tint = if (ed.hideInks) pal.accent else pal.text, size = Dim.icon, state = onOff(ed.hideInks), on = ed.hideInks)
                    if (level <= 2) PageBookmarkButton(ed, 20.dp)
                    IconBtn(Ico.SEARCH, S.get(R.string.ed_search_in_document), { ed.searchOpen = !ed.searchOpen; if (!ed.searchOpen) ed.performSearch("") }, tint = if (ed.searchOpen) pal.accent else pal.text, size = Dim.icon, state = onOff(ed.searchOpen), on = ed.searchOpen)
                    if (level <= 2) IconBtn(Ico.MOON, S.get(R.string.ed_night_mode), { ed.nightMode = !ed.nightMode }, tint = if (ed.nightMode) pal.accent else pal.text, size = Dim.icon, state = onOff(ed.nightMode), on = ed.nightMode)
                    if (level <= 1) {
                        BarButton(Ico.PAGES, S.get(R.string.ed_pages), showLabel = labels, onClick = pages)
                        BarButton(Ico.SETTINGS, S.get(R.string.ed_settings), showLabel = labels, onClick = settings)
                    }
                }
            }
        }
    } else {
        // [가로 모드 1줄 배치 또는 모바일 배치]
        Row(
            Modifier.fillMaxWidth().background(pal.bar).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 1. 뒤로가기
            IconBtn(Ico.BACK, S.get(R.string.lib_back), onBack, size = Dim.iconLarge, weight = 2f)

            // 2. 노트 제목 및 페이지 정보
            Column(Modifier.weight(1f).clip(RoundedCornerShape(Radius.small)).clickable(role = Role.Button, onClick = rename).padding(6.dp, 4.dp)) {
                Text(meta.title, fontWeight = FontWeight.SemiBold, fontSize = Type.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                PageProgressLabel(ed, store)
            }

            if (!compact) {
                // 3. 편집 모드 전용 도구
                if (!ed.readOnly) {
                    IconBtn(Ico.UNDO, S.get(R.string.ed_undo), ed::undo, enabled = ed.canUndo, tint = if (ed.canUndo) pal.text else pal.disabled, size = Dim.iconLarge)
                    IconBtn(Ico.REDO, S.get(R.string.ed_redo), ed::redo, enabled = ed.canRedo, tint = if (ed.canRedo) pal.text else pal.disabled, size = Dim.iconLarge)
                    if (level <= 2) {
                        BarButton(Ico.IMAGE, S.get(R.string.ed_image), showLabel = labels, onClick = image)
                        BarButton(Ico.HAND, S.get(R.string.ed_finger_drawing), on = ed.fingerDraw, state = onOff(ed.fingerDraw), showLabel = labels) { ed.fingerDraw = !ed.fingerDraw }
                    }
                }

                // 4. 공통 문서 보기 도구
                if (level <= 1) IconBtn(if (ed.hideInks) Ico.EYE_OFF else Ico.EYE, S.get(R.string.ed_hide_ink), { ed.hideInks = !ed.hideInks }, tint = if (ed.hideInks) pal.accent else pal.text, size = Dim.iconLarge, state = onOff(ed.hideInks), on = ed.hideInks)
                if (level <= 2) PageBookmarkButton(ed, 22.dp)
                IconBtn(Ico.SEARCH, S.get(R.string.ed_search_in_document), { ed.searchOpen = !ed.searchOpen; if (!ed.searchOpen) ed.performSearch("") }, tint = if (ed.searchOpen) pal.accent else pal.text, size = Dim.iconLarge, state = onOff(ed.searchOpen), on = ed.searchOpen)
                if (level <= 2) IconBtn(Ico.MOON, S.get(R.string.ed_night_mode), { ed.nightMode = !ed.nightMode }, tint = if (ed.nightMode) pal.accent else pal.text, size = Dim.iconLarge, state = onOff(ed.nightMode), on = ed.nightMode)
                if (level <= 1) {
                    BarButton(Ico.PAGES, S.get(R.string.ed_pages), showLabel = labels, onClick = pages)
                    BarButton(Ico.SETTINGS, S.get(R.string.ed_settings), showLabel = labels, onClick = settings)
                    BarButton(Ico.EDIT, if (ed.readOnly) S.get(R.string.ed_edit) else S.get(R.string.ed_read), on = ed.readOnly, showLabel = labels, onClick = read)
                }
                ZoomMenuBox(ed)
                if (level >= 2) Box {
                    IconBtn(Ico.MORE, S.get(R.string.ed_more), { more = true }, size = Dim.iconLarge, weight = 2.6f)
                    TopBarMore(ed, level, more, { more = false }, read, pages, settings, image)
                }
            } else {
                // 휴대폰: 쓰는 동안 자주 누르는 실행 취소·다시 실행이 먼저. 검색·야간 모드는 ⋯ 안에도 있음
                if (!ed.readOnly) {
                    IconBtn(Ico.UNDO, S.get(R.string.ed_undo), ed::undo, enabled = ed.canUndo, tint = if (ed.canUndo) pal.text else pal.disabled, size = Dim.iconLarge)
                    IconBtn(Ico.REDO, S.get(R.string.ed_redo), ed::redo, enabled = ed.canRedo, tint = if (ed.canRedo) pal.text else pal.disabled, size = Dim.iconLarge)
                }
                if (ed.readOnly || ed.searchOpen) IconBtn(Ico.SEARCH, S.get(R.string.ed_search_in_document), { ed.searchOpen = !ed.searchOpen; if (!ed.searchOpen) ed.performSearch("") }, tint = if (ed.searchOpen) pal.accent else pal.text, size = Dim.iconLarge, state = onOff(ed.searchOpen), on = ed.searchOpen)
                if (ed.readOnly) IconBtn(Ico.MOON, S.get(R.string.ed_night_mode), { ed.nightMode = !ed.nightMode }, tint = if (ed.nightMode) pal.accent else pal.text, size = Dim.iconLarge, state = onOff(ed.nightMode), on = ed.nightMode)
                Box {
                    IconBtn(Ico.MORE, S.get(R.string.ed_more), { more = true }, size = Dim.iconLarge, weight = 2.6f)
                    Menu(more, { more = false }) {
                        MenuItem(if (ed.hideInks) S.get(R.string.ed_show_ink) else S.get(R.string.ed_hide_ink), if (ed.hideInks) Ico.EYE else Ico.EYE_OFF) { ed.hideInks = !ed.hideInks }
                        MenuItem(if (ed.nightMode) S.get(R.string.ed_turn_night_mode_off) else S.get(R.string.ed_turn_night_mode_on), Ico.MOON) { ed.nightMode = !ed.nightMode }
                        MenuItem(if (ed.searchOpen) S.get(R.string.ed_close_search) else S.get(R.string.ed_search_in_document), Ico.SEARCH) {
                            ed.searchOpen = !ed.searchOpen
                            if (!ed.searchOpen) ed.performSearch("")
                        }
                        MenuItem(S.get(R.string.ed_settings), Ico.SETTINGS, onClick = settings)
                        MenuItem(S.get(R.string.ed_pages), Ico.PAGES, onClick = pages)
                        if (!ed.readOnly) MenuItem(S.get(R.string.ed_image), Ico.IMAGE, onClick = image)
                        MenuItem(if (ed.readOnly) S.get(R.string.ed_edit_mode) else S.get(R.string.ed_read_mode), Ico.EDIT, onClick = read)
                        if (!ed.readOnly) {
                            MenuItem(if (ed.fingerDraw) S.get(R.string.ed_turn_finger_drawing_off) else S.get(R.string.ed_turn_finger_drawing_on), Ico.HAND) { ed.fingerDraw = !ed.fingerDraw }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun BarButton(icon: String, label: String, on: Boolean = false, state: String? = null, showLabel: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = Dim.touch).widthIn(min = if (showLabel) 0.dp else Dim.touch).clip(RoundedCornerShape(Radius.medium)).background(if (on) pal.accentSoft else Color.Transparent)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { if (!showLabel) contentDescription = label; if (state != null) stateDescription = state }
            .padding(horizontal = if (showLabel) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Box(Modifier.size(Dim.icon)) {
            LineIcon(icon, if (on) pal.accent else pal.text, size = Dim.icon)
            if (on) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(7.dp).background(pal.accent, CircleShape).border(1.dp, pal.bar, CircleShape)) // 색 말고 점으로도 켜짐 표시
        }
        if (showLabel) Text(label, fontSize = Type.body, color = if (on) pal.accent else pal.text, maxLines = 1)
    }
}

@Composable
private fun InNoteSearchBar(ed: EditorState) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focusRequester.requestFocus() }
    }
    Surface(
        color = pal.bar,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LineIcon(Ico.SEARCH, pal.muted, size = Dim.icon)
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(Radius.small))
                    .background(pal.bg)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (ed.searchQuery.isEmpty()) {
                    Text(S.get(R.string.ed_search_text_boxes_in), color = pal.muted, fontSize = Type.body)
                }
                BasicTextField(
                    value = ed.searchQuery,
                    onValueChange = { ed.performSearch(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = pal.text, fontSize = Type.body),
                    cursorBrush = SolidColor(pal.accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                )
            }

            if (ed.searchQuery.isNotEmpty()) {
                val resultText = if (ed.searchResults.isEmpty()) {
                    S.get(R.string.ed_no_results)
                } else {
                    "${ed.searchIndex + 1} / ${ed.searchResults.size}"
                }
                Text(
                    resultText,
                    fontSize = Type.body,
                    color = if (ed.searchResults.isEmpty()) pal.muted else pal.text,
                    fontWeight = FontWeight.Medium
                )

                IconBtn(Ico.UP, S.get(R.string.ed_previous_result), { ed.prevSearchResult() }, modifier = Modifier.size(32.dp), enabled = ed.searchResults.isNotEmpty(), tint = if (ed.searchResults.isNotEmpty()) pal.text else pal.disabled, size = Dim.iconMedium)
                IconBtn(Ico.DOWN, S.get(R.string.ed_next_result), { ed.nextSearchResult() }, modifier = Modifier.size(32.dp), enabled = ed.searchResults.isNotEmpty(), tint = if (ed.searchResults.isNotEmpty()) pal.text else pal.disabled, size = Dim.iconMedium)
            }

            IconBtn(Ico.CLOSE, S.get(R.string.ed_close_search), { ed.searchOpen = false; ed.performSearch("") }, modifier = Modifier.size(32.dp), size = Dim.iconMedium)
        }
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
            "pencil" -> {
                drawPath(svg("M18.5 16L20 6L21.5 16Z"), if (ink != Color.Unspecified) ink else Color(0xFF333333))
                shape("M13.5 38L18.5 16H21.5L26.5 38Z", Color(0xFFE8C39E))
                barrel(10.5f, 19f, 38f, 1.5f)
                drawRect(ink, Offset(10.5f, 48f), Size(19f, 8f))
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
            "tape" -> {
                barrel(6f, 28f, 20f, 6f)
                drawRoundRect(if (ink != Color.Unspecified) ink else Color(0xFFFDE68A), Offset(10f, 28f), Size(20f, 14f), CornerRadius(2f))
                drawRoundRect(line, Offset(10f, 28f), Size(20f, 14f), CornerRadius(2f), style = outline)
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
            .clickable(onClick = onClick, role = Role.Button).semantics { contentDescription = label },
    ) {
        Canvas(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (2.dp + lift).roundToPx()) }.size(if (kind == "hl") 34.dp else 28.dp, 78.dp)) {
            toolGlyph(kind, ink, body, line, accent)
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(20.dp, 3.dp).background(accent, RoundedCornerShape(2.dp)))
    }
}

// --- 펜 굵기 슬라이더 지수형 비선형 매핑 ---
// 0.0 -> 0.1, 0.4 (40%) -> 5.0, 0.7 (70%) -> 15.0, 1.0 (100%) -> 40.0
// 5 이하: 0.1씩, 5~15: 0.2씩, 15 이상: 0.5씩
fun sliderToPenSize(t: Float): Float {
    val clamped = t.coerceIn(0f, 1f)
    val raw = when {
        clamped <= 0.4f -> 0.1f + (clamped / 0.4f) * (5.0f - 0.1f)
        clamped <= 0.7f -> 5.0f + ((clamped - 0.4f) / 0.3f) * (15.0f - 5.0f)
        else -> 15.0f + ((clamped - 0.7f) / 0.3f) * (40.0f - 15.0f)
    }
    return when {
        raw <= 5.05f -> (raw * 10f).roundToInt() / 10f
        raw <= 15.05f -> (raw * 5f).roundToInt() / 5f
        else -> (raw * 2f).roundToInt() / 2f
    }.coerceIn(0.1f, 40f)
}

fun penSizeToSlider(size: Float): Float {
    val s = size.coerceIn(0.1f, 40f)
    return when {
        s <= 5.0f -> ((s - 0.1f) / (5.0f - 0.1f)) * 0.4f
        s <= 15.0f -> 0.4f + ((s - 5.0f) / (15.0f - 5.0f)) * 0.3f
        else -> 0.7f + ((s - 15.0f) / (40.0f - 15.0f)) * 0.3f
    }.coerceIn(0f, 1f)
}

@Composable
private fun ToolPalette(
    ed: EditorState,
    store: Store,
    dockMode: DockMode,
    compact: Boolean,
    collapseProgress: () -> Float,
    isSnapping: () -> Boolean,
    viewportCoords: LayoutCoordinates?,
    dragTilt: () -> Float,
    dragSwayX: () -> Float,
    dragSwayY: () -> Float,
    maxBarWidthPx: Float,
    maxBarHeightPx: Float,
    onExpandedSize: (IntSize) -> Unit,
    modifier: Modifier,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset, Float, Float) -> Unit,
    onDragEnd: (Float, Float) -> Unit,
    onDockChange: (DockMode) -> Unit,
    toggleSettings: () -> Unit
) {
    val grip = pal.muted
    val surfaceColor = pal.surface
    val accentColor = pal.accent
    val lineColor = pal.line
    var showDockMenu by remember { mutableStateOf(false) }
    val isVertical = dockMode == DockMode.LEFT || dockMode == DockMode.RIGHT
    val isHorizontalEdge = dockMode == DockMode.TOP || dockMode == DockMode.BOTTOM ||
        dockMode == DockMode.TOP_LEFT || dockMode == DockMode.TOP_RIGHT ||
        dockMode == DockMode.BOTTOM_LEFT || dockMode == DockMode.BOTTOM_RIGHT

    @Composable fun EraserAndLasso() {
        ToolGlyph("eraser", Color.Unspecified, ed.tool == Tool.Eraser, S.get(R.string.ed_eraser)) { if (ed.tool == Tool.Eraser) toggleSettings() else ed.tool = Tool.Eraser }
        ToolGlyph("lasso", Color.Unspecified, ed.tool == Tool.Lasso, S.get(R.string.ed_lasso_select)) { ed.tool = Tool.Lasso }
    }

    val density = LocalDensity.current
    val bubblePx = with(density) { 56.dp.roundToPx() }

    var gripCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestVp by rememberUpdatedState(viewportCoords)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragMove by rememberUpdatedState(onDragMove)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    fun toVp(local: Offset): Offset? {
        val vp = latestVp ?: return null
        val gc = gripCoords ?: return null
        if (!vp.isAttached || !gc.isAttached) return null
        return vp.localPositionOf(gc, local)
    }

    val gripDragModifier = Modifier
        .onGloballyPositioned { gripCoords = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val downVp = toVp(down.position) ?: return@awaitEachGesture
                var lastPos = downVp
                var lastTime = down.uptimeMillis
                var velX = 0f
                var velY = 0f
                latestOnDragStart(downVp)
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) {
                            change.consume()
                            val stale = (change.uptimeMillis - lastTime) > 75L
                            latestOnDragEnd(if (stale) 0f else velX, if (stale) 0f else velY)
                            break
                        }
                        change.consume()
                        val curVp = toVp(change.position) ?: continue
                        val now = change.uptimeMillis
                        val dt = (now - lastTime).coerceAtLeast(1L) / 1000f
                        if (curVp != lastPos) {
                            val instVx = ((curVp.x - lastPos.x) / dt).coerceIn(-3000f, 3000f)
                            val instVy = ((curVp.y - lastPos.y) / dt).coerceIn(-3000f, 3000f)
                            val a = (dt * 22f).coerceIn(0.18f, 0.72f)
                            velX = velX * (1f - a) + instVx * a
                            velY = velY * (1f - a) + instVy * a
                            lastPos = curVp
                            lastTime = now
                            latestOnDragMove(curVp, velX, velY)
                        } else if (now - lastTime > 60L && (abs(velX) > 5f || abs(velY) > 5f)) {
                            velX *= 0.5f
                            velY *= 0.5f
                            latestOnDragMove(curVp, velX, velY)
                        }
                    }
                } catch (_: Exception) {
                    latestOnDragEnd(0f, 0f)
                }
            }
        }

    Layout(
        modifier = modifier
            .graphicsLayer {
                val p = collapseProgress().coerceIn(0f, 1f)
                shape = RoundedCornerShape(lerpDp(16.dp, 28.dp, p))
                clip = true
                shadowElevation = lerpDp(8.dp, 14.dp, p).toPx()
            }
            .background(surfaceColor)
            .drawWithContent {
                drawContent()
                val p = collapseProgress().coerceIn(0f, 1f)
                val snapping = isSnapping() && p > 0.3f
                val strokeW = (if (snapping) 2.dp else 1.dp).toPx()
                val half = strokeW / 2f
                val r = lerpDp(16.dp, 28.dp, p).toPx()
                drawRoundRect(
                    color = if (snapping) accentColor else lineColor,
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokeW, size.height - strokeW),
                    cornerRadius = CornerRadius(r, r),
                    style = DrawStroke(strokeW)
                )
            },
        content = {
            // Child 0: 전체 도구 막대 (손잡이 노드는 무변형 유지, 도구 내용만 페이드·축소)
            Box(Modifier.onSizeChanged { onExpandedSize(it) }) {
                if (isVertical) {
                    Column(
                        Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(
                            Modifier.size(36.dp, 16.dp)
                                .graphicsLayer {
                                    val p = collapseProgress().coerceIn(0f, 1f)
                                    alpha = (1f - p / 0.48f).coerceIn(0f, 1f)
                                }
                                .semantics { contentDescription = S.get(R.string.ed_move_toolbar) }
                                .then(gripDragModifier)
                        ) {
                            for (col in 0..2) for (row in 0..1) {
                                drawCircle(grip, 2.dp.toPx(), Offset(size.width / 2 + (col - 1) * 7.dp.toPx(), size.height / 2 + (row - 0.5f) * 6.dp.toPx()))
                            }
                        }
                        Column(
                            Modifier
                                .verticalScroll(rememberScrollState())
                                .graphicsLayer {
                                    val p = collapseProgress().coerceIn(0f, 1f)
                                    val a = (1f - p / 0.48f).coerceIn(0f, 1f)
                                    val s = 1f - 0.14f * (p / 0.48f).coerceIn(0f, 1f)
                                    alpha = a
                                    scaleX = s
                                    scaleY = s
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ed.pens.forEachIndexed { i, pen ->
                                ToolGlyph(pen.family, Color(pen.color), ed.tool == Tool.P(i), pen.name) {
                                    if (ed.tool == Tool.P(i)) toggleSettings() else ed.tool = Tool.P(i)
                                }
                            }
                            Box(Modifier.padding(vertical = 4.dp).width(24.dp).height(1.dp).background(pal.line))
                            ToolGlyph("eraser", Color.Unspecified, ed.tool == Tool.Eraser, S.get(R.string.ed_eraser)) { if (ed.tool == Tool.Eraser) toggleSettings() else ed.tool = Tool.Eraser }
                            ToolGlyph("lasso", Color.Unspecified, ed.tool == Tool.Lasso, S.get(R.string.ed_lasso_select)) { ed.tool = Tool.Lasso }
                            ToolGlyph("text", Color.Unspecified, ed.tool == Tool.Text, S.get(R.string.ed_text_box)) {
                                if (ed.tool == Tool.Text) toggleSettings() else ed.tool = Tool.Text
                            }
                            Box(Modifier.padding(vertical = 4.dp).width(24.dp).height(1.dp).background(pal.line))
                            IconBtn(Ico.RULER, S.get(R.string.ed_ruler), { ed.showRuler = !ed.showRuler }, modifier = Modifier.size(36.dp), tint = if (ed.showRuler) pal.accent else pal.text, state = onOff(ed.showRuler), on = ed.showRuler)
                            Box(
                                Modifier.padding(top = 2.dp).size(32.dp).clip(RoundedCornerShape(Radius.small)).border(1.dp, pal.line, RoundedCornerShape(Radius.small))
                                    .clickable(role = Role.Button) {
                                        val base = (ed.tool as? Tool.P)?.let { ed.pens.getOrNull(it.i) } ?: ed.pens[0]
                                        ed.pens += base.copy(name = S.get(R.string.ed_custom, ed.pens.size + 1))
                                        ed.tool = Tool.P(ed.pens.lastIndex)
                                        toggleSettings()
                                    }
                                    .semantics { contentDescription = S.get(R.string.ed_add_custom_pen) },
                                contentAlignment = Alignment.Center,
                            ) { LineIcon(Ico.PLUS, pal.muted, size = Dim.iconSmall) }
                            Box(Modifier.padding(vertical = 4.dp).width(24.dp).height(1.dp).background(pal.line))
                            Box {
                                IconBtn(Ico.DOCK, S.get(R.string.ed_toolbar_position), { showDockMenu = true }, modifier = Modifier.size(32.dp), tint = pal.muted, size = Dim.iconMedium)
                                DockMenu(expanded = showDockMenu, onDismiss = { showDockMenu = false }, current = dockMode, onSelect = onDockChange)
                            }
                        }
                    }
                } else {
                    Row(
                        Modifier.padding(start = 4.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(
                            Modifier.size(24.dp, 50.dp)
                                .graphicsLayer {
                                    val p = collapseProgress().coerceIn(0f, 1f)
                                    alpha = (1f - p / 0.48f).coerceIn(0f, 1f)
                                }
                                .semantics { contentDescription = S.get(R.string.ed_move_toolbar) }
                                .then(gripDragModifier)
                        ) {
                            for (r in 0..2) for (col in 0..1) {
                                drawCircle(grip, 2.dp.toPx(), Offset(size.width / 2 + (col - 0.5f) * 7.dp.toPx(), size.height / 2 + (r - 1) * 7.dp.toPx()))
                            }
                        }
                        Row(
                            Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState())
                                .graphicsLayer {
                                    val p = collapseProgress().coerceIn(0f, 1f)
                                    val a = (1f - p / 0.48f).coerceIn(0f, 1f)
                                    val s = 1f - 0.14f * (p / 0.48f).coerceIn(0f, 1f)
                                    alpha = a
                                    scaleX = s
                                    scaleY = s
                                },
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ed.pens.forEachIndexed { i, pen ->
                                ToolGlyph(pen.family, Color(pen.color), ed.tool == Tool.P(i), pen.name) {
                                    if (ed.tool == Tool.P(i)) toggleSettings() else ed.tool = Tool.P(i)
                                }
                            }
                            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(32.dp).background(pal.line))
                            if (!compact) EraserAndLasso()
                            ToolGlyph("text", Color.Unspecified, ed.tool == Tool.Text, S.get(R.string.ed_text_box)) {
                                if (ed.tool == Tool.Text) toggleSettings() else ed.tool = Tool.Text
                            }
                            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(32.dp).background(pal.line))
                            IconBtn(Ico.RULER, S.get(R.string.ed_ruler), { ed.showRuler = !ed.showRuler }, modifier = Modifier.size(40.dp), tint = if (ed.showRuler) pal.accent else pal.text, size = Dim.iconLarge, state = onOff(ed.showRuler), on = ed.showRuler)
                            Box(
                                Modifier.padding(start = 6.dp).size(36.dp).clip(RoundedCornerShape(Radius.medium)).border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
                                    .clickable(role = Role.Button) {
                                        val base = (ed.tool as? Tool.P)?.let { ed.pens.getOrNull(it.i) } ?: ed.pens[0]
                                        ed.pens += base.copy(name = S.get(R.string.ed_custom, ed.pens.size + 1))
                                        ed.tool = Tool.P(ed.pens.lastIndex)
                                        toggleSettings()
                                    }
                                    .semantics { contentDescription = S.get(R.string.ed_add_custom_pen) },
                                contentAlignment = Alignment.Center,
                            ) { LineIcon(Ico.PLUS, pal.muted, size = Dim.iconMedium) }

                            if (isHorizontalEdge) {
                                Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(32.dp).background(pal.line))
                                QuickColorPicker(ed, store)
                            }

                            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(32.dp).background(pal.line))
                            Box {
                                IconBtn(Ico.DOCK, S.get(R.string.ed_toolbar_position), { showDockMenu = true }, modifier = Modifier.size(36.dp), tint = pal.muted)
                                DockMenu(expanded = showDockMenu, onDismiss = { showDockMenu = false }, current = dockMode, onSelect = onDockChange)
                            }
                        }
                        // 휴대폰: 막대가 화면보다 길어 스크롤되므로, 자주 쓰는 지우개·올가미는 늘 보이게 오른쪽에 고정
                        if (compact) Row(
                            Modifier.graphicsLayer { alpha = (1f - collapseProgress().coerceIn(0f, 1f) / 0.48f).coerceIn(0f, 1f) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(32.dp).background(pal.line))
                            EraserAndLasso()
                        }
                    }
                }
            }

            // Child 1: 드래그 시 하나로 줄어든 원형 버블
            Box(
                Modifier.graphicsLayer {
                    val p = collapseProgress().coerceIn(0f, 1f)
                    val ba = ((p - 0.30f) / 0.50f).coerceIn(0f, 1f)
                    val bs = 0.68f + 0.32f * ba
                    alpha = ba
                    scaleX = bs
                    scaleY = bs
                }
            ) {
                ToolBubbleContent(ed, isSnapping, dragTilt, dragSwayX, dragSwayY)
            }
        }
    ) { measurables, constraints ->
        val maxW = if (maxBarWidthPx > 0f) maxBarWidthPx.roundToInt() else constraints.maxWidth
        val maxH = if (maxBarHeightPx > 0f) maxBarHeightPx.roundToInt() else constraints.maxHeight
        val barPlaceable = measurables[0].measure(
            Constraints(minWidth = 0, maxWidth = maxW, minHeight = 0, maxHeight = maxH)
        )
        val bubblePlaceable = measurables[1].measure(
            Constraints.fixed(bubblePx, bubblePx)
        )
        val p = collapseProgress().coerceIn(0f, 1f)
        val expW = barPlaceable.width
        val expH = barPlaceable.height
        val curW = (expW + (bubblePx - expW) * p).roundToInt().coerceAtLeast(1)
        val curH = (expH + (bubblePx - expH) * p).roundToInt().coerceAtLeast(1)
        layout(curW, curH) {
            // 항상 배치하여 드래그 중 포인터 캡처가 끊기지 않도록 함
            barPlaceable.placeRelative((curW - expW) / 2, (curH - expH) / 2)
            bubblePlaceable.placeRelative((curW - bubblePx) / 2, (curH - bubblePx) / 2)
        }
    }
}

@Composable
private fun ToolBubbleContent(
    ed: EditorState,
    isSnapping: () -> Boolean,
    dragTilt: () -> Float,
    dragSwayX: () -> Float,
    dragSwayY: () -> Float
) {
    val body = if (pal.dark) Color(0xFF3A3D44) else Color.White
    val line = if (pal.dark) Color(0xFFECECEE) else Color(0xFF2A2A2E)
    val accent = pal.accent
    val surfaceColor = pal.surface
    val accentSoftColor = pal.accentSoft
    val sel = ed.tool
    val (kind, ink) = when (sel) {
        is Tool.P -> {
            val pen = ed.pens.getOrNull(sel.i)
            (pen?.family ?: "marker") to Color(pen?.color ?: 0xFF1C1C1E.toInt())
        }
        Tool.Eraser -> "eraser" to Color.Unspecified
        Tool.Lasso -> "lasso" to Color.Unspecified
        Tool.Text -> "text" to Color.Unspecified
    }
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                drawCircle(if (isSnapping()) accentSoftColor else surfaceColor)
                drawContent()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .graphicsLayer {
                    rotationZ = dragTilt()
                    translationX = dragSwayX().dp.toPx()
                    translationY = dragSwayY().dp.toPx()
                },
            contentAlignment = Alignment.TopCenter
        ) {
            val yOff = if (kind == "eraser" || kind == "text" || kind == "lasso") (-6).dp else 2.dp
            Canvas(Modifier.offset(y = yOff).size(if (kind == "hl") 34.dp else 28.dp, 78.dp)) {
                toolGlyph(kind, ink, body, line, accent)
            }
        }
    }
}

@Composable
private fun QuickColorPicker(ed: EditorState, store: Store) {
    val curPenIdx = (ed.tool as? Tool.P)?.i ?: 0
    val curPen = ed.pens.getOrNull(curPenIdx)
    val curColor = curPen?.color

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Swatches.forEach { colorInt ->
            val isSelected = curColor != null && (curColor and 0xFFFFFF) == (colorInt and 0xFFFFFF)
            // 눈에 보이는 원은 24dp 그대로, 눌리는 영역은 세로 48dp (가로는 한 줄에 10개라 간격만큼)
            Box(
                Modifier.height(Dim.touch).width(24.dp)
                    .clickable(role = Role.Button) {
                        if (curPenIdx in ed.pens.indices) {
                            val pen = ed.pens[curPenIdx]
                            ed.pens[curPenIdx] = pen.copy(color = (pen.color and 0xFF000000.toInt()) or (colorInt and 0xFFFFFF)) // 투명도는 그대로 (형광펜이 글씨를 덮지 않게)
                            if (ed.tool !is Tool.P) ed.tool = Tool.P(curPenIdx)
                            store.saveIndex()
                        }
                    }
                    .semantics { contentDescription = S.get(R.string.ed_pen_color_06x).format(colorInt and 0xFFFFFF); stateDescription = if (isSelected) S.get(R.string.ed_selected) else S.get(R.string.ed_not_selected) }
                    .wrapContentSize()
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(colorInt))
                    .border(
                        if (isSelected) 2.5.dp else 1.dp,
                        if (isSelected) pal.accent else (if (colorInt == 0xFFFFFFFF.toInt()) pal.line else Color.Transparent),
                        CircleShape
                    )
            )
        }
    }
}

@Composable
private fun DockMenu(expanded: Boolean, onDismiss: () -> Unit, current: DockMode, onSelect: (DockMode) -> Unit) {
    val items = listOf(
        DockMode.TOP to S.get(R.string.ed_dock_top_center),
        DockMode.BOTTOM to S.get(R.string.ed_dock_bottom_center),
        DockMode.LEFT to S.get(R.string.ed_dock_left_vertical),
        DockMode.RIGHT to S.get(R.string.ed_dock_right_vertical),
        DockMode.TOP_LEFT to S.get(R.string.ed_top_left_corner),
        DockMode.TOP_RIGHT to S.get(R.string.ed_top_right_corner),
        DockMode.BOTTOM_LEFT to S.get(R.string.ed_bottom_left_corner),
        DockMode.BOTTOM_RIGHT to S.get(R.string.ed_bottom_right_corner),
        DockMode.FLOAT to S.get(R.string.ed_free_floating),
    )
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        items.forEach { (mode, label) ->
            DropdownMenuItem(
                text = { Text(if (current == mode) "✓ $label" else label) },
                onClick = { onDismiss(); onSelect(mode) }
            )
        }
    }
}

@Composable
private fun ImageCropDialog(
    im: PageImage,
    onDismiss: () -> Unit,
    onCropApplied: (newFile: String, newX: Float, newY: Float, newW: Float, newH: Float) -> Unit
) {
    var bmp by remember { mutableStateOf(Pics.get(im.file)) }
    if (bmp == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var cropL by remember { mutableFloatStateOf(0f) }
    var cropT by remember { mutableFloatStateOf(0f) }
    var cropR by remember { mutableFloatStateOf(1f) }
    var cropB by remember { mutableFloatStateOf(1f) }
    var quarterTurns by remember { mutableIntStateOf(0) } // 대화상자에서 돌린 횟수. 홀수면 가로·세로가 바뀜

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Color(0xE6000000))
                .safeDrawingPadding()
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(S.get(R.string.lib_cancel), color = Color.White.copy(alpha = 0.85f), fontSize = Type.bodyLarge)
                    }
                    Text(S.get(R.string.ed_crop_image), color = Color.White, fontSize = Type.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconBtn(Ico.ROTATE, S.get(R.string.ed_rotate_90), {
                            val curr = bmp ?: return@IconBtn
                            val m = Matrix().apply { postRotate(90f) }
                            bmp = Bitmap.createBitmap(curr, 0, 0, curr.width, curr.height, m, true)
                            quarterTurns++
                            cropL = 0f; cropT = 0f; cropR = 1f; cropB = 1f
                        }, tint = Color.White, size = Dim.iconLarge)
                        TextButton(onClick = { cropL = 0f; cropT = 0f; cropR = 1f; cropB = 1f }) {
                            Text(S.get(R.string.ed_reset), color = Color.White.copy(alpha = 0.85f), fontSize = Type.body)
                        }
                        Button(
                            onClick = {
                                val currentBmp = bmp ?: return@Button
                                val bx = (cropL * currentBmp.width).roundToInt().coerceIn(0, currentBmp.width - 1)
                                val by = (cropT * currentBmp.height).roundToInt().coerceIn(0, currentBmp.height - 1)
                                val bw = ((cropR - cropL) * currentBmp.width).roundToInt().coerceIn(1, currentBmp.width - bx)
                                val bh = ((cropB - cropT) * currentBmp.height).roundToInt().coerceIn(1, currentBmp.height - by)

                                val cropped = Bitmap.createBitmap(currentBmp, bx, by, bw, bh)
                                val isPng = cropped.hasAlpha()
                                val newFile = uid() + if (isPng) ".png" else ".jpg"
                                File(Pics.dir, newFile).outputStream().use {
                                    cropped.compress(if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
                                }
                                Pics.put(newFile, cropped)

                                // 돌렸다면 그림의 가로·세로가 바뀐 상태: 중심은 두고 크기를 맞바꿔야 찌그러지지 않음
                                val turned = quarterTurns % 2 == 1
                                val baseW = if (turned) im.h else im.w
                                val baseH = if (turned) im.w else im.h
                                val baseX = im.x + im.w / 2f - baseW / 2f
                                val baseY = im.y + im.h / 2f - baseH / 2f
                                val newW = baseW * (cropR - cropL)
                                val newH = baseH * (cropB - cropT)
                                val newX = baseX + baseW * cropL
                                val newY = baseY + baseH * cropT
                                onCropApplied(newFile, newX, newY, newW, newH)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = pal.accent)
                        ) {
                            Text(S.get(R.string.ed_done), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val currentBmp = bmp ?: return@BoxWithConstraints
                    val imgAspect = currentBmp.width.toFloat() / currentBmp.height.toFloat()
                    val containerAspect = maxWidth.value / maxHeight.value

                    val (dispW, dispH) = if (imgAspect > containerAspect) {
                        maxWidth to (maxWidth / imgAspect)
                    } else {
                        (maxHeight * imgAspect) to maxHeight
                    }

                    Box(Modifier.size(dispW, dispH)) {
                        Image(
                            bitmap = currentBmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )

                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val cl = cropL * w
                            val ct = cropT * h
                            val cr = cropR * w
                            val cb = cropB * h

                            val scrim = Color(0x99000000)
                            drawRect(scrim, Offset.Zero, Size(w, ct))
                            drawRect(scrim, Offset(0f, cb), Size(w, h - cb))
                            drawRect(scrim, Offset(0f, ct), Size(cl, cb - ct))
                            drawRect(scrim, Offset(cr, ct), Size(w - cr, cb - ct))

                            drawRect(Color.White, Offset(cl, ct), Size(cr - cl, cb - ct), style = DrawStroke(2.dp.toPx()))

                            val gridPaint = Color.White.copy(alpha = 0.35f)
                            val gw = cr - cl
                            val gh = cb - ct
                            drawLine(gridPaint, Offset(cl + gw / 3f, ct), Offset(cl + gw / 3f, cb), 1.dp.toPx())
                            drawLine(gridPaint, Offset(cl + gw * 2f / 3f, ct), Offset(cl + gw * 2f / 3f, cb), 1.dp.toPx())
                            drawLine(gridPaint, Offset(cl, ct + gh / 3f), Offset(cr, ct + gh / 3f), 1.dp.toPx())
                            drawLine(gridPaint, Offset(cl, ct + gh * 2f / 3f), Offset(cr, ct + gh * 2f / 3f), 1.dp.toPx())

                            val cornerLen = 16.dp.toPx()
                            val cornerStroke = 3.5.dp.toPx()
                            val cornerColor = Color.White
                            drawLine(cornerColor, Offset(cl, ct), Offset(cl + cornerLen, ct), cornerStroke)
                            drawLine(cornerColor, Offset(cl, ct), Offset(cl, ct + cornerLen), cornerStroke)
                            drawLine(cornerColor, Offset(cr - cornerLen, ct), Offset(cr, ct), cornerStroke)
                            drawLine(cornerColor, Offset(cr, ct), Offset(cr, ct + cornerLen), cornerStroke)
                            drawLine(cornerColor, Offset(cl, cb - cornerLen), Offset(cl, cb), cornerStroke)
                            drawLine(cornerColor, Offset(cl, cb), Offset(cl + cornerLen, cb), cornerStroke)
                            drawLine(cornerColor, Offset(cr - cornerLen, cb), Offset(cr, cb), cornerStroke)
                            drawLine(cornerColor, Offset(cr, cb - cornerLen), Offset(cr, cb), cornerStroke)
                        }

                        Box(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                var activeHandle = 0
                                val hitR = 48.dp.toPx()
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        val cl = cropL * size.width
                                        val ct = cropT * size.height
                                        val cr = cropR * size.width
                                        val cb = cropB * size.height

                                        activeHandle = when {
                                            hypot(pos.x - cl, pos.y - ct) < hitR -> 1
                                            hypot(pos.x - cr, pos.y - ct) < hitR -> 2
                                            hypot(pos.x - cl, pos.y - cb) < hitR -> 3
                                            hypot(pos.x - cr, pos.y - cb) < hitR -> 4
                                            abs(pos.y - ct) < hitR && pos.x in cl..cr -> 5
                                            abs(pos.y - cb) < hitR && pos.x in cl..cr -> 6
                                            abs(pos.x - cl) < hitR && pos.y in ct..cb -> 7
                                            abs(pos.x - cr) < hitR && pos.y in ct..cb -> 8
                                            pos.x in cl..cr && pos.y in ct..cb -> 9
                                            else -> 0
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val dx = dragAmount.x / size.width
                                        val dy = dragAmount.y / size.height
                                        val minSpan = 0.05f

                                        when (activeHandle) {
                                            1 -> {
                                                cropL = (cropL + dx).coerceIn(0f, cropR - minSpan)
                                                cropT = (cropT + dy).coerceIn(0f, cropB - minSpan)
                                            }
                                            2 -> {
                                                cropR = (cropR + dx).coerceIn(cropL + minSpan, 1f)
                                                cropT = (cropT + dy).coerceIn(0f, cropB - minSpan)
                                            }
                                            3 -> {
                                                cropL = (cropL + dx).coerceIn(0f, cropR - minSpan)
                                                cropB = (cropB + dy).coerceIn(cropT + minSpan, 1f)
                                            }
                                            4 -> {
                                                cropR = (cropR + dx).coerceIn(cropL + minSpan, 1f)
                                                cropB = (cropB + dy).coerceIn(cropT + minSpan, 1f)
                                            }
                                            5 -> {
                                                cropT = (cropT + dy).coerceIn(0f, cropB - minSpan)
                                            }
                                            6 -> {
                                                cropB = (cropB + dy).coerceIn(cropT + minSpan, 1f)
                                            }
                                            7 -> {
                                                cropL = (cropL + dx).coerceIn(0f, cropR - minSpan)
                                            }
                                            8 -> {
                                                cropR = (cropR + dx).coerceIn(cropL + minSpan, 1f)
                                            }
                                            9 -> {
                                                val spanX = cropR - cropL
                                                val spanY = cropB - cropT
                                                val newL = (cropL + dx).coerceIn(0f, 1f - spanX)
                                                val newT = (cropT + dy).coerceIn(0f, 1f - spanY)
                                                cropL = newL; cropR = newL + spanX
                                                cropT = newT; cropB = newT + spanY
                                            }
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PenSettings(ed: EditorState, i: Int, modifier: Modifier, maxH: Dp, wide: Boolean, close: () -> Unit) {
    val pen = ed.pens[i]
    fun set(p: Pen) { ed.pens[i] = p }
    val alpha = (pen.color ushr 24) / 255f

    @Composable fun typeRow() = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("marker" to S.get(R.string.ed_ballpoint), "pencil" to S.get(R.string.ed_pencil), "pen" to S.get(R.string.ed_brush), "hl" to S.get(R.string.ed_highlighter)).forEach { (f, label) ->
            val on = pen.family == f
            Box(
                Modifier.weight(label.length.coerceAtLeast(6).toFloat()).heightIn(min = Dim.touch - 8.dp) /* 영어처럼 이름이 길면 그만큼 넓게 */.clip(RoundedCornerShape(Radius.small))
                    .background(if (on) pal.accentSoft else pal.bg)
                    .border(1.dp, if (on) pal.accent else pal.line, RoundedCornerShape(Radius.small))
                    .clickable(role = Role.Button) { set(pen.copy(family = f, under = f == "hl")) },
                contentAlignment = Alignment.Center
            ) { Text(label, maxLines = 1, softWrap = false, fontSize = Type.body, color = if (on) pal.accent else pal.text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
        }
    }
    @Composable fun swatchRow() = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Swatches.forEach { c ->
                val same = (c and 0xFFFFFF) == (pen.color and 0xFFFFFF)
                Box(
                    Modifier.height(Dim.touch).width(24.dp)
                        .clickable(role = Role.Button) { set(pen.copy(color = (pen.color and 0xFF000000.toInt()) or (c and 0xFFFFFF))) }
                        .semantics { contentDescription = if ((c and 0xFFFFFF) == 0xFFFFFF) S.get(R.string.ed_pen_color_white_looks) else S.get(R.string.ed_pen_color_06x).format(c and 0xFFFFFF); stateDescription = if (same) S.get(R.string.ed_selected) else S.get(R.string.ed_not_selected) }
                        .wrapContentSize()
                        .size(24.dp).background(Color(c), CircleShape)
                        .border(if (same) 3.dp else 1.dp, if (same) pal.accent else if ((c and 0xFFFFFF) == 0xFFFFFF) pal.muted else pal.line, CircleShape)
                )
            }
        }
        if (ed.nightMode) Text(S.get(R.string.ed_in_night_mode_white), fontSize = Type.caption, color = pal.muted)
    }
    @Composable fun thicknessBlock() = Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(S.get(R.string.ed_thickness), Modifier.weight(1f), fontSize = Type.body)
            Text("%.1f pt".format(pen.size), fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = pal.accent)
        }
        Slider(
            value = penSizeToSlider(pen.size),
            onValueChange = { set(pen.copy(size = sliderToPenSize(it))) },
            valueRange = 0f..1f,
        )
    }
    @Composable fun smoothBlock() = Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(S.get(R.string.ed_stabilizer), Modifier.weight(1f), fontSize = Type.body)
            val smoothLabel = when {
                pen.smoothing <= 0.02f -> S.get(R.string.ed_off)
                pen.smoothing < 0.35f -> S.get(R.string.ed_light, (pen.smoothing * 100).roundToInt())
                pen.smoothing < 0.7f -> S.get(R.string.ed_medium, (pen.smoothing * 100).roundToInt())
                else -> S.get(R.string.ed_strong, (pen.smoothing * 100).roundToInt())
            }
            Text(smoothLabel, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = if (pen.smoothing > 0.02f) pal.accent else pal.muted)
        }
        Slider(
            value = pen.smoothing,
            onValueChange = { set(pen.copy(smoothing = (it * 20).roundToInt() / 20f)) },
            valueRange = 0f..1f,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0f to S.get(R.string.ed_off_2), 0.25f to S.get(R.string.ed_light_2), 0.5f to S.get(R.string.ed_medium_2), 0.85f to S.get(R.string.ed_strong_2)).forEach { (v, lbl) ->
                val sel = v == when { // 위의 글자 표시와 같은 구간
                    pen.smoothing <= 0.02f -> 0f
                    pen.smoothing < 0.35f -> 0.25f
                    pen.smoothing < 0.7f -> 0.5f
                    else -> 0.85f
                }
                SelectChip(sel, { set(pen.copy(smoothing = v)) }, lbl, Modifier.weight(1f), small = true)
            }
        }
    }
    @Composable fun opacityBlock() = Column {
        Row { Text(S.get(R.string.ed_opacity), Modifier.weight(1f), fontSize = Type.body); Text("${(alpha * 100).roundToInt()}%", fontSize = Type.body, color = pal.muted) }
        Slider(alpha, { set(pen.copy(color = ((it * 255).roundToInt() shl 24) or (pen.color and 0xFFFFFF))) }, valueRange = 0.05f..1f)
    }
    @Composable fun underRow() = Row(verticalAlignment = Alignment.CenterVertically) {
        Text(S.get(R.string.ed_paint_under_writing), Modifier.weight(1f), fontSize = Type.body)
        Switch(pen.under, { set(pen.copy(under = it)) })
    }
    @Composable fun deleteBtn() {
        if (ed.pens.size > 1) TextButton(onClick = { ed.pens.removeAt(i); ed.tool = Tool.P(0); close() }) { Text(S.get(R.string.ed_delete_this_pen), color = pal.danger) }
    }

    // 위·아래 도구바에서는 2단(왼쪽: 모양, 오른쪽: 수치)으로 펼쳐 높이를 줄이고, 넘치면 스크롤
    Column(
        modifier.width(if (wide) 600.dp else 300.dp).heightIn(max = maxH)
            .shadow(12.dp, RoundedCornerShape(Radius.large)).background(pal.surface, RoundedCornerShape(Radius.large))
            .pointerInput(Unit) { detectTapGestures { } } // 패널 안을 눌러도 아래 필기 화면으로 전달되지 않게 (펜 설정이 꺼지던 문제)
            .verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(pen.name, { set(pen.copy(name = it)) }, singleLine = true, modifier = Modifier.weight(1f), textStyle = TextStyle(fontSize = Type.bodyLarge))
            Button(onClick = close) { Text(S.get(R.string.ed_done)) }
        }
        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PenPreview(pen); typeRow(); swatchRow(); underRow(); deleteBtn()
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    thicknessBlock(); opacityBlock(); smoothBlock()
                }
            }
        } else {
            PenPreview(pen); typeRow(); swatchRow(); thicknessBlock(); smoothBlock(); opacityBlock(); underRow(); deleteBtn()
        }
    }
}

@Composable
private fun EraserSettings(ed: EditorState, modifier: Modifier, close: () -> Unit) {
    Column(
        modifier.width(260.dp).shadow(12.dp, RoundedCornerShape(Radius.large)).background(pal.surface, RoundedCornerShape(Radius.large))
            .pointerInput(Unit) { detectTapGestures { } }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(S.get(R.string.ed_eraser), Modifier.weight(1f), fontSize = Type.bodyLarge, fontWeight = FontWeight.SemiBold)
            Button(onClick = close) { Text(S.get(R.string.ed_done)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SelectChip(!ed.eraserPartial, { ed.eraserPartial = false }, S.get(R.string.ed_stroke_eraser))
            SelectChip(ed.eraserPartial, { ed.eraserPartial = true }, S.get(R.string.ed_partial_eraser))
        }
        Column {
            Row { Text(S.get(R.string.ed_size), Modifier.weight(1f), fontSize = Type.body); Text("${ed.eraserR.roundToInt()}", fontSize = Type.body, color = pal.muted) }
            Slider(ed.eraserR, { ed.eraserR = it }, valueRange = 6f..60f)
        }
        Canvas(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(Radius.medium)).background(Color.White)) { // 실제 화면 px 크기 그대로
            drawCircle(Color(0xCC555555), ed.eraserR, center, style = DrawStroke(2.5f))
        }
    }
}

@Composable
private fun PenPreview(pen: Pen) {
    val res = LocalContext.current.resources
    val renderer = remember { InkTextures.createRenderer(res) }
    val stroke = remember(pen) {
        val b = MutableStrokeInputBatch()
        for (k in 0..40) {
            val t = k / 40f
            b.add(InputToolType.STYLUS, 10 + t * 220, 22 + sin(t * 9) * 10, (k * 8).toLong(), pressure = 0.25f + 0.7f * sin(t * 3.14f))
        }
        Stroke(pen.brush(), b)
    }
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(Radius.medium)).background(Color.White)) {
        // 획(가로 220, 세로 ±10 + 굵기)이 상자 안에 들어오게 맞추고 가운데 정렬. 아주 굵은 펜은 잘림
        val k = minOf(size.width / 250f, size.height / 50f)
        val m = Matrix().apply { setScale(k, k); postTranslate(size.width / 2 - 120 * k, size.height / 2 - 22 * k) }
        val c = drawContext.canvas.nativeCanvas
        c.save(); c.concat(m)
        renderer.draw(c, stroke, m)
        c.restore()
    }
}

// ---------- 페이지 목록: 이동, 순서, 삭제, 추가 ----------
@Composable
private fun TextSettings(ed: EditorState, modifier: Modifier, maxH: Dp, close: () -> Unit) {
    val curEditing = ed.editing?.second
    var curFont by remember(curEditing) { mutableStateOf(curEditing?.fontFamily ?: ed.textFontFamily) }
    var curSize by remember(curEditing) { mutableFloatStateOf(curEditing?.size ?: ed.textSize) }
    var curBold by remember(curEditing) { mutableStateOf(curEditing?.bold ?: ed.textBold) }
    var curItalic by remember(curEditing) { mutableStateOf(curEditing?.italic ?: ed.textItalic) }
    var curLine by remember(curEditing) { mutableFloatStateOf(curEditing?.lineHeight ?: ed.textLineHeight) }
    fun applyLine(lh: Float) {
        curLine = lh
        ed.textLineHeight = lh
        curEditing?.let { it.lineHeight = lh; ed.changed() }
    }

    fun applySettings(font: String, size: Float, bold: Boolean, italic: Boolean) {
        curFont = font; curSize = size; curBold = bold; curItalic = italic
        ed.textFontFamily = font; ed.textSize = size; ed.textBold = bold; ed.textItalic = italic
        curEditing?.let {
            it.fontFamily = font; it.size = size; it.bold = bold; it.italic = italic
            ed.changed()
        }
    }

    Column(
        modifier.width(300.dp).heightIn(max = maxH).shadow(12.dp, RoundedCornerShape(Radius.large))
            .background(pal.surface, RoundedCornerShape(Radius.large))
            .border(1.dp, pal.line, RoundedCornerShape(Radius.large))
            .pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(S.get(R.string.ed_text_format), fontWeight = FontWeight.Bold, fontSize = Type.bodyLarge, color = pal.text)
            IconBtn(Ico.CLOSE, S.get(R.string.lib_close), close, modifier = Modifier.size(28.dp), tint = pal.muted, size = Dim.iconSmall)
        }

        // 1. 폰트 종류 (2줄 그리드: 나눔고딕, 나눔명조, 코딩체 / 주아체, 손글씨)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            APP_FONTS.chunked(3).forEach { rowFonts ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowFonts.forEach { opt ->
                        val isSelected = curFont == opt.key
                        Box(
                            Modifier.weight(1f).heightIn(min = 34.dp).clip(RoundedCornerShape(Radius.small))
                                .background(if (isSelected) pal.accent else pal.bg)
                                .border(1.dp, if (isSelected) pal.accent else pal.line, RoundedCornerShape(Radius.small))
                                .clickable(role = Role.Button) { applySettings(opt.key, curSize, curBold, curItalic) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                opt.label,
                                color = if (isSelected) Color.White else pal.text,
                                fontSize = Type.body,
                                maxLines = 1,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontFamily = AppFonts.composeFamily(opt.key)
                            )
                        }
                    }
                    repeat(3 - rowFonts.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 2. 굵게, 기울이기 토글
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(Radius.small))
                    .background(if (curBold) pal.accentSoft else pal.bg)
                    .border(1.dp, if (curBold) pal.accent else pal.line, RoundedCornerShape(Radius.small))
                    .clickable(role = Role.Button) { applySettings(curFont, curSize, !curBold, curItalic) },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LineIcon(Ico.BOLD, if (curBold) pal.accent else pal.text, size = Dim.iconMedium)
                    Text(S.get(R.string.ed_bold), fontSize = Type.body, fontWeight = FontWeight.Bold, color = if (curBold) pal.accent else pal.text)
                }
            }
            Box(
                Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(Radius.small))
                    .background(if (curItalic) pal.accentSoft else pal.bg)
                    .border(1.dp, if (curItalic) pal.accent else pal.line, RoundedCornerShape(Radius.small))
                    .clickable(role = Role.Button) { applySettings(curFont, curSize, curBold, !curItalic) },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LineIcon(Ico.ITALIC, if (curItalic) pal.accent else pal.text, size = Dim.iconMedium)
                    Text(S.get(R.string.ed_italic), fontSize = Type.body, fontStyle = FontStyle.Italic, color = if (curItalic) pal.accent else pal.text)
                }
            }
        }

        // 3. 글자 크기
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(S.get(R.string.ed_font_size), fontSize = Type.caption, color = pal.muted)
                Text("${curSize.roundToInt()}pt", fontSize = Type.caption, fontWeight = FontWeight.Bold, color = pal.accent)
            }
            Slider(
                value = curSize,
                onValueChange = { applySettings(curFont, (it * 2).roundToInt() / 2f, curBold, curItalic) },
                valueRange = 8f..48f
            )
        }

        // 4. 줄 간격 (0 = 글꼴 기본, 24 = 줄 노트 바탕줄 간격)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(S.get(R.string.ed_line_spacing), fontSize = Type.caption, color = pal.muted)
                Text(if (curLine <= 0f) S.get(R.string.ed_line_default) else "${curLine.roundToInt()}pt", fontSize = Type.caption, fontWeight = FontWeight.Bold, color = pal.accent)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((lbl, v) in listOf(S.get(R.string.ed_line_default) to 0f, S.get(R.string.ed_line_ruled) to 24f)) {
                    val sel = curLine == v
                    Box(
                        Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(Radius.small))
                            .background(if (sel) pal.accentSoft else pal.bg)
                            .border(1.dp, if (sel) pal.accent else pal.line, RoundedCornerShape(Radius.small))
                            .clickable(role = Role.Button) { applyLine(v) },
                        contentAlignment = Alignment.Center
                    ) { Text(lbl, fontSize = Type.body, color = if (sel) pal.accent else pal.text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
                }
            }
            Slider(
                value = if (curLine <= 0f) (curSize * 1.3f).coerceIn(8f, 72f) else curLine,
                onValueChange = { applyLine(it.roundToInt().toFloat()) },
                valueRange = 8f..72f
            )
        }

        // 5. 미리보기
        Box(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(Radius.small))
                .background(pal.bg).padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                S.get(R.string.ed_preview_aa_123_abc),
                style = TextStyle(
                    fontSize = (curSize.coerceIn(10f, 24f)).sp,
                    fontFamily = AppFonts.composeFamily(curFont),
                    fontWeight = if (curBold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (curItalic) FontStyle.Italic else FontStyle.Normal,
                    color = pal.text
                )
            )
        }
    }
}

@Composable
private fun PagePanel(
    ed: EditorState,
    pdf: PdfDoc?,
    openTemplates: (Int) -> Unit,
    savePageAsTemplate: (Page) -> Unit,
    modifier: Modifier,
    close: () -> Unit
) {
    val list = rememberLazyListState(ed.current)
    var marksOnly by remember { mutableStateOf(false) }
    var isGrid by remember { mutableStateOf(false) }
    val res = LocalContext.current.resources
    val thumbRenderer = remember { InkTextures.createRenderer(res) }
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val panelWidth = if (isGrid) (if (isPortrait) 340.dp else 480.dp) else (if (isPortrait) 260.dp else 280.dp)
    Column(
        modifier.width(panelWidth).fillMaxHeight().shadow(16.dp).background(pal.surface).pointerInput(Unit) { detectTapGestures { } }.padding(top = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(S.get(R.string.ed_pages), Modifier.weight(1f), fontSize = Type.title, fontWeight = FontWeight.Bold)
            IconBtn(if (isGrid) Ico.PAGES else Ico.GRID, S.get(R.string.ed_page_view), { isGrid = !isGrid }, modifier = Modifier.size(36.dp), tint = if (isGrid) pal.accent else pal.muted, size = Dim.iconMedium, state = if (isGrid) S.get(R.string.ed_grid_2) else S.get(R.string.ed_list))
            Spacer(Modifier.width(4.dp))
            SelectChip(marksOnly, { marksOnly = !marksOnly }, S.get(R.string.ed_bookmark))
        }
        val filtered = remember(ed.pages.toList(), marksOnly) {
            ed.pages.withIndex().filter { !marksOnly || it.value.mark }
        }
        if (isGrid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(filtered.size, key = { filtered[it].value.id }) { idx ->
                    val e = filtered[idx]
                    PageItem(ed, pdf, thumbRenderer, e.value, e.index, onSaveTemplate = { savePageAsTemplate(e.value) })
                }
                item(key = "add") {
                    Row(
                        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(Radius.medium)).border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
                            .clickable(role = Role.Button) { ed.insertPage(ed.pages.size, ed.pages.last().bg.takeIf { ed.pages.last().pdfPage < 0 } ?: "lined"); ed.animateGoTo(ed.pages.lastIndex) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        LineIcon(Ico.PAGE_PLUS, pal.muted, size = Dim.icon)
                        Text(S.get(R.string.ed_blank_page), fontSize = Type.body, color = pal.muted)
                    }
                }
                item(key = "addTemplate") {
                    Row(
                        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(Radius.medium)).background(pal.accentSoft)
                            .border(1.dp, pal.accent.copy(alpha = 0.35f), RoundedCornerShape(Radius.medium))
                            .clickable(role = Role.Button) { openTemplates(ed.pages.size) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        LineIcon(Ico.PAGES, pal.accent, size = Dim.icon)
                        Text(S.get(R.string.ed_load_template), fontSize = Type.body, color = pal.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), list, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(filtered.size, key = { filtered[it].value.id }) { idx ->
                    val e = filtered[idx]
                    PageItem(ed, pdf, thumbRenderer, e.value, e.index, onSaveTemplate = { savePageAsTemplate(e.value) })
                }
                item(key = "addButtons") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(Radius.medium)).border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
                                .clickable(role = Role.Button) { ed.insertPage(ed.pages.size, ed.pages.last().bg.takeIf { ed.pages.last().pdfPage < 0 } ?: "lined"); ed.animateGoTo(ed.pages.lastIndex) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            LineIcon(Ico.PAGE_PLUS, pal.muted, size = Dim.iconMedium)
                            Text(S.get(R.string.ed_blank_page), fontSize = Type.body, color = pal.muted)
                        }
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(Radius.medium)).background(pal.accentSoft)
                                .border(1.dp, pal.accent.copy(alpha = 0.35f), RoundedCornerShape(Radius.medium))
                                .clickable(role = Role.Button) { openTemplates(ed.pages.size) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            LineIcon(Ico.PAGES, pal.accent, size = Dim.iconMedium)
                            Text(S.get(R.string.ed_add_template), fontSize = Type.body, color = pal.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageItem(ed: EditorState, pdf: PdfDoc?, renderer: CanvasStrokeRenderer, p: Page, i: Int, onSaveTemplate: () -> Unit = {}) {
    val bmp by produceState<Bitmap?>(null, p) { if (pdf != null && p.pdfPage >= 0) value = pdf.getOrRenderThumb(p.pdfPage, p.w, p.h) }
    val snack = LocalSnacker.current
    val isCur = i == ed.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(p.w / minOf(p.h, p.w * 1.5f)).clip(RoundedCornerShape(4.dp)).background(Color.White)
                .border(if (isCur) 3.dp else 1.dp, if (isCur) pal.accent else pal.line, RoundedCornerShape(4.dp))
                .clickable(role = Role.Button) { ed.goTo(i) },
        ) {
            val k = size.width / p.w
            val c = drawContext.canvas.nativeCanvas
            bmp?.let { c.drawBitmap(it, null, RectF(0f, 0f, size.width, size.height), null) }
            val m = Matrix().apply { setScale(k, k) }
            c.save(); c.concat(m)
            drawPaper(c, p)
            drawImages(c, p)
            if (!ed.hideInks) for (ink in p.inks) renderer.draw(c, ink.stroke, m)
            for (t in p.tapes) drawTape(c, t)
            c.restore()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}", Modifier.weight(1f), fontSize = Type.body, fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal, color = if (isCur) pal.accent else pal.muted)
            IconBtn(Ico.BOOKMARK, S.get(R.string.ed_bookmark), { ed.toggleMark(p) }, tint = if (p.mark) pal.accent else pal.muted, size = 17.dp, weight = if (p.mark) 2.8f else 1.8f, state = onOff(p.mark))
            IconBtn(Ico.PAGE_PLUS, S.get(R.string.ed_add_page_below), { ed.insertPage(i + 1, p.bg.takeIf { p.pdfPage < 0 } ?: "lined") }, size = 17.dp)
            // 나머지는 ⋯ 메뉴로: 한 줄에 48dp 버튼 6개는 격자 칸에 들어가지 않는다
            var pageMenu by remember { mutableStateOf(false) }
            Box {
                IconBtn(Ico.MORE, S.get(R.string.ed_page_menu), { pageMenu = true }, tint = pal.muted, size = 17.dp, weight = 2.6f)
                Menu(pageMenu, { pageMenu = false }) {
                    MenuItem(S.get(R.string.ed_save_as_template), Ico.PAGES, onClick = onSaveTemplate)
                    if (i > 0) MenuItem(S.get(R.string.ed_move_up), Ico.UP) { ed.movePage(p, -1) }
                    if (i < ed.pages.lastIndex) MenuItem(S.get(R.string.ed_move_down), Ico.DOWN) { ed.movePage(p, 1) }
                    if (ed.pages.size > 1) MenuItem(S.get(R.string.ed_delete_page), Ico.TRASH, danger = true) {
                        val ch = ed.deletePage(p)
                        if (ch != null) snack.show(S.get(R.string.ed_page_deleted), actionLabel = S.get(R.string.lib_undo)) {
                            if (!ed.undoIfLast(ch)) snack.show(S.get(R.string.ed_other_edits_came_after), error = true)
                        }
                    }
                }
            }
        }
    }
}

// ---------- 노트/페이지 설정: 보기, 정렬, 배경 서식, 무한 캔버스, 내보내기 ----------
@Composable
private fun SettingsPanel(
    ed: EditorState,
    export: () -> Unit,
    saveTemplate: () -> Unit,
    openTemplates: () -> Unit,
    modifier: Modifier,
    close: () -> Unit
) {
    val cur = ed.pages.getOrNull(ed.current) ?: ed.pages[0]
    var bgMenu by remember { mutableStateOf(false) }
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    Column(
        modifier.width(if (isPortrait) 280.dp else 300.dp).fillMaxHeight().shadow(16.dp).background(pal.surface).pointerInput(Unit) { detectTapGestures { } }
            .padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(S.get(R.string.ed_settings), Modifier.weight(1f), fontSize = Type.title, fontWeight = FontWeight.Bold)
            IconBtn(Ico.CLOSE, S.get(R.string.lib_close), close)
        }

        // 보기 설정: 두 쪽 보기
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(S.get(R.string.ed_two_page_view), fontSize = Type.body, fontWeight = FontWeight.SemiBold)
                    Text(S.get(R.string.ed_show_two_pages_side), fontSize = Type.caption, color = pal.muted)
                }
                Switch(ed.spread, { ed.showSpread(!ed.spread) })
            }
        }

        // 움직임 줄이기 (앱 공통)
        val settingsCtx = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(S.get(R.string.ed_reduce_motion), fontSize = Type.body, fontWeight = FontWeight.SemiBold)
                    Text(S.get(R.string.ed_turns_off_the_bounce), fontSize = Type.caption, color = pal.muted)
                }
                Switch(ed.reduceMotion, {
                    ed.reduceMotion = it
                    (settingsCtx as? MainActivity)?.getPreferences(Context.MODE_PRIVATE)?.edit()?.putBoolean("reduceMotion", it)?.apply()
                })
            }
            Text(S.get(R.string.ed_the_app_s_colors), fontSize = Type.caption, color = pal.muted)
        }

        // 축소 시 좌우 정렬
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(S.get(R.string.ed_page_alignment_margin_position), fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = pal.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip(ed.pageAlign == PageAlign.LEFT, { ed.setAlignment(PageAlign.LEFT) }, S.get(R.string.ed_left))
                SelectChip(ed.pageAlign == PageAlign.CENTER, { ed.setAlignment(PageAlign.CENTER) }, S.get(R.string.ed_center))
                SelectChip(ed.pageAlign == PageAlign.RIGHT, { ed.setAlignment(PageAlign.RIGHT) }, S.get(R.string.ed_right))
            }
        }

        // 배경 서식 (PDF 페이지가 아닐 때)
        if (cur.pdfPage < 0) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(S.get(R.string.ed_page_background, ed.current + 1), fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = pal.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BACKGROUNDS.forEach { (id, label) ->
                        SelectChip(cur.bg == id, { ed.setBg(listOf(cur), id) }, label)
                    }
                }
                Box {
                    TextButton(onClick = { bgMenu = true }) { Text(S.get(R.string.ed_apply_a_background_to), fontSize = Type.body) }
                    Menu(bgMenu, { bgMenu = false }) {
                        BACKGROUNDS.forEach { (id, label) ->
                            MenuItem(label) { ed.setBg(ed.pages.filter { it.pdfPage < 0 }, id) }
                        }
                    }
                }
            }

            // 무한 캔버스 (상하좌우 자유 확장)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(S.get(R.string.ed_infinite_canvas), fontSize = Type.body, fontWeight = FontWeight.SemiBold)
                        Text(S.get(R.string.ed_the_canvas_grows_in), fontSize = Type.caption, color = pal.muted)
                    }
                    Switch(cur.grow, { ed.setGrow(cur, it) })
                }
            }
        }

        // 페이지 템플릿 관리
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(S.get(R.string.ed_page_templates), fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = pal.muted)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(Radius.medium))
                    .background(pal.accentSoft)
                    .border(1.dp, pal.accent.copy(alpha = 0.4f), RoundedCornerShape(Radius.medium))
                    .clickable(role = Role.Button) { saveTemplate() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(Ico.PAGE_PLUS, pal.accent, size = Dim.iconMedium)
                Spacer(Modifier.width(8.dp))
                Text(S.get(R.string.ed_save_current_page_as), fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = pal.accent)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(Radius.medium))
                    .background(pal.surface)
                    .border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
                    .clickable(role = Role.Button) { openTemplates() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(Ico.PAGES, pal.text, size = Dim.iconMedium)
                Spacer(Modifier.width(8.dp))
                Text(S.get(R.string.ed_add_a_new_page), fontSize = Type.body, fontWeight = FontWeight.Medium, color = pal.text)
            }
        }

        // 내보내기: PDF 내보내기 버튼
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(S.get(R.string.ed_export), fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = pal.muted)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(Radius.medium))
                    .border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
                    .background(pal.surface)
                    .clickable(role = Role.Button) { close(); export() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(Ico.EXPORT, pal.accent, size = Dim.iconMedium)
                Spacer(Modifier.width(8.dp))
                Text(S.get(R.string.ed_export_as_pdf), fontSize = Type.body, fontWeight = FontWeight.Medium, color = pal.text)
            }
        }
    }
}

/** 펜 위치를 자 가장자리로 옮김 → (x, y, 1 위쪽 / 2 아래쪽). 자에서 멀면 null. 자 본체 위에서는 가까운 가장자리로 (종이 자처럼 자 위에는 그려지지 않음) */
fun projectToRulerEdge(
    x: Float, y: Float,
    cx: Float, cy: Float,
    angleDeg: Float,
    halfW: Float, halfH: Float,
    lockedEdge: Int
): Triple<Float, Float, Int>? {
    val rad = Math.toRadians(angleDeg.toDouble())
    val cos = Math.cos(rad).toFloat()
    val sin = Math.sin(rad).toFloat()
    val dx = x - cx
    val dy = y - cy
    val localX = dx * cos + dy * sin
    val localY = -dx * sin + dy * cos

    val marginX = 40f
    if (localX < -halfW - marginX || localX > halfW + marginX) {
        if (lockedEdge == 0) return null
    }

    val distTop = Math.abs(localY - (-halfH))
    val distBottom = Math.abs(localY - halfH)
    val snapThreshold = 55f
    val onBody = Math.abs(localY) <= halfH

    val edge = when {
        lockedEdge == 1 -> 1
        lockedEdge == 2 -> 2
        (onBody || distTop <= snapThreshold) && distTop <= distBottom -> 1
        onBody || distBottom <= snapThreshold -> 2
        else -> return null
    }

    val curDist = if (edge == 1) distTop else distBottom
    if (lockedEdge != 0 && curDist > 120f && !onBody) return null

    val targetLocalY = if (edge == 1) -halfH else halfH
    val targetLocalX = localX.coerceIn(-halfW, halfW)

    val snappedX = cx + targetLocalX * cos - targetLocalY * sin
    val snappedY = cy + targetLocalX * sin + targetLocalY * cos

    return Triple(snappedX, snappedY, edge)
}

@Composable
private fun RulerView(ed: EditorState) {
    val rulerW = 600.dp
    val rulerH = 110.dp
    val d = LocalDensity.current
    val wPx = with(d) { rulerW.toPx() }
    val hPx = with(d) { rulerH.toPx() }
    LaunchedEffect(wPx, hPx) {
        ed.rulerWPx = wPx
        ed.rulerHPx = hPx
        if (ed.rulerCenter == Offset.Zero) ed.rulerCenter = Offset(ed.viewW / 2f, ed.viewH / 2f)
    }
    Box(
        Modifier.offset { IntOffset((ed.rulerCenter.x - wPx / 2f).roundToInt(), (ed.rulerCenter.y - hPx / 2f).roundToInt()) }
            .size(rulerW, rulerH)
            .graphicsLayer { rotationZ = ed.rulerAngle }
            .shadow(12.dp, RoundedCornerShape(Radius.medium))
            .background(pal.surface.copy(alpha = 0.85f), RoundedCornerShape(Radius.medium))
            .border(1.5.dp, pal.line, RoundedCornerShape(Radius.medium))
        // 본체에는 입력 처리를 두지 않음: 겹친 화면은 맨 위만 입력을 받아서, 여기서 받으면 자 위에서 시작한 획이 필기 화면에 닿지 않음. 끌기는 EditorState.onTouch가 함
    ) {
        val isDark = pal.dark
        Canvas(Modifier.fillMaxSize()) {
            val step = 10.dp.toPx()
            val totalSteps = (size.width / step).toInt()
            val tickColor = if (isDark) Color(0x99FFFFFF) else Color(0x99000000)
            for (idx in 0..totalSteps) {
                val x = idx * step
                val isMajor = idx % 5 == 0
                val tickH = if (isMajor) 14.dp.toPx() else 8.dp.toPx()
                drawLine(tickColor, Offset(x, 0f), Offset(x, tickH), strokeWidth = 1.2f)
                drawLine(tickColor, Offset(x, size.height), Offset(x, size.height - tickH), strokeWidth = 1.2f)
            }
        }
        Box(
            Modifier.size(72.dp).align(Alignment.Center).clip(CircleShape)
                .background(pal.surface.copy(alpha = 0.93f))
                .border(1.5.dp, pal.accent.copy(alpha = 0.5f), CircleShape)
                .pointerInput(Unit) {
                    var raw = 0f // 45° 단위로 맞추기 전 각도. 맞춘 각도에 더하면 천천히 끌 때 0°에서 빠져나오지 못함
                    detectDragGestures(onDragStart = { raw = ed.rulerAngle }) { change, dragAmount ->
                        change.consume()
                        val rad = Math.toRadians(ed.rulerAngle.toDouble())
                        val cos = Math.cos(rad).toFloat()
                        val sin = Math.sin(rad).toFloat()
                        val screenDx = dragAmount.x * cos - dragAmount.y * sin
                        val delta = screenDx * 0.4f
                        raw = ((raw + delta) % 360f + 360f) % 360f
                        val cardinals = listOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f, 360f)
                        ed.rulerAngle = cardinals.find { Math.abs(raw - it) < 2.5f } ?: raw
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("◀ ${(ed.rulerAngle.roundToInt() % 360)}° ▶", fontSize = Type.caption, fontWeight = FontWeight.Bold, color = pal.accent)
                Text(S.get(R.string.ed_rotate), fontSize = 10.sp, color = pal.muted)
            }
        }
        IconBtn(Ico.CLOSE, S.get(R.string.ed_close_ruler), { ed.showRuler = false }, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(32.dp), tint = pal.muted, size = Dim.iconSmall)
    }
}

@Composable
private fun TextBoxView(ed: EditorState, p: Page, t: TextBox) {
    val d = LocalDensity.current
    val z = ed.zoom
    val fontFam = AppFonts.composeFamily(t.fontFamily)
    val weight = if (t.bold) FontWeight.Bold else FontWeight.Normal
    val fontStyle = if (t.italic) FontStyle.Italic else FontStyle.Normal
    val pad = with(d) { (4f * z).toDp() } // 안쪽 여백: 내보내기(drawTextBox)의 4pt와 같게 배율에 비례
    val style = TextStyle(
        fontSize = with(d) { (t.size * z).toSp() },
        fontFamily = fontFam,
        fontWeight = weight,
        fontStyle = fontStyle,
        lineHeight = if (t.lineHeight > 0f) with(d) { (t.lineHeight * z).toSp() } else TextUnit.Unspecified,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Top, LineHeightStyle.Trim.None), // 남는 높이는 줄 아래로 (내보내기와 같은 방식)
        color = if (ed.nightMode) Color(nightColor(PaperInk.toArgb())) else PaperInk // 저장·내보내기 색은 그대로
    )
    if (ed.tool != Tool.Text || ed.readOnly) {
        Text(
            t.text,
            Modifier
                .offset { IntOffset(((ed.left(p) + t.x) * ed.zoom + ed.offX).roundToInt(), ((ed.top(p) + t.y) * ed.zoom + ed.offY).roundToInt()) }
                .width(with(d) { (t.w * z).toDp() })
                .onSizeChanged { t.shownH = it.height / z }
                .padding(pad),
            style = style
        )
        return
    }
    val pos = Modifier
        .offset { IntOffset(((ed.left(p) + t.x) * ed.zoom + ed.offX).roundToInt(), ((ed.top(p) + t.y) * ed.zoom + ed.offY).roundToInt() - with(d) { 14.dp.roundToPx() }) }
        .width(with(d) { (t.w * z).toDp() })
    val fr = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf("") }
    var dragStart by remember { mutableStateOf(floatArrayOf()) }
    Box(pos) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(14.dp).background(if (focused) pal.accent else if (ed.nightMode) Color(0x33FFFFFF) else Color(0x22000000), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .pointerInput(t) {
                        detectDragGestures(
                            onDragStart = { dragStart = floatArrayOf(t.x, t.y, t.w) },
                            onDragEnd = { if (!t.fresh) ed.textMoved(t, dragStart) },
                        ) { c, drag -> c.consume(); t.x += drag.x / ed.zoom; t.y += drag.y / ed.zoom; ed.changed() }
                    }
            )
            BasicTextField(
                t.text, { t.text = it; ed.changed() },
                Modifier.fillMaxWidth().background(Color(0x08000000)).border(1.dp, if (focused) pal.accent else if (ed.nightMode) Color(0x44FFFFFF) else Color(0x33000000))
                    .padding(pad)
                    .focusRequester(fr)
                    .onFocusChanged {
                        if (it.isFocused && !focused) { before = t.text; ed.editing = p to t; ed.reveal() }
                        if (focused && !it.isFocused) ed.textDone(p, t, before)
                        focused = it.isFocused
                    },
                textStyle = style,
                cursorBrush = SolidColor(pal.accent), // 기본 검정 커서는 야간 종이에서 안 보임
            )
        }
        Box(
            Modifier.align(Alignment.CenterEnd).offset(x = 6.dp).size(12.dp, 32.dp).background(pal.accent, RoundedCornerShape(Radius.small))
                .pointerInput(t) {
                    detectDragGestures(
                        onDragStart = { dragStart = floatArrayOf(t.x, t.y, t.w) },
                        onDragEnd = { if (!t.fresh) ed.textMoved(t, dragStart) },
                    ) { c, drag -> c.consume(); t.w = (t.w + drag.x / ed.zoom).coerceAtLeast(40f); ed.changed() }
                }
        )
    }
    LaunchedEffect(Unit) { if (ed.focusText === t) { ed.focusText = null; fr.requestFocus() } }
    // 입력 중에 다른 도구로 바꾸면 이 화면이 사라지면서 포커스 해제 알림이 안 올 수 있음 → 되돌리기 기록과 편집 상태가 남지 않게 여기서 마무리
    DisposableEffect(t) { onDispose { if (focused) { focused = false; ed.textDone(p, t, before) } } } // focused를 같이 내려 textDone이 두 번 불리지 않게
}

@Composable
private fun TemplatePickerDialog(
    store: Store,
    onSelect: (PageTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val customTemplates = store.templates
    val builtinTemplates = BUILTIN_TEMPLATES

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(S.get(R.string.ed_choose_a_page_template), fontWeight = FontWeight.Bold, fontSize = Type.title)
                IconBtn(Ico.CLOSE, S.get(R.string.lib_close), onDismiss, modifier = Modifier.size(32.dp), tint = pal.muted, size = Dim.iconMedium)
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip(tab == 0, { tab = 0 }, S.get(R.string.ed_my_templates, customTemplates.size))
                    SelectChip(tab == 1, { tab = 1 }, S.get(R.string.ed_built_in_layouts, builtinTemplates.size))
                }

                val list = if (tab == 0) customTemplates else builtinTemplates

                if (list.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LineIcon(Ico.PAGES, pal.muted, size = 36.dp)
                            Text(
                                S.get(R.string.ed_you_have_no_saved),
                                fontSize = Type.body,
                                fontWeight = FontWeight.Medium,
                                color = pal.muted
                            )
                            Text(
                                S.get(R.string.ed_use_save_current_page),
                                fontSize = Type.caption,
                                color = pal.muted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    ) {
                        items(list.size, key = { list[it].id }) { idx ->
                            val tpl = list[idx]
                            TemplateCardItem(
                                store = store,
                                template = tpl,
                                onClick = { onSelect(tpl); onDismiss() },
                                onDelete = if (tpl.isCustom) { { store.deleteTemplate(tpl) } } else null
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(S.get(R.string.lib_close))
            }
        }
    )
}

@Composable
private fun TemplateCardItem(
    store: Store,
    template: PageTemplate,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val thumbBmp by produceState<Bitmap?>(null, template.id, store.templateTick) {
        if (template.isCustom) {
            value = withContext(Dispatchers.IO) {
                val f = store.templateThumbFile(template.id)
                if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.medium))
            .background(pal.surface)
            .border(1.dp, pal.line, RoundedCornerShape(Radius.medium))
            .clickable(onClick = onClick, role = Role.Button)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(Radius.small))
                .background(Color.White)
                .border(0.5.dp, pal.line, RoundedCornerShape(Radius.small)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbBmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = thumbBmp!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    val fakePage = Page(template.w, template.h, -1, template.bg)
                    val k = size.width / fakePage.w
                    val m = Matrix().apply { setScale(k, k) }
                    val c = drawContext.canvas.nativeCanvas
                    c.save(); c.concat(m)
                    drawPaper(c, fakePage)
                    c.restore()
                }
            }

            if (onDelete != null) {
                IconBtn(Ico.TRASH, S.get(R.string.lib_delete), onDelete, modifier = Modifier.align(Alignment.TopEnd).size(28.dp).padding(2.dp), tint = pal.danger, size = Dim.iconSmall)
            }
        }

        Text(
            template.name,
            fontSize = Type.body,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            when (template.bg) {
                "lined" -> S.get(R.string.ed_lined_notebook)
                "grid" -> S.get(R.string.ed_grid_paper)
                "dot" -> S.get(R.string.ed_dot_notebook)
                else -> S.get(R.string.ed_blank_paper)
            },
            fontSize = Type.caption,
            color = pal.muted
        )
    }
}
