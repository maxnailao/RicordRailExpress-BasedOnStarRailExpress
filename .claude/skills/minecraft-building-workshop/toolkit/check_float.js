#!/usr/bin/env node
/**
 * check_float.js —— 第八关：悬空检测（区分"合理悬挂"和"手滑飘在半空"）
 *
 * 判据：把所有实心方块按 6 邻接连通成块。**只要这一块连不到地面**，就是悬空。
 *   · 合理悬挂（吊灯/锁链/末地烛/吊牌/旗帜）在游戏里必须有东西连着才能存在，
 *     所以它们本来就和天花板/墙连成一块 → 天然算"有连接"，不会被误杀。
 *   · 真正飘在半空的是**整块孤立**的结构（比如挑台没接墙、屋顶悬挑断了）。
 *
 * 输出：每个孤立块的体积、包围盒、包含的方块种类，方便判断是"合理的独立雕塑"
 *       还是"手滑产生的浮空"。
 *
 * 用法: node check_float.js .\build.js
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const BUILD = path.resolve(process.argv[2] || './build.js');
const G = 64;

// 允许"只靠一个面连接"的装饰件：它们本身细长，视觉上像悬空，但必须有附着
const HANG_OK = /(lantern|chain|end_rod|_sign|banner|vine|torch|candle|bell|_button|lever|tripwire|flower_pot|_carpet|_slab|_stairs|ladder|_bed)/;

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

// 连通块（6 邻接）
const seen = new Uint8Array(vol.length);
const comps = [];
const N6 = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]];
for (let y = 0; y < H; y++) for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
  const o = (y * D + z) * W + x;
  if (!vol[o] || seen[o]) continue;
  const stack = [[x, y, z]];
  seen[o] = 1;
  let size = 0, touchGround = false, minY = 1e9, maxY = -1e9;
  const kinds = new Map();
  const minX = { v: 1e9 }, maxX = { v: -1e9 }, minZ = { v: 1e9 }, maxZ = { v: -1e9 };
  while (stack.length) {
    const [cx, cy, cz] = stack.pop();
    size++;
    const n = names[vol[(cy * D + cz) * W + cx]];
    kinds.set(n, (kinds.get(n) || 0) + 1);
    if (cy <= 1 || (Y0 + cy) <= G) touchGround = true;      // 连到地面（含基岩层）
    if (cy < minY) minY = cy; if (cy > maxY) maxY = cy;
    if (cx < minX.v) minX.v = cx; if (cx > maxX.v) maxX.v = cx;
    if (cz < minZ.v) minZ.v = cz; if (cz > maxZ.v) maxZ.v = cz;
    for (const [dx, dy, dz] of N6) {
      const nx = cx + dx, ny = cy + dy, nz = cz + dz;
      if (nx < 0 || nx >= W || ny < 0 || ny >= H || nz < 0 || nz >= D) continue;
      const no = (ny * D + nz) * W + nx;
      if (!vol[no] || seen[no]) continue;
      seen[no] = 1;
      stack.push([nx, ny, nz]);
    }
  }
  comps.push({ size, touchGround, minY, maxY, minX: minX.v, maxX: maxX.v, minZ: minZ.v, maxZ: maxZ.v, kinds });
}

const floating = comps.filter(c => !c.touchGround);
const line = '─'.repeat(68);
console.log(line);
console.log('悬空检查：' + path.basename(BUILD));
console.log(line);
console.log(`实心连通块 ${comps.length} 个，其中**连不到地面**的 ${floating.length} 个`);
console.log(line);

let bad = 0;
// 按体积排序，大的先报
floating.sort((a, b) => b.size - a.size);
for (const c of floating) {
  const ks = [...c.kinds.entries()].sort((a, b) => b[1] - a[1]).slice(0, 4).map(([k, v]) => k + '×' + v).join(', ');
  const hangOnly = [...c.kinds.keys()].every(k => HANG_OK.test(k));
  const x = X0 + Math.round((c.minX + c.maxX) / 2), z = Z0 + Math.round((c.minZ + c.maxZ) / 2);
  const y1 = Y0 + c.minY, y2 = Y0 + c.maxY;
  if (hangOnly) {
    console.log(`  · (${x},${y1}~${y2},${z}) ${c.size} 格 —— 全是悬挂类（${ks}），视为合理`);
  } else {
    bad++;
    console.log(`  ✗ (${x},${y1}~${y2},${z}) ${c.size} 格悬空 —— ${ks}`);
  }
}
console.log(line);
if (bad) {
  console.log(`结论：不通过（${bad} 处真正悬空）`);
  console.log('判据：合理悬挂件在游戏里必须依附结构，所以它们本来就与地面连通；');
  console.log('      连不到地面的整块，才是手滑或者挑台没接墙。');
  process.exit(1);
}
console.log('结论：通过（没有孤立悬空结构）');
