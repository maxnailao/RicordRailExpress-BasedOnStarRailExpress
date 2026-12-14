// ============================================================================
// lib/furniture.js —— 家具预制件库（42 件 · 纯数据 · 无 require / import）
// ----------------------------------------------------------------------------
// 接口契约：
//   FB.<key> = { name, w, d, h, pal:[...], build:function(b){ b(lx,ly,lz,block) } }
//   - b() 的坐标：lx 向 +X（东），lz 向 +Z（南），ly 自地面 0
//     必须落在 0<=lx<w、0<=lz<d、0<=ly<h 之内（showcase 会逐块校验，越界即 FAIL）
//   - block 只用原版 1.20.1 方块名，可带 [state=value,...]；每件 ≤5 种
//   - 每件都坐在 ly=0 的地面上；吊件（ceiling:true）例外，见下
//
// 朝向约定（框架照这个转，家具自己绝不要处理朝向）：
//   全部按「正面朝北（-Z）」写：坐面/正面/柜门在 lz=0 一侧，
//   靠背、柜背、床头都在 lz=d-1（南）一侧。
//   楼梯的 facing 指「高的那一侧」，所以朝北家具的靠背一律 facing=south；
//   朝北家具的柜门（open=true 的活板门）竖直贴在 facing 的反面，
//   柜体在南边，所以写 facing=north，门板正好压在柜体北脸上。
//   框架（lib/core.js 的 stamp）用 rotOffset + rotState 把整件连 facing 一起转。
//
// 吊件：ceiling:true 表示「顶面对齐天花板」摆放（y = 天花 - h），
//   本地 ly 仍然向上、ly=0 是最低那一格。吊灯里 ly=h-1 是贴天花的一层。
// ============================================================================

var FB = {};

// ============================================================================
// 一、坐具
// ============================================================================

// 单人椅 · 1×2×2 · 榉木座面 + 云杉楼梯靠背
FB.chair = {
  name: '单人椅',
  w: 1, d: 2, h: 2,
  pal: ['oak_slab', 'spruce_stairs'],
  build: function (b) {
    b(0, 0, 0, 'oak_slab[type=bottom]');                    // 坐面（0.5 高）
    b(0, 0, 1, 'spruce_stairs[facing=south,half=bottom]');  // 靠背：高的一侧朝南（背面）
    b(0, 1, 1, 'oak_slab[type=bottom]');                    // 靠背顶横板（1.5）
  }
};

// 双人沙发 · 2×2×2 · 木靠背框 + 白羊毛软垫
FB.sofa = {
  name: '双人沙发',
  w: 2, d: 2, h: 2,
  pal: ['oak_slab', 'dark_oak_planks', 'white_wool'],
  build: function (b) {
    for (var x = 0; x < 2; x++) b(x, 0, 0, 'oak_slab[type=bottom]');    // 坐垫
    for (var x2 = 0; x2 < 2; x2++) b(x2, 0, 1, 'dark_oak_planks');      // 靠背木框
    for (var x3 = 0; x3 < 2; x3++) b(x3, 1, 1, 'white_wool');           // 靠背软垫
  }
};

// 三人长凳 · 3×2×2 · 条形座面 + 低靠背
FB.bench = {
  name: '三人长凳',
  w: 3, d: 2, h: 2,
  pal: ['oak_slab', 'spruce_stairs'],
  build: function (b) {
    var x;
    for (x = 0; x < 3; x++) b(x, 0, 0, 'oak_slab[type=bottom]');                    // 座面
    for (x = 0; x < 3; x++) b(x, 0, 1, 'spruce_stairs[facing=south,half=bottom]');  // 靠背下段
    for (x = 0; x < 3; x++) b(x, 1, 1, 'oak_slab[type=bottom]');                    // 靠背顶板
  }
};

// 王座 · 2×2×3 · 石英座 + 红羊毛靠垫 + 金冠（主题色：白石/深木/红/金）
FB.throne = {
  name: '王座',
  w: 2, d: 2, h: 3,
  pal: ['quartz_block', 'dark_oak_planks', 'red_wool', 'gold_block', 'red_carpet'],
  build: function (b) {
    var x;
    for (x = 0; x < 2; x++) b(x, 0, 0, 'quartz_block');    // 座箱
    for (x = 0; x < 2; x++) b(x, 0, 1, 'dark_oak_planks'); // 背板下段
    for (x = 0; x < 2; x++) b(x, 1, 1, 'red_wool');        // 靠垫
    for (x = 0; x < 2; x++) b(x, 2, 1, 'gold_block');      // 金冠
    for (x = 0; x < 2; x++) b(x, 1, 0, 'red_carpet');      // 座垫
  }
};

// 台阶式看台座 · 4×3×2 · 三级递升（0.5 / 1.0 / 1.5）
FB.bleacher = {
  name: '台阶式看台座',
  w: 4, d: 3, h: 2,
  pal: ['oak_slab', 'spruce_planks'],
  build: function (b) {
    var x;
    for (x = 0; x < 4; x++) b(x, 0, 0, 'oak_slab[type=bottom]');   // 前排 0.5
    for (x = 0; x < 4; x++) b(x, 0, 1, 'spruce_planks');           // 中排 1.0
    for (x = 0; x < 4; x++) b(x, 0, 2, 'spruce_planks');           // 后排座箱
    for (x = 0; x < 4; x++) b(x, 1, 2, 'oak_slab[type=bottom]');   // 后排座面 1.5
  }
};

// ============================================================================
// 二、桌台
// ============================================================================

// 餐桌 · 4×2×2 · 四角深木栅栏腿 + 4×2 半砖台面（台面高 1.5）
FB.dining_table = {
  name: '餐桌',
  w: 4, d: 2, h: 2,
  pal: ['dark_oak_fence', 'oak_slab'],
  build: function (b) {
    b(0, 0, 0, 'dark_oak_fence'); b(3, 0, 0, 'dark_oak_fence');   // 腿
    b(0, 0, 1, 'dark_oak_fence'); b(3, 0, 1, 'dark_oak_fence');
    var x, z;
    for (x = 0; x < 4; x++) for (z = 0; z < 2; z++) b(x, 1, z, 'oak_slab[type=bottom]'); // 台面
  }
};

// 书桌 · 3×1×2 · 两条栅栏腿 + 中间一个桶当抽屉
FB.desk = {
  name: '书桌',
  w: 3, d: 1, h: 2,
  pal: ['spruce_fence', 'barrel', 'oak_slab'],
  build: function (b) {
    b(0, 0, 0, 'spruce_fence'); b(2, 0, 0, 'spruce_fence');   // 腿
    b(1, 0, 0, 'barrel[facing=north]');                       // 抽屉（正面朝北）
    for (var x = 0; x < 3; x++) b(x, 1, 0, 'oak_slab[type=bottom]');  // 桌面
  }
};

// 圆茶几 · 3×3×2 · 十字柱身 + 九宫格削角近似圆（四角空）
FB.tea_table = {
  name: '圆茶几',
  w: 3, d: 3, h: 2,
  pal: ['oak_planks', 'oak_slab'],
  build: function (b) {
    var pts = [[1, 1], [1, 0], [0, 1], [2, 1], [1, 2]];   // 中心 + 四边中点 = 十字
    var i, p;
    for (i = 0; i < pts.length; i++) { p = pts[i]; b(p[0], 0, p[1], 'oak_planks'); }   // 柱身
    for (i = 0; i < pts.length; i++) { p = pts[i]; b(p[0], 1, p[1], 'oak_slab[type=bottom]'); } // 台面
  }
};

// 吧台 · 3×1×2 · 深木柜体 + 石英台面 + 一端酒桶
FB.bar_counter = {
  name: '吧台',
  w: 3, d: 1, h: 2,
  pal: ['dark_oak_planks', 'barrel', 'quartz_slab'],
  build: function (b) {
    b(0, 0, 0, 'dark_oak_planks'); b(1, 0, 0, 'dark_oak_planks');
    b(2, 0, 0, 'barrel[facing=north]');                       // 端头酒桶
    for (var x = 0; x < 3; x++) b(x, 1, 0, 'quartz_slab[type=bottom]');
  }
};

// 工作台面 · 3×1×2 · 石墩 + 石台面 + 中间工具桶
FB.work_surface = {
  name: '工作台面',
  w: 3, d: 1, h: 2,
  pal: ['stone_bricks', 'barrel', 'smooth_stone_slab'],
  build: function (b) {
    b(0, 0, 0, 'stone_bricks'); b(2, 0, 0, 'stone_bricks');
    b(1, 0, 0, 'barrel[facing=north]');
    for (var x = 0; x < 3; x++) b(x, 1, 0, 'smooth_stone_slab[type=bottom]');
  }
};

// ============================================================================
// 三、收纳
// ============================================================================

// 书架 · 2×1×3 · 深木板底座 + 双层书架 + 石英顶檐（整套书城都用石英压边）；1 格深，两侧都见书（双面可用）
FB.bookshelf = {
  name: '书架',
  w: 2, d: 1, h: 3,
  pal: ['dark_oak_planks', 'bookshelf', 'quartz_slab'],
  build: function (b) {
    var x;
    for (x = 0; x < 2; x++) b(x, 0, 0, 'dark_oak_planks');          // 底箱
    for (x = 0; x < 2; x++) b(x, 1, 0, 'bookshelf');                // 书层
    for (x = 0; x < 2; x++) b(x, 2, 0, 'quartz_slab[type=bottom]'); // 顶檐
  }
};

// 衣柜 · 2×2×4 · 柜体占南 1 格深，北侧一整片活板门当柜门（占地 2×2 含门板）
FB.wardrobe = {
  name: '衣柜',
  w: 2, d: 2, h: 4,
  pal: ['spruce_planks', 'spruce_trapdoor', 'dark_oak_planks'],
  build: function (b) {
    var x, y;
    for (x = 0; x < 2; x++) for (y = 0; y < 3; y++) b(x, y, 1, 'spruce_planks');                              // 柜体
    for (x = 0; x < 2; x++) for (y = 0; y < 3; y++) b(x, y, 0, 'spruce_trapdoor[open=true,facing=north,half=bottom]'); // 柜门
    for (x = 0; x < 2; x++) b(x, 3, 1, 'dark_oak_planks');       // 顶冠
  }
};

// 橱柜 · 2×2×3 · 两层柜 + 2×2 石英台面（台面略出檐 1 格）
FB.cupboard = {
  name: '橱柜',
  w: 2, d: 2, h: 3,
  pal: ['spruce_planks', 'spruce_trapdoor', 'quartz_slab'],
  build: function (b) {
    var x, y, z;
    for (x = 0; x < 2; x++) for (y = 0; y < 2; y++) b(x, y, 1, 'spruce_planks');
    for (x = 0; x < 2; x++) for (y = 0; y < 2; y++) b(x, y, 0, 'spruce_trapdoor[open=true,facing=north,half=bottom]');
    for (x = 0; x < 2; x++) for (z = 0; z < 2; z++) b(x, 2, z, 'quartz_slab[type=bottom]');
  }
};

// 箱子堆 · 2×2×2 · 底层四只单箱、上层两只箱 + 一只立桶
FB.chest_pile = {
  name: '箱子堆',
  w: 2, d: 2, h: 2,
  pal: ['chest', 'barrel'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 2; x++) for (z = 0; z < 2; z++) b(x, 0, z, 'chest[facing=north,type=single]');
    for (x = 0; x < 2; x++) b(x, 1, 1, 'chest[facing=north,type=single]');
    b(0, 1, 0, 'barrel[facing=up]');
  }
};

// 酒架 · 2×1×3 · 木底座 + 两只横放酒桶 + 顶板
FB.wine_rack = {
  name: '酒架',
  w: 2, d: 1, h: 3,
  pal: ['dark_oak_planks', 'barrel', 'oak_slab'],
  build: function (b) {
    var x;
    for (x = 0; x < 2; x++) b(x, 0, 0, 'dark_oak_planks');
    for (x = 0; x < 2; x++) b(x, 1, 0, 'barrel[facing=north]');       // 横放酒桶
    for (x = 0; x < 2; x++) b(x, 2, 0, 'oak_slab[type=bottom]');      // 顶板
  }
};

// 铁砧工具台 · 2×2×2 · 石砧台 + 铁砧，旁边锻造台 + 砂轮，后排工具桶
FB.smith_stand = {
  name: '铁砧工具台',
  w: 2, d: 2, h: 2,
  pal: ['stone_bricks', 'anvil', 'smithing_table', 'grindstone', 'barrel'],
  build: function (b) {
    b(0, 0, 0, 'stone_bricks');                        // 砧台
    b(0, 1, 0, 'anvil[facing=north]');                 // 铁砧
    b(1, 0, 0, 'smithing_table');                      // 锻造台
    b(1, 1, 0, 'grindstone[face=floor,facing=north]'); // 砂轮
    b(0, 0, 1, 'barrel[facing=north]');                // 工具桶
  }
};

// ============================================================================
// 四、卧具（全程不用床）
// ============================================================================

// 地铺 · 2×3×2 · 木床板 + 羊毛枕 + 白地毯褥（地毯直接压在地板面上）
FB.floor_bed = {
  name: '地铺',
  w: 2, d: 3, h: 2,
  pal: ['oak_planks', 'white_wool', 'white_carpet'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 2; x++) for (z = 0; z < 3; z++) b(x, 0, z, 'oak_planks');   // 床板
    for (x = 0; x < 2; x++) b(x, 1, 0, 'white_wool');                            // 枕
    for (x = 0; x < 2; x++) for (z = 1; z < 3; z++) b(x, 1, z, 'white_carpet');  // 褥
  }
};

// 榻 · 3×2×2 · 深木榻身 + U 形羊毛扶手/靠背 + 中间白地毯
FB.daybed = {
  name: '榻',
  w: 3, d: 2, h: 2,
  pal: ['dark_oak_planks', 'white_wool', 'white_carpet'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 3; x++) for (z = 0; z < 2; z++) b(x, 0, z, 'dark_oak_planks');  // 榻身
    b(0, 1, 0, 'white_wool'); b(2, 1, 0, 'white_wool');   // 两侧扶手
    b(1, 1, 0, 'white_carpet');                            // 中垫
    for (x = 0; x < 3; x++) b(x, 1, 1, 'white_wool');      // 靠背
  }
};

// 屏风 · 3×1×3 · 木框 + 中间白羊毛纸面
FB.screen = {
  name: '屏风',
  w: 3, d: 1, h: 3,
  pal: ['dark_oak_planks', 'white_wool', 'oak_slab'],
  build: function (b) {
    var x;
    for (x = 0; x < 3; x++) b(x, 0, 0, 'dark_oak_planks');           // 底座
    b(0, 1, 0, 'dark_oak_planks'); b(2, 1, 0, 'dark_oak_planks');    // 侧框
    b(1, 1, 0, 'white_wool');                                        // 纸面
    for (x = 0; x < 3; x++) b(x, 2, 0, 'oak_slab[type=bottom]');     // 顶框
  }
};

// ============================================================================
// 五、餐厨
// ============================================================================

// 熔炉灶台 · 3×1×2 · 两炉一烟熏炉朝北 + 石台面
FB.furnace_stove = {
  name: '熔炉灶台',
  w: 3, d: 1, h: 2,
  pal: ['furnace', 'smoker', 'smooth_stone_slab'],
  build: function (b) {
    b(0, 0, 0, 'furnace[facing=north]');
    b(1, 0, 0, 'furnace[facing=north]');
    b(2, 0, 0, 'smoker[facing=north]');
    for (var x = 0; x < 3; x++) b(x, 1, 0, 'smooth_stone_slab[type=bottom]');
  }
};

// 水池 · 2×1×2 · 石英台 + 盛水炼药锅
FB.sink = {
  name: '水池',
  w: 2, d: 1, h: 2,
  pal: ['quartz_block', 'water_cauldron', 'quartz_slab'],
  build: function (b) {
    b(0, 0, 0, 'quartz_block'); b(1, 0, 0, 'quartz_block');
    b(0, 1, 0, 'water_cauldron');                 // 水槽
    b(1, 1, 0, 'quartz_slab[type=bottom]');       // 台面
  }
};

// 餐具架 · 2×2×3 · 深木餐边柜 + 后立板上的木搁板，前面摆陶罐与餐具桶
FB.dish_rack = {
  name: '餐具架',
  w: 2, d: 2, h: 3,
  pal: ['dark_oak_planks', 'decorated_pot', 'barrel', 'oak_slab'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 2; x++) for (z = 0; z < 2; z++) b(x, 0, z, 'dark_oak_planks');  // 柜体
    for (x = 0; x < 2; x++) b(x, 1, 1, 'dark_oak_planks');                        // 后立板
    for (x = 0; x < 2; x++) b(x, 2, 1, 'oak_slab[type=bottom]');                  // 后搁板
    b(0, 1, 0, 'decorated_pot');                                                  // 陶罐
    b(1, 1, 0, 'barrel[facing=north]');                                           // 餐具桶
  }
};

// ============================================================================
// 六、装饰
// ============================================================================

// 落地灯 · 1×1×4 · 石英底座 + 双段灯杆 + 灯笼
FB.floor_lamp = {
  name: '落地灯',
  w: 1, d: 1, h: 4,
  pal: ['quartz_block', 'dark_oak_fence', 'lantern'],
  build: function (b) {
    b(0, 0, 0, 'quartz_block');        // 底座
    b(0, 1, 0, 'dark_oak_fence');      // 灯杆
    b(0, 2, 0, 'dark_oak_fence');
    b(0, 3, 0, 'lantern[hanging=false]');  // 灯
  }
};

// 吊灯 · 3×3×2 · ceiling:true（顶面贴天花）· 十字五盏：上面一层锁链、下面一层吊灯笼
FB.chandelier = {
  name: '吊灯',
  w: 3, d: 3, h: 2,
  ceiling: true,
  pal: ['chain', 'lantern'],
  build: function (b) {
    var pts = [[1, 1], [0, 1], [2, 1], [1, 0], [1, 2]];
    var i, p;
    for (i = 0; i < pts.length; i++) { p = pts[i]; b(p[0], 1, p[1], 'chain[axis=y]'); }            // 贴天花的链
    for (i = 0; i < pts.length; i++) { p = pts[i]; b(p[0], 0, p[1], 'lantern[hanging=true]'); }     // 吊灯笼
  }
};

// 烛台 · 1×1×3 · 石英座 + 木柱 + 白蜡烛
FB.candlestick = {
  name: '烛台',
  w: 1, d: 1, h: 3,
  pal: ['smooth_quartz', 'dark_oak_fence', 'white_candle'],
  build: function (b) {
    b(0, 0, 0, 'smooth_quartz');                        // 座
    b(0, 1, 0, 'dark_oak_fence');                       // 柱
    b(0, 2, 0, 'white_candle[candles=1,lit=true]');     // 烛
  }
};

// 雕像座 · 2×2×4 · 石基 + 石英台 + 石英雕像 + 金冠
FB.statue = {
  name: '雕像座',
  w: 2, d: 2, h: 4,
  pal: ['stone_bricks', 'smooth_quartz', 'quartz_block', 'gold_block'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 2; x++) for (z = 0; z < 2; z++) b(x, 0, z, 'stone_bricks');      // 基座
    for (x = 0; x < 2; x++) for (z = 0; z < 2; z++) b(x, 1, z, 'smooth_quartz');     // 台
    b(0, 2, 0, 'quartz_block');    // 雕像
    b(0, 3, 0, 'gold_block');      // 冠
  }
};

// 喷泉小件 · 3×3×3 · 石砌水池 + 中心水柱 + 海晶灯
FB.fountain = {
  name: '喷泉小件',
  w: 3, d: 3, h: 3,
  pal: ['stone_bricks', 'water', 'quartz_block', 'sea_lantern'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 3; x++) for (z = 0; z < 3; z++) {
      b(x, 0, z, (x === 1 && z === 1) ? 'water' : 'stone_bricks');   // 池底
    }
    b(1, 1, 1, 'quartz_block');     // 中心水柱
    b(1, 2, 1, 'sea_lantern');      // 顶灯
  }
};

// 地毯 · 3×3×1 · 红毯包边 + 白毯心
FB.rug = {
  name: '地毯',
  w: 3, d: 3, h: 1,
  pal: ['red_carpet', 'white_carpet'],
  build: function (b) {
    for (var x = 0; x < 3; x++) for (var z = 0; z < 3; z++) {
      b(x, 0, z, (x === 1 && z === 1) ? 'white_carpet' : 'red_carpet');
    }
  }
};

// 盆栽·小 · 1×1×2 · 花盆 + 橡树叶
FB.plant_small = {
  name: '盆栽·小',
  w: 1, d: 1, h: 2,
  pal: ['flower_pot', 'oak_leaves'],
  build: function (b) {
    b(0, 0, 0, 'flower_pot');
    b(0, 1, 0, 'oak_leaves[persistent=true]');
  }
};

// 盆栽·垂枝 · 1×1×3 · 花盆 + 双层杜鹃叶
FB.plant_bush = {
  name: '盆栽·垂枝',
  w: 1, d: 1, h: 3,
  pal: ['flower_pot', 'azalea_leaves', 'flowering_azalea_leaves'],
  build: function (b) {
    b(0, 0, 0, 'flower_pot');
    b(0, 1, 0, 'azalea_leaves[persistent=true]');
    b(0, 2, 0, 'flowering_azalea_leaves[persistent=true]');
  }
};

// 盆栽·树 · 1×1×4 · 花盆 + 两段木干 + 树冠
FB.plant_tree = {
  name: '盆栽·树',
  w: 1, d: 1, h: 4,
  pal: ['flower_pot', 'dark_oak_fence', 'oak_leaves'],
  build: function (b) {
    b(0, 0, 0, 'flower_pot');
    b(0, 1, 0, 'dark_oak_fence');   // 干
    b(0, 2, 0, 'dark_oak_fence');
    b(0, 3, 0, 'oak_leaves[persistent=true]');
  }
};

// 花架 · 2×1×4 · 木架两层 + 两盆 + 一株树冠
FB.plant_stand = {
  name: '花架',
  w: 2, d: 1, h: 4,
  pal: ['dark_oak_planks', 'flower_pot', 'oak_leaves'],
  build: function (b) {
    var x, y;
    for (x = 0; x < 2; x++) for (y = 0; y < 2; y++) b(x, y, 0, 'dark_oak_planks');   // 架体
    b(0, 2, 0, 'flower_pot'); b(1, 2, 0, 'flower_pot');
    b(1, 3, 0, 'oak_leaves[persistent=true]');
  }
};

// 镜子 · 3×1×3 · 石英框 + 玻璃板镜面（四面都接 → 整片镜面，框架转 90° 也不会变成玻璃柱）
FB.mirror = {
  name: '镜子',
  w: 3, d: 1, h: 3,
  pal: ['quartz_block', 'glass_pane'],
  build: function (b) {
    var x;
    for (x = 0; x < 3; x++) b(x, 0, 0, 'quartz_block');           // 底座
    b(0, 1, 0, 'quartz_block'); b(2, 1, 0, 'quartz_block');       // 左右框
    b(1, 1, 0, 'glass_pane[east=true,north=true,south=true,west=true]');  // 镜面
    for (x = 0; x < 3; x++) b(x, 2, 0, 'quartz_block');           // 顶框
  }
};

// 讲台 · 2×1×2 · 深木台座 + 讲桌 + 侧边石英台板
FB.lectern = {
  name: '讲台',
  w: 2, d: 1, h: 2,
  pal: ['dark_oak_planks', 'lectern', 'quartz_slab'],
  build: function (b) {
    b(0, 0, 0, 'dark_oak_planks'); b(1, 0, 0, 'dark_oak_planks');   // 台座
    b(0, 1, 0, 'quartz_slab[type=bottom]');                          // 台板
    b(1, 1, 0, 'lectern[facing=north,has_book=true]');               // 讲桌（正面朝北）
  }
};

// 展柜 · 2×3×3 · 木底柜 + 陶罐 + 石英背板 + 玻璃前脸 + 石英顶
FB.display_case = {
  name: '展柜',
  w: 2, d: 3, h: 3,
  pal: ['dark_oak_planks', 'decorated_pot', 'quartz_block', 'glass_pane', 'quartz_slab'],
  build: function (b) {
    var x, z;
    for (x = 0; x < 2; x++) for (z = 0; z < 3; z++) b(x, 0, z, 'dark_oak_planks');   // 底柜
    for (x = 0; x < 2; x++) b(x, 1, 0, 'glass_pane[east=true,north=true,south=true,west=true]');  // 前玻璃
    for (x = 0; x < 2; x++) b(x, 1, 1, 'decorated_pot');                              // 展品
    for (x = 0; x < 2; x++) b(x, 1, 2, 'quartz_block');                               // 背板
    for (x = 0; x < 2; x++) for (z = 0; z < 3; z++) b(x, 2, z, 'quartz_slab[type=bottom]'); // 顶
  }
};

// 钟表架 · 3×1×4 · 深木座 + 石英表盘 + 金指针心 + 木顶檐（呼应钟盘主题）
FB.clock_stand = {
  name: '钟表架',
  w: 3, d: 1, h: 4,
  pal: ['dark_oak_planks', 'quartz_block', 'gold_block', 'oak_slab'],
  build: function (b) {
    var x;
    for (x = 0; x < 3; x++) b(x, 0, 0, 'dark_oak_planks');    // 基座
    for (x = 0; x < 3; x++) b(x, 1, 0, 'quartz_block');       // 表盘下
    b(0, 2, 0, 'quartz_block');
    b(1, 2, 0, 'gold_block');                                 // 指针心
    b(2, 2, 0, 'quartz_block');
    for (x = 0; x < 3; x++) b(x, 3, 0, 'oak_slab[type=bottom]'); // 顶檐
  }
};

// 地图架 · 2×1×2 · 书架当图册柜 + 制图台 + 石英台板
FB.map_stand = {
  name: '地图架',
  w: 2, d: 1, h: 2,
  pal: ['bookshelf', 'cartography_table', 'quartz_slab'],
  build: function (b) {
    b(0, 0, 0, 'bookshelf'); b(1, 0, 0, 'bookshelf');          // 图册柜
    b(0, 1, 0, 'cartography_table');                            // 制图台
    b(1, 1, 0, 'quartz_slab[type=bottom]');
  }
};

// ============================================================================
// 七、结构件
// ============================================================================

// 楼梯扶手 · 1×4×3 · 两段栅栏 + 端柱半砖压顶（可接楼梯边，框架按需旋转/拼接）
FB.railing = {
  name: '楼梯扶手',
  w: 1, d: 4, h: 3,
  pal: ['dark_oak_fence', 'oak_slab'],
  build: function (b) {
    var z;
    for (z = 0; z < 4; z++) b(0, 0, z, 'dark_oak_fence');           // 立柱列
    for (z = 0; z < 4; z++) b(0, 1, z, 'dark_oak_fence');           // 扶手
    b(0, 2, 0, 'oak_slab[type=bottom]');                           // 端柱头
    b(0, 2, 3, 'oak_slab[type=bottom]');
  }
};

// 栏杆柱 · 1×1×3 · 石础 + 木柱 + 石英柱头
FB.baluster = {
  name: '栏杆柱',
  w: 1, d: 1, h: 3,
  pal: ['stone_bricks', 'dark_oak_fence', 'quartz_slab'],
  build: function (b) {
    b(0, 0, 0, 'stone_bricks');        // 础
    b(0, 1, 0, 'dark_oak_fence');      // 柱身
    b(0, 2, 0, 'quartz_slab[type=bottom]'); // 柱头
  }
};

// 门口台阶 · 3×2×1 · 外一阶半砖 + 内一阶石英（门那一侧是高的一阶）
FB.door_step = {
  name: '门口台阶',
  w: 3, d: 2, h: 1,
  pal: ['quartz_slab', 'smooth_quartz'],
  build: function (b) {
    var x;
    for (x = 0; x < 3; x++) b(x, 0, 0, 'quartz_slab[type=bottom]');  // 外阶 0.5
    for (x = 0; x < 3; x++) b(x, 0, 1, 'smooth_quartz');              // 内阶 1.0
  }
};

// 壁龛 · 3×2×3 · 石英背板 + 三面框 + 龛内灯笼
FB.niche = {
  name: '壁龛',
  w: 3, d: 2, h: 3,
  pal: ['quartz_block', 'lantern'],
  build: function (b) {
    var x, y;
    for (x = 0; x < 3; x++) for (y = 0; y < 3; y++) b(x, y, 1, 'quartz_block');   // 背板
    for (x = 0; x < 3; x++) b(x, 0, 0, 'quartz_block');                            // 龛底
    b(0, 1, 0, 'quartz_block'); b(2, 1, 0, 'quartz_block');                        // 左右壁
    b(1, 1, 0, 'lantern[hanging=false]');                                          // 龛灯
    for (x = 0; x < 3; x++) b(x, 2, 0, 'quartz_block');                            // 龛顶
  }
};

// 拱形壁炉 · 3×2×4 · 石砌烟囱背板 + 炉膛 + 倒扣楼梯拱肩 + 营火
FB.fireplace = {
  name: '拱形壁炉',
  w: 3, d: 2, h: 4,
  pal: ['stone_bricks', 'stone_brick_stairs', 'campfire'],
  build: function (b) {
    var x, y;
    for (x = 0; x < 3; x++) for (y = 0; y < 4; y++) b(x, y, 1, 'stone_bricks');   // 烟囱背板
    for (x = 0; x < 3; x++) b(x, 0, 0, 'stone_bricks');                            // 炉台
    b(0, 1, 0, 'stone_bricks'); b(2, 1, 0, 'stone_bricks');                        // 侧柱
    b(0, 2, 0, 'stone_bricks'); b(2, 2, 0, 'stone_bricks');
    b(1, 1, 0, 'campfire[facing=north,lit=true]');                                 // 火
    b(0, 3, 0, 'stone_brick_stairs[facing=east,half=top]');                        // 拱肩（左）
    b(2, 3, 0, 'stone_brick_stairs[facing=west,half=top]');                        // 拱肩（右）
    b(1, 3, 0, 'stone_bricks');                                                    // 拱心
  }
};
