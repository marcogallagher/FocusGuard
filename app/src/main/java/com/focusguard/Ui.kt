package com.focusguard

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.*
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

const val INK = 0xFF111111.toInt()
const val PAPER = 0xFFFFF4DC.toInt()
const val WHITE = 0xFFFFFFFF.toInt()
const val YELLOW = 0xFFFFD43B.toInt()
const val RED = 0xFFFF5C4D.toInt()
const val GREEN = 0xFF7BE495.toInt()
const val BLUE = 0xFF8EC5FF.toInt()

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

// Kotak bergaris tebal dengan bayangan keras, turun saat ditekan
fun Context.brutal(color: Int): Drawable {
    fun box(c: Int) = GradientDrawable().apply { setColor(c); setStroke(dp(3), INK) }
    fun layer(shadow: Int) = LayerDrawable(arrayOf(box(INK), box(color))).apply {
        val s = dp(5)
        setLayerInset(0, s, s, 0, 0)
        setLayerInset(1, s - shadow, s - shadow, shadow, shadow)
    }
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), layer(dp(1)))
        addState(intArrayOf(), layer(dp(5)))
    }
}

fun Context.label(s: String, size: Float = 15f, bold: Boolean = false) = TextView(this).apply {
    text = s
    textSize = size
    setTextColor(INK)
    typeface = Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
}

fun Context.tile(s: String, color: Int, icon: Int = 0, action: () -> Unit) =
    label(s, 14f, true).apply {
        gravity = Gravity.CENTER
        background = brutal(color)
        setPadding(dp(12), dp(12), dp(17), dp(17))
        setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0)
        setOnClickListener { action() }
    }

fun Context.card(color: Int) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = brutal(color)
    setPadding(dp(14), dp(14), dp(19), dp(19))
}

fun <T : View> LinearLayout.put(v: T, top: Int = 10, w: Int = -1, weight: Float = 0f): T {
    val lp = LinearLayout.LayoutParams(w, -2, weight)
    lp.topMargin = context.dp(top)
    addView(v, lp)
    return v
}
