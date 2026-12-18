package com.mappscreen.tvlauncher.parental

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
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
import com.mappscreen.tvlauncher.util.QrCode
import com.mappscreen.tvlauncher.util.Units
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The TV side of the parental control. Before a phone is paired it shows the pairing QR code;
 * afterwards only the status: every change is made from the phone, so there's nothing here a
 * child could use to unlock anything.
 */
class ParentalActivity : Activity() {
    private lateinit var u: Units
    private lateinit var skin: Skin
    private lateinit var col: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private var countdown: TextView? = null
    private var hadDevices = false
    private val rulesChanged: () -> Unit = { onRulesChanged() }

    private val tick = object : Runnable {
        override fun run() {
            updateCountdown()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = launcher.templates.active()
        u = Units(this)
        skin = Skin(active, u)
        val root = FrameLayout(this)
        root.addView(BackgroundView(this, active), FrameLayout.LayoutParams(MATCH, MATCH))
        val scroll = TvVScroll(this, (u.screenH * 0.15f).roundToInt())
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(u.px(48), u.px(27), u.px(48), u.px(27))
        }
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        hadDevices = launcher.parental.store.hasDevices()
    }

    override fun onResume() {
        super.onResume()
        launcher.parental.store.addListener(rulesChanged)
        build()
        handler.post(tick)
    }

    override fun onPause() {
        launcher.parental.store.removeListener(rulesChanged)
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun onRulesChanged() {
        val has = launcher.parental.store.hasDevices()
        if (has && !hadDevices) Dialogs.toast(this, getString(R.string.parental_paired_toast))
        hadDevices = has
        build()
    }

    private fun build() {
        col.removeAllViews()
        countdown = null
        val p = launcher.parental
        val store = p.store
        col.addView(text(30).apply {
            text = getString(R.string.parental_title)
            skin.text(this, 30, display = true)
        })

        if (store.hasDevices()) buildManaged() else buildPairing()

        // The watchdog: without it only apps opened from this launcher follow the rules.
        val guardOn = Device.isRedirectRunning(this)
        col.addView(text(17).apply {
            text = getString(R.string.parental_guard_status, getString(if (guardOn) R.string.status_on else R.string.status_off))
        }, gap(28))
        if (!guardOn) {
            val help = if (Device.isRedirectStopped(this)) R.string.parental_guard_stopped_help else R.string.parental_guard_off_help
            col.addView(text(14, true).apply { text = getString(help) }, wide(8))
            col.addView(PillButton(this, getString(R.string.setup_open_accessibility), skin).apply {
                setOnClickListener { start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }, gap(12))
        }
        col.addView(text(13, true).apply { text = getString(R.string.parental_youtube_tip) }, wide(28))
        // First button, wherever it is in the layout.
        col.post { if (col.findFocus() == null) col.requestFocus() }
    }

    private fun buildPairing() {
        val p = launcher.parental
        col.addView(text(16, true).apply { text = getString(R.string.parental_intro) }, wide(10))
        val code = p.store.activePairCode()
        val base = p.panelUrl()
        if (code == null || base == null) {
            if (Parental.localIp() == null) {
                col.addView(text(16).apply { text = getString(R.string.parental_no_network) }, wide(24))
                return
            }
            col.addView(PillButton(this, getString(R.string.parental_pair_button), skin).apply {
                setOnClickListener {
                    p.server.start()
                    if (p.panelUrl() == null) {
                        Dialogs.toast(this@ParentalActivity, getString(R.string.parental_server_failed))
                    } else {
                        p.store.newPairCode()
                        build()
                    }
                }
            }, gap(24))
            return
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(text(17).apply { text = getString(R.string.parental_pair_steps) })
        left.addView(text(14, true).apply {
            text = getString(R.string.parental_pair_manual, base, formatCode(code.code))
        }, wide(16))
        countdown = text(14, true).also { left.addView(it, wide(10)) }
        left.addView(PillButton(this, getString(R.string.parental_pair_cancel), skin).apply {
            setOnClickListener {
                p.store.cancelPairCodes()
                build()
            }
        }, gap(16))
        row.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))

        val qrSize = u.px(190)
        val qr = ImageView(this).apply {
            setImageDrawable(qrDrawable("$base/#pair=${code.code}"))
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = u.px(10)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = u.pxf(12)
                setColor(Color.WHITE)
            }
            contentDescription = getString(R.string.parental_qr_description)
        }
        row.addView(qr, LinearLayout.LayoutParams(qrSize, qrSize).apply { marginStart = u.px(32) })
        col.addView(row, wide(20))
        updateCountdown()
    }

    private fun buildManaged() {
        val p = launcher.parental
        val cfg = p.store.config
        val n = p.store.devices().size
        p.server.start()
        col.addView(text(17).apply {
            text = getString(R.string.parental_status, getString(if (cfg.enabled) R.string.status_on else R.string.status_off))
        }, gap(16))
        col.addView(text(16, true).apply {
            text = resources.getQuantityString(R.plurals.parental_managed, n, n)
        }, wide(8))
        col.addView(text(16).apply {
            text = p.panelUrl()?.let { getString(R.string.parental_panel_at, it) } ?: getString(R.string.parental_no_network)
        }, wide(8))
    }

    private fun updateCountdown() {
        val tv = countdown ?: return
        val code = launcher.parental.store.activePairCode()
        if (code == null) {
            build()
            return
        }
        val s = ((code.expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        tv.text = getString(R.string.parental_pair_expires, String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60))
    }

    private fun formatCode(c: String) = if (c.length == 8) c.substring(0, 4) + "-" + c.substring(4) else c

    /** Crisp QR code: one pixel per module, scaled up without smoothing. */
    private fun qrDrawable(text: String): BitmapDrawable {
        val qr = QrCode.encode(text, QrCode.Ecc.MEDIUM)
        val bmp = Bitmap.createBitmap(qr.size, qr.size, Bitmap.Config.ARGB_8888)
        for (y in 0 until qr.size) for (x in 0 until qr.size) bmp.setPixel(x, y, if (qr[x, y]) Color.BLACK else Color.WHITE)
        return BitmapDrawable(resources, bmp).apply {
            isFilterBitmap = false
            paint.isAntiAlias = false
        }
    }

    private fun text(size: Int, secondary: Boolean = false) = TextView(this).apply {
        skin.text(this, size, if (secondary) skin.style.secondaryTextColor else skin.style.textColor)
        setLineSpacing(0f, 1.25f)
    }

    private fun gap(v: Int) = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(v) }

    private fun wide(v: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(v) }

    private fun start(i: Intent) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Dialogs.toast(this, getString(R.string.parental_cannot_open))
        }
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
