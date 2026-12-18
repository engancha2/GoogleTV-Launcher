package com.mappscreen.tvlauncher.setup

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.home.BackgroundView
import com.mappscreen.tvlauncher.home.Skin
import com.mappscreen.tvlauncher.home.TvVScroll
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.templates.PillButton
import com.mappscreen.tvlauncher.util.Device
import com.mappscreen.tvlauncher.util.Dialogs
import com.mappscreen.tvlauncher.util.Units
import kotlin.math.roundToInt

/** Explains and checks how the Home button reaches this launcher on each kind of device. */
class HomeSetupActivity : Activity() {
    private lateinit var skin: Skin
    private lateinit var homeStatus: TextView
    private lateinit var redirectStatus: TextView
    private lateinit var redirectToggle: PillButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = launcher.templates.active()
        val u = Units(this)
        skin = Skin(active, u)
        val kind = Device.kind(this)

        val root = FrameLayout(this)
        root.addView(BackgroundView(this, active), FrameLayout.LayoutParams(MATCH, MATCH))
        val scroll = TvVScroll(this, (u.screenH * 0.15f).roundToInt())
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(u.px(48), u.px(27), u.px(48), u.px(27))
        }
        fun gap(v: Int) = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(v) }
        fun text(size: Int, secondary: Boolean = false) = TextView(this).apply {
            skin.text(this, size, if (secondary) skin.style.secondaryTextColor else skin.style.textColor)
            setLineSpacing(0f, 1.25f)
        }

        col.addView(text(30).apply {
            text = getString(R.string.setup_title)
            skin.text(this, 30, display = true)
        })
        col.addView(text(15, true).apply { text = getString(R.string.setup_device, getString(kind.label)) }, gap(8))

        homeStatus = text(17)
        col.addView(homeStatus, gap(24))
        col.addView(PillButton(this, getString(R.string.setup_choose_home), skin).apply {
            setOnClickListener { chooseHome() }
        }, gap(10))

        redirectStatus = text(17)
        col.addView(redirectStatus, gap(24))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(PillButton(this, getString(R.string.setup_open_accessibility), skin).apply {
            setOnClickListener { start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        redirectToggle = PillButton(this, "", skin).apply {
            setOnClickListener {
                launcher.prefs.homeRedirect = !launcher.prefs.homeRedirect
                refresh()
            }
        }
        row.addView(redirectToggle, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = u.px(14) })
        row.addView(PillButton(this, getString(R.string.setup_open_stock), skin).apply {
            setOnClickListener { openStock() }
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = u.px(14) })
        col.addView(row, gap(10))

        col.addView(text(14, true).apply {
            text = getString(
                when (kind) {
                    Device.Kind.FIRE_TV -> R.string.setup_help_firetv
                    Device.Kind.GOOGLE_TV -> R.string.setup_help_googletv
                    else -> R.string.setup_help_androidtv
                },
            )
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(28) })

        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        homeStatus.text = getString(
            R.string.setup_default_home,
            getString(if (Device.isDefaultHome(this)) R.string.status_yes else R.string.status_no),
        )
        redirectStatus.text = getString(
            R.string.setup_redirect,
            getString(if (Device.isRedirectRunning(this)) R.string.status_on else R.string.status_off),
        )
        redirectToggle.text = getString(
            if (launcher.prefs.homeRedirect) R.string.setup_redirect_toggle_on else R.string.setup_redirect_toggle_off,
        )
    }

    private fun chooseHome() {
        if (start(Intent(Settings.ACTION_HOME_SETTINGS))) return
        if (start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) return
        start(Intent(Settings.ACTION_SETTINGS))
    }

    private fun openStock() {
        val i = Device.stockHomeIntent(this)
        if (i == null) {
            Dialogs.toast(this, getString(R.string.setup_no_stock))
            return
        }
        launcher.prefs.bypassUntil = System.currentTimeMillis() + 5 * 60 * 1000
        start(i)
    }

    private fun start(i: Intent): Boolean = try {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
