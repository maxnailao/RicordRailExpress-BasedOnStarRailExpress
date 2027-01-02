# 亡魂职业项目交接

## 项目目标

为 Minecraft 1.21.1 Fabric 的 RicordRailExpress / NoellesRoles 实现独立中立职业“亡魂”。沿用现有技能按键与职业数据体系，实现一阶段献祭、主动召唤、二阶段审判、六次链锁冲击、破盾后的地狱赐福与嗜血镰刃，以及客户端模型、特效、顶部计时条与审判音乐。

用户在上个会话已确认：召唤与审判的顶部条都采用“地狱裂隙”。镰刃、红手、P1 黑铁祭坛、C2 带刺骨链、D1 收紧下拽和本地原创审判音乐均已有确认资源。

## 技术架构

- Java 21、Fabric Loom、Gradle；默认 30 秒召唤、90 秒审判，最低 18 人自然刷新。
- WanghunRole 集中注册职业事件和技能；WanghunRoleData 保存阶段、护盾、冷却、捕获、统计和回溯数据。没有新增职业专用 CCA。
- WraithStashManager 管理二阶段暂存；失败释放二阶段目标，一阶段真实死亡不回归。
- WanghunPackets 单向同步公共状态和演出事件；服务端负责命中与结算，客户端负责插值、立体网格和局部模型裁切。
- 客户端代码位于独立 client 包，公共逻辑不引用客户端类；未修改 SRERole 或 io/wifi/starrailexpress 核心代码。
- tools/wanghun/smoke 是隔离客户端及内置服的回归模组，正式 JAR 不包含这些类。

## 已完成功能

- 最新音频修复包：build/libs/Ricord-rail-express-1.0.0.jar，53,002,328 字节，SHA256 764835EAAEECA9189323290277666A8833BAD3E869BAB4AD4418C3F8CF7DBE03。audio-manifest-release-build.log 构建成功且 verifyWanghunSounds 实际通过，另检查无 smoke 类。此条覆盖下文历史包大小/哈希；服务器和所有客户端均需替换并重启。
- 正式服无声修复：本轮开始时当前源码与发布包 sounds.json 已无任何 wanghun.* 定义，但七个 OGG 仍全部存在；check-scythe.cjs 当场复现缺少 wanghun.scythe.charge_spin。恢复五条镰刃音效及 summoning/trial 两条流式音乐定义，不修改已确认音频。新增 verifyWanghunSounds 构建任务校验真正 remapJar 内的七条定义、路径、字幕、流式标记与 OGG 文件头，check/assemble 自动依赖。PolishSmoke 增加七事件实际解析和五音效活动音源断言；UpgradeSmoke 仅补当前结算 PlayerEntry 新增的 killedBySnowHunter=false 测试参数。audio-manifest-fixed.log 已通过 104 项断言与 WANGHUN_POLISH_SMOKE_PASS，无失败，包含真实活动音源、PCM、自然衔接、重试与晚加入；本次仍为内置服客户端测试，未连接用户正式服务器。正式构建日志 audio-manifest-release-build.log。客户端必须一起更新，服务端无法自动下发模组内资源。
- 本轮修复：activeOwner 不再把临时创造模式当作生命周期结束，canAct 单独保留创造禁用技能；个人 GUI 与阶段状态保留，召唤/审判继续推进。rawAlive 与通用淘汰语义保持原样，旁观者仍正常结束。恶魔之印移除“已有印记不能再施放”的限制，改为禁止 chain!=null 和重复标记同人，合法新目标原子替换并重置五秒锁链冷却；公共状态中的 mark 变化清轮廓缓存。UiSmoke 增加实际统一技能入口转移、两段链锁进行期拒绝、创造→生存与创造中召唤→审判回归。
- 本轮 creative-mark-full.log 完整回归通过 295 项断言及五组 PASS，creative-mark-vision-final.log 专项通过 66 项断言与 WANGHUN_VISION_SMOKE_PASS，两者均无 SMOKE_FAIL/AssertionError。截图 31-wanghun-creative-hud.png 与 32-wanghun-creative-trial-hud.png 已查看，创造中个人 GUI 确实显示，献祭与阶段正确。check-scythe.cjs 资源检查通过。正式构建日志为 creative-mark-release-build.log，构建结果见下方最新记录。
- 最新正式 JAR 已构建成功：build/libs/Ricord-rail-express-1.0.0.jar，52,449,440 字节，SHA256 E78BA14FEFFB939C24802C4E45C16FD037062A0B180A7E67D01B27CEE52F0177。包内已检查亡魂最新类、连续配乐、倒计时红字和“亡魂胜利”翻译存在，且没有 smoke 测试类。本记录替代下方历史构建大小与哈希；客户端和服务端均需更新。
- 最新需求：其他存活阵营在 SUMMONING 顶条下显示红字 hud.noellesroles.wanghun.counterplay，简中精确为“杀死发光恶魔之子结束倒计时。”；本人、旁观、TRIAL 和收尾隐藏。WanghunStageHud.counterplayHint 统一决定显示。
- 亡魂 SUMMONING/TRIAL 私有全体红色透视由 WanghunClient.secondPhaseTarget + OnGetInstinctHighlight 提供，VISION_COLOR=0xCF2948；自定义事件阶段先于 DEFAULT，统一覆盖普通修饰符轮廓颜色，仍经过 SREClient 自带视野屏蔽。排除本人、无职业、死者/旁观/创造/暂存者，不给目标设全局发光；公共阶段包变化清颜色缓存。
- WanghunRole.getShopEntries 接入现有 TMMItems.LOCKPICK/CROWBAR 两条工具，读取 SREConfig lockpickPrice/crowbarPrice，复用正常商店网络购买扣币。
- CustomWinnerClass 增加亡魂存活标记，扩展绑匪拦截到 KILLERS/PASSENGERS/TIME；拦截放在已有独立胜利之后，通用淘汰查询可识别暂存存活，死亡/离场/换职解除。旧 LOOSE_END→乘客兜底也考虑亡魂。
- 新增 tools/wanghun/smoke/VisionSmoke.java 与 -PvisionSmoke（同时 -ProleSmoke），真实客户端覆盖私有红透视、隔墙实际 outline、敌我阵营红字、正常 StoreBuyPayload 购买扣币，以及亡魂/绑匪存活、淘汰、创造、换职和共存的判胜。counterplay-vision-shop-win-final.log 已通过 WANGHUN_VISION_SMOKE_PASS，包含最终轮廓优先级、缓存与共存补测，截图 29/30 已确认红色隔墙轮廓和顶条下红字可见。

- 本轮补查：17/18/19 人正式 GameInitializeEvent → ROLE_MAX → RoleAssignmentPool → getAllRoles 实测可抽亡魂；原默认入池率仍为 1000/10000，再参与中立槽抽取。修复 RoleCountManager 中全职业共用中立门槛的 <= 边界，neutralMinPlayerCount=18 时 18 人即有中立名额；零参与者不生成名额。新增 [wanghun] 开局诊断。
- 本轮完整玩法回归 chain-shield-eyes-scythe-full.log 已通过 267 项断言、五组 PASS，无 AssertionError 或 SMOKE_FAIL，覆盖盾+死亡否决下真实献祭、空挥/短蓄无 CD、实际命中有 CD、48 格远墙眼、每局种子、血雨和原有高世界时间/回溯/音乐。
- 最终 assignment-visibility-final.log 为 50 项断言及 WANGHUN_ASSIGN_SMOKE_PASS，无失败；涵盖多个中立门槛边界、实际 17/18/19 人、跨局余量、max=0/weight=0、显式零名额、64 次完整 18 人职业抽取（测试入池率 100%，9 次含亡魂）、实际 render 零顶点及低 SAN 可见对照、真实 viewer 与胜利副标题翻译。
- 本轮正式构建 assignment-chain-final-build.log 成功；build/libs/Ricord-rail-express-1.0.0.jar 为 52,447,865 字节，已检查不含 smoke 类且包内简中旧结算文本为“亡魂胜利”。客户端与服务端均需替换。
- 常态隐身已用普通客户端观察远端亡魂验证：完整 render 分发器零顶点、低 SAN 对照确实输出玩家几何。双端共用 hiddenFrom 边界，isInvisibleTo 使用真实 viewer；已换职目标不受旧公共缓存误隐藏。本人和旁观者本就能看见自己/亡魂。
- 地狱链锁完成后 forceKillPlayer 强制献祭，限定 pendingCause / pendingVictim 的 canStickArmor 避免打盾；召唤期完成链锁直接暂存。镰刀仅实际确认命中写三秒冷却，空挥和短蓄取消不加 CD。旧结算 game.win.star.wanghun 已补简繁英，简中为“亡魂胜利”。
- 血眼新布局 eyeSeed 为服务端每局随机数，publicState 共享；客户端全已加载视距和世界高度按固定四格单元采样，缓存上限 512、每刻候选 768，不再二十四格可见距离。未加载地图坐标也有确定布局，进视距解析，不主动加载全地图。新增 AssignmentSmoke.java 与 -PassignmentSmoke（需同时 -ProleSmoke），使用 18 bots 加真实客户端共 19 人。

- 注册、技能切换、私有恶魔之印、链锁束缚和第三方救援、真实献祭与吐枪、主动召唤和独立胜利。
- 缓存祭坛与旋涡网格、长链简化、背洞与拉入逐帧插值、局部顶点裁切与内存复用。尚未建立正式地图帧时间基准。
- 合法射线确认命中的链锁冲击绕过普通护盾和免死拦截完成暂存；最后一名对手在拉入完成之前仍阻止清场结算。真实死亡、断线、换职等失效情况安全取消。
- 六链耗尽且拉入完成后，沿用技能键主动消耗一层永久盾进入地狱赐福；没有护盾不能使用，重复使用不扣盾。
- 镰刃确认击杀生成纯客户端倒地替身，随后展开洞口并用锁链拖入地下。击杀事件携带暂存前装备和朝向，原目标实体消失也能继续演出。
- 两阶段地狱裂隙顶部条：中央撕开、锯齿裂口、流动余烬、阶段切换开合、失败熄灭、胜利扩张；服务器负责剩余时间，单调客户端时钟负责短动画。
- 审判音乐使用已有 trial.ogg，跟随主音量，支持中断重试和阶段定位；已验证活动声源与实际 PCM 解码。
- 入场提示已与绑匪共用正式开局的屏幕上方广播；献祭 permanent 事件仅内部记录，不再公开发送黑字。
- 用户已确认倒计时音乐并要求接入。新增 sounds/wanghun/music/summoning_trial.ogg 与 wanghun.summoning 流式事件，前 30 秒为已确认 WAV，后 90 秒为现有审判曲；自然切阶段保持同一音源，晚加入、重试与清理均已回归。
- 新增纯客户端 WanghunBloodRain，审判阶段对所有观察者下装饰血雨，建筑内也可见，没有玩法或天气修改。最多 768 条雨丝，按粒子档位降密度。
- 墙面血眼已选裂隙竖瞳：尺寸 1.00、密度参考 7、发光 0.70、眨眼。WanghunWallEyes 从召唤倒计时到审判期间显示，逐客户端定额扫描已加载墙面，最多 56 眼、每刻 192 候选，无实体/碰撞/伤害/玩家侦测。
- 正式地图一阶段链锁卡格已定位：long 世界时间加 float partial 在赋 double 前就丢失了帧间精度；旋涡大角度转 float 也有损失。此外整数链环显隐与按数量均分会产生模型跳动。现改连续短演出时钟、同一链锁重复包复用、全程共享下沉年龄、固定环节距与连续末端、角度先归约再转 float，并减少链环绘制的临时对象。
- RoleSmoke 新增真实 1200 万累计世界刻测试；EffectSmoke 直接检查顶点连续性、跨环数阈值稳定、延迟/重复包与高世界刻精度。高时间测试初始化后需立即发 ClientboundSetTimePacket，避免瞬间跳时让旧创建的入场消息过期。
- 最终回归 chain-long-world-final.log 通过 262 项断言和五组 PASS，包含高世界刻同一游戏刻内多渲染帧动画推进、实际网格顶点连续性，以及墙面血眼开场/审判保留/终局清理；截图 28 已确认墙眼可见。仍需用户远程正式地图复测。
- 统计、MVP、时间回溯、简繁英翻译、专属 HUD 和模型动作已接入。

## 关键文件

- src/main/java/org/agmas/noellesroles/game/roles/neutral/wanghun/：职业全部主要逻辑。
- 同目录 client/WanghunStageHud.java、WanghunClient.java：顶部条、客户端状态和清理。
- 同目录 client/WanghunWorldEffects.java、WanghunEffectModel.java、WanghunPullRender.java：世界特效、网格、拉入和吞尸。
- 同目录 client/WanghunMusic.java 与 mixin/client/roles/wanghun/WanghunMusicStreamMixin.java：音乐启停与定位。
- src/main/resources/assets/noellesroles/sounds/wanghun/music/trial.ogg：现有本地审判曲。
- tools/wanghun/smoke/PolishSmoke.java：本轮功能与最后一人捕获回归。UiSmoke.java：测试石墙用后必须撤除。
- docs/亡魂职业试玩版.md、docs/亡魂镰刃资源接入.md：完整功能和验证边界。
- build/libs/Ricord-rail-express-1.0.0.jar：正式发布构建，版本号未变。

## 当前问题与验证边界

- 真人远程专服、正式地图、全部职业复活和免死组合、第三方非四边形渲染层仍待实战验证。隔离测试没有替代这些验证。
- 当前工作区保留上个聊天的大量未提交修改，亡魂目录多数尚未纳入 Git；不要清理或回退这些文件。
- 构建与 runClient 必须顺序运行。本次曾并行触发运行时类文件缺失，导致 RoleAnnouncementTexts 等类加载失败；正式构建完成后顺序重跑通过。
- 最新完整回归日志 entry-music-preview-regression.log 包含 235 项断言和五组 PASS，无失败标记。覆盖入场顶部广播、献祭回放隐藏、结算裂隙实际绘制、主音量和 PCM 解码。截图 25 已确认胜利裂隙可见；RenderType.guiOverlay 与 SEE_THROUGH 修复透明 HUD 的深度遮挡，测试临时 GPU 调试输出已清理。不能仅凭 Gradle 退出码判断回归成功。
- 上述 235 项之后的音乐与血雨完整回归 atmosphere-regression.log 已通过 248 项断言，最终专项复核 atmosphere-final-confirm.log 通过。截图 27 在有实体屋顶的发光石照明房间内确认血雨可见。新测试代码只在 smoke 测试模组，不进入正式 JAR。

## 下一步计划

使用最终正式 JAR 在真人客户端及服务器同步更新后验收：移动转向时背洞的帧间流畅度、合法命中带盾目标、最后一人捕获、主动赐福、不同皮肤的倒地吞尸、主音量与原版音乐音量组合，以及胜败裂隙收尾。进一步性能优化应先记录正式地图帧时间。

## 复现命令

PowerShell 中设置 JAVA_HOME=E:/JDK21、GRADLE_USER_HOME=C:/Users/Administrator/.gradle，使用现有缓存离线运行：

```powershell
.\gradlew.bat runClient --offline --console=plain --init-script tools/wanghun/smoke/init.gradle -ProleSmoke
# 上一命令退出后再构建，避免运行时文件竞争
.\gradlew.bat build --offline --console=plain
```

仅执行本轮专项回归时，在 runClient 命令末尾增加 -PpolishSmoke。

## 烙印 title 与特殊职业交互接续

源码已完成此前未收尾的刀枪救援、倒计时禁技能、准星链锁、Chara 禁止标记、阿蒙宿主逃生、渡鸦狩猎返回、亡命徒两秒非致死破盾、千面人受害者免小脑和掉枪，以及 STARTING 指令赋职生命周期修复。烙印消息现在仅走原版 title（10/50/15 刻），真实客户端已验证且没有聊天消息。

title-full-regression.log 的 307 项断言和原有五组 PASS 全通过；interop-final.log 的 52 项交互专项及 WANGHUN_INTEROP_SMOKE_PASS 通过，包含二阶段阿蒙、镰刃对亡命徒、个体和关联回溯清理、200 刻刀冷却与正常误杀对照。运行专项加 -PinteropSmoke；测试文件仍由 init.gradle 显式加入，不随发布包。初次 interop-first.log 和中间 interop-regression.log 存在已修正的测试时序/复用场景失败，应以两份最终日志为准。

用户现已确认虫洞尖刺采用“旋涡绞刺”（口述“漩涡纹刺”）。WanghunImpaleEffects 接收 impale / impale_hit / impale_cancel 专用事件并绘制六个错层旋转红洞、缓存弯曲四棱尖刺及确认命中碎盾收尾。公共状态新增 visualImpales 支持晚加入与回溯，重复同步不重置时钟，结束/切世界清理。原四方案预览保留在当前聊天可视化目录 wanghun-wormhole-spikes.html，血眼既定的裂隙竖瞳继续保留。新增 ImpaleSmoke.java 及 InteropSmoke 客户端实际绘制断言，发布前须查看本轮 spiral-impale 日志。

旋涡绞刺最终验证：spiral-impale-confirm.log 的 73 项断言与两组 PASS、spiral-impale-full.log 的 321 项断言与六组 PASS 均通过，最终日志无 AssertionError/SMOKE_FAIL。真实截图 33-wanghun-spiral-impale.png 已检查可见六洞与弯刺；采用现有暗红祭坛材质，常规深度测试，64 格绘制剔除，最多缓存 32 段，每段只画六洞和缓存尖刺。首次日志 spiral-impale-first.log 的失败是测试在服务器破盾当刻尚未收到客户端包，已后移接收断言，生产仍是 40 刻破盾。

## Chara 虚拟生命的亡魂技能交互

用户最新明确：仅拥有虚拟生命时，亡魂技能改扣 Chara 10 点虚拟生命并使用亡命徒同款六个错层虫洞；没有虚拟生命时继续普通技能击杀。已解除 Chara 印记禁选，WanghunInteractions.impaleTarget 将亡命徒与 CharaRole.fallen 统一接入 40 刻控制。链锁、冲击、镰刃在献祭/暂存前接入；存活 Chara 不拆盾、不计献祭或暂存，归零后使用强制死亡，resolvingImpaleVictim 只在本次调用期间屏蔽 HEAD 和 AfterShield 的再次尖刺/暂存。普通镰刃对其他职业仍沿用之前护盾流程。

CharaImpaleSmoke.java 已加入隔离 smoke 编译，InteropSmoke 结束后继续执行。chara-impale-final.log 具有 WANGHUN_CHARA_IMPALE_SMOKE_PASS、WANGHUN_INTEROP_SMOKE_PASS、WANGHUN_IMPALE_SMOKE_PASS，无 AssertionError/SMOKE_FAIL，验证真实客户端六洞绘制、三个技能入口、10HP 精确扣除、保留护盾、重复不叠加、重置与失去虚拟生命后取消、LV1 普通献祭及 LV2 HP 归零真死，死亡事件内没有重新生成尖刺或暂存。前两轮测试误把清除链锁冷却放在标记之前而失败，最终已修正测试顺序；以 final 日志为准。专用远程正式服务器仍未实测。

Chara 修订正式包已构建：build/libs/Ricord-rail-express-1.0.0.jar，53,029,996 字节，SHA256 为 255FA1D2CA592CDF27CA53D749139B5A1631718F50D544C500BEA50A73D52226。chara-impale-release.log 为 BUILD SUCCESSFUL，verifyWanghunSounds 通过五音效及两流式音乐校验，ZIP 检查没有 noellesroles/smoke 测试类。客户端和服务端均须更新。
