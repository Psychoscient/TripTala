package com.example.salim_handson

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat

class ThreadLayout(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        color = ContextCompat.getColor(context, R.color.tt_divider)
    }

    init {
        orientation = VERTICAL
        clipChildren = false
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (childCount < 2) return
        val stem = 18 * density
        val start = 40 * density
        val radius = 12 * density
        val end = 42 * density
        path.rewind()
        for (index in 1 until childCount) {
            val child = getChildAt(index)
            val middle = if (child.findViewById<View>(R.id.txtInitialsAJS) != null) {
                child.top + child.paddingTop + 14 * density
            } else {
                child.top + child.height / 2f
            }
            path.moveTo(stem, start)
            path.lineTo(stem, middle - radius)
            path.quadTo(stem, middle, stem + radius, middle)
            path.lineTo(end, middle)
        }
        canvas.save()
        if (layoutDirection == LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f, width / 2f, 0f)
        canvas.drawPath(path, paint)
        canvas.restore()
    }
}
