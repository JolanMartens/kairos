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

package at.saltyy.switchly.feature.settings

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.text.InputType
import android.text.format.DateUtils
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import at.saltyy.switchly.R
import at.saltyy.switchly.blocking.BlockingRuntime
import at.saltyy.switchly.data.prefs.AutomationModeStore
import at.saltyy.switchly.data.prefs.SwitchModeStore
import at.saltyy.switchly.feature.about.AdvancedModeActivity
import at.saltyy.switchly.feature.about.TilesInfoActivity
import at.saltyy.switchly.feature.premium.PremiumInfoActivity
import at.saltyy.switchly.premium.PremiumManager
import at.saltyy.switchly.receiver.DPMReceiver
import at.saltyy.switchly.ui.LockedUi
import at.saltyy.switchly.ui.dialog.showAccented
import at.saltyy.switchly.ui.dialog.styleSwitchlyDialogButtons
import at.saltyy.switchly.util.EditingLockGuard
import at.saltyy.switchly.util.ProtectionChangeGate
import at.saltyy.switchly.util.ProtectionFeedback
import java.util.Locale

class AdvancedProtectionActivity : TilesInfoActivity() {

    override fun screenTitle(): String = getString(R.string.advanced_protection_title)

    override fun onResume() {
        super.onResume()
        refreshTiles()
    }

    override fun tiles(): List<Tile> {
        val accessibilityActive = BlockingRuntime.isAccessibilityActive(this)
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, DPMReceiver::class.java)
        val uninstallProtectionActive = dpm?.isAdminActive(admin) == true ||
            dpm?.isDeviceOwnerApp(packageName) == true ||
            dpm?.isProfileOwnerApp(packageName) == true
        val protectionEnabled = SwitchModeStore.isEnabled(this)
        val broadSettingsGuard = AutomationModeStore.isUninstallFrictionEnabled(this)

        val delayMinutes = ProtectionChangeGate.getDelayMinutes(this)
        val delayLabel = delayLabel(delayMinutes)
        val delaySummary = if (delayMinutes <= 0) {
            getString(R.string.protection_change_delay_summary_off)
        } else {
            getString(R.string.protection_change_delay_summary_on, delayLabel)
        }
        val pendingCount = ProtectionChangeGate.pendingCount(this)
        val locked = EditingLockGuard.isLocked(this)
        val pendingSummary = if (pendingCount <= 0) {
            getString(R.string.protection_pending_changes_none)
        } else {
            resources.getQuantityString(
                R.plurals.protection_pending_changes_count,
                pendingCount,
                pendingCount,
            ) + "\n" + getString(R.string.protection_pending_changes_open)
        }

        return listOf(
            Tile(
                title = getString(R.string.advanced_protection_accessibility_title),
                subtitle = getString(
                    if (accessibilityActive) R.string.advanced_protection_accessibility_active
                    else R.string.advanced_protection_accessibility_inactive
                ),
                sectionTitle = getString(R.string.advanced_protection_section_status),
                iconRes = R.drawable.security_24,
                subtitleColorRes = if (accessibilityActive) R.color.accent_default_green else null,
                subtitleAlpha = if (accessibilityActive) 1f else null,
                // Recovery must remain reachable even if Switchly itself is enabled but Accessibility was disabled externally.
                onClick = { startActivity(Intent(this, PermissionsActivity::class.java)) },
                enableLongPressCopy = false,
            ),
            Tile(
                title = getString(R.string.advanced_protection_uninstall_title),
                subtitle = getString(
                    if (uninstallProtectionActive) R.string.advanced_protection_uninstall_active
                    else R.string.advanced_protection_uninstall_inactive
                ),
                sectionTitle = getString(R.string.advanced_protection_section_status),
                iconRes = R.drawable.lock_24,
                subtitleColorRes = if (uninstallProtectionActive) R.color.accent_default_green else null,
                subtitleAlpha = if (uninstallProtectionActive) 1f else null,
                onClick = {
                    if (locked) {
                        EditingLockGuard.showLockedDialog(this, R.string.edit_locked_currently_active_body)
                    } else {
                        startActivity(Intent(this, AppLockSettingsActivity::class.java))
                    }
                },
                rowAlpha = if (locked) LockedUi.cardAlpha(this) else 1f,
                enableLongPressCopy = false,
            ),
            Tile(
                title = getString(R.string.advanced_protection_settings_guard_title),
                subtitle = getString(
                    when {
                        !protectionEnabled -> R.string.advanced_protection_settings_guard_ready
                        broadSettingsGuard -> R.string.advanced_protection_settings_guard_active
                        else -> R.string.advanced_protection_settings_guard_accessibility_only
                    }
                ),
                sectionTitle = getString(R.string.advanced_protection_section_status),
                iconRes = R.drawable.tune_24,
                subtitleColorRes = if (protectionEnabled) R.color.accent_default_green else null,
                subtitleAlpha = if (protectionEnabled) 1f else null,
                // Status-only: setup is owned by the Uninstall protection entry above, so tapping this row no longer opens the exact same App Lock page twice.
                onClick = null,
                enableLongPressCopy = false,
            ),
            Tile(
                title = getString(R.string.advanced_protection_diagnostics_title),
                subtitle = resources.getQuantityString(
                    R.plurals.advanced_protection_diagnostics_summary,
                    pendingCount,
                    getString(if (protectionEnabled) R.string.advanced_protection_state_on else R.string.advanced_protection_state_off),
                    getString(if (accessibilityActive) R.string.advanced_protection_state_active else R.string.advanced_protection_state_inactive),
                    pendingCount,
                ),
                sectionTitle = getString(R.string.advanced_protection_section_status),
                iconRes = R.drawable.info_24,
                onClick = { showProtectionDiagnosticsDialog() },
                enableLongPressCopy = false,
            ),
            Tile(
                title = getString(R.string.protection_change_delay_title),
                subtitle = delaySummary,
                sectionTitle = getString(R.string.advanced_protection_section_changes),
                iconRes = R.drawable.timer_24,
                onClick = { showDelayDialog() },
                enableLongPressCopy = false,
            ),
            Tile(
                title = getString(R.string.protection_pending_changes_title),
                subtitle = pendingSummary,
                sectionTitle = getString(R.string.advanced_protection_section_changes),
                iconRes = R.drawable.schedule_24,
                onClick = if (pendingCount > 0) ({ showPendingChangesDialog() }) else null,
                enableLongPressCopy = false,
            ),
            Tile(
                title = getString(R.string.advanced_protection_adb_title),
                subtitle = getString(R.string.advanced_protection_adb_summary),
                sectionTitle = getString(R.string.advanced_protection_section_privileged),
                iconRes = R.drawable.developer_mode_24,
                onClick = {
                    if (locked) {
                        EditingLockGuard.showLockedDialog(this, R.string.edit_locked_currently_active_body)
                    } else {
                        startActivity(Intent(this, AdvancedModeActivity::class.java))
                    }
                },
                rowAlpha = if (locked) LockedUi.cardAlpha(this) else 1f,
                enableLongPressCopy = false,
            ),
        )
    }

    private fun showProtectionDiagnosticsDialog() {
        val protectionEnabled = SwitchModeStore.isEnabled(this)
        val accessibilityActive = BlockingRuntime.isAccessibilityActive(this)
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, DPMReceiver::class.java)
        val uninstallProtectionActive = dpm?.isAdminActive(admin) == true ||
            dpm?.isDeviceOwnerApp(packageName) == true ||
            dpm?.isProfileOwnerApp(packageName) == true
        val delay = delayLabel(ProtectionChangeGate.getDelayMinutes(this))
        val pending = ProtectionChangeGate.pendingCount(this)
        val pendingLabel = resources.getQuantityString(
            R.plurals.protection_pending_changes_count,
            pending,
            pending,
        )
        val message = buildString {
            append(getString(R.string.app_name)).append(": ")
                .append(getString(if (protectionEnabled) R.string.advanced_protection_state_on else R.string.advanced_protection_state_off))
            append("\n")
            append(getString(R.string.advanced_protection_accessibility_title)).append(": ")
                .append(getString(if (accessibilityActive) R.string.advanced_protection_state_active else R.string.advanced_protection_state_inactive))
            append("\n")
            append(getString(R.string.advanced_protection_uninstall_title)).append(": ")
                .append(getString(if (uninstallProtectionActive) R.string.advanced_protection_state_active else R.string.advanced_protection_state_inactive))
            append("\n")
            append(getString(R.string.protection_change_delay_title)).append(": ").append(delay)
            append("\n")
            append(getString(R.string.protection_pending_changes_title)).append(": ").append(pendingLabel)
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.advanced_protection_diagnostics_title)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .showAccented()
    }

    private fun showDelayDialog() {
        val presets = ProtectionChangeGate.delayOptionsMinutes
        val current = ProtectionChangeGate.getDelayMinutes(this)
        val isPremium = PremiumManager.isPremium(this)
        val customLabel = if (isPremium) {
            getString(R.string.protection_change_delay_custom)
        } else {
            getString(R.string.protection_change_delay_custom_premium)
        }
        val labels = (presets.map(::delayLabel) + customLabel).toTypedArray()
        val selectedIndex = presets.indexOf(current).takeIf { it >= 0 } ?: presets.size

        AlertDialog.Builder(this)
            .setTitle(R.string.protection_change_delay_title)
            .setSingleChoiceItems(labels, selectedIndex) { dialog, which ->
                if (which == presets.size) {
                    dialog.dismiss()
                    if (isPremium) {
                        showCustomDelayDialog(current)
                    } else {
                        showCustomDelayPremiumDialog()
                    }
                    return@setSingleChoiceItems
                }

                val requested = presets.getOrNull(which) ?: return@setSingleChoiceItems
                if (ProtectionChangeGate.setDelayMinutes(this, requested)) {
                    dialog.dismiss()
                    refreshTiles()
                } else {
                    ProtectionFeedback.showInfo(this, R.string.protection_change_delay_title, R.string.protection_change_delay_locked)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .showAccented()
    }

    private fun showCustomDelayPremiumDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.protection_change_delay_custom_premium_title)
            .setMessage(R.string.protection_change_delay_custom_premium_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.usage_details_premium_action) { _, _ ->
                startActivity(Intent(this, PremiumInfoActivity::class.java))
            }
            .showAccented()
    }

    private fun showCustomDelayDialog(currentMinutes: Int) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.protection_change_delay_custom_hint)
            if (!ProtectionChangeGate.isPresetDelayMinutes(currentMinutes) && currentMinutes > 0) {
                setText(String.format(Locale.ROOT, "%d", currentMinutes))
                setSelection(text.length)
            }
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val horizontal = (20 * resources.displayMetrics.density).toInt()
            val top = (8 * resources.displayMetrics.density).toInt()
            setPadding(horizontal, top, horizontal, 0)
            addView(
                input,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.protection_change_delay_custom_title)
            .setMessage(R.string.protection_change_delay_custom_message)
            .setView(container)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, null)
            .create()

        dialog.setOnShowListener {
            dialog.styleSwitchlyDialogButtons()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val minutes = input.text?.toString()?.trim()?.toIntOrNull()
                if (minutes == null || minutes !in 1..ProtectionChangeGate.MAX_CUSTOM_DELAY_MINUTES) {
                    Toast.makeText(this, R.string.protection_change_delay_custom_invalid, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (ProtectionChangeGate.setDelayMinutes(this, minutes)) {
                    dialog.dismiss()
                    refreshTiles()
                } else {
                    ProtectionFeedback.showInfo(this, R.string.protection_change_delay_title, R.string.protection_change_delay_locked)
                }
            }
        }
        dialog.show()
    }

    private fun showPendingChangesDialog() {
        val changes = ProtectionChangeGate.pendingChanges(this)
        if (changes.isEmpty()) {
            refreshTiles()
            return
        }
        val now = System.currentTimeMillis()
        val labels = changes.map { change ->
            val relative = DateUtils.getRelativeTimeSpanString(
                change.executeAtMs,
                now,
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE,
            )
            "${pendingChangeLabel(change)}\n$relative"
        }.toTypedArray()

        val canApplyNow = ProtectionChangeGate.canApplyPendingNow(this)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.protection_pending_changes_title)
            .setItems(labels) { _, which ->
                changes.getOrNull(which)?.let(::showPendingChangeActionsDialog)
            }
            .setNeutralButton(R.string.protection_pending_cancel_action) { _, _ ->
                showCancelAllPendingDialog()
            }
            .setNegativeButton(R.string.close, null)

        if (canApplyNow) {
            dialog.setPositiveButton(R.string.protection_pending_apply_all_action) { _, _ ->
                showApplyAllPendingDialog()
            }
        }
        dialog.showAccented()
    }

    private fun showPendingChangeActionsDialog(change: ProtectionChangeGate.PendingChange) {
        val canApplyNow = ProtectionChangeGate.canApplyPendingNow(this)
        val dialog = AlertDialog.Builder(this)
            .setTitle(
                if (canApplyNow) R.string.protection_pending_apply_one_title
                else R.string.protection_pending_cancel_one_title
            )
            .setMessage(pendingChangeLabel(change))
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.protection_pending_cancel_one_action) { _, _ ->
                if (ProtectionChangeGate.cancelPending(this, change.id)) {
                    refreshTiles()
                    ProtectionFeedback.showInfo(
                        this,
                        R.string.protection_pending_changes_title,
                        R.string.protection_pending_cancel_one_done,
                    )
                }
            }

        if (canApplyNow) {
            dialog.setPositiveButton(R.string.protection_pending_apply_one_action) { _, _ ->
                val applied = ProtectionChangeGate.applyPendingNow(this, change.id)
                refreshTiles()
                ProtectionFeedback.showInfo(
                    this,
                    R.string.protection_pending_changes_title,
                    if (applied) R.string.protection_pending_apply_one_done
                    else R.string.protection_pending_apply_failed,
                )
            }
        }
        dialog.showAccented()
    }

    private fun showApplyAllPendingDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.protection_pending_apply_all_title)
            .setMessage(R.string.protection_pending_apply_all_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.protection_pending_apply_all_action) { _, _ ->
                val applied = ProtectionChangeGate.applyAllPendingNow(this)
                refreshTiles()
                ProtectionFeedback.showInfo(
                    this,
                    R.string.protection_pending_changes_title,
                    if (applied > 0) R.string.protection_pending_apply_all_done
                    else R.string.protection_pending_apply_failed,
                )
            }
            .showAccented()
    }

    private fun showCancelAllPendingDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.protection_pending_cancel_title)
            .setMessage(R.string.protection_pending_cancel_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.protection_pending_cancel_action) { _, _ ->
                ProtectionChangeGate.cancelAllPending(this)
                refreshTiles()
                ProtectionFeedback.showInfo(
                    this,
                    R.string.protection_pending_changes_title,
                    R.string.protection_pending_cancelled,
                )
            }
            .showAccented()
    }

    private fun pendingChangeLabel(change: ProtectionChangeGate.PendingChange): String {
        val profile = change.data.optString("profile").ifBlank { "-" }
        return when (change.type) {
            "app_selection" -> getString(R.string.protection_pending_item_app_rules, profile)
            "in_app_selection" -> {
                val key = change.data.optString("baseKey").ifBlank { profile }
                getString(R.string.protection_pending_item_in_app, key)
            }
            "website_remove", "website_enabled" -> {
                val rule = change.data.optString("rule").ifBlank { profile }
                getString(R.string.protection_pending_item_website, rule)
            }
            "app_limits" -> {
                val packageName = change.data.optString("packageName")
                val label = runCatching {
                    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
                }.getOrDefault(packageName.ifBlank { profile })
                getString(R.string.protection_pending_item_app_limits, label)
            }
            else -> getString(R.string.protection_pending_item_unknown)
        }
    }


    private fun delayLabel(minutes: Int): String = when (minutes) {
        0 -> getString(R.string.protection_change_delay_off)
        15 -> getString(R.string.protection_change_delay_15m)
        60 -> getString(R.string.protection_change_delay_1h)
        360 -> getString(R.string.protection_change_delay_6h)
        1_440 -> getString(R.string.protection_change_delay_24h)
        else -> when {
            minutes > 0 && minutes % 1_440 == 0 -> {
                val days = minutes / 1_440
                resources.getQuantityString(R.plurals.protection_change_delay_days_value, days, days)
            }
            minutes > 0 && minutes % 60 == 0 -> {
                val hours = minutes / 60
                resources.getQuantityString(R.plurals.protection_change_delay_hours_value, hours, hours)
            }
            minutes > 0 -> resources.getQuantityString(
                R.plurals.protection_change_delay_minutes_value,
                minutes,
                minutes,
            )
            else -> getString(R.string.protection_change_delay_off)
        }
    }
}
