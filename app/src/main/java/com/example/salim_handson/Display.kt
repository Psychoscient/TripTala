package com.example.salim_handson

import android.os.Bundle
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class Display : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_display)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val conn = FirebaseFirestore.getInstance()
        val txtLoggedInName = findViewById<TextView>(R.id.txtLoggedInNameAJS)
        val user = FirebaseAuth.getInstance().currentUser

        if (user != null) {
            val fallback = user.displayName?.takeIf { it.isNotBlank() } ?: "User"
            txtLoggedInName.text = fallback
            conn.collection("tbl_users").document(user.uid).get()
                .addOnSuccessListener { profile ->
                    txtLoggedInName.text = profile.getString("name")
                        ?.takeIf { it.isNotBlank() } ?: fallback
                }
        } else {
            txtLoggedInName.text = ""
        }
    }
}
