package com.example.salim_handson

import android.content.res.ColorStateList
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Locale

private val tones = intArrayOf(R.color.tt_sun, R.color.tt_avatar_rose, R.color.tt_avatar_aqua, R.color.tt_avatar_sky)

fun TextView.showAvatar(name: String, userId: String) {
    text = name.split(" ", ".", "_")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.substring(0, it.offsetByCodePoints(0, 1)) }
        .uppercase(Locale.ROOT)
    val tone = tones[Math.floorMod(userId.hashCode(), tones.size)]
    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, tone))
}
