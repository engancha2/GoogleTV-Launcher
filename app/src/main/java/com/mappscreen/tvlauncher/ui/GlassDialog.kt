package com.mappscreen.tvlauncher.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.util.Units

/** Centered dark glass card with an icon, a title, text, optional bullets or a command, and buttons. */
object GlassDialog {
    class Button(val text: String, val primary: Boolean, val action: () -> Unit)

    fun show(
        a: Activity,
        iconRes: Int,
        title: String,
        body: CharSequence,
        bullets: List<String> = emptyList(),
        code: String? = null,
        note: CharSequence? = null,
        buttons: List<Button>,
    ): Dialog {
        val ui = Ui.of(a.launcher.templates.active(), Units(a))
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rounded(0xF7161B22.toInt(), ui.pxf(28f), ui.px(1).coerceAtLeast(1), 0x24FFFFFF)
            setPadding(ui.px(32), ui.px(28), ui.px(32), ui.px(28))
            elevation = ui.pxf(24f)
            // Focused buttons grow a little: don't cut their edges.
            clipChildren = false
            clipToPadding = false
        }
        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(ImageView(a).apply {
            setImageDrawable(ui.icon(a, iconRes, ui.accent))
            val p = ui.px(9)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x14FFFFFF)
                setStroke(ui.px(1).coerceAtLeast(1), ui.accent)
            }
        }, LinearLayout.LayoutParams(ui.px(40), ui.px(40)).apply { marginEnd = ui.px(16) })
        head.addView(ui.label(a, title, 22, ui.text, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(head)

        card.addView(ui.label(a, body, 14, ui.text2).apply { setLineSpacing(0f, 1.3f) }, wide(ui, 18))
        for (b in bullets) {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(ui.label(a, "•", 14, ui.accent, bold = true), LinearLayout.LayoutParams(ui.px(18), ViewGroup.LayoutParams.WRAP_CONTENT))
            row.addView(ui.label(a, b, 14, ui.text2).apply { setLineSpacing(0f, 1.25f) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(row, wide(ui, 8))
        }
        if (code != null) {
            card.addView(TextView(a).apply {
                text = code
                ui.text(this, 12, Color.WHITE)
                typeface = Typeface.MONOSPACE
                setTextIsSelectable(false)
                background = ui.rounded(0x66000000, ui.pxf(12f))
                setPadding(ui.px(14), ui.px(10), ui.px(14), ui.px(10))
            }, wide(ui, 14))
        }
        if (note != null) card.addView(ui.label(a, note, 12, ui.text3).apply { setLineSpacing(0f, 1.25f) }, wide(ui, 12))

        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        var first: KitButton? = null
        buttons.forEachIndexed { i, b ->
            val kb = KitButton(a, ui, b.text, b.primary).apply {
                setOnClickListener {
                    d.dismiss()
                    b.action()
                }
            }
            if (first == null) first = kb
            row.addView(kb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) marginStart = ui.px(14)
            })
        }
        card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(26) })

        val root = FrameLayout(a)
        root.addView(card, FrameLayout.LayoutParams(ui.px(620), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        d.setContentView(root)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.65f)
        }
        d.setOnShowListener { first?.requestFocus() }
        d.show()
        return d
    }

    private fun wide(ui: Ui, top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(top) }
}
