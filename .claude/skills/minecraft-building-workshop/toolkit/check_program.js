#!/usr/bin/env node
/**
 * check_program.js —— 第五关：功能室齐不齐、尺寸够不够
 *
 * 依赖构建程序里的声明：
 *   programType('castle')                     // 声明建筑类型
 *   declareRoom('宴会厅', 'banquet', {x0,z0,x1,z1,y})  // 每间房声明房型与范围
 *
 * 检查：
 *   1) 该建筑类型的"必需功能室"是否齐全（缺一个就算不合格）
 *   2) 每间房的尺寸是否达到该房型的下限（防止小格子冒充大厅）
 *
 * 这一关把"有没有功能区分"从主观印象变成机械判定。
 *
 * 用法: node check_program.js .\build.js
 */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const BUILD = path.resolve(process.argv[2] || './build.js');
const G = 64;
const norm = (a, b) => a < b ? [a, b] : [b, a];

const sandbox = {
  G, Math,
  console: { log() {}, warn() {}, error() {} },
  fill(x0, y0, z0, x1, y1, z1) { },
  set() { }, clear() { },
  mirrorBlock() { }, rotateBlock() { }, title() { }, note() { }, inspectPath() {}, inspectBuilding() {},
};
sandbox.globalThis = sandbox;

try {
  vm.createContext(sandbox);
  new vm.Script(fs.readFileSync(BUILD, 'utf8'), { filename: BUILD }).runInContext(sandbox, { timeout: 300000 });
} catch (e) {
  console.log('程序运行失败：' + e.message);
  process.exit(1);
}

const line = '─'.repeat(68);
console.log(line);
console.log('功能室检查：' + path.basename(BUILD));
console.log(line);

const regRoomsPre = (sandbox.ROOMS || []).filter(r => !r.ring).length;
if (typeof sandbox.auditProgram !== 'function') {
  if (regRoomsPre > 0) {
    console.log(`  ✗ 建了 ${regRoomsPre} 间房，但没引入 lib/program.js、也没有任何功能声明`);
    console.log('    修复：在程序里加 programType(\'castle\')，每间房 declareRoom(名字, 房型, 范围)');
    console.log(line);
    console.log('结论：不通过（没有功能分区）');
    process.exit(1);
  }
  console.log('没有登记任何房间，也没有功能声明——跳过本关');
  process.exit(0);
}

const rep = sandbox.auditProgram();
const PROG = sandbox.PROGRAM || { rooms: [] };
console.log(`建筑类型：${rep.type || '(未声明)'} ｜ 已声明房间 ${PROG.rooms.length} 间`);
const kinds = Object.keys(rep.counts).sort();
if (kinds.length) {
  console.log('房型统计：' + kinds.map(k => k + '×' + rep.counts[k]).join('  '));
}
console.log(line);

let bad = 0;
// 有房间却没声明房型 = 没有功能分区，同样不合格（防止"跳过本关"成为漏洞）
const regRooms = (sandbox.ROOMS || []).filter(r => !r.ring).length;
if (!PROG.rooms.length) {
  if (regRooms > 0) {
    console.log(`  ✗ 用了 room() 建了 ${regRooms} 间房，却一间都没 declareRoom() —— 无法判定功能分区`);
  } else {
    console.log('  ✗ 一间房都没声明：没有功能分区，视为不合格');
  }
  bad++;
}
if (rep.planned) {
  const pl = (sandbox.PROGRAM || {}).plan || {};
  console.log('推导语境：' + [pl.climate, pl.culture, pl.users, pl.scale].filter(Boolean).join(' / '));
  for (const nd of (pl.needs || [])) console.log('  需求 ' + nd.kind + '×' + nd.count + ' —— ' + nd.why);
  console.log(line);
} else if (rep.fallback) {
  console.log('  ! 没有 plan()：退回固定清单判定（不算错，但没走语境→需求→布局的推导）');
}
for (const m of rep.missing) { console.log('  ✗ 缺功能室：' + m); bad++; }
for (const u of (rep.unplanned || [])) { console.log('  ✗ 无理由房间：' + u); bad++; }
for (const u of rep.undersized) { console.log('  ✗ 尺寸不足：' + u); bad++; }

console.log(line);
console.log(bad ? `结论：不通过（${bad} 项）` : '结论：通过 —— 功能室齐全、尺寸达标');
process.exit(bad ? 1 : 0);
