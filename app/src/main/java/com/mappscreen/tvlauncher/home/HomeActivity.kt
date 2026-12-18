package com.mappscreen.tvlauncher.home

import com.mappscreen.tvlauncher.widgets.WidgetCard
import com.mappscreen.tvlauncher.widgets.WidgetKind
import com.mappscreen.tvlauncher.widgets.WidgetSetup
import com.mappscreen.tvlauncher.widgets.WidgetsActivity
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.BuildConfig
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.AppEntry
import com.mappscreen.tvlauncher.apps.AppLists
import com.mappscreen.tvlauncher.apps.KnownApps
import com.mappscreen.tvlauncher.homekey.AppButtons
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.media.ContentItem
import com.mappscreen.tvlauncher.media.ContentRow
import com.mappscreen.tvlauncher.parental.Parental
import com.mappscreen.tvlauncher.parental.ParentalActivity
import com.mappscreen.tvlauncher.settings.Page
import com.mappscreen.tvlauncher.settings.SettingsHost
import com.mappscreen.tvlauncher.ui.PillRow
import com.mappscreen.tvlauncher.settings.SettingsPages
import com.mappscreen.tvlauncher.settings.SettingsPanel
import com.mappscreen.tvlauncher.setup.HomeSetupActivity
import com.mappscreen.tvlauncher.wizard.WizardActivity
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.template.TemplateManager
import com.mappscreen.tvlauncher.template.TemplateTooNewException
import com.mappscreen.tvlauncher.templates.TemplatesActivity
import com.mappscreen.tvlauncher.util.Device
import com.mappscreen.tvlauncher.util.Dialogs
import com.mappscreen.tvlauncher.util.TvInputs
import com.mappscreen.tvlauncher.util.Units

class HomeActivity : Activity(), HomeCallbacks, SettingsHost {

    private class MoveState(val section: AppsSectionView, val key: String, val startedAt: Long)

    private lateinit var root: FrameLayout
    private var home: RenderedHome? = null
    private var renderedTemplate: String? = null
    private var renderedStamp = -1L
    private var renderedPrefs = -1L
    private var renderedParental = -1L
    private var resumed = false
    private lateinit var settings: SettingsPanel
    /** New content-row apps may need a permission (the rows themselves redraw on their own). */
    private val contentListener: () -> Unit = { maybeAskContentPermission() }
    /** The update status shows in the settings panel. */
    private val updaterListener: () -> Unit = { settings.refresh() }
    private var move: MoveState? = null
    private var moveHint: View? = null
    private var serviceNotice: View? = null
    private var dialog: AlertDialog? = null
    private var lastFocusKey: String? = null
    private var lastFocusSection = -1
    private val inputs: List<TvInputs.Input> by lazy { TvInputs.list(this) }
    private val appsListener: () -> Unit = { render() }
    /** Rules changed from the phone: redraw the lock badges (now, or when back in front). */
    private val parentalListener: () -> Unit = {
        if (resumed && move == null && renderedParental != launcher.parental.store.version) render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        root.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus -> onFocusMoved(newFocus) }
        // Leaving touch mode (a mouse click on an emulator, a touch screen) Android focuses the first
        // view it finds, often a button: go back to the last app instead.
        root.viewTreeObserver.addOnTouchModeChangeListener { inTouch ->
            if (!inTouch && currentFocus !is AppView) restoreFocus(lastFocusKey, lastFocusSection)
        }
        launcher.apps.addListener(appsListener)
        launcher.parental.store.addListener(parentalListener)
        launcher.contentRows.addListener(contentListener)
        launcher.updater.addListener(updaterListener)
        settings = SettingsPanel(this, root, { home?.root }, this)
        handleDebugExtras(intent)
        render()
        // First run: the welcome wizard (it can be opened again from the settings).
        if (!launcher.prefs.wizardDone && savedInstanceState == null) {
            root.post { startActivity(Intent(this, WizardActivity::class.java)) }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        launcher.updater.homeVisible = true
        importPendingTemplates()
        val p = launcher.prefs
        val t = launcher.templates.active()
        if (renderedTemplate != t.id || renderedStamp != t.stamp || renderedPrefs != p.version ||
            renderedParental != launcher.parental.store.version
        ) {
            render()
        } else {
            home?.widgets?.forEach { it.refresh() }
        }
        // Back from a screen opened by the panel: show the new values (template, checklist…).
        settings.refresh()
        launcher.contentRows.refreshIfStale()
        maybeAskContentPermission()
        updateServiceNotice()
        // Right after a restart or an update the service may still be connecting: look again.
        root.removeCallbacks(serviceNoticeCheck)
        root.postDelayed(serviceNoticeCheck, SERVICE_RECHECK_MS)
    }

    private val serviceNoticeCheck = Runnable { if (resumed) updateServiceNotice() }

    /**
     * A notice at the top while the TV Launcher service should run but doesn't: turned on in the
     * TV's settings but not started (TCL after a restart or an update), or needed by the parental
     * control and off. The phone panel shows the same (PanelApi "guard").
     */
    private fun updateServiceNotice() {
        val show = !Device.isRedirectRunning(this) &&
            (Device.isRedirectEnabled(this) || launcher.parental.store.config.enabled)
        if (!show) {
            serviceNotice?.let { root.removeView(it) }
            serviceNotice = null
            return
        }
        if (serviceNotice != null) return
        serviceNotice = TextView(this).apply {
            text = getString(R.string.service_stopped_notice)
            setTextColor(Color.WHITE)
            textSize = 15f
            val p = (resources.displayMetrics.density * 10).toInt()
            setPadding(p * 2, p, p * 2, p)
            background = GradientDrawable().apply {
                cornerRadius = p * 3f
                setColor(0xE6B3261E.toInt())
            }
        }.also {
            root.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = (resources.displayMetrics.density * 16).toInt()
            })
        }
    }

    override fun onPause() {
        root.removeCallbacks(serviceNoticeCheck)
        resumed = false
        // A downloaded update is installed when the home screen isn't in front.
        launcher.updater.homeVisible = false
        launcher.updater.installIfReady()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDebugExtras(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // Home pressed while already home: back to the top.
            dialog?.dismiss()
            settings.close(animate = false)
            endMove()
            goToTop()
        }
    }

    override fun onDestroy() {
        launcher.apps.removeListener(appsListener)
        launcher.parental.store.removeListener(parentalListener)
        launcher.contentRows.removeListener(contentListener)
        launcher.updater.removeListener(updaterListener)
        super.onDestroy()
    }

    // ---- rendering ---------------------------------------------------------------------

    private fun render() {
        val app = launcher
        val prefs = app.prefs
        val apps = app.apps.apps
        if (app.apps.loaded && !prefs.seeded && apps.isNotEmpty()) {
            prefs.favorites = KnownApps.seedFavorites(apps)
            prefs.seeded = true
        }
        val focused = currentFocus as? AppView
        val focusKey = focused?.app?.key ?: lastFocusKey
        val focusSection = focused?.section?.let { home?.sections?.indexOf(it) } ?: lastFocusSection
        endMove(save = false)

        val t = app.templates.active()
        val built = try {
            HomeRenderer(this, t, Units(this), this).build(apps, prefs)
        } catch (e: Exception) {
            Log.e(TAG, "Template ${t.id} failed to render", e)
            if (t.id != TemplateManager.DEFAULT_ID) {
                Dialogs.toast(this, getString(R.string.templates_render_failed, t.name.get()))
                app.templates.setActive(TemplateManager.DEFAULT_ID)
                render()
                return
            }
            throw e
        }
        // Replace only the home screen: the settings panel may be open on top of it.
        home?.root?.let { root.removeView(it) }
        root.addView(built.root, 0, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        home = built
        renderedTemplate = t.id
        renderedStamp = t.stamp
        renderedPrefs = prefs.version
        renderedParental = app.parental.store.version
        settings.homeRebuilt()
        restoreFocus(focusKey, focusSection)
    }

    private fun restoreFocus(key: String?, sectionIndex: Int) {
        val h = home ?: return
        if (settings.isOpen) return
        root.post {
            val target = key?.let { k ->
                h.sections.getOrNull(sectionIndex)?.viewFor(k) ?: h.sections.firstNotNullOfOrNull { it.viewFor(k) }
            } ?: h.firstAppView()
            if (target != null) target.requestFocus() else h.root.requestFocus()
        }
    }

    private fun goToTop() {
        val h = home ?: return
        h.scrollers.forEach { it.smoothScrollTo(0, 0) }
        h.sections.forEach { it.scrollToStart() }
        h.firstAppView()?.requestFocus()
    }

    private fun onFocusMoved(v: View?) {
        val h = home ?: return
        // A content card ("Continue watching"…) fills the background with its art, unless it's
        // inside a hero: then its art fills only the hero's screen (HeroScreenView).
        h.backdrop.show((v as? ContentCardView)?.takeUnless { it.inScreen }?.backdrop)
        val av = v as? AppView ?: return
        lastFocusKey = av.app.key
        lastFocusSection = av.section?.let { h.sections.indexOf(it) } ?: -1
        h.heroes.forEach { it.show(av.app) }
        h.background.setGlowColor(av.glowColor)
    }

    // ---- keys --------------------------------------------------------------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (move != null) {
            handleMoveKey(event)
            return true
        }
        if (settings.isOpen) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) settings.onBack()
                    return true
                }
                KeyEvent.KEYCODE_MENU -> {
                    if (event.action == KeyEvent.ACTION_UP) settings.close()
                    return true
                }
            }
            return super.dispatchKeyEvent(event)
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                // A launcher has nowhere to go back to: return to the first tile instead.
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) goToTop()
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (event.action == KeyEvent.ACTION_UP) {
                    val f = currentFocus
                    if (f is AppView) onAppLongClick(f) else showLauncherMenu()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleMoveKey(e: KeyEvent) {
        val m = move ?: return
        val endKeys = setOf(
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_A,
        )
        if (e.keyCode in endKeys) {
            // Ignore the release of the press that started move mode.
            if (e.action == KeyEvent.ACTION_UP && e.downTime >= m.startedAt) endMove()
            return
        }
        if (e.action != KeyEvent.ACTION_DOWN) return
        val (dx, dy) = when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1 to 0
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1 to 0
            KeyEvent.KEYCODE_DPAD_UP -> 0 to -1
            KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
            else -> return
        }
        val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        if (m.section.move(m.key, if (rtl) -dx else dx, dy)) {
            m.section.viewFor(m.key)?.let {
                it.requestFocus()
                (it as AppView).setMoving(true)
            }
        }
    }

    private fun startMove(section: AppsSectionView, key: String) {
        val v = section.viewFor(key) ?: return
        move = MoveState(section, key, SystemClock.uptimeMillis())
        v.requestFocus()
        (v as AppView).setMoving(true)
        moveHint = TextView(this).apply {
            text = getString(R.string.move_hint)
            setTextColor(Color.WHITE)
            textSize = 16f
            val p = (resources.displayMetrics.density * 12).toInt()
            setPadding(p * 2, p, p * 2, p)
            background = GradientDrawable().apply {
                cornerRadius = p * 3f
                setColor(0xE6111111.toInt())
            }
        }.also {
            root.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = (resources.displayMetrics.density * 28).toInt()
            })
        }
    }

    private fun endMove(save: Boolean = true) {
        val m = move ?: return
        move = null
        moveHint?.let { root.removeView(it) }
        moveHint = null
        (m.section.viewFor(m.key) as? AppView)?.setMoving(false)
        if (!save) return
        val keys = m.section.apps.map { it.key }
        val prefs = launcher.prefs
        if (m.section.isFavorites) AppLists.saveFavoritesOrder(keys, prefs)
        else AppLists.saveSectionOrder(keys, launcher.apps.apps, prefs)
        render()
    }

    // ---- callbacks ---------------------------------------------------------------------

    override fun onAppClick(view: View, app: AppEntry) {
        if (move != null) return
        val parental = launcher.parental
        parental.check(app.key)?.let { reason ->
            parental.showBlock(this, app.key, reason)
            return
        }
        try {
            val opts = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height).toBundle()
            AppButtons.openedHere(app.key)
            startActivity(app.launchIntent(), opts)
            parental.remainingMinutes(app.key)?.let { left ->
                Dialogs.toast(this, resources.getQuantityString(R.plurals.parental_minutes_left, left, left, app.label))
            }
        } catch (e: Exception) {
            Dialogs.toast(this, getString(R.string.launch_failed, app.label))
        }
    }

    override fun onAppLongClick(view: AppView) {
        if (move != null) return
        val a = view.app
        val prefs = launcher.prefs
        val section = view.section
        // With the system Settings protected, app info (force stop, clear data) and uninstall are hidden.
        val settingsLocked = launcher.parental.checkSettings() != null
        // The app's options in the same glass panel as the settings.
        dialog?.dismiss()
        settings.open(Page(a.label) {
            row(R.drawable.ic_arrow_forward, getString(R.string.app_menu_open), trailing = PillRow.Trailing.NONE) {
                settings.close(animate = false)
                onAppClick(view as View, a)
            }
            row(
                R.drawable.ic_star,
                getString(if (prefs.isFavorite(a.key)) R.string.app_menu_fav_remove else R.string.app_menu_fav_add),
                trailing = PillRow.Trailing.NONE,
            ) {
                prefs.toggleFavorite(a.key)
                settings.close()
            }
            if (section != null && section.apps.size > 1) {
                row(R.drawable.ic_move, getString(R.string.app_menu_move), trailing = PillRow.Trailing.NONE) {
                    settings.close(animate = false)
                    root.post { startMove(section, a.key) }
                }
            }
            row(R.drawable.ic_visibility_off, getString(R.string.app_menu_hide), trailing = PillRow.Trailing.NONE) {
                prefs.hidden = prefs.hidden + a.key
                settings.close()
            }
            if (!settingsLocked) {
                row(R.drawable.ic_info, getString(R.string.app_menu_info), trailing = PillRow.Trailing.EXTERNAL) {
                    settings.close(animate = false)
                    safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.key}")))
                }
                if (!a.isSystem) {
                    row(R.drawable.ic_delete, getString(R.string.app_menu_uninstall), trailing = PillRow.Trailing.EXTERNAL) {
                        settings.close(animate = false)
                        safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.key}")))
                    }
                }
            }
            section(getString(R.string.app_name))
            row(R.drawable.ic_tune, getString(R.string.btn_launcher)) { settings.push(SettingsPages.root()) }
        })
    }

    override fun onButton(id: String) {
        when (id) {
            "settings" -> openSystemSettings()
            "launcher" -> showLauncherMenu()
            "templates" -> startActivity(Intent(this, TemplatesActivity::class.java))
            "inputs" -> showInputs()
            "widgets" -> startActivity(Intent(this, WidgetsActivity::class.java))
        }
    }

    override fun onWidgetClick(card: WidgetCard) {
        if (!card.kind.configurable) {
            onWidgetLongClick(card)
            return
        }
        WidgetSetup.configure(this, card.kind) { rerenderOn(card.kind) }
    }

    override fun onContentClick(item: ContentItem) {
        val parental = launcher.parental
        parental.check(item.source.pkg)?.let { reason ->
            parental.showBlock(this, item.source.pkg, reason)
            return
        }
        try {
            AppButtons.openedHere(item.source.pkg)
            startActivity(item.intent)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot open ${item.id} of ${item.source.pkg}", e)
            Dialogs.toast(this, getString(R.string.launch_failed, item.source.label))
        }
    }

    override fun onContentLongClick(row: ContentRow) {
        val src = row.source
        settings.open(Page(src.label) {
            row(R.drawable.ic_arrow_forward, getString(R.string.content_open_app, src.label), trailing = PillRow.Trailing.NONE) {
                settings.close(animate = false)
                launcher.apps.apps.firstOrNull { it.key == src.pkg }?.let { onAppClick(root, it) }
            }
            row(R.drawable.ic_visibility_off, getString(R.string.content_hide_rows, src.label), trailing = PillRow.Trailing.NONE) {
                launcher.prefs.hiddenContentSources = launcher.prefs.hiddenContentSources + src.pkg
                settings.close()
            }
            row(R.drawable.ic_tune, getString(R.string.content_title)) { settings.push(SettingsPages.contentRows()) }
        })
    }

    /** Partner apps (AMET) protect their rows with a permission: ask once, when they're found. */
    private fun maybeAskContentPermission() {
        if (android.os.Build.VERSION.SDK_INT < 23 || !resumed || settings.isOpen) return
        val prefs = launcher.prefs
        // Not on top of the welcome wizard: once it's done, back on the home screen.
        if (!prefs.wizardDone) return
        val perms = launcher.contentRows.needingPermission().mapNotNull { it.permission }
            .filter { it !in prefs.askedContentPermissions }.distinct()
        if (perms.isEmpty()) return
        prefs.askedContentPermissions = prefs.askedContentPermissions + perms
        requestPermissions(perms.toTypedArray(), REQ_CONTENT)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CONTENT) {
            launcher.contentRows.scheduleReload(100)
            settings.refresh()
        }
    }

    override fun onWidgetLongClick(card: WidgetCard) {
        val kind = card.kind
        val list = launcher.prefs.widgets
        val i = list.indexOf(kind.id)
        val items = buildList<Pair<String, () -> Unit>> {
            if (kind.configurable) add(getString(R.string.widgets_configure) to { WidgetSetup.configure(this@HomeActivity, kind) { rerenderOn(kind) } })
            if (i > 0) add(getString(R.string.widgets_move_left) to { WidgetSetup.move(this@HomeActivity, kind, -1); rerenderOn(kind) })
            if (i in 0 until list.size - 1) add(getString(R.string.widgets_move_right) to { WidgetSetup.move(this@HomeActivity, kind, 1); rerenderOn(kind) })
            add(getString(R.string.widgets_remove) to { WidgetSetup.disable(this@HomeActivity, kind); render() })
            add(getString(R.string.widgets_manage) to { startActivity(Intent(this@HomeActivity, WidgetsActivity::class.java)) })
        }
        dialog = Dialogs.list(this, getString(kind.title), items)
    }

    /** Redraws the home screen after a widget change and keeps that widget focused. */
    private fun rerenderOn(kind: WidgetKind) {
        render()
        root.post {
            home?.widgets?.flatMap { it.cards }?.firstOrNull { it.kind == kind }?.requestFocus()
        }
    }

    override fun hasInputs(): Boolean = inputs.isNotEmpty()

    // ---- menus -------------------------------------------------------------------------

    /** The settings panel, on top of the home screen. */
    private fun showLauncherMenu() {
        dialog?.dismiss()
        settings.open(SettingsPages.root())
    }

    override fun onSettingsClosed() {
        val t = launcher.templates.active()
        if (renderedTemplate != t.id || renderedStamp != t.stamp || renderedPrefs != launcher.prefs.version) render()
        else restoreFocus(lastFocusKey, lastFocusSection)
    }

    override fun showInputs() {
        if (inputs.isEmpty()) {
            Dialogs.toast(this, getString(R.string.no_inputs))
            return
        }
        dialog = Dialogs.list(this, getString(R.string.btn_inputs), inputs.map { i -> i.label to { safeStart(i.intent) } })
    }

    override fun openSystemSettings() {
        val parental = launcher.parental
        parental.checkSettings()?.let { reason ->
            parental.showBlock(this, Parental.SETTINGS_PACKAGES.first(), reason)
            return
        }
        safeStart(Intent(Settings.ACTION_SETTINGS))
    }

    private fun safeStart(i: Intent) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(TAG, "Cannot start $i", e)
        }
    }

    // ---- templates dropped in the import folder ------------------------------------------

    private fun importPendingTemplates() {
        val tm = launcher.templates
        LauncherApp.io.execute {
            val results = tm.importPending()
            if (results.isEmpty()) return@execute
            LauncherApp.main.post {
                var last: Template? = null
                for ((name, r) in results) {
                    r.onSuccess {
                        last = it
                        Dialogs.toast(this, getString(R.string.templates_installed_toast, it.name.get()))
                    }.onFailure {
                        val msg = if (it is TemplateTooNewException) getString(R.string.templates_too_new) else (it.message ?: it.toString())
                        Dialogs.toast(this, "$name: " + getString(R.string.templates_install_failed, msg))
                    }
                }
                last?.let { tm.setActive(it.id) }
                render()
            }
        }
    }

    /** Debug builds only: lets tests switch template/catalog with `adb shell am start … --es`. */
    private fun handleDebugExtras(i: Intent?) {
        if (!BuildConfig.DEBUG || i == null) return
        i.getStringExtra("catalog_url")?.let { launcher.prefs.catalogUrl = it }
        i.getStringExtra("template")?.let { launcher.templates.setActive(it) }
        if (i.getBooleanExtra("open_templates", false)) startActivity(Intent(this, TemplatesActivity::class.java))
        if (i.getBooleanExtra("open_setup", false)) startActivity(Intent(this, HomeSetupActivity::class.java))
        i.getStringExtra("widgets")?.let { list ->
            launcher.prefs.widgets = list.split(',').map { it.trim() }.filter { WidgetKind.of(it) != null }
        }
        if (i.getBooleanExtra("open_widgets", false)) startActivity(Intent(this, WidgetsActivity::class.java))
        if (i.getBooleanExtra("open_parental", false)) startActivity(Intent(this, ParentalActivity::class.java))
        if (i.getBooleanExtra("open_wizard", false)) startActivity(Intent(this, WizardActivity::class.java))
        if (i.getBooleanExtra("open_settings", false)) root.post { showLauncherMenu() }
        if (home != null) render()
    }

    private companion object {
        const val TAG = "HomeActivity"
        /** Second look at the service a few seconds after the home screen shows. */
        const val SERVICE_RECHECK_MS = 4_000L
        const val REQ_CONTENT = 41
    }
}
