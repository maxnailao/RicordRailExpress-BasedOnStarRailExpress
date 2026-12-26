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
uniform float ActMode;
uniform vec2 ActTwoWeights;
uniform vec3 TrumpetColor;
uniform float TrumpetStrength;
uniform float OmenBalance;
uniform float SanctuaryInside;
uniform float DimAmount;
uniform float AshCurl;
uniform float SilenceAmount;
uniform float CrackAmount;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

const float TWO_PI = 6.2831853;

void main() {
    vec2 uv = texCoord;
    float aspect = OutSize.x / max(1.0, OutSize.y);
    vec2 metric = vec2(aspect, 1.0);
    vec2 delta = (uv - 0.5) * metric;
    float distCenter = length(delta);
    float radial = distCenter / length(metric * 0.5);
    float edge = smoothstep(0.22, 0.98, radial);
    float rim = smoothstep(0.54, 1.00, radial);
    vec2 unitDir = delta / max(distCenter, 0.0001);
    vec2 direction = unitDir / metric;

    float amb = clamp(AmbientStrength, 0.0, 1.15);
    float ambNorm = clamp(amb / 1.08, 0.0, 1.0);
    vec4 kw = clamp(KnightWeights, 0.0, 1.0);
    float totalW = kw.x + kw.y + kw.z + kw.w;
    float activeCount = max(totalW, SealCount);
    float multiFactor = clamp((activeCount - 1.0) / 3.0, 0.0, 1.0);

    vec4 base = texture(DiffuseSampler, uv);
    vec3 color = base.rgb;

    // 1. Short awakening shockwave burst (0.76s right when a seal breaks)
    if (ShockStrength > 0.001) {
        float phase = radial - mix(0.06, 1.15, ShockProgress);
        float pRing = phase / 0.050;
        float pCore = phase / 0.018;
        float ring = exp(-(pRing * pRing));
        float core = exp(-(pCore * pCore));
        float warp = sin(phase * 68.0) * ring * ShockStrength * DistortionScale;
        vec2 displaced = uv + direction * warp * 0.024;
        vec2 fringe = direction * (0.0055 * ring * ShockStrength * DistortionScale);
        vec3 refracted = vec3(
            texture(DiffuseSampler, clamp(displaced + fringe, 0.0, 1.0)).r,
            texture(DiffuseSampler, clamp(displaced, 0.0, 1.0)).g,
            texture(DiffuseSampler, clamp(displaced - fringe, 0.0, 1.0)).b
        );
        color = mix(color, refracted, smoothstep(0.07, 0.30, radial) * ring);
        if (ActMode == 1.0 && AccentColor.g < 0.2 && AccentColor.b < 0.3)
            color += vec3(46,123,255)/255.0 * ShockStrength * ring * smoothstep(0.0,0.05,phase);
        float flash = (1.0 - smoothstep(0.0, 0.50, ShockProgress)) * (0.32 + 0.68 * edge);
        color += AccentColor * ShockStrength * (0.34 * flash + 0.62 * core * smoothstep(0.10, 0.34, radial));
        color = mix(color, (color - 0.5) * 1.22 + 0.5, ShockStrength * edge * 0.60);
    }

    // 2. Clean, rock-steady multi-knight cinematic tint (zero procedural noise/blobs/twitching)
    if (ActMode == 0.0 && amb > 0.001) {
        vec3 cWhitePri = vec3(0.32, 0.90, 0.44);
        vec3 cWhiteShd = vec3(0.05, 0.19, 0.10);

        vec3 cRedPri   = vec3(0.96, 0.22, 0.16);
        vec3 cRedShd   = vec3(0.24, 0.04, 0.05);

        vec3 cBlackPri = vec3(0.60, 0.22, 0.94);
        vec3 cBlackShd = vec3(0.11, 0.03, 0.21);

        vec3 cPalePri  = vec3(0.26, 0.84, 0.96);
        vec3 cPaleShd  = vec3(0.04, 0.15, 0.22);

        // Pure analytic multi-knight directional fusion:
        // Active knights occupy evenly-spaced smooth sectors around the border (no noise, no wobble).
        vec2 radialDir = unitDir * smoothstep(0.05, 0.48, radial);
        vec4 spatialW;
        vec4 globalW;
        if (totalW > 0.001) {
            float invSum = 1.0 / totalW;
            globalW = kw * invSum;
            float baseSpin = Time * 0.05;
            float aW = baseSpin;
            float aR = baseSpin + (kw.x * invSum) * TWO_PI;
            float aB = baseSpin + ((kw.x + kw.y) * invSum) * TWO_PI;
            float aP = baseSpin + ((kw.x + kw.y + kw.z) * invSum) * TWO_PI;

            float sharpness = mix(0.0, 2.05, smoothstep(0.0, 0.45, multiFactor));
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
            globalW = vec4(1.0, 0.0, 0.0, 0.0);
            spatialW = globalW;
        }

        vec3 localPri = totalW > 0.001
            ? (cWhitePri * spatialW.x + cRedPri * spatialW.y + cBlackPri * spatialW.z + cPalePri * spatialW.w)
            : AccentColor;
        vec3 localShd = totalW > 0.001
            ? (cWhiteShd * spatialW.x + cRedShd * spatialW.y + cBlackShd * spatialW.z + cPaleShd * spatialW.w)
            : AccentColor * 0.22;

        // Keep center cohesive & crystal clear; let outer border express richer fused horseman hues
        float zoneMix = smoothstep(0.10, 0.78, radial);
        vec3 gradePri = mix(mix(localPri, vec3(0.58, 0.46, 0.66), multiFactor * 0.28), localPri, zoneMix);
        vec3 gradeShd = mix(mix(localShd, vec3(0.08, 0.05, 0.13), multiFactor * 0.45), localShd, zoneMix);

        // Gentle cinematic contrast & saturation (Pale adds subtle cold desaturation)
        float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float satBoost = 1.0 + (0.12 - 0.12 * globalW.w) * ambNorm;
        color = mix(vec3(lum), color, satBoost);
        color = (color - 0.5) * (1.0 + 0.12 * ambNorm) + 0.5;
        color = clamp(color, 0.0, 1.0);

        // Clean split-toned atmospheric dye (shadows remain readable in dark rooms)
        float lum2 = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float shadowMask = pow(max(1.0 - lum2, 0.0001), 1.6);
        vec3 dyed = color * mix(vec3(1.0), gradePri * 0.88 + vec3(0.26), 0.68)
                  + gradeShd * shadowMask * (0.24 + 0.18 * edge);
        float gradeAmount = (0.20 + 0.20 * ambNorm) * mix(0.72, 1.08, zoneMix);
        color = mix(color, dyed, clamp(gradeAmount, 0.0, 0.48));

        // Soft steady vignette + clean subtle rim wash that frames the HUD vanilla particle border
        float fullFour = smoothstep(3.35, 3.98, activeCount);
        vec3 rimTint = mix(localPri, vec3(1.0, 0.86, 0.54), 0.16 * fullFour);
        color *= 1.0 - edge * (0.16 + 0.18 * ambNorm);
        color += rimTint * rim * (0.06 + 0.09 * ambNorm);
    }

    if (ActMode == 1.0) {
        float border = smoothstep(0.74, 1.0, 2.0 * max(abs(uv.x - 0.5), abs(uv.y - 0.5)));
        float sector = smoothstep(0.47, 0.53, uv.x);
        vec3 dye = mix(vec3(244, 200, 96), vec3(200, 30, 50), sector) / 255.0;
        float weight = mix(ActTwoWeights.x, ActTwoWeights.y, sector);
        vec3 scene = color;
        color += (1.0 - color) * dye * border * weight;
        float tint = TrumpetStrength * (0.06 + 0.24 * border) * (1.0 - SanctuaryInside);
        color = mix(color, TrumpetColor, tint);
        color += vec3(1.0,0.55,0.18) * border * max(OmenBalance,0.0) * 0.0002;
        color = mix(color, vec3(1.0,0.89,0.64), 0.08 * SanctuaryInside);
        vec2 corner = abs(uv * 2.0 - 1.0);
        float curl = corner.x * corner.y + 0.014 * sin(uv.x * 87.0 + uv.y * 111.0 + Time);
        float fold = smoothstep(1.0 - 0.38 * AshCurl, 1.06 - 0.16 * AshCurl, curl);
        color = mix(color, vec3(0.067,0.04,0.03), fold * AshCurl * 0.8);
        color += vec3(1.0,0.32,0.06) * smoothstep(0.9,1.0,AshCurl) * fold * (1.0-fold);
        float floorLight = 1.0 - (0.30 + 0.15 * border);
        color = max(scene * floorLight, color * (1.0 - DimAmount * (1.0 - floorLight)));
    } else if (ActMode == 2.0) {
        color = mix(base.rgb, vec3(dot(base.rgb, vec3(0.2126, 0.7152, 0.0722))), 0.60 * SilenceAmount);
        if (CrackAmount > 0.0) {
            float a = atan(delta.y, delta.x + 0.00001);
            float vein = abs(sin(5.0*a + 0.23*sin(44.0*distCenter) + 0.1*sin(100.0*distCenter)));
            float split = (1.0-smoothstep(0.0,0.013,vein*distCenter))
                        * (1.0-smoothstep(CrackAmount,CrackAmount+0.04,radial));
            color = mix(color, vec3(0.54,0.067,0.114), split*CrackAmount);
            color *= 1.0-0.42*rim*CrackAmount;
        }
    } else if (ActMode == 3.0) {
        float warm = 1.0 - SilenceAmount;
        vec3 pearl = vec3(1.0,0.95,0.83) + 0.07*cos(vec3(0.0,2.1,4.2)+Time+radial*8.0);
        color = mix(base.rgb, vec3(dot(base.rgb,vec3(0.2126,0.7152,0.0722))), SilenceAmount*0.60);
        color = mix(color,pearl,warm*(0.11+0.22*edge));
    } else if (ActMode == 4.0) {
        float border = smoothstep(0.67,1.0,2.0*max(abs(uv.x-0.5),abs(uv.y-0.5)));
        color = mix(base.rgb, vec3(0.18,0.035,0.045), border*0.56);
        color += vec3(1.0,0.32,0.09)*border*border*(0.08+0.04*sin(Time*2.0+uv.x*19.0));
    }
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
