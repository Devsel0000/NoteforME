package com.noteforme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OrphanImagesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val now = 1_000_000_000L
    private fun img(dir: File, name: String, age: Long = 3_600_000L) = File(dir, name).apply { writeText("x"); setLastModified(now - age) }

    @Test
    fun onlyUnreferencedOldImagesAreOrphans() {
        val imgs = tmp.newFolder("images"); val notes = tmp.newFolder("notes")
        img(imgs, "used.jpg"); img(imgs, "orphan.jpg"); img(imgs, "fresh.jpg", age = 1_000L); img(imgs, "broken.png")
        File(notes, "a.json").writeText("""{"pages":[{"images":[{"f":"used.jpg"}]}]}""")
        File(notes, "b.broken.json").writeText("깨진 JSON broken.png") // 깨진 파일의 사진도 남아야 함
        assertEquals(listOf("orphan.jpg"), findOrphanImages(imgs, notes, now).map { it.name })
    }

    @Test
    fun unreadableNotesFolderDeletesNothing() {
        val imgs = tmp.newFolder("images"); img(imgs, "a.jpg")
        assertThrows(IllegalStateException::class.java) { findOrphanImages(imgs, File(tmp.root, "none"), now) }
    }
}
