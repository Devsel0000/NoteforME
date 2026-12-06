package com.noteforme

import org.junit.Assert.assertEquals
import org.junit.Test

class DecodeTextTest {
    @Test
    fun decodeText() {
        val s = "한글 메모\n둘째 줄"
        assertEquals(s, decodeText(s.toByteArray(Charsets.UTF_8)))
        assertEquals(s, decodeText(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + s.toByteArray(Charsets.UTF_8))) // BOM
        assertEquals(s, decodeText(s.toByteArray(charset("MS949")))) // 윈도우 메모장 한글
    }
}
