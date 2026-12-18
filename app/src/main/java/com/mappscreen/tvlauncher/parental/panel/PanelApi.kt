package com.mappscreen.tvlauncher.parental.panel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.provider.Settings
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.parental.AppMode
import com.mappscreen.tvlauncher.parental.AppRule
import com.mappscreen.tvlauncher.parental.LIMIT_MAX
import com.mappscreen.tvlauncher.parental.LIMIT_MIN
import com.mappscreen.tvlauncher.parental.PairResult
import com.mappscreen.tvlauncher.parental.PanelDevice
import com.mappscreen.tvlauncher.parental.Parental
import com.mappscreen.tvlauncher.parental.ParentalJson
import com.mappscreen.tvlauncher.parental.ParentalRules
import com.mappscreen.tvlauncher.parental.Reason
import com.mappscreen.tvlauncher.util.Device
import com.mappscreen.tvlauncher.util.QrCode
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/** Routes of the parental control panel. The contract is in docs/PARENTAL.md. */
class PanelApi(private val app: LauncherApp, private val parental: Parental) {
    private val store get() = parental.store
    private val icons = ConcurrentHashMap<String, ByteArray>()

    fun handle(req: HttpRequest): HttpResponse {
        if (req.method == "GET" && (req.path == "/" || req.path == "/index.html")) return page()
        if (!req.path.startsWith("/api/")) return error(404, "not_found")
        if (req.method == "POST") {
            // CSRF: a cross-site form can't send this header or a JSON content type without a preflight.
            val json = req.headers["content-type"]?.startsWith("application/json") == true
            if (!json || req.headers["x-tvl"] != "1") return error(403, "csrf")
        } else if (req.method != "GET") {
            return error(405, "method")
        }
        if (req.method == "POST" && req.path == "/api/pair") return pair(req)

        val device = store.deviceForToken(req.cookie(COOKIE)) ?: return error(401, "unauthorized")
        store.touchDevice(device.id)
        val body = if (req.method == "POST") parseBody(req) ?: return error(400, "bad_json") else JSONObject()
        return try {
            when ("${req.method} ${req.path}") {
                "GET /api/state" -> json(state(device))
                "GET /api/icon" -> icon(req.query["package"].orEmpty())
                "GET /api/qr.svg" -> qr(req.query["text"].orEmpty())
                "POST /api/settings" -> settings(body, device)
                "POST /api/app" -> appRule(body, device)
                "POST /api/action" -> action(body, device)
                "POST /api/pair/new" -> newPairCode()
                "POST /api/devices/remove" -> removeDevice(body, device)
                else -> error(404, "not_found")
            }
        } catch (e: IllegalArgumentException) {
            error(400, e.message ?: "bad_request")
        }
    }

    // ---- page --------------------------------------------------------------------------

    private fun page(): HttpResponse {
        val bytes = app.assets.open("panel/index.html").use { it.readBytes() }
        return HttpResponse(
            200, "text/html; charset=utf-8", bytes,
            listOf(
                "Cache-Control" to "no-cache",
                "X-Frame-Options" to "DENY",
                "Content-Security-Policy" to "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; frame-ancestors 'none'",
            ),
        )
    }

    // ---- pairing -----------------------------------------------------------------------

    private fun pair(req: HttpRequest): HttpResponse {
        val body = parseBody(req) ?: return error(400, "bad_json")
        return when (val r = store.redeem(body.optString("code"), body.optString("name"))) {
            is PairResult.Ok -> {
                if (r.first) parental.onFirstDevicePaired()
                HttpResponse(
                    200, JSON_TYPE, JSONObject().put("ok", true).toString().toByteArray(),
                    listOf("Set-Cookie" to "$COOKIE=${r.token}; Path=/; Max-Age=315360000; HttpOnly; SameSite=Strict"),
                )
            }
            PairResult.BadCode -> error(403, "bad_code")
            PairResult.TooManyAttempts -> error(429, "too_many_attempts")
        }
    }

    private fun newPairCode(): HttpResponse {
        val code = store.newPairCode()
        val base = parental.panelUrl() ?: ""
        return json(JSONObject().apply {
            put("code", code.code)
            put("url", "$base/#pair=${code.code}")
            put("expiresAt", code.expiresAt)
        })
    }

    private fun removeDevice(body: JSONObject, device: PanelDevice): HttpResponse {
        val id = body.optString("id")
        if (!store.removeDevice(id)) throw IllegalArgumentException("unknown_device")
        if (id == device.id) {
            return HttpResponse(
                401, JSON_TYPE, JSONObject().put("error", "unauthorized").toString().toByteArray(),
                listOf("Set-Cookie" to "$COOKIE=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict"),
            )
        }
        return json(state(device))
    }

    // ---- changes -----------------------------------------------------------------------

    private fun settings(b: JSONObject, device: PanelDevice): HttpResponse {
        val schedule = b.optJSONArray("schedule")?.let { ParentalJson.scheduleFromJson(it) }
        fun flag(name: String): Boolean? = if (!b.has(name)) null else (b.opt(name) as? Boolean ?: throw IllegalArgumentException("bad_$name"))
        val enabled = flag("enabled")
        val protect = flag("protectSettings")
        val blockNew = flag("blockNewApps")
        val installed = app.apps.apps.map { it.key }.toSet()
        store.update { c ->
            var n = c
            if (enabled != null) {
                // Turning it on for the first time: what is installed now is not "new".
                n = n.copy(enabled = enabled, known = if (enabled && n.known.isEmpty()) installed else n.known)
            }
            if (protect != null) n = n.copy(protectSettings = protect)
            if (blockNew != null) n = n.copy(blockNewApps = blockNew)
            if (schedule != null) n = n.copy(schedule = schedule)
            n
        }
        return json(state(device))
    }

    private fun appRule(b: JSONObject, device: PanelDevice): HttpResponse {
        val pkg = requireApp(b.optString("package"))
        val mode = AppMode.of(b.optString("mode")) ?: throw IllegalArgumentException("bad_mode")
        val rule = if (mode == AppMode.LIMIT) {
            val min = b.optInt("limitMinutes", -1)
            if (min !in LIMIT_MIN..LIMIT_MAX) throw IllegalArgumentException("bad_limit")
            AppRule(mode, min)
        } else {
            AppRule(mode, store.config.apps[pkg]?.limitMinutes ?: 60)
        }
        store.update { it.copy(apps = it.apps + (pkg to rule)) }
        return json(state(device))
    }

    private fun action(b: JSONObject, device: PanelDevice): HttpResponse {
        val now = System.currentTimeMillis()
        val minutes = b.optInt("minutes", 0)
        if (minutes !in 0..LIMIT_MAX * 4) throw IllegalArgumentException("bad_minutes")
        when (b.optString("action")) {
            "bonus" -> {
                if (minutes < 1) throw IllegalArgumentException("bad_minutes")
                store.addBonus(parental.dayKey(now), requireApp(b.optString("package")), minutes)
            }
            "unlock" -> {
                val raw = b.optString("package")
                val key = if (raw == Parental.SETTINGS_KEY) raw else requireApp(raw)
                store.setUnlock(key, if (minutes == 0) 0L else now + minutes * 60_000L)
            }
            "pause" -> store.update { it.copy(pausedUntil = if (minutes == 0) 0L else now + minutes * 60_000L) }
            "lockNow" -> store.update { it.copy(lockedNow = true) }
            "unlockNow" -> store.update { it.copy(lockedNow = false) }
            else -> throw IllegalArgumentException("bad_action")
        }
        return json(state(device))
    }

    private fun requireApp(pkg: String): String {
        if (app.apps.apps.none { it.key == pkg } || parental.kind(pkg) != Parental.Kind.APP) {
            throw IllegalArgumentException("unknown_app")
        }
        return pkg
    }

    // ---- state -------------------------------------------------------------------------

    private fun state(device: PanelDevice): JSONObject {
        val now = System.currentTimeMillis()
        val m = parental.moment(now)
        val day = parental.dayKey(now)
        val cfg = store.config
        val apps = app.apps.apps
        val o = JSONObject()

        o.put("tv", JSONObject().apply {
            put("name", tvName())
            put("now", now)
            put("day", m.day)
            put("minute", m.minute)
            put("time", ParentalRules.formatTime(m.minute))
        })
        // accessibility: actually running. stopped: on in the TV's settings, but the TV didn't let it start.
        o.put("guard", JSONObject().put("accessibility", Device.isRedirectRunning(app)).put("stopped", Device.isRedirectStopped(app)))

        val w = parental.watching
        o.put("watching", if (w == null) JSONObject.NULL else JSONObject().apply {
            put("package", w)
            put("label", apps.firstOrNull { it.key == w }?.label ?: w)
            put("since", parental.watchingSince)
        })

        o.put("status", JSONObject().apply {
            val paused = !cfg.enabled || now < cfg.pausedUntil
            val inSchedule = ParentalRules.inSchedule(cfg.schedule, m.day, m.minute)
            val change = ParentalRules.minutesUntilChange(cfg.schedule, m.day, m.minute)
            when {
                paused -> {
                    put("allowedNow", true)
                    put("reason", JSONObject.NULL)
                    put("until", JSONObject.NULL)
                    put("next", JSONObject.NULL)
                }
                cfg.lockedNow -> {
                    put("allowedNow", false)
                    put("reason", Reason.LOCKED_NOW.id)
                    put("until", JSONObject.NULL)
                    put("next", JSONObject.NULL)
                }
                inSchedule -> {
                    put("allowedNow", true)
                    put("reason", JSONObject.NULL)
                    val end = change?.takeIf { it <= 24 * 60 }?.let { ParentalRules.plusMinutes(m.day, m.minute, it).second }
                    put("until", end?.let { ParentalRules.formatTime(it) } ?: JSONObject.NULL)
                    put("next", JSONObject.NULL)
                }
                else -> {
                    put("allowedNow", false)
                    put("reason", Reason.SCHEDULE.id)
                    put("until", JSONObject.NULL)
                    put("next", change?.let {
                        val (d, min) = ParentalRules.plusMinutes(m.day, m.minute, it)
                        JSONObject().put("day", d).put("time", ParentalRules.formatTime(min))
                    } ?: JSONObject.NULL)
                }
            }
        })

        o.put("settings", JSONObject().apply {
            put("enabled", cfg.enabled)
            put("protectSettings", cfg.protectSettings)
            put("blockNewApps", cfg.blockNewApps)
            put("lockedNow", cfg.lockedNow)
            put("pausedUntil", if (cfg.pausedUntil > now) cfg.pausedUntil else 0L)
            put("settingsUnlockedUntil", store.unlockedUntil(Parental.SETTINGS_KEY).takeIf { it > now } ?: 0L)
            put("schedule", ParentalJson.scheduleToJson(cfg.schedule))
        })

        o.put("apps", JSONArray().apply {
            // The Play Store and the like follow "protect settings", not a mode of their own.
            for (a in apps.filter { parental.kind(it.key) == Parental.Kind.APP }) {
                val rule = cfg.apps[a.key]
                val used = store.usedMs(day, a.key)
                val unlocked = store.unlockedUntil(a.key)
                val reason = parental.check(a.key, now)
                put(JSONObject().apply {
                    put("package", a.key)
                    put("label", a.label)
                    put("category", a.category.id)
                    put("mode", (rule?.mode ?: AppMode.ALLOWED).id)
                    put("limitMinutes", rule?.limitMinutes ?: 60)
                    put("usedMinutes", used / 60_000L)
                    put("bonusMinutes", store.bonusMinutes(day, a.key))
                    put("unlockedUntil", if (unlocked > now) unlocked else 0L)
                    put("isNew", cfg.isNew(a.key))
                    put("blockedNow", reason != null)
                    put("reason", reason?.id ?: JSONObject.NULL)
                })
            }
        })

        o.put("devices", JSONArray().apply {
            for (d in store.devices()) {
                put(JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("pairedAt", d.pairedAt)
                    put("lastSeen", d.lastSeen)
                    put("current", d.id == device.id)
                })
            }
        })
        return o
    }

    private fun tvName(): String =
        (try { Settings.Global.getString(app.contentResolver, "device_name") } catch (e: Exception) { null })
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL

    // ---- images ------------------------------------------------------------------------

    private fun icon(pkg: String): HttpResponse {
        val bytes = icons[pkg] ?: run {
            val entry = app.apps.apps.firstOrNull { it.key == pkg } ?: return error(404, "unknown_app")
            val size = 96
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val d = entry.newIcon()
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(bmp))
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
            out.toByteArray().also { icons[pkg] = it }
        }
        return HttpResponse(200, "image/png", bytes, listOf("Cache-Control" to "private, max-age=86400"))
    }

    private fun qr(text: String): HttpResponse {
        if (text.isEmpty() || text.length > 512) throw IllegalArgumentException("bad_text")
        val svg = QrCode.encode(text, QrCode.Ecc.MEDIUM).toSvg()
        return HttpResponse(200, "image/svg+xml", svg.toByteArray(), listOf("Cache-Control" to "no-store"))
    }

    // ---- helpers -----------------------------------------------------------------------

    private fun parseBody(req: HttpRequest): JSONObject? = try {
        JSONObject(String(req.body, Charsets.UTF_8).ifBlank { "{}" })
    } catch (e: Exception) {
        null
    }

    private fun json(o: JSONObject) =
        HttpResponse(200, JSON_TYPE, o.toString().toByteArray(Charsets.UTF_8), listOf("Cache-Control" to "no-store"))

    companion object {
        private const val COOKIE = "tvl"
        private const val JSON_TYPE = "application/json; charset=utf-8"

        fun error(status: Int, code: String) =
            HttpResponse(status, JSON_TYPE, JSONObject().put("error", code).toString().toByteArray(), listOf("Cache-Control" to "no-store"))
    }
}
