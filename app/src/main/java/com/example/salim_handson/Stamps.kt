package com.example.salim_handson

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class StampName(context: Context, attrs: AttributeSet?) : AppCompatTextView(context, attrs) {
    private val fullSize = textSize

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (room > 0) {
            paint.textSize = fullSize
            val words = text.toString().uppercase().split(" ")
            while (paint.textSize > 1 && words.maxOf { paint.measureText(it) } > room - 1) {
                paint.textSize -= 1
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

fun stampDate(date: Date): String =
    SimpleDateFormat("dd MMM yyyy", Locale.US).format(date).uppercase(Locale.US)

fun View.showStamp(place: String, destination: Destination?, date: String, tilt: Float): String {
    val ink = ContextCompat.getColor(context, destination?.ink ?: R.color.tt_text_primary)
    val txtPlace = findViewById<TextView>(R.id.txtPlaceAJS)
    val txtProvince = findViewById<TextView>(R.id.txtProvinceAJS)
    val txtDate = findViewById<TextView>(R.id.txtDateAJS)
    val province = destination?.province.orEmpty()

    txtPlace.text = place
    txtProvince.text = province
    txtDate.text = date
    listOf(txtPlace, txtProvince, txtDate).forEach { it.setTextColor(ink) }
    val outline = findViewById<View>(R.id.stampLayoutAJS)
    outline.rotation = tilt
    outline.inkOutline(2.5f, ink)
    findViewById<View>(R.id.stampInnerLayoutAJS).inkOutline(1f, ink)
    return listOf(province, date).filter { it.isNotEmpty() }.joinToString(", ")
}

private fun View.inkOutline(width: Float, ink: Int) {
    val outline = background.mutate() as GradientDrawable
    outline.setStroke((width * resources.displayMetrics.density).roundToInt(), ink)
}
