# StarRailExpress 命令总结

本文档总结了 StarRailExpress 模组中的所有可用命令及其使用方法。

## 目录
- [Chara 灵魂档案](#chara-灵魂档案)
- [自定义内容](#自定义内容)
- [游戏控制命令](#游戏控制命令)
- [配置管理命令](#配置管理命令)
- [玩家管理命令](#玩家管理命令)
- [地图管理命令](#地图管理命令)
- [统计和界面命令](#统计和界面命令)
- [其他命令](#其他命令)

## Chara 灵魂档案

目标为在线玩家。权限 2 为 OP。触发与调级会影响真实对局，预览仅在执行者客户端播放。

| 命令 | 权限 | 用途 |
| --- | --- | --- |
| `/sre:chara status [player]` | 自查不限，查他人 2 | 查看形态、LV、存档星、抹除与被抹除次数、击杀 Chara、宿敌、无魂状态及时间戳（毫秒，0 为无记录） |
| `/sre:chara set_lv <player> <1..20>` | 2 | 调整局内存活 Chara 的等级，补发阶梯道具。19 启动种族灭绝计划，20 进入真实抉择和抹除，独赢后自动写入无魂印记 |
| `/sre:chara trigger genocide`、`/sre:chara trigger judgement`、`/sre:chara trigger erase` | 2 | 对当前世界首位存活 Chara 执行上述 19 或 20 级效果 |
| `/sre:chara preview block\|mercy\|miss\|refuse\|slash\|load\|contract\|dialogue\|pacifist_soulless` | 2 | 预览弹反、金心重组、审判闪避、1.55 秒拒绝死亡、暴击、回位、抹除前抉择与全屏 999 连续演出、轮换随机旁白或无魂真和平。`contract` 的两种选择和 14 秒超时（真实结算 15 秒）均进入 3.2 秒抹除；预览仅本机可见，不写档、不锁局、不结算 |
| `/sre:chara preview refugee_hijack` | 2 | 仅本人预览 6 秒倒计时和劫持开场，不改职业或保底 |
| `/sre:chara preview genocide_rewind` | 2 | 仅本人预览 2.2 秒的审判战败回溯，时钟从 02:22 倒卷至 03:38，不改对局状态 |
| `/sre:chara force_hijack [player]` | 2 | 预约目标（默认本人）下一次难民复活必触发劫持（大厅预挂可带入下一局，直到触发或局末清空；若当前存在互斥会立即提示原因） |
| `/sre:chara trigger refugee_hijack [player] [seconds]` | 2 | 对局中立即为目标挂难民并启动短倒计时（默认 8 秒，0–60 秒）真实触发 LV 19 Chara 劫持；非对局自动回退为过场预览 |
| `/sre:chara set_hope <player> <1..3>` | 2 | 调整存活 Frisk 的希望阶段，III 直接解锁 SAVE |
| `/sre:chara pacify <player>` | 2 | 本局立即感化存活杀手，会实际影响对局胜负 |
| `/sre:chara reset_soul [player]` | 自助不限，指定目标 2 | 净化灵魂并删除本地无魂印记，保留战绩 |
| `/sre:chara set_soul <player> <true\|false>` | 2 | 设为无魂并生成无魂印记文件，或净化并删除文件 |

Chara 抹除独赢后自动记为无魂并在客户端写入 `config/noellesroles/system_information_962.dat`。无魂时可在列车邮箱打开「=)」并二次确认净化；手删该文件后重新登录会触发嘲讽并自动重写该文件，唯有通过列车邮箱焚毁「=)」或管理员命令才能真正净化。

## 自定义内容

| 命令 | 权限 | 用途 |
| --- | --- | --- |
| `/sre:reload` | 3 | 依次重载存档中的物品、方块、职业和修饰符 |
| `/sre:reload custom_items` | 3 | 重载物品，随后重新解析引用物品的职业和修饰符 |
| `/sre:reload custom_blocks` | 3 | 重载方块并刷新已加载方块的行为和状态 |
| `/sre:reload custom_modifiers` | 3 | 重载修饰符 |
| `/sre:reloadRoleConfig` | 3 | 重载自定义职业及引用它们的修饰符 |
| `/sre:give [targets] <block\|item> <id>[components] [count]` | 2 | 发放配置中的方块或物品。游戏内省略目标时发给自己 |
| `/sre:setblock <pos> <id> [facing]` | 2 | 放置配置中的方块。省略朝向时取执行者的反方向，控制台默认朝北 |
| `/sre:custom_item_cooldown <player> <id> <ticks>` | 按 `cooldownCommandsRequiredPermission` 配置 | 服务器通过官方验证时，按物品编号设置玩家冷却 |
| `/sre:client customblock` | 客户端 | 打开自定义方块管理页，也可右击自定义方块工具打开 |

## 游戏控制命令

### 职业与修饰符概率提升

| 命令 | 权限 | 用途 |
| --- | --- | --- |
| `/sre:rateup [view]` | 玩家 | 查看当前概率提升设置 |
| `/sre:rateup list` | 所有人 | 在聊天栏或控制台列出设置 |
| `/sre:rateup edit` | 2 | 在游戏中打开编辑界面 |
| `/sre:rateup enable`、`/sre:rateup disable` | 2 | 开启或关闭概率提升 |
| `/sre:rateup announce on`、`/sre:rateup announce off` | 2 | 控制开局公告 |
| `/sre:rateup set role <职业> <百分比>` | 2 | 设置职业的额外抽选概率，范围 0–100 |
| `/sre:rateup set modifier <修饰符> <百分比>` | 2 | 设置修饰符的额外抽选概率，范围 0–100 |
| `/sre:rateup clear [roles\|modifiers\|all]` | 2 | 清空指定类别，省略类别时清空全部 |
| `/sre:rateup reload` | 2 | 从磁盘重新读取设置 |


### 天气命令（权限 2）

| 命令 | 效果 |
| --- | --- |
| `/sandstorm_now [seconds]` | 对局中立即触发沙尘暴，默认 20 秒，时长为正整数。未开启沙尘暴的地图也能使用，结束后恢复原状态栏。 |
| `/stopsandstorm_now` | 取消沙尘暴预警或停止当前沙尘暴，重置冷却。 |
| `/stopsnow_now` | 取消暴风雪预警或停止当前暴风雪（含商店和最终暴风雪），重置冷却。 |

### `tmm:start <gameMode> [startTimeInMinutes]`
开始游戏
- **权限**: 2
- **参数**:
  - `gameMode`: 游戏模式 (必需)
  - `startTimeInMinutes`: 开始时间(分钟) (可选，默认使用游戏模式默认时间)
- **示例**: `/tmm:start loose_ends 5`

### `moment <amon|arsonist|corrupt_cop|infected|devil_sister> [player]`

权限等级 2。对局中为存活目标启动阿蒙、纵火犯、黑警、疫使或恶魔之妹时刻，必要时先替目标转职。游戏内省略玩家时以自己为目标，控制台须指定玩家。例如 `/moment infected @p`。

### `sre:duel` 史上最强vs现代最强

权限等级 2。谋杀模式开局存活超过两人时，首次只剩两名敌对玩家才抽签，默认开启、概率 30%。可在「列车模组设置 → Noellesroles 设置 → 服务端通用选项」调整。手动触发后本局不再自动抽签，仍可反复手动切歌。

| 命令 | 用途 |
| --- | --- |
| `/sre:duel trigger` | 对局进行中立即触发，忽略人数、开关和概率。首次随机，之后避开上次曲目，跨局生效 |
| `/sre:duel trigger <track>` | 指定 `yuai_sifeng`（雨爱四风）或 `yuai_dj`（雨爱DJ），支持 Tab 补全，并更新上次曲目 |
| `/sre:duel stop` | 停止决斗配乐，恢复仍在进行的时刻配乐 |
| `/sre:duel chance` | 查看开关与概率 |
| `/sre:duel chance <0-100>` | 立即保存触发百分比，0 表示不自然触发 |
| `/sre:duel status` | 查看开关、概率、本局是否触发、当前及上次曲目 |

### `moment fake_steve`

权限等级 2。在当前世界的谋杀模式对局中启动伪人事件，无需指定玩家。

### `sre:apocalypse`

权限等级 2。换幕阈值、第二幕宿主权重倍率、未揭印预兆开关、觉醒门槛、花费与冷却均在 `config/noellesroles.json` 的 `apocalypse` 中配置。

| 阶段 | 默认规则 |
| --- | --- |
| 第一幕 | 铭刻四印，或累计觉醒 6 次且铭刻至少三印后，标记待换幕。本局结算后进入第二幕，结算界面关闭后播放换幕演出。 |
| 第二幕·黑警 | 开局或焚徽成为黑警时有 25% 概率获得启示录，本轮回已铭刻第六印时降至 15%。前 120 秒累计击杀但不发印。黑警时刻、原生警长全灭或存活比例不高于 70% 均可满足秩序条件。 |
| 第二幕·殉道者 | 本局黑警时刻启动或血月裁决官觉醒后，存活的殉道者受到感召。持启示录且累计阵亡达 3 人时，对准真实未灰化尸体按 G，消耗 300 金币并静止 5 秒。钟鸣传至 20 格，存活时中断返还 150 金币。救活目标后直接觉醒，剩余 2 次复苏。 |
| 第二幕 | 两印可跨局按任意顺序铭刻，集齐即达标。血月裁决官存活时镇压第七印，否则当局立即进入破印缓冲。 |
| 裁决官独赢 | 本人存活且本局其他有效目标全部死亡才获胜，不要求亲手击杀。坠木、皮革嘎的和非参赛者不计；其他裁决官、被吞但仍存活的参赛者照常计入。复活会增加剩余人数，不重复触发已出现的末三人提示。第二幕已达标时独赢跳过盲投，结算后以余烬纪元封卷并开启新轮回。 |
| 第七印 | 第二幕达标后，裁决官被击杀或到时未胜，触发破印缓冲（`seventhSealDefeatBufferSeconds`，默认 10 秒）。重复超时不会跳过缓冲，其他胜负条件成立时提前开启。无镇压时和手动 `seventh_seal buffer` 使用 `seventhSealBufferSeconds`，默认 20 秒。 |

寂静持续 15 秒，按住左键 1 秒揭印，右键 1 秒维持，超时视为维持。默认落印锁定，`seventhSealAllowChangeVote` 设为 true 可改票。严格过半揭印则全员获胜，否则献祭揭印者，余下玩家继续对局。因超时开印或解冻时已无剩余时间，灰烬血战一次性获得 90 秒；否则沿用原剩余时间。加时耗尽按正常超时规则结算。

以下均接在 `/sre:apocalypse` 后。印名为 `white`、`red`、`black`、`pale`、`soul`、`judgement`，前四印属于第一幕，后两印属于第二幕。布尔参数用 `true` 或 `false`。单人测试可用 `@s` 指向自己。

#### 本地预览

大厅和对局中均可使用。每次只向执行者发送一种预览，不写入对局和编年史。换幕及轮回演出持续 10 秒，可长按空格 0.85 秒跳过，打开菜单或隐藏界面时不绘制换幕。

| 子命令 | 用途 |
| --- | --- |
| `preview stop` | 停止预览并清理声画效果 |
| `preview transition`、`preview loosen` | 第一幕转第二幕的仪式、第二幕转第三幕的 6.5 秒顶部过场 |
| `preview loosen_judge` | 预览血月裁决官陨落后的第七印松动提示，带 10 秒倒计时参数 |
| `preview act2_scene` | 开关第二幕天象，在当前位置上方生成客户端星盘。靠近抬头或走到正下方触发低语，冷却 45 秒。再次执行关闭预览，正常幕次效果仍然生效 |
| `preview cycle`、`preview cycle_dawn`、`preview cycle_ashes` | 按最近历史选择纪元（无历史默认破晓），或指定破晓、灰烬轮回 |
| `preview omen` | 2.5 秒未揭印预兆 |
| `preview white_awaken`、`preview red_awaken`、`preview black_awaken`、`preview pale_awaken` | 四骑士觉醒、旗帜停靠、光柱与边框 |
| `preview rift [soul\|judge\|duel\|1\|2\|3\|4]` | 八向觉醒地裂和 12 秒地面、空中裂隙。默认圣魂，`judge` 为血月，`duel` 为双印对峙（最多 14 条常驻地裂、6 道空裂），数字对应四段号角。仅自己可见，`preview stop` 清除 |
| `preview soul_awaken`、`preview judge_awaken` | 第五印、第六印觉醒 |
| `preview mourning`、`preview pressure`、`preview chime`、`preview stamp` | 守墓默哀 4 秒、威压警灯与警笛 5 秒、风铃凝印、钢印震响 |
| `preview wave`、`preview cleanse`、`preview sanctuary` | 灵波、净化圣柱、祭坛圣域 |
| `preview revive`、`preview revive_break` | 灵魂复苏成功或中断 |
| `preview tracer`、`preview tracer_pierce`、`preview tracer_kill`、`preview gavel` | 普通弹道、破盾弹道、击杀弹道、开庭落槌 |
| `preview chain`、`preview trail`、`preview smoke` | 雷链与 3.5 秒静默、解链火花，加速残影 4 秒，苦星绿烟 |
| `preview beacon <bell\|siren\|risen\|broken>` | 右前方 20 格的方位信标与距离，持续 5 秒 |
| `preview trumpet <1\|2\|3\|4> [balance]` | 10 秒号角、天平与滤镜。天平 -100 至 100，默认 0。兼容 `preview trumpet1` 至 `preview trumpet4` |
| `preview ash_curl`、`preview tide`、`preview eclipse` | 6 秒焦枯卷边、1 秒潮汐预警加 4 秒显罪、0.5 秒闪烁加 4 秒暗日和 0.6 秒恢复 |
| `preview buffer [seconds]` | 松动倒计时、七芒星裂纹与最后三声钟鸣，5 至 30 秒，默认 10 秒 |
| `preview silence [observer]`、`preview silence_flow` | 15 秒盲投或观测者灰卡。流程预览中落印 1.2 秒后开始 5 秒揭晓，左键接破晓，右键接灰烬 |
| `preview dawn [reveals] [total]`、`preview ashes [reveals] [total]` | 先揭晓 5 秒，再进入破晓（14 秒）或灰烬（至少 8 秒）。默认分别为 4/6、2/6。揭印数 0 至 100，总数 1 至 100，自动将揭印数限制到对应结果。可试 `dawn 7 12`、`ashes 0 6`、`ashes 3 8` |
| `preview battle` | 10 秒灰烬血战暗角、底部热浪和冷却提示 |

#### 编年史与实局

编年史中，左右键切换封印，Tab 切换密卷与历代纪元。滚轮或拖拽浏览历史，点选纪元回溯，再次点选或点击「返回现世」退出回溯。大厅可用「重温映像」在本地重播已解锁的换幕、破印或历史纪元，长按空格跳过。

| 子命令 | 用途 |
| --- | --- |
| `chronicle`、`chronicle open` | 查看轮次、幕次、觉醒次数、待换幕、历史轮数及六印名单，或打开编年史 |
| `inscribe <seal> [carrierName]`、`chronicle uninscribe <seal>` | 补录或撤回铭刻，不增加觉醒次数。默认使用执行者名字，含空格的名字加双引号 |
| `chronicle set_count <count>` | 设置本幕觉醒次数（0 至 99），重新判定换幕 |
| `chronicle history add <dawn\|ashes>` | 插入一条模拟历史，列表保留最近 20 轮 |
| `act <1\|2\|3> [playEffect]` | 保留铭刻，默认静默。传 true 时，第一幕按最近纪元重播轮回（无历史用破晓，不推进轮次），第二幕强制重播换幕，第三幕在对局中进入 20 秒缓冲，在大厅播放 6.5 秒松动过场 |
| `act next [playEffect]` | 默认播放，按一、二、三幕顺序推进。第三幕转第一幕会按破晓结算并开始新轮回，传 false 仍写入历史 |
| `transition act2 [afterSettlement]` | 保留已有铭刻并切入第二幕，无需集齐四印。默认立即向全服播放，true 等下次结算屏关闭后播放 |
| `transition act3` | 对局中进入 10 秒破印缓冲，大厅切至第三幕并播放 6.5 秒松动过场 |
| `transition <cycle_dawn\|cycle_ashes> [afterSettlement]` | 按破晓或灰烬立即完成轮回、写入历史并返回第一幕。true 只延迟演出至下次结算屏关闭，默认立即播放 |
| `cycle finish <dawn\|ashes>`、`cycle reset` | 按指定纪元结算、写入历史并广播轮回，或清空历史和铭刻回到第 1 轮第一幕 |
| `trigger <player> <seal> [record] [force]` | 立即觉醒，默认记录且不强制。强制时可切幕、从其他骑士转职、使用创造模式。例如 `trigger @s judgement false true` |
| `seal <player> [seal] [force]` | 按职业推断印名或指定印记，补发修饰符和封印。强制时切幕、转为对应宿主并清除旧封印，允许创造模式 |
| `trial grant <player>`、`trial deaths <count>` | 赋予启示录并刷新试炼卡，或设置本局阵亡数。提前给殉道者启示录仍须等待本局黑警启动，调试觉醒可用 `seal @s soul` 或 `trigger @s soul` |
| `trial guilty <player> <kills>`、`trial silence <player> [seconds]` | 设置罪人判定击杀数，或施加真实雷裁静默（1 至 60 秒，默认 4 秒） |
| `trial corpse [ashen]` | 在脚下生成关联执行者的尸体，供高亮和瞄准测试。传 true 标为灰化。破茧还需要尸体对应的玩家已阵亡且可复活 |
| `trumpet <1\|2\|3\|4\|off> [balance]`、`trumpet balance <value>` | 切换或关闭号角，或仅调整天平（-100 至 100），已有号角时保留倒计时，无号角时启动一号角 |
| `trumpet trigger <tide\|eclipse\|ash>` | 切至对应号角并触发潮汐、暗日或执行者的焦枯卷边 |
| `seventh_seal buffer [seconds]` | 开始真实缓冲，默认使用配置，指定时 3 至 60 秒。非超时胜负条件成立时立即进入寂静 |
| `seventh_seal`、`seventh_seal open [simReveal] [simKeep]` | 跳过缓冲并开始真实投票。额外揭印票、维持票各 0 至 100，默认均为 0。模拟票参与多数判定和天雷演出，仅真实玩家可被献祭 |
| `seventh_seal skip`、`seventh_seal observer <player>`、`seventh_seal stop` | 下一刻推进阶段，缓冲或寂静中将目标移出投票池，或停止并恢复对局。快进不免除献祭，停止不撤销已发生的击杀 |
| `status`、`reset` | 查看已揭印种类数及存活宿主数，或结束本世界天启时刻并恢复本局已觉醒玩家的原职业 |

单人实测时，`seventh_seal open 2 0` 可确保一名真人参与时破晓胜出。`seventh_seal open 3 4` 时自己维持会出现三道模拟天雷，自己揭印则为 4/8，触发真实献祭。血战仅在献祭后对局仍未分出胜负时开始。

### `sre:fake_steve <next|event|spawn|replace>`

权限等级 2。伪人职业必须启用，游戏模式须支持谋杀事件。

| 子命令 | 行为 |
| --- | --- |
| `next` | 下一局符合条件的谋杀对局正式开始时，强制开启伪人事件 |
| `event` | 在当前对局开启事件，并将一次幻象加入待触发队列 |
| `spawn <player>` | 在目标附近尝试立即生成仅该玩家可见的幻象 |
| `replace <player>` | 立即将本局存活目标转化为伪人，保留原职业 |

### `tmm:stop [force]`
停止游戏
- **权限**: 2
- **参数**:
  - `force`: 强制停止 (可选)
- **示例**: `/tmm:stop force`

### `tmm:autoStart <seconds>`
自动开始游戏
- **权限**: 2
- **参数**:
  - `seconds`: 秒数 (0-60)
- **示例**: `/tmm:autoStart 30`

### `sre:show_replay`
显示当前回访记录
- **权限**: 2
- **示例**: `/sre:show_replay`

### `sre:rewind`

用来捕获、恢复和检查玩家或区域节点。输入 `/sre:rewind` 可查看用法。子命令与权限配置见[时间回溯指令](docs/time_rewind_api.md#测试指令--test-command)。

### `sre:custom_replay record <message>`
自定义重播事件
- **权限**: 2
- **参数**:
  - `message`: 消息内容
- **示例**: `/sre:custom_replay record "游戏开始"`

### `tmm:entity_interact_cmd set|get <targets> <data>`
实体数据管理
- **权限**: 2
- **子命令**:
  - `set <targets> <data>`: 设置右键实体交互执行的命令
- **示例**: `/tmm:entity_interact_cmd set @e[type=zombie] "custom_data"`

### `tmm:mood get|set <mood> [target]`
心情管理
- **权限**: 2
- **子命令**:
  - `get [target]`: 获取心情值
  - `set <mood> [target]`: 设置心情值 (0.0-1.0)
- **示例**: `/tmm:mood set 0.8 @a`

### `tmm:reloadReadyArea`
重新加载准备区域
- **权限**: 2
- **示例**: `/tmm:reloadReadyArea`

## 配置管理命令

权限等级 2 可用 `/sre:prob [roles|modifiers|maps]` 打开概率与池管理。省略参数时打开职业页。重置当前页后仍需保存，刷新会丢弃全部未保存改动。

### `tmm:config`
配置管理主命令
- **权限**: 2
- **子命令**:
  - 无参数: 显示配置
  - `config <configName> get <field>`: 获取配置值
  - `config <configName> set <field> <value>`: 设置配置值
  - `reload`: 重新加载配置
  - `auto_present`: 自动演示
  - `set_round`: 设置回合
  - `reset`: 重置配置
- **示例**: `/tmm:config config sre set enableDebug true`

## 玩家管理命令

### `tmm:money set|add|get [amount] [targets]`
货币管理
- **权限**: 2
- **子命令**:
  - `set <amount> [targets]`: 设置货币
  - `add <amount> [targets]`: 添加货币
  - `get [targets]`: 获取货币
- **示例**: `/tmm:money add 100 @a`

### `tmm:afk reset|status|setTime <seconds> [targets]`
AFK管理
- **权限**: 2
- **子命令**:
  - `reset`: 重置AFK计时器
  - `status`: 检查AFK状态
  - `setTime <seconds> [targets]`: 设置AFK时间
- **示例**: `/tmm:afk setTime 300 @a`

### `tmm:skins [player]`
皮肤管理
- **权限**: 无 (查看自己), 2 (查看他人)
- **参数**:
  - `player`: 指定玩家 (可选，需权限2)
- **示例**: `/tmm:skins Steve`

## 地图管理命令

### `tmm:votemap [time|pause|resume|stop]`
地图投票
- **权限**: 2
- **子命令**:
  - 无参数或 `<time>`: 开始投票 (时间范围10-300秒，默认60秒)
  - `pause`: 暂停当前投票
  - `resume`: 恢复暂停的投票
  - `stop`: 终止当前投票
- **示例**: `/tmm:votemap 120`, `/tmm:votemap pause`, `/tmm:votemap stop`

### `tmm:switchmap scan|load|save|list|random [mapName]`
地图切换
- **权限**: 2
- **子命令**:
  - `scan`: 扫描地图
  - `load <mapName>`: 加载地图
  - `save <mapName>`: 保存地图
  - `list`: 列出地图
  - `random`: 随机地图
- **示例**: `/tmm:switchmap load mymap`

### `tmm:reloadMapConfig`
重新加载地图配置
- **权限**: 2
- **示例**: `/tmm:reloadMapConfig`

### 场景方块配置

| 命令 | 用途 |
| --- | --- |
| `/sre:breaking_bridge <pos> info` | 查看易碎桥的显示方块、裂纹阶段和时长。 |
| `/sre:breaking_bridge <pos> set broken_stage <0–9>` | 设置裂纹阶段。 |
| `/sre:breaking_bridge <pos> set time <breaking_ticks> <restoring_ticks>` | 设置断裂和恢复时间，单位为游戏刻。 |
| `/sre:breaking_bridge <pos> set block_state <block>` | 设置显示用的方块状态。 |
| `/sre:breaking_bridge <pos> set from <source_pos>` | 复制指定位置的显示状态和方块实体数据。 |

以上命令需要权限等级 2。使用 `/sre:fake_block` 可用相同操作配置伪装渲染方块。

## 统计和界面命令

### `sre:client screen AreaMap`

打开当前区域的完整地图。也可手持区域地图右键打开，小地图在手持时显示。

### `tmm:showStats [player]`
显示统计
- **权限**: 无 (查看自己), 2 (查看他人)
- **参数**:
  - `player`: 指定玩家 (可选，需权限2)
- **示例**: `/tmm:showStats Steve`

### `tmm:showSelectedMapUI [player]`
显示选择地图UI
- **权限**: 2
- **参数**:
  - `player`: 指定玩家 (可选)
- **示例**: `/tmm:showSelectedMapUI Steve`

### `tmm:netstats`
网络统计
- **权限**: 无限制
- **示例**: `/tmm:netstats`

## 其他命令

### `tmm:createpoint <name> <x> <y> <z>`
创建路径点
- **权限**: 2
- **参数**:
  - `name`: 路径点名称
  - `x,y,z`: 坐标
- **示例**: `/tmm:createpoint spawn 0 64 0`

### `tmm:togglewaypoints`
切换路径点显示
- **权限**: 2
- **示例**: `/tmm:togglewaypoints`

### `listGameRoles`
列出游戏角色
- **权限**: 2
- **示例**: `/listGameRoles`

### `forceTeam innocent|neutral <player>`
强制队伍
- **权限**: 2
- **参数**:
  - `innocent|neutral`: 队伍类型
  - `player`: 玩家
- **示例**: `/forceTeam innocent Steve`

### `tmm:giveRoomKey [player]`
给予房间钥匙
- **权限**: 2
- **参数**:
  - `player`: 指定玩家 (可选)
- **示例**: `/tmm:giveRoomKey Steve`

### `sre:camera clear|intro|path <targets> ...`
高级相机轨道（电影化运镜）
- **权限**: 2
- **子命令**:
  - `clear <targets>` — 清除目标玩家的相机轨道并恢复视角
  - `intro <targets> [durationTicks] [distance] [height]` — 播放"由远及近到玩家位置"的开场镜头（默认 80 tick / 12 格 / 6 格高）
  - `path <targets> <json>` — 按 JSON 播放自定义轨道（多段关键帧、位置插值、注视目标、FOV、黑边）
- **示例**: `/sre:camera intro @s 100 16 8`
- **说明**: 游戏开始时自动给本局玩家播放默认开场镜头；详见 `docs/advanced-camera.md`

## 售货机 / 抽奖机 商品管理命令

> 售货机与抽奖机均实现 `GoodsContainer`，以下命令对两者通用（抽奖机额外包含抽奖费用）。
> `<pos>` 为机器方块坐标。所有命令权限均为 2。

### `goods:export <pos> <name>`
将机器当前商品导出为绑定文件
- **说明**: 导出到世界存档目录下的 `goods_bindings/<name>.snbt`（SNBT 文本，可手动编辑）。抽奖机会一并导出抽奖费用与货币。
- **示例**: `/goods:export 100 64 200 spring_shop`

### `goods:import <pos> <name>`
将机器**绑定**到一个绑定文件（导入即绑定）
- **说明**: 把机器绑定到 `goods_bindings/<name>.snbt`，绑定后机器商品**以该文件为准**：
  - 编辑该文件后，所有绑定它的机器会在下次读取时自动同步更新；
  - 通过 `goods:add/remove/cost` 等指令修改已绑定机器，会**回写**到该文件。
- 文件不存在时会报错（请先用 `goods:export` 生成，或手动放置文件）。
- **示例**: `/goods:import 100 64 200 spring_shop`

### `goods:unbind <pos>`
解除机器与绑定文件的关联
- **说明**: 解绑后当前商品保留为机器本地副本，不再与文件同步。
- **示例**: `/goods:unbind 100 64 200`

> 其它商品指令：`goods:add` / `goods:remove` / `goods:list` / `goods:cost` / `goods:lottery add`（`goods:list` 会显示当前绑定的文件）。

## 注释
- 权限等级2通常对应OP权限
- 服务器后台命令只能在服务器控制台执行，不能由玩家执行
- 某些命令可能需要特定的游戏状态才能执行
- 参数用`[]`包围表示可选，`<>`包围表示必需
