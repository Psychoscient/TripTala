package com.example.salim_handson

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.Property
import android.view.Gravity
import android.view.View
import android.view.ViewAnimationUtils
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

class SignIn : AppCompatActivity() {
    private val animators = mutableListOf<ValueAnimator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
        )
        setContentView(R.layout.activity_sign_in)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAJS)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.findViewById<View>(R.id.scrollSignInAJS)
                .setPadding(systemBars.left, 0, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            findViewById<View>(R.id.skyTopAJS).updateLayoutParams {
                height = (systemBars.top - (36 * resources.displayMetrics.density).roundToInt()).coerceAtLeast(0)
            }
            insets
        }

        val auth = FirebaseAuth.getInstance()
        val edtEmail = findViewById<EditText>(R.id.edtEmailAJS)
        val edtPassword = findViewById<EditText>(R.id.edtPasswordAJS)
        val btnLogin = findViewById<Button>(R.id.btnLoginAJS)
        val btnGoogle = findViewById<Button>(R.id.btnGoogleAJS)
        findViewById<ImageButton>(R.id.btnShowPasswordAJS).togglePassword(edtPassword)

        btnLogin.setOnClickListener {
            val login = edtEmail.text.toString().trim().removePrefix("@")
            val password = edtPassword.text.toString()
            if (login.isEmpty() || password.isEmpty()) {
                showMessage("Enter your email or username and password", length = Toast.LENGTH_SHORT)
                return@setOnClickListener
            }
            btnLogin.isEnabled = false

            fun fail(message: String) {
                btnLogin.isEnabled = true
                showMessage(message)
            }

            fun signIn(email: String) {
                auth.signInWithEmailAndPassword(email, password)
                    .addOnSuccessListener {
                        showMessage("Signed In", success = true, length = Toast.LENGTH_SHORT)
                        openHome { btnLogin.isEnabled = true }
                    }
                    .addOnFailureListener { e ->
                        if (e is FirebaseAuthInvalidCredentialsException || e is FirebaseAuthInvalidUserException) {
                            fail(getString(R.string.wrong_login))
                        } else {
                            btnLogin.isEnabled = true
                            showError("sign in", e)
                        }
                    }
            }

            if ("@" in login) {
                signIn(login)
                return@setOnClickListener
            }
            val username = login.lowercase(Locale.ROOT)
            if (!Usernames.isValid(username)) {
                fail(getString(R.string.wrong_login))
                return@setOnClickListener
            }
            FirebaseFirestore.getInstance().collection("tbl_usernames").document(username).get()
                .addOnSuccessListener { found ->
                    val email = found.getString("email")
                    when {
                        !found.exists() -> fail(getString(R.string.wrong_login))
                        email.isNullOrEmpty() -> fail(getString(R.string.use_google))
                        else -> signIn(email)
                    }
                }
                .addOnFailureListener { e ->
                    btnLogin.isEnabled = true
                    showError("sign in", e)
                }
        }

        btnGoogle.setOnClickListener {
            signInWithGoogle()
        }

        findViewById<View>(R.id.signUpLayoutAJS).setOnClickListener {
            startActivity(Intent(this, SignUp::class.java))
        }

        if (savedInstanceState == null && !opened && animationsOn()) {
            playSplash()
        }
        opened = true
    }

    override fun onDestroy() {
        animators.forEach {
            it.removeAllListeners()
            it.cancel()
        }
        super.onDestroy()
    }

    private fun animationsOn() =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    private fun setDarkStatusIcons(dark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = dark
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private fun animate(
        view: View,
        property: Property<View, Float>,
        duration: Long,
        curve: PathInterpolator,
        vararg frames: Pair<Float, Float>
    ): ObjectAnimator {
        val keyframes = frames.map { (fraction, value) ->
            Keyframe.ofFloat(fraction, value).apply { interpolator = curve }
        }
        val holder = PropertyValuesHolder.ofKeyframe(property, *keyframes.toTypedArray())
        return ObjectAnimator.ofPropertyValuesHolder(view, holder).apply {
            this.duration = duration
            interpolator = LinearInterpolator()
            animators.add(this)
        }
    }

    private fun after(duration: Long, action: () -> Unit) {
        val timer = ValueAnimator.ofFloat(0f, 1f)
        timer.duration = duration
        timer.doOnEnd { action() }
        animators.add(timer)
        timer.start()
    }

    private fun playSplash() {
        val splash = findViewById<FrameLayout>(R.id.splashLayoutAJS)
        val content = findViewById<View>(R.id.scrollSignInAJS)
        splash.isVisible = true
        content.visibility = View.INVISIBLE
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        setDarkStatusIcons(night != Configuration.UI_MODE_NIGHT_YES)

        val time = 2400L
        val ripple = PathInterpolator(0.15f, 0.6f, 0.35f, 1f)
        val bounce = PathInterpolator(0.2f, 0.9f, 0.25f, 1f)

        fun add(view: View, width: Float, height: Float) {
            splash.addView(
                view,
                FrameLayout.LayoutParams(dp(width).roundToInt(), dp(height).roundToInt(), Gravity.CENTER)
            )
        }

        listOf(
            R.color.tt_surf to 5f,
            R.color.tt_ocean to 4f,
            R.color.tt_surf to 3f,
            R.color.tt_sky to 3f
        ).forEachIndexed { index, (color, width) ->
            val ring = View(this)
            ring.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(width).roundToInt(), ContextCompat.getColor(this@SignIn, color))
            }
            ring.translationY = dp(72f)
            ring.alpha = 0f
            add(ring, 360f, 104f)
            val start = 0.13f + 0.12f * index
            animate(ring, View.ALPHA, time, ripple, 0f to 0f, start to 0f, start + 0.07f to 0.85f, start + 0.44f to 0f, 1f to 0f).start()
            animate(ring, View.SCALE_X, time, ripple, 0f to 0.22f, start to 0.22f, start + 0.44f to 1f, 1f to 1f).start()
            animate(ring, View.SCALE_Y, time, ripple, 0f to 0.22f, start to 0.22f, start + 0.44f to 1f, 1f to 1f).start()
        }

        listOf(
            floatArrayOf(-89.5f, 36.5f, 9f, -34f, -46f, -47f, -16f),
            floatArrayOf(88f, 40f, 8f, 30f, -52f, 42f, -18f),
            floatArrayOf(-65f, 67f, 6f, -46f, -14f, -64f, -5f),
            floatArrayOf(69f, 69f, 6f, 44f, -18f, 61f, -6f)
        ).forEach { values ->
            val (x, y, size, peakX, peakY) = values
            val endX = values[5]
            val endY = values[6]
            val drop = View(this)
            drop.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(this@SignIn, R.color.tt_surf))
            }
            drop.alpha = 0f
            add(drop, size, size)
            animate(drop, View.ALPHA, time, ripple, 0f to 0f, 0.11f to 0f, 0.14f to 1f, 0.24f to 1f, 0.34f to 0f, 1f to 0f).start()
            animate(drop, View.TRANSLATION_X, time, ripple, 0f to dp(x), 0.11f to dp(x), 0.24f to dp(x + peakX), 0.34f to dp(x + endX), 1f to dp(x + endX)).start()
            animate(drop, View.TRANSLATION_Y, time, ripple, 0f to dp(y), 0.11f to dp(y), 0.24f to dp(y + peakY), 0.34f to dp(y + endY), 1f to dp(y + endY)).start()
        }

        val body = ImageView(this).apply { setImageResource(R.drawable.ic_pass_body) }
        val star = ImageView(this).apply { setImageResource(R.drawable.ic_pass_star) }
        add(body, 152f, 152f)
        add(star, 152f, 152f)
        star.pivotX = dp(152f * 63.09f / 132f)
        star.pivotY = dp(152f * 52.31f / 132f)

        listOf(body, star).forEach { view ->
            view.alpha = 0f
            animate(view, View.ALPHA, time, bounce, 0f to 0f, 0.12f to 1f, 1f to 1f).start()
        }
        animate(body, View.SCALE_X, time, bounce, 0f to 0f, 0.12f to 1.16f, 0.17f to 0.95f, 0.22f to 1f, 1f to 1f).start()
        animate(body, View.SCALE_Y, time, bounce, 0f to 0f, 0.12f to 1.16f, 0.17f to 0.95f, 0.22f to 1f, 1f to 1f).start()
        animate(star, View.SCALE_X, time, bounce, 0f to 0f, 0.1f to 0f, 0.3f to 1.25f, 0.38f to 1f, 1f to 1f).start()
        animate(star, View.SCALE_Y, time, bounce, 0f to 0f, 0.1f to 0f, 0.3f to 1.25f, 0.38f to 1f, 1f to 1f).start()
        animate(star, View.ROTATION, time, bounce, 0f to -220f, 0.1f to -220f, 0.3f to 12f, 0.38f to 0f, 1f to 0f).start()

        after(2200) { reveal(splash, content) }
    }

    private fun reveal(splash: FrameLayout, content: View) {
        if (isDestroyed || !content.isAttachedToWindow) return
        val root = findViewById<FrameLayout>(R.id.mainAJS)
        val x = content.width / 2
        val y = content.height / 2
        val radius = hypot(x.toFloat(), y.toFloat())

        val edge = View(this)
        edge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(14f).roundToInt(), ContextCompat.getColor(this@SignIn, R.color.tt_surf))
        }
        val size = (radius * 2).roundToInt()
        root.addView(edge, FrameLayout.LayoutParams(size, size, Gravity.CENTER))

        val curve = PathInterpolator(0.5f, 0f, 0.3f, 1f)
        animate(edge, View.SCALE_X, 800, curve, 0f to 0f, 1f to 1f).start()
        animate(edge, View.SCALE_Y, 800, curve, 0f to 0f, 1f to 1f).start()
        animate(edge, View.ALPHA, 800, curve, 0f to 1f, 0.8f to 1f, 1f to 0f).start()

        content.visibility = View.VISIBLE
        setDarkStatusIcons(true)
        ViewAnimationUtils.createCircularReveal(content, x, y, 0f, radius).apply {
            duration = 800
            interpolator = curve
            start()
        }
        playEntrance()
        after(900) {
            splash.removeAllViews()
            splash.isVisible = false
            root.removeView(edge)
        }
    }

    private fun playEntrance() {
        val time = 2600L
        val curve = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
        val sun = findViewById<View>(R.id.imgSunAJS)
        val boat = findViewById<View>(R.id.imgBoatAJS)
        val title = findViewById<View>(R.id.imgTitleAJS)
        val stamp = findViewById<View>(R.id.stampLayoutAJS)
        val ticket = findViewById<View>(R.id.ticketLayoutAJS)

        val entrance = listOf(
            animate(sun, View.TRANSLATION_Y, time, curve, 0f to dp(130f), 0.5f to 0f, 1f to 0f),
            animate(boat, View.TRANSLATION_X, time, curve, 0f to dp(-420f), 0.06f to dp(-420f), 0.58f to dp(8f), 0.66f to 0f, 1f to 0f),
            animate(title, View.ALPHA, time, curve, 0f to 0f, 0.34f to 0f, 0.58f to 1f, 1f to 1f),
            animate(title, View.TRANSLATION_Y, time, curve, 0f to dp(34f), 0.34f to dp(34f), 0.58f to dp(-6f), 0.68f to 0f, 1f to 0f),
            animate(stamp, View.ALPHA, time, curve, 0f to 0f, 0.62f to 0f, 0.76f to 1f, 1f to 1f),
            animate(stamp, View.ROTATION, time, curve, 0f to -18f, 0.62f to -18f, 0.76f to -4f, 0.84f to -6f, 1f to -6f),
            animate(stamp, View.SCALE_X, time, curve, 0f to 1.9f, 0.62f to 1.9f, 0.76f to 0.94f, 0.84f to 1f, 1f to 1f),
            animate(stamp, View.SCALE_Y, time, curve, 0f to 1.9f, 0.62f to 1.9f, 0.76f to 0.94f, 0.84f to 1f, 1f to 1f),
            animate(ticket, View.TRANSLATION_Y, time, curve, 0f to dp(560f), 0.52f to dp(560f), 1f to 0f)
        )
        entrance.forEach {
            it.setCurrentFraction(0f)
            it.startDelay = 100
            it.start()
        }

        animate(boat, View.TRANSLATION_Y, 1200, PathInterpolator(0.42f, 0f, 0.58f, 1f), 0f to 0f, 1f to dp(5f)).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            startDelay = 2700
            start()
        }
    }

    private fun signInWithGoogle() {
        val button = findViewById<Button>(R.id.btnGoogleAJS)
        button.isEnabled = false
        lifecycleScope.launch {
            try {
                val option = GetSignInWithGoogleOption.Builder(
                    getString(R.string.default_web_client_id)
                ).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(option).build()
                val result = CredentialManager.create(this@SignIn)
                    .getCredential(this@SignIn, request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val firebaseCredential = GoogleAuthProvider.getCredential(token, null)
                    FirebaseAuth.getInstance()
                        .signInWithCredential(firebaseCredential)
                        .addOnSuccessListener { saveGoogleUser() }
                        .addOnFailureListener {
                            button.isEnabled = true
                            this@SignIn.showError("sign in with Google", it)
                        }
                } else {
                    button.isEnabled = true
                    this@SignIn.showError("sign in with Google", null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                button.isEnabled = true
                this@SignIn.showMessage("Sign-in cancelled", length = Toast.LENGTH_SHORT)
            } catch (e: NoCredentialException) {
                button.isEnabled = true
                this@SignIn.showMessage("Add a Google account to this phone first.")
            } catch (e: Exception) {
                button.isEnabled = true
                this@SignIn.showError("sign in with Google", e)
            }
        }
    }

    private fun saveGoogleUser() {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser ?: return
        val conn = FirebaseFirestore.getInstance()
        val ref = conn.collection("tbl_users").document(user.uid)
        conn.runTransaction { transaction ->
            val existing = transaction.get(ref)
            if (!existing.exists()) {
                transaction.set(
                    ref, mapOf(
                        "user_id" to user.uid,
                        "name" to (user.displayName?.takeIf { it.isNotBlank() } ?: "User"),
                        "profile_picture" to (user.photoUrl?.toString() ?: ""),
                        "travel_history" to emptyList<String>(),
                        "email" to (user.email ?: ""),
                        "contact" to ""
                    )
                )
            }
        }.addOnSuccessListener {
            openHome { findViewById<Button>(R.id.btnGoogleAJS).isEnabled = true }
        }.addOnFailureListener {
            auth.signOut()
            findViewById<Button>(R.id.btnGoogleAJS).isEnabled = true
            showError("set up your account", it)
        }
    }

    companion object {
        private var opened = false
    }
}
