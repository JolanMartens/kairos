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

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import at.saltyy.switchly.R
import at.saltyy.switchly.apprules.AppRulesConfig
import at.saltyy.switchly.apprules.AppRulesEnforcer
import at.saltyy.switchly.apprules.AppRulesStore
import at.saltyy.switchly.apprules.AppRulesText
import at.saltyy.switchly.apprules.HoursRule
import at.saltyy.switchly.apprules.TimerRule
import at.saltyy.switchly.blocking.BlockingRuntime
import at.saltyy.switchly.blocking.OemAccessibilityKeepAlive
import at.saltyy.switchly.data.prefs.IgnoredUsageAppsStore
import at.saltyy.switchly.data.prefs.ProfileStore
import at.saltyy.switchly.theme.AccentColor
import at.saltyy.switchly.theme.CustomAccentApplier
import at.saltyy.switchly.ui.EdgeToEdgeUtils
import at.saltyy.switchly.ui.ThemeUtils
import at.saltyy.switchly.ui.dialog.Dialogs
import at.saltyy.switchly.ui.dialog.showAccented
import at.saltyy.switchly.util.AppBlockSafety
import at.saltyy.switchly.util.LocaleHelper
import at.saltyy.switchly.util.TimeFormatPrefs
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Per-app timers with a lockout, and blocked hours. A rule cannot be changed while it is blocking its app. */
class AppRulesActivity : AppCompatActivity() {

    private data class AppItem(val pkg: String, val label: String, val icon: Drawable?)

    private lateinit var timerSwitch: SwitchMaterial
    private lateinit var hoursSwitch: SwitchMaterial

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeUtils.applyAccentTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_rules)
        CustomAccentApplier.applyIfNeeded(this)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        toolbar.setBackgroundColor(AccentColor.getToolbarColor(this))
        EdgeToEdgeUtils.setupClassic(activity = this, toolbar = toolbar)

        timerSwitch = findViewById(R.id.appRulesTimerSwitch)
        hoursSwitch = findViewById(R.id.appRulesHoursSwitch)
        CustomAccentApplier.tintSwitch(timerSwitch)
        CustomAccentApplier.tintSwitch(hoursSwitch)

        findViewById<View>(R.id.appRulesAccessibility).setOnClickListener {
            startActivity(
                Intent(this, PermissionsActivity::class.java)
                    .putExtra(PermissionsActivity.EXTRA_FOCUS_SECTION, PermissionsActivity.SECTION_CORE)
            )
        }
        timerSwitch.setOnClickListener {
            val on = timerSwitch.isChecked
            val blocking = AppRulesStore.get(this).timerRules.firstNotNullOfOrNull { rule ->
                AppRulesEnforcer.timerBlockedUntil(this, rule)?.let { rule.pkg to it }
            }
            setFeature(on, blocking) { it.copy(timerEnabled = on) }
        }
        hoursSwitch.setOnClickListener {
            val on = hoursSwitch.isChecked
            val blocking = AppRulesStore.get(this).hoursRules.firstNotNullOfOrNull { rule ->
                AppRulesEnforcer.hoursBlockedUntil(this, rule)?.let { rule.pkg to it }
            }
            setFeature(on, blocking) { it.copy(hoursEnabled = on) }
        }
        findViewById<View>(R.id.appRulesTimerAdd).setOnClickListener {
            val used = AppRulesStore.get(this).timerRules.map { it.pkg }.toSet()
            pickApp(exclude = used) { pkg -> editTimer(TimerRule(pkg), isNew = true) }
        }
        findViewById<View>(R.id.appRulesHoursAdd).setOnClickListener {
            // An app may have several windows, so nothing is excluded here.
            pickApp(exclude = emptySet()) { pkg ->
                editHours(
                    HoursRule(System.currentTimeMillis(), pkg, HoursRule.ALL_DAYS, 22 * 60, 7 * 60),
                    isNew = true,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val config = AppRulesStore.get(this)
        findViewById<View>(R.id.appRulesAccessibility).isVisible =
            (config.timerEnabled || config.hoursEnabled) && !BlockingRuntime.isAccessibilityEnabledInSettings(this)

        timerSwitch.isChecked = config.timerEnabled
        hoursSwitch.isChecked = config.hoursEnabled
        findViewById<View>(R.id.appRulesTimerSection).isVisible = config.timerEnabled
        findViewById<View>(R.id.appRulesHoursSection).isVisible = config.hoursEnabled

        val timerRows = findViewById<LinearLayout>(R.id.appRulesTimerRows)
        timerRows.removeAllViews()
        config.timerRules.forEach { rule ->
            addRow(
                parent = timerRows,
                pkg = rule.pkg,
                summary = AppRulesText.timerSummary(this, rule),
                blockedUntil = { AppRulesEnforcer.timerBlockedUntil(this, rule) },
                edit = { editTimer(rule, isNew = false) },
            )
        }
        val hoursRows = findViewById<LinearLayout>(R.id.appRulesHoursRows)
        hoursRows.removeAllViews()
        config.hoursRules.forEach { rule ->
            addRow(
                parent = hoursRows,
                pkg = rule.pkg,
                summary = AppRulesText.hoursSummary(this, rule),
                blockedUntil = { AppRulesEnforcer.hoursBlockedUntil(this, rule) },
                edit = { editHours(rule, isNew = false) },
            )
        }
    }

    private fun addRow(
        parent: LinearLayout,
        pkg: String,
        summary: String,
        blockedUntil: () -> Long?,
        edit: () -> Unit,
    ) {
        val row = layoutInflater.inflate(R.layout.row_app_rule, parent, false)
        bindRow(row, AppItem(pkg, labelOf(pkg), iconOf(pkg)), summary, blockedUntil())
        row.setOnClickListener {
            // Ask again: the rule may have started or stopped blocking since the list was drawn.
            val until = blockedUntil()
            if (until != null) showRuleLocked(until) else edit()
        }
        parent.addView(row)
    }

    private fun bindRow(row: View, app: AppItem, summary: String?, blockedUntil: Long?) {
        row.findViewById<ImageView>(R.id.appRuleIcon).setImageDrawable(app.icon)
        row.findViewById<TextView>(R.id.appRuleName).text = app.label
        row.findViewById<TextView>(R.id.appRuleSummary).apply {
            text = summary
            isVisible = summary != null
        }
        row.findViewById<TextView>(R.id.appRuleBlocked).apply {
            text = blockedUntil?.let {
                getString(R.string.app_timers_blocked_until, AppRulesText.availableAt(context, it))
            }
            setTextColor(AccentColor.getAccentColorInt(context))
            isVisible = blockedUntil != null
        }
    }

    private fun setFeature(on: Boolean, blocking: Pair<String, Long>?, change: (AppRulesConfig) -> AppRulesConfig) {
        if (!on && blocking != null) {
            val (pkg, until) = blocking
            showLocked(
                getString(R.string.app_timers_locked_switch, labelOf(pkg), AppRulesText.availableAt(this, until))
            )
            render()
            return
        }
        save(change)
    }

    private fun save(change: (AppRulesConfig) -> AppRulesConfig) {
        AppRulesStore.update(this, change)
        OemAccessibilityKeepAlive.sync(this)
        render()
    }

    private fun showRuleLocked(until: Long) {
        showLocked(getString(R.string.app_timers_locked_rule, AppRulesText.availableAt(this, until)))
    }

    private fun showLocked(message: String) {
        Dialogs.builder(this)
            .setTitle(R.string.app_timers_locked_title)
            .setMessage(message)
            .setIcon(R.drawable.lock_24)
            .setPositiveButton(R.string.ok, null)
            .showAccented()
    }

    private fun editTimer(rule: TimerRule, isNew: Boolean) {
        val view = layoutInflater.inflate(R.layout.dialog_app_rule_timer, FrameLayout(this), false)
        val allowed = view.findViewById<TextInputEditText>(R.id.appRuleAllowed)
        val lockout = view.findViewById<TextInputEditText>(R.id.appRuleLockout)
        allowed.setText(rule.allowedMinutes.toString())
        lockout.setText(rule.lockoutMinutes.toString())

        fun readMinutes(field: TextInputEditText, layoutId: Int): Int? {
            val value = field.text?.toString()?.toIntOrNull()?.takeIf { it in 1..TimerRule.MAX_MINUTES }
            view.findViewById<TextInputLayout>(layoutId).error =
                if (value == null) getString(R.string.app_timers_minutes_error) else null
            return value
        }

        showEditor(
            title = labelOf(rule.pkg),
            view = view,
            isNew = isNew,
            blockedUntil = { AppRulesEnforcer.timerBlockedUntil(this, rule) },
            onDelete = { save { c -> c.copy(timerRules = c.timerRules.filterNot { it.pkg == rule.pkg }) } },
            onSave = onSave@{
                val allowedMinutes = readMinutes(allowed, R.id.appRuleAllowedLayout)
                val lockoutMinutes = readMinutes(lockout, R.id.appRuleLockoutLayout)
                if (allowedMinutes == null || lockoutMinutes == null) return@onSave false
                val updated = TimerRule(rule.pkg, allowedMinutes, lockoutMinutes)
                save { c ->
                    c.copy(
                        timerRules = if (isNew) {
                            c.timerRules.filterNot { it.pkg == rule.pkg } + updated
                        } else {
                            c.timerRules.map { if (it.pkg == rule.pkg) updated else it }
                        }
                    )
                }
                true
            },
        )
    }

    private fun editHours(rule: HoursRule, isNew: Boolean) {
        val view = layoutInflater.inflate(R.layout.dialog_app_rule_hours, FrameLayout(this), false)
        val startButton = view.findViewById<MaterialButton>(R.id.appRuleStart)
        val endButton = view.findViewById<MaterialButton>(R.id.appRuleEnd)
        val dayGroup = view.findViewById<ChipGroup>(R.id.appRuleDays)
        val error = view.findViewById<TextView>(R.id.appRuleHoursError)
        var start = rule.startMinutes
        var end = rule.endMinutes

        fun showTimes() {
            startButton.text = getString(R.string.app_timers_start_fmt, TimeFormatPrefs.formatMinutesOfDay(this, start))
            endButton.text = getString(R.string.app_timers_end_fmt, TimeFormatPrefs.formatMinutesOfDay(this, end))
        }
        showTimes()
        startButton.setOnClickListener {
            pickTime(start) {
                start = it
                showTimes()
            }
        }
        endButton.setOnClickListener {
            pickTime(end) {
                end = it
                showTimes()
            }
        }
        repeat(7) { day ->
            dayGroup.addView(
                Chip(this).apply {
                    id = View.generateViewId()
                    text = AppRulesText.dayName(context, day)
                    isCheckable = true
                    isChecked = rule.daysMask and (1 shl day) != 0
                }
            )
        }

        showEditor(
            title = labelOf(rule.pkg),
            view = view,
            isNew = isNew,
            blockedUntil = { AppRulesEnforcer.hoursBlockedUntil(this, rule) },
            onDelete = { save { c -> c.copy(hoursRules = c.hoursRules.filterNot { it.id == rule.id }) } },
            onSave = onSave@{
                val days = dayGroup.children.foldIndexed(0) { day, mask, chip ->
                    if ((chip as Chip).isChecked) mask or (1 shl day) else mask
                }
                val problem = when {
                    start == end -> R.string.schedules_error_time_range_empty
                    days == 0 -> R.string.app_timers_days_error
                    else -> null
                }
                error.isVisible = problem != null
                if (problem != null) {
                    error.setText(problem)
                    return@onSave false
                }
                val updated = rule.copy(daysMask = days, startMinutes = start, endMinutes = end)
                save { c ->
                    c.copy(
                        hoursRules = if (isNew) {
                            c.hoursRules + updated
                        } else {
                            c.hoursRules.map { if (it.id == rule.id) updated else it }
                        }
                    )
                }
                true
            },
        )
    }

    private fun showEditor(
        title: String,
        view: View,
        isNew: Boolean,
        blockedUntil: () -> Long?,
        onDelete: () -> Unit,
        onSave: () -> Boolean,
    ) {
        val builder = Dialogs.builder(this)
            .setTitle(title)
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
        if (!isNew) builder.setNeutralButton(R.string.delete, null)
        val dialog = builder.showAccented()

        // The editor can stay open until the rule starts blocking, so check again before applying anything.
        fun applyUnlessBlocking(action: () -> Boolean) {
            val until = if (isNew) null else blockedUntil()
            if (until != null) {
                dialog.dismiss()
                showRuleLocked(until)
                render()
            } else if (action()) {
                dialog.dismiss()
            }
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { applyUnlessBlocking(onSave) }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
            applyUnlessBlocking {
                onDelete()
                true
            }
        }
    }

    private fun pickTime(initial: Int, onPicked: (Int) -> Unit) {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(if (TimeFormatPrefs.is24Hour(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(initial / 60)
            .setMinute(initial % 60)
            .build()
        picker.addOnPositiveButtonClickListener { onPicked(picker.hour * 60 + picker.minute) }
        picker.show(supportFragmentManager, "app_rule_time")
    }

    private fun pickApp(exclude: Set<String>, onPicked: (String) -> Unit) {
        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { loadApps(exclude) }
            if (!isFinishing && !isDestroyed) showAppPicker(apps, onPicked)
        }
    }

    private fun showAppPicker(apps: List<AppItem>, onPicked: (String) -> Unit) {
        val view = layoutInflater.inflate(R.layout.dialog_app_rule_picker, FrameLayout(this), false)
        val listAdapter = object : ArrayAdapter<AppItem>(this, R.layout.row_app_rule, apps.toMutableList()) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView ?: layoutInflater.inflate(R.layout.row_app_rule, parent, false)
                getItem(position)?.let { bindRow(row, it, summary = null, blockedUntil = null) }
                return row
            }
        }
        view.findViewById<TextInputEditText>(R.id.appRuleSearch).doAfterTextChanged { text ->
            val query = text?.toString()?.trim().orEmpty()
            listAdapter.clear()
            listAdapter.addAll(apps.filter { it.label.contains(query, ignoreCase = true) })
        }
        val dialog = Dialogs.builder(this)
            .setTitle(R.string.app_timers_pick_app)
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .showAccented()
        view.findViewById<ListView>(R.id.appRuleApps).apply {
            adapter = listAdapter
            setOnItemClickListener { _, _, position, _ ->
                val app = listAdapter.getItem(position) ?: return@setOnItemClickListener
                dialog.dismiss()
                onPicked(app.pkg)
            }
        }
    }

    /** Launcher, dialer, keyboard, Settings and similar apps are left out: blocking them could lock the user out. */
    private fun loadApps(exclude: Set<String>): List<AppItem> =
        ProfileStore.getLaunchablePackages(this)
            .filter { pkg ->
                pkg !in exclude &&
                    !AppBlockSafety.isAllowModeEssential(this, pkg) &&
                    !AppBlockSafety.requiresStrictModeForBlocking(this, pkg) &&
                    !IgnoredUsageAppsStore.isExcludedFromProtection(this, pkg)
            }
            .map { AppItem(it, labelOf(it), iconOf(it)) }
            .sortedBy { it.label.lowercase() }

    private fun labelOf(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun iconOf(pkg: String): Drawable? =
        runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
}
