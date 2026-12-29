package com.onlycam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The eye in the ring. Android 13 and later show [FireEye]. Older versions show
 * a close-up of an iris with a slit pupil, which this class draws with lines. The iris is brown amber when
 * stopped, and its fibers move slowly. While it records, the iris burns
 * orange, the fibers move fast, the eye beats, and the pupil opens wide. All shapes are drawn in code. There is no picture file.
 */
class EyeView(context: Context) : View(context) {

    var recording = false
        set(value) {
            field = value
            invalidate()
        }

    private class Fiber(
        val angle: Float, val bend: Float, val inner: Float, val outer: Float, val phase: Float, val speed: Float,
    )

    /** Fibers with the same color and width, so one call draws all of them. */
    private class Strand(val calm: Int, val hot: Int, val width: Float, val fibers: List<Fiber>) {
        /** Two lines for each fiber, so that it can bend. Each line has four numbers. */
        val lines = FloatArray(fibers.size * 8)
    }

    private class Pit(val angle: Float, val along: Float, val long: Float, val wide: Float)

    // All sizes are parts of the radius. The seed is fixed, so the eye always has the same fibers.
    private val random = Random(77)
    private val strands: List<Strand> = List(STRANDS) { index ->
        val color = index % CALM_FIBERS.size
        Strand(
            calm = CALM_FIBERS[color],
            hot = HOT_FIBERS[color],
            width = 0.008f + 0.005f * (index / CALM_FIBERS.size),
            fibers = List(FIBERS / STRANDS) {
                Fiber(
                    angle = random.nextFloat() * TURN,
                    bend = (random.nextFloat() - 0.5f) * 0.12f,
                    inner = 0.21f + random.nextFloat() * 0.23f,
                    outer = 0.62f + random.nextFloat() * 0.26f,
                    phase = random.nextFloat() * 1.5f,
                    speed = 0.7f + random.nextFloat() * 0.6f,
                )
            },
        )
    }.shuffled(random)
    private val pits = List(PITS) {
        Pit(
            angle = random.nextFloat() * TURN,
            along = 0.43f + random.nextFloat() * 0.23f,
            long = 0.045f + random.nextFloat() * 0.053f,
            wide = 0.018f + random.nextFloat() * 0.018f,
        )
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x05, 0x01, 0x00) }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(205, 0xFF, 0xFF, 0xFF) }
    private val fire = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) FireEye() else null
    private val pupil = Path()
    private val light = Path()

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    /** 0 is calm, 1 is full fire. It follows [recording] with a short fade. */
    private var heat = 0f
    private var clock = 0f
    private var fiberClock = 0f
    private var lastFrame = 0L

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cx = w / 2f
        cy = h / 2f
        // The view is as large as the ring around it. The margin keeps the eye inside the ring when it beats.
        radius = min(w, h) / 2f * 0.715f

        // The wet reflection at the top left. It belongs to the light, so it does not move with the gaze.
        light.rewind()
        light.moveTo(cx - 0.48f * radius, cy - 0.59f * radius)
        light.quadTo(cx - 0.34f * radius, cy - 0.71f * radius, cx - 0.2f * radius, cy - 0.7f * radius)
        light.quadTo(cx - 0.29f * radius, cy - 0.59f * radius, cx - 0.41f * radius, cy - 0.45f * radius)
        light.close()
    }

    /** How far the iris turns at [angle] now. Waves run around the eye, so near fibers move together. */
    private fun sway(angle: Float): Float =
        (0.05f + 0.04f * heat) * sin(fiberClock + angle * 3f) + 0.03f * sin(fiberClock * 0.6f - angle * 5f)

    private fun drawIris(canvas: Canvas) {
        fillPaint.color = EDGE
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.color = mix(CALM_BASE, HOT_BASE)
        canvas.drawCircle(cx, cy, radius * 0.95f, fillPaint)

        for (strand in strands) {
            var at = 0
            for (fiber in strand.fibers) {
                val wave = sin(fiberClock * fiber.speed * 1.4f + fiber.phase + fiber.angle * 4f)
                val angle = fiber.angle + sway(fiber.angle)
                // The middle moves more than the ends, so the fiber bends like a flame.
                val bent = angle + fiber.bend + 0.07f * wave
                val inner = radius * fiber.inner
                val outer = radius * (fiber.outer + 0.06f * wave)
                val middle = (inner + outer) / 2
                val mx = cx + middle * cos(bent)
                val my = cy + middle * sin(bent)
                strand.lines[at++] = cx + inner * cos(angle)
                strand.lines[at++] = cy + inner * sin(angle)
                strand.lines[at++] = mx
                strand.lines[at++] = my
                strand.lines[at++] = mx
                strand.lines[at++] = my
                strand.lines[at++] = cx + outer * cos(angle)
                strand.lines[at++] = cy + outer * sin(angle)
            }
            linePaint.color = mix(strand.calm, strand.hot)
            linePaint.strokeWidth = radius * strand.width
            canvas.drawLines(strand.lines, linePaint)
        }

        // Dark pits between the fibers. They move with the fibers.
        fillPaint.color = PIT
        for (pit in pits) {
            canvas.save()
            canvas.rotate((pit.angle + sway(pit.angle)) * 360f / TURN, cx, cy)
            val x = cx + radius * pit.along
            canvas.drawOval(
                x - radius * pit.long, cy - radius * pit.wide, x + radius * pit.long, cy + radius * pit.wide, fillPaint,
            )
            canvas.restore()
        }

        // The dark band at the outer edge.
        linePaint.color = BAND
        linePaint.strokeWidth = radius * 0.1f
        canvas.drawCircle(cx, cy, radius * 0.94f, linePaint)
    }

    /** A color between the calm look and the hot look. */
    private fun mix(calm: Int, hot: Int): Int = Color.rgb(
        (Color.red(calm) + (Color.red(hot) - Color.red(calm)) * heat).toInt(),
        (Color.green(calm) + (Color.green(hot) - Color.green(calm)) * heat).toInt(),
        (Color.blue(calm) + (Color.blue(hot) - Color.blue(calm)) * heat).toInt(),
    )

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else min((now - lastFrame) / 1000f, 0.1f)
        lastFrame = now
        heat += ((if (recording) 1f else 0f) - heat) * min(1f, dt * 12f)
        // The eye has its own clocks, so a change of speed does not make it jump.
        clock += dt * (2.2f + 4.3f * heat)
        fiberClock += dt * (CALM_SPEED + (HOT_SPEED - CALM_SPEED) * heat)

        val gaze = 0.035f * sin(clock * 0.5f)

        if (fire != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The fire reaches the inner edge of the gold ring.
            fire.draw(canvas, cx, cy, min(width, height) / 2f * 0.768f, fiberClock * FIRE_SPEED, heat, gaze)
            postInvalidateOnAnimation()
            return
        }

        val beat = 1f + 0.025f * heat * sin(clock * 1.5f)
        canvas.save()
        canvas.scale(beat, beat, cx, cy)

        drawIris(canvas)

        // The pupil looks slowly from side to side.
        val x = cx + radius * gaze
        val half = radius * (0.11f + 0.23f * heat + 0.012f * sin(clock * 2.3f))
        val tall = radius * 0.75f
        pupil.rewind()
        pupil.moveTo(x, cy - tall)
        pupil.cubicTo(x + half, cy - tall * 0.4f, x + half, cy + tall * 0.4f, x, cy + tall)
        pupil.cubicTo(x - half, cy + tall * 0.4f, x - half, cy - tall * 0.4f, x, cy - tall)
        pupil.close()
        canvas.drawPath(pupil, pupilPaint)
        canvas.drawPath(light, lightPaint)

        canvas.restore()
        postInvalidateOnAnimation()
    }

    private companion object {
        const val FIBERS = 420

        /** Groups of fibers: four colors in three widths. */
        const val STRANDS = 12

        /** Speed of the fibers when stopped and while it records. */
        const val CALM_SPEED = 0.8f
        const val HOT_SPEED = 9f
        const val FIRE_SPEED = 0.3f
        const val PITS = 16
        const val TURN = (2 * PI).toFloat()

        val EDGE = Color.rgb(0x1C, 0x06, 0x02)
        val PIT = Color.argb(180, 0x3A, 0x10, 0x04)
        val BAND = Color.argb(190, 0x24, 0x08, 0x02)
        val CALM_BASE = Color.rgb(0x7D, 0x3A, 0x10)
        val CALM_FIBERS = intArrayOf(
            Color.rgb(0xD9, 0xA3, 0x4A), Color.rgb(0xB0, 0x6F, 0x24),
            Color.rgb(0x8A, 0x45, 0x13), Color.rgb(0x4A, 0x1C, 0x08),
        )
        val HOT_BASE = Color.rgb(0xC4, 0x48, 0x0A)
        val HOT_FIBERS = intArrayOf(
            Color.rgb(0xFF, 0xD4, 0x67), Color.rgb(0xFF, 0x9A, 0x26),
            Color.rgb(0xE2, 0x54, 0x0C), Color.rgb(0x8C, 0x1D, 0x04),
        )
    }
}
