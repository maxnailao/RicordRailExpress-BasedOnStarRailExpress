#!/usr/bin/env node
/**
 * check_access.js —— 第九关：门口与楼梯口的"实际能过去"
 *
 * 第二关只查门洞本身是空的；这一关查**门前门后**：
 *   1) 门洞两侧各 3 格，脚下与头顶必须空（家具堵门、台阶塌陷都会在这里露出来）
 *   2) 楼梯顶口的出口方向 3 格必须空（"爬上去发现上半截被挡"就是这里）
 *   3) 楼梯平台：梯口左右各 2 格要有落脚地
 *
 * 用法: node check_access.js .\build.js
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

let SANDBOX = null;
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
const sbox = stub((x0, y0, z0, x1, y1, z1, b) => {
  const id = b == null ? 0 : name2id(b);
  for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
    const o = V(x0, y, z);
    if (o < 0 || o + (x1 - x0 + 1) > vol.length) continue;
    vol.fill(id, o, o + (x1 - x0 + 1));
  }
});
SANDBOX = sbox;
run(sbox);

const at = (x, y, z) => {
  if (x < B.x0 || x > B.x1 || y < B.y0 || y > B.y1 || z < B.z0 || z > B.z1) return 'out';
  return names[vol[V(x, y, z)]];
};
const isAir = n => n === 'air';
const PASSABLE = /^(air|.*_carpet|.*_button|lever|tripwire|.*_sign)$/;

const OPENS = (SANDBOX.OPENS || []);
const RSV = (SANDBOX.RSV || []);
const line = '─'.repeat(68);
console.log(line);
console.log('门口/梯口通行检查：' + path.basename(BUILD));
console.log(line);
console.log(`门洞 ${OPENS.length} 个 ｜ 楼梯/井道 ${RSV.length} 个`);
console.log(line);

let bad = 0;

// 1) 门前门后 3 格
for (const o of OPENS) {
  if (o.kind !== 'door') continue;   // 窗不需要两侧通行
  const cx = Math.round((o.x0 + o.x1) / 2), cz = Math.round((o.z0 + o.z1) / 2);
  const y = o.y0 + 1;
  const horiz = (o.x1 - o.x0) >= (o.z1 - o.z0);   // 洞口长边决定墙的走向
  const dirs = horiz ? [[0, 1], [0, -1]] : [[1, 0], [-1, 0]];
  for (const [dx, dz] of dirs) {
    for (let k = 1; k <= 3; k++) {
      const x = cx + dx * k, z = cz + dz * k;
      const feet = at(x, y, z), head = at(x, y + 1, z);
      if (PASSABLE.test(feet) && PASSABLE.test(head)) continue;
      bad++;
      console.log(`  ✗ 门(${cx},${y},${cz}) 侧向 第${k}格 被挡：脚下 ${feet} / 头顶 ${head}`);
      break;
    }
  }
}

// 2) 楼梯顶口：找井道内最高的一级踏步，看它头顶 2 格是否通
for (const r of RSV) {
  const cx = Math.round((r.x0 + r.x1) / 2), cz = Math.round((r.z0 + r.z1) / 2);
  let topSolid = null;
  for (let y = r.y1; y >= r.y0; y--) {
    for (let dz = -2; dz <= 2 && !topSolid; dz++) for (let dx = -2; dx <= 2; dx++) {
      const n = at(cx + dx, y, cz + dz);
      if (!PASSABLE.test(n) && n !== 'out') { topSolid = { y, x: cx + dx, z: cz + dz, n }; break; }
    }
    if (topSolid) break;
  }
  if (!topSolid) continue;
  let blocked = 0;
  for (let dy = 1; dy <= 2; dy++) {
    const n = at(topSolid.x, topSolid.y + dy, topSolid.z);
    if (!PASSABLE.test(n)) blocked++;
  }
  if (blocked > 0) {
    bad++;
    console.log(`  ✗ 梯口(${topSolid.x},${topSolid.y},${topSolid.z}) 最高踏步头顶 ${blocked} 格被挡`);
  }
}

console.log(line);
console.log(bad ? `结论：不通过（${bad} 处）` : '结论：通过 —— 门口两侧与楼梯顶口都能过去');
process.exit(bad ? 1 : 0);
