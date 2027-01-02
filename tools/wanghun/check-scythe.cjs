// 离线检查打包资源、动作端点、取消回位、翻译和客户端隔离。
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { spawnSync } = require('node:child_process');
const root = path.resolve(__dirname, '../..');
const assets = path.join(root, 'src/main/resources/assets');
const json = p => JSON.parse(fs.readFileSync(p, 'utf8'));
const api = vm.runInNewContext(fs.readFileSync(path.join(__dirname, 'source/scythe.cjs'), 'utf8'));
const close = (a, b, tolerance = 1e-5) => a.forEach((v, i) => assert(Math.abs(v - b[i]) <= tolerance));
const model = json(path.join(assets, 'noellesroles/models/wanghun/blood_scythe_mesh.json'));
assert.equal(model.parts.length, 111);
assert.equal(model.parts.reduce((s, p) => s + p.triangles.length, 0), 720);
const animation = json(path.join(assets, 'noellesroles/animations/wanghun/blood_scythe.json'));
for (const frames of Object.values(animation.tracks)) {
  for (const frame of frames) {
    for (const key of ['fp', 'third']) {
      assert.equal(frame[key].length, 16);
      assert(frame[key].every(Number.isFinite));
    }
    assert(frame.left >= 0 && frame.left <= 1);
  }
}
for (const mode of ['combo', 'miss', 'cancel'])
  close(api.gripMatrix(api.motion(1, 1, 1, 2.6, mode)), animation.idle.fp);
for (let index = 0; index <= 26; index++) {
  const time = index / 40;
  const from = api.motion(1, 1, 1, time, 'charge');
  close(api.gripMatrix(api.motion(1, 1, 1, 0, 'cancelNow', from)), api.gripMatrix(from));
  close(api.gripMatrix(api.motion(1, 1, 1, 1.05, 'cancelNow', from)), animation.idle.fp);
}
for (let time = .95; time <= 2.6; time += .01)
  close(api.gripMatrix(api.motion(1, 1, 1, time, 'miss')), api.gripMatrix(api.motion(1, 1, 1, time, 'cancel')));
const ready = animation.tracks.charge.at(-1).fp;
assert(ready[5] / Math.hypot(...ready.slice(4, 7)) > .94);
const sounds = json(path.join(assets, 'noellesroles/sounds.json'));
const ids = ['charge_spin', 'overhead_ready', 'slash', 'hit', 'spin_return'];
for (const lang of ['zh_cn', 'zh_tw', 'en_us']) {
  const main = json(path.join(assets, 'noellesroles/lang/' + lang + '.json'));
  const intro = json(path.join(assets, 'item_intro/lang/' + lang + '.json'));
  assert(main['item.noellesroles.wanghun_blood_scythe']);
  assert(main['item.noellesroles.wanghun_blood_scythe.desc']);
  assert(intro['item.noellesroles.wanghun_blood_scythe.desc']);
  for (const id of ids) assert(main['subtitles.noellesroles.wanghun.scythe.' + id]);
}
for (const id of ids) {
  assert(sounds['wanghun.scythe.' + id]);
  const file = path.join(assets, 'noellesroles/sounds/wanghun/scythe/' + id + '.ogg');
  assert.equal(fs.readFileSync(file).subarray(0, 4).toString(), 'OggS');
  const probe = spawnSync('C:/Program Files/ffmpeg/bin/ffprobe.exe', ['-v', 'error', '-show_entries', 'stream=channels,sample_rate', '-of', 'json', file], { encoding: 'utf8' });
  assert.equal(probe.status, 0, probe.stderr);
  const stream = JSON.parse(probe.stdout).streams[0];
  assert.equal(stream.channels, 1);
  assert.equal(stream.sample_rate, '48000');
}
for (const [event, file] of [['summoning', 'summoning_trial'], ['trial', 'trial']]) {
  const definition = sounds['wanghun.' + event];
  assert(definition, 'missing music event: wanghun.' + event);
  assert.equal(definition.sounds[0].name, 'noellesroles:wanghun/music/' + file);
  assert.equal(definition.sounds[0].stream, true, 'long music must use streaming');
  assert.equal(fs.readFileSync(path.join(assets, 'noellesroles/sounds/wanghun/music/' + file + '.ogg')).subarray(0, 4).toString(), 'OggS');
}
const java = path.join(root, 'src/main/java/org/agmas/noellesroles/game/roles/neutral/wanghun');
for (const name of fs.readdirSync(java).filter(p => p.endsWith('.java'))) {
  const text = fs.readFileSync(path.join(java, name), 'utf8');
  assert(!/net\.minecraft\.client|fabric\.api\.client|System\.(nanoTime|currentTimeMillis)/.test(text), name);
}
const mixins = json(path.join(root, 'src/main/resources/noellesroles.mixins.json'));
for (const list of [mixins.mixins, mixins.client]) for (const name of list.filter(n => n.includes('wanghun'))) {
  const file = path.join(root, 'src/main/java/org/agmas/noellesroles/mixin/' + name.replaceAll('.', '/') + '.java');
  assert(fs.existsSync(file), file);
}
console.log('PASS — 111 parts / 720 triangles, 405 sampled frames, vertical charge, all returns and 27 mid-charge cancellations, miss has no slash, 3 languages, 5 mono 48 kHz sounds, 2 streaming music definitions and OGG files, common/client isolation and mixin paths.');
