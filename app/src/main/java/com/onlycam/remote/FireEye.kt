package com.onlycam.remote

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build

/**
 * An eye of fire that the graphics chip draws: burning veins, a white-hot rim,
 * a ragged slit, and lightning from the rim to the gold ring. Android 13 and
 * later can do this. [EyeView] has a simpler eye for older versions.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class FireEye {
    private val shader = RuntimeShader(NOISE + CODE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = this@FireEye.shader }

    /** [heat] is 0 when stopped and 1 while it records. [time] moves the fire. */
    fun draw(canvas: Canvas, cx: Float, cy: Float, radius: Float, time: Float, heat: Float, gaze: Float) {
        shader.setFloatUniform("center", cx, cy)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("time", time)
        shader.setFloatUniform("heat", heat)
        shader.setFloatUniform("gaze", gaze)
        canvas.drawCircle(cx, cy, radius, paint)
    }

    private companion object {
        const val CODE = """
uniform float2 center;
uniform float radius;
uniform float time;
uniform float heat;
uniform float gaze;

half4 main(float2 at) {
    float2 q = (at - center) / radius;
    float r = length(q);
    // The direction has no seam, which an angle has.
    float2 d = q / max(r, 0.001);
    const float RIM = 0.70;

    // Slow clouds bend all the lines, so that no line is straight.
    float2 warp = float2(noise(float3(q * 5.0, time * 0.5)), noise(float3(q * 5.0 + 17.0, time * 0.5))) - 0.5;
    float fine = noise(float3(q * 24.0 + warp * 4.0, time * 1.3));
    float grain = noise(float3(q * 58.0, time * 2.0));
    // Small sharp bends make the lines jagged, as lightning is.
    warp += 0.17 * (float2(fine, noise(float3(q * 24.0 + 40.0, time * 1.3))) - 0.5) + 0.07 * (grain - 0.5);

    // The slit, with a ragged edge.
    float x = abs(q.x - gaze);
    float tall = 1.0 - (q.y * q.y) / 0.40;
    float slit = x - (0.075 + 0.05 * heat) * tall - 0.024 * (fine - 0.5) - 0.022 * (grain - 0.5);

    // Iris: veins that run from the slit to the rim, with black holes between them.
    float flow = r * 3.2 - time;
    float veins = pow(vein(float3(d * 5.0 + warp * 2.2, flow)), 3.0) * 0.55
        + pow(vein(float3(d * 11.0 + warp * 3.5, flow * 1.4 + 9.0)), 4.0) * 0.55
        + pow(vein(float3(q * 13.0 + warp * 5.0, time * 0.8)), 5.0) * 0.45;
    float holes = smoothstep(0.30, 0.68, noise(float3(d * 3.2 + warp * 1.5, r * 3.0 - time * 0.35)) + 0.16 * fine);
    float iris = veins * (0.18 + 1.05 * holes) + 0.16 * holes * fine;
    iris += 0.55 * exp(-max(slit, 0.0) * 22.0) * (0.5 + fine);
    iris += 0.35 * smoothstep(RIM - 0.22, RIM, r) * (0.4 + fine);
    iris *= (0.62 + 0.76 * grain) * smoothstep(0.0, 0.014, slit);

    // Outside the rim: lightning that gets thinner on its way to the ring, over a red haze.
    float out01 = clamp((r - RIM) / (1.0 - RIM), 0.0, 1.0);
    float3 bolt = float3(d * 8.0 + warp * (1.5 + 3.0 * out01), r * 2.0 - time * 0.6);
    float bolts = pow(vein(bolt), 16.0) + 0.7 * pow(vein(bolt * 1.9 + 5.0), 18.0);
    float patch = smoothstep(0.25, 0.7, noise(float3(d * 1.7, time * 0.4 + 3.0)));
    float outside = bolts * (1.0 - out01) * (0.35 + 0.9 * patch) + 0.30 * (1.0 - out01) * (0.35 + 0.65 * fine);

    float inside = 1.0 - smoothstep(RIM - 0.01, RIM + 0.01, r);
    float v = mix(outside, iris, inside);

    // The rim itself: a thin white line with a wide glow.
    float edge = abs(r - RIM - 0.022 * (fine - 0.5) - 0.02 * warp.x);
    v += 0.85 * exp(-edge * 75.0) + 0.28 * exp(-edge * 16.0);

    v *= mix(0.60, 0.86 + 0.06 * sin(time * 2.0), heat);
    // Bright parts get closer to white slowly, so the veins stay visible in the fire.
    v = v / (1.0 + 0.28 * v);
    return half4(half3(fireColor(v) + float3(0.055, 0.008, 0.0)), 1.0);
}
"""
    }
}
