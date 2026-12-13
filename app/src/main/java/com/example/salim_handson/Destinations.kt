package com.example.salim_handson

import android.content.Context

data class Destination(val place: String, val province: String, val island: String) {
    val ink: Int
        get() = when (island) {
            "Luzon" -> R.color.tt_ink_luzon
            "Visayas" -> R.color.tt_ink_visayas
            else -> R.color.tt_ink_mindanao
        }
}

fun Context.destinations() = resources.getStringArray(R.array.destinations).map {
    val (place, province, island) = it.split("|")
    Destination(place, province, island)
}
