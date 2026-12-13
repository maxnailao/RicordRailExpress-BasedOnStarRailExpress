// lib/hall.js —— 按建筑常识重做一层：环形走廊 + 内外两排房 + 独立楼梯厅 + 大门
// 分区（半径）：内房带 rIn+1 .. rc0-1 ｜ 走廊 rc0 .. rc1 ｜ 外房带 rc1+1 .. rOut-1
// 每层只有 4 个楼梯厅（不是每间房一部梯），位置在四个正方向

var WALK_POINTS = [], WALK_START = null;   // 给 walk-check.js 用：起点 + 必到检查点

function carveBand(cx, cz, r0, r1, a0, a1, y, h, floorBlk, ceilBlk) {
  sectorCells(cx, cz, r0, r1, a0, a1, function (x, lo, hi) {
    clear(cx + x, y + 1, cz + lo, cx + x, y + h - 2, cz + hi);
    fill(cx + x, y, cz + lo, cx + x, y, cz + hi, floorBlk);
    fill(cx + x, y + h - 1, cz + lo, cx + x, y + h - 1, cz + hi, ceilBlk);
  });
}

// 一面墙上的门洞：在半径 r 处，朝向角 a，挖 2 宽 3 高
function doorAt(cx, cz, r, a, y, w) {
  w = w || 2;
  var p = pol(cx, cz, r, a);
  for (var dy = 1; dy <= 3; dy++) {
    for (var dx = -w; dx <= w; dx++) clear(p.x + dx, y + dy, p.z - 1, p.x + dx, y + dy, p.z + 1);
  }
  set(p.x, y + 4, p.z, 'quartz_stairs[facing=north,half=top]');
  OPENS.push({ kind: 'door', x0: p.x - w, z0: p.z - 1, x1: p.x + w, z1: p.z + 1, y0: y, y1: y + 4 });
}

function ringFloor(cx, cz, rIn, rOut, y, h, N, opt) {
  opt = opt || {};
  var rc0 = opt.rc0 || Math.round(rIn + (rOut - rIn) * 0.42);
  var rc1 = opt.rc1 || rc0 + 3;
  var body = opt.body || 'stone_bricks';
  var floorIn = opt.floorIn || 'oak_planks';
  var floorOut = opt.floorOut || 'spruce_planks';
  var ceil = opt.ceil || 'spruce_planks';
  var da = 2 * Math.PI / N;
  var padA = 0.9 / rc1;                       // 径向墙厚度
  var open = [];                              // 楼梯厅占的扇区
  (opt.stairs || []).forEach(function (s) { open.push(s); });

  // 1) 实心环
  for (var x = -rOut; x <= rOut; x++) {
    var o2 = rOut * rOut - x * x; if (o2 < 0) continue;
    var zo = Math.sqrt(o2);
    if (Math.abs(x) < rIn) {
      var zi = Math.sqrt(Math.max(0, rIn * rIn - x * x));
      if (zi >= zo) continue;
      solid(cx + x, y, cz - Math.floor(zo), cx + x, y + h - 1, cz - Math.ceil(zi), body);
      solid(cx + x, y, cz + Math.ceil(zi), cx + x, y + h - 1, cz + Math.floor(zo), body);
    } else {
      solid(cx + x, y, cz - Math.floor(zo), cx + x, y + h - 1, cz + Math.floor(zo), body);
    }
  }

  // 2) 环形走廊（整圈挖通）
  carveBand(cx, cz, rc0, rc1, 0, 2 * Math.PI, y, h, 'polished_andesite', 'smooth_quartz');
  // 登记走廊检查点：每扇区中点一个（中点一定在房间里，不会落在径向墙上）
  for (var wp = 0; wp < N; wp++) {
    var pa = pol(cx, cz, Math.round((rc0 + rc1) / 2), (wp + 0.5) * da);
    WALK_POINTS.push({ n: '走廊' + wp + '@y' + y, x: pa.x, y: y + 1, z: pa.z });
  }

  // 3) 内外两排房
  for (var s = 0; s < N; s++) {
    var a0 = s * da + padA, a1 = (s + 1) * da - padA;
    var isStair = open.indexOf(s) >= 0;
    carveBand(cx, cz, rIn + 1, rc0 - 1, a0, a1, y, h,
      isStair ? 'polished_andesite' : (s % 2 ? floorIn : floorOut), ceil);
    carveBand(cx, cz, rc1 + 1, rOut - 1, a0, a1, y, h,
      (s % 2 ? floorOut : floorIn), ceil);
    // 门：内房朝走廊开、外房朝走廊开（楼梯厅也必须开，否则进不去）
    doorAt(cx, cz, rc0, (s + 0.5) * da, y, 1);
    doorAt(cx, cz, rc1, (s + 0.5) * da, y, 1);
    // 内墙勒脚 + 天花线脚
    var am = (s + 0.5) * da;
    var p = pol(cx, cz, rIn + 1, am);
    set(p.x, y + 1, p.z, 'deepslate_bricks');
  }

  // 4) 外墙玻璃窗（一圈）
  var wy0 = y + 4, wy1 = wy0 + 2;
  sectorCells(cx, cz, rOut - 1, rOut, 0, 2 * Math.PI, function (x, lo, hi) {
    if (((x + 1000) % 6) > 1) return;
    for (var yy = wy0; yy <= wy1; yy++) {
      clear(cx + x, yy, cz + lo, cx + x, yy, cz + hi);
      set(cx + x, yy, cz + lo, 'glass_pane');
      set(cx + x, yy, cz + hi, 'glass_pane');
    }
  });
  // 内墙玻璃窗（朝中庭）
  sectorCells(cx, cz, rIn, rIn + 1, 0, 2 * Math.PI, function (x, lo, hi) {
    if (((x + 1000) % 8) > 1) return;
    for (var yy = wy0; yy <= wy1; yy++) {
      clear(cx + x, yy, cz + lo, cx + x, yy, cz + hi);
      set(cx + x, yy, cz + lo, 'glass_pane');
      set(cx + x, yy, cz + hi, 'glass_pane');
    }
  });

  // 5) 楼梯厅只挖空间，梯子最后统一放（否则会被上一层的地板盖住）
  ROOMS.push({ n: '层' + y, cx: cx, cz: cz, rIn: rIn, rOut: rOut, y: y, h: h, poly: true, ring: true });
  return { rc0: rc0, rc1: rc1 };
}

// 楼梯：必须等全部楼层砌完之后再调用，梯子自己会挖穿上一层的楼板
function stairCore(cx, cz, rc0, rIn, y, h, s, N) {
  var da = 2 * Math.PI / N, a = (s + 0.5) * da;
  var p0 = pol(cx, cz, Math.round(rc0 - 2), a), p1 = pol(cx, cz, Math.round(rIn + 3), a);
  var dir = Math.abs(p0.x - p1.x) > Math.abs(p0.z - p1.z)
    ? (p0.x > p1.x ? 'w' : 'e') : (p0.z > p1.z ? 'n' : 's');
  stair('楼梯厅' + s + '@' + y, p0.x, y + 1, p0.z, dir, h, { mat: 'stone_brick_stairs', width: 3 });
}

// 大门：在外墙上开 5 宽 5 高的拱，外面再做雨棚与台阶
function grandDoor(cx, cz, rOut, y, a, w) {
  w = w || 5;
  var p = pol(cx, cz, rOut, a);
  for (var dy = 1; dy <= 5; dy++) {
    for (var dx = -w; dx <= w; dx++) clear(p.x + dx, y + dy, p.z - 2, p.x + dx, y + dy, p.z + 2);
  }
  // 拱顶
  for (var dx2 = -w - 1; dx2 <= w + 1; dx2++) {
    set(p.x + dx2, y + 6, p.z, 'quartz_stairs[facing=north,half=top]');
  }
  // 门柱
  for (var dy2 = 1; dy2 <= 5; dy2++) {
    set(p.x - w - 1, y + dy2, p.z, 'chiseled_quartz_block');
    set(p.x + w + 1, y + dy2, p.z, 'chiseled_quartz_block');
  }
  // 台阶与雨棚
  for (var k = 1; k <= 4; k++) {
    solid(p.x - w, y - k + 1, p.z + 1, p.x + w, y - k + 1, p.z + k + 1, 'smooth_stone');
  }
  solid(p.x - w - 2, y + 7, p.z + 2, p.x + w + 2, y + 7, p.z + 6, 'smooth_quartz');
  for (var k2 = 0; k2 < 4; k2++) {
    set(p.x - w - 2, y + 8 + k2, p.z + 6, 'quartz_pillar');
    set(p.x + w + 2, y + 8 + k2, p.z + 6, 'quartz_pillar');
  }
  OPENS.push({ kind: 'door', x0: p.x - w, z0: p.z - 2, x1: p.x + w, z1: p.z + 2, y0: y, y1: y + 5 });
  var q = pol(cx, cz, rOut - 5, a);
  WALK_START = { x: q.x, y: y + 1, z: q.z };
}
