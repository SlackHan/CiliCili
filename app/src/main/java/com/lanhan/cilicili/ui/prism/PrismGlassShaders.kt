package com.lanhan.cilicili.ui.prism

import kotlin.math.abs
import kotlin.math.min

/**
 * Physically accurate AGSL rounded-capsule lens shader adapted from FlClash
 * (`prism_ui/shaders/liquid_glass.frag`):
 * - Positive `uRefractionAmount`: circular inward bevel for bars / pills.
 * - Negative `uRefractionAmount`: iOS 27 outward-bending raised lens droplet.
 * - Chromatic dispersion occurs strictly along displaced edges (`normal.yx`).
 */
internal const val LIQUID_GLASS_LENS_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uRefractionHeight;
uniform float uRefractionAmount;
uniform float uDispersion;
uniform float uBrightness;
uniform float uContrast;

float sdRoundedBox(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 halfSize = uSize * 0.5;
    float halfMinor = min(halfSize.x, halfSize.y);
    float2 p = coord - halfSize;
    float r = clamp(uCornerRadius, 1.0, halfMinor);
    float sd = sdRoundedBox(p, halfSize, r);
    float depth = max(-sd, 0.0);

    float bevel = max(min(uRefractionHeight, halfMinor * 0.55), 1.0);
    float innerLimit = max(bevel, uDispersion > 0.01 ? 18.0 : 0.0);
    if (uRefractionAmount >= 0.0 && depth >= innerLimit) {
        half4 flatCol = content.eval(coord);
        half3 flatRgb = flatCol.rgb;
        if (abs(uContrast) > 0.005) {
            half3 mid = half3(0.5 * flatCol.a);
            flatRgb = clamp((flatRgb - mid) * (1.0 + uContrast) + mid, half3(0.0), half3(flatCol.a));
        }
        return half4(clamp(flatRgb * uBrightness, half3(0.0), half3(flatCol.a)), flatCol.a);
    }

    float2 eps = float2(1.0, 0.0);
    float gx = sdRoundedBox(p + eps.xy, halfSize, r) - sdRoundedBox(p - eps.xy, halfSize, r);
    float gy = sdRoundedBox(p + eps.yx, halfSize, r) - sdRoundedBox(p - eps.yx, halfSize, r);
    float2 normal = normalize(float2(gx, gy) + float2(0.0001, 0.0001));

    float2 shift = float2(0.0, 0.0);
    if (uRefractionAmount < 0.0) {
        float outerRise = smoothstep(0.0, bevel, depth);
        float innerFall = 1.0 - smoothstep(bevel, halfMinor, depth);
        shift = normal * (-uRefractionAmount * outerRise * innerFall);
    } else if (depth < bevel) {
        float rise = 1.0 - clamp(depth / bevel, 0.0, 1.0);
        float d = min(uRefractionAmount, halfMinor) * (1.0 - sqrt(max(1.0 - rise * rise, 0.0)));
        shift = -normal * d;
    }

    float2 maxCoord = max(uSize - float2(1.0, 1.0), float2(1.0, 1.0));
    float2 basePos = clamp(coord + shift, float2(0.0, 0.0), maxCoord);
    half4 baseCol = content.eval(basePos);

    if (uDispersion > 0.01 && depth < 18.0) {
        float fade = 1.0 - smoothstep(10.0, 18.0, depth);
        float2 part = normal.yx * (0.5 * uDispersion * fade);
        half4 rCol = content.eval(clamp(basePos + part, float2(0.0, 0.0), maxCoord));
        half4 bCol = content.eval(clamp(basePos - part, float2(0.0, 0.0), maxCoord));
        baseCol = half4(rCol.r, baseCol.g, bCol.b, max(baseCol.a, max(rCol.a, bCol.a)));
    }

    half3 rgb = baseCol.rgb;
    if (abs(uContrast) > 0.005) {
        half3 mid = half3(0.5 * baseCol.a);
        rgb = clamp((rgb - mid) * (1.0 + uContrast) + mid, half3(0.0), half3(baseCol.a));
    }
    return half4(clamp(rgb * uBrightness, half3(0.0), half3(baseCol.a)), baseCol.a);
}
"""

/**
 * Dual-pill `smoothMin` metaball SDF refraction shader for [PrismGooGlassCanvas],
 * matching FlClash `prism_ui/lib/liquid_glass.dart` (`LiquidGlassGoo`).
 *
 * All geometry uniforms (`uPlatter`, `uDroplet`, `uBlend`) are expressed in local
 * `glassBounds` pixel coordinates so refraction bevels and chromatic dispersion hug
 * the true fused platter, neck, and droplet outline with zero bounding-box seams.
 */
internal const val LIQUID_GLASS_GOO_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float4 uPlatter;
uniform float uPlatterRadius;
uniform float4 uDroplet;
uniform float uDropletRadius;
uniform float uBlend;
uniform float uRefractionHeight;
uniform float uRefractionAmount;
uniform float uDispersion;
uniform float uBrightness;
uniform float uContrast;

float sdRoundedBox(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float sminPoly(float a, float b, float k) {
    if (k <= 0.001) return min(a, b);
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

float sceneSdf(float2 coord) {
    float rA = clamp(uPlatterRadius, 1.0, max(1.0, min(uPlatter.z, uPlatter.w)));
    float dA = sdRoundedBox(coord - uPlatter.xy, max(uPlatter.zw, float2(1.0)), rA);
    if (uDroplet.z <= 0.5 || uDroplet.w <= 0.5) {
        return dA;
    }
    float rB = clamp(uDropletRadius, 1.0, max(1.0, min(uDroplet.z, uDroplet.w)));
    float dB = sdRoundedBox(coord - uDroplet.xy, max(uDroplet.zw, float2(1.0)), rB);
    return sminPoly(dA, dB, uBlend);
}

half4 main(float2 coord) {
    float sd = sceneSdf(coord);
    float depth = max(-sd, 0.0);

    float halfMinor = max(1.0, min(uPlatter.z, uPlatter.w));
    float bevel = max(min(uRefractionHeight, halfMinor * 0.55), 1.0);
    float innerLimit = max(bevel, uDispersion > 0.01 ? 18.0 : 0.0);
    if (depth >= innerLimit) {
        half4 flatCol = content.eval(coord);
        half3 flatRgb = flatCol.rgb;
        if (abs(uContrast) > 0.005) {
            half3 mid = half3(0.5 * flatCol.a);
            flatRgb = clamp((flatRgb - mid) * (1.0 + uContrast) + mid, half3(0.0), half3(flatCol.a));
        }
        return half4(clamp(flatRgb * uBrightness, half3(0.0), half3(flatCol.a)), flatCol.a);
    }

    float2 eps = float2(1.0, 0.0);
    float gx = sceneSdf(coord + eps.xy) - sceneSdf(coord - eps.xy);
    float gy = sceneSdf(coord + eps.yx) - sceneSdf(coord - eps.yx);
    float2 normal = normalize(float2(gx, gy) + float2(0.0001, 0.0001));

    float2 shift = float2(0.0, 0.0);
    if (depth < bevel) {
        float rise = 1.0 - clamp(depth / bevel, 0.0, 1.0);
        float d = min(uRefractionAmount, halfMinor) * (1.0 - sqrt(max(1.0 - rise * rise, 0.0)));
        shift = -normal * d;
    }

    float2 maxCoord = max(uSize - float2(1.0, 1.0), float2(1.0, 1.0));
    float2 basePos = clamp(coord + shift, float2(0.0, 0.0), maxCoord);
    half4 baseCol = content.eval(basePos);

    if (uDispersion > 0.01 && depth < 18.0) {
        float fade = 1.0 - smoothstep(10.0, 18.0, depth);
        float2 part = normal.yx * (0.5 * uDispersion * fade);
        half4 rCol = content.eval(clamp(basePos + part, float2(0.0, 0.0), maxCoord));
        half4 bCol = content.eval(clamp(basePos - part, float2(0.0, 0.0), maxCoord));
        baseCol = half4(rCol.r, baseCol.g, bCol.b, max(baseCol.a, max(rCol.a, bCol.a)));
    }

    half3 rgb = baseCol.rgb;
    if (abs(uContrast) > 0.005) {
        half3 mid = half3(0.5 * baseCol.a);
        rgb = clamp((rgb - mid) * (1.0 + uContrast) + mid, half3(0.0), half3(baseCol.a));
    }
    return half4(clamp(rgb * uBrightness, half3(0.0), half3(baseCol.a)), baseCol.a);
}
"""
