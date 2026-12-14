// lib/rooms.js 的演示：一条走廊 + 两间不同职能的房间
// 用来验证"房间模板"这套东西能直接贴进任意矩形房间
title('房型模板演示');

var H = 9;
var A = room('起居室', 0, 3, 15, 15, G, { h: H, dir: 'n', ext: 'nse' });
var B = room('书房', 0, -13, 15, -1, G, { h: H, dir: 's', ext: 'nsw' });

// 走廊（两间房的门都开向这里）
solid(-1, G, 0, 16, G, 2, 'polished_andesite');
solid(-1, G + H - 1, 0, 16, G + H - 1, 2, 'smooth_quartz');
solid(-1, G + 1, 0, -1, G + H - 2, 2, 'stone_bricks');
solid(16, G + 1, 0, 16, G + H - 2, 2, 'stone_bricks');
for (var lx = 1; lx <= 15; lx += 7) {
  set(lx, G + H - 2, 1, 'chain');
  set(lx, G + H - 3, 1, 'lantern[hanging=true]');
}

// 房间里按职能摆成套家具
programType('demo');

R.living({ x0: A.x0, z0: A.z0, x1: A.x1, z1: A.z1 }, G + 1);
R.study({ x0: B.x0, z0: B.z0, x1: B.x1, z1: B.z1 }, G + 1);
declareRoom('起居室', 'living', A);
declareRoom('书房', 'study', B);

WALK_START = { x: 7, y: G + 1, z: 1 };
WALK_POINTS.push({ n: '起居室', x: 7, y: G + 1, z: 10 });
WALK_POINTS.push({ n: '书房', x: 7, y: G + 1, z: -6 });
WALK_POINTS.push({ n: '走廊东端', x: 14, y: G + 1, z: 1 });

note('房型模板演示');
