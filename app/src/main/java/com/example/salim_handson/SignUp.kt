package com.example.salim_handson

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class SignUp : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_sign_up)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            insets
        }
        findViewById<ImageButton>(R.id.btnBackAJS).setOnClickListener { finish() }
        findViewById<View>(R.id.cardSignUpAJS).clipToOutline = true

        val auth = FirebaseAuth.getInstance()
        val conn = FirebaseFirestore.getInstance()
        val edtFullName = findViewById<EditText>(R.id.edtFullNameAJS)
        val edtEmail = findViewById<EditText>(R.id.edtEmailAJS)
        val edtContact = findViewById<EditText>(R.id.edtContactAJS)
        val edtPassword = findViewById<EditText>(R.id.edtPasswordAJS)
        val edtConfirmPassword = findViewById<EditText>(R.id.edtConfirmPasswordAJS)
        val btnSignUp = findViewById<Button>(R.id.btnSignUpAJS)
        val txtPassName = findViewById<TextView>(R.id.txtPassNameAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        val edtUsername = findViewById<EditText>(R.id.edtUsernameAJS)

        val txtUsernameStatus = findViewById<TextView>(R.id.txtUsernameStatusAJS)
        val txtPasswordStatus = findViewById<TextView>(R.id.txtPasswordStatusAJS)
        val txtConfirmStatus = findViewById<TextView>(R.id.txtConfirmStatusAJS)
        var usernameFree = false

        edtUsername.watchUsername(txtUsernameStatus) { usernameFree = it }

        fun checkPasswords() {
            val password = edtPassword.text.toString()
            val confirm = edtConfirmPassword.text.toString()
            val missing = missingFromPassword(password)
            when {
                password.isEmpty() -> txtPasswordStatus.showStatus(
                    getString(R.string.password_rules), R.color.tt_text_secondary
                )
                missing.isNotEmpty() -> txtPasswordStatus.showStatus(
                    getString(R.string.password_missing, missing.joinToString(", ")), R.color.tt_hibiscus_dark
                )
                else -> txtPasswordStatus.showStatus(getString(R.string.password_good), R.color.tt_success)
            }
            txtConfirmStatus.isVisible = confirm.isNotEmpty()
            if (confirm == password) {
                txtConfirmStatus.showStatus(getString(R.string.passwords_match), R.color.tt_success)
            } else {
                txtConfirmStatus.showStatus(getString(R.string.passwords_differ), R.color.tt_hibiscus_dark)
            }
        }

        edtPassword.doAfterTextChanged { checkPasswords() }
        edtConfirmPassword.doAfterTextChanged { checkPasswords() }

        edtFullName.doAfterTextChanged { text ->
            val name = text.toString().trim()
            val words = name.split(Regex("\\s+")).filter { it.isNotEmpty() }
            txtPassName.text = name.ifEmpty { getString(R.string.pass_name_empty) }
            txtInitials.text = when (words.size) {
                0 -> getString(R.string.pass_initials_empty)
                1 -> words.first().take(1).uppercase()
                else -> (words.first().take(1) + words.last().take(1)).uppercase()
            }
        }

        btnSignUp.setOnClickListener {
            val fullname = edtFullName.text.toString().trim()
            val email = edtEmail.text.toString().trim()
            val contact = edtContact.text.toString().trim()
            val password = edtPassword.text.toString()
            if (fullname.isEmpty() || email.isEmpty() || contact.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Fill in all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val username = edtUsername.text.toString()
            if (!Usernames.isValid(username) || !usernameFree) {
                Toast.makeText(this, "Choose an available username", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (missingFromPassword(password).isNotEmpty()) {
                Toast.makeText(this, getString(R.string.password_rules), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (password != edtConfirmPassword.text.toString()) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            btnSignUp.isEnabled = false
            auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener { result ->
                    val user = result.user ?: return@addOnSuccessListener
                    val name = conn.collection("tbl_usernames").document(username)
                    val batch = conn.batch()
                    batch.set(
                        conn.collection("tbl_users").document(user.uid), mapOf(
                            "user_id" to user.uid,
                            "name" to fullname,
                            "username" to username,
                            "profile_picture" to "",
                            "cover_photo" to "",
                            "travel_history" to emptyList<String>(),
                            "email" to email,
                            "contact" to contact
                        )
                    )
                    batch.set(
                        name, mapOf(
                            "user_id" to user.uid,
                            "email" to user.email.orEmpty()
                        )
                    )
                    batch.commit().addOnSuccessListener {
                        Toast.makeText(this, "Account Created Successfully", Toast.LENGTH_SHORT).show()
                        auth.signOut()
                        finish()
                    }.addOnFailureListener { e ->
                        user.delete().addOnCompleteListener { deleted ->
                            if (!deleted.isSuccessful) auth.signOut()
                            btnSignUp.isEnabled = true
                            txtUsernameStatus.showIfTaken(username) { usernameFree = false }
                        }
                        Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
                .addOnFailureListener { e ->
                    btnSignUp.isEnabled = true
                    Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }

        findViewById<View>(R.id.signInLayoutAJS).setOnClickListener { finish() }
    }

    private fun missingFromPassword(password: String) = listOfNotNull(
        getString(R.string.need_length).takeIf { password.length < 8 },
        getString(R.string.need_number).takeIf { password.none { it.isDigit() } },
        getString(R.string.need_special).takeIf {
            password.none { !it.isLetterOrDigit() && !it.isWhitespace() }
        }
    )
}
