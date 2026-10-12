package com.noteforme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolygonTest {
    @Test
    fun insidePolygon() {
        val square = floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)
        assertTrue(insidePolygon(5f, 5f, square))
        assertFalse(insidePolygon(15f, 5f, square))
        assertFalse(insidePolygon(-1f, 5f, square))
        // 오목한 ㄷ자: 가운데 홈은 밖
        val u = floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 7f, 10f, 7f, 3f, 3f, 3f, 3f, 10f, 0f, 10f)
        assertTrue(insidePolygon(1f, 8f, u))
        assertFalse(insidePolygon(5f, 8f, u))
    }
}
