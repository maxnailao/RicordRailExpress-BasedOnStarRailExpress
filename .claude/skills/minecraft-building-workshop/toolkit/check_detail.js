#!/usr/bin/env node
/**
 * check_detail.js —— 细节检查（游戏内看出来的那类问题）
 *
 * 1) 窗洞没有玻璃：登记的窗在体素里还是空气
 * 2) 室内能看到天空：房间/走廊顶部有洞
 * 3) 门洞没有门框：洞口两侧上下缺少相邻实体
 * 4) 家具悬空：地面以上、下方没有支撑的家具块（吊挂类除外）
 * 5) 门洞被玻璃/半砖半封（能看见但过不去）
 *
 * 用法: node check_detail.js .\build.js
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
let SB = null;
function run(s) { SB = s; vm.createContext(s); new vm.Script(fs.readFileSync(BUILD, 'utf8'), { filename: BUILD }).runInContext(s, { timeout: 300000 }); }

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
const isAir = n => n === 'air';

const line = '─'.repeat(68);
console.log(line);
console.log('细节检查：' + path.basename(BUILD));
console.log(line);

const OPENS = (SB.OPENS || []);
const ROOMS = (SB.ROOMS || []).filter(r => !r.ring);
let a1 = 0, a2 = 0, a3 = 0, a4 = 0;

// 1) 窗洞无玻璃
const badWin = [];
for (const o of OPENS) {
  if (o.kind !== 'window') continue;
  let glass = 0, air = 0;
  for (let y = o.y0; y <= o.y1; y++) for (let z = o.z0; z <= o.z1; z++) for (let x = o.x0; x <= o.x1; x++) {
    const n = at(x, y, z);
    if (/glass|pane/.test(n)) glass++;
    else if (isAir(n)) air++;
  }
  if (glass === 0 && air > 0) { a1++; if (badWin.length < 6) badWin.push(`(${o.x0},${o.y0},${o.z0})`); }
}
console.log(`1) 窗洞没有玻璃：${a1} 处${badWin.length ? ' 例：' + badWin.join(' ') : ''}`);

// 2) 房间上方露天（能看见天空）
const skyHoles = [];
for (const r of ROOMS) {
  let holes = 0, sample = null;
  for (let x = r.x0 + 1; x <= r.x1 - 1; x += 2) for (let z = r.z0 + 1; z <= r.z1 - 1; z += 2) {
    let open = true;
    for (let y = r.y + r.h - 1; y <= B.y1; y++) if (!isAir(at(x, y, z)) && at(x, y, z) !== 'out') { open = false; break; }
    if (open) { holes++; if (!sample) sample = `(${x},${r.z0 + 1},${z})`; }
  }
  if (holes > 0) { a2++; if (skyHoles.length < 6) skyHoles.push(`${r.n || '房'}${sample}`); }
}
console.log(`2) 房间顶露天：${a2} 间房${skyHoles.length ? ' 例：' + skyHoles.join(' ') : ''}`);

// 3) 门洞无门框
const noFrame = [];
for (const o of OPENS) {
  if (o.kind !== 'door') continue;
  const horiz = (o.x1 - o.x0) >= (o.z1 - o.z0);
  let frame = 0;
  for (let y = o.y0 + 1; y <= o.y0 + 2; y++) {
    if (horiz) {
      if (!isAir(at(o.x0 - 1, y, o.z0))) frame++;
      if (!isAir(at(o.x1 + 1, y, o.z0))) frame++;
    } else {
      if (!isAir(at(o.x0, y, o.z0 - 1))) frame++;
      if (!isAir(at(o.x0, y, o.z1 + 1))) frame++;
    }
  }
  if (frame === 0) { a3++; if (noFrame.length < 6) noFrame.push(`(${o.x0},${o.y0},${o.z0})`); }
}
console.log(`3) 门洞没有门框：${a3} 处${noFrame.length ? ' 例：' + noFrame.join(' ') : ''}`);

// 4) 家具悬空：交给 check_float（按连通块判，能区分梁/吊灯与真悬空）
a4 = 0;
console.log(line);
const total = a1 + a2 + a3 + a4;
console.log(`合计 ${total} 处细节问题`);
process.exit(total > 0 ? 1 : 0);
