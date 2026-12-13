package com.example.salim_handson

import android.graphics.Color
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewFlipper
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestore

class SignUp : AppCompatActivity() {
    private var typing = false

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
            typing = insets.isVisible(WindowInsetsCompat.Type.ime())
            v.post { fitScreen() }
            insets
        }

        val auth = FirebaseAuth.getInstance()
        val conn = FirebaseFirestore.getInstance()
        val btnBack = findViewById<ImageButton>(R.id.btnBackAJS)
        val txtStep = findViewById<TextView>(R.id.txtStepAJS)
        val bars = listOf<View>(
            findViewById(R.id.barStepOneAJS),
            findViewById(R.id.barStepTwoAJS),
            findViewById(R.id.barStepThreeAJS)
        )
        val flipSteps = findViewById<ViewFlipper>(R.id.flipStepsAJS)
        val signInLayout = findViewById<View>(R.id.signInLayoutAJS)
        val txtPassName = findViewById<TextView>(R.id.txtPassNameAJS)
        val txtInitials = findViewById<TextView>(R.id.txtInitialsAJS)
        val edtUsername = findViewById<EditText>(R.id.edtUsernameAJS)
        val edtDisplayName = findViewById<EditText>(R.id.edtDisplayNameAJS)
        val edtEmail = findViewById<EditText>(R.id.edtEmailAJS)
        val edtContact = findViewById<EditText>(R.id.edtContactAJS)
        val edtPassword = findViewById<EditText>(R.id.edtPasswordAJS)
        val edtConfirmPassword = findViewById<EditText>(R.id.edtConfirmPasswordAJS)
        val txtUsernameStatus = findViewById<TextView>(R.id.txtUsernameStatusAJS)
        val txtEmailStatus = findViewById<TextView>(R.id.txtEmailStatusAJS)
        val txtContactStatus = findViewById<TextView>(R.id.txtContactStatusAJS)
        val txtRuleLength = findViewById<TextView>(R.id.txtRuleLengthAJS)
        val txtRuleNumber = findViewById<TextView>(R.id.txtRuleNumberAJS)
        val txtRuleSpecial = findViewById<TextView>(R.id.txtRuleSpecialAJS)
        val txtConfirmStatus = findViewById<TextView>(R.id.txtConfirmStatusAJS)
        val btnNextAccount = findViewById<Button>(R.id.btnNextAccountAJS)
        val btnNextContact = findViewById<Button>(R.id.btnNextContactAJS)
        val btnSignUp = findViewById<Button>(R.id.btnSignUpAJS)

        findViewById<ImageButton>(R.id.btnShowPasswordAJS).togglePassword(edtPassword)
        findViewById<ImageButton>(R.id.btnShowConfirmAJS)
            .togglePassword(edtConfirmPassword, R.string.show_confirm, R.string.hide_confirm)

        val firstFields = listOf(edtUsername, edtEmail, edtPassword)
        var usernameFree = false
        var takenEmail: String? = null
        var contactTried = false
        var passwordTried = false

        fun showStep(step: Int) {
            flipSteps.displayedChild = step
            txtStep.text = getString(R.string.step_format, step + 1, bars.size)
            bars.forEachIndexed { index, bar -> bar.isActivated = index <= step }
            fitScreen()
            btnBack.contentDescription = getString(if (step == 0) R.string.back else R.string.back_step)
        }

        fun goTo(step: Int) {
            showStep(step)
            firstFields[step].requestFocus()
        }

        fun mobileDigits() = edtContact.text.toString().filter { it.isDigit() }

        fun checkContact(): EditText? {
            val email = edtEmail.text.toString().trim()
            val taken = email.equals(takenEmail, ignoreCase = true)
            val emailOk = Patterns.EMAIL_ADDRESS.matcher(email).matches() && !taken
            val mobile = mobileDigits()
            val mobileOk = mobile.length == 10 && mobile.startsWith("9")
            txtEmailStatus.isVisible = taken || (contactTried && !emailOk)
            txtEmailStatus.showStatus(
                getString(if (taken) R.string.email_taken else R.string.email_invalid),
                R.color.tt_hibiscus_dark
            )
            txtContactStatus.isVisible = contactTried && !mobileOk
            txtContactStatus.showStatus(getString(R.string.mobile_invalid), R.color.tt_hibiscus_dark)
            return when {
                !emailOk -> edtEmail
                !mobileOk -> edtContact
                else -> null
            }
        }

        fun checkPasswords(): Boolean {
            val password = edtPassword.text.toString()
            val confirm = edtConfirmPassword.text.toString()
            val rules = listOf(
                Triple(txtRuleLength, R.string.rule_length, password.length >= 8),
                Triple(txtRuleNumber, R.string.rule_number, password.any { it.isDigit() }),
                Triple(
                    txtRuleSpecial,
                    R.string.rule_special,
                    password.any { !it.isLetterOrDigit() && !it.isWhitespace() })
            )
            rules.forEach { (view, label, met) ->
                val rule = getString(label)
                when {
                    met -> view.showStatus(rule, R.color.tt_success)
                    passwordTried -> view.showStatus(rule, R.color.tt_hibiscus_dark)
                    else -> view.showStatus(rule, R.color.tt_text_secondary, R.drawable.ic_dot)
                }
                view.contentDescription = getString(if (met) R.string.rule_met else R.string.rule_unmet, rule)
            }
            val match = confirm.isNotEmpty() && confirm == password
            txtConfirmStatus.isVisible = confirm.isNotEmpty() || passwordTried
            when {
                confirm.isEmpty() -> txtConfirmStatus.showStatus(
                    getString(R.string.password_retype), R.color.tt_hibiscus_dark
                )
                match -> txtConfirmStatus.showStatus(getString(R.string.passwords_match), R.color.tt_success)
                else -> txtConfirmStatus.showStatus(getString(R.string.passwords_differ), R.color.tt_hibiscus_dark)
            }
            return match && rules.all { it.third }
        }

        fun showPass() {
            val name = edtDisplayName.text.toString().trim().ifEmpty { edtUsername.text.toString() }
            val words = name.split(Regex("\\s+")).filter { it.isNotEmpty() }
            txtPassName.text = name.ifEmpty { getString(R.string.pass_name_empty) }
            txtInitials.text = when (words.size) {
                0 -> getString(R.string.pass_initials_empty)
                1 -> words.first().take(1).uppercase()
                else -> (words.first().take(1) + words.last().take(1)).uppercase()
            }
        }

        edtUsername.watchUsername(txtUsernameStatus) { usernameFree = it }
        edtUsername.doAfterTextChanged { showPass() }
        edtDisplayName.doAfterTextChanged { showPass() }
        edtContact.groupMobileDigits()
        edtEmail.doAfterTextChanged { checkContact() }
        edtContact.doAfterTextChanged { checkContact() }
        edtPassword.doAfterTextChanged { checkPasswords() }
        edtConfirmPassword.doAfterTextChanged { checkPasswords() }
        checkPasswords()
        showStep(savedInstanceState?.getInt(STATE_STEP) ?: 0)

        btnNextAccount.setOnClickListener {
            if (usernameFree) {
                goTo(1)
                return@setOnClickListener
            }
            if (edtUsername.text.isEmpty()) {
                txtUsernameStatus.showStatus(getString(R.string.username_needed), R.color.tt_hibiscus_dark)
            }
            edtUsername.requestFocus()
        }

        btnNextContact.setOnClickListener {
            contactTried = true
            val wrong = checkContact()
            if (wrong == null) goTo(2) else wrong.requestFocus()
        }

        btnSignUp.setOnClickListener {
            passwordTried = true
            if (!checkPasswords()) return@setOnClickListener
            val username = edtUsername.text.toString()
            if (!Usernames.isValid(username) || !usernameFree) {
                goTo(0)
                return@setOnClickListener
            }
            contactTried = true
            val wrong = checkContact()
            if (wrong != null) {
                showStep(1)
                wrong.requestFocus()
                return@setOnClickListener
            }
            val displayName = edtDisplayName.text.toString().trim().ifEmpty { username }
            val email = edtEmail.text.toString().trim()
            val contact = "+63" + mobileDigits()
            val password = edtPassword.text.toString()
            btnSignUp.isEnabled = false
            auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener { result ->
                    val user = result.user ?: return@addOnSuccessListener
                    val name = conn.collection("tbl_usernames").document(username)
                    val batch = conn.batch()
                    batch.set(
                        conn.collection("tbl_users").document(user.uid), mapOf(
                            "user_id" to user.uid,
                            "name" to displayName,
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
                            txtUsernameStatus.showIfTaken(username) {
                                usernameFree = false
                                goTo(0)
                            }
                        }
                        Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
                .addOnFailureListener { e ->
                    btnSignUp.isEnabled = true
                    if (e is FirebaseAuthUserCollisionException) {
                        takenEmail = email
                        goTo(1)
                        checkContact()
                    } else {
                        Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
        }

        onBackPressedDispatcher.addCallback(this) {
            if (flipSteps.displayedChild == 0) finish() else goTo(flipSteps.displayedChild - 1)
        }
        btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        signInLayout.setOnClickListener { finish() }
    }

    private fun fitScreen() {
        val root = findViewById<View>(R.id.mainAJS)
        val density = resources.displayMetrics.density
        val room = (root.height - root.paddingTop - root.paddingBottom) / density
        val step = findViewById<ViewFlipper>(R.id.flipStepsAJS).displayedChild
        findViewById<View>(R.id.imgBandAJS).isVisible = step == 0 && !typing && room >= 700
        findViewById<View>(R.id.nameLayoutAJS).isVisible = !typing
        findViewById<View>(R.id.txtStepWhoAJS).isVisible = !typing
        findViewById<View>(R.id.txtStepReachAJS).isVisible = !typing
        findViewById<View>(R.id.txtStepSecureAJS).isVisible = !typing
        findViewById<View>(R.id.txtDisplayHelpAJS).isVisible = !typing
        findViewById<View>(R.id.signInLayoutAJS).isVisible = step == 0 && !typing
        findViewById<View>(R.id.cardSignUpAJS).updatePadding(top = if (typing) (8 * density).toInt() else 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, findViewById<ViewFlipper>(R.id.flipStepsAJS).displayedChild)
    }

    private fun EditText.groupMobileDigits() {
        doAfterTextChanged { text ->
            if (text == null) return@doAfterTextChanged
            val typed = text.toString()
            val all = typed.filter { it.isDigit() }
            var skipped = 0
            while (all.startsWith("63", skipped) || all.startsWith("0", skipped)) {
                skipped += if (all[skipped] == '0') 1 else 2
            }
            val digits = all.drop(skipped).take(10)
            val grouped = listOf(digits.take(3), digits.drop(3).take(3), digits.drop(6))
                .filter { it.isNotEmpty() }
                .joinToString(" ")
            if (grouped == typed) return@doAfterTextChanged
            val before = (typed.take(selectionStart.coerceAtLeast(0)).count { it.isDigit() } - skipped)
                .coerceIn(0, digits.length)
            text.replace(0, text.length, grouped)
            var cursor = 0
            var passed = 0
            while (passed < before) {
                if (grouped[cursor].isDigit()) passed++
                cursor++
            }
            setSelection(cursor.coerceAtMost(length()))
        }
    }

    companion object {
        private const val STATE_STEP = "step"
    }
}
