package com.onlycam.remote

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build

/** A ringwraith in heavy dark cloth. The hem is torn and moves like smoke. The graphics chip draws it. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class WraithCloak {
    private val shader = RuntimeShader(NOISE + CODE)
    private val paint = Paint().apply { shader = this@WraithCloak.shader }

    fun draw(canvas: Canvas, width: Float, height: Float, time: Float, seed: Float, burning: Boolean) {
        shader.setFloatUniform("size", width, height)
        shader.setFloatUniform("time", time)
        shader.setFloatUniform("seed", seed)
        shader.setFloatUniform("burning", if (burning) 1f else 0f)
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    private companion object {
        const val CODE = """
uniform float2 size;
uniform float time;
uniform float seed;
uniform float burning;

half4 main(float2 at) {
    float2 p = at / size;
    float wind = noise(float3(p.y * 2.5 - time * 0.5, seed, time * 0.2)) - 0.5;
    // The tip of the hood leans to one side. The wind moves the lower cloth.
    float middle = 0.5 + 0.045 * smoothstep(0.26, 0.02, p.y) + 0.05 * wind * smoothstep(0.55, 1.0, p.y);

    // Outline: a pointed hood, then shoulders, then cloth that hangs.
    float hood = 0.215 * pow(clamp((p.y - 0.02) / 0.36, 0.0, 1.0), 0.66);
    float body = mix(hood, 0.40, smoothstep(0.46, 0.70, p.y)) + 0.05 * smoothstep(0.7, 1.0, p.y);
    body += 0.022 * (noise(float3(p.y * 11.0, sign(p.x - middle) * 3.0 + seed, time * 0.25)) - 0.5);
    float side = (p.x - middle) / max(body, 0.001);
    float solid = smoothstep(0.0, 0.022, body - abs(p.x - middle));

    // The hem is torn in long strips and goes away like smoke.
    float strips = 0.65 * noise(float3(side * 7.0, p.y * 1.6 - time * 0.12, seed + 2.0))
        + 0.35 * noise(float3(side * 19.0, p.y * 4.0 - time * 0.25, seed + 5.0));
    solid *= smoothstep(0.0, 0.10, 1.0 - p.y - 0.30 * (strips - 0.22));

    // Folds run down the cloth and come together at the neck.
    float lean = side * 5.5 + 0.8 * noise(float3(side * 2.0, p.y * 3.0, seed));
    float folds = 0.6 * noise(float3(lean, p.y * 1.5, seed + 7.0 + time * 0.05))
        + 0.4 * noise(float3(lean * 2.4, p.y * 2.6, seed + 8.0));
    float weave = noise(float3(p * 70.0, seed));
    float shade = smoothstep(0.28, 0.80, folds) * (0.75 + 0.5 * weave);
    float left = clamp(0.62 - 0.55 * side, 0.0, 1.0);
    float3 cloth = float3(0.012, 0.013, 0.017) + float3(0.185, 0.195, 0.220) * shade * left;

    // The light behind the wraith touches only the edges.
    float3 behind = mix(float3(0.40, 0.45, 0.52), float3(1.0, 0.40, 0.10), burning);
    cloth += behind * pow(clamp(abs(side), 0.0, 1.0), 7.0) * (0.25 + 0.75 * folds) * (0.62 + 0.25 * burning);

    // The opening of the hood: narrow at the top, and black.
    float2 f = float2(p.x - middle + 0.01, p.y - 0.375);
    float wide = 0.118 * smoothstep(-0.21, 0.02, f.y) * smoothstep(0.19, 0.05, f.y);
    float hole = wide - abs(f.x) + 0.008 * (folds - 0.5);
    float lip = exp(-abs(hole + 0.012) * 60.0) * smoothstep(-0.20, -0.08, f.y) * smoothstep(0.17, 0.05, f.y);
    cloth += lip * (float3(0.075, 0.080, 0.095) + 0.16 * burning * behind) * (0.4 + folds);
    cloth *= 1.0 - 0.97 * smoothstep(-0.004, 0.022, hole);
    cloth *= 1.0 - 0.7 * smoothstep(0.50, 0.56, p.y) * smoothstep(0.66, 0.56, p.y) * smoothstep(0.6, 0.1, abs(side));

    // Two embers far inside the hood.
    float2 e = float2(abs(f.x) - 0.043, (f.y - 0.005) * size.y / size.x);
    e.y += e.x * 0.32;
    float ember = exp(-(e.x * e.x * 2600.0 + e.y * e.y * 16000.0));
    float haze = exp(-dot(e, e) * 520.0);
    float beat = 0.85 + 0.15 * sin(time * 1.7 + seed * 9.0);
    float inside = smoothstep(-0.01, 0.02, hole);
    cloth += inside * beat * (float3(1.0, 0.52, 0.16) * ember * (0.85 + 0.6 * burning)
        + float3(0.55, 0.10, 0.02) * haze * (0.30 + 0.5 * burning));

    return half4(half3(clamp(cloth, 0.0, 1.0) * solid), solid);
}
"""
    }
}
