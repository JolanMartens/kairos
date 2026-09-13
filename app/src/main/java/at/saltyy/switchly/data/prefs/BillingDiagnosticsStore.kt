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
 * Local, non-sensitive Billing state for support reports.
 */
object BillingDiagnosticsStore {
    private const val PREFS = "switchly_billing_diagnostics"
    private const val KEY_UPDATED = "updated"
    private const val KEY_STAGE = "stage"
    private const val KEY_READY = "ready"
    private const val KEY_PRODUCT_LOADED = "product_loaded"
    private const val KEY_INSTALLER = "installer"
    private const val KEY_RESPONSE = "response"
    private const val KEY_MESSAGE = "message"
    private const val KEY_RECONNECTS = "reconnects"
    private const val KEY_PURCHASE_REQUESTS = "purchase_requests"
    private const val KEY_DIRECT_LAUNCH_RETRIES = "direct_launch_retries"

    data class Snapshot(
        val updatedAtMillis: Long,
        val stage: String,
        val ready: Boolean,
        val productLoaded: Boolean,
        val installer: String,
        val responseCode: Int,
        val message: String,
        val reconnectCount: Int,
        val purchaseRequestCount: Int,
        val directLaunchRetryCount: Int,
    )

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordPurchaseRequested(context: Context, installer: String?) {
        val p = prefs(context)
        p.edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, "purchase_requested")
            putString(KEY_INSTALLER, installer.orEmpty().take(120))
            putInt(KEY_PURCHASE_REQUESTS, p.getInt(KEY_PURCHASE_REQUESTS, 0) + 1)
        }
    }

    fun recordSetup(context: Context, ready: Boolean, responseCode: Int, message: String?) {
        prefs(context).edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, if (ready) "billing_ready" else "billing_setup_failed")
            putBoolean(KEY_READY, ready)
            putInt(KEY_RESPONSE, responseCode)
            putString(KEY_MESSAGE, message.orEmpty().take(240))
        }
    }

    fun recordDisconnected(context: Context) {
        val p = prefs(context)
        p.edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, "billing_disconnected")
            putBoolean(KEY_READY, false)
            putInt(KEY_RECONNECTS, p.getInt(KEY_RECONNECTS, 0) + 1)
        }
    }

    fun recordProductLoaded(context: Context, loaded: Boolean, responseCode: Int = 0, message: String? = null) {
        prefs(context).edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, if (loaded) "product_loaded" else "product_missing")
            putBoolean(KEY_PRODUCT_LOADED, loaded)
            putInt(KEY_RESPONSE, responseCode)
            if (!message.isNullOrBlank()) putString(KEY_MESSAGE, message.take(240))
        }
    }

    fun recordLaunchResult(context: Context, responseCode: Int, message: String?) {
        prefs(context).edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, if (responseCode == 0) "billing_ui_launch_accepted" else "billing_ui_launch_failed")
            putInt(KEY_RESPONSE, responseCode)
            putString(KEY_MESSAGE, message.orEmpty().take(240))
        }
    }

    fun recordDirectLaunchRetry(context: Context, message: String? = null) {
        val p = prefs(context)
        p.edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, "billing_ui_direct_retry")
            putInt(KEY_DIRECT_LAUNCH_RETRIES, p.getInt(KEY_DIRECT_LAUNCH_RETRIES, 0) + 1)
            if (!message.isNullOrBlank()) putString(KEY_MESSAGE, message.take(240))
        }
    }

    fun recordStage(context: Context, stage: String, message: String? = null) {
        prefs(context).edit {
            putLong(KEY_UPDATED, System.currentTimeMillis())
            putString(KEY_STAGE, stage.take(80))
            if (!message.isNullOrBlank()) putString(KEY_MESSAGE, message.take(240))
        }
    }

    fun snapshot(context: Context): Snapshot {
        val p = prefs(context)
        return Snapshot(
            updatedAtMillis = p.getLong(KEY_UPDATED, 0L),
            stage = p.getString(KEY_STAGE, null).orEmpty(),
            ready = p.getBoolean(KEY_READY, false),
            productLoaded = p.getBoolean(KEY_PRODUCT_LOADED, false),
            installer = p.getString(KEY_INSTALLER, null).orEmpty(),
            responseCode = p.getInt(KEY_RESPONSE, 0),
            message = p.getString(KEY_MESSAGE, null).orEmpty(),
            reconnectCount = p.getInt(KEY_RECONNECTS, 0),
            purchaseRequestCount = p.getInt(KEY_PURCHASE_REQUESTS, 0),
            directLaunchRetryCount = p.getInt(KEY_DIRECT_LAUNCH_RETRIES, 0),
        )
    }
}
