#!/usr/bin/env node
/**
 * 将 XM-20 Blockbench (.bbmodel, java_block) 重构为 TaCZ 1.2.0 标准 Bedrock 1.12.0 资产：
 *   1. xm_20_geo.json —— 整体按 0.72 倍人体工学比例重构，彻底消除遮挡；
 *      - 雷达面板移至枪身左侧护木/机匣衔接处并迷你化（带自发光雷达屏幕）；
 *      - 移除原实心黑块瞄具，改为干净的低矮战术机瞄 + 冰蓝自发光准星点（挂在 sight 骨，装镜自动隐藏）；
 *   2. xm_20_scope_geo.json —— XM-20 专属 TaCZ 沉浸式 Stencil 真倍镜配件（4x / 8x V 键变倍 + 密位十字线 + 冰蓝中心点）；
 *   3. xm_20.animation.json —— 匹配新比例的 2 发栓动单发压弹全套动画（射击、拉栓、开栓压弹、检视）。
 *
 * 用法：
 *   node tools/convert_xm20_tacz.js [path/to/snow_hunter_sniper.bbmodel]
 */

const fs = require('fs');
const path = require('path');

const REPO_ROOT = path.resolve(__dirname, '..');
const DEFAULT_BBMODEL = path.resolve(REPO_ROOT, '..', '..', 'models', '雪原猎手狙击枪', 'snow_hunter_sniper.bbmodel');
const bbmodelPath = process.argv[2] ? path.resolve(process.argv[2]) : DEFAULT_BBMODEL;

const PACK_ROOT = path.join(REPO_ROOT, 'src', 'main', 'resources', 'assets', 'starrailexpress', 'custom', 'xm20_gunpack');
const RUN_PACK_ROOT = path.join(REPO_ROOT, 'run', 'tacz', 'xm20_gunpack');

const GEO_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'geo_models', 'gun', 'xm_20_geo.json');
const SCOPE_GEO_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'geo_models', 'attachment', 'xm_20_scope_geo.json');
const ANIM_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'animations', 'xm_20.animation.json');
const UV_TEX_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'gun', 'uv', 'xm_20.png');
const HUD_TEX_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'gun', 'hud', 'xm_20.png');
const SLOT_TEX_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'gun', 'slot', 'xm_20.png');
const AMMO_SLOT_TEX_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'ammo', 'slot', 'magnum_bullet.png');
const SCOPE_SLOT_TEX_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'attachment', 'slot', 'xm_20_scope.png');

const SRC_XM20_TEX = path.join(REPO_ROOT, 'src', 'main', 'resources', 'assets', 'starrailexpress', 'textures', 'item', 'xm_20.png');
const SRC_SNIPER_ICON = path.join(REPO_ROOT, 'src', 'main', 'resources', 'assets', 'starrailexpress', 'textures', 'item', 'sniper_rifle.png');
const SRC_AMMO_ICON = path.join(REPO_ROOT, 'src', 'main', 'resources', 'assets', 'starrailexpress', 'textures', 'item', 'magnum_bullet.png');
const SRC_SCOPE_ICON = path.join(REPO_ROOT, 'src', 'main', 'resources', 'assets', 'starrailexpress', 'textures', 'item', 'scope.png');

const r = (v) => +Number(v).toFixed(5);

// ===== 整体人体工学比例变换（Java -> TaCZ Bedrock）=====
// 源模型中心 X=8, 枪管轴心 Y=8.75, 机匣基准 Z=16
// 缩放 0.72 后：枪口 Z=-21.04, 导轨顶 Y=8.60, 握把 Z=+5.6, 枪托尾 Z=+13.52（彻底不遮挡第一人称视角）
const SCALE = 0.72;
const SRC_X = 8.0;
const SRC_Y = 8.75;
const SRC_Z = 16.0;
const DST_Y = 7.45;
const DST_Z = 2.0;

function xformPoint(p) {
    return [
        r((SRC_X - p[0]) * SCALE),
        r((p[1] - SRC_Y) * SCALE + DST_Y),
        r((p[2] - SRC_Z) * SCALE + DST_Z),
    ];
}

function makeSolidUv(u1, v1, u2, v2) {
    const du = r(u2 - u1);
    const dv = r(v2 - v1);
    return {
        north: { uv: [u1, v1], uv_size: [du, dv] },
        east:  { uv: [u1, v1], uv_size: [du, dv] },
        south: { uv: [u1, v1], uv_size: [du, dv] },
        west:  { uv: [u1, v1], uv_size: [du, dv] },
        up:    { uv: [u1, v1], uv_size: [du, dv] },
        down:  { uv: [u1, v2], uv_size: [du, r(-dv)] },
    };
}

function makeSouthFaceUv(u1, v1, u2, v2) {
    return {
        south: { uv: [u1, v1], uv_size: [r(u2 - u1), r(v2 - v1)] },
    };
}

// xm_20.png 4x4 材质色块（128x128 UV 空间）
const WHITE_UV = makeSolidUv(2, 2, 30, 30);
const STEEL_UV = makeSolidUv(34, 2, 62, 30);
const DARK_UV = makeSolidUv(2, 98, 30, 126);
const CYAN_UV = makeSolidUv(98, 2, 126, 30);
const BRASS_UV = makeSolidUv(98, 66, 126, 94);
const RADAR_BODY_UV = makeSolidUv(98, 34, 126, 62);
const RADAR_SCREEN_FACE_UV = {
    north: { uv: [34, 2], uv_size: [28, 28] },
    east:  { uv: [34, 2], uv_size: [28, 28] },
    west:  { uv: [34, 2], uv_size: [28, 28] },
    up:    { uv: [34, 2], uv_size: [28, 28] },
    down:  { uv: [34, 30], uv_size: [28, -28] },
    south: { uv: [0.5, 64.5], uv_size: [31, 31] }, // 面向射手的蓝色雷达圆盘贴图
};

function convertCube(el) {
    const from = el.from;
    const to = el.to;
    const origin = [
        r((SRC_X - to[0]) * SCALE),
        r((from[1] - SRC_Y) * SCALE + DST_Y),
        r((from[2] - SRC_Z) * SCALE + DST_Z),
    ];
    const size = [
        r((to[0] - from[0]) * SCALE),
        r((to[1] - from[1]) * SCALE),
        r((to[2] - from[2]) * SCALE),
    ];

    const faceMap = {
        north: 'north',
        south: 'south',
        east: 'west',
        west: 'east',
        up: 'up',
        down: 'down',
    };
    const uv = {};
    for (const [srcKey, dstKey] of Object.entries(faceMap)) {
        const f = el.faces && el.faces[srcKey];
        if (!f || f.texture === null || f.enabled === false) continue;
        const [u1, v1, u2, v2] = f.uv;
        if (dstKey === 'down') {
            uv[dstKey] = {
                uv: [r(u1), r(v2)],
                uv_size: [r(u2 - u1), r(v1 - v2)],
            };
        } else {
            uv[dstKey] = {
                uv: [r(u1), r(v1)],
                uv_size: [r(u2 - u1), r(v2 - v1)],
            };
        }
    }

    const cube = { origin, size, uv };
    const rot = el.rotation || [0, 0, 0];
    if (rot.some((v) => Math.abs(v) > 1e-6)) {
        cube.pivot = xformPoint(el.origin || [8, 8, 8]);
        cube.rotation = [r(-rot[0]), r(-rot[1]), r(rot[2])];
    }
    return cube;
}

// ===== 1. 解析源模型（跳过旧的实心大狙击镜与大雷达，改为重构部件）=====
const raw = JSON.parse(fs.readFileSync(bbmodelPath, 'utf8'));
const texW = (raw.resolution && raw.resolution.width) || 128;
const texH = (raw.resolution && raw.resolution.height) || 128;

const elemById = new Map((raw.elements || []).map((e) => [e.uuid, e]));
const groupById = new Map((raw.groups || []).map((g) => [g.uuid, g]));

const elemGroupName = new Map();
function mapOutliner(nodes, gName) {
    for (const n of nodes || []) {
        if (typeof n === 'string') {
            if (elemById.has(n)) elemGroupName.set(n, gName);
        } else if (n && typeof n === 'object') {
            const g = groupById.get(n.uuid);
            const nextName = (g && g.name) || n.name || gName;
            mapOutliner(n.children || [], nextName);
        }
    }
}
mapOutliner(raw.outliner, 'root');

const BOLT_ROTATE_NAMES = new Set(['bolt_stem', 'bolt_arm_angled', 'bolt_knob']);
const BOLT_FIX_NAMES = new Set(['bolt_body', 'bolt_shroud_rear', 'bolt_indicator_cyan']);
const TRIGGER_NAMES = new Set(['trigger_blade']);
const BIPOD_LEG_L_NAMES = new Set(['bipod_leg_l', 'bipod_foot_l']);
const BIPOD_LEG_R_NAMES = new Set(['bipod_leg_r', 'bipod_foot_r']);
const MAG_FIXED_NAMES = new Set(['magwell_collar']);

const boneCubes = {
    muzzle_brake: [],
    barrel: [],
    handguard: [],
    bipod: [],
    bipod_leg_l: [],
    bipod_leg_r: [],
    receiver: [],
    magazine: [],
    pistol_grip: [],
    arctic_stock: [],
    trigger: [],
    bolt_fix: [],
    bolt_rotate: [],
};

let skippedScopeAndOldRadar = 0;
for (const el of raw.elements || []) {
    if (el.visibility === false || el.export === false) continue;
    const name = el.name || '';
    const grp = elemGroupName.get(el.uuid) || '';

    // 旧的实心黑方狙击镜和超大镜侧雷达全部重构（狙击镜拆为独立沉浸式配件，雷达移到枪身并迷你化）
    if (grp === 'scope_and_radar') {
        skippedScopeAndOldRadar++;
        continue;
    }

    let target = 'receiver';
    if (BOLT_ROTATE_NAMES.has(name)) target = 'bolt_rotate';
    else if (BOLT_FIX_NAMES.has(name)) target = 'bolt_fix';
    else if (TRIGGER_NAMES.has(name)) target = 'trigger';
    else if (BIPOD_LEG_L_NAMES.has(name)) target = 'bipod_leg_l';
    else if (BIPOD_LEG_R_NAMES.has(name)) target = 'bipod_leg_r';
    else if (MAG_FIXED_NAMES.has(name)) target = 'receiver';
    else if (grp === 'muzzle_brake') target = 'muzzle_brake';
    else if (grp === 'barrel') target = 'barrel';
    else if (grp === 'handguard') target = 'handguard';
    else if (grp === 'bipod') target = 'bipod';
    else if (grp === 'magazine') target = 'magazine';
    else if (grp === 'pistol_grip') target = 'pistol_grip';
    else if (grp === 'arctic_stock') target = 'arctic_stock';
    else if (grp === 'receiver_and_bolt') target = 'receiver';

    boneCubes[target].push(convertCube(el));
}

// ===== 2. 迷你枪身侧置雷达面板（贴在枪身左侧护木/机匣侧导轨，绝不挡准星）=====
// 护木/机匣左侧表面在 x' ≈ +0.78，高度 y' ≈ 6.9..8.2，迷你雷达尺寸仅 0.72 x 0.72
const MINI_RADAR_HOUSING_CUBES = [
    // 迷你导轨夹臂
    {
        origin: [0.74, 7.22, -2.55],
        size: [0.22, 0.32, 0.65],
        uv: STEEL_UV,
    },
    // 迷你雷达机身（仅 0.74 x 0.74 x 0.42）
    {
        origin: [0.92, 7.02, -2.62],
        size: [0.74, 0.74, 0.42],
        pivot: [0.92, 7.39, -2.41],
        rotation: [0, -10, 0],
        uv: RADAR_BODY_UV,
    },
    // 迷你冰晶天线鳍
    {
        origin: [1.24, 7.74, -2.52],
        size: [0.1, 0.34, 0.22],
        pivot: [1.29, 7.74, -2.41],
        rotation: [18, -10, 0],
        uv: CYAN_UV,
    },
];

// 自发光迷你雷达屏幕（以 _illuminated 结尾，TaCZ 自动全亮渲染）
const MINI_RADAR_SCREEN_CUBES = [
    {
        origin: [0.97, 7.07, -2.21],
        size: [0.64, 0.64, 0.05],
        pivot: [0.92, 7.39, -2.41],
        rotation: [0, -10, 0],
        uv: RADAR_SCREEN_FACE_UV,
    },
];

// ===== 3. 未装狙击镜时的战术机械瞄具（TaCZ sight 骨：装上倍镜时自动隐藏）=====
// 顶部导轨面在 y' = 8.60，托腮板最高 y' = 9.11；
// 瞄准中心线抬高至 y' = 9.85（+1.25 导轨高，参考 AWP/HK416D 折叠机瞄），彻底避开托腮板遮挡
const IRON_SIGHT_CUBES = [
    // 后照门加高底座（位于机匣后段 z' = +3.25..+4.10）
    { origin: [-0.36, 8.58, 3.25], size: [0.72, 0.70, 0.85], uv: STEEL_UV },
    // 后照门左护翼（y' = 9.28..10.12，中间留出 0.48 宽敞开阔缺口）
    { origin: [0.24, 9.28, 3.38], size: [0.14, 0.84, 0.50], uv: DARK_UV },
    // 后照门右护翼
    { origin: [-0.38, 9.28, 3.38], size: [0.14, 0.84, 0.50], uv: DARK_UV },
    // 后照门 U 型缺口下桥（顶面 y' = 9.52，低于瞄准中心线 0.33 便于清晰套准）
    { origin: [-0.24, 9.28, 3.45], size: [0.48, 0.24, 0.35], uv: DARK_UV },

    // 前准星加高底座（位于护木前端 z' = -12.25..-11.45）
    { origin: [-0.32, 8.58, -12.25], size: [0.64, 0.70, 0.80], uv: STEEL_UV },
    // 前准星左右护翼（微张便于快速捕捉目标）
    { origin: [0.22, 9.28, -12.15], size: [0.12, 0.80, 0.45], uv: DARK_UV },
    { origin: [-0.34, 9.28, -12.15], size: [0.12, 0.80, 0.45], uv: DARK_UV },
    // 前准星细柱（顶端衔接冰蓝发光准星点）
    { origin: [-0.04, 9.28, -12.00], size: [0.08, 0.50, 0.16], uv: STEEL_UV },
];

// 冰蓝发光氚光准星点（挂在 sight 下，装镜自动随之隐藏，夜间也能清晰机瞄）
const IRON_SIGHT_GLOW_CUBES = [
    // 前准星冰蓝发光尖点（精确落在 y' = 9.85 瞄准线上）
    { origin: [-0.04, 9.78, -11.98], size: [0.08, 0.12, 0.16], uv: CYAN_UV },
    // 后照门左右荧光参照点（与前准星齐平于 y' = 9.85）
    { origin: [0.27, 9.81, 3.88], size: [0.08, 0.08, 0.04], uv: CYAN_UV },
    { origin: [-0.35, 9.81, 3.88], size: [0.08, 0.08, 0.04], uv: CYAN_UV },
];

// 黄铜弹壳 + 冰晶弹头（按 0.72 比例缩放）
function makeBulletCubes(cx, cy, cz) {
    return [
        {
            origin: [r(cx - 0.22), r(cy - 0.22), r(cz - 0.45)],
            size: [0.44, 0.44, 1.55],
            uv: BRASS_UV,
        },
        {
            origin: [r(cx - 0.15), r(cy - 0.15), r(cz - 1.15)],
            size: [0.3, 0.3, 0.7],
            uv: CYAN_UV,
        },
    ];
}

// TaCZ 标准第一人称玩家双臂参考盒
const LEFT_ARM_CUBE = {
    origin: [-8, 8, -2],
    size: [4, 12, 4],
    uv: makeSolidUv(0, 0, 4, 12),
};
const RIGHT_ARM_CUBE = {
    origin: [4, 8, -2],
    size: [4, 12, 4],
    uv: makeSolidUv(5, 13, 9, 25),
};

// ===== 4. 组装重构后的 xm_20_geo.json =====
const BOLT_PIVOT = [0, 7.62, 4.02];
const geo = {
    format_version: '1.12.0',
    'minecraft:geometry': [
        {
            description: {
                identifier: 'geometry.xm_20',
                texture_width: texW,
                texture_height: texH,
                visible_bounds_width: 5,
                visible_bounds_height: 3,
                visible_bounds_offset: [0, 0.5, 0],
            },
            bones: [
                { name: 'root', pivot: [0, 5.6, 5.5] },
                { name: 'gun_and_lefthand', parent: 'root', pivot: [0, 5.6, 5.5] },
                { name: 'gun_body', parent: 'gun_and_lefthand', pivot: [0, 7.45, 0] },

                { name: 'muzzle_brake', parent: 'gun_body', pivot: [0, 7.45, -19.5], cubes: boneCubes.muzzle_brake },
                { name: 'barrel', parent: 'gun_body', pivot: [0, 7.45, -11.0], cubes: boneCubes.barrel },
                { name: 'handguard', parent: 'gun_body', pivot: [0, 7.45, -6.5], cubes: boneCubes.handguard },

                { name: 'bipod', parent: 'gun_body', pivot: [0, 5.98, -11.2], cubes: boneCubes.bipod },
                { name: 'bipod_leg_l', parent: 'bipod', pivot: [0.8, 5.9, -11.2], cubes: boneCubes.bipod_leg_l },
                { name: 'bipod_leg_r', parent: 'bipod', pivot: [-0.8, 5.9, -11.2], cubes: boneCubes.bipod_leg_r },

                { name: 'receiver', parent: 'gun_body', pivot: [0, 7.45, 2.0], cubes: boneCubes.receiver },
                { name: 'magazine', parent: 'gun_body', pivot: [0, 4.75, 0.35], cubes: boneCubes.magazine },
                { name: 'pistol_grip', parent: 'gun_body', pivot: [0, 5.6, 5.6], cubes: boneCubes.pistol_grip },
                { name: 'arctic_stock', parent: 'gun_body', pivot: [0, 7.3, 6.2], cubes: boneCubes.arctic_stock },

                // 迷你枪身左侧雷达（不挡视野、带自发光屏幕）
                { name: 'radar_pod', parent: 'gun_body', pivot: [1.1, 7.39, -2.41], cubes: MINI_RADAR_HOUSING_CUBES },
                { name: 'radar_screen_illuminated', parent: 'radar_pod', pivot: [1.1, 7.39, -2.41], cubes: MINI_RADAR_SCREEN_CUBES },

                // 未装镜机械瞄具（TaCZ 标准命名 sight：安装瞄具配件后自动隐藏）
                { name: 'sight', parent: 'gun_body', pivot: [0, 9.45, 0], cubes: IRON_SIGHT_CUBES },
                { name: 'sight_illuminated', parent: 'sight', pivot: [0, 9.85, -11.9], cubes: IRON_SIGHT_GLOW_CUBES },

                // 可动件：扳机、枪机（平动+旋转解锁）
                { name: 'trigger', parent: 'gun_body', pivot: [0, 5.94, 3.87], cubes: boneCubes.trigger },
                { name: 'bolt_group', parent: 'gun_body', pivot: BOLT_PIVOT },
                { name: 'bolt_fix', parent: 'bolt_group', pivot: BOLT_PIVOT, cubes: boneCubes.bolt_fix },
                { name: 'bolt_rotate', parent: 'bolt_group', pivot: BOLT_PIVOT, cubes: boneCubes.bolt_rotate },

                // 膛内马格南弹
                {
                    name: 'bullet_in_barrel',
                    parent: 'gun_body',
                    pivot: [-0.15, 7.65, 2.35],
                    cubes: makeBulletCubes(-0.15, 7.65, 2.35),
                },

                // TaCZ 标准定位骨
                { name: 'scope_pos', parent: 'gun_body', pivot: [0, 8.60, 0.2] },
                { name: 'muzzle_pos', parent: 'gun_body', pivot: [0, 7.45, -21.04] },
                { name: 'muzzle_flash', parent: 'gun_body', pivot: [0, 7.45, -21.4] },
                { name: 'shell', parent: 'gun_body', pivot: [-0.85, 7.65, 2.35] },
                { name: 'peq_laser', parent: 'gun_body', pivot: [-1.06, 7.41, -11.79] },

                // 左手（稳持护木）
                { name: 'lefthand', parent: 'gun_and_lefthand', pivot: [-6, 19, 0] },
                { name: 'lefthand_pos', parent: 'lefthand', pivot: [0, 8, 0], cubes: [LEFT_ARM_CUBE] },

                // 右手 + 手持压弹马格南子弹
                { name: 'right_and_bullet', parent: 'root', pivot: [0, 5.6, 5.5] },
                { name: 'righthand', parent: 'right_and_bullet', pivot: [6, 19, 0] },
                { name: 'righthand_pos', parent: 'righthand', pivot: [0, 8, 0], cubes: [RIGHT_ARM_CUBE] },
                {
                    name: 'bullet_in_hand',
                    parent: 'righthand',
                    pivot: [6.0, 8.5, -1.5],
                    cubes: makeBulletCubes(6.0, 8.5, -1.5),
                },

                // TaCZ 惯性约束、镜头、视图与展示位
                // idle_view 位于枪身左上方 (+3.4, 11.3, +14.6)，确保视野开阔、绝不遮挡准星
                // iron_view 精确对准机瞄缺口与冰蓝准星点 (0, 9.85, +8.8)，完全位于托腮板上方且视野清透无遮挡
                { name: 'constraint', parent: 'root', pivot: [0, 8.0, 0.0] },
                { name: 'camera', pivot: [3.4, 11.3, 14.0] },
                { name: 'views', pivot: [3.4, 11.3, 14.0] },
                { name: 'idle_view', parent: 'views', pivot: [3.4, 11.3, 14.6] },
                { name: 'iron_view', parent: 'views', pivot: [0, 9.85, 8.8] },
                { name: 'refit_view', parent: 'views', pivot: [24.0, 7.8, -3.0] },
                { name: 'refit_scope_view', parent: 'views', pivot: [10.0, 9.8, 4.0] },

                { name: 'positioning', pivot: [0, 0, 0] },
                { name: 'thirdperson_hand', parent: 'positioning', pivot: [0, 4.7, 5.4] },
                { name: 'ground', parent: 'positioning', pivot: [0, 2.0, -2.0] },
                { name: 'fixed', parent: 'positioning', pivot: [0, 7.2, -2.0] },
            ],
        },
    ],
};

// ===== 5. 构建 XM-20 专属沉浸式 Stencil 真倍镜模型（xm_20_scope_geo.json）=====
// 光学中心 (0, 1.825)，安装原点 (0, 0, 0) 精确贴合枪身 scope_pos (0, 8.60, 0.2)
const OPTIC_Y = 1.825;
const OCULAR_Z = 4.05;
const LENS_R = 0.875;

// 8 片正十六边形 Stencil 模板圆盘（构成 ocular_scope）
const ocularScopeCubes = [];
const sliceH = r(2 * LENS_R * Math.tan(Math.PI / 16)); // ~0.3481
for (let i = 0; i < 8; i++) {
    const angle = r((i - 3) * 22.5);
    const cube = {
        origin: [r(-LENS_R), r(OPTIC_Y - sliceH / 2), OCULAR_Z],
        size: [r(LENS_R * 2), sliceH, 0],
        uv: makeSouthFaceUv(2, 98, 10, 106),
    };
    if (Math.abs(angle) > 1e-6) {
        cube.pivot = [0, OPTIC_Y, OCULAR_Z];
        cube.rotation = [0, 0, angle];
    }
    ocularScopeCubes.push(cube);
}

// 16 段目镜外环（构成 ocular_ring，窄边清晰、沉浸感强）
const ocularRingOuterCubes = [];
const ocularRingInnerCubes = [];
const segWOuter = r(2 * 1.06 * Math.tan(Math.PI / 16) + 0.03);
const segWInner = r(2 * 0.90 * Math.tan(Math.PI / 16) + 0.02);
for (let i = 0; i < 16; i++) {
    const angle = r(i * 22.5 - 180);
    // 外沿环（带后部目镜胶圈）
    const cOuter = {
        origin: [r(-segWOuter / 2), r(OPTIC_Y - 1.07), OCULAR_Z],
        size: [segWOuter, 0.19, 0.36],
        uv: DARK_UV,
    };
    if (Math.abs(angle) > 1e-6) {
        cOuter.pivot = [0, OPTIC_Y, OCULAR_Z];
        cOuter.rotation = [0, 0, angle];
    }
    ocularRingOuterCubes.push(cOuter);

    // 内沿收边环（消除像素锯齿漏光）
    const cInner = {
        origin: [r(-segWInner / 2), r(OPTIC_Y - 0.94), r(OCULAR_Z - 0.22)],
        size: [segWInner, 0.08, 0.24],
        uv: STEEL_UV,
    };
    if (Math.abs(angle) > 1e-6) {
        cInner.pivot = [0, OPTIC_Y, OCULAR_Z];
        cInner.rotation = [0, 0, angle];
    }
    ocularRingInnerCubes.push(cInner);
}

// 远距精密狙击密位分划板（位于 z = -119.5，仅通过 ocular_scope 模板圆窗可见）
const RETICLE_Z = -119.5;
const RETICLE_UV = makeSouthFaceUv(2, 98, 28, 124);
const divisionCubes = [
    // 主水平细丝（左、右留出微小中心空隙突出冰蓝中心点）
    { origin: [-28, r(OPTIC_Y - 0.09), RETICLE_Z], size: [27.3, 0.18, 0], uv: RETICLE_UV },
    { origin: [0.7, r(OPTIC_Y - 0.09), RETICLE_Z], size: [27.3, 0.18, 0], uv: RETICLE_UV },
    // 主垂直细丝
    { origin: [-0.09, r(OPTIC_Y + 0.7), RETICLE_Z], size: [0.18, 26.0, 0], uv: RETICLE_UV },
    { origin: [-0.09, r(OPTIC_Y - 28.0), RETICLE_Z], size: [0.18, 27.3, 0], uv: RETICLE_UV },
    // 外围加粗战术支柱（左、右、下）
    { origin: [-62, r(OPTIC_Y - 0.52), RETICLE_Z], size: [47.0, 1.04, 0], uv: RETICLE_UV },
    { origin: [15, r(OPTIC_Y - 0.52), RETICLE_Z], size: [47.0, 1.04, 0], uv: RETICLE_UV },
    { origin: [-0.52, r(OPTIC_Y - 62.0), RETICLE_Z], size: [1.04, 47.0, 0], uv: RETICLE_UV },
];
// 密位刻度线（水平 ±3/6/9/12、下坠 -3/-6/-9/-12）
for (const d of [3.0, 6.0, 9.0, 12.0]) {
    const h = (d % 6 === 0) ? 1.15 : 0.72;
    divisionCubes.push({ origin: [r(-d - 0.09), r(OPTIC_Y - h / 2), RETICLE_Z], size: [0.18, h, 0], uv: RETICLE_UV });
    divisionCubes.push({ origin: [r(d - 0.09), r(OPTIC_Y - h / 2), RETICLE_Z], size: [0.18, h, 0], uv: RETICLE_UV });
    divisionCubes.push({ origin: [r(-h / 2), r(OPTIC_Y - d - 0.09), RETICLE_Z], size: [h, 0.18, 0], uv: RETICLE_UV });
}

// 外观镜身（XM-20 雪原涂装，进入 ADS 时 ads_hide 自动隐藏防止挡镜头）
const scopeMountCubes = [
    // 导轨基座
    { origin: [-0.46, 0.0, -2.5], size: [0.92, 0.42, 5.2], uv: STEEL_UV },
    // 前后镜环
    { origin: [-0.64, 0.38, -2.1], size: [1.28, 1.55, 0.78], uv: DARK_UV },
    { origin: [-0.64, 0.38, 1.1], size: [1.28, 1.55, 0.78], uv: DARK_UV },
];
const scopeTubeAdsHideCubes = [
    // 主镜管（八角复合）
    { origin: [-0.54, 1.28, -3.1], size: [1.08, 1.08, 6.5], uv: STEEL_UV },
    { origin: [-0.48, 1.34, -2.9], size: [0.96, 0.96, 6.1], pivot: [0, OPTIC_Y, 0.15], rotation: [0, 0, 45], uv: WHITE_UV },
    // 物镜喇叭口 + 冰蓝雪原装饰环 + 遮光罩
    { origin: [-0.78, 1.04, -5.6], size: [1.56, 1.56, 2.7], uv: STEEL_UV },
    { origin: [-0.70, 1.12, -5.45], size: [1.40, 1.40, 2.4], pivot: [0, OPTIC_Y, -4.25], rotation: [0, 0, 45], uv: WHITE_UV },
    { origin: [-0.81, 1.01, -3.55], size: [1.62, 1.62, 0.32], uv: CYAN_UV },
    { origin: [-0.68, 2.52, -6.2], size: [1.36, 0.18, 1.3], uv: WHITE_UV },
    // 顶部/右侧调节旋钮
    { origin: [-0.36, 2.34, -0.45], size: [0.72, 0.62, 0.72], uv: DARK_UV },
    { origin: [-0.30, 2.94, -0.39], size: [0.60, 0.18, 0.60], uv: CYAN_UV },
    { origin: [-0.94, 1.50, -0.45], size: [0.44, 0.64, 0.72], uv: DARK_UV },
];
const scopeRearBodyCubes = [
    // 目镜筒体（连接至 ocular_ring，留在外部可见）
    { origin: [-0.74, 1.08, 3.0], size: [1.48, 1.48, 0.95], uv: DARK_UV },
];

const scopeGeo = {
    format_version: '1.12.0',
    'minecraft:geometry': [
        {
            description: {
                identifier: 'geometry.xm_20_scope',
                texture_width: texW,
                texture_height: texH,
                visible_bounds_width: 4,
                visible_bounds_height: 3,
                visible_bounds_offset: [0, 1, 0],
            },
            bones: [
                { name: 'scope_body', pivot: [0, OPTIC_Y, 0], cubes: scopeMountCubes },
                { name: 'ads_hide', parent: 'scope_body', pivot: [0, OPTIC_Y, 0], cubes: scopeTubeAdsHideCubes },
                { name: 'rear_scope', parent: 'scope_body', pivot: [0, OPTIC_Y, 3.4], cubes: scopeRearBodyCubes },

                { name: 'ocular_ring', pivot: [0, 0, 0] },
                { name: 'ocular_ring_outer', parent: 'ocular_ring', pivot: [0, OPTIC_Y, OCULAR_Z], cubes: ocularRingOuterCubes },
                { name: 'ocular_ring_inner', parent: 'ocular_ring', pivot: [0, OPTIC_Y, OCULAR_Z], cubes: ocularRingInnerCubes },

                { name: 'oculars', pivot: [0, 0, 0] },
                // 注意：纯狙击镜（仅 scope: true，非组合镜）在 TaCZ BedrockAttachmentModel#renderScope 中
                // 要求模板圆盘骨命名为 ocular（ocular_scope 仅用于 scope+sight 双模式组合镜），否则模板不生效会导致镜内黑屏遮挡
                { name: 'ocular', parent: 'oculars', pivot: [0, OPTIC_Y, OCULAR_Z], cubes: ocularScopeCubes },

                { name: 'divisions', pivot: [0, 0, 0] },
                { name: 'division', parent: 'divisions', pivot: [0, OPTIC_Y, RETICLE_Z], cubes: divisionCubes },
                {
                    name: 'dot_illuminated',
                    parent: 'division',
                    pivot: [0, OPTIC_Y, r(RETICLE_Z + 0.12)],
                    cubes: [
                        {
                            origin: [-0.19, r(OPTIC_Y - 0.19), r(RETICLE_Z + 0.12)],
                            size: [0.38, 0.38, 0],
                            pivot: [0, OPTIC_Y, r(RETICLE_Z + 0.12)],
                            rotation: [0, 0, 45],
                            uv: makeSouthFaceUv(98, 2, 126, 30),
                        },
                    ],
                },

                { name: 'views', pivot: [0, 0, 0] },
                { name: 'scope_view', parent: 'views', pivot: [0, OPTIC_Y, 10.4] },
            ],
        },
    ],
};

// ===== 6. 生成适配 0.72 比例的 2 发栓动单发压弹动画集 =====
const k = (vec) => ({ post: vec, lerp_mode: 'catmullrom' });

// 基础持握姿态（精准对准缩放后的握把 Z=+5.6 与护木 Z=-6.5）
const RH_IDLE_ROT = [88, 10, -166];
const RH_IDLE_POS = [-6.6, -14.4, 7.2];
const RH_SCALE = [0.92, 1.45, 0.92];

const LH_IDLE_ROT = [96, -38, 218];
const LH_IDLE_POS = [7.4, -14.2, -5.6];
const LH_SCALE = [0.92, 1.45, 0.92];

// 拉栓关键手位（对准新拉机柄 X=-1.96, Y=6.5, Z=+4.02）
const RH_BOLT_GRAB_ROT = [82, 18, -148];
const RH_BOLT_GRAB_POS = [-8.1, -13.0, 5.5];
const RH_BOLT_UP_ROT = [74, 22, -138];
const RH_BOLT_UP_POS = [-7.7, -11.5, 5.5];
const RH_BOLT_BACK_ROT = [72, 24, -140];
const RH_BOLT_BACK_POS = [-7.7, -11.5, 8.8];

// 弹匣式换弹关键左手位（从护木移至底部弹匣 -> 向下拔出 -> 下方摸新匣 -> 推入弹匣井 -> 掌拍卡紧）
const LH_MAG_GRAB_ROT = [78, -28, 206];
const LH_MAG_GRAB_POS = [6.6, -16.8, -0.4];
const LH_MAG_OUT_ROT = [68, -22, 196];
const LH_MAG_OUT_POS = [6.8, -21.8, 0.2];
const LH_MAG_HIDE_ROT = [58, -18, 188];
const LH_MAG_HIDE_POS = [7.4, -26.5, 1.4];
const LH_MAG_SLAP_ROT = [86, -32, 212];
const LH_MAG_SLAP_POS = [6.4, -15.8, -0.4];

// 换弹时的枪身微倾姿态（微向右斜抬，展示底部弹匣井拔插过程）
const MAG_TILT_ROT = [-7, -8, -16];
const MAG_TILT_POS = [-0.6, 0.45, 0.8];

const BOLT_PULL_Z = 3.3;

const animations = {
    format_version: '1.8.0',
    animations: {
        static_idle: {
            loop: true,
            bones: {
                righthand: { rotation: RH_IDLE_ROT, position: RH_IDLE_POS, scale: RH_SCALE },
                lefthand: { rotation: LH_IDLE_ROT, position: LH_IDLE_POS, scale: LH_SCALE },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
                constraint: { rotation: [0.2, 0.2, 0.2], position: [0.2, -0.2, 0.2] },
            },
        },

        draw: {
            animation_length: 0.85,
            bones: {
                root: {
                    rotation: {
                        '0.0': k([22, -16, 11]),
                        '0.35': k([5, -3.5, 2.5]),
                        '0.62': k([-1.8, 1.0, -0.8]),
                        '0.85': k([0, 0, 0]),
                    },
                    position: {
                        '0.0': k([-1.8, -5.8, 3.4]),
                        '0.4': k([-0.3, -1.0, 0.6]),
                        '0.68': k([0.1, 0.2, -0.15]),
                        '0.85': k([0, 0, 0]),
                    },
                },
                righthand: { rotation: RH_IDLE_ROT, position: RH_IDLE_POS, scale: RH_SCALE },
                lefthand: {
                    rotation: {
                        '0.0': k([70, -24, 198]),
                        '0.45': k(LH_IDLE_ROT),
                        '0.85': k(LH_IDLE_ROT),
                    },
                    position: {
                        '0.0': k([9.0, -16.8, -1.5]),
                        '0.45': k(LH_IDLE_POS),
                        '0.85': k(LH_IDLE_POS),
                    },
                    scale: LH_SCALE,
                },
                camera: {
                    rotation: {
                        '0.0': k([1.4, -0.9, 1.0]),
                        '0.5': k([-0.5, 0.25, -0.3]),
                        '0.85': k([0, 0, 0]),
                    },
                },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
            },
            sound_effects: {
                '0.05': { effect: 'tacz:ai_awp/awp_draw' },
            },
        },

        put_away: {
            animation_length: 0.6,
            bones: {
                root: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.22': k([-1.8, 1.5, -1.5]),
                        '0.6': k([20, -14, 10]),
                    },
                    position: {
                        '0.0': k([0, 0, 0]),
                        '0.6': k([-1.5, -5.2, 2.8]),
                    },
                },
                righthand: { rotation: RH_IDLE_ROT, position: RH_IDLE_POS, scale: RH_SCALE },
                lefthand: { rotation: LH_IDLE_ROT, position: LH_IDLE_POS, scale: LH_SCALE },
                camera: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.6': k([1.0, -0.7, 0.8]),
                    },
                },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
            },
            sound_effects: {
                '0.05': { effect: 'tacz:ai_awp/awp_put_away' },
            },
        },

        shoot: {
            animation_length: 0.65,
            bones: {
                root: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.03': k([-4.8, 0.6, -1.5]),
                        '0.09': k([-4.0, -0.3, 0.9]),
                        '0.22': k([-1.5, 0.12, -0.3]),
                        '0.42': k([0.4, 0, 0.08]),
                        '0.65': k([0, 0, 0]),
                    },
                    position: {
                        '0.0': k([0, 0, 0]),
                        '0.03': k([0, -0.28, 1.9]),
                        '0.1': k([0.05, 0.22, 1.45]),
                        '0.25': k([0, 0.04, 0.5]),
                        '0.48': k([0, -0.03, 0.04]),
                        '0.65': k([0, 0, 0]),
                    },
                },
                trigger: {
                    rotation: {
                        '0.0': [0, 0, 0],
                        '0.04': [-22, 0, 0],
                        '0.18': [0, 0, 0],
                    },
                },
                camera: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.04': k([-2.4, 0.3, -0.6]),
                        '0.16': k([-1.0, -0.12, 0.25]),
                        '0.4': k([0.18, 0, 0]),
                        '0.65': k([0, 0, 0]),
                    },
                },
            },
        },

        bolt: {
            animation_length: 1.25,
            loop: 'hold_on_last_frame',
            bones: {
                root: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.18': k([-2.8, 4.0, 9.5]),
                        '0.36': k([-3.8, 4.6, 11.0]),
                        '0.54': k([-2.2, 5.5, 12.2]),
                        '0.78': k([-4.0, 3.6, 8.5]),
                        '0.94': k([-1.0, 1.8, 4.0]),
                        '1.25': k([0, 0, 0]),
                    },
                    position: {
                        '0.0': k([0, 0, 0]),
                        '0.18': k([0.45, -0.25, 0.55]),
                        '0.52': k([0.65, -0.38, 1.1]),
                        '0.8': k([0.38, -0.18, 0.32]),
                        '1.25': k([0, 0, 0]),
                    },
                },
                bolt_rotate: {
                    rotation: {
                        '0.0': [0, 0, 0],
                        '0.18': [0, 0, 0],
                        '0.3': [0, 0, 68],
                        '0.78': [0, 0, 68],
                        '0.92': [0, 0, 0],
                        '1.25': [0, 0, 0],
                    },
                },
                bolt_group: {
                    position: {
                        '0.0': [0, 0, 0],
                        '0.3': [0, 0, 0],
                        '0.52': [0, 0, BOLT_PULL_Z],
                        '0.6': [0, 0, BOLT_PULL_Z],
                        '0.78': [0, 0, 0],
                        '1.25': [0, 0, 0],
                    },
                },
                righthand: {
                    rotation: {
                        '0.0': k(RH_IDLE_ROT),
                        '0.18': k(RH_BOLT_GRAB_ROT),
                        '0.3': k(RH_BOLT_UP_ROT),
                        '0.52': k(RH_BOLT_BACK_ROT),
                        '0.6': k(RH_BOLT_BACK_ROT),
                        '0.78': k(RH_BOLT_UP_ROT),
                        '0.92': k(RH_BOLT_GRAB_ROT),
                        '1.25': k(RH_IDLE_ROT),
                    },
                    position: {
                        '0.0': k(RH_IDLE_POS),
                        '0.18': k(RH_BOLT_GRAB_POS),
                        '0.3': k(RH_BOLT_UP_POS),
                        '0.52': k(RH_BOLT_BACK_POS),
                        '0.6': k(RH_BOLT_BACK_POS),
                        '0.78': k(RH_BOLT_UP_POS),
                        '0.92': k(RH_BOLT_GRAB_POS),
                        '1.25': k(RH_IDLE_POS),
                    },
                    scale: RH_SCALE,
                },
                lefthand: { rotation: LH_IDLE_ROT, position: LH_IDLE_POS, scale: LH_SCALE },
                camera: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.3': k([-0.45, 0.35, 0.8]),
                        '0.52': k([0.7, -0.5, 1.05]),
                        '0.8': k([-0.6, 0.45, -0.55]),
                        '0.96': k([0.35, -0.18, -0.35]),
                        '1.25': k([0, 0, 0]),
                    },
                },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
            },
            sound_effects: {
                '0.18': { effect: 'tacz:kar98/kar98_bolt_out' },
                '0.62': { effect: 'tacz:kar98/kar98_bolt_in' },
                '0.98': { effect: 'tacz:kar98/kar98_bullet_impact' },
            },
        },

        // 战术弹匣换弹（膛内仍有 1 发：倾枪 -> 左手拔旧匣 -> 插入新弹匣 -> 掌拍卡紧 -> 回护木，总长 2.60s）
        reload_tactical: {
            animation_length: 2.6,
            bones: {
                root: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.3': k(MAG_TILT_ROT),
                        '0.58': k([-5.5, -7.0, -14.0]),
                        '0.95': k([-8.0, -9.5, -18.0]),
                        '1.45': k([-5.0, -7.5, -15.0]),
                        '1.8': k([-9.2, -8.0, -17.5]),
                        '2.05': k([-4.5, -4.0, -9.0]),
                        '2.6': k([0, 0, 0]),
                    },
                    position: {
                        '0.0': k([0, 0, 0]),
                        '0.3': k(MAG_TILT_POS),
                        '0.58': k([-0.55, 0.25, 0.75]),
                        '1.45': k([-0.6, 0.5, 0.8]),
                        '1.8': k([-0.55, 0.9, 0.75]),
                        '2.6': k([0, 0, 0]),
                    },
                },
                magazine: {
                    position: {
                        '0.0': [0, 0, 0],
                        '0.38': [0, 0, 0],
                        '0.7': [0, -4.8, 0.4],
                        '0.92': [0.4, -10.5, 1.2],
                        '1.12': [0.4, -10.5, 1.2],
                        '1.38': [0, -4.2, 0.3],
                        '1.56': [0, -0.35, 0],
                        '1.78': [0, -0.35, 0],
                        '1.84': [0, 0, 0],
                        '2.6': [0, 0, 0],
                    },
                    rotation: {
                        '0.0': [0, 0, 0],
                        '0.38': [0, 0, 0],
                        '0.7': [8, 0, -4],
                        '0.92': [16, 4, -8],
                        '1.38': [6, 0, -2],
                        '1.56': [0, 0, 0],
                        '2.6': [0, 0, 0],
                    },
                },
                lefthand: {
                    rotation: {
                        '0.0': k(LH_IDLE_ROT),
                        '0.36': k(LH_MAG_GRAB_ROT),
                        '0.7': k(LH_MAG_OUT_ROT),
                        '0.98': k(LH_MAG_HIDE_ROT),
                        '1.38': k(LH_MAG_OUT_ROT),
                        '1.58': k(LH_MAG_GRAB_ROT),
                        '1.72': k(LH_MAG_OUT_ROT),
                        '1.84': k(LH_MAG_SLAP_ROT),
                        '2.05': k(LH_MAG_GRAB_ROT),
                        '2.6': k(LH_IDLE_ROT),
                    },
                    position: {
                        '0.0': k(LH_IDLE_POS),
                        '0.36': k(LH_MAG_GRAB_POS),
                        '0.7': k(LH_MAG_OUT_POS),
                        '0.98': k(LH_MAG_HIDE_POS),
                        '1.38': k(LH_MAG_OUT_POS),
                        '1.58': k(LH_MAG_GRAB_POS),
                        '1.72': k([6.7, -18.5, 0.0]),
                        '1.84': k(LH_MAG_SLAP_POS),
                        '2.05': k(LH_MAG_GRAB_POS),
                        '2.6': k(LH_IDLE_POS),
                    },
                    scale: LH_SCALE,
                },
                righthand: { rotation: RH_IDLE_ROT, position: RH_IDLE_POS, scale: RH_SCALE },
                camera: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.5': k([0.6, -0.5, -0.8]),
                        '1.55': k([-0.5, 0.4, -0.5]),
                        '1.84': k([-1.1, 0.25, 0.4]),
                        '2.2': k([0.2, 0, 0]),
                        '2.6': k([0, 0, 0]),
                    },
                },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
            },
            sound_effects: {
                '0.38': { effect: 'tacz:ai_awp/awp_reload_magout' },
                '1.46': { effect: 'tacz:ai_awp/awp_reload_magin' },
                '1.8': { effect: 'tacz:ai_awp/awp_reload_maghit' },
                '2.15': { effect: 'tacz:ai_awp/awp_reload_end' },
            },
        },

        // 空仓弹匣换弹（0 发：拔空匣 -> 插新匣 -> 拍紧 -> 左手回护木 -> 右手完整拉栓上膛闭锁，总长 3.55s）
        reload_empty: {
            animation_length: 3.55,
            bones: {
                root: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.3': k(MAG_TILT_ROT),
                        '0.58': k([-5.5, -7.0, -14.0]),
                        '1.45': k([-5.0, -7.5, -15.0]),
                        '1.8': k([-9.2, -8.0, -17.5]),
                        '2.18': k([-3.0, 4.2, 10.0]),
                        '2.62': k([-2.4, 5.5, 12.2]),
                        '2.95': k([-4.2, 3.6, 8.4]),
                        '3.18': k([-1.0, 1.5, 3.5]),
                        '3.55': k([0, 0, 0]),
                    },
                    position: {
                        '0.0': k([0, 0, 0]),
                        '0.3': k(MAG_TILT_POS),
                        '1.45': k([-0.6, 0.5, 0.8]),
                        '1.8': k([-0.55, 0.9, 0.75]),
                        '2.2': k([0.45, -0.22, 0.55]),
                        '2.62': k([0.65, -0.35, 1.05]),
                        '2.98': k([0.35, -0.15, 0.3]),
                        '3.55': k([0, 0, 0]),
                    },
                },
                magazine: {
                    position: {
                        '0.0': [0, 0, 0],
                        '0.38': [0, 0, 0],
                        '0.7': [0, -4.8, 0.4],
                        '0.92': [0.4, -10.5, 1.2],
                        '1.12': [0.4, -10.5, 1.2],
                        '1.38': [0, -4.2, 0.3],
                        '1.56': [0, -0.35, 0],
                        '1.78': [0, -0.35, 0],
                        '1.84': [0, 0, 0],
                        '3.55': [0, 0, 0],
                    },
                    rotation: {
                        '0.0': [0, 0, 0],
                        '0.38': [0, 0, 0],
                        '0.7': [8, 0, -4],
                        '0.92': [16, 4, -8],
                        '1.38': [6, 0, -2],
                        '1.56': [0, 0, 0],
                        '3.55': [0, 0, 0],
                    },
                },
                bolt_rotate: {
                    rotation: {
                        '0.0': [0, 0, 0],
                        '2.32': [0, 0, 0],
                        '2.44': [0, 0, 68],
                        '2.92': [0, 0, 68],
                        '3.08': [0, 0, 0],
                        '3.55': [0, 0, 0],
                    },
                },
                bolt_group: {
                    position: {
                        '0.0': [0, 0, 0],
                        '2.44': [0, 0, 0],
                        '2.66': [0, 0, BOLT_PULL_Z],
                        '2.74': [0, 0, BOLT_PULL_Z],
                        '2.92': [0, 0, 0],
                        '3.55': [0, 0, 0],
                    },
                },
                lefthand: {
                    rotation: {
                        '0.0': k(LH_IDLE_ROT),
                        '0.36': k(LH_MAG_GRAB_ROT),
                        '0.7': k(LH_MAG_OUT_ROT),
                        '0.98': k(LH_MAG_HIDE_ROT),
                        '1.38': k(LH_MAG_OUT_ROT),
                        '1.58': k(LH_MAG_GRAB_ROT),
                        '1.72': k(LH_MAG_OUT_ROT),
                        '1.84': k(LH_MAG_SLAP_ROT),
                        '2.16': k(LH_IDLE_ROT),
                        '3.55': k(LH_IDLE_ROT),
                    },
                    position: {
                        '0.0': k(LH_IDLE_POS),
                        '0.36': k(LH_MAG_GRAB_POS),
                        '0.7': k(LH_MAG_OUT_POS),
                        '0.98': k(LH_MAG_HIDE_POS),
                        '1.38': k(LH_MAG_OUT_POS),
                        '1.58': k(LH_MAG_GRAB_POS),
                        '1.72': k([6.7, -18.5, 0.0]),
                        '1.84': k(LH_MAG_SLAP_POS),
                        '2.16': k(LH_IDLE_POS),
                        '3.55': k(LH_IDLE_POS),
                    },
                    scale: LH_SCALE,
                },
                righthand: {
                    rotation: {
                        '0.0': k(RH_IDLE_ROT),
                        '2.1': k(RH_IDLE_ROT),
                        '2.32': k(RH_BOLT_GRAB_ROT),
                        '2.44': k(RH_BOLT_UP_ROT),
                        '2.66': k(RH_BOLT_BACK_ROT),
                        '2.74': k(RH_BOLT_BACK_ROT),
                        '2.92': k(RH_BOLT_UP_ROT),
                        '3.08': k(RH_BOLT_GRAB_ROT),
                        '3.55': k(RH_IDLE_ROT),
                    },
                    position: {
                        '0.0': k(RH_IDLE_POS),
                        '2.1': k(RH_IDLE_POS),
                        '2.32': k(RH_BOLT_GRAB_POS),
                        '2.44': k(RH_BOLT_UP_POS),
                        '2.66': k(RH_BOLT_BACK_POS),
                        '2.74': k(RH_BOLT_BACK_POS),
                        '2.92': k(RH_BOLT_UP_POS),
                        '3.08': k(RH_BOLT_GRAB_POS),
                        '3.55': k(RH_IDLE_POS),
                    },
                    scale: RH_SCALE,
                },
                camera: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.5': k([0.6, -0.5, -0.8]),
                        '1.84': k([-1.1, 0.25, 0.4]),
                        '2.44': k([-0.5, 0.35, 0.8]),
                        '2.68': k([0.75, -0.5, 1.05]),
                        '2.95': k([-0.6, 0.4, -0.55]),
                        '3.12': k([0.35, -0.15, -0.3]),
                        '3.55': k([0, 0, 0]),
                    },
                },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
            },
            sound_effects: {
                '0.38': { effect: 'tacz:ai_awp/awp_reload_empty_magout' },
                '1.46': { effect: 'tacz:ai_awp/awp_reload_empty_magin' },
                '1.8': { effect: 'tacz:ai_awp/awp_reload_empty_maghit_01' },
                '2.34': { effect: 'tacz:kar98/kar98_bolt_out' },
                '2.78': { effect: 'tacz:ai_awp/awp_reload_empty_boltclose' },
                '3.18': { effect: 'tacz:ai_awp/awp_reload_empty_end' },
            },
        },

        inspect: {
            animation_length: 4.0,
            bones: {
                root: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '0.8': k([-7, 26, -16]),
                        '1.8': k([-5, 30, -20]),
                        '2.7': k([-9, -12, 22]),
                        '3.3': k([-3.5, -5, 9]),
                        '4.0': k([0, 0, 0]),
                    },
                    position: {
                        '0.0': k([0, 0, 0]),
                        '0.8': k([1.5, 0.7, 1.4]),
                        '1.8': k([1.7, 0.8, 1.6]),
                        '2.7': k([-0.6, 0.35, 1.2]),
                        '4.0': k([0, 0, 0]),
                    },
                },
                righthand: { rotation: RH_IDLE_ROT, position: RH_IDLE_POS, scale: RH_SCALE },
                lefthand: { rotation: LH_IDLE_ROT, position: LH_IDLE_POS, scale: LH_SCALE },
                camera: {
                    rotation: {
                        '0.0': k([0, 0, 0]),
                        '1.2': k([-0.5, 0.7, -0.9]),
                        '2.8': k([0.45, -0.5, 0.9]),
                        '4.0': k([0, 0, 0]),
                    },
                },
                bullet_in_hand: { scale: 0 },
                bullet_in_barrel: { scale: 0 },
            },
            sound_effects: {
                '0.15': { effect: 'tacz:kar98/kar98_inspect_start' },
                '2.1': { effect: 'tacz:kar98/kar98_inspect_rotate' },
                '3.4': { effect: 'tacz:kar98/kar98_inspect_end' },
            },
        },
    },
};

function writeJson(outPath, obj) {
    fs.mkdirSync(path.dirname(outPath), { recursive: true });
    fs.writeFileSync(outPath, JSON.stringify(obj, null, 2) + '\n', 'utf8');
}

function copyAsset(src, dst) {
    if (!fs.existsSync(src)) {
        console.warn('[xm20-tacz] missing texture source:', src);
        return;
    }
    fs.mkdirSync(path.dirname(dst), { recursive: true });
    fs.copyFileSync(src, dst);
}

writeJson(GEO_OUT, geo);
writeJson(SCOPE_GEO_OUT, scopeGeo);
writeJson(ANIM_OUT, animations);
copyAsset(SRC_XM20_TEX, UV_TEX_OUT);
copyAsset(SRC_AMMO_ICON, AMMO_SLOT_TEX_OUT);
copyAsset(SRC_SCOPE_ICON, SCOPE_SLOT_TEX_OUT);

const totalCubes = Object.values(boneCubes).reduce((s, a) => s + a.length, 0);
console.log('[xm20-tacz] reconstructed XM-20:', totalCubes, 'body cubes (replaced', skippedScopeAndOldRadar, 'old scope/radar cubes with mini side radar + glowing iron sights + dedicated Stencil scope)');
console.log('[xm20-tacz] wrote', GEO_OUT);
console.log('[xm20-tacz] wrote', SCOPE_GEO_OUT);
console.log('[xm20-tacz] wrote', ANIM_OUT);
