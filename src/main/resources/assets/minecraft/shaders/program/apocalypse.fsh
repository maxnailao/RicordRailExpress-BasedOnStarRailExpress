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

// 折线在主干的局部坐标中生成，分叉起点与主干共享同一个折点。
float jag(float x, float seed) {
    float t = x * 37.0;
    return mix(sin(floor(t)*23.73+seed),sin((floor(t)+1.0)*23.73+seed),fract(t))
           * min(0.013, max(0.0, x)*0.13);
}

float fracture(vec2 p, vec2 axis, float seed, float extent) {
    float x = dot(p,axis);
    float y = dot(p,vec2(-axis.y,axis.x));
    return max(abs(y-jag(x,seed)),max(-x,x-extent));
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
            vec3 halo = judge ? vec3(.12,.43,1.) : vec3(1.,.65,.31);
            vec3 heat = judge ? vec3(1.,.05,.12) : vec3(1.,.93,.72);
            color = mix(color,prism(displaced,fringe*2.2),ring*ShockStrength*.75);
            color += ShockStrength*(heat*.46*core + halo*.62*ridge(phase-.052,.026)
                     + heat*.18*ridge(phase+.045,.1));
        }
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

    vec2 frame = abs(uv*2.0-1.0);
    float border = smoothstep(.52,1.0,max(frame.x,frame.y));
    float theta = atan(delta.y,delta.x+.000001);
    float lum = dot(color,vec3(.2126,.7152,.0722));
    float p = FinaleProgress;
    if (ActMode == 1.0) {
        vec3 scene = color;
        float spin = Time*.085;
        float pole = dot(unitDir,vec2(cos(spin),sin(spin)))*smoothstep(.06,.55,radial);
        vec2 weights = ActTwoWeights*exp(vec2(pole,-pole)*2.3);
        float ratio = weights.y/max(.0001,weights.x+weights.y);
        vec3 sun = vec3(1.,.78,.38);
        vec3 blood = mix(vec3(.88,.08,.16),vec3(.16,.46,1.),.5+.45*sin(theta*2.0-spin*3.0));
        vec3 dye = mix(sun,blood,ratio);
        float shadowMask = pow(max(.0001,1.-lum),1.6);
        float zone = max(edge,border);
        float strength = clamp(dot(ActTwoWeights,vec2(2.5)),0.,1.);
        vec3 graded = color*(.67+.53*dye)+dye*(.18*shadowMask+.12*zone);
        color = mix(color,graded,strength*(.13+.36*zone));
        float danger = 1.-SanctuaryInside;
        vec3 omen = color*(.61+.64*TrumpetColor)+TrumpetColor*(.27*shadowMask+.16*zone);
        color = mix(color,omen,TrumpetStrength*danger*(.08+.24*zone));
        float lean = clamp(OmenBalance*.014,-1.,1.);
        color += mix(vec3(.94,.043,.09),sun,step(0.,lean))*abs(lean)*zone*.23*danger;
        color = mix(color,scene*vec3(1.,.98,.93)+sun*(.04+.11*border),SanctuaryInside*.82);
        float curl = frame.x*frame.y+.016*sin(uv.x*82.+Time*3.)+.011*sin(uv.y*136.-Time*2.);
        float seam = curl-1.03+.39*AshCurl;
        color = mix(color,vec3(.055,.026,.021),smoothstep(-.01,.09,seam)*AshCurl*.88);
        color += vec3(1.,.31,.045)*AshCurl*ridge(seam,.014)*(.58+.24*sin(Time*5.+theta*61.));
        float dim = DimAmount*danger;
        color *= 1.-dim*(.30+.15*border);
        color += vec3(.25,.09,.48)*dim*border*(.32+.15*sin(theta*6.-Time));
        if (dim > 0.) color = max(scene*(.70-.15*border),color);
    } else if (ActMode == 2.0) {
        vec3 silver = mix(prism(uv,direction*.0014*border),vec3(lum),.53);
        silver *= mix(vec3(.74,.86,1.08),vec3(1.03,1.02,1.),smoothstep(.1,.85,lum));
        color = mix(color,silver*(1.-.29*edge)+vec3(.017,.025,.044)*border,SilenceAmount);
        if (CrackAmount > 0.) {
            float d = 2.;
            for (int i=0; i<7; ++i) {
                float seed = float(i)*11.36;
                float a = float(i)*TWO_PI/7.+.17*sin(seed);
                vec2 axis = vec2(cos(a),sin(a));
                d = min(d,fracture(delta,axis,seed,2.));
                for (int j=0; j<2; ++j) {
                    if (i==6 && j==1) break;
                    float x = .12+.19*float(j)+.061*cos(seed);
                    vec2 root = axis*x+vec2(-axis.y,axis.x)*jag(x,seed);
                    float b = a+(.66+.24*cos(seed))*(j==0 ? 1. : -1.);
                    d = min(d,fracture(delta-root,vec2(cos(b),sin(b)),seed+3.,.37+.11*sin(seed)));
                }
            }
            float shard = floor((theta/TWO_PI+.5)*14.);
            float reveal = (1.-smoothstep(CrackAmount,CrackAmount+.05,radial))*CrackAmount;
            vec2 shift = vec2(cos(shard*13.),sin(shard*7.))*.009*reveal;
            color = mix(color,prism(uv+shift,shift*.16),.54*reveal);
            color *= 1.-.42*rim*reveal;
            color += reveal*(vec3(.88,.055,.017)*ridge(d,.009)
                         + vec3(1.,.83,.58)*ridge(d,1.25/OutSize.y));
            color += vec3(.74,.043,.018)*ridge(radial-CrackAmount,.085)*(1.-smoothstep(.085,.16,p));
        }
    } else if (ActMode == 3.0) {
        float wave = ridge(radial-(p-.45)*6.,.06)*smoothstep(.435,.46,p);
        float rot = .029*sin(p*3.14159)*DistortionScale;
        vec2 lifted = mat2(cos(rot),sin(rot),-sin(rot),cos(rot))*delta;
        vec2 at = .5+lifted*(1.-.086*p)/metric+direction*.023*wave*DistortionScale;
        vec3 pearl = vec3(1.,.927,.79);
        vec3 iris = .68+.32*cos(vec3(0.,2.1,4.2)+radial*19.-Time*2.);
        float rays = pow(.5+.5*cos(14.*theta-Time*1.28),5.)*exp(-radial*1.8);
        color = prism(at,direction*wave*.012*DistortionScale);
        color = mix(color,vec3(lum)*vec3(.87,.94,1.),SilenceAmount*.46);
        color = mix(color,iris,.67*wave);
        float sun = ridge(distCenter,.045+.21*p)+.44*ridge(distCenter,.31+.25*p);
        float closing = smoothstep(.78,1.,p);
        float halo = clamp((.48*sun+.46*rays)*smoothstep(.04,.65,p),0.,.64);
        color = mix(color,pearl,mix(halo,.765,closing));
    } else if (ActMode == 4.0) {
        color = mix(base.rgb,vec3(.15,.016,.032),.034+.62*border);
        float ember = (.14+.047*sin(Time*1.6+uv.x*9.))*(1.-smoothstep(0.,.19,uv.y));
        color += vec3(1.,.31,.06)*ember;
    } else if (ActMode == 5.0) {
        float spin = FinaleProgress * 1.8;
        float pole = smoothstep(-0.45, 0.45, delta.x + 0.08 * sin(delta.y * 5.0 + spin));
        vec3 sky = mix(AccentColor, TrumpetColor, pole);
        float veil = exp(-4.0 * abs(delta.y + 0.14 * sin(delta.x * 4.0 + spin)));
        float rays = pow(0.5 + 0.5 * cos(12.0 * theta - spin), 17.0);
        vec3 velvet = color * (0.34 - 0.23 * rim) + sky * (0.055 + 0.13 * veil
                + 0.085 * rays * smoothstep(0.04, 0.3, radial) * (1.0 - rim));
        color = mix(color, velvet, SilenceAmount);
        float front = radial - mix(0.06, 1.15, ShockProgress);
        vec3 fringeLight = vec3(ridge(front - 0.009, 0.014), ridge(front, 0.014), ridge(front + 0.009, 0.014));
        color += ShockStrength * (0.46 * fringeLight + sky * 0.42 * ridge(front, 0.057));
        if (AccentColor.g > 0.6 && TrumpetColor.b > 0.8)
            color += ShockStrength * vec3(0.53, 0.37, 0.18) * (1.0 - rim);
    }
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
