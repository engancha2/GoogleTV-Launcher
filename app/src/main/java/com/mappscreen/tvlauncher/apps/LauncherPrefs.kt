package com.mappscreen.tvlauncher.apps

import android.content.Context
import com.mappscreen.tvlauncher.BuildConfig
import com.mappscreen.tvlauncher.homekey.AppButtons
import com.mappscreen.tvlauncher.template.TemplateManager

/** User choices: favorites, order, hidden apps, active template… */
class LauncherPrefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    /** Downloaded widget data (weather, news). Changing it doesn't redraw the home screen. */
    private val cache = ctx.getSharedPreferences("widget_cache", Context.MODE_PRIVATE)

    /** Increases on every change that affects the home screen. */
    var version = 0L
        private set

    private fun changed() {
        version++
    }

    var favorites: List<String>
        get() = getList(KEY_FAVORITES)
        set(v) {
            putList(KEY_FAVORITES, v.distinct())
            changed()
        }

    /** Custom order of all apps (package names). Apps not listed go last, alphabetically. */
    var order: List<String>
        get() = getList(KEY_ORDER)
        set(v) {
            putList(KEY_ORDER, v.distinct())
            changed()
        }

    var hidden: Set<String>
        get() = getList(KEY_HIDDEN).toSet()
        set(v) {
            putList(KEY_HIDDEN, v.toList())
            changed()
        }

    var seeded: Boolean
        get() = sp.getBoolean(KEY_SEEDED, false)
        set(v) {
            sp.edit().putBoolean(KEY_SEEDED, v).apply()
        }

    var activeTemplate: String
        get() = sp.getString(KEY_TEMPLATE, null) ?: TemplateManager.DEFAULT_ID
        set(v) {
            sp.edit().putString(KEY_TEMPLATE, v).apply()
            changed()
        }

    var catalogUrl: String
        get() = sp.getString(KEY_CATALOG, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.CATALOG_URL
        set(v) {
            sp.edit().putString(KEY_CATALOG, v.trim()).apply()
        }

    /** The accessibility redirect is active only while this is true. */
    var homeRedirect: Boolean
        get() = sp.getBoolean(KEY_REDIRECT, true)
        set(v) {
            sp.edit().putBoolean(KEY_REDIRECT, v).apply()
        }

    /** Until this time (System.currentTimeMillis) the redirect leaves the original home alone. */
    var bypassUntil: Long
        get() = sp.getLong(KEY_BYPASS, 0L)
        set(v) {
            sp.edit().putLong(KEY_BYPASS, v).apply()
        }

    /** Remote app buttons that open another app: button's app package → app opened instead (AppButtons). */
    var appButtons: Map<String, String>
        get() = AppButtons.parse(sp.getString(KEY_APP_BUTTONS, null))
        set(v) {
            sp.edit().putString(KEY_APP_BUTTONS, AppButtons.format(v)).apply()
        }

    /** Apps whose content rows ("Continue watching"…) the user turned off. */
    var hiddenContentSources: Set<String>
        get() = getList(KEY_HIDDEN_CONTENT).toSet()
        set(v) {
            putList(KEY_HIDDEN_CONTENT, v.toList())
            changed()
        }

    /** Content-row permissions already asked for, so the system dialog isn't shown at every visit. */
    var askedContentPermissions: Set<String>
        get() = getList(KEY_ASKED_PERMS).toSet()
        set(v) {
            putList(KEY_ASKED_PERMS, v.toList())
        }

    /** Install new versions from GitHub Releases by itself. */
    var autoUpdate: Boolean
        get() = sp.getBoolean(KEY_AUTO_UPDATE, true)
        set(v) {
            sp.edit().putBoolean(KEY_AUTO_UPDATE, v).apply()
        }

    /** The welcome wizard was finished or skipped (it can be opened again from the settings). */
    var wizardDone: Boolean
        get() = sp.getBoolean(KEY_WIZARD, false)
        set(v) {
            sp.edit().putBoolean(KEY_WIZARD, v).apply()
        }

    /** The person went through the TCL "start with the TV" step (it can't be verified). */
    var tclAutostartChecked: Boolean
        get() = sp.getBoolean(KEY_TCL, false)
        set(v) {
            sp.edit().putBoolean(KEY_TCL, v).apply()
        }

    /** Ids of the widgets the user turned on, in display order. */
    var widgets: List<String>
        get() = getList(KEY_WIDGETS)
        set(v) {
            putList(KEY_WIDGETS, v.distinct())
            changed()
        }

    /** Settings of a widget ("weather.city", "note.text"…). */
    fun widgetSetting(key: String): String? = sp.getString("w.$key", null)

    fun setWidgetSetting(key: String, value: String?) {
        sp.edit().apply { if (value == null) remove("w.$key") else putString("w.$key", value) }.apply()
        changed()
    }

    fun cached(key: String): String? = cache.getString(key, null)

    fun cachedAt(key: String): Long = cache.getLong("$key.at", 0L)

    fun putCache(key: String, value: String) {
        cache.edit().putString(key, value).putLong("$key.at", System.currentTimeMillis()).apply()
    }

    fun clearCache(key: String) {
        cache.edit().remove(key).remove("$key.at").apply()
    }

    fun isFavorite(key: String) = key in favorites

    fun toggleFavorite(key: String): Boolean {
        val f = favorites
        return if (key in f) {
            favorites = f - key
            false
        } else {
            favorites = f + key
            true
        }
    }

    private fun getList(key: String): List<String> =
        (sp.getString(key, "") ?: "").split('\n').filter { it.isNotBlank() }

    private fun putList(key: String, v: List<String>) {
        sp.edit().putString(key, v.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_ORDER = "order"
        const val KEY_HIDDEN = "hidden"
        const val KEY_SEEDED = "seeded"
        const val KEY_TEMPLATE = "template"
        const val KEY_CATALOG = "catalog_url"
        const val KEY_REDIRECT = "home_redirect"
        const val KEY_BYPASS = "bypass_until"
        const val KEY_APP_BUTTONS = "app_buttons"
        const val KEY_WIDGETS = "widgets"
        const val KEY_WIZARD = "wizard_done"
        const val KEY_AUTO_UPDATE = "auto_update"
        const val KEY_HIDDEN_CONTENT = "hidden_content_sources"
        const val KEY_ASKED_PERMS = "asked_content_permissions"
        const val KEY_TCL = "tcl_autostart_checked"
    }
}
