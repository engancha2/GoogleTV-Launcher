package com.mappscreen.tvlauncher.template

import android.view.Gravity
import org.json.JSONObject
import java.util.Locale

/** Text that can be a plain string or a map of language → text: {"en": "Apps", "es": "Aplicaciones"}. */
class LText(private val values: Map<String, String>) {
    fun get(locale: Locale = Locale.getDefault()): String =
        values[locale.toLanguageTag()]
            ?: values[locale.language]
            ?: values["en"]
            ?: values[""]
            ?: values.values.firstOrNull()
            ?: ""

    companion object {
        fun of(s: String) = LText(mapOf("" to s))

        fun parse(o: Any?): LText? = when (o) {
            is String -> if (o.isBlank()) null else of(o.trim())
            is JSONObject -> {
                val m = HashMap<String, String>()
                val keys = o.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = o.opt(k) as? String
                    if (!v.isNullOrBlank()) m[k] = v.trim()
                }
                if (m.isEmpty()) null else LText(m)
            }
            else -> null
        }
    }
}

enum class TileShape { BANNER, ICON, CIRCLE }
enum class LabelMode { ALWAYS, FOCUSED, NEVER }
enum class Display { ROW, GRID, LIST, WHEEL }
enum class ArtAlign { END, TOP }

enum class Align {
    START, CENTER, END;

    val gravity: Int
        get() = when (this) {
            START -> Gravity.START
            CENTER -> Gravity.CENTER_HORIZONTAL
            END -> Gravity.END
        }
}

data class FocusStyle(
    val scale: Float,
    val borderColor: Int,
    val borderWidth: Int,
    val glow: Boolean,
    /** Soft light reflection on the focused tile. */
    val shine: Boolean = false,
)

/** Offset shadow in canvas units. radius 0 = hard shadow (no blur). */
data class ShadowSpec(
    val color: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
)

data class TileStyle(
    val shape: TileShape,
    val width: Int,
    val height: Int,
    val cornerRadius: Int,
    val spacing: Int,
    /** null = "auto": a dark tint of the app's own color. */
    val background: Int?,
    val iconSize: Int,
    val label: LabelMode,
    val labelSize: Int,
    val labelColor: Int,
    val focus: FocusStyle,
    /** Border that is always visible (width 0 = none). The focus border replaces it while focused. */
    val borderColor: Int,
    val borderWidth: Int,
    /** Solid shadow behind the tile (comic / pixel-art style), or null. */
    val shadow: ShadowSpec?,
    /** Size of each "pixel" of the app art in canvas units (0 = off). */
    val pixelate: Int,
    /** Paints the app art in shades of this color (monochrome), or null. */
    val tint: Int?,
)

class BackgroundSpec(
    /** color | gradient | image */
    val type: String,
    val colors: IntArray,
    /** CSS convention: 180 = top → bottom, 90 = left → right. */
    val angle: Int,
    val image: String?,
    /** 0..1 black overlay on top of the image. */
    val dim: Float,
    /** Scale the image without smoothing (pixel art). */
    val pixelated: Boolean = false,
)

class GlowSpec(
    val enabled: Boolean,
    val opacity: Float,
    /** Center as a fraction of the screen (0..1). */
    val x: Float,
    val y: Float,
    /** Radius as a fraction of the screen width. */
    val radius: Float,
)

class Style(
    val font: String?,
    val displayFont: String?,
    val textColor: Int,
    val secondaryTextColor: Int,
    val accentColor: Int,
    val background: BackgroundSpec,
    val glow: GlowSpec,
    val tile: TileStyle,
    /** Shadow or glow applied to every text, or null. */
    val textShadow: ShadowSpec? = null,
    /** Corner radius of the round buttons in canvas units; -1 = circle. */
    val buttonRadius: Int = -1,
)

class Insets(val left: Int, val top: Int, val right: Int, val bottom: Int)

sealed class Section {
    class Header(
        val clock: Boolean,
        val date: Boolean,
        val clockSize: Int,
        val buttons: List<String>,
    ) : Section()

    class Clock(
        val size: Int,
        val date: Boolean,
        val dateSize: Int,
        val align: Align,
        val light: Boolean,
    ) : Section()

    class Hero(
        val height: Int,
        val nameSize: Int,
        val hint: Boolean,
        val art: Boolean,
        /** Art to the right of the name (END) or above it, as wide as the column (TOP). */
        val artAlign: ArtAlign = ArtAlign.END,
        /** Alignment of the name and hint. */
        val align: Align = Align.START,
        /** Blurred, enlarged art of the focused app behind the whole hero. */
        val backdrop: Boolean = false,
        /** The hero reaches the edges of the screen, ignoring the layout padding. */
        val bleed: Boolean = false,
        val artRadius: Int = 12,
        val artBorderColor: Int = 0,
        val artBorderWidth: Int = 0,
        /** Pixel size for the art, in canvas units (0 = off). */
        val pixelate: Int = 0,
        /**
         * The content rows play inside the art, like on a screen: for layouts drawn to fit their
         * background, where an extra section would push everything out of place. Needs [art].
         */
        val content: Boolean = false,
        /** The widgets go inside the art too, after the content rows. Needs [art]. */
        val widgets: Boolean = false,
    ) : Section()

    class Apps(
        val source: String,
        val display: Display,
        val columns: Int,
        val title: LText?,
        val showTitle: Boolean,
        val titleSize: Int,
        val max: Int,
        val align: Align,
        val tile: TileStyle,
        val hideIfEmpty: Boolean,
        /** Height of a wheel, in canvas units. */
        val height: Int = 440,
    ) : Section()

    class Buttons(
        val buttons: List<String>,
        val align: Align,
        val vertical: Boolean,
    ) : Section()

    class Spacer(val height: Int) : Section()

    /**
     * Where the widgets the user turned on appear. Templates without this section (or a hero
     * showing them, [Hero.widgets]) get one after their first apps section.
     */
    class Widgets(
        val title: LText?,
        val showTitle: Boolean,
        val titleSize: Int,
    ) : Section()

    /**
     * Rows published by other apps ("Continue watching"…, docs/CONTENT_ROWS.md). Templates
     * without this section (or a hero showing them, [Hero.content]) get it after their first
     * apps section.
     */
    class Content(val titleSize: Int) : Section()

    class Text(
        val text: LText,
        val size: Int,
        val color: Int?,
        val align: Align,
        val display: Boolean,
        /** The whole text blinks ("PRESS START"). */
        val blink: Boolean = false,
        /** Blinking cursor shown after the text (e.g. "█" or "_"), or null. */
        val cursor: String? = null,
    ) : Section()
}

class Sidebar(
    val width: Int,
    val background: Int,
    val padding: Insets,
    val sections: List<Section>,
    val end: Boolean,
)

class Layout(
    val padding: Insets,
    val spacing: Int,
    val sidebar: Sidebar?,
    val sections: List<Section>,
)

class Template(
    val id: String,
    val name: LText,
    val version: String,
    val author: String,
    val description: LText?,
    val format: Int,
    val preview: String?,
    val builtIn: Boolean,
    val style: Style,
    val layout: Layout,
    val files: TemplateFiles,
    /** Changes when the template is reinstalled; used as a cache key. */
    val stamp: Long,
)
