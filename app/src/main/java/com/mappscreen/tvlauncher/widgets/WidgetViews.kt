package com.mappscreen.tvlauncher.widgets

import android.app.ActivityManager
import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.ConnectivityManager
import android.os.Environment
import android.os.StatFs
import android.text.TextUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import com.mappscreen.tvlauncher.home.Skin
import com.mappscreen.tvlauncher.util.Colors
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** The widgets the launcher offers. They are part of the launcher: no extra apps, no code from outside. */
enum class WidgetKind(val id: String, val title: Int, val description: Int) {
    WEATHER("weather", R.string.widget_weather, R.string.widget_weather_desc),
    CLOCKS("clocks", R.string.widget_clocks, R.string.widget_clocks_desc),
    SYSTEM("system", R.string.widget_system, R.string.widget_system_desc),
    NETWORK("network", R.string.widget_network, R.string.widget_network_desc),
    NEWS("news", R.string.widget_news, R.string.widget_news_desc),
    NOTE("note", R.string.widget_note, R.string.widget_note_desc),
    COUNTDOWN("countdown", R.string.widget_countdown, R.string.widget_countdown_desc);

    /** Widgets without settings are simply turned on or off. */
    val configurable: Boolean get() = this != SYSTEM && this != NETWORK

    companion object {
        fun of(id: String): WidgetKind? = entries.firstOrNull { it.id == id }
    }
}

object WidgetFactory {
    fun create(kind: WidgetKind, ctx: Context, skin: Skin, prefs: LauncherPrefs): WidgetCard = when (kind) {
        WidgetKind.WEATHER -> WeatherCard(ctx, skin, prefs)
        WidgetKind.CLOCKS -> ClocksCard(ctx, skin, prefs)
        WidgetKind.SYSTEM -> SystemCard(ctx, skin, prefs)
        WidgetKind.NETWORK -> NetworkCard(ctx, skin, prefs)
        WidgetKind.NEWS -> NewsCard(ctx, skin, prefs)
        WidgetKind.NOTE -> NoteCard(ctx, skin, prefs)
        WidgetKind.COUNTDOWN -> CountdownCard(ctx, skin, prefs)
    }
}

/** A focusable card styled like the template's tiles (background, border, corners, fonts). */
abstract class WidgetCard(
    ctx: Context,
    val kind: WidgetKind,
    protected val skin: Skin,
    protected val prefs: LauncherPrefs,
    widthUnits: Int,
) : LinearLayout(ctx) {
    protected val u = skin.u
    val cardW = u.px(widthUnits)
    val cardH = u.px(HEIGHT)
    private val bg = GradientDrawable()
    private val restStroke: Int
    private val restColor: Int
    private val focusStroke: Int
    private val focusColor: Int
    protected val text = skin.style.textColor
    protected val secondary = skin.style.secondaryTextColor

    init {
        orientation = VERTICAL
        isFocusable = true
        isClickable = true
        isLongClickable = true
        contentDescription = ctx.getString(kind.title)
        setPadding(u.px(14), u.px(10), u.px(14), u.px(10))
        val ts = skin.style.tile
        bg.cornerRadius = u.pxf(ts.cornerRadius.coerceAtMost(24))
        bg.setColor(ts.background ?: Colors.withAlpha(text, 0.10f))
        restStroke = if (ts.borderWidth > 0) u.px(ts.borderWidth).coerceAtLeast(1) else 0
        restColor = ts.borderColor
        focusStroke = u.px(if (ts.focus.borderWidth > 0) ts.focus.borderWidth else 2).coerceAtLeast(1)
        focusColor = ts.focus.borderColor
        bg.setStroke(restStroke, restColor)
        background = bg
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (gainFocus) bg.setStroke(focusStroke, focusColor) else bg.setStroke(restStroke, restColor)
        val s = if (gainFocus) 1.05f else 1f
        animate().scaleX(s).scaleY(s).setDuration(150).start()
        translationZ = if (gainFocus) u.pxf(8) else 0f
    }

    /** Updates the content (called when the home screen comes back). */
    open fun refresh() {}

    protected fun label(size: Int, color: Int = text, display: Boolean = false, lines: Int = 1) = TextView(context).apply {
        skin.text(this, size, color, display = display)
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
    }

    protected fun row() = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    /** Runs [work] in the background and [done] on the main thread if the card is still shown. */
    protected fun <T> load(work: () -> T, done: (T) -> Unit) {
        LauncherApp.io.execute {
            val r = runCatching(work).getOrNull()
            LauncherApp.main.post { if (isAttachedToWindow && r != null) done(r) }
        }
    }

    companion object {
        const val HEIGHT = 112
        const val CACHE_MS = 30 * 60 * 1000L
    }
}

// ---- weather ---------------------------------------------------------------------------------

class WeatherCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) : WidgetCard(ctx, WidgetKind.WEATHER, skin, prefs, 300) {
    private val icon = label(30)
    private val temp = label(32, display = true)
    private val city = label(13, secondary)
    private val condition = label(13)
    private val forecast = row()

    init {
        val top = row()
        top.addView(icon)
        top.addView(temp, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = u.px(8) })
        val names = LinearLayout(ctx).apply { orientation = VERTICAL }
        names.addView(city)
        names.addView(condition)
        top.addView(names, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = u.px(12) })
        addView(top)
        addView(forecast, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(8) })
        refresh()
    }

    override fun refresh() {
        val name = prefs.widgetSetting("weather.name")
        val lat = prefs.widgetSetting("weather.lat")?.toDoubleOrNull()
        val lon = prefs.widgetSetting("weather.lon")?.toDoubleOrNull()
        if (name == null || lat == null || lon == null) {
            icon.text = "🌤️"
            temp.text = ""
            city.text = context.getString(R.string.widget_weather)
            condition.text = context.getString(R.string.widget_weather_pick)
            return
        }
        city.text = name
        prefs.cached("weather")?.let { show(it) }
        if (System.currentTimeMillis() - prefs.cachedAt("weather") > CACHE_MS) {
            val f = prefs.widgetSetting("weather.units") == "f"
            load({ Weather.fetch(lat, lon, f) }) { json ->
                if (Weather.parse(json) != null) {
                    prefs.putCache("weather", json)
                    show(json)
                }
            }
        }
    }

    private fun show(json: String) {
        val r = Weather.parse(json) ?: return
        icon.text = Weather.icon(r.code, r.isDay)
        temp.text = "${r.temp.roundToInt()}°"
        condition.text = context.getString(Weather.describe(r.code))
        forecast.removeAllViews()
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        r.days.drop(1).take(3).forEach { d ->
            val t = label(12, secondary).apply {
                text = "${d.date?.let { dayFmt.format(it) } ?: ""} ${Weather.icon(d.code)} ${d.max.roundToInt()}°/${d.min.roundToInt()}°"
            }
            forecast.addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }
}

// ---- world clocks ----------------------------------------------------------------------------

object Zones {
    /** Time zone id → city name (es, en). */
    val ALL = listOf(
        "Europe/Madrid" to ("Madrid" to "Madrid"),
        "Atlantic/Canary" to ("Canarias" to "Canary Islands"),
        "Europe/Lisbon" to ("Lisboa" to "Lisbon"),
        "Europe/London" to ("Londres" to "London"),
        "Europe/Paris" to ("París" to "Paris"),
        "Europe/Berlin" to ("Berlín" to "Berlin"),
        "Europe/Rome" to ("Roma" to "Rome"),
        "Europe/Moscow" to ("Moscú" to "Moscow"),
        "America/New_York" to ("Nueva York" to "New York"),
        "America/Chicago" to ("Chicago" to "Chicago"),
        "America/Los_Angeles" to ("Los Ángeles" to "Los Angeles"),
        "America/Mexico_City" to ("Ciudad de México" to "Mexico City"),
        "America/Bogota" to ("Bogotá" to "Bogotá"),
        "America/Lima" to ("Lima" to "Lima"),
        "America/Caracas" to ("Caracas" to "Caracas"),
        "America/Santiago" to ("Santiago de Chile" to "Santiago"),
        "America/Argentina/Buenos_Aires" to ("Buenos Aires" to "Buenos Aires"),
        "America/Sao_Paulo" to ("São Paulo" to "São Paulo"),
        "Asia/Dubai" to ("Dubái" to "Dubai"),
        "Asia/Kolkata" to ("Bombay" to "Mumbai"),
        "Asia/Shanghai" to ("Pekín" to "Beijing"),
        "Asia/Tokyo" to ("Tokio" to "Tokyo"),
        "Australia/Sydney" to ("Sídney" to "Sydney"),
        "Pacific/Honolulu" to ("Honolulu" to "Honolulu"),
    )
    val DEFAULT = listOf("Europe/London", "America/New_York", "Asia/Tokyo")

    fun name(id: String): String {
        val n = ALL.firstOrNull { it.first == id }?.second ?: return id.substringAfterLast('/').replace('_', ' ')
        return if (Locale.getDefault().language == "es") n.first else n.second
    }
}

class ClocksCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) :
    WidgetCard(ctx, WidgetKind.CLOCKS, skin, prefs, 40 + 120 * zones(prefs).size) {

    init {
        val r = row().apply { gravity = Gravity.CENTER }
        val days = SimpleDateFormat("EEE", Locale.getDefault())
        for (id in zones(prefs)) {
            val col = LinearLayout(ctx).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            col.addView(label(12, secondary).apply { text = Zones.name(id) })
            col.addView(TextClock(ctx).apply {
                timeZone = id
                format12Hour = "h:mm"
                format24Hour = "HH:mm"
                skin.text(this, 26, display = true)
            })
            // The day there, only when it isn't today here.
            val tz = TimeZone.getTimeZone(id)
            val there = Calendar.getInstance(tz)
            val here = Calendar.getInstance()
            if (there.get(Calendar.DAY_OF_YEAR) != here.get(Calendar.DAY_OF_YEAR)) {
                days.timeZone = tz
                col.addView(label(11, secondary).apply { text = days.format(there.time) })
            }
            r.addView(col, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
        gravity = Gravity.CENTER_VERTICAL
        addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    companion object {
        fun zones(prefs: LauncherPrefs): List<String> =
            prefs.widgetSetting("clocks.zones")?.split('\n')?.filter { it.isNotBlank() }?.take(4)?.ifEmpty { null } ?: Zones.DEFAULT
    }
}

// ---- system ----------------------------------------------------------------------------------

class SystemCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) : WidgetCard(ctx, WidgetKind.SYSTEM, skin, prefs, 280) {
    private val ram = label(12, secondary)
    private val ramBar = bar()
    private val disk = label(12, secondary)
    private val diskBar = bar()
    private val tick = object : Runnable {
        override fun run() {
            refresh()
            postDelayed(this, 15_000)
        }
    }

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(ram)
        addView(ramBar.first, LayoutParams(LayoutParams.MATCH_PARENT, u.px(6)).apply { topMargin = u.px(4) })
        addView(disk, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(10) })
        addView(diskBar.first, LayoutParams(LayoutParams.MATCH_PARENT, u.px(6)).apply { topMargin = u.px(4) })
        refresh()
    }

    /** A thin progress bar in the template's colors; the second value sets its level (0..10000). */
    private fun bar(): Pair<View, ClipDrawable> {
        val r = u.pxf(3)
        val track = GradientDrawable().apply {
            cornerRadius = r
            setColor(Colors.withAlpha(text, 0.15f))
        }
        val fill = ClipDrawable(GradientDrawable().apply {
            cornerRadius = r
            setColor(skin.style.accentColor)
        }, Gravity.START, ClipDrawable.HORIZONTAL)
        val v = View(context).apply { background = LayerDrawable(arrayOf(track, fill)) }
        return v to fill
    }

    override fun refresh() {
        val c = context
        val mi = ActivityManager.MemoryInfo()
        (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        ram.text = c.getString(R.string.widget_system_ram, Formatter.formatShortFileSize(c, mi.availMem), Formatter.formatShortFileSize(c, mi.totalMem))
        ramBar.second.level = level(mi.totalMem - mi.availMem, mi.totalMem)
        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.blockCountLong * st.blockSizeLong
        val free = st.availableBlocksLong * st.blockSizeLong
        disk.text = c.getString(R.string.widget_system_disk, Formatter.formatShortFileSize(c, free), Formatter.formatShortFileSize(c, total))
        diskBar.second.level = level(total - free, total)
    }

    private fun level(used: Long, total: Long) = if (total <= 0) 0 else (used * 10_000 / total).toInt().coerceIn(0, 10_000)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postDelayed(tick, 15_000)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }
}

// ---- network ---------------------------------------------------------------------------------

class NetworkCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) : WidgetCard(ctx, WidgetKind.NETWORK, skin, prefs, 260) {
    private val type = label(18, display = true)
    private val ip = label(14, secondary)

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(label(12, secondary).apply { text = ctx.getString(R.string.widget_network) })
        addView(type, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(2) })
        addView(ip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(2) })
        refresh()
    }

    @Suppress("DEPRECATION")
    override fun refresh() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val info = runCatching { cm.activeNetworkInfo }.getOrNull()
        type.text = when {
            info == null || !info.isConnected -> context.getString(R.string.widget_network_none)
            info.type == ConnectivityManager.TYPE_WIFI -> "📶 Wi-Fi"
            info.type == ConnectivityManager.TYPE_ETHERNET -> "🔌 Ethernet"
            else -> info.typeName
        }
        ip.text = localIp()?.let { context.getString(R.string.widget_network_ip, it) } ?: ""
    }

    private fun localIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()
}

// ---- news ------------------------------------------------------------------------------------

class NewsCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) : WidgetCard(ctx, WidgetKind.NEWS, skin, prefs, 420) {
    private val source = label(12, secondary)
    private val lines = List(3) { label(13) }

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(source)
        lines.forEach { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(3) }) }
        refresh()
    }

    override fun refresh() {
        val url = prefs.widgetSetting("news.url")
        if (url == null) {
            source.text = context.getString(R.string.widget_news)
            lines[0].text = context.getString(R.string.widget_news_pick)
            lines[1].text = ""
            lines[2].text = ""
            return
        }
        prefs.cached("news")?.let { show(it) }
        if (System.currentTimeMillis() - prefs.cachedAt("news") > CACHE_MS) {
            load({ Feeds.fetch(url) }) { xml ->
                if (Feeds.parse(xml) != null) {
                    prefs.putCache("news", xml)
                    show(xml)
                }
            }
        }
    }

    private fun show(xml: String) {
        val f = Feeds.parse(xml) ?: return
        source.text = f.title.ifBlank { context.getString(R.string.widget_news) }
        lines.forEachIndexed { i, tv -> tv.text = f.headlines.getOrNull(i)?.let { "• $it" } ?: "" }
    }
}

// ---- note ------------------------------------------------------------------------------------

class NoteCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) : WidgetCard(ctx, WidgetKind.NOTE, skin, prefs, 300) {
    private val title = label(15, display = true)
    private val body = label(13, secondary, lines = 3)

    init {
        addView(title)
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(4) })
        refresh()
    }

    override fun refresh() {
        val t = prefs.widgetSetting("note.title")
        val b = prefs.widgetSetting("note.text")
        title.text = t ?: "📝 " + context.getString(R.string.widget_note)
        body.text = b ?: context.getString(R.string.widget_note_pick)
    }
}

// ---- countdown -------------------------------------------------------------------------------

class CountdownCard(ctx: Context, skin: Skin, prefs: LauncherPrefs) : WidgetCard(ctx, WidgetKind.COUNTDOWN, skin, prefs, 230) {
    private val title = label(13, secondary)
    private val big = label(34, display = true)

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(title)
        addView(big)
        refresh()
    }

    override fun refresh() {
        val t = prefs.widgetSetting("countdown.title")
        val date = prefs.widgetSetting("countdown.date")?.let { parseDate(it) }
        title.text = t ?: context.getString(R.string.widget_countdown)
        if (date == null) {
            big.text = "⏳"
            title.text = context.getString(R.string.widget_countdown_pick)
            return
        }
        val days = daysUntil(date)
        big.text = when {
            days > 0 -> context.resources.getQuantityString(R.plurals.widget_countdown_days, days.toInt(), days.toInt())
            days == 0L -> context.getString(R.string.widget_countdown_today)
            else -> context.resources.getQuantityString(R.plurals.widget_countdown_ago, (-days).toInt(), (-days).toInt())
        }
    }

    companion object {
        fun parseDate(s: String): Calendar? = runCatching {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(s.trim()) ?: return null
            Calendar.getInstance().apply { time = d }
        }.getOrNull()

        fun daysUntil(target: Calendar): Long {
            val today = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val t = (target.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            // Round: a daylight-saving change makes some days 23 or 25 hours long.
            return Math.round((t.timeInMillis - today.timeInMillis) / TimeUnit.DAYS.toMillis(1).toDouble())
        }
    }
}
