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
            val mobileOk = isMobile(mobile)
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
            val strong = listOf(txtRuleLength, txtRuleNumber, txtRuleSpecial).showPasswordRules(password, passwordTried)
            val match = txtConfirmStatus.showPasswordMatch(password, confirm, passwordTried)
            return match && strong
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
                            "contact" to contact,
                            "role" to "User"
                        )
                    )
                    batch.set(
                        name, mapOf(
                            "user_id" to user.uid,
                            "email" to user.email.orEmpty()
                        )
                    )
                    batch.commit().addOnSuccessListener {
                        showMessage("Account Created Successfully", success = true, length = Toast.LENGTH_SHORT)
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
                        showError("create your account", e)
                    }
                }
                .addOnFailureListener { e ->
                    btnSignUp.isEnabled = true
                    if (e is FirebaseAuthUserCollisionException) {
                        takenEmail = email
                        goTo(1)
                        checkContact()
                    } else {
                        showError("create your account", e)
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

    companion object {
        private const val STATE_STEP = "step"
    }
}
