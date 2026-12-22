package com.noteforme

import org.junit.Assert.assertEquals
import org.junit.Test

class RecoveryTest {
    private fun note(id: String, updated: Long, title: String = id) = NoteMeta(id, title, null, updated, 1, null)

    /** 지금 파일이 깨진 노트는 백업이 더 오래됐어도 백업 것으로 되살아남 */
    @Test
    fun unreadableNoteComesFromOlderBackup() {
        val cur = listOf(note("broken", 20, "지금"), note("good", 20, "지금"))
        val bak = listOf(note("broken", 10, "백업"), note("good", 10, "백업"))
        val m = mergeBackup(cur, emptyList(), bak, emptyList(), curUnreadable = setOf("broken"))
        assertEquals(listOf("백업", "지금"), m.notes.map { it.title })
        assertEquals(setOf("broken"), m.fromBackup)
        assertEquals(1, m.updated)
    }

    @Test
    fun unlistedNotesAreAppendedNewestFirst() {
        val known = listOf(note("a", 5, "제목"))
        val all = addUnlistedNotes(known, mapOf("a" to (9 to 99L), "old" to (2 to 10L), "new" to (3 to 30L)), "되살린 노트")
        assertEquals(listOf("a", "new", "old"), all.map { it.id })
        assertEquals("제목", all[0].title) // 이미 있는 노트는 그대로
        assertEquals(3, all[1].pages)
        assertEquals("되살린 노트", all[1].title)
    }
}
