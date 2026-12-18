package com.mappscreen.tvlauncher.template

import android.graphics.Color
import com.mappscreen.tvlauncher.util.Colors
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.min

open class TemplateException(message: String) : Exception(message)

class TemplateTooNewException(val format: Int) : TemplateException("format $format")

/**
 * Parses template.json (format 1). Lenient on purpose: unknown keys and section types are
 * ignored (so newer templates still open in older launchers), bad values fall back to
 * defaults, and every size is clamped so a template can't break the screen.
 * The full format is documented in docs/TEMPLATES.md.
 */
object TemplateParser {
    const val FORMAT = 1
    const val FILE = "template.json"
    private val ID_RE = Regex("^[a-z0-9][a-z0-9._-]{0,63}$")
    private val BUTTONS = setOf("settings", "launcher", "templates", "inputs", "widgets")
    private val DEFAULT_BUTTONS = listOf("inputs", "templates", "launcher", "settings")
    private val DEFAULT_TILE_SHADOW = ShadowSpec(0xFF000000.toInt(), 5f, 5f, 0f)

    fun parse(text: String, files: TemplateFiles, builtIn: Boolean, stamp: Long = 0L): Template {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw TemplateException("template.json: ${e.message}")
        }
        val format = root.int("format", 1, 1, 1000)
        if (format > FORMAT) throw TemplateTooNewException(format)
        val id = (root.str("id") ?: "").lowercase()
        if (!ID_RE.matches(id)) throw TemplateException("invalid id \"$id\" (use a-z, 0-9, . _ -)")
        val style = parseStyle(root.optJSONObject("style"))
        return Template(
            id = id,
            name = LText.parse(root.opt("name")) ?: LText.of(id),
            version = root.str("version") ?: "1.0.0",
            author = root.str("author") ?: "",
            description = LText.parse(root.opt("description")),
            format = format,
            preview = root.str("preview"),
            builtIn = builtIn,
            style = style,
            layout = parseLayout(root.optJSONObject("layout"), style),
            files = files,
            stamp = stamp,
        )
    }

    // ---- style -------------------------------------------------------------------------

    private fun parseStyle(o: JSONObject?): Style {
        val s = o ?: JSONObject()
        val text = s.color("textColor", Color.WHITE)
        val accent = s.color("accentColor", Colors.DEFAULT_ACCENT)
        return Style(
            font = s.str("font"),
            displayFont = s.str("displayFont"),
            textColor = text,
            secondaryTextColor = s.color("secondaryTextColor", Colors.withAlpha(text, 0.65f)),
            accentColor = accent,
            background = parseBackground(s.opt("background")),
            glow = parseGlow(s.opt("glow")),
            tile = parseTile(s.optJSONObject("tile"), defaultTile(text)),
            textShadow = s.optJSONObject("textShadow")?.let { parseShadow(it, ShadowSpec(0x99000000.toInt(), 0f, 2f, 4f)) },
            buttonRadius = s.int("buttonRadius", -1, -1, 100),
        )
    }

    private fun parseShadow(o: JSONObject, def: ShadowSpec) = ShadowSpec(
        color = o.color("color", def.color),
        x = o.float("x", def.x, -40f, 40f),
        y = o.float("y", def.y, -40f, 40f),
        radius = o.float("radius", def.radius, 0f, 40f),
    )

    private fun defaultTile(text: Int) = TileStyle(
        shape = TileShape.BANNER,
        width = 160,
        height = 90,
        cornerRadius = 10,
        spacing = 18,
        background = 0x1FFFFFFF,
        iconSize = 48,
        label = LabelMode.FOCUSED,
        labelSize = 13,
        labelColor = text,
        focus = FocusStyle(1.12f, Color.WHITE, 3, true),
        borderColor = 0,
        borderWidth = 0,
        shadow = null,
        pixelate = 0,
        tint = null,
    )

    private fun parseTile(o: JSONObject?, base: TileStyle): TileStyle {
        if (o == null) return base
        val bg = o.str("background")
        val background = when {
            bg == null -> base.background
            bg.equals("auto", ignoreCase = true) -> null
            else -> Colors.parse(bg, base.background ?: 0x1FFFFFFF)
        }
        val f = o.optJSONObject("focus")
        val focus = if (f == null) base.focus else FocusStyle(
            scale = f.float("scale", base.focus.scale, 1f, 1.5f),
            borderColor = f.color("borderColor", base.focus.borderColor),
            borderWidth = f.int("borderWidth", base.focus.borderWidth, 0, 12),
            glow = f.bool("glow", base.focus.glow),
            shine = f.bool("shine", base.focus.shine),
        )
        val border = o.optJSONObject("border")
        val shadow = when (val sh = o.opt("shadow")) {
            is Boolean -> if (sh) base.shadow ?: DEFAULT_TILE_SHADOW else null
            is JSONObject -> parseShadow(sh, base.shadow ?: DEFAULT_TILE_SHADOW)
            else -> base.shadow
        }
        val tintStr = o.str("tint")
        val tint = when {
            tintStr == null -> base.tint
            tintStr.equals("none", ignoreCase = true) -> null
            else -> Colors.parseOrNull(tintStr) ?: base.tint
        }
        return TileStyle(
            shape = enumOf(o.str("shape"), base.shape, TileShape.entries),
            width = o.int("width", base.width, 32, 640),
            height = o.int("height", base.height, 32, 400),
            cornerRadius = o.int("cornerRadius", base.cornerRadius, 0, 320),
            spacing = o.int("spacing", base.spacing, 0, 120),
            background = background,
            iconSize = o.int("iconSize", base.iconSize, 12, 256),
            label = enumOf(o.str("label"), base.label, LabelMode.entries),
            labelSize = o.int("labelSize", base.labelSize, 6, 48),
            labelColor = o.color("labelColor", base.labelColor),
            focus = focus,
            borderColor = border?.color("color", base.borderColor.takeIf { it != 0 } ?: Color.WHITE) ?: base.borderColor,
            borderWidth = border?.int("width", 2, 0, 12) ?: base.borderWidth,
            shadow = shadow,
            pixelate = o.int("pixelate", base.pixelate, 0, 32),
            tint = tint,
        )
    }

    private fun parseBackground(v: Any?): BackgroundSpec {
        val def = BackgroundSpec("gradient", intArrayOf(0xFF04060B.toInt(), 0xFF0B1322.toInt()), 180, null, 0f)
        return when (v) {
            is String -> BackgroundSpec("color", intArrayOf(Colors.parse(v, Color.BLACK)), 180, null, 0f)
            is JSONObject -> {
                val type = v.str("type")?.lowercase() ?: when {
                    v.has("image") -> "image"
                    v.has("colors") -> "gradient"
                    else -> "color"
                }
                val colors = ArrayList<Int>()
                v.str("color")?.let { colors += Colors.parse(it, Color.BLACK) }
                v.optJSONArray("colors")?.let { arr ->
                    for (i in 0 until min(arr.length(), 8)) colors += Colors.parse(arr.opt(i) as? String, Color.BLACK)
                }
                if (colors.isEmpty()) colors += def.colors.toList()
                if (colors.size == 1 && type == "gradient") colors += colors[0]
                BackgroundSpec(
                    type = if (type in setOf("color", "gradient", "image")) type else "gradient",
                    colors = colors.toIntArray(),
                    angle = v.int("angle", 180, -360, 720),
                    image = v.str("image"),
                    dim = v.float("dim", 0f, 0f, 1f),
                    pixelated = v.bool("pixelated", false),
                )
            }
            else -> def
        }
    }

    private fun parseGlow(v: Any?): GlowSpec = when (v) {
        is Boolean -> GlowSpec(v, 0.32f, 0.5f, 0f, 0.85f)
        is JSONObject -> GlowSpec(
            enabled = v.bool("enabled", true),
            opacity = v.float("opacity", 0.32f, 0f, 1f),
            x = v.float("x", 0.5f, -1f, 2f),
            y = v.float("y", 0f, -1f, 2f),
            radius = v.float("radius", 0.85f, 0.05f, 3f),
        )
        else -> GlowSpec(true, 0.32f, 0.5f, 0f, 0.85f)
    }

    // ---- layout ------------------------------------------------------------------------

    private fun parseLayout(o: JSONObject?, style: Style): Layout {
        val l = o ?: JSONObject()
        val sections = parseSections(l.optJSONArray("sections"), style).ifEmpty { defaultSections(style) }
        val sidebar = l.optJSONObject("sidebar")?.let { s ->
            Sidebar(
                width = s.int("width", 260, 80, 600),
                background = s.color("background", 0x33000000),
                padding = parseInsets(s.opt("padding"), Insets(28, 27, 20, 27)),
                sections = parseSections(s.optJSONArray("sections"), style),
                end = s.str("position").equals("end", ignoreCase = true),
            )
        }
        return Layout(
            padding = parseInsets(l.opt("padding"), Insets(48, 27, 48, 27)),
            spacing = l.int("spacing", 20, 0, 200),
            sidebar = sidebar,
            sections = sections,
        )
    }

    private fun defaultSections(style: Style): List<Section> = listOf(
        Section.Header(true, true, 30, DEFAULT_BUTTONS),
        Section.Apps("favorites", Display.ROW, 5, null, true, 16, 0, Align.START, style.tile, true),
        Section.Apps("others", Display.GRID, 5, null, true, 16, 0, Align.START, style.tile, true),
    )

    private fun parseInsets(v: Any?, def: Insets): Insets {
        fun c(n: Int) = n.coerceIn(0, 300)
        return when (v) {
            is Number -> c(v.toInt()).let { Insets(it, it, it, it) }
            is JSONArray -> when (v.length()) {
                4 -> Insets(c(v.optInt(0)), c(v.optInt(1)), c(v.optInt(2)), c(v.optInt(3)))
                2 -> Insets(c(v.optInt(0)), c(v.optInt(1)), c(v.optInt(0)), c(v.optInt(1)))
                1 -> c(v.optInt(0)).let { Insets(it, it, it, it) }
                else -> def
            }
            is JSONObject -> Insets(
                v.int("left", def.left, 0, 300), v.int("top", def.top, 0, 300),
                v.int("right", def.right, 0, 300), v.int("bottom", def.bottom, 0, 300),
            )
            else -> def
        }
    }

    private fun parseSections(arr: JSONArray?, style: Style): List<Section> {
        if (arr == null) return emptyList()
        val out = ArrayList<Section>()
        for (i in 0 until min(arr.length(), 40)) {
            val o = arr.optJSONObject(i) ?: continue
            parseSection(o, style)?.let { out += it }
        }
        return out
    }

    private fun parseSection(o: JSONObject, style: Style): Section? = when (o.str("type")?.lowercase()) {
        "header" -> Section.Header(
            clock = o.bool("clock", true),
            date = o.bool("date", true),
            clockSize = o.int("clockSize", 30, 10, 200),
            buttons = buttons(o, DEFAULT_BUTTONS),
        )
        "clock" -> Section.Clock(
            size = o.int("size", 96, 10, 300),
            date = o.bool("date", true),
            dateSize = o.int("dateSize", 18, 6, 100),
            align = enumOf(o.str("align"), Align.CENTER, Align.entries),
            light = o.bool("light", true),
        )
        "hero" -> {
            val frame = o.optJSONObject("artBorder")
            val art = o.bool("art", true)
            Section.Hero(
                height = o.int("height", 150, 40, 480),
                nameSize = o.int("nameSize", 36, 10, 120),
                hint = o.bool("hint", true),
                art = art,
                artAlign = enumOf(o.str("artAlign"), ArtAlign.END, ArtAlign.entries),
                align = enumOf(o.str("align"), Align.START, Align.entries),
                backdrop = o.bool("backdrop", false),
                bleed = o.bool("bleed", false),
                artRadius = o.int("artRadius", 12, 0, 200),
                artBorderColor = frame?.color("color", Color.WHITE) ?: 0,
                artBorderWidth = frame?.int("width", 2, 0, 12) ?: 0,
                pixelate = o.int("pixelate", 0, 0, 32),
                // Without art there is no screen to show them in: they go to their usual place.
                content = art && o.bool("content", false),
                widgets = art && o.bool("widgets", false),
            )
        }
        "apps" -> Section.Apps(
            source = o.str("source") ?: "all",
            display = enumOf(o.str("display"), Display.ROW, Display.entries),
            columns = o.int("columns", 5, 1, 12),
            title = LText.parse(o.opt("title")),
            showTitle = o.bool("showTitle", true),
            titleSize = o.int("titleSize", 16, 6, 80),
            max = o.int("max", 0, 0, 500),
            align = enumOf(o.str("align"), Align.START, Align.entries),
            tile = parseTile(o.optJSONObject("tile"), style.tile),
            hideIfEmpty = o.bool("hideIfEmpty", true),
            height = o.int("height", 440, 120, 540),
        )
        "buttons" -> Section.Buttons(
            buttons = buttons(o, listOf("templates", "launcher", "settings")),
            align = enumOf(o.str("align"), Align.START, Align.entries),
            vertical = o.str("orientation").equals("vertical", ignoreCase = true),
        )
        "spacer" -> Section.Spacer(o.int("height", 24, 0, 540))
        "widgets" -> Section.Widgets(
            title = LText.parse(o.opt("title")),
            showTitle = o.bool("showTitle", false),
            titleSize = o.int("titleSize", 16, 6, 80),
        )
        "content" -> Section.Content(titleSize = o.int("titleSize", 15, 6, 80))
        "text" -> LText.parse(o.opt("text"))?.let {
            Section.Text(
                text = it,
                size = o.int("size", 14, 6, 160),
                color = o.str("color")?.let { c -> Colors.parse(c, style.textColor) },
                align = enumOf(o.str("align"), Align.START, Align.entries),
                display = o.bool("displayFont", false),
                blink = o.bool("blink", false),
                cursor = when (val c = o.opt("cursor")) {
                    true -> "█"
                    is String -> c.take(2).ifBlank { null }
                    else -> null
                },
            )
        }
        else -> null
    }

    private fun buttons(o: JSONObject, def: List<String>): List<String> {
        val arr = o.optJSONArray("buttons") ?: return def
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val b = (arr.opt(i) as? String)?.trim()?.lowercase() ?: continue
            if (b in BUTTONS && b !in out) out += b
        }
        return out
    }

    // ---- JSON helpers ------------------------------------------------------------------

    private fun JSONObject.str(k: String): String? = (opt(k) as? String)?.trim()?.takeIf { it.isNotEmpty() }

    private fun JSONObject.int(k: String, def: Int, min: Int, max: Int): Int {
        val v = opt(k)
        val n = (v as? Number)?.toInt() ?: (v as? String)?.trim()?.toIntOrNull() ?: return def
        return n.coerceIn(min, max)
    }

    private fun JSONObject.float(k: String, def: Float, min: Float, max: Float): Float {
        val v = opt(k)
        val n = (v as? Number)?.toFloat() ?: (v as? String)?.trim()?.toFloatOrNull() ?: return def
        if (n.isNaN()) return def
        return n.coerceIn(min, max)
    }

    private fun JSONObject.bool(k: String, def: Boolean): Boolean = (opt(k) as? Boolean) ?: def

    private fun JSONObject.color(k: String, def: Int): Int = Colors.parse(str(k), def)

    private fun <T : Enum<T>> enumOf(s: String?, def: T, values: List<T>): T =
        values.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: def
}
