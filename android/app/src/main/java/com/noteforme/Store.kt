package com.noteforme

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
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
import android.util.JsonReader
import android.util.JsonWriter
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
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
import androidx.ink.brush.StockTextureBitmapStore
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import java.io.BufferedWriter
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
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

// 페이지 템플릿: 현재 페이지를 다른 노트에서도 재사용할 수 있는 양식으로 보관
data class PageTemplate(
    val id: String,
    val name: String,
    val w: Float,
    val h: Float,
    val bg: String,
    val grow: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    val isCustom: Boolean = true
)

val BUILTIN_TEMPLATES: List<PageTemplate> get() = listOf(
    PageTemplate("builtin_lined", S.get(R.string.ed_lined_notebook), 595f, 842f, "lined", isCustom = false),
    PageTemplate("builtin_grid", S.get(R.string.st_grid_paper_grid), 595f, 842f, "grid", isCustom = false),
    PageTemplate("builtin_dot", S.get(R.string.st_dot_notebook_dot), 595f, 842f, "dots", isCustom = false),
    PageTemplate("builtin_plain", S.get(R.string.st_blank_paper_plain), 595f, 842f, "plain", isCustom = false),
    PageTemplate("builtin_cornell", S.get(R.string.st_cornell_layout_cornell), 595f, 842f, "lined", isCustom = false),
    PageTemplate("builtin_planner", S.get(R.string.st_checklist_planner), 595f, 842f, "grid", isCustom = false),
)

// family: "pen" 필압 브러시 / "marker" 균일한 굵기(볼펜) / "pencil" 연필 / "hl" 형광펜.  under: 글씨 아래에 칠하기
data class Pen(val name: String, val family: String, val color: Int, val size: Float, val under: Boolean, val smoothing: Float = 0f)

val DEFAULT_PENS: List<Pen> get() = listOf(
    Pen(S.get(R.string.st_default_pen), "marker", 0xFF1C1C1E.toInt(), 2f, false, 0.25f),
    Pen(S.get(R.string.ed_pencil), "pencil", 0xFF4A4A4F.toInt(), 2.5f, false, 0.1f),
    Pen(S.get(R.string.st_blue_pen), "marker", 0xFF3048C4.toInt(), 2f, false, 0.25f),
    Pen(S.get(R.string.st_red_pen), "marker", 0xFFD63B2F.toInt(), 2f, false, 0.25f),
    Pen(S.get(R.string.ed_brush), "pen", 0xFF1C1C1E.toInt(), 4f, false, 0.35f),
    Pen(S.get(R.string.st_accent_marker), "marker", 0xFFC86214.toInt(), 3.5f, false, 0.2f),
    Pen(S.get(R.string.st_yellow_highlighter), "hl", 0x73FFD600.toInt(), 12f, true, 0f),
    Pen(S.get(R.string.st_green_highlighter), "hl", 0x807CE0A3.toInt(), 12f, true, 0f),
)

@SuppressLint("RestrictedApi") // androidx.ink 내부용 텍스처 저장소: 공개 API로는 연필 질감을 못 넣음
object InkTextures {
    @Volatile private var store: StockTextureBitmapStore? = null
    const val PENCIL_TEXTURE_ID = "noteforme:sketch_pencil"

    /** 스케치북 연필 질감: 요철 종이(Cold-press paper) 섬유와 흑연 가루(Graphite dust)가 어우러진 고대비 심리스 텍스처 */
    fun createPencilTexture(w: Int = 256, h: Int = 256): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)

        // sin() 대신 정수 비트 믹싱 해시로 텍스처 생성 비용 대폭 절감
        fun hash2d(ix: Int, iy: Int): Float {
            var n = ix * 374761393 + iy * 668265263
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) ushr 8) * (1f / 16777216f)
        }

        fun valueNoise(x: Float, y: Float, period: Int): Float {
            val px = (x % period + period) % period
            val py = (y % period + period) % period
            val xi = px.toInt()
            val yi = py.toInt()
            val xf = px - xi
            val yf = py - yi
            val u = xf * xf * (3f - 2f * xf)
            val v = yf * yf * (3f - 2f * yf)
            val x1 = (xi + 1) % period
            val y1 = (yi + 1) % period

            val n00 = hash2d(xi, yi)
            val n10 = hash2d(x1, yi)
            val n01 = hash2d(xi, y1)
            val n11 = hash2d(x1, y1)

            val nx0 = n00 * (1f - u) + n10 * u
            val nx1 = n01 * (1f - u) + n11 * u
            return nx0 * (1f - v) + nx1 * v
        }

        for (y in 0 until h) {
            val row = y * w
            val y1 = y * 0.1f
            val y2 = y * 0.25f
            val y3 = y * 0.6f
            for (x in 0 until w) {
                // 3단 옥타브 (종이 결 + 섬유 요철 + 흑연 미세 입자)
                val n1 = valueNoise(x * 0.1f, y1, 16)
                val n2 = valueNoise(x * 0.25f, y2, 32)
                val n3 = valueNoise(x * 0.6f, y3, 64)
                var v = n1 * 0.45f + n2 * 0.35f + n3 * 0.20f
                v *= kotlin.math.sqrt(v)
                val alpha = (90 + v * 190).roundToInt().coerceIn(0, 255) // 불투명도 0.35~1.0 (평균 0.6): 종이 결은 남기되 너무 하얗지 않게
                pixels[row + x] = (alpha shl 24) or 0x00FFFFFF
            }
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    fun init(res: android.content.res.Resources): StockTextureBitmapStore {
        return store ?: synchronized(this) {
            store ?: StockTextureBitmapStore(res).also { s ->
                runCatching {
                    val tex = createPencilTexture()
                    s.addTexture(PENCIL_TEXTURE_ID, tex)
                    s.addTexture(StockBrushes.pencilUnstableBackgroundTextureId, tex)
                }
                store = s
            }
        }
    }

    fun get(res: android.content.res.Resources? = null): StockTextureBitmapStore? {
        if (store == null && res != null) init(res)
        return store
    }

    fun createRenderer(res: android.content.res.Resources? = null): CanvasStrokeRenderer {
        val s = get(res)
        return if (s != null) CanvasStrokeRenderer.create(s) else CanvasStrokeRenderer.create()
    }
}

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

/** 스케치북(Sketchbook) 스타일 사실적 연필 브러시
 * - 흑연 가루가 종이 결에 묻어나는 서걱거리는 고대비 질감 (28pt 타일링)
 * - 가벼운 필압에선 연하고 부드러운 스케치 선, 강한 필압에선 진하고 굵은 4B 흑연 선
 * - 칼로 자른 듯한 경계선 대신 자연스럽게 흩뿌려진 연필심 외곽선 (코너 라운딩 0.85, 슬랜트 각도)
 * - 펜을 눕히면(틸트) 연필심 측면으로 넓게 칠해지는 셰이딩 효과
 */
@OptIn(ExperimentalInkCustomBrushApi::class)
private val pencilBrush by lazy @SuppressLint("RestrictedApi") {
    BrushFamily(
        listOf(
            BrushCoat(
                BrushTip(
                    scaleX = 1f,
                    scaleY = 1f,
                    cornerRounding = 0.85f, // 원형 대신 살짝 모서리가 살아있는 연필심 형태 (자연스러운 외곽선)
                    slantDegrees = 14f,     // 4B 연필심을 종이에 비스듬히 댔을 때의 각도
                    pinch = 0.12f,
                    rotationDegrees = 0f,
                    behaviors = listOf(
                        StockBrushes.predictionFadeOutBehavior,
                        // 1) 필압 -> 굵기: 살살 그으면 가늘고(0.45배), 꾹 누르면 두껍게(1.35배)
                        BrushBehavior(
                            BrushBehavior.Source.NORMALIZED_PRESSURE, BrushBehavior.Target.SIZE_MULTIPLIER,
                            sourceValueRangeStart = 0f, sourceValueRangeEnd = 0.75f,
                            targetModifierRangeStart = 0.45f, targetModifierRangeEnd = 1.35f,
                            responseTimeMillis = 15L,
                            enabledToolTypes = setOf(InputToolType.STYLUS),
                        ),
                        // 2) 필압 -> 불투명도(Opacity): 살살 그으면 연하게(0.5배), 꾹 누르면 진하게(1.0배) -> 스케치북 연필 질감 핵심!
                        BrushBehavior(
                            BrushBehavior.Source.NORMALIZED_PRESSURE, BrushBehavior.Target.OPACITY_MULTIPLIER,
                            sourceValueRangeStart = 0.05f, sourceValueRangeEnd = 0.8f,
                            targetModifierRangeStart = 0.5f, targetModifierRangeEnd = 1.0f,
                            responseTimeMillis = 15L,
                            enabledToolTypes = setOf(InputToolType.STYLUS),
                        ),
                        // 3) 틸트(기울기) -> 굵기 확장: 펜을 눕히면 연필심 옆면으로 칠하듯 넓어짐 (Shading)
                        // 0 = 종이에 수직, 커질수록 눕힘. 보통 글씨 쓰는 각도(약 43°까지)는 그대로 두고 60°에서 최대 (펜 대부분이 60° 안팎까지만 알려 줌)
                        BrushBehavior(
                            BrushBehavior.Source.TILT_IN_RADIANS, BrushBehavior.Target.WIDTH_MULTIPLIER,
                            sourceValueRangeStart = 0.75f, sourceValueRangeEnd = 1.05f,
                            targetModifierRangeStart = 1.0f, targetModifierRangeEnd = 2.0f,
                            responseTimeMillis = 25L,
                            enabledToolTypes = setOf(InputToolType.STYLUS),
                        ),
                        // 4) 틸트(기울기) -> 불투명도: 눕혀서 넓게 칠할 때는 연하게 음영 표현
                        BrushBehavior(
                            BrushBehavior.Source.TILT_IN_RADIANS, BrushBehavior.Target.OPACITY_MULTIPLIER,
                            sourceValueRangeStart = 0.75f, sourceValueRangeEnd = 1.05f,
                            targetModifierRangeStart = 1.0f, targetModifierRangeEnd = 0.7f,
                            responseTimeMillis = 25L,
                            enabledToolTypes = setOf(InputToolType.STYLUS),
                        ),
                        // 5) 속도 -> 연필 터치감: 빠르게 스케치 선을 날리면 살짝 연해짐
                        BrushBehavior(
                            BrushBehavior.Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND, BrushBehavior.Target.OPACITY_MULTIPLIER,
                            sourceValueRangeStart = 5f, sourceValueRangeEnd = 35f,
                            targetModifierRangeStart = 1.0f, targetModifierRangeEnd = 0.75f,
                            responseTimeMillis = 20L,
                        ),
                        // 6) 가장자리 요철: 지나온 거리(굵기의 0.6배 간격)에 따라 굵기를 0.8~1.0배로 흔듦 → 종이 결에 걸린 듯 울퉁불퉁한 외곽
                        BrushBehavior(listOf(
                            BrushBehavior.TargetNode(
                                BrushBehavior.Target.SIZE_MULTIPLIER, 0.8f, 1.0f,
                                BrushBehavior.NoiseNode(7, BrushBehavior.DampingSource.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, 0.6f),
                            )
                        )),
                    )
                ),
                BrushPaint(
                    listOf(
                        BrushPaint.TextureLayer.builder(InkTextures.PENCIL_TEXTURE_ID, 28f, 28f)
                            .setSizeUnit(BrushPaint.TextureSizeUnit.STROKE_COORDINATES) // 캔버스 좌표계 28pt (종이 요철에 선명하게 드러남)
                            .setMapping(BrushPaint.TextureMapping.TILING)
                            .setWrapX(BrushPaint.TextureWrap.REPEAT)
                            .setWrapY(BrushPaint.TextureWrap.REPEAT)
                            .setBlendMode(BrushPaint.BlendMode.MODULATE)
                            .setOpacity(1.0f)
                            .build()
                    )
                )
            )
        ),
        clientBrushFamilyId = "noteforme:sketch_pencil",
    )
}

@OptIn(ExperimentalInkCustomBrushApi::class)
fun familyOf(f: String): BrushFamily = when (f) {
    "marker" -> StockBrushes.marker()
    "hl" -> StockBrushes.highlighter(SelfOverlap.DISCARD) // 한 획 안에서 겹쳐도 진해지지 않음
    "pencil" -> pencilBrush
    else -> pressureBrush
}

fun Pen.brush(): Brush = Brush.createWithColorIntArgb(familyOf(family), color, size, EPSILON)

class Ink(val stroke: Stroke, val family: String, val under: Boolean) {
    val bounds by lazy { stroke.shape.computeBoundingBox() }
}

class TextBox(
    x: Float, y: Float, w: Float, text: String, size: Float,
    fontFamily: String = "sans",
    bold: Boolean = false,
    italic: Boolean = false,
    lineHeight: Float = 0f
) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var w by mutableFloatStateOf(w)
    var size by mutableFloatStateOf(size)
    var text by mutableStateOf(text)
    var fontFamily by mutableStateOf(fontFamily)
    var bold by mutableStateOf(bold)
    var italic by mutableStateOf(italic)
    /** 줄 간격(pt). 0이면 글꼴 기본값. 저장 시 0이 아닐 때만 기록해 옛 파일과 호환 */
    var lineHeight by mutableFloatStateOf(lineHeight)
    var fresh = false // 방금 만들어서 아직 되돌리기 기록 전
    var shownH = 0f // 화면에 그려진 높이(pt). 저장하지 않음. 올가미 선택 상자 크기에 씀
}

class PageImage(file: String, x: Float, y: Float, w: Float, h: Float, rot: Float = 0f) {
    var file by mutableStateOf(file)
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var w by mutableFloatStateOf(w)
    var h by mutableFloatStateOf(h)
    var rot by mutableFloatStateOf(rot)
}

/** 이미지 파일 → 비트맵 (용량 기준 캐시). ponytail: 노트를 지워도 이미지 파일은 안 지움. 용량이 문제되면 정리 */
object Pics {
    lateinit var dir: File
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())

    fun getCached(name: String): Bitmap? = cache.get(name)?.takeUnless { it.isRecycled }

    fun get(name: String): Bitmap? = getCached(name) ?: decodeAndPut(name)

    private fun decodeAndPut(name: String): Bitmap? {
        val file = File(dir, name)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.path)?.also { cache.put(name, it) }
    }

    /** 이미 캐시에 없고 아직 디코딩 중이 아닌 경우 true 반환 후 백그라운드 디코딩 진행 */
    fun tryBeginAsyncLoad(name: String): Boolean = getCached(name) == null && inFlight.add(name)

    fun finishAsyncLoad(name: String): Bitmap? = try {
        getCached(name) ?: decodeAndPut(name)
    } finally {
        inFlight.remove(name)
    }

    fun put(name: String, bmp: Bitmap) { cache.put(name, bmp) }
    fun evict(name: String) { cache.remove(name) }
}

// bg: "plain" 무지 / "lined" 줄 / "grid" 모눈 / "dots" 점. PDF 페이지는 무시
data class Tape(
    var x: Float,
    var y: Float,
    var w: Float,
    var h: Float,
    var color: Int = 0xFFFDE68A.toInt(),
    var filled: Boolean = true,
    val pts: MutableList<Float> = mutableListOf()
) {
    val id = System.nanoTime() + (Math.random() * 1000).toLong()
    var revealed: Boolean
        get() = !filled
        set(value) { filled = !value }

    private var cachedSize = -1
    private var cachedPath: android.graphics.Path? = null
    private var cachedOutline: android.graphics.Path? = null

    fun ensureRenderPaths(brushPaint: android.graphics.Paint): Pair<android.graphics.Path, android.graphics.Path> {
        val curSize = pts.size
        val sp = cachedPath
        val op = cachedOutline
        if (cachedSize == curSize && sp != null && op != null) {
            return sp to op
        }
        val path = android.graphics.Path()
        if (curSize >= 2) {
            path.moveTo(pts[0], pts[1])
            for (i in 2 until curSize step 2) {
                path.lineTo(pts[i], pts[i + 1])
            }
        }
        val outline = android.graphics.Path()
        brushPaint.strokeWidth = 24f
        brushPaint.getFillPath(path, outline)
        cachedPath = path
        cachedOutline = outline
        cachedSize = curSize
        return path to outline
    }

    fun containsPoint(px: Float, py: Float): Boolean {
        if (pts.isEmpty()) {
            return px in (x - 8f)..(x + w + 8f) && py in (y - 8f)..(y + h + 8f)
        }
        val r2 = 28f * 28f
        for (i in 0 until pts.size step 2) {
            val dx = px - pts[i]
            val dy = py - pts[i + 1]
            if (dx * dx + dy * dy <= r2) return true
        }
        return false
    }
}

class Page(w: Float, h: Float, val pdfPage: Int, bg: String = "plain") {
    val id = uid() // 화면 목록 키 (저장 안 함)
    var w by mutableFloatStateOf(w)
    var h by mutableFloatStateOf(h) // 무한 스크롤 페이지는 쓰는 만큼 늘어남
    var grow by mutableStateOf(false)
    var mark by mutableStateOf(false) // 북마크
    val inks = mutableStateListOf<Ink>()
    val images = mutableStateListOf<PageImage>()
    val texts = mutableStateListOf<TextBox>()
    val tapes = mutableStateListOf<Tape>()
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

private class Pt(val x: Float, val y: Float, val t: Long, val p: Float, val tilt: Float, val o: Float)

private fun Ink.points(): List<Pt> {
    val inp = stroke.inputs
    val si = StrokeInput()
    return List(inp.size) { inp.populate(it, si); Pt(si.x, si.y, si.elapsedTimeMillis, si.pressure, si.tiltRadians, si.orientationRadians) }
}

/** 입력점으로 획을 다시 만듦 (획 메시는 불변이라 고칠 수 없음) */
private fun Ink.rebuild(run: List<Pt>, brush: Brush = stroke.brush): Ink {
    if (run.isEmpty()) return this
    val b = MutableStrokeInputBatch()
    val tool = stroke.inputs.getToolType()
    val t0 = run[0].t
    var last: Pt? = null
    var lastT = 0L
    for (q in run) {
        if (last != null && last.x == q.x && last.y == q.y) continue // 같은 자리 점은 라이브러리가 거부
        last = q
        val t = maxOf(lastT, q.t - t0)
        lastT = t
        b.add(
            tool, q.x, q.y, t,
            pressure = if (q.p < 0f) StrokeInput.NO_PRESSURE else q.p,
            tiltRadians = if (q.tilt < 0f) StrokeInput.NO_TILT else q.tilt,
            orientationRadians = if (q.o < 0f) StrokeInput.NO_ORIENTATION else q.o
        )
    }
    if (b.size == 0) return this
    return try {
        Ink(Stroke(brush, b), family, under)
    } catch (e: Exception) {
        this
    }
}

/** 올가미로 옮기거나 키운 획 */
fun Ink.transformed(m: Matrix, k: Float): Ink {
    val xy = FloatArray(2)
    val moved = points().map { q -> xy[0] = q.x; xy[1] = q.y; m.mapPoints(xy); Pt(xy[0], xy[1], q.t, q.p, q.tilt, q.o) }
    return rebuild(moved, stroke.brush.copy(size = (stroke.brush.size * k).coerceAtLeast(EPSILON * 2)))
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

/** 손떨림 방지(스무딩): 가중 가우시안 평활화로 점 간의 미세한 지터/떨림을 제거 */
fun Ink.smoothed(level: Float): Ink {
    if (level <= 0.02f) return this
    val pt = points()
    if (pt.size < 3) return this
    val passes = when {
        level > 0.7f -> 3
        level > 0.35f -> 2
        else -> 1
    }
    val weight = (level * 0.6f).coerceIn(0.1f, 0.5f)
    var cur = pt
    repeat(passes) {
        val next = ArrayList<Pt>(cur.size)
        next.add(cur[0])
        for (i in 1 until cur.size - 1) {
            val p0 = cur[i - 1]
            val p1 = cur[i]
            val p2 = cur[i + 1]
            val nx = (1f - weight) * p1.x + weight * (p0.x + p2.x) * 0.5f
            val ny = (1f - weight) * p1.y + weight * (p0.y + p2.y) * 0.5f
            next.add(Pt(nx, ny, p1.t, p1.p, p1.tilt, p1.o))
        }
        next.add(cur.last())
        cur = next
    }
    return rebuild(cur)
}

fun Ink.snappedToRuler(
    cx: Float, cy: Float,
    angleDeg: Float,
    rulerW: Float,
    rulerH: Float,
    pageToScreen: (Float, Float) -> Pair<Float, Float>,
    screenToPage: (Float, Float) -> Pair<Float, Float>
): Ink? {
    val pt = points()
    if (pt.size < 4) return null
    val rad = Math.toRadians(angleDeg.toDouble())
    val uX = Math.cos(rad).toFloat()
    val uY = Math.sin(rad).toFloat()
    val nX = -Math.sin(rad).toFloat()
    val nY = Math.cos(rad).toFloat()
    val halfH = rulerH / 2f
    val halfW = rulerW / 2f
    val screenPts = pt.map { pageToScreen(it.x, it.y) }
    val topCenterX = cx - halfH * nX
    val topCenterY = cy - halfH * nY
    val botCenterX = cx + halfH * nX
    val botCenterY = cy + halfH * nY
    val distsTop = screenPts.map { (it.first - topCenterX) * nX + (it.second - topCenterY) * nY }
    val distsBot = screenPts.map { (it.first - botCenterX) * nX + (it.second - botCenterY) * nY }
    val avgDistTop = distsTop.map { Math.abs(it) }.average()
    val avgDistBot = distsBot.map { Math.abs(it) }.average()
    val snapToTop = avgDistTop < 45.0
    val snapToBot = avgDistBot < 45.0
    if (!snapToTop && !snapToBot) return null
    val edgeCenterX = if (snapToTop) topCenterX else botCenterX
    val edgeCenterY = if (snapToTop) topCenterY else botCenterY
    val newPts = pt.mapIndexed { idx, p ->
        val sp = screenPts[idx]
        val sc = (sp.first - cx) * uX + (sp.second - cy) * uY
        val clampedS = sc.coerceIn(-halfW - 30f, halfW + 30f)
        val projScreenX = edgeCenterX + clampedS * uX
        val projScreenY = edgeCenterY + clampedS * uY
        val pg = screenToPage(projScreenX, projScreenY)
        Pt(pg.first, pg.second, p.t, p.p, p.tilt, p.o)
    }
    return rebuild(newPts)
}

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
private fun r2(v: Float): Double = if (v.isFinite()) (v.toDouble() * 100.0).roundToLong() / 100.0 else 0.0

/** 비동기 저장 시 UI 스레드에서 안전하게 스냅샷 떠 두는 불변 페이지 사본 */
class PageSnapshot(
    val w: Float,
    val h: Float,
    val pdfPage: Int,
    val bg: String,
    val grow: Boolean,
    val mark: Boolean,
    val inks: List<Ink>,
    val images: List<PageImageSnapshot>,
    val texts: List<TextBoxSnapshot>,
    val tapes: List<TapeSnapshot>,
)
class PageImageSnapshot(val file: String, val x: Float, val y: Float, val w: Float, val h: Float, val rot: Float)
class TextBoxSnapshot(val x: Float, val y: Float, val w: Float, val text: String, val size: Float, val fontFamily: String, val bold: Boolean, val italic: Boolean, val lineHeight: Float = 0f)
class TapeSnapshot(val x: Float, val y: Float, val w: Float, val h: Float, val color: Int, val filled: Boolean, val pts: FloatArray)

fun snapshotPages(pages: List<Page>): List<PageSnapshot> = pages.map { p ->
    PageSnapshot(
        w = p.w, h = p.h, pdfPage = p.pdfPage, bg = p.bg, grow = p.grow, mark = p.mark,
        inks = p.inks.toList(),
        images = p.images.map { PageImageSnapshot(it.file, it.x, it.y, it.w, it.h, it.rot) },
        texts = p.texts.mapNotNull { if (it.text.isNotBlank()) TextBoxSnapshot(it.x, it.y, it.w, it.text, it.size, it.fontFamily, it.bold, it.italic, it.lineHeight) else null },
        tapes = p.tapes.map { TapeSnapshot(it.x, it.y, it.w, it.h, it.color, it.filled, it.pts.toFloatArray()) }
    )
}

/**
 * 야간 모드 색 변환 (android ColorMatrix 4x5 순서). 밝기만 뒤집고 색상(hue)은 유지: CSS invert(1) hue-rotate(180deg) 계열.
 * 흰 종이 → #1C1C1E(야간 종이색), 검정 → 밝은 회색(230). 빨강은 밝은 빨강, 노랑은 어두운 노랑으로.
 * 화면 그리기(필터)와 nightColor가 이 상수 하나를 같이 씀. 저장되는 색은 바꾸지 않음
 */
val NIGHT_MATRIX: FloatArray = run {
    val k = (230f - 0x1C) / 255f // 0 → 230, 255 → 28
    // hue-rotate(180deg) 행렬. 각 행의 합이 1 → 회색은 회색으로 남음
    val h = floatArrayOf(-0.574f, 1.430f, 0.144f, 0.426f, 0.430f, 0.144f, 0.426f, 1.430f, -0.856f)
    FloatArray(20).also { m ->
        for (r in 0..2) {
            for (c in 0..2) m[r * 5 + c] = -k * h[r * 3 + c]
            m[r * 5 + 4] = 230f
        }
        m[18] = 1f // 알파 유지
    }
}

/** NIGHT_MATRIX를 색 하나(ARGB)에 적용. 그리는 중인 획(InProgressStrokesView)과 글상자처럼 필터를 걸 수 없는 곳에 씀 */
fun nightColor(argb: Int): Int {
    val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
    val m = NIGHT_MATRIX
    fun ch(row: Int) = (m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4]).roundToInt().coerceIn(0, 255)
    return (argb and 0xFF000000.toInt()) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
}

enum class SaveStatus { Saved, Saving, Failed }

class BackupMerge(val notes: List<NoteMeta>, val folders: List<Folder>, val fromBackup: Set<String>, val added: Int, val updated: Int)

/**
 * 복원 합치기 규칙 (노트 id 기준).
 * 노트: 같은 id는 updated가 더 큰 쪽(trashed 값까지 통째로), 같으면 지금 것. 지금에만 있으면 그대로, 백업에만 있으면 추가.
 * 단, 지금 파일이 깨진 노트(curUnreadable)는 날짜와 상관없이 백업 것 → 복원하면 되살아남.
 * 폴더: id 기준 합집합, 겹치면 지금 것. fromBackup = 백업 쪽이 이겨서 파일을 옮겨야 하는 노트 id
 */
fun mergeBackup(
    curNotes: List<NoteMeta>, curFolders: List<Folder>, bakNotes: List<NoteMeta>, bakFolders: List<Folder>, curUnreadable: Set<String> = emptySet(),
): BackupMerge {
    val bakById = bakNotes.associateBy { it.id }
    val curIds = curNotes.mapTo(HashSet()) { it.id }
    val fromBackup = mutableSetOf<String>()
    var updated = 0
    val notes = curNotes.map { c ->
        val b = bakById[c.id]
        if (b != null && (b.updated > c.updated || c.id in curUnreadable)) { fromBackup += b.id; updated++; b } else c
    }.toMutableList()
    val addedNotes = bakNotes.filter { it.id !in curIds }
    notes += addedNotes
    fromBackup += addedNotes.map { it.id }
    val curFolderIds = curFolders.mapTo(HashSet()) { it.id }
    val folders = curFolders + bakFolders.filter { it.id !in curFolderIds }
    // 지금 지운 폴더를 가리키는 백업 노트는 목록에서 안 보이게 되므로 맨 위로 꺼냄
    val folderIds = folders.mapTo(HashSet()) { it.id }
    for (i in notes.indices) notes[i].let { n -> if (n.folderId != null && n.folderId !in folderIds) notes[i] = n.copy(folderId = null) }
    return BackupMerge(notes, folders, fromBackup, addedNotes.size, updated)
}

/** 복원 결과. skipped = 백업 안에서 노트 파일이 빠졌거나 깨져 건너뛴 수 */
class BackupResult(val added: Int, val updated: Int, val skipped: Int)

/** 노트 불러오기 결과. 못 읽으면 빈 쪽을 주지 않고 Failed → 빈 노트로 열려 자동 저장이 원본을 덮어쓰는 일이 없게 */
sealed interface NoteLoad {
    /** lost = 읽지 못해 빠진 획·그림·글상자 수 (원본은 .broken.json으로 남겨 둠) */
    class Ok(val pages: List<Page>, val lost: Int) : NoteLoad
    class Failed(val error: Throwable) : NoteLoad
}

/** 목록 파일이 깨져 되살린 결과. fromCopy = 사본에서 되살림 (false면 노트 파일만으로 만들어 제목·폴더가 없음) */
class IndexRecovery(val notes: Int, val fromCopy: Boolean)

/** 노트 파일은 있는데 목록에 없는 노트를 최근 것부터 덧붙임. found = 노트 id → (쪽 수, 마지막 수정 시각) */
fun addUnlistedNotes(known: List<NoteMeta>, found: Map<String, Pair<Int, Long>>, title: String): List<NoteMeta> {
    val ids = known.mapTo(HashSet()) { it.id }
    return known + found.filterKeys { it !in ids }.map { (id, f) -> NoteMeta(id, title, null, f.second, f.first, null) }.sortedByDescending { it.updated }
}

/** 노트 파일의 쪽 수. 끝까지 멀쩡한 JSON이 아니면 null. 흘려 읽으므로 큰 노트도 메모리를 거의 안 씀 */
fun countNotePages(input: InputStream): Int? = runCatching {
    JsonReader(input.bufferedReader()).use { r ->
        var n: Int? = null
        r.beginObject()
        while (r.hasNext()) {
            if (r.nextName() != "pages") { r.skipValue(); continue }
            var c = 0
            r.beginArray()
            while (r.hasNext()) { r.skipValue(); c++ }
            r.endArray()
            n = c
        }
        r.endObject()
        n
    }
}.getOrNull()

/**
 * 어느 노트 파일에도 이름이 나오지 않는 사진 파일 목록. JSON으로 읽지 않고 파일 글자에서 이름을 찾음 → .broken.json의 사진도 남음.
 * 방금(10분 안) 만든 사진은 아직 노트에 저장 전일 수 있어 제외. 노트 폴더나 파일을 하나라도 못 읽으면 예외 → 아무것도 안 지움
 */
fun findOrphanImages(imgDir: File, notesDir: File, now: Long): List<File> {
    val unused = imgDir.listFiles()?.filter { it.isFile && now - it.lastModified() > 10 * 60_000L }?.associateByTo(HashMap()) { it.name }
        ?: error("사진 폴더를 읽을 수 없음")
    val noteFiles = notesDir.listFiles() ?: error("노트 폴더를 읽을 수 없음")
    for (nf in noteFiles) {
        if (unused.isEmpty()) break
        if (!nf.isFile) continue
        val text = nf.readText()
        unused.keys.removeAll { text.contains(it) }
    }
    return unused.values.toList()
}

class Store(val dir: File, val resources: android.content.res.Resources? = null) {
    companion object {
        private var shared: Store? = null

        /** 앱에 하나만(메인 스레드에서 호출). 화면이 다시 만들어질 때(글자 크기·언어 변경) 새로 만들면 저장 큐가 둘이 되어 옛 목록이 새 목록을 덮을 수 있음 */
        fun get(ctx: Context): Store = shared ?: Store(ctx.filesDir, ctx.applicationContext.resources).also { shared = it }
    }

    // 복원·가져오기·백업: 화면이 바뀌거나 다시 만들어져도 끝까지 돌고, 도는 동안 목록 화면은 busy 문구를 띄우고 잠김
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var busy by mutableStateOf<String?>(null)
    fun launchBusy(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        mainScope.launch { try { block() } finally { busy = null } }
    }

    val folders = mutableStateListOf<Folder>()
    val notes = mutableStateListOf<NoteMeta>()
    val pens = mutableStateListOf<Pen>()
    val pdfDir = File(dir, "pdfs").apply { mkdirs() }
    val imgDir = File(dir, "images").apply { mkdirs() }
    private val notesDir = File(dir, "notes").apply { mkdirs() }
    private val thumbDir = File(dir, "thumbs").apply { mkdirs() }
    val templateDir = File(dir, "templates").apply { mkdirs() }
    val templateImgDir = File(dir, "template_images").apply { mkdirs() }
    val templateThumbDir = File(dir, "template_thumbs").apply { mkdirs() }
    fun thumbFile(id: String) = File(thumbDir, "$id.png")
    fun templateFile(id: String) = File(templateDir, "$id.json")
    fun templateThumbFile(id: String) = File(templateThumbDir, "$id.png")
    var thumbTick by mutableIntStateOf(0) // 썸네일이 새로 써질 때마다 +1 → 카드가 다시 읽음
    var templateTick by mutableIntStateOf(0)
    val templates = mutableStateListOf<PageTemplate>()

    // 라이브러리 카드 썸네일 인메모리 캐시 (스크롤 시 디스크 재디코딩 제거, 최대 16MB 제한)
    val noteThumbCache = object : LruCache<String, Pair<Bitmap, ImageBitmap>>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Pair<Bitmap, ImageBitmap>) = value.first.byteCount
    }

    // 백그라운드 직렬 저장 큐: 메인 스레드 블로킹 없이 순서대로 디스크 기록 보장
    private val ioSaveDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val ioSaveScope = CoroutineScope(SupervisorJob() + ioSaveDispatcher)
    private val indexLock = Any()

    fun evictThumbCache(id: String) {
        synchronized(noteThumbCache) { noteThumbCache.remove(id) }
    }

    /** 첫 페이지(PDF + 필기 + 글상자)를 가로 360px PNG로. 백그라운드 스레드에서 호출 */
    fun writeThumb(meta: NoteMeta, page: Page) = synchronized(thumbDir) { // PDF 렌더러를 동시에 여럿 쓰면 실패
        val k = 360f / page.w
        val bmp = Bitmap.createBitmap(360, max(1, min(page.h * k, 540f).roundToInt()), Bitmap.Config.ARGB_8888) // 아주 긴 페이지는 위쪽만
        try {
            bmp.eraseColor(android.graphics.Color.WHITE)
            val m = Matrix().apply { setScale(k, k) }
            if (page.pdfPage >= 0 && meta.pdfId != null) {
                PdfRenderer(ParcelFileDescriptor.open(File(pdfDir, "${meta.pdfId}.pdf"), ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
                    r.openPage(page.pdfPage).use { it.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                }
            }
            val c = Canvas(bmp)
            c.concat(m)
            val renderer = InkTextures.createRenderer(resources)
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
            evictThumbCache(meta.id)
        } finally {
            bmp.recycle()
        }
    }
    private val index = AtomicFile(File(dir, "index.json"))
    private val indexCopy = AtomicFile(File(dir, "index.copy.json")) // 같은 내용 한 벌 더. index.json을 못 읽을 때 씀
    var recovery by mutableStateOf<IndexRecovery?>(null) // 목록을 되살렸으면 목록 화면이 한 번 알리고 null로
    private fun noteFile(id: String) = AtomicFile(File(notesDir, "$id.json"))
    private var pencilSeeded = false // v0.2 사용자에게 연필 펜을 한 번 넣었는지. index.json에 같이 저장 → 지운 연필이 되살아나지 않음

    init {
        Pics.dir = imgDir
        val listed = readIndex(index)
        val idx = listed ?: recoverIndex()
        idx?.let { folders += it.folders; notes += it.notes; pens += it.pens; pencilSeeded = it.pencilSeeded }
        if (pens.isEmpty()) {
            pens += DEFAULT_PENS
        } else if (!pencilSeeded && pens.none { it.family == "pencil" }) {
            pens.add(1, Pen(S.get(R.string.ed_pencil), "pencil", 0xFF4A4A4F.toInt(), 2.5f, false, 0.1f))
        }
        if (!pencilSeeded) {
            pencilSeeded = true
            if (idx != null) saveIndex() // 새 설치는 아래 시작 가이드 노트를 만들 때 저장됨
        }
        if (idx != null && (listed == null || !indexCopy.baseFile.exists())) saveIndex() // 되살린 목록을 바로 기록. 사본이 없던 이전 버전은 사본 만들기
        val now = System.currentTimeMillis()
        val expired = notes.filter { it.trashed > 0 && now - it.trashed > TRASH_DAYS * DAY } // 30일 지난 휴지통
        if (expired.isNotEmpty()) {
            expired.forEach { removeNote(it, persist = false) }
            saveIndex()
            ioSaveScope.launch { runCatching { cleanupOrphanImages() } }
        }
        if (idx == null && !index.baseFile.exists()) {
            createWelcomeNote()
        }
        loadTemplates()
    }

    val live get() = notes.filter { it.trashed == 0L }
    val trashedNotes get() = notes.filter { it.trashed > 0L }

    fun trash(meta: NoteMeta) = update(meta.copy(trashed = System.currentTimeMillis()))
    fun restore(meta: NoteMeta) = update(meta.copy(trashed = 0L, folderId = meta.folderId?.takeIf { f -> folders.any { it.id == f } }))
    fun emptyTrash() {
        trashedNotes.forEach { removeNote(it, persist = false) }
        saveIndex()
        ioSaveScope.launch { runCatching { cleanupOrphanImages() } }
    }

    /**
     * 어느 노트 파일에도 이름이 나오지 않는 사진 파일을 지움. 모든 노트 파일을 읽으므로 저장 큐에서만 부름.
     * JSON으로 읽지 않고 파일 글자에서 사진 이름을 찾음 → JSON이 깨진 노트(.broken.json 등)의 사진도 지움 대상에서 빠짐.
     * 노트 폴더나 파일을 하나라도 못 읽으면 아무것도 지우지 않음
     */
    private fun cleanupOrphanImages() {
        runCatching { findOrphanImages(imgDir, notesDir, System.currentTimeMillis()).forEach { it.delete(); Pics.evict(it.name) } }
    }

    private class IndexData(val folders: List<Folder>, val notes: List<NoteMeta>, val pens: List<Pen>, val pencilSeeded: Boolean)

    /** 목록 파일 → 폴더, 노트, 펜. 없거나 깨졌으면 null. 깨진 파일은 index.broken.json으로 남겨 둠 (다음 저장이 덮어쓰므로) */
    private fun readIndex(f: AtomicFile): IndexData? = try {
        parseIndex(JSONObject(f.readFully().decodeToString()))
    } catch (e: FileNotFoundException) {
        null
    } catch (e: Exception) {
        Log.e("NoteforME", "${f.baseFile.name} 읽기 실패", e)
        if (f === index) runCatching { f.baseFile.copyTo(File(dir, "index.broken.json"), overwrite = true) }
        null
    }

    /** index.json을 못 읽을 때: 사본의 목록 + 사본에도 없는 노트 파일. 되살릴 것이 없으면(새 설치) null */
    private fun recoverIndex(): IndexData? {
        val copy = readIndex(indexCopy)
        val files = notesDir.listFiles()?.filter { it.name.endsWith(".json") && !it.name.endsWith(".broken.json") }.orEmpty()
        if (copy == null && files.isEmpty()) return null
        val known = copy?.notes.orEmpty()
        val ids = known.mapTo(HashSet()) { it.id }
        val found = files.filter { it.nameWithoutExtension !in ids }
            .associate { it.nameWithoutExtension to ((countNotePages(it.inputStream()) ?: 1) to it.lastModified()) }
        val all = addUnlistedNotes(known, found, S.get(R.string.st_recovered_note))
        recovery = IndexRecovery(all.size, copy != null)
        return IndexData(copy?.folders.orEmpty(), all, copy?.pens.orEmpty(), copy?.pencilSeeded == true)
    }

    private fun parseIndex(o: JSONObject) = IndexData(
                o.getJSONArray("folders").objs().map { Folder(it.getString("id"), it.getString("name"), it.optString("parentId").ifEmpty { null }) },
                o.getJSONArray("notes").objs().map {
                    NoteMeta(
                        it.getString("id"), it.getString("title"), it.optString("folderId").ifEmpty { null },
                        it.getLong("updated"), it.getInt("pages"), it.optString("pdfId").ifEmpty { null }, it.optLong("trashed"),
                    )
                },
                (o.optJSONArray("pens")?.objs() ?: emptyList()).map {
                    Pen(it.getString("name"), it.getString("family"), it.getInt("color"), it.getDouble("size").toFloat(), it.getBoolean("under"), it.optDouble("smoothing", 0.0).toFloat())
                },
                o.optBoolean("pencilSeeded"),
            )

    /** 모든 index 쓰기는 직렬 큐 한 줄로: 먼저 뜬 스냅샷이 나중 것을 덮어쓰지 않게 (스냅샷은 메인 스레드에서 뜸) */
    fun saveIndex() {
        val fSnap = folders.toList()
        val nSnap = notes.toList()
        val pSnap = pens.toList()
        ioSaveScope.launch {
            runCatching { writeIndexSnapshot(fSnap, nSnap, pSnap) }
        }
    }

    private fun writeIndexSnapshot(foldersSnap: List<Folder>, notesSnap: List<NoteMeta>, pensSnap: List<Pen>) = synchronized(indexLock) {
        writeIndexTo(index, foldersSnap, notesSnap, pensSnap)
        runCatching { writeIndexTo(indexCopy, foldersSnap, notesSnap, pensSnap) } // 사본은 못 써도 저장은 된 것
            .onFailure { Log.w("NoteforME", "목록 사본 저장 실패", it) }
        Unit
    }

    private fun writeIndexTo(f: AtomicFile, foldersSnap: List<Folder>, notesSnap: List<NoteMeta>, pensSnap: List<Pen>) {
        val s = f.startWrite()
        try {
            JsonWriter(BufferedWriter(OutputStreamWriter(s, Charsets.UTF_8))).let { w -> // use로 닫으면 finishWrite의 fsync가 실패함 → flush만
                w.beginObject()
                w.name("folders").beginArray()
                for (fd in foldersSnap) {
                    w.beginObject()
                    w.name("id").value(fd.id)
                    w.name("name").value(fd.name)
                    if (fd.parentId != null) w.name("parentId").value(fd.parentId)
                    w.endObject()
                }
                w.endArray()
                w.name("notes").beginArray()
                for (n in notesSnap) {
                    w.beginObject()
                    w.name("id").value(n.id)
                    w.name("title").value(n.title)
                    if (n.folderId != null) w.name("folderId").value(n.folderId)
                    w.name("updated").value(n.updated)
                    w.name("pages").value(n.pages)
                    if (n.pdfId != null) w.name("pdfId").value(n.pdfId)
                    w.name("trashed").value(n.trashed)
                    w.endObject()
                }
                w.endArray()
                w.name("pens").beginArray()
                for (p in pensSnap) {
                    w.beginObject()
                    w.name("name").value(p.name)
                    w.name("family").value(p.family)
                    w.name("color").value(p.color)
                    w.name("size").value(p.size.toDouble())
                    w.name("under").value(p.under)
                    w.name("smoothing").value(p.smoothing.toDouble())
                    w.endObject()
                }
                w.endArray()
                w.name("pencilSeeded").value(pencilSeeded) // init에서 한 번 정해진 뒤로 바뀌지 않음
                w.endObject()
                w.flush()
            }
            f.finishWrite(s)
        } catch (e: Exception) {
            f.failWrite(s)
            throw e
        }
    }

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

    /** 디버그 샘플 데이터용(src/debug/SampleData.kt) */
    internal fun createForSample(title: String, folderId: String?, pdfId: String?, pages: List<Page>) = create(title, folderId, pdfId, pages)

    fun newNote(folderId: String?) = create(S.get(R.string.lib_new_note), folderId, null, listOf(Page(595f, 842f, -1, "lined")))

    /** 앱 첫 실행 시 자동 생성되는 인터랙티브 시작 가이드북 */
    fun createWelcomeNote(): NoteMeta {
        // 첫 줄의 글자 밑선이 바탕줄(72pt부터 24pt 간격)의 line번째 줄 4pt 위에 오게. 4 = 글상자 안쪽 여백, 0.844 = 나눔고딕의 글자 윗부분 비율
        fun Page.write(line: Int, id: Int, size: Float = 14f, bold: Boolean = false) {
            texts += TextBox(36f, 72f + 24f * line - 4f - 4f - 0.844f * size, 523f, S.get(id), size, bold = bold, lineHeight = 24f)
        }
        val p1 = Page(595f, 842f, -1, "lined").apply {
            write(1, R.string.st_welcome_to_noteforme, 22f, bold = true)
            write(3, R.string.st_a_personal_note_app)
            write(8, R.string.st_try_the_pencil_and)
        }
        val p2 = Page(595f, 842f, -1, "lined").apply {
            write(1, R.string.st_core_gestures_at_your, 22f, bold = true)
            write(3, R.string.st_1_hold_at_the)
            write(13, R.string.st_draw_a_rectangle_or)
        }
        val p3 = Page(595f, 842f, -1, "lined").apply {
            write(1, R.string.st_toolbar_docking_total_freedom, 22f, bold = true)
            write(3, R.string.st_drag_the_toolbar_s)
        }
        val meta = create(S.get(R.string.st_getting_started_welcome), null, null, listOf(p1, p2, p3))
        runCatching { writeThumb(meta, p1) }
        thumbTick++
        return meta
    }

    /** 전체 데이터(인덱스, 모든 노트, PDF, 첨부 이미지, 썸네일)를 단일 ZIP 파일로 내보내기 */
    fun exportBackup(out: OutputStream) = synchronized(this) {
        ZipOutputStream(out.buffered()).use { zos ->
            // 1. index.json
            synchronized(indexLock) { // 저장 중인 반쪽 파일이 백업에 들어가지 않게 (노트도 아래에서 같은 방식)
                if (index.baseFile.exists()) {
                    zos.putNextEntry(ZipEntry("index.json"))
                    index.baseFile.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            // 2. notes 디렉토리
            notesDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { f ->
                synchronized(notesDir) {
                    zos.putNextEntry(ZipEntry("notes/${f.name}"))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            // 3. pdfs 디렉토리
            pdfDir.listFiles()?.filter { it.isFile && it.name.endsWith(".pdf") }?.forEach { f ->
                zos.putNextEntry(ZipEntry("pdfs/${f.name}"))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            // 4. images 디렉토리
            imgDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                zos.putNextEntry(ZipEntry("images/${f.name}"))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            // 5. thumbs 디렉토리
            thumbDir.listFiles()?.filter { it.isFile && it.name.endsWith(".png") }?.forEach { f ->
                zos.putNextEntry(ZipEntry("thumbs/${f.name}"))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            // 6. templates 디렉토리
            templateDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { f ->
                zos.putNextEntry(ZipEntry("templates/${f.name}"))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            // 7. template_images 디렉토리
            templateImgDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                zos.putNextEntry(ZipEntry("template_images/${f.name}"))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            // 8. template_thumbs 디렉토리
            templateThumbDir.listFiles()?.filter { it.isFile && it.name.endsWith(".png") }?.forEach { f ->
                zos.putNextEntry(ZipEntry("template_thumbs/${f.name}"))
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            zos.finish()
        }
    }

    /**
     * ZIP 백업을 지금 데이터와 합침 (규칙은 mergeBackup). 임시 폴더에 다 푼 뒤 index.json이 멀쩡할 때만 진행 → 잘린 파일, 다른 ZIP이면 기존 데이터 그대로.
     * 저장 큐에서 실행: 대기 중이던 저장이 복원본을 덮어쓰지 않게. 도중에 목록이 바뀌면 그 변경을 잃으므로 launchBusy 안에서만 부를 것
     */
    suspend fun importBackup(inStream: InputStream): BackupResult {
        val (curFolders, curNotes, curPens) = withContext(Dispatchers.Main) { Triple(folders.toList(), notes.toList(), pens.toList()) }
        val result = withContext(ioSaveDispatcher) {
            val stage = File(dir, "restore_tmp").apply { deleteRecursively(); mkdirs() }
            try {
                val root = stage.canonicalPath + File.separator
                ZipInputStream(inStream.buffered()).use { zis ->
                    while (true) {
                        val e = zis.nextEntry ?: break
                        val t = File(stage, e.name)
                        if (!t.canonicalPath.startsWith(root)) continue // ../로 앱 폴더 밖에 쓰려는 항목
                        if (e.isDirectory) { t.mkdirs(); continue }
                        t.parentFile?.mkdirs()
                        t.outputStream().use { zis.copyTo(it) }
                    }
                }
                val idx = File(stage, "index.json")
                val bak = runCatching { parseIndex(JSONObject(idx.readText())) }.getOrNull()
                    ?: throw IllegalArgumentException(S.get(R.string.st_this_is_not_a))
                // 노트 파일이 빠졌거나 깨진 백업 항목은 버림: 열리지 않는 노트가 생기거나, 멀쩡한 지금 노트를 덮지 않게
                val bakNotes = bak.notes.filter { n -> File(stage, "notes/${n.id}.json").let { it.isFile && countNotePages(it.inputStream()) != null } }
                val bakIds = bakNotes.mapTo(HashSet()) { it.id }
                val unreadable = curNotes.map { it.id }.filterTo(HashSet()) { it in bakIds && !isReadable(it) }
                unreadable.forEach(::keepBroken)
                val m = mergeBackup(curNotes, curFolders, bakNotes, bak.folders, unreadable)
                fun place(rel: String, overwrite: Boolean) {
                    val f = File(stage, rel)
                    val target = File(dir, rel)
                    if (!f.isFile || (!overwrite && target.exists())) return
                    target.parentFile?.mkdirs()
                    check(f.renameTo(target)) { S.get(R.string.st_couldn_t_move_the, target.name) }
                }
                // 이름이 고유 id인 파일: 지금 없는 것만
                for (sub in listOf("pdfs", "images", "templates", "template_images", "template_thumbs")) {
                    File(stage, sub).listFiles()?.forEach { place("$sub/${it.name}", overwrite = false) }
                }
                // 노트 파일: 백업 쪽이 이긴 노트만
                for (id in m.fromBackup) {
                    place("notes/$id.json", overwrite = true)
                    if (File(stage, "thumbs/$id.png").isFile) place("thumbs/$id.png", overwrite = true)
                    else thumbFile(id).delete() // 옛 내용의 썸네일이 남지 않게. 없으면 목록 카드가 새로 만듦
                }
                val mergedPens = curPens.ifEmpty { bak.pens }
                writeIndexSnapshot(m.folders, m.notes, mergedPens) // 목록은 마지막에: 중간에 실패해도 이전 목록이 가리키는 파일은 그대로
                BackupResult(m.added, m.updated, bak.notes.size - bakNotes.size)
            } finally {
                stage.deleteRecursively()
            }
        }
        withContext(Dispatchers.Main) { // 화면이 읽는 목록은 메인 스레드에서 바꿈
            reloadIndex()
            loadTemplates()
            synchronized(noteThumbCache) { noteThumbCache.evictAll() }
            thumbTick++
            templateTick++
        }
        return result
    }

    /** 못 읽은 노트 원본을 따로 남겨 둠. 다음 저장이나 백업 복원이 원본 자리를 덮어쓰므로 */
    private fun keepBroken(id: String) = runCatching { noteFile(id).baseFile.copyTo(File(notesDir, "$id.broken.json"), overwrite = true) }

    private fun isReadable(id: String) = runCatching { countNotePages(noteFile(id).openRead()) }.getOrNull() != null

    private fun reloadIndex() {
        val d = readIndex(index) ?: return
        folders.clear(); folders += d.folders
        notes.clear(); notes += d.notes
        if (d.pens.isNotEmpty()) { pens.clear(); pens += d.pens }
    }

    suspend fun importDocument(resolver: ContentResolver, uri: Uri, fileName: String, folderId: String?): NoteMeta {
        val mime = resolver.getType(uri)?.lowercase() ?: ""
        val lower = fileName.lowercase()
        val isPdf = lower.endsWith(".pdf") || mime == "application/pdf"
        if (isPdf) {
            val title = fileName.substringBeforeLast(".").ifEmpty { "PDF" }
            return importPdf(resolver, uri, title, folderId)
        }
        val pdfId = uid()
        val tempPdf = File(pdfDir, "$pdfId.pdf")
        val success = withContext(Dispatchers.IO) {
            try {
                tempPdf.outputStream().use { out -> DocumentConverter.convertToPdf(resolver, uri, fileName, out) }
            } catch (e: OutOfMemoryError) { // 아주 큰 문서: 앱이 꺼지지 않고 오류 알림
                tempPdf.delete()
                throw IllegalStateException(S.get(R.string.st_the_document_is_too))
            } catch (e: Exception) {
                tempPdf.delete()
                throw e
            }
        }
        if (!success) {
            tempPdf.delete()
            throw IllegalArgumentException(S.get(R.string.st_unsupported_document_type_or, fileName))
        }
        val pages = withContext(Dispatchers.IO) { readPdfPages(tempPdf) }
        val noteTitle = fileName.substringBeforeLast(".").ifEmpty { S.get(R.string.lib_documents) }
        val meta = create(noteTitle, folderId, pdfId, pages)
        withContext(Dispatchers.IO) { runCatching { writeThumb(meta, pages[0]) } } // 썸네일 실패로 이미 만든 노트를 오류로 알리지 않음(다시 가져오면 중복 노트)
        thumbTick++
        return meta
    }

    suspend fun importPdf(resolver: ContentResolver, uri: Uri, title: String, folderId: String?): NoteMeta {
        val pdfId = uid()
        val f = File(pdfDir, "$pdfId.pdf")
        val pages = withContext(Dispatchers.IO) {
            // 원본 파일을 그대로 보관 → 화면 배율에 맞춰 매번 다시 렌더링
            try {
                val input = resolver.openInputStream(uri) ?: error("파일을 읽을 수 없음")
                input.use { i -> f.outputStream().use { i.copyTo(it) } }
            } catch (e: Exception) {
                f.delete() // 복사 도중 실패(저장 공간 부족 등): 반쪽 파일이 pdfs/에 남지 않게
                throw e
            }
            readPdfPages(f)
        }
        val meta = create(title, folderId, pdfId, pages)
        withContext(Dispatchers.IO) { runCatching { writeThumb(meta, pages[0]) } }
        thumbTick++
        return meta
    }

    /** PDF 파일의 쪽 크기 → 빈 페이지 목록. 못 읽거나 쪽이 없으면 파일을 지우고 예외 */
    private fun readPdfPages(f: File): List<Page> = try {
        PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
            (0 until r.pageCount).map { i -> r.openPage(i).use { Page(it.width.toFloat(), it.height.toFloat(), i) } }
        }.also { check(it.isNotEmpty()) { S.get(R.string.st_pdf_with_no_pages) } } // 빈 노트는 편집 화면이 못 염
    } catch (e: Exception) {
        f.delete()
        throw e
    }

    /** 사진을 줄여서(긴 변 1600px) 보관하고 (파일명, 가로, 세로) 반환. 카메라 사진의 회전 정보도 반영 */
    suspend fun importImage(resolver: ContentResolver, uri: Uri): Triple<String, Int, Int> = withContext(Dispatchers.IO) {
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("이미지를 읽을 수 없음")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("이미지를 디코딩할 수 없음")
        val orient = java.io.ByteArrayInputStream(bytes).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        val rot = when (orient) { 6, 7 -> 90f; 3, 4 -> 180f; 8, 5 -> 270f; else -> 0f }
        val flipX = orient == 2 || orient == 4 || orient == 5 || orient == 7 // 좌우 반전 방향(EXIF 2·4·5·7): 반전 먼저, 회전은 그 뒤 (4는 180° 회전 + 좌우 반전 = 상하 반전)
        val k = min(1f, 1600f / max(bmp.width, bmp.height))
        val m = Matrix().apply { if (flipX) postScale(-1f, 1f); postRotate(rot); postScale(k, k) }
        if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        val png = bmp.hasAlpha()
        val name = uid() + if (png) ".png" else ".jpg"
        File(imgDir, name).outputStream().use { bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it) }
        Pics.put(name, bmp)
        Triple(name, bmp.width, bmp.height)
    }

    /** 사본: 노트 파일, PDF 원본, 썸네일을 새 id로 복사. PDF는 노트마다 따로 (지울 때 서로 영향 없게) */
    suspend fun copyNote(meta: NoteMeta, folderId: String?): NoteMeta {
        val id = uid()
        val pdfId = meta.pdfId?.let { uid() }
        withContext(Dispatchers.IO) {
            if (pdfId != null) File(pdfDir, "${meta.pdfId}.pdf").copyTo(File(pdfDir, "$pdfId.pdf"))
            synchronized(notesDir) { noteFile(meta.id).baseFile.copyTo(noteFile(id).baseFile) } // 저장과 같은 잠금: 쓰는 도중의 반쪽 파일을 복사하지 않게
            thumbFile(meta.id).takeIf { it.exists() }?.copyTo(thumbFile(id))
        }
        val copy = meta.copy(id = id, title = S.get(R.string.st_copy, meta.title), folderId = folderId, updated = System.currentTimeMillis(), pdfId = pdfId)
        notes += copy
        saveIndex()
        return copy
    }

    /** 영구 삭제. 목록은 메인 스레드에서 바로 빼고, 파일은 저장 큐에서 지움 (편집 화면을 닫을 때 걸어 둔 저장이 먼저 끝남) */
    fun delete(meta: NoteMeta) {
        removeNote(meta)
        ioSaveScope.launch { runCatching { cleanupOrphanImages() } }
    }

    /** 이미지 정리 없이 노트 하나를 지움. 여러 개를 지울 때는 끝나고 cleanupOrphanImages를 한 번만 */
    private fun removeNote(meta: NoteMeta, persist: Boolean = true) {
        notes.removeAll { it.id == meta.id }
        if (persist) saveIndex()
        evictThumbCache(meta.id)
        ioSaveScope.launch {
            runCatching {
                thumbFile(meta.id).delete()
                noteFile(meta.id).delete()
                meta.pdfId?.let { File(pdfDir, "$it.pdf").delete() }
            }
        }
    }

    /** 폴더만 지움. 안의 노트와 하위 폴더는 한 단계 위로 올라감 */
    fun deleteFolder(f: Folder) {
        notes.replaceAll { if (it.folderId == f.id) it.copy(folderId = f.parentId) else it }
        folders.replaceAll { if (it.parentId == f.id) it.copy(parentId = f.parentId) else it }
        folders.removeAll { it.id == f.id }
        saveIndex()
    }

    fun children(parentId: String?) = folders.filter { it.parentId == parentId } // 목록 순서 = 화면 순서

    /** 트리 순서로 펼친 폴더 목록 (폴더, 깊이). collapsed에 있는 폴더의 하위는 숨김 */
    fun tree(parentId: String? = null, depth: Int = 0, collapsed: Set<String> = emptySet()): List<Pair<Folder, Int>> =
        children(parentId).flatMap { f ->
            val sub = if (f.id in collapsed) emptyList() else tree(f.id, depth + 1, collapsed)
            listOf(f to depth) + sub
        }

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

    private fun parseImage(o: JSONObject) = PageImage(
        o.getString("f"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getDouble("w").toFloat(), o.getDouble("h").toFloat(),
        o.optDouble("rot", 0.0).toFloat(),
    )

    private fun parseTextBox(o: JSONObject) = TextBox(
        o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getDouble("w").toFloat(),
        o.getString("text"), o.getDouble("size").toFloat(),
        o.optString("font", "sans"), o.optBoolean("bold", false), o.optBoolean("italic", false),
        o.optDouble("lh", 0.0).toFloat(),
    )

    private fun parseTape(o: JSONObject): Tape {
        val arr = o.optJSONArray("pts")
        val pts = ArrayList<Float>(arr?.length() ?: 0)
        if (arr != null) for (j in 0 until arr.length()) pts.add(arr.getDouble(j).toFloat())
        val filled = if (o.has("f")) o.getBoolean("f") else !o.optBoolean("r", false)
        return Tape(
            o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getDouble("w").toFloat(), o.getDouble("h").toFloat(),
            o.optInt("c", 0xFFFDE68A.toInt()), filled, pts,
        )
    }

    /** 노트 파일의 쪽 하나 → Page. 획·그림·글상자 하나가 깨져도 나머지는 읽고, 깨진 것마다 onFail */
    private fun parsePage(p: JSONObject, onFail: (Exception) -> Unit): Page =
        Page(p.getDouble("w").toFloat(), p.getDouble("h").toFloat(), p.getInt("pdfPage"), p.optString("bg", "plain")).apply {
            grow = p.optBoolean("grow"); mark = p.optBoolean("mark")
            fun each(key: String, add: (JSONObject) -> Unit) = p.optJSONArray(key)?.objs()?.forEach {
                try { add(it) } catch (e: Exception) { onFail(e) }
            }
            each("inks") { inks += inkFromJson(it) }
            each("images") { images += parseImage(it) }
            each("texts") { texts += parseTextBox(it) }
            each("tapes") { tapes += parseTape(it) }
        }

    fun loadNote(meta: NoteMeta): NoteLoad {
        val f = noteFile(meta.id)
        return try {
            var lost = 0
            val pages = JSONObject(f.readFully().decodeToString()).getJSONArray("pages").objs().map { p ->
                parsePage(p) { e -> lost++; Log.w("NoteforME", "노트 일부 불러오기 실패", e) }
            }
            if (lost > 0) keepBroken(meta.id)
            NoteLoad.Ok(pages.ifEmpty { listOf(Page(595f, 842f, -1, "lined")) }, lost)
        } catch (e: Throwable) { // 메모리 부족까지
            Log.e("NoteforME", "노트 파일 로드 실패(${meta.id}): ${e.message}", e)
            if (e !is OutOfMemoryError) keepBroken(meta.id)
            NoteLoad.Failed(e)
        }
    }

    /** 썸네일 복구 전용: 노트 전체 대신 첫 번째 페이지만 Page로 만듦 (JSON 파싱 자체는 파일 전체) */
    fun loadFirstPage(meta: NoteMeta): Page = runCatching {
        val f = noteFile(meta.id)
        parsePage(JSONObject(f.readFully().decodeToString()).getJSONArray("pages").getJSONObject(0)) {}
    }.getOrElse { Page(595f, 842f, -1, "lined") }

    // 자동 저장(IO 스레드)과 즉시 저장(앱을 내릴 때)이 겹쳐도 단일 IO 직렬 큐 + AtomicFile로 안전 보장
    fun writeNote(meta: NoteMeta, pages: List<Page>) {
        val snap = frozen { snapshotPages(pages) }
        writeNoteSnapshot(meta, snap)
    }

    fun writeNoteSnapshot(meta: NoteMeta, pages: List<PageSnapshot>) = synchronized(notesDir) {
        val f = noteFile(meta.id)
        val s = f.startWrite()
        try {
            JsonWriter(BufferedWriter(OutputStreamWriter(s, Charsets.UTF_8))).let { w -> // use로 닫으면 finishWrite의 fsync가 실패함 → flush만
                val si = StrokeInput()
                w.beginObject()
                w.name("pages").beginArray()
                for (p in pages) {
                    w.beginObject()
                    w.name("w").value(p.w.toDouble())
                    w.name("h").value(p.h.toDouble())
                    w.name("pdfPage").value(p.pdfPage)
                    w.name("bg").value(p.bg)
                    w.name("grow").value(p.grow)
                    w.name("mark").value(p.mark)

                    w.name("inks").beginArray()
                    for (k in p.inks) {
                        val b = k.stroke.brush
                        val inp = k.stroke.inputs
                        val hasP = inp.hasPressure()
                        w.beginObject()
                        w.name("f").value(k.family)
                        w.name("u").value(k.under)
                        w.name("c").value(b.colorIntArgb)
                        w.name("s").value(b.size.toDouble())
                        w.name("t").value(inp.getToolType().value)
                        w.name("p").beginArray()
                        for (i in 0 until inp.size) {
                            inp.populate(i, si)
                            w.value(r2(si.x))
                            w.value(r2(si.y))
                            w.value(si.elapsedTimeMillis)
                            w.value(if (hasP) r2(si.pressure) else -1.0)
                        }
                        w.endArray()
                        if (k.savesTilt) {
                            w.name("l").beginArray()
                            for (i in 0 until inp.size) { inp.populate(i, si); w.value(r2(si.tiltRadians)) }
                            w.endArray()
                        }
                        w.endObject()
                    }
                    w.endArray()

                    w.name("images").beginArray()
                    for (im in p.images) {
                        w.beginObject()
                        w.name("f").value(im.file)
                        w.name("x").value(r2(im.x))
                        w.name("y").value(r2(im.y))
                        w.name("w").value(r2(im.w))
                        w.name("h").value(r2(im.h))
                        w.name("rot").value(r2(im.rot))
                        w.endObject()
                    }
                    w.endArray()

                    w.name("texts").beginArray()
                    for (t in p.texts) {
                        w.beginObject()
                        w.name("x").value(r2(t.x))
                        w.name("y").value(r2(t.y))
                        w.name("w").value(r2(t.w))
                        w.name("text").value(t.text)
                        w.name("size").value(r2(t.size))
                        w.name("font").value(t.fontFamily)
                        w.name("bold").value(t.bold)
                        w.name("italic").value(t.italic)
                        if (t.lineHeight > 0f) w.name("lh").value(r2(t.lineHeight))
                        w.endObject()
                    }
                    w.endArray()

                    w.name("tapes").beginArray()
                    for (t in p.tapes) {
                        w.beginObject()
                        w.name("x").value(r2(t.x))
                        w.name("y").value(r2(t.y))
                        w.name("w").value(r2(t.w))
                        w.name("h").value(r2(t.h))
                        w.name("c").value(t.color)
                        w.name("f").value(t.filled)
                        w.name("pts").beginArray()
                        for (pt in t.pts) w.value(r2(pt))
                        w.endArray()
                        w.endObject()
                    }
                    w.endArray()

                    w.endObject()
                }
                w.endArray()
                w.endObject()
                w.flush()
            }
            f.finishWrite(s)
        } catch (e: Exception) {
            f.failWrite(s)
            throw e
        }
    }

    // 저장 상태(관찰용): 저장 로직은 그대로 두고 결과만 기록해 화면에 보여 준다
    var saveStatus by mutableStateOf(SaveStatus.Saved)
    var lastSavedAt by mutableLongStateOf(0L)
    private val pendingSaves = AtomicInteger(0)
    @Volatile private var failedSave: Pair<NoteMeta, List<PageSnapshot>>? = null
    fun retrySave() { failedSave?.let { writeNoteAndIndexAsync(it.first, it.second) } }

    /** 메인 스레드를 멈추지 않고 즉시 스냅샷만 떠서 단일 IO 직렬 큐로 안전하게 저장 */
    fun writeNoteAndIndexAsync(meta: NoteMeta, pagesSnap: List<PageSnapshot>) {
        val i = notes.indexOfFirst { it.id == meta.id }
        if (i >= 0) notes[i] = meta
        val fSnap = folders.toList()
        val nSnap = notes.toList()
        val pSnap = pens.toList()
        saveStatus = SaveStatus.Saving
        pendingSaves.incrementAndGet()
        ioSaveScope.launch {
            val ok1 = runCatching { writeNoteSnapshot(meta, pagesSnap) }.isSuccess
            val ok2 = runCatching { writeIndexSnapshot(fSnap, nSnap, pSnap) }.isSuccess
            failedSave = if (ok1 && ok2) null else (meta to pagesSnap)
            if (pendingSaves.decrementAndGet() == 0) {
                if (failedSave != null) saveStatus = SaveStatus.Failed else { lastSavedAt = System.currentTimeMillis(); saveStatus = SaveStatus.Saved }
            }
        }
    }

    fun updateMetaInMemory(meta: NoteMeta) {
        val i = notes.indexOfFirst { it.id == meta.id }
        if (i >= 0) notes[i] = meta
    }

    fun launchIoSave(block: () -> Unit) {
        ioSaveScope.launch { runCatching { block() } }
    }

    /** 기울기는 연필만 씀. 저장하지 않으면 눕혀 칠한 획이 다시 열 때 가늘어짐. 옛 버전은 모르는 키라 건너뜀 */
    private val Ink.savesTilt get() = family == "pencil" && stroke.inputs.hasTilt()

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
        val o = JSONObject().put("f", k.family).put("u", k.under).put("c", b.colorIntArgb).put("s", b.size.toDouble())
            .put("t", inp.getToolType().value).put("p", a)
        if (k.savesTilt) o.put("l", JSONArray().also { l -> for (i in 0 until inp.size) { inp.populate(i, si); l.put(r2(si.tiltRadians)) } })
        return o
    }

    private fun inkFromJson(o: JSONObject): Ink {
        val tool = when (o.getInt("t")) {
            InputToolType.MOUSE.value -> InputToolType.MOUSE
            InputToolType.TOUCH.value -> InputToolType.TOUCH
            else -> InputToolType.STYLUS
        }
        val a = o.getJSONArray("p")
        val tilts = o.optJSONArray("l")?.takeIf { it.length() * 4 == a.length() }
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
            batch.add(
                tool, x, y, t, pressure = if (p < 0) StrokeInput.NO_PRESSURE else p,
                tiltRadians = tilts?.getDouble(i / 4)?.toFloat() ?: StrokeInput.NO_TILT,
            )
        }
        val f = o.getString("f")
        val brush = Brush.createWithColorIntArgb(familyOf(f), o.getInt("c"), o.getDouble("s").toFloat(), EPSILON)
        return Ink(Stroke(brush, batch), f, o.getBoolean("u"))
    }

    fun writeTemplateThumb(id: String, page: Page) = synchronized(templateThumbDir) {
        val k = 360f / page.w
        val bmp = Bitmap.createBitmap(360, max(1, min(page.h * k, 540f).roundToInt()), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        val m = Matrix().apply { setScale(k, k) }
        val c = Canvas(bmp)
        c.concat(m)
        val renderer = InkTextures.createRenderer(resources)
        frozen {
            drawPaper(c, page)
            drawImages(c, page)
            for (ink in page.inks.sortedBy { !it.under }) renderer.draw(c, ink.stroke, m)
            for (t in page.texts) drawTextBox(c, t)
        }
        val f = AtomicFile(templateThumbFile(id))
        val out = f.startWrite()
        try {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            f.finishWrite(out)
        } catch (e: Exception) {
            f.failWrite(out)
        }
        bmp.recycle()
    }

    fun loadTemplates() {
        templates.clear()
        val list = mutableListOf<PageTemplate>()
        templateDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { f ->
            runCatching {
                val json = JSONObject(f.readText())
                list += PageTemplate(
                    id = json.getString("id"),
                    name = json.getString("name"),
                    w = json.getDouble("w").toFloat(),
                    h = json.getDouble("h").toFloat(),
                    bg = json.optString("bg", "plain"),
                    grow = json.optBoolean("grow", false),
                    created = json.optLong("created", f.lastModified()),
                    isCustom = json.optBoolean("isCustom", true)
                )
            }
        }
        list.sortByDescending { it.created }
        templates.addAll(list)
        templateTick++
    }

    /** 현재 페이지의 레이아웃(배경, 획, 이미지, 글상자 등)을 템플릿으로 저장 */
    fun savePageAsTemplate(name: String, page: Page): PageTemplate = synchronized(templateDir) {
        val id = "tpl_${uid()}"
        val tplFile = templateFile(id)

        // 이미지 복제: imgDir -> templateImgDir
        val newImages = mutableListOf<PageImage>()
        frozen {
            for (img in page.images) {
                val src = File(imgDir, img.file)
                val ext = src.extension.ifEmpty { "png" }
                val tplImgName = "tpl_${uid()}.$ext"
                val dest = File(templateImgDir, tplImgName)
                if (src.exists()) {
                    src.copyTo(dest, overwrite = true)
                }
                newImages.add(PageImage(tplImgName, img.x, img.y, img.w, img.h, img.rot))
            }
        }

        val pageJson = frozen {
            JSONObject().apply {
                put("w", page.w.toDouble())
                put("h", page.h.toDouble())
                put("pdfPage", -1)
                put("bg", page.bg)
                put("grow", page.grow)
                put("inks", JSONArray(page.inks.map(::inkToJson)))
                put("images", JSONArray(newImages.map { JSONObject().put("f", it.file).put("x", r2(it.x)).put("y", r2(it.y)).put("w", r2(it.w)).put("h", r2(it.h)).put("rot", r2(it.rot)) }))
                put("texts", JSONArray(page.texts.filter { it.text.isNotBlank() }.map {
                    JSONObject().put("x", r2(it.x)).put("y", r2(it.y)).put("w", r2(it.w)).put("text", it.text).put("size", r2(it.size))
                        .put("font", it.fontFamily).put("bold", it.bold).put("italic", it.italic)
                        .apply { if (it.lineHeight > 0f) put("lh", r2(it.lineHeight)) }
                }))
                put("tapes", JSONArray(page.tapes.map {
                    JSONObject().put("x", r2(it.x)).put("y", r2(it.y)).put("w", r2(it.w)).put("h", r2(it.h)).put("c", it.color).put("f", it.filled)
                        .put("pts", JSONArray(it.pts.map { pt -> r2(pt) }))
                }))
            }
        }

        val tplJson = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("w", page.w.toDouble())
            put("h", page.h.toDouble())
            put("bg", page.bg)
            put("grow", page.grow)
            put("created", System.currentTimeMillis())
            put("isCustom", true)
            put("page", pageJson)
        }

        tplFile.writeText(tplJson.toString(2))
        runCatching { writeTemplateThumb(id, page) }

        val tpl = PageTemplate(id, name, page.w, page.h, page.bg, page.grow, System.currentTimeMillis(), isCustom = true)
        templates.add(0, tpl)
        templateTick++
        tpl
    }

    fun deleteTemplate(tpl: PageTemplate) {
        templateFile(tpl.id).delete()
        templateThumbFile(tpl.id).delete()
        templates.remove(tpl)
        templateTick++
    }

    /** 템플릿으로부터 다른 노트에 삽입할 완전히 새로운 페이지 생성 */
    fun createPageFromTemplate(tpl: PageTemplate): Page {
        if (!tpl.isCustom) {
            val newP = Page(tpl.w, tpl.h, -1, tpl.bg)
            when (tpl.id) {
                "builtin_cornell" -> {
                    newP.texts += TextBox(24f, 20f, 547f, S.get(R.string.st_title_date) + " ", 14f, "sans", bold = true)
                    newP.texts += TextBox(24f, 60f, 150f, S.get(R.string.st_key_words_cues), 12f, "sans", bold = true)
                    newP.texts += TextBox(190f, 60f, 381f, S.get(R.string.st_notes), 12f, "sans", bold = true)
                    newP.texts += TextBox(24f, 700f, 547f, S.get(R.string.st_summary), 12f, "sans", bold = true)
                }
                "builtin_planner" -> {
                    newP.texts += TextBox(24f, 24f, 547f, S.get(R.string.st_today_s_goals_key), 16f, "sans", bold = true)
                    newP.texts += TextBox(24f, 70f, 547f, "□ \n□ \n□ \n□ \n□ \n□ \n□ \n□ ", 14f, "sans")
                }
            }
            return newP
        }

        val tplFile = templateFile(tpl.id)
        if (!tplFile.exists()) {
            return Page(tpl.w, tpl.h, -1, tpl.bg).apply { grow = tpl.grow }
        }

        return runCatching {
            val json = JSONObject(tplFile.readText())
            val p = json.getJSONObject("page")
            val newPage = Page(p.getDouble("w").toFloat(), p.getDouble("h").toFloat(), -1, p.optString("bg", tpl.bg)).apply {
                grow = p.optBoolean("grow", tpl.grow)
                mark = false
            }

            p.optJSONArray("inks")?.objs()?.forEach {
                try { newPage.inks += inkFromJson(it) } catch (e: Exception) { Log.w("NoteforME", "템플릿 획 로드 실패", e) }
            }

            p.optJSONArray("images")?.objs()?.forEach {
                val tplImgFile = it.getString("f")
                val src = File(templateImgDir, tplImgFile)
                val ext = src.extension.ifEmpty { "png" }
                val newImgFile = "${uid()}.$ext"
                val dest = File(imgDir, newImgFile)
                if (src.exists()) {
                    src.copyTo(dest, overwrite = true)
                    newPage.images += PageImage(newImgFile, it.getDouble("x").toFloat(), it.getDouble("y").toFloat(), it.getDouble("w").toFloat(), it.getDouble("h").toFloat(), it.optDouble("rot", 0.0).toFloat())
                }
            }

            p.optJSONArray("texts")?.objs()?.forEach { newPage.texts += parseTextBox(it) }
            p.optJSONArray("tapes")?.objs()?.forEach { newPage.tapes += parseTape(it) }

            newPage
        }.getOrElse { e ->
            Log.e("NoteforME", "템플릿 페이지 생성 실패", e)
            Page(tpl.w, tpl.h, -1, tpl.bg)
        }
    }
}