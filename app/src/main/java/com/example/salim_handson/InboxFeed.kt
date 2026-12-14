package com.example.salim_handson

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot

data class InboxItem(val document: DocumentSnapshot, val isPost: Boolean, val others: Int? = null) {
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
    private var myPosts: QuerySnapshot? = null
    private val storyListeners = mutableMapOf<String, ListenerRegistration>()
    private val storyComments = mutableMapOf<String, QuerySnapshot>()
    private var released = false
    private val listeners = listOf(
        listen(mentioning("tbl_posts")) { posts = it },
        listen(mentioning("tbl_comments")) { comments = it },
        listen(conn.collection("tbl_posts").whereEqualTo("user_id", uid)) {
            myPosts = it
            watchStories(it)
        }
    )

    fun release() {
        released = true
        (listeners + storyListeners.values).forEach { it.remove() }
    }

    private fun mentioning(collection: String) = conn.collection(collection).whereArrayContains("mentioned_ids", uid)

    private fun listen(query: Query, store: (QuerySnapshot) -> Unit) =
        query.addSnapshotListener(MetadataChanges.INCLUDE) { found, error ->
            if (found == null) {
                onError(error)
                return@addSnapshotListener
            }
            store(found)
            resolve()
        }

    private fun watchStories(found: QuerySnapshot) {
        val ids = found.filter { (it.getLong("comments_count") ?: 0L) > 0L }.map { it.id }.toSet()
        (storyListeners.keys - ids).forEach {
            storyListeners.remove(it)?.remove()
            storyComments.remove(it)
        }
        (ids - storyListeners.keys).forEach { id ->
            storyListeners[id] = listen(conn.collection("tbl_comments").whereEqualTo("post_id", id)) {
                storyComments[id] = it
            }
        }
    }

    private fun storyItem(found: QuerySnapshot): InboxItem? {
        val plain = found.map { InboxItem(it, false) }
            .filter { it.userId != uid && it.parentId.isEmpty() && uid !in it.document.mentionedIds() }
        val latest = plain.maxByOrNull { it.time } ?: return null
        return latest.copy(others = plain.map { it.userId }.distinct().size - 1)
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
        val mine = myPosts ?: return
        if (!storyComments.keys.containsAll(storyListeners.keys)) return
        val items = foundPosts.map { InboxItem(it, true) } +
            foundComments.filter { comment -> needed(comment).all { exists[it] == true } }
                .map { InboxItem(it, false) } +
            storyComments.values.mapNotNull { storyItem(it) }
        val snapshots = listOf(foundPosts, foundComments, mine) + storyComments.values
        onChange(
            items.filter { it.userId != uid }.sortedByDescending { it.time },
            snapshots.any { it.metadata.isFromCache }
        )
    }
}
