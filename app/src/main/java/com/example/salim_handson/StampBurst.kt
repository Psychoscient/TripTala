package com.example.salim_handson

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.graphics.withRotation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class StampBurst @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val confetti = intArrayOf(
        R.color.tt_sail_red, R.color.tt_sun, R.color.tt_lagoon, R.color.tt_ocean, R.color.tt_surf
    ).map { ContextCompat.getColor(context, it) }
    private var pieces = emptyList<Piece>()
    private var seconds = 0f
    private var run: ValueAnimator? = null

    fun fire(x: Float, y: Float, ink: Int) {
        run?.cancel()
        pieces = List(PIECES) { index ->
            val drop = index % 3 == 0
            val angle = Random.nextFloat() * 2 * PI.toFloat()
            val speed = (if (drop) between(120f, 420f) else between(220f, 760f)) * density
            val start = between(18f, 40f) * density
            Piece(
                x = x + cos(angle) * start,
                y = y + sin(angle) * start,
                speedX = cos(angle) * speed,
                speedY = sin(angle) * speed - if (drop) 0f else 340 * density,
                size = (if (drop) between(1.5f, 4.5f) else between(6f, 11f)) * density,
                spin = between(-540f, 540f),
                color = if (drop) ink else confetti[index % confetti.size],
                drop = drop
            )
        }
        run = ValueAnimator.ofFloat(0f, LIFE).apply {
            duration = (LIFE * 1000).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                seconds = it.animatedValue as Float
                invalidate()
            }
            doOnEnd {
                pieces = emptyList()
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val travel = (1 - exp(-DRAG * seconds)) / DRAG
        val fall = GRAVITY * density * seconds * seconds / 2
        val fade = ((LIFE - seconds) / FADE).coerceIn(0f, 1f)
        pieces.forEach { piece ->
            val x = piece.x + piece.speedX * travel
            val y = piece.y + piece.speedY * travel + if (piece.drop) fall / 3 else fall
            paint.color = piece.color
            paint.alpha = (fade * 255).toInt()
            if (piece.drop) {
                canvas.drawCircle(x, y, piece.size, paint)
                return@forEach
            }
            val flip = abs(cos(piece.spin * seconds / 70))
            val half = piece.size / 2
            canvas.withRotation(piece.spin * seconds, x, y) {
                drawRect(x - half, y - half * flip, x + half, y + half * flip, paint)
            }
        }
    }

    override fun onDetachedFromWindow() {
        run?.cancel()
        super.onDetachedFromWindow()
    }

    private fun between(low: Float, high: Float) = low + Random.nextFloat() * (high - low)

    private class Piece(
        val x: Float,
        val y: Float,
        val speedX: Float,
        val speedY: Float,
        val size: Float,
        val spin: Float,
        val color: Int,
        val drop: Boolean
    )

    private companion object {
        const val PIECES = 96
        const val LIFE = 1.8f
        const val FADE = 0.6f
        const val DRAG = 2.4f
        const val GRAVITY = 620f
    }
}
