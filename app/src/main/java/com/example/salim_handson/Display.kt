package com.example.salim_handson

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlin.math.roundToInt

class Display : AppCompatActivity() {
    private val conn = FirebaseFirestore.getInstance()
    private val authors = mutableMapOf<String, String>()
    private val liked = mutableSetOf<String>()
    private var listener: ListenerRegistration? = null
    private var likesListener: ListenerRegistration? = null
    private var island: String? = null
    private var limit = PAGE
    private var failed = false
    private var shownFromCache = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_display)

        val scroll = findViewById<ScrollView>(R.id.scrollFeedAJS)
        val skyTop = findViewById<View>(R.id.skyTopAJS)
        val statusScrim = findViewById<View>(R.id.statusScrimAJS)
        val btnNewPost = findViewById<ImageButton>(R.id.btnNewPostAJS)
        val density = resources.displayMetrics.density

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            scroll.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            skyTop.updateLayoutParams { height = systemBars.top }
            statusScrim.updateLayoutParams { height = systemBars.top }
            btnNewPost.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = systemBars.top + (8 * density).roundToInt()
                rightMargin = systemBars.right + (12 * density).roundToInt()
            }
            insets
        }
        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            statusScrim.visibility = if (y > 40 * density) View.VISIBLE else View.INVISIBLE
        }

        val txtLoggedInName = findViewById<TextView>(R.id.txtLoggedInNameAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        val btnLoadMore = findViewById<Button>(R.id.btnLoadMoreAJS)
        val chips = mapOf(
            findViewById<TextView>(R.id.txtChipAllAJS) to null,
            findViewById<TextView>(R.id.txtChipLuzonAJS) to "Luzon",
            findViewById<TextView>(R.id.txtChipVisayasAJS) to "Visayas",
            findViewById<TextView>(R.id.txtChipMindanaoAJS) to "Mindanao"
        )

        island = savedInstanceState?.getString(STATE_ISLAND)
        limit = savedInstanceState?.getLong(STATE_LIMIT, PAGE) ?: PAGE

        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            val fallback = user.displayName?.takeIf { it.isNotBlank() } ?: "User"
            txtLoggedInName.text = fallback
            txtInitials.showAvatar(fallback, user.uid)
            conn.collection("tbl_users").document(user.uid).get()
                .addOnSuccessListener { profile ->
                    val name = profile.getString("name")?.takeIf { it.isNotBlank() } ?: fallback
                    txtLoggedInName.text = name
                    txtInitials.showAvatar(name, user.uid)
                }
        } else {
            txtLoggedInName.text = ""
        }

        fun compose() = startActivity(Intent(this, MainActivity::class.java))
        findViewById<View>(R.id.cardComposeAJS).setOnClickListener { compose() }
        btnNewPost.setOnClickListener { compose() }

        chips.forEach { (chip, name) ->
            chip.isSelected = name == island
            chip.setOnClickListener {
                if (name == island && !failed) return@setOnClickListener
                island = name
                limit = PAGE
                chips.forEach { (other, otherName) -> other.isSelected = otherName == island }
                findViewById<LinearLayout>(R.id.vlayoutAJS).removeAllViews()
                btnLoadMore.visibility = View.GONE
                listen()
            }
        }

        btnLoadMore.setOnClickListener {
            btnLoadMore.visibility = View.GONE
            limit += PAGE
            listen()
        }

        likesListener = conn.collection("tbl_likes").whereEqualTo("user_id", Session.CURRENT_USER_ID)
            .addSnapshotListener { likes, error ->
                if (likes == null) {
                    Toast.makeText(this, "Failed: ${error?.message}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                liked.clear()
                likes.forEach { liked.add(it.getString("post_id").orEmpty()) }
                findViewById<LinearLayout>(R.id.vlayoutAJS).children.forEach { showHeart(it) }
            }

        listen()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_ISLAND, island)
        outState.putLong(STATE_LIMIT, limit)
    }

    override fun onDestroy() {
        listener?.remove()
        likesListener?.remove()
        super.onDestroy()
    }

    private fun listen() {
        val txtFeedStatus = findViewById<TextView>(R.id.txtFeedStatusAJS)
        val vlayout = findViewById<LinearLayout>(R.id.vlayoutAJS)
        val btnLoadMore = findViewById<Button>(R.id.btnLoadMoreAJS)
        val places = destinations()

        listener?.remove()
        if (vlayout.childCount == 0) {
            txtFeedStatus.setText(R.string.feed_loading)
            txtFeedStatus.visibility = View.VISIBLE
        }

        var query: Query = conn.collection("tbl_posts")
        island?.let { name ->
            query = query.whereIn("destination", places.filter { it.island == name }.map { it.place })
        }
        listener = query.orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener(MetadataChanges.INCLUDE) { documents, error ->
                failed = documents == null
                if (documents == null) {
                    if (limit > PAGE && vlayout.childCount > 0) {
                        limit -= PAGE
                        btnLoadMore.visibility = View.VISIBLE
                    }
                    txtFeedStatus.setText(R.string.feed_failed)
                    txtFeedStatus.visibility = View.VISIBLE
                    Toast.makeText(this, "Failed: ${error?.message}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                val fromCache = documents.metadata.isFromCache
                val changes = documents.documentChanges
                val sameCards = vlayout.childCount == documents.size() && fromCache == shownFromCache &&
                    changes.all { it.type == DocumentChange.Type.MODIFIED && it.oldIndex == it.newIndex }
                if (sameCards) {
                    changes.forEach { showCounts(vlayout.getChildAt(it.newIndex), it.document) }
                } else {
                    shownFromCache = fromCache
                    vlayout.removeAllViews()
                    documents.forEach { showPost(vlayout, it, places) }
                }
                txtFeedStatus.text = when {
                    fromCache -> getString(R.string.feed_offline)
                    island != null -> getString(R.string.feed_empty_island, island)
                    else -> getString(R.string.feed_empty)
                }
                txtFeedStatus.visibility = if (documents.isEmpty) View.VISIBLE else View.GONE
                btnLoadMore.visibility = if (documents.size() >= limit) View.VISIBLE else View.GONE
            }
    }

    private fun showPost(vlayout: LinearLayout, document: DocumentSnapshot, places: List<Destination>) {
        val template = layoutInflater.inflate(R.layout.activity_post_template, vlayout, false)
        val txtPlace = template.findViewById<TextView>(R.id.txtPlaceAJS)
        val txtProvince = template.findViewById<TextView>(R.id.txtProvinceAJS)
        val txtUsername = template.findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = template.findViewById<TextView>(R.id.txtInitialsAJS)
        val txtContent = template.findViewById<TextView>(R.id.txtContentAJS)

        val place = document.getString("destination").orEmpty()
        val destination = places.find { it.place == place }
        val ink = ContextCompat.getColor(this, destination?.ink ?: R.color.tt_text_primary)
        txtPlace.text = place
        txtPlace.setTextColor(ink)
        txtProvince.text = destination?.let { getString(R.string.place_sub, it.province, it.island) }.orEmpty()
        txtProvince.setTextColor(ink)
        txtContent.text = document.getString("content").orEmpty()

        showCounts(template, document)
        template.findViewById<View>(R.id.txtLikesAJS).setOnClickListener {
            Likes.toggle(this, document.id)
            showHeart(template)
        }
        template.setOnClickListener {
            startActivity(Intent(this, PostDetails::class.java).putExtra(PostDetails.EXTRA_POST_ID, document.id))
        }

        val userId = document.getString("user_id").orEmpty()
        fun showAuthor(name: String) {
            txtUsername.text = name
            txtInitials.showAvatar(name, userId)
        }

        val known = authors[userId]
        if (known != null) {
            showAuthor(known)
        } else {
            conn.collection("tbl_users").whereEqualTo("user_id", userId).get()
                .addOnSuccessListener { found ->
                    val name = found.documents.firstOrNull()?.getString("name")
                        ?.takeIf { it.isNotBlank() }
                    if (name != null) authors[userId] = name
                    showAuthor(name ?: "User")
                }
        }

        vlayout.addView(template)
    }

    private fun showCounts(card: View, document: DocumentSnapshot) {
        card.tag = document
        showHeart(card)
        val txtComments = card.findViewById<TextView>(R.id.txtCommentsAJS)
        val comments = document.getLong("comments_count")?.toInt() ?: 0
        txtComments.text = comments.toString()
        txtComments.contentDescription = resources.getQuantityString(R.plurals.comments_count, comments, comments)
        card.findViewById<TextView>(R.id.txtDateAJS).text = timeAgo(document)
    }

    private fun showHeart(card: View) {
        val post = card.tag as DocumentSnapshot
        card.findViewById<TextView>(R.id.txtLikesAJS)
            .showLike(post.id, post.id in liked, post.getLong("likes_count")?.toInt() ?: 0)
    }

    private companion object {
        const val PAGE = 10L
        const val STATE_ISLAND = "island"
        const val STATE_LIMIT = "limit"
    }
}
