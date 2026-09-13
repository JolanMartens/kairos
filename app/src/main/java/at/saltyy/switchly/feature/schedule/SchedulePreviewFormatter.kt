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

package at.saltyy.switchly.feature.schedule

import android.content.Context
import at.saltyy.switchly.R
import at.saltyy.switchly.data.prefs.ScheduleStore
import java.util.Locale

/**
 * Reusable confirmation text for current schedules and future 2.3.x automation rules.
 */
object SchedulePreviewFormatter {
    fun describe(context: Context, schedule: ScheduleStore.Schedule): String = buildString {
        append(context.getString(R.string.schedules_preview_profile)).append(": ").append(schedule.profile.ifBlank { "-" }).append('\n')
        append(context.getString(R.string.schedules_preview_action)).append(": ").append(actionLabel(context, schedule.action)).append('\n')
        append(context.getString(R.string.schedules_preview_when)).append(": ").append(triggerLabel(context, schedule)).append('\n')
        append(context.getString(R.string.schedules_preview_time)).append(": ").append(timeLabel(schedule))
        if (schedule.note.isNotBlank()) {
            append("\n").append(context.getString(R.string.schedules_preview_note)).append(": ").append(schedule.note)
        }
    }

    private fun actionLabel(context: Context, action: ScheduleStore.Action): String = context.getString(
        when (action) {
            ScheduleStore.Action.ENABLE -> R.string.schedules_action_enable
            ScheduleStore.Action.DISABLE -> R.string.schedules_action_disable
            ScheduleStore.Action.TOGGLE -> R.string.schedules_action_toggle
            ScheduleStore.Action.ENABLE_AND_DISABLE -> R.string.schedules_action_enable_disable
            ScheduleStore.Action.DISABLE_AND_ENABLE -> R.string.schedules_action_disable_enable
        }
    )

    private fun triggerLabel(context: Context, schedule: ScheduleStore.Schedule): String = when {
        schedule.wifiSsid != null -> context.getString(R.string.schedules_preview_wifi_fmt, schedule.wifiSsid)
        schedule.btDeviceName != null -> context.getString(R.string.schedules_preview_bt_fmt, schedule.btDeviceName)
        schedule.isLocationSchedule() -> context.getString(R.string.schedules_preview_location_fmt, schedule.locationLabel ?: "Location")
        schedule.type == ScheduleStore.Type.ONE_TIME -> context.getString(R.string.schedules_preview_once)
        else -> context.getString(R.string.schedules_preview_weekly)
    }

    private fun timeLabel(schedule: ScheduleStore.Schedule): String {
        fun format(minutes: Int): String = String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)
        return if (schedule.endMinutes != schedule.startMinutes) {
            "${format(schedule.startMinutes)}-${format(schedule.endMinutes)}"
        } else {
            format(schedule.startMinutes)
        }
    }
}
