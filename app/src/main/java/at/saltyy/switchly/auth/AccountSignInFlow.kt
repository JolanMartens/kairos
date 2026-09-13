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

package at.saltyy.switchly.auth

import android.app.Activity
import android.text.InputType
import android.util.Patterns
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import at.saltyy.switchly.R
import at.saltyy.switchly.theme.AccentColor
import at.saltyy.switchly.ui.dialog.SwitchlyDialogOption
import at.saltyy.switchly.ui.dialog.createSecureInputField
import at.saltyy.switchly.ui.dialog.showSwitchlyOptionDialog
import at.saltyy.switchly.ui.dialog.styleSwitchlyDialogButtons
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Reusable "sign in and continue" flow for features that already know why an account is needed.
 * The original action is resumed through [onSignedIn] immediately after a successful Google or E-mail/Password sign-in/create-account flow instead of making the user navigate back manually.
 */
object AccountSignInFlow {

    fun show(
        activity: Activity,
        reason: CharSequence? = null,
        allowCreateAccount: Boolean = true,
        onSignedIn: () -> Unit,
    ) {
        if (!Auth.uid().isNullOrBlank()) {
            onSignedIn()
            return
        }

        val googleAvailable = AuthRuntime.isGoogleSignInAvailable(activity)
        val options = buildList {
            if (googleAvailable) {
                add(
                    SwitchlyDialogOption(
                        title = activity.getString(R.string.settings_account_continue_google),
                        summary = activity.getString(R.string.settings_account_google_summary),
                        iconDrawable = ContextCompat.getDrawable(activity, R.drawable.google_24),
                    )
                )
            }
            add(
                SwitchlyDialogOption(
                    title = activity.getString(R.string.settings_account_sign_in_email),
                    summary = activity.getString(R.string.settings_account_email_sign_in_summary),
                    iconRes = R.drawable.mail_24,
                )
            )
            if (allowCreateAccount) {
                add(
                    SwitchlyDialogOption(
                        title = activity.getString(R.string.settings_account_action_create),
                        summary = activity.getString(R.string.settings_account_create_summary),
                        iconRes = R.drawable.account_box_24,
                    )
                )
            }
        }

        activity.showSwitchlyOptionDialog(
            title = activity.getString(R.string.settings_account_action_sign_in),
            subtitle = reason,
            options = options,
            compact = false,
            showCancelButton = true,
            widthFraction = 0.94f,
        ) { index ->
            var cursor = 0
            if (googleAvailable) {
                if (index == cursor) {
                    Auth.startSignIn(activity) { success, _ ->
                        if (success && !activity.isFinishing && !activity.isDestroyed) {
                            activity.runOnUiThread {
                                if (!activity.isFinishing && !activity.isDestroyed) onSignedIn()
                            }
                        }
                    }
                    return@showSwitchlyOptionDialog
                }
                cursor++
            }

            if (index == cursor) {
                showEmailDialog(activity, createAccount = false, onSignedIn = onSignedIn)
                return@showSwitchlyOptionDialog
            }
            cursor++

            if (allowCreateAccount && index == cursor) {
                showEmailDialog(activity, createAccount = true, onSignedIn = onSignedIn)
            }
        }
    }

    private fun showEmailDialog(
        activity: Activity,
        createAccount: Boolean,
        onSignedIn: () -> Unit,
    ) {
        val density = activity.resources.displayMetrics.density
        val margin = (24 * density).toInt()
        val spacing = (12 * density).toInt()

        val emailInput = EditText(activity).apply {
            hint = activity.getString(R.string.settings_account_email_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            backgroundTintList = AccentColor.getActiveColor(activity)
        }
        val passwordField = activity.createSecureInputField(
            hintText = activity.getString(R.string.settings_account_password_hint),
        )
        val confirmPasswordField = if (createAccount) {
            activity.createSecureInputField(
                hintText = activity.getString(R.string.settings_account_password_confirm_hint),
            )
        } else {
            null
        }

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margin, 0, margin, 0)
            addView(
                emailInput,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            addView(
                passwordField.layout,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = spacing },
            )
            confirmPasswordField?.let { field ->
                addView(
                    field.layout,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = spacing },
                )
            }
        }

        val title = if (createAccount) {
            R.string.settings_account_action_create
        } else {
            R.string.settings_account_action_sign_in
        }
        val positive = if (createAccount) {
            R.string.settings_account_create_email
        } else {
            R.string.settings_account_action_sign_in
        }

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setView(container)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(positive, null)
            .create()

        dialog.setOnShowListener {
            dialog.styleSwitchlyDialogButtons()
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
                val email = emailInput.text?.toString()?.trim().orEmpty()
                val password = passwordField.input.text?.toString().orEmpty()
                val confirmed = confirmPasswordField?.input?.text?.toString().orEmpty()

                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    Toast.makeText(activity, R.string.settings_account_invalid_email, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (password.isBlank()) {
                    Toast.makeText(activity, R.string.settings_account_password_required, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (createAccount && password.length < 8) {
                    Toast.makeText(
                        activity,
                        activity.resources.getQuantityString(
                            R.plurals.settings_account_password_min_length,
                            8,
                            8,
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@setOnClickListener
                }
                if (createAccount && password != confirmed) {
                    Toast.makeText(activity, R.string.settings_account_password_mismatch, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val positiveButton = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                positiveButton?.isEnabled = false
                val done: (Boolean, String?) -> Unit = done@{ success, _ ->
                    activity.runOnUiThread {
                        if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        positiveButton?.isEnabled = true
                        if (success) {
                            dialog.dismiss()
                            onSignedIn()
                        }
                    }
                }

                if (createAccount) {
                    Auth.createAccountWithEmail(activity, email, password, done)
                } else {
                    Auth.signInWithEmail(activity, email, password, done)
                }
            }
        }
        dialog.show()
    }
}
