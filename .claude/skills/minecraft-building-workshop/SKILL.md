---
name: minecraft-building-workshop
description: Minecraft 建筑生成与验收（参考图流程 v2 / 文生流程 v3），含可复用库、十一关自动验收、看图工具与全绿样板。
---

# Minecraft 建筑工坊（v2 + v3）

两套流程，**共用一套库与验收**。先选流程，再读对应的 SKILL.md。

| 流程 | 什么时候用 | 读 |
|---|---|---|
| **v2 参考图流程** | 你有参考图、或需求已经明确（"造一座中世纪城堡"） | `v2-reference-workflow/SKILL.md` |
| **v3 文生流程** | 你只有一个词，想让建筑"长"出独特性 | `v3-text-to-building/SKILL.md` |

v3 不是 v2 的替代，是它的**上游**：v3 决定"该有什么、放在哪"，v2 负责"怎么落地、怎么验收"。
拿不准就用 v2；想要不一样的东西就用 v3。

## 先跑这个（验证环境）

```powershell
cd toolkit
node make.js golden-demo.js build-golden.js
node verify.js .\build-golden.js
```

输出 `结论：十一关全过，可以交付。` 说明工具链正常。
`example-city.js` 是早期大示例，**不保证全绿**，只作库用法参考。

## 十一关

| 关 | 检查器 | 内容 |
|---|---|---|
| 1 | harness.js | 坐标越界 / 方块名与属性 / 工程量 / audit |
| 2 | check_voxel.js | 楼梯净空、门洞通透、房间四壁 |
| 3 | walk-check.js | 虚拟玩家（0.6×1.8、跨 1 格）走到每个登记点 |
| 4 | check_density.js | 家具密度、地/墙/顶三色、照明 |
| 5 | check_program.js | 功能室齐全与尺寸（对照 plan 的 needs+why） |
| 6 | check_form.js | 形体意图（必须写 form-target.json + reason） |
| 7 | check_shaft.js | 竖井/塔身不许做成空筒 |
| 8 | check_float.js | 悬空结构（按连通块，吊挂件不误杀） |
| 9 | check_access.js | 门口两侧 3 格 + 楼梯顶口通行 |
| 10 | check_redundant.js | 封闭死空间 / 无用途柱 / 孤立庭院 |
| 11 | check_detail.js | 窗玻璃 / 房间顶露天 / 门框 |

## 目录

```
SKILL.md                  ← 你在读的入口
v2-reference-workflow/    参考图流程
v3-text-to-building/      文生流程
reference/                共享参考资料（排房间/装饰/细节/尺度/名词映射）
toolkit/                  库 + 检查器 + 看图工具 + 样板
building-system.md        怎么写（构造、楼梯、走廊、装饰密度）
visual-review.md          交付前的肉眼复核
audit-kit.md              审计回执格式
```

## 看图工具（验收眼，不是渲染器）

```powershell
cd toolkit
node render3d.js build.js 30 20                       # 外视斜视
node section.js  build.js                             # 每层平面
node cut.js      build.js x 0                         # 垂直剖面（塔/楼梯内部唯一看得见）
node view.js     build.js x y z yaw pitch out.png 75  # 第一人称室内视角
```

## 三条硬规矩

1. **验收是 AI 的活**：`verify.js` 自己跑，跑绿再交；用户只做主观判断。
2. **任何一关挂了改建筑，不改检查器**。
3. **收尾不许新建实体块**：补窗框/窗台会把楼梯井和门洞挡死——这类构件必须在墙体生成阶段做。

## 已知边界

- 圆形平面与"矩形房"检查器冲突：要真圆需把第 4/5 关扩展成能认楔形房，目前未做。
- 第十关偏严：贴墙家具背后、房间转角的实心块容易被判死空间；解法是别砌双墙。
- 检查器只判"能不能用"，判不了"好不好看"；审美靠看图 + 人。
