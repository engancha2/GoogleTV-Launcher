package com.mappscreen.tvlauncher.parental

import org.json.JSONArray
import org.json.JSONObject

/** JSON form of [ParentalConfig], shared by storage and the web panel. Reading is lenient. */
object ParentalJson {

    fun scheduleToJson(schedule: List<DayRule>): JSONArray = JSONArray().apply {
        schedule.forEachIndexed { i, r ->
            put(JSONObject().apply {
                put("day", i + 1)
                put("mode", r.mode.id)
                if (r.mode == DayMode.WINDOW) {
                    put("from", ParentalRules.formatTime(r.from))
                    put("to", ParentalRules.formatTime(r.to))
                }
            })
        }
    }

    /** Seven days from the panel or storage. Throws IllegalArgumentException with a short code if invalid. */
    fun scheduleFromJson(a: JSONArray): List<DayRule> {
        val days = arrayOfNulls<DayRule>(7)
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: throw IllegalArgumentException("bad_schedule")
            val day = o.optInt("day", i + 1)
            if (day !in 1..7) throw IllegalArgumentException("bad_schedule")
            val mode = DayMode.of(o.optString("mode")) ?: throw IllegalArgumentException("bad_schedule")
            days[day - 1] = if (mode == DayMode.WINDOW) {
                val from = ParentalRules.parseTime(o.optString("from")) ?: throw IllegalArgumentException("bad_time")
                val to = ParentalRules.parseTime(o.optString("to")) ?: throw IllegalArgumentException("bad_time")
                if (from == to) throw IllegalArgumentException("bad_time")
                DayRule(mode, from, to)
            } else {
                DayRule(mode)
            }
        }
        if (days.any { it == null }) throw IllegalArgumentException("bad_schedule")
        return days.map { it!! }
    }

    fun configToJson(c: ParentalConfig): JSONObject = JSONObject().apply {
        put("enabled", c.enabled)
        put("protectSettings", c.protectSettings)
        put("blockNewApps", c.blockNewApps)
        put("lockedNow", c.lockedNow)
        put("pausedUntil", c.pausedUntil)
        put("schedule", scheduleToJson(c.schedule))
        put("apps", JSONObject().apply {
            for ((pkg, r) in c.apps) {
                put(pkg, JSONObject().apply {
                    put("mode", r.mode.id)
                    put("limitMinutes", r.limitMinutes)
                })
            }
        })
        put("known", JSONArray(c.known.sorted()))
    }

    fun configFromJson(o: JSONObject): ParentalConfig {
        val d = ParentalConfig()
        val schedule = o.optJSONArray("schedule")?.let { runCatching { scheduleFromJson(it) }.getOrNull() } ?: d.schedule
        val apps = HashMap<String, AppRule>()
        o.optJSONObject("apps")?.let { a ->
            for (pkg in a.keys()) {
                val r = a.optJSONObject(pkg) ?: continue
                val mode = AppMode.of(r.optString("mode")) ?: continue
                apps[pkg] = AppRule(mode, r.optInt("limitMinutes", 60).coerceIn(LIMIT_MIN, LIMIT_MAX))
            }
        }
        val known = HashSet<String>()
        o.optJSONArray("known")?.let { k -> for (i in 0 until k.length()) k.optString(i).takeIf { it.isNotEmpty() }?.let(known::add) }
        return ParentalConfig(
            enabled = o.optBoolean("enabled", d.enabled),
            protectSettings = o.optBoolean("protectSettings", d.protectSettings),
            blockNewApps = o.optBoolean("blockNewApps", d.blockNewApps),
            lockedNow = o.optBoolean("lockedNow", d.lockedNow),
            pausedUntil = o.optLong("pausedUntil", d.pausedUntil),
            schedule = schedule,
            apps = apps,
            known = known,
        )
    }
}
