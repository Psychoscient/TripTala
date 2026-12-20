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
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlin.math.abs
import kotlin.math.roundToInt

class Display : AppCompatActivity() {
    private val conn = FirebaseFirestore.getInstance()
    private val cards = PostCards(this)
    private var listener: ListenerRegistration? = null
    private var likesListener: ListenerRegistration? = null
    private var userListener: ListenerRegistration? = null
    private var menu: Menu? = null
    private var nav: BottomNav? = null
    private var island: String? = null
    private var limit = PAGE
    private var failed = false
    private var shownFromCache = false
    private var search: FeedSearch? = null
    private var searching = false
    private var posts: List<DocumentSnapshot>? = null
    private var fromCache = false
    private var shownIds = emptyList<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_display)
        if (!requireUser()) return

        val btnMenu = findViewById<ImageButton>(R.id.btnMenuAJS)
        btnMenu.setOnClickListener { menu?.open() }
        val scroll = findViewById<ScrollView>(R.id.scrollFeedAJS)
        val skyTop = findViewById<View>(R.id.skyTopAJS)
        val statusScrim = findViewById<View>(R.id.statusScrimAJS)
        val headerBar = findViewById<View>(R.id.headerBarAJS)
        val btnNewPost = findViewById<ImageButton>(R.id.btnNewPostAJS)
        val density = resources.displayMetrics.density
        val headerLayout = findViewById<View>(R.id.headerLayoutAJS)
        val cardCompose = findViewById<View>(R.id.cardComposeAJS)
        val searchBar = findViewById<View>(R.id.searchLayoutAJS)
        var topInset = 0
        var headerShown = false

        fun showHeader() {
            headerLayout.visibility = if (searching) View.GONE else View.VISIBLE
            cardCompose.visibility = if (searching) View.GONE else View.VISIBLE
            skyTop.updateLayoutParams {
                height = if (searching) topInset + (64 * density).roundToInt() else topInset
            }
            headerShown = searching
            headerBar.animate().cancel()
            headerBar.alpha = if (searching) 1f else 0f
            headerBar.visibility = if (searching) View.VISIBLE else View.INVISIBLE
        }

        fun searchChanged() {
            val now = search?.query.orEmpty().isNotEmpty()
            limit = PAGE
            if (now == searching) {
                render()
                return
            }
            searching = now
            showHeader()
            scroll.scrollTo(0, 0)
            findViewById<LinearLayout>(R.id.vlayoutAJS).removeAllViews()
            findViewById<Button>(R.id.btnLoadMoreAJS).visibility = View.GONE
            posts = null
            listen()
        }

        val search = FeedSearch(this) { searchChanged() }
        this.search = search
        val menu = Menu(this) {
            listener?.remove()
            likesListener?.remove()
            userListener?.remove()
            nav?.release()
        }
        this.menu = menu
        val nav = BottomNav(this, BottomNav.Tab.FEED)
        this.nav = nav
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            scroll.setPadding(systemBars.left, 0, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            topInset = systemBars.top
            skyTop.updateLayoutParams {
                height = if (searching) topInset + (64 * density).roundToInt() else topInset
            }
            statusScrim.updateLayoutParams { height = systemBars.top }
            headerBar.updateLayoutParams { height = systemBars.top + (64 * density).roundToInt() }
            menu.inset(systemBars.top, systemBars.bottom)
            nav.inset(systemBars.bottom)
            btnMenu.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = systemBars.top + (8 * density).roundToInt()
                leftMargin = systemBars.left + (12 * density).roundToInt()
            }
            searchBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = systemBars.top + (8 * density).roundToInt()
            }
            btnNewPost.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = systemBars.top + (8 * density).roundToInt()
                rightMargin = systemBars.right + (12 * density).roundToInt()
            }
            insets
        }
        var lastY = 0
        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            statusScrim.visibility = if (y > 40 * density) View.VISIBLE else View.INVISIBLE
            val moved = y - lastY
            if (abs(moved) < 6 * density && y > 10 * density) return@setOnScrollChangeListener
            lastY = y
            val down = y > 40 * density && moved > 0
            nav.collapse(down)
            search.collapse(down)
            if (searching) return@setOnScrollChangeListener
            val show = y > 180 * density && moved < 0
            if (show == headerShown) return@setOnScrollChangeListener
            headerShown = show
            if (show) {
                headerBar.visibility = View.VISIBLE
                headerBar.animate().alpha(1f).setDuration(250).withEndAction(null)
            } else {
                headerBar.animate().alpha(0f).setDuration(250)
                    .withEndAction { headerBar.visibility = View.INVISIBLE }
            }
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
            userListener = conn.collection("tbl_users").document(user.uid)
                .addSnapshotListener { profile, _ ->
                    val name = profile?.getString("name")?.takeIf { it.isNotBlank() }
                        ?: return@addSnapshotListener
                    profile.rememberPhoto()
                    txtLoggedInName.text = name
                    txtInitials.showAvatar(name, user.uid)
                    cards.rename(findViewById(R.id.vlayoutAJS), user.uid, name)
                }
        } else {
            txtLoggedInName.text = ""
        }

        txtInitials.setOnClickListener { Profile.open(this, Session.CURRENT_USER_ID) }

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
                posts = null
                listen()
            }
        }

        btnLoadMore.setOnClickListener {
            btnLoadMore.visibility = View.GONE
            limit += PAGE
            if (searching) render() else listen()
        }

        likesListener = conn.collection("tbl_likes").whereEqualTo("user_id", Session.CURRENT_USER_ID)
            .addSnapshotListener { likes, error ->
                if (likes == null) {
                    showError("load your likes", error)
                    return@addSnapshotListener
                }
                cards.showLikes(
                    findViewById(R.id.vlayoutAJS),
                    likes.map { it.getString("post_id").orEmpty() }.toSet()
                )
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
        userListener?.remove()
        menu?.release()
        nav?.release()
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
            .limit(if (searching) SEARCH_LIMIT else limit)
            .addSnapshotListener(MetadataChanges.INCLUDE) { documents, error ->
                failed = documents == null
                if (documents == null) {
                    if (!searching && limit > PAGE && vlayout.childCount > 0) {
                        limit -= PAGE
                        btnLoadMore.visibility = View.VISIBLE
                    }
                    txtFeedStatus.setText(R.string.feed_failed)
                    txtFeedStatus.visibility = View.VISIBLE
                    showError("load stories", error)
                    return@addSnapshotListener
                }
                posts = documents.documents
                fromCache = documents.metadata.isFromCache
                render()
            }
    }

    private fun render() {
        val found = posts ?: return
        val search = search ?: return
        val txtFeedStatus = findViewById<TextView>(R.id.txtFeedStatusAJS)
        val vlayout = findViewById<LinearLayout>(R.id.vlayoutAJS)
        val btnLoadMore = findViewById<Button>(R.id.btnLoadMoreAJS)
        val places = destinations()
        val matches = if (searching) found.filter { search.matches(it, places) } else found
        val shown = if (searching) matches.take(limit.toInt()) else matches
        val ids = shown.map { it.id }

        if (ids == shownIds && vlayout.childCount == ids.size && fromCache == shownFromCache) {
            shown.forEachIndexed { index, post -> cards.showCounts(vlayout.getChildAt(index), post) }
        } else {
            shownIds = ids
            shownFromCache = fromCache
            vlayout.removeAllViews()
            shown.forEach { cards.show(vlayout, it, places) }
        }
        txtFeedStatus.text = when {
            fromCache -> getString(R.string.feed_offline)
            searching -> getString(R.string.search_empty)
            island != null -> getString(R.string.feed_empty_island, island)
            else -> getString(R.string.feed_empty)
        }
        txtFeedStatus.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        val more = if (searching) matches.size > shown.size else found.size >= limit
        btnLoadMore.visibility = if (more) View.VISIBLE else View.GONE
    }

    private companion object {
        const val PAGE = 10L
        const val SEARCH_LIMIT = 200L
        const val STATE_ISLAND = "island"
        const val STATE_LIMIT = "limit"
    }
}
