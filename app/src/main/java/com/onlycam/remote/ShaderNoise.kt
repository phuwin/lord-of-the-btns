package com.onlycam.remote

/** Functions that all the shaders use. This text goes in front of the code of each shader. */
const val NOISE = """
float hash(float3 p) {
    // Large numbers lose precision here, and the noise then shows hard cuts. The pattern repeats each 64 steps.
    p -= 64.0 * floor(p / 64.0);
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float noise(float3 p) {
    float3 i = floor(p);
    float3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(mix(hash(i), hash(i + float3(1, 0, 0)), f.x),
                  mix(hash(i + float3(0, 1, 0)), hash(i + float3(1, 1, 0)), f.x), f.y);
    float b = mix(mix(hash(i + float3(0, 0, 1)), hash(i + float3(1, 0, 1)), f.x),
                  mix(hash(i + float3(0, 1, 1)), hash(i + float3(1, 1, 1)), f.x), f.y);
    return mix(a, b, f.z);
}

float n2(float2 p, float s) { return noise(float3(p, s)); }

float fbm(float2 p, float s) {
    return 0.5 * n2(p, s) + 0.25 * n2(p * 2.1, s + 3.0) + 0.14 * n2(p * 4.3, s + 5.0) + 0.08 * n2(p * 9.1, s + 7.0);
}

// 1 on a thin line where the noise crosses its middle value, less beside it.
float vein(float3 p) {
    return 1.0 - abs(2.0 * noise(p) - 1.0);
}

// Black, dark red, orange, yellow, white.
float3 fireColor(float v) {
    return clamp(float3(v * 1.9, v * v * 1.25, v * v * v * 0.62), 0.0, 1.0);
}
"""
