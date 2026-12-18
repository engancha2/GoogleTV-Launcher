package com.mappscreen.tvlauncher.template

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.InputStream
import java.util.Locale

class TemplateParserTest {
    private val noFiles = object : TemplateFiles {
        override fun open(path: String): InputStream? = null
        override fun typeface(path: String) = null
    }

    private fun parse(json: String) = TemplateParser.parse(json, noFiles, builtIn = false)

    @Test
    fun minimalTemplateGetsDefaultLayout() {
        val t = parse("""{"format":1,"id":"My.Theme-1","name":"Mine"}""")
        assertEquals("my.theme-1", t.id)
        assertEquals("Mine", t.name.get())
        assertEquals(3, t.layout.sections.size)
        assertTrue(t.layout.sections[0] is Section.Header)
        assertEquals(TileShape.BANNER, t.style.tile.shape)
        assertNull(t.layout.sidebar)
    }

    @Test
    fun rejectsInvalidIds() {
        for (id in listOf("", "-start", "has space", "../x", "a/b", "x".repeat(65))) {
            try {
                parse(JSONObject().put("format", 1).put("id", id).toString())
                fail("id \"$id\" should be rejected")
            } catch (e: TemplateException) {
                // expected
            }
        }
    }

    @Test(expected = TemplateTooNewException::class)
    fun rejectsNewerFormat() {
        parse("""{"format":2,"id":"future"}""")
    }

    @Test(expected = TemplateException::class)
    fun rejectsBrokenJson() {
        parse("""{"format":1,"id":"x",""")
    }

    @Test
    fun clampsSizesSoTemplatesCannotBreakTheScreen() {
        val t = parse(
            """{"format":1,"id":"big","style":{"tile":{"width":99999,"height":-5,"iconSize":"1000",
               "focus":{"scale":9,"borderWidth":100}}}}""",
        )
        val tile = t.style.tile
        assertEquals(640, tile.width)
        assertEquals(32, tile.height)
        assertEquals(256, tile.iconSize)
        assertEquals(1.5f, tile.focus.scale, 0.0001f)
        assertEquals(12, tile.focus.borderWidth)
    }

    @Test
    fun ignoresUnknownSectionsAndKeepsKnownOnes() {
        val t = parse(
            """{"format":1,"id":"s","layout":{"sections":[
                {"type":"weather"},
                {"type":"clock","size":80,"align":"end"},
                {"type":"apps","source":"category:games,video","display":"grid","columns":30,"tile":{"shape":"circle"}},
                {"type":"spacer","height":12},
                {"type":"text"}
            ]}}""",
        )
        val s = t.layout.sections
        assertEquals(3, s.size)
        val clock = s[0] as Section.Clock
        assertEquals(80, clock.size)
        assertEquals(Align.END, clock.align)
        val apps = s[1] as Section.Apps
        assertEquals(Display.GRID, apps.display)
        assertEquals(12, apps.columns)
        assertEquals(TileShape.CIRCLE, apps.tile.shape)
        // Section tile overrides inherit everything else from the style tile.
        assertEquals(t.style.tile.width, apps.tile.width)
        assertEquals(12, (s[2] as Section.Spacer).height)
    }

    @Test
    fun parsesSidebarAndInsets() {
        val t = parse(
            """{"format":1,"id":"side","layout":{"padding":[10,20],"sidebar":{"width":5000,"position":"end",
               "sections":[{"type":"buttons","buttons":["settings","bogus","settings"],"orientation":"vertical"}]}}}""",
        )
        assertEquals(10, t.layout.padding.left)
        assertEquals(20, t.layout.padding.top)
        assertEquals(10, t.layout.padding.right)
        val sb = t.layout.sidebar!!
        assertEquals(600, sb.width)
        assertTrue(sb.end)
        val b = sb.sections[0] as Section.Buttons
        assertEquals(listOf("settings"), b.buttons)
        assertTrue(b.vertical)
    }

    @Test
    fun parsesTileEffectsAndSectionOverrides() {
        val t = parse(
            """{"format":1,"id":"fx","style":{"tile":{"pixelate":99,"tint":"#33FF66",
               "border":{"color":"#111111","width":40},"shadow":{"x":6,"y":-80}}},
               "layout":{"sections":[{"type":"apps","tile":{"shadow":false,"tint":"none","pixelate":0}},
                                     {"type":"apps","tile":{"shadow":true}}]}}""",
        )
        val tile = t.style.tile
        assertEquals(32, tile.pixelate)
        assertTrue(tile.tint != null)
        assertEquals(12, tile.borderWidth)
        assertEquals(6f, tile.shadow!!.x, 0.0001f)
        assertEquals(-40f, tile.shadow!!.y, 0.0001f)
        val plain = (t.layout.sections[0] as Section.Apps).tile
        assertNull(plain.shadow)
        assertNull(plain.tint)
        assertEquals(0, plain.pixelate)
        assertEquals(12, plain.borderWidth) // not overridden: inherited
        assertEquals(tile.shadow, (t.layout.sections[1] as Section.Apps).tile.shadow)
        // Without the new fields nothing changes.
        val base = parse("""{"format":1,"id":"base"}""").style.tile
        assertEquals(0, base.borderWidth)
        assertNull(base.shadow)
        assertNull(base.tint)
        assertEquals(0, base.pixelate)
    }

    @Test
    fun parsesTextEffectsAndPixelatedBackground() {
        val t = parse(
            """{"format":1,"id":"retro","style":{"buttonRadius":0,"textShadow":{"radius":99},
               "background":{"type":"image","image":"bg.png","pixelated":true}},
               "layout":{"sections":[{"type":"text","text":"READY","blink":true,"cursor":true},
                                     {"type":"text","text":"> ","cursor":"_"},
                                     {"type":"text","text":"x","cursor":"  "}]}}""",
        )
        assertTrue(t.style.background.pixelated)
        assertEquals(0, t.style.buttonRadius)
        assertEquals(40f, t.style.textShadow!!.radius, 0.0001f)
        val s = t.layout.sections.map { it as Section.Text }
        assertTrue(s[0].blink)
        assertEquals("█", s[0].cursor)
        assertEquals("_", s[1].cursor)
        assertNull(s[2].cursor)
        val plain = parse("""{"format":1,"id":"plain"}""").style
        assertEquals(-1, plain.buttonRadius)
        assertNull(plain.textShadow)
    }

    @Test
    fun parsesWheelHeroOptionsShineAndWidgets() {
        val t = parse(
            """{"format":1,"id":"arc","style":{"tile":{"focus":{"shine":true}}},"layout":{"sections":[
                {"type":"hero","artAlign":"top","align":"center","backdrop":true,"bleed":true,"pixelate":99,
                 "artRadius":4,"artBorder":{"width":30}},
                {"type":"apps","display":"wheel","height":9999},
                {"type":"widgets","showTitle":true,"title":"Mis widgets"},
                {"type":"header","buttons":["widgets","bogus"]}
            ]}}""",
        )
        val s = t.layout.sections
        val hero = s[0] as Section.Hero
        assertEquals(ArtAlign.TOP, hero.artAlign)
        assertEquals(Align.CENTER, hero.align)
        assertTrue(hero.backdrop && hero.bleed)
        assertEquals(32, hero.pixelate)
        assertEquals(4, hero.artRadius)
        assertEquals(12, hero.artBorderWidth)
        val wheel = s[1] as Section.Apps
        assertEquals(Display.WHEEL, wheel.display)
        assertEquals(540, wheel.height)
        assertTrue(wheel.tile.focus.shine)
        val w = s[2] as Section.Widgets
        assertTrue(w.showTitle)
        assertEquals("Mis widgets", w.title?.get())
        assertEquals(listOf("widgets"), (s[3] as Section.Header).buttons)
        // Defaults: a plain hero keeps the old behavior.
        val plain = parse("""{"format":1,"id":"p","layout":{"sections":[{"type":"hero"}]}}""").layout.sections[0] as Section.Hero
        assertEquals(ArtAlign.END, plain.artAlign)
        assertTrue(!plain.backdrop && !plain.bleed)
        assertEquals(0, plain.artBorderWidth)
        assertTrue(!plain.content)
    }

    @Test
    fun heroShowsContentRowsAndWidgetsOnlyWithArt() {
        val s = parse(
            """{"format":1,"id":"screen","layout":{"sections":[
                {"type":"hero","content":true,"widgets":true},
                {"type":"hero","art":false,"content":true,"widgets":true},
                {"type":"hero"}
            ]}}""",
        ).layout.sections.map { it as Section.Hero }
        assertTrue(s[0].content && s[0].widgets)
        // No art, no screen to show them in: rows and widgets keep their usual place.
        assertTrue(!s[1].content && !s[1].widgets)
        assertTrue(!s[2].content && !s[2].widgets)
    }

    @Test
    fun localizedTextFallsBackToEnglish() {
        val text = LText.parse(JSONObject("""{"en":"Apps","es":"Aplicaciones"}"""))!!
        assertEquals("Aplicaciones", text.get(Locale("es", "ES")))
        assertEquals("Apps", text.get(Locale.FRENCH))
        assertNull(LText.parse(""))
    }

    @Test
    fun builtInTemplatesAreValid() {
        val dir = listOf(File("src/main/assets/templates"), File("app/src/main/assets/templates")).first { it.isDirectory }
        val ids = dir.listFiles()!!.filter { it.isDirectory }.map { it.name }
        assertTrue(ids.containsAll(listOf("noche", "cine", "lateral", "zen", "pixel", "terminal", "aurora", "pop", "arcade", "estante")))
        for (id in ids) {
            val json = File(dir, "$id/template.json").readText()
            val t = TemplateParser.parse(json, noFiles, builtIn = true)
            assertEquals(id, t.id)
            assertTrue("$id has no sections", t.layout.sections.isNotEmpty())
            // Every file the template points to must be in its folder.
            val root = JSONObject(json)
            val style = root.optJSONObject("style")
            val refs = listOfNotNull(
                root.optString("preview").takeIf { it.isNotEmpty() },
                style?.optJSONObject("background")?.optString("image")?.takeIf { it.isNotEmpty() },
                style?.optString("font")?.takeIf { it.endsWith(".ttf") || it.endsWith(".otf") },
                style?.optString("displayFont")?.takeIf { it.endsWith(".ttf") || it.endsWith(".otf") },
            )
            for (ref in refs) assertTrue("$id: missing $ref", File(dir, "$id/$ref").isFile)
        }
    }
}

class TemplatePathsTest {
    @Test
    fun normalizesSafePaths() {
        assertEquals("bg.png", TemplatePaths.clean("bg.png"))
        assertEquals("img/bg.png", TemplatePaths.clean("./img//bg.png"))
        assertEquals("img/bg.png", TemplatePaths.clean("img\\bg.png"))
    }

    @Test
    fun rejectsPathsThatEscapeTheTemplate() {
        for (p in listOf("../secret", "a/../../b", "/etc/passwd", "C:\\Windows\\x", "content://x", "", "   ", "..")) {
            assertNull("\"$p\" must be rejected", TemplatePaths.clean(p))
        }
    }
}
