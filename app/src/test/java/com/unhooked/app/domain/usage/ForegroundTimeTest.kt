package com.unhooked.app.domain.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundTimeTest {

    private fun resumed(pkg: String, t: Long) = ForegroundEvent(pkg, t, resumed = true)
    private fun paused(pkg: String, t: Long) = ForegroundEvent(pkg, t, resumed = false)

    @Test
    fun `adds up separate sessions`() {
        val events = listOf(
            resumed("a", 100), paused("a", 200),
            resumed("b", 200), paused("b", 250),
            resumed("a", 300), paused("a", 350),
        )
        assertEquals(mapOf("a" to 150L, "b" to 50L), ForegroundTime.fromEvents(events, 0, 1_000))
    }

    @Test
    fun `app open since before midnight counts from midnight`() {
        assertEquals(mapOf("a" to 40L), ForegroundTime.fromEvents(listOf(paused("a", 140)), 100, 1_000))
    }

    @Test
    fun `app still open counts until now`() {
        assertEquals(mapOf("a" to 300L), ForegroundTime.fromEvents(listOf(resumed("a", 700)), 0, 1_000))
    }

    @Test
    fun `moving between screens of one app isn't counted twice`() {
        val events = listOf(resumed("a", 100), resumed("a", 150), paused("a", 200))
        assertEquals(mapOf("a" to 100L), ForegroundTime.fromEvents(events, 0, 1_000))
    }

    @Test
    fun `a stray pause after a session adds nothing`() {
        val events = listOf(resumed("a", 100), paused("a", 200), paused("a", 300))
        assertEquals(mapOf("a" to 100L), ForegroundTime.fromEvents(events, 0, 1_000))
    }

    @Test
    fun `events after now are ignored`() {
        val events = listOf(resumed("a", 900), paused("a", 1_200))
        assertEquals(mapOf("a" to 100L), ForegroundTime.fromEvents(events, 0, 1_000))
    }

    @Test
    fun `empty range gives nothing`() {
        assertTrue(ForegroundTime.fromEvents(listOf(resumed("a", 5)), 10, 10).isEmpty())
    }
}
