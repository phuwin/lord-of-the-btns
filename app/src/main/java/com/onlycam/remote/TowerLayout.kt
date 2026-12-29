package com.onlycam.remote

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import kotlin.math.min

/**
 * Holds the record button between the horns of the dark tower, and makes the
 * button as large as the free space permits.
 */
class TowerLayout(context: Context, private val button: View) : FrameLayout(context) {

    /** How far the foot goes below this view, to stand behind the first ridge. */
    var footPx = 0f
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    var recording: Boolean
        get() = tower.recording
        set(value) {
            tower.recording = value
            fog.recording = value
        }

    private val tower = TowerView(context)
    private val fog = FogView(context)

    init {
        clipChildren = false
        addView(tower, LayoutParams(0, 0))
        addView(fog, LayoutParams(0, 0))
        addView(button, LayoutParams(0, 0, Gravity.CENTER_HORIZONTAL))
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = min(MeasureSpec.getSize(widthSpec) * 0.74f, MeasureSpec.getSize(heightSpec) * 0.8f).toInt()
        button.layoutParams.width = size
        button.layoutParams.height = size
        super.onMeasure(widthSpec, heightSpec)
        // The tower and its fog are taller than this view, so they get their size here and do not change the size of this view.
        for (view in listOf(tower, fog)) {
            view.measure(
                MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(measuredHeight + footPx.toInt(), MeasureSpec.EXACTLY),
            )
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        tower.layout(0, 0, width, height + footPx.toInt())
        fog.layout(0, 0, width, height + footPx.toInt())
        val r = button.height / 2f
        tower.hold(width / 2f, button.top + r, r)
    }
}
