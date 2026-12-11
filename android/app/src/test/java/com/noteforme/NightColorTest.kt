package com.noteforme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NightColorTest {
    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    @Test
    fun nightColor() {
        val black = nightColor(0xFF000000.toInt())
        assertTrue(r(black) > 200 && g(black) > 200 && b(black) > 200) // 검정 → 밝게
        assertEquals(0xFF1C1C1C.toInt(), nightColor(0xFFFFFFFF.toInt())) // 흰 종이 → 야간 종이색 근처

        val red = nightColor(0xFFD63B2F.toInt())
        assertTrue(r(red) > g(red) + 40 && r(red) > b(red) + 40) // 빨강은 빨간 계열

        val yellow = nightColor(0xFFFFD600.toInt())
        assertTrue(r(yellow) > b(yellow) + 40 && g(yellow) > b(yellow) + 30) // 노랑은 노란 계열 (빨강·초록 > 파랑)

        assertEquals(0x73, nightColor(0x73FFD600) ushr 24) // 형광펜 투명도 유지
    }
}
