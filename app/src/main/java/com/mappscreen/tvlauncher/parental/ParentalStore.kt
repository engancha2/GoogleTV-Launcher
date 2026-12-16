package com.mappscreen.tvlauncher.parental

import android.content.Context
import android.util.Base64
import com.mappscreen.tvlauncher.LauncherApp
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList

/** A phone paired with the web panel. Only a hash of its token is stored. */
class PanelDevice(val id: String, val name: String, val tokenHash: String, val pairedAt: Long, val lastSeen: Long)

class PairCode(val code: String, val expiresAt: Long)

sealed class PairResult {
    class Ok(val device: PanelDevice, val token: String, val first: Boolean) : PairResult()
    object BadCode : PairResult()
    object TooManyAttempts : PairResult()
}

/**
 * Parental control state: the rules, today's usage, unlocks, paired phones and pairing codes.
 * Used from the main thread, the accessibility service and the panel server threads.
 */
class ParentalStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("parental", Context.MODE_PRIVATE)
    private val lock = Any()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val random = SecureRandom()

    /** Increases on every change a screen may need to show (not on usage ticks). */
    @Volatile
    var version = 0L
        private set

    @Volatile
    var config: ParentalConfig = loadConfig()
        private set

    private var usageDay = ""
    private val used = HashMap<String, Long>()
    private val bonus = HashMap<String, Int>()
    private val unlocks = HashMap<String, Long>()
    private val devices = ArrayList<PanelDevice>()
    private val pairCodes = ArrayList<PairCode>()
    private var pairFailures = 0

    init {
        loadUsage()
        loadUnlocks()
        loadDevices()
    }

    fun addListener(l: () -> Unit) {
        listeners += l
    }

    fun removeListener(l: () -> Unit) {
        listeners -= l
    }

    private fun changed() {
        version++
        LauncherApp.main.post { listeners.forEach { it() } }
    }

    // ---- rules -------------------------------------------------------------------------

    fun update(change: (ParentalConfig) -> ParentalConfig) {
        synchronized(lock) {
            config = change(config)
            sp.edit().putString(KEY_CONFIG, ParentalJson.configToJson(config).toString()).apply()
        }
        changed()
    }

    private fun loadConfig(): ParentalConfig = try {
        sp.getString(KEY_CONFIG, null)?.let { ParentalJson.configFromJson(JSONObject(it)) } ?: ParentalConfig()
    } catch (e: Exception) {
        ParentalConfig()
    }

    // ---- usage per day -----------------------------------------------------------------

    fun usedMs(day: String, pkg: String): Long = synchronized(lock) {
        roll(day)
        used[pkg] ?: 0L
    }

    fun bonusMinutes(day: String, pkg: String): Int = synchronized(lock) {
        roll(day)
        bonus[pkg] ?: 0
    }

    /** Called often by the watcher: saved, but screens aren't notified. */
    fun addUsage(day: String, pkg: String, ms: Long) {
        if (ms <= 0) return
        synchronized(lock) {
            roll(day)
            used[pkg] = (used[pkg] ?: 0L) + ms
            saveUsage()
        }
    }

    fun addBonus(day: String, pkg: String, minutes: Int) {
        synchronized(lock) {
            roll(day)
            bonus[pkg] = ((bonus[pkg] ?: 0) + minutes).coerceIn(0, LIMIT_MAX)
            saveUsage()
        }
        changed()
    }

    private fun roll(day: String) {
        if (day == usageDay) return
        usageDay = day
        used.clear()
        bonus.clear()
    }

    private fun saveUsage() {
        val o = JSONObject().apply {
            put("day", usageDay)
            put("used", JSONObject(used as Map<*, *>))
            put("bonus", JSONObject(bonus as Map<*, *>))
        }
        sp.edit().putString(KEY_USAGE, o.toString()).apply()
    }

    private fun loadUsage() {
        try {
            val o = JSONObject(sp.getString(KEY_USAGE, null) ?: return)
            usageDay = o.optString("day")
            o.optJSONObject("used")?.let { u -> for (k in u.keys()) used[k] = u.optLong(k) }
            o.optJSONObject("bonus")?.let { b -> for (k in b.keys()) bonus[k] = b.optInt(k) }
        } catch (e: Exception) {
            // Corrupt data: start the day from zero.
        }
    }

    // ---- unlocks -----------------------------------------------------------------------

    fun unlockedUntil(key: String): Long = synchronized(lock) { unlocks[key] ?: 0L }

    /** [until] = 0 removes the unlock. */
    fun setUnlock(key: String, until: Long) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            if (until <= now) unlocks.remove(key) else unlocks[key] = until
            unlocks.entries.removeAll { it.value <= now }
            sp.edit().putString(KEY_UNLOCKS, JSONObject(unlocks as Map<*, *>).toString()).apply()
        }
        changed()
    }

    private fun loadUnlocks() {
        try {
            val o = JSONObject(sp.getString(KEY_UNLOCKS, null) ?: return)
            for (k in o.keys()) unlocks[k] = o.optLong(k)
        } catch (e: Exception) {
            // Ignore: no unlocks.
        }
    }

    // ---- paired phones -----------------------------------------------------------------

    fun devices(): List<PanelDevice> = synchronized(lock) { devices.toList() }

    fun hasDevices(): Boolean = synchronized(lock) { devices.isNotEmpty() }

    fun deviceForToken(token: String?): PanelDevice? {
        if (token.isNullOrEmpty() || token.length > 200) return null
        val h = hash(token)
        return synchronized(lock) {
            devices.firstOrNull { MessageDigest.isEqual(it.tokenHash.toByteArray(), h.toByteArray()) }
        }
    }

    /** Remembers when a phone last used the panel (saved at most once a minute). */
    fun touchDevice(id: String) {
        synchronized(lock) {
            val i = devices.indexOfFirst { it.id == id }
            if (i < 0) return
            val d = devices[i]
            val now = System.currentTimeMillis()
            if (now - d.lastSeen < 60_000L) return
            devices[i] = PanelDevice(d.id, d.name, d.tokenHash, d.pairedAt, now)
            saveDevices()
        }
    }

    fun removeDevice(id: String): Boolean {
        val removed = synchronized(lock) {
            devices.removeAll { it.id == id }.also { if (it) saveDevices() }
        }
        if (removed) changed()
        return removed
    }

    private fun saveDevices() {
        val a = JSONArray()
        for (d in devices) {
            a.put(JSONObject().apply {
                put("id", d.id)
                put("name", d.name)
                put("tokenHash", d.tokenHash)
                put("pairedAt", d.pairedAt)
                put("lastSeen", d.lastSeen)
            })
        }
        sp.edit().putString(KEY_DEVICES, a.toString()).apply()
    }

    private fun loadDevices() {
        try {
            val a = JSONArray(sp.getString(KEY_DEVICES, null) ?: return)
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val hash = o.optString("tokenHash")
                if (hash.isEmpty()) continue
                devices += PanelDevice(o.optString("id"), o.optString("name"), hash, o.optLong("pairedAt"), o.optLong("lastSeen"))
            }
        } catch (e: Exception) {
            // Ignore: no paired phones.
        }
    }

    // ---- pairing -----------------------------------------------------------------------

    /** A one-time code to pair a phone, valid for 10 minutes. */
    fun newPairCode(): PairCode = synchronized(lock) {
        val now = System.currentTimeMillis()
        pairCodes.removeAll { it.expiresAt <= now }
        while (pairCodes.size >= 3) pairCodes.removeAt(0)
        pairFailures = 0
        val code = buildString { repeat(8) { append(PAIR_ALPHABET[random.nextInt(PAIR_ALPHABET.length)]) } }
        PairCode(code, now + PAIR_TTL_MS).also { pairCodes += it }
    }

    /** The newest valid code, if any (the TV shows it while pairing). */
    fun activePairCode(): PairCode? = synchronized(lock) {
        val now = System.currentTimeMillis()
        pairCodes.lastOrNull { it.expiresAt > now }
    }

    fun cancelPairCodes() {
        synchronized(lock) { pairCodes.clear() }
    }

    fun redeem(rawCode: String, rawName: String): PairResult {
        val code = rawCode.uppercase().filter { it in PAIR_ALPHABET }
        val result = synchronized(lock) {
            val now = System.currentTimeMillis()
            pairCodes.removeAll { it.expiresAt <= now }
            if (pairFailures >= MAX_PAIR_FAILURES) return@synchronized PairResult.TooManyAttempts
            val match = pairCodes.firstOrNull { MessageDigest.isEqual(it.code.toByteArray(), code.toByteArray()) }
            if (match == null) {
                pairFailures++
                // Too many wrong codes: every pending code is cancelled.
                if (pairFailures >= MAX_PAIR_FAILURES) pairCodes.clear()
                return@synchronized PairResult.BadCode
            }
            pairCodes.remove(match)
            pairFailures = 0
            val token = randomToken(32)
            val name = rawName.trim().take(40).ifEmpty { "?" }
            val device = PanelDevice(randomToken(9), name, hash(token), now, now)
            val first = devices.isEmpty()
            devices += device
            saveDevices()
            PairResult.Ok(device, token, first)
        }
        if (result is PairResult.Ok) changed()
        return result
    }

    private fun randomToken(bytes: Int): String {
        val b = ByteArray(bytes).also { random.nextBytes(it) }
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        const val PAIR_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
        const val PAIR_TTL_MS = 10 * 60 * 1000L
        const val MAX_PAIR_FAILURES = 5
        private const val KEY_CONFIG = "config"
        private const val KEY_USAGE = "usage"
        private const val KEY_UNLOCKS = "unlocks"
        private const val KEY_DEVICES = "devices"
    }
}
