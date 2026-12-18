package com.mappscreen.tvlauncher.parental

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.home.BackgroundView
import com.mappscreen.tvlauncher.home.HomeActivity
import com.mappscreen.tvlauncher.home.Skin
import com.mappscreen.tvlauncher.homekey.AppButtons
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.templates.PillButton
import com.mappscreen.tvlauncher.util.Units
import java.util.Calendar

/**
 * Covers an app that can't be used now and explains why. There's nothing to unlock here: only a
 * paired phone can. If a parent unlocks the app from the panel meanwhile, the button opens it.
 */
class BlockActivity : Activity() {
    private lateinit var skin: Skin
    private lateinit var icon: ImageView
    private lateinit var title: TextView
    private lateinit var detail: TextView
    private lateinit var button: PillButton
    private var pkg = ""
    private var reason = Reason.BLOCKED
    private val rulesChanged: () -> Unit = { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = launcher.templates.active()
        val u = Units(this)
        skin = Skin(active, u)

        val root = FrameLayout(this)
        root.addView(BackgroundView(this, active), FrameLayout.LayoutParams(MATCH, MATCH))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(u.px(80), u.px(40), u.px(80), u.px(40))
        }
        icon = ImageView(this)
        col.addView(icon, LinearLayout.LayoutParams(u.px(72), u.px(72)))
        title = TextView(this).apply {
            gravity = Gravity.CENTER
            skin.text(this, 30, display = true)
        }
        col.addView(title, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(24) })
        detail = TextView(this).apply {
            gravity = Gravity.CENTER
            skin.text(this, 17, skin.style.secondaryTextColor)
            setLineSpacing(0f, 1.25f)
        }
        col.addView(detail, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(12) })
        button = PillButton(this, "", skin)
        col.addView(button, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(32) })
        root.addView(col, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))
        setContentView(root)
        read(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        read(intent)
    }

    override fun onResume() {
        super.onResume()
        launcher.parental.store.addListener(rulesChanged)
        refresh()
    }

    override fun onPause() {
        launcher.parental.store.removeListener(rulesChanged)
        super.onPause()
    }

    private fun read(i: Intent) {
        pkg = i.getStringExtra(EXTRA_PACKAGE).orEmpty()
        reason = Reason.entries.firstOrNull { it.id == i.getStringExtra(EXTRA_REASON) } ?: Reason.BLOCKED
        refresh()
    }

    private fun refresh() {
        val p = launcher.parental
        val label = appLabel()
        val now = p.check(pkg)
        if (now == null && pkg.isNotEmpty()) {
            // Unlocked from the panel while this screen was showing.
            icon.clearColorFilter()
            icon.setImageDrawable(appIcon() ?: getDrawable(R.drawable.ic_lock))
            title.text = getString(R.string.block_unlocked_title)
            detail.text = getString(R.string.block_unlocked_text, label)
            button.text = getString(R.string.block_open, label)
            button.setOnClickListener { openApp() }
            button.requestFocus()
            return
        }
        reason = now ?: reason
        icon.setImageResource(if (reason == Reason.TIME_UP) R.drawable.ic_hourglass else R.drawable.ic_lock)
        icon.setColorFilter(skin.style.accentColor)
        title.text = when (reason) {
            Reason.LOCKED_NOW -> getString(R.string.block_locked_now_title)
            Reason.SETTINGS ->
                if (pkg in Parental.SYSTEM_SETTINGS || pkg.isEmpty()) getString(R.string.block_settings_title)
                else getString(R.string.block_protected_title, label)
            Reason.BLOCKED -> getString(R.string.block_blocked_title, label)
            Reason.NEW_APP -> getString(R.string.block_new_title, label)
            Reason.SCHEDULE -> getString(R.string.block_schedule_title)
            Reason.TIME_UP -> getString(R.string.block_time_up_title, label)
        }
        val ask = getString(R.string.block_ask_parents)
        detail.text = when (reason) {
            Reason.SCHEDULE -> nextTimeText()?.let { "$it\n$ask" } ?: ask
            Reason.TIME_UP -> {
                val limit = p.store.config.apps[pkg]?.limitMinutes
                if (limit != null) getString(R.string.block_time_up_text, limit) + "\n" + ask else ask
            }
            Reason.NEW_APP -> getString(R.string.block_new_text) + "\n" + ask
            else -> ask
        }
        button.text = getString(R.string.block_go_home)
        button.setOnClickListener { goHome() }
        button.requestFocus()
    }

    /** "You can watch again at 17:00", "tomorrow at 17:00" or "on Monday at 17:00". */
    private fun nextTimeText(): String? {
        val p = launcher.parental
        val m = p.moment()
        val minutes = ParentalRules.minutesUntilChange(p.store.config.schedule, m.day, m.minute) ?: return null
        val at = Calendar.getInstance().apply { add(Calendar.MINUTE, minutes) }
        val today = Calendar.getInstance()
        val time = DateFormat.getTimeFormat(this).format(at.time)
        return when (daysBetween(today, at)) {
            0 -> getString(R.string.block_schedule_today, time)
            1 -> getString(R.string.block_schedule_tomorrow, time)
            else -> getString(R.string.block_schedule_day, DateFormat.format("EEEE", at).toString(), time)
        }
    }

    private fun daysBetween(a: Calendar, b: Calendar): Int {
        val x = (a.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }
        val y = (b.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }
        return ((y.timeInMillis - x.timeInMillis + 43_200_000L) / 86_400_000L).toInt()
    }

    private fun appLabel(): String =
        launcher.apps.apps.firstOrNull { it.key == pkg }?.label ?: try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }

    private fun appIcon(): Drawable? = launcher.apps.apps.firstOrNull { it.key == pkg }?.newIcon()

    private fun openApp() {
        val entry = launcher.apps.apps.firstOrNull { it.key == pkg }
        val i = entry?.launchIntent() ?: packageManager.getLeanbackLaunchIntentForPackage(pkg) ?: packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) {
            try {
                AppButtons.openedHere(pkg)
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                goHome()
                return
            }
        }
        finish()
    }

    /** Back to this launcher's home, never to the blocked app behind. */
    private fun goHome() {
        startActivity(
            Intent(this, HomeActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) goHome()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_REASON = "reason"
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        fun intent(ctx: Context, pkg: String, reason: Reason): Intent =
            Intent(ctx, BlockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, pkg)
                .putExtra(EXTRA_REASON, reason.id)
    }
}
