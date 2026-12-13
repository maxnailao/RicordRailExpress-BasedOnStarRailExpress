// lib/decor.js —— 按房间职能做"地面 / 墙面 / 天花"三层装饰
// 依据：reference/decor-by-room.md。调用 decorate(area, y, kind, style) 即可一次做齐。
// 约定：area = {x0,z0,x1,z1}；y 是房间地板所在层；装饰全部落在 y 与 y+h-1 上，不挡通行。

var DECOR_STYLE = {
  stone: { floorA: 'polished_andesite', floorB: 'smooth_stone', wall: 'deepslate_bricks', lamp: 'lantern', beam: 'spruce_planks' },
  wood: { floorA: 'oak_planks', floorB: 'spruce_planks', wall: 'dark_oak_planks', lamp: 'lantern', beam: 'oak_planks' },
  noble: { floorA: 'smooth_quartz', floorB: 'polished_andesite', wall: 'quartz_block', lamp: 'sea_lantern', beam: 'dark_oak_planks' },
  rough: { floorA: 'stone_bricks', floorB: 'cobblestone', wall: 'deepslate_bricks', lamp: 'lantern', beam: 'spruce_planks' }
};

// 房型 → 风格与主色地毯
var DECOR_KIND = {
  hall: { s: 'noble', carpet: 'red_carpet' },
  throne: { s: 'noble', carpet: 'red_carpet' },
  banquet: { s: 'noble', carpet: 'red_carpet' },
  council: { s: 'noble', carpet: 'purple_carpet' },
  living: { s: 'wood', carpet: 'brown_carpet' },
  dining: { s: 'wood', carpet: 'brown_carpet' },
  bedroom: { s: 'wood', carpet: 'blue_carpet' },
  study: { s: 'wood', carpet: 'green_carpet' },
  library: { s: 'wood', carpet: 'green_carpet' },
  kitchen: { s: 'stone', carpet: null },
  bath: { s: 'stone', carpet: null },
  toilet: { s: 'stone', carpet: null },
  storage: { s: 'rough', carpet: null },
  cellar: { s: 'rough', carpet: null },
  armory: { s: 'stone', carpet: null },
  guard: { s: 'stone', carpet: null },
  workshop: { s: 'rough', carpet: null },
  gallery: { s: 'noble', carpet: 'red_carpet' },
  view: { s: 'wood', carpet: 'cyan_carpet' },
  chapel: { s: 'noble', carpet: 'red_carpet' }
};

function decorStyle(kind) {
  var d = DECOR_KIND[kind] || { s: 'stone', carpet: null };
  return { c: DECOR_STYLE[d.s] || DECOR_STYLE.stone, carpet: d.carpet };
}

// 三层装饰：地面勾边 + 中央地毯、墙面壁柱 + 壁灯、天花梁 + 吊灯
function decorate(area, y, kind, opt) {
  opt = opt || {};
  var st = decorStyle(kind), C = st.c;
  var x0 = Math.min(area.x0, area.x1), x1 = Math.max(area.x0, area.x1);
  var z0 = Math.min(area.z0, area.z1), z1 = Math.max(area.z0, area.z1);
  var h = opt.h || 9;

  // 1) 地面：中间浅色 + 沿墙一圈勾边（不覆盖原地板材质时更稳）
  for (var x = x0 + 1; x <= x1 - 1; x++) for (var z = z0 + 1; z <= z1 - 1; z++) {
    var edge = (x === x0 + 1 || x === x1 - 1 || z === z0 + 1 || z === z1 - 1);
    if (edge) set(x, y, z, C.floorB);
  }
  // 2) 中央地毯（只在有地毯需求的房型）
  if (st.carpet && opt.noCarpet !== true) {
    var cx = Math.floor((x0 + x1) / 2), cz = Math.floor((z0 + z1) / 2);
    var rw = Math.min(4, Math.floor((x1 - x0) / 4)), rd = Math.min(3, Math.floor((z1 - z0) / 4));
    for (var xx = cx - rw; xx <= cx + rw; xx++) for (var zz = cz - rd; zz <= cz + rd; zz++) {
      if (xx > x0 && xx < x1 && zz > z0 && zz < z1) set(xx, y, zz, st.carpet);
    }
  }
  // 3) 墙面：每 5 格一根壁柱（凸出 0 格，只换材质），每 7 格一盏壁灯
  for (var wx = x0 + 3; wx <= x1 - 3; wx += 5) {
    set(wx, y + 1, z0, C.wall); set(wx, y + 2, z0, C.wall);
    set(wx, y + 1, z1, C.wall); set(wx, y + 2, z1, C.wall);
  }
  for (var lx = x0 + 4; lx <= x1 - 4; lx += 7) {
    set(lx, y + 3, z0 + 1, C.lamp);
    set(lx, y + 3, z1 - 1, C.lamp);
  }
  // 4) 天花：每 4 格一道梁 + 中心一盏吊灯
  for (var bz = z0 + 2; bz <= z1 - 2; bz += 4) {
    for (var bx = x0 + 1; bx <= x1 - 1; bx++) set(bx, y + h - 2, bz, C.beam);
  }
  var mx = Math.floor((x0 + x1) / 2), mz = Math.floor((z0 + z1) / 2);
  set(mx, y + h - 2, mz, 'chain');
  set(mx, y + h - 3, mz, 'lantern[hanging=true]');
  return { style: C, carpet: st.carpet };
}
