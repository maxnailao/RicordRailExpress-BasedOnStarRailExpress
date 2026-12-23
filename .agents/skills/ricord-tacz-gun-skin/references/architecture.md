# 双模组架构与桥接说明

## 1. 零硬编译依赖设计

`TACZ-ForRicordRailExpress` 与 `RicordRailExpress` 互相保持**零编译期强依赖**，运行时通过软反射与原版注册表无缝协作：

| 侧 | 核心类 | 职责 |
|---|---|---|
| `TACZ-ForRicordRailExpress` | `com.tacz.guns.rreskin.RreSkinRegistry` | 注册皮肤、反射注入 RRE `ItemSkinManager` & `CS2SkinInfo`、读取 `starrailexpress:skin` `DataComponentType<String>`、识别 `SkinableItem#getItemSkinType()`、持久化 `config/tacz_rre_skins.json` 枪声开关、提供 `isTaczGunSkin(...)` |
| `TACZ-ForRicordRailExpress` | `com.tacz.guns.rreskin.client.RreBedrockSkinAssets` | `IdentifiableResourceReloadListener`（`tacz:rre_bedrock_skins`）后台线程解析 `assets/tacz/rre_skins/skins.json` 及 `geo`/`anim`/`display`/贴图；支持外部扩展包通过 `addManifest(...)` 追加清单 |
| `TACZ-ForRicordRailExpress` | `com.tacz.guns.rreskin.client.RreBedrockSkinModel` | 继承 TaCZ 原生 `BedrockAnimatedModel`，复用原生骨骼树、光影 `MultiBufferSource` 管线与姿势定位节点，接管 `righthand_pos`/`lefthand_pos` 第一人称手臂渲染 |
| `TACZ-ForRicordRailExpress` | `com.tacz.guns.rreskin.client.RreBedrockSkinRenderer` | 1P 三层混合（`static_idle` + 移动层 + 主轨 + `0.1s` 过渡）与 3P/掉落物/展示框渲染 |
| `TACZ-ForRicordRailExpress` | `com.tacz.guns.rreskin.client.RreRevolverThirdPersonPose` | 3P 双手解析 IK 握枪、切枪转一圈、垂直后坐、3D 弹巢同步换弹；通过 `ScreenItemVboContext.isActive()` 为 GUI 3D 预览小人隔离独立 `PREVIEW` 状态 |
| `TACZ-ForRicordRailExpress` | `com.tacz.guns.rreskin.client.RreRevolverGunshotSound` | 拦截 `starrailexpress`/`trainmurdermystery`/`wathe` 的 `item.revolver.shoot`，驱动 3P 开火/换弹并按枪声开关替换为 `entry.shootSound()` |
| `RicordRailExpress` | `org.agmas.noellesroles.client.screen.TaczGunSoundBridge` | 软反射调用 `RreSkinRegistry`，仅在当前预览皮肤为 TaCZ 枪皮时，在 `CS2WarehouseScreen` 与 `SkinPreviewScreen` 右侧预览栏展示复古风「枪声:开/关」按钮 |
| `RicordRailExpress` | `ItemSkinManager` + `PlayerInventoryMixin` + `ExtraSlotComponent` + `SkinableItem` | 事件驱动 0-tick 自动上皮（覆盖全部 36 格背包、副手、额外槽）与仓库换肤全背包即时刷新 |

## 2. Mixin 钩子清单（`tacz.mixins.json`）

- `RreSkinInHandMixin`（`ItemInHandRenderer`）：1P 主手接管 / 副手抑制 / `renderItem` 标记当前持有者 `animator`
- `RreSkinItemRendererMixin`（`ItemRenderer#render`）：3P / 掉落物 / 展示框渲染接管
- `RreRevolverSoundManagerMixin`（`SoundManager#play`）：拦截左轮开火音效并同步 3P 动作
- `HumanoidModelMixin`（`HumanoidModel#setupAnim` TAIL）：在 `!RreBedrockSkinModel.isRenderingDelegatedHand()` 时应用 3P 双臂动作
- `PlayerModelMixin`（`PlayerModel#setupAnim` TAIL）：委托渲染 1P 手臂时归零原版手臂/袖套旋转

## 3. 武器大类与自动上皮规则

- 所有 `SkinableItem` 子类通过 `getItemSkinType()` 声明皮肤大类（如普通左轮、巡警手枪、警长左轮、制式左轮、悍匪左轮均返回 `"revolver"`）。
- `DesertEagleItem`（`"desert_eagle"`）与 `DualPistolItem`（`"dual_pistol"`）已拆出独立大类，不继承左轮皮肤。
- 玩家获得新武器（`SKIN` 为空或 `"default"`）时自动写入当前装备皮肤与贴纸；拾取他人掉落且已带非默认皮肤的武器时保留原皮肤不覆盖；在仓库切换/卸下皮肤时立即强制刷新全背包匹配武器。
