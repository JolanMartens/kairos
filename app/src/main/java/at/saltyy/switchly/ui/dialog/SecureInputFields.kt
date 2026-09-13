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

package at.saltyy.switchly.ui.dialog

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

data class SecureInputField(
    val layout: TextInputLayout,
    val input: TextInputEditText,
)

fun Context.createSecureInputField(
    hintText: CharSequence,
    numeric: Boolean = false,
): SecureInputField {
    val layout = TextInputLayout(this).apply {
        hint = hintText
        boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
    }
    val input = TextInputEditText(this).apply {
        inputType = if (numeric) {
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        // Password input variations can switch to a monospace typeface on some Android builds.
        // Keep PIN/password dialogs visually consistent with the rest of Switchly.
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        isSingleLine = true
    }
    layout.addView(
        input,
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ),
    )
    return SecureInputField(layout, input)
}

fun Context.createSecureInputContainer(
    vararg fields: SecureInputField,
): LinearLayout {
    val density = resources.displayMetrics.density
    val horizontalPadding = (24 * density).toInt()
    val spacing = (12 * density).toInt()
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(horizontalPadding, 0, horizontalPadding, 0)
        fields.forEachIndexed { index, field ->
            addView(
                field.layout,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (index > 0) topMargin = spacing
                },
            )
        }
    }
}
