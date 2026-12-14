package com.example.salim_handson

import android.content.Intent
import android.graphics.Outline
import android.util.Log
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class Menu(private val screen: AppCompatActivity, private val beforeSignOut: () -> Unit) {
    private val drawer = screen.findViewById<DrawerLayout>(R.id.mainAJS)
    private val panel = screen.findViewById<View>(R.id.menuLayoutAJS)
    private val listener: ListenerRegistration
    private val inbox: InboxFeed
    private var inboxItems = emptyList<InboxItem>()
    private var seenAt: Long? = null

    init {
        roundCorners()
        val back = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = drawer.closeDrawer(panel)
        }
        screen.onBackPressedDispatcher.addCallback(screen, back)
        drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                back.isEnabled = slideOffset > 0f
            }
        })

        val uid = Session.CURRENT_USER_ID
        val fallback = FirebaseAuth.getInstance().currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "User"
        showUser(uid, fallback, "", emptyList())
        listener = FirebaseFirestore.getInstance().collection("tbl_users").document(uid)
            .addSnapshotListener { user, error ->
                if (user == null) {
                    screen.showError("load your menu", error)
                    return@addSnapshotListener
                }
                showUser(
                    uid,
                    user.getString("name")?.takeIf { it.isNotBlank() } ?: fallback,
                    user.getString("username").orEmpty(),
                    (user.get("travel_history") as? List<*>)?.filterIsInstance<String>().orEmpty()
                )
                seenAt = user.getTimestamp("inbox_seen_at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDate()?.time ?: 0L
                showUnread()
            }
        inbox = InboxFeed({ screen.showError("load your inbox", it) }) { items, _ ->
            inboxItems = items
            showUnread()
        }

        screen.findViewById<View>(R.id.txtInboxAJS).setOnClickListener { openInbox() }
        screen.findViewById<View>(R.id.txtMyPassAJS).setOnClickListener { openProfile(false) }
        screen.findViewById<View>(R.id.txtMyStoriesAJS).setOnClickListener { openProfile(true) }
        screen.findViewById<View>(R.id.txtSettingsAJS).setOnClickListener { openSettings() }
        screen.findViewById<View>(R.id.txtSignOutAJS).setOnClickListener { signOut(it) }
    }

    fun open() = drawer.openDrawer(panel)

    fun inset(top: Int, bottom: Int) {
        screen.findViewById<View>(R.id.menuSkyAJS).updateLayoutParams { height = top }
        panel.setPadding(0, 0, 0, bottom)
    }

    fun release() {
        listener.remove()
        inbox.release()
    }

    private fun showUser(uid: String, name: String, username: String, history: List<String>) {
        screen.findViewById<TextView>(R.id.txtMenuNameAJS).text = name
        screen.findViewById<TextView>(R.id.txtMenuInitialsAJS).showAvatar(name, uid)

        val txtHandle = screen.findViewById<TextView>(R.id.txtMenuHandleAJS)
        txtHandle.text = screen.getString(R.string.at_handle, username)
        txtHandle.visibility = if (username.isEmpty()) View.GONE else View.VISIBLE

        val stamped = screen.destinations().filter { it.place in history }
        screen.findViewById<TextView>(R.id.txtMenuStampedAJS).text =
            screen.resources.getQuantityString(R.plurals.places_on_pass, stamped.size, stamped.size)
        mapOf(
            "Luzon" to R.id.txtMenuLuzonAJS,
            "Visayas" to R.id.txtMenuVisayasAJS,
            "Mindanao" to R.id.txtMenuMindanaoAJS
        ).forEach { (island, id) ->
            screen.findViewById<TextView>(id).text =
                screen.getString(R.string.island_count, island, stamped.count { it.island == island })
        }
    }

    private fun showUnread() {
        val seen = seenAt ?: return
        val count = inboxItems.count { it.time > seen }
        val txtCount = screen.findViewById<TextView>(R.id.txtInboxCountAJS)
        txtCount.text = if (count > 99) "99+" else count.toString()
        txtCount.visibility = if (count == 0) View.GONE else View.VISIBLE
        screen.findViewById<View>(R.id.txtInboxAJS).contentDescription =
            if (count == 0) null else screen.resources.getQuantityString(R.plurals.inbox_new, count, count)
    }

    private fun openInbox() {
        drawer.closeDrawer(panel, false)
        screen.startActivity(Intent(screen, Inbox::class.java))
    }

    private fun openProfile(stories: Boolean) {
        drawer.closeDrawer(panel, false)
        screen.startActivity(
            Intent(screen, Profile::class.java)
                .putExtra(Profile.EXTRA_USER_ID, Session.CURRENT_USER_ID)
                .putExtra(Profile.EXTRA_STORIES, stories)
        )
    }

    private fun openSettings() {
        drawer.closeDrawer(panel, false)
        screen.startActivity(Intent(screen, Settings::class.java))
    }

    private fun signOut(button: View) {
        button.isEnabled = false
        release()
        beforeSignOut()
        FirebaseAuth.getInstance().signOut()
        screen.lifecycleScope.launch {
            try {
                CredentialManager.create(screen).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: ClearCredentialException) {
                Log.w("TripTala", "Couldn't clear the Google session", e)
            }
            screen.startActivity(
                Intent(screen, SignIn::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }

    private fun roundCorners() {
        val radius = 24 * screen.resources.displayMetrics.density
        panel.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(-radius.roundToInt(), 0, view.width, view.height, radius)
            }
        }
        panel.clipToOutline = true
    }
}
