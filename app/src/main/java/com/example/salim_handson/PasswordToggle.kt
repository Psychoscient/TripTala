package com.example.salim_handson

import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.EditText
import android.widget.ImageButton

fun ImageButton.togglePassword(
    field: EditText,
    showLabel: Int = R.string.show_password,
    hideLabel: Int = R.string.hide_password
) {
    setOnClickListener {
        val reveal = field.transformationMethod is PasswordTransformationMethod
        val start = field.selectionStart
        val end = field.selectionEnd
        field.transformationMethod =
            if (reveal) HideReturnsTransformationMethod.getInstance() else PasswordTransformationMethod.getInstance()
        if (start >= 0) field.setSelection(start, end)
        setImageResource(if (reveal) R.drawable.ic_eye_off else R.drawable.ic_eye)
        contentDescription = context.getString(if (reveal) hideLabel else showLabel)
    }
}
