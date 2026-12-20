package com.example.salim_handson

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt

class PassLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val passCorner = 20 * density
    private val postcardCorner = 10 * density
    private val notch = 11 * density
    private val spread = (40 * density).roundToInt()
    private val outline = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.tt_surface)
    }
    private val shade = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.tt_text_primary)
    }
    private var shadow: Bitmap? = null
    private var drawn = Triple(0, 0, 0f)

    var postcard = false
        set(value) {
            if (field == value) return
            field = value
            drawn = Triple(0, 0, 0f)
            requestLayout()
            invalidate()
        }

    init {
        setWillNotDraw(false)
        val styled = context.obtainStyledAttributes(attrs, R.styleable.PassLayout)
        postcard = styled.getBoolean(R.styleable.PassLayout_postcard, false)
        styled.recycle()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val tear = findViewById<View>(R.id.viewTearAJS)
        val next = Triple(width, height, if (tear == null) 0f else tear.top + tear.height / 2f)
        if (next == drawn || width == 0 || height == 0) return
        drawn = next
        cutOutline(next.third)
        shadow = castShadow()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        shadow?.let { canvas.drawBitmap(it, -spread.toFloat(), -spread.toFloat(), shade) }
        canvas.drawPath(outline, fill)
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!postcard) {
            super.dispatchDraw(canvas)
            return
        }
        canvas.save()
        canvas.clipPath(outline)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    override fun onDrawForeground(canvas: Canvas) {
        canvas.save()
        canvas.clipPath(outline)
        super.onDrawForeground(canvas)
        canvas.restore()
    }

    private fun cutOutline(notchY: Float) {
        outline.rewind()
        if (postcard) {
            outline.addRoundRect(
                0f, 0f, width.toFloat(), height.toFloat(), postcardCorner, postcardCorner, Path.Direction.CW
            )
            return
        }
        val notches = Path().apply {
            addCircle(0f, notchY, notch, Path.Direction.CW)
            addCircle(width.toFloat(), notchY, notch, Path.Direction.CW)
        }
        outline.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), passCorner, passCorner, Path.Direction.CW)
        outline.op(notches, Path.Op.DIFFERENCE)
    }

    private fun castShadow(): Bitmap {
        val bitmap = createBitmap(width + spread * 2, height + spread * 2, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun layer(drop: Int, blur: Int, opacity: Float) {
            paint.alpha = (opacity * 255).roundToInt()
            paint.maskFilter = BlurMaskFilter(blur * density, BlurMaskFilter.Blur.NORMAL)
            canvas.save()
            canvas.translate(spread.toFloat(), spread + drop * density)
            canvas.drawPath(outline, paint)
            canvas.restore()
        }
        layer(drop = 8, blur = 18, opacity = 0.16f)
        layer(drop = 1, blur = 3, opacity = 0.14f)
        return bitmap
    }
}
