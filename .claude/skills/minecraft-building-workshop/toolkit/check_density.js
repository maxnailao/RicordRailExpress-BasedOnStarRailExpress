#!/usr/bin/env node
/**
 * check_density.js —— 第四关：房间"空不空"
 *
 * 对每间登记过的矩形房，检查四件事：
 *   1) 家具体量 ÷ 可用面积 ≥ 1/10
 *   2) 家具件数（按方块簇粗算）≥ 6
 *   3) 地面 / 墙面 / 天花 三种材质互不相同
 *   4) 房间里至少有一个光源
 * 这四项对应 reference/program.md 与 decoration.md 的硬指标。
 *
 * 用法: node check_density.js .\build.js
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
const sandbox = stub((x0, y0, z0, x1, y1, z1, b) => {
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
const LIGHT = /(lantern|sea_lantern|glowstone|shroomlight|froglight|candle|torch|end_rod|beacon|campfire)/;
const DENSITY_MIN = 0.10, COUNT_MIN = 6;

const ROOMS = (sandbox.ROOMS || []).filter(r => !r.poly && !r.ring && r.x1 > r.x0 && r.z1 > r.z0);
const line = '─'.repeat(68);
console.log(line);
console.log('房间密度检查：' + path.basename(BUILD) + '（检查 ' + ROOMS.length + ' 间矩形房）');
console.log(line);
if (!ROOMS.length) {
  console.log('没有登记矩形房（ROOMS 为空）——环形房请用 check_voxel 的 D 项');
  process.exit(0);
}

let bad = 0;
for (const r of ROOMS) {
  const cx = Math.floor((r.x0 + r.x1) / 2), cz = Math.floor((r.z0 + r.z1) / 2);
  const floorB = at(cx, r.y, cz), ceilB = at(cx, r.y + r.h - 1, cz), wallB = at(r.x0, r.y + 3, cz);
  // 实际房间范围 = 声明框向外扩 3 格（声明框常常比真房间小，按框算会被骗过）
  const PAD = 3;
  const ax0 = r.x0 - PAD, ax1 = r.x1 + PAD, az0 = r.z0 - PAD, az1 = r.z1 + PAD;
  let furn = 0, light = 0;
  const seen = new Set([floorB, ceilB, wallB, 'air', 'out']);
  const cols = new Set();
  for (let y = r.y + 1; y <= r.y + r.h - 2; y++)
    for (let z = az0; z <= az1; z++)
      for (let x = ax0; x <= ax1; x++) {
        const n = at(x, y, z);
        if (n === 'air' || n === 'out') { cols.add(x + ',' + z); continue; }
        if (LIGHT.test(n)) light++;
        if (!seen.has(n)) furn++;
      }
  // 面积口径：有空气的 (x,z) 列数（= 可走地面），不是体积
  const area = Math.max(1, cols.size);
  const dens = furn / area;
  const probs = [];
  if (dens < DENSITY_MIN) probs.push(`家具密度 ${dens.toFixed(3)} < ${DENSITY_MIN}`);
  if (furn < COUNT_MIN) probs.push(`家具仅 ${furn} 块 < ${COUNT_MIN}`);
  if (floorB === ceilB || floorB === wallB || ceilB === wallB) probs.push(`地/墙/顶材质未区分（${floorB}/${wallB}/${ceilB}）`);
  if (!light) probs.push('房间里没有光源');
  if (probs.length) { bad++; console.log(`  ✗「${r.n}」${probs.join('；')}`); }
}
console.log(line);
console.log(`房间 ${ROOMS.length} 间，不合格 ${bad} 间`);
if (bad) { console.log('结论：不通过'); process.exit(1); }
console.log('结论：通过');
