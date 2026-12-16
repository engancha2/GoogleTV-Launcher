package com.mappscreen.tvlauncher.util

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import com.mappscreen.tvlauncher.R

object Dialogs {
    fun list(a: Activity, title: CharSequence?, items: List<Pair<String, () -> Unit>>): AlertDialog =
        AlertDialog.Builder(a)
            .setTitle(title)
            .setItems(items.map { it.first }.toTypedArray()) { d, which ->
                d.dismiss()
                items[which].second()
            }
            .show()

    fun message(a: Activity, title: CharSequence?, message: CharSequence): AlertDialog =
        AlertDialog.Builder(a)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .show()

    fun confirm(a: Activity, message: CharSequence, onYes: () -> Unit): AlertDialog =
        AlertDialog.Builder(a)
            .setMessage(message)
            .setPositiveButton(R.string.yes) { _, _ -> onYes() }
            .setNegativeButton(R.string.no, null)
            .show()

    /** Text input. [url] picks a URL keyboard; [multiLine] allows several lines (notes). */
    fun input(
        a: Activity,
        title: CharSequence,
        initial: String,
        hint: String,
        url: Boolean = true,
        multiLine: Boolean = false,
        onOk: (String) -> Unit,
    ): AlertDialog {
        val edit = EditText(a).apply {
            setText(initial)
            setSelection(text.length)
            this.hint = hint
            inputType = when {
                multiLine -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                url -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            if (multiLine) {
                minLines = 2
                maxLines = 5
            } else {
                imeOptions = EditorInfo.IME_ACTION_DONE
                isSingleLine = true
            }
        }
        val box = FrameLayout(a).apply {
            val p = (a.resources.displayMetrics.density * 20).toInt()
            setPadding(p, p / 2, p, 0)
            addView(edit)
        }
        return AlertDialog.Builder(a)
            .setTitle(title)
            .setView(box)
            .setPositiveButton(R.string.ok) { _, _ -> onOk(edit.text.toString().trim()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun toast(a: android.content.Context, text: CharSequence) {
        Toast.makeText(a, text, Toast.LENGTH_LONG).show()
    }
}
