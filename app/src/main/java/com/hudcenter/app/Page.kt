package com.hudcenter.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Trang cuon doc gom chu, nut va cong tac co lon, de bam khi ngoi trong xe. */
class Page(private val context: Context) {
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), dp(24))
    }
    val view = ScrollView(context).apply { addView(root) }

    fun add(child: View) = root.addView(child, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

    fun heading(value: String) = text(value, 20, ACCENT)

    fun text(value: String, sp: Int, color: Int): TextView = TextView(context).apply {
        text = value
        textSize = sp.toFloat()
        setTextColor(color)
        setPadding(0, dp(12), 0, dp(4))
        add(this)
    }

    fun button(label: String, onClick: () -> Unit): Button = Button(context).apply {
        text = label
        isAllCaps = false
        textSize = 18f
        minHeight = dp(64)
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
        add(this)
    }

    fun switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = add(Switch(context).apply {
        text = label
        textSize = 18f
        setTextColor(Color.WHITE)
        minHeight = dp(56)
        isChecked = checked
        setOnCheckedChangeListener { _, on -> onChange(on) }
    })

    private fun dp(value: Int): Int = Math.round(value * context.resources.displayMetrics.density)

    companion object {
        val ACCENT = Color.rgb(77, 208, 225)
        val GREEN = Color.rgb(129, 199, 132)
        val ORANGE = Color.rgb(255, 183, 77)
    }
}
