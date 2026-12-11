package com.noteforme

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupMergeTest {
    private fun note(id: String, updated: Long, title: String = id, trashed: Long = 0L) = NoteMeta(id, title, null, updated, 1, null, trashed)

    @Test
    fun mergeBackup() {
        val cur = listOf(note("a", 10, "현재 A"), note("b", 20, "현재 B"), note("only", 5))
        val bak = listOf(note("a", 15, "백업 A", trashed = 15), note("b", 18, "백업 B"), note("new", 1))
        val m = mergeBackup(cur, listOf(Folder("f1", "지금")), bak, listOf(Folder("f1", "백업"), Folder("f2", "새 폴더")))

        val byId = m.notes.associateBy { it.id }
        assertEquals(listOf("a", "b", "only", "new"), m.notes.map { it.id })
        assertEquals("백업 A", byId["a"]!!.title) // 백업이 더 새로움 → trashed까지 백업 것
        assertEquals(15L, byId["a"]!!.trashed)
        assertEquals("현재 B", byId["b"]!!.title) // 지금 것이 더 새로움
        assertEquals(setOf("a", "new"), m.fromBackup)
        assertEquals(1, m.added)
        assertEquals(1, m.updated)
        assertEquals(listOf(Folder("f1", "지금"), Folder("f2", "새 폴더")), m.folders)
    }

    @Test
    fun missingFolderGoesToRoot() {
        val bak = listOf(NoteMeta("x", "x", "gone", 1, 1, null, 0L))
        val m = mergeBackup(emptyList(), emptyList(), bak, emptyList())
        assertEquals(null, m.notes[0].folderId)
    }
}
