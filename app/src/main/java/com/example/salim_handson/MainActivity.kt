package com.example.salim_handson

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {
    private var selected: Destination? = null
    private var stamped: List<String>? = null
    private var original: String? = null
    private var originalMentions = emptyMap<String, String>()
    private var selectedImage: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_main)
        if (!requireUser()) return
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            insets
        }
        findViewById<ImageButton>(R.id.btnBackAJS).setOnClickListener { finish() }

        val conn = FirebaseFirestore.getInstance()
        val auth = FirebaseAuth.getInstance()
        val edtPost = findViewById<EditText>(R.id.edtPostAJS)
        val btnPost = findViewById<Button>(R.id.btnPostAJS)
        val placeLayout = findViewById<View>(R.id.placeLayoutAJS)
        val pickPlaceLayout = findViewById<View>(R.id.pickPlaceLayoutAJS)
        val txtUsername = findViewById<TextView>(R.id.txtUsernameAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        val places = destinations()
        val txtCount = findViewById<TextView>(R.id.txtCountAJS)
        val max = resources.getInteger(R.integer.post_max_length)
        val mentions = Mentions(edtPost, findViewById(R.id.mentionsLayoutAJS))
        val btnSelectImage = findViewById<View>(R.id.btnSelectImageAJS)
        val txtSelectImage = findViewById<TextView>(R.id.txtSelectImageAJS)
        val photoLayout = findViewById<View>(R.id.photoLayoutAJS)
        val stampPlace = findViewById<View>(R.id.stampPlaceAJS)
        val card = findViewById<PassLayout>(R.id.cardPostAJS)
        val body = findViewById<View>(R.id.cardBodyAJS)
        val airmail = findViewById<View>(R.id.viewAirmailAJS)
        val tear = findViewById<View>(R.id.viewTearAJS)
        val density = resources.displayMetrics.density
        val imgPreview = findViewById<ImageView>(R.id.imgPreviewAJS)
        val btnRemoveImage = findViewById<ImageButton>(R.id.btnRemoveImageAJS)

        fun showImage() {
            val uri = selectedImage
            val photo = uri != null
            card.postcard = photo
            airmail.visibility = if (photo) View.VISIBLE else View.GONE
            tear.visibility = if (photo) View.GONE else View.VISIBLE
            placeLayout.visibility = if (photo) View.GONE else View.VISIBLE
            photoLayout.visibility = if (photo) View.VISIBLE else View.GONE
            val side = ((if (photo) 10 else 16) * density).toInt()
            body.setPadding(side, side, side, ((if (photo) 10 else 5) * density).toInt())
            if (uri == null) {
                imgPreview.setImageDrawable(null)
                txtSelectImage.setText(R.string.add_photo)
            } else {
                Glide.with(this).load(uri).centerCrop().into(imgPreview)
                txtSelectImage.setText(R.string.change_photo)
            }
        }

        val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedImage = uri
                showImage()
            }
        }
        selectedImage = savedInstanceState?.getString(STATE_IMAGE)?.let { Uri.parse(it) }
        showImage()
        btnSelectImage.setOnClickListener { imagePicker.launch("image/*") }
        btnRemoveImage.setOnClickListener {
            selectedImage = null
            showImage()
        }

        txtCount.text = getString(R.string.char_count, edtPost.length(), max)
        edtPost.doAfterTextChanged {
            txtCount.text = getString(R.string.char_count, it?.length ?: 0, max)
        }

        val postId = intent.getStringExtra(EXTRA_POST_ID)
        original = savedInstanceState?.getString(STATE_ORIGINAL)

        selected = places.find { it.place == savedInstanceState?.getString(STATE_PLACE) }
        showPlace()

        fun busy(value: Boolean) {
            btnPost.isEnabled = !value
            placeLayout.isEnabled = !value
            pickPlaceLayout.isEnabled = !value
            edtPost.isEnabled = !value
            btnSelectImage.isEnabled = !value
            btnRemoveImage.isEnabled = !value
            stampPlace.isEnabled = !value
        }

        fun fail(message: String) {
            busy(false)
            showMessage(message)
        }

        fun savePost(post: String, uid: String, url: String?, place: String, mentioned: Map<String, String>) {
            val ref = conn.collection("tbl_posts").document()
            val batch = conn.batch()
            batch.set(
                ref, mapOf(
                    "post_id" to ref.id,
                    "user_id" to uid,
                    "content" to post,
                    "image_url" to url,
                    "timestamp" to FieldValue.serverTimestamp(),
                    "likes_count" to 0,
                    "comments_count" to 0,
                    "destination" to place,
                    "mentions" to mentioned,
                    "mentioned_ids" to mentioned.values.distinct()
                )
            )
            batch.update(
                conn.collection("tbl_users").document(uid),
                "travel_history", FieldValue.arrayUnion(place)
            )
            val app = applicationContext
            val history = stamped
            batch.commit()
                .addOnSuccessListener {
                    app.showMessage("Post Created", success = true, length = Toast.LENGTH_SHORT)
                }
                .addOnFailureListener {
                    app.showError("post your story", it)
                }
            if (history != null && place !in history && !isFinishing && !isDestroyed) {
                NewStamp.open(this, place, history, txtUsername.text.toString(), ref.id)
            }
            finish()
        }

        val user = auth.currentUser
        if (user != null) {
            val fallback = user.displayName?.takeIf { it.isNotBlank() } ?: "User"
            txtUsername.text = fallback
            txtInitials.showAvatar(fallback, user.uid)
            conn.collection("tbl_users").document(user.uid).get()
                .addOnSuccessListener { profile ->
                    profile.rememberPhoto()
                    val name = profile.getString("name")?.takeIf { it.isNotBlank() } ?: fallback
                    txtUsername.text = name
                    txtInitials.showAvatar(name, user.uid)
                    stamped = (profile.get("travel_history") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    showPlace()
                }
        }

        if (postId == null) {
            placeLayout.setOnClickListener { pickPlace(places) }
            pickPlaceLayout.setOnClickListener { pickPlace(places) }
            stampPlace.setOnClickListener { pickPlace(places) }
        } else {
            findViewById<TextView>(R.id.txtTitleAJS).setText(R.string.edit_story)
            findViewById<ImageButton>(R.id.btnBackAJS).contentDescription = getString(R.string.close_edit)
            btnPost.setText(R.string.save)
            placeLayout.isFocusable = false
            pickPlaceLayout.visibility = View.GONE
            findViewById<View>(R.id.actionsLayoutAJS).visibility = View.GONE
            findViewById<View>(R.id.txtHintAJS).visibility = View.GONE
            busy(true)

            fun missing(message: String) {
                showMessage(message)
                finish()
            }

            conn.collection("tbl_posts").document(postId).get()
                .addOnSuccessListener { found ->
                    if (!found.exists()) {
                        missing(getString(R.string.story_missing))
                        return@addOnSuccessListener
                    }
                    selected = places.find { it.place == found.getString("destination") }
                    originalMentions = found.mentions()
                    showPlace()
                    findViewById<TextView>(R.id.txtDateAJS).text = timeAgo(found)
                    if (original == null) {
                        original = found.getString("content").orEmpty()
                        edtPost.setText(original)
                        edtPost.setSelection(edtPost.length())
                    }
                    busy(false)
                }
                .addOnFailureListener {
                    showError("open this story", it)
                    finish()
                }
        }

        fun saveEdit(id: String, post: String) {
            val app = applicationContext
            if (post == original?.trim()?.collapseBreaks()) {
                finish()
                return
            }
            mentions.resolve(post, originalMentions) { mentioned ->
                conn.collection("tbl_posts").document(id)
                    .update(
                        mapOf(
                            "content" to post,
                            "mentions" to mentioned,
                            "mentioned_ids" to mentioned.values.distinct(),
                            "edited_at" to FieldValue.serverTimestamp()
                        )
                    )
                    .addOnSuccessListener {
                        app.showMessage("Post Updated", success = true, length = Toast.LENGTH_SHORT)
                    }
                    .addOnFailureListener {
                        app.showError("save your changes", it)
                    }
                finish()
            }
        }

        btnPost.setOnClickListener {
            val post = edtPost.text.toString().trim().collapseBreaks()
            val author = auth.currentUser
            val place = selected

            if (author == null) {
                fail("Please sign in first")
                return@setOnClickListener
            }
            if (post.isEmpty() && (postId != null || selectedImage == null)) {
                showMessage(
                    if (postId != null) "Enter a post" else "Enter a post or select an image",
                    length = Toast.LENGTH_SHORT
                )
                return@setOnClickListener
            }
            if (postId != null) {
                busy(true)
                saveEdit(postId, post)
                return@setOnClickListener
            }
            if (place == null) {
                showMessage("Pick a destination", length = Toast.LENGTH_SHORT)
                return@setOnClickListener
            }

            val uri = selectedImage
            if (uri != null) {
                val type = contentResolver.getType(uri)
                if (type == null || !type.startsWith("image/")) {
                    showMessage(getString(R.string.photo_invalid), length = Toast.LENGTH_SHORT)
                    return@setOnClickListener
                }
            }

            busy(true)
            mentions.resolve(post) { mentioned ->
                if (uri == null) {
                    savePost(post, author.uid, null, place.place, mentioned)
                    return@resolve
                }
                val app = applicationContext
                prepareImage(
                    uri,
                    onDone = { bytes ->
                        uploadImage(
                            bytes,
                            onDone = { url -> savePost(post, author.uid, url, place.place, mentioned) },
                            onFail = {
                                busy(false)
                                app.showError("upload your photo", it)
                            }
                        )
                    },
                    onFail = {
                        busy(false)
                        app.showError("prepare your photo", it)
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PLACE, selected?.place)
        outState.putString(STATE_ORIGINAL, original)
        outState.putString(STATE_IMAGE, selectedImage?.toString())
    }

    private fun showPlace() {
        val txtPlace = findViewById<TextView>(R.id.txtPlaceAJS)
        val txtProvince = findViewById<TextView>(R.id.txtProvinceAJS)
        val txtPickPlace = findViewById<TextView>(R.id.txtPickPlaceAJS)
        val txtHint = findViewById<TextView>(R.id.txtHintAJS)
        val txtStampPlace = findViewById<TextView>(R.id.txtStampPlaceAJS)
        val destination = selected
        val ink = ContextCompat.getColor(this, destination?.ink ?: R.color.tt_text_secondary)
        txtPlace.setTextColor(ink)
        txtProvince.setTextColor(ink)
        txtStampPlace.setTextColor(ink)
        val density = resources.displayMetrics.density
        (findViewById<View>(R.id.stampPlaceAJS).background.mutate() as GradientDrawable)
            .setStroke((2 * density).toInt(), ink, 6 * density, 4 * density)
        txtStampPlace.text = destination?.place ?: getString(R.string.where_to)
        if (destination == null) {
            txtPlace.setText(R.string.where_to)
            txtProvince.setText(R.string.pick_destination_prompt)
            txtPickPlace.setText(R.string.pick_place)
            txtHint.setText(R.string.hint_need_place)
            return
        }
        txtPlace.text = destination.place
        txtProvince.text = getString(R.string.place_sub, destination.province, destination.island)
        txtPickPlace.text = destination.place
        val hint = if (destination.place in stamped.orEmpty()) R.string.hint_has_stamp else R.string.hint_new_stamp
        txtHint.text = getString(hint, destination.place)
    }

    private fun pickPlace(places: List<Destination>) {
        val dialog = BottomSheetDialog(this)
        val sheet = layoutInflater.inflate(R.layout.layout_places, null)
        val edtSearch = sheet.findViewById<EditText>(R.id.edtSearchPlaceAJS)
        val placesLayout = sheet.findViewById<LinearLayout>(R.id.placesLayoutAJS)
        val txtNoPlace = sheet.findViewById<TextView>(R.id.txtNoPlaceAJS)

        fun show(query: String) {
            placesLayout.removeAllViews()
            val matches = places.filter {
                "${it.place} ${it.province} ${it.island}".contains(query, ignoreCase = true)
            }
            txtNoPlace.visibility = if (matches.isEmpty()) View.VISIBLE else View.GONE
            matches.forEach { destination ->
                val row = layoutInflater.inflate(R.layout.item_place, placesLayout, false)
                row.findViewById<View>(R.id.viewInkAJS).backgroundTintList =
                    ContextCompat.getColorStateList(this, destination.ink)
                row.findViewById<TextView>(R.id.txtPlaceNameAJS).text = destination.place
                row.findViewById<TextView>(R.id.txtPlaceSubAJS).text =
                    getString(R.string.place_sub, destination.province, destination.island)
                val txtStamped = row.findViewById<TextView>(R.id.txtStampedAJS)
                txtStamped.setTextColor(ContextCompat.getColor(this, destination.ink))
                txtStamped.visibility = if (destination.place in stamped.orEmpty()) View.VISIBLE else View.GONE
                row.setOnClickListener {
                    selected = destination
                    showPlace()
                    dialog.dismiss()
                }
                placesLayout.addView(row)
            }
        }

        edtSearch.doAfterTextChanged { show(it.toString().trim()) }
        show("")
        dialog.setContentView(sheet)
        sheet.updateLayoutParams { height = (resources.displayMetrics.heightPixels * 0.75f).toInt() }
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    companion object {
        const val EXTRA_POST_ID = "post_id"
        private const val STATE_PLACE = "place"
        private const val STATE_ORIGINAL = "original"
        private const val STATE_IMAGE = "image"
    }
}
