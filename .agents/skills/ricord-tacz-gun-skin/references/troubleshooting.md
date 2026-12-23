# 常见问题与踩坑排查清单

## 1. 仓库/图鉴里看不到图标或报缺失模型告警
- **原因**：RRE 的 `SkinAssetIndex.rebuild()` 会检查 `assets/starrailexpress/models/item/skins/<type>/<skinId>.json`。
- **排查**：确认 `assets/starrailexpress/models/item/skins/<type>/<skinId>.json`、`<skinId>_in_hand.json` 与 `textures/item/skins/<type>/<skinId>_icon.png` 均已打入 JAR，且 `RreSkinRegistry.init()` 在 `TaCZFabric.onInitialize()` 阶段即完成注册（早于模型烘焙）。

## 2. 右侧 3D 小人预览卡在垂手动作 / 副手挡住枪
- **原因**：`VintageTrainTicketTheme.renderDraggablePlayer3D` 复用本地 `Minecraft.player` 临时替换主手，若与世界手持状态共用 `TpState`，世界空手帧会每帧把 `switchedAway` 置 true，导致预览卡死在 `draw` 第 0 帧。
- **机制**：`RreRevolverThirdPersonPose` 已通过 `ScreenItemVboContext.isActive()` 自动切换至独立 `PREVIEW` 状态，且 `VintageTrainTicketTheme` 在武器预览期间会临时隐藏副手物品。若新增自定义预览界面，务必保证外层由标准 `Screen` 渲染链路驱动（使 `ScreenItemVboContext.isActive()` 为 true）。

## 3. 第三人称双手有缝隙、上抬歪斜或切枪无转枪
- **机制**：`RreRevolverThirdPersonPose` 使用解析 IK（`solveSupportArmIk`）自动适配 Steve / Alex 手臂宽差；在 `apply()` 中检测到非左轮槽位时立即调用 `notifySwitchedAway(entity)`，确保 F5 与多人视角下切回左轮必然触发 360° 转枪动画。
- **注意**：1P 委托渲染手部时，`HumanoidModelMixin` 必须判断 `!RreBedrockSkinModel.isRenderingDelegatedHand()`，且 `PlayerModelMixin` 需归零手臂旋转，否则 3P 姿态会串进 1P 手臂。

## 4. 第一人称手部遮挡枪身或换弹收尾手位跳变
- **排查**：检查动画 JSON 中 `static_idle` 与 `reload` 末帧的 `lefthand` / `righthand` 坐标与旋转是否一致；`0.1s` 过渡只能柔化轻微差异，若末帧坐标偏离 `static_idle` 过大仍会出现瞬间跳动，应将 `reload` 末帧关键帧对齐回 `static_idle`。

## 5. 枪声开关不显示，或在非 TaCZ 皮肤上误显示
- **机制**：仓库 `CS2WarehouseScreen` 与图鉴 `SkinPreviewScreen` 通过 `TaczGunSoundBridge.isTaczGunSkin(type, skinName)` 查询 `RreSkinRegistry.isTaczGunSkin(...)`。
- **排查**：确认新枪皮已通过 `RreSkinRegistry.registerBedrockSkin("revolver", skinId, ...)` 注册，且更新后的 `TACZ-ForRicordRailExpress` JAR 已同步到 `RicordRailExpress/libs/`。

## 6. 红品质皮肤意外出现在神话商店
- **原因**：RRE `CS2ShopScreen.buildMythSkinIds()` 会自动抓取注册表中所有 `QualityColor.UNBELIEVABLE`（`0xFFFF3F3F`）皮肤。
- **修复**：同时将 `"<type>/<skinId>"` 加入 `CS2ShopScreen.MYTH_EXCLUDED`、`CS2ServerReceiverRegister.MYTH_SHOP_EXCLUDED` 和 `DailyShopManager.EXCLUDED_SKINS`。

## 7. 巡警手枪/警长左轮不生效，或沙漠之鹰/双枪误套左轮皮肤
- **机制**：`ItemSkinManager.getItemTypeName` 与 `PlayerEconomyManager.itemType` 均优先读取 `SkinableItem#getItemSkinType()`；所有真正左轮变体返回 `"revolver"`，`DesertEagleItem` 返回 `"desert_eagle"`，`DualPistolItem` 返回 `"dual_pistol"`。
- **排查**：若新增某种自定义武器需要继承左轮皮肤，让其继承 `SkinableItem` 并使 `getItemSkinType()` 返回 `"revolver"` 即可；不需要继承则返回独立类型名。
