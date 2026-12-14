package com.example.salim_handson

import android.animation.ValueAnimator
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.roundToInt

class FeedSearch(private val screen: AppCompatActivity, private val onChange: () -> Unit) {
    private val density = screen.resources.displayMetrics.density
    private val bar = screen.findViewById<View>(R.id.searchLayoutAJS)
    private val input = screen.findViewById<EditText>(R.id.edtSearchAJS)
    private val btnClear = screen.findViewById<ImageButton>(R.id.btnClearSearchAJS)
    private val barShape = shape(R.color.tt_surface)
    private val plusShape = shape(R.color.tt_hibiscus)
    private val people = mutableMapOf<String, String>()
    private var pending: Runnable? = null
    private var animator: ValueAnimator? = null
    private var collapsed = false
    private var progress = 0f
    var query = ""
        private set

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            input.text.clear()
            dismiss()
        }
    }

    init {
        screen.onBackPressedDispatcher.addCallback(screen, back)
        bar.background = barShape
        screen.findViewById<View>(R.id.btnNewPostAJS).background = plusShape
        round(0f)

        input.doAfterTextChanged {
            val typed = it.toString().trim()
            showClear()
            pending?.let { task -> input.removeCallbacks(task) }
            pending = Runnable { apply(typed) }.also { task ->
                if (typed.isEmpty()) task.run() else input.postDelayed(task, 250)
            }
        }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) dismiss()
            action == EditorInfo.IME_ACTION_SEARCH
        }
        screen.findViewById<View>(R.id.btnSearchAJS).setOnClickListener {
            collapse(false)
            if (input.width > 0) type() else input.postDelayed({ type() }, DURATION)
        }
        btnClear.setOnClickListener { input.text.clear() }
    }

    fun matches(post: DocumentSnapshot, places: List<Destination>): Boolean {
        val place = post.getString("destination").orEmpty()
        return listOf(
            place,
            places.find { it.place == place }?.province.orEmpty(),
            people[post.getString("user_id").orEmpty()].orEmpty(),
            post.getString("content").orEmpty()
        ).any { it.contains(query, ignoreCase = true) }
    }

    fun collapse(value: Boolean) {
        if (value && input.hasFocus()) dismiss()
        if (value == collapsed) return
        collapsed = value
        showClear()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, if (value) 1f else 0f).apply {
            duration = DURATION
            interpolator = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
            addUpdateListener { draw(it.animatedValue as Float) }
            start()
        }
    }

    private fun apply(typed: String) {
        if (typed == query) return
        if (query.isEmpty()) loadPeople()
        query = typed
        back.isEnabled = query.isNotEmpty()
        onChange()
    }

    private fun loadPeople() {
        FirebaseFirestore.getInstance().collection("tbl_users").get()
            .addOnSuccessListener { found ->
                found.forEach { user ->
                    people[user.getString("user_id").orEmpty()] =
                        "${user.getString("name").orEmpty()} @${user.getString("username").orEmpty()}"
                }
                if (query.isNotEmpty()) onChange()
            }
            .addOnFailureListener { screen.showError("search travelers", it) }
    }

    private fun type() {
        input.requestFocus()
        keyboard().show(WindowInsetsCompat.Type.ime())
    }

    private fun dismiss() {
        input.clearFocus()
        keyboard().hide(WindowInsetsCompat.Type.ime())
    }

    private fun keyboard() = WindowCompat.getInsetsController(screen.window, input)

    private fun showClear() {
        btnClear.visibility = if (collapsed || input.text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun draw(value: Float) {
        progress = value
        val width = (bar.parent as View).width
        fun between(from: Int, to: Int) = (from + (to - from) * value).roundToInt()
        bar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = between(dp(SIDE), width - dp(SIZE * 2 + EDGE))
            marginEnd = between(dp(SIDE), dp(EDGE + SIZE))
        }
        round(value)
        input.alpha = 1f - value
        input.visibility = if (value == 1f) View.INVISIBLE else View.VISIBLE
    }

    private fun round(value: Float) {
        val outer = dp(SIZE) / 2f
        val inner = outer * (1f - value)
        barShape.cornerRadii = floatArrayOf(outer, outer, inner, inner, inner, inner, outer, outer)
        plusShape.cornerRadii = floatArrayOf(inner, inner, outer, outer, outer, outer, inner, inner)
    }

    private fun shape(color: Int) = GradientDrawable().apply { setColor(ContextCompat.getColor(screen, color)) }

    private fun dp(value: Int) = (value * density).roundToInt()

    private companion object {
        const val SIZE = 48
        const val EDGE = 12
        const val SIDE = 68
        const val DURATION = 350L
    }
}
