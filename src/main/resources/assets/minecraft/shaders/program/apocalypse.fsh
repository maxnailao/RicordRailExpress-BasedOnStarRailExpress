#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float AmbientStrength;
uniform float ShockProgress;
uniform float ShockStrength;
uniform float DistortionScale;
uniform vec3 AccentColor;
uniform float SealCount;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

float hash12(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453123);
}

void main() {
    vec2 uv = texCoord;
    float aspect = OutSize.x / max(1.0, OutSize.y);
    vec2 metric = vec2(aspect, 1.0);
    vec2 delta = (uv - 0.5) * metric;
    float distanceFromCenter = length(delta);
    float radial = distanceFromCenter / length(metric * 0.5);
    float edge = smoothstep(0.24, 0.98, radial);
    vec2 direction = delta / max(distanceFromCenter, 0.0001) / metric;

    float amb = clamp(AmbientStrength, 0.0, 1.15);
    float ambNorm = clamp(amb / 1.05, 0.0, 1.0);
    float sealFusion = clamp((SealCount - 1.0) / 3.0, 0.0, 1.0);

    // 1. Base sample with subtle persistent chromatic aberration (comfortable, non-dizzying)
    vec4 base = texture(DiffuseSampler, uv);
    vec3 color = base.rgb;
    if (amb > 0.001) {
        float steadyChroma = (0.0011 + 0.0017 * ambNorm) * mix(0.35, 1.0, DistortionScale);
        float r = texture(DiffuseSampler, clamp(uv + vec2(steadyChroma, 0.0), 0.0, 1.0)).r;
        float g = texture(DiffuseSampler, clamp(uv + vec2(0.0, steadyChroma * 0.25), 0.0, 1.0)).g;
        float b = texture(DiffuseSampler, clamp(uv - vec2(steadyChroma * 0.65, 0.0), 0.0, 1.0)).b;
        color = mix(color, vec3(r, g, b), 0.72 * ambNorm);
    }

    // 2. Awakening radial shockwave burst (refraction + RGB split + thematic flash)
    if (ShockStrength > 0.001) {
        float phase = radial - mix(0.07, 1.14, ShockProgress);
        float ring = exp(-pow(phase / 0.048, 2.0));
        float core = exp(-pow(phase / 0.018, 2.0));
        float warp = sin(phase * 72.0) * ring * ShockStrength * DistortionScale;
        vec2 displaced = uv + direction * warp * 0.026;
        vec2 fringe = direction * (0.006 * ring * ShockStrength * DistortionScale);
        vec3 refracted = vec3(
            texture(DiffuseSampler, clamp(displaced + fringe, 0.0, 1.0)).r,
            texture(DiffuseSampler, clamp(displaced, 0.0, 1.0)).g,
            texture(DiffuseSampler, clamp(displaced - fringe, 0.0, 1.0)).b
        );
        color = mix(color, refracted, smoothstep(0.08, 0.32, radial) * ring);
        float flash = (1.0 - smoothstep(0.0, 0.48, ShockProgress)) * (0.35 + 0.65 * edge);
        color += AccentColor * ShockStrength * (0.34 * flash + 0.60 * core * smoothstep(0.10, 0.34, radial));
        color = mix(color, (color - 0.5) * 1.24 + 0.5, ShockStrength * edge * 0.65);
    }

    // 3. Persistent Desperado-grade apocalyptic atmosphere (1->4 seals progressive, horseman -> abyssal fusion)
    if (amb > 0.001) {
        // Dynamic palette: single seal keeps horseman sky tint; multiple seals fuse toward abyssal crimson-violet
        vec3 abyssalEnd = vec3(0.76, 0.09, 0.26);
        vec3 moodColor = mix(AccentColor, abyssalEnd, sealFusion * 0.64);
        float pulse = 0.84 + 0.16 * sin(Time * (1.7 + sealFusion * 1.1));

        // Saturation & contrast lift (matches Desperado's punchy cinematic readability)
        float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
        color = mix(vec3(lum), color, 1.0 + 0.16 * ambNorm);
        color = (color - 0.5) * (1.0 + 0.14 * ambNorm) + 0.5;
        color = clamp(color, 0.0, 1.0);

        // Full-screen atmospheric color grade (immediately unmistakable even in screen center)
        // Combines multiplicative shadow tint + balanced color veil so dark rooms stay readable
        vec3 multiplied = color * mix(vec3(1.0), moodColor * 0.92 + vec3(0.24), 0.72);
        vec3 veilLayer = mix(multiplied, moodColor * (0.28 + 0.72 * lum), 0.42);
        float fullMix = (0.22 + 0.23 * ambNorm) * (0.88 + 0.12 * pulse);
        color = mix(color, veilLayer, clamp(fullMix, 0.0, 0.48));

        // Fine dynamic film grain (like crazy.fsh)
        float grain = (hash12(uv * OutSize * 0.35 + fract(Time * 1.73)) - 0.5) * (0.014 + 0.012 * ambNorm);
        color += grain;

        // Soft apocalyptic vignette + breathing rim aura
        color *= 1.0 - edge * (0.18 + 0.24 * ambNorm);
        float rim = smoothstep(0.50, 1.0, radial);
        color += mix(AccentColor, abyssalEnd, sealFusion * 0.45) * rim * (0.10 + 0.14 * ambNorm) * pulse;

        // 4. Seals 3-4 climax: animated edge veins + crimson-gold shimmer pulse (outer border only)
        if (SealCount > 2.5) {
            float climax = clamp((SealCount - 2.0) / 2.0, 0.0, 1.0);
            float angle = atan(delta.y, delta.x + 0.0001);
            float veins = sin(angle * 16.0 + radial * 28.0 - Time * 1.8 + sin(angle * 6.0 + Time * 0.85) * 1.7);
            float veinMask = smoothstep(0.20, 0.92, veins) * rim * rim;
            color *= 1.0 - climax * ambNorm * veinMask * 0.22;
            float shimmer = (0.5 + 0.5 * sin(Time * 3.1 - radial * 10.0)) * rim * rim;
            vec3 emberGlow = mix(AccentColor, vec3(1.0, 0.32, 0.22), 0.55);
            color += emberGlow * climax * ambNorm * shimmer * 0.14;
        }
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), base.a);
}
