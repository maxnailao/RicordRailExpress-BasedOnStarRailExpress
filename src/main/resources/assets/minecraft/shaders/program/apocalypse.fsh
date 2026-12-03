#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float AmbientStrength;
uniform float ShockProgress;
uniform float ShockStrength;
uniform float DistortionScale;
uniform vec3 AccentColor;
uniform vec4 KnightWeights;
uniform float SealCount;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

const float TWO_PI = 6.2831853;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm2(vec2 p) {
    float v = 0.0;
    v += 0.62 * vnoise(p);
    p = mat2(0.80, -0.60, 0.60, 0.80) * p * 2.03 + vec2(11.7, 5.3);
    v += 0.38 * vnoise(p);
    return v;
}

float ridged2(vec2 p) {
    float n1 = 1.0 - abs(vnoise(p) * 2.0 - 1.0);
    p = mat2(0.80, 0.60, -0.60, 0.80) * p * 2.15 + vec2(7.1, 13.4);
    float n2 = 1.0 - abs(vnoise(p) * 2.0 - 1.0);
    return n1 * 0.64 + n2 * 0.36;
}

// Sparse drifting specks (used for plague spores and rising war embers without grid seams).
float risingSpecks(vec2 uv, float aspect, float scale, float speed, float sway, float seed, float radius, float density) {
    vec2 p = vec2(uv.x * aspect, uv.y) * scale;
    p.y -= Time * speed;
    p.x += sin(p.y * 0.55 + Time * 0.85 + seed) * sway;
    vec2 id = floor(p);
    vec2 f = fract(p);
    float spawnRnd = hash12(id + vec2(seed * 1.37, seed * 0.71));
    float active = step(1.0 - density, spawnRnd);
    vec2 rnd = hash22(id + seed);
    vec2 center = mix(vec2(0.22), vec2(0.78), rnd);
    center.x += sin(Time * (1.4 + rnd.y * 1.8) + rnd.x * 12.0) * 0.08;
    float d = length(f - center);
    float twinkle = 0.55 + 0.45 * sin(Time * (2.6 + rnd.y * 3.4) + spawnRnd * 24.0);
    return active * smoothstep(radius, 0.0, d) * twinkle;
}

vec2 rotate2d(vec2 v, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(v.x * c - v.y * s, v.x * s + v.y * c);
}

void main() {
    vec2 uv = texCoord;
    float aspect = OutSize.x / max(1.0, OutSize.y);
    vec2 metric = vec2(aspect, 1.0);
    vec2 delta = (uv - 0.5) * metric;
    float distCenter = length(delta);
    float radial = distCenter / length(metric * 0.5);
    float edge = smoothstep(0.20, 0.98, radial);
    float outerFrame = smoothstep(0.30, 0.96, radial);
    float rim = smoothstep(0.48, 1.00, radial);
    vec2 unitDir = delta / max(distCenter, 0.0001);
    vec2 direction = unitDir / metric;

    float amb = clamp(AmbientStrength, 0.0, 1.15);
    float ambNorm = clamp(amb / 1.08, 0.0, 1.0);
    vec4 kw = clamp(KnightWeights, 0.0, 1.0);
    float totalW = kw.x + kw.y + kw.z + kw.w;
    float activeCount = max(totalW, SealCount);
    float multiFactor = clamp((activeCount - 1.0) / 3.0, 0.0, 1.0);

    // 1. Base sample + radial chromatic aberration (center stays razor sharp for aiming & readability)
    vec4 base = texture(DiffuseSampler, uv);
    vec3 color = base.rgb;
    if (amb > 0.001) {
        float chromaDist = smoothstep(0.18, 0.95, radial);
        float steadyChroma = (0.0012 + 0.0022 * ambNorm) * chromaDist * mix(0.30, 1.0, DistortionScale);
        if (steadyChroma > 0.0001) {
            float r = texture(DiffuseSampler, clamp(uv + direction * steadyChroma, 0.0, 1.0)).r;
            float b = texture(DiffuseSampler, clamp(uv - direction * steadyChroma * 0.85, 0.0, 1.0)).b;
            color = mix(color, vec3(r, color.g, b), 0.78 * ambNorm);
        }
    }

    // 2. Awakening radial shockwave burst (newly awakened knight blasts outward & injects its aura)
    if (ShockStrength > 0.001) {
        float phase = radial - mix(0.06, 1.15, ShockProgress);
        float pRing = phase / 0.050;
        float pCore = phase / 0.018;
        float ring = exp(-(pRing * pRing));
        float core = exp(-(pCore * pCore));
        float warp = sin(phase * 70.0) * ring * ShockStrength * DistortionScale;
        vec2 displaced = uv + direction * warp * 0.028;
        vec2 fringe = direction * (0.0065 * ring * ShockStrength * DistortionScale);
        vec3 refracted = vec3(
            texture(DiffuseSampler, clamp(displaced + fringe, 0.0, 1.0)).r,
            texture(DiffuseSampler, clamp(displaced, 0.0, 1.0)).g,
            texture(DiffuseSampler, clamp(displaced - fringe, 0.0, 1.0)).b
        );
        color = mix(color, refracted, smoothstep(0.07, 0.30, radial) * ring);
        float flash = (1.0 - smoothstep(0.0, 0.50, ShockProgress)) * (0.34 + 0.66 * edge);
        color += AccentColor * ShockStrength * (0.36 * flash + 0.64 * core * smoothstep(0.10, 0.34, radial));
        color = mix(color, (color - 0.5) * 1.24 + 0.5, ShockStrength * edge * 0.65);
    }

    // 3. Persistent multi-knight fused cinematic filter
    if (amb > 0.001) {
        // Four Horsemen curated cinematic palettes (primary / deep shadow / luminous highlight)
        vec3 cWhitePri = vec3(0.32, 0.94, 0.44);
        vec3 cWhiteShd = vec3(0.05, 0.24, 0.12);
        vec3 cWhiteHi  = vec3(0.76, 1.00, 0.62);

        vec3 cRedPri   = vec3(1.00, 0.22, 0.14);
        vec3 cRedShd   = vec3(0.28, 0.04, 0.05);
        vec3 cRedHi    = vec3(1.00, 0.64, 0.20);

        vec3 cBlackPri = vec3(0.62, 0.20, 0.98);
        vec3 cBlackShd = vec3(0.12, 0.03, 0.24);
        vec3 cBlackHi  = vec3(0.86, 0.48, 1.00);

        vec3 cPalePri  = vec3(0.24, 0.86, 0.98);
        vec3 cPaleShd  = vec3(0.04, 0.17, 0.25);
        vec3 cPaleHi   = vec3(0.76, 0.98, 1.00);

        // Dynamic equal-angle spatial fusion:
        // Active knights claim evenly-spaced drifting sectors (180 deg for 2, 120 deg for 3, 90 deg for 4),
        // warped by organic FBM currents so their colors weave vividly around the viewport without muddying.
        float flowNoise = fbm2(delta * 1.65 + vec2(Time * 0.12, -Time * 0.09));
        float wobbleAngle = (flowNoise - 0.5) * 1.35 + sin(radial * 3.8 - Time * 0.65) * 0.24;
        vec2 warpedDir = rotate2d(unitDir, wobbleAngle);
        // Smoothly damp directional split near the exact center crosshair to prevent any center pinch
        vec2 radialDir = warpedDir * smoothstep(0.02, 0.36, radial);

        vec4 spatialW;
        vec4 globalW;
        if (totalW > 0.001) {
            float invSum = 1.0 / totalW;
            globalW = kw * invSum;
            float baseSpin = Time * (0.20 + 0.09 * multiFactor);
            float aW = baseSpin;
            float aR = baseSpin + (kw.x * invSum) * TWO_PI;
            float aB = baseSpin + ((kw.x + kw.y) * invSum) * TWO_PI;
            float aP = baseSpin + ((kw.x + kw.y + kw.z) * invSum) * TWO_PI;

            float sharpness = mix(0.0, 2.35, smoothstep(0.0, 0.45, multiFactor));
            float dW = dot(radialDir, vec2(cos(aW), sin(aW)));
            float dR = dot(radialDir, vec2(cos(aR), sin(aR)));
            float dB = dot(radialDir, vec2(cos(aB), sin(aB)));
            float dP = dot(radialDir, vec2(cos(aP), sin(aP)));

            vec4 rawSpatial = vec4(
                kw.x * exp(dW * sharpness),
                kw.y * exp(dR * sharpness),
                kw.z * exp(dB * sharpness),
                kw.w * exp(dP * sharpness)
            );
            float spSum = max(rawSpatial.x + rawSpatial.y + rawSpatial.z + rawSpatial.w, 0.0001);
            spatialW = rawSpatial / spSum;
        } else {
            // Fallback on frame 0 before first client tick after shockwave start
            globalW = vec4(1.0, 0.0, 0.0, 0.0);
            spatialW = globalW;
        }

        // Spatial vivid zone palette vs cohesive center tone
        vec3 localPri = totalW > 0.001
            ? (cWhitePri * spatialW.x + cRedPri * spatialW.y + cBlackPri * spatialW.z + cPalePri * spatialW.w)
            : AccentColor;
        vec3 localShd = totalW > 0.001
            ? (cWhiteShd * spatialW.x + cRedShd * spatialW.y + cBlackShd * spatialW.z + cPaleShd * spatialW.w)
            : AccentColor * 0.24;
        vec3 localHi = totalW > 0.001
            ? (cWhiteHi * spatialW.x + cRedHi * spatialW.y + cBlackHi * spatialW.z + cPaleHi * spatialW.w)
            : mix(AccentColor, vec3(1.0), 0.45);

        // Cohesive cinematic base tint for center clarity (keeps dark moody unity instead of muddy gray)
        vec3 unifiedShd = mix(localShd, vec3(0.08, 0.05, 0.13), multiFactor * 0.45);
        float zoneMix = smoothstep(0.08, 0.72, radial);
        vec3 gradePri = mix(mix(localPri, vec3(0.62, 0.48, 0.68), multiFactor * 0.26), localPri, zoneMix);
        vec3 gradeShd = mix(unifiedShd, localShd, zoneMix);

        // 3a. Cinematic contrast, S-curve depth & Pale cold desaturation
        float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float satBoost = 1.0 + (0.16 - 0.14 * globalW.w) * ambNorm;
        color = mix(vec3(lum), color, satBoost);
        vec3 sCurve = color * color * (3.0 - 2.0 * color);
        color = mix(color, sCurve, 0.18 * ambNorm);
        color = (color - 0.5) * (1.0 + 0.15 * ambNorm) + 0.5;
        color = clamp(color, 0.0, 1.0);

        // 3b. Split-toned atmospheric grading (dark shadows sink deeply, mid/highlights glow with fused horsemen)
        float lum2 = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float shadowMask = pow(max(1.0 - lum2, 0.0001), 1.65);
        float highMask = smoothstep(0.32, 0.96, lum2);
        float breathe = 0.88 + 0.12 * sin(Time * (1.45 + 0.65 * multiFactor) + flowNoise * 2.4);

        // Multiplicative film dye + balanced highlight tint + gentle shadow atmospheric lift (dark rooms stay readable)
        vec3 dyed = color * mix(vec3(1.0), gradePri * 0.88 + vec3(0.26), 0.72);
        vec3 splitToned = dyed + gradeShd * shadowMask * (0.28 + 0.24 * edge) + localHi * highMask * (0.09 + 0.11 * zoneMix);
        float gradeAmount = (0.24 + 0.24 * ambNorm) * mix(0.74, 1.12, zoneMix) * breathe;
        color = mix(color, splitToned, clamp(gradeAmount, 0.0, 0.56));

        // 4. Stackable per-knight signature atmospheric omens (mid-to-outer viewport, center remains crystal clear)
        float omenBalance = 1.0 / mix(1.0, sqrt(max(1.0, totalW)), 0.50);
        float omenScale = ambNorm * omenBalance;

        // 4a. White Knight (Pestilence): rising toxic emerald miasma mist + floating bioluminescent spores
        if (kw.x > 0.001) {
            float wFactor = kw.x * omenScale;
            float wTerritory = mix(0.55, 1.18, spatialW.x);
            vec2 mistUv = vec2(uv.x * aspect * 2.5 + sin(Time * 0.32 + uv.y * 2.4) * 0.22, uv.y * 1.9 - Time * 0.16);
            float mist = smoothstep(0.36, 0.86, fbm2(mistUv));
            float lowEdge = outerFrame * (0.58 + 0.42 * smoothstep(0.82, 0.0, uv.y));
            float miasmaAlpha = mist * lowEdge * wFactor * wTerritory * 0.28;
            color = mix(color, mix(cWhiteShd * 1.6, cWhitePri, 0.62), clamp(miasmaAlpha, 0.0, 0.34));

            float spores = risingSpecks(uv, aspect, 11.5, 0.20, 0.42, 3.1, 0.17, 0.34)
                         + risingSpecks(uv, aspect, 19.0, 0.31, 0.28, 17.4, 0.14, 0.24) * 0.7;
            color += cWhiteHi * spores * outerFrame * wFactor * wTerritory * 0.52;
        }

        // 4b. Red Knight (Strife): ascending molten embers + pulsing scorched crimson heat along lower corners
        if (kw.y > 0.001) {
            float rFactor = kw.y * omenScale;
            float rTerritory = mix(0.55, 1.18, spatialW.y);
            float bottomBias = smoothstep(0.78, 0.0, uv.y);
            float heatWave = 0.72 + 0.28 * sin(Time * 2.7 + uv.x * 5.2 - flowNoise * 3.0);
            float scorchMask = outerFrame * (0.42 + 0.58 * bottomBias);
            color += mix(cRedPri, cRedHi, 0.28 * bottomBias) * scorchMask * heatWave * rFactor * rTerritory * 0.18;

            float embersA = risingSpecks(uv, aspect, 13.0, 0.52, 0.55, 31.7, 0.15, 0.38);
            float embersB = risingSpecks(uv, aspect, 23.0, 0.78, 0.36, 53.2, 0.13, 0.26);
            float emberMask = (embersA + embersB * 0.75) * outerFrame * (0.48 + 0.52 * bottomBias);
            color += mix(cRedPri, cRedHi, 0.72) * emberMask * rFactor * rTerritory * 0.72;
        }

        // 4c. Black Knight (Famine): creeping void-violet tendrils gripping the corners + devouring dark breath
        if (kw.z > 0.001) {
            float bFactor = kw.z * omenScale;
            float bTerritory = mix(0.58, 1.15, spatialW.z);
            vec2 vCoord = delta * 3.1 + rotate2d(unitDir, Time * 0.15) * 0.35;
            vec2 warpOff = vec2(fbm2(vCoord + Time * 0.11), fbm2(vCoord - Time * 0.09 + 4.2)) - 0.5;
            float ridge = ridged2(vCoord + warpOff * 1.15);
            float tendril = pow(clamp(ridge, 0.0001, 1.0), 3.6);
            float cornerGrip = smoothstep(0.42, 1.02, radial);
            float swallowPulse = 0.82 + 0.18 * sin(Time * 1.85 - radial * 5.5);

            // Devouring darkness + eerie amethyst rim along the creeping void cracks
            color *= 1.0 - cornerGrip * (0.16 + 0.24 * tendril) * swallowPulse * bFactor * bTerritory;
            float crackGlow = smoothstep(0.45, 0.92, tendril) * cornerGrip * swallowPulse;
            color += mix(cBlackPri, cBlackHi, 0.52) * crackGlow * bFactor * bTerritory * 0.42;
        }

        // 4d. Pale Knight (Death): crystalline hoarfrost filigree along rim + spectral frigid mist
        if (kw.w > 0.001) {
            float pFactor = kw.w * omenScale;
            float pTerritory = mix(0.55, 1.18, spatialW.w);
            vec2 frostUv = delta * 5.4;
            float crystalA = ridged2(frostUv + vec2(0.0, Time * 0.04));
            float crystalB = ridged2(rotate2d(frostUv, 0.7854) * 1.45 - vec2(Time * 0.03, 0.0));
            float crystalBase = clamp(crystalA * 0.55 + crystalB * 0.45, 0.0, 1.0);
            float frost = crystalBase * crystalBase * crystalBase;
            float frostMask = smoothstep(0.44, 1.00, radial);
            float glintBase = clamp(vnoise(frostUv * 3.8 + Time * 0.55), 0.0, 1.0);
            float g2 = glintBase * glintBase;
            float glint = g2 * g2 * g2 * glintBase;

            // Ghostly cold mist & crystalline frost highlights
            color = mix(color, mix(cPaleShd * 1.5, cPalePri, 0.48), clamp(frost * frostMask * pFactor * pTerritory * 0.26, 0.0, 0.30));
            color += cPaleHi * (frost * 0.28 + glint * 0.65) * frostMask * pFactor * pTerritory;
        }

        // 5. Flowing aurora rim & 3-4 seal climax (four-horsemen energy ribbons + gentle 4-seal heartbeat)
        float climax34 = smoothstep(2.15, 3.85, activeCount);
        float fullFour = smoothstep(3.35, 3.98, activeCount);

        // Slow double-beat ("lub-dub") ominous heartbeat at 4 seals (no camera shake, zero nausea)
        float beatPhase = fract(Time * 0.68);
        float b1 = (beatPhase - 0.14) / 0.055;
        float b2 = (beatPhase - 0.30) / 0.068;
        float beat1 = exp(-(b1 * b1));
        float beat2 = exp(-(b2 * b2)) * 0.68;
        float heartbeat = (beat1 + beat2) * fullFour * ambNorm * mix(0.45, 1.0, DistortionScale);

        // Seamless aurora ribbon using continuous warpedDir (zero atan seam)
        float ribbonWave = fbm2(warpedDir * 2.4 + vec2(radial * 3.2 - Time * 0.45, Time * 0.22));
        float auroraBand = smoothstep(0.28, 0.85, ribbonWave) * rim;
        vec3 auroraColor = mix(localPri, localHi, 0.38);
        color += auroraColor * auroraBand * (0.12 + 0.16 * ambNorm + 0.16 * climax34 + 0.12 * heartbeat);

        if (climax34 > 0.001) {
            // Seamless apocalyptic outer veins
            float veinPattern = ridged2(warpedDir * 4.5 + vec2(radial * 5.0 - Time * 0.38, Time * 0.18));
            float veinMask = pow(clamp(veinPattern, 0.0001, 1.0), 3.4) * rim * rim;
            color *= 1.0 - climax34 * ambNorm * veinMask * 0.24;
            float shimmer = (0.55 + 0.45 * sin(Time * 2.4 - radial * 8.0 + flowNoise * 4.0)) * rim * rim;
            color += auroraColor * climax34 * ambNorm * shimmer * (0.14 + 0.12 * fullFour);
        }

        // 6. Cinematic vignette (with 4-seal gentle heartbeat breath) + fine dynamic film grain
        float vignetteAmt = edge * (0.20 + 0.22 * ambNorm) + edge * 0.11 * heartbeat;
        color *= 1.0 - clamp(vignetteAmt, 0.0, 0.62);

        float grain = (hash12(uv * OutSize * 0.42 + fract(Time * 1.73) * 37.0) - 0.5) * (0.013 + 0.011 * ambNorm);
        color += grain;
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), base.a);
}
