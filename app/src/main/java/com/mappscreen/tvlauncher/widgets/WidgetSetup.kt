package com.mappscreen.tvlauncher.widgets

import android.app.Activity
import android.app.AlertDialog
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.util.Dialogs
import java.util.Locale

/** Settings dialogs of each widget, shared by the home screen and the widgets screen. */
object WidgetSetup {

    /** Feeds offered before typing a URL by hand. */
    private val FEEDS = listOf(
        "BBC News Mundo" to "https://feeds.bbci.co.uk/mundo/rss.xml",
        "El País" to "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada",
        "BBC News" to "https://feeds.bbci.co.uk/news/rss.xml",
    )

    /** Opens the settings of [kind]; [done] runs after something changed. */
    fun configure(a: Activity, kind: WidgetKind, done: () -> Unit) {
        val prefs = a.launcher.prefs
        when (kind) {
            WidgetKind.WEATHER -> {
                if (prefs.widgetSetting("weather.name") == null) {
                    askCity(a, done)
                } else {
                    val f = prefs.widgetSetting("weather.units") == "f"
                    Dialogs.list(a, a.getString(R.string.widget_weather), listOf(
                        a.getString(R.string.widget_weather_change_city) to { askCity(a, done) },
                        a.getString(if (f) R.string.widget_weather_use_c else R.string.widget_weather_use_f) to {
                            prefs.setWidgetSetting("weather.units", if (f) "c" else "f")
                            prefs.clearCache("weather")
                            done()
                        },
                    ))
                }
            }
            WidgetKind.CLOCKS -> {
                val current = ClocksCard.zones(prefs).toMutableSet()
                val ids = Zones.ALL.map { it.first }
                val checked = BooleanArray(ids.size) { ids[it] in current }
                AlertDialog.Builder(a)
                    .setTitle(R.string.widget_clocks_pick)
                    .setMultiChoiceItems(ids.map { Zones.name(it) }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
                    .setPositiveButton(R.string.ok) { _, _ ->
                        val chosen = ids.filterIndexed { i, _ -> checked[i] }.take(4)
                        prefs.setWidgetSetting("clocks.zones", chosen.joinToString("\n").ifEmpty { null })
                        done()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
            WidgetKind.NEWS -> {
                val items = FEEDS.map { (name, url) ->
                    name to { setFeed(a, url, done) }
                } + (a.getString(R.string.widget_news_custom) to {
                    Dialogs.input(a, a.getString(R.string.widget_news_custom), prefs.widgetSetting("news.url") ?: "", "https://…/rss.xml") { url ->
                        if (url.startsWith("http")) setFeed(a, url, done)
                    }
                    Unit
                })
                Dialogs.list(a, a.getString(R.string.widget_news_pick), items)
            }
            WidgetKind.NOTE -> {
                Dialogs.input(a, a.getString(R.string.widget_note_title), prefs.widgetSetting("note.title") ?: "", a.getString(R.string.widget_note_title_hint), url = false) { title ->
                    Dialogs.input(a, a.getString(R.string.widget_note_text), prefs.widgetSetting("note.text") ?: "", a.getString(R.string.widget_note_text_hint), url = false, multiLine = true) { text ->
                        prefs.setWidgetSetting("note.title", title.ifBlank { null })
                        prefs.setWidgetSetting("note.text", text.ifBlank { null })
                        done()
                    }
                }
            }
            WidgetKind.COUNTDOWN -> {
                Dialogs.input(a, a.getString(R.string.widget_countdown_what), prefs.widgetSetting("countdown.title") ?: "", a.getString(R.string.widget_countdown_what_hint), url = false) { title ->
                    Dialogs.input(a, a.getString(R.string.widget_countdown_when), prefs.widgetSetting("countdown.date") ?: "", "2026-12-25", url = false) { date ->
                        if (CountdownCard.parseDate(date) == null) {
                            Dialogs.toast(a, a.getString(R.string.widget_countdown_bad_date))
                        } else {
                            prefs.setWidgetSetting("countdown.title", title.ifBlank { null })
                            prefs.setWidgetSetting("countdown.date", date.trim())
                            done()
                        }
                    }
                }
            }
            WidgetKind.SYSTEM, WidgetKind.NETWORK -> Dialogs.toast(a, a.getString(R.string.widget_no_settings))
        }
    }

    private fun setFeed(a: Activity, url: String, done: () -> Unit) {
        val prefs = a.launcher.prefs
        prefs.setWidgetSetting("news.url", url)
        prefs.clearCache("news")
        done()
    }

    private fun askCity(a: Activity, done: () -> Unit) {
        val prefs = a.launcher.prefs
        Dialogs.input(a, a.getString(R.string.widget_weather_city), "", a.getString(R.string.widget_weather_city_hint), url = false) { name ->
            if (name.isBlank()) return@input
            Dialogs.toast(a, a.getString(R.string.widget_weather_searching))
            LauncherApp.io.execute {
                val places = runCatching { Weather.search(name, Locale.getDefault().language) }
                LauncherApp.main.post {
                    if (a.isFinishing) return@post
                    val list = places.getOrNull()
                    when {
                        list == null -> Dialogs.toast(a, a.getString(R.string.widget_weather_offline))
                        list.isEmpty() -> Dialogs.toast(a, a.getString(R.string.widget_weather_not_found, name))
                        else -> Dialogs.list(a, a.getString(R.string.widget_weather_city), list.map { p ->
                            (if (p.detail.isBlank()) p.name else "${p.name} · ${p.detail}") to {
                                prefs.setWidgetSetting("weather.name", p.name)
                                prefs.setWidgetSetting("weather.lat", p.lat.toString())
                                prefs.setWidgetSetting("weather.lon", p.lon.toString())
                                if (prefs.widgetSetting("weather.units") == null && Locale.getDefault().country == "US") {
                                    prefs.setWidgetSetting("weather.units", "f")
                                }
                                prefs.clearCache("weather")
                                done()
                            }
                        })
                    }
                }
            }
        }
    }

    /** Turns a widget on; widgets that need settings ask for them first. */
    fun enable(a: Activity, kind: WidgetKind, done: () -> Unit) {
        val prefs = a.launcher.prefs
        val add = {
            if (kind.id !in prefs.widgets) prefs.widgets = prefs.widgets + kind.id
            done()
        }
        val needsSetup = when (kind) {
            WidgetKind.WEATHER -> prefs.widgetSetting("weather.name") == null
            WidgetKind.NEWS -> prefs.widgetSetting("news.url") == null
            WidgetKind.COUNTDOWN -> prefs.widgetSetting("countdown.date") == null
            else -> false
        }
        if (needsSetup) configure(a, kind) { add() } else add()
    }

    fun disable(a: Activity, kind: WidgetKind) {
        val prefs = a.launcher.prefs
        prefs.widgets = prefs.widgets - kind.id
    }

    /** Moves a widget one place left (-1) or right (+1). */
    fun move(a: Activity, kind: WidgetKind, step: Int) {
        val prefs = a.launcher.prefs
        val l = prefs.widgets.toMutableList()
        val i = l.indexOf(kind.id)
        val j = i + step
        if (i < 0 || j !in l.indices) return
        l.removeAt(i)
        l.add(j, kind.id)
        prefs.widgets = l
    }
}
