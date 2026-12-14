# 工具包（toolkit）

离线工具需要可运行的 Node.js，只用内置模块，无需 npm 依赖。以下命令在 `toolkit/` 目录执行，只运行自己生成或已审阅的构建源码。

## 用于实际项目

```sh
node make.js design.js build.js
node verify.js build.js
```

`design.js` 是设计源码，`build.js` 是带库的输出，不可同名，不能把输出再次交给拼装脚本。适用时按 `form-target.template.json` 和实际设计意图，在构建文件旁写 `<构建名>.form-target.json`，不要抄样板指标。`verify.js` 调用 11 个检查器；退出码为 0 不代表每个子项都实际检查了。因没有对象而跳过、或版本及世界不适用时，按根入口标明，不降低阈值。

## 包内样板与自测

```sh
node make.js golden-demo.js build-golden.js
node verify.js build-golden.js
node ../_selftest/selftest.js
```

`build-golden.form-target.json` 只用于矩形样板堡。`build-city.form-target.json` 只用于环形都城样例（对应 `node make.js example-city.js build-city.js`），不是实际项目默认目标。样板堡是单层且无楼梯，不能用它证明跨层或目标世界的适配性。

## 出图与适用边界

- `node section.js build.js` 输出分层平面，`node cut.js build.js x 0` 输出指定坐标的垂直剖面；`node view.js build.js <x> <y> <z> <yaw> <pitch> [out.png]` 输出近似体素视图。图片为运行结果，不是 ZIP 附件。
- 原资料提到的 `render3d.js` 未随旧包提供，不执行该命令。用目标平台或游戏截图补外视；没有有效替代就标外视未验。
- 旧工具受坐标、版本和体素模型限制；场地、载具、门禁、NPC、跨层及大型整图按目标执行器补测。新增五类规则在根 `SKILL.md` §2C，不能用旧脚本的全零退出码代替。

## 核心库选摘

| 文件 | 提供什么 |
|---|---|
| `lib/core.js` | `stamp()` 旋转贴件、`reserve()`/`mustBeAir()` 保留盒、`wallX/wallZ` 带勒脚与窗的墙、`doorX/doorZ` 门、`stair()` **带宽度的楼梯**、`room()` 矩形房间 |
| `lib/ring.js` | `sectorCells()` 楔形求交、`ringLevel()` 环形层挖房间 |
| `lib/hall.js` | 按建筑常识的一层：环形走廊 + 内外两排房 + 4 个楼梯厅 + `grandDoor()` 大门 |
| `lib/furniture.js` | **42 件家具**预制件，全部按"正面朝北"写，直接 `stamp(FB.chair,x,y,z,'s')` |
| `lib/rooms.js` | **8 套房型模板**：`R.living / dining / study / bedchamber / hall / store / workshop / gallery(area, y)`，按功能区一次摆齐 |

## 检查点怎么登记

```js
WALK_START = { x: 0, y: 65, z: 90 };                     // 进门位置
WALK_POINTS.push({ n: '二层东廊', x: 60, y: 78, z: 0 });  // 必须能走到的地方
```

`lib/hall.js` 已经自动为每层走廊、大门登记。

## 已知边界

- 玩家模型是近似：不模拟 0.5 格缝隙、跳跃曲线、船/水/梯子
- 只管「走不走得通」，不管「好不好看」——审美仍靠人/视觉模型
- `walk-check` 只认登记过的检查点，没登记的房间它不知道


## 库的脾气（实测踩过的坑）

1. **`room()` 会自动开一扇门**：默认开在 +Z 墙中间。不想要就传 `noDoor:true`。
2. **`ext:''` 表示四面都不开窗**（已修：以前空串会被当成 `'ns'` 开满玻璃窗）。
3. **相邻两间房各砌一面墙**：`room()` 的墙在声明框边界上，两块相邻房会重叠一列，门要开两道才通。
   要么让两间房共用同一个 x（或 z）边界，要么用 `doorX/doorZ` 只开一道并接受双墙。
4. **抬高地坪 + 地窖 与第十关天然冲突**：地窖在 y<G 时四面是实心，容易被判成封闭死空间。
   做法：地窖必须有通向厨房/楼梯的开口；地面层做薄壳，不要整层实心。
5. **第十关很严**：房间转角的一块石头、贴墙家具背后的一竖列，四面都是墙就会顺着墙脚连成一大团"死空间"。
   正解不是挖掉（那是事后修补），而是**不要把房间角落砌实**——墙厚 1 格就够，别做双墙夹层。
6. **门洞登记必须与实际挖通一致**：先 `doorX/doorZ` 挖，再 `OPENS.push`；只登记不挖会被第九关抓到。
