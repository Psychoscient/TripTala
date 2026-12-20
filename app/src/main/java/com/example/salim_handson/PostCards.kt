package com.example.salim_handson

import android.content.Intent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.children
import com.bumptech.glide.Glide
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

class PostCards(private val screen: AppCompatActivity, private val profileId: String? = null) {
    private val conn = FirebaseFirestore.getInstance()
    private val authors = mutableMapOf<String, String>()
    private val liked = mutableSetOf<String>()

    fun show(vlayout: LinearLayout, document: DocumentSnapshot, places: List<Destination>) {
        val photo = document.getString("image_url")?.takeIf { it.isNotEmpty() }
        val layout = if (photo == null) R.layout.activity_post_template else R.layout.item_post_photo
        val template = screen.layoutInflater.inflate(layout, vlayout, false)
        val txtPlace = template.findViewById<TextView>(R.id.txtPlaceAJS)
        val txtProvince = template.findViewById<TextView>(R.id.txtProvinceAJS)
        val txtUsername = template.findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = template.findViewById<TextView>(R.id.txtInitialsAJS)

        val place = document.getString("destination").orEmpty()
        val destination = places.find { it.place == place }
        val ink = ContextCompat.getColor(screen, destination?.ink ?: R.color.tt_text_primary)
        txtPlace.text = place
        txtPlace.setTextColor(ink)
        txtProvince.text = destination?.let { screen.getString(R.string.place_sub, it.province, it.island) }.orEmpty()
        txtProvince.setTextColor(ink)

        if (photo != null) {
            Glide.with(screen).load(photo).centerCrop().into(template.findViewById<ImageView>(R.id.imgPostAJS))
            template.findViewById<View>(R.id.stampLayoutAJS).inkOutline(2.5f, ink)
            template.findViewById<View>(R.id.stampInnerLayoutAJS).inkOutline(1f, ink)
        }

        showCounts(template, document)
        template.findViewById<View>(R.id.txtLikesAJS).setOnClickListener {
            val post = template.tag as DocumentSnapshot
            Likes.toggle(screen, post.id, post.id in liked, post.getLong("likes_count")?.toInt() ?: 0)
            showHeart(template)
        }
        template.setOnClickListener {
            screen.startActivity(
                Intent(screen, PostDetails::class.java).putExtra(PostDetails.EXTRA_POST_ID, document.id)
            )
        }

        val userId = document.getString("user_id").orEmpty()
        if (userId != profileId) {
            listOf(txtUsername, txtInitials).forEach { view ->
                view.setOnClickListener { Profile.open(screen, userId) }
            }
        }
        val known = authors[userId]
        if (known != null) {
            showAuthor(template, userId, known)
        } else {
            conn.collection("tbl_users").whereEqualTo("user_id", userId).get()
                .addOnSuccessListener { found ->
                    found.documents.firstOrNull()?.rememberPhoto()
                    val name = found.documents.firstOrNull()?.getString("name")
                        ?.takeIf { it.isNotBlank() }
                    if (name != null) authors[userId] = name
                    showAuthor(template, userId, authors[userId] ?: "User")
                }
        }

        vlayout.addView(template)
    }

    fun rename(vlayout: LinearLayout, userId: String, name: String) {
        authors[userId] = name
        vlayout.children
            .filter { (it.tag as DocumentSnapshot).getString("user_id") == userId }
            .forEach { showAuthor(it, userId, name) }
    }

    private fun showAuthor(card: View, userId: String, name: String) {
        card.findViewById<TextView>(R.id.txtUsernameAJS).text = name
        card.findViewById<TextView>(R.id.txtInitialsAJS).showAvatar(name, userId)
    }

    fun showCounts(card: View, document: DocumentSnapshot) {
        card.tag = document
        showHeart(card)
        val txtContent = card.findViewById<TextView>(R.id.txtContentAJS)
        txtContent.showMentions(document, profileId)
        txtContent.visibility = if (document.getString("content").isNullOrBlank()) View.GONE else View.VISIBLE
        val txtComments = card.findViewById<TextView>(R.id.txtCommentsAJS)
        val comments = document.getLong("comments_count")?.toInt() ?: 0
        txtComments.text = comments.toString()
        txtComments.contentDescription =
            screen.resources.getQuantityString(R.plurals.comments_count, comments, comments)
        card.findViewById<TextView>(R.id.txtDateAJS).text = screen.dateLine(document)
    }

    fun showLikes(vlayout: LinearLayout, postIds: Set<String>) {
        liked.clear()
        liked.addAll(postIds)
        vlayout.children.forEach { showHeart(it) }
    }

    private fun showHeart(card: View) {
        val post = card.tag as DocumentSnapshot
        card.findViewById<TextView>(R.id.txtLikesAJS)
            .showLike(post.id, post.id in liked, post.getLong("likes_count")?.toInt() ?: 0)
    }
}
