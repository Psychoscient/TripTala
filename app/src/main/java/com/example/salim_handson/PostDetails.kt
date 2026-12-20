package com.example.salim_handson

import android.content.Intent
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
import android.util.TypedValue
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.doAfterTextChanged
import com.bumptech.glide.Glide
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QueryDocumentSnapshot
import com.google.firebase.firestore.Source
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
    private var editing: EditTarget? = null
    private var story: DocumentSnapshot? = null
    private var deletingStory = false
    private val deleting = mutableSetOf<String>()
    private var sentId: String? = null
    private var targetId: String? = null
    private var liked = false
    private var likes = 0
    private var authorId: String? = null
    private lateinit var mentions: Mentions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_post_details)
        if (!requireUser()) return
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
        mentions = Mentions(edtComment, findViewById(R.id.mentionsLayoutAJS))

        savedInstanceState?.getStringArrayList(STATE_OPEN)?.let { openThreads.addAll(it) }
        savedInstanceState?.getString(STATE_REPLY_PARENT)?.let {
            replyTo = ReplyTarget(
                it,
                savedInstanceState.getString(STATE_REPLY_NAME).orEmpty(),
                savedInstanceState.getString(STATE_REPLY_PREFILL).orEmpty(),
                savedInstanceState.getString(STATE_REPLY_USER).orEmpty()
            )
        }
        savedInstanceState?.getString(STATE_EDIT_ID)?.let {
            editing = EditTarget(
                it,
                savedInstanceState.getString(STATE_EDIT_ORIGINAL).orEmpty(),
                savedInstanceState.getString(STATE_EDIT_DRAFT).orEmpty(),
                replyTo
            )
            replyTo = null
        }
        showReplying()
        if (savedInstanceState == null) {
            intent.getStringExtra(EXTRA_THREAD_ID)?.let { openThreads.add(it) }
            targetId = intent.getStringExtra(EXTRA_COMMENT_ID)
        }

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
                    showError("load this story", error)
                    return@addSnapshotListener
                }
                if (!post.exists()) {
                    if (deletingStory) return@addSnapshotListener
                    status(if (post.metadata.isFromCache) R.string.feed_offline else R.string.story_missing)
                    return@addSnapshotListener
                }
                story = post
                showStory(post)
                txtStatus.visibility = View.GONE
                card.visibility = View.VISIBLE
                discussion.visibility = View.VISIBLE
                composer.visibility = View.VISIBLE
            }

        likeListener = conn.collection("tbl_likes").document("${postId}_${Session.CURRENT_USER_ID}")
            .addSnapshotListener { like, error ->
                if (like == null) {
                    showError("load your like", error)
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
                    showError("load comments", error)
                    return@addSnapshotListener
                }
                if (found.size() != comments.size || found.documentChanges.isNotEmpty()) {
                    comments = found.toList()
                    showComments()
                }
                val shown = attached()
                if (!found.metadata.isFromCache) {
                    val ids = shown.map { it.id }.toSet()
                    editing?.let { if (it.reply != null && it.reply.parentId !in ids) editing = it.copy(reply = null) }
                    editing?.let { if (it.commentId !in ids) stopEditing() }
                    replyTo?.let { if (it.parentId !in ids) cancelReply() }
                }
                val count = shown.size
                findViewById<TextView>(R.id.txtCommentsTitleAJS).text =
                    resources.getQuantityString(R.plurals.comments_count, count, count)
                txtCommentsStatus.setText(
                    if (found.metadata.isFromCache) R.string.feed_offline else R.string.comments_empty
                )
                txtCommentsStatus.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
                if (!found.metadata.isFromCache) showTarget()
            }

        txtLikes.setOnClickListener {
            Likes.toggle(this, postId, liked, likes)
            txtLikes.showLike(postId, liked, likes)
        }

        btnSend.isEnabled = canSend(edtComment.text)
        edtComment.doAfterTextChanged { btnSend.isEnabled = canSend(it) }
        btnSend.setOnClickListener { sendComment(postId, edtComment) }

        findViewById<Button>(R.id.btnCancelReplyAJS).setOnClickListener {
            if (editing != null) stopEditing() else cancelReply()
        }

        storyMenus().forEach { menu -> menu.setOnClickListener { showStoryMenu(it) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_OPEN, ArrayList(openThreads))
        (replyTo ?: editing?.reply)?.let {
            outState.putString(STATE_REPLY_PARENT, it.parentId)
            outState.putString(STATE_REPLY_NAME, it.name)
            outState.putString(STATE_REPLY_PREFILL, it.prefill)
            outState.putString(STATE_REPLY_USER, it.userId)
        }
        editing?.let {
            outState.putString(STATE_EDIT_ID, it.commentId)
            outState.putString(STATE_EDIT_ORIGINAL, it.original)
            outState.putString(STATE_EDIT_DRAFT, it.draft)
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
        findViewById<TextView>(R.id.txtContentAJS).showMentions(post)
        val txtContent = findViewById<TextView>(R.id.txtContentAJS)
        txtContent.visibility = if (post.getString("content").isNullOrBlank()) View.GONE else View.VISIBLE
        val photo = post.getString("image_url")?.takeIf { it.isNotEmpty() }
        showPostcard(post, photo, destination, ink)
        findViewById<TextView>(R.id.txtDateAJS).text = dateLine(post)
        val mine = post.getString("user_id") == Session.CURRENT_USER_ID
        findViewById<ImageButton>(R.id.btnPostMenuAJS).visibility =
            if (mine && photo == null) View.VISIBLE else View.GONE
        findViewById<ImageButton>(R.id.btnPostMenuPhotoAJS).visibility =
            if (mine && photo != null) View.VISIBLE else View.GONE

        likes = post.getLong("likes_count")?.toInt() ?: 0
        findViewById<TextView>(R.id.txtLikesAJS).showLike(post.id, liked, likes)
        val comments = post.getLong("comments_count")?.toInt() ?: 0
        txtComments.text = comments.toString()
        txtComments.contentDescription = resources.getQuantityString(R.plurals.comments_count, comments, comments)

        showAuthor(post.getString("user_id").orEmpty())
    }

    private fun storyMenus() = listOf<ImageButton>(
        findViewById(R.id.btnPostMenuAJS),
        findViewById(R.id.btnPostMenuPhotoAJS)
    )

    private fun showPostcard(post: DocumentSnapshot, photo: String?, destination: Destination?, ink: Int) {
        val card = findViewById<PassLayout>(R.id.cardPostAJS)
        val density = resources.displayMetrics.density
        val postcard = photo != null
        card.postcard = postcard
        findViewById<View>(R.id.viewAirmailAJS).visibility = if (postcard) View.VISIBLE else View.GONE
        findViewById<View>(R.id.photoLayoutAJS).visibility = if (postcard) View.VISIBLE else View.GONE
        findViewById<View>(R.id.headerLayoutAJS).visibility = if (postcard) View.GONE else View.VISIBLE
        findViewById<View>(R.id.viewTearAJS).visibility = if (postcard) View.GONE else View.VISIBLE
        val side = ((if (postcard) 16 else 20) * density).roundToInt()
        findViewById<View>(R.id.cardBodyAJS).updatePaddingRelative(
            start = side, end = side, bottom = ((if (postcard) 4 else 11) * density).roundToInt()
        )
        findViewById<TextView>(R.id.txtContentAJS).setTextSize(TypedValue.COMPLEX_UNIT_SP, if (postcard) 18f else 20f)
        if (photo == null) return
        Glide.with(this).load(photo).centerCrop().into(findViewById<ImageView>(R.id.imgPostAJS))
        val txtPlace = findViewById<TextView>(R.id.txtStampPlaceAJS)
        val txtProvince = findViewById<TextView>(R.id.txtStampProvinceAJS)
        val txtDate = findViewById<TextView>(R.id.txtStampDateAJS)
        txtPlace.text = post.getString("destination").orEmpty()
        txtProvince.text = destination?.province.orEmpty()
        txtDate.text = post.getTimestamp("timestamp")?.toDate()?.let { stampDate(it) }.orEmpty()
        listOf(txtPlace, txtProvince, txtDate).forEach { it.setTextColor(ink) }
        findViewById<View>(R.id.stampLayoutAJS).inkOutline(2.5f, ink)
        findViewById<View>(R.id.stampInnerLayoutAJS).inkOutline(1f, ink)
    }

    private fun showAuthor(userId: String) {
        if (userId == authorId) return
        authorId = userId
        listOf<View>(findViewById(R.id.authorLayoutAJS), findViewById(R.id.txtInitialsAJS)).forEach {
            it.setOnClickListener { Profile.open(this, userId) }
        }
        val txtUsername = findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        conn.collection("tbl_users").whereEqualTo("user_id", userId).get()
            .addOnSuccessListener { found ->
                if (found.isEmpty && found.metadata.isFromCache) authorId = null
                found.documents.firstOrNull()?.rememberPhoto()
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
                profile.rememberPhoto()
                val name = profile.getString("name")?.takeIf { it.isNotBlank() } ?: fallback
                txtMyInitials.showAvatar(name, user.uid)
            }
    }

    private fun showStoryMenu(anchor: View) {
        val post = story ?: return
        PopupMenu(this, anchor).apply {
            menu.add(R.string.edit).setOnMenuItemClickListener {
                startActivity(
                    Intent(this@PostDetails, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_POST_ID, post.id)
                )
                true
            }
            menu.add(R.string.delete).setOnMenuItemClickListener {
                confirmDelete(R.string.delete_story_title, R.string.delete_story_note) { deleteStory(post) }
                true
            }
            show()
        }
    }

    private fun confirmDelete(title: Int, message: Int?, action: () -> Unit) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setPositiveButton(R.string.delete) { _, _ -> action() }
            .setNegativeButton(R.string.cancel, null)
        message?.let { dialog.setMessage(it) }
        dialog.show()
    }

    private fun deleteStory(post: DocumentSnapshot) {
        val menus = storyMenus()
        val app = applicationContext
        val uid = Session.CURRENT_USER_ID
        val place = post.getString("destination").orEmpty()
        deletingStory = true
        menus.forEach { it.isEnabled = false }

        fun failed(e: Exception) {
            deletingStory = false
            menus.forEach { it.isEnabled = true }
            app.showError("delete your story", e)
        }

        val thread = conn.collection("tbl_comments").whereEqualTo("post_id", post.id).get(Source.SERVER)
        val likes = conn.collection("tbl_likes").whereEqualTo("post_id", post.id).get(Source.SERVER)
        val samePlace = conn.collection("tbl_posts")
            .whereEqualTo("user_id", uid)
            .whereEqualTo("destination", place)
            .limit(2)
            .get(Source.SERVER)

        Tasks.whenAll(thread, likes, samePlace)
            .addOnSuccessListener {
                val batch = conn.batch().delete(post.reference)
                if (samePlace.result.none { it.id != post.id }) {
                    batch.update(
                        conn.collection("tbl_users").document(uid),
                        "travel_history", FieldValue.arrayRemove(place)
                    )
                }
                batch.commit()
                    .addOnSuccessListener {
                        deleteAll((thread.result.documents + likes.result.documents).map { it.reference })
                        finish()
                    }
                    .addOnFailureListener(::failed)
            }
            .addOnFailureListener { e ->
                failed(listOf(thread, likes, samePlace).firstNotNullOfOrNull { it.exception } ?: e)
            }
    }

    private fun deleteComment(comment: QueryDocumentSnapshot) {
        if (!deleting.add(comment.id)) return
        val app = applicationContext
        val post = conn.collection("tbl_posts").document(comment.getString("post_id").orEmpty())

        fun failed(e: Exception) {
            deleting.remove(comment.id)
            app.showError("delete your comment", e)
        }

        fun remove(count: Int): Task<Void> {
            if (editing?.commentId == comment.id) stopEditing()
            return conn.batch()
                .delete(comment.reference)
                .update(post, "comments_count", FieldValue.increment(-count.toLong()))
                .commit()
        }

        if (!comment.getString("parent_id").isNullOrEmpty()) {
            remove(1).addOnFailureListener(::failed)
            return
        }
        conn.collection("tbl_comments").whereEqualTo("parent_id", comment.id).get(Source.SERVER)
            .addOnSuccessListener { replies ->
                remove(1 + replies.size())
                    .addOnSuccessListener { deleteAll(replies.map { it.reference }) }
                    .addOnFailureListener(::failed)
            }
            .addOnFailureListener(::failed)
    }

    private fun deleteAll(references: List<DocumentReference>) {
        val app = applicationContext
        references.chunked(DELETE_BATCH).forEach { chunk ->
            val batch = conn.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().addOnFailureListener {
                chunk.forEach { reference ->
                    reference.delete().addOnFailureListener { e ->
                        val gone = (e as? FirebaseFirestoreException)?.code ==
                            FirebaseFirestoreException.Code.PERMISSION_DENIED
                        if (!gone) app.showError("finish deleting", e)
                    }
                }
            }
        }
    }

    private fun attached(): List<QueryDocumentSnapshot> {
        val topIds = comments.filter { it.getString("parent_id").isNullOrEmpty() }.map { it.id }.toSet()
        return comments.filter { it.getString("parent_id").isNullOrEmpty() || it.getString("parent_id") in topIds }
    }

    private fun showComments() {
        val commentsLayout = findViewById<LinearLayout>(R.id.commentsLayoutAJS)
        val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val sorted = attached().sortedBy { it.getTimestamp("timestamp", estimate) }
        val (tops, replies) = sorted.partition { it.getString("parent_id").isNullOrEmpty() }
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

    private fun showTarget() {
        val id = targetId ?: return
        targetId = null
        val target = findViewById<LinearLayout>(R.id.commentsLayoutAJS).findViewWithTag<View>(id) ?: return
        target.doOnLayout {
            target.post { target.requestRectangleOnScreen(Rect(0, 0, target.width, target.height)) }
        }
    }

    private fun commentView(thread: ViewGroup, comment: QueryDocumentSnapshot, threadId: String, isReply: Boolean): View {
        val item = layoutInflater.inflate(R.layout.item_comment, thread, false)
        val txtUsername = item.findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = item.findViewById<TextView>(R.id.txtInitialsAJS)
        item.tag = comment.id
        item.findViewById<TextView>(R.id.txtContentAJS).showMentions(comment)
        item.findViewById<TextView>(R.id.txtDateAJS).text = dateLine(comment)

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
                    profile?.rememberPhoto()
                    val name = profile?.getString("name")?.takeIf { it.isNotBlank() }
                    if (name != null) authors[userId] = Author(name, profile.getString("username").orEmpty())
                    showName(name ?: "User")
                }
        }

        item.findViewById<Button>(R.id.btnReplyAJS).setOnClickListener {
            startReply(threadId, userId, txtUsername.text.toString().ifEmpty { "User" })
        }
        if (userId == Session.CURRENT_USER_ID) showOwnActions(item, comment)
        return item
    }

    private fun showOwnActions(item: View, comment: QueryDocumentSnapshot) {
        val density = resources.displayMetrics.density
        val meta = item.findViewById<LinearLayout>(R.id.metaLayoutAJS)
        meta.orientation = LinearLayout.VERTICAL
        meta.updatePaddingRelative(start = 0)
        meta.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = (4 * density).roundToInt() }
        item.findViewById<TextView>(R.id.txtDateAJS).updatePaddingRelative(start = (14 * density).roundToInt())
        item.findViewById<View>(R.id.actionsLayoutAJS)
            .updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = (-10 * density).roundToInt() }

        val btnEdit = item.findViewById<Button>(R.id.btnEditAJS)
        btnEdit.visibility = View.VISIBLE
        btnEdit.setOnClickListener { startEdit(comment) }

        val btnDelete = item.findViewById<Button>(R.id.btnDeleteAJS)
        btnDelete.visibility = View.VISIBLE
        btnDelete.setOnClickListener {
            val hasReplies = comments.any { it.getString("parent_id") == comment.id }
            confirmDelete(
                R.string.delete_comment_title,
                if (hasReplies) R.string.delete_replies_note else null
            ) { deleteComment(comment) }
        }
    }

    private fun startEdit(comment: QueryDocumentSnapshot) {
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val draft = editing?.draft ?: edtComment.text.toString().removePrefix(replyTo?.prefill.orEmpty())
        val original = comment.getString("content").orEmpty()
        editing = EditTarget(comment.id, original, draft, editing?.reply ?: replyTo)
        replyTo = null
        showReplying()
        edtComment.setText(original)
        focusComposer(edtComment)
    }

    private fun stopEditing() {
        val target = editing ?: return
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        editing = null
        replyTo = target.reply
        showReplying()
        edtComment.setText(target.reply?.prefill.orEmpty() + target.draft)
        edtComment.setSelection(edtComment.length())
    }

    private fun cancelReply() {
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val typed = edtComment.text.toString().removePrefix(replyTo?.prefill.orEmpty())
        replyTo = null
        showReplying()
        edtComment.setText(typed)
        edtComment.setSelection(edtComment.length())
    }

    private fun focusComposer(edtComment: EditText) {
        edtComment.setSelection(edtComment.length())
        edtComment.requestFocus()
        WindowCompat.getInsetsController(window, edtComment).show(WindowInsetsCompat.Type.ime())
    }

    private fun startReply(parentId: String, userId: String, name: String) {
        stopEditing()
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val username = authors[userId]?.username.orEmpty()
        val prefill = if (userId == Session.CURRENT_USER_ID || username.isEmpty()) "" else "@$username "
        val typed = edtComment.text.toString().removePrefix(replyTo?.prefill.orEmpty())
        if (prefill.isNotEmpty()) mentions.remember(username, userId)
        replyTo = ReplyTarget(parentId, name, prefill, userId)
        showReplying()
        edtComment.setText(prefill + typed)
        focusComposer(edtComment)
    }

    private fun showReplying() {
        val replyBar = findViewById<View>(R.id.replyBarLayoutAJS)
        val edtComment = findViewById<EditText>(R.id.edtCommentAJS)
        val target = replyTo
        edtComment.setHint(if (target == null) R.string.write_comment else R.string.write_reply)
        replyBar.visibility = if (target == null && editing == null) View.GONE else View.VISIBLE
        if (editing != null) findViewById<TextView>(R.id.txtReplyingAJS).setText(R.string.editing_comment)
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
        val content = edtComment.text.toString().trim().collapseBreaks()
        editing?.let {
            saveEdit(it, content, edtComment)
            return
        }
        val target = replyTo
        val ref = conn.collection("tbl_comments").document()
        val app = applicationContext
        sentId = ref.id
        target?.let { openThreads.add(it.parentId) }
        replyTo = null
        showReplying()
        edtComment.text.clear()
        mentions.resolve(content) { mentioned ->
            val batch = conn.batch()
            batch.set(
                ref, mapOf(
                    "comment_id" to ref.id,
                    "post_id" to postId,
                    "user_id" to Session.CURRENT_USER_ID,
                    "content" to content,
                    "timestamp" to FieldValue.serverTimestamp(),
                    "parent_id" to target?.parentId.orEmpty(),
                    "mentions" to mentioned,
                    "mentioned_ids" to (listOfNotNull(target?.userId) + mentioned.values).distinct()
                )
            )
            batch.update(
                conn.collection("tbl_posts").document(postId),
                "comments_count", FieldValue.increment(1)
            )
            batch.commit().addOnFailureListener { e ->
                app.showError("send your comment", e)
                if (edtComment.text.isEmpty()) {
                    replyTo = target
                    showReplying()
                    edtComment.setText(content)
                }
            }
        }
    }

    private fun saveEdit(target: EditTarget, content: String, edtComment: EditText) {
        val old = comments.find { it.id == target.commentId }
        stopEditing()
        if (content == target.original.trim().collapseBreaks()) return
        val app = applicationContext
        val replied = old?.takeIf { !it.getString("parent_id").isNullOrEmpty() }?.mentionedIds()?.firstOrNull()
        mentions.resolve(content, old?.mentions().orEmpty()) { mentioned ->
            conn.collection("tbl_comments").document(target.commentId)
                .update(
                    mapOf(
                        "content" to content,
                        "mentions" to mentioned,
                        "mentioned_ids" to (listOfNotNull(replied) + mentioned.values).distinct(),
                        "edited_at" to FieldValue.serverTimestamp()
                    )
                )
                .addOnFailureListener { e ->
                    app.showError("save your comment", e)
                    val restored = target.reply?.prefill.orEmpty() + target.draft
                    val untouched =
                        editing == null && replyTo == target.reply && edtComment.text.toString() == restored
                    if (untouched && comments.any { it.id == target.commentId }) {
                        replyTo = null
                        editing = target
                        showReplying()
                        edtComment.setText(content)
                    }
                }
        }
    }

    private data class Author(val name: String, val username: String)

    private data class ReplyTarget(val parentId: String, val name: String, val prefill: String, val userId: String)

    private data class EditTarget(
        val commentId: String,
        val original: String,
        val draft: String,
        val reply: ReplyTarget?
    )

    companion object {
        const val EXTRA_POST_ID = "post_id"
        const val EXTRA_COMMENT_ID = "comment_id"
        const val EXTRA_THREAD_ID = "thread_id"
        private const val STATE_OPEN = "open_threads"
        private const val STATE_REPLY_PARENT = "reply_parent"
        private const val STATE_REPLY_NAME = "reply_name"
        private const val STATE_REPLY_PREFILL = "reply_prefill"
        private const val STATE_REPLY_USER = "reply_user"
        private const val STATE_EDIT_ID = "edit_id"
        private const val STATE_EDIT_ORIGINAL = "edit_original"
        private const val STATE_EDIT_DRAFT = "edit_draft"
        private const val DELETE_BATCH = 20
    }
}
