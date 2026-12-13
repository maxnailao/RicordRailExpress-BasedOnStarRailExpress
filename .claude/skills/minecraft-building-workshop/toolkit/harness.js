#!/usr/bin/env node
/**
 * harness.js —— 离线台架：把 build.js 放进一个假的施工沙箱跑一遍。
 *
 * 它不生成世界文件，只做四件事：
 *   1. 边界校验：任何方块写到 x/z ±2048 之外、y 低于 -64 之外，立刻记越界（坐标算错的第一信号）
 *   2. 工程量统计：总方块数、种类数、bbox、fill/set/clear 调用次数
 *   3. 方块名校验：拿 1.20.1 权威方块表核对（catch "minecraft:concrete" 这类不存在的名字）
 *   4. 跑一遍 audit()，把 FAIL / 不通 原样打出来
 *
 * 用法:
 *   node harness.js ./build.js
 *   node harness.js ./build.js --out 运行报告.json
 *
 * G 故意设成 64（不是 -60），这样能顺带抓出"把地面高度写死"的程序。
 */
'use strict';
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const BUILD = path.resolve(process.argv[2] || './build.js');
const outIdx = process.argv.indexOf('--out');
const OUT = outIdx > 0 ? path.resolve(process.argv[outIdx + 1]) : null;

const G = 64;
const LIM = { x: 2048, z: 2048, yMin: -64, yMax: 512 };
const MAX_ONE_FILL = 4_000_000;   // 单次 fill 超过这个体积基本是坐标写错了
const MAX_CALLS = 4_000_000;

// 方块表：优先读分片（_blocks1201.partN.json，每片 <160KB），否则读单文件
const BLOCK_PARTS = (() => {
  try {
    return fs.readdirSync(__dirname)
      .filter(f => /^_blocks1201\.part\d+\.json$/.test(f))
      .sort((a, b) => (+a.match(/\d+/)[0]) - (+b.match(/\d+/)[0]))
      .map(f => path.join(__dirname, f));
  } catch (e) { return []; }
})();
const BLOCK_TABLE = [path.join(__dirname, '_blocks1201.json'), path.join(__dirname, '..', '..', '06-产品库', '07-钟盘彩虹城塞', '_blocks1201.json')].find(p => fs.existsSync(p)) || '';

// ---------- 方块表 ----------
let PALETTE = null;
try {
  let raw = [];
  if (BLOCK_PARTS.length) {
    for (const p of BLOCK_PARTS) { const a = JSON.parse(fs.readFileSync(p, 'utf8')); for (const b of a) raw.push(b); }
  } else {
    raw = JSON.parse(fs.readFileSync(BLOCK_TABLE, 'utf8'));
  }
  PALETTE = Object.create(null);
  for (const b of raw) PALETTE[b.name] = b.states || [];
} catch (e) {
  console.warn('[harness] 读不到方块表，跳过方块名校验：' + e.message);
}

const badBlocks = new Map();   // name -> 首次出现的原文
const badStates = new Map();

function checkBlock(rawname, where) {
  if (!PALETTE || typeof rawname !== 'string') return;
  const m = rawname.match(/^([a-z0-9_]+)(?:\[(.*)\])?$/);
  if (!m) { noteBad(badBlocks, rawname, '格式不对（应为 name[prop=val,...]）'); return; }
  const name = m[1].replace(/^minecraft:/, '');
  if (!PALETTE[name]) { noteBad(badBlocks, rawname, '1.20.1 没有这个方块'); return; }
  if (!m[2]) return;
  const defs = PALETTE[name];
  for (const kv of m[2].split(',')) {
    const [k, v] = kv.split('=');
    const def = defs.find(d => d.name === k);
    if (!def) { noteBad(badStates, rawname, '没有属性 ' + k); continue; }
    if (Array.isArray(def.values) && !def.values.includes(v) && !(def.type === 'bool' && (v === 'true' || v === 'false'))) {
      noteBad(badStates, rawname, '属性 ' + k + ' 不接受 ' + v);
    }
  }
}
function noteBad(map, raw, why) {
  if (!map.has(raw)) map.set(raw, why);
}

// ---------- 沙箱 ----------
const counts = Object.create(null);
let total = 0, calls = 0;
const bbox = { x0: Infinity, y0: Infinity, z0: Infinity, x1: -Infinity, y1: -Infinity, z1: -Infinity };
const oob = [];
const notes = [];
const titles = [];
const callStats = { fill: 0, set: 0, clear: 0 };
const bigFills = [];

function touch(x0, y0, z0, x1, y1, z1) {
  if (x0 < bbox.x0) bbox.x0 = x0;
  if (y0 < bbox.y0) bbox.y0 = y0;
  if (z0 < bbox.z0) bbox.z0 = z0;
  if (x1 > bbox.x1) bbox.x1 = x1;
  if (y1 > bbox.y1) bbox.y1 = y1;
  if (z1 > bbox.z1) bbox.z1 = z1;
}

function bad(x, y, z) {
  if (x < -LIM.x || x > LIM.x || z < -LIM.z || z > LIM.z || y < LIM.yMin || y > LIM.yMax) {
    if (oob.length < 12) oob.push(`(${x},${y},${z})`);
    return true;
  }
  return false;
}

function addBlock(name, n) {
  if (typeof name !== 'string') { name = String(name); }
  counts[name] = (counts[name] || 0) + n;
  total += n;
}

function norm(a, b) { return a < b ? [a, b] : [b, a]; }

const sandbox = {
  G,
  console: { log: () => {}, warn: () => {}, error: () => {} },
  Math,
  fill(x0, y0, z0, x1, y1, z1, block) {
    calls++; callStats.fill++;
    if (calls > MAX_CALLS) throw new Error('fill 调用超过 ' + MAX_CALLS + ' 次，程序失控');
    [x0, x1] = norm(x0 | 0, x1 | 0); [y0, y1] = norm(y0 | 0, y1 | 0); [z0, z1] = norm(z0 | 0, z1 | 0);
    if (bad(x0, y0, z0) || bad(x1, y1, z1)) return;
    const vol = (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1);
    if (vol > MAX_ONE_FILL) bigFills.push({ at: `(${x0},${y0},${z0})-(${x1},${y1},${z1})`, vol });
    addBlock(block, vol);
    checkBlock(block);
    touch(x0, y0, z0, x1, y1, z1);
  },
  set(x, y, z, block) {
    calls++; callStats.set++;
    x |= 0; y |= 0; z |= 0;
    if (bad(x, y, z)) return;
    addBlock(block, 1); checkBlock(block); touch(x, y, z, x, y, z);
  },
  clear(x0, y0, z0, x1, y1, z1) {
    calls++; callStats.clear++;
    [x0, x1] = norm(x0 | 0, x1 | 0); [y0, y1] = norm(y0 | 0, y1 | 0); [z0, z1] = norm(z0 | 0, z1 | 0);
    // 清空不算方量，但要保证坐标合法
    if (bad(x0, y0, z0) || bad(x1, y1, z1)) return;
    touch(x0, y0, z0, x1, y1, z1);
  },
  mirrorBlock(block) { checkBlock(block); },
  rotateBlock(block) { checkBlock(block); },
  title(t) { titles.push(String(t)); },
  note(t) { notes.push(String(t)); },
  inspectPath() {}, inspectBuilding() {},
};
sandbox.globalThis = sandbox;
sandbox.window = sandbox;

// ---------- 跑 ----------
const t0 = Date.now();
let fatal = null;
try {
  const code = fs.readFileSync(BUILD, 'utf8');
  vm.createContext(sandbox);
  new vm.Script(code, { filename: BUILD }).runInContext(sandbox, { timeout: 180000 });
} catch (e) {
  fatal = e;
}
const ms = Date.now() - t0;

// ---------- audit ----------
let auditText = '(无 audit()：本程序没贴套件，或没调用)';
let auditFails = null, auditDead = null;
try {
  if (typeof sandbox.audit === 'function') {
    auditText = String(sandbox.audit());
    if (sandbox.BX && Array.isArray(sandbox.BX.fail) && sandbox.BX.fail.length) {
      auditFails = sandbox.BX.fail.slice(0, 12);
    }
  }
} catch (e) { auditText = '(audit 抛错: ' + e.message + ')'; }

// ---------- 报告 ----------
const names = Object.keys(counts).filter(k => k && k !== 'air' && k !== 'minecraft:air');
const kinds = names.length;
const sorted = names.map(k => [k, counts[k]]).sort((a, b) => b[1] - a[1]);
const size = bbox.x1 < bbox.x0 ? null : { X: bbox.x1 - bbox.x0 + 1, Y: bbox.y1 - bbox.y0 + 1, Z: bbox.z1 - bbox.z0 + 1 };

const warns = [];
// G 在台架里是 64；如果有方块落在远低于地面的地方，多半是把某个世界的高度写死了
if (size && bbox.y0 < G - 24) {
  warns.push(`最低点 y=${bbox.y0}，比地面 G=${G} 低 ${G - bbox.y0} 格——可能把地面高度写死了（地下室一般只到 G-6）`);
}
if (size && bbox.y0 > G + 2) warns.push(`最低点 y=${bbox.y0} 高于 G=${G}，可能整栋悬空`);
if (total === 0) warns.push('一个方块都没落');

const report = {
  build: path.relative(process.cwd(), BUILD),
  ok: !fatal && oob.length === 0 && badBlocks.size === 0 &&
      !auditFails && !/\[AUDIT\] 不通|\(audit 抛错/.test(auditText),
  elapsedMs: ms,
  size, G,
  totalBlocks: total,
  blockKinds: kinds,
  calls: { ...callStats, total: calls },
  bbox,
  title: titles[0] || null,
  audit: auditText,
  outOfBounds: oob,
  badBlocks: [...badBlocks].slice(0, 20).map(([k, v]) => ({ block: k, why: v })),
  badStates: [...badStates].slice(0, 20).map(([k, v]) => ({ block: k, why: v })),
  oversizedFills: bigFills.slice(0, 5),
  warnings: warns,
  topBlocks: sorted.slice(0, 20),
  fatal: fatal ? { message: fatal.message, stack: (fatal.stack || '').split('\n').slice(0, 6) } : null,
  notesCount: notes.length,
};

const line = '─'.repeat(64);
console.log(line);
console.log('build.js 台架报告');
console.log(line);
console.log('标题      ' + (report.title || '(没调 title())'));
console.log('尺寸      ' + (size ? `X ${size.X} × Y ${size.Y} × Z ${size.Z}` : '(空)'));
console.log('方块总数  ' + total.toLocaleString());
console.log('方块种类  ' + kinds);
console.log('调用次数  fill ' + callStats.fill + ' / set ' + callStats.set + ' / clear ' + callStats.clear);
console.log('耗时      ' + (ms / 1000).toFixed(1) + 's');
console.log(line);
console.log(auditText);
console.log(line);
if (oob.length) console.log('✗ 越界 ' + oob.length + ' 处：' + oob.join(' '));
else console.log('✓ 越界 0 处');
if (badBlocks.size) console.log('✗ 不存在的方块 ' + badBlocks.size + ' 种：' + [...badBlocks.keys()].slice(0, 8).join(', '));
else if (PALETTE) console.log('✓ 方块名全部合法');
if (badStates.size) console.log('✗ 方块属性错 ' + badStates.size + ' 种：' + [...badStates].slice(0, 5).map(([k, v]) => k + '(' + v + ')').join(', '));
if (bigFills.length) console.log('! 巨型 fill ' + bigFills.length + ' 次（坐标可能写反）：' + bigFills[0].at + ' vol=' + bigFills[0].vol);
for (const w of warns) console.log('! ' + w);
if (fatal) console.log('✗ 运行异常：' + fatal.message);
console.log(line);
if (report.ok) console.log('结论：通过');
else console.log('结论：不通过');

if (OUT) {
  fs.writeFileSync(OUT, JSON.stringify(report, null, 2), 'utf8');
  console.log('报告已写入 ' + OUT);
}
process.exit(report.ok ? 0 : 1);
