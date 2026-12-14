// make.js —— 把 lib 与你的 build 拼成一份可直接跑的 build.js
// 用法: node make.js [你的构建文件，默认 example-city.js]
const fs = require('fs');
const path = require('path');

const target = process.argv[2] || 'example-city.js';
const parts = ['lib/core.js', 'lib/ring.js', 'lib/hall.js', 'lib/furniture.js', 'lib/rooms.js', 'lib/program.js', 'lib/furniture-meta.js', 'lib/decor.js', 'lib/windowfix.js', target];
const src = parts.map(p => fs.readFileSync(path.join(__dirname, p), 'utf8')).join('\n');
const out = process.argv[3] || 'build.js';
fs.writeFileSync(path.join(__dirname, out), src, 'utf8');
console.log(out + ' 已生成（' + src.split('\n').length + ' 行，源：' + target + '）');
