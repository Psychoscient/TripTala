package com.example.salim_handson

import android.app.Activity
import android.content.Intent
import android.util.Log
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

object Session {
    val CURRENT_USER_ID: String
        get() = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
}

fun Activity.requireUser(): Boolean {
    if (Session.CURRENT_USER_ID.isNotEmpty()) return true
    startActivity(
        Intent(this, SignIn::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    )
    finish()
    return false
}

fun Activity.openHome(onFailure: () -> Unit) {
    fun open(screen: Class<out Activity>) {
        startActivity(Intent(this, screen))
        finish()
    }
    FirebaseFirestore.getInstance().collection("tbl_users").document(Session.CURRENT_USER_ID).get()
        .addOnSuccessListener { profile ->
            syncEmail(profile)
            open(if (profile.getString("username").isNullOrEmpty()) ChooseUsername::class.java else Display::class.java)
        }
        .addOnFailureListener { e ->
            showError("load your account", e)
            onFailure()
        }
}

private fun syncEmail(profile: DocumentSnapshot) {
    val user = FirebaseAuth.getInstance().currentUser ?: return
    val email = user.email ?: return
    if (user.providerData.none { it.providerId == EmailAuthProvider.PROVIDER_ID }) return
    if (!profile.exists() || profile.getString("email").equals(email, ignoreCase = true)) return

    val conn = FirebaseFirestore.getInstance()
    val batch = conn.batch()
    batch.update(profile.reference, "email", email)
    val username = profile.getString("username").orEmpty()
    if (username.isNotEmpty()) {
        batch.update(
            conn.collection("tbl_usernames").document(username),
            mapOf(
                "email" to email,
                "pending_email" to FieldValue.delete()
            )
        )
    }
    batch.commit().addOnFailureListener { Log.w("TripTala", "Couldn't save your new email", it) }
}
