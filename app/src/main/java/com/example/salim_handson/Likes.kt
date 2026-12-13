package com.example.salim_handson

import android.content.Context
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

object Likes {
    private val pending = mutableMapOf<String, Task<Boolean>>()

    fun running(postId: String): Task<Boolean>? = pending[postId]

    fun toggle(context: Context, postId: String) {
        if (postId in pending) return
        val app = context.applicationContext
        val conn = FirebaseFirestore.getInstance()
        val uid = Session.CURRENT_USER_ID
        val likeId = "${postId}_$uid"
        val like = conn.collection("tbl_likes").document(likeId)
        val post = conn.collection("tbl_posts").document(postId)
        val task = conn.runTransaction { transaction ->
            val adding = !transaction.get(like).exists()
            if (adding) {
                transaction.set(
                    like, mapOf(
                        "like_id" to likeId,
                        "post_id" to postId,
                        "user_id" to uid,
                        "timestamp" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                transaction.delete(like)
            }
            transaction.update(post, "likes_count", FieldValue.increment(if (adding) 1L else -1L))
            adding
        }
        pending[postId] = task
        task
            .addOnFailureListener { e ->
                Toast.makeText(app, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
            .addOnCompleteListener { pending.remove(postId) }
    }
}

fun TextView.showLike(postId: String, liked: Boolean, count: Int) {
    fun ready(value: Boolean) {
        isEnabled = value
        alpha = if (value) 1f else 0.4f
    }
    val running = Likes.running(postId)
    ready(running == null)
    running?.addOnCompleteListener { ready(true) }
    text = count.toString()
    val heart = if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart
    setCompoundDrawablesRelativeWithIntrinsicBounds(heart, 0, 0, 0)
    contentDescription = context.getString(
        if (liked) R.string.unlike_action else R.string.like_action,
        resources.getQuantityString(R.plurals.likes_count, count, count)
    )
}
