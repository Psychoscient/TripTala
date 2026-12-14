package com.example.salim_handson

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot

data class InboxItem(val document: DocumentSnapshot, val isPost: Boolean) {
    val userId get() = document.getString("user_id").orEmpty()
    val postId get() = if (isPost) document.id else document.getString("post_id").orEmpty()
    val parentId get() = document.getString("parent_id").orEmpty()
    val time get() = document.getTimestamp("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?.toDate()?.time ?: 0L
}

class InboxFeed(
    private val onError: (Exception?) -> Unit,
    private val onChange: (items: List<InboxItem>, fromCache: Boolean) -> Unit
) {
    private val conn = FirebaseFirestore.getInstance()
    private val uid = Session.CURRENT_USER_ID
    private val exists = mutableMapOf<DocumentReference, Boolean>()
    private var posts: QuerySnapshot? = null
    private var comments: QuerySnapshot? = null
    private var released = false
    private val listeners = listOf(
        listen("tbl_posts") { posts = it },
        listen("tbl_comments") { comments = it }
    )

    fun release() {
        released = true
        listeners.forEach { it.remove() }
    }

    private fun listen(collection: String, store: (QuerySnapshot) -> Unit) =
        conn.collection(collection).whereArrayContains("mentioned_ids", uid)
            .addSnapshotListener(MetadataChanges.INCLUDE) { found, error ->
                if (found == null) {
                    onError(error)
                    return@addSnapshotListener
                }
                store(found)
                resolve()
            }

    private fun needed(comment: DocumentSnapshot): List<DocumentReference> {
        val post = comment.getString("post_id").orEmpty()
        val parent = comment.getString("parent_id").orEmpty()
        return listOfNotNull(
            post.takeIf { it.isNotEmpty() }?.let { conn.collection("tbl_posts").document(it) },
            parent.takeIf { it.isNotEmpty() }?.let { conn.collection("tbl_comments").document(it) }
        )
    }

    private fun resolve() {
        val found = comments ?: return
        val unknown = found.flatMap { needed(it) }.distinct().filterNot { it in exists }
        if (unknown.isEmpty()) {
            deliver()
            return
        }
        val lookups = unknown.map { it.get() }
        Tasks.whenAllComplete(lookups).addOnCompleteListener {
            unknown.zip(lookups).forEach { (reference, lookup) ->
                if (lookup.isSuccessful) exists[reference] = lookup.result.exists()
            }
            deliver()
        }
    }

    private fun deliver() {
        if (released) return
        val foundPosts = posts ?: return
        val foundComments = comments ?: return
        val items = foundPosts.map { InboxItem(it, true) } +
            foundComments.filter { comment -> needed(comment).all { exists[it] == true } }
                .map { InboxItem(it, false) }
        onChange(
            items.filter { it.userId != uid }.sortedByDescending { it.time },
            foundPosts.metadata.isFromCache || foundComments.metadata.isFromCache
        )
    }
}
