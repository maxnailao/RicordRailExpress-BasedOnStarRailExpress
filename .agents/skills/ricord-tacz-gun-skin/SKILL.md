---
name: ricord-tacz-gun-skin
description: >-
  End-to-end runbook and automation tooling for importing TaCZ Bedrock 3D gun skins
  (geo models, animations, display offsets, textures, icons, and sound effects) into
  RicordRailExpress via TACZ-ForRicordRailExpress (`com.tacz.guns.rreskin`). Use this
  skill whenever adding a new TaCZ gun skin (revolver or other skinnable weapon) to
  RicordRailExpress, converting a TaCZ gun pack or Blockbench model into an RRE skin,
  tuning first-person / third-person / warehouse 3D preview poses, configuring gun SFX
  toggles, or excluding command-only skins from the Mythic Shop.
---

# RicordRailExpress TaCZ 枪皮导入指南 (`ricord-tacz-gun-skin`)

本 Skill 规范将 TaCZ / Blockbench Bedrock 骨骼枪械模型与动画接入 **RicordRailExpress**（依托 **`TACZ-ForRicordRailExpress`** 的 `com.tacz.guns.rreskin` 子系统）的完整标准流程，确保零编译期强依赖、一/三人称动作完整对齐、仓库 3D 小人预览正常、枪声开关按 TaCZ 枪皮精准显示。

> 详细原理与排障请按需查阅：
> - 架构与双模组桥接：[references/architecture.md](./references/architecture.md)
> - 骨骼节点、动画片段与音效规范：[references/model-and-animation-spec.md](./references/model-and-animation-spec.md)
> - 常见问题与踩坑清单：[references/troubleshooting.md](./references/troubleshooting.md)

---

## 前置检查清单

在动手导入前，向用户确认以下信息（若用户未说明，先明确默认值再执行）：

1. **皮肤 ID 与武器大类**：
   - `skinId`：全小写下划线，如 `revolver_<name>`（例如 `revolver_rsh12`）。
   - `skinType`：对应 `SkinableItem#getItemSkinType()`，左轮系列为 `"revolver"`（注意：沙漠之鹰 `"desert_eagle"` 与双枪 `"dual_pistol"` 已独立拆分，不会套用左轮皮肤）。
2. **显示名称、描述与品质颜色**：
   - 品质色枚举（`ItemSkinManager.QualityColor`）：白 `0xFFEEEEEE` / 绿 `0xFF33FF55` / 蓝 `0xFFAAAAFF` / 紫 `0xFFAA55FF` / 橙 `0xFFFFAA55` / 红（神话）`0xFFFF3F3F` / 传承 `0xFF8B7A2E`。
3. **获取渠道**：
   - 是否上架神话商店？若为**指令限定 / 测试期皮肤**，必须加入神话商店排除清单（见步骤 4）。
4. **素材来源**：
   - Bedrock Geo（`.geo.json`）、动画（`.animation.json`）、Display 偏移卡（`.display.json`）、3D 贴图（`.png`）、2D 图标（`_icon.png`）及音效（`*.ogg`）。

---

## 标准导入步骤

### 步骤 1：校验并整理模型与动画素材
查阅 [references/model-and-animation-spec.md](./references/model-and-animation-spec.md)，核对：
- Geo 模型包含定位节点：`idle_view`、`thirdperson_hand`、`ground`、`fixed`、`righthand_pos`、`lefthand_pos`；左轮若含机械弹巢动画，保持 `cylinder_crane` / `cy_base` / `loader_and_round` 命名一致。
- 动画文件包含推荐片段：`static_idle`、`idle`、`draw`、`melee_3`（或 `shoot`）、`reload`、`inspect` 以及移动层（`walk_forward` / `walk_backward` / `walk_sideway` / `run_start` / `run` / `run_end`）。
- 射击动画建议删除前摇，保证开火瞬间立即触发枪口上抬。

### 步骤 2：一键迁移并生成资源文件
使用附带脚本 [scripts/import_tacz_gun_skin.py](./scripts/import_tacz_gun_skin.py)（或在理解其规则后手工维护对应文件）：

```bash
python scripts/import_tacz_gun_skin.py \
  --tacz-root <TACZ-ForRicordRailExpress根目录> \
  --src-dir <素材源目录> \
  --skin-id revolver_mygun \
  --skin-type revolver \
  --sound-folder mygun \
  --shoot-sound rsh12_shoot \
  --name-zh "示例左轮" \
  --desc-zh "皮肤简介文案" \
  --name-en "Example Revolver" \
  --desc-en "Skin description"
```

脚本会自动完成并校验以下 7 类资源写入（模板见 [examples/](./examples/)）：
1. `assets/tacz/rre_skins/skins.json`：追加或更新皮肤清单条目（含 `id`、`type`、`geo`、`anim`、`display`、`thirdPerson: "node"`、`shootSound`）。
2. `assets/tacz/rre_skins/geo/<skinId>.json`：写入 Geo 并规范 `description.identifier = "geometry.<skinId>"`。
3. `assets/tacz/rre_skins/anim/<skinId>.animation.json`：写入动画并将 `sound_effects` 命名空间重映射为 `tacz:<soundFolder>/...`。
4. `assets/tacz/rre_skins/display/<skinId>.json`：写入 `display_offset` / `transform.scale` / `transforms` 配置。
5. `assets/tacz/sounds/<soundFolder>/*.ogg` 与 `assets/tacz/sounds.json`：复制音频并合并声音事件（保留原 `gun` / `target_block_hit` 条目）。
6. `assets/starrailexpress/textures/item/skins/<type>/<skinId>.png` 与 `<skinId>_icon.png` + `assets/starrailexpress/models/item/skins/<type>/<skinId>.json` 与 `<skinId>_in_hand.json`（供 RRE `SkinAssetIndex` 自动发现并渲染背包/商店 2D 图标）。
7. `assets/tacz/lang/zh_cn.json` 与 `en_us.json`：写入 `screen.sre.skins.<type>.<skinId>.name` 与 `.desc`。

### 步骤 3：在 `RreSkinRegistry` 注册皮肤
编辑 `TACZ-ForRicordRailExpress/src/main/java/com/tacz/guns/rreskin/RreSkinRegistry.java`，在 `init()` 中追加一行注册：

```java
registerBedrockSkin(
        "revolver",
        "revolver_mygun",
        QUALITY_RED_UNBELIEVABLE,
        "示例左轮",
        "皮肤简介文案"
);
```

- 注册后会自动完成：
  - 软反射注册到 RRE `ItemSkinManager.registerACustomSkin(...)` 与 `CS2SkinInfo`；
  - `RreSkinRegistry.isTaczGunSkin(...)` 自动识别该皮肤为 TaCZ 枪皮，仓库预览舱底部自动在该皮肤上显示 **`[卸下/装备] [贴纸] [枪声:开/关]`** 三按钮；
  - 无需修改 RRE 任何代码即可在图鉴、仓库预览（含 3D 小人双手持枪 + 转枪展示）、游戏内第一/第三人称与多人视角完整生效。

### 步骤 4：（可选）移出神话商店 / 每日商店
如果该皮肤为**红品质（神话 `0xFFFF3F3F`）但暂不开放神话商店兑换**（仅限指令发放），在 `RicordRailExpress` 中将 `"<type>/<skinId>"` 加入以下 3 处排除集合：
1. `org.agmas.noellesroles.client.screen.CS2ShopScreen#MYTH_EXCLUDED`（同时过滤旧版 `CS2ShopScreen` 与新版 `ShopScreen`）。
2. `org.agmas.noellesroles.cs2.network.CS2ServerReceiverRegister#MYTH_SHOP_EXCLUDED`（服务端防伪包校验）。
3. `io.wifi.starrailexpress.DailyShopManager#EXCLUDED_SKINS`（每日商店兜底排除）。

### 步骤 5：构建、同步与验证
1. 构建 `TACZ-ForRicordRailExpress`：
   ```powershell
   .\gradlew.bat assemble --no-daemon
   ```
2. 核对产物 `build/libs/TACZ-ForRicordRailExpress-*.jar` 内包含：
   - `assets/tacz/rre_skins/skins.json`、新增 `geo`/`anim`/`display`、`sounds/<soundFolder>/*.ogg`
   - `assets/starrailexpress/models/item/skins/<type>/<skinId>*.json` 与贴图
3. 将新 JAR 同步复制到 `RicordRailExpress/libs/` 对应同名 JAR；若修改了 `RicordRailExpress`（如步骤 4），对 RRE 执行 `.\gradlew.bat compileJava --no-daemon` 验证 0 报错。
4. 游戏内快速验收指令：
   - 发放至仓库并解锁：`/giveCS2box @s skin <type>/<skinId>`
   - 直接获取带皮左轮：`/give @s trainmurdermystery:revolver[starrailexpress:skin="<skinId>"]`
   - 验证清单：
     - 仓库左侧卡片显示清晰 2D 图标（无紫黑块、无缺失模型日志）；
     - 仓库右侧 3D 小人选中时播放转枪出枪并稳稳进入双手合握姿势；
     - 仅在选中该 TaCZ 枪皮时，右侧红框操作栏出现 `枪声:开/关` 按钮；
     - 装备后获得普通左轮/巡警手枪/警长左轮等任意左轮变体时，背包 0-tick 自动套用该皮肤；沙漠之鹰/双枪不受影响；
     - 第一人称（切枪、开火、冷却单次换弹、行走混合、站立 10s 检视）与第三人称（F5/多人切枪转枪、开火上抬、弹巢换弹、枪声替换与开关）全部正常。
