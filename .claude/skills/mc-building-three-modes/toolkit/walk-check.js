#!/usr/bin/env node
/**
 * walk-check.js —— 虚拟玩家行走测试
 *
 * 模型（对齐 MC 1.20 的实际手感，不追求完全物理精确）：
 *   · 体型 0.6 × 1.8 → 占 1 格宽、需要脚下 2 格空气
 *   · 可跨 1 格高差（跳/上台阶），可下 1 格；不跨 2 格
 *   · 台阶/下半砖算可站立面；栅栏/墙/玻璃板/铁栏杆算挡路
 *
 * 做法：把整个建筑铺成体素 → 标记每格能不能站 → 从大门 BFS → 看登记过的检查点是否都能走到。
 * 这比"楼梯净空盒"强的地方：它验的是整条路线通不通，而不是某一格空不空。
 *
 * 用法: node walk-check.js .\v4-run.js
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const BUILD = path.resolve(process.argv[2] || './v4-run.js');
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

// ---------- 第 1 遍：范围 ----------
run(stub(() => {}));
const W = B.x1 - B.x0 + 1, H = B.y1 - B.y0 + 1, D = B.z1 - B.z0 + 1;
const X0 = B.x0, Y0 = B.y0, Z0 = B.z0;

// ---------- 第 2 遍：体素 ----------
const ids = new Map([['', 0]]), names = ['air'];
function name2id(n) {
  const k = String(n).replace(/^minecraft:/, '').replace(/\[.*$/, '');
  if (ids.has(k)) return ids.get(k);
  const i = names.length; names.push(k); ids.set(k, i); return i;
}
const vol = new Uint8Array(W * H * D);
const V = (x, y, z) => ((y - Y0) * D + (z - Z0)) * W + (x - X0);
const box = stub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : name2id(b);
  for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
    const o = V(x0, y, z);
    if (o < 0 || o + (x1 - x0 + 1) > vol.length) continue;
    vol.fill(id, o, o + (x1 - x0 + 1));
  }
});
run(box);

const at = (x, y, z) => {
  if (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) return 'out';
  return names[vol[V(x, y, z)]];
};
const isAir = n => n === 'air';
const HALF = /(_slab|stairs|carpet|snow|trapdoor|_bed)/;          // 可站立面在上半格
const BLOCKER = /(fence$|fence_gate|_wall$|_pane$|_bars$|chain|lantern|flower_pot|.*_sign)/; // 挡路但不是整格
const isStandable = n => n !== 'air' && n !== 'out' && !HALF.test(n) || HALF.test(n);
const isPlatform = n => n === 'out' || (!isAir(n) && !BLOCKER.test(n));   // 能踩在上面

// 站立判定：脚下有台面、脚和头两格是空气
function canStand(x, y, z) {
  const feet = at(x, y, z), head = at(x, y + 1, z), under = at(x, y - 1, z);
  if (!isAir(feet) || !isAir(head)) return false;
  if (under === 'out') return false;
  if (isAir(under)) return false;
  if (BLOCKER.test(under)) return false;
  return true;
}

// ---------- BFS ----------
const start = (box.WALK_START || null);
const pts = box.WALK_POINTS || [];
if (!start) { console.log('程序没登记 WALK_START（hall.js 的 grandDoor 会登记）'); process.exit(2); }

const dist = new Int32Array(W * H * D).fill(-1);
const qx = new Int32Array(W * H * D), qy = new Int32Array(W * H * D), qz = new Int32Array(W * H * D);
let qh = 0, qt = 0;
function push(x, y, z, d) {
  const o = V(x, y, z);
  if (dist[o] !== -1) return;
  dist[o] = d;
  qx[qt] = x; qy[qt] = y; qz[qt] = z; qt++;
}
if (!canStand(start.x, start.y, start.z)) {
  console.log(`起点 (${start.x},${start.y},${start.z}) 站不住：脚下 ${at(start.x, start.y - 1, start.z)}，脚 ${at(start.x, start.y, start.z)}，头 ${at(start.x, start.y + 1, start.z)}`);
}
push(start.x, start.y, start.z, 0);
const DIR4 = [[1, 0], [-1, 0], [0, 1], [0, -1]];
while (qh < qt) {
  const x = qx[qh], y = qy[qh], z = qz[qh], d = dist[V(x, y, z)]; qh++;
  for (const [dx, dz] of DIR4) {
    for (const dy of [0, 1, -1]) {           // 平走 / 上 1 格（跳）/ 下 1 格
      const nx = x + dx, ny = y + dy, nz = z + dz;
      if (nx < B.x0 || nx > B.x1 || nz < B.z0 || nz > B.z1) continue;
      if (ny < B.y0 || ny > B.y1) continue;
      if (dist[V(nx, ny, nz)] !== -1) continue;
      if (!canStand(nx, ny, nz)) continue;
      push(nx, ny, nz, d + 1);
    }
  }
}
const reachable = qt;

// ---------- 检查点 ----------
const line = '─'.repeat(68);
console.log(line);
console.log('虚拟玩家行走测试：' + path.basename(BUILD));
console.log(`体素 ${W}×${H}×${D} ｜ 起点 (${start.x},${start.y},${start.z}) ｜ 可达格 ${reachable}`);
console.log(line);

let bad = 0;
for (const p of pts) {
  let hit = -1;
  for (const dy of [0, 1, -1, 2]) {          // 容差：检查点上下 2 格内可站即可
    const o = (p.y + dy >= B.y0 && p.y + dy <= B.y1) ? dist[V(p.x, p.y + dy, p.z)] : -1;
    if (o >= 0) { hit = o; break; }
  }
  if (hit < 0) { bad++; console.log(`  ✗ 到不了「${p.n}」 (${p.x},${p.y},${p.z})`); }
}
console.log(line);
console.log(`检查点 ${pts.length} 个，到不了 ${bad} 个`);
if (bad) { console.log('结论：不通过'); process.exit(1); }
console.log('结论：通过 —— 从大门出发，所有登记检查点都能走到');
