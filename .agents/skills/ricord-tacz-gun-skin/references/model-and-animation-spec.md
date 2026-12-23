# Bedrock 骨骼模型、动画片段与音效规范

## 1. 资源路径规范

假设皮肤 ID 为 `revolver_mygun`，大类为 `revolver`，音效目录为 `mygun`：

| 用途 | 必须放置的路径（位于 `TACZ-ForRicordRailExpress/src/main/resources/`） |
|---|---|
| 皮肤清单 | `assets/tacz/rre_skins/skins.json` |
| 3D Geo 模型 | `assets/tacz/rre_skins/geo/revolver_mygun.json` |
| Bedrock 动画 | `assets/tacz/rre_skins/anim/revolver_mygun.animation.json` |
| Display 偏移卡 | `assets/tacz/rre_skins/display/revolver_mygun.json` |
| 音频文件 | `assets/tacz/sounds/mygun/*.ogg`（单声道 OGG Vorbis，建议 44.1kHz） |
| 音效注册表 | `assets/tacz/sounds.json`（保留已有 `gun`、`target_block_hit` 条目） |
| 3D UV 贴图 | `assets/starrailexpress/textures/item/skins/revolver/revolver_mygun.png`（也可放在 `assets/tacz/textures/rre_skins/revolver/revolver_mygun.png`，后者优先） |
| 2D GUI 图标贴图 | `assets/starrailexpress/textures/item/skins/revolver/revolver_mygun_icon.png` |
| RRE 2D 物品模型 | `assets/starrailexpress/models/item/skins/revolver/revolver_mygun.json` 与 `revolver_mygun_in_hand.json` |
| 中英文翻译 | `assets/tacz/lang/zh_cn.json` 与 `en_us.json`（键：`screen.sre.skins.revolver.revolver_mygun.name` / `.desc`） |

> RRE 的 `SkinAssetIndex` 仅扫描 `assets/starrailexpress/models/item/skins/<type>/<skinId>.json` 来判定素材是否可用；若缺失该 2D 模型 JSON，仓库与图鉴会判定素材缺失。

## 2. Geo 骨骼约定

- **必须定位节点**：
  - `idle_view`：第一人称视角锚点（构造期预计算逆矩阵）
  - `thirdperson_hand`：第三人称手持定位点（推荐 `thirdPerson: "node"`）
  - `ground` / `fixed`：地面掉落物 / 展示框锚点
  - `righthand_pos` / `lefthand_pos`：第一人称双臂占位骨（由 `RreBedrockSkinModel.HandRenderer` 委托渲染玩家皮肤手臂）
- **第三人称自动隐藏/锁零骨骼**（见 `RreBedrockSkinModel`）：
  - 第三人称隐藏：`hdg_illuminated`、`sw_lite_illuminated`、`sparks`、`right`、`left`、`camera`、`loader_and_round`（仅在 3P 换弹期间显示 `loader_and_round`）
  - 第三人称机械动画锁零：`root`、`righthand_and_gun`、`CR`、`righthand`、`lefthand`、`righthand_pos`、`lefthand_pos`、`camera`、`constraint`
  - 若需在第三人称播机械部件动画（如弹巢 `cylinder_crane` / `cy_base`、滑套、弹匣），请将其作为 `CR` 或枪身子节点，**不要**放在上述锁零列表中。

## 3. 动画片段名约定

| 片段名 | 作用与触发时机 |
|---|---|
| `static_idle` | 1P 基础持枪姿势层（必填，决定默认握持位置与手位对齐） |
| `idle` | 1P 静止微幅呼吸（叠加混合层） |
| `draw` | 1P 切枪出场动画（切到该武器时播一次） |
| `melee_3`（或 `shoot`） | 1P 开火后坐动画（推荐删除射击前摇，0.00s 立刻爆裂上抬） |
| `reload`（或 `reload_empty`） | 1P 冷却换弹动画（每轮冷却只播一次，切槽立即中止，切回不续播）；同时驱动 3P 弹巢/装弹器机械骨骼 |
| `inspect` | 1P 待机检视动画（人物完全站立不动满 10s 触发，移动/跳跃/开火/切槽立即打断） |
| `walk_forward` / `walk_backward` / `walk_sideway` / `run_start` / `run` / `run_end` | 1P 移动混合层（主轨播动作时自动门控禁止进入 `run`） |

## 4. 动画音效事件（`sound_effects`）规范

- 动画 JSON 内的 `sound_effects` 必须使用 **`tacz:<soundFolder>/<stem>`** 格式，且在 `assets/tacz/sounds.json` 中存在同名键：
  ```json
  "mygun/mygun_shoot": {
    "sounds": ["tacz:mygun/mygun_shoot"]
  }
  ```
- 若从 `pifu` 或其他 TaCZ 枪包迁移动画，务必使用脚本把旧命名空间（如 `pifu:rsh12/`、`tacz:rhino/`）批量重映射为 `tacz:<soundFolder>/`。
- 枪声由 `RreRevolverGunshotSound` 统一在 `SoundManager#play` 拦截并替换，无需在 `melee_3`/`shoot` 动画里重复挂开火音效（避免双响）。
