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
import androidx.preference.PreferenceManager

/**
 * Optional policy for users who intentionally want an active Temporary Disable or
 * Emergency Unlock pause to also unlock protection configuration. Safety default: off.
 */
object TemporaryPauseProtectionEditStore {
    const val KEY_ALLOW_PROTECTION_CHANGES_DURING_TEMPORARY_PAUSES =
        "pref_allow_protection_changes_during_temporary_pauses"

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ALLOW_PROTECTION_CHANGES_DURING_TEMPORARY_PAUSES, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit {
            putBoolean(KEY_ALLOW_PROTECTION_CHANGES_DURING_TEMPORARY_PAUSES, enabled)
        }
    }

    fun isActivePause(context: Context): Boolean {
        return SwitchModeStore.getTemporaryRemainingMillis(context) > 0L ||
            EmergencyBypassStore.isActive(context)
    }

    fun allowsProtectionChanges(context: Context): Boolean =
        isEnabled(context) && isActivePause(context)

    fun canEnableWhileFullyDisabled(context: Context): Boolean {
        return !SwitchModeStore.isEnabled(context) &&
            !SwitchModeStore.isBaseEnabled(context) &&
            !SwitchModeStore.hasActiveTemporaryOverride(context) &&
            !EmergencyBypassStore.isActive(context) &&
            !EmergencyBypassStore.isPaused(context)
    }
}
