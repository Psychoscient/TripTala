package com.example.salim_handson

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ChooseUsername : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_choose_username)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            insets
        }

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            finish()
            return
        }
        val conn = FirebaseFirestore.getInstance()
        val edtUsername = findViewById<EditText>(R.id.edtUsernameAJS)
        val txtUsernameStatus = findViewById<TextView>(R.id.txtUsernameStatusAJS)
        val btnContinue = findViewById<Button>(R.id.btnContinueAJS)

        btnContinue.isEnabled = false
        edtUsername.watchUsername(txtUsernameStatus) { btnContinue.isEnabled = it }

        btnContinue.setOnClickListener {
            val username = edtUsername.text.toString()
            if (!Usernames.isValid(username)) return@setOnClickListener
            btnContinue.isEnabled = false
            val hasPassword = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
            val name = conn.collection("tbl_usernames").document(username)
            val profile = conn.collection("tbl_users").document(user.uid)

            fun fail(e: Exception) {
                btnContinue.isEnabled = true
                txtUsernameStatus.showIfTaken(username) { btnContinue.isEnabled = false }
                showError("save your username", e)
            }

            conn.runTransaction { transaction ->
                val holder = transaction.get(name)
                val free = !holder.exists() || holder.getString("user_id") == user.uid
                if (free) {
                    val saved = transaction.get(profile)
                    transaction.set(
                        name, mapOf(
                            "user_id" to user.uid,
                            "email" to (if (hasPassword) user.email.orEmpty() else "")
                        )
                    )
                    if (saved.exists()) {
                        transaction.update(profile, "username", username)
                    } else {
                        transaction.set(
                            profile, mapOf(
                                "user_id" to user.uid,
                                "name" to (user.displayName?.takeIf { it.isNotBlank() } ?: "User"),
                                "username" to username,
                                "profile_picture" to (user.photoUrl?.toString() ?: ""),
                                "cover_photo" to "",
                                "travel_history" to emptyList<String>(),
                                "email" to user.email.orEmpty(),
                                "contact" to "",
                                "role" to "User"
                            )
                        )
                    }
                }
                free
            }.addOnSuccessListener { free ->
                if (free) {
                    startActivity(Intent(this, Display::class.java))
                    finish()
                } else {
                    txtUsernameStatus.showStatus(getString(R.string.username_taken, username), R.color.tt_hibiscus_dark)
                }
            }.addOnFailureListener { e ->
                btnContinue.isEnabled = true
                showError("save your username", e)
            }
        }
    }
}
