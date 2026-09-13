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
import at.saltyy.switchly.data.prefs.ProfileStore

/**
 * Compatibility facade for older call sites. New protection-sensitive writes should go through [ProtectionChangeGate].
 */
object ProtectionEditPolicy {
    fun canTightenActiveProfile(context: Context, profile: String?): Boolean =
        canEditProfileWhileLocked(context, profile, allowInactiveProfile = false)

    private fun canEditProfileWhileLocked(
        context: Context,
        profile: String?,
        allowInactiveProfile: Boolean,
    ): Boolean {
        if (!EditingLockGuard.isLocked(context)) return true
        if (profile.isNullOrBlank()) return false
        return allowInactiveProfile || ProfileStore.getCurrent(context) == profile
    }

    fun canChangeSelection(
        context: Context,
        profile: String?,
        allowMode: Boolean,
        currentlySelected: Boolean,
        requestedSelected: Boolean,
        allowInactiveProfile: Boolean = false,
    ): Boolean {
        if (!canEditProfileWhileLocked(context, profile, allowInactiveProfile)) return false
        return ProtectionChangeGate.canInteractWithAppSelection(
            context = context,
            allowMode = allowMode,
            currentlySelected = currentlySelected,
            requestedSelected = requestedSelected,
        )
    }

    fun canSaveSelection(
        context: Context,
        profile: String?,
        allowMode: Boolean,
        original: Set<String>,
        requested: Set<String>,
        allowInactiveProfile: Boolean = false,
    ): Boolean {
        if (!canEditProfileWhileLocked(context, profile, allowInactiveProfile)) return false
        return ProtectionChangeGate.appSelectionDecision(context, allowMode, original, requested) !=
            ProtectionChangeGate.Decision.DENY
    }

    fun canAddBlockedWebsite(context: Context, profile: String?, allowMode: Boolean): Boolean {
        if (!EditingLockGuard.isLocked(context)) return true
        return canTightenActiveProfile(context, profile) && !allowMode
    }
}
