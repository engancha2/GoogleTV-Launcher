package com.mappscreen.tvlauncher.templates

import android.app.Activity
import android.app.AlertDialog
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.home.BackgroundView
import com.mappscreen.tvlauncher.home.Images
import com.mappscreen.tvlauncher.home.Skin
import com.mappscreen.tvlauncher.home.TvHScroll
import com.mappscreen.tvlauncher.home.TvVScroll
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.template.TemplateParser
import com.mappscreen.tvlauncher.template.TemplateTooNewException
import com.mappscreen.tvlauncher.util.Dialogs
import com.mappscreen.tvlauncher.util.Units
import java.io.File
import kotlin.math.roundToInt

/** Installed templates + the community gallery. */
class TemplatesActivity : Activity() {
    private lateinit var u: Units
    private lateinit var skin: Skin
    private lateinit var installedRow: LinearLayout
    private lateinit var communityGrid: LinearLayout
    private lateinit var status: TextView
    private var cardW = 0
    private var installed: List<Template> = emptyList()
    private var catalog: List<CatalogEntry> = emptyList()
    private var progress: AlertDialog? = null
    private val previews = HashMap<String, android.graphics.Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = launcher.templates.active()
        u = Units(this)
        skin = Skin(active, u)
        val pad = u.px(48)
        val cols = 4
        val gap = u.px(24)
        cardW = (u.screenW - pad * 2 - gap * (cols - 1)) / cols

        val root = FrameLayout(this)
        root.addView(BackgroundView(this, active), FrameLayout.LayoutParams(MATCH, MATCH))
        val scroll = TvVScroll(this, (u.screenH * 0.15f).roundToInt())
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(pad, u.px(27), pad, u.px(27))
        }
        col.addView(TextView(this).apply {
            text = getString(R.string.templates_title)
            skin.text(this, 30, display = true)
        })
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
        }
        actions.addView(PillButton(this, getString(R.string.templates_install_url), skin).apply {
            setOnClickListener { askUrl() }
        })
        actions.addView(PillButton(this, getString(R.string.templates_refresh), skin).apply {
            setOnClickListener { loadCatalog() }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = u.px(14) })
        col.addView(actions, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(16) })

        col.addView(label(getString(R.string.templates_installed)), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(26) })
        installedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        val overflow = (cardW * 0.12f).roundToInt()
        val rowScroll = TvHScroll(this, cardW / 2).apply {
            setPadding(overflow, overflow, overflow, overflow)
            addView(installedRow, ViewGroup.LayoutParams(WRAP, WRAP))
        }
        col.addView(rowScroll, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(-overflow, u.px(12) - overflow, -overflow, -overflow)
        })

        col.addView(label(getString(R.string.templates_community)), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(26) })
        status = TextView(this).apply { skin.text(this, 14, skin.style.secondaryTextColor) }
        col.addView(status, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(8) })
        communityGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        col.addView(communityGrid, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(12) })

        launcher.templates.importDir?.let { dir ->
            col.addView(TextView(this).apply {
                text = getString(R.string.templates_dev_hint, dir.absolutePath)
                skin.text(this, 12, skin.style.secondaryTextColor)
            }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(30) })
        }
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        refreshInstalled(focusActive = true)
        loadCatalog()
    }

    override fun onDestroy() {
        progress?.dismiss()
        super.onDestroy()
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        skin.text(this, 18, skin.style.secondaryTextColor, display = true)
    }

    // ---- installed -----------------------------------------------------------------------

    private fun refreshInstalled(focusActive: Boolean = false) {
        val tm = launcher.templates
        installed = tm.listAll()
        installedRow.removeAllViews()
        val activeId = tm.active().id
        var focusTarget: View? = null
        installed.forEachIndexed { i, t ->
            val card = TemplateCard(this, skin, cardW)
            val sub = buildList {
                if (t.id == activeId) add(getString(R.string.templates_active))
                if (t.builtIn) add(getString(R.string.templates_builtin)) else add("v${t.version}")
                // Built-in templates don't show an author: only community ones credit theirs.
                if (!t.builtIn && t.author.isNotBlank()) add(getString(R.string.templates_by, t.author))
            }.joinToString(" · ")
            card.setTexts(t.name.get(), sub)
            loadInstalledPreview(card, t)
            card.setOnClickListener { apply(t) }
            card.setOnLongClickListener {
                installedMenu(t)
                true
            }
            installedRow.addView(card, LinearLayout.LayoutParams(cardW, WRAP).apply { if (i > 0) marginStart = u.px(24) })
            if (t.id == activeId) focusTarget = card
        }
        if (focusActive) installedRow.post { (focusTarget ?: installedRow.getChildAt(0))?.requestFocus() }
    }

    private fun loadInstalledPreview(card: TemplateCard, t: Template) {
        val path = t.preview
        if (path == null) {
            card.setPreview(TemplatePreviewDrawable(t))
            return
        }
        card.setPreview(TemplatePreviewDrawable(t))
        val h = (cardW * 9f / 16f).roundToInt()
        LauncherApp.io.execute {
            val bmp = Images.decode(t.files, path, cardW, h) ?: return@execute
            LauncherApp.main.post { card.setPreview(BitmapDrawable(resources, bmp)) }
        }
    }

    private fun installedMenu(t: Template) {
        val items = ArrayList<Pair<String, () -> Unit>>()
        items += getString(R.string.templates_apply) to { apply(t) }
        items += getString(R.string.templates_details) to {
            details(t.name.get(), t.description?.get(), t.version, if (t.builtIn) getString(R.string.templates_builtin) else t.author, t.id)
        }
        if (!t.builtIn) {
            items += getString(R.string.templates_delete) to {
                Dialogs.confirm(this, getString(R.string.templates_delete_confirm, t.name.get())) {
                    launcher.templates.delete(t.id)
                    refreshInstalled()
                    renderCatalog()
                }
            }
        }
        Dialogs.list(this, t.name.get(), items)
    }

    private fun details(name: String, description: String?, version: String, author: String, id: String) {
        Dialogs.message(this, name, getString(R.string.templates_details_text, description ?: "", version, author, id))
    }

    private fun apply(t: Template) {
        launcher.templates.setActive(t.id)
        Dialogs.toast(this, getString(R.string.templates_applied_toast, t.name.get()))
        finish()
    }

    // ---- community -----------------------------------------------------------------------

    private fun loadCatalog() {
        val url = launcher.prefs.catalogUrl
        status.text = getString(R.string.templates_loading)
        status.visibility = View.VISIBLE
        LauncherApp.io.execute {
            val result = runCatching { CatalogClient.fetchCatalog(url) }
            LauncherApp.main.post {
                if (isFinishing || isDestroyed) return@post
                result.onSuccess {
                    catalog = it
                    status.text = getString(R.string.templates_empty_catalog)
                    status.visibility = if (it.isEmpty()) View.VISIBLE else View.GONE
                }.onFailure {
                    catalog = emptyList()
                    status.text = getString(R.string.templates_load_failed, it.message ?: it.javaClass.simpleName)
                }
                renderCatalog()
            }
        }
    }

    private fun renderCatalog() {
        communityGrid.removeAllViews()
        val gap = u.px(24)
        catalog.chunked(4).forEachIndexed { r, chunk ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }
            chunk.forEachIndexed { i, e ->
                val card = TemplateCard(this, skin, cardW)
                card.setTexts(e.name.get(), communitySubtitle(e))
                card.setOnClickListener { installEntry(e) }
                card.setOnLongClickListener {
                    details(e.name.get(), e.description?.get(), e.version, e.author, e.id)
                    true
                }
                loadRemotePreview(card, e.previewUrl)
                row.addView(card, LinearLayout.LayoutParams(cardW, WRAP).apply { if (i > 0) marginStart = gap })
            }
            communityGrid.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { if (r > 0) topMargin = gap })
        }
    }

    private fun communitySubtitle(e: CatalogEntry): String {
        val local = installed.firstOrNull { it.id == e.id && !it.builtIn }
        val state = when {
            e.format > TemplateParser.FORMAT -> getString(R.string.templates_too_new)
            local == null -> null
            compareVersions(e.version, local.version) > 0 -> getString(R.string.templates_update_badge)
            else -> getString(R.string.templates_installed_badge)
        }
        return listOfNotNull(
            state,
            "v${e.version}",
            e.author.takeIf { it.isNotBlank() }?.let { getString(R.string.templates_by, it) },
        ).joinToString(" · ")
    }

    private fun loadRemotePreview(card: TemplateCard, url: String?) {
        if (url == null) return
        previews[url]?.let {
            card.setPreview(BitmapDrawable(resources, it))
            return
        }
        val h = (cardW * 9f / 16f).roundToInt()
        LauncherApp.io.execute {
            val bmp = try {
                Images.decode(CatalogClient.preview(url), cardW, h)
            } catch (e: Exception) {
                Log.w(TAG, "Preview $url failed", e)
                null
            } ?: return@execute
            LauncherApp.main.post {
                previews[url] = bmp
                card.setPreview(BitmapDrawable(resources, bmp))
            }
        }
    }

    private fun installEntry(e: CatalogEntry) {
        if (e.format > TemplateParser.FORMAT) {
            Dialogs.toast(this, getString(R.string.templates_too_new))
            return
        }
        download(e.downloadUrl, e.sha256, e.name.get())
    }

    private fun askUrl() {
        Dialogs.input(this, getString(R.string.templates_install_url), "", getString(R.string.templates_url_hint)) { url ->
            if (url.startsWith("http://") || url.startsWith("https://")) download(url, null, url.substringAfterLast('/'))
        }
    }

    private fun download(url: String, sha256: String?, name: String) {
        progress?.dismiss()
        progress = AlertDialog.Builder(this)
            .setMessage(getString(R.string.templates_downloading, name))
            .setCancelable(false)
            .show()
        val tm = launcher.templates
        LauncherApp.io.execute {
            val result = runCatching {
                val tmp = File(cacheDir, "dl-${System.nanoTime()}.zip")
                try {
                    CatalogClient.download(url, tmp, sha256)
                    tmp.inputStream().use { tm.install(it) }
                } finally {
                    tmp.delete()
                }
            }
            LauncherApp.main.post {
                if (isFinishing || isDestroyed) return@post
                progress?.dismiss()
                progress = null
                result.onSuccess { t ->
                    refreshInstalled()
                    renderCatalog()
                    Dialogs.confirm(this, getString(R.string.templates_apply_now, t.name.get())) { apply(t) }
                }.onFailure {
                    val msg = if (it is TemplateTooNewException) getString(R.string.templates_too_new) else (it.message ?: it.javaClass.simpleName)
                    Dialogs.toast(this, getString(R.string.templates_install_failed, msg))
                }
            }
        }
    }

    private companion object {
        const val TAG = "Templates"
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        /** "1.10.0" > "1.9.2". Non-numeric parts compare as 0. */
        fun compareVersions(a: String, b: String): Int {
            val pa = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val pb = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val d = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
                if (d != 0) return d
            }
            return 0
        }
    }
}
