package com.noteforme

import android.content.SharedPreferences
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 스토어 스크린샷용 샘플 데이터 (디버그 빌드 전용 — 이 파일은 src/debug 에만 있고 릴리스 APK에는 들어가지 않는다).
 * 노랑 펜과 이모지는 쓰지 않는다(야간 스크린샷에서 노랑이 어둡게 보이는 문제를 피하려고).
 */
object SampleData {
    const val available = true

    private const val BLACK = 0xFF1C1C1E.toInt()
    private const val BLUE = 0xFF3048C4.toInt()
    private const val RED = 0xFFD63B2F.toInt()
    private const val GREEN_HL = 0x807CE0A3.toInt()
    private const val ORANGE = 0xFFC86214.toInt()

    private fun ink(family: String, color: Int, size: Float, pts: List<Pair<Float, Float>>, under: Boolean = false, pressure: Boolean = false): Ink {
        val b = MutableStrokeInputBatch()
        var t = 0L
        var last: Pair<Float, Float>? = null
        pts.forEachIndexed { i, p ->
            if (p == last) return@forEachIndexed
            last = p
            val pr = if (pressure) 0.35f + 0.45f * sin(PI * i / pts.size).toFloat() else androidx.ink.strokes.StrokeInput.NO_PRESSURE
            b.add(InputToolType.STYLUS, p.first, p.second, t, pressure = pr)
            t += 8
        }
        return Ink(Stroke(Brush.createWithColorIntArgb(familyOf(family), color, size, EPSILON), b), family, under)
    }

    /** 손글씨 한 단어 느낌의 고리진 곡선 */
    private fun word(x0: Float, y0: Float, len: Float, seed: Int): List<Pair<Float, Float>> {
        val n = (len / 1.5f).toInt().coerceAtLeast(20)
        val f = 0.55f + (seed % 4) * 0.08f
        return List(n) { i ->
            val u = len * i / (n - 1)
            val a = u * f
            Pair(x0 + u + 5f * cos(a), y0 - 7f * kotlin.math.abs(sin(a / 2f)) - 2.5f * sin(u / 11f + seed))
        }
    }

    private fun handLine(x0: Float, y: Float, words: Int, family: String, color: Int, size: Float, seed: Int): List<Ink> {
        var x = x0
        return List(words) { w ->
            val len = 28f + ((seed * 7 + w * 13) % 5) * 11f
            ink(family, color, size, word(x, y, len, seed + w), pressure = family == "pen").also { x += len + 14f }
        }
    }

    private fun poly(vararg v: Float): List<Pair<Float, Float>> {
        val out = mutableListOf<Pair<Float, Float>>()
        for (i in 0 until v.size - 2 step 2) {
            val (ax, ay, bx, by) = listOf(v[i], v[i + 1], v[i + 2], v[i + 3])
            val steps = (kotlin.math.hypot(bx - ax, by - ay) / 3f).toInt().coerceAtLeast(2)
            for (s in 0 until steps) out += Pair(ax + (bx - ax) * s / steps, ay + (by - ay) * s / steps)
        }
        out += Pair(v[v.size - 2], v[v.size - 1])
        return out
    }

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float) = List(61) { i ->
        val a = 2 * PI * i / 60
        Pair(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat())
    }

    private fun page(bg: String = "lined", build: Page.() -> Unit = {}) = Page(595f, 842f, -1, bg).apply(build)

    private fun makePdf(store: Store): String {
        val id = uid()
        val doc = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt() }
        for (n in 1..2) {
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n).create())
            val c = pg.canvas
            paint.textSize = 26f; paint.isFakeBoldText = true
            c.drawText("3장. 함수의 극한 ($n)", 56f, 90f, paint)
            paint.textSize = 15f; paint.isFakeBoldText = false
            val lines = listOf("정의: x가 a에 한없이 가까워질 때 f(x)가 L에 가까워지면", "lim f(x) = L 이라고 쓴다.", "", "예제 1. lim (x^2 - 1)/(x - 1) 을 구하시오.", "풀이: 분자를 인수분해하면 (x-1)(x+1)", "따라서 극한값은 2 이다.", "", "예제 2. 좌극한과 우극한이 다른 경우를 생각해 보자.")
            lines.forEachIndexed { i, s -> c.drawText(s, 56f, 150f + i * 30f, paint) }
            doc.finishPage(pg)
        }
        File(store.pdfDir, "$id.pdf").outputStream().use { doc.writeTo(it) }
        doc.close()
        return id
    }

    /** 폴더 3개, 노트 9개를 만든다. 만든 노트 수를 돌려준다 */
    fun create(store: Store, prefs: SharedPreferences): Int {
        val fClass = Folder(uid(), "수업")
        val fWork = Folder(uid(), "업무")
        val fIdea = Folder(uid(), "아이디어")
        store.folders += listOf(fClass, fWork, fIdea)
        val made = mutableListOf<NoteMeta>()
        fun note(title: String, folder: Folder?, pages: List<Page>, pdfId: String? = null): NoteMeta =
            store.createForSample(title, folder?.id, pdfId, pages).also { made += it; runCatching { store.writeThumb(it, pages[0]) } }

        // 1) 가로 필기·목록 스크린샷용: 줄 노트 + 손글씨 곡선 + 형광펜 한 줄 + 글상자
        val n1p1 = page("lined") {
            texts += TextBox(48f, 48f, 499f, "현대시 감상: 서정과 이미지", 22f, "sans", bold = true)
            for ((i, y) in listOf(150f, 190f, 230f, 270f).withIndex()) inks += handLine(52f, y, 7 - i % 2, "pen", BLACK, 3.2f, i + 1)
            inks += ink("hl", GREEN_HL, 14f, poly(50f, 178f, 300f, 176f, 470f, 179f), under = true)
            inks += ink("marker", RED, 2f, poly(50f, 206f, 240f, 204f, 300f, 208f))
            inks += handLine(52f, 330f, 5, "marker", BLUE, 2.4f, 9)
            inks += ink("marker", BLUE, 2f, ellipse(430f, 330f, 60f, 26f))
        }
        val n1p2 = page("lined") { texts += TextBox(48f, 60f, 499f, "핵심 정리\n- 화자의 정서\n- 반복되는 이미지", 16f); inks += handLine(52f, 250f, 6, "pen", BLACK, 3f, 5) }
        val m1 = note("국어 필기: 현대시", fClass, listOf(n1p1, n1p2))

        // 2) 모눈 도형
        note("수학 노트: 도형과 좌표", fClass, listOf(page("grid") {
            texts += TextBox(48f, 40f, 499f, "도형의 넓이", 20f, "sans", bold = true)
            inks += ink("marker", BLACK, 2f, poly(80f, 180f, 260f, 180f, 260f, 320f, 80f, 320f, 80f, 180f))
            inks += ink("marker", BLUE, 2f, ellipse(430f, 250f, 80f, 80f))
            inks += ink("marker", RED, 2f, poly(100f, 560f, 280f, 560f, 190f, 410f, 100f, 560f))
            inks += ink("marker", BLACK, 1.6f, poly(340f, 620f, 340f, 400f))
            inks += ink("marker", BLACK, 1.6f, poly(320f, 600f, 540f, 600f))
            inks += ink("pen", ORANGE, 3f, List(40) { i -> Pair(350f + i * 4.5f, 590f - i * 4.2f + 30f * sin(i / 6f)) }, pressure = true)
        }, page("grid")))

        // 3) 야간 모드 스크린샷용 (노랑 없음)
        val mNight = note("독서 메모: 야간", fIdea, listOf(page("lined") {
            texts += TextBox(48f, 48f, 499f, "책 속의 문장", 20f, "serif", bold = true)
            texts += TextBox(48f, 100f, 499f, "느리게 읽는 것은 깊이 읽는 것이다.", 15f, "serif", italic = true)
            for ((i, y) in listOf(210f, 250f, 290f).withIndex()) inks += handLine(52f, y, 6, "pen", BLACK, 3.2f, i + 3)
            inks += ink("hl", GREEN_HL, 14f, poly(50f, 238f, 400f, 236f), under = true)
            inks += handLine(52f, 350f, 4, "marker", BLUE, 2.4f, 2)
            inks += ink("marker", RED, 2f, ellipse(300f, 330f, 70f, 24f))
        }))
        prefs.edit().putBoolean("night_${mNight.id}", true).apply()

        // 4) 업무
        note("주간 회의록", fWork, listOf(
            page("lined") { texts += TextBox(48f, 48f, 499f, "주간 회의록", 22f, "sans", bold = true); texts += TextBox(48f, 100f, 499f, "참석: 기획, 디자인, 개발\n안건: 일정 점검, 다음 분기 목표", 15f); inks += handLine(52f, 220f, 6, "pen", BLACK, 3f, 4) },
            page("lined") { inks += handLine(52f, 120f, 5, "marker", BLUE, 2.4f, 6) },
            page("lined") { inks += handLine(52f, 120f, 6, "pen", BLACK, 3f, 8) },
        ))
        note("프로젝트 일정", fWork, listOf(page("dots") {
            texts += TextBox(48f, 48f, 499f, "5월 일정", 20f, "sans", bold = true)
            inks += ink("marker", BLACK, 2f, poly(60f, 160f, 540f, 160f))
            inks += ink("marker", BLUE, 2f, poly(60f, 240f, 360f, 240f))
            inks += ink("marker", RED, 2f, poly(200f, 320f, 540f, 320f))
        }))

        // 5) 아이디어 / 수업 추가 (목록이 풍부해 보이도록 제목·페이지 수 다양)
        note("앱 아이디어 스케치", fIdea, listOf(page("plain") {
            inks += ink("pen", BLACK, 3f, ellipse(200f, 260f, 90f, 60f), pressure = true)
            inks += ink("pen", BLUE, 3f, poly(120f, 420f, 300f, 400f, 460f, 470f), pressure = true)
            inks += handLine(60f, 560f, 5, "pen", BLACK, 3f, 7)
        }, page("plain")))
        note("읽을 책 목록", fIdea, listOf(page("lined") { texts += TextBox(48f, 48f, 499f, "읽을 책\n1. 사피엔스\n2. 코스모스\n3. 총, 균, 쇠", 17f) }))
        note("영어 단어장", fClass, List(5) { n -> page("lined") { texts += TextBox(48f, 48f, 499f, "Vocabulary ${n + 1}\nabundant: 풍부한\nreluctant: 꺼리는", 16f) } })

        // 6) PDF 주석용: 안 쓴 PDF 두 쪽을 만들어 필기 가능한 노트로
        val pdfId = makePdf(store)
        val pdfPages = List(2) { Page(595f, 842f, it, "plain") }
        pdfPages[0].inks += ink("hl", GREEN_HL, 14f, poly(54f, 214f, 330f, 213f), under = true)
        pdfPages[0].inks += ink("marker", RED, 2f, poly(54f, 296f, 300f, 297f))
        pdfPages[0].inks += handLine(330f, 335f, 3, "pen", BLUE, 3f, 3)
        note("미적분 교재 (PDF)", fClass, pdfPages, pdfId)

        store.saveIndex()
        store.thumbTick++
        return made.size
    }
}
