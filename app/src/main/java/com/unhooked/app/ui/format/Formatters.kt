package com.unhooked.app.ui.format

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.os.ConfigurationCompat
import com.unhooked.app.R
import com.unhooked.app.domain.model.Rule
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.time.MILLIS_PER_MINUTE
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
