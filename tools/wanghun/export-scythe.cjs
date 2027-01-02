// 将已确认的原创预览导出为游戏资源。只读取本地模型，不打包参考图。
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../..');
const source = path.join(__dirname, 'source');
const assets = path.join(root, 'src/main/resources/assets/noellesroles');
const write = (name, data) => {
  const dest = path.join(assets, name);
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  fs.writeFileSync(dest, data);
};
const api = vm.runInNewContext(fs.readFileSync(path.join(source, 'scythe.cjs'), 'utf8'));
const round = n => Number(n.toFixed(7));
function remap(p) {
  const q = { ...p, t: [p.t[0], p.t[1] + 1.30, p.t[2] * .45 + .10] };
  if (p.returnFrom) { q.returnFrom = remap(p.returnFrom); q.returnTo = remap(p.returnTo); }
  return q;
}
function frame(p) {
  return { fp: api.gripMatrix(p).map(round), third: api.gripMatrix(remap(p)).map(round), left: round(p.left ?? 1) };
}
const data = { fps: 120, idle: frame(api.motion(1, 1, 1, 0, 'idle')), tracks: {} };
for (const [name, duration, offset, mode] of [
  ['charge', .65, 0, 'charge'], ['hit', 1.65, .95, 'combo'], ['return', 1.05, .95, 'miss']
]) {
  data.tracks[name] = Array.from({ length: Math.round(duration * data.fps) + 1 }, (_, i) =>
    frame(api.motion(1, 1, 1, offset + i / data.fps, mode)));
}
for (const name of ['hit', 'return']) {
  const last = data.tracks[name].at(-1);
  if (last.fp.some((n, i) => Math.abs(n - data.idle.fp[i]) > .00001)) throw Error(name + ' did not recover');
}
const model = JSON.parse(fs.readFileSync(path.join(source, 'model.json'), 'utf8'));
write('models/wanghun/blood_scythe_mesh.json', JSON.stringify(model));
write('animations/wanghun/blood_scythe.json', JSON.stringify(data));
write('models/item/wanghun_blood_scythe.json', JSON.stringify({ parent: 'minecraft:item/generated', textures: { layer0: 'noellesroles:item/wanghun_blood_scythe' } }, null, 2) + '\n');
write('textures/item/wanghun_blood_scythe.png', fs.readFileSync(path.join(source, 'inventory-icon-32.png')));
// 纯白贴图让实体渲染管线保留模型的顶点色、法线、深度与光照。
write('textures/misc/wanghun_white.png', Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAACXBIWXMAAAPoAAAD6AG1e1JrAAAADUlEQVQImWP4////fwAJ+wP9CNHoHgAAAABJRU5ErkJggg==', 'base64'));
for (const name of ['charge_spin', 'overhead_ready', 'slash', 'hit', 'spin_return'])
  write('sounds/wanghun/scythe/' + name + '.ogg', fs.readFileSync(path.join(source, name + '.ogg')));
console.log('Exported ' + model.parts.length + ' parts and ' + Object.values(data.tracks).reduce((n, a) => n + a.length, 0) + ' animation frames.');
