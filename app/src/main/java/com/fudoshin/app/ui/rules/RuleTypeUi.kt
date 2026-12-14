package com.fudoshin.app.ui.rules

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon
import com.fudoshin.app.R
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.rules.RuleProblem

/** Icon, shape and words for each rule type. */
data class RuleTypeUi(
    val icon: ImageVector,
    val shape: RoundedPolygon,
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val example: Int,
)

val RuleType.ui: RuleTypeUi
    get() = when (this) {
        RuleType.DAILY_LIMIT -> RuleTypeUi(
            Icons.Outlined.HourglassBottom, MaterialShapes.Cookie6Sided,
            R.string.rule_type_daily_limit, R.string.rule_type_daily_limit_body, R.string.rule_type_daily_limit_example,
        )
        RuleType.SCHEDULE -> RuleTypeUi(
            Icons.Outlined.Bedtime, MaterialShapes.Clover4Leaf,
            R.string.rule_type_schedule, R.string.rule_type_schedule_body, R.string.rule_type_schedule_example,
        )
        RuleType.ALLOWED_WINDOW -> RuleTypeUi(
            Icons.Outlined.EventAvailable, MaterialShapes.Sunny,
            R.string.rule_type_window, R.string.rule_type_window_body, R.string.rule_type_window_example,
        )
    }

/** A short, calm message for each refusal (spec §3.1: "rejected with a clear message"). */
@get:StringRes
val RuleProblem.message: Int
    get() = when (this) {
        RuleProblem.NO_APPS -> R.string.problem_no_apps
        RuleProblem.NO_WEEKDAYS -> R.string.problem_no_weekdays
        RuleProblem.MISSING_LIMIT, RuleProblem.LIMIT_OUT_OF_RANGE -> R.string.problem_limit
        RuleProblem.MISSING_TIMES, RuleProblem.TIME_OUT_OF_RANGE -> R.string.problem_times
        RuleProblem.START_EQUALS_END -> R.string.problem_same_time
        RuleProblem.LOCKED_CANNOT_DELETE -> R.string.problem_locked_delete
        RuleProblem.LOCKED_CANNOT_PAUSE -> R.string.problem_locked_pause
        RuleProblem.LOCKED_TYPE_CHANGED -> R.string.problem_locked_type
        RuleProblem.LOCKED_APPS_REMOVED -> R.string.problem_locked_apps
        RuleProblem.LOCKED_LIMIT_RAISED -> R.string.problem_locked_limit
        RuleProblem.LOCKED_DAYS_REMOVED -> R.string.problem_locked_days
        RuleProblem.LOCKED_TIME_LOOSENED -> R.string.problem_locked_time
        RuleProblem.LOCKED_LOCK_SHORTENED -> R.string.problem_locked_lock
        RuleProblem.FILTER_OFF -> R.string.problem_ct_filter_off
    }
