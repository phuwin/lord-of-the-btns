package com.onlycam.remote

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build

/**
 * The sky and the ground below it. The sky is a grey storm with pale light at
 * the horizon when stopped, and has the light of a fire while it records.
 * Android 12 and earlier show the colors without the clouds.
 */
class SkyDrawable : Drawable() {

    private val paint = Paint(Paint.DITHER_FLAG)
    private val clouds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Clouds() else null
    private var horizon = 1f
    private var recording = false
    private var ground = Color.BLACK

    /** [horizon] is the distance from the top to the line where the sky meets the ground. */
    fun show(horizon: Float, recording: Boolean, ground: Int) {
        this.horizon = horizon.coerceAtLeast(1f)
        this.recording = recording
        this.ground = ground
        paint.shader = LinearGradient(
            0f, 0f, 0f, this.horizon,
            if (recording) FIRE else STORM, floatArrayOf(0f, 0.45f, 0.8f, 1f), Shader.TileMode.CLAMP,
        )
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val width = bounds.width().toFloat()
        canvas.drawColor(ground)
        canvas.drawRect(0f, 0f, width, horizon, paint)
        if (clouds != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clouds.draw(canvas, width, horizon, recording)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Android does not use this value now, but the class needs it.")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    /** Storm clouds: dark and light parts on top of the sky colors. They do not move, so one picture is enough. */
    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private class Clouds {
        private val shader = RuntimeShader(NOISE + CODE)
        private val paint = Paint().apply { shader = this@Clouds.shader }
        private val picture = RenderNode("clouds").apply { setUseCompositingLayer(true, null) }

        fun draw(canvas: Canvas, width: Float, horizon: Float, recording: Boolean) {
            shader.setFloatUniform("size", width, horizon)
            shader.setFloatUniform("fire", if (recording) 1f else 0f)
            picture.setPosition(0, 0, width.toInt(), horizon.toInt())
            picture.beginRecording().drawPaint(paint)
            picture.endRecording()
            canvas.drawRenderNode(picture)
        }
    }

    private companion object {
        val STORM = intArrayOf(
            Color.rgb(0x14, 0x18, 0x1E), Color.rgb(0x30, 0x37, 0x40),
            Color.rgb(0x72, 0x7A, 0x84), Color.rgb(0xB2, 0xB9, 0xC1),
        )
        val FIRE = intArrayOf(
            Color.rgb(0x0C, 0x03, 0x02), Color.rgb(0x34, 0x0B, 0x05),
            Color.rgb(0x7C, 0x20, 0x08), Color.rgb(0xB4, 0x44, 0x10),
        )

        const val CODE = """
uniform float2 size;
uniform float fire;

half4 main(float2 at) {
    float2 p = at / size.x;
    float t = at.y / size.y;
    // Clouds are flat near the horizon and large above the viewer.
    float2 q = float2(p.x * 2.4, p.y * mix(3.2, 7.0, t));
    float bend = fbm(q * 0.8, 61.0);
    float cloud = fbm(q + 1.5 * bend, 62.0);
    // The top edge of a cloud catches light when the air above it is clear.
    float lit = clamp((cloud - fbm(q + 1.5 * bend + float2(-0.10, -0.16), 62.0)) * 3.2, 0.0, 1.0);
    float dark = smoothstep(0.42, 0.72, cloud) * mix(0.62, 0.35, t);
    float3 light = mix(float3(0.62, 0.67, 0.74), float3(0.75, 0.24, 0.06), fire) * lit * mix(0.35, 0.55, t);
    return half4(half3(light * (1.0 - dark)), dark);
}
"""
    }
}
