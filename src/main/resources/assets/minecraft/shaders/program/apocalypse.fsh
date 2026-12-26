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
uniform float FinaleProgress;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

const float TWO_PI = 6.2831853;

vec3 prism(vec2 at, vec2 offset) {
    return vec3(texture(DiffuseSampler, clamp(at+offset,0.0,1.0)).r,
                texture(DiffuseSampler, clamp(at,0.0,1.0)).g,
                texture(DiffuseSampler, clamp(at-offset,0.0,1.0)).b);
}

float ridge(float d, float width) {
    float t = d / width;
    return exp(-t*t);
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

// 折线在主干的局部坐标中生成，分叉起点与主干共享同一个折点。
float jag(float x, float seed) {
    float t = x * 37.0;
    return mix(sin(floor(t)*23.73+seed),sin((floor(t)+1.0)*23.73+seed),fract(t))
           * min(0.015, max(0.0, x)*0.14);
}

float fracture(vec2 p, vec2 axis, float seed, float extent) {
    float x = dot(p,axis);
    float y = dot(p,vec2(-axis.y,axis.x));
    return max(abs(y-jag(x,seed)),max(-x,x-extent));
}

// 柔美星尘点阵（纯解析，零高频闪烁噪点）
float starField(vec2 p, float scale, float drift) {
    vec2 g = p * scale;
    vec2 id = floor(g);
    vec2 f = fract(g) - 0.5;
    float h = hash21(id);
    if (h < 0.72) return 0.0;
    vec2 center = vec2(fract(h * 17.3) - 0.5, fract(h * 31.7) - 0.5) * 0.56;
    float d = length(f - center);
    float twinkle = 0.55 + 0.45 * sin(Time * (1.4 + h * 2.6) + h * 41.0 + drift);
    return smoothstep(0.095, 0.012, d) * twinkle * (0.45 + 0.55 * h);
}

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
        if (ActMode == 1.0) {
            bool judge = AccentColor.g < 0.35;
            vec3 halo = judge ? vec3(0.14, 0.46, 1.0) : vec3(1.0, 0.68, 0.32);
            vec3 heat = judge ? vec3(1.0, 0.07, 0.16) : vec3(1.0, 0.94, 0.74);
            color = mix(color, prism(displaced, fringe * 2.6), ring * ShockStrength * 0.80);
            color += ShockStrength * (heat * 0.52 * core + halo * 0.68 * ridge(phase - 0.052, 0.026)
                     + heat * 0.22 * ridge(phase + 0.045, 0.10));
            // 水平变形光耀脉冲
            float anamorphic = exp(-abs(delta.y) * 26.0) * exp(-abs(delta.x) * 2.2) * (1.0 - ShockProgress);
            color += mix(heat, halo, 0.4) * anamorphic * ShockStrength * 0.65;
        }
        float flash = (1.0 - smoothstep(0.0, 0.50, ShockProgress)) * (0.32 + 0.68 * edge);
        color += AccentColor * ShockStrength * (0.34 * flash + 0.62 * core * smoothstep(0.10, 0.34, radial));
        color = mix(color, (color - 0.5) * 1.22 + 0.5, ShockStrength * edge * 0.60);
    }

    // 2. Clean, rock-steady multi-knight cinematic tint (Act 1 unchanged in feel)
    if (ActMode == 0.0 && amb > 0.001) {
        vec3 cWhitePri = vec3(0.32, 0.90, 0.44);
        vec3 cWhiteShd = vec3(0.05, 0.19, 0.10);

        vec3 cRedPri   = vec3(0.96, 0.22, 0.16);
        vec3 cRedShd   = vec3(0.24, 0.04, 0.05);

        vec3 cBlackPri = vec3(0.60, 0.22, 0.94);
        vec3 cBlackShd = vec3(0.11, 0.03, 0.21);

        vec3 cPalePri  = vec3(0.26, 0.84, 0.96);
        vec3 cPaleShd  = vec3(0.04, 0.15, 0.22);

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

        float zoneMix = smoothstep(0.10, 0.78, radial);
        vec3 gradePri = mix(mix(localPri, vec3(0.58, 0.46, 0.66), multiFactor * 0.28), localPri, zoneMix);
        vec3 gradeShd = mix(mix(localShd, vec3(0.08, 0.05, 0.13), multiFactor * 0.45), localShd, zoneMix);

        float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float satBoost = 1.0 + (0.12 - 0.12 * globalW.w) * ambNorm;
        color = mix(vec3(lum), color, satBoost);
        color = (color - 0.5) * (1.0 + 0.12 * ambNorm) + 0.5;
        color = clamp(color, 0.0, 1.0);

        float lum2 = dot(color, vec3(0.2126, 0.7152, 0.0722));
        float shadowMask = pow(max(1.0 - lum2, 0.0001), 1.6);
        vec3 dyed = color * mix(vec3(1.0), gradePri * 0.88 + vec3(0.26), 0.68)
                  + gradeShd * shadowMask * (0.24 + 0.18 * edge);
        float gradeAmount = (0.20 + 0.20 * ambNorm) * mix(0.72, 1.08, zoneMix);
        color = mix(color, dyed, clamp(gradeAmount, 0.0, 0.48));

        float fullFour = smoothstep(3.35, 3.98, activeCount);
        vec3 rimTint = mix(localPri, vec3(1.0, 0.86, 0.54), 0.16 * fullFour);
        color *= 1.0 - edge * (0.16 + 0.18 * ambNorm);
        color += rimTint * rim * (0.06 + 0.09 * ambNorm);
    }

    vec2 frame = abs(uv * 2.0 - 1.0);
    float border = smoothstep(0.50, 1.0, max(frame.x, frame.y));
    float theta = atan(delta.y, delta.x + 0.000001);
    float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
    float p = FinaleProgress;

    if (ActMode == 1.0) {
        // 第二幕：光暗双极割裂 + 圣域柔和金光 + 四号角天象与热浪
        vec3 scene = color;
        float spin = Time * 0.095;
        float pole = dot(unitDir, vec2(cos(spin), sin(spin))) * smoothstep(0.05, 0.58, radial);
        vec2 weights = ActTwoWeights * exp(vec2(pole, -pole) * 2.45);
        float ratio = weights.y / max(0.0001, weights.x + weights.y);
        vec3 sun = vec3(1.0, 0.80, 0.40);
        vec3 blood = mix(vec3(0.92, 0.08, 0.18), vec3(0.18, 0.48, 1.0), 0.5 + 0.45 * sin(theta * 2.0 - spin * 3.2));
        vec3 dye = mix(sun, blood, ratio);
        float shadowMask = pow(max(0.0001, 1.0 - lum), 1.55);
        float zone = max(edge, border);
        float strength = clamp(dot(ActTwoWeights, vec2(2.6)), 0.0, 1.0);
        // 双极对峙斜切微光带
        float dualPresence = smoothstep(0.01, 0.18, ActTwoWeights.x * ActTwoWeights.y * 40.0);
        float riftBand = ridge(delta.x * 0.85 - delta.y * 0.32 + 0.05 * sin(delta.y * 7.0 + Time * 1.4), 0.08);
        vec3 graded = color * (0.68 + 0.50 * dye) + dye * (0.18 * shadowMask + 0.14 * zone);
        color = mix(color, graded, strength * (0.14 + 0.36 * zone));
        color += mix(sun, blood, step(0.0, delta.x)) * riftBand * dualPresence * rim * 0.16;

        float danger = 1.0 - SanctuaryInside;
        vec3 omen = color * (0.60 + 0.66 * TrumpetColor) + TrumpetColor * (0.28 * shadowMask + 0.17 * zone);
        color = mix(color, omen, TrumpetStrength * danger * (0.09 + 0.26 * zone));
        float lean = clamp(OmenBalance * 0.014, -1.0, 1.0);
        color += mix(vec3(0.95, 0.05, 0.11), sun, step(0.0, lean)) * abs(lean) * zone * 0.25 * danger;

        // 圣域内温暖神圣柔光与高光微光晕
        if (SanctuaryInside > 0.001) {
            vec3 warmHalo = scene * vec3(1.02, 0.99, 0.92) + sun * (0.05 + 0.14 * border);
            float softRays = pow(0.5 + 0.5 * cos(8.0 * theta - Time * 0.35), 4.0) * rim;
            warmHalo += vec3(1.0, 0.90, 0.64) * softRays * 0.09;
            color = mix(color, warmHalo, SanctuaryInside * 0.84);
        }

        // 第一号角静止焦灼热浪卷边
        if (AshCurl > 0.001) {
            vec2 hazeUv = uv + vec2(sin(uv.y * 42.0 + Time * 5.0), cos(uv.x * 36.0 - Time * 4.0)) * 0.0022 * AshCurl * border * DistortionScale;
            color = mix(color, texture(DiffuseSampler, clamp(hazeUv, 0.0, 1.0)).rgb, AshCurl * border * 0.55);
            float curl = frame.x * frame.y + 0.018 * sin(uv.x * 82.0 + Time * 3.2) + 0.012 * sin(uv.y * 136.0 - Time * 2.4);
            float seam = curl - 1.03 + 0.40 * AshCurl;
            color = mix(color, vec3(0.05, 0.022, 0.018), smoothstep(-0.01, 0.09, seam) * AshCurl * 0.90);
            color += vec3(1.0, 0.34, 0.05) * AshCurl * ridge(seam, 0.014) * (0.62 + 0.28 * sin(Time * 5.5 + theta * 61.0));
        }

        // 第四号角日月三分晦暗：边缘暗紫日蚀震颤
        float dim = DimAmount * danger;
        color *= 1.0 - dim * (0.31 + 0.16 * border);
        color += vec3(0.28, 0.09, 0.54) * dim * border * (0.36 + 0.16 * sin(theta * 6.0 - Time * 1.4));
        if (dim > 0.0) color = max(scene * (0.68 - 0.15 * border), color);
    } else if (ActMode == 2.0) {
        // 第三幕：天上寂静（银蓝时空静止 + 玩家蓄力色温偏倾） & 灰烬裂镜（物理碎镜折射 + 熔岩雷痕）
        vec3 silver = mix(prism(uv, direction * 0.0018 * border), vec3(lum), 0.56);
        silver *= mix(vec3(0.72, 0.85, 1.10), vec3(1.04, 1.03, 1.01), smoothstep(0.10, 0.86, lum));
        // 寂静空中悬浮微尘星光
        float dust = starField(delta + vec2(0.0, Time * 0.006), 11.0, 0.0) * 0.32
                   + starField(delta - vec2(Time * 0.004, 0.0), 19.0, 2.4) * 0.22;
        // 复用 OmenBalance 作为玩家蓄力落印时的情感色温引力（正=破晓金，负=封缄红）
        float lean = clamp(OmenBalance, -1.0, 1.0);
        vec3 tiltCol = lean >= 0.0 ? vec3(1.0, 0.84, 0.46) : vec3(0.95, 0.16, 0.22);
        silver += tiltCol * abs(lean) * (0.09 + 0.24 * edge);
        silver += mix(vec3(0.84, 0.92, 1.0), tiltCol, abs(lean) * 0.65) * dust * smoothstep(0.18, 0.82, radial);
        // 顶部隐隐圣穹银白星晕
        float zenith = exp(-length(delta - vec2(0.0, -0.42)) * 2.2);
        silver += vec3(0.75, 0.86, 1.0) * zenith * 0.14;
        color = mix(color, silver * (1.0 - 0.30 * edge) + vec3(0.015, 0.024, 0.048) * border, SilenceAmount);

        if (CrackAmount > 0.0) {
            float d = 2.0;
            float subD = 2.0;
            for (int i = 0; i < 9; ++i) {
                float seed = float(i) * 11.36 + 1.7;
                float a = float(i) * TWO_PI / 9.0 + 0.19 * sin(seed);
                vec2 axis = vec2(cos(a), sin(a));
                d = min(d, fracture(delta, axis, seed, 2.1));
                for (int j = 0; j < 2; ++j) {
                    float x = 0.11 + 0.20 * float(j) + 0.055 * cos(seed);
                    vec2 root = axis * x + vec2(-axis.y, axis.x) * jag(x, seed);
                    float b = a + (0.62 + 0.26 * cos(seed)) * (j == 0 ? 1.0 : -1.0);
                    subD = min(subD, fracture(delta - root, vec2(cos(b), sin(b)), seed + 3.7, 0.42 + 0.12 * sin(seed)));
                }
            }
            // 同心蜘蛛网裂环
            float webRing1 = abs(distCenter - (0.24 + 0.028 * sin(theta * 9.0))) + step(0.55, sin(theta * 4.5 + 1.2)) * 0.02;
            float webRing2 = abs(distCenter - (0.48 + 0.036 * cos(theta * 7.0)));
            float crackAll = min(d, min(subD * 1.15, min(webRing1, webRing2) * 1.35));

            float shardId = floor((theta / TWO_PI + 0.5) * 18.0) + floor(distCenter * 3.5) * 19.0;
            float reveal = (1.0 - smoothstep(CrackAmount, CrackAmount + 0.06, radial)) * CrackAmount;
            // 每块碎镜拥有独立位移与轻微旋转偏转，呈现真实玻璃爆碎视差
            float angShift = (fract(sin(shardId * 12.9898) * 43758.5453) - 0.5) * 0.045 * reveal * DistortionScale;
            vec2 shardDelta = mat2(cos(angShift), -sin(angShift), sin(angShift), cos(angShift)) * delta;
            vec2 shift = vec2(cos(shardId * 13.0), sin(shardId * 7.0)) * 0.013 * reveal * DistortionScale;
            vec2 glassUv = clamp(0.5 + shardDelta / metric + shift, 0.0, 1.0);
            vec3 glassSample = prism(glassUv, (shift + direction * 0.004) * 0.55);
            // 碎镜高光斜面反射
            float facetGlint = smoothstep(0.65, 1.0, sin(shardId * 3.1 + Time * 2.2)) * 0.14 * reveal;
            color = mix(color, glassSample + vec3(0.95, 0.35, 0.25) * facetGlint, 0.68 * reveal);
            color *= 1.0 - 0.45 * rim * reveal;
            // 熔岩血红裂缝 + 白热玻璃切缘
            color += reveal * (vec3(0.96, 0.08, 0.02) * ridge(crackAll, 0.012)
                             + vec3(1.0, 0.56, 0.24) * ridge(crackAll, 0.0045)
                             + vec3(1.0, 0.92, 0.78) * ridge(crackAll, 1.35 / OutSize.y));
            // 血红破镜冲击波前沿
            color += vec3(0.88, 0.06, 0.03) * ridge(radial - CrackAmount, 0.09) * (1.0 - smoothstep(0.08, 0.20, p));
        }
    } else if (ActMode == 3.0) {
        // 第三幕破晓：体积上帝射线 + 电影宽银幕水平变形光晕 + 七彩日晕虹环 + 晨曦白昼升华
        float burst = smoothstep(0.435, 0.465, p);
        float waveRadius = (p - 0.45) * 5.2;
        float wave = ridge(radial - waveRadius, 0.065) * burst;
        float wave2 = ridge(radial - waveRadius * 0.72, 0.045) * burst;
        float rot = 0.034 * sin(p * 3.14159) * DistortionScale;
        vec2 lifted = mat2(cos(rot), sin(rot), -sin(rot), cos(rot)) * delta;
        vec2 at = 0.5 + lifted * (1.0 - 0.092 * p) / metric + direction * (0.028 * wave + 0.012 * wave2) * DistortionScale;

        vec3 pearl = vec3(1.0, 0.945, 0.82);
        vec3 warmGold = vec3(1.0, 0.80, 0.42);
        vec3 iris = 0.66 + 0.34 * cos(vec3(0.0, 2.1, 4.2) + radial * 21.0 - Time * 2.6);

        // 18 束多层旋转体积上帝射线
        float raysA = pow(0.5 + 0.5 * cos(18.0 * theta - Time * 0.78), 6.0) * exp(-radial * 1.35);
        float raysB = pow(0.5 + 0.5 * cos(11.0 * theta + Time * 0.46), 4.0) * exp(-radial * 1.95);
        float rays = raysA * 0.72 + raysB * 0.48;

        // 电影级水平变形镜头光晕（Anamorphic Lens Flare）
        vec2 sunPos = vec2(0.0, mix(-0.18, -0.02, smoothstep(0.15, 0.85, p)));
        vec2 sd = delta - sunPos;
        float sunDist = length(sd);
        float anamorphicMain = exp(-abs(sd.y) * 24.0) * exp(-abs(sd.x) * 1.55) * smoothstep(0.35, 0.55, p);
        float anamorphicSub  = exp(-abs(sd.y) * 9.0) * exp(-abs(sd.x) * 2.8) * smoothstep(0.20, 0.60, p);

        // 22° 彩虹圣日晕环
        float sunHaloRing = ridge(sunDist - (0.30 + 0.16 * p), 0.032) * smoothstep(0.42, 0.65, p);

        color = prism(at, direction * (wave * 0.015 + wave2 * 0.007) * DistortionScale);
        color = mix(color, vec3(lum) * vec3(0.86, 0.93, 1.02), SilenceAmount * 0.44);
        color = mix(color, mix(color, iris, 0.72), (wave * 0.85 + wave2 * 0.45));
        color += iris * sunHaloRing * 0.42;

        float sun = ridge(sunDist, 0.048 + 0.24 * p) + 0.52 * ridge(sunDist, 0.32 + 0.28 * p);
        float closing = smoothstep(0.76, 1.0, p);
        float halo = clamp((0.52 * sun + 0.55 * rays) * smoothstep(0.04, 0.62, p), 0.0, 0.70);
        color += warmGold * anamorphicSub * 0.34 + mix(pearl, iris, 0.32) * anamorphicMain * 0.62;
        color = mix(color, pearl, mix(halo, 0.84, closing));
    } else if (ActMode == 4.0) {
        // 灰烬血战：底部熔炉热浪空气扭曲 + 灼热余烬暗角 + 心跳脉动
        float heatMask = (1.0 - smoothstep(0.0, 0.28, uv.y));
        vec2 heatUv = uv + vec2(sin(uv.y * 55.0 - Time * 7.0 + uv.x * 12.0), 0.0) * 0.0024 * heatMask * DistortionScale;
        vec3 heated = texture(DiffuseSampler, clamp(heatUv, 0.0, 1.0)).rgb;
        float beat = pow(0.5 + 0.5 * sin(Time * 2.4), 6.0);
        color = mix(heated, vec3(0.16, 0.015, 0.032), 0.04 + (0.58 + 0.10 * beat) * border);
        float emberWave = (0.16 + 0.065 * sin(Time * 2.1 + uv.x * 11.0)) * heatMask;
        float sparks = starField(vec2(uv.x * aspect, uv.y - Time * 0.14), 18.0, 1.3) * (1.0 - smoothstep(0.0, 0.65, uv.y));
        color += vec3(1.0, 0.32, 0.06) * emberWave + vec3(1.0, 0.54, 0.14) * sparks * 0.75;
    } else if (ActMode == 5.0) {
        // 换幕与轮回：深邃星空视差场 + 双色极光帘 + 透视中心圣光射线 + 棱镜爆裂波
        float spin = FinaleProgress * 2.1;
        float pole = smoothstep(-0.48, 0.48, delta.x + 0.10 * sin(delta.y * 4.5 + spin));
        vec3 sky = mix(AccentColor, TrumpetColor, pole);
        float veil1 = exp(-3.6 * abs(delta.y + 0.15 * sin(delta.x * 3.8 + spin)));
        float veil2 = exp(-5.2 * abs(delta.y - 0.18 * cos(delta.x * 5.2 - spin * 1.3)));
        float rays = pow(0.5 + 0.5 * cos(16.0 * theta - spin * 0.8), 14.0);
        float stars = starField(delta, 9.0, spin * 0.5) * 0.72 + starField(delta * 1.35 + vec2(0.12, -0.07), 16.0, -spin) * 0.50;
        // 中心远景铁道/穹顶光耀
        float coreHalo = exp(-distCenter * 2.8) * 0.24;
        vec3 velvet = color * (0.28 - 0.20 * rim)
                    + sky * (0.06 + 0.14 * veil1 + 0.09 * veil2 + 0.11 * rays * smoothstep(0.04, 0.34, radial) * (1.0 - rim) + coreHalo)
                    + mix(vec3(1.0, 0.96, 0.88), sky, 0.45) * stars * (1.0 - rim * 0.55);
        color = mix(color, velvet, SilenceAmount);
        if (ShockStrength > 0.001) {
            float front = radial - mix(0.05, 1.18, ShockProgress);
            vec3 fringeLight = vec3(ridge(front - 0.010, 0.015), ridge(front, 0.015), ridge(front + 0.010, 0.015));
            float flare = exp(-abs(delta.y) * 22.0) * exp(-abs(delta.x) * 1.6) * (1.0 - ShockProgress);
            color += ShockStrength * (0.54 * fringeLight + sky * 0.48 * ridge(front, 0.062) + mix(vec3(1.0), sky, 0.4) * flare * 0.72);
            if (AccentColor.g > 0.6 && TrumpetColor.b > 0.8)
                color += ShockStrength * vec3(0.56, 0.40, 0.20) * (1.0 - rim);
        }
    }
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
