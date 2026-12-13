package com.example.salim_handson

import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QueryDocumentSnapshot
import kotlin.math.roundToInt

class PostDetails : AppCompatActivity() {
    private val conn = FirebaseFirestore.getInstance()
    private var postListener: ListenerRegistration? = null
    private var likeListener: ListenerRegistration? = null
    private var commentsListener: ListenerRegistration? = null
    private val authors = mutableMapOf<String, Author>()
    private val openThreads = mutableSetOf<String>()
    private var comments = emptyList<QueryDocumentSnapshot>()
    private var replyTo: ReplyTarget? = null
    private var sentId: String? = null
    private var liked = false
    private var likes = 0
    private var authorId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_post_details)
        val composer = findViewById<View>(R.id.composerLayoutAJS)
        val space = (10 * resources.displayMetrics.density).roundToInt()
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            composer.updatePadding(bottom = maxOf(systemBars.bottom, ime.bottom) + space)
            insets
        }
        findViewById<ImageButton>(R.id.btnBackAJS).setOnClickListener { finish() }

        val postId = intent.getStringExtra(EXTRA_POST_ID)
        if (postId.isNullOrEmpty()) {
            finish()
            return
        }

        val card = findViewById<View>(R.id.cardPostAJS)
        val txtStatus = findViewById<TextView>(R.id.txtStoryStatusAJS)
        val txtLikes = findViewById<TextView>(R.id.txtLikesAJS)
        val discussion = findViewById<View>(R.id.discussionLayoutAJS)
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val btnSend = findViewById<ImageButton>(R.id.btnSendAJS)

        savedInstanceState?.getStringArrayList(STATE_OPEN)?.let { openThreads.addAll(it) }
        savedInstanceState?.getString(STATE_REPLY_PARENT)?.let {
            replyTo = ReplyTarget(
                it,
                savedInstanceState.getString(STATE_REPLY_NAME).orEmpty(),
                savedInstanceState.getString(STATE_REPLY_PREFILL).orEmpty()
            )
        }
        showReplying()

        fun status(message: Int) {
            card.visibility = View.GONE
            discussion.visibility = View.GONE
            composer.visibility = View.GONE
            txtStatus.setText(message)
            txtStatus.visibility = View.VISIBLE
        }

        postListener = conn.collection("tbl_posts").document(postId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { post, error ->
                if (post == null) {
                    status(R.string.story_failed)
                    Toast.makeText(this, "Failed: ${error?.message}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                if (!post.exists()) {
                    status(if (post.metadata.isFromCache) R.string.feed_offline else R.string.story_missing)
                    return@addSnapshotListener
                }
                showStory(post)
                txtStatus.visibility = View.GONE
                card.visibility = View.VISIBLE
                discussion.visibility = View.VISIBLE
                composer.visibility = View.VISIBLE
            }

        likeListener = conn.collection("tbl_likes").document("${postId}_${Session.CURRENT_USER_ID}")
            .addSnapshotListener { like, error ->
                if (like == null) {
                    Toast.makeText(this, "Failed: ${error?.message}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                liked = like.exists()
                txtLikes.showLike(postId, liked, likes)
            }

        showMe()

        commentsListener = conn.collection("tbl_comments").whereEqualTo("post_id", postId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { found, error ->
                val txtCommentsStatus = findViewById<TextView>(R.id.txtCommentsStatusAJS)
                if (found == null) {
                    txtCommentsStatus.setText(R.string.comments_failed)
                    txtCommentsStatus.visibility = View.VISIBLE
                    Toast.makeText(this, "Failed: ${error?.message}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                if (found.size() != comments.size || found.documentChanges.isNotEmpty()) {
                    comments = found.toList()
                    showComments()
                }
                val count = found.size()
                findViewById<TextView>(R.id.txtCommentsTitleAJS).text =
                    resources.getQuantityString(R.plurals.comments_count, count, count)
                txtCommentsStatus.setText(
                    if (found.metadata.isFromCache) R.string.feed_offline else R.string.comments_empty
                )
                txtCommentsStatus.visibility = if (found.isEmpty) View.VISIBLE else View.GONE
            }

        txtLikes.setOnClickListener {
            Likes.toggle(this, postId)
            txtLikes.showLike(postId, liked, likes)
        }

        btnSend.isEnabled = canSend(edtComment.text)
        edtComment.doAfterTextChanged { btnSend.isEnabled = canSend(it) }
        btnSend.setOnClickListener { sendComment(postId, edtComment) }

        findViewById<Button>(R.id.btnCancelReplyAJS).setOnClickListener {
            val typed = edtComment.text.toString().removePrefix(replyTo?.prefill.orEmpty())
            replyTo = null
            showReplying()
            edtComment.setText(typed)
            edtComment.setSelection(edtComment.length())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_OPEN, ArrayList(openThreads))
        replyTo?.let {
            outState.putString(STATE_REPLY_PARENT, it.parentId)
            outState.putString(STATE_REPLY_NAME, it.name)
            outState.putString(STATE_REPLY_PREFILL, it.prefill)
        }
    }

    override fun onDestroy() {
        postListener?.remove()
        likeListener?.remove()
        commentsListener?.remove()
        super.onDestroy()
    }

    private fun showStory(post: DocumentSnapshot) {
        val txtPlace = findViewById<TextView>(R.id.txtPlaceAJS)
        val txtProvince = findViewById<TextView>(R.id.txtProvinceAJS)
        val txtComments = findViewById<TextView>(R.id.txtCommentsAJS)

        val place = post.getString("destination").orEmpty()
        val destination = destinations().find { it.place == place }
        val ink = ContextCompat.getColor(this, destination?.ink ?: R.color.tt_text_primary)
        txtPlace.text = place
        txtPlace.setTextColor(ink)
        txtProvince.text = destination?.let { getString(R.string.place_sub, it.province, it.island) }.orEmpty()
        txtProvince.setTextColor(ink)
        findViewById<TextView>(R.id.txtContentAJS).text = post.getString("content").orEmpty()
        findViewById<TextView>(R.id.txtDateAJS).text = timeAgo(post)

        likes = post.getLong("likes_count")?.toInt() ?: 0
        findViewById<TextView>(R.id.txtLikesAJS).showLike(post.id, liked, likes)
        val comments = post.getLong("comments_count")?.toInt() ?: 0
        txtComments.text = comments.toString()
        txtComments.contentDescription = resources.getQuantityString(R.plurals.comments_count, comments, comments)

        showAuthor(post.getString("user_id").orEmpty())
    }

    private fun showAuthor(userId: String) {
        if (userId == authorId) return
        authorId = userId
        val txtUsername = findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        conn.collection("tbl_users").whereEqualTo("user_id", userId).get()
            .addOnSuccessListener { found ->
                if (found.isEmpty && found.metadata.isFromCache) authorId = null
                val name = found.documents.firstOrNull()?.getString("name")?.takeIf { it.isNotBlank() } ?: "User"
                txtUsername.text = name
                txtInitials.showAvatar(name, userId)
            }
            .addOnFailureListener { authorId = null }
    }

    private fun showMe() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val txtMyInitials = findViewById<TextView>(R.id.txtMyInitialsAJS)
        val fallback = user.displayName?.takeIf { it.isNotBlank() } ?: "User"
        txtMyInitials.showAvatar(fallback, user.uid)
        conn.collection("tbl_users").document(user.uid).get()
            .addOnSuccessListener { profile ->
                val name = profile.getString("name")?.takeIf { it.isNotBlank() } ?: fallback
                txtMyInitials.showAvatar(name, user.uid)
            }
    }

    private fun showComments() {
        val commentsLayout = findViewById<LinearLayout>(R.id.commentsLayoutAJS)
        val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val sorted = comments.sortedBy { it.getTimestamp("timestamp", estimate) }
        val topIds = sorted.filter { it.getString("parent_id").isNullOrEmpty() }.map { it.id }.toSet()
        val (replies, tops) = sorted.partition { it.getString("parent_id") in topIds }
        val byParent = replies.groupBy { it.getString("parent_id") }

        commentsLayout.removeAllViews()
        tops.forEach { top ->
            val thread = ThreadLayout(this)
            thread.addView(commentView(thread, top, top.id, false))
            val all = byParent[top.id].orEmpty()
            val shown = if (top.id in openThreads || all.size < 2) all else all.take(1)
            shown.forEach { thread.addView(commentView(thread, it, top.id, true)) }
            val more = all.size - shown.size
            if (more > 0) {
                val btnMore = layoutInflater.inflate(R.layout.item_more_replies, thread, false) as Button
                btnMore.text = resources.getQuantityString(R.plurals.view_more_replies, more, more)
                btnMore.setOnClickListener {
                    openThreads.add(top.id)
                    showComments()
                }
                thread.addView(btnMore)
            }
            commentsLayout.addView(thread)
        }

        sentId?.let { id ->
            val sent = commentsLayout.findViewWithTag<View>(id) ?: return@let
            sentId = null
            sent.post { sent.requestRectangleOnScreen(Rect(0, 0, sent.width, sent.height)) }
        }
    }

    private fun commentView(thread: ViewGroup, comment: QueryDocumentSnapshot, threadId: String, isReply: Boolean): View {
        val item = layoutInflater.inflate(R.layout.item_comment, thread, false)
        val txtUsername = item.findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = item.findViewById<TextView>(R.id.txtInitialsAJS)
        item.tag = comment.id
        item.findViewById<TextView>(R.id.txtContentAJS).text = comment.getString("content").orEmpty()
        item.findViewById<TextView>(R.id.txtDateAJS).text = timeAgo(comment)

        if (isReply) {
            val density = resources.displayMetrics.density
            item.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = (46 * density).roundToInt() }
            item.updatePaddingRelative(top = (4 * density).roundToInt())
            txtInitials.updateLayoutParams {
                width = (28 * density).roundToInt()
                height = (28 * density).roundToInt()
            }
        }

        val userId = comment.getString("user_id").orEmpty()
        fun showName(name: String) {
            txtUsername.text = name
            txtInitials.showAvatar(name, userId)
        }

        val known = authors[userId]
        if (known != null) {
            showName(known.name)
        } else {
            conn.collection("tbl_users").whereEqualTo("user_id", userId).get()
                .addOnSuccessListener { found ->
                    val profile = found.documents.firstOrNull()
                    val name = profile?.getString("name")?.takeIf { it.isNotBlank() }
                    if (name != null) authors[userId] = Author(name, profile.getString("username").orEmpty())
                    showName(name ?: "User")
                }
        }

        item.findViewById<Button>(R.id.btnReplyAJS).setOnClickListener {
            startReply(threadId, userId, txtUsername.text.toString().ifEmpty { "User" })
        }
        return item
    }

    private fun startReply(parentId: String, userId: String, name: String) {
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val username = authors[userId]?.username.orEmpty()
        val prefill = if (userId == Session.CURRENT_USER_ID || username.isEmpty()) "" else "@$username "
        val typed = edtComment.text.toString().removePrefix(replyTo?.prefill.orEmpty())
        replyTo = ReplyTarget(parentId, name, prefill)
        showReplying()
        edtComment.setText(prefill + typed)
        edtComment.setSelection(edtComment.length())
        edtComment.requestFocus()
        WindowCompat.getInsetsController(window, edtComment).show(WindowInsetsCompat.Type.ime())
    }

    private fun showReplying() {
        val replyBar = findViewById<View>(R.id.replyBarLayoutAJS)
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val target = replyTo
        edtComment.setHint(if (target == null) R.string.write_comment else R.string.write_reply)
        replyBar.visibility = if (target == null) View.GONE else View.VISIBLE
        if (target == null) return
        val line = getString(R.string.replying_to, target.name)
        val start = line.indexOf(target.name)
        findViewById<TextView>(R.id.txtReplyingAJS).text = SpannableString(line).apply {
            setSpan(StyleSpan(Typeface.BOLD), start, start + target.name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun canSend(text: CharSequence?): Boolean {
        val draft = text?.toString().orEmpty().trim()
        return draft.isNotEmpty() && draft != replyTo?.prefill?.trim()
    }

    private fun sendComment(postId: String, edtComment: EditText) {
        if (!canSend(edtComment.text)) return
        val content = edtComment.text.toString().trim()
        val target = replyTo
        val ref = conn.collection("tbl_comments").document()
        val batch = conn.batch()
        batch.set(
            ref, mapOf(
                "comment_id" to ref.id,
                "post_id" to postId,
                "user_id" to Session.CURRENT_USER_ID,
                "content" to content,
                "timestamp" to FieldValue.serverTimestamp(),
                "parent_id" to target?.parentId.orEmpty(),
                "mentions" to emptyMap<String, String>(),
                "mentioned_ids" to emptyList<String>()
            )
        )
        batch.update(
            conn.collection("tbl_posts").document(postId),
            "comments_count", FieldValue.increment(1)
        )
        val app = applicationContext
        sentId = ref.id
        target?.let { openThreads.add(it.parentId) }
        replyTo = null
        showReplying()
        edtComment.text.clear()
        batch.commit().addOnFailureListener { e ->
            Toast.makeText(app, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
            if (edtComment.text.isEmpty()) {
                replyTo = target
                showReplying()
                edtComment.setText(content)
            }
        }
    }

    private data class Author(val name: String, val username: String)

    private data class ReplyTarget(val parentId: String, val name: String, val prefill: String)

    companion object {
        const val EXTRA_POST_ID = "post_id"
        private const val STATE_OPEN = "open_threads"
        private const val STATE_REPLY_PARENT = "reply_parent"
        private const val STATE_REPLY_NAME = "reply_name"
        private const val STATE_REPLY_PREFILL = "reply_prefill"
    }
}
