// 亡魂标志设计源，沿用项目 14×17 暗紫面具模板，生成三个可对比的小稿。
const fs = require('node:fs');
const path = require('node:path');
const out = path.resolve(__dirname, '../../out/wanghun-icon/drafts');
fs.mkdirSync(out, { recursive: true });
const template = [
  '.ABCCAAAACCBA.', 'BBDAACCCCAADBB', 'BEECFFFFFFCEEB', 'AGHAAAAAAAAHGA',
  'ADHAFCCCCFAHDA', 'ABGCFFFFF FCGBA'.replace(' ', ''), '.BGFFFFFFF FGB.'.replace(' ', ''),
  '.JKFFFFFFF FKJ.'.replace(' ', ''), '.JGFFFFFFF FGJ.'.replace(' ', ''),
  '.JHCCFFFFCCHJ.', '.BHCCCCCCCCHB.', '.BECCCCCCCCEB.', '.BEDBCCCCBDEB.',
  '..BENBBBBNEB..', '...ADNJJNDA...', '....ADDDDA....', '.....AAAA.....'
];
const frame = { K: '#DCC3C6', G: '#BA6A78', E: '#8D3044', H: '#602333', D: '#3E1722', N: '#1C1016' };
const palette = { r: '#6E1830', R: '#CF2948', p: '#F27587', w: '#F1DDD3', s: '#7D6675', t: '#B9A1AE' };
function create(name, eyes, mouth) {
  const grid = template.map(row => [...row]);
  const positions = [[4], [4,5], [3,4,5], [3,4,5], [3,4,5]];
  for (let row = 0; row < 5; row++) {
    const xs = positions[row].concat(positions[row].map(x => 13-x).reverse());
    if (xs.length !== eyes[row].length) throw Error('Face width ' + name + ' ' + row);
    xs.forEach((x, i) => grid[row+4][x] = eyes[row][i]);
  }
  for (let row = 0; row < 2; row++) [...mouth[row]].forEach((c, i) => grid[row+10][i+4] = c);
  const spec = { name, frame, palette, grid: grid.map(row => row.join('')) };
  for (const row of spec.grid) if (row.length !== 14) throw Error('Grid width ' + row);
  fs.writeFileSync(path.join(out, name + '.json'), JSON.stringify(spec, null, 2) + '\n');
  return spec;
}
const chosen = create('wanghun', ['rr', 'wrrw', 'Fwp pwF'.replace(' ', ''), 'FrR RrF'.replace(' ', ''), 'FFr rFF'.replace(' ', '')], ['stRRts', 'rCr rCr'.replace(' ', '')]);
create('wanghun_02', ['ww', 'prrp', 'FwR RwF'.replace(' ', ''), 'Frp prF'.replace(' ', ''), 'FFr rFF'.replace(' ', '')], ['CrttrC', 'CCrrCC']);
create('wanghun_03', ['rr', 'pRRp', 'FRw wRF'.replace(' ', ''), 'Fwr rwF'.replace(' ', ''), 'FrC CrF'.replace(' ', '')], ['rtwwtr', 'CrCCrC']);
fs.writeFileSync(path.join(__dirname, 'source/mood_wanghun.json'), JSON.stringify(chosen, null, 2) + '\n');
console.log('Created three pixel-mask drafts and retained the selected editable source.');
