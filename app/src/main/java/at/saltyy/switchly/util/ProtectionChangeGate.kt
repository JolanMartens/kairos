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

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import at.saltyy.switchly.blocking.BlockingRuntime
import at.saltyy.switchly.data.prefs.AttemptLimitStore
import at.saltyy.switchly.data.prefs.AutomationModeStore
import at.saltyy.switchly.data.prefs.DomainBlockStore
import at.saltyy.switchly.data.prefs.DomainLimitStore
import at.saltyy.switchly.data.prefs.EmergencyBypassStore
import at.saltyy.switchly.data.prefs.InAppRuleStore
import at.saltyy.switchly.data.prefs.LimitReachedStore
import at.saltyy.switchly.data.prefs.OpenCountStore
import at.saltyy.switchly.data.prefs.ProfileRuleModeStore
import at.saltyy.switchly.data.prefs.ProfileStore
import at.saltyy.switchly.data.prefs.SessionLimitStore
import at.saltyy.switchly.data.prefs.SurfaceLimitStore
import at.saltyy.switchly.data.prefs.SwitchModeStore
import at.saltyy.switchly.data.prefs.UsageLimitResetStore
import at.saltyy.switchly.data.prefs.UsageLimitStore
import at.saltyy.switchly.data.prefs.UsageStore
import at.saltyy.switchly.premium.PremiumManager
import at.saltyy.switchly.data.prefs.WebsiteRuleModeStore
import at.saltyy.switchly.receiver.ProtectionChangeReceiver
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
/**
 * Central gate for changes that can affect active protection.
 * Screens should classify a requested change instead of implementing their own lock semantics:
 * - stricter/neutral changes may apply immediately;
 * - weakening changes are denied while protection is active unless a change delay is configured;
 * - protected structural changes remain denied while protection is active.
 */
object ProtectionChangeGate {
    enum class Direction {
        STRICTER,
        NEUTRAL,
        WEAKER,
        PROTECTED_STRUCTURAL,
    }
    enum class Decision {
        APPLY_NOW,
        QUEUE_DELAYED,
        DENY,
    }
    enum class Result {
        APPLIED,
        QUEUED,
        DENIED,
    }
    data class PendingChange(
        val id: String,
        val type: String,
        val executeAtMs: Long,
        val createdAtMs: Long,
        val data: JSONObject,
    )
    private const val PREF_DELAY_MINUTES = "protection_change_delay_minutes"
    private const val PREF_PENDING_JSON = "protection_pending_changes_json"
    private const val ALARM_REQUEST_CODE = 22901
    private const val TYPE_APP_SELECTION = "app_selection"
    private const val TYPE_IN_APP_SELECTION = "in_app_selection"
    private const val TYPE_WEBSITE_REMOVE = "website_remove"
    private const val TYPE_WEBSITE_ENABLED = "website_enabled"
    private const val TYPE_APP_LIMITS = "app_limits"
    val delayOptionsMinutes: List<Int> = listOf(0, 15, 60, 360, 1_440)
    const val MAX_CUSTOM_DELAY_MINUTES: Int = 10_080 // 7 days

    fun isPresetDelayMinutes(minutes: Int): Boolean = minutes in delayOptionsMinutes

    fun isValidDelayMinutes(minutes: Int): Boolean = minutes in 0..MAX_CUSTOM_DELAY_MINUTES
    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)
    fun getDelayMinutes(context: Context): Int {
        val stored = prefs(context).getInt(PREF_DELAY_MINUTES, 0)
        return stored.takeIf(::isValidDelayMinutes) ?: 0
    }
    // The delay itself is protection-sensitive: while locked it may only stay the same or become stricter/longer.
    fun canSetDelayMinutes(context: Context, requestedMinutes: Int): Boolean {
        if (!isValidDelayMinutes(requestedMinutes)) return false
        if (!isPresetDelayMinutes(requestedMinutes) && !PremiumManager.isPremium(context)) return false
        if (!EditingLockGuard.isLocked(context)) return true
        return requestedMinutes >= getDelayMinutes(context)
    }
    fun setDelayMinutes(context: Context, requestedMinutes: Int): Boolean {
        if (!canSetDelayMinutes(context, requestedMinutes)) return false
        prefs(context).edit { putInt(PREF_DELAY_MINUTES, requestedMinutes) }
        return true
    }
    fun decision(context: Context, direction: Direction): Decision {
        if (!EditingLockGuard.isLocked(context)) return Decision.APPLY_NOW
        return when (direction) {
            Direction.STRICTER,
            Direction.NEUTRAL -> Decision.APPLY_NOW
            Direction.WEAKER -> if (getDelayMinutes(context) > 0) {
                Decision.QUEUE_DELAYED
            } else {
                Decision.DENY
            }
            Direction.PROTECTED_STRUCTURAL -> Decision.DENY
        }
    }
    fun appSelectionDirection(
        allowMode: Boolean,
        original: Set<String>,
        requested: Set<String>,
    ): Direction {
        if (original == requested) return Direction.NEUTRAL
        return if (allowMode) {
            // In allow mode fewer exceptions is stricter; adding any new allowed app weakens protection.
            if (requested.all { it in original }) Direction.STRICTER else Direction.WEAKER
        } else {
            // In block mode a superset is stricter; removing any blocked app weakens protection.
            if (original.all { it in requested }) Direction.STRICTER else Direction.WEAKER
        }
    }
    fun appSelectionDecision(
        context: Context,
        allowMode: Boolean,
        original: Set<String>,
        requested: Set<String>,
    ): Decision = decision(context, appSelectionDirection(allowMode, original, requested))
    fun canInteractWithAppSelection(
        context: Context,
        allowMode: Boolean,
        currentlySelected: Boolean,
        requestedSelected: Boolean,
    ): Boolean {
        if (currentlySelected == requestedSelected) return true
        val direction = if (allowMode) {
            if (currentlySelected && !requestedSelected) Direction.STRICTER else Direction.WEAKER
        } else {
            if (!currentlySelected && requestedSelected) Direction.STRICTER else Direction.WEAKER
        }
        return decision(context, direction) != Decision.DENY
    }
    fun requestAppSelection(
        context: Context,
        profile: String,
        allowMode: Boolean,
        original: Set<String>,
        requested: Set<String>,
    ): Result {
        return when (appSelectionDecision(context, allowMode, original, requested)) {
            Decision.APPLY_NOW -> {
                applyAppSelection(context, profile, allowMode, requested)
                Result.APPLIED
            }
            Decision.QUEUE_DELAYED -> {
                // Apply only the stricter half immediately and persist the weakening delta.
                // Never persist a complete selection snapshot: a delayed snapshot could otherwise overwrite stricter edits made while the delay is counting down.
                if (allowMode) {
                    val stricterRemovals = original - requested
                    val weakerAdditions = requested - original
                    if (stricterRemovals.isNotEmpty()) {
                        val current = ProfileStore.getAllowedForProfile(context, profile)
                        ProfileStore.setAllowedForProfile(context, profile, current - stricterRemovals)
                    }
                    if (weakerAdditions.isNotEmpty()) {
                        queue(
                            context = context,
                            type = TYPE_APP_SELECTION,
                            dedupeKey = null,
                            data = JSONObject()
                                .put("profile", profile)
                                .put("allowMode", true)
                                .put("addPackages", JSONArray(weakerAdditions.sorted())),
                        )
                    }
                } else {
                    val stricterAdditions = requested - original
                    val weakerRemovals = original - requested
                    if (stricterAdditions.isNotEmpty()) {
                        val current = ProfileStore.getBlockedForProfile(context, profile)
                        ProfileStore.setBlockedForProfile(context, profile, current + stricterAdditions)
                    }
                    if (weakerRemovals.isNotEmpty()) {
                        queue(
                            context = context,
                            type = TYPE_APP_SELECTION,
                            dedupeKey = null,
                            data = JSONObject()
                                .put("profile", profile)
                                .put("allowMode", false)
                                .put("removePackages", JSONArray(weakerRemovals.sorted())),
                        )
                    }
                }
                Result.QUEUED
            }
            Decision.DENY -> Result.DENIED
        }
    }
    fun requestInAppSelection(
        context: Context,
        profile: String,
        packageName: String,
        baseKey: String,
        surfaceKey: String?,
        allowMode: Boolean,
        currentSelected: Boolean,
        requestedSelected: Boolean,
    ): Result {
        val direction = if (currentSelected == requestedSelected) {
            Direction.NEUTRAL
        } else if (allowMode) {
            if (currentSelected && !requestedSelected) Direction.STRICTER else Direction.WEAKER
        } else {
            if (!currentSelected && requestedSelected) Direction.STRICTER else Direction.WEAKER
        }
        return when (decision(context, direction)) {
            Decision.APPLY_NOW -> {
                applyInAppSelection(context, profile, packageName, baseKey, surfaceKey, allowMode, requestedSelected)
                Result.APPLIED
            }
            Decision.QUEUE_DELAYED -> {
                queue(
                    context = context,
                    type = TYPE_IN_APP_SELECTION,
                    dedupeKey = "inapp:$profile:$baseKey",
                    data = JSONObject()
                        .put("profile", profile)
                        .put("packageName", packageName)
                        .put("baseKey", baseKey)
                        .put("surfaceKey", surfaceKey.orEmpty())
                        .put("allowMode", allowMode)
                        .put("selected", requestedSelected),
                )
                Result.QUEUED
            }
            Decision.DENY -> Result.DENIED
        }
    }
    fun requestWebsiteRemoval(context: Context, profile: String, rule: String): Result {
        val direction = if (WebsiteRuleModeStore.isAllowMode(context, profile)) {
            Direction.STRICTER
        } else {
            Direction.WEAKER
        }
        return when (decision(context, direction)) {
            Decision.APPLY_NOW -> {
                applyWebsiteRemoval(context, profile, rule)
                Result.APPLIED
            }
            Decision.QUEUE_DELAYED -> {
                queue(
                    context = context,
                    type = TYPE_WEBSITE_REMOVE,
                    dedupeKey = "web-remove:$profile:$rule",
                    data = JSONObject().put("profile", profile).put("rule", rule),
                )
                Result.QUEUED
            }
            Decision.DENY -> Result.DENIED
        }
    }
    fun requestWebsiteEnabled(
        context: Context,
        profile: String,
        rule: String,
        currentEnabled: Boolean,
        requestedEnabled: Boolean,
    ): Result {
        if (currentEnabled == requestedEnabled) return Result.APPLIED
        val allowMode = WebsiteRuleModeStore.isAllowMode(context, profile)
        val direction = if (allowMode) {
            // Enabled entries are allow-list exceptions, so disabling one is stricter.
            if (requestedEnabled) Direction.WEAKER else Direction.STRICTER
        } else {
            // Enabled entries are block rules, so enabling one is stricter.
            if (requestedEnabled) Direction.STRICTER else Direction.WEAKER
        }
        return when (decision(context, direction)) {
            Decision.APPLY_NOW -> {
                DomainBlockStore.setDomainEnabledForProfile(context, profile, rule, requestedEnabled)
                Result.APPLIED
            }
            Decision.QUEUE_DELAYED -> {
                queue(
                    context = context,
                    type = TYPE_WEBSITE_ENABLED,
                    dedupeKey = "web-enabled:$profile:$rule",
                    data = JSONObject()
                        .put("profile", profile)
                        .put("rule", rule)
                        .put("enabled", requestedEnabled),
                )
                Result.QUEUED
            }
            Decision.DENY -> Result.DENIED
        }
    }

    /**
     * Control-mode switches are structural because changing the selected control family can replace one trusted disable path with another.
     * They therefore still require protection to be inactive, but the decision now comes from the same central gate as the other protected writes.
     */
    fun requestControlMode(context: Context, requestedMode: AutomationModeStore.Mode): Result {
        if (AutomationModeStore.getMode(context) == requestedMode) return Result.APPLIED
        return when (decision(context, Direction.PROTECTED_STRUCTURAL)) {
            Decision.APPLY_NOW -> {
                AutomationModeStore.setMode(context, requestedMode)
                Result.APPLIED
            }
            Decision.QUEUE_DELAYED -> Result.DENIED // Structural mode swaps are never delayed.
            Decision.DENY -> Result.DENIED
        }
    }

    private fun numericLimitDirection(current: Int, requested: Int): Direction {
        val old = current.coerceAtLeast(0)
        val new = requested.coerceAtLeast(0)
        if (old == new) return Direction.NEUTRAL
        if (old == 0 && new > 0) return Direction.STRICTER
        if (old > 0 && new == 0) return Direction.WEAKER
        return if (new < old) Direction.STRICTER else Direction.WEAKER
    }

    private fun resetModeDirection(current: String, requested: String, timeLimitExists: Boolean): Direction {
        if (!timeLimitExists || current == requested) return Direction.NEUTRAL
        // Per-day keeps one allowance for the whole day.
        // Per-session can reset that allowance when a new active session begins, so DAY is the stricter of the two modes.
        return if (current == UsageLimitResetStore.MODE_SESSION && requested == UsageLimitResetStore.MODE_DAY) {
            Direction.STRICTER
        } else {
            Direction.WEAKER
        }
    }

    /**
     * Central policy for the combined app-limit editor.
     * A lower/added limit is stricter and may be applied immediately.
     * Raising/removing a limit (or changing day reset to session reset) is a weakening change and is queued when Protection Change Delay is enabled.
     */
    fun requestAppLimits(
        context: Context,
        profile: String,
        packageName: String,
        requestedTimeMinutes: Int,
        requestedAttempts: Int,
        requestedPerVisitMinutes: Int,
        requestedResetMode: String,
    ): Result {
        if (profile.isBlank() || packageName.isBlank()) return Result.DENIED

        val oldTime = UsageLimitStore.getLimitMinutes(context, profile, packageName)
        val oldAttempts = AttemptLimitStore.getLimitAttempts(context, profile, packageName)
        val oldPerVisit = SessionLimitStore.getLimitMinutes(context, profile, packageName)
        val oldReset = UsageLimitResetStore.getMode(context, profile, packageName)

        val newTime = requestedTimeMinutes.coerceAtLeast(0)
        val newAttempts = requestedAttempts.coerceAtLeast(0)
        val newPerVisit = requestedPerVisitMinutes.coerceAtLeast(0)
        val newReset = if (requestedResetMode == UsageLimitResetStore.MODE_SESSION) {
            UsageLimitResetStore.MODE_SESSION
        } else {
            UsageLimitResetStore.MODE_DAY
        }

        val timeDirection = numericLimitDirection(oldTime, newTime)
        val attemptsDirection = numericLimitDirection(oldAttempts, newAttempts)
        val perVisitDirection = numericLimitDirection(oldPerVisit, newPerVisit)
        val resetDirection = resetModeDirection(oldReset, newReset, oldTime > 0 && newTime > 0)
        val directions = listOf(timeDirection, attemptsDirection, perVisitDirection, resetDirection)

        if (directions.all { it == Direction.NEUTRAL }) return Result.APPLIED
        val hasWeaker = directions.any { it == Direction.WEAKER }
        if (!hasWeaker) {
            applyAppLimitValues(
                context, profile, packageName,
                timeMinutes = newTime.takeIf { timeDirection != Direction.NEUTRAL },
                attempts = newAttempts.takeIf { attemptsDirection != Direction.NEUTRAL },
                perVisitMinutes = newPerVisit.takeIf { perVisitDirection != Direction.NEUTRAL },
                resetMode = newReset.takeIf {
                    resetDirection != Direction.NEUTRAL ||
                        (timeDirection != Direction.NEUTRAL && newTime > 0)
                },
            )
            return Result.APPLIED
        }

        return when (decision(context, Direction.WEAKER)) {
            Decision.APPLY_NOW -> {
                applyAppLimitValues(
                    context, profile, packageName,
                    timeMinutes = newTime.takeIf { timeDirection != Direction.NEUTRAL },
                    attempts = newAttempts.takeIf { attemptsDirection != Direction.NEUTRAL },
                    perVisitMinutes = newPerVisit.takeIf { perVisitDirection != Direction.NEUTRAL },
                    resetMode = newReset.takeIf {
                        resetDirection != Direction.NEUTRAL ||
                            (timeDirection != Direction.NEUTRAL && newTime > 0)
                    },
                )
                Result.APPLIED
            }
            Decision.DENY -> Result.DENIED
            Decision.QUEUE_DELAYED -> {
                // Apply the stricter independent components now.
                // Store only weakening components, together with their original values, so a later stricter user edit is never overwritten when the delayed change becomes due.
                val immediateTime = newTime.takeIf { timeDirection == Direction.STRICTER }
                val immediateAttempts = newAttempts.takeIf { attemptsDirection == Direction.STRICTER }
                val immediatePerVisit = newPerVisit.takeIf { perVisitDirection == Direction.STRICTER }
                val immediateReset = newReset.takeIf {
                    resetDirection == Direction.STRICTER || (oldTime == 0 && timeDirection == Direction.STRICTER)
                }
                if (immediateTime != null || immediateAttempts != null || immediatePerVisit != null || immediateReset != null) {
                    applyAppLimitValues(
                        context, profile, packageName,
                        timeMinutes = immediateTime,
                        attempts = immediateAttempts,
                        perVisitMinutes = immediatePerVisit,
                        resetMode = immediateReset,
                    )
                }

                val data = JSONObject()
                    .put("profile", profile)
                    .put("packageName", packageName)
                if (timeDirection == Direction.WEAKER) {
                    data.put("fromTime", oldTime).put("toTime", newTime)
                }
                if (attemptsDirection == Direction.WEAKER) {
                    data.put("fromAttempts", oldAttempts).put("toAttempts", newAttempts)
                }
                if (perVisitDirection == Direction.WEAKER) {
                    data.put("fromPerVisit", oldPerVisit).put("toPerVisit", newPerVisit)
                }
                if (resetDirection == Direction.WEAKER && newTime > 0) {
                    data.put("fromReset", oldReset).put("toReset", newReset)
                }
                queue(
                    context = context,
                    type = TYPE_APP_LIMITS,
                    dedupeKey = "app-limits:$profile:$packageName",
                    data = data,
                )
                Result.QUEUED
            }
        }
    }

    fun pendingChanges(context: Context): List<PendingChange> {
        val raw = prefs(context).getString(PREF_PENDING_JSON, "[]").orEmpty()
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        val out = ArrayList<PendingChange>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
            val type = item.optString("type").takeIf { it.isNotBlank() } ?: continue
            val executeAt = item.optLong("executeAtMs", 0L)
            val createdAt = item.optLong("createdAtMs", 0L)
            val data = item.optJSONObject("data") ?: JSONObject()
            if (executeAt > 0L) out += PendingChange(id, type, executeAt, createdAt, data)
        }
        return out.sortedBy { it.executeAtMs }
    }
    fun pendingCount(context: Context): Int = pendingChanges(context).size
    fun cancelAllPending(context: Context) {
        prefs(context).edit { remove(PREF_PENDING_JSON) }
        cancelAlarm(context)
    }
    fun cancelPending(context: Context, id: String): Boolean {
        val all = pendingChanges(context)
        val remaining = all.filterNot { it.id == id }
        if (remaining.size == all.size) return false
        savePending(context, remaining)
        scheduleNext(context, remaining)
        return true
    }

    /**
     * Pending weakening changes may only be accepted early when Switchly is genuinely fully off.
     * Temporary Disable / Enable and Emergency Unlock are deliberately excluded so they cannot turn an already-protected delayed change into an instant bypass.
     */
    fun canApplyPendingNow(context: Context): Boolean {
        return !SwitchModeStore.isBaseEnabled(context) &&
            !SwitchModeStore.hasActiveTemporaryOverride(context) &&
            !EmergencyBypassStore.isActive(context) &&
            !EmergencyBypassStore.isPaused(context)
    }

    fun applyPendingNow(context: Context, id: String): Boolean {
        if (!canApplyPendingNow(context)) return false
        val all = pendingChanges(context)
        val change = all.firstOrNull { it.id == id } ?: return false
        if (!applyPending(context, change)) return false

        val remaining = all.filterNot { it.id == id }
        savePending(context, remaining)
        scheduleNext(context, remaining)
        return true
    }

    fun applyAllPendingNow(context: Context): Int {
        if (!canApplyPendingNow(context)) return 0
        val all = pendingChanges(context)
        if (all.isEmpty()) return 0

        val remaining = mutableListOf<PendingChange>()
        var applied = 0
        for (change in all) {
            if (applyPending(context, change)) {
                applied++
            } else {
                remaining += change
            }
        }
        savePending(context, remaining)
        scheduleNext(context, remaining)
        return applied
    }

    fun applyDueChanges(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
        val all = pendingChanges(context)
        if (all.isEmpty()) {
            cancelAlarm(context)
            return 0
        }
        val remaining = mutableListOf<PendingChange>()
        var applied = 0
        for (change in all) {
            if (change.executeAtMs > nowMs) {
                remaining += change
                continue
            }
            if (applyPending(context, change)) {
                applied++
            }
        }
        savePending(context, remaining)
        scheduleNext(context, remaining)
        return applied
    }
    fun reschedulePending(context: Context) {
        val all = pendingChanges(context)
        scheduleNext(context, all)
    }
    private fun queue(context: Context, type: String, dedupeKey: String?, data: JSONObject) {
        val delayMs = getDelayMinutes(context).coerceAtLeast(1).toLong() * 60_000L
        val now = System.currentTimeMillis()
        val all = pendingChanges(context).toMutableList()
        if (dedupeKey != null) {
            all.removeAll { pendingDedupeKey(it) == dedupeKey }
        }
        all += PendingChange(
            id = UUID.randomUUID().toString(),
            type = type,
            executeAtMs = now + delayMs,
            createdAtMs = now,
            data = data,
        )
        savePending(context, all)
        scheduleNext(context, all)
    }
    private fun pendingDedupeKey(change: PendingChange): String = when (change.type) {
        TYPE_APP_SELECTION -> "app:${change.data.optString("profile")}:${change.data.optBoolean("allowMode")}"
        TYPE_IN_APP_SELECTION -> "inapp:${change.data.optString("profile")}:${change.data.optString("baseKey")}"
        TYPE_WEBSITE_REMOVE -> "web-remove:${change.data.optString("profile")}:${change.data.optString("rule")}"
        TYPE_WEBSITE_ENABLED -> "web-enabled:${change.data.optString("profile")}:${change.data.optString("rule")}"
        TYPE_APP_LIMITS -> "app-limits:${change.data.optString("profile")}:${change.data.optString("packageName")}"
        else -> change.id
    }
    private fun savePending(context: Context, changes: List<PendingChange>) {
        val array = JSONArray()
        changes.sortedBy { it.executeAtMs }.forEach { change ->
            array.put(
                JSONObject()
                    .put("id", change.id)
                    .put("type", change.type)
                    .put("executeAtMs", change.executeAtMs)
                    .put("createdAtMs", change.createdAtMs)
                    .put("data", change.data)
            )
        }
        prefs(context).edit { putString(PREF_PENDING_JSON, array.toString()) }
    }
    private fun applyPending(context: Context, change: PendingChange): Boolean = runCatching {
        when (change.type) {
            TYPE_APP_SELECTION -> {
                val profile = change.data.getString("profile")
                if (profile !in ProfileStore.getProfiles(context)) return@runCatching false
                val allowMode = change.data.optBoolean("allowMode", false)
                if (allowMode) {
                    val additions = stringSet(change.data.optJSONArray("addPackages"))
                    if (additions.isNotEmpty()) {
                        val current = ProfileStore.getAllowedForProfile(context, profile)
                        ProfileStore.setAllowedForProfile(context, profile, current + additions)
                    }
                } else {
                    val removals = stringSet(change.data.optJSONArray("removePackages"))
                    if (removals.isNotEmpty()) {
                        val current = ProfileStore.getBlockedForProfile(context, profile)
                        ProfileStore.setBlockedForProfile(context, profile, current - removals)
                    }
                }
            }
            TYPE_IN_APP_SELECTION -> {
                val profile = change.data.getString("profile")
                if (profile !in ProfileStore.getProfiles(context)) return@runCatching false
                applyInAppSelection(
                    context = context,
                    profile = profile,
                    packageName = change.data.optString("packageName"),
                    baseKey = change.data.getString("baseKey"),
                    surfaceKey = change.data.optString("surfaceKey").takeIf { it.isNotBlank() },
                    allowMode = change.data.optBoolean("allowMode", false),
                    selected = change.data.optBoolean("selected", false),
                )
            }
            TYPE_WEBSITE_REMOVE -> {
                val profile = change.data.getString("profile")
                if (profile !in ProfileStore.getProfiles(context)) return@runCatching false
                applyWebsiteRemoval(context, profile, change.data.getString("rule"))
            }
            TYPE_WEBSITE_ENABLED -> {
                val profile = change.data.getString("profile")
                if (profile !in ProfileStore.getProfiles(context)) return@runCatching false
                DomainBlockStore.setDomainEnabledForProfile(
                    context,
                    profile,
                    change.data.getString("rule"),
                    change.data.optBoolean("enabled", true),
                )
            }
            TYPE_APP_LIMITS -> {
                val profile = change.data.getString("profile")
                val packageName = change.data.getString("packageName")
                if (profile !in ProfileStore.getProfiles(context)) return@runCatching false

                var time: Int? = null
                var attempts: Int? = null
                var perVisit: Int? = null
                var reset: String? = null
                if (change.data.has("fromTime") &&
                    UsageLimitStore.getLimitMinutes(context, profile, packageName) == change.data.optInt("fromTime")) {
                    time = change.data.optInt("toTime").coerceAtLeast(0)
                }
                if (change.data.has("fromAttempts") &&
                    AttemptLimitStore.getLimitAttempts(context, profile, packageName) == change.data.optInt("fromAttempts")) {
                    attempts = change.data.optInt("toAttempts").coerceAtLeast(0)
                }
                if (change.data.has("fromPerVisit") &&
                    SessionLimitStore.getLimitMinutes(context, profile, packageName) == change.data.optInt("fromPerVisit")) {
                    perVisit = change.data.optInt("toPerVisit").coerceAtLeast(0)
                }
                if (change.data.has("fromReset") &&
                    UsageLimitResetStore.getMode(context, profile, packageName) == change.data.optString("fromReset")) {
                    reset = change.data.optString("toReset")
                }
                if (time != null || attempts != null || perVisit != null || reset != null) {
                    applyAppLimitValues(context, profile, packageName, time, attempts, perVisit, reset)
                }
            }
            else -> return@runCatching false
        }
        true
    }.getOrDefault(false)
    private fun stringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        val values = linkedSetOf<String>()
        for (index in 0 until array.length()) {
            array.optString(index).takeIf { it.isNotBlank() }?.let(values::add)
        }
        return values
    }

    private fun applyAppLimitValues(
        context: Context,
        profile: String,
        packageName: String,
        timeMinutes: Int? = null,
        attempts: Int? = null,
        perVisitMinutes: Int? = null,
        resetMode: String? = null,
    ) {
        var shouldEnsureManaged = false
        if (timeMinutes != null) {
            UsageLimitStore.setLimitMinutes(context, profile, packageName, timeMinutes)
            LimitReachedStore.clearToday(context, packageName)
            if (timeMinutes > 0) {
                shouldEnsureManaged = true
                if (resetMode != null) UsageLimitResetStore.setMode(context, profile, packageName, resetMode)
            } else {
                UsageLimitResetStore.clearMode(context, profile, packageName)
                UsageStore.setUsageMsToday(context, packageName, 0L)
            }
        } else if (resetMode != null && UsageLimitStore.getLimitMinutes(context, profile, packageName) > 0) {
            UsageLimitResetStore.setMode(context, profile, packageName, resetMode)
        }
        if (attempts != null) {
            AttemptLimitStore.setLimitAttempts(context, profile, packageName, attempts)
            if (attempts > 0) shouldEnsureManaged = true else OpenCountStore.setToday(context, profile, packageName, 0)
        }
        if (perVisitMinutes != null) {
            SessionLimitStore.setLimitMinutes(context, profile, packageName, perVisitMinutes)
            if (perVisitMinutes > 0) shouldEnsureManaged = true
        }
        if (shouldEnsureManaged) {
            val selected = ProfileStore.getSelectedForProfileMode(context, profile)
            if (packageName !in selected) {
                ProfileStore.setSelectedForProfileMode(context, profile, selected + packageName)
            }
        }
        BlockingRuntime.ensureRunning(context)
    }

    private fun applyAppSelection(context: Context, profile: String, allowMode: Boolean, requested: Set<String>) {
        if (allowMode) {
            ProfileStore.setAllowedForProfile(context, profile, requested)
        } else {
            ProfileStore.setBlockedForProfile(context, profile, requested)
        }
    }
    private fun applyInAppSelection(
        context: Context,
        profile: String,
        packageName: String,
        baseKey: String,
        surfaceKey: String?,
        allowMode: Boolean,
        selected: Boolean,
    ) {
        InAppRuleStore.setRuleSelected(context, profile, baseKey, selected)
        if (!surfaceKey.isNullOrBlank()) {
            if (allowMode) {
                SurfaceLimitStore.clear(context, profile, surfaceKey)
            } else if (selected) {
                SurfaceLimitStore.setRule(context, profile, surfaceKey, -1)
            } else {
                SurfaceLimitStore.clear(context, profile, surfaceKey)
            }
        }
        if (selected && ProfileRuleModeStore.isAllowMode(context, profile) && packageName.isNotBlank()) {
            val allowed = ProfileStore.getAllowedForProfile(context, profile)
            if (packageName !in allowed) ProfileStore.setAllowedForProfile(context, profile, allowed + packageName)
        }
    }
    private fun applyWebsiteRemoval(context: Context, profile: String, rule: String) {
        DomainBlockStore.removeDomainForProfile(context, profile, rule)
        DomainLimitStore.clearForProfile(context, profile, rule)
    }
    private fun scheduleNext(context: Context, changes: List<PendingChange>) {
        val next = changes.minByOrNull { it.executeAtMs } ?: run {
            cancelAlarm(context)
            return
        }
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.executeAtMs, alarmIntent(context))
    }
    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }
    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        ALARM_REQUEST_CODE,
        Intent(context, ProtectionChangeReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
