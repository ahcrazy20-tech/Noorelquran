package com.example.smoke

import com.example.daily.HubUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HubUseTest {
    @Test
    fun pinsComeFirstAndNothingIsShownTwice() {
        var u = HubUse()
        listOf("a", "b", "c", "d", "e", "f", "g", "b").forEach { u = u.opened(it) }
        assertEquals(listOf("b", "g", "f", "e", "d", "c"), u.near)
        u = u.togglePin("a").togglePin("g")
        assertEquals(listOf("a", "g", "b", "f", "e", "d"), u.near)
        assertEquals(listOf("g"), u.togglePin("a").pinned)
    }

    @Test
    fun theListsStayShort() {
        var u = HubUse()
        repeat(50) { u = u.opened("x$it").togglePin("x$it") }
        assertEquals(HubUse.KEPT, u.recent.size)
        assertEquals(HubUse.MOST_PINS, u.pinned.size)
        assertTrue(u.near.containsAll(u.pinned))
    }
}
