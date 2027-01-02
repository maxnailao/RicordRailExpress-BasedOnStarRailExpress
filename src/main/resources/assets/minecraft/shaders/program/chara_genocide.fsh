#version 150
uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength, Tier, Proximity, InvertPulse, Motion, Elapsed, Breath;
uniform vec4 CutA, CutB, KnifeImpact;
uniform float CutPower, LastCut, Erasure;
in vec2 texCoord;
out vec4 fragColor;

float lightness(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
vec3 tap(vec2 p) { return texture(DiffuseSampler, clamp(p, 0.0, 1.0)).rgb; }

vec2 shear(vec2 uv, vec4 line) {
    if (length(line.zw - line.xy) < 0.0001) return vec2(0.0);
    vec2 v = (line.zw - line.xy) * OutSize;
    vec2 p = (uv - line.xy) * OutSize;
    float len = max(length(v), 0.001);
    vec2 axis = v / len;
    float d = dot(p, vec2(-axis.y, axis.x));
    float a = dot(p, axis);
    float reach = 1.0 - smoothstep(0., 48., max(-a, a - len));
    return axis * sign(d) * reach * (1.0 - smoothstep(8., 98., abs(d)));
}

void main() {
    vec2 uv = texCoord;
    if (CutPower > 0.) {
        uv += round(clamp(shear(uv, CutA) + shear(uv, CutB), -1., 1.) * 4. * CutPower) / OutSize;
    }
    if (LastCut > 0.) {
        vec2 n = vec2(-.39073, .92050);
        vec2 p = (uv - .5) * OutSize;
        float jump = smoothstep(.42, .84, LastCut);
        uv -= sign(dot(n, p)) * jump * (n * .112 + vec2(.032, .014)) * OutSize.y / OutSize;
    }
    vec2 delta = uv - 0.5;
    float dist = length(delta);
    vec2 dir = normalize(delta + vec2(0.0001));
    float edge = smoothstep(0.16, 0.92, dist * 2.0);
    float breath = clamp(Breath, 0.0, 1.0);
    float tearWeight = max(smoothstep(0.45, 0.90, Tier) * 0.45, max(smoothstep(0.50, 0.95, Proximity) * 0.35, InvertPulse));
    if (tearWeight > 0.02 && abs(delta.y) > 0.28) {
        vec2 seed = floor(vec2(uv.y * 90.0, Elapsed * 10.0));
        float hash = fract(sin(dot(seed, vec2(12.9898, 78.233))) * 43758.5453);
        if (abs(hash - 0.5) > 0.47 && fract(uv.y * 90.0) * OutSize.y < 160.0)
            uv.x += sign(hash - 0.5) * Strength * tearWeight * (0.0025 + 0.009 * InvertPulse);
    }
    vec3 baseCol = tap(uv);
    float luma = lightness(baseCol);
    if (Erasure > 0.001) {
        float red = smoothstep(0.23, 0.63, baseCol.r - max(baseCol.g, baseCol.b));
        vec3 soul = mix(vec3(luma), baseCol, red);
        float erosion = edge * (0.23 + Erasure * (0.51 + 0.13 * breath));
        if (Erasure > 0.55 && edge > 0.45) {
            vec2 cell = floor(uv * OutSize / 12.0);
            float noise = fract(dot(0.1031 * cell, fract(cell.yx * 0.11369 + 0.37)));
            erosion += step(noise, edge * (Erasure - 0.55)) * 0.47;
        }
        fragColor = vec4(mix(soul, vec3(0.10, 0.0, 0.01), min(erosion, 1.0)), 1.0);
        return;
    }
    vec3 col = mix(baseCol, vec3(luma), 0.36 * Strength);
    col = (col - 0.45) * (1.0 + 0.28 * Strength + 0.12 * Tier * Strength) + 0.45;
    float shade = (1.0 - smoothstep(0.05, 0.7, luma)) * Strength;
    col = mix(col, vec3(0.24, 0.012, 0.028), shade * (0.36 + 0.09 * breath + 0.14 * Proximity));
    float ghostAmt = (0.0045 + Tier * 0.0055 + Proximity * 0.009 + Motion * 0.0065) * Strength * (0.28 + 0.72 * edge);
    float a = lightness(tap(uv + dir * ghostAmt));
    float b = lightness(tap(uv + dir * ghostAmt * 1.9));
    float c = lightness(tap(uv - vec2(ghostAmt * 1.1, 0.0)));
    float mask = smoothstep(0.08, 0.28, dist) * Strength;
    float energy = abs(a - luma) + 0.52 * abs(b - luma) + 0.6 * abs(c - luma);
    col.b = mix(col.b, tap(uv - dir * ghostAmt * 0.72).b, mask * 0.32);
    col = mix(col, vec3(1.0, 0.06, 0.14), mask * min(0.85, energy));
    col = mix(col, vec3(0.12 + 0.06 * breath, 0.0, 0.012),
              edge * Strength * (0.38 + 0.16 * Tier + 0.17 * Proximity + 0.08 * breath));
    if (InvertPulse > 0.005) {
        vec3 neg = vec3(1.0) - baseCol;
        float v = lightness(neg);
        vec3 hot = mix(vec3(1.0, 0.06, 0.16), vec3(1.0, 0.86, 0.89), smoothstep(0.62, 0.84, v));
        neg = mix(vec3(0.02, 0.0, 0.01), hot, smoothstep(0.32, 0.47, v));
        vec2 burst = delta * 0.065 * InvertPulse;
        neg.rb += vec2(luma - lightness(tap(uv + burst)), luma - lightness(tap(uv - burst)));
        neg.r += 0.32 * (1.0 - smoothstep(0.0, 0.66, dist));
        col = mix(col, neg, clamp(InvertPulse, 0.0, 1.0));
    }
    if (KnifeImpact.z > 0.) {
        float r = length((uv - KnifeImpact.xy) * OutSize) / OutSize.y;
        float weight = 1. - smoothstep(.04, max(.06, KnifeImpact.w), r);
        col = mix(col, vec3(1. - smoothstep(.14, .55, luma)), weight * KnifeImpact.z);
    }
    col = mix(col, vec3(luma), smoothstep(0., .24, LastCut));
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
