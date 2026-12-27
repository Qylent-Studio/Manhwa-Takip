package com.qylent.manhwatakip

import android.content.Context
import android.view.View
import android.view.ViewGroup

/** Places chips left to right and starts a new line when the next one does not fit. */
class WrapLayout(context: Context, private val spacing: Int) : ViewGroup(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val child = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST)
        for (index in 0 until childCount) getChildAt(index).measure(child, MeasureSpec.UNSPECIFIED)
        setMeasuredDimension(width, place(width) { _, _, _ -> })
    }
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        place(right - left) { view, x, y ->
            val start = if (rtl) right - left - x - view.measuredWidth else x
            view.layout(start, y, start + view.measuredWidth, y + view.measuredHeight)
        }
    }
    private fun place(width: Int, put: (View, Int, Int) -> Unit): Int {
        var x = 0; var y = 0; var line = 0
        for (index in 0 until childCount) {
            val view = getChildAt(index)
            if (x > 0 && x + view.measuredWidth > width) { x = 0; y += line + spacing; line = 0 }
            put(view, x, y)
            x += view.measuredWidth + spacing; line = maxOf(line, view.measuredHeight)
        }
        return y + line
    }
}
