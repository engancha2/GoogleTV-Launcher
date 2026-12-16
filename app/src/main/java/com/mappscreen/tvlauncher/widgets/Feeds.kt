package com.mappscreen.tvlauncher.widgets

import android.text.Html
import android.util.Xml
import com.mappscreen.tvlauncher.util.Http
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

/** Headlines from an RSS or Atom feed. Blocking calls: run them on a background thread. */
object Feeds {
    class Feed(val title: String, val headlines: List<String>)

    private const val MAX_BYTES = 2L * 1024 * 1024

    /** Raw XML, kept as the cache. */
    fun fetch(url: String): String = String(Http.get(url, MAX_BYTES), Charsets.UTF_8)

    fun parse(xml: String): Feed? = try {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(StringReader(xml))
        var feedTitle = ""
        val items = ArrayList<String>()
        var inItem = false
        while (p.next() != XmlPullParser.END_DOCUMENT && items.size < 8) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name.substringAfter(':')) {
                    "item", "entry" -> inItem = true
                    "title" -> {
                        val t = clean(p.nextText())
                        if (t.isNotEmpty()) {
                            if (inItem) items += t else if (feedTitle.isEmpty()) feedTitle = t
                        }
                    }
                }
                XmlPullParser.END_TAG -> if (p.name.substringAfter(':') in setOf("item", "entry")) inItem = false
            }
        }
        if (items.isEmpty()) null else Feed(feedTitle, items)
    } catch (e: Exception) {
        null
    }

    /** Titles may carry HTML entities or tags. */
    @Suppress("DEPRECATION")
    private fun clean(s: String): String = Html.fromHtml(s).toString().replace(Regex("\\s+"), " ").trim()
}
