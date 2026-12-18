package com.mappscreen.tvlauncher.settings

import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.widget.LinearLayout
import com.mappscreen.tvlauncher.BuildConfig
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.homekey.AppButtons
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.media.ContentRowsContract
import com.mappscreen.tvlauncher.parental.ParentalActivity
import com.mappscreen.tvlauncher.setup.HomeSetupActivity
import com.mappscreen.tvlauncher.setup.SetupChecks
import com.mappscreen.tvlauncher.templates.TemplatesActivity
import com.mappscreen.tvlauncher.ui.Chip
import com.mappscreen.tvlauncher.ui.PillRow
import com.mappscreen.tvlauncher.ui.ProgressRing
import com.mappscreen.tvlauncher.ui.keyCap
import com.mappscreen.tvlauncher.update.Updater
import com.mappscreen.tvlauncher.util.Device
import com.mappscreen.tvlauncher.util.Dialogs
import com.mappscreen.tvlauncher.widgets.WidgetsActivity
import com.mappscreen.tvlauncher.wizard.WizardActivity

/** The pages of the settings panel. */
object SettingsPages {

    fun root(): Page = Page(null) {
        val a = activity
        val app = a.launcher
        val prefs = app.prefs
        row(R.drawable.ic_settings, a.getString(R.string.menu_system_settings), trailing = PillRow.Trailing.EXTERNAL) {
            panel.callbacks.openSystemSettings()
        }

        section(a.getString(R.string.settings_appearance))
        row(R.drawable.ic_palette, a.getString(R.string.menu_templates), value = app.templates.active().name.get()) {
            a.startActivity(Intent(a, TemplatesActivity::class.java))
        }
        val widgets = prefs.widgets.size
        row(
            R.drawable.ic_widgets, a.getString(R.string.menu_widgets),
            value = if (widgets == 0) a.getString(R.string.settings_none_m) else a.resources.getQuantityString(R.plurals.settings_widgets_on, widgets, widgets),
        ) { a.startActivity(Intent(a, WidgetsActivity::class.java)) }

        section(a.getString(R.string.settings_home_screen))
        val hidden = prefs.hidden.size
        row(
            R.drawable.ic_visibility_off, a.getString(R.string.menu_hidden),
            value = if (hidden == 0) a.getString(R.string.settings_none) else hidden.toString(),
        ) { panel.push(hiddenApps()) }
        val sources = app.contentRows.sources
        val shown = sources.count { it.pkg !in prefs.hiddenContentSources }
        row(
            R.drawable.ic_play_rows, a.getString(R.string.content_title),
            value = if (sources.isEmpty()) a.getString(R.string.settings_none) else a.resources.getQuantityString(R.plurals.content_apps, shown, shown),
        ) { panel.push(contentRows()) }
        if (panel.callbacks.hasInputs()) {
            row(R.drawable.ic_input, a.getString(R.string.btn_inputs)) { panel.callbacks.showInputs() }
        }

        section(a.getString(R.string.settings_general))
        val pending = SetupChecks.pending(a)
        row(R.drawable.ic_checklist, a.getString(R.string.checklist_title)) { panel.push(checklist()) }.apply {
            setExtras(
                if (pending == 0) Chip(a, ui, a.getString(R.string.checklist_all_done), ui.success, R.drawable.ic_check)
                else Chip(a, ui, a.resources.getQuantityString(R.plurals.checklist_pending, pending, pending), ui.warning),
            )
        }
        val parental = app.parental.store
        row(
            R.drawable.ic_shield, a.getString(R.string.menu_parental),
            value = a.getString(if (parental.hasDevices() && parental.config.enabled) R.string.settings_on else R.string.settings_off),
        ) { a.startActivity(Intent(a, ParentalActivity::class.java)) }
        row(R.drawable.ic_home, a.getString(R.string.menu_home_setup)) { a.startActivity(Intent(a, HomeSetupActivity::class.java)) }
        row(R.drawable.ic_sparkle, a.getString(R.string.settings_wizard), a.getString(R.string.settings_wizard_sub)) {
            a.startActivity(Intent(a, WizardActivity::class.java))
        }

        section(a.getString(R.string.settings_about_section))
        row(R.drawable.ic_remote, a.getString(R.string.settings_remote)) { panel.push(remote()) }
        if (Updater.ENABLED) {
            val up = app.updater
            row(
                R.drawable.ic_update, a.getString(R.string.updates_title),
                value = if (up.state == Updater.State.READY || up.available != null) a.getString(R.string.updates_new, up.available ?: "") else null,
            ) { panel.push(updates()) }
        }
        row(R.drawable.ic_info, a.getString(R.string.menu_about), value = BuildConfig.VERSION_NAME) { panel.push(about()) }
    }

    /** Self-update from GitHub Releases: status, check now, install now, automatic on/off, permission. */
    fun updates(): Page = Page(null) {
        val a = activity
        val app = a.launcher
        val up = app.updater
        view(ui.label(a, a.getString(R.string.updates_title), 20, ui.text, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.px(8), 0, ui.px(4))
        })
        text(a.getString(R.string.updates_intro, BuildConfig.UPDATE_REPO))
        row(R.drawable.ic_info, a.getString(R.string.updates_installed), value = BuildConfig.VERSION_NAME, trailing = PillRow.Trailing.NONE)
        val status = when (up.state) {
            Updater.State.CHECKING -> a.getString(R.string.updates_checking)
            Updater.State.UP_TO_DATE -> a.getString(R.string.updates_up_to_date)
            Updater.State.DOWNLOADING -> a.getString(R.string.updates_downloading, up.available ?: "")
            Updater.State.READY -> a.getString(R.string.updates_ready, up.available ?: "")
            Updater.State.INSTALLING -> a.getString(R.string.updates_installing)
            Updater.State.ERROR -> a.getString(R.string.updates_error, up.error ?: "")
            Updater.State.IDLE -> null
        }
        row(R.drawable.ic_update, a.getString(R.string.updates_check), status, trailing = PillRow.Trailing.NONE) {
            up.check()
            panel.refresh()
        }
        if (up.state == Updater.State.READY) {
            row(R.drawable.ic_arrow_forward, a.getString(R.string.updates_install_now, up.available ?: ""), trailing = PillRow.Trailing.NONE) {
                panel.close(animate = false)
                up.installIfReady(force = true)
            }
        }
        toggle(R.drawable.ic_sparkle, a.getString(R.string.updates_auto), a.getString(R.string.updates_auto_sub), checked = app.prefs.autoUpdate) { on ->
            app.prefs.autoUpdate = on
        }
        if (!up.canInstall()) {
            row(R.drawable.ic_lock, a.getString(R.string.updates_allow), a.getString(R.string.updates_allow_sub), trailing = PillRow.Trailing.EXTERNAL) {
                SetupChecks.openInstallPermission(a)
            }
        }
    }

    /** "Get ready": progress ring + every step with its state and a button to do it. */
    fun checklist(): Page = Page(null) {
        val a = activity
        val items = SetupChecks.items(a)
        val counted = items.filter { it.counts }
        val done = counted.count { it.state == SetupChecks.State.DONE }

        view(ui.label(a, a.getString(R.string.checklist_title), 20, ui.text, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.px(8), 0, ui.px(12))
        })
        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ui.rounded(0x12FFFFFF, ui.pxf(22f))
            setPadding(ui.px(16), ui.px(14), ui.px(16), ui.px(14))
        }
        head.addView(ProgressRing(a, ui).apply { setProgress(if (counted.isEmpty()) 1f else done / counted.size.toFloat()) }, LinearLayout.LayoutParams(ui.px(52), ui.px(52)))
        val texts = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(ui.label(a, a.getString(R.string.checklist_progress, done, counted.size), 16, ui.text, bold = true))
        texts.addView(ui.label(a, a.getString(if (done == counted.size) R.string.checklist_all_done_sub else R.string.checklist_pending_sub), 12, ui.text2), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(4) })
        head.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = ui.px(16) })
        view(head)
        view(android.view.View(a).apply { minimumHeight = ui.px(10) })

        for (item in items) {
            val action = when {
                item.state == SetupChecks.State.DONE -> a.getString(R.string.checklist_manage)
                item.id == SetupChecks.Id.TCL_AUTOSTART -> a.getString(R.string.checklist_review)
                else -> a.getString(R.string.checklist_configure)
            }
            val sub = if (item.counts) item.subtitle else item.subtitle + " · " + a.getString(R.string.checklist_optional)
            row(item.icon, item.title, sub, action, if (item.external) PillRow.Trailing.EXTERNAL else PillRow.Trailing.CHEVRON) {
                item.action(a) { panel.refresh() }
            }.apply {
                when (item.state) {
                    SetupChecks.State.DONE -> setExtras(Chip(a, ui, a.getString(R.string.checklist_done), ui.success, R.drawable.ic_check))
                    SetupChecks.State.UNKNOWN -> setExtras(Chip(a, ui, a.getString(R.string.checklist_unknown), ui.warning))
                    SetupChecks.State.TODO -> Unit
                }
            }
        }
    }

    /** Every app with a switch: on = hidden from the home screen. */
    fun hiddenApps(): Page = Page(null) {
        val a = activity
        val prefs = a.launcher.prefs
        view(ui.label(a, a.getString(R.string.menu_hidden), 20, ui.text, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.px(8), 0, ui.px(4))
        })
        text(a.getString(R.string.settings_hidden_intro))
        val apps = a.launcher.apps.apps
        if (apps.isEmpty()) text(a.getString(R.string.section_empty))
        for (app in apps) {
            toggle(0, app.label, checked = app.key in prefs.hidden) { on ->
                prefs.hidden = if (on) prefs.hidden + app.key else prefs.hidden - app.key
            }.apply { setAppIcon(app.newIcon()) }
        }
    }

    /** Apps that publish content rows ("Continue watching"…): show or hide each one, and grant access. */
    fun contentRows(): Page = Page(null) {
        val a = activity
        val app = a.launcher
        val prefs = app.prefs
        val repo = app.contentRows
        view(ui.label(a, a.getString(R.string.content_title), 20, ui.text, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.px(8), 0, ui.px(4))
        })
        text(a.getString(R.string.content_intro))
        val sources = repo.sources
        if (sources.isEmpty()) {
            text(a.getString(R.string.content_none))
            return@Page
        }
        for (s in sources) {
            val readable = repo.canRead(s)
            val rows = repo.rows.count { it.source.pkg == s.pkg }
            if (!readable) {
                row(R.drawable.ic_lock, s.label, a.getString(R.string.content_needs_permission), a.getString(R.string.content_allow), PillRow.Trailing.EXTERNAL) {
                    val p = s.permission ?: return@row
                    if (android.os.Build.VERSION.SDK_INT >= 23 && p in ContentRowsContract.KNOWN_PERMISSIONS) {
                        a.requestPermissions(arrayOf(p), 41)
                    } else {
                        Dialogs.toast(a, a.getString(R.string.content_permission_unknown))
                    }
                }
                continue
            }
            toggle(
                0, s.label,
                a.resources.getQuantityString(R.plurals.content_rows_count, rows, rows),
                checked = s.pkg !in prefs.hiddenContentSources,
            ) { on ->
                prefs.hiddenContentSources = if (on) prefs.hiddenContentSources - s.pkg else prefs.hiddenContentSources + s.pkg
            }.apply {
                app.apps.apps.firstOrNull { it.key == s.pkg }?.let { setAppIcon(it.newIcon()) }
            }
        }
    }

    /** How to use the remote: the gestures people don't find by themselves. */
    fun remote(): Page = Page(null) {
        val a = activity
        view(ui.label(a, a.getString(R.string.settings_remote), 20, ui.text, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.px(8), 0, ui.px(12))
        })
        fun tip(cap: String, hold: Boolean, title: Int, sub: Int) {
            row(0, a.getString(title), a.getString(sub), trailing = PillRow.Trailing.NONE).setLeading(keyCap(a, ui, cap, hold))
        }
        tip("OK", false, R.string.tip_ok, R.string.tip_ok_sub)
        tip("OK", true, R.string.tip_hold_ok, R.string.tip_hold_ok_sub)
        tip("←", false, R.string.tip_back, R.string.tip_back_sub)
        tip("☰", false, R.string.tip_menu, R.string.tip_menu_sub)
        tip("⌂", false, R.string.tip_home, R.string.tip_home_sub)

        // App buttons of the remote (Netflix…) that can open another app (AppButtons).
        val launcher = a.launcher
        val apps = launcher.apps.apps
        val buttonApps = AppButtons.BUTTON_APPS.mapNotNull { pkg -> apps.firstOrNull { it.key == pkg } }
        if (buttonApps.isEmpty()) return@Page
        section(a.getString(R.string.app_buttons_title))
        text(a.getString(if (Device.isRedirectRunning(a)) R.string.app_buttons_intro else R.string.app_buttons_needs_service))
        val chosen = launcher.prefs.appButtons
        for (src in buttonApps) {
            val target = chosen[src.key]?.let { t -> apps.firstOrNull { it.key == t } }
            row(0, a.getString(R.string.app_button_of, src.label), value = target?.label ?: a.getString(R.string.app_button_same, src.label)) {
                panel.push(appButtonChoice(src.key))
            }.apply { setAppIcon(src.newIcon()) }
        }
    }

    /** What the remote button of app [pkg] opens: that app (as always) or another one. */
    fun appButtonChoice(pkg: String): Page = Page(null) {
        val a = activity
        val launcher = a.launcher
        val apps = launcher.apps.apps
        val src = apps.firstOrNull { it.key == pkg }
        val label = src?.label ?: pkg
        view(ui.label(a, a.getString(R.string.app_button_of, label), 20, ui.text, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.px(8), 0, ui.px(4))
        })
        text(a.getString(R.string.app_button_choose))
        val current = launcher.prefs.appButtons[pkg]
        fun choose(target: String?) {
            launcher.prefs.appButtons = launcher.prefs.appButtons.toMutableMap().apply {
                if (target == null) remove(pkg) else put(pkg, target)
            }
            panel.onBack()
        }
        row(0, a.getString(R.string.app_button_same, label), value = if (current == null) "✓" else null, trailing = PillRow.Trailing.NONE) {
            choose(null)
        }.apply { src?.let { setAppIcon(it.newIcon()) } }
        for (other in apps) {
            if (other.key == pkg) continue
            row(0, other.label, value = if (other.key == current) "✓" else null, trailing = PillRow.Trailing.NONE) {
                choose(other.key)
            }.apply { setAppIcon(other.newIcon()) }
        }
    }

    fun about(): Page = Page(null) {
        val a = activity
        val prefs = a.launcher.prefs
        view(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, ui.px(14), 0, ui.px(14))
            addView(android.widget.ImageView(a).apply { setImageResource(R.drawable.ic_launcher) }, LinearLayout.LayoutParams(ui.px(56), ui.px(56)))
            addView(ui.label(a, a.getString(R.string.app_name), 22, ui.text, bold = true), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(10) })
            addView(ui.label(a, a.getString(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.TEMPLATE_FORMAT), 12, ui.text2), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(4) })
        })
        row(R.drawable.ic_link, a.getString(R.string.menu_catalog_url), value = Uri.parse(prefs.catalogUrl).host ?: prefs.catalogUrl) {
            Dialogs.input(a, a.getString(R.string.menu_catalog_url), prefs.catalogUrl, "https://…") {
                prefs.catalogUrl = it
                panel.refresh()
            }
        }
        text(a.getString(R.string.settings_credits))
    }
}
