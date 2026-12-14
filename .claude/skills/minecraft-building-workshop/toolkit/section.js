#!/usr/bin/env node
/**
 * section.js —— 分层平面图：把建筑按楼层切成水平剖面，每层出一张 PNG
 *
 * 解决"内饰只能数方块、看不见长相"的问题：render3d 只能看外立面，
 * 这个工具直接给出每层的平面图——墙、门、走廊、家具摆位一览。
 *
 * 用法: node section.js .\build.js [--out 目录]
 * 输出: 剖面-y64.png / 剖面-y77.png ...
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');
const zlib = require('zlib');

const BUILD = path.resolve(process.argv[2] || './build.js');
const outIdx = process.argv.indexOf('--out');
const OUT = outIdx > 0 ? path.resolve(process.argv[outIdx + 1]) : path.dirname(BUILD);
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
function run(s) {
  vm.createContext(s);
  new vm.Script(fs.readFileSync(BUILD, 'utf8'), { filename: BUILD }).runInContext(s, { timeout: 300000 });
}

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

const at = (x, y, z) => (x < X0 || x > B.x1 || y < Y0 || y > B.y1 || z < Z0 || z > B.z1) ? 0 : vol[V(x, y, z)];

// ---------- 配色 ----------
const C = {
  wall: [110, 110, 110], floor: [150, 150, 150], path: [190, 190, 190],
  wood: [150, 110, 70], stone: [120, 120, 120], glass: [150, 210, 240],
  light: [255, 230, 150], water: [60, 110, 190], plant: [90, 140, 70],
  accent: [230, 120, 90],
};
function colorOf(n) {
  if (!n) return [26, 26, 30];
  if (/(sea_lantern|glowstone|lantern|shroomlight|torch|end_rod|candle)/.test(n)) return C.light;
  if (/water/.test(n)) return C.water;
  if (/(leaves|azalea|grass|fern|moss|bush|flower|vine)/.test(n)) return C.plant;
  if (/(glass|pane)/.test(n)) return C.glass;
  if (/(carpet|wool)/.test(n)) return C.accent;
  if (/(planks|log|wood|bookshelf|barrel|crafting|fence)/.test(n)) return C.wood;
  if (/(quartz|smooth_stone|white_|calcite)/.test(n)) return C.path;
  if (/(polished|andesite|stone|brick|deepslate|tuff)/.test(n)) return C.wall;
  if (/_concrete$/.test(n)) return [180, 90, 90];
  return [130, 130, 130];
}

// ---------- 找楼层：统计每层实心数，取连续段顶部 ----------
const cnt = new Array(H).fill(0);
for (let y = 0; y < H; y++) {
  let c = 0;
  for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) if (vol[(y * D + z) * W + x]) c++;
  cnt[y] = c;
}
const maxC = Math.max(...cnt);
const floors = [];
let run0 = -1;
for (let y = 0; y < H; y++) {
  const solid = cnt[y] > maxC * 0.35;
  if (solid && run0 < 0) run0 = y;
  if ((!solid || y === H - 1) && run0 >= 0) {
    floors.push(run0 + (y - run0 - 1));      // 取该段顶部（楼板）
    run0 = -1;
  }
}

// ---------- PNG ----------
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
function writePNG(file, w, h, px) {
  const raw = Buffer.alloc((w * 3 + 1) * h);
  for (let y = 0; y < h; y++) { raw[y * (w * 3 + 1)] = 0; px.copy(raw, y * (w * 3 + 1) + 1, y * w * 3, (y + 1) * w * 3); }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 2;
  fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
}

let made = 0;
for (const fy of floors) {
  for (const dy of [1, 2]) {
    const yy = Y0 + fy + dy;
    if (yy > B.y1) continue;
    const sc = Math.max(1, Math.round(900 / Math.max(W, D)));
    const w = W * sc, h = D * sc;
    const px = Buffer.alloc(w * h * 3, 0);
    let drew = 0;
    for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
      const id = at(X0 + x, yy, Z0 + z);
      if (!id) continue;
      drew++;
      const c = colorOf(names[id]);
      for (let a = 0; a < sc; a++) for (let b = 0; b < sc; b++) {
        const o = ((D - 1 - z) * sc + a) * w * 3 + (x * sc + b) * 3;
        if (o + 2 >= px.length) continue;
        px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2];
      }
    }
    if (!drew) continue;
    const name = `剖面-y${yy}.png`;
    writePNG(path.join(OUT, name), w, h, px);
    console.log(`  ${name}  (${drew} 格)`);
    made++;
  }
}
console.log(`共 ${made} 张剖面（楼层候选 y=${floors.map(f => Y0 + f).join(',')}）`);
