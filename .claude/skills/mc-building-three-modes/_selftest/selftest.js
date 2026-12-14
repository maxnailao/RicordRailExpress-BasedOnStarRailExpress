// 自测：把 audit-kit.md 里那段 JS 抽出来，跑 4 个场景。
// 目的不是测出漂亮结果，而是证明「发布出去的那段代码」语法能过、判定不反。
const fs = require('fs');
const path = require('path');

const md = fs.readFileSync(path.join(__dirname, '..', 'audit-kit.md'), 'utf8');
const m = md.match(/```js\n([\s\S]*?)```/);
if (!m) { console.error('找不到代码块'); process.exit(1); }
const code = m[1];

const G = 64;
function makeKit() {
  const log = { fill: 0, clear: 0 };
  const fill = () => { log.fill++; };
  const clear = () => { log.clear++; };
  const body = code + '\nreturn {BX, lot, road, door, port, reserved, audit};';
  const kit = new Function('G', 'fill', 'clear', body)(G, fill, clear);
  kit.log = log;
  return kit;
}

let pass = 0, failn = 0;
function check(name, cond, extra) {
  if (cond) { pass++; console.log('  PASS ' + name); }
  else { failn++; console.log('  FAIL ' + name + (extra ? '  → ' + extra : '')); }
}

// ---- 1. 正常：路 + 主入口 + 两个地块 + 门都接得上 ----
{
  console.log('[1] 正常场地');
  const k = makeKit();
  k.road('主路', [[0, 0], [200, 0]], 7);
  k.road('支路', [[0, 0], [-48, 0], [-48, -58]], 5);   // 拐点断成两条路，共用同一个坐标
  k.port('主入口', 0, G + 1, 0);
  k.lot('西塔', -60, -60, -10, -10, G, G + 120);
  k.lot('裙楼', 10, -60, 80, 40, G + 20, G + 40);   // y 带不重叠
  k.door('西门', -50, G, -61, -46, G + 2, -60, 'ns');   // y0 = 楼板面，通行点落在 G+1
  const out = k.audit();
  console.log('    ' + out.replace(/\n/g, '\n    '));
  check('无 FAIL', k.BX.fail.length === 0, k.BX.fail.join(';'));
  check('有 PASS 行', /PASS/.test(out));
}

// ---- 2. 结构重叠：同一段 y 带里塞两栋 ----
{
  console.log('[2] 结构重叠');
  const k = makeKit();
  k.lot('塔A', 0, 0, 40, 40, G, G + 60);
  k.lot('塔B', 30, 30, 70, 70, G + 10, G + 50);     // xz 与 y 双重交叠
  check('报出重叠', /重叠/.test(k.BX.fail.join(';')), k.BX.fail.join(';'));
  check('写明 y 区间', /y\d+~\d+/.test(k.BX.fail.join(';')));
  // 楼叠楼不该误报
  const k2 = makeKit();
  k2.lot('裙楼', 0, 0, 40, 40, G, G + 20);
  k2.lot('塔', 10, 10, 30, 30, G + 20, G + 80);     // 贴顶叠起来，y 带无缝相接
  check('楼叠楼不误报', k2.BX.fail.length === 0, k2.BX.fail.join(';'));
}

// ---- 3. 不通：门开着，但离路 20 格 ----
{
  console.log('[3] 门离路太远');
  const k = makeKit();
  k.road('主路', [[0, 0], [200, 0]], 7);
  k.port('主入口', 0, G + 1, 0);
  k.door('孤门', 100, G + 1, 100, 103, G + 3, 100, 'ns');
  const out = k.audit();
  console.log('    ' + out.replace(/\n/g, '\n    '));
  check('报出不通', /不通/.test(out));
  check('点名到具体门', /孤门/.test(out));
}

// ---- 4. 门净高不足 ----
{
  console.log('[4] 门洞太矮');
  const k = makeKit();
  k.port('主入口', 0, G + 1, 0);
  k.door('矮门', 0, G + 1, 0, 3, G + 1, 0, 'ew');   // 只有 1 格高
  check('报出净高不足', /净高/.test(k.BX.fail.join(';')), k.BX.fail.join(';'));
}

// ---- 5. 上下层：有 port 才判通 ----
{
  console.log('[5] 楼层口');
  const k = makeKit();
  k.port('主入口', 0, G + 1, 0);
  k.port('二层口', 0, G + 5, 0);                    // 正上方 4 格，有 port → 通
  check('有 port 判通', k.BX.fail.length === 0 && !/不通/.test(k.audit()));
  const k2 = makeKit();
  k2.port('主入口', 0, G + 1, 0);
  k2.lot('二层房', -10, -10, 10, 10, G + 4, G + 8);
  k2.door('二层门', -1, G + 5, 0, 1, G + 7, 0, 'ew'); // 正上方但没 port
  check('没 port 判不通', /不通/.test(k2.audit()));
}

// ---- 6. 家具避让 ----
{
  console.log('[6] 门后保留区');
  const k = makeKit();
  k.door('门', 0, G + 1, 0, 3, G + 3, 0, 'ew');
  check('门后 1 格被保留', k.reserved(4, 0) === true);
  check('远处不保留', k.reserved(40, 40) === false);
}

// ---- 7. 大场地成本闸门 ----
{
  console.log('[7] 成本');
  const k = makeKit();
  for (let i = 0; i < 40; i++) k.lot('L' + i, i * 50, 0, i * 50 + 40, 40, G, G + 30);
  for (let i = 0; i < 300; i++) k.door('D' + i, i * 3, G + 1, 100, i * 3 + 1, G + 3, 100, 'ew');
  const t0 = Date.now();
  for (let r = 0; r < 20; r++) k.audit();
  const ms = Date.now() - t0;
  console.log('    40 地块 / 300 门 / 900 节点，audit 20 次 = ' + ms + 'ms（单次约 ' + (ms / 20).toFixed(2) + 'ms）');
  check('单次 audit < 50ms', ms / 20 < 50, ms / 20 + 'ms');
}

console.log('\n结果：' + pass + ' 通过 / ' + failn + ' 失败');
process.exit(failn ? 1 : 0);
