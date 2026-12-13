package com.example.salim_handson

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

object Session {
    val CURRENT_USER_ID: String
        get() = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
}

fun Activity.openHome(onFailure: () -> Unit) {
    fun open(screen: Class<out Activity>) {
        startActivity(Intent(this, screen))
        finish()
    }
    FirebaseFirestore.getInstance().collection("tbl_users").document(Session.CURRENT_USER_ID).get()
        .addOnSuccessListener { profile ->
            open(if (profile.getString("username").isNullOrEmpty()) ChooseUsername::class.java else Display::class.java)
        }
        .addOnFailureListener { e ->
            Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
            onFailure()
        }
}
