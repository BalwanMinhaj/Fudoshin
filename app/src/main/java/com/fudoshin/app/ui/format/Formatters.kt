package com.fudoshin.app.ui.format

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.os.ConfigurationCompat
import com.fudoshin.app.R
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.time.MILLIS_PER_MINUTE
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Formats times, durations, weekdays and rule summaries the way the user's phone is set up. */
class Formats(
    private val resources: Resources,
    private val locale: Locale,
    private val is24Hour: Boolean,
) {
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hma"), locale)
    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (is24Hour) "MMMdHm" else "MMMdhma"), locale)

    /** "22:00" or "10:00 PM". */
    fun minuteOfDay(minute: Int): String = timeFormatter.format(LocalTime.of(minute / 60, minute % 60))

    /** "12 Jan, 14:30" in local time. */
    fun dateTime(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dateTimeFormatter.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** "45 min", "2 h", "1 h 30 min". Rounds down to the minute. */
    fun duration(ms: Long): String = durationMinutes((ms.coerceAtLeast(0) / MILLIS_PER_MINUTE).toInt())

    fun durationMinutes(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> resources.getString(R.string.duration_minutes, m)
            m == 0 -> resources.getString(R.string.duration_hours, h)
            else -> resources.getString(R.string.duration_hours_minutes, h, m)
        }
    }

    fun days(count: Int): String = resources.getQuantityString(R.plurals.duration_days, count, count)

    /** The week in the order the user's locale uses, e.g. Monday first or Sunday first. */
    fun orderedWeek(): List<DayOfWeek> {
        val first = WeekFields.of(locale).firstDayOfWeek
        return List(7) { first.plus(it.toLong()) }
    }

    fun shortDay(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, locale)

    fun fullDay(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, locale)

    /** "Every day", "Weekdays", "Weekends", or "Mon, Wed, Fri". */
    fun weekdays(days: Set<DayOfWeek>): String = when (days) {
        DayOfWeek.entries.toSet() -> resources.getString(R.string.weekdays_every_day)
        WORKDAYS -> resources.getString(R.string.weekdays_weekdays)
        WEEKEND -> resources.getString(R.string.weekdays_weekends)
        else -> orderedWeek().filter { it in days }.joinToString(", ") { shortDay(it) }
    }

    /** "30 min a day · Weekdays", "Blocked 22:00–07:00 · Every day". */
    fun ruleSummary(rule: Rule): String {
        val what = when (rule.type) {
            RuleType.DAILY_LIMIT -> resources.getString(R.string.rule_summary_limit, durationMinutes(rule.dailyLimitMinutes ?: 0))
            RuleType.SCHEDULE -> resources.getString(R.string.rule_summary_schedule, time(rule.startMinuteOfDay), time(rule.endMinuteOfDay))
            RuleType.ALLOWED_WINDOW -> resources.getString(R.string.rule_summary_window, time(rule.startMinuteOfDay), time(rule.endMinuteOfDay))
        }
        return resources.getString(R.string.rule_summary_joined, what, weekdays(rule.weekdays))
    }

    /** A default rule name from its apps: "Instagram", "Instagram, YouTube", "Instagram, YouTube +2". */
    fun ruleName(labels: List<String>): String = when (labels.size) {
        0 -> ""
        1 -> labels[0]
        2 -> resources.getString(R.string.rule_name_two, labels[0], labels[1])
        else -> resources.getString(R.string.rule_name_more, labels[0], labels[1], labels.size - 2)
    }

    /** A time left: "12 min", "3 h 20 min", "6 d 4 h". Rounds up to the next minute, so it never shows 0 while running. */
    fun remaining(ms: Long): String {
        val totalMinutes = ((ms.coerceAtLeast(0) + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE).toInt()
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        return when {
            days == 0 -> durationMinutes(totalMinutes)
            hours == 0 -> resources.getString(R.string.duration_days, days)
            else -> resources.getString(R.string.duration_days_hours, days, hours)
        }
    }

    /** "1 d 23:12:08", or "23:12:08" under a day: the block screen's live countdown. Rounds up. */
    fun countdown(ms: Long): String {
        val seconds = (ms.coerceAtLeast(0) + 999) / 1000
        val days = (seconds / 86_400).toInt()
        val clock = String.format(locale, "%02d:%02d:%02d", seconds % 86_400 / 3600, seconds % 3600 / 60, seconds % 60)
        return if (days > 0) resources.getString(R.string.countdown_days, days, clock) else clock
    }

    /** "07:00" if [epochMs] is today, else "Tue 07:00". */
    fun timeSoon(epochMs: Long, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(epochMs).atZone(zone)
        val time = minuteOfDay(at.hour * 60 + at.minute)
        val sameDay = at.toLocalDate() == Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return if (sameDay) time else resources.getString(R.string.status_time_other_day, shortDay(at.dayOfWeek), time)
    }

    /** "Instagram", "Instagram and YouTube", "Instagram, YouTube and 2 more apps". */
    fun appsPhrase(labels: List<String>): String = when (labels.size) {
        0 -> resources.getString(R.string.apps_none)
        1 -> resources.getString(R.string.apps_one, labels[0])
        2 -> resources.getString(R.string.apps_two, labels[0], labels[1])
        else -> resources.getQuantityString(R.plurals.apps_more, labels.size - 2, labels[0], labels[1], labels.size - 2)
    }

    /** "every day", "on weekdays", "at weekends", "on Mon, Wed". */
    fun daysPhrase(days: Set<DayOfWeek>): String = when (days) {
        DayOfWeek.entries.toSet() -> resources.getString(R.string.days_phrase_every_day)
        WORKDAYS -> resources.getString(R.string.days_phrase_weekdays)
        WEEKEND -> resources.getString(R.string.days_phrase_weekends)
        else -> resources.getString(R.string.days_phrase_list, orderedWeek().filter { it in days }.joinToString(", ") { shortDay(it) })
    }

    /**
     * The rule in plain words, as sentences: what is blocked, when, and on which days.
     * [labels] are the app names, in display order.
     */
    fun explain(rule: Rule, labels: List<String>): List<String> {
        val apps = appsPhrase(labels)
        val count = labels.size.coerceAtLeast(2) // "The apps you choose" takes the plural verb
        val quantity = if (labels.size == 1) 1 else count
        val days = daysPhrase(rule.weekdays)
        return when (rule.type) {
            RuleType.DAILY_LIMIT -> listOf(
                resources.getQuantityString(R.plurals.explain_limit, quantity, apps, durationMinutes(rule.dailyLimitMinutes ?: 0), days),
                resources.getString(R.string.explain_warning),
            )
            RuleType.SCHEDULE, RuleType.ALLOWED_WINDOW -> {
                val start = rule.startMinuteOfDay ?: 0
                val end = rule.endMinuteOfDay ?: 0
                val endText = if (end <= start) resources.getString(R.string.time_next_day, minuteOfDay(end)) else minuteOfDay(end)
                val plural = if (rule.type == RuleType.SCHEDULE) R.plurals.explain_schedule else R.plurals.explain_window
                val first = resources.getQuantityString(plural, quantity, apps, minuteOfDay(start), endText, days)
                val allDays = rule.weekdays == DayOfWeek.entries.toSet()
                if (rule.type == RuleType.ALLOWED_WINDOW && !allDays) {
                    listOf(first, resources.getString(R.string.explain_other_days_free))
                } else {
                    listOf(first)
                }
            }
        }
    }

    /** "22:00 to 07:00" style list of a day's blocked stretches, for screen readers. */
    fun ranges(ranges: List<IntRange>): String = ranges.joinToString(", ") {
        resources.getString(R.string.timeline_range, minuteOfDay(it.first), minuteOfDay((it.last + 1) % (24 * 60)))
    }

    private fun time(minute: Int?): String = minute?.let(::minuteOfDay) ?: "–"

    companion object {
        val WORKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

        fun from(context: Context): Formats = Formats(
            resources = context.resources,
            locale = ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault(),
            is24Hour = DateFormat.is24HourFormat(context),
        )
    }
}

@Composable
fun formats(): Formats {
    val configuration = LocalConfiguration.current
    val resources = LocalResources.current
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(configuration, resources, is24Hour) {
        Formats(
            resources = resources,
            locale = ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault(),
            is24Hour = is24Hour,
        )
    }
}
