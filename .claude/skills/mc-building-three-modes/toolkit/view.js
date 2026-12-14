#!/usr/bin/env node
/**
 * view.js —— 第一人称视角渲染（不进游戏也能看房间内部）
 *
 * 用法: node view.js build.js <x> <y> <z> <yaw> <pitch> [out.png] [fov]
 *   yaw: 0=朝南(+Z)，90=朝西(-X)，180=朝北(-Z)，270=朝东(+X)（与 Minecraft 一致）
 *   pitch: 正=抬头
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');
const zlib = require('zlib');

const BUILD = path.resolve(process.argv[2] || './build.js');
const CX = Number(process.argv[3] || 0), CY = Number(process.argv[4] || 66), CZ = Number(process.argv[5] || 0);
const YAW = Number(process.argv[6] || 0) * Math.PI / 180;
const PITCH = Number(process.argv[7] || 0) * Math.PI / 180;
const OUT = path.resolve(process.argv[8] || path.join(path.dirname(BUILD), `视角-${CX}_${CY}_${CZ}.png`));
const FOV = Number(process.argv[9] || 70) * Math.PI / 180;
const G = 64;

const norm = (a, b) => a < b ? [a, b] : [b, a];
const B = { x0: Infinity, x1: -Infinity, y0: Infinity, y1: -Infinity, z0: Infinity, z1: -Infinity };
function grow(x0, y0, z0, x1, y1, z1) {
  if (x0 < B.x0) B.x0 = x0; if (x1 > B.x1) B.x1 = x1;
  if (y0 < B.y0) B.y0 = y0; if (y1 > B.y1) B.y1 = y1;
  if (z0 < B.z0) B.z0 = z0; if (z1 > B.z1) B.z1 = z1;
}
function stub(onBox) {
  const S = {
    G, Math, console: { log() {}, warn() {}, error() {} },
    fill(x0, y0, z0, x1, y1, z1, b) {
      [x0, x1] = norm(x0 | 0, x1 | 0); [y0, y1] = norm(y0 | 0, y1 | 0); [z0, z1] = norm(z0 | 0, z1 | 0);
      grow(x0, y0, z0, x1, y1, z1); onBox(x0, y0, z0, x1, y1, z1, b);
    },
    set(x, y, z, b) { grow(x | 0, y | 0, z | 0, x | 0, y | 0, z | 0); onBox(x | 0, y | 0, z | 0, x | 0, y | 0, z | 0, b); },
    clear(x0, y0, z0, x1, y1, z1) {
      [x0, x1] = norm(x0 | 0, x1 | 0); [y0, y1] = norm(y0 | 0, y1 | 0); [z0, z1] = norm(z0 | 0, z1 | 0);
      grow(x0, y0, z0, x1, y1, z1); onBox(x0, y0, z0, x1, y1, z1, null);
    },
    mirrorBlock() {}, rotateBlock() {}, title() {}, note() {}, inspectPath() {}, inspectBuilding() {},
  };
  S.globalThis = S;
  return S;
}
function run(s) { vm.createContext(s); new vm.Script(fs.readFileSync(BUILD, 'utf8'), { filename: BUILD }).runInContext(s, { timeout: 300000 }); }

run(stub(() => {}));
const W = B.x1 - B.x0 + 1, H = B.y1 - B.y0 + 1, D = B.z1 - B.z0 + 1;
const X0 = B.x0, Y0 = B.y0, Z0 = B.z0;

const ids = new Map([['', 0]]), names = ['air'];
function name2id(n) {
  const k = String(n).replace(/^minecraft:/, '').replace(/\[.*$/, '');
  if (ids.has(k)) return ids.get(k);
  const i = names.length; names.push(k); ids.set(k, i); return i;
}
const vol = new Uint8Array(W * H * D);
const V = (x, y, z) => ((y - Y0) * D + (z - Z0)) * W + (x - X0);
run(stub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : name2id(b);
  for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
    const o = V(x0, y, z);
    if (o < 0 || o + (x1 - x0 + 1) > vol.length) continue;
    vol.fill(id, o, o + (x1 - x0 + 1));
  }
}));

const CONCRETE = { white: [207,213,214],orange:[224,97,0],magenta:[169,48,159],light_blue:[58,175,217],yellow:[241,175,21],lime:[94,169,24],pink:[214,101,143],gray:[54,57,61],light_gray:[125,125,115],cyan:[21,119,136],purple:[100,32,156],blue:[44,46,143],brown:[96,60,32],green:[73,91,36],red:[142,33,33],black:[8,10,15] };
function colorOf(n) {
  if (!n) return [20, 20, 24];
  if (/(sea_lantern|glowstone|lantern|shroomlight|torch|end_rod|candle)/.test(n)) return [250, 235, 175];
  if (/water/.test(n)) return [55, 105, 190];
  if (/(leaves|azalea|grass|fern|moss|bush|flower|vine)/.test(n)) return [85, 135, 60];
  if (/(glass|pane)/.test(n)) return [175, 215, 235];
  if (/(carpet|wool)/.test(n)) return [170, 90, 85];
  if (/(planks|log|wood|bookshelf|barrel|crafting|fence|hay)/.test(n)) return [140, 105, 65];
  if (/(quartz|smooth_stone|white_|calcite)/.test(n)) return [196, 192, 185];
  if (/(polished|andesite|stone|brick|deepslate|tuff|cobble)/.test(n)) return [112, 112, 112];
  const m = n.match(/^(.*)_concrete$/); if (m && CONCRETE[m[1]]) return CONCRETE[m[1]];
  return [125, 125, 125];
}

const SW = 960, SH = 600;
const px = Buffer.alloc(SW * SH * 3, 0);
const cy = Math.cos(YAW), sy = Math.sin(YAW), cp = Math.cos(PITCH), sp = Math.sin(PITCH);
const dir = [-sy * cp, sp, cy * cp];
const right = [cy, 0, sy];
const up = [
  right[1] * dir[2] - right[2] * dir[1],
  right[2] * dir[0] - right[0] * dir[2],
  right[0] * dir[1] - right[1] * dir[0]
];
const tanHalf = Math.tan(FOV / 2);
const aspect = SW / SH;

const at = (x, y, z) => {
  if (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) return 'out';
  return names[vol[V(x, y, z)]];
};

let hits = 0;
for (let py = 0; py < SH; py++) {
  const v = (1 - 2 * (py / SH)) * tanHalf;
  for (let pxi = 0; pxi < SW; pxi++) {
    const u = (2 * (pxi / SW) - 1) * tanHalf * aspect;
    let dx = dir[0] + right[0] * u + up[0] * v;
    let dy = dir[1] + right[1] * u + up[1] * v;
    let dz = dir[2] + right[2] * u + up[2] * v;
    const len = Math.hypot(dx, dy, dz); dx /= len; dy /= len; dz /= len;
    let hit = 0, t = 0, faceY = 0;
    for (t = 0.3; t < 140; t += 0.18) {
      const x = Math.round(CX + dx * t), y = Math.round(CY + dy * t), z = Math.round(CZ + dz * t);
      const n = at(x, y, z);
      if (n === 'out') break;
      if (n === 'air') continue;
      hit = name2id(n);
      // 判断是不是顶面：往上看一格是空气、往下是实心
      faceY = (at(x, y + 1, z) === 'air') ? 1 : 0;
      break;
    }
    const o = (py * SW + pxi) * 3;
    if (!hit) {
      // 天空/背景
      const g0 = 28 + Math.max(0, (1 - py / SH)) * 30;
      px[o] = g0; px[o + 1] = g0 + 2; px[o + 2] = g0 + 8;
      continue;
    }
    hits++;
    const c = colorOf(names[hit]);
    const fog = Math.max(0.35, 1 - t / 90);
    const lightF = faceY ? 1.0 : 0.72;
    px[o] = Math.min(255, c[0] * fog * lightF);
    px[o + 1] = Math.min(255, c[1] * fog * lightF);
    px[o + 2] = Math.min(255, c[2] * fog * lightF);
  }
}

function crc32(buf) {
  let c, crc = 0xffffffff;
  for (let n = 0; n < buf.length; n++) { c = (crc ^ buf[n]) & 0xff; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; crc = c ^ (crc >>> 8); }
  return (crc ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const t = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(Buffer.concat([t, data])));
  return Buffer.concat([len, t, data, crc]);
}
const raw = Buffer.alloc((SW * 3 + 1) * SH);
for (let y = 0; y < SH; y++) { raw[y * (SW * 3 + 1)] = 0; px.copy(raw, y * (SW * 3 + 1) + 1, y * SW * 3, (y + 1) * SW * 3); }
const ihdr = Buffer.alloc(13);
ihdr.writeUInt32BE(SW, 0); ihdr.writeUInt32BE(SH, 4); ihdr[8] = 8; ihdr[9] = 2;
fs.writeFileSync(OUT, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
  chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 6 })), chunk('IEND', Buffer.alloc(0))]));
console.log('SHOT ' + OUT + '  (' + hits + ' 像素命中)');
