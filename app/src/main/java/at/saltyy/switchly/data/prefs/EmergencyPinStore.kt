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

// Persists and retrieves emergency pin state.
object EmergencyPinStore {
    private const val PREFS = "switchly_prefs"
    private const val KEY_EMERGENCY_PIN = "pref_emergency_pin"

    private val legacyKeys = listOf(
        "emergency_pin",
        "pref_emergency_unlock_pin",
        "emergency_unlock_pin"
    )

    private val allKnownKeys = listOf(KEY_EMERGENCY_PIN) + legacyKeys

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun defaultPrefs(ctx: Context) = PreferenceManager.getDefaultSharedPreferences(ctx)

    private fun readString(sp: android.content.SharedPreferences, key: String): String? =
        runCatching { sp.getString(key, null) }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }

    fun getPin(ctx: Context): String? {
        val appPrefs = prefs(ctx)
        val defaults = defaultPrefs(ctx)
        val candidates = buildList {
            allKnownKeys.forEach { key -> add(readString(appPrefs, key)) }
            allKnownKeys.forEach { key -> add(readString(defaults, key)) }
        }

        val resolved = candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
        if (!resolved.isNullOrBlank()) {
            // Canonicalize old installs into one app-private key and remove every legacy/defaul copy so a stale migration value cannot reappear after a later PIN change/reset.
            appPrefs.edit(commit = true) {
                putString(KEY_EMERGENCY_PIN, resolved)
                legacyKeys.forEach { key -> remove(key) }
            }
            defaults.edit(commit = true) {
                allKnownKeys.forEach { key -> remove(key) }
            }
        }
        return resolved
    }

    fun hasPin(ctx: Context): Boolean = !getPin(ctx).isNullOrBlank()

    fun setPin(ctx: Context, pin: String) {
        val clean = pin.trim()
        if (clean.isBlank()) return

        // Always clean all historical locations when saving a new PIN.
        defaultPrefs(ctx).edit(commit = true) {
            allKnownKeys.forEach { key -> remove(key) }
        }
        prefs(ctx).edit(commit = true) {
            putString(KEY_EMERGENCY_PIN, clean)
            legacyKeys.forEach { key -> remove(key) }
        }
    }

    fun matchesPin(ctx: Context, enteredPin: String): Boolean {
        val expected = getPin(ctx).orEmpty()
        return expected.isNotBlank() && expected == enteredPin.trim()
    }

    /**
     * Recovery is intentionally only available when protection is genuinely off.
     * A temporary disable/Emergency Unlock window must never become a PIN-reset bypass.
     */
    fun canResetWithoutCurrentPin(ctx: Context): Boolean {
        return !SwitchModeStore.isBaseEnabled(ctx) &&
            !SwitchModeStore.hasActiveTemporaryOverride(ctx) &&
            !EmergencyBypassStore.isActive(ctx) &&
            !EmergencyBypassStore.isPaused(ctx)
    }

    fun resetPinWhenFullyDisabled(ctx: Context, newPin: String): Boolean {
        val clean = newPin.trim()
        if (clean.length < 4 || !canResetWithoutCurrentPin(ctx)) return false

        clearAllKnownPinValues(ctx)
        setPin(ctx, clean)
        return true
    }

    private fun clearAllKnownPinValues(ctx: Context) {
        prefs(ctx).edit(commit = true) {
            allKnownKeys.forEach { key -> remove(key) }
        }
        defaultPrefs(ctx).edit(commit = true) {
            allKnownKeys.forEach { key -> remove(key) }
        }
    }
}
