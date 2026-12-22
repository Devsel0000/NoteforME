package com.noteforme

import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 저장 → 불러오기, 파일이 깨졌을 때, 백업 복원. 임시 폴더만 쓰고 앱 이름도 달라서(com.noteforme.itest) 실제 노트는 건드리지 않음 */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(ctx.cacheDir, "store_test")

    @Before fun setUp() { dir.deleteRecursively(); dir.mkdirs(); S.res = ctx.resources; InkTextures.init(ctx.resources) }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun <T> onMain(block: () -> T): T {
        var r: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    private fun store() = onMain { Store(dir, ctx.resources) }
    /** 저장 큐에 걸린 일이 모두 끝날 때까지 기다림 */
    private fun Store.flush() { val done = java.util.concurrent.CountDownLatch(1); launchIoSave { done.countDown() }; done.await() }
    private fun noteJson(id: String) = File(dir, "notes/$id.json")
    private val index get() = File(dir, "index.json")
    private fun File.cut() = writeBytes(readBytes().let { it.copyOf(it.size / 2) })

    private fun ink(family: String, color: Int): Ink {
        val b = MutableStrokeInputBatch()
        for (i in 0 until 40) b.add(InputToolType.STYLUS, 100f + i * 3.25f, 200f + i * i * 0.1f, i * 8L, pressure = 0.2f + i * 0.01f, tiltRadians = 0.5f + i * 0.02f)
        return Ink(Stroke(Brush.createWithColorIntArgb(familyOf(family), color, 3f, EPSILON), b), family, under = family == "hl")
    }

    private fun samplePages() = listOf(
        Page(595f, 842f, 3, "grid").apply {
            grow = true; mark = true
            inks += ink("pen", 0xFF1C1C1E.toInt()); inks += ink("hl", 0x80FFD600.toInt()); inks += ink("pencil", 0xFF1C1C1E.toInt())
            images += PageImage("a.jpg", 10f, 20f, 100f, 50f, 90f)
            texts += TextBox(40f, 60f, 300f, "첫 줄\n\"둘째\" 줄 ✨", 14f, "serif", bold = true, italic = true, lineHeight = 24f)
            tapes += Tape(1f, 2f, 30f, 12f, 0xFFFDE68A.toInt(), false, arrayListOf(1f, 2f, 3.5f, 4f))
        },
        Page(842f, 595f, -1, "dots"),
    )

    private fun Store.add(title: String, pages: List<Page> = samplePages(), pdfId: String? = null) = onMain { createForSample(title, null, pdfId, pages) }
    private fun Store.pages(m: NoteMeta) = (loadNote(m) as NoteLoad.Ok).also { assertEquals(0, it.lost) }.pages

    @Test
    fun savedNoteLoadsBackTheSame() {
        val s = store()
        val meta = s.add("왕복")
        val want = samplePages()
        val got = s.pages(meta)
        assertEquals(2, got.size)
        for ((a, b) in want.zip(got)) {
            assertEquals(listOf<Any>(a.w, a.h, a.pdfPage, a.bg, a.grow, a.mark), listOf<Any>(b.w, b.h, b.pdfPage, b.bg, b.grow, b.mark))
            assertEquals(a.inks.size, b.inks.size)
            for ((x, y) in a.inks.zip(b.inks)) {
                assertEquals(x.family to x.under, y.family to y.under)
                assertEquals(x.stroke.brush.colorIntArgb, y.stroke.brush.colorIntArgb)
                assertEquals(x.stroke.brush.size, y.stroke.brush.size, 0f)
                assertEquals(x.stroke.inputs.size, y.stroke.inputs.size)
                val p = StrokeInput(); val q = StrokeInput()
                for (i in 0 until x.stroke.inputs.size) {
                    x.stroke.inputs.populate(i, p); y.stroke.inputs.populate(i, q)
                    assertEquals(p.x, q.x, 0.006f); assertEquals(p.y, q.y, 0.006f); assertEquals(p.pressure, q.pressure, 0.006f)
                    assertEquals(p.elapsedTimeMillis, q.elapsedTimeMillis)
                    if (x.family == "pencil") assertEquals(p.tiltRadians, q.tiltRadians, 0.006f) else assertFalse(q.hasTilt) // 기울기는 쓰는 펜만 저장
                }
            }
        }
        val im = got[0].images.single(); assertEquals(listOf<Any>("a.jpg", 10f, 20f, 100f, 50f, 90f), listOf<Any>(im.file, im.x, im.y, im.w, im.h, im.rot))
        val t = got[0].texts.single(); assertEquals(listOf<Any>("첫 줄\n\"둘째\" 줄 ✨", 14f, "serif", true, true, 24f), listOf<Any>(t.text, t.size, t.fontFamily, t.bold, t.italic, t.lineHeight))
        val tp = got[0].tapes.single(); assertFalse(tp.filled); assertEquals(listOf(1f, 2f, 3.5f, 4f), tp.pts.toList())
    }

    /** 연필은 눕힐수록 넓게. 똑바로 세우거나 보통 각도로 쓰면 기울기를 모르는 옛 획과 같은 굵기 */
    @Test
    fun pencilWidensOnlyWhenLaidDown() {
        fun width(tilt: Float): Float {
            val b = MutableStrokeInputBatch()
            for (i in 0 until 40) b.add(InputToolType.STYLUS, 0f, i * 4f, i * 20L, pressure = 0.5f, tiltRadians = tilt) // 세로 획: 이 촉은 가로 폭만 넓어짐
            return Stroke(Brush.createWithColorIntArgb(familyOf("pencil"), 0xFF000000.toInt(), 6f, EPSILON), b).shape.computeBoundingBox()!!.width
        }
        val plain = width(StrokeInput.NO_TILT)
        assertEquals(plain, width(0f), 0.05f); assertEquals(plain, width(0.6f), 0.05f)
        assertTrue("눕힘 ${width(1.05f)} > 기본 $plain", width(1.05f) > plain * 1.5f)
    }

    @Test
    fun damagedNoteIsNotOpenedOrOverwritten() {
        val s = store()
        val meta = s.add("깨진 노트")
        noteJson(meta.id).cut()
        val before = noteJson(meta.id).readBytes()
        assertTrue(s.loadNote(meta) is NoteLoad.Failed)
        assertArrayEquals(before, noteJson(meta.id).readBytes())
        noteJson(meta.id).delete()
        assertTrue(s.loadNote(meta) is NoteLoad.Failed) // 파일이 아예 없을 때도 빈 노트로 열지 않음
    }

    @Test
    fun oneBadItemDoesNotLoseTheRest() {
        val s = store()
        val meta = s.add("일부 손상")
        val f = noteJson(meta.id)
        f.writeText(f.readText().replace("\"f\":\"a.jpg\"", "\"zz\":1"))
        val r = s.loadNote(meta) as NoteLoad.Ok
        assertEquals(1, r.lost)
        assertEquals(3, r.pages[0].inks.size); assertEquals(1, r.pages[0].texts.size); assertEquals(0, r.pages[0].images.size)
        assertTrue(File(dir, "notes/${meta.id}.broken.json").readText().contains("\"zz\":1"))
    }

    @Test
    fun damagedListComesBackFromCopy() {
        val s = store()
        onMain { s.folders += Folder("f1", "수업"); s.saveIndex() }
        val meta = s.add("제목 그대로", pdfId = "pdf1")
        s.flush()
        val want = s.notes.toList()
        index.cut()

        val again = store()
        assertEquals(want, again.notes.toList())
        assertEquals(listOf("수업"), again.folders.map { it.name })
        assertEquals("pdf1", again.notes.first { it.id == meta.id }.pdfId)
        assertTrue(again.recovery!!.fromCopy)
        again.flush()
        assertNull(store().recovery) // 되살린 목록이 바로 저장되어 다음 실행은 정상
    }

    @Test
    fun missingListAndCopyAreRebuiltFromNoteFiles() {
        val s = store()
        val meta = s.add("사라질 제목")
        s.flush()
        val ids = s.notes.map { it.id }.toSet()
        index.writeText("{"); File(dir, "index.copy.json").delete()
        noteJson(meta.id).copyTo(File(dir, "notes/${meta.id}.broken.json")) // 깨진 사본은 노트로 치지 않음

        val again = store()
        assertEquals(ids, again.notes.map { it.id }.toSet())
        assertEquals(2, again.notes.first { it.id == meta.id }.pages)
        assertFalse(again.recovery!!.fromCopy)
    }

    @Test
    fun olderVersionGetsACopyOnFirstStart() {
        store().flush()
        val copy = File(dir, "index.copy.json").apply { delete() }
        val s = store(); s.flush()
        assertNull(s.recovery)
        assertArrayEquals(index.readBytes(), copy.readBytes())
    }

    @Test
    fun freshInstallHasOnlyTheGuideNote() {
        val s = store()
        assertEquals(1, s.notes.size)
        assertNull(s.recovery)
    }

    @Test
    fun backupBringsDamagedNoteBackButNeverOverwritesWithDamaged() {
        val s = store()
        val hurt = s.add("깨질 노트"); val good = s.add("멀쩡한 노트")
        s.flush()
        val zip = ByteArrayOutputStream().also { s.exportBackup(it) }.toByteArray()
        noteJson(hurt.id).cut()
        val hurtBytes = noteJson(hurt.id).readBytes()
        val r = runBlocking { s.importBackup(ByteArrayInputStream(zip)) }
        assertEquals(listOf(0, 1, 0), listOf(r.added, r.updated, r.skipped)) // 백업 시각이 같아도 깨진 노트는 되살아남
        assertEquals(3, s.pages(hurt)[0].inks.size)
        assertArrayEquals(hurtBytes, File(dir, "notes/${hurt.id}.broken.json").readBytes()) // 열어 본 적 없어도 깨진 원본은 남김

        // 반대로 백업 쪽이 깨졌으면: 백업이 더 새것이라도 지금 노트를 덮지 않음
        val keep = noteJson(good.id).readBytes()
        onMain { s.update(good.copy(updated = good.updated + 1000)) }; s.flush()
        noteJson(good.id).cut()
        val badZip = ByteArrayOutputStream().also { s.exportBackup(it) }.toByteArray()
        noteJson(good.id).writeBytes(keep); onMain { s.update(good) }; s.flush()
        val r2 = runBlocking { s.importBackup(ByteArrayInputStream(badZip)) }
        assertEquals(1, r2.skipped)
        assertArrayEquals(keep, noteJson(good.id).readBytes())
    }
}
