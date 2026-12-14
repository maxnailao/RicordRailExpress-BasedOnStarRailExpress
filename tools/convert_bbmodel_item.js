#!/usr/bin/env node
/**
 * Blockbench .bbmodel（Bedrock/Java 通用内部格式）→ 本模组 Java Block/Item 皮肤模型。
 *
 * 为什么不用 models/main.json：
 *   main.json 是 Bedrock geometry（bones + cubes + origin/size/uv_size），
 *   .bbmodel 里已经存着 Blockbench 内部的 from/to + 四角 UV，和 Java 导出格式同源，
 *   少一层坐标/UV 换算，出错面更小。
 *
 * 本脚本做的事：
 *   1. 读取 .bbmodel 的 elements（from/to 已是 Blockbench 内部空间）。
 *   2. 给每个 element 加一个绕 Z 轴 -90° 的旋转（origin 4,4），
 *      把原本横躺的刀（长度沿 X）转成竖直（长度沿 Y、刀尖在 y=0）。
 *   3. 所有 z 平移 +8，让模型中心落在 Java 物品模型的 (8,8,8)。
 *   4. 面 UV 从像素空间换算到 Java 的 0~16 UV 空间。
 *   5. 生成基础模型（GUI/物品栏）与 _in_hand 模型（手持）两份 JSON。
 *
 * display 说明：
 *   基础模型按「星光」的 GUI 变换推导（原模型是长度沿 Y，本模型转置后多一个 Ry(-90)，
 *   所以显示旋转用 M_star * Ry(90) 分解出的等价欧拉角）。
 *   _in_hand 沿用「星光」的 translation/scale，旋转同样做 Ry(90) 补偿。
 *
 * 用法：
 *   node tools/convert_bbmodel_item.js <model.bbmodel> <out_base.json> <out_in_hand.json> [textureRef]
 */

const fs = require('fs');

const inPath = process.argv[2];
const outBase = process.argv[3];
const outHand = process.argv[4];
const textureRef = process.argv[5] || 'starrailexpress:item/skins/knife/knife_lizhuangdao';
if (!inPath || !outBase || !outHand) {
    console.error('usage: node tools/convert_bbmodel_item.js <model.bbmodel> <out_base.json> <out_in_hand.json> [textureRef]');
    process.exit(1);
}

const raw = JSON.parse(fs.readFileSync(inPath, 'utf8'));
const FACE_KEYS = ['north', 'east', 'south', 'west', 'up', 'down'];
// free 格式（如新的礼装·碧玺.bbmodel）已经是竖直刀，不再做 Z -90 烘焙。
const vertical = !!(raw.meta && raw.meta.model_format === 'free');

// 支持两种输入：
//  - .bbmodel：elements[].from/to + faces[].uv（Blockbench 内部空间，四角 UV）
//  - Bedrock main.json：minecraft:geometry[0].bones[].cubes[]（origin/size + uv/uv_size）
let rawElements;
let uvW;
let uvH;
if (raw['minecraft:geometry']) {
    const geo = raw['minecraft:geometry'][0];
    uvW = geo.description.texture_width || 64;
    uvH = geo.description.texture_height || 64;
    rawElements = [];
    for (const bone of geo.bones || []) {
        for (const c of bone.cubes || []) {
            if (Array.isArray(c.uv)) {
                throw new Error('暂不支持 box UV 立方体: ' + (c.name || ''));
            }
            const from = [-(c.origin[0] + c.size[0]), c.origin[1], c.origin[2]];
            const to = [from[0] + c.size[0], from[1] + c.size[1], from[2] + c.size[2]];
            const faces = {};
            for (const key of FACE_KEYS) {
                const f = c.uv && c.uv[key];
                if (!f) continue;
                const u = f.uv[0];
                const v = f.uv[1];
                const sw = f.uv_size[0];
                const sh = f.uv_size[1];
                let uv = [u, v, u + sw, v + sh];
                // Bedrock 的 up/down 面 UV 方向与 Java 相反，Blockbench 导入时会交换首尾。
                if (key === 'up' || key === 'down') {
                    uv = [uv[2], uv[3], uv[0], uv[1]];
                }
                faces[key] = { uv, texture: 0 };
            }
            if (Object.keys(faces).length === 0) continue;
            rawElements.push({ name: c.name, from, to, faces });
        }
    }
} else {
    const tex = raw.textures && raw.textures[0];
    if (!tex) {
        throw new Error('.bbmodel 没有 textures[0]');
    }
    uvW = tex.uv_width || tex.width || 16;
    uvH = tex.uv_height || tex.height || 16;
    rawElements = raw.elements || [];
}
const uvScaleX = 16 / uvW;
const uvScaleY = 16 / uvH;

// 与模型中心/输出位置相关的常量。改模型时如果还想要“竖直刀”，一般不用动。
const PIVOT_X = 4;
const PIVOT_Y = 4;
const Z_SHIFT = 8;

const r5 = (v) => +v.toFixed(5);
const scaleUv = (uv) => [r5(uv[0] * uvScaleX), r5(uv[1] * uvScaleY), r5(uv[2] * uvScaleX), r5(uv[3] * uvScaleY)];

const elements = [];
for (const e of rawElements) {
    if (e.export === false) continue;

    const faces = {};
    for (const key of FACE_KEYS) {
        const f = e.faces && e.faces[key];
        if (!f || f.texture === null || f.enabled === false) continue;
        const face = { uv: scaleUv(f.uv), texture: '#0' };
        if (f.rotation) face.rotation = f.rotation;
        faces[key] = face;
    }
    if (Object.keys(faces).length === 0) continue;

    const out = {
        name: e.name,
        from: vertical
            ? [r5(e.from[0]), r5(e.from[1]), r5(e.from[2])]
            : [r5(e.from[0]), r5(e.from[1]), r5(e.from[2] + Z_SHIFT)],
        to: vertical
            ? [r5(e.to[0]), r5(e.to[1]), r5(e.to[2])]
            : [r5(e.to[0]), r5(e.to[1]), r5(e.to[2] + Z_SHIFT)],
        faces,
    };
    if (vertical) {
        // free 模型每个 element 已经带单轴旋转（166 个 Y、10 个 Z），直接映射到 Java 单轴 rotation。
        const rot = e.rotation || [0, 0, 0];
        const axis = Math.abs(rot[0]) > 1e-6 ? 'x' : Math.abs(rot[1]) > 1e-6 ? 'y' : Math.abs(rot[2]) > 1e-6 ? 'z' : null;
        if (axis) {
            const idx = axis === 'x' ? 0 : axis === 'y' ? 1 : 2;
            out.rotation = {
                angle: r5(rot[idx]),
                axis,
                origin: (e.origin || [0, 0, 0]).map(r5),
            };
        }
    } else {
        // 原模型长度沿 X；绕 Z 转 -90° 后长度沿 Y，刀尖落到 y=0，手柄在 y≈16。
        out.rotation = { angle: -90, axis: 'z', origin: [PIVOT_X, PIVOT_Y, 0] };
    }
    elements.push(out);
}

if (elements.length === 0) {
    throw new Error('没有可导出的 element');
}

// 星光 display 的旋转是 Rstar = Rx*Ry*Rz。本模型相对星光模型多了一个 Ry(-90)，
// 所以显示旋转要用 Rstar * Ry(90)，再分解成 display 的 (x,y,z) 欧拉角。
function Rx(d) { const r = d * Math.PI / 180, c = Math.cos(r), s = Math.sin(r); return [[1, 0, 0], [0, c, -s], [0, s, c]]; }
function Ry(d) { const r = d * Math.PI / 180, c = Math.cos(r), s = Math.sin(r); return [[c, 0, s], [0, 1, 0], [-s, 0, c]]; }
function Rz(d) { const r = d * Math.PI / 180, c = Math.cos(r), s = Math.sin(r); return [[c, -s, 0], [s, c, 0], [0, 0, 1]]; }
function mul(A, B) { return A.map((row, i) => B[0].map((_, j) => row.reduce((sum, _, k) => sum + A[i][k] * B[k][j], 0))); }
function mulAll(...ms) { return ms.reduce(mul); }
function eulerXyz(M) {
    // M = Rx(a) * Ry(b) * Rz(c)
    const b = Math.asin(Math.max(-1, Math.min(1, M[0][2])));
    const a = Math.atan2(-M[1][2], M[2][2]);
    const c = Math.atan2(-M[0][1], M[0][0]);
    const r = (x) => +((x * 180 / Math.PI).toFixed(4));
    return [r(a), r(b), r(c)];
}
const ryComp = Ry(90);
const guiRotation = eulerXyz(mulAll(Rx(90), Ry(45), Rz(90), ryComp)); // 星光 gui [90,45,90]
// 手持用最简的 [0,0,180]：绕 Z 翻 180° 让刀尖朝下（反手握），
// 同时让刃面朝向镜头。先用它保证模型能出现在第一人称视野里，再按视频微调。
let inHandDisplay;
let baseDisplay;
if (vertical) {
    // 新模型已经是竖直刀（刀尖 y≈16、握把 y≈0），直接用星光的竖直模型 display 基线。
    inHandDisplay = {
        // 第三人称单独调：Y 180 翻正前后，Z 180 保持刀尖朝下；原点在握把，所以平移归零。
        thirdperson_righthand: { rotation: [0, 180, 180], translation: [0, 0, 0], scale: [0.55, 0.55, 0.55] },
        thirdperson_lefthand: { rotation: [0, 180, 180], translation: [0, 0, 0], scale: [0.55, 0.55, 0.55] },
        // 第一人称保持原样，不要动。
        firstperson_righthand: { rotation: [0, 0, 180], translation: [0, 2, 0], scale: [0.7, 0.7, 0.7] },
        firstperson_lefthand: { rotation: [0, 0, 180], translation: [0, 2, 0], scale: [0.7, 0.7, 0.7] },
        gui: { rotation: [90, 45, 90], scale: [0.9, 0.9, 0.9] },
    };
    baseDisplay = {
        thirdperson_righthand: { rotation: [-180, 0, 0], translation: [0, 2.25, 1.25], scale: [0.5, 0.5, 0.5] },
        thirdperson_lefthand: { rotation: [-180, 0, 0], translation: [0, 2.25, 1.25], scale: [0.5, 0.5, 0.5] },
        firstperson_righthand: { rotation: [165, 0, 0], translation: [0, 0.25, 3.5] },
        firstperson_lefthand: { rotation: [165, 0, 0], translation: [0, 0.25, 3.5] },
        gui: { rotation: [90, 45, 90], scale: [0.9, 0.9, 0.9] },
    };
} else {
    const inHandRotation = [0, 0, 180];
    inHandDisplay = {
        thirdperson_righthand: {
            rotation: inHandRotation,
            translation: [0, 2, 0],
            scale: [0.55, 0.55, 0.55],
        },
        thirdperson_lefthand: {
            rotation: inHandRotation,
            translation: [0, 2, 0],
            scale: [0.55, 0.55, 0.55],
        },
        firstperson_righthand: {
            rotation: inHandRotation,
            translation: [0, 2, 0],
            scale: [0.5, 0.5, 0.5],
        },
        firstperson_lefthand: {
            rotation: inHandRotation,
            translation: [0, 2, 0],
            scale: [0.5, 0.5, 0.5],
        },
        gui: {
            rotation: guiRotation,
            // 星光模型长 38 格、GUI 缩放 0.42；本模型长 16 格，用 0.9 才能填满 16x16 图标格。
            scale: [0.9, 0.9, 0.9],
        },
    };
    // 基础模型只负责 GUI/GROUND；手持变换由 _in_hand 模型合并（见 GeneralModel.getSkinHandTransforms）。
    baseDisplay = {
        gui: {
            rotation: guiRotation,
            scale: [0.9, 0.9, 0.9],
        },
    };
}

function makeModel(display, creditSuffix) {
    return {
        format_version: '1.21.6',
        credit: 'Made with Blockbench - ' + creditSuffix,
        texture_size: [uvW, uvH],
        textures: { '0': textureRef, particle: '#0' },
        elements,
        display,
    };
}

fs.writeFileSync(outBase, JSON.stringify(makeModel(baseDisplay, '礼装·碧玺'), null, '\t'));
fs.writeFileSync(outHand, JSON.stringify(makeModel(inHandDisplay, '礼装·碧玺 in hand'), null, '\t'));

console.log('[convert] elements:', elements.length,
    'uv:', uvW + 'x' + uvH,
    'vertical:', vertical);
console.log('[convert] wrote', outBase);
console.log('[convert] wrote', outHand);
