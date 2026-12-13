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

package at.saltyy.switchly.apprules

import android.content.Context
import at.saltyy.switchly.data.prefs.EmergencyBypassStore
import at.saltyy.switchly.util.AppBlockSafety
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Answers "is this app blocked by an app rule right now?". Independent of profiles and of protection being on. */
object AppRulesEnforcer {

    sealed interface Block {
        /** Wall-clock time at which the app is available again. */
        val until: Long

        data class Timer(override val until: Long, val rule: TimerRule) : Block
        data class Hours(override val until: Long) : Block
    }

    fun hasRules(context: Context): Boolean = AppRulesStore.get(context).hasActiveRules

    fun currentBlock(context: Context, pkg: String, now: Long = System.currentTimeMillis()): Block? {
        if (!isEnforced(context, pkg)) return null
        val config = AppRulesStore.get(context)
        val hours = if (config.hoursEnabled) hoursUntil(config.hoursRules, pkg, now)?.let { Block.Hours(it) } else null
        val timer = timerRule(config, pkg)?.let { rule -> timerUntil(context, rule, now)?.let { Block.Timer(it, rule) } }
        return listOfNotNull(hours, timer).maxByOrNull { it.until }
    }

    /** End of the lockout this single rule is causing right now, or null when it may be edited. */
    fun timerBlockedUntil(context: Context, rule: TimerRule): Long? =
        if (AppRulesStore.get(context).timerEnabled && isEnforced(context, rule.pkg)) {
            timerUntil(context, rule, System.currentTimeMillis())
        } else {
            null
        }

    /** End of the window this single rule is blocking right now, or null when it may be edited. */
    fun hoursBlockedUntil(context: Context, rule: HoursRule): Long? =
        if (AppRulesStore.get(context).hoursEnabled && isEnforced(context, rule.pkg)) {
            hoursUntil(listOf(rule), rule.pkg, System.currentTimeMillis())
        } else {
            null
        }

    /** Counts [deltaMs] of use and returns the remaining allowance, or null when [pkg] has no active timer. */
    fun onUsage(context: Context, pkg: String, now: Long, deltaMs: Long): Long? {
        if (!isEnforced(context, pkg)) return null
        val rule = timerRule(AppRulesStore.get(context), pkg) ?: return null
        val before = AppRulesStore.timerState(context, pkg)
        val after = AppRulesEngine.onUsage(rule, before, now, deltaMs)
        if (after != before) AppRulesStore.setTimerState(context, pkg, after)
        return if (after.lockedUntil > now) 0L else rule.allowedMs - after.usedMs
    }

    private fun hoursUntil(rules: List<HoursRule>, pkg: String, now: Long): Long? {
        val zone = ZoneId.systemDefault()
        val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        return AppRulesEngine.hoursBlockedUntil(rules, pkg, local)
            ?.atZone(zone)?.toInstant()?.toEpochMilli()
    }

    private fun timerUntil(context: Context, rule: TimerRule, now: Long): Long? {
        val stored = AppRulesStore.timerState(context, rule.pkg)
        val state = AppRulesEngine.normalize(rule, stored, now)
        if (state != stored) AppRulesStore.setTimerState(context, rule.pkg, state)
        return state.lockedUntil.takeIf { it > now }
    }

    private fun timerRule(config: AppRulesConfig, pkg: String): TimerRule? =
        if (config.timerEnabled) config.timerRules.firstOrNull { it.pkg == pkg } else null

    private fun isEnforced(context: Context, pkg: String): Boolean =
        hasRules(context) && !AppBlockSafety.isAlwaysExcluded(context, pkg) && !EmergencyBypassStore.isActive(context)
}
