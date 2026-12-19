#!/usr/bin/env node
/**
 * 直接从重构后的 xm_20_geo.json 侧视投影生成两张清晰透明的 2D TaCZ 图标：
 *   1. textures/gun/slot/xm_20.png (64x64，45° 对角经典狙击枪物品栏图标，带雪原白/枪铁灰/冰蓝描边)
 *   2. textures/gun/hud/xm_20.png  (384x128，水平简洁战术剪影，供右下角 TaCZ HUD 显示)
 *
 * 零外部依赖，使用 Node 内置 zlib 编码标准 RGBA PNG。
 */

const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const REPO_ROOT = path.resolve(__dirname, '..');
const PACK_ROOT = path.join(REPO_ROOT, 'src', 'main', 'resources', 'assets', 'starrailexpress', 'custom', 'xm20_gunpack');
const GEO_PATH = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'geo_models', 'gun', 'xm_20_geo.json');
const SLOT_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'gun', 'slot', 'xm_20.png');
const HUD_OUT = path.join(PACK_ROOT, 'assets', 'starrailexpress', 'textures', 'gun', 'hud', 'xm_20.png');

// 根据 xm_20.png 4x4 材质分区直接映射高对比度 2D 图标色彩
function colorFromUv(uvObj) {
    const face = (uvObj && (uvObj.west || uvObj.east || uvObj.south || uvObj.up || uvObj.north)) || null;
    if (!face || !face.uv) return [92, 102, 114, 255];
    const [u, v] = face.uv;
    if (u >= 90 && v < 32) return [82, 232, 255, 255];      // 冰蓝发光条（cryo cyan）
    if (u < 32 && v >= 60 && v < 96) return [40, 168, 224, 255]; // 雷达屏幕蓝
    if (u >= 90 && v >= 60 && v < 96) return [214, 174, 88, 255]; // 黄铜件
    if (u < 32 && v < 32) return [226, 234, 242, 255];     // 雪原白装甲
    if (u < 32 && v >= 96) return [46, 52, 60, 255];       // 枪口/消焰黑钢
    if (u >= 90 && v >= 32 && v < 64) return [72, 86, 104, 255]; // 雷达壳体蓝灰
    return [96, 106, 118, 255];                            // 战术枪铁灰
}

const geo = JSON.parse(fs.readFileSync(GEO_PATH, 'utf8'));
const EXCLUDE_BONES = new Set(['lefthand_pos', 'righthand_pos', 'bullet_in_barrel', 'bullet_in_hand']);

// 收集侧视投影矩形列表（按 X 深度排序，使枪身右侧/外层零件自然覆盖内层）
const rects = [];
for (const bone of geo['minecraft:geometry'][0].bones) {
    if (EXCLUDE_BONES.has(bone.name)) continue;
    for (const c of (bone.cubes || [])) {
        const [ox, oy, oz] = c.origin;
        const [sx, sy, sz] = c.size;
        if (sy <= 0.001 || sz <= 0.001) continue;
        // 忽略未画到侧视面的薄片
        const col = colorFromUv(c.uv);
        const depth = ox + sx * 0.5; // +X 在左、-X 在右；投影看左侧面（枪口朝左，枪托朝右）
        rects.push({
            z0: oz, z1: oz + sz,
            y0: oy, y1: oy + sy,
            depth,
            col,
            isGlow: bone.name.endsWith('_illuminated') || (col[0] === 82 && col[1] === 232),
        });
    }
}
// 深度从小到大画（最靠近观测面的 +X 最后画在顶层），发光件略微置顶
rects.sort((a, b) => (a.depth - b.depth) || ((a.isGlow ? 1 : 0) - (b.isGlow ? 1 : 0)));

let minZ = Infinity, maxZ = -Infinity, minY = Infinity, maxY = -Infinity;
for (const rc of rects) {
    if (rc.z0 < minZ) minZ = rc.z0;
    if (rc.z1 > maxZ) maxZ = rc.z1;
    if (rc.y0 < minY) minY = rc.y0;
    if (rc.y1 > maxY) maxY = rc.y1;
}
const midZ = (minZ + maxZ) / 2;
const midY = (minY + maxY) / 2;
const spanZ = maxZ - minZ;
const spanY = maxY - minY;

function crc32(buf) {
    let c = 0xFFFFFFFF;
    for (let i = 0; i < buf.length; i++) {
        c ^= buf[i];
        for (let k = 0; k < 8; k++) c = (c >>> 1) ^ (0xEDB88320 & -(c & 1));
    }
    return (c ^ 0xFFFFFFFF) >>> 0;
}

function pngChunk(type, data) {
    const typeBuf = Buffer.from(type, 'ascii');
    const lenBuf = Buffer.alloc(4);
    lenBuf.writeUInt32BE(data.length, 0);
    const crcBuf = Buffer.alloc(4);
    crcBuf.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
    return Buffer.concat([lenBuf, typeBuf, data, crcBuf]);
}

function writePng(outPath, width, height, rgba) {
    const sig = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
    const ihdr = Buffer.alloc(13);
    ihdr.writeUInt32BE(width, 0);
    ihdr.writeUInt32BE(height, 4);
    ihdr[8] = 8; ihdr[9] = 6; // 8-bit RGBA
    const rawRows = Buffer.alloc((width * 4 + 1) * height);
    for (let y = 0; y < height; y++) {
        rawRows[y * (width * 4 + 1)] = 0;
        rgba.copy(rawRows, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
    }
    const idat = zlib.deflateSync(rawRows, { level: 9 });
    const out = Buffer.concat([sig, pngChunk('IHDR', ihdr), pngChunk('IDAT', idat), pngChunk('IEND', Buffer.alloc(0))]);
    fs.mkdirSync(path.dirname(outPath), { recursive: true });
    fs.writeFileSync(outPath, out);
}

// 1. 生成 64x64 对角线物品栏图标（带 1px 深色轮廓，枪口朝右上、枪托朝左下）
function renderSlotIcon() {
    const W = 64, H = 64;
    const buf = Buffer.alloc(W * H * 4);
    // 45° 对角线可用长度约 74px
    const scale = 72.0 / spanZ;
    const cos = Math.SQRT1_2, sin = Math.SQRT1_2;

    for (let py = 0; py < H; py++) {
        for (let px = 0; px < W; px++) {
            // 屏幕坐标相对中心（+x 右，+y 下）
            const dx = px - W * 0.5;
            const dy = py - H * 0.5;
            // 旋转 -45° 回到枪轴坐标系（枪口 -Z 朝右上，+Y 朝左上）
            // 沿枪轴方向 u = -z_rel (向右上方递增), 垂直枪轴方向 v = y_rel (向左上方递增)
            const u = (dx * cos - dy * sin) / scale;
            const v = (-dx * sin - dy * cos) / scale;
            const z = midZ - u;
            const y = midY + v;

            let hit = null;
            for (let i = rects.length - 1; i >= 0; i--) {
                const rc = rects[i];
                if (z >= rc.z0 && z <= rc.z1 && y >= rc.y0 && y <= rc.y1) {
                    hit = rc.col;
                    break;
                }
            }
            if (hit) {
                const idx = (py * W + px) * 4;
                buf[idx] = hit[0];
                buf[idx + 1] = hit[1];
                buf[idx + 2] = hit[2];
                buf[idx + 3] = 255;
            }
        }
    }

    // 添加 1px 清晰深色外描边，保证在深色/浅色物品栏背景都辨识度拉满
    const outlined = Buffer.from(buf);
    for (let py = 0; py < H; py++) {
        for (let px = 0; px < W; px++) {
            const idx = (py * W + px) * 4;
            if (buf[idx + 3] > 0) continue;
            let adj = false;
            for (const [ox, oy] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) {
                const nx = px + ox, ny = py + oy;
                if (nx >= 0 && nx < W && ny >= 0 && ny < H && buf[(ny * W + nx) * 4 + 3] > 0) {
                    adj = true;
                    break;
                }
            }
            if (adj) {
                outlined[idx] = 20;
                outlined[idx + 1] = 24;
                outlined[idx + 2] = 30;
                outlined[idx + 3] = 230;
            }
        }
    }
    writePng(SLOT_OUT, W, H, outlined);
}

// 2. 生成 384x128 水平 HUD 剪影图标（纯白为主 + 冰蓝发光条点缀，符合 TaCZ 右下角 HUD 风格）
function renderHudIcon() {
    const W = 384, H = 128;
    const buf = Buffer.alloc(W * H * 4);
    const scale = Math.min((W - 36) / spanZ, (H - 28) / spanY);

    for (let py = 0; py < H; py++) {
        for (let px = 0; px < W; px++) {
            // 枪口朝左（-Z -> 左），枪托朝右（+Z -> 右）
            const z = midZ + (px - W * 0.5) / scale;
            const y = midY - (py - H * 0.5) / scale;

            let hit = null;
            for (let i = rects.length - 1; i >= 0; i--) {
                const rc = rects[i];
                if (z >= rc.z0 && z <= rc.z1 && y >= rc.y0 && y <= rc.y1) {
                    hit = rc;
                    break;
                }
            }
            if (hit) {
                const idx = (py * W + px) * 4;
                if (hit.isGlow) {
                    buf[idx] = 115;
                    buf[idx + 1] = 238;
                    buf[idx + 2] = 255;
                    buf[idx + 3] = 255;
                } else {
                    buf[idx] = 245;
                    buf[idx + 1] = 248;
                    buf[idx + 2] = 252;
                    buf[idx + 3] = 242;
                }
            }
        }
    }
    writePng(HUD_OUT, W, H, buf);
}

renderSlotIcon();
renderHudIcon();
console.log('[xm20-icons] rendered 64x64 slot icon ->', SLOT_OUT);
console.log('[xm20-icons] rendered 384x128 hud icon ->', HUD_OUT);
