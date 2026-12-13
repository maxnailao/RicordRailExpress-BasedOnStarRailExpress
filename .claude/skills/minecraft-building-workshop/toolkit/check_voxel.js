#!/usr/bin/env node
/**
 * check_voxel.js —— 体素级检查（台架只查坐标，查不了"墙有没有挡住楼梯"）
 *
 * 检查项：
 *   A 楼梯井净空：core 里 reserve() 登记的每个保留盒，里面不许有结构方块（墙/楼板/天花板）
 *   B 门洞通透：core 里登记的门洞，2×3 的内部必须是空气
 *   C 墙体封闭：每间房的四壁在中间高度上不许有"既不是门也不是窗"的破洞
 *
 * 用法: node check_voxel.js .\demo-run.js
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const BUILD = path.resolve(process.argv[2] || './demo-run.js');
const G = 64;

const AIR_OK = /^(air|.*_stairs|.*_slab|.*_fence|.*_pane|.*_bars|lantern|chain|sea_lantern|glowstone|end_rod|flower_pot|.*_carpet|.*_wool|bookshelf|barrel|chest|trapdoor|.*_trapdoor)$/;

const norm = (a, b) => a < b ? [a, b] : [b, a];
const B = { x0: Infinity, x1: -Infinity, y0: Infinity, y1: -Infinity, z0: Infinity, z1: -Infinity };
function grow(x0, y0, z0, x1, y1, z1) {
  if (x0 < B.x0) B.x0 = x0; if (x1 > B.x1) B.x1 = x1;
  if (y0 < B.y0) B.y0 = y0; if (y1 > B.y1) B.y1 = y1;
  if (z0 < B.z0) B.z0 = z0; if (z1 > B.z1) B.z1 = z1;
}
function mkStub(onBox) {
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

// 第一遍量范围
run(mkStub(() => {}));
const W = B.x1 - B.x0 + 1, H = B.y1 - B.y0 + 1, D = B.z1 - B.z0 + 1;
const X0 = B.x0, Y0 = B.y0, Z0 = B.z0;

// 第二遍铺体素
const ids = new Map([['', 0]]);
const names = ['air'];
function name2id(n) {
  const k = String(n).replace(/^minecraft:/, '').replace(/\[.*$/, '');
  if (ids.has(k)) return ids.get(k);
  const i = names.length; names.push(k); ids.set(k, i); return i;
}
const vol = new Uint8Array(W * H * D);
const V = (x, y, z) => ((y - Y0) * D + (z - Z0)) * W + (x - X0);
const sandbox = mkStub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : name2id(b);
  for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
    const o = V(x0, y, z);
    if (o < 0 || o + (x1 - x0 + 1) > vol.length) continue;
    vol.fill(id, o, o + (x1 - x0 + 1));
  }
});
run(sandbox);

const at = (x, y, z) => {
  if (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) return 'out';
  return names[vol[V(x, y, z)]];
};

const RSV = sandbox.RSV || [], OPENS = sandbox.OPENS || [], ROOMS = sandbox.ROOMS || [], CLEAR = sandbox.CLEAR || [];
const fails = [], warns = [];
const line = '─'.repeat(66);

console.log(line);
console.log('体素检查：' + path.basename(BUILD));
console.log('尺寸 ' + W + '×' + H + '×' + D + ' ｜ 保留盒 ' + RSV.length + ' ｜ 门洞 ' + OPENS.length + ' ｜ 房间 ' + ROOMS.length);
console.log(line);

// A 楼梯净空：只查"必须保持空气"的盒子（楼梯头顶），不查楼梯下面的实心填充
let blocked = 0;
for (const r of CLEAR) {
  let cnt = 0, sample = null;
  for (let y = r.y0; y <= r.y1; y++) for (let z = r.z0; z <= r.z1; z++) for (let x = r.x0; x <= r.x1; x++) {
    const n = at(x, y, z);
    if (n === 'air' || n === 'out') continue;
    if (AIR_OK.test(n)) continue;
    cnt++; if (!sample) sample = `(${x},${y},${z}) ${n}`;
  }
  if (cnt) { blocked++; fails.push(`楼梯净空被挡 ${cnt} 格，例：${sample}`); }
}
console.log(`A 楼梯净空：${CLEAR.length - blocked}/${CLEAR.length} 段净空正常`);

// B 门洞通透
let badDoor = 0;
for (const o of OPENS) {
  let cnt = 0, sample = null;
  for (let y = o.y0 + 1; y <= o.y0 + 2; y++) {
    for (let z = o.z0; z <= o.z1; z++) for (let x = o.x0; x <= o.x1; x++) {
      const n = at(x, y, z);
      if (n !== 'air' && !/(glass|pane)/.test(n)) { cnt++; if (!sample) sample = `(${x},${y},${z}) ${n}`; }
    }
  }
  if (cnt) { badDoor++; fails.push(`门洞不通 ${cnt} 格，例：${sample}`); }
}
console.log(`B 门洞通透：${OPENS.length - badDoor}/${OPENS.length} 个门洞贯通`);

// C 墙体封闭：房间四壁中间高度，空气也算破洞（门窗已登记，跳过）
let holes = 0;
function inOpen(x, y, z) {
  for (const o of OPENS) {
    if (x >= o.x0 && x <= o.x1 && z >= o.z0 && z <= o.z1 && y >= o.y0 && y <= o.y1) return true;
  }
  return false;
}
for (const r of ROOMS) {
  if (r.poly) continue;                 // 楔形房走 D 项
  const ym = r.y + Math.max(2, Math.floor(r.h / 2));
  let gap = 0, sample = null;
  const walk = (x, z) => {
    const n = at(x, ym, z);
    if (inOpen(x, ym, z)) return;
    if (n === 'air') { gap++; if (!sample) sample = `(${x},${ym},${z})`; }
  };
  for (let x = r.x0; x <= r.x1; x++) { walk(x, r.z0); walk(x, r.z1); }
  for (let z = r.z0; z <= r.z1; z++) { walk(r.x0, z); walk(r.x1, z); }
  if (gap) { holes++; fails.push(`房间「${r.n}」墙体在 y=${ym} 有 ${gap} 格空洞，例：${sample}`); }
}
console.log(`C 墙体封闭：${ROOMS.filter(r => !r.poly).length - holes}/${ROOMS.filter(r => !r.poly).length} 间矩形房四壁完整`);

// D 楔形房：室内是空气、天花是实心、外弧有墙
let polyBad = 0, polyN = 0;
for (const r of ROOMS) {
  if (!r.poly) continue;
  if (r.ring) continue;                 // 楼层标记，不是单间房
  polyN++;
  const am = (r.a0 + r.a1) / 2, rm = (r.rIn + r.rOut) / 2;
  const x = Math.round(r.cx + rm * Math.cos(am)), z = Math.round(r.cz + rm * Math.sin(am));
  const inN = at(x, r.y + 3, z), cN = at(x, r.y + r.h - 1, z);
  const probs = [];
  if (inN !== 'air') probs.push(`室内 (${x},${r.y + 3},${z})=${inN}`);
  // 开顶件本来就没有天花，别按封顶标准判它
  if (!r.open && (cN === 'air' || cN === 'out')) probs.push(`天花 (${x},${r.y + r.h - 1},${z})=${cN}`);
  // 外弧墙：逐列查"外缘那一格"是不是实心（圆离散化时墙就是个阶梯，点采样会漏）
  let wallHit = 0, wallSeen = [], xc = Math.round(rm * Math.cos(am)), zSign = Math.sin(am) >= 0 ? 1 : -1;
  for (let dx = -3; dx <= 3; dx++) {
    const xx = xc + dx, hi = Math.floor(Math.sqrt(Math.max(0, r.rOut * r.rOut - xx * xx)));
    const n = at(r.cx + xx, r.y + 2, r.cz + zSign * hi);
    if (n !== 'air' && n !== 'out') wallHit++;
    if (dx === 0) wallSeen.push(`${xx},${zSign * hi}=${n}`);
  }
  if (wallHit < 5) probs.push(`外弧墙缺失（7 列里只有 ${wallHit} 列实心，中心列 ${wallSeen.join('')}）`);
  if (probs.length) { polyBad++; fails.push(`楔形房「${r.n}」${probs.join('；')}`); }
}
console.log(`D 楔形房：${polyN - polyBad}/${polyN} 间室内/天花/外墙正常`);
console.log(line);

if (warns.length) warns.forEach(w => console.log('! ' + w));
if (fails.length) {
  fails.slice(0, 12).forEach(f => console.log('✗ ' + f));
  if (fails.length > 12) console.log(`…共 ${fails.length} 条`);
  console.log('结论：不通过（' + fails.length + ' 项）');
  process.exit(1);
} else {
  console.log('结论：通过');
}
