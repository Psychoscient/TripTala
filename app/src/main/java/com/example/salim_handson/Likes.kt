package com.example.salim_handson

import android.content.Context
import android.widget.TextView
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

object Likes {
    class Change(val liked: Boolean, val count: Int, val task: Task<Boolean>)

    private val pending = mutableMapOf<String, Change>()

    fun running(postId: String): Change? = pending[postId]

    fun toggle(context: Context, postId: String, liked: Boolean, count: Int) {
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
        val expected = (count + if (liked) -1 else 1).coerceAtLeast(0)
        pending[postId] = Change(!liked, expected, task)
        task
            .addOnFailureListener { e ->
                app.showError(if (liked) "unlike this story" else "like this story", e)
            }
            .addOnCompleteListener { pending.remove(postId) }
    }
}

private class Saved(val liked: Boolean, val count: Int)

fun TextView.showLike(postId: String, liked: Boolean, count: Int) {
    tag = Saved(liked, count)
    val change = Likes.running(postId)
    if (change == null) {
        drawLike(liked, count)
        return
    }
    drawLike(change.liked, change.count)
    change.task.addOnCompleteListener { task ->
        if (!task.isSuccessful || task.result != change.liked) {
            val saved = tag as Saved
            drawLike(saved.liked, saved.count)
        }
    }
}

private fun TextView.drawLike(liked: Boolean, count: Int) {
    text = count.toString()
    val heart = if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart
    setCompoundDrawablesRelativeWithIntrinsicBounds(heart, 0, 0, 0)
    contentDescription = context.getString(
        if (liked) R.string.unlike_action else R.string.like_action,
        resources.getQuantityString(R.plurals.likes_count, count, count)
    )
}
