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

const bb = JSON.parse(fs.readFileSync(inPath, 'utf8'));
const tex = bb.textures && bb.textures[0];
if (!tex) {
    throw new Error('bbmodel 没有 textures[0]');
}
const uvW = tex.uv_width || tex.width || 16;
const uvH = tex.uv_height || tex.height || 16;
const uvScaleX = 16 / uvW;
const uvScaleY = 16 / uvH;

// 与模型中心/输出位置相关的常量。改模型时如果还想要“竖直刀”，一般不用动。
const PIVOT_X = 4;
const PIVOT_Y = 4;
const Z_SHIFT = 8;

const r5 = (v) => +v.toFixed(5);
const scaleUv = (uv) => [r5(uv[0] * uvScaleX), r5(uv[1] * uvScaleY), r5(uv[2] * uvScaleX), r5(uv[3] * uvScaleY)];

const elements = [];
for (const e of bb.elements || []) {
    if (e.export === false) continue;

    const faces = {};
    for (const key of ['north', 'east', 'south', 'west', 'up', 'down']) {
        const f = e.faces && e.faces[key];
        if (!f || f.texture === null || f.enabled === false) continue;
        const face = { uv: scaleUv(f.uv), texture: '#0' };
        if (f.rotation) face.rotation = f.rotation;
        faces[key] = face;
    }
    if (Object.keys(faces).length === 0) continue;

    elements.push({
        name: e.name,
        from: [r5(e.from[0]), r5(e.from[1]), r5(e.from[2] + Z_SHIFT)],
        to: [r5(e.to[0]), r5(e.to[1]), r5(e.to[2] + Z_SHIFT)],
        // 原模型长度沿 X；绕 Z 转 -90° 后长度沿 Y，刀尖落到 y=0，手柄在 y≈16。
        rotation: { angle: -90, axis: 'z', origin: [PIVOT_X, PIVOT_Y, 0] },
        faces,
    });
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
const inHandRotation = [0, 0, 180];

const inHandDisplay = {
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
const baseDisplay = {
    gui: {
        rotation: guiRotation,
        scale: [0.9, 0.9, 0.9],
    },
};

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
    'guiRot:', guiRotation,
    'inHandRot:', inHandRotation);
console.log('[convert] wrote', outBase);
console.log('[convert] wrote', outHand);
