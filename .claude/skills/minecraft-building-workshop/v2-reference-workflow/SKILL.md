---
name: minecraft-building-v2-reference-workflow
description: 参考图/需求驱动的 Minecraft 建筑构造流程：功能室推导、库调用、十一关自动验收。
---

# 参考图流程 · v2

先读（路径相对本文件上一级）：

- `../building-system.md` 怎么写（构造 / 楼梯 / 走廊 / 装饰密度）
- `../reference/program.md` 排什么房间（语境 → 需求带 why → 布局）
- `../reference/decoration.md`、`../reference/decor-by-room.md` 怎么装饰
- `../reference/detail-criteria.md` 细节验收标准（窗/门/地墙顶）
- `../reference/architecture-basics.md` 尺度常识
- `../visual-review.md` 交付前怎么判

动手贴 `../toolkit/lib/` 的库；**收尾必须自己跑 `../toolkit/verify.js`**。

## 交付流程（AI 自己跑完再交）

```powershell
cd ../toolkit
node make.js 你的构建.js build-x.js
node verify.js build-x.js      # 十一关，必须 exit 0
```

1. 没过就改构建文件再跑，直到「十一关全过，可以交付」
2. 过了才交付，回复里贴 `verify.js` 的汇总段作为证据
3. 用户只做「好不好看」的主观验收，**不跑命令**

**铁律**：任何一关挂了，改的是建筑程序，不是检查器；没跑过 `verify.js` 就说做好了，等同于没做。

## 可复用库（`../toolkit/lib/`）

| 库 | 内容 |
|---|---|
| `core.js` | 旋转贴件、保留盒、带勒脚的墙、门、带宽度的楼梯、矩形房间 |
| `ring.js` | 楔形求交、环形层 |
| `hall.js` | 环形走廊 + 内外两排房 + 楼梯厅 + 大门 |
| `furniture.js` | **42 件家具**预制件 |
| `rooms.js` | **8 套房型模板**（起居/餐室/书房/卧房/议事/库房/工坊/展廊） |
| `program.js` | **功能室声明与自检**：`plan()` + `declareRoom()` |
| `decor.js` | 按房型做地面/墙面/天花三层装饰 |
| `furniture-meta.js` | 每件家具的用途与适用情境；新建家具必须补 use/when |
| `windowfix.js` | 收尾统一装玻璃并复开门洞（**只准做这两件事**） |

## 功能室怎么写

```js
plan({ climate:'温带', culture:'中世纪要塞', users:'驻军 12 人', scale:'小型',
       needs:[{kind:'hall', count:1, why:'进门集散与议事'}] });
var a = room('宴会厅', 0, 0, 20, 14, G, { h: 10 });
declareRoom('宴会厅', 'banquet', a);
decorate({ x0:a.x0, z0:a.z0, x1:a.x1, z1:a.z1 }, G, 'banquet', { h: 10 });
R.dining({ x0:a.x0, z0:a.z0, x1:a.x1, z1:a.z1 }, G + 1);
```

房型关键字见 `../toolkit/lib/program.js` 的 `PROG_TYPES`
（hall / throne / banquet / kitchen / toilet / bath / bedroom / study / armory / storage / guard / library …）。

## 形体声明（第六关必需）

在构建文件旁写 `form-target.json`：

```json
{ "reason": "方形合院城堡：矩形围墙 + 四角塔，外轮廓圆度天然偏低；不设退台。",
  "outline": 0.8, "terraces": 0, "towerWMax": 0.35 }
```

没写文件或没写 `reason`，第六关直接判不通过（模板见 `../toolkit/form-target.template.json`）。

## 成本

| 项 | 说明 |
|---|---|
| 生成轮次 | 1 次 |
| 截图轮次 | 1 轮（十一关全是离线算，不额外渲染） |
| 程序体积 | + 库（贴一次）+ 每房一行声明 |

## 网站接口

`fill / clear / set / inspectPath / inspectBuilding` 是网站专用施工接口，普通 CLI 需自行适配。
检查器只依赖 `fill / set / clear` 的调用记录。安装本技能不会启动服务器或施工。

## 已知边界（踩过的坑，别重复）

1. **圆形平面与矩形房检查冲突**：第 4/5 关按矩形房统计，圆形需径向楔形房；
   硬加"圆形退台外壳"会与方形主体四角相撞（实测一次挡住 216 个门窗）。
2. **形体核对会被"加裙边"骗过**：方盒外套环形台地能把圆度从 0.70 抬到 0.94，主体还是方的。
   所以第六关只能当粗筛，形体仍要靠 `visual-review.md` 的肉眼复核。
3. **密度口径必须是"可走面积"**：按体积会把家具密度算小一个层高倍，按声明框会被小框骗过；
   现在统一按"有空气的 (x,z) 列数"。
4. **补件要避开门口**：程序化补家具如果不查 `OPENS`，会正好摆在门洞里，第二关当场报错。
5. **收尾新建实体块会挡路**：补窗框/窗台曾把楼梯井与门洞挡死（红关从 1 个变 4 个）。
   窗台与框必须在墙体生成阶段做。
