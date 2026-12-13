// lib/rooms.js —— 按房间职能成套的家具模板
// 用法：R.office({x0,z0,x1,z1}, y, 's')  → 把一整套家具按功能区摆进矩形房间
// 约定：房间内留 1 格贴墙边（家具靠墙），门那一侧留 3 格不放东西
// 依赖：core.js 的 stamp()、furniture.js 的 FB

var R = {};

function inArea(a, x, z, m) {
  m = m == null ? 1 : m;
  return x >= a.x0 + m && x <= a.x1 - m && z >= a.z0 + m && z <= a.z1 - m;
}
function nearAnyDoor(x, z) {
  for (var i = 0; i < OPENS.length; i++) {
    var o = OPENS[i];
    if (o.kind !== 'door') continue;
    if (x >= o.x0 - 3 && x <= o.x1 + 3 && z >= o.z0 - 3 && z <= o.z1 + 3) return true;
  }
  return false;
}
function put(key, a, x, z, y, dir) {
  if (!FB[key]) return;
  if (nearAnyDoor(x, z)) return;        // 门口 3 格内一律不放，避免堵门                 // 库里有没这件家具时静默跳过，别让整栋楼崩
  if (inArea(a, x, z)) stamp(FB[key], x, y, z, dir);
}
function fillRow(key, a, x0, x1, z, y, dir, step) {
  step = step || 2;
  for (var x = x0; x <= x1; x += step) put(key, a, x, z, y, dir);
}

// 通用骨架：地毯 + 四角灯 + 两个盆栽。任何房间先铺这层，再叠职能家具
function base(a, y) {
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  put('rug', a, cx - 1, cz - 1, y, 'n');
  put('floor_lamp', a, a.x0 + 2, a.z0 + 2, y, 'n');
  put('floor_lamp', a, a.x1 - 2, a.z1 - 2, y, 'n');
  put('plant_tree', a, a.x0 + 2, a.z1 - 2, y, 'n');
  put('plant_small', a, a.x1 - 2, a.z0 + 2, y, 'n');
}

// 起居室：沙发朝门、对面两把椅子、中间茶几
R.living = function (a, y, doorSide) {
  base(a, y);
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  put('sofa', a, cx - 1, cz - 2, y, 'n');
  put('chair', a, cx - 2, cz + 2, y, 's');
  put('chair', a, cx + 1, cz + 2, y, 's');
  put('tea_table', a, cx - 1, cz, y, 'n');
  put('bookshelf', a, a.x0 + 1, cz - 1, y, 'e');
  put('bookshelf', a, a.x0 + 1, cz + 1, y, 'e');
};

// 餐室：长桌居中、两排椅子、靠墙酒架
R.dining = function (a, y) {
  base(a, y);
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  put('dining_table', a, cx - 2, cz - 1, y, 'n');
  put('chair', a, cx - 2, cz - 3, y, 's');
  put('chair', a, cx, cz - 3, y, 's');
  put('chair', a, cx - 2, cz + 2, y, 'n');
  put('chair', a, cx, cz + 2, y, 'n');
  put('wine_rack', a, a.x1 - 2, cz - 1, y, 'w');
  put('dish_rack', a, a.x0 + 1, cz, y, 'e');
};

// 书房：书桌靠窗、书架两面墙、阅读角
R.study = function (a, y) {
  base(a, y);
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  put('desk', a, cx - 1, a.z0 + 1, y, 's');
  put('chair', a, cx, a.z0 + 3, y, 'n');
  put('bookshelf', a, a.x0 + 1, cz - 2, y, 'e');
  put('bookshelf', a, a.x0 + 1, cz, y, 'e');
  put('chair', a, a.x1 - 3, cz + 2, y, 'w');
  put('candlestick', a, cx + 2, a.z0 + 1, y, 'n');
  put('map_stand', a, a.x1 - 3, a.z0 + 2, y, 'w');
};

// 卧房（不能放床，用地铺+屏风代替）
R.bedchamber = function (a, y) {
  base(a, y);
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  put('floor_bed', a, a.x0 + 2, cz - 1, y, 'e');
  put('screen', a, a.x0 + 5, cz + 1, y, 'n');
  put('wardrobe', a, a.x1 - 2, cz - 1, y, 'w');
  put('cupboard', a, a.x1 - 2, cz + 1, y, 'w');
  put('mirror', a, a.x0 + 2, a.z0 + 1, y, 's');
};

// 议事厅 / 王座厅：王座在一端，两列看台座，中间地毯
R.hall = function (a, y) {
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  put('throne', a, cx - 1, a.z0 + 2, y, 's');
  for (var i = 0; i < 3; i++) {
    put('bleacher', a, a.x0 + 2, cz - 2 + i * 3, y, 'e');
    put('bleacher', a, a.x1 - 5, cz - 2 + i * 3, y, 'w');
  }
  put('rug', a, cx - 1, cz - 1, y, 'n');
  put('statue', a, a.x0 + 2, a.z0 + 2, y, 'n');
  put('statue', a, a.x1 - 4, a.z0 + 2, y, 'n');
  put('chandelier', a, cx - 1, y + 5, cz - 1, 'n');
};

// 库房：箱子堆+货架，中间留叉车道
R.store = function (a, y) {
  for (var x = a.x0 + 2; x <= a.x1 - 3; x += 4) {
    put('chest_pile', a, x, a.z0 + 1, y, 's');
    put('chest_pile', a, x, a.z1 - 2, y, 'n');
  }
  put('wine_rack', a, a.x0 + 1, a.z0 + 4, y, 'n');
  put('smith_stand', a, a.x1 - 3, a.z0 + 4, y, 'n');
};

// 工坊：工作台+铁砧+熔炉+货架
R.workshop = function (a, y) {
  base(a, y);
  put('work_surface', a, a.x0 + 2, a.z0 + 1, y, 's');
  put('smith_stand', a, a.x0 + 2, a.z0 + 4, y, 'n');
  put('furnace_stove', a, a.x1 - 4, a.z1 - 2, y, 'n');
  put('cupboard', a, a.x1 - 2, a.z0 + 1, y, 'w');
  put('chest_pile', a, a.x0 + 1, a.z1 - 3, y, 'n');
};

// 展廊：两侧展柜、中间雕像、尽头钟表架
R.gallery = function (a, y) {
  var cx = Math.floor((a.x0 + a.x1) / 2), cz = Math.floor((a.z0 + a.z1) / 2);
  for (var i = 0; i < 3; i++) {
    put('display_case', a, a.x0 + 2, cz - 3 + i * 3, y, 'e');
    put('display_case', a, a.x1 - 3, cz - 3 + i * 3, y, 'w');
  }
  put('statue', a, cx - 1, cz - 1, y, 'n');
  put('clock_stand', a, cx - 1, a.z0 + 2, y, 's');
  put('lectern', a, a.x0 + 2, a.z0 + 2, y, 'n');
  put('chandelier', a, cx - 1, y + 5, cz - 1, 'n');
};

// 按类型名派发，方便程序里只写字符串
R.byKind = function (kind, a, y, doorSide) {
  var fn = R[kind];
  if (!fn) return false;
  fn(a, y, doorSide);
  return true;
};
