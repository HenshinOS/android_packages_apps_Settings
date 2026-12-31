/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.kyant.backdrop

import org.intellij.lang.annotations.Language

/** The way out of the pane, also where the one of [RoundedRectSDF] is not defined. */
@Language("AGSL")
private const val WayOut =
    """
float2 wayOut(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 side = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) return side * normalize(q);
    return q.x > q.y ? float2(side.x, 0.0) : float2(0.0, side.y);
}"""

@Language("AGSL")
internal const val LiquidGlassShaderString =
    """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float2 extent;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float wave;
uniform float density;
uniform float depthEffect;
uniform float rainbow;

$RoundedRectSDF
$WayOut

float grain(float2 cell) {
    float3 p = fract(cell.xyx * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

// From 0 to 1, without any corner in it, as the eye would find that.
float swell(float2 p) {
    float2 cell = floor(p);
    float2 f = p - cell;
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(
        mix(grain(cell), grain(cell + float2(1.0, 0.0)), f.x),
        mix(grain(cell + float2(0.0, 1.0)), grain(cell + float2(1.0, 1.0)), f.x),
        f.y);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 inside = coord + offset;
    float2 centered = inside - halfSize;
    float radius = radiusAt(centered, cornerRadii);
    float depth = max(-sdRoundedRect(centered, halfSize, radius), 0.0);

    float2 place = inside / density * 0.021;
    float2 from = coord + (float2(swell(place + 3.7), swell(place + 17.3)) - 0.5) * wave;
    float2 apart = float2(0.0);
    if (depth < refractionHeight) {
        float x = 1.0 - depth / refractionHeight;
        float bend = (1.0 - sqrt(max(1.0 - x * x, 0.0))) * refractionAmount;
        float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
        float2 way = wayOut(centered, halfSize, gradRadius);
        if (depthEffect > 0.0) way = normalize(way + centered / max(length(centered), 1.0));
        from -= way * bend;
        apart = way * bend * rainbow;
    }
    float2 last = extent - 0.5;
    half4 color = content.eval(clamp(from, float2(0.5), last));
    if (rainbow > 0.0) {
        color.r = content.eval(clamp(from + apart, float2(0.5), last)).r;
        color.b = content.eval(clamp(from - apart, float2(0.5), last)).b;
    }
    return color;
}"""

@Language("AGSL")
internal const val LiquidRimShaderString =
    """
uniform float2 place;
uniform float2 size;
uniform float2 corners;
uniform float density;
uniform float strength;

$RoundedRectSDF
$WayOut

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = (coord - place) / density - halfSize;
    float corner = p.y < 0.0 ? corners.x : corners.y;
    float depth = -sdRoundedRect(p, halfSize, corner);
    float2 way = wayOut(p, halfSize, min(corner * 1.5, min(halfSize.x, halfSize.y)));
    float facing = dot(way, float2(-0.6, -0.8));
    float lit = 0.30 + 0.70 * pow(abs(facing), 1.6) * (facing > 0.0 ? 1.0 : 0.72);
    // Three lights on top of each other: from above, on the edge itself, and what it spreads.
    float dark = 1.0 - strength * 0.10 * (0.5 - 0.5 * clamp(p.y / halfSize.y, -1.0, 1.0));
    dark *= 1.0 - strength * lit * (1.0 - smoothstep(0.5, 1.9, depth));
    dark *= 1.0 - strength * 0.22 * lit * (1.0 - smoothstep(0.0, 6.0, depth));
    return half4(1.0 - dark);
}"""
