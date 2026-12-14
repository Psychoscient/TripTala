package com.example.salim_handson

import android.content.res.ColorStateList
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.util.Locale

object Usernames {
    private val pattern = Regex("^[a-z0-9][a-z0-9_.]{1,18}[a-z0-9_]$")

    fun isValid(name: String) = pattern.matches(name)

    fun problem(name: String): Int? = when {
        name.length < 3 -> R.string.username_too_short
        !name.all { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' } -> R.string.username_bad_character
        name.startsWith("_") || name.startsWith(".") -> R.string.username_bad_start
        name.endsWith(".") -> R.string.username_bad_end
        else -> null
    }
}

fun TextView.showStatus(message: String, color: Int, icon: Int = statusIcon(color)) {
    text = message
    val tint = ContextCompat.getColor(context, color)
    setTextColor(tint)
    compoundDrawableTintList = ColorStateList.valueOf(tint)
    setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
}

private fun statusIcon(color: Int) = when (color) {
    R.color.tt_success -> R.drawable.ic_check
    R.color.tt_hibiscus_dark -> R.drawable.ic_cross
    else -> 0
}

fun TextView.showIfTaken(name: String, onTaken: () -> Unit) {
    FirebaseFirestore.getInstance().collection("tbl_usernames").document(name).get(Source.SERVER)
        .addOnSuccessListener { taken ->
            if (taken.exists()) {
                showStatus(context.getString(R.string.username_taken, name), R.color.tt_hibiscus_dark)
                onTaken()
            }
        }
}

fun EditText.watchUsername(status: TextView, current: String = "", onChange: (Boolean) -> Unit) {
    val conn = FirebaseFirestore.getInstance()
    var pending: Runnable? = null

    doAfterTextChanged { text ->
        val name = text.toString()
        val lower = name.lowercase(Locale.ROOT)
        if (name != lower) {
            text?.replace(0, text.length, lower)
            return@doAfterTextChanged
        }
        pending?.let { removeCallbacks(it) }
        onChange(false)
        if (name.isEmpty()) {
            status.showStatus(context.getString(R.string.username_rules), R.color.tt_text_secondary)
            return@doAfterTextChanged
        }
        if (name == current) {
            status.showStatus(context.getString(R.string.username_current), R.color.tt_text_secondary)
            return@doAfterTextChanged
        }
        val problem = Usernames.problem(name)
        if (problem != null) {
            status.showStatus(context.getString(problem), R.color.tt_hibiscus_dark)
            return@doAfterTextChanged
        }
        status.showStatus(context.getString(R.string.username_checking), R.color.tt_text_secondary)
        val check = Runnable {
            conn.collection("tbl_usernames").document(name).get(Source.SERVER)
                .addOnSuccessListener { taken ->
                    if (this.text.toString() != name) return@addOnSuccessListener
                    if (taken.exists()) {
                        status.showStatus(context.getString(R.string.username_taken, name), R.color.tt_hibiscus_dark)
                    } else {
                        status.showStatus(context.getString(R.string.username_available, name), R.color.tt_success)
                        onChange(true)
                    }
                }
                .addOnFailureListener {
                    if (this.text.toString() != name) return@addOnFailureListener
                    status.showStatus(context.getString(R.string.username_unchecked), R.color.tt_text_secondary)
                    onChange(true)
                }
        }
        pending = check
        postDelayed(check, 400)
    }
}
