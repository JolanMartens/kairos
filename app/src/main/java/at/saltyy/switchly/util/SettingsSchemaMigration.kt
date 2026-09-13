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

package at.saltyy.switchly.util

import android.content.Context
import androidx.core.content.edit
import at.saltyy.switchly.data.prefs.DiagnosticsTimelineStore

/**
 * Versioned migration gate for 2.3.x settings additions.
 * Feature-specific stores can keep their own migrations, while this gives the app one durable schema marker.
 */
object SettingsSchemaMigration {
    const val CURRENT_SCHEMA_VERSION = 230
    private const val PREFS = "switchly_prefs"
    private const val KEY_SCHEMA_VERSION = "settings_schema_version"

    data class Result(val from: Int, val to: Int, val changed: Boolean)

    @Synchronized
    fun ensureCurrent(context: Context): Result {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val from = prefs.getInt(KEY_SCHEMA_VERSION, 0)
        if (from >= CURRENT_SCHEMA_VERSION) return Result(from, from, false)

        // 2.3.0 introduces the top-level schema marker. Existing per-feature migrations remain authoritative.
        prefs.edit { putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION) }
        DiagnosticsTimelineStore.record(
            context,
            "Migration",
            "Settings schema migrated",
            "from=$from to=$CURRENT_SCHEMA_VERSION",
        )
        return Result(from, CURRENT_SCHEMA_VERSION, true)
    }

    fun currentStoredVersion(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_SCHEMA_VERSION, 0)
}
