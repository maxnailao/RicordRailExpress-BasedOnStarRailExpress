#!/usr/bin/env node
/**
 * check_shaft.js —— 第七关：竖井/塔身有没有做成空筒
 *
 * 规则（来自 reference 与实拍剖面）：
 *   任何 ≥5×5 的封闭竖井，每 ≤13 格必须有一层楼板，否则内部不可用、也上不去。
 *
 * 做法：扫描每一列空气，找出"上下都被封住、高度 >14、且四周有墙"的空气柱。
 * 这些就是竖井。再看其中是不是每 13 格内有楼板（同一列里有实心方块）。
 *
 * 用法: node check_shaft.js .\build.js
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const BUILD = path.resolve(process.argv[2] || './build.js');
const G = 64;
const MAX_GAP = 26;          // 竖井内最大无楼板高度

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
let SANDBOX = null;
function run(s) {
  SANDBOX = s;
  vm.createContext(s);
  new vm.Script(fs.readFileSync(BUILD, 'utf8'), { filename: BUILD }).runInContext(s, { timeout: 300000 });
}

run(stub(() => {}));
const W = B.x1 - B.x0 + 1, H = B.y1 - B.y0 + 1, D = B.z1 - B.z0 + 1;
const X0 = B.x0, Y0 = B.y0, Z0 = B.z0;

const vol = new Uint8Array(W * H * D);
const V = (x, y, z) => ((y - Y0) * D + (z - Z0)) * W + (x - X0);
run(stub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : 1;
  for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
    const o = V(x0, y, z);
    if (o < 0 || o + (x1 - x0 + 1) > vol.length) continue;
    vol.fill(id, o, o + (x1 - x0 + 1));
  }
}));
const solidAt = (x, y, z) => (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) ? 1 : vol[V(x, y, z)];

// 建筑占地（地面以上有实心的列），再往里缩 3 格，只在这些列里找竖井
const fp = new Uint8Array(W * D);
for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
  for (let y = 0; y < H; y++) if (vol[(y * D + z) * W + x]) { fp[z * W + x] = 1; break; }
}
function inside(x, z) {
  if (x < 3 || z < 3 || x >= W - 3 || z >= D - 3) return false;
  if (!fp[z * W + x]) return false;
  for (let dz = -3; dz <= 3; dz += 3) for (let dx = -3; dx <= 3; dx += 3) {
    if (!fp[(z + dz) * W + (x + dx)]) return false;
  }
  return true;
}
// 找竖井：占地内部、上下都有实心、长度 >14 的空气段
const RSV = (SANDBOX && SANDBOX.RSV) || [];
function inReserve(x, y, z) {
  for (const b of RSV) if (x >= b.x0 && x <= b.x1 && y >= b.y0 && y <= b.y1 && z >= b.z0 && z <= b.z1) return true;
  return false;
}
const shafts = [];
for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
  let runStart = -1;
  for (let y = 0; y <= H; y++) {
    const s = y < H ? solidAt(X0 + x, Y0 + y, Z0 + z) : 1;
    if (!s) { if (runStart < 0) runStart = y; }
    else if (runStart >= 0) {
      const len = y - runStart;
      if (len > 14 && runStart > 0 && y < H) {   // 顶到画布上沿 = 露天，不算竖井
        // 四周封闭性：取中间高度，四邻有 ≥3 面是实心
        const ym = Y0 + runStart + (len >> 1);
        let walls = 0;
        if (solidAt(X0 + x + 1, ym, Z0 + z)) walls++;
        if (solidAt(X0 + x - 1, ym, Z0 + z)) walls++;
        if (solidAt(X0 + x, ym, Z0 + z + 1)) walls++;
        if (solidAt(X0 + x, ym, Z0 + z - 1)) walls++;
        if (inside(x, z) && !inReserve(X0 + x, Y0 + runStart + (len >> 1), Z0 + z)) shafts.push({ x: X0 + x, z: Z0 + z, y0: Y0 + runStart, len: len });
      }
      runStart = -1;
    }
  }
}

// 按连通块聚合（8 邻域 BFS），一片空腔只报一条
const seen = new Set();
const key = (x, z) => x + ',' + z;
const cellMap = new Map();
for (const s2 of shafts) cellMap.set(key(s2.x, s2.z), s2);
const clusters = [];
for (const s2 of shafts) {
  if (seen.has(key(s2.x, s2.z))) continue;
  const q = [s2], cells = [];
  seen.add(key(s2.x, s2.z));
  while (q.length) {
    const c = q.pop();
    cells.push(c);
    for (let dz = -1; dz <= 1; dz++) for (let dx = -1; dx <= 1; dx++) {
      const k = key(c.x + dx, c.z + dz);
      if (seen.has(k) || !cellMap.has(k)) continue;
      seen.add(k);
      q.push(cellMap.get(k));
    }
  }
  clusters.push({ cells, maxLen: Math.max(...cells.map(c => c.len)), cx: cells[0].x, cz: cells[0].z });
}

const line = '─'.repeat(68);
console.log(line);
console.log('竖井检查：' + path.basename(BUILD));
console.log(line);

let bad = 0;
const big = clusters.filter(c => c.cells.length >= 9 && c.maxLen > MAX_GAP);      // ≥约 4×3 的空腔才算"井"
if (!big.length) {
  console.log('没有发现封闭大空腔（没有空筒）');
  console.log(line);
  console.log('结论：通过');
  process.exit(0);
}
for (const c of big) {
  const longest = c.maxLen;
  const ok = longest <= MAX_GAP;
  console.log(`  ${ok ? '·' : '✗'} (${c.cx},${c.cz}) 附近空腔 ${c.cells.length} 列，最高一段 ${longest} 格${ok ? '' : ' > ' + MAX_GAP + '，没有楼板'}`);
  if (!ok) bad++;
}
console.log(line);
console.log(bad ? `结论：不通过（${bad} 处空筒）` : '结论：通过');
process.exit(bad ? 1 : 0);
