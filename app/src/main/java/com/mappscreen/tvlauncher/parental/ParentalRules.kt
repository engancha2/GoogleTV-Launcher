package com.mappscreen.tvlauncher.parental

import java.util.Locale

/**
 * Parental control rules, without Android classes so they can be unit tested.
 * The format and the evaluation order are documented in docs/PARENTAL.md.
 */

enum class AppMode(val id: String) {
    ALLOWED("allowed"),
    LIMIT("limit"),
    BLOCKED("blocked");

    companion object {
        fun of(id: String?): AppMode? = entries.firstOrNull { it.id == id }
    }
}

enum class DayMode(val id: String) {
    /** No time restriction that day. */
    ALL("all"),
    /** Only between [DayRule.from] and [DayRule.to]. */
    WINDOW("window"),
    /** No TV that day. */
    NONE("none");

    companion object {
        fun of(id: String?): DayMode? = entries.firstOrNull { it.id == id }
    }
}

/** Why an app can't be used now. */
enum class Reason(val id: String) {
    LOCKED_NOW("locked_now"),
    SETTINGS("settings"),
    BLOCKED("blocked"),
    NEW_APP("new_app"),
    SCHEDULE("schedule"),
    TIME_UP("time_up"),
}

/** Minutes of the day (0–1439). When [to] ≤ [from] the window ends the next day (17:00–01:00). */
data class DayRule(val mode: DayMode, val from: Int = 17 * 60, val to: Int = 21 * 60) {
    init {
        require(from in 0 until MINUTES_PER_DAY && to in 0 until MINUTES_PER_DAY) { "bad time" }
    }
}

data class AppRule(val mode: AppMode, val limitMinutes: Int = 60)

/** A moment in the TV's local time. [day]: 1 = Monday … 7 = Sunday. [minute]: 0–1439. */
data class Moment(val epochMs: Long, val day: Int, val minute: Int)

data class ParentalConfig(
    val enabled: Boolean = false,
    val protectSettings: Boolean = true,
    val blockNewApps: Boolean = true,
    val lockedNow: Boolean = false,
    /** Until then (epoch ms) nothing is enforced. */
    val pausedUntil: Long = 0L,
    /** Seven entries, index 0 = Monday. */
    val schedule: List<DayRule> = List(7) { DayRule(DayMode.ALL) },
    /** Apps with a mode chosen by a parent. Apps not listed are allowed (or new, see [known]). */
    val apps: Map<String, AppRule> = emptyMap(),
    /** Apps that were installed when the control was turned on: the rest are "new". */
    val known: Set<String> = emptySet(),
) {
    init {
        require(schedule.size == 7) { "schedule needs 7 days" }
    }

    fun isNew(pkg: String): Boolean = pkg !in apps && pkg !in known
}

const val MINUTES_PER_DAY = 24 * 60
const val LIMIT_MIN = 5
const val LIMIT_MAX = 600

object ParentalRules {

    /**
     * Whether [pkg] can be used now. Returns null when it can, or why it can't.
     * [isSettings]: the system Settings app (only [ParentalConfig.protectSettings] applies to it).
     */
    fun evaluate(
        cfg: ParentalConfig,
        pkg: String,
        isSettings: Boolean,
        now: Moment,
        usedMs: Long,
        bonusMinutes: Int,
        unlockedUntil: Long,
    ): Reason? {
        if (!cfg.enabled || now.epochMs < cfg.pausedUntil) return null
        // "Lock everything now" also covers apps unlocked one by one.
        if (cfg.lockedNow) return Reason.LOCKED_NOW
        if (now.epochMs < unlockedUntil) return null
        if (isSettings) return if (cfg.protectSettings) Reason.SETTINGS else null
        val rule = cfg.apps[pkg]
        if (rule?.mode == AppMode.BLOCKED) return Reason.BLOCKED
        if (rule == null && cfg.blockNewApps && pkg !in cfg.known) return Reason.NEW_APP
        if (!inSchedule(cfg.schedule, now.day, now.minute)) return Reason.SCHEDULE
        if (rule?.mode == AppMode.LIMIT && usedMs >= allowanceMs(rule, bonusMinutes)) return Reason.TIME_UP
        return null
    }

    fun allowanceMs(rule: AppRule, bonusMinutes: Int): Long = (rule.limitMinutes + bonusMinutes).toLong() * 60_000L

    /** Minutes left today for an app with a daily limit (never negative). */
    fun remainingMinutes(rule: AppRule, usedMs: Long, bonusMinutes: Int): Int =
        ((allowanceMs(rule, bonusMinutes) - usedMs).coerceAtLeast(0L) / 60_000L).toInt()

    /** Whether the schedule lets the TV be used on [day] (1–7) at [minute]. */
    fun inSchedule(schedule: List<DayRule>, day: Int, minute: Int): Boolean {
        val today = schedule[day - 1]
        when (today.mode) {
            DayMode.ALL -> return true
            DayMode.WINDOW -> {
                val inside = if (today.to > today.from) minute >= today.from && minute < today.to else minute >= today.from
                if (inside) return true
            }
            DayMode.NONE -> Unit
        }
        // Yesterday's window may run past midnight.
        val yesterday = schedule[(day + 5) % 7]
        return yesterday.mode == DayMode.WINDOW && yesterday.to <= yesterday.from && minute < yesterday.to
    }

    /**
     * Minutes from ([day], [minute]) until the schedule changes (allowed ↔ not allowed),
     * or null if it doesn't change in the next 8 days.
     */
    fun minutesUntilChange(schedule: List<DayRule>, day: Int, minute: Int): Int? {
        val now = inSchedule(schedule, day, minute)
        var d = day
        var m = minute
        for (i in 1..8 * MINUTES_PER_DAY) {
            m++
            if (m == MINUTES_PER_DAY) {
                m = 0
                d = d % 7 + 1
            }
            if (inSchedule(schedule, d, m) != now) return i
        }
        return null
    }

    /** The moment [minutes] after ([day], [minute]): (day 1–7, minute of day). */
    fun plusMinutes(day: Int, minute: Int, minutes: Int): Pair<Int, Int> {
        val total = minute + minutes
        val d = ((day - 1 + total / MINUTES_PER_DAY) % 7) + 1
        return d to total % MINUTES_PER_DAY
    }

    fun formatTime(minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)

    /** "17:30" → 1050. Null if it isn't a valid HH:MM. */
    fun parseTime(s: String?): Int? {
        val m = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(s?.trim() ?: return null) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h !in 0..23 || min !in 0..59) return null
        return h * 60 + min
    }
}
