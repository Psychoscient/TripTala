package com.example.salim_handson

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.drawerlayout.widget.DrawerLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import java.util.Date
import kotlin.math.roundToInt

class Profile : AppCompatActivity() {
    private val conn = FirebaseFirestore.getInstance()
    private var userListener: ListenerRegistration? = null
    private var postsListener: ListenerRegistration? = null
    private var likesListener: ListenerRegistration? = null
    private lateinit var cards: PostCards
    private var nav: BottomNav? = null
    private var menu: Menu? = null
    private var userId = ""
    private var own = false
    private var history = emptyList<String>()
    private var posts = emptyList<DocumentSnapshot>()
    private var postsStatus: Int? = R.string.feed_loading
    private var stories = false
    private var place: String? = null
    private var shownStamps: List<Stamp>? = null
    private var shownPosts = emptyList<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_profile)
        if (!requireUser()) return

        val scroll = findViewById<ScrollView>(R.id.scrollProfileAJS)
        val skyTop = findViewById<View>(R.id.skyTopAJS)
        val statusScrim = findViewById<View>(R.id.statusScrimAJS)
        val btnBack = findViewById<ImageButton>(R.id.btnBackAJS)
        val btnMenu = findViewById<ImageButton>(R.id.btnMenuAJS)
        val btnEditProfile = findViewById<Button>(R.id.btnEditProfileAJS)
        val density = resources.displayMetrics.density
        var topInset = 0

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val navHeight = if (own) (74 * density).roundToInt() else 0
            scroll.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom + navHeight)
            nav?.inset(systemBars.bottom)
            menu?.inset(systemBars.top, systemBars.bottom)
            topInset = systemBars.top
            skyTop.updateLayoutParams { height = topInset }
            statusScrim.updateLayoutParams { height = topInset }
            listOf(btnBack, btnMenu).forEach { button ->
                button.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                    topMargin = systemBars.top + (8 * density).roundToInt()
                    leftMargin = systemBars.left + (12 * density).roundToInt()
                }
            }
            insets
        }
        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            statusScrim.visibility = if (y > 40 * density) View.VISIBLE else View.INVISIBLE
            val height = if (y > 96 * density) topInset + (64 * density).roundToInt() else topInset
            if (statusScrim.layoutParams.height != height) statusScrim.updateLayoutParams { this.height = height }
        }
        btnBack.setOnClickListener { finish() }

        userId = intent.getStringExtra(EXTRA_USER_ID)?.takeIf { it.isNotBlank() } ?: Session.CURRENT_USER_ID
        own = userId == Session.CURRENT_USER_ID
        cards = PostCards(this, userId)
        if (own) {
            btnBack.visibility = View.GONE
            nav = BottomNav(this, BottomNav.Tab.YOU)
            menu = Menu(this, { tab ->
                stories = tab
                place = null
                showTab()
                showStories()
                scroll.scrollTo(0, 0)
            }) {
                removeListeners()
                nav?.release()
            }
            btnMenu.visibility = View.VISIBLE
            btnMenu.setOnClickListener { menu?.open() }
            btnEditProfile.visibility = View.VISIBLE
            btnEditProfile.setOnClickListener { startActivity(Intent(this, Settings::class.java)) }
        } else {
            findViewById<View>(R.id.navLayoutAJS).visibility = View.GONE
            findViewById<DrawerLayout>(R.id.mainAJS).setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED)
        }
        stories = savedInstanceState?.getBoolean(STATE_STORIES) ?: intent.getBooleanExtra(EXTRA_STORIES, false)
        place = savedInstanceState?.getString(STATE_PLACE)

        val txtName = findViewById<TextView>(R.id.txtNameAJS)
        val txtHandle = findViewById<TextView>(R.id.txtHandleAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        val txtTabPass = findViewById<TextView>(R.id.txtTabPassAJS)
        val txtTabStories = findViewById<TextView>(R.id.txtTabStoriesAJS)

        txtTabPass.setText(if (own) R.string.tab_my_pass else R.string.tab_pass)
        fun showName(name: String) {
            txtName.text = name
            txtInitials.showAvatar(name, userId)
        }
        val fallback = FirebaseAuth.getInstance().currentUser?.displayName
            ?.takeIf { own && it.isNotBlank() } ?: "User"

        userListener = conn.collection("tbl_users").whereEqualTo("user_id", userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { found, error ->
                if (found == null) {
                    showError("load this profile", error)
                    return@addSnapshotListener
                }
                val user = found.documents.firstOrNull()
                if (user == null && found.metadata.isFromCache) return@addSnapshotListener
                user?.rememberPhoto()
                showName(user?.getString("name")?.takeIf { it.isNotBlank() } ?: fallback)
                val username = user?.getString("username").orEmpty()
                txtHandle.text = getString(R.string.at_handle, username)
                txtHandle.visibility = if (username.isEmpty()) View.GONE else View.VISIBLE
                history = (user?.get("travel_history") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty().distinct()
                showProgress()
                showStamps()
            }

        postsListener = conn.collection("tbl_posts").whereEqualTo("user_id", userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { found, error ->
                if (found == null) {
                    postsStatus = R.string.feed_failed
                    showError("load these stories", error)
                    showStories()
                    return@addSnapshotListener
                }
                posts = found.documents.sortedByDescending { time(it) }
                postsStatus = if (found.metadata.isFromCache && found.isEmpty) R.string.feed_offline else null
                showStamps()
                showStories()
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

        txtTabPass.setOnClickListener {
            stories = false
            showTab()
        }
        txtTabStories.setOnClickListener {
            stories = true
            place = null
            showTab()
            showStories()
        }
        findViewById<Button>(R.id.btnShowAllAJS).setOnClickListener {
            place = null
            showStories()
        }

        showTab()
        showStories()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_STORIES, stories)
        outState.putString(STATE_PLACE, place)
    }

    override fun onDestroy() {
        removeListeners()
        nav?.release()
        menu?.release()
        super.onDestroy()
    }

    private fun removeListeners() {
        userListener?.remove()
        postsListener?.remove()
        likesListener?.remove()
    }

    private fun time(post: DocumentSnapshot): Date? =
        post.getTimestamp("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()

    private fun showTab() {
        findViewById<View>(R.id.txtTabPassAJS).isSelected = !stories
        findViewById<View>(R.id.txtTabStoriesAJS).isSelected = stories
        findViewById<View>(R.id.cardPassAJS).visibility = if (stories) View.GONE else View.VISIBLE
        findViewById<View>(R.id.storiesLayoutAJS).visibility = if (stories) View.VISIBLE else View.GONE
    }

    private fun showProgress() {
        val places = destinations()
        val stamped = places.filter { it.place in history }
        findViewById<TextView>(R.id.txtStampedAJS).text =
            getString(R.string.places_stamped, stamped.size, places.size)

        fun island(name: String, txtCount: Int, txtTotal: Int, bar: Int) {
            val total = places.count { it.island == name }
            val count = stamped.count { it.island == name }
            findViewById<TextView>(txtCount).text = count.toString()
            findViewById<TextView>(txtTotal).text = getString(R.string.island_total, total)
            findViewById<ProgressBar>(bar).apply {
                max = total
                progress = count
                contentDescription = getString(R.string.island_progress, name, count, total)
            }
        }
        island("Luzon", R.id.txtLuzonCountAJS, R.id.txtLuzonTotalAJS, R.id.barLuzonAJS)
        island("Visayas", R.id.txtVisayasCountAJS, R.id.txtVisayasTotalAJS, R.id.barVisayasAJS)
        island("Mindanao", R.id.txtMindanaoCountAJS, R.id.txtMindanaoTotalAJS, R.id.barMindanaoAJS)
    }

    private fun showStamps() {
        val stamps = history.map { name ->
            val first = posts.filter { it.getString("destination") == name }.mapNotNull { time(it) }.minOrNull()
            Stamp(name, first)
        }.sortedByDescending { it.first }
        if (stamps == shownStamps) return
        shownStamps = stamps

        val places = destinations()
        val grid = findViewById<LinearLayout>(R.id.stampsLayoutAJS)
        val density = resources.displayMetrics.density
        val gap = (12 * density).roundToInt()
        val count = stamps.size + if (own) 1 else 0
        grid.removeAllViews()
        findViewById<View>(R.id.txtStampsEmptyAJS).visibility = if (count == 0) View.VISIBLE else View.GONE

        (0 until count).chunked(COLUMNS).forEach { indexes ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isBaselineAligned = false
                clipChildren = false
            }
            for (column in 0 until COLUMNS) {
                val index = indexes.getOrNull(column)
                val cell = when {
                    index == null -> Space(this)
                    index < stamps.size -> stampView(row, stamps[index], places, index)
                    else -> layoutInflater.inflate(R.layout.item_stamp_add, row, false).apply {
                        setOnClickListener { startActivity(Intent(this@Profile, MainActivity::class.java)) }
                    }
                }
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (column > 0) marginStart = gap
                    }
                )
            }
            grid.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { if (grid.childCount > 0) topMargin = (16 * density).roundToInt() }
            )
        }
    }

    private fun stampView(
        row: ViewGroup,
        stamp: Stamp,
        places: List<Destination>,
        index: Int
    ): View {
        val cell = layoutInflater.inflate(R.layout.item_stamp, row, false)
        val detail = cell.showStamp(
            stamp.place,
            places.find { it.place == stamp.place },
            stamp.first?.let { stampDate(it) }.orEmpty(),
            TILTS[index % TILTS.size]
        )
        cell.contentDescription = getString(R.string.stamp_description, stamp.place, detail)
        cell.setOnClickListener {
            place = stamp.place
            stories = true
            showTab()
            showStories()
        }
        return cell
    }

    private fun showStories() {
        val vlayout = findViewById<LinearLayout>(R.id.vlayoutAJS)
        val txtStatus = findViewById<TextView>(R.id.txtStoriesStatusAJS)
        val filter = place
        val shown = posts.filter { filter == null || it.getString("destination") == filter }

        findViewById<View>(R.id.filterLayoutAJS).visibility = if (filter == null) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.txtFilterAJS).text =
            filter?.let { getString(R.string.stories_from, it) }.orEmpty()

        val ids = shown.map { it.id }
        if (ids == shownPosts && vlayout.childCount == ids.size) {
            shown.forEachIndexed { index, post -> cards.showCounts(vlayout.getChildAt(index), post) }
        } else {
            shownPosts = ids
            vlayout.removeAllViews()
            val places = destinations()
            shown.forEach { cards.show(vlayout, it, places) }
        }

        val status = postsStatus
        txtStatus.text = when {
            status != null -> getString(status)
            filter != null -> getString(R.string.feed_empty_island, filter)
            else -> getString(R.string.no_stories)
        }
        txtStatus.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private data class Stamp(val place: String, val first: Date?)

    companion object {
        const val EXTRA_USER_ID = "user_id"
        const val EXTRA_STORIES = "stories"
        private const val STATE_STORIES = "stories"
        private const val STATE_PLACE = "place"
        private const val COLUMNS = 3
        private val TILTS = floatArrayOf(-5f, 4f, -2f, 6f, -3f)

        fun open(context: Context, userId: String) {
            if (userId.isBlank()) return
            context.startActivity(Intent(context, Profile::class.java).putExtra(EXTRA_USER_ID, userId))
        }
    }
}
