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

import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONObject

/** After [allowedMinutes] inside the app it is locked for [lockoutMinutes]. */
data class TimerRule(
    val pkg: String,
    val allowedMinutes: Int = DEFAULT_ALLOWED_MINUTES,
    val lockoutMinutes: Int = DEFAULT_LOCKOUT_MINUTES,
) {
    val allowedMs: Long get() = allowedMinutes * 60_000L
    val lockoutMs: Long get() = lockoutMinutes * 60_000L

    companion object {
        const val DEFAULT_ALLOWED_MINUTES = 5
        const val DEFAULT_LOCKOUT_MINUTES = 30
        const val MAX_MINUTES = 24 * 60
    }
}

/**
 * Blocks an app between two times of day.
 * [daysMask] has bit 0 for Monday up to bit 6 for Sunday. A window past midnight belongs to the day it starts on.
 */
data class HoursRule(
    val id: Long,
    val pkg: String,
    val daysMask: Int,
    val startMinutes: Int,
    val endMinutes: Int,
) {
    companion object {
        const val ALL_DAYS = 0b1111111
    }
}

/** Running state of a [TimerRule]. Times are wall-clock so a lockout survives a reboot. */
data class TimerState(
    val usedMs: Long = 0L,
    val lastSeenAt: Long = 0L,
    val lockedUntil: Long = 0L,
)

data class AppRulesConfig(
    val timerEnabled: Boolean = false,
    val timerRules: List<TimerRule> = emptyList(),
    val hoursEnabled: Boolean = false,
    val hoursRules: List<HoursRule> = emptyList(),
) {
    val hasActiveRules: Boolean
        get() = (timerEnabled && timerRules.isNotEmpty()) || (hoursEnabled && hoursRules.isNotEmpty())

    fun toJson(): String = JSONObject()
        .put("timerEnabled", timerEnabled)
        .put("timer", JSONArray(timerRules.map {
            JSONObject().put("pkg", it.pkg).put("allowed", it.allowedMinutes).put("lockout", it.lockoutMinutes)
        }))
        .put("hoursEnabled", hoursEnabled)
        .put("hours", JSONArray(hoursRules.map {
            JSONObject().put("id", it.id).put("pkg", it.pkg).put("days", it.daysMask)
                .put("start", it.startMinutes).put("end", it.endMinutes)
        }))
        .toString()

    companion object {
        /** Unreadable input yields no rules: a damaged backup must never crash the Accessibility service. */
        fun fromJson(raw: String?): AppRulesConfig {
            if (raw.isNullOrBlank()) return AppRulesConfig()
            return runCatching {
                val root = JSONObject(raw)
                AppRulesConfig(
                    timerEnabled = root.optBoolean("timerEnabled"),
                    timerRules = root.objects("timer").map {
                        TimerRule(
                            pkg = it.optString("pkg"),
                            allowedMinutes = it.optInt("allowed", TimerRule.DEFAULT_ALLOWED_MINUTES)
                                .coerceIn(1, TimerRule.MAX_MINUTES),
                            lockoutMinutes = it.optInt("lockout", TimerRule.DEFAULT_LOCKOUT_MINUTES)
                                .coerceIn(1, TimerRule.MAX_MINUTES),
                        )
                    }.filter { it.pkg.isNotBlank() }.distinctBy { it.pkg },
                    hoursEnabled = root.optBoolean("hoursEnabled"),
                    hoursRules = root.objects("hours").map {
                        HoursRule(
                            id = it.optLong("id"),
                            pkg = it.optString("pkg"),
                            daysMask = it.optInt("days") and HoursRule.ALL_DAYS,
                            startMinutes = it.optInt("start").coerceIn(0, MINUTES_PER_DAY - 1),
                            endMinutes = it.optInt("end").coerceIn(0, MINUTES_PER_DAY - 1),
                        )
                    }.filter { it.pkg.isNotBlank() && it.daysMask != 0 && it.startMinutes != it.endMinutes },
                )
            }.getOrDefault(AppRulesConfig())
        }

        private const val MINUTES_PER_DAY = 24 * 60

        private fun JSONObject.objects(key: String): List<JSONObject> {
            val array = optJSONArray(key) ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        }
    }
}

/** Decision logic without Android dependencies. */
object AppRulesEngine {

    /** Applies everything that changes just because time passed: expired lockouts, long breaks and clock changes. */
    fun normalize(rule: TimerRule, state: TimerState, now: Long): TimerState = when {
        state.lockedUntil > now ->
            // A clock that was moved back must not stretch the lockout.
            if (state.lockedUntil - now > rule.lockoutMs) state.copy(lockedUntil = now + rule.lockoutMs) else state
        state.lockedUntil > 0L -> TimerState()
        state.usedMs > 0L && now - state.lastSeenAt >= rule.lockoutMs -> TimerState()
        else -> state
    }

    /** Registers [deltaMs] spent inside the app and starts the lockout once the allowance is used up. */
    fun onUsage(rule: TimerRule, state: TimerState, now: Long, deltaMs: Long): TimerState {
        val current = normalize(rule, state, now)
        if (current.lockedUntil > now) return current
        val used = current.usedMs + deltaMs.coerceAtLeast(0L)
        return TimerState(
            usedMs = used,
            lastSeenAt = now,
            lockedUntil = if (used >= rule.allowedMs) now + rule.lockoutMs else 0L,
        )
    }

    /** End of the window that blocks [pkg] right now, or null when it is free. */
    fun hoursBlockedUntil(rules: List<HoursRule>, pkg: String, now: LocalDateTime): LocalDateTime? =
        rules.filter { it.pkg == pkg }.mapNotNull { activeUntil(it, now) }.maxOrNull()

    fun activeUntil(rule: HoursRule, now: LocalDateTime): LocalDateTime? {
        val pastMidnight = rule.endMinutes <= rule.startMinutes
        // Yesterday's window can still be running after midnight.
        return listOf(now.toLocalDate(), now.toLocalDate().minusDays(1)).firstNotNullOfOrNull { day ->
            if (rule.daysMask and (1 shl (day.dayOfWeek.value - 1)) == 0) return@firstNotNullOfOrNull null
            val start = day.atTime(rule.startMinutes / 60, rule.startMinutes % 60)
            val end = day.plusDays(if (pastMidnight) 1 else 0).atTime(rule.endMinutes / 60, rule.endMinutes % 60)
            end.takeIf { !now.isBefore(start) && now.isBefore(end) }
        }
    }
}
