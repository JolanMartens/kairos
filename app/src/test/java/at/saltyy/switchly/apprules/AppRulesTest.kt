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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppRulesTest {
    private val min = 60_000L
    private val rule = TimerRule("insta", allowedMinutes = 5, lockoutMinutes = 30)
    private val t0 = 1_000_000_000L

    @Test fun `time inside the app adds up`() {
        val a = AppRulesEngine.onUsage(rule, TimerState(), t0, 2 * min)
        val b = AppRulesEngine.onUsage(rule, a, t0 + 3 * min, 1 * min)
        assertEquals(3 * min, b.usedMs)
        assertEquals(0L, b.lockedUntil)
    }

    @Test fun `reaching the allowance locks for the configured time`() {
        val s = AppRulesEngine.onUsage(rule, TimerState(usedMs = 4 * min, lastSeenAt = t0 - min), t0, 1 * min)
        assertEquals(t0 + 30 * min, s.lockedUntil)
    }

    @Test fun `lockout length follows the rule`() {
        val s = AppRulesEngine.onUsage(rule.copy(lockoutMinutes = 90), TimerState(usedMs = 5 * min, lastSeenAt = t0), t0, 1)
        assertEquals(t0 + 90 * min, s.lockedUntil)
    }

    @Test fun `a short break keeps the used time`() {
        val s = AppRulesEngine.normalize(rule, TimerState(usedMs = 4 * min, lastSeenAt = t0), t0 + 29 * min)
        assertEquals(4 * min, s.usedMs)
    }

    @Test fun `staying away for the lockout time resets the used time`() {
        val s = AppRulesEngine.normalize(rule, TimerState(usedMs = 4 * min, lastSeenAt = t0), t0 + 30 * min)
        assertEquals(0L, s.usedMs)
    }

    @Test fun `an expired lockout gives the full allowance again`() {
        val locked = TimerState(usedMs = 5 * min, lastSeenAt = t0, lockedUntil = t0 + 30 * min)
        assertEquals(locked, AppRulesEngine.normalize(rule, locked, t0 + 30 * min - 1))
        assertEquals(TimerState(), AppRulesEngine.normalize(rule, locked, t0 + 30 * min))
    }

    @Test fun `opening the app while locked does not extend the lockout`() {
        val locked = TimerState(usedMs = 5 * min, lastSeenAt = t0, lockedUntil = t0 + 30 * min)
        assertEquals(t0 + 30 * min, AppRulesEngine.onUsage(rule, locked, t0 + 10 * min, 1_000).lockedUntil)
    }

    @Test fun `moving the clock back never makes a lockout longer than configured`() {
        val locked = TimerState(usedMs = 5 * min, lastSeenAt = t0, lockedUntil = t0 + 30 * min)
        val back = t0 - 24 * 60 * min
        assertEquals(back + 30 * min, AppRulesEngine.normalize(rule, locked, back).lockedUntil)
    }

    // 2026-12-14 is a Monday.
    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, day, h, m)
    private fun hours(days: Int, start: Int, end: Int) = listOf(HoursRule(1, "tiktok", days, start * 60, end * 60))
    private fun until(rules: List<HoursRule>, now: LocalDateTime, pkg: String = "tiktok") =
        AppRulesEngine.hoursBlockedUntil(rules, pkg, now)

    @Test fun `blocked hours include the start and exclude the end`() {
        val r = hours(HoursRule.ALL_DAYS, 9, 17)
        assertNull(until(r, at(14, 8, 59)))
        assertEquals(at(14, 17), until(r, at(14, 9)))
        assertNull(until(r, at(14, 17)))
        assertNull(until(r, at(14, 12), pkg = "other"))
    }

    @Test fun `hours past midnight belong to the day they start on`() {
        val mondayOnly = hours(1, 22, 7)
        assertNull(until(mondayOnly, at(14, 6)))
        assertEquals(at(15, 7), until(mondayOnly, at(14, 23)))
        assertEquals(at(15, 7), until(mondayOnly, at(15, 6)))
        assertNull(until(mondayOnly, at(15, 23)))
    }

    @Test fun `overlapping windows report the latest end`() {
        val r = hours(HoursRule.ALL_DAYS, 9, 12) + hours(HoursRule.ALL_DAYS, 11, 15)
        assertEquals(at(14, 15), until(r, at(14, 11, 30)))
    }

    @Test fun `unselected days are free`() {
        val weekdays = hours(0b0011111, 9, 17)
        assertEquals(at(18, 17), until(weekdays, at(18, 10)))
        assertNull(until(weekdays, at(19, 10)))
    }

    @Test fun `config survives a round trip`() {
        val c = AppRulesConfig(true, listOf(rule), true, hours(5, 22, 7))
        assertEquals(c, AppRulesConfig.fromJson(c.toJson()))
    }

    @Test fun `broken config means no rules`() {
        assertEquals(AppRulesConfig(), AppRulesConfig.fromJson(null))
        assertEquals(AppRulesConfig(), AppRulesConfig.fromJson("{oops"))
        val partial = """{"timerEnabled":true,"timer":[{"pkg":""},{"pkg":"a","allowed":0,"lockout":99999}]}"""
        assertEquals(AppRulesConfig(true, listOf(TimerRule("a", 1, 1440))), AppRulesConfig.fromJson(partial))
    }
}
