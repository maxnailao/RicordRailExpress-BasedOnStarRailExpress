// lib/furniture-meta.js —— 家具的"用途 / 适用情境"元数据
// 目的：让后续 AI 知道每件预制件为什么存在、什么时候该用，
//       而不是把 42 件家具当随机装饰撒；也允许按需新建家具，但必须补一条元数据。

var FB_META = {
  chair:        { use: '单人坐具', when: '书桌/餐桌/工作台旁，成对出现' },
  sofa:         { use: '双人坐具', when: '起居室面对茶几与壁炉，靠墙放' },
  bench:        { use: '长凳', when: '玄关换鞋、庭院、宴会侧席' },
  throne:       { use: '主座椅', when: '王座厅/议事厅正位，正对大门，抬高 1 格' },
  bleacher:     { use: '看台座', when: '王座厅两侧、竞技场、讲坛' },
  dining_table: { use: '共餐桌', when: '餐厅正中，椅在长边两侧' },
  desk:         { use: '工作/书写台', when: '书房靠窗、办公靠墙' },
  tea_table:    { use: '矮几', when: '沙发前 1 格，配地毯' },
  bar_counter:  { use: '吧台', when: '厨房与餐厅之间、酒窖' },
  work_surface: { use: '操作台', when: '工坊、厨房备餐区' },
  bookshelf:    { use: '藏书/展示', when: '书房与图书馆沿墙成排，双层更好' },
  wardrobe:     { use: '衣柜', when: '卧室靠门侧墙，不挡床' },
  cupboard:     { use: '储物柜', when: '厨房、储藏、走廊尽头' },
  chest_pile:   { use: '堆叠箱', when: '储藏室、仓库、贸易站' },
  wine_rack:    { use: '酒架', when: '地窖、宴会厅侧墙' },
  smith_stand:  { use: '铁砧工位', when: '军械库、铁匠铺，靠水槽' },
  floor_bed:    { use: '地铺', when: '营房、客房、临时住处（无床方块时替代）' },
  daybed:       { use: '榻', when: '书房/观景房休憩' },
  screen:       { use: '隔断', when: '卧室划分更衣区、门厅挡视线' },
  furnace_stove:{ use: '灶台', when: '厨房与烟道相连处' },
  sink:         { use: '水槽', when: '厨房、浴室、工坊' },
  dish_rack:    { use: '餐具架', when: '餐厅与厨房之间' },
  floor_lamp:   { use: '落地光源', when: '房间四角，补光用' },
  chandelier:   { use: '吊灯', when: '大厅/宴会厅正中，层高 ≥6 格' },
  candlestick:  { use: '小光源', when: '桌面、壁龛、走廊转角' },
  statue:       { use: '雕像座', when: '中庭、门厅对景、轴线终点' },
  fountain:     { use: '水景', when: '中庭中心、庭院交叉口' },
  rug:          { use: '地毯', when: '起居区中心，界定功能范围' },
  plant_small:  { use: '小盆栽', when: '墙角、门侧、窗台' },
  plant_bush:   { use: '灌木盆栽', when: '门厅两侧、庭院边缘' },
  plant_tree:   { use: '观叶树', when: '中庭、大房间角落' },
  plant_stand:  { use: '花架', when: '温室、廊下' },
  mirror:       { use: '镜子', when: '更衣、门厅、浴室' },
  lectern:      { use: '讲台', when: '讲堂、图书馆、仪式厅' },
  display_case: { use: '展柜', when: '展廊、宝库、走廊转折处' },
  clock_stand:  { use: '钟表架', when: '钟楼底层、门厅、书房' },
  map_stand:    { use: '地图架', when: '书房、指挥室、航海主题' },
  railing:      { use: '楼梯扶手', when: '梯段两侧、挑台边缘' },
  baluster:     { use: '栏杆柱', when: '阳台、桥、屋顶女儿墙' },
  door_step:    { use: '门口台阶', when: '门内外高差处（只许往上）' },
  niche:        { use: '壁龛', when: '走廊每 12~16 格的视觉断点' },
  fireplace:    { use: '壁炉', when: '起居室/大厅主墙，正对座位组' }
};

// 按房型给推荐家具（返回 key 列表），供 decorate/room 模板调用
var FB_BY_ROOM = {
  hall: ['statue', 'chandelier', 'bench', 'rug', 'plant_bush'],
  throne: ['throne', 'bleacher', 'statue', 'chandelier', 'rug'],
  banquet: ['dining_table', 'chair', 'chandelier', 'wine_rack', 'rug'],
  council: ['dining_table', 'chair', 'map_stand', 'candlestick'],
  living: ['sofa', 'tea_table', 'rug', 'bookshelf', 'floor_lamp', 'fireplace'],
  dining: ['dining_table', 'chair', 'dish_rack', 'chandelier'],
  kitchen: ['furnace_stove', 'sink', 'work_surface', 'cupboard', 'bar_counter'],
  bedroom: ['floor_bed', 'wardrobe', 'screen', 'rug', 'candlestick', 'mirror'],
  study: ['desk', 'chair', 'bookshelf', 'map_stand', 'floor_lamp'],
  library: ['bookshelf', 'lectern', 'desk', 'chair', 'candlestick'],
  bath: ['sink', 'niche', 'mirror', 'bench', 'plant_small'],
  toilet: ['sink', 'mirror', 'niche'],
  storage: ['chest_pile', 'cupboard', 'barrel_alt', 'candlestick'],
  cellar: ['wine_rack', 'chest_pile', 'candlestick'],
  armory: ['smith_stand', 'chest_pile', 'work_surface', 'cupboard'],
  guard: ['bench', 'chest_pile', 'candlestick', 'armory_alt'],
  workshop: ['work_surface', 'smith_stand', 'cupboard', 'chest_pile'],
  gallery: ['display_case', 'statue', 'rug', 'chandelier', 'niche'],
  view: ['daybed', 'tea_table', 'plant_tree', 'rug'],
  chapel: ['lectern', 'bench', 'statue', 'candlestick', 'chandelier']
};

// 需要新建家具时的登记口：新增后必须补 FB_META，否则第九关的"用途说明"会报缺
function newFurniture(key, def, meta) {
  if (!meta || !meta.use || !meta.when) throw new Error('新家具 ' + key + ' 必须写 use 与 when');
  FB[key] = def;
  FB_META[key] = meta;
  return def;
}

function furnishByRoom(kind) {
  return (FB_BY_ROOM[kind] || []).filter(function (k) { return !!FB[k]; });
}
