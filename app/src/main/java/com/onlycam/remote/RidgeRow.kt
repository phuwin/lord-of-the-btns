package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.widget.LinearLayout
import kotlin.math.sin
import kotlin.random.Random

/**
 * A rocky ridge with the camera phones side by side on it. Each child is one
 * phone, and all children have the same width. While they record, fire
 * burns along the ridge. A tap on one phone burns only behind that phone.
 *
 * Android 13 and later show the fire and the ground of [RidgeFire]. Older versions
 * show simple flames.
 *
 * [groundPx] is the height of the ridge line below the top of the row.
 * [behind] fills the space above the ridge. It is the color of the ridge
 * farther back, or transparent for the first ridge, which has the sky behind it.
 */
class RidgeRow(
    context: Context,
    private val cells: Int,
    private val burning: Boolean,
    private val seed: Int,
    private val groundPx: Float,
    private val behind: Int,
    private val rock: Int,
) : LinearLayout(context) {

    /** [cell] is the phone that the tongue burns behind. */
    private class Tongue(
        val cell: Int, val x: Float, val height: Float, val width: Float, val speed: Float, val phase: Float,
    )

    private var tongues: List<Tongue> = emptyList()
    private val flashing = mutableSetOf<Int>()
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rock }
    private val wildfire = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RidgeFire() else null
    private val hazePaint = Paint()

    /** One fog lies on the ground behind the phones, and one hides the hems of the wraiths. */
    private var groundFog: Fog? = null
    private var hemFog: Fog? = null
    private val ridge = Path()
    private val flame = Path()

    init {
        orientation = HORIZONTAL
        // A layout draws nothing of its own by default.
        setWillNotDraw(false)
    }

    /** Burns behind one phone for a short time, as the answer to a tap. */
    fun flash(cell: Int) {
        flashing += cell
        invalidate()
        postDelayed({ flashing -= cell }, FLASH_MS)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val x = w.toFloat()
        val random = Random(seed + 1)
        // Haze lies between two ridges, so the front one stands out. The first ridge has the sky behind it.
        val haze = if (behind == Color.TRANSPARENT) behind else if (burning) HAZE_FIRE else HAZE
        hazePaint.shader = LinearGradient(0f, 0f, 0f, groundPx, behind, haze, Shader.TileMode.CLAMP)
        if (wildfire != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wildfire.layGround(w, h, rock, groundPx, seed, burning)
            groundFog = Fog(FogBank(groundPx * 1.10f, groundPx * 0.30f, groundPx * 0.30f, if (burning) 0.45f else 0.75f, seed * 5f + 11f))
            hemFog = Fog(FogBank(groundPx * 1.06f, groundPx * 0.17f, groundPx * 0.10f, if (burning) 0.12f else 0.85f, seed * 5f + 17f))
        }

        // Uneven rocks. The steps are not equal, so the ridge does not look like a saw.
        val rough = groundPx * 0.1f
        ridge.rewind()
        ridge.moveTo(0f, h.toFloat())
        ridge.lineTo(0f, groundPx - rough * random.nextFloat())
        var at = 0f
        while (at < x) {
            at += rough * (0.8f + random.nextFloat() * 3.5f)
            ridge.lineTo(at.coerceAtMost(x), groundPx + rough * (random.nextFloat() * 1.6f - 0.8f))
        }
        ridge.lineTo(x, h.toFloat())
        ridge.close()

        val count = (x / (groundPx * 0.17f)).toInt().coerceAtLeast(2)
        tongues = List(count) { index ->
            val center = x * (index + random.nextFloat()) / count
            Tongue(
                cell = (center / x * cells).toInt().coerceAtMost(cells - 1),
                x = center,
                height = groundPx * (0.4f + random.nextFloat() * 0.6f),
                width = groundPx * (0.12f + random.nextFloat() * 0.12f),
                speed = 4f + random.nextFloat() * 6f,
                phase = random.nextFloat() * 6.28f,
            )
        }
        outerPaint.shader = LinearGradient(
            0f, groundPx, 0f, 0f,
            intArrayOf(FLAME_ORANGE, FLAME_RED, Color.TRANSPARENT), floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP,
        )
        innerPaint.shader = LinearGradient(
            0f, groundPx, 0f, groundPx * 0.4f, FLAME_YELLOW, FLAME_ORANGE, Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), groundPx * 1.2f, hazePaint)
        val lit = lit()
        val now = now()
        if (wildfire != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (lit.isNotEmpty()) wildfire.drawFire(canvas, width.toFloat(), groundPx, now, seed, cells, lit, front = false)
            wildfire.drawGround(canvas)
            groundFog?.draw(canvas, width, height, groundPx * 1.4f, burning)
            postInvalidateOnAnimation()
        } else {
            flames(canvas, lit, now, 1f, outerPaint)
            flames(canvas, lit, now + 0.4f, 0.5f, innerPaint)
            canvas.drawPath(ridge, rockPaint)
        }
        if (lit.isNotEmpty()) postInvalidateOnAnimation()
    }

    /** The phones that have fire now. */
    private fun lit() = (0 until cells).filter { burning || it in flashing }

    private fun now() = SystemClock.uptimeMillis() / 1000f % 1000f

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hemFog?.draw(canvas, width, height, groundPx * 0.9f, burning)
        }
        // The fire also burns in front of the wraiths, so they stand in it.
        val lit = lit()
        if (lit.isEmpty()) return
        if (wildfire != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wildfire.drawFire(canvas, width.toFloat(), groundPx * 1.08f, now(), seed, cells, lit, front = true)
        } else {
            flames(canvas, lit, now() + 0.8f, 0.4f, outerPaint)
            flames(canvas, lit, now() + 1.2f, 0.2f, innerPaint)
        }
    }

    private fun flames(canvas: Canvas, lit: List<Int>, now: Float, scale: Float, paint: Paint) {
        // The base is below the ridge line, so the rocks hide it.
        val base = groundPx * 1.1f
        for (tongue in tongues) {
            if (tongue.cell !in lit) continue
            val flicker = 0.75f + 0.25f * sin(now * tongue.speed + tongue.phase)
            val top = base - tongue.height * scale * flicker
            val middle = (base + top) / 2
            val half = tongue.width * scale
            val sway = tongue.width * 0.5f * sin(now * tongue.speed * 0.7f + tongue.phase * 2f)
            flame.rewind()
            flame.moveTo(tongue.x - half, base)
            flame.quadTo(tongue.x - half * 1.1f, middle, tongue.x + sway, top)
            flame.quadTo(tongue.x + half * 1.1f, middle, tongue.x + half, base)
            flame.close()
            canvas.drawPath(flame, paint)
        }
    }

    private companion object {
        const val FLASH_MS = 900L
        val HAZE = Color.rgb(0x4A, 0x51, 0x5A)
        val HAZE_FIRE = Color.rgb(0x5A, 0x1E, 0x0C)
        val FLAME_YELLOW = Color.rgb(0xFF, 0xD8, 0x60)
        val FLAME_ORANGE = Color.argb(230, 0xFF, 0x7A, 0x1A)
        val FLAME_RED = Color.argb(190, 0xD0, 0x20, 0x08)
    }
}
