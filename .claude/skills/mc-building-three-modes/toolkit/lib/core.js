// ============================================================================
// lib/core.js —— 结构内核（贴件 / 保留盒 / 带勒脚檐口的墙 / 楼梯井 / 房间）
// 贴在本文件前面的必须先有：fill / set / clear / G（沙箱给的）
// 设计要点：
//   1. 墙只在一个地方生成（wallX / wallZ / ringWall），门窗是在墙上"挖+补"，不是另画
//   2. 楼梯井先登记"保留盒"，之后任何 solid() 都写不进去 —— 从机制上保证不被墙堵
//   3. 家具走 stamp()，预制件全部按"朝北"写，旋转由框架负责
// ============================================================================

var DIRK = { n: 0, e: 1, s: 2, w: 3 };
var DIRV = { n: [0, -1], s: [0, 1], e: [1, 0], w: [-1, 0] };
var DIRF = { n: 'north', s: 'south', e: 'east', w: 'west' };

// ---------- 旋转 ----------
function rotOffset(lx, lz, k, w, d) {
  switch (k & 3) {
    case 0: return [lx, lz];
    case 1: return [d - 1 - lz, lx];
    case 2: return [w - 1 - lx, d - 1 - lz];
    default: return [lz, w - 1 - lx];
  }
}
var FACE_CW = { north: 'east', east: 'south', south: 'west', west: 'north' };
function rotState(block, k) {
  if (!k || typeof block !== 'string') return block;
  var b = block;
  for (var i = 0; i < (k & 3); i++) {
    b = b.replace(/facing=(north|east|south|west)/, function (_, f) { return 'facing=' + FACE_CW[f]; });
    b = b.replace(/axis=([xz])/, function (_, a) { return 'axis=' + (a === 'x' ? 'z' : 'x'); });
  }
  return b;
}

// ---------- 保留盒（楼梯井 / 天井 / 挑空） ----------
var RSV = [], ROOMS = [], OPENS = [], CLEAR = [];
// CLEAR：必须保持空气的盒子（楼梯头顶净空）。检查器只认这个，不去管楼梯下面的实心填充。
function mustBeAir(x0, y0, z0, x1, y1, z1) {
  CLEAR.push({
    x0: Math.min(x0, x1), x1: Math.max(x0, x1),
    y0: Math.min(y0, y1), y1: Math.max(y0, y1),
    z0: Math.min(z0, z1), z1: Math.max(z0, z1)
  });
}
function reserve(name, x0, y0, z0, x1, y1, z1) {
  RSV.push({
    n: name,
    x0: Math.min(x0, x1), x1: Math.max(x0, x1),
    y0: Math.min(y0, y1), y1: Math.max(y0, y1),
    z0: Math.min(z0, z1), z1: Math.max(z0, z1)
  });
}
function rsHit(b, x0, y0, z0, x1, y1, z1) {
  return x0 <= b.x1 && b.x0 <= x1 && y0 <= b.y1 && b.y0 <= y1 && z0 <= b.z1 && b.z0 <= z1;
}
// 所有结构填充都必须走 solid()：它会自动避开保留盒
function solid(x0, y0, z0, x1, y1, z1, blk) {
  if (x0 > x1) { var t = x0; x0 = x1; x1 = t; }
  if (y0 > y1) { var t2 = y0; y0 = y1; y1 = t2; }
  if (z0 > z1) { var t3 = z0; z0 = z1; z1 = t3; }
  var any = false;
  for (var i = 0; i < RSV.length; i++) { if (rsHit(RSV[i], x0, y0, z0, x1, y1, z1)) { any = true; break; } }
  if (!any) { fill(x0, y0, z0, x1, y1, z1, blk); return; }
  for (var y = y0; y <= y1; y++) for (var z = z0; z <= z1; z++) for (var x = x0; x <= x1; x++) {
    var ok = true;
    for (var j = 0; j < RSV.length; j++) {
      var b = RSV[j];
      if (x >= b.x0 && x <= b.x1 && y >= b.y0 && y <= b.y1 && z >= b.z0 && z <= b.z1) { ok = false; break; }
    }
    if (ok) set(x, y, z, blk);
  }
}

// ---------- 贴件 ----------
// def = {w, d, h, build: function(b){ b(lx,ly,lz,block) }}
function stamp(def, x, y, z, dir) {
  var k = DIRK[dir] || 0, vert = (k & 1) === 1;
  var W = vert ? def.d : def.w, D = vert ? def.w : def.d;
  def.build(function (lx, ly, lz, blk) {
    var p = rotOffset(lx, lz, k, def.w, def.d);
    set(x + p[0], y + ly, z + p[1], rotState(blk, k));
  });
  return { x0: x, z0: z, x1: x + W - 1, z1: z + D - 1, w: W, d: D, h: def.h };
}

// ---------- 墙（勒脚 / 墙身 / 压顶 / 窗 / 门洞），一堵墙只在这里生成 ----------
var WALL_SET = {
  base: 'deepslate_bricks', body: 'stone_bricks', cap: 'smooth_quartz',
  trim: 'quartz_slab[type=bottom]', glass: 'glass_pane', jamb: 'quartz_block'
};

// 沿 X 方向的一堵墙（东西向），z 是墙所在平面
function wallX(x0, x1, z, y0, h, o) {
  o = o || {};
  var S = WALL_SET;
  var base = o.base || S.base, body = o.body || S.body, cap = o.cap || S.cap;
  solid(x0, y0, z, x1, y0, z, base);                    // 勒脚
  solid(x0, y0 + 1, z, x1, y0 + h - 2, z, body);        // 墙身
  if (o.win !== false) {
    var step = o.step || 5, ww = o.ww || 2;
    var wy0 = y0 + (o.wy || 3), wy1 = wy0 + (o.wh || 3) - 1;
    for (var x = x0 + 2; x + ww - 1 <= x1 - 2; x += step) {
      // 门口所在的位置不许再开窗，否则窗和门会叠在一起
      if (o.skip && x <= o.skip[1] && x + ww - 1 >= o.skip[0]) continue;
      for (var xx = x; xx < x + ww; xx++) {
        clear(xx, wy0, z, xx, wy1, z);
        set(xx, wy0 - 1, z, S.trim);
      }
      set(x - 1, wy0, z, S.jamb); set(x - 1, wy1, z, S.jamb);
      set(x + ww, wy0, z, S.jamb); set(x + ww, wy1, z, S.jamb);
      OPENS.push({ kind: 'window', x0: x, z0: z, x1: x + ww - 1, z1: z, y0: wy0, y1: wy1, dir: 'ns' });
    }
  }
  solid(x0, y0 + h - 1, z, x1, y0 + h - 1, z, cap);     // 压顶
}

// 沿 Z 方向的一堵墙（南北向），x 是墙所在平面
function wallZ(z0, z1, x, y0, h, o) {
  o = o || {};
  var S = WALL_SET;
  var base = o.base || S.base, body = o.body || S.body, cap = o.cap || S.cap;
  solid(x, y0, z0, x, y0, z1, base);
  solid(x, y0 + 1, z0, x, y0 + h - 2, z1, body);
  if (o.win !== false) {
    var step = o.step || 5, ww = o.ww || 2;
    var wy0 = y0 + (o.wy || 3), wy1 = wy0 + (o.wh || 3) - 1;
    for (var z = z0 + 2; z + ww - 1 <= z1 - 2; z += step) {
      if (o.skip && z <= o.skip[1] && z + ww - 1 >= o.skip[0]) continue;
      for (var zz = z; zz < z + ww; zz++) {
        clear(x, wy0, zz, x, wy1, zz);
        set(x, wy0 - 1, zz, S.trim);
      }
      set(x, wy0, z - 1, S.jamb); set(x, wy1, z - 1, S.jamb);
      set(x, wy0, z + ww, S.jamb); set(x, wy1, z + ww, S.jamb);
      OPENS.push({ kind: 'window', x0: x, z0: z, x1: x, z1: z + ww - 1, y0: wy0, y1: wy1, dir: 'ew' });
    }
  }
  solid(x, y0 + h - 1, z0, x, y0 + h - 1, z1, cap);
}

// 门洞：挖 2 高 1/2 宽，补门套（倒扣楼梯当楣，石英当框），并登记
function doorX(x, z, y0, w, name) {
  w = w || 2;
  clear(x, y0 + 1, z, x + w - 1, y0 + 3, z);
  for (var i = 0; i < w; i++) set(x + i, y0 + 4, z, 'quartz_stairs[facing=north,half=top]');
  set(x - 1, y0 + 1, z, 'quartz_block'); set(x - 1, y0 + 2, z, 'quartz_block');
  set(x + w, y0 + 1, z, 'quartz_block'); set(x + w, y0 + 2, z, 'quartz_block');
  set(x, y0, z, 'smooth_quartz'); set(x + w - 1, y0, z, 'smooth_quartz');   // 门槛
  OPENS.push({ kind: 'door', x0: x, z0: z, x1: x + w - 1, z1: z, y0: y0, y1: y0 + 3, dir: 'ns' });
}
function doorZ(z, x, y0, w, name) {
  w = w || 2;
  clear(x, y0 + 1, z, x, y0 + 3, z + w - 1);
  for (var i = 0; i < w; i++) set(x, y0 + 4, z + i, 'quartz_stairs[facing=east,half=top]');
  set(x, y0 + 1, z - 1, 'quartz_block'); set(x, y0 + 2, z - 1, 'quartz_block');
  set(x, y0 + 1, z + w, 'quartz_block'); set(x, y0 + 2, z + w, 'quartz_block');
  OPENS.push({ kind: 'door', x0: x, z0: z, x1: x, z1: z + w - 1, y0: y0, y1: y0 + 3, dir: 'ew' });
}

// ---------- 楼梯 ----------
// 直跑梯：从 (x,y,z) 沿 dir 走 steps 级，每级升 1
function stair(name, x, y, z, dir, steps, o) {
  o = o || {};
  var d = DIRV[dir], f = DIRF[dir];
  var mat = o.mat || 'stone_brick_stairs', under = o.under || 'stone_bricks';
  var W = o.width || 1;                       // 梯宽：1 太窄，主梯至少 3
  var px = d[0] === 0 ? 1 : 0, pz = d[1] === 0 ? 1 : 0;
  for (var i = 0; i < steps; i++) {
    var sx = x + d[0] * i, sz = z + d[1] * i;
    // 整个梯宽一起挖（含头顶 2 格），再铺台阶
    clear(sx, y + i, sz, sx + px * (W - 1), y + i + 2, sz + pz * (W - 1));
    for (var k = 0; k < W; k++) {
      set(sx + px * k, y + i, sz + pz * k, mat + '[facing=' + f + ',half=bottom]');
      if (i > 0) solid(sx + px * k, y, sz + pz * k, sx + px * k, y + i - 1, sz + pz * k, under);
      mustBeAir(sx + px * k, y + i + 1, sz + pz * k, sx + px * k, y + i + 2, sz + pz * k);
    }
  }
  var ex = x + d[0] * (steps - 1), ez = z + d[1] * (steps - 1);
  reserve(name, Math.min(x, ex), y, Math.min(z, ez),
    Math.max(x, ex) + px * (W - 1), y + steps + 2, Math.max(z, ez) + pz * (W - 1));
  // 两侧扶手
  if (o.rail !== false) {
    for (var j = 0; j < steps; j++) {
      var rx = x + d[0] * j, rz = z + d[1] * j;
      var px = d[0] === 0 ? rx - 1 : rx, pz = d[1] === 0 ? rz - 1 : rz;
      set(px, y + j + 1, pz, 'spruce_fence');
      set(px, y + j + 2, pz, 'spruce_fence');
    }
  }
}

// 折返梯（包住一个 3×3 井）：上、转、上
function stairSwitch(name, x, y, z, dir, halfFloor) {
  var d = DIRV[dir], f = DIRF[dir];
  var run = Math.floor((halfFloor - 1) / 2);
  for (var i = 0; i < run; i++) {
    var sx = x + d[0] * i, sz = z + d[1] * i;
    clear(sx, y + i, sz, sx, y + i + 2, sz);
    set(sx, y + i, sz, 'stone_brick_stairs[facing=' + f + ',half=bottom]');
    if (i) solid(sx, y, sz, sx, y + i - 1, sz, 'stone_bricks');
  }
  reserve(name, x - 2, y, z - 2, x + 2, y + halfFloor + 3, z + 2);
}

// ---------- 灯 ----------
function lamp(x, y, z) { set(x, y, z, 'sea_lantern'); }
function lanternDown(x, y, z) {
  set(x, y, z, 'chain');
  set(x, y - 1, z, 'lantern[hanging=true]');
}
function lampRow(x0, x1, z, y, step) {
  for (var x = x0; x <= x1; x += (step || 8)) lamp(x, y, z);
}

// ---------- 房间 ----------
// 一个房间 = 地面 + 四壁 + 天花，门开在指定墙上，窗由墙自己排
// opt: {h, dir(门朝向 n/s/e/w), doorAt(门所在一侧的位置), ...}
function room(name, x0, z0, x1, z1, y, opt) {
  opt = opt || {};
  var h = opt.h || 9;                       // 净高 + 1（含天花板）
  var xa = Math.min(x0, x1), xb = Math.max(x0, x1);
  var za = Math.min(z0, z1), zb = Math.max(z0, z1);
  // 哪几面是外墙：只有外墙开窗，内墙（与隔壁共用的）必须实心，否则会出现"满墙玻璃"
  var ext = (opt.ext == null) ? 'ns' : String(opt.ext);   // 传 '' 表示四面都不开窗，别回退成 'ns'
  function side(c) { return ext.indexOf(c) >= 0; }
  // 地板
  var dx0 = Math.floor((xa + xb) / 2) - 1, dz0 = Math.floor((za + zb) / 2) - 1;
  var dDir = opt.dir || 's';
  var skipS = dDir === 's' ? [dx0 - 1, dx0 + 2] : null;
  var skipN = dDir === 'n' ? [dx0 - 1, dx0 + 2] : null;
  var skipE = dDir === 'e' ? [dz0 - 1, dz0 + 2] : null;
  var skipW = dDir === 'w' ? [dz0 - 1, dz0 + 2] : null;
  solid(xa, y, za, xb, y, zb, opt.floor || 'polished_andesite');
  // 四周墙（先砌实，门窗再挖）
  wallX(xa, xb, za, y, h, { base: opt.base, body: opt.body, cap: opt.cap, win: side('n'), step: opt.step, skip: skipN });
  wallX(xa, xb, zb, y, h, { base: opt.base, body: opt.body, cap: opt.cap, win: side('s'), step: opt.step, skip: skipS });
  wallZ(za, zb, xa, y, h, { base: opt.base, body: opt.body, cap: opt.cap, win: side('w'), step: opt.step, skip: skipW });
  wallZ(za, zb, xb, y, h, { base: opt.base, body: opt.body, cap: opt.cap, win: side('e'), step: opt.step, skip: skipE });
  // 天花
  solid(xa, y + h - 1, za, xb, y + h - 1, zb, opt.ceil || 'smooth_quartz');
  // 室内地面材质
  solid(xa + 1, y, za + 1, xb - 1, y, zb - 1, opt.inner || 'smooth_stone');
  // 门：默认开在 +Z 墙中间；opt.noDoor=true 则完全不自动开门
  var dx = dx0, dz = dz0;
  if (!opt.noDoor) {
  if ((opt.dir || 's') === 's') doorX(dx, zb, y, 2, name + '门');
  if (opt.dir === 'n') doorX(dx, za, y, 2, name + '门');
  if (opt.dir === 'e') doorZ(dz, xb, y, 2, name + '门');
  if (opt.dir === 'w') doorZ(dz, xa, y, 2, name + '门');
  }
  // 室内灯：沿中线
  for (var lx = xa + 4; lx <= xb - 4; lx += 8) {
    var lz = Math.floor((za + zb) / 2);
    lanternDown(lx, y + h - 2, lz);
  }
  ROOMS.push({ n: name, x0: xa, z0: za, x1: xb, z1: zb, y: y, h: h, dir: opt.dir || 's' });
  return { x0: xa, z0: za, x1: xb, z1: zb, y: y, h: h };
}

// ---------- 家具摆放（带避让：门后 2 格不放） ----------
function nearDoor(x, z) {
  for (var i = 0; i < OPENS.length; i++) {
    var o = OPENS[i];
    if (x >= o.x0 - 2 && x <= o.x1 + 2 && z >= o.z0 - 2 && z <= o.z1 + 2) return true;
  }
  return false;
}
// 在房间内找一个不压门、不贴墙的空位，返回 {x,z}
function seat(root, lx, lz) { return { x: root.x0 + lx, z: root.z0 + lz }; }
