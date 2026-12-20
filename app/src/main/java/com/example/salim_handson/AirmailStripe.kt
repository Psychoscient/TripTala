package com.example.salim_handson

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

class AirmailStripe @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint()
    private val density = resources.displayMetrics.density

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val red = ContextCompat.getColor(context, R.color.tt_sail_red)
        val ocean = ContextCompat.getColor(context, R.color.tt_ocean)
        val white = ContextCompat.getColor(context, R.color.white)
        val period = 40 * density
        val dx = (period * 0.906f)
        val dy = (period * 0.4226f)
        paint.shader = LinearGradient(
            0f, 0f, dx, dy,
            intArrayOf(red, red, white, white, ocean, ocean, white, white),
            floatArrayOf(0f, 0.35f, 0.35f, 0.5f, 0.5f, 0.85f, 0.85f, 1f),
            Shader.TileMode.REPEAT
        )
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}
