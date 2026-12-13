// build-v4.js —— 按建筑常识的第五版：环形走廊 + 内外两排房 + 4 个楼梯厅 + 大门 + 中央钟塔
title('虹环钟盘城塞');

var H = 13, R_IN = 58, R_OUT = 104, N = 12, FLOORS = 4;
var DA = 2 * Math.PI / N;
var STAIRS = [0, 3, 6, 9];       // 四个楼梯厅（正东南西北）

// ---------- 各层 ----------
for (var f = 0; f < FLOORS; f++) {
  var y = G + f * H;
  ringFloor(0, 0, R_IN, R_OUT, y, H, N, {
    rc0: 76, rc1: 79,
    stairs: STAIRS,
    body: 'stone_bricks', ceil: 'spruce_planks',
    floorIn: 'oak_planks', floorOut: 'spruce_planks'
  });
}

// ---------- 楼梯：等所有楼层砌完再放，梯子自己挖穿上一层楼板 ----------
for (var f3 = 0; f3 < FLOORS - 1; f3++) {
  for (var si = 0; si < STAIRS.length; si++) {
    stairCore(0, 0, 76, R_IN, G + f3 * H, H, STAIRS[si], N);
  }
}

// ---------- 大门（正南） ----------
grandDoor(0, 0, R_OUT, G, 3.5 * DA, 5);

// ---------- 家具：只放进可用房间，避开门与楼梯厅 ----------
function furnish(s, y) {
  if (STAIRS.indexOf(s) >= 0) return;
  var mid = (s + 0.5) * DA, dir = dirToCenter(mid);
  var inner = pol(0, 0, R_IN + 7, mid);
  var outer = pol(0, 0, R_OUT - 9, mid);

  // 内房：起居
  stamp(FB['rug'], inner.x - 1, y, inner.z - 1, dir);
  stamp(FB['sofa'], inner.x - 1, y, inner.z + 2, 'n');
  stamp(FB['tea_table'], inner.x - 1, y, inner.z - 1, dir);
  stamp(FB['floor_lamp'], inner.x + 3, y, inner.z + 3, dir);

  // 外房：书房/工作间
  stamp(FB['desk'], outer.x - 1, y, outer.z, dir);
  stamp(FB['chair'], outer.x, y, outer.z + 2, 's');
  stamp(FB['bookshelf'], outer.x + 3, y, outer.z - 1, 'w');
  stamp(FB['plant_tree'], outer.x - 3, y, outer.z + 3, dir);
}
for (var f2 = 0; f2 < FLOORS; f2++) for (var s2 = 0; s2 < N; s2++) furnish(s2, G + f2 * H + 1);

// ---------- 中央钟塔 ----------
var TC = 18, TY = G, TH = 70;
solid(-TC, TY, -TC, TC, TY + TH, -TC + 1, 'quartz_block');
solid(-TC, TY, TC - 1, TC, TY + TH, TC, 'quartz_block');
solid(-TC, TY, -TC, -TC + 1, TY + TH, TC, 'quartz_block');
solid(TC - 1, TY, -TC, TC, TY + TH, TC, 'quartz_block');
for (var fy = 0; fy <= TH; fy += H) solid(-TC, TY + fy, -TC, TC, TY + fy, TC, 'smooth_quartz');
solid(-TC - 1, TY + TH, -TC - 1, TC + 1, TY + TH, TC + 1, 'gold_block');

var CY = TY + 50, CR = 13;
function clockFace(fx, fz, axis) {
  for (var u = -CR; u <= CR; u++) for (var v = -CR; v <= CR; v++) {
    var d2 = u * u + v * v;
    if (d2 > CR * CR) continue;
    var x = axis === 'z' ? u : fx, z = axis === 'z' ? fz : u;
    var blk = (d2 > (CR - 1) * (CR - 1)) ? 'gold_block' : 'smooth_quartz';
    set(x, CY + v, z, blk);
  }
  for (var k = 0; k < 12; k++) {
    var an = k * Math.PI / 6;
    var u2 = Math.round((CR - 3) * Math.sin(an)), v2 = Math.round((CR - 3) * Math.cos(an));
    set(axis === 'z' ? u2 : fx, CY + v2, axis === 'z' ? fz : u2, 'deepslate_tiles');
  }
  for (var t = 1; t <= 7; t++) {
    var uh = Math.round(t * Math.sin(-Math.PI / 3)), vh = Math.round(t * Math.cos(-Math.PI / 3));
    set(axis === 'z' ? uh : fx, CY + vh, axis === 'z' ? fz : uh, 'deepslate_tiles');
  }
  for (var t2 = 1; t2 <= 10; t2++) {
    var um = Math.round(t2 * Math.sin(Math.PI / 3)), vm = Math.round(t2 * Math.cos(Math.PI / 3));
    set(axis === 'z' ? um : fx, CY + vm, axis === 'z' ? fz : um, 'deepslate_tiles');
  }
}
clockFace(0, -TC - 1, 'z'); clockFace(0, TC, 'z');
clockFace(-TC - 1, 0, 'x'); clockFace(TC, 0, 'x');

for (var sp = 0; sp < 10; sp++) {
  var r = Math.max(2, TC - 1 - sp * 2);
  solid(-r, TY + TH + 1 + sp, -r, r, TY + TH + 1 + sp, r, 'smooth_quartz');
}
set(0, TY + TH + 12, 0, 'sea_lantern');

note('v4：' + FLOORS + ' 层 × ' + N + ' 扇区 = ' + (FLOORS * N * 2) + ' 个房间 + 环形走廊 + 4 楼梯厅');

// ---------- 功能室声明（第五关：功能室齐不齐、尺寸够不够） ----------
programType('castle');
var KINDS = ['hall', 'throne', 'banquet', 'kitchen', 'toilet', 'bath',
             'bedroom', 'bedroom', 'study', 'armory', 'storage', 'guard'];
for (var pf = 0; pf < FLOORS; pf++) {
  for (var ps = 0; ps < N; ps++) {
    var pm = (ps + 0.5) * DA;
    var pin = pol(0, 0, R_IN + 8, pm), pout = pol(0, 0, R_OUT - 9, pm);
    declareRoom('内' + pf + '-' + ps, KINDS[ps % KINDS.length],
      { x0: pin.x - 6, z0: pin.z - 6, x1: pin.x + 6, z1: pin.z + 6, y: G + pf * H });
    declareRoom('外' + pf + '-' + ps, KINDS[(ps + 6) % KINDS.length],
      { x0: pout.x - 8, z0: pout.z - 8, x1: pout.x + 8, z1: pout.z + 8, y: G + pf * H });
  }
}
