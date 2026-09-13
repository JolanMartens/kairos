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

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import at.saltyy.switchly.BuildConfig
import at.saltyy.switchly.blocking.BlockingRuntime
import at.saltyy.switchly.data.prefs.AutomationModeStore
import at.saltyy.switchly.data.prefs.ProfileRuleModeStore
import at.saltyy.switchly.data.prefs.ProfileStore
import at.saltyy.switchly.security.AppLockStore
import at.saltyy.switchly.receiver.DPMReceiver
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Safe, non-content Crashlytics context.
 * Profile names are never uploaded; only a short one-way hash is used.
 */
object CrashlyticsContext {
    private val executor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "SwitchlyCrashContext").apply { isDaemon = true }
        }
    }

    fun syncAsync(context: Context, reason: String) {
        if (!BuildConfig.SWITCHLY_FIREBASE_ENABLED) return
        val appContext = context.applicationContext
        executor.execute { runCatching { sync(appContext, reason) } }
    }

    private fun sync(context: Context, reason: String) {
        val crash = FirebaseCrashlytics.getInstance()
        val protection = ProtectionStateProvider.snapshot(context)
        val profile = ProfileStore.getCurrent(context).orEmpty()
        val runtime = BlockingRuntime.getRuntimeDiagnostics(context)
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, DPMReceiver::class.java)
        val managedState = when {
            dpm?.isDeviceOwnerApp(context.packageName) == true -> "device_owner"
            dpm?.isProfileOwnerApp(context.packageName) == true -> "profile_owner"
            dpm?.isAdminActive(admin) == true -> "device_admin"
            else -> "standard"
        }

        crash.setCustomKey("apk_variant", BuildConfig.SWITCHLY_APK_VARIANT)
        crash.setCustomKey("release_channel", BuildConfig.SWITCHLY_RELEASE_CHANNEL)
        crash.setCustomKey("android_sdk", Build.VERSION.SDK_INT)
        crash.setCustomKey("device_manufacturer", Build.MANUFACTURER.take(40))
        crash.setCustomKey("device_model", Build.MODEL.take(60))
        crash.setCustomKey("protection_state", protection.state.name.lowercase())
        crash.setCustomKey("switchly_enabled", protection.effectiveEnabled)
        crash.setCustomKey("switchly_base_enabled", protection.baseEnabled)
        crash.setCustomKey("blocking_expected", protection.blockingExpected)
        crash.setCustomKey("control_mode", AutomationModeStore.getMode(context).raw)
        crash.setCustomKey("active_profile_hash", if (profile.isBlank()) "none" else shortHash(profile))
        crash.setCustomKey(
            "active_profile_rule_mode",
            if (profile.isBlank()) "none" else ProfileRuleModeStore.getMode(context, profile),
        )
        crash.setCustomKey("accessibility_active", runtime.accessibilityActive)
        crash.setCustomKey("strict_protection", AppLockStore.isStrictProtectionEnabled(context))
        crash.setCustomKey("managed_protection_state", managedState)
        crash.setCustomKey("device_admin_active", dpm?.isAdminActive(admin) == true)
        crash.setCustomKey("managed_uninstall_block", ManagedDevicePolicyHelper.isSelfUninstallBlocked(context) == true)
        crash.setCustomKey("settings_schema", SettingsSchemaMigration.currentStoredVersion(context))
        crash.setCustomKey("context_sync_reason", reason.take(60))
    }

    private fun shortHash(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .take(6)
        .joinToString("") { "%02x".format(it) }
}
