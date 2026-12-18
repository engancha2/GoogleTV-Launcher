package com.mappscreen.tvlauncher.setup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.parental.ParentalActivity
import com.mappscreen.tvlauncher.ui.GlassDialog
import com.mappscreen.tvlauncher.update.Updater
import com.mappscreen.tvlauncher.util.Device
import com.mappscreen.tvlauncher.util.Dialogs
import com.mappscreen.tvlauncher.widgets.WidgetKind
import com.mappscreen.tvlauncher.widgets.WidgetSetup

/**
 * The "get ready" steps shared by the setup wizard and the checklist in the settings panel:
 * each one knows whether it's done and how to get it done.
 */
object SetupChecks {
    enum class Id { HOME, WATCHDOG, TCL_AUTOSTART, WEATHER, UPDATES, PARENTAL }

    enum class State { DONE, TODO, UNKNOWN }

    class Item(
        val id: Id,
        val icon: Int,
        val title: String,
        val subtitle: String,
        val state: State,
        /** Opens system settings (shown with an "external" mark). */
        val external: Boolean,
        /** Counted in "N of M done" (optional steps aren't). */
        val counts: Boolean,
        val action: (Activity, () -> Unit) -> Unit,
    )

    const val TCL_GUARD = "com.tcl.guard"

    fun isTcl(): Boolean = Build.BRAND.equals("TCL", ignoreCase = true) || Build.MANUFACTURER.equals("TCL", ignoreCase = true)

    /** On Android TV the home app can be chosen; Google TV and Fire TV need the accessibility service. */
    fun canChooseHome(ctx: Context): Boolean = when (Device.kind(ctx)) {
        Device.Kind.GOOGLE_TV, Device.Kind.FIRE_TV -> false
        else -> true
    }

    fun items(ctx: Context): List<Item> {
        val app = ctx.launcher
        val list = ArrayList<Item>()
        if (canChooseHome(ctx)) {
            list += Item(
                Id.HOME, R.drawable.ic_home,
                ctx.getString(R.string.check_home), ctx.getString(R.string.check_home_sub),
                if (Device.isDefaultHome(ctx)) State.DONE else State.TODO,
                external = true, counts = true,
            ) { a, _ -> chooseHome(a) }
        }
        // Listed as on but not running: the TV didn't let it start (TCL after a restart or an update).
        val stopped = Device.isRedirectStopped(ctx)
        list += Item(
            Id.WATCHDOG, R.drawable.ic_accessibility,
            ctx.getString(R.string.check_watchdog),
            ctx.getString(if (stopped) R.string.check_watchdog_stopped else R.string.check_watchdog_sub),
            if (Device.isRedirectRunning(ctx)) State.DONE else State.TODO,
            external = true, counts = true,
        ) { a, _ -> openAccessibility(a) }
        if (isTcl()) {
            list += Item(
                Id.TCL_AUTOSTART, R.drawable.ic_power,
                ctx.getString(R.string.check_tcl), ctx.getString(R.string.check_tcl_sub),
                when {
                    stopped -> State.TODO
                    app.prefs.tclAutostartChecked -> State.DONE
                    else -> State.UNKNOWN
                },
                external = true, counts = stopped,
            ) { a, done -> tclHelp(a, done) }
        }
        val weatherOn = app.prefs.widgetSetting("weather.name") != null && WidgetKind.WEATHER.id in app.prefs.widgets
        list += Item(
            Id.WEATHER, R.drawable.ic_cloud,
            ctx.getString(R.string.check_weather),
            app.prefs.widgetSetting("weather.name") ?: ctx.getString(R.string.check_weather_sub),
            if (weatherOn) State.DONE else State.TODO,
            external = false, counts = true,
        ) { a, done -> WidgetSetup.enable(a, WidgetKind.WEATHER, done) }
        if (Updater.ENABLED && Build.VERSION.SDK_INT >= 26 && app.prefs.autoUpdate) {
            list += Item(
                Id.UPDATES, R.drawable.ic_update,
                ctx.getString(R.string.updates_allow), ctx.getString(R.string.updates_allow_sub),
                if (app.updater.canInstall()) State.DONE else State.TODO,
                external = true, counts = false,
            ) { a, _ -> openInstallPermission(a) }
        }
        val paired = app.parental.store.hasDevices()
        list += Item(
            Id.PARENTAL, R.drawable.ic_shield,
            ctx.getString(R.string.check_parental), ctx.getString(R.string.check_parental_sub),
            if (paired) State.DONE else State.TODO,
            external = false, counts = false,
        ) { a, _ -> a.startActivity(Intent(a, ParentalActivity::class.java)) }
        return list
    }

    /** Steps that count and aren't done yet ("2 steps left"). */
    fun pending(ctx: Context): Int = items(ctx).count { it.counts && it.state != State.DONE }

    fun chooseHome(a: Activity) {
        if (start(a, Intent(Settings.ACTION_HOME_SETTINGS))) return
        if (start(a, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) return
        start(a, Intent(Settings.ACTION_SETTINGS))
    }

    /**
     * Google Play requires telling people what an accessibility service does before sending them
     * to turn it on: this card does, then opens the accessibility settings.
     */
    fun openAccessibility(a: Activity) {
        GlassDialog.show(
            a, R.drawable.ic_accessibility,
            a.getString(R.string.disclosure_title),
            a.getString(R.string.disclosure_body),
            bullets = listOf(
                a.getString(R.string.disclosure_home),
                a.getString(R.string.disclosure_parental),
                a.getString(R.string.disclosure_buttons),
                a.getString(R.string.disclosure_data),
            ),
            buttons = listOf(
                GlassDialog.Button(a.getString(R.string.disclosure_accept), true) {
                    if (!start(a, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
                        Dialogs.toast(a, a.getString(R.string.parental_cannot_open))
                    }
                },
                GlassDialog.Button(a.getString(R.string.not_now), false) {},
            ),
        )
    }

    /** "Install unknown apps" for this launcher, so it can update itself (Android 8+). */
    fun openInstallPermission(a: Activity) {
        if (Build.VERSION.SDK_INT >= 26 &&
            start(a, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${a.packageName}")))
        ) return
        // Some TVs only have the general security screen.
        if (start(a, Intent(Settings.ACTION_SECURITY_SETTINGS))) return
        Dialogs.toast(a, a.getString(R.string.parental_cannot_open))
    }

    /** TCL TVs may stop apps from starting with the TV ("Safety Guard"). It can't be checked from an app. */
    fun tclHelp(a: Activity, done: () -> Unit) {
        val prefs = a.launcher.prefs
        GlassDialog.show(
            a, R.drawable.ic_power,
            a.getString(R.string.check_tcl),
            a.getString(R.string.tcl_help_body),
            code = "adb shell \"appops set ${a.packageName} APP_AUTO_START allow; appops write-settings\"",
            note = a.getString(R.string.tcl_help_note),
            buttons = listOf(
                GlassDialog.Button(a.getString(R.string.tcl_open_guard), true) {
                    val i = a.packageManager.getLeanbackLaunchIntentForPackage(TCL_GUARD)
                        ?: a.packageManager.getLaunchIntentForPackage(TCL_GUARD)
                    if (i == null || !start(a, i)) Dialogs.toast(a, a.getString(R.string.parental_cannot_open))
                    prefs.tclAutostartChecked = true
                    done()
                },
                GlassDialog.Button(a.getString(R.string.tcl_already_done), false) {
                    prefs.tclAutostartChecked = true
                    done()
                },
            ),
        )
    }

    private fun start(a: Activity, i: Intent): Boolean = try {
        a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }
}
