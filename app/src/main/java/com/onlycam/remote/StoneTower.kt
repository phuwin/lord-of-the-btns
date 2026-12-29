package com.onlycam.remote

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build

/**
 * The dark tower in worn stone: tall piers with arched niches, pointed turrets that
 * hold the ring, a few window slits, and a crag at the foot. The graphics chip draws
 * the shape and the light.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class StoneTower {
    private val shader = RuntimeShader(NOISE + SHAPE + STONE)
    private val paint = Paint().apply { shader = this@StoneTower.shader }

    /** [cx], [cy] and [r] are the center and the radius of the ring. [foot] is the bottom of the tower. */
    fun draw(canvas: Canvas, cx: Float, cy: Float, r: Float, foot: Float, time: Float, recording: Boolean) {
        shader.setFloatUniform("center", cx, cy)
        shader.setFloatUniform("r", r)
        shader.setFloatUniform("foot", (foot - cy) / r)
        shader.setFloatUniform("time", time)
        shader.setFloatUniform("fire", if (recording) 1f else 0f)
        canvas.drawRect(0f, 0f, cx * 2, foot, paint)
    }

    // All distances in the shaders are in ring radii from the center of the ring.
    private companion object {
        const val SHAPE = """
uniform float2 center;
uniform float r;
uniform float foot;
uniform float time;
uniform float fire;

// The two ledges. A short tower has them closer together.
float ledge1() { return 1.0 + 0.327 * (foot - 1.0); }
float ledge2() { return 1.0 + 0.622 * (foot - 1.0); }

// Half width of the shaft: almost straight, and wider below each ledge.
float wide(float y) {
    return 0.345 + 0.05 * (y - 1.0) + 0.045 * step(ledge1(), y)
        + 0.055 * step(ledge2(), y);
}

// The crag that the tower stands on. More than 0 is rock.
float mound(float2 p) {
    float high = 0.57 * clamp((foot - 1.0) / 2.17, 0.45, 1.0);
    float top = foot - high + 0.51 * abs(p.x) + 0.95 * pow(max(abs(p.x) - 0.45, 0.0), 1.25);
    return p.y - top + 0.42 * (fbm(p * 2.6, 40.0) - 0.45) + 0.07 * (n2(float2(p.x * 9.0, p.y * 4.0), 41.0) - 0.5);
}

bool isRock(float2 p) { return p.y > foot - 1.0 && mound(p) > 0.0; }

// One turret: straight walls, a long pointed roof, and a pointed foot when it hangs on the wall.
// [size] is the half width, the top, and the bottom. Gives how far the place is inside, the place from
// the left wall (-1) to the right wall (1), and the number of the turret.
float3 turret(float2 p, float middle, float3 size, float roof, float number) {
    float wall = size.x * min(1.0, min((p.y - size.y) / roof, (size.z - p.y) / 0.13));
    float from = abs(p.x) - middle;
    return float3(wall - abs(from), clamp(from / max(wall, 0.001), -1.0, 1.0) * sign(p.x), number * sign(p.x));
}

float3 nearer(float3 a, float3 b) { return a.x > b.x ? a : b; }

// The part of the tower at this place, in the form that turret() gives. Number 0 is the shaft.
float3 part(float2 p) {
    float chips = 0.004 * (n2(float2(p.y * 60.0, sign(p.x) * 4.0), 1.0) - 0.5);
    // Turrets stand at the corners of the two ledges, in front of the shaft.
    float3 a = turret(p, wide(ledge1() + 0.01) - 0.025, float3(0.045, ledge1() - 0.30, ledge2() + 0.16), 0.26, 8.0);
    a = nearer(a, turret(p, wide(ledge2() + 0.01) - 0.025, float3(0.055, ledge2() - 0.36, foot + 1.0), 0.32, 9.0));
    float w = wide(p.y) + chips;
    float3 shaft = float3(p.y > 0.9 ? w - abs(p.x) : -1.0, p.x / w, 0.0);
    // The arms that hold the ring: turrets side by side. Each hangs lower than the one farther out.
    float3 arm = turret(p, 0.42, float3(0.100, 0.60, 1.52), 0.2, 1.0);
    arm = nearer(arm, turret(p, 0.57, float3(0.078, 0.55, 1.41), 0.2, 2.0));
    arm = nearer(arm, turret(p, 0.71, float3(0.080, 0.45, 1.31), 0.2, 3.0));
    arm = nearer(arm, turret(p, 0.84, float3(0.076, 0.30, 1.19), 0.2, 4.0));
    arm = nearer(arm, turret(p, 0.97, float3(0.078, -0.22, 1.05), 0.45, 5.0));
    arm = nearer(arm, turret(p, 1.105, float3(0.088, -0.92, 0.90), 0.95, 6.0));
    arm = nearer(arm, turret(p, 1.235, float3(0.054, -0.16, 0.62), 0.50, 7.0));
    // The piece in front gives the stone. All pieces together give the edge, or the border of a front
    // piece is a little transparent and shows as a thin line.
    float all = max(max(a.x, arm.x) + chips, shaft.x);
    float3 front = a.x > 0.0 ? a : shaft.x > 0.0 ? shaft : nearer(a, arm);
    // Nothing shows through the ring.
    return float3(min(all, length(p) - 0.955), front.yz);
}

// More than 0 is tower.
float inside(float2 p) { return max(part(p).x, p.y > foot - 1.0 ? mound(p) : -1.0); }

// The place on the stone. The shaft is a cylinder, and each turret is one pier.
float2 around(float2 p) {
    float3 a = part(p);
    if (a.z != 0.0) return float2((a.y * 0.5 + a.z * 2.0) / 3.5, p.y);
    // One width for the full shaft, so the lines in the stone do not break at a ledge.
    return float2(asin(clamp(p.x / 0.60, -0.995, 0.995)) * 1.25, p.y);
}
"""
        const val STONE = """
// How far the stone stands out at this place.
float height(float2 p) {
    if (isRock(p)) {
        float2 q = p + 0.12 * (float2(fbm(p * 5.0, 50.0), fbm(p * 5.0, 51.0)) - 0.45);
        return 0.75 * pow(vein(float3(q * float2(3.2, 2.2), 52.0)), 1.5)
            + 0.35 * vein(float3(q * float2(8.0, 5.0), 53.0)) + 0.25 * fbm(p * 18.0, 54.0);
    }
    float2 u = around(p);
    // Large piers with small ones between them.
    float c = u.x * 3.5;
    float h = 0.55 * pow(abs(cos(c * 3.1416)), 0.45) + 0.24 * pow(abs(cos(c * 9.4248 + 0.6)), 0.7);
    // Arched niches between the piers.
    float v = u.y * 2.7 + 0.5 * floor(mod(c + 0.5, 2.0));
    float f = fract(v);
    float t = abs(fract(c) - 0.5) * 2.0;
    float arch = smoothstep(0.62, 0.50, t + 1.32 * max(0.0, 0.36 - f)) * smoothstep(0.10, 0.16, f) * smoothstep(0.93, 0.86, f);
    h -= 0.32 * arch * step(0.25, hash(float3(floor(c), floor(v), 4.0)));
    h += 0.18 * smoothstep(0.05, 0.0, abs(f - 0.03));
    h += 0.35 * smoothstep(0.05, 0.02, min(abs(u.y - ledge1() - 0.02), abs(u.y - ledge2() - 0.02)));
    // Weather.
    h -= 0.88 * pow(fbm(u * float2(5.0, 3.4), 2.0), 1.6);
    return h + 0.16 * fbm(u * float2(17.0, 11.0), 5.0);
}

half4 main(float2 at) {
    float2 p = (at - center) / r;
    float pixel = 1.0 / r;
    float solid = smoothstep(-pixel, pixel, inside(p));
    if (solid <= 0.0) return half4(0.0);

    bool rock = isRock(p);
    float3 a = part(p);
    float side = rock ? clamp(p.x * 0.5, -1.0, 1.0) : a.y;
    const float STEP = 0.0045;
    float h = height(p);
    // The limit keeps a bright line away from the border of two turrets.
    float dx = clamp((height(p + float2(STEP, 0.0)) - h) / STEP * 0.05, -1.1, 1.1);
    float dy = clamp((height(p + float2(0.0, STEP)) - h) / STEP * 0.05, -1.1, 1.1);
    float3 n = normalize(float3(side * 0.95 - dx, -dy, 0.75));
    float open = smoothstep(-0.15, 0.85, h);

    float3 stone = (rock ? float3(0.105, 0.110, 0.125) : float3(0.097, 0.119, 0.155))
        * (0.55 + 0.75 * fbm(p * float2(9.0, 5.0), 6.0));

    // The moon is at the top left. In a take the smoke makes it weak and red.
    float3 moon = normalize(float3(-0.75, -0.45, 0.42));
    float3 soft = mix(float3(0.90, 0.95, 1.00), float3(0.70, 0.43, 0.35), fire);
    float3 hard = mix(float3(0.90, 0.95, 1.00), float3(0.53, 0.29, 0.24), fire);
    float3 color = stone * (0.14 + 0.34 * open) * soft
        + stone * max(dot(n, moon), 0.0) * (0.25 + open) * 2.3 * hard;
    color += pow(max(dot(n, normalize(moon + float3(0.0, 0.0, 1.0))), 0.0), 16.0) * 0.13 * open
        * mix(float3(0.90, 0.95, 1.00), float3(1.0, 0.5, 0.25), fire);

    // The eye lights the stone that looks up. The fire on the ground lights the stone that looks down.
    float up = max(dot(n, normalize(float3(-p.x * 0.7, -1.0, 0.55))), 0.0) * exp(-max(length(p) - 1.0, 0.0) * 2.6);
    float down = max(dot(n, normalize(float3(side * 0.3, 0.9, 0.5))), 0.0) * exp(-max(foot - p.y - 0.15, 0.0) * 2.1);
    color += float3(1.0, 0.36, 0.08) * (up * (0.10 + 0.75 * fire) + down * 0.95 * fire) * (0.25 + 0.75 * open) * 0.62;

    // A few window slits.
    if (!rock && a.z == 0.0) {
        float2 g = around(p) * float2(7.2, 5.4);
        float2 f = fract(g);
        float own = hash(float3(floor(g), 31.0));
        float slit = smoothstep(0.20, 0.12, abs(f.x - 0.5)) * smoothstep(0.22, 0.30, f.y) * smoothstep(0.80, 0.72, f.y);
        slit *= step(0.80, own) * step(1.12, p.y);
        float flicker = 0.75 + 0.25 * noise(float3(floor(g) * 3.0, time * 4.0));
        color = mix(color, mix(float3(0.22, 0.21, 0.13), float3(1.0, 0.60, 0.18) * (0.8 + 0.4 * own) * flicker, fire), slit);
    }

    // Haze near the ground.
    color = mix(color, mix(float3(0.50, 0.54, 0.59), float3(0.55, 0.18, 0.04), fire), 0.13 * smoothstep(1.3, foot, p.y));
    return half4(half3(clamp(color, 0.0, 1.0) * solid), solid);
}
"""
    }
}
