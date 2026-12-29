package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.view.View

/**
 * Draws the dark tower around the ring. Android 13 and later show [StoneTower].
 * Older versions show a plain outline.
 */
class TowerView(context: Context) : View(context) {

    var recording = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val stone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) StoneTower() else null
    private val plainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val plain = Path()
    private val ringHole = Path()
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var heldHeight = 0

    init {
        // The stone is slow to draw. The layer keeps the picture, so other movement does not draw it again.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    /** Tells the tower where the ring is. */
    fun hold(cx: Float, cy: Float, r: Float) {
        if (this.cx == cx && this.cy == cy && this.r == r && heldHeight == height) return
        heldHeight = height
        this.cx = cx
        this.cy = cy
        this.r = r
        ringHole.rewind()
        ringHole.addCircle(cx, cy, r - 1f, Path.Direction.CW)
        outline()
        invalidate()
    }

    /** One outline: up the left side, across below the ring, and down the right side. */
    private fun outline() {
        val neck = cy + r
        val foot = height.toFloat()
        plain.rewind()
        for (i in SHAFT.size - 2 downTo 0 step 2) {
            val x = cx - SHAFT[i] * r
            val y = neck + SHAFT[i + 1] * (foot - neck)
            if (plain.isEmpty) plain.moveTo(x, y) else plain.lineTo(x, y)
        }
        for (i in HORN.indices step 2) plain.lineTo(cx - HORN[i] * r, cy + HORN[i + 1] * r)
        for (i in HORN.size - 2 downTo 0 step 2) plain.lineTo(cx + HORN[i] * r, cy + HORN[i + 1] * r)
        for (i in SHAFT.indices step 2) plain.lineTo(cx + SHAFT[i] * r, neck + SHAFT[i + 1] * (foot - neck))
        plain.close()
    }

    override fun onDraw(canvas: Canvas) {
        if (r < 1f) return
        // The ring is partly transparent when no phone is connected. The tower must not show through it.
        canvas.clipOutPath(ringHole)
        if (stone != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            stone.draw(canvas, cx, cy, r, height.toFloat(), SystemClock.uptimeMillis() / 1000f % 1000f, recording)
            // The light in the windows moves a little. It does not need each frame.
            if (recording) postInvalidateDelayed(FLICKER_MS)
        } else {
            plainPaint.color = if (recording) STONE_FIRE else STONE
            canvas.drawPath(plain, plainPaint)
        }
    }

    private companion object {
        const val FLICKER_MS = 120L
        val STONE = Color.rgb(0x22, 0x2B, 0x35)
        val STONE_FIRE = Color.rgb(0x2A, 0x1A, 0x1A)

        /** Points of the shaft: distance from the center in ring radii, then the part of the way to the foot. */
        val SHAFT = floatArrayOf(0.36f, 0.2f, 0.37f, 0.33f, 0.42f, 0.33f, 0.44f, 0.62f, 0.50f, 0.62f, 0.52f, 0.8f, 0.8f, 1f)

        /** Points of a horn, from the neck to the tip and back down behind the ring, in ring radii. */
        val HORN = floatArrayOf(
            0.43f, 1.52f, 0.5f, 1.38f, 0.57f, 1.41f, 0.64f, 1.27f, 0.71f, 1.31f, 0.78f, 1.14f, 0.84f, 1.19f, 0.9f, 1f,
            0.97f, 1.05f, 1.04f, 0.84f, 1.1f, 0.9f, 1.18f, 0.55f, 1.23f, 0.62f, 1.28f, 0.4f, 1.23f, -0.16f, 1.18f, 0.2f,
            1.1f, -0.92f, 1.02f, 0f, 0.97f, 0.1f, 0.5f, 0.7f,
        )
    }
}
