#!/usr/bin/env node
/**
 * check_form.js —— 第六关：形体核对（闸门拦不住的那一半）
 *
 * 前五关只保证"能用"：走通、有房、不空、有功能。它们对"像不像参考图"一无所知。
 * 这一关用可计算的形体指标顶一部分：
 *
 *   1) 平面圆度 circleFill = 占地格数 ÷ (π·最远半径²)   圆=1.00 正八边形≈0.85 方形≈0.64
 *   2) 退台级数：从外向内高度剖面上，高度发生 ≥3 格变化的次数
 *   3) 塔身比例：最高处的水平尺寸 ÷ 主体水平尺寸；塔高差 ÷ 主体高度
 *   4) 占地长宽比
 *
 * 目标值可写在 build 同目录的 form-target.json 里覆盖默认值。
 *
 * 用法: node check_form.js .\build.js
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

// 只需要"每个 (x,z) 的最高方块 y"和"y 方向分布"，所以只存高度图
const topY = new Map();
run(stub((x0, y0, z0, x1, y1, z1, b) => {
  if (b == null) return;                      // clear 不减高度图，保守
  for (let z = z0; z <= z1; z++) for (let x = x0; x <= x1; x++) {
    const k = x + ',' + z;
    const cur = topY.get(k);
    if (cur === undefined || y1 > cur) topY.set(k, y1);
  }
}));

let cells = [];
for (const [k, y] of topY) {
  const [x, z] = k.split(',').map(Number);
  if (y > G + 2) cells.push([x, z, y]);   // 只算地面以上的结构，别把广场当地基
}
if (!cells.length) { console.log('没有占地'); process.exit(1); }

let minX = Infinity, maxX = -Infinity, minZ = Infinity, maxZ = -Infinity, maxY = -Infinity;
let sx = 0, sz = 0;
for (const [x, z, y] of cells) {
  if (x < minX) minX = x; if (x > maxX) maxX = x;
  if (z < minZ) minZ = z; if (z > maxZ) maxZ = z;
  if (y > maxY) maxY = y;
  sx += x; sz += z;
}
const cx = sx / cells.length, cz = sz / cells.length;
let maxR = 0;
for (const [x, z] of cells) maxR = Math.max(maxR, Math.hypot(x - cx, z - cz));
const A = cells.length;
const circleFill = A / (Math.PI * maxR * maxR);
const aspect = Math.max(maxX - minX, maxZ - minZ) / Math.max(1, Math.min(maxX - minX, maxZ - minZ));

// OUTLINE_ROUNDNESS：36 个方向上"最远实心格"的半径一致性（看外轮廓，不看填充率）
const cellSet = new Set(cells.map(c => c[0] + ',' + c[1]));
const radii = [];
for (let a = 0; a < 36; a++) {
  const ang = a * Math.PI / 18, cs = Math.cos(ang), sn = Math.sin(ang);
  let last = 0;
  for (let r = 2; r < maxR * 2; r += 0.5) {
    const xx = Math.round(cx + cs * r), zz = Math.round(cz + sn * r);
    if (cellSet.has(xx + ',' + zz)) last = r;
  }
  radii.push(last);
}
const meanR = radii.reduce((a, b) => a + b, 0) / radii.length;
const varR = radii.reduce((a, b) => a + (b - meanR) * (b - meanR), 0) / radii.length;
const outlineRound = meanR > 0 ? 1 - Math.sqrt(varR) / meanR : 0;

// 退台：按半径分 20 环，统计每环平均高度，数"高度跳变 ≥3"的次数
const RINGS = 20, sumH = new Array(RINGS).fill(0), cntR = new Array(RINGS).fill(0);
for (const [x, z, y] of cells) {
  const r = Math.hypot(x - cx, z - cz) / maxR;
  const i = Math.min(RINGS - 1, Math.floor(r * RINGS));
  sumH[i] += y; cntR[i]++;
}
const prof = [];
for (let i = 0; i < RINGS; i++) if (cntR[i]) prof.push(sumH[i] / cntR[i]);
let terraces = 0;
for (let i = 1; i < prof.length; i++) if (Math.abs(prof[i] - prof[i - 1]) >= 3) terraces++;

// 塔身：最高 15% 高度范围内的占地尺寸
const towerCells = cells.filter(c => c[2] > maxY - (maxY - G) * 0.15);
let tMinX = Infinity, tMaxX = -Infinity, tMinZ = Infinity, tMaxZ = -Infinity;
for (const [x, z] of towerCells) {
  if (x < tMinX) tMinX = x; if (x > tMaxX) tMaxX = x;
  if (z < tMinZ) tMinZ = z; if (z > tMaxZ) tMaxZ = z;
}
const tw = Math.max(tMaxX - tMinX, tMaxZ - tMinZ) + 1;
const bw = Math.max(maxX - minX, maxZ - minZ) + 1;
const towerW = tw / bw;

// 目标值
let T = { circleFill: 0.80, terraces: 2, towerWait: 0.18, towerWMax: 0.50 };
const outBase = path.basename(BUILD, '.js');
const tgtCandidates = [path.join(path.dirname(BUILD), outBase + '.form-target.json'), path.join(path.dirname(BUILD), 'form-target.json')];
const tgt = tgtCandidates.find(p => fs.existsSync(p)) || tgtCandidates[1];
const hasTarget = fs.existsSync(tgt);
if (hasTarget) { try { Object.assign(T, JSON.parse(fs.readFileSync(tgt, 'utf8'))); } catch (e) { } }

const line = '─'.repeat(68);
console.log(line);
console.log('形体核对：' + path.basename(BUILD));
console.log(line);
console.log(`形体意图：${T.reason}`);
console.log(`占地 ${A} 格 ｜ 半径 ${maxR.toFixed(1)} ｜ 最高 ${maxY}（高出地面 ${maxY - G}）`);
console.log(`外轮廓圆度 ${outlineRound.toFixed(3)}（目标 ≥ ${T.outline || 0.95}）  ← 看 36 个方向的外缘半径是否一致`);
console.log(`填充率 ${circleFill.toFixed(3)}（参考值，不作判定）`);
console.log(`退台级数 ${terraces}（目标 ≥ ${T.terraces}）`);
console.log(`塔身/主体 宽比 ${towerW.toFixed(2)}（目标 ≤ ${T.towerWMax}） ｜ 占地长宽比 ${aspect.toFixed(2)}`);
console.log(line);

const fails = [];
if (outlineRound < (T.outline || 0.95)) fails.push(`外轮廓不够圆：${outlineRound.toFixed(3)} < ${T.outline || 0.95}`);
if (terraces < T.terraces) fails.push(`没有退台：${terraces} 级 < ${T.terraces}`);
if (towerW > T.towerWMax) fails.push(`塔身太粗：宽比 ${towerW.toFixed(2)} > ${T.towerWMax}`);
const roomCount = ((SANDBOX && SANDBOX.ROOMS) || []).length;
if (roomCount < 5) {
  console.log('（库演示：登记房间 < 5 间，不做形体判定）');
  console.log(line);
  console.log('结论：通过（演示文件）');
  process.exit(0);
}
if (!hasTarget || !T.reason) {
  console.log('  ✗ 没有 form-target.json（或没写 reason）：形体意图未声明，本关不许免检');
  console.log('    修法：在构建文件旁写 form-target.json，声明你要的平面类型与数值，并写清 reason。');
  console.log('    模板见 toolkit/form-target.template.json');
  console.log(line);
  console.log('结论：不通过（形体意图未声明）');
  process.exit(1);
}
for (const f of fails) console.log('  ✗ ' + f);
console.log(line);
if (fails.length) { console.log('结论：不通过（形体与参考类型不符）'); process.exit(1); }
console.log('结论：通过');
