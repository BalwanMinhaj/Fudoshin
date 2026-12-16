package com.fudoshin.app.domain.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UsageCounterTest {

    private val day = LocalDate.of(2026, 12, 14)

    @Test
    fun `time goes to the app that was in front`() {
        val counter = UsageCounter()
        counter.startDay(day, emptyMap())
        counter.advance(1_000, "insta")
        counter.advance(3_000, "insta")
        counter.advance(5_000, "yt")
        counter.advance(6_000, null)
        counter.advance(60_000, "insta")

        assertEquals(mapOf("insta" to 4_000L, "yt" to 1_000L), counter.totals())
    }

    @Test
    fun `a long gap counts as one capped step`() {
        val counter = UsageCounter(maxStepMs = 5_000)
        counter.startDay(day, emptyMap())
        counter.advance(0, "insta")
        counter.advance(600_000, "insta")
        assertEquals(5_000L, counter.totals()["insta"])
    }

    @Test
    fun `saved totals are the starting point and pending holds only new time`() {
        val counter = UsageCounter()
        counter.startDay(day, mapOf("insta" to 60_000L))
        counter.advance(0, "insta")
        counter.advance(2_000, "insta")

        assertEquals(62_000L, counter.totals()["insta"])
        assertEquals(mapOf("insta" to 2_000L), counter.takePending())
        assertTrue(counter.takePending().isEmpty())
    }

    @Test
    fun `a new day starts from its own totals`() {
        val counter = UsageCounter()
        counter.startDay(day, emptyMap())
        counter.advance(0, "insta")
        counter.advance(2_000, "insta")
        counter.startDay(day.plusDays(1), emptyMap())
        counter.advance(4_000, "insta")

        assertEquals(day.plusDays(1), counter.date)
        assertEquals(mapOf("insta" to 2_000L), counter.totals())
    }

    @Test
    fun `elapsed going backwards counts nothing`() {
        val counter = UsageCounter()
        counter.startDay(day, emptyMap())
        counter.advance(10_000, "insta")
        counter.advance(5_000, "insta")
        assertTrue(counter.totals().isEmpty())
    }

    @Test
    fun `time can count for an app and its Shorts at once`() {
        val counter = UsageCounter()
        counter.startDay(day, emptyMap())
        counter.advance(0, setOf("yt"))
        counter.advance(2_000, setOf("yt", "yt:shorts"))
        counter.advance(5_000, setOf("yt"))
        counter.advance(6_000, emptySet())

        assertEquals(mapOf("yt" to 6_000L, "yt:shorts" to 3_000L), counter.totals())
        assertEquals(mapOf("yt" to 6_000L, "yt:shorts" to 3_000L), counter.takePending())
    }
}
