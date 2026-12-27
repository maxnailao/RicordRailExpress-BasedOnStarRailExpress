# Chara（坠落之子）— 首个 Meta 职业策划与技术设计文档

> 所属模组：RicordRailExpress（Minecraft 1.21.1 / Fabric）  
> 职业 ID：`noellesroles:chara`（包路径：`org.agmas.noellesroles.game.roles.neutral.chara`）  
> 阵营归属：独立中立（`NEUTRAL`，进常规随机/自选池，标志性大企划体量）

---

## 一、核心定位与真·双线设计

Chara 是 RicordRailExpress 首个完整引入 **第四面墙 Meta 交互** 的独立中立职业：不仅在列车车厢中与全员博弈，还会在安全可控的前提下“寄生”在全模组 12 个真实客户端界面与玩家的跨局灵魂档案中。

### 1.1 开局伪装与真·双线抉择
- **开局形态（`LV 1 · 人类`）**：
  - 表面以「人类」身份潜伏，未开杀前警长误杀正常触发掉枪惩罚，避免开局盲抽秒杀。
  - 随身携带两件初始道具：
    1. **`ACT`（宽恕与守护）**：短距离对存活玩家释放（有冷却），恢复少量理智并赋予 `2.5s` 微弱临时护盾（不叠层），将该玩家计入本局「已宽恕名单」。
    2. **`褪色小刀`（封印态）**：默认不可攻击；**主动右键蓄力激活**或**对任意玩家造成击杀**时，立刻播放碎心音效（`chara.heart_crack` + `chara.heart_shatter`）与红字 `* 自此，再无回头路。`，名称与 HUD 旗帜当场被红线划掉覆写为 **`Chara`**，`褪色小刀` 蜕变为 **`真刀（Real Knife）`**，`ACT` 转换为 Meta 主动技，**永久锁死屠杀线，不可逆转**。
- **和平线胜利（「真和平共胜」）**：
  - 条件：全程零击杀 + 未激活真刀 + 宽恕不同玩家数达到动态门槛 `clamp(ceil(有效人数 × 0.45), 3, 7)` + 存活至好人阵营获胜。
  - 演出：与好人共同获胜，播放 `music.chara_pacifist_win` 金色温柔结算。
  - **Soulless 无魂神回旋**：若该玩家处于「无魂（Soulless）」跨局状态，温柔结算将在中途突然卡顿并切 `chara.fear_sting`，案卷上所有人的立绘/名字被血红叉号划花，亮起血红双眼与微笑 `=)`。
- **屠杀线胜利（「抹除世界 ERASE」）**：
  - 独立无视好人与杀手阵营，通过收割与吸魂升至 `LV 19` 拉响全服「审判时刻」，再完成最终收割升至 `LV 20` 触发 `ERASE` 斩屏独赢。

---

## 二、动态 `LV 1 → LV 20` 阶梯成长与核心技能

### 2.1 动态人数折算与防卡死机制
按开局有效参赛人数 $N$ 动态换算升至 `LV 19` 所需的总灵魂当量（内部映射为原著 EXP / LV 曲线）：
- 小局（$N \le 9$）：约 `4.0` 魂当量
- 中局（$10 \le N \le 15$）：约 `5.0 ~ 6.0` 魂当量
- 大局（$N \ge 16$）：约 `6.0 ~ 7.0` 魂当量
- **吸收残魂兜底**：路过非自己制造的尸体可消耗短读条吸收残魂（`+0.4` 魂当量，每具尸体限 1 次，播 `chara.soul_absorb`，在尸体旁留下隐蔽红色决心残痕供侦探/验尸官反查）。
- **跨局宿敌加成**：击杀上一局亲手终结过自己的「宿敌」额外获得 `+0.35` 魂当量。

### 2.2 键位收敛与五档阶梯表
对局中仅需 2 个核心主动槽（**技能 1：`★ SAVE / LOAD`**、**技能 2：`斩断 / 入侵`**）配合主武器 **真刀**，其余规则 Meta 随 LV 自动解锁：

| 阶段 | LV 区间 | 解锁能力与机制 | 对全服可见异象与反制点 |
| --- | --- | --- | --- |
| **和平潜伏** | `LV 1` | `ACT` 宽恕守护；封印态褪色小刀 | 频繁用 `ACT` 会暴露「人类/潜在 Chara」身份，引发社交博弈 |
| **觉醒·初血** | `LV 2 ~ 6` | 锁死屠杀线，真刀激活；解锁 **实体金色存档星 `★`**（主动 `LOAD` 回溯、受致死伤自动碎星「但是它拒绝了」保命 1 次）；击杀附带受害者及近距目击者视野 `999999999` 血红弧斩与碎心 | 实体星 8 格内有温柔 8-bit 嗡鸣、5 格内可见金光；他人**枪击或贴近长按 1.5s 可击碎存档星**（播 `chara.save_corrupted`，Chara 弹 `* 你的存档文件已被损坏。` 并进 50s 惩罚冷却） |
| **侵蚀·越界** | `LV 7 ~ 12` | 解锁 **「砍断按钮」**（指向玩家：6s 内封锁目标背包商店与防身道具栏，叠加红叉裂痕；指向紧急摇铃/环境：斩断下一次紧急摇铃并弹 `* 但是没有人来。`，每局最多 1~2 次防锁死开会）；击杀可伪造/延后死因线索；解锁第四面墙系统旁白入侵 | 全服 `StatusBarHUD` 顶栏计时/存活数偶发红字跳帧（`* 还剩 X 个。`）；目标开背包/纸条偶现注视红字 |
| **崩坏·重写** | `LV 13 ~ 18` | 真刀可**破除单层普通护盾**（走 `breakPermanentArmor`）；解锁整局仅 1 次的 **「时间撕裂 LOAD」**（仅当本局存在 LV 10+ Chara 时开启 1Hz 轻量 3s 快照环；释放后 24 格内非暂停态玩家播 1.5s 像素倒带滤镜并经 `TimeRewind` 退回 3 秒前站位，唯独 Chara 留原地且保刀 CD） | 会议/牛仔决斗/恶魔轮盘黑室/亡命徒回溯/天启结算期全部禁用「时间撕裂」；会议「跳过」按钮偶闪劈裂 `MERCY`；高 LV 追杀期 ESC 按钮文案短暂篡改 |
| **审判时刻** | `LV 19` | 经 `MomentManager` 拉响全服「审判时刻」（暗红氛围 + 专属 BGM `music.chara_judgement`；剩余时间 `< 90s` 自动补足至 `90s`）；Chara 移速微提、刀 CD 略缩；**每 6 秒向全场暴露一次残影定位**防躲藏 | 随机 1~2 名存活持枪者/好人获得 **「审判者决心」**（枪 CD 缩短 + 1 层蓝魂护盾 + **首次挨刀触发经典 `MISS` 蓝眼侧步闪避彩蛋**，播 `chara.judge_eyeflash`） |
| **世界抹除** | `LV 20` | 最后一击立即触发 **5 秒不可打断 `ERASE` 终局**：改写游戏窗口标题、满屏红斩劈裂画面与结算案卷桌，进入暗黑 **`抹除 / 不抹除`** 交互对话剧场并**独自获胜** | 全场见证终局演出；Chara 玩家触发灵魂契约抉择 |

### 2.3 金色存档星 `★ SAVE / LOAD` 细则
- **保存（`SAVE`）**：脚下生成悬浮旋转 3D 金色像素四角星，调用 `TimeRewind.capture(chara)` 抓快照（通过 `TimeRewindEvents.CAPTURE` 排除不可复制的护盾/临时无敌/特殊实物）。
- **主动读档（`LOAD`）**：40s 冷却，读档回星点快照（星点保留但进冷却），播 `chara.load`。
- **被动保命（「但是它拒绝了」）**：`AllowPlayerDeathWithKiller` 拦截致死伤害；持星且保命未冷却时，星体碎裂、播放心裂又强行拼合动画、调用 `TimeRewind.restore` 瞬时回星点并获 1.5s 短无敌，向击杀者弹红字 `* 但是它拒绝了。`，进入 60s 冷却。
- **互斥与清理**：会议/亡命徒回溯/对局结束/换职/断线自动销毁存档星并清理快照。

---

## 三、全模组 12 个真实界面「跨界面 Meta 入侵矩阵」

所有界面入侵遵循**“零功能阻断、退局必还原、受客户端 3 档开关管控”**铁律：

| 分类 | 真实客户端类 | 触发时机与表现 |
| --- | --- | --- |
| **局内顶栏** | `StatusBarHUD` | LV 7+ 时，顶栏存活数与计时器偶发红字闪帧（`* 还剩 X 个。` / `* 别躲了。`） |
| **会议投票** | `MeetingHud` | 摇铃被斩断或高 LV 时，边框浮现血红像素裂纹，「跳过」按钮偶闪成被劈成两半的 `MERCY` |
| **背包与商店** | `LimitedInventoryScreen` | 被盯上时空白区出现注视红字（`* 你在找武器吗，[ID]？`）；被「砍断按钮」命中的目标商店区覆盖血红裂痕与叉号 6s |
| **纸条** | `NoteScreen` | 高 LV 或无魂状态下打开纸条，纸张底纹极淡浮现红色像素注视字 |
| **原版暂停** | `PauseScreen` | 高 LV 追杀/审判时刻按 ESC，按钮文案临时变为 `* 继续` / `* 无处可逃`（点击「断开连接」等所有按钮 100% 正常生效） |
| **结算案卷桌** | `RoundSettlementScreen` | Chara 独赢一刀红斩劈开案卷进 `ERASE / DO NOT` 剧场；**无魂玩家之后哪怕玩普通职业或和平线获胜**，案卷上人物立绘/名字也会被血红叉号划花并亮起 `=)` |
| **个人战绩** | `PlayerStatsScreen` | 无魂玩家打开战绩页，某一行统计偶发红字闪动 `LV 20 / 灵魂状态：已移交` |
| **列车报纸** | `NewspaperScreen` | 上一局刚发生 `ERASE` 抹除后，头版变为像素乱码血红特刊（`* 本次列车共 0 名生还者。=)`） |
| **地图投票** | `MapVoteScreen` | 经历 `ERASE` 后的下一局投票，票面边缘带轻微像素噪点，某张图标题偶闪 `THE VOID` 或 `999999999` |
| **列车邮箱** | `MailboxScreen` | 首次完成 `ERASE` 交出灵魂后，客户端注入一封无发件人、日期 `9999-99-99`、碎红心火漆的**幽灵加密信**，直呼玩家真 ID，内含契约回顾与二次确认净化入口 |
| **图鉴与选角** | `RoleRosterViewScreen` / `CustomRoleSelectScreen` | Chara 词条排版呈红笔涂改失控风，悬停/点击时按你的跨局历史动态换台词（未玩过 / 刚杀过 Chara / 被抹除过 / 已无魂） |
| **外壳与窗体** | `StarRailExpressTitleScreen` / `MenuHubScreen` / `WindowsTitleMixin` | 无魂玩家在标题页/大厅主菜单角落极低频闪现微小红心或 `=)`；`ERASE` 终局临时改写窗口标题（`CHARA` / `999999999`）并播 3 秒可交互假“世界已损坏/断开”伪屏，点击或退局立即还原 |

---

## 四、跨局记忆、宿敌、`system_information_962.dat` 与安全开关

1. **服务端跨局档案（`SavedData`）**：轻量记录每位玩家 UUID 的 `erasedCount`、`killedCharaCount`、`lastNemesisUuid`、`soulless`、`lastRoundErased`，纯演出与轻度宿敌台词/微额 EXP 互动，零直接攻防数值加成。
2. **本地文件彩蛋 `system_information_962.dat`**：
   - 达成 `ERASE` 并交出灵魂后，在客户端配置目录真实生成 `config/noellesroles/system_information_962.dat`（同步服务端无魂标记）。
   - 日常界面不挂显眼取消键；玩家可通过 **邮箱幽灵契约信（二次确认）**、客户端设置项或 `/sre:chara reset_soul` 随时净化解除。
   - **手动删文件吐槽彩蛋**：若玩家手动删除了本地 `system_information_962.dat` 而服务端记录仍在无魂态，下次登录弹出直呼 ID 的专属吐槽：`* 你以为删掉 system_information_962 就能抹掉记忆吗，[真实ID]？`，吐槽一次后自动同步清除，尊重玩家意愿不流氓重写。
3. **客户端 3 档 Meta 强度开关（接入 `ClientOptionsScreen`）**：
   - **完整体验（默认）**：全部局内/局外彩蛋、假断开伪屏与窗口标题修改全开。
   - **柔和模式**：关闭跳脸闪屏、3 秒假断开伪屏与窗体标题改动，保留全部玩法和文字/温和彩蛋。
   - **纯净竞技**：关闭所有局外/大厅/主菜单彩蛋与窗体修改，仅保留局内博弈必需视觉与音效。

---

## 五、音频资产清单（已打包入库）

全部 **29 条** 音频已由本地 Undertale 安装目录（`data.win` + 外置 `.ogg`）与自定义审判时刻 BGM 转码为 **44100Hz Ogg Vorbis**，合并入 `libs/ricord-audio-lib-1.0.0.jar`（路径 `assets/noellesroles/sounds/chara/*.ogg`）并更新 `assets/noellesroles/sounds.json`：

| 类别 | 音效事件 ID（`noellesroles:`） | 声道 / Stream | 来源素材 |
| --- | --- | --- | --- |
| **战斗与核心** | `chara.slash` / `chara.damage` / `chara.heavy_damage` | 单声道 / `false` | `snd_laz` / `snd_damage` / `snd_heavydamage` |
| **存档与成长** | `chara.save` / `chara.load` / `chara.save_corrupted` / `chara.level_up` | 单声道 / `false` | `snd_save` / `mus_f_saved` / `mus_f_destroyed` / `snd_levelup` |
| **灵魂与和平** | `chara.heart_crack` / `chara.heart_shatter` / `chara.act_spare` / `chara.soul_absorb` | 单声道 / `false` | `snd_break1` / `snd_break2` / `snd_heal_c` / `snd_vaporized` |
| **规则与审判** | `chara.cut_button` / `chara.judge_eyeflash` | 单声道 / `false` | `mus_sfx_abreak` / `mus_sfx_eyeflash` |
| **全局 Meta 音效** | `chara.time_tear` / `chara.encounter` / `chara.glitch_noise` / `chara.judge_alarm` | 立体声 / `false` | `snd_battlefall` / `snd_b` / `snd_noise` / `mus_f_alarm` |
| **打字与交互** | `chara.txt_narrator` / `chara.txt_chara` / `chara.txt_judge` / `chara.ui_hover` / `chara.ui_select` | 立体声 / `false` | `SND_TXT1` / `SND_TXT2` / `snd_txtsans` / `snd_squeak` / `snd_select` |
| **终局演出** | `chara.erase_slash` / `chara.erase_burst` / `chara.fear_sting` | 立体声 / `false` | `mus_sfx_cinematiccut` / `mus_zzz_c2` / `mus_fearsting` |
| **专属 BGM** | `music.chara_judgement` | 立体声 / `true` | 用户自定义钢琴电子变奏版 MEGALOVANIA |
| **专属 BGM** | `music.chara_void_dialogue` / `music.chara_nobody_came` / `music.chara_pacifist_win` | 立体声 / `true` | `mus_zzz_c` / `mus_toomuch` / `mus_reunited`（60s 淡出） |

---

## 六、分阶段落地计划与工程红线

- **Phase 1 · 核心职业与存档星骨架**：注册 `noellesroles:chara` 与 14×17 暗黑面具旗帜（`mood_chara.png` + `mood_chara_human.png`）、`CharaRoleData`（走 `SRERole.setRoleData` 不新建冗余 CCA）、双线状态机（和平 `ACT` / 不可逆堕落锁线）、动态 `LV 1→20` 与吸魂、真刀与 `999999999` 像素红斩、实体金色存档星 `★ SAVE/LOAD` + 致死保命 + 碎星反制。
- **Phase 2 · 规则级 Meta 与审判终局**：「砍断按钮」（封商店/斩摇铃）、3 秒「时间撕裂 LOAD」（1Hz 低开销快照环 + 全场景互斥校验）、`LV 19` 审判时刻（`MomentManager` + 审判者决心与 `MISS` 闪避彩蛋）、`LV 20` 抹除世界演出与结算劈桌。
- **Phase 3 · 灵魂契约与跨局记忆**：服务端跨局档案 & 宿敌互动、本地 `system_information_962.dat`（含手删吐槽彩蛋）、`ERASE / DO NOT` 对话屏、邮箱幽灵契约信、`/sre:chara` 调试与预览指令。
- **Phase 4 · 全模组 12 界面彩蛋矩阵与体验打磨**：接入全部 12 个真实界面彩蛋、窗口标题自动还原保护、`ClientOptionsScreen` 3 档安全开关与全链路手测验收。

### 必须遵守的项目工程红线
1. **双端隔离**：服务端路径禁止出现任何客户端类符号引用；`CharaRoleData` / 跨局逻辑做好异常捕获防崩服。
2. **粒子规范**：不循环调用 `ServerLevel.sendParticles`，复杂血红斩/金星粒子统一走 `ParticleFx` 或客户端渲染器。
3. **护盾与死亡链路**：破单盾走 `breakPermanentArmor`；保命拦截走 `AllowPlayerDeathWithKiller`；击杀结算与掉枪遵循既有事件顺序。
4. **回溯与状态清理**：对局开始/结束/切换世界/断线/换职必须清理存档星、快照环、审判氛围、商店封锁与窗口标题。
