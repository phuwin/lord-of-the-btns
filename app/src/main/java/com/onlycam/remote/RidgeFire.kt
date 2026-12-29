package com.onlycam.remote

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.os.Build

/** Rolling flames behind a ridge, and the cracked lava field of the ridge. The graphics chip draws them. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class RidgeFire {
    private val fire = RuntimeShader(NOISE + FIRE)
    private val field = RuntimeShader(NOISE + LAVA_FIELD)
    private val firePaint = Paint().apply { shader = fire }
    private val fieldPaint = Paint().apply { shader = field }
    private val picture = RenderNode("ground")

    /**
     * Burns at the cells in [lit]. A ridge has three cells or fewer. With [front], the flames stand in
     * front of the wraiths: low at the middle of a cell, so the face stays clear, and higher at its sides.
     */
    fun drawFire(
        canvas: Canvas, width: Float, ground: Float, time: Float, seed: Int, cells: Int, lit: List<Int>, front: Boolean,
    ) {
        fun on(cell: Int) = if (cell in lit) 1f else 0f
        fire.setFloatUniform("size", width, ground)
        fire.setFloatUniform("front", if (front) 1f else 0f)
        fire.setFloatUniform("time", time)
        fire.setFloatUniform("seed", seed * 7.3f + if (front) 31f else 0f)
        fire.setFloatUniform("cells", cells.toFloat())
        fire.setFloatUniform("lit", on(0), on(1), on(2))
        // The base is below the ridge line, so the rocks hide it.
        canvas.drawRect(0f, 0f, width, ground * 1.12f, firePaint)
    }

    /** Draws the ground one time and keeps the picture, because it does not move. */
    fun layGround(width: Int, height: Int, color: Int, ground: Float, seed: Int, burning: Boolean) {
        field.setFloatUniform("size", width.toFloat(), height.toFloat())
        field.setFloatUniform("ground", ground)
        field.setFloatUniform("seed", seed * 7.3f)
        field.setFloatUniform("glow", if (burning) 1f else 0f)
        field.setFloatUniform("rock", Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f)
        picture.setPosition(0, 0, width, height)
        picture.setUseCompositingLayer(true, null)
        picture.beginRecording().drawPaint(fieldPaint)
        picture.endRecording()
    }

    fun drawGround(canvas: Canvas) = canvas.drawRenderNode(picture)

    private companion object {
        const val FIRE = """
uniform float2 size;
uniform float time;
uniform float seed;
uniform float cells;
uniform float3 lit;
uniform float front;

half4 main(float2 at) {
    float x = at.x / size.y;
    // Height above the ridge line: 0 at the rocks, 1 at the top of the row.
    float h = 1.06 - at.y / size.y;

    // Which phones burn. The border between two phones is soft and moves.
    float cell = at.x / size.x * cells + 0.10 * (noise(float3(x * 4.0, h * 3.0 - time * 2.0, seed)) - 0.5);
    float on = lit.x * smoothstep(1.06, 0.94, cell)
        + lit.y * smoothstep(0.94, 1.06, cell) * smoothstep(2.06, 1.94, cell)
        + lit.z * smoothstep(1.94, 2.06, cell);

    // The air pulls the flames to the side, more at the top than at the rocks.
    float sway = noise(float3(x * 1.8, h * 1.4 - time * 1.1, seed + 4.0)) - 0.5;
    float px = x + sway * 0.42 * h;
    float up = h * 1.7 - time * 1.9;
    float body = 0.55 * noise(float3(px * 4.2, up, time * 0.35 + seed))
        + 0.29 * noise(float3(px * 9.0, up * 2.0, time * 0.6 + seed))
        + 0.16 * noise(float3(px * 21.0, up * 4.2, time + seed));
    float top = 0.42 + 0.62 * noise(float3(x * 2.1, time * 0.55, seed + 9.0));
    float side = abs(fract(at.x / size.x * cells) - 0.5);
    top *= mix(1.0, mix(0.62, 0.88, smoothstep(0.10, 0.27, side)), front);
    float v = clamp(1.0 - max(h, 0.0) / top + (body - 0.5) * 2.3, 0.0, 1.5);
    // Bright threads in the flames, as in the eye.
    float thread = pow(vein(float3(px * 7.0, up * 1.5, time * 0.5 + seed)), 7.0);
    v = pow(v, 1.5) * (0.62 + 0.55 * thread) * on;
    v *= smoothstep(1.0, 0.72, h);
    // No rock hides the base of the front flames, so they start soft and uneven.
    v *= mix(1.0, smoothstep(-0.04, 0.09, h + 0.12 * (noise(float3(x * 9.0, time * 0.8, seed)) - 0.5)), front);

    float alpha = clamp(v * 1.9, 0.0, 1.0);
    return half4(half3(min(fireColor(v * 1.02), float3(alpha))), alpha);
}
"""
        const val LAVA_FIELD = """
uniform float2 size;
uniform float ground;
uniform float seed;
uniform float glow;
uniform float3 rock;

// The plate of cooled lava at this place: distance to the nearest crack, then a number of its own.
float2 plate(float2 w) {
    float2 cell = floor(w);
    float near = 9.0;
    float next = 9.0;
    float own = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            float2 c = cell + float2(float(x), float(y));
            float2 to = c + 0.1 + 0.8 * float2(hash(float3(c, 21.0)), hash(float3(c, 22.0))) - w;
            float far = length(to);
            if (far < near) {
                next = near;
                near = far;
                own = hash(float3(c, 23.0));
            } else {
                next = min(next, far);
            }
        }
    }
    return float2(next - near, own);
}

float height(float2 w) {
    float2 bent = w + 0.35 * (float2(n2(w * 2.3, 31.0), n2(w * 2.3, 32.0)) - 0.5);
    float2 one = plate(bent);
    // Each plate has its own level and lies at its own angle.
    float tilt = (one.y - 0.5) * 0.22 * sin(w.x * 1.7 + one.y * 40.0);
    return smoothstep(0.0, 0.13, one.x) * (0.42 + 0.30 * one.y) + tilt
        + 0.20 * fbm(w * 2.7, 33.0) + 0.07 * n2(w * 17.0, 34.0);
}

half4 main(float2 at) {
    float2 p = at / ground;
    // The broken edge of the ridge.
    float edge = 1.0 + 0.15 * (fbm(float2(p.x * 1.9, seed), 35.0) - 0.48)
        + 0.06 * (vein(float3(p.x * 5.0, seed, 36.0)) - 0.5) + 0.018 * (n2(float2(p.x * 34.0, seed), 37.0) - 0.5);
    float deep = p.y - edge;
    float solid = smoothstep(-0.7, 0.7, deep * ground);
    if (solid <= 0.0) return half4(0.0);
    deep = max(deep, 0.0);

    // The field is flat and goes away from the viewer, so far plates are small and thin.
    float mid = 0.5 * size.x / ground;
    // The distance does not follow the broken edge, or the plates look like the lines in wood.
    float away = 1.0 / (max(p.y - 0.88, 0.0) + 0.36);
    float2 w = float2((p.x - mid) * away * 2.1, away * 3.3) + seed + 20.0;
    const float STEP = 0.035;
    float h = height(w);
    float dx = (height(w + float2(STEP, 0.0)) - h) / STEP;
    float dz = (height(w + float2(0.0, STEP)) - h) / STEP;
    float3 n = normalize(float3(-dx * 0.6, 1.0, -dz * 0.6));

    // Light comes from behind the ridge: the moon at the left, and the eye or the fire above the middle.
    float moon = max(dot(n, normalize(float3(-0.75, 0.32, 0.55))), 0.0);
    float eye = max(dot(n, normalize(float3((mid - p.x) * 0.7, 0.35, 0.8))), 0.0);
    float close = exp(-deep * 3.2);
    float open = smoothstep(0.05, 0.75, h);
    float3 stone = mix(float3(0.205, 0.192, 0.176), float3(0.215, 0.140, 0.105), glow) * (0.6 + 0.8 * fbm(w * 1.3, 38.0));
    float3 color = stone * (0.10 + 0.25 * open);
    color += stone * open * moon * mix(float3(1.80, 1.76, 1.68), float3(0.55, 0.28, 0.20), glow) * (0.45 + 0.75 * close);
    color += stone * open * eye * float3(2.6, 0.95, 0.30) * (0.12 + 1.10 * glow) * close;
    // The far edge catches the light of the sky.
    color += exp(-deep * 38.0) * open * mix(float3(0.17, 0.18, 0.19), float3(0.62, 0.20, 0.04), glow);

    // In a take the cracks are hot. They are weak where the names stand.
    float2 bent = w + 0.35 * (float2(n2(w * 2.3, 31.0), n2(w * 2.3, 32.0)) - 0.5);
    float crack = plate(bent).x;
    float heat = smoothstep(0.30, 0.62, fbm(w * 0.55, 39.0)) * mix(1.0, 0.30, smoothstep(0.10, 0.28, deep));
    color += glow * heat * (fireColor(1.15 * smoothstep(0.085, 0.0, crack)) + float3(0.30, 0.06, 0.01) * smoothstep(0.32, 0.0, crack));

    // The foot of the ridge sinks into the dark, in the color that the next ridge starts from.
    color = mix(color, rock, smoothstep(0.35, 0.96, (p.y - 1.0) / (size.y / ground - 1.0)));
    return half4(half3(clamp(color, 0.0, 1.0) * solid), solid);
}
"""
    }
}
