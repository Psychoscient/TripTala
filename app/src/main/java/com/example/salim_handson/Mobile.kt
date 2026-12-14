package com.example.salim_handson

import android.widget.EditText
import androidx.core.widget.doAfterTextChanged

fun isMobile(digits: String) = digits.length == 10 && digits.startsWith("9")

fun groupDigits(digits: String) =
    listOf(digits.take(3), digits.drop(3).take(3), digits.drop(6))
        .filter { it.isNotEmpty() }
        .joinToString(" ")

fun EditText.groupMobileDigits() {
    doAfterTextChanged { text ->
        if (text == null) return@doAfterTextChanged
        val typed = text.toString()
        val all = typed.filter { it.isDigit() }
        var skipped = 0
        while (all.startsWith("63", skipped) || all.startsWith("0", skipped)) {
            skipped += if (all[skipped] == '0') 1 else 2
        }
        val digits = all.drop(skipped).take(10)
        val grouped = groupDigits(digits)
        if (grouped == typed) return@doAfterTextChanged
        val before = (typed.take(selectionStart.coerceAtLeast(0)).count { it.isDigit() } - skipped)
            .coerceIn(0, digits.length)
        text.replace(0, text.length, grouped)
        var cursor = 0
        var passed = 0
        while (passed < before) {
            if (grouped[cursor].isDigit()) passed++
            cursor++
        }
        setSelection(cursor.coerceAtMost(length()))
    }
}
