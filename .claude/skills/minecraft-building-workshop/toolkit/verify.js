#!/usr/bin/env node
/**
 * verify.js —— 一次跑完三关。给 AI 用的：交付前必须自己跑这个，而不是让用户跑。
 *
 * 用法:
 *   node verify.js .\build.js
 * 退出码 0 = 三关全过；非 0 = 有任一关没过，不许交付。
 */
'use strict';
const { spawnSync } = require('child_process');
const path = require('path');
const fs = require('fs');

const target = process.argv[2] || 'build.js';
if (!fs.existsSync(target)) {
  console.error('找不到构建文件：' + target);
  process.exit(2);
}
const node = process.execPath;
const gates = [
  ['harness.js', '第一关 · 坐标 / 方块名 / 工程量 / audit'],
  ['check_voxel.js', '第二关 · 楼梯净空 / 门洞通透 / 房间四壁'],
  ['walk-check.js', '第三关 · 虚拟玩家从大门走到每个登记点'],
  ['check_density.js', '第四关 · 房间密度 / 材质区分 / 照明'],
  ['check_program.js', '第五关 · 功能室齐全 / 尺寸达标'],
  ['check_form.js', '第六关 · 形体粗筛（圆度 / 退台 / 塔身比例）'],
  ['check_shaft.js', '第七关 · 竖井/塔身不许做成空筒'],
  ['check_float.js', '第八关 · 悬空结构检测'],
  ['check_access.js', '第九关 · 门口两侧与梯口通行'],
  ['check_redundant.js', '第十关 · 封闭死空间 / 无用途柱 / 孤立庭院'],
  ['check_detail.js', '第十一关 · 窗玻璃 / 顶露天 / 门框'],
];

const results = [];
for (const [script, title] of gates) {
  console.log('\n' + '═'.repeat(70));
  console.log('▶ ' + title);
  console.log('═'.repeat(70));
  const r = spawnSync(node, [path.join(__dirname, script), target], { stdio: 'inherit' });
  results.push({ title, code: r.status });
}

console.log('\n' + '═'.repeat(70));
console.log('十一关汇总');
console.log('═'.repeat(70));
let fail = 0;
for (const r of results) {
  const ok = r.code === 0;
  if (!ok) fail++;
  console.log((ok ? '  ✓ ' : '  ✗ ') + r.title + '（exit ' + r.code + '）');
}
console.log('═'.repeat(70));
if (fail) {
  console.log('结论：不通过（' + fail + ' 关未过）—— 改程序，不许交付，也不许把验证甩给用户。');
  process.exit(1);
}
console.log('结论：十一关全过，可以交付。');
