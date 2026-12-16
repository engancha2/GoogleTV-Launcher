package com.mappscreen.tvlauncher.parental

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalRulesTest {
    private val yt = "com.google.android.youtube.tv"
    private val netflix = "com.netflix.ninja"

    private fun t(h: Int, m: Int = 0) = h * 60 + m

    /** Monday–Friday 17:00–21:00, Saturday 10:00–01:00 (next day), Sunday without limit. */
    private val schedule = List(5) { DayRule(DayMode.WINDOW, t(17), t(21)) } +
        DayRule(DayMode.WINDOW, t(10), t(1)) +
        DayRule(DayMode.ALL)

    private val base = ParentalConfig(
        enabled = true,
        schedule = schedule,
        apps = mapOf(yt to AppRule(AppMode.LIMIT, 30)),
        known = setOf(yt, netflix),
    )

    private fun at(day: Int, minute: Int) = Moment(1_000_000L, day, minute)

    private fun eval(
        cfg: ParentalConfig = base,
        pkg: String = yt,
        now: Moment = at(1, t(18)),
        usedMin: Int = 0,
        bonus: Int = 0,
        unlockedUntil: Long = 0L,
        settings: Boolean = false,
    ) = ParentalRules.evaluate(cfg, pkg, settings, now, usedMin * 60_000L, bonus, unlockedUntil)

    @Test
    fun scheduleWindow() {
        assertTrue(ParentalRules.inSchedule(schedule, 1, t(17)))
        assertTrue(ParentalRules.inSchedule(schedule, 1, t(20, 59)))
        assertFalse(ParentalRules.inSchedule(schedule, 1, t(21)))
        assertFalse(ParentalRules.inSchedule(schedule, 1, t(16, 59)))
        assertFalse(ParentalRules.inSchedule(schedule, 3, t(9)))
    }

    @Test
    fun scheduleAcrossMidnight() {
        // Saturday 10:00 → Sunday 01:00.
        assertTrue(ParentalRules.inSchedule(schedule, 6, t(23, 30)))
        assertFalse(ParentalRules.inSchedule(schedule, 6, t(9, 59)))
        // Monday 00:30: Sunday is "all", and Sunday has no overnight window into Monday.
        assertFalse(ParentalRules.inSchedule(schedule, 1, t(0, 30)))
        // Friday 21:00 – 01:00 crossing into Saturday.
        val late = schedule.toMutableList().apply { this[4] = DayRule(DayMode.WINDOW, t(21), t(1)) }
        assertTrue(ParentalRules.inSchedule(late, 6, t(0, 30)))
        assertFalse(ParentalRules.inSchedule(late, 6, t(1)))
        // From Sunday (index 6) into Monday.
        val sunday = schedule.toMutableList().apply { this[6] = DayRule(DayMode.WINDOW, t(20), t(0, 30)) }
        assertTrue(ParentalRules.inSchedule(sunday, 1, t(0, 15)))
        assertFalse(ParentalRules.inSchedule(sunday, 1, t(0, 30)))
    }

    @Test
    fun noneDayBlocksEverything() {
        val s = schedule.toMutableList().apply { this[2] = DayRule(DayMode.NONE) }
        assertFalse(ParentalRules.inSchedule(s, 3, t(18)))
        assertEquals(Reason.SCHEDULE, eval(base.copy(schedule = s), now = at(3, t(18))))
    }

    @Test
    fun minutesUntilChange() {
        // Monday 18:00 → ends at 21:00.
        assertEquals(180, ParentalRules.minutesUntilChange(schedule, 1, t(18)))
        // Monday 22:00 → Tuesday 17:00.
        assertEquals(19 * 60, ParentalRules.minutesUntilChange(schedule, 1, t(22)))
        // Never changes.
        assertNull(ParentalRules.minutesUntilChange(List(7) { DayRule(DayMode.ALL) }, 4, t(12)))
        assertEquals(3 to t(17), ParentalRules.plusMinutes(2, t(22), 19 * 60))
        assertEquals(1 to t(0, 30), ParentalRules.plusMinutes(7, t(23), 90))
    }

    @Test
    fun dailyLimitAndBonus() {
        assertNull(eval(usedMin = 29))
        assertEquals(Reason.TIME_UP, eval(usedMin = 30))
        assertNull(eval(usedMin = 30, bonus = 15))
        assertEquals(Reason.TIME_UP, eval(usedMin = 45, bonus = 15))
        assertEquals(10, ParentalRules.remainingMinutes(AppRule(AppMode.LIMIT, 30), 20 * 60_000L, 0))
        assertEquals(0, ParentalRules.remainingMinutes(AppRule(AppMode.LIMIT, 30), 50 * 60_000L, 0))
    }

    @Test
    fun blockedAndNewApps() {
        val cfg = base.copy(apps = base.apps + (netflix to AppRule(AppMode.BLOCKED)))
        assertEquals(Reason.BLOCKED, eval(cfg, netflix))
        assertEquals(Reason.NEW_APP, eval(cfg, "com.new.game"))
        assertNull(eval(cfg.copy(blockNewApps = false), "com.new.game"))
        assertTrue(cfg.isNew("com.new.game"))
        // A mode chosen by a parent means it's no longer new.
        val reviewed = cfg.copy(apps = cfg.apps + ("com.new.game" to AppRule(AppMode.ALLOWED)))
        assertFalse(reviewed.isNew("com.new.game"))
        assertNull(eval(reviewed, "com.new.game"))
    }

    @Test
    fun precedence() {
        // Outside the schedule.
        assertEquals(Reason.SCHEDULE, eval(now = at(1, t(22))))
        // Unlocking an app beats blocked, schedule and time up.
        assertNull(eval(now = at(1, t(22)), usedMin = 99, unlockedUntil = 2_000_000L))
        // An expired unlock doesn't.
        assertEquals(Reason.SCHEDULE, eval(now = at(1, t(22)), unlockedUntil = 999_999L))
        // Lock everything now, even an app unlocked on its own.
        assertEquals(Reason.LOCKED_NOW, eval(base.copy(lockedNow = true)))
        assertEquals(Reason.LOCKED_NOW, eval(base.copy(lockedNow = true), unlockedUntil = 2_000_000L))
        // Pause beats everything.
        assertNull(eval(base.copy(lockedNow = true, pausedUntil = 2_000_000L)))
        // Turned off.
        assertNull(eval(base.copy(enabled = false, lockedNow = true)))
    }

    @Test
    fun settingsProtection() {
        assertEquals(Reason.SETTINGS, eval(pkg = "com.android.tv.settings", settings = true))
        assertNull(eval(base.copy(protectSettings = false), pkg = "com.android.tv.settings", settings = true))
        // The schedule doesn't apply to settings, only the protection.
        assertNull(eval(base.copy(protectSettings = false), pkg = "com.android.tv.settings", settings = true, now = at(1, t(23))))
        assertNull(eval(pkg = "com.android.tv.settings", settings = true, unlockedUntil = 2_000_000L))
    }

    @Test
    fun timeParsing() {
        assertEquals(t(17, 30), ParentalRules.parseTime("17:30"))
        assertEquals(t(7), ParentalRules.parseTime("7:00"))
        assertNull(ParentalRules.parseTime("24:00"))
        assertNull(ParentalRules.parseTime("12:60"))
        assertNull(ParentalRules.parseTime("noon"))
        assertEquals("07:05", ParentalRules.formatTime(t(7, 5)))
    }

    @Test
    fun jsonRoundTrip() {
        val cfg = base.copy(lockedNow = true, pausedUntil = 1234L, apps = base.apps + (netflix to AppRule(AppMode.BLOCKED, 45)))
        val back = ParentalJson.configFromJson(ParentalJson.configToJson(cfg))
        assertEquals(cfg, back)
    }

    @Test(expected = IllegalArgumentException::class)
    fun scheduleNeedsSevenDays() {
        ParentalJson.scheduleFromJson(JSONArray("""[{"day":1,"mode":"all"}]"""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun scheduleRejectsBadTimes() {
        val days = (1..7).joinToString(",") { """{"day":$it,"mode":"window","from":"25:00","to":"21:00"}""" }
        ParentalJson.scheduleFromJson(JSONArray("[$days]"))
    }

    @Test
    fun corruptConfigFallsBackToDefaults() {
        val c = ParentalJson.configFromJson(org.json.JSONObject("""{"enabled":true,"schedule":"oops","apps":{"x":{"mode":"weird"}}}"""))
        assertTrue(c.enabled)
        assertEquals(ParentalConfig().schedule, c.schedule)
        assertTrue(c.apps.isEmpty())
    }
}
