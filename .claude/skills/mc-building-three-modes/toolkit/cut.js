#!/usr/bin/env node
/**
 * cut.js —— 垂直剖面：沿某个竖直面把建筑切开，看楼梯/走廊/塔内部的真实断面
 *
 * 用法: node cut.js build.js x 0        # 在 x=0 的平面切开，画 (z × y)
 *       node cut.js build.js z 12       # 在 z=12 的平面切开，画 (x × y)
 * 输出: 剖面-x0.png / 剖面-z12.png
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');
const zlib = require('zlib');

const BUILD = path.resolve(process.argv[2] || './build.js');
const AXIS = (process.argv[3] || 'x').toLowerCase();
const COORD = parseInt(process.argv[4] || '0', 10);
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
const X0 = B.x0, Y0 = B.y0, Z0 = B.z0;
const W = B.x1 - X0 + 1, H = B.y1 - Y0 + 1, D = B.z1 - Z0 + 1;

const ids = new Map([['', 0]]), names = ['air'];
function name2id(n) {
  const k = String(n).replace(/^minecraft:/, '').replace(/\[.*$/, '');
  if (ids.has(k)) return ids.get(k);
  const i = names.length; names.push(k); ids.set(k, i); return i;
}
// 只保留切面那一层的方块
const plane = new Uint8Array((AXIS === 'x' ? D : W) * H);
function put2(a, y, id) {
  const i = (y - Y0) * (AXIS === 'x' ? D : W) + a;
  if (i >= 0 && i < plane.length) plane[i] = id;
}
run(stub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : name2id(b);
  if (id === 0) return;
  if (AXIS === 'x') {
    if (COORD < x0 || COORD > x1) return;
    for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) put2(z - Z0, y, id);
  } else {
    if (COORD < z0 || COORD > z1) return;
    for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) put2(x - X0, y, id);
  }
}));

const C = {
  light: [255, 230, 150], water: [60, 110, 190], plant: [90, 140, 70], glass: [150, 210, 240],
  wood: [150, 110, 70], path: [190, 190, 190], wall: [110, 110, 110], accent: [230, 120, 90],
  stair: [240, 200, 120], slab: [200, 200, 210],
};
function colorOf(n) {
  if (!n) return [22, 22, 26];
  if (/stairs/.test(n)) return C.stair;
  if (/slab/.test(n)) return C.slab;
  if (/(sea_lantern|glowstone|lantern|shroomlight|torch|end_rod|candle)/.test(n)) return C.light;
  if (/water/.test(n)) return C.water;
  if (/(leaves|azalea|grass|fern|moss|bush|flower|vine)/.test(n)) return C.plant;
  if (/(glass|pane)/.test(n)) return C.glass;
  if (/(carpet|wool)/.test(n)) return C.accent;
  if (/(planks|log|wood|bookshelf|barrel|crafting|fence)/.test(n)) return C.wood;
  if (/(quartz|smooth_stone|white_|calcite)/.test(n)) return C.path;
  return C.wall;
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
const SC = 4;
const pw = (AXIS === 'x' ? D : W) * SC, ph = H * SC;
const px = Buffer.alloc(pw * ph * 3, 0);
let drew = 0;
for (let y0 = 0; y0 < H; y0++) for (let a0 = 0; a0 < (AXIS === 'x' ? D : W); a0++) {
  const id = plane[y0 * (AXIS === 'x' ? D : W) + a0];
  if (!id) continue;
  drew++;
  const c = colorOf(names[id]);
  // 上下翻转：y 大在上
  for (let sy = 0; sy < SC; sy++) for (let sx = 0; sx < SC; sx++) {
    const o = (((H - 1 - y0) * SC + sy) * pw + a0 * SC + sx) * 3;
    if (o + 2 >= px.length) continue;
    px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2];
  }
}
const raw = Buffer.alloc((pw * 3 + 1) * ph);
for (let y = 0; y < ph; y++) { raw[y * (pw * 3 + 1)] = 0; px.copy(raw, y * (pw * 3 + 1) + 1, y * pw * 3, (y + 1) * pw * 3); }
const ihdr = Buffer.alloc(13);
ihdr.writeUInt32BE(pw, 0); ihdr.writeUInt32BE(ph, 4); ihdr[8] = 8; ihdr[9] = 2;
const file = path.join(path.dirname(BUILD), `剖面-${AXIS}${COORD}.png`);
fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
  chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
console.log(`${file}  (${pw}×${ph}，${drew} 格)`);
