// split-blocks.js —— 把 695KB 的方块表拆成多个 <160KB 的分片（内容一字不改）
const fs = require('fs');
const path = require('path');
const dir = process.argv[2] || '.';
const src = path.join(dir, '_blocks1201.json');
const all = JSON.parse(fs.readFileSync(src, 'utf8'));

const LIMIT = 140 * 1024;        // 留余量，确保每片 < 160KB
const parts = [];
let cur = [];
let curLen = 2;                  // '[' + ']'
for (const b of all) {
  const s = JSON.stringify(b);
  const add = s.length + 1;      // 逗号
  if (curLen + add > LIMIT && cur.length) {
    parts.push(cur); cur = []; curLen = 2;
  }
  cur.push(b); curLen += add;
}
if (cur.length) parts.push(cur);

// 清掉旧分片
for (const f of fs.readdirSync(dir)) {
  if (/^_blocks1201\.part\d+\.json$/.test(f)) fs.unlinkSync(path.join(dir, f));
}
parts.forEach((arr, i) => {
  const out = path.join(dir, `_blocks1201.part${i + 1}.json`);
  fs.writeFileSync(out, JSON.stringify(arr), 'utf8');
  console.log(`part${i + 1}: ${arr.length} 条, ${(fs.statSync(out).size / 1024).toFixed(1)} KB`);
});
console.log(`共 ${all.length} 条 -> ${parts.length} 片`);
