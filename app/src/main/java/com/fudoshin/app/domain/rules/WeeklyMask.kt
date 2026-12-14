package com.fudoshin.app.domain.rules

import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.time.MINUTES_PER_DAY
import com.fudoshin.app.domain.time.MINUTES_PER_WEEK
import java.time.DayOfWeek
import java.util.BitSet

/**
 * The minutes of a week (Monday 00:00 = 0) during which a rule blocks its apps.
 *
 * One representation for schedules, allowed windows, windows that cross midnight and weekday
 * choices. That makes "is this edit stricter?" a plain subset check (docs/DECISIONS.md D2).
 */
class WeeklyMask private constructor(private val bits: BitSet) {

    operator fun contains(minuteOfWeek: Int): Boolean = bits[Math.floorMod(minuteOfWeek, MINUTES_PER_WEEK)]

    /** True if every blocked minute of [other] is also blocked here. */
    fun containsAll(other: WeeklyMask): Boolean {
        val missing = other.bits.clone() as BitSet
        missing.andNot(bits)
        return missing.isEmpty
    }

    /** Minutes from [minuteOfWeek] until the block ends, or null if it never ends (whole week blocked). */
    fun minutesUntilClear(minuteOfWeek: Int): Int? {
        for (offset in 0 until MINUTES_PER_WEEK) {
            if (!contains(minuteOfWeek + offset)) return offset
        }
        return null
    }

    /** Minutes from [minuteOfWeek] until a block starts, 0 if blocked now, or null if never blocked. */
    fun minutesUntilBlocked(minuteOfWeek: Int): Int? {
        for (offset in 0 until MINUTES_PER_WEEK) {
            if (contains(minuteOfWeek + offset)) return offset
        }
        return null
    }

    /**
     * The blocked stretches of one day, as minute ranges within 0 until 1440
     * (e.g. 0..419 and 1320..1439 for a 22:00–07:00 schedule).
     */
    fun blockedRangesOn(day: DayOfWeek): List<IntRange> {
        val dayStart = (day.value - 1) * MINUTES_PER_DAY
        val ranges = ArrayList<IntRange>()
        var start = -1
        for (m in 0 until MINUTES_PER_DAY) {
            val blocked = bits[dayStart + m]
            if (blocked && start < 0) start = m
            if (!blocked && start >= 0) {
                ranges += start until m
                start = -1
            }
        }
        if (start >= 0) ranges += start until MINUTES_PER_DAY
        return ranges
    }

    val isEmpty: Boolean get() = bits.isEmpty

    companion object {
        /** Mask for a SCHEDULE or ALLOWED_WINDOW rule, or null for other types or incomplete rules. */
        fun of(rule: Rule): WeeklyMask? {
            val start = rule.startMinuteOfDay ?: return null
            val end = rule.endMinuteOfDay ?: return null
            return when (rule.type) {
                RuleType.SCHEDULE -> schedule(start, end, rule.weekdays)
                RuleType.ALLOWED_WINDOW -> allowedWindow(start, end, rule.weekdays)
                RuleType.DAILY_LIMIT -> null
            }
        }

        /** Blocked inside [start, end) starting on each selected day; may run past midnight. */
        fun schedule(start: Int, end: Int, days: Set<DayOfWeek>): WeeklyMask {
            val bits = BitSet(MINUTES_PER_WEEK)
            for (day in days) setWindow(bits, day, start, end)
            return WeeklyMask(bits)
        }

        /**
         * Blocked on each selected day, except inside the allowed windows. A window that crosses
         * midnight opens on the selected day and closes the next day.
         */
        fun allowedWindow(start: Int, end: Int, days: Set<DayOfWeek>): WeeklyMask {
            val restricted = BitSet(MINUTES_PER_WEEK)
            for (day in days) {
                val dayStart = dayIndex(day) * MINUTES_PER_DAY
                restricted.set(dayStart, dayStart + MINUTES_PER_DAY)
            }
            val allowed = BitSet(MINUTES_PER_WEEK)
            for (day in days) setWindow(allowed, day, start, end)
            restricted.andNot(allowed)
            return WeeklyMask(restricted)
        }

        /** Window length in minutes; 0 when start == end (rejected by validation). */
        fun windowLength(start: Int, end: Int): Int = Math.floorMod(end - start, MINUTES_PER_DAY)

        private fun setWindow(bits: BitSet, day: DayOfWeek, start: Int, end: Int) {
            val from = dayIndex(day) * MINUTES_PER_DAY + start
            val length = windowLength(start, end)
            for (i in 0 until length) bits.set(Math.floorMod(from + i, MINUTES_PER_WEEK))
        }

        private fun dayIndex(day: DayOfWeek) = day.value - 1
    }
}
