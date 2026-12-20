package com.example.salim_handson

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomViewTarget
import com.bumptech.glide.request.transition.Transition
import com.google.firebase.firestore.DocumentSnapshot
import java.util.Locale

private val tones = intArrayOf(R.color.tt_sun, R.color.tt_avatar_rose, R.color.tt_avatar_aqua, R.color.tt_avatar_sky)
private val photos = mutableMapOf<String, String>()

fun DocumentSnapshot.rememberPhoto() {
    val userId = getString("user_id").orEmpty()
    if (userId.isNotEmpty()) photos[userId] = getString("profile_picture").orEmpty()
}

fun rememberPhoto(userId: String, url: String) {
    photos[userId] = url
}

private class PhotoTarget(view: TextView) : CustomViewTarget<TextView, Drawable>(view) {
    override fun onLoadFailed(errorDrawable: Drawable?) = Unit

    override fun onResourceCleared(placeholder: Drawable?) = Unit

    override fun onResourceReady(resource: Drawable, transition: Transition<in Drawable>?) {
        view.text = ""
        view.backgroundTintList = null
        view.background = resource
    }
}

fun TextView.showAvatar(name: String, userId: String) {
    text = name.split(" ", ".", "_")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.substring(0, it.offsetByCodePoints(0, 1)) }
        .uppercase(Locale.ROOT)
    setBackgroundResource(R.drawable.bg_avatar)
    val tone = tones[Math.floorMod(userId.hashCode(), tones.size)]
    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, tone))
    val requests = Glide.with(context.applicationContext)
    val photo = photos[userId].orEmpty()
    if (photo.isEmpty()) {
        requests.clear(PhotoTarget(this))
    } else {
        requests.load(photo).circleCrop().into(PhotoTarget(this))
    }
}
