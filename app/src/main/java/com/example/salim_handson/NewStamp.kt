package com.example.salim_handson

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.icu.text.MessageFormat
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class NewStamp : AppCompatActivity() {
    private var postsListener: ListenerRegistration? = null
    private var rings = emptyList<View>()
    private var stamping = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_new_stamp)

        val content = findViewById<View>(R.id.contentLayoutAJS)
        val skyTop = findViewById<View>(R.id.skyTopAJS)
        val passLayout = findViewById<View>(R.id.passLayoutAJS)
        val btnBack = findViewById<ImageButton>(R.id.btnBackAJS)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            content.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            val sky = (systemBars.top - dp(24f).roundToInt()).coerceAtLeast(0)
            skyTop.updateLayoutParams { height = sky }
            passLayout.updatePadding(top = sky + dp(96f).roundToInt())
            btnBack.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = systemBars.top + dp(4f).roundToInt()
                rightMargin = systemBars.right + dp(12f).roundToInt()
            }
            insets
        }
        btnBack.setOnClickListener { finish() }

        val places = destinations()
        val destination = places.find { it.place == intent.getStringExtra(EXTRA_PLACE) }
        if (destination == null) {
            finish()
            return
        }
        val history = intent.getStringArrayListExtra(EXTRA_HISTORY).orEmpty().distinct() - destination.place
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val postId = intent.getStringExtra(EXTRA_POST_ID)
        val uid = Session.CURRENT_USER_ID
        val conn = FirebaseFirestore.getInstance()

        val total = history.size + 1
        val onIsland = places.count { it.place in history && it.island == destination.island } + 1
        val txtCount = findViewById<TextView>(R.id.txtCountAJS)
        val txtTitle = findViewById<TextView>(R.id.txtTitleAJS)
        val txtNote = findViewById<TextView>(R.id.txtNoteAJS)

        findViewById<TextView>(R.id.txtNameAJS).text = name
        findViewById<TextView>(R.id.txtInitialsAJS).showAvatar(name, uid)
        txtTitle.text = getString(R.string.stamp_title, destination.place)
        txtNote.text = when {
            total == 1 -> getString(R.string.stamp_first)
            onIsland == 1 -> getString(R.string.stamp_first_island, ordinal(total), destination.island)
            else -> getString(R.string.stamp_note, ordinal(total), ordinal(onIsland), destination.island)
        }

        fun showCount(count: Int) {
            txtCount.text = resources.getQuantityString(R.plurals.places_on_pass, count, count)
        }

        val earlier = mutableMapOf<String, View>()
        val stamp = showStamps(history.takeLast(PREVIOUS).reversed(), destination, places, earlier)
        val outline = stamp.findViewById<View>(R.id.stampLayoutAJS)
        val card = findViewById<View>(R.id.cardStampAJS)
        val burst = findViewById<StampBurst>(R.id.viewBurstAJS)
        val ink = ContextCompat.getColor(this, destination.ink)

        fun reveal() {
            listOf(txtTitle, txtNote).forEachIndexed { index, text ->
                text.animate().alpha(1f).translationY(0f)
                    .setStartDelay(140L + 100 * index)
                    .setDuration(360)
                    .setInterpolator(DecelerateInterpolator())
            }
        }

        fun impact() {
            stamp.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

            val at = IntArray(2)
            val origin = IntArray(2)
            stamp.getLocationInWindow(at)
            burst.getLocationInWindow(origin)
            burst.fire(at[0] - origin[0] + stamp.width / 2f, at[1] - origin[1] + stamp.height / 2f, ink)

            card.translationY = dp(10f)
            card.animate().translationY(0f)
                .setStartDelay(0)
                .setDuration(420)
                .setInterpolator(OvershootInterpolator(4f))

            rings.forEachIndexed { index, ring -> ripple(ring, 220L * index) }

            showCount(total)
            txtCount.scaleX = 1.4f
            txtCount.scaleY = 1.4f
            txtCount.pivotX = 0f
            txtCount.animate().scaleX(1f).scaleY(1f)
                .setStartDelay(0)
                .setDuration(420)
                .setInterpolator(OvershootInterpolator(3f))
        }

        fun slam(delay: Long) {
            stamping = true
            outline.scaleX = 2.6f
            outline.scaleY = 2.6f
            outline.rotation = NEW_TILT - 18
            outline.alpha = 0f
            outline.animate().scaleX(0.9f).scaleY(0.9f).rotation(NEW_TILT).alpha(1f)
                .setStartDelay(delay)
                .setDuration(340)
                .setInterpolator(AccelerateInterpolator(1.6f))
                .withEndAction {
                    impact()
                    reveal()
                    outline.animate().scaleX(1f).scaleY(1f)
                        .setStartDelay(0)
                        .setDuration(260)
                        .setInterpolator(OvershootInterpolator(3f))
                        .withEndAction { stamping = false }
                }
        }

        if (savedInstanceState == null && animationsOn()) {
            showCount(history.size)
            enter(card)
            listOf(txtTitle, txtNote).forEach {
                it.alpha = 0f
                it.translationY = dp(16f)
            }
            slam(1150)
        } else {
            showCount(total)
        }

        if (animationsOn()) {
            stamp.setOnClickListener {
                if (!stamping) slam(0)
            }
        }

        var posted = false
        postsListener = conn.collection("tbl_posts")
            .whereEqualTo("user_id", uid)
            .addSnapshotListener { found, error ->
                if (found == null) {
                    showError("load your stamp dates", error)
                    return@addSnapshotListener
                }
                if (found.documents.any { it.id == postId }) {
                    posted = true
                } else if (posted) {
                    finish()
                    return@addSnapshotListener
                }
                earlier.forEach { (place, cell) ->
                    val date = found.documents
                        .filter { it.getString("destination") == place }
                        .mapNotNull { time(it) }
                        .minOrNull()
                        ?.let { stampDate(it) }
                        .orEmpty()
                    cell.findViewById<TextView>(R.id.txtDateAJS).text = date
                    describe(cell, place, places.find { it.place == place }, date)
                }
            }

        findViewById<Button>(R.id.btnFeedAJS).setOnClickListener {
            startActivity(
                Intent(this, Display::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
            finish()
        }
        findViewById<Button>(R.id.btnPassAJS).setOnClickListener {
            startActivity(
                Intent(this, Profile::class.java)
                    .putExtra(Profile.EXTRA_USER_ID, uid)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            finish()
        }
    }

    override fun onDestroy() {
        postsListener?.remove()
        super.onDestroy()
    }

    private fun showStamps(
        previous: List<String>,
        destination: Destination,
        places: List<Destination>,
        earlier: MutableMap<String, View>
    ): View {
        val grid = findViewById<LinearLayout>(R.id.stampsLayoutAJS)
        val names = previous + destination.place
        lateinit var newest: View

        names.indices.chunked(COLUMNS).forEach { indexes ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isBaselineAligned = false
                clipChildren = false
            }
            for (column in 0 until COLUMNS) {
                val index = if (names.size == 1) indexes.getOrNull(column - 1) else indexes.getOrNull(column)
                val cell = if (index == null) {
                    Space(this)
                } else {
                    val stamp = layoutInflater.inflate(R.layout.item_stamp, row, false) as FrameLayout
                    val place = names[index]
                    val isNew = index == names.lastIndex
                    val found = places.find { it.place == place }
                    val date = if (isNew) stampDate(Date()) else ""
                    val detail = stamp.showStamp(place, found, date, if (isNew) NEW_TILT else TILTS[index % TILTS.size])
                    val replays = isNew && animationsOn()
                    stamp.isClickable = replays
                    stamp.isFocusable = replays
                    if (replays) {
                        stamp.contentDescription = getString(R.string.new_stamp_description, place, detail)
                    } else {
                        describe(stamp, place, found, date)
                    }
                    if (isNew) {
                        newest = stamp
                        decorate(stamp)
                    } else {
                        earlier[place] = stamp
                        stamp.alpha = 0.55f
                        stamp.foreground = null
                    }
                    stamp
                }
                row.addView(
                    cell,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (column > 0) marginStart = dp(12f).roundToInt()
                    }
                )
            }
            grid.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { if (grid.childCount > 0) topMargin = dp(16f).roundToInt() }
            )
        }
        return newest
    }

    private fun describe(cell: View, place: String, destination: Destination?, date: String) {
        val detail = listOf(destination?.province.orEmpty(), date).filter { it.isNotEmpty() }.joinToString(", ")
        cell.contentDescription = getString(R.string.stamp_label, place, detail)
    }

    private fun ripple(ring: View, delay: Long) {
        ObjectAnimator.ofPropertyValuesHolder(
            ring,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.5f, 1.7f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.5f, 1.7f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.95f, 0f)
        ).apply {
            startDelay = delay
            duration = 1100
            interpolator = DecelerateInterpolator()
            setAutoCancel(true)
            start()
        }
    }

    private fun decorate(stamp: FrameLayout) {
        stamp.foreground = null
        val outline = stamp.findViewById<View>(R.id.stampLayoutAJS)
        (outline.background as GradientDrawable).setColor(ContextCompat.getColor(this, R.color.tt_surface))

        rings = listOf(R.color.tt_surf to 3f, R.color.tt_ocean to 2f).mapIndexed { index, (color, width) ->
            val ring = View(this)
            ring.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(width).roundToInt(), ContextCompat.getColor(this@NewStamp, color))
            }
            ring.alpha = 0f
            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            params.setMargins(-dp(14f).roundToInt(), dp(6f).roundToInt(), -dp(14f).roundToInt(), dp(6f).roundToInt())
            stamp.addView(ring, index, params)
            ring
        }
    }

    private fun enter(card: View) {
        val sun = findViewById<View>(R.id.imgSunAJS)
        sun.translationY = dp(90f)
        sun.animate().translationY(0f)
            .setDuration(900)
            .setInterpolator(DecelerateInterpolator())

        card.alpha = 0f
        card.translationY = dp(280f)
        card.animate().alpha(1f).translationY(0f)
            .setStartDelay(350)
            .setDuration(560)
            .setInterpolator(OvershootInterpolator(0.8f))
    }

    private fun time(post: DocumentSnapshot): Date? =
        post.getTimestamp("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()

    private fun ordinal(number: Int): String =
        MessageFormat("{0,ordinal}", Locale.US).format(arrayOf<Any>(number))

    private fun animationsOn() =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    private fun dp(value: Float) = value * resources.displayMetrics.density

    companion object {
        private const val EXTRA_PLACE = "place"
        private const val EXTRA_HISTORY = "history"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_POST_ID = "post_id"
        private const val COLUMNS = 3
        private const val PREVIOUS = 5
        private const val NEW_TILT = -6f
        private val TILTS = floatArrayOf(-5f, 4f, -2f, 6f, -3f)

        fun open(context: Context, place: String, history: List<String>, name: String, postId: String) {
            context.startActivity(
                Intent(context, NewStamp::class.java)
                    .putExtra(EXTRA_PLACE, place)
                    .putStringArrayListExtra(EXTRA_HISTORY, ArrayList(history))
                    .putExtra(EXTRA_NAME, name)
                    .putExtra(EXTRA_POST_ID, postId)
            )
        }
    }
}
