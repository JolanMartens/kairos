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
import androidx.core.content.edit

/** Persists app rules. The config lives in the shared prefs that backups cover; running timers stay on this device. */
object AppRulesStore {
    private const val PREFS = "switchly_prefs"
    const val KEY_CONFIG = "app_rules_config_json"
    private const val PREFS_RUNTIME = "app_rules_runtime"

    @Volatile
    private var cached: Pair<String?, AppRulesConfig> = null to AppRulesConfig()

    fun get(context: Context): AppRulesConfig {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CONFIG, null)
        // Compare with the stored text so a restored backup is picked up as well.
        cached.let { (text, config) -> if (text == raw) return config }
        return AppRulesConfig.fromJson(raw).also { cached = raw to it }
    }

    fun update(context: Context, change: (AppRulesConfig) -> AppRulesConfig) {
        val json = change(get(context)).toJson()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_CONFIG, json) }
    }

    fun timerState(context: Context, pkg: String): TimerState {
        val sp = context.getSharedPreferences(PREFS_RUNTIME, Context.MODE_PRIVATE)
        return TimerState(
            usedMs = sp.getLong("used_$pkg", 0L),
            lastSeenAt = sp.getLong("seen_$pkg", 0L),
            lockedUntil = sp.getLong("locked_$pkg", 0L),
        )
    }

    fun setTimerState(context: Context, pkg: String, state: TimerState) {
        context.getSharedPreferences(PREFS_RUNTIME, Context.MODE_PRIVATE).edit {
            putLong("used_$pkg", state.usedMs)
            putLong("seen_$pkg", state.lastSeenAt)
            putLong("locked_$pkg", state.lockedUntil)
        }
    }
}
