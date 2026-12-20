package com.example.salim_handson

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class Inbox : AppCompatActivity() {
    private val conn = FirebaseFirestore.getInstance()
    private var feed: InboxFeed? = null
    private var nav: BottomNav? = null
    private var items: List<InboxItem>? = null
    private var fromCache = true
    private var seenBefore: Long? = null
    private val authors = mutableMapOf<String, Author>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_inbox)
        if (!requireUser()) return
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            nav?.inset(systemBars.bottom)
            insets
        }
        nav = BottomNav(this, BottomNav.Tab.INBOX)

        seenBefore = savedInstanceState?.getLong(STATE_SEEN, NOT_READ)?.takeIf { it != NOT_READ }
        if (seenBefore == null) {
            conn.collection("tbl_users").document(Session.CURRENT_USER_ID).get()
                .addOnSuccessListener { profile ->
                    seenBefore = profile.getTimestamp(
                        "inbox_seen_at",
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.toDate()?.time ?: 0L
                    markSeen()
                    show()
                }
                .addOnFailureListener {
                    seenBefore = Long.MAX_VALUE
                    show()
                }
        }

        feed = InboxFeed(
            { error ->
                if (items == null) showStatus(R.string.inbox_failed)
                showError("load your inbox", error)
            }
        ) { found, cached ->
            items = found
            fromCache = cached
            show()
        }
    }

    override fun onStop() {
        if (seenBefore != null && seenBefore != Long.MAX_VALUE) markSeen()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        seenBefore?.let { outState.putLong(STATE_SEEN, it) }
    }

    override fun onDestroy() {
        feed?.release()
        super.onDestroy()
    }

    private fun markSeen() {
        if (Session.CURRENT_USER_ID.isEmpty()) return
        conn.collection("tbl_users").document(Session.CURRENT_USER_ID)
            .update("inbox_seen_at", FieldValue.serverTimestamp())
            .addOnFailureListener { Log.w("TripTala", "Couldn't mark the inbox as seen", it) }
    }

    private fun showStatus(message: Int) {
        val txtStatus = findViewById<TextView>(R.id.txtInboxStatusAJS)
        txtStatus.setText(message)
        txtStatus.visibility = View.VISIBLE
    }

    private fun show() {
        val found = items ?: return
        val seen = seenBefore ?: return
        val vlayout = findViewById<LinearLayout>(R.id.vlayoutAJS)
        vlayout.removeAllViews()
        found.forEach { showItem(vlayout, it, it.time > seen) }
        when {
            found.isNotEmpty() -> findViewById<TextView>(R.id.txtInboxStatusAJS).visibility = View.GONE
            fromCache -> showStatus(R.string.feed_offline)
            else -> showStatus(R.string.inbox_empty)
        }
    }

    private fun showItem(vlayout: LinearLayout, item: InboxItem, unread: Boolean) {
        val row = layoutInflater.inflate(R.layout.item_inbox, vlayout, false)
        if (unread) row.setBackgroundResource(R.drawable.bg_settings_card)
        row.findViewById<View>(R.id.viewUnreadAJS).visibility = if (unread) View.VISIBLE else View.INVISIBLE
        row.findViewById<View>(R.id.viewUnreadAJS).contentDescription =
            if (unread) getString(R.string.unread) else null

        val txtContent = row.findViewById<TextView>(R.id.txtContentAJS)
        txtContent.showMentions(item.document)
        txtContent.setOnTouchListener(null)
        row.findViewById<TextView>(R.id.txtDateAJS).text = timeAgo(item.document)
        showAuthor(row, item)

        row.setOnClickListener {
            val intent = Intent(this, PostDetails::class.java).putExtra(PostDetails.EXTRA_POST_ID, item.postId)
            if (!item.isPost) {
                intent.putExtra(PostDetails.EXTRA_COMMENT_ID, item.document.id)
                intent.putExtra(PostDetails.EXTRA_THREAD_ID, item.parentId.ifEmpty { item.document.id })
            }
            startActivity(intent)
        }
        vlayout.addView(row)
    }

    private fun showAuthor(row: View, item: InboxItem) {
        val userId = item.userId
        val others = item.others
        val line = when {
            others != null -> R.string.inbox_commented
            item.isPost -> R.string.inbox_story
            item.parentId.isNotEmpty() && item.document.mentionedIds().firstOrNull() == Session.CURRENT_USER_ID ->
                R.string.inbox_reply
            else -> R.string.inbox_comment
        }

        fun showName(author: Author) {
            val handle = if (author.username.isEmpty()) {
                author.name
            } else {
                getString(R.string.at_handle, author.username)
            }
            val title = if (others != null && others > 0) {
                resources.getQuantityString(R.plurals.inbox_commented_others, others, handle, others)
            } else {
                getString(line, handle)
            }
            val start = title.indexOf(handle)
            row.findViewById<TextView>(R.id.txtTitleAJS).text = SpannableString(title).apply {
                setSpan(StyleSpan(Typeface.BOLD), start, start + handle.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            row.findViewById<TextView>(R.id.txtInitialsAJS).showAvatar(author.name, userId)
        }

        val known = authors[userId]
        if (known != null) {
            showName(known)
            return
        }
        conn.collection("tbl_users").whereEqualTo("user_id", userId).get()
            .addOnSuccessListener { found ->
                val profile = found.documents.firstOrNull()
                profile?.rememberPhoto()
                val name = profile?.getString("name")?.takeIf { it.isNotBlank() }
                val author = Author(name ?: "User", profile?.getString("username").orEmpty())
                if (name != null) authors[userId] = author
                showName(author)
            }
            .addOnFailureListener { showName(Author("User", "")) }
    }

    private data class Author(val name: String, val username: String)

    private companion object {
        const val STATE_SEEN = "seen_before"
        const val NOT_READ = -1L
    }
}
