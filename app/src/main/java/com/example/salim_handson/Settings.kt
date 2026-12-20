package com.example.salim_handson

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.util.Patterns
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

class Settings : AppCompatActivity() {
    private val conn = FirebaseFirestore.getInstance()
    private var listener: ListenerRegistration? = null
    private var sheet: BottomSheetDialog? = null
    private var name = ""
    private var username = ""
    private var contact = ""
    private var photo = ""
    private var uploading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_settings)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        findViewById<ImageButton>(R.id.btnBackAJS).setOnClickListener { finish() }

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            finish()
            return
        }
        val hasPassword = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        val nameLayout = findViewById<View>(R.id.nameLayoutAJS)
        val usernameLayout = findViewById<View>(R.id.usernameLayoutAJS)
        val contactLayout = findViewById<View>(R.id.contactLayoutAJS)
        val passwordLayout = findViewById<View>(R.id.passwordLayoutAJS)
        val photoLayout = findViewById<View>(R.id.photoLayoutAJS)

        findViewById<View>(R.id.cardAccountAJS).clipToOutline = true
        val emailLayout = findViewById<View>(R.id.emailLayoutAJS)
        findViewById<TextView>(R.id.txtEmailAJS).text = user.email.orEmpty()
        passwordLayout.isVisible = hasPassword
        if (!hasPassword) {
            findViewById<View>(R.id.imgEmailAJS).visibility = View.GONE
            emailLayout.background = null
            emailLayout.isClickable = false
        }
        val profileRows = listOfNotNull(
            photoLayout, nameLayout, usernameLayout, contactLayout, emailLayout.takeIf { hasPassword }
        )
        profileRows.forEach { it.isEnabled = false }

        listener = conn.collection("tbl_users").document(user.uid)
            .addSnapshotListener { profile, error ->
                if (profile == null) {
                    showError("load your settings", error)
                    return@addSnapshotListener
                }
                name = profile.getString("name").orEmpty()
                username = profile.getString("username").orEmpty()
                contact = profile.getString("contact").orEmpty()
                photo = profile.getString("profile_picture").orEmpty()
                profile.rememberPhoto()
                showProfile()
                profileRows.forEach { it.isEnabled = profile.exists() }
            }

        val photoPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) changePhoto(user.uid, uri)
        }
        photoLayout.setOnClickListener {
            when {
                uploading -> Unit
                photo.isEmpty() -> photoPicker.launch("image/*")
                else -> PopupMenu(this, it).apply {
                    menu.add(R.string.change_photo).setOnMenuItemClickListener {
                        photoPicker.launch("image/*")
                        true
                    }
                    menu.add(R.string.remove_photo).setOnMenuItemClickListener {
                        removePhoto(user.uid)
                        true
                    }
                    show()
                }
            }
        }
        nameLayout.setOnClickListener { editName(user.uid) }
        usernameLayout.setOnClickListener { editUsername(user, hasPassword) }
        contactLayout.setOnClickListener { editContact(user.uid) }
        if (hasPassword) emailLayout.setOnClickListener { editEmail(user) }
        passwordLayout.setOnClickListener { changePassword(user) }
    }

    override fun onDestroy() {
        listener?.remove()
        sheet?.dismiss()
        super.onDestroy()
    }

    private fun showProfile() {
        findViewById<TextView>(R.id.txtInitialsAJS).showAvatar(name.ifEmpty { username.ifEmpty { "User" } }, Session.CURRENT_USER_ID)
        findViewById<TextView>(R.id.txtPhotoAJS).setText(
            when {
                uploading -> R.string.photo_uploading
                photo.isEmpty() -> R.string.add_photo
                else -> R.string.change_photo
            }
        )
        findViewById<TextView>(R.id.txtNameAJS).text = name
        findViewById<TextView>(R.id.txtHandleAJS).text = getString(R.string.at_handle, username)
        val digits = contact.removePrefix("+63")
        findViewById<TextView>(R.id.txtContactAJS).text =
            if (digits.isEmpty()) getString(R.string.add_mobile)
            else getString(R.string.mobile_format, groupDigits(digits))
    }

    private fun openSheet(layout: Int): Pair<BottomSheetDialog, View>? {
        if (sheet?.isShowing == true) return null
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(layout, null)
        dialog.setContentView(view)
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        )
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
        sheet = dialog
        return dialog to view
    }

    private fun EditText.saveOnDone(button: Button) {
        setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE && button.isEnabled) button.performClick()
            action == EditorInfo.IME_ACTION_DONE
        }
    }

    private fun removePhoto(uid: String) {
        val app = applicationContext
        conn.collection("tbl_users").document(uid).update("profile_picture", "")
            .addOnSuccessListener {
                rememberPhoto(uid, "")
                app.showMessage(app.getString(R.string.photo_removed), success = true, length = Toast.LENGTH_SHORT)
            }
            .addOnFailureListener { app.showError("remove your photo", it) }
    }

    private fun changePhoto(uid: String, uri: Uri) {
        val type = contentResolver.getType(uri)
        if (type == null || !type.startsWith("image/")) {
            showMessage(getString(R.string.photo_invalid), length = Toast.LENGTH_SHORT)
            return
        }
        val app = applicationContext
        uploading = true
        showProfile()
        fun finished() {
            uploading = false
            if (!isDestroyed) showProfile()
        }
        prepareImage(
            uri,
            onDone = { bytes ->
                uploadImage(
                    bytes,
                    onDone = { url ->
                        val avatar = url.replace("/upload/", "/upload/c_fill,g_face,w_256,h_256/")
                        conn.collection("tbl_users").document(uid).update("profile_picture", avatar)
                            .addOnSuccessListener {
                                rememberPhoto(uid, avatar)
                                app.showMessage(app.getString(R.string.photo_updated), success = true, length = Toast.LENGTH_SHORT)
                                finished()
                            }
                            .addOnFailureListener {
                                app.showError("save your photo", it)
                                finished()
                            }
                    },
                    onFail = {
                        app.showError("upload your photo", it)
                        finished()
                    }
                )
            },
            onFail = {
                app.showError("prepare your photo", it)
                finished()
            }
        )
    }

    private fun update(uid: String, field: String, value: String, action: String) {
        val app = applicationContext
        conn.collection("tbl_users").document(uid).update(field, value)
            .addOnSuccessListener { app.showMessage("Saved", success = true, length = Toast.LENGTH_SHORT) }
            .addOnFailureListener { app.showError(action, it) }
    }

    private fun editName(uid: String) {
        val (dialog, view) = openSheet(R.layout.layout_edit_field) ?: return
        val edtValue = view.findViewById<EditText>(R.id.edtValueAJS)
        val btnSave = view.findViewById<Button>(R.id.btnSaveAJS)
        view.findViewById<TextView>(R.id.txtSheetTitleAJS).setText(R.string.change_name)
        view.findViewById<TextView>(R.id.txtPrefixAJS).visibility = View.GONE
        view.findViewById<TextView>(R.id.txtValueStatusAJS).setText(R.string.display_name_help)
        edtValue.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_PERSON_NAME or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS
        edtValue.setHint(R.string.display_name_hint)
        edtValue.setText(name)
        edtValue.setSelection(edtValue.length())
        edtValue.requestFocus()
        edtValue.saveOnDone(btnSave)

        btnSave.setOnClickListener {
            val value = edtValue.text.toString().trim().ifEmpty { username }
            if (value.isNotEmpty() && value != name) update(uid, "name", value, "change your name")
            dialog.dismiss()
        }
    }

    private fun editContact(uid: String) {
        val (dialog, view) = openSheet(R.layout.layout_edit_field) ?: return
        val edtValue = view.findViewById<EditText>(R.id.edtValueAJS)
        val txtStatus = view.findViewById<TextView>(R.id.txtValueStatusAJS)
        val btnSave = view.findViewById<Button>(R.id.btnSaveAJS)
        view.findViewById<TextView>(R.id.txtSheetTitleAJS).setText(R.string.change_mobile)
        view.findViewById<TextView>(R.id.txtPrefixAJS).setText(R.string.country_code)
        txtStatus.visibility = View.GONE
        edtValue.inputType = InputType.TYPE_CLASS_PHONE
        edtValue.setHint(R.string.mobile_hint)
        edtValue.groupMobileDigits()
        edtValue.setText(contact.removePrefix("+63"))
        edtValue.setSelection(edtValue.length())
        edtValue.requestFocus()
        edtValue.doAfterTextChanged { txtStatus.visibility = View.GONE }
        edtValue.saveOnDone(btnSave)

        btnSave.setOnClickListener {
            val digits = edtValue.text.toString().filter { it.isDigit() }
            if (!isMobile(digits)) {
                txtStatus.visibility = View.VISIBLE
                txtStatus.showStatus(getString(R.string.mobile_invalid), R.color.tt_hibiscus_dark)
                return@setOnClickListener
            }
            if ("+63$digits" != contact) update(uid, "contact", "+63$digits", "change your number")
            dialog.dismiss()
        }
    }

    private fun editUsername(user: FirebaseUser, hasPassword: Boolean) {
        val (dialog, view) = openSheet(R.layout.layout_edit_field) ?: return
        val edtValue = view.findViewById<EditText>(R.id.edtValueAJS)
        val txtStatus = view.findViewById<TextView>(R.id.txtValueStatusAJS)
        val btnSave = view.findViewById<Button>(R.id.btnSaveAJS)
        val old = username
        view.findViewById<TextView>(R.id.txtSheetTitleAJS).setText(R.string.change_username)
        view.findViewById<TextView>(R.id.txtPrefixAJS).setText(R.string.at_sign)
        view.findViewById<TextView>(R.id.txtNoteAJS).visibility = View.VISIBLE
        edtValue.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        edtValue.filters = arrayOf(InputFilter.LengthFilter(20))
        edtValue.setHint(R.string.username_hint)
        btnSave.isEnabled = false
        edtValue.watchUsername(txtStatus, old) { btnSave.isEnabled = it }
        edtValue.setText(old)
        edtValue.setSelection(edtValue.length())
        edtValue.requestFocus()
        edtValue.saveOnDone(btnSave)

        btnSave.setOnClickListener {
            val value = edtValue.text.toString()
            if (!Usernames.isValid(value) || value == old) return@setOnClickListener
            btnSave.isEnabled = false
            edtValue.isEnabled = false
            val names = conn.collection("tbl_usernames")
            val claim = names.document(value)
            conn.runTransaction { transaction ->
                val free = !transaction.get(claim).exists()
                if (free) {
                    val pending = if (old.isEmpty()) null
                    else transaction.get(names.document(old)).getString("pending_email")
                    val record = mutableMapOf(
                        "user_id" to user.uid,
                        "email" to (if (hasPassword) user.email.orEmpty() else "")
                    )
                    if (pending != null) record["pending_email"] = pending
                    if (old.isNotEmpty()) transaction.delete(names.document(old))
                    transaction.set(claim, record)
                    transaction.update(conn.collection("tbl_users").document(user.uid), "username", value)
                }
                free
            }.addOnSuccessListener { free ->
                if (free) {
                    dialog.dismiss()
                    showMessage("Username changed", success = true, length = Toast.LENGTH_SHORT)
                } else {
                    edtValue.isEnabled = true
                    txtStatus.showStatus(getString(R.string.username_taken, value), R.color.tt_hibiscus_dark)
                }
            }.addOnFailureListener { e ->
                edtValue.isEnabled = true
                btnSave.isEnabled = true
                showError("change your username", e)
            }
        }
    }

    private fun editEmail(user: FirebaseUser) {
        val (dialog, view) = openSheet(R.layout.layout_edit_field) ?: return
        val edtValue = view.findViewById<EditText>(R.id.edtValueAJS)
        val txtStatus = view.findViewById<TextView>(R.id.txtValueStatusAJS)
        val currentLayout = view.findViewById<View>(R.id.currentLayoutAJS)
        val edtCurrent = view.findViewById<EditText>(R.id.edtCurrentAJS)
        val txtCurrentStatus = view.findViewById<TextView>(R.id.txtCurrentStatusAJS)
        val btnSave = view.findViewById<Button>(R.id.btnSaveAJS)
        val old = user.email.orEmpty()
        var sent = false
        view.findViewById<TextView>(R.id.txtSheetTitleAJS).setText(R.string.change_email)
        view.findViewById<TextView>(R.id.txtPrefixAJS).visibility = View.GONE
        view.findViewById<ImageButton>(R.id.btnShowCurrentAJS)
            .togglePassword(edtCurrent, R.string.show_current, R.string.hide_current)
        txtStatus.visibility = View.GONE
        edtValue.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        edtValue.setHint(R.string.email_hint)
        edtValue.setText(old)
        edtValue.setSelection(edtValue.length())
        edtValue.requestFocus()
        edtValue.doAfterTextChanged { txtStatus.visibility = View.GONE }
        edtCurrent.doAfterTextChanged { txtCurrentStatus.visibility = View.GONE }
        edtValue.saveOnDone(btnSave)
        edtCurrent.saveOnDone(btnSave)

        fun busy(value: Boolean) {
            listOf(btnSave, edtValue, edtCurrent).forEach { it.isEnabled = !value }
        }

        fun wrong(status: TextView, field: EditText, message: Int) {
            busy(false)
            status.visibility = View.VISIBLE
            status.showStatus(getString(message), R.color.tt_hibiscus_dark)
            field.requestFocus()
        }

        fun fail(e: Exception) {
            busy(false)
            showError("change your email", e)
        }

        fun showSent(email: String) {
            sent = true
            currentLayout.visibility = View.GONE
            txtStatus.visibility = View.VISIBLE
            txtStatus.showStatus(getString(R.string.email_link_sent, email), R.color.tt_success)
            btnSave.setText(R.string.done)
            btnSave.isEnabled = true
        }

        fun send(email: String) {
            val claim = username.takeIf { it.isNotEmpty() }
                ?.let { conn.collection("tbl_usernames").document(it) }
            val saved: Task<String> = if (claim == null) {
                Tasks.forResult("")
            } else {
                conn.runTransaction { transaction ->
                    val previous = transaction.get(claim).getString("pending_email").orEmpty()
                    transaction.update(claim, "pending_email", email)
                    previous
                }
            }
            saved.addOnSuccessListener { previous ->
                user.verifyBeforeUpdateEmail(email)
                    .addOnSuccessListener { showSent(email) }
                    .addOnFailureListener { e ->
                        claim?.update("pending_email", previous.ifEmpty { FieldValue.delete() })
                        when (e) {
                            is FirebaseAuthRecentLoginRequiredException -> {
                                currentLayout.visibility = View.VISIBLE
                                wrong(txtCurrentStatus, edtCurrent, R.string.current_for_email)
                            }
                            is FirebaseAuthUserCollisionException -> wrong(txtStatus, edtValue, R.string.email_taken)
                            is FirebaseAuthInvalidCredentialsException ->
                                wrong(txtStatus, edtValue, R.string.email_invalid)
                            else -> fail(e)
                        }
                    }
            }.addOnFailureListener { e -> fail(e) }
        }

        btnSave.setOnClickListener {
            if (sent) {
                dialog.dismiss()
                return@setOnClickListener
            }
            val email = edtValue.text.toString().trim().lowercase(Locale.ROOT)
            val current = edtCurrent.text.toString()
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                wrong(txtStatus, edtValue, R.string.email_invalid)
                return@setOnClickListener
            }
            if (email == old) {
                dialog.dismiss()
                return@setOnClickListener
            }
            if (currentLayout.isVisible && current.isEmpty()) {
                wrong(txtCurrentStatus, edtCurrent, R.string.current_needed)
                return@setOnClickListener
            }
            busy(true)
            if (!currentLayout.isVisible) {
                send(email)
                return@setOnClickListener
            }
            user.reauthenticate(EmailAuthProvider.getCredential(old, current))
                .addOnSuccessListener { send(email) }
                .addOnFailureListener { e ->
                    if (e is FirebaseAuthInvalidCredentialsException) {
                        wrong(txtCurrentStatus, edtCurrent, R.string.current_wrong)
                    } else {
                        fail(e)
                    }
                }
        }
    }

    private fun changePassword(user: FirebaseUser) {
        val (dialog, view) = openSheet(R.layout.layout_change_password) ?: return
        val edtCurrent = view.findViewById<EditText>(R.id.edtCurrentAJS)
        val edtPassword = view.findViewById<EditText>(R.id.edtPasswordAJS)
        val edtConfirm = view.findViewById<EditText>(R.id.edtConfirmPasswordAJS)
        val txtCurrentStatus = view.findViewById<TextView>(R.id.txtCurrentStatusAJS)
        val txtConfirmStatus = view.findViewById<TextView>(R.id.txtConfirmStatusAJS)
        val btnSave = view.findViewById<Button>(R.id.btnSaveAJS)
        val rules = listOf<TextView>(
            view.findViewById(R.id.txtRuleLengthAJS),
            view.findViewById(R.id.txtRuleNumberAJS),
            view.findViewById(R.id.txtRuleSpecialAJS)
        )
        var tried = false

        view.findViewById<ImageButton>(R.id.btnShowCurrentAJS)
            .togglePassword(edtCurrent, R.string.show_current, R.string.hide_current)
        view.findViewById<ImageButton>(R.id.btnShowPasswordAJS).togglePassword(edtPassword)
        view.findViewById<ImageButton>(R.id.btnShowConfirmAJS)
            .togglePassword(edtConfirm, R.string.show_confirm, R.string.hide_confirm)

        fun check(): Boolean {
            val password = edtPassword.text.toString()
            val strong = rules.showPasswordRules(password, tried)
            val match = txtConfirmStatus.showPasswordMatch(password, edtConfirm.text.toString(), tried)
            return strong && match
        }

        fun busy(value: Boolean) {
            listOf(btnSave, edtCurrent, edtPassword, edtConfirm).forEach { it.isEnabled = !value }
        }

        fun wrongCurrent(message: Int) {
            txtCurrentStatus.visibility = View.VISIBLE
            txtCurrentStatus.showStatus(getString(message), R.color.tt_hibiscus_dark)
            edtCurrent.requestFocus()
        }

        fun fail(e: Exception) {
            busy(false)
            showError("change your password", e)
        }

        edtCurrent.doAfterTextChanged { txtCurrentStatus.visibility = View.GONE }
        edtPassword.doAfterTextChanged { check() }
        edtConfirm.doAfterTextChanged { check() }
        check()
        edtCurrent.requestFocus()
        edtConfirm.saveOnDone(btnSave)

        btnSave.setOnClickListener {
            tried = true
            val current = edtCurrent.text.toString()
            val password = edtPassword.text.toString()
            val ready = check()
            if (current.isEmpty()) {
                wrongCurrent(R.string.current_needed)
                return@setOnClickListener
            }
            if (!ready) {
                edtPassword.requestFocus()
                return@setOnClickListener
            }
            busy(true)
            user.reauthenticate(EmailAuthProvider.getCredential(user.email.orEmpty(), current))
                .addOnSuccessListener {
                    user.updatePassword(password)
                        .addOnSuccessListener {
                            dialog.dismiss()
                            showMessage("Password changed", success = true, length = Toast.LENGTH_SHORT)
                        }
                        .addOnFailureListener { e -> fail(e) }
                }
                .addOnFailureListener { e ->
                    if (e is FirebaseAuthInvalidCredentialsException) {
                        busy(false)
                        wrongCurrent(R.string.current_wrong)
                    } else {
                        fail(e)
                    }
                }
        }
    }
}
