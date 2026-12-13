#!/usr/bin/env node
/**
 * Blockbench .bbmodel（free 格式，枪械）→ 本模组 Java Item 皮肤模型。
 *
 * 与 tools/convert_bbmodel_item.js 的区别：
 *   - 刀皮脚本假设模型已竖直、按刀柄/刀尖排版；枪械是「枪口沿 -X、握把在 +X」的横置模型。
 *   - 本脚本把整体绕 Y 轴 -90° 烘进几何，使枪口朝 -Z、握把朝 +Z，与 Java 第一人称持枪
 *     方向一致；同时按 FaceInfo 的固定顶点表重映射六个面，并给上/下面加 90° UV 旋转。
 *   - 支持 outliner 组旋转（翅膀 ±22°/±11°）：烘成 Java element rotation（仅允许 0/±22.5/±45）。
 *   - 贴图直接来自 .bbmodel 内嵌 base64；动画对象单独导出，后续做第一人称动画时再用。
 *
 * 用法：
 *   node tools/convert_bbmodel_gun.js <model.bbmodel> <outBase.json> <outHand.json> <outTexture.png> [textureRef] [outAnimation.json]
 *
 * 默认 textureRef = starrailexpress:item/skins/revolver/revolver_xueyujihai
 */

const fs = require('fs');
const path = require('path');

const inPath = process.argv[2];
const outBase = process.argv[3];
const outHand = process.argv[4];
const outTexture = process.argv[5];
const textureRef = process.argv[6] || 'starrailexpress:item/skins/revolver/revolver_xueyujihai';
const outAnimation = process.argv[7];
// 第一人称覆盖层：只包含「手之上」的元素（枪身/翅膀/指环），不含握把。
const outOverlay = process.argv[8] || outHand.replace(/_in_hand\.json$/, '_in_hand_overlay.json');
// 第一人称 idle 动画元数据（骨骼→模型 + 关键帧），由渲染器读取。
const outAnimMeta = process.argv[9];

if (!inPath || !outBase || !outHand || !outTexture) {
    console.error('usage: node tools/convert_bbmodel_gun.js <model.bbmodel> <outBase.json> <outHand.json> <outTexture.png> [textureRef] [outAnimation.json] [outOverlay.json] [outAnimMeta.json]');
    process.exit(1);
}

const raw = JSON.parse(fs.readFileSync(inPath, 'utf8'));
if (raw['minecraft:geometry']) {
    throw new Error('本脚本只处理 .bbmodel 内部格式（elements + outliner），不接受 Bedrock geometry');
}
if (!raw.meta || raw.meta.model_format !== 'free') {
    throw new Error('本脚本针对 free 格式枪模；当前 model_format=' + (raw.meta && raw.meta.model_format));
}

const FACE_KEYS = ['north', 'east', 'south', 'west', 'up', 'down'];
const tex = raw.textures && raw.textures[0];
if (!tex) {
    throw new Error('.bbmodel 没有 textures[0]');
}
const uvW = tex.uv_width || tex.width || raw.resolution?.width || 16;
const uvH = tex.uv_height || tex.height || raw.resolution?.height || 16;
const uvScaleX = 16 / uvW;
const uvScaleY = 16 / uvH;

const r5 = (v) => +(+v).toFixed(5);
const snapAngle = (a) => {
    const abs = Math.abs(a);
    if (abs >= 33.75) return Math.sign(a) * 45;
    if (abs >= 16.875) return Math.sign(a) * 22.5;
    return 0;
};

// ===== outliner 树：把组旋转记到每个元素上 =====
const elemById = new Map((raw.elements || []).map(e => [e.uuid, e]));
const groupById = new Map();
(function collect(node) {
    if (Array.isArray(node)) { node.forEach(collect); return; }
    if (!node || typeof node !== 'object') return;
    if (node.uuid) groupById.set(node.uuid, node);
    for (const c of (node.children || [])) collect(c);
})(raw.outliner);

const elemRotation = new Map(); // uuid -> {angle, axis, origin}
const elemHidden = new Map();   // uuid -> bool

function visit(node, rotCtx, hiddenCtx) {
    if (!node) return;
    if (typeof node === 'string') {
        if (elemById.has(node)) {
            if (rotCtx) elemRotation.set(node, rotCtx);
            if (hiddenCtx) elemHidden.set(node, true);
            return;
        }
        const g = groupById.get(node);
        if (g) visit(g, rotCtx, hiddenCtx);
        return;
    }
    if (typeof node !== 'object') return;

    const hidden = hiddenCtx || node.visibility === false || node.export === false;
    const r = node.rotation || [0, 0, 0];
    let nextRot = rotCtx;
    if (r.some(v => Math.abs(v) > 1e-6)) {
        // 当前模型只有单轴（X）组旋转；多轴嵌套会在这里显式失败，避免烘错。
        const axes = [0, 1, 2].filter(i => Math.abs(r[i]) > 1e-6);
        if (axes.length > 1) {
            throw new Error('暂不支持多轴组旋转: ' + node.name + ' ' + JSON.stringify(r));
        }
        if (rotCtx && (rotCtx.axis !== 'xyz'[axes[0]])) {
            throw new Error('暂不支持嵌套不同轴组旋转: ' + node.name);
        }
        nextRot = {
            angle: snapAngle(r[axes[0]]),
            axis: 'xyz'[axes[0]],
            origin: node.origin || [0, 0, 0],
        };
    }

    if (node.uuid && elemById.has(node.uuid)) {
        if (nextRot) elemRotation.set(node.uuid, nextRot);
        if (hidden) elemHidden.set(node.uuid, true);
    }
    for (const c of (node.children || [])) visit(c, nextRot, hidden);
}
for (const n of (raw.outliner || [])) visit(n, null, false);

// ===== 握把层：第一人称下要被手模盖住的元素 =====
// 指环 / 环内弯棘不是「握把」，留在覆盖层（枪体/翅膀同层，盖在手上面）。
const GRIP_GROUP_NAME_PART = '骨握柄';
const RING_NAME_PREFIXES = ['指环', '环内'];
const gripElementIds = new Set();
{
    let gripGroup = null;
    (function find(node) {
        if (Array.isArray(node)) { node.forEach(find); return; }
        if (!node || typeof node !== 'object') return;
        if (!gripGroup && node.name && node.name.includes(GRIP_GROUP_NAME_PART)) {
            gripGroup = node;
            return;
        }
        for (const c of (node.children || [])) find(c);
    })(raw.outliner);
    if (gripGroup) {
        const ids = [];
        (function collect(node) {
            if (Array.isArray(node)) { node.forEach(collect); return; }
            if (typeof node === 'string') { if (elemById.has(node)) ids.push(node); return; }
            if (!node || typeof node !== 'object') return;
            if (elemById.has(node.uuid)) ids.push(node.uuid);
            for (const c of (node.children || [])) collect(c);
        })(gripGroup);
        for (const id of ids) {
            const e = elemById.get(id);
            const name = e && e.name ? e.name : '';
            if (RING_NAME_PREFIXES.some(p => name.startsWith(p))) continue;
            gripElementIds.add(id);
        }
    } else {
        console.warn('[gun] 未找到握把组 "%s"，覆盖层将包含全部元素', GRIP_GROUP_NAME_PART);
    }
}

// ===== 整体变换：Ry(-90) 后平移 +8，使模型中心落在 (8,8,8) =====
// (x,y,z) -> (-z+8, y+8, x+8)
const xformPoint = (p) => [r5(-p[2] + 8), r5(p[1] + 8), r5(p[0] + 8)];
// 面方向映射：Ry(-90) 下 +X→+Z、-X→-Z、+Z→-X、-Z→+X
const FACE_MAP = {
    east: 'south',
    west: 'north',
    south: 'west',
    north: 'east',
    up: 'up',
    down: 'down',
};
// 上/下面在 Ry(-90) 后 UV 需要旋转 90°（推导见 FaceInfo 顶点表）
const FACE_UV_ROTATION = { up: 90, down: 90 };

const elements = [];
let remappedFaces = 0;
let rotElements = 0;

const SPECIAL_ROTATED_RE = /圆管黑铁|黑铁外冠/;

for (const e of (raw.elements || [])) {
    if (e.export === false || e.visibility === false) continue;
    if (elemHidden.get(e.uuid)) continue;
    if (!e.from || !e.to) continue;
    // 这些元素带任意角度自身旋转（15° 圆管/外冠），Java 标准模型无法表达，
    // 由自定义四边形网格单独渲染。
    if (SPECIAL_ROTATED_RE.test(e.name || '')) continue;

    // Ry(-90) 把轴对齐盒仍变成轴对齐盒；重算 min/max 防止 from/to 反序
    const corners = [];
    for (const x of [e.from[0], e.to[0]]) {
        for (const y of [e.from[1], e.to[1]]) {
            for (const z of [e.from[2], e.to[2]]) {
                corners.push(xformPoint([x, y, z]));
            }
        }
    }
    const from = [0, 1, 2].map(i => Math.min(...corners.map(c => c[i])));
    const to = [0, 1, 2].map(i => Math.max(...corners.map(c => c[i])));
    if (from.some((v, i) => to[i] - v <= 1e-6)) continue;

    const faces = {};
    for (const key of FACE_KEYS) {
        const f = e.faces && e.faces[key];
        if (!f || f.texture === null || f.enabled === false) continue;
        const newKey = FACE_MAP[key];
        const face = {
            uv: [r5(f.uv[0] * uvScaleX), r5(f.uv[1] * uvScaleY),
                 r5(f.uv[2] * uvScaleX), r5(f.uv[3] * uvScaleY)],
            texture: '#0',
        };
        const rot = ((f.rotation || 0) + (FACE_UV_ROTATION[key] || 0)) % 360;
        if (rot) face.rotation = rot;
        faces[newKey] = face;
        remappedFaces++;
    }
    if (Object.keys(faces).length === 0) continue;

    // __source 仅用于拆分覆盖层，写文件前会剥离。
    const out = { name: e.name, from, to, faces, __source: e.uuid };

    const rot = elemRotation.get(e.uuid);
    if (rot && rot.angle !== 0) {
        const origin = xformPoint(rot.origin);
        // 全局 Ry(-90) 的共轭：X→Z（同号）、Z→X（反号）、Y→Y。
        let axis = rot.axis;
        let angle = rot.angle;
        if (axis === 'x') {
            axis = 'z';
        } else if (axis === 'z') {
            axis = 'x';
            angle = -angle;
        }
        out.rotation = { angle, axis, origin };
        rotElements++;
    }

    elements.push(out);
}

if (elements.length === 0) {
    throw new Error('没有可导出的 element');
}

// ===== display：几何已转到「枪口 -Z、握把 +Z」，先沿用狙击枪的持枪基线 =====
const baseDisplay = {
    gui: { rotation: [30, -135, 0], scale: [0.55, 0.55, 0.55] },
    ground: { translation: [0, 3, 0], scale: [0.35, 0.35, 0.35] },
    fixed: { rotation: [0, 90, 0], scale: [0.45, 0.45, 0.45] },
    head: { translation: [0, 9, 0] },
};
const inHandDisplay = {
    thirdperson_righthand: {
        rotation: [5.25, -7.87, -1.28],
        translation: [0.75, 1.1, -2.1],
        scale: [0.45, 0.45, 0.45],
    },
    thirdperson_lefthand: {
        rotation: [0, 0, -55],
        translation: [0, 0.6, -0.6],
        scale: [0.45, 0.45, 0.45],
    },
    firstperson_righthand: {
        rotation: [0, -10, 0],
        // 实测轴：X=左右（负=左）、Y=上下（正=上）、Z=深度。
        // 继续向左移动 1.4 格；缩放保持 0.65。
        translation: [-3.60, -3.20, -7.532],
        scale: [0.65, 0.65, 0.65],
    },
    firstperson_lefthand: {
        rotation: [0, -10, 0],
        translation: [1, 3, 1],
        scale: [0.55, 0.55, 0.55],
    },
    gui: baseDisplay.gui,
    ground: baseDisplay.ground,
    fixed: baseDisplay.fixed,
    head: baseDisplay.head,
};

function stripInternal(list) {
    return list.map(({ __source, ...rest }) => rest);
}

function makeModel(display, credit, list = elements) {
    return {
        format_version: '1.21.6',
        credit,
        texture_size: [uvW, uvH],
        textures: { '0': textureRef, particle: '#0' },
        elements: stripInternal(list),
        display,
    };
}

// _in_hand 用 parent 继承几何，避免把 925 个 element 复制两份。
// 从输出路径里截出 models/ 后的相对路径作为父模型 id。
const normalizedOut = outBase.replace(/\\/g, '/');
const modelsIdx = normalizedOut.indexOf('/models/');
if (modelsIdx < 0) {
    throw new Error('outBase 路径中找不到 /models/: ' + outBase);
}
const modelRel = normalizedOut.slice(modelsIdx + '/models/'.length).replace(/\.json$/, '');
const parentModel = 'starrailexpress:' + modelRel;

fs.mkdirSync(path.dirname(outBase), { recursive: true });
fs.writeFileSync(outBase, JSON.stringify(makeModel(baseDisplay, 'Made with Blockbench - 血狱棘骸'), null, '\t'));
fs.writeFileSync(outHand, JSON.stringify({
    parent: parentModel,
    display: inHandDisplay,
}, null, '\t'));

// 第一人称覆盖层：只留「手之上」的元素（枪身/翅膀/指环），握把不写入。
// 客户端在画完手之后用 NO_DEPTH 再画一遍它，从而让枪体盖住手、手盖住握把。
const overlayElements = elements.filter(e => !gripElementIds.has(e.__source));
fs.mkdirSync(path.dirname(outOverlay), { recursive: true });
fs.writeFileSync(outOverlay, JSON.stringify(
    makeModel(inHandDisplay, 'Made with Blockbench - 血狱棘骸 in-hand overlay', overlayElements),
    null, '\t'));

// ===== 第一人称 idle 动画：按骨骼拆分模型 =====
// 动画来自 .bbmodel 的 animations[0]（Catmull-Rom 关键帧）。
// 拆成：静态完整 / 静态覆盖层 / 每根骨骼一个模型；渲染时给骨骼模型加动画变换。
const baseName = path.basename(outBase, '.json');
const anim = raw.animations && raw.animations[0];

// 组父子关系（用于计算骨骼枢轴经过父组静态旋转后的位置）
const parentByGroup = new Map();
(function link(node, parentGroup) {
    if (Array.isArray(node)) { node.forEach(n => link(n, parentGroup)); return; }
    if (typeof node === 'string') {
        const g = groupById.get(node);
        if (g) link(g, parentGroup);
        return;
    }
    if (!node || typeof node !== 'object') return;
    if (node.uuid && groupById.has(node.uuid) && parentGroup) {
        parentByGroup.set(node.uuid, parentGroup);
    }
    for (const c of (node.children || [])) link(c, node);
})(raw.outliner, null);

function collectElementIds(node, out) {
    if (Array.isArray(node)) { node.forEach(n => collectElementIds(n, out)); return; }
    if (typeof node === 'string') {
        if (elemById.has(node)) { out.push(node); return; }
        const g = groupById.get(node);
        if (g) collectElementIds(g, out);
        return;
    }
    if (!node || typeof node !== 'object') return;
    if (elemById.has(node.uuid)) out.push(node.uuid);
    for (const c of (node.children || [])) collectElementIds(c, out);
}

function rotBlockbench(p, o, axis, deg) {
    const a = deg * Math.PI / 180, c = Math.cos(a), s = Math.sin(a);
    const x = p[0] - o[0], y = p[1] - o[1], z = p[2] - o[2];
    let X = x, Y = y, Z = z;
    if (axis === 'x') { Y = y * c - z * s; Z = y * s + z * c; }
    else if (axis === 'y') { X = x * c + z * s; Z = -x * s + z * c; }
    else { X = x * c - y * s; Y = x * s + y * c; }
    return [o[0] + X, o[1] + Y, o[2] + Z];
}

/** 骨骼枢轴：骨骼组 origin 依次经过父组静态旋转（按烘焙时的 snap 角度），再做全局变换。 */
function bonePivot(group) {
    let p = [...(group.origin || [0, 0, 0])];
    const chain = [];
    let parent = parentByGroup.get(group.uuid);
    while (parent) {
        chain.unshift(parent);
        parent = parentByGroup.get(parent.uuid);
    }
    for (const anc of chain) {
        const r = anc.rotation || [0, 0, 0];
        const axes = [0, 1, 2].filter(i => Math.abs(r[i]) > 1e-6);
        if (axes.length > 1) {
            throw new Error('暂不支持多轴父组旋转: ' + anc.name);
        }
        if (axes.length === 1) {
            p = rotBlockbench(p, anc.origin || [0, 0, 0], 'xyz'[axes[0]], snapAngle(r[axes[0]]));
        }
    }
    return xformPoint(p);
}

const animBones = [];
if (anim && anim.animators) {
    let index = 0;
    for (const [uuid, an] of Object.entries(anim.animators)) {
        const group = groupById.get(uuid);
        if (!group) {
            throw new Error('动画骨骼找不到 outliner 组: ' + an.name + ' / ' + uuid);
        }
        const ids = [];
        collectElementIds(group, ids);
        const channel = an.keyframes && an.keyframes[0] ? an.keyframes[0].channel : null;
        if (channel === 'rotation') {
            for (const k of an.keyframes) {
                const dp = k.data_points[0];
                if (Math.abs(Number(dp.y)) > 1e-6 || Math.abs(Number(dp.z)) > 1e-6) {
                    throw new Error('暂不支持 Y/Z 旋转骨骼: ' + an.name);
                }
            }
        }
        animBones.push({ index: index++, uuid, an, group, ids: new Set(ids), channel });
    }
}
const animatedIds = new Set();
for (const b of animBones) {
    for (const id of b.ids) animatedIds.add(id);
}

if (animBones.length) {
    const dir = path.dirname(outBase);
    const fullStatic = elements.filter(e => !animatedIds.has(e.__source));
    const overlayStatic = overlayElements.filter(e => !animatedIds.has(e.__source));

    fs.writeFileSync(path.join(dir, baseName + '_full_static.json'), JSON.stringify(
        makeModel(inHandDisplay, 'Made with Blockbench - 血狱棘骸 full static', fullStatic), null, '\t'));
    fs.writeFileSync(path.join(dir, baseName + '_overlay_static.json'), JSON.stringify(
        makeModel(inHandDisplay, 'Made with Blockbench - 血狱棘骸 overlay static', overlayStatic), null, '\t'));
    for (const b of animBones) {
        const list = elements.filter(e => b.ids.has(e.__source));
        fs.writeFileSync(path.join(dir, baseName + '_anim_' + b.index + '.json'), JSON.stringify(
            makeModel(inHandDisplay, 'Made with Blockbench - 血狱棘骸 anim ' + b.an.name, list), null, '\t'));
    }
    console.log('[gun] split: fullStatic=' + fullStatic.length
        + ' overlayStatic=' + overlayStatic.length
        + ' animBones=' + animBones.length
        + ' animatedElements=' + animatedIds.size);

    if (outAnimMeta) {
        const bonesMeta = animBones.map(b => {
            const modelId = 'starrailexpress:item/skins/revolver/' + baseName + '_anim_' + b.index;
            if (b.channel === 'rotation') {
                return {
                    model: modelId,
                    type: 'rotation',
                    axis: 'z',
                    pivot: bonePivot(b.group),
                    keys: b.an.keyframes.map(k => [k.time, Number(k.data_points[0].x)]),
                };
            }
            return {
                model: modelId,
                type: 'position',
                keys: b.an.keyframes.map(k => {
                    const dp = k.data_points[0];
                    const dx = Number(dp.x), dy = Number(dp.y), dz = Number(dp.z);
                    // 全局 Ry(-90) 对位移向量的映射：(dx,dy,dz) → (-dz, dy, dx)
                    return [k.time, -dz, dy, dx];
                }),
            };
        });
        fs.mkdirSync(path.dirname(outAnimMeta), { recursive: true });
        fs.writeFileSync(outAnimMeta, JSON.stringify({
            length: anim.length,
            loop: anim.loop,
            bones: bonesMeta,
        }, null, '\t'));
        console.log('[gun] wrote', outAnimMeta);
    }
}

// ===== 任意角度元素的自定义四边形网格（圆管黑铁面 / 黑铁外冠） =====
// Java 物品模型只允许 0/±22.5/±45° 的元素旋转，而这两组元素是 15° 步进的圆管。
// 这里把它们的每个面烘成世界坐标四边形 + UV + 法线，由客户端自定义渲染器直接画。
{
    const FACE_KEYS = ['north', 'east', 'south', 'west', 'up', 'down'];
    const FACE_NORMAL = {
        north: [0, 0, -1], south: [0, 0, 1],
        east: [1, 0, 0], west: [-1, 0, 0],
        up: [0, 1, 0], down: [0, -1, 0],
    };
    const r5 = (v) => +(+v).toFixed(5);

    function faceCorners(dir, from, to) {
        const [x0, y0, z0] = from, [x1, y1, z1] = to;
        switch (dir) {
            case 'down': return [[x1, y0, z1], [x1, y0, z0], [x0, y0, z0], [x0, y0, z1]];
            case 'up': return [[x0, y1, z0], [x0, y1, z1], [x1, y1, z1], [x1, y1, z0]];
            case 'north': return [[x1, y1, z0], [x1, y0, z0], [x0, y0, z0], [x0, y1, z0]];
            case 'south': return [[x0, y1, z1], [x0, y0, z1], [x1, y0, z1], [x1, y1, z1]];
            case 'west': return [[x0, y1, z0], [x0, y0, z0], [x0, y0, z1], [x0, y1, z1]];
            case 'east': return [[x1, y1, z1], [x1, y0, z1], [x1, y0, z0], [x1, y1, z0]];
        }
    }

    function faceUv(face) {
        const uv = [face.uv[0] * uvScaleX, face.uv[1] * uvScaleY,
                    face.uv[2] * uvScaleX, face.uv[3] * uvScaleY];
        const rot = (face.rotation || 0) / 90;
        const getU = (i) => { const s = (i + rot) % 4; return (s === 0 || s === 1) ? uv[0] : uv[2]; };
        const getV = (i) => { const s = (i + rot) % 4; return (s === 0 || s === 3) ? uv[1] : uv[3]; };
        return [0, 1, 2, 3].map(i => [r5(getU(i)), r5(getV(i))]);
    }

    // R = Rx * Ry * Rz，绕 origin 旋转（Blockbench 元素/组旋转）
    function rotEuler(p, origin, rot) {
        let x = p[0] - origin[0], y = p[1] - origin[1], z = p[2] - origin[2];
        const rx = (rot[0] || 0) * Math.PI / 180;
        const ry = (rot[1] || 0) * Math.PI / 180;
        const rz = (rot[2] || 0) * Math.PI / 180;
        let c = Math.cos(rz), s = Math.sin(rz);
        let x1 = x * c - y * s, y1 = x * s + y * c;
        x = x1; y = y1;
        c = Math.cos(ry); s = Math.sin(ry);
        let z1 = -x * s + z * c;
        x = x * c + z * s; z = z1;
        c = Math.cos(rx); s = Math.sin(rx);
        let y2 = y * c - z * s;
        z = y * s + z * c; y = y2;
        return [origin[0] + x, origin[1] + y, origin[2] + z];
    }

    function rotEulerVec(v, rot) {
        const p = rotEuler(v, [0, 0, 0], rot);
        return p;
    }

    // 元素 -> 直接父组
    const elemGroupParent = new Map();
    (function link(node, parentGroup) {
        if (Array.isArray(node)) { node.forEach(n => link(n, parentGroup)); return; }
        if (typeof node === 'string') {
            if (elemById.has(node)) {
                if (parentGroup) elemGroupParent.set(node, parentGroup);
                return;
            }
            const g = groupById.get(node);
            if (g) link(g, parentGroup);
            return;
        }
        if (!node || typeof node !== 'object') return;
        if (elemById.has(node.uuid) && parentGroup) elemGroupParent.set(node.uuid, parentGroup);
        for (const c of (node.children || [])) link(c, node);
    })(raw.outliner, null);

    function groupChain(uuid) {
        const chain = [];
        let g = elemGroupParent.get(uuid);
        while (g) {
            chain.push(g);
            g = parentByGroup.get(g.uuid);
        }
        return chain;
    }

    const quads = [];
    const specials = raw.elements.filter(e =>
        SPECIAL_ROTATED_RE.test(e.name || '') && e.visibility !== false && e.export !== false);

    for (const e of specials) {
        if (!e.from || !e.to) continue;
        const chain = groupChain(e.uuid);
        const ownRot = e.rotation || [0, 0, 0];
        const ownOrigin = e.origin || [0, 0, 0];
        for (const key of FACE_KEYS) {
            const f = e.faces && e.faces[key];
            if (!f || f.texture === null || f.enabled === false) continue;
            const local = faceCorners(key, e.from, e.to);
            const p = local.map(c => {
                let q = rotEuler(c, ownOrigin, ownRot);
                for (const g of chain) q = rotEuler(q, g.origin || [0, 0, 0], g.rotation || [0, 0, 0]);
                const w = xformPoint(q); // 模型像素空间
                return [r5(w[0] / 16), r5(w[1] / 16), r5(w[2] / 16)]; // 方块单位
            });
            let n = FACE_NORMAL[key].slice();
            n = rotEulerVec(n, ownRot);
            for (const g of chain) n = rotEulerVec(n, g.rotation || [0, 0, 0]);
            n = [-n[2], n[1], n[0]]; // 全局 Ry(-90)
            const len = Math.hypot(n[0], n[1], n[2]) || 1;
            n = n.map(v => r5(v / len));
            quads.push({ p, uv: faceUv(f), n });
        }
    }

    if (quads.length && outAnimMeta) {
        const meshPath = path.join(path.dirname(outAnimMeta), 'tube_mesh.json');
        fs.writeFileSync(meshPath, JSON.stringify({ quads }, null, '\t'));
        console.log('[gun] tube mesh quads:', quads.length, 'elements:', specials.length);
        console.log('[gun] wrote', meshPath);
    }
}

// ===== 贴图：内嵌 base64 → png =====
const src = tex.source;
if (typeof src !== 'string') {
    throw new Error('textures[0].source 不是字符串');
}
const comma = src.indexOf(',');
if (!src.startsWith('data:') || comma < 0) {
    throw new Error('textures[0].source 不是内嵌 data URL，无法自动提取');
}
const png = Buffer.from(src.slice(comma + 1), 'base64');
fs.mkdirSync(path.dirname(outTexture), { recursive: true });
fs.writeFileSync(outTexture, png);

// ===== 动画：单独落盘，等做第一人称序列时再用 =====
if (outAnimation && Array.isArray(raw.animations) && raw.animations.length) {
    fs.writeFileSync(outAnimation, JSON.stringify(raw.animations, null, '\t'));
}

console.log('[gun] elements:', elements.length,
    'overlayElements:', overlayElements.length,
    'gripElements:', gripElementIds.size,
    'uv:', uvW + 'x' + uvH,
    'faces:', remappedFaces,
    'groupRotations:', rotElements,
    'textureBytes:', png.length,
    'animations:', (raw.animations || []).length);
console.log('[gun] wrote', outBase);
console.log('[gun] wrote', outHand);
console.log('[gun] wrote', outOverlay);
console.log('[gun] wrote', outTexture);
if (outAnimation && (raw.animations || []).length) console.log('[gun] wrote', outAnimation);
