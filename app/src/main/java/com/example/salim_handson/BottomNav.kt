package com.example.salim_handson

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Outline
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.updateLayoutParams
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlin.math.roundToInt

class BottomNav(private val screen: AppCompatActivity, private val current: Tab) {
    enum class Tab { FEED, INBOX, YOU }

    private val density = screen.resources.displayMetrics.density
    private val bar = screen.findViewById<View>(R.id.navLayoutAJS)
    private val feed = screen.findViewById<ViewGroup>(R.id.tabFeedAJS)
    private val inboxTab = screen.findViewById<View>(R.id.tabInboxAJS)
    private val you = screen.findViewById<View>(R.id.tabYouAJS)
    private var listener: ListenerRegistration? = null
    private var inbox: InboxFeed? = null
    private var items = emptyList<InboxItem>()
    private var seenAt: Long? = null
    private var animator: ValueAnimator? = null
    private var collapsed = false
    private var progress = 0f

    init {
        feed.isSelected = current == Tab.FEED
        inboxTab.isSelected = current == Tab.INBOX
        you.isSelected = current == Tab.YOU
        feed.setOnClickListener {
            if (current == Tab.FEED) collapse(false) else open(null)
        }
        inboxTab.setOnClickListener {
            if (current != Tab.INBOX) open(Intent(screen, Inbox::class.java))
        }
        you.setOnClickListener {
            if (current != Tab.YOU) {
                open(Intent(screen, Profile::class.java).putExtra(Profile.EXTRA_USER_ID, Session.CURRENT_USER_ID))
            }
        }
        shapeOutline()
        if (current != Tab.INBOX) watchUnread()
    }

    fun inset(bottom: Int) {
        bar.updateLayoutParams { height = dp(HEIGHT) + bottom }
        bar.setPadding(0, 0, 0, bottom)
    }

    fun collapse(value: Boolean) {
        if (value == collapsed) return
        collapsed = value
        bar.isClickable = !value
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, if (value) 1f else 0f).apply {
            duration = 350
            interpolator = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
            addUpdateListener { draw(it.animatedValue as Float) }
            start()
        }
    }

    fun release() {
        listener?.remove()
        inbox?.release()
    }

    private fun dp(value: Int) = (value * density).roundToInt()

    private fun draw(value: Float) {
        progress = value
        bar.invalidateOutline()
        feed.translationX = value * (dp(MARGIN) + dp(CIRCLE) / 2f - (feed.left + feed.width / 2f))
        feed.translationY = value * dp(3)
        feed.getChildAt(0).background.alpha = ((1f - value) * 255).roundToInt()
        feed.getChildAt(1).alpha = 1f - value
        listOf(inboxTab, you).forEach {
            it.alpha = 1f - value
            it.visibility = if (value == 1f) View.INVISIBLE else View.VISIBLE
        }
    }

    private fun shapeOutline() {
        bar.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                fun between(from: Int, to: Int) = (from + (to - from) * progress).roundToInt()
                val base = view.height - view.paddingBottom
                outline.setRoundRect(
                    between(0, dp(MARGIN)),
                    between(0, base - dp(MARGIN_BOTTOM) - dp(CIRCLE)),
                    between(view.width, dp(MARGIN) + dp(CIRCLE)),
                    between(view.height + dp(CORNER), base - dp(MARGIN_BOTTOM)),
                    between(dp(CORNER), dp(CIRCLE) / 2).toFloat()
                )
            }
        }
        bar.clipToOutline = true
    }

    private fun open(target: Intent?) {
        val home = Intent(screen, Display::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val still = ActivityOptionsCompat.makeCustomAnimation(screen, 0, 0).toBundle()
        screen.startActivities(listOfNotNull(home, target).toTypedArray(), still)
    }

    private fun watchUnread() {
        listener = FirebaseFirestore.getInstance().collection("tbl_users").document(Session.CURRENT_USER_ID)
            .addSnapshotListener { user, _ ->
                if (user == null) return@addSnapshotListener
                seenAt = user.getTimestamp("inbox_seen_at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDate()?.time ?: 0L
                showUnread()
            }
        inbox = InboxFeed({ screen.showError("load your inbox", it) }) { found, _ ->
            items = found
            showUnread()
        }
    }

    private fun showUnread() {
        val seen = seenAt ?: return
        val count = items.count { it.time > seen }
        val txtBadge = screen.findViewById<TextView>(R.id.txtNavBadgeAJS)
        txtBadge.text = if (count > 99) "99+" else count.toString()
        txtBadge.visibility = if (count == 0) View.GONE else View.VISIBLE
        inboxTab.contentDescription =
            if (count == 0) null else screen.resources.getQuantityString(R.plurals.inbox_new, count, count)
    }

    private companion object {
        const val HEIGHT = 74
        const val CIRCLE = 58
        const val CORNER = 22
        const val MARGIN = 14
        const val MARGIN_BOTTOM = 16
    }
}
