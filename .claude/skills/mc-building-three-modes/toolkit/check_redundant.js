#!/usr/bin/env node
/**
 * check_redundant.js —— 第十关：臃肿 / 多余 / 无用途结构
 *
 * 三类问题：
 *   A【失败】封闭死空间：从大门走不进去、又不临外部空气的实心体量（封死的房间、
 *     被墙包住的夹层）。这是纯浪费，直接判不合格。
 *   B【警告】无用途实心柱：占位 7×7 以内、高 >10、实心率 >0.9 的柱状体。
 *     不是错，但必须能说出它干什么；说不出就该删或开一道门。
 *   C【警告】孤立铺装/庭院：地面铺装面积 ≥25 格，但 8 格内没有任何门洞。
 *     典型案例：四面都做了门前广场，却只在一面开了门。
 *
 * 用法: node check_redundant.js .\build.js
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const BUILD = path.resolve(process.argv[2] || './build.js');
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
let SANDBOX = null;
function run(s) {
  SANDBOX = s;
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
const sb = stub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : name2id(b);
  for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
    const o = V(x0, y, z);
    if (o < 0 || o + (x1 - x0 + 1) > vol.length) continue;
    vol.fill(id, o, o + (x1 - x0 + 1));
  }
});
run(sb);

const at = (x, y, z) => (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) ? 'out' : names[vol[V(x, y, z)]];
const solid = (x, y, z) => { const n = at(x, y, z); return n !== 'air' && n !== 'out'; };

const line = '─'.repeat(68);
console.log(line);
console.log('冗余结构检查：' + path.basename(BUILD));
console.log(line);

const OPENS = (SANDBOX.OPENS || []);

// ---------- A 封闭死空间 ----------
// 1) 从画布边界灌入"外部空气"
const outside = new Uint8Array(vol.length);
{
  const q = [];
  const push = (x, y, z) => {
    if (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) return;
    const o = V(x, y, z);
    if (outside[o] || vol[o]) return;
    outside[o] = 1; q.push([x, y, z]);
  };
  for (let x = B.x0; x <= B.x1; x++) for (let z = B.z0; z <= B.z1; z++) { push(x, B.y0, z); push(x, B.y1, z); }
  for (let y = B.y0; y <= B.y1; y++) for (let z = B.z0; z <= B.z1; z++) { push(B.x0, y, z); push(B.x1, y, z); }
  for (let y = B.y0; y <= B.y1; y++) for (let x = B.x0; x <= B.x1; x++) { push(x, y, B.z0); push(x, y, B.z1); }
  while (q.length) {
    const [x, y, z] = q.pop();
    push(x + 1, y, z); push(x - 1, y, z); push(x, y + 1, z); push(x, y - 1, z); push(x, y, z + 1); push(x, y, z - 1);
  }
}

// 2) 外部空气相邻的实心 = 外壳（屋顶/外墙面），不算死结构
const shell = new Uint8Array(vol.length);
for (let y = 0; y < H; y++) for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
  const o = (y * D + z) * W + x;
  if (!vol[o]) continue;
  for (const [dx, dy, dz] of [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]]) {
    const nx = x + dx, ny = y + dy, nz = z + dz;
    if (nx < 0 || nx >= W || ny < 0 || ny >= H || nz < 0 || nz >= D) { shell[o] = 1; break; }
    if (outside[(ny * D + nz) * W + nx]) { shell[o] = 1; break; }
  }
}

// 3) 剩下的实心且不在外壳 = 内部实体。它们是不是"死"的，看是否与可达空间相邻。
//    可达空间近似：与门洞连通、且不与外壳重叠的空气（用门洞位置做种子）
const reach = new Uint8Array(vol.length);
{
  const q = [];
  for (const o of OPENS) {
    const cx = Math.round((o.x0 + o.x1) / 2), cz = Math.round((o.z0 + o.z1) / 2), cy = o.y0 + 1;
    for (let dy = 0; dy <= 1; dy++) {
      const x = cx, y = cy + dy, z = cz;
      const oo = V(x, y, z);
      if (oo >= 0 && oo < vol.length && !vol[oo] && !reach[oo]) { reach[oo] = 1; q.push([x, y, z]); }
    }
  }
  const push = (x, y, z) => {
    if (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) return;
    const o = V(x, y, z);
    if (reach[o] || vol[o]) return;
    reach[o] = 1; q.push([x, y, z]);
  };
  while (q.length) {
    const [x, y, z] = q.pop();
    push(x + 1, y, z); push(x - 1, y, z); push(x, y + 1, z); push(x, y - 1, z); push(x, y, z + 1); push(x, y, z - 1);
  }
}
const live = new Uint8Array(vol.length);
for (let y = 0; y < H; y++) for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
  const o = (y * D + z) * W + x;
  if (!reach[o]) continue;
  live[o] = 1;
  for (const [dx, dy, dz] of [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]]) {
    const nx = x + dx, ny = y + dy, nz = z + dz;
    if (nx < 0 || nx >= W || ny < 0 || ny >= H || nz < 0 || nz >= D) continue;
    live[(ny * D + nz) * W + nx] = 1;
  }
}

// 4) 死实体 = 实心 且 非外壳 且 非 live，聚成块
const seen = new Uint8Array(vol.length);
const deadClusters = [];
for (let y = 0; y < H; y++) for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
  const o = (y * D + z) * W + x;
  if (!vol[o] || shell[o] || live[o] || seen[o]) continue;
  if (Y0 + y <= G + 1) continue;                    // 地下/地面层不算
  const st = [[x, y, z]]; seen[o] = 1;
  let n = 0, minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9, minZ = 1e9, maxZ = -1e9;
  while (st.length) {
    const [cx, cy, cz] = st.pop(); n++;
    if (cx < minX) minX = cx; if (cx > maxX) maxX = cx;
    if (cy < minY) minY = cy; if (cy > maxY) maxY = cy;
    if (cz < minZ) minZ = cz; if (cz > maxZ) maxZ = cz;
    for (const [dx, dy, dz] of [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]]) {
      const nx = cx + dx, ny = cy + dy, nz = cz + dz;
      if (nx < 0 || nx >= W || ny < 0 || ny >= H || nz < 0 || nz >= D) continue;
      const no = (ny * D + nz) * W + nx;
      if (!vol[no] || shell[no] || live[no] || seen[no]) continue;
      seen[no] = 1; st.push([nx, ny, nz]);
    }
  }
  if (n >= 40) deadClusters.push({ n, x: X0 + Math.round((minX + maxX) / 2), z: Z0 + Math.round((minZ + maxZ) / 2), y0: Y0 + minY, y1: Y0 + maxY });
}
deadClusters.sort((a, b) => b.n - a.n);

let fails = 0;
if (deadClusters.length) {
  fails += deadClusters.length;
  for (const d of deadClusters.slice(0, 8)) {
    console.log(`  ✗ 封闭死空间 (${d.x},${d.y0}~${d.y1},${d.z}) ${d.n} 格——走不到、也不是外壳`);
  }
} else {
  console.log('  ✓ 没有封闭死空间');
}

// ---------- B 无用途实心柱 ----------
const pillars = [];
{
  // 按 (x,z) 统计实心高度与实心率，取高度 >10、足迹小、实心率高的
  const colH = new Int16Array(W * D), colSolid = new Int16Array(W * D);
  for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
    let top = -1, s = 0;
    for (let y = 0; y < H; y++) { const o = (y * D + z) * W + x; if (vol[o]) { top = y; s++; } }
    colH[z * W + x] = top; colSolid[z * W + x] = s;
  }
  const vis = new Uint8Array(W * D);
  for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
    const i = z * W + x;
    if (vis[i] || colH[i] < 10) continue;
    const st = [[x, z]]; vis[i] = 1;
    let minX = x, maxX = x, minZ = z, maxZ = z, cells = 0, sumSolid = 0, maxH = 0;
    while (st.length) {
      const [cx, cz] = st.pop(); cells++;
      const ci = cz * W + cx;
      sumSolid += colSolid[ci]; if (colH[ci] > maxH) maxH = colH[ci];
      if (cx < minX) minX = cx; if (cx > maxX) maxX = cx;
      if (cz < minZ) minZ = cz; if (cz > maxZ) maxZ = cz;
      for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
        const nx = cx + dx, nz = cz + dz;
        if (nx < 0 || nx >= W || nz < 0 || nz >= D) continue;
        const ni = nz * W + nx;
        if (vis[ni] || colH[ni] < 10) continue;
        vis[ni] = 1; st.push([nx, nz]);
      }
    }
    const fw = maxX - minX + 1, fd = maxZ - minZ + 1;
    const ratio = sumSolid / (cells * (maxH + 1));
    if (fw <= 9 && fd <= 9 && maxH > 12 && ratio > 0.85) {
      pillars.push({ x: X0 + Math.round((minX + maxX) / 2), z: Z0 + Math.round((minZ + maxZ) / 2), h: maxH + 1, fw, fd, ratio });
    }
  }
}
let warns = 0;
if (pillars.length) {
  warns += pillars.length;
  for (const p of pillars.slice(0, 8)) {
    console.log(`  ! 实心柱 (${p.x},${p.z}) ${p.fw}×${p.fd} 高 ${p.h}，实心率 ${(p.ratio * 100).toFixed(0)}% —— 得能说出用途，否则开门或删掉`);
  }
}

// ---------- C 孤立庭院/铺装 ----------
const DOOR = OPENS.filter(o => o.kind === 'door' || !o.kind);
let orphan = 0;
if (DOOR.length) {
  const pave = /(smooth_stone|polished_andesite|stone_bricks|smooth_quartz|cobble|gravel)/;
  const vis2 = new Uint8Array(W * D);
  for (let z = 0; z < D; z++) for (let x = 0; x < W; x++) {
    const i = z * W + x;
    const n = at(X0 + x, G, Z0 + z);
    if (vis2[i] || !pave.test(n)) continue;
    const st = [[x, z]]; vis2[i] = 1;
    let cells = 0, nearDoor = false, cx = X0 + x, cz = Z0 + z;
    while (st.length) {
      const [px, pz] = st.pop(); cells++;
      const wx = X0 + px, wz = Z0 + pz;
      if (!nearDoor) for (const o of DOOR) {
        if (wx >= o.x0 - 8 && wx <= o.x1 + 8 && wz >= o.z0 - 8 && wz <= o.z1 + 8) { nearDoor = true; break; }
      }
      for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
        const nx = px + dx, nz = pz + dz;
        if (nx < 0 || nx >= W || nz < 0 || nz >= D) continue;
        const ni = nz * W + nx;
        if (vis2[ni] || !pave.test(at(X0 + nx, G, Z0 + nz))) continue;
        vis2[ni] = 1; st.push([nx, nz]);
      }
    }
    if (cells >= 25 && !nearDoor) { orphan++; warns++; console.log(`  ! 孤立铺装/庭院 中心约 (${cx},${G},${cz})，${cells} 格，8 格内没有门`); }
  }
}

console.log(line);
console.log(`封闭死空间 ${deadClusters.length} 处 ｜ 实心柱 ${pillars.length} 根 ｜ 孤立铺装 ${orphan} 处`);
if (fails) { console.log('结论：不通过（有封闭死空间）'); process.exit(1); }
if (warns) { console.log('结论：通过（但有 ' + warns + ' 处需要说明用途的冗余）'); process.exit(0); }
console.log('结论：通过');
