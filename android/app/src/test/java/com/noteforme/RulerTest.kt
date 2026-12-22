package com.noteforme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulerTest {
    // 가운데 (500, 500), 가로 1200, 세로 220, 기울이지 않은 자: 위 가장자리 390, 아래 610
    private fun at(x: Float, y: Float, locked: Int = 0) = projectToRulerEdge(x, y, 500f, 500f, 0f, 600f, 110f, locked)

    @Test
    fun strokeStartedOnBodyFollowsNearestEdge() {
        assertEquals(Triple(300f, 390f, 1), at(300f, 480f))
        assertEquals(Triple(300f, 610f, 2), at(300f, 520f))
    }

    @Test
    fun strokeStaysOnItsEdgeWhileOverBody() = assertEquals(1, at(300f, 600f, locked = 1)!!.third)

    @Test
    fun farFromRulerIsFree() {
        assertNull(at(300f, 300f))
        assertNull(at(300f, 260f, locked = 1))
        assertNull(at(1200f, 500f))
    }
}
