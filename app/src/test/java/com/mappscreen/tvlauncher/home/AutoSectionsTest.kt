package com.mappscreen.tvlauncher.home

import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.template.TemplateFiles
import com.mappscreen.tvlauncher.template.TemplateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InputStream

class AutoSectionsTest {
    private val noFiles = object : TemplateFiles {
        override fun open(path: String): InputStream? = null
        override fun typeface(path: String) = null
    }

    private fun parse(json: String) = TemplateParser.parse(json, noFiles, builtIn = false)

    private fun builtIn(): Map<String, Template> {
        val dir = listOf(File("src/main/assets/templates"), File("app/src/main/assets/templates")).first { it.isDirectory }
        return dir.listFiles()!!.filter { it.isDirectory }.associate { d ->
            d.name to TemplateParser.parse(File(d, "template.json").readText(), noFiles, builtIn = true)
        }
    }

    private fun kinds(list: List<Section>) = list.map { it::class.simpleName }

    @Test
    fun contentRowsGoAfterTheFirstAppsSectionInTheOtherBuiltInTemplates() {
        val templates = builtIn()
        assertEquals(10, templates.size)
        for ((id, t) in templates - "arcade") {
            val own = t.layout.sections
            val i = own.indexOfFirst { it is Section.Apps }
            assertTrue("$id has an apps section in its main column", i >= 0)
            // Same as always: the content rows, then the widgets, right after the first apps.
            val expected = kinds(own.subList(0, i + 1)) + listOf("Content", "Widgets") + kinds(own.subList(i + 1, own.size))
            assertEquals(id, expected, kinds(AutoSections.main(t.layout)))
        }
    }

    @Test
    fun arcadeShowsTheContentRowsAndWidgetsInsideItsScreen() {
        val arcade = builtIn().getValue("arcade")
        val main = AutoSections.main(arcade.layout)
        // Nothing added below the cabinet: its hero shows the rows and the widgets.
        assertEquals(kinds(arcade.layout.sections), kinds(main))
        assertTrue(main.any { it is Section.Hero && it.content && it.widgets })
    }

    @Test
    fun templatesThatPlaceTheRowsKeepThem() {
        val placed = parse(
            """{"format":1,"id":"placed","layout":{"sections":[
                {"type":"apps"},{"type":"text","text":"x"},{"type":"content","titleSize":20}
            ]}}""",
        )
        val main = AutoSections.main(placed.layout)
        assertEquals(1, main.count { it is Section.Content })
        assertEquals(20, (main.last() as Section.Content).titleSize)

        // A hero that shows only the rows still gets the widgets after the first apps.
        val rowsOnly = parse(
            """{"format":1,"id":"rowsonly","layout":{"sections":[{"type":"hero","content":true},{"type":"apps"}]}}""",
        )
        assertEquals(listOf("Hero", "Apps", "Widgets"), kinds(AutoSections.main(rowsOnly.layout)))

        // Without apps in the main column the rows go at the end, as before.
        val noApps = parse("""{"format":1,"id":"noapps","layout":{"sections":[{"type":"text","text":"x"}]}}""")
        assertEquals(listOf("Text", "Widgets", "Content"), kinds(AutoSections.main(noApps.layout)))
    }
}
