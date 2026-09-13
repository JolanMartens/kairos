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

package at.saltyy.switchly.data.prefs

import android.content.Context
import androidx.core.content.edit

/**
 * 2.3.x feature switches.
 * Experimental functionality can be staged without coupling it to release builds.
 */
object FeatureFlagStore {
    private const val PREFS = "switchly_feature_flags"

    enum class Flag(val key: String, val defaultEnabled: Boolean) {
        DIAGNOSTIC_TIMELINE("diagnostic_timeline", true),
        AUTOMATION_SAVE_PREVIEW("automation_save_preview", true),
        AUTOMATION_ENGINE_V2("automation_engine_v2", false),
        CONTINUOUS_USAGE_TRIGGER("continuous_usage_trigger", false),
    }

    fun isEnabled(context: Context, flag: Flag): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(flag.key, flag.defaultEnabled)

    fun setEnabled(context: Context, flag: Flag, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(flag.key, enabled)
        }
        DiagnosticsTimelineStore.record(context, "FeatureFlag", flag.key, "enabled=$enabled")
    }

    fun snapshot(context: Context): Map<Flag, Boolean> =
        Flag.entries.associateWith { isEnabled(context, it) }
}
