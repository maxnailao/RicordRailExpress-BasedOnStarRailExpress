// golden-demo.js —— 十一关全绿的最小样板（单层、无楼梯，把失败面降到最小）
title('样板堡');

var H = 8;                       // 净高 6 + 地板 + 天花
var X0 = -20, X1 = 20, Z0 = -12, Z1 = 12;
var CZ0 = -2, CZ1 = 2;           // 走廊 5 格宽

// ---------- 场地 ----------
solid(X0 - 2, G - 1, Z0 - 2, X1 + 2, G - 1, Z1 + 2, 'smooth_stone');

// ---------- 走廊 ----------
solid(X0, G, CZ0, X1, G, CZ1, 'polished_andesite');
solid(X0, G, CZ0 + 2, X1, G, CZ0 + 2, 'red_carpet');
solid(X0, G + H - 1, CZ0, X1, G + H - 1, CZ1, 'spruce_planks');
for (var lx = X0 + 3; lx <= X1 - 3; lx += 6) set(lx, G + H - 2, 0, 'sea_lantern');

// 两端墙
solid(X0, G + 1, CZ0, X0, G + H - 2, CZ1, 'stone_bricks');
solid(X1, G + 1, CZ0, X1, G + H - 2, CZ1, 'stone_bricks');

// ---------- 房间 ----------
programType('castle');
plan({
  climate: '温带河谷', culture: '中世纪小堡', users: '驻军 8 人', scale: '小型',
  needs: [
    { kind: 'hall', count: 1, why: '进门集散与议事' },
    { kind: 'bedroom', count: 2, why: '驻军轮休' },
    { kind: 'storage', count: 1, why: '粮秣器械' },
    { kind: 'kitchen', count: 1, why: '驻军自炊' }
  ]
});

function mk(name, kind, x0, z0, x1, z1, dir, ext) {
  var b = room(name, x0, z0, x1, z1, G, { h: H, dir: dir, ext: ext });
  declareRoom(name, kind, b);
  decorate({ x0: b.x0, z0: b.z0, x1: b.x1, z1: b.z1 }, G, kind, { h: H });
  return b;
}

var hall = mk('大厅', 'hall', -8, 3, 8, 14, 'n', 'n');
var store = mk('储藏', 'storage', -18, 3, -10, 14, 'n', 'n');
var kitchen = mk('厨房', 'kitchen', 10, 3, 18, 14, 'n', 'n');
var bed1 = mk('卧房一', 'bedroom', -18, -14, -8, -3, 's', 's');
var bed2 = mk('卧房二', 'bedroom', 2, -14, 12, -3, 's', 's');

// ---------- 大门（西端，只往上） ----------
clear(X0, G + 1, -1, X0, G + 3, 1);
set(X0, G + 4, 0, 'quartz_stairs[facing=east,half=top]');
solid(X0 - 3, G, -1, X0 - 1, G, 1, 'smooth_stone');
OPENS.push({ kind: 'door', x0: X0, z0: -1, x1: X0, z1: 1, y0: G, y1: G + 3 });

// ---------- 走查 ----------
WALK_START = { x: X0 + 3, y: G + 1, z: 0 };
WALK_POINTS.push({ n: '大厅', x: 0, y: G + 1, z: 8 });
WALK_POINTS.push({ n: '储藏', x: -14, y: G + 1, z: 8 });
WALK_POINTS.push({ n: '卧房一', x: -13, y: G + 1, z: -8 });
WALK_POINTS.push({ n: '卧房二', x: 7, y: G + 1, z: -8 });
WALK_POINTS.push({ n: '厨房', x: 14, y: G + 1, z: 8 });
WALK_POINTS.push({ n: '东端', x: X1 - 3, y: G + 1, z: 0 });

fixWindows();
note('样板堡：4 间房 + 走廊');
