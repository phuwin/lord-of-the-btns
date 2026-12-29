package com.onlycam.remote

import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
import android.view.View

/**
 * One bank of fog that moves to the side. It is thickest at [low], and gets thin
 * over the distance [rise] above that line and [fall] below it. [thick] is 0 to 1.
 */
class FogBank(val low: Float, val rise: Float, val fall: Float, val thick: Float, val seed: Float)

/** Draws a [FogBank]. The picture is small and then made larger, because fog has no sharp edges. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class Fog(private val bank: FogBank) {
    private val shader = RuntimeShader(NOISE + CODE)
    private val paint = Paint().apply { shader = this@Fog.shader }
    private val small = RenderNode("fog").apply { setUseCompositingLayer(true, null) }

    /** [puff] is the size of one cloud. */
    fun draw(canvas: Canvas, width: Int, height: Int, puff: Float, recording: Boolean) {
        val color = if (recording) SMOKE else MIST
        shader.setFloatUniform("bank", bank.low, bank.rise, bank.fall, bank.thick)
        shader.setFloatUniform("puff", puff)
        shader.setFloatUniform("seed", bank.seed)
        shader.setFloatUniform("time", SystemClock.uptimeMillis() / 1000f % 1000f)
        shader.setFloatUniform("mist", Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f)
        small.setPosition(0, 0, width / SMALL + 1, height / SMALL + 1)
        val part = small.beginRecording()
        part.scale(1f / SMALL, 1f / SMALL)
        part.drawPaint(paint)
        small.endRecording()
        canvas.save()
        canvas.scale(SMALL.toFloat(), SMALL.toFloat())
        canvas.drawRenderNode(small)
        canvas.restore()
    }

    private companion object {
        const val SMALL = 4
        val MIST = Color.rgb(0x86, 0x8F, 0x9A)
        val SMOKE = Color.rgb(0x5C, 0x22, 0x0E)

        const val CODE = """
uniform float4 bank;
uniform float puff;
uniform float seed;
uniform float time;
uniform float3 mist;

half4 main(float2 at) {
    float away = at.y - bank.x;
    away /= away < 0.0 ? bank.y : bank.z;
    float band = exp(-away * away);
    if (band < 0.01) return half4(0.0);
    float2 p = at / puff;
    // Large clouds go to the side. Small ones in them turn and change.
    float turn = noise(float3(p.x * 0.9 - time * 0.05, p.y * 1.6, seed + time * 0.06)) - 0.5;
    float cloud = fbm(float2(p.x * 0.8 - time * 0.09 + turn, p.y * 1.9 + turn * 0.9 + seed), seed + time * 0.04);
    float alpha = bank.w * band * smoothstep(0.33, 0.66, cloud + 0.15 * band);
    float3 color = mist * (0.55 + 1.0 * cloud);
    return half4(half3(clamp(color, 0.0, 1.0) * alpha), alpha);
}
"""
    }
}

/** Fog in front of the tower. Android 12 and earlier show none. */
class FogView(context: Context) : View(context) {
    var recording = false
    private var fog: Fog? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        fog = Fog(FogBank(low = h * 0.97f, rise = h * 0.36f, fall = h.toFloat(), thick = 0.92f, seed = 3f))
    }

    override fun onDraw(canvas: Canvas) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        fog?.draw(canvas, width, height, width * 0.34f, recording)
        postInvalidateOnAnimation()
    }
}
