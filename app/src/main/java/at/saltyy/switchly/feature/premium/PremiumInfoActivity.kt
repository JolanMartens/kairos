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

package at.saltyy.switchly.feature.premium

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import at.saltyy.switchly.BuildConfig
import at.saltyy.switchly.auth.AccountSignInFlow
import at.saltyy.switchly.auth.Auth
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import at.saltyy.switchly.R
import at.saltyy.switchly.data.prefs.AppLogStore
import at.saltyy.switchly.premium.PremiumManager
import at.saltyy.switchly.premium.PremiumRedeemRuntime
import at.saltyy.switchly.theme.AccentColor
import at.saltyy.switchly.ui.EdgeToEdgeUtils
import at.saltyy.switchly.ui.ThemeUtils
import at.saltyy.switchly.util.LocaleHelper
import at.saltyy.switchly.util.ReleaseDiagnostics
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton

class PremiumInfoActivity : AppCompatActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var statusTextView: TextView
    private lateinit var messageTextView: TextView
    private lateinit var thanksTextView: TextView
    private lateinit var purchaseButton: MaterialButton
    private lateinit var restoreButton: MaterialButton
    private lateinit var redeemButton: MaterialButton

    private var localizedPremiumPrice: String? = null
    private var premiumPriceLoading: Boolean = false
    private var premiumPriceLoaded: Boolean = false
    private var purchaseFlowOpening: Boolean = false
    private var purchaseFlowLeftActivity: Boolean = false
    private var activityResumed: Boolean = false

    private val purchaseRequestWatchdog = Runnable {
        if (!purchaseFlowOpening || purchaseFlowLeftActivity) {
            return@Runnable
        }

        purchaseButton.removeCallbacks(purchaseLaunchWatchdog)
        PremiumManager.cancelPendingPurchaseLaunch(resetConnection = true)
        purchaseFlowOpening = false
        purchaseFlowLeftActivity = false
        renderState()
        val message = getString(R.string.premium_purchase_request_timeout)
        AppLogStore.append(
            applicationContext,
            "Billing",
            "Purchase request timeout: Google Play Billing did not finish preparing the purchase flow"
        )
        showPurchaseMessage(message)
    }

    private val purchaseLaunchWatchdog = Runnable {
        if (!purchaseFlowOpening || !activityResumed || purchaseFlowLeftActivity) {
            return@Runnable
        }

        PremiumManager.cancelPendingPurchaseLaunch(resetConnection = true)
        purchaseFlowOpening = false
        renderState()
        val installer = ReleaseDiagnostics.snapshot(this).installerPackage
        val installedByGooglePlay = installer == GOOGLE_PLAY_INSTALLER_PACKAGE
        val message = if (!installer.isNullOrBlank() && !installedByGooglePlay) {
            getString(R.string.premium_purchase_open_timeout_non_play_install)
        } else {
            getString(R.string.premium_purchase_open_timeout)
        }
        AppLogStore.append(
            applicationContext,
            "Billing",
            "Purchase screen timeout: activity stayed resumed and Google Play UI did not open " +
                "installer=${installer ?: "-"} installedByGooglePlay=$installedByGooglePlay"
        )
        showPurchaseMessage(message)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeUtils.applyAccentTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_premium_info)

        setupToolbar()
        setupViews()
        setupButtons()
        renderState()
        loadPremiumPriceIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        activityResumed = true
        if (purchaseFlowOpening && purchaseFlowLeftActivity) {
            purchaseButton.removeCallbacks(purchaseRequestWatchdog)
            purchaseButton.removeCallbacks(purchaseLaunchWatchdog)
            PremiumManager.cancelPendingPurchaseLaunch()
            purchaseFlowOpening = false
            purchaseFlowLeftActivity = false
        }
        renderState()
        loadPremiumPriceIfNeeded()
    }

    override fun onPause() {
        if (purchaseFlowOpening) {
            purchaseFlowLeftActivity = true
        }
        activityResumed = false
        super.onPause()
    }

    override fun onDestroy() {
        purchaseButton.removeCallbacks(purchaseRequestWatchdog)
        purchaseButton.removeCallbacks(purchaseLaunchWatchdog)
        super.onDestroy()
    }

    private fun setupToolbar() {
        toolbar = findViewById(R.id.toolbar)
        EdgeToEdgeUtils.setupClassic(activity = this, toolbar = toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.setBackgroundColor(AccentColor.getToolbarColor(this))
    }

    private fun setupViews() {
        statusTextView = findViewById(R.id.tvPremiumStatus)
        messageTextView = findViewById(R.id.tvPremiumMessage)
        thanksTextView = findViewById(R.id.tvPremiumThanks)
        purchaseButton = findViewById(R.id.btnPurchasePremium)
        restoreButton = findViewById(R.id.btnRestorePurchases)
        redeemButton = findViewById(R.id.btnRedeemPremiumCode)

        purchaseButton.backgroundTintList = AccentColor.getActiveColor(this)
        purchaseButton.setTextColor(ContextCompat.getColor(this, R.color.font_white))

        restoreButton.isVisible = true
        restoreButton.strokeColor = AccentColor.getActiveColor(this)
        restoreButton.setTextColor(AccentColor.getAccentColorInt(this))

        redeemButton.isVisible = PremiumRedeemRuntime.isRedeemSupportedBuild()
        redeemButton.strokeColor = AccentColor.getActiveColor(this)
        redeemButton.setTextColor(AccentColor.getAccentColorInt(this))
    }

    private fun setupButtons() {
        purchaseButton.setOnClickListener {
            when {
                PremiumManager.isPremium(this) -> {
                    Toast.makeText(
                        this,
                        getString(R.string.premium_already_owned),
                        Toast.LENGTH_SHORT
                    ).show()
                }

                BuildConfig.SWITCHLY_EXTERNAL_PAYMENTS_ENABLED &&
                    BuildConfig.SWITCHLY_FIREBASE_ENABLED &&
                    Auth.uid().isNullOrBlank() -> {
                    showExternalCheckoutSignInDialog()
                }

                else -> startPurchaseFlow()
            }
        }

        restoreButton.setOnClickListener {
            PremiumManager.restorePurchases(this)
        }

        redeemButton.setOnClickListener {
            startActivity(Intent(this, PremiumRedeemActivity::class.java))
        }
    }

    private fun startPurchaseFlow() {
        purchaseFlowOpening = true
        purchaseFlowLeftActivity = false
        clearPurchaseMessage()
        purchaseButton.isEnabled = false
        purchaseButton.text = getString(R.string.premium_button_opening)
        purchaseButton.removeCallbacks(purchaseRequestWatchdog)
        purchaseButton.removeCallbacks(purchaseLaunchWatchdog)
        purchaseButton.postDelayed(purchaseRequestWatchdog, PURCHASE_REQUEST_TIMEOUT_MS)

        PremiumManager.launchPurchase(this, "premium_upgrade") { started, message ->
            runOnUiThread {
                purchaseButton.removeCallbacks(purchaseRequestWatchdog)
                if (started) {
                    // Start the Play-UI watchdog only after launchBillingFlow() actually accepted the request.
                    // Connection/setup/retry time must not count against the time Play gets to display its purchase sheet.
                    purchaseButton.removeCallbacks(purchaseLaunchWatchdog)
                    purchaseButton.postDelayed(
                        purchaseLaunchWatchdog,
                        PURCHASE_UI_OPEN_TIMEOUT_MS,
                    )
                } else {
                    purchaseButton.removeCallbacks(purchaseLaunchWatchdog)
                    purchaseFlowOpening = false
                    purchaseFlowLeftActivity = false
                    purchaseButton.isEnabled = true
                    renderState()
                    val fallback = getString(R.string.premium_purchase_error_generic)
                    val shownMessage = message?.takeIf { it.isNotBlank() } ?: fallback
                    showPurchaseMessage(shownMessage)
                }
            }
        }
    }

    private fun showExternalCheckoutSignInDialog() {
        AccountSignInFlow.show(
            activity = this,
            reason = getString(R.string.premium_external_sign_in_to_buy),
            onSignedIn = {
                AppLogStore.append(
                    applicationContext,
                    "ExternalPayment",
                    "Signed in from Premium checkout; continuing pending external purchase",
                )
                startPurchaseFlow()
            },
        )
    }

    private fun showPurchaseMessage(message: String) {
        messageTextView.text = message
        messageTextView.isVisible = true
    }

    private fun clearPurchaseMessage() {
        messageTextView.text = null
        messageTextView.isVisible = false
    }

    private fun loadPremiumPriceIfNeeded() {
        if (PremiumManager.isPremium(this)) {
            return
        }
        if (!BuildConfig.SWITCHLY_PLAY_BILLING_ENABLED) {
            return
        }
        if (premiumPriceLoaded || premiumPriceLoading) {
            return
        }

        premiumPriceLoading = true

        PremiumManager.loadLocalizedPremiumPrice(this) { price ->
            runOnUiThread {
                localizedPremiumPrice = price?.takeIf { it.isNotBlank() }
                premiumPriceLoaded = true
                premiumPriceLoading = false
                renderState()
            }
        }
    }

    private fun renderState() {
        val isPremium = PremiumManager.isPremium(this)

        if (isPremium) {
            clearPurchaseMessage()
            statusTextView.text = getString(R.string.premium_status_active)
            thanksTextView.text = getString(R.string.premium_source_note, PremiumManager.premiumSourceLabel(this))
            thanksTextView.isVisible = true
            purchaseButton.text = getString(R.string.premium_button_thanks)
            purchaseButton.isEnabled = false
            restoreButton.isVisible = !BuildConfig.SWITCHLY_OFFLINE_REDEEM_CODES_ENABLED
            restoreButton.text = if (BuildConfig.SWITCHLY_EXTERNAL_PAYMENTS_ENABLED) {
                getString(R.string.premium_button_manage_external)
            } else {
                getString(R.string.premium_button_restore)
            }
            redeemButton.isVisible = false
        } else {
            statusTextView.text = getString(R.string.premium_status_inactive)
            thanksTextView.text = getString(R.string.premium_needed_note)
            thanksTextView.isVisible = true

            val premiumSupportedBuild = PremiumManager.isPremiumSupportedBuild()

            if (!premiumSupportedBuild) {
                statusTextView.text = getString(R.string.premium_unavailable_offline_build)
                thanksTextView.isVisible = false
                purchaseButton.text = getString(R.string.premium_button_unavailable_offline)
                purchaseButton.isEnabled = false
                restoreButton.isVisible = false
                redeemButton.isVisible = false
                return
            }

            if (purchaseFlowOpening) {
                purchaseButton.text = getString(R.string.premium_button_opening)
                purchaseButton.isEnabled = false
            } else {
                purchaseButton.text = when {
                    BuildConfig.SWITCHLY_EXTERNAL_PAYMENTS_ENABLED ->
                        getString(R.string.premium_button_buy_external, PremiumManager.externalPaymentProviderName())
                    BuildConfig.SWITCHLY_PLAY_BILLING_ENABLED ->
                        localizedPremiumPrice?.takeIf { it.isNotBlank() }?.let { price ->
                            getString(R.string.premium_button_buy_with_price, price)
                        } ?: getString(R.string.premium_button_buy)
                    BuildConfig.SWITCHLY_OFFLINE_REDEEM_CODES_ENABLED ->
                        getString(R.string.premium_button_redeem_offline)
                    else ->
                        getString(R.string.premium_payments_unavailable)
                }
                purchaseButton.isEnabled = !BuildConfig.SWITCHLY_OFFLINE_REDEEM_CODES_ENABLED
            }

            restoreButton.isVisible = !BuildConfig.SWITCHLY_OFFLINE_REDEEM_CODES_ENABLED
            redeemButton.isVisible = PremiumRedeemRuntime.isRedeemSupportedBuild()
            restoreButton.text = if (BuildConfig.SWITCHLY_EXTERNAL_PAYMENTS_ENABLED) {
                getString(R.string.premium_button_manage_external)
            } else {
                getString(R.string.premium_button_restore)
            }
        }
    }

    private companion object {
        const val PURCHASE_REQUEST_TIMEOUT_MS = 45_000L
        const val PURCHASE_UI_OPEN_TIMEOUT_MS = 15_000L
        const val GOOGLE_PLAY_INSTALLER_PACKAGE = "com.android.vending"
    }
}
