package com.example.salim_handson

import android.widget.TextView
import androidx.core.view.isVisible

fun List<TextView>.showPasswordRules(password: String, tried: Boolean): Boolean {
    val rules = listOf(
        R.string.rule_length to (password.length >= 8),
        R.string.rule_number to password.any { it.isDigit() },
        R.string.rule_special to password.any { !it.isLetterOrDigit() && !it.isWhitespace() }
    )
    zip(rules).forEach { (view, check) ->
        val (label, met) = check
        val rule = view.context.getString(label)
        when {
            met -> view.showStatus(rule, R.color.tt_success)
            tried -> view.showStatus(rule, R.color.tt_hibiscus_dark)
            else -> view.showStatus(rule, R.color.tt_text_secondary, R.drawable.ic_dot)
        }
        view.contentDescription = view.context.getString(if (met) R.string.rule_met else R.string.rule_unmet, rule)
    }
    return rules.all { it.second }
}

fun TextView.showPasswordMatch(password: String, confirm: String, tried: Boolean): Boolean {
    val match = confirm.isNotEmpty() && confirm == password
    isVisible = confirm.isNotEmpty() || tried
    when {
        confirm.isEmpty() -> showStatus(context.getString(R.string.password_retype), R.color.tt_hibiscus_dark)
        match -> showStatus(context.getString(R.string.passwords_match), R.color.tt_success)
        else -> showStatus(context.getString(R.string.passwords_differ), R.color.tt_hibiscus_dark)
    }
    return match
}
