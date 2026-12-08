#version 150

uniform vec2 uResolution;
uniform float uTime;
uniform float uDistance;
uniform float uSpeed;
uniform vec2 uMouse;
uniform int uMode;
uniform vec3 uHoverSpot;
uniform float uPerfMode;

in vec2 uv;
out vec4 fragColor;

const vec3 midnight = vec3(0.024, 0.043, 0.078);
const vec3 navy = vec3(0.059, 0.114, 0.188);
const vec3 mist = vec3(0.157, 0.267, 0.392);
const vec3 ice = vec3(0.788, 0.867, 0.949);
const vec3 amber = vec3(0.957, 0.663, 0.286);
const vec3 gold = vec3(1.0, 0.812, 0.471);

float hash(vec2 p) {
    vec3 h = fract(vec3(p.xyx) * 0.1031);
    h += dot(h, h.yzx + 33.33);
    return fract((h.x + h.y) * h.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 a = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), a.x),
               mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), a.x), a.y);
}

float cloud(vec2 p) {
    float value = noise(p) * 0.57 + noise(p * 2.03 + 9.0) * 0.29;
    if (uPerfMode < 0.5) value += noise(p * 4.11 - 30.0) * 0.14;
    return value;
}

float ridge(float x) {
    return 0.37 + (1.0 - abs(fract(x * 0.64 + 0.27) - 0.5) * 2.0) * 0.21
        + (1.0 - abs(fract(x * 1.43 + 0.12) - 0.5) * 2.0) * 0.105
        + noise(vec2(x * 5.2, 2.0)) * 0.075 + noise(vec2(x * 24.0, 8.0)) * 0.019;
}

float pines(vec2 p, float density, float base, float height, float blur) {
    float index = floor(p.x * density);
    float opacity = 0.0;
    for (int i = -1; i <= 1; ++i) {
        float tree = index + float(i);
        float seed = hash(vec2(tree, density));
        float ground = base + noise(vec2(tree * 0.18, density)) * height * 0.31;
        float tall = height * (0.49 + seed * 0.63);
        float y = (p.y - ground) / tall;
        float x = abs(p.x * density - tree - 0.24 - seed * 0.5);
        float taper = (1.0 - clamp(y, 0.0, 1.0));
        float branch = (0.25 + 0.23 * (1.0 - fract(y * 5.0))) * taper;
        opacity = max(opacity, (1.0 - smoothstep(branch, branch + blur, x))
                      * (1.0 - smoothstep(0.97, 1.03, y)));
    }
    return max(opacity, 1.0 - smoothstep(base, base + 0.016, p.y));
}

float snow(vec2 p, float density, float velocity, float streak, float seed) {
    p.x += p.y * 1.62;
    vec2 grid = p * density + vec2(uDistance * velocity * 2.35, uTime * velocity * 0.82);
    vec2 cell = floor(grid);
    vec2 local = fract(grid);
    float id = hash(cell + seed);
    vec2 point = vec2(0.13 + 0.72 * id, 0.22 + 0.55 * hash(cell + seed + 13.0));
    vec2 d = (local - point) * vec2(1.0, 1.0 / streak);
    float r = length(d);
    return (1.0 - smoothstep(0.023, 0.118, r)) * smoothstep(0.32, 0.98, id)
        * smoothstep(0.0, 0.08, local.y) * (1.0 - smoothstep(0.91, 1.0, local.y));
}

float glow(vec2 p, vec2 center, vec2 stretch) {
    vec2 d = (p - center) * stretch;
    return exp(-dot(d, d));
}

void main() {
    float aspect = uResolution.x / uResolution.y;
    float soft = uMode == 2 ? 1.0 : 0.0;
    float aa = max(1.15 / uResolution.y, 0.0015) + soft * 0.014;
    vec2 p = vec2((uv.x - 0.5) * aspect, uv.y);
    vec2 scene = p + uMouse * vec2(0.055, -0.035);
    vec2 moon = vec2(-aspect * 0.21, 0.77);
    vec3 color = mix(mist * 0.94, midnight, smoothstep(0.29, 1.13, scene.y));
    color = mix(color, navy * 1.18, smoothstep(0.06, 0.53, abs(scene.x) / aspect) * 0.36);
    float lunar = glow(scene, moon, vec2(2.6, 3.0));
    float clouds = cloud(scene * vec2(1.75, 7.0) + vec2(uTime * 0.045, 6.0));
    color += ice * lunar * (0.105 + 0.18 * pow(clouds, 2.0));
    color += mist * (clouds - 0.45) * 0.56;
    float moonRadius = length(scene - moon);
    color += ice * (1.0 - smoothstep(0.038, 0.04 + aa, moonRadius)) * (0.30 - clouds * 0.22);

    float farX = scene.x + uDistance * 0.10;
    float farRidge = ridge(farX + 2.97) * 0.77 + 0.08;
    float nearX = scene.x * 1.12 + uDistance * 0.18 - uMouse.x * 0.04;
    float nearRidge = ridge(nearX) * 0.87;
    color = mix(color, mix(navy, mist, 0.56 + lunar * 0.20),
                1.0 - smoothstep(farRidge - aa, farRidge + aa, scene.y));
    float cut = nearRidge - 0.03 - noise(vec2(nearX * 11.2 - scene.y * 6.0, scene.y * 13.5)) * 0.086;
    vec3 rock = mix(navy * 1.21, mist * 1.08, smoothstep(0.25, 0.62, scene.y));
    rock = mix(rock, ice * 0.59, smoothstep(cut - aa * 2.0, cut + aa, scene.y) * (0.43 + lunar * 0.23));
    color = mix(color, rock, 1.0 - smoothstep(nearRidge - aa, nearRidge + aa, scene.y));
    color += mist * glow(scene, vec2(0.0, 0.34), vec2(0.51, 9.0)) * 0.26;

    vec2 middle = scene + vec2(uDistance * 0.43 + uMouse.x * 0.05, 0.0);
    color = mix(color, mix(navy, mist, 0.34), pines(middle, 21.0, 0.27, 0.16, 0.06 + soft * 0.19));
    vec2 front = scene + vec2(uDistance * 0.89 + uMouse.x * 0.10, 0.0);
    color = mix(color, navy * 0.57, pines(front, 16.0, 0.17, 0.19, 0.05 + soft * 0.25));
    color = mix(color, mist * 0.82, glow(front, vec2(front.x, 0.15), vec2(1.0, 14.0)) * 0.28);

    float postX = front.x + uDistance * 0.80;
    float bay = fract(postX / 0.65 + 0.19);
    float pier = 1.0 - smoothstep(0.045, 0.052 + aa, abs(bay - 0.5));
    float archX = (bay - 0.5) * 2.0;
    float arch = 0.068 + sqrt(max(0.0, 1.0 - archX * archX)) * 0.09;
    float masonry = (1.0 - smoothstep(arch, arch + aa, p.y)) * pier;
    masonry = max(masonry, 1.0 - smoothstep(0.17, 0.17 + aa * 1.8, p.y));
    float wireY = 0.78 - sin(bay * 3.14159) * 0.037;
    float wire = 1.0 - smoothstep(0.001, 0.001 + aa, abs(p.y - wireY));
    float pole = (1.0 - smoothstep(0.007, 0.013 + aa, abs(bay - 0.02))) *
        (1.0 - smoothstep(0.80, 0.80 + aa, p.y));
    color = mix(color, midnight * 0.87, max(masonry * 0.81, max(wire * 0.35, pole * 0.61)));

    float station = mod(uDistance * 1.05 + (uMode == 1 ? 1.85 : 0.95), 8.8);
    float arrive = smoothstep(0.0, 0.85, station) * (1.0 - smoothstep(4.9, 6.4, station));
    float lanternX = 2.45 - station * 0.79;
    for (int i = 0; i < 3; ++i) {
        vec2 lamp = vec2(lanternX + float(i) * 0.41, 0.33 + float(i) * 0.034 + (uMode == 1 ? 0.17 : 0.0));
        float halo = glow(scene, lamp, vec2(8.5, 11.0));
        float bulb = glow(scene, lamp, vec2(30.0 - soft * 11.0, 38.0 - soft * 12.0));
        float bounce = glow(scene, lamp - vec2(0.14, 0.11), vec2(3.4, 6.8));
        color += (amber * (halo * 0.28 + bounce * 0.12) + gold * bulb * 0.60) * arrive;
    }

    if (uPerfMode < 0.5) {
        color += ice * snow(scene, 46.0, 3.2, 0.88, 11.0) * 0.26;
        color += ice * snow(scene, 21.0, 4.0, 1.26, 24.0) * 0.43;
    }
    color += ice * snow(scene, 12.5, 5.1, 1.1 + uSpeed * 0.5, 45.0) * (0.48 - soft * 0.32);

    vec2 edge = abs(uv * 2.0 - 1.0);
    float frost = smoothstep(0.69, 1.13, max(edge.x, edge.y)) *
        (0.45 + 0.55 * cloud(p * vec2(14.0, 8.0)));
    color += mist * frost * 0.21;
    if (uMode == 1) {
        float pool = glow(p, vec2(aspect * 0.31, 1.16), vec2(1.25, 2.55));
        vec2 point = vec2((uHoverSpot.x - 0.5) * aspect, uHoverSpot.y);
        float reflection = glow(p, point + vec2(0.0, 0.16), vec2(2.4, 3.2)) * uHoverSpot.z;
        float shaft = max(0.0, sin((p.x - p.y * 0.53) * 10.0 + 0.35)) * pool;
        color += amber * (pool * 0.13 + shaft * 0.032 + reflection * 0.114);
        if (uPerfMode < 0.5) color += gold * snow(-p, 9.0, 0.28, 0.52, 72.0) * pool * 0.51;
    }
    float vignette = 1.0 - smoothstep(0.23, 1.45, length(edge * vec2(0.81, 0.77))) * 0.61;
    color *= vignette;
    if (uMode == 2) color = mix(color * 0.43, vec3(0.067, 0.063, 0.078), 0.37);
    color += (hash(gl_FragCoord.xy + floor(uTime * 23.0)) - 0.5) * (0.018 - soft * 0.009);
    fragColor = vec4(color, 1.0);
}
