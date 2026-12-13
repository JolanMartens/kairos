/*
 * Switchly
 * Copyright (C) 2025-2026 Saltyy
 * Copyright (C) 2026 Switchly Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package at.saltyy.switchly.apprules

import android.content.Context
import at.saltyy.switchly.R
import at.saltyy.switchly.util.TimeFormatPrefs
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

/** User-facing wording shared by the block screen and the App rules screen. */
object AppRulesText {

    fun blockTitle(context: Context, block: AppRulesEnforcer.Block): String = when (block) {
        is AppRulesEnforcer.Block.Timer -> context.getString(R.string.app_timers_block_title_timer)
        is AppRulesEnforcer.Block.Hours -> context.getString(R.string.app_timers_block_title_hours)
    }

    fun blockMessage(context: Context, label: String, block: AppRulesEnforcer.Block): String {
        val time = availableAt(context, block.until)
        return when (block) {
            is AppRulesEnforcer.Block.Timer -> context.getString(
                R.string.app_timers_block_message_timer,
                minutes(context, block.rule.allowedMinutes),
                label,
                time,
            )
            is AppRulesEnforcer.Block.Hours ->
                context.getString(R.string.app_timers_block_message_hours, label, time)
        }
    }

    fun timerStarted(context: Context, label: String, remainingMs: Long): String {
        val remaining = ((remainingMs + 59_999L) / 60_000L).toInt()
        return context.getString(R.string.app_timers_timer_started, label, minutes(context, remaining))
    }

    fun timerSummary(context: Context, rule: TimerRule): String = context.getString(
        R.string.app_timers_timer_summary,
        minutes(context, rule.allowedMinutes),
        minutes(context, rule.lockoutMinutes),
    )

    fun hoursSummary(context: Context, rule: HoursRule): String = context.getString(
        R.string.app_timers_hours_summary,
        TimeFormatPrefs.formatMinutesOfDay(context, rule.startMinutes),
        TimeFormatPrefs.formatMinutesOfDay(context, rule.endMinutes),
        days(context, rule.daysMask),
    )

    /** [index] 0 is Monday, matching [HoursRule.daysMask]. */
    fun dayName(context: Context, index: Int): String =
        DayOfWeek.of(index + 1).getDisplayName(TextStyle.SHORT, context.resources.configuration.locales[0])

    /** Time of day, with the weekday in front when it is not today. */
    fun availableAt(context: Context, until: Long): String {
        // Round up: a lockout ending at 14:35:20 is not over yet at 14:35.
        val local = Instant.ofEpochMilli(until + 59_999L).atZone(ZoneId.systemDefault())
        val time = TimeFormatPrefs.formatMinutesOfDay(context, local.hour * 60 + local.minute)
        return if (local.toLocalDate() == LocalDate.now()) {
            time
        } else {
            "${dayName(context, local.dayOfWeek.value - 1)} $time"
        }
    }

    private fun minutes(context: Context, count: Int): String =
        context.resources.getQuantityString(R.plurals.app_timers_minutes, count, count)

    private fun days(context: Context, mask: Int): String =
        if (mask == HoursRule.ALL_DAYS) {
            context.getString(R.string.app_timers_every_day)
        } else {
            (0..6).filter { mask and (1 shl it) != 0 }.joinToString(", ") { dayName(context, it) }
        }
}
