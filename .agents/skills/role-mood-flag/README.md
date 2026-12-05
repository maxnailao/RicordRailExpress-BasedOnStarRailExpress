# role-mood-flag Skill

用于 **RicordRailExpress / Wathe / NoellesRoles** 模组开发的 `14×17` 暗黑面具职业旗帜（`mood_<role_id>.png`）逐像素设计与校验技能包。

## 包含内容

```text
role-mood-flag/
├── SKILL.md                      # Agent 核心工作流指令
├── README.md                     # 本说明文档
├── references/
│   ├── pixel-spec.md             # 14×17 精确轮廓、114 像素暗紫外壳、6 阶边框色阶与面口构图规范
│   └── mod-integration.md        # HudMoodRenderer 注册与离线编译验证说明
├── examples/
│   └── corrupt_cop.json          # 完整参考示例（黑警红蓝警灯异瞳旗帜）
└── scripts/
    └── MoodFlagTool.java         # 零第三方依赖 Java 11+/21 单文件工具（render / verify / preview / inspect）
```

## 安装方式（任选其一）

| 使用工具 | 放置路径 |
| --- | --- |
| 项目内共享（通用，推荐） | `<你的模组仓库>/.agents/skills/role-mood-flag/` |
| Antigravity 全局 | `~/.gemini/config/skills/role-mood-flag/` |
| Codex 全局 | `~/.codex/skills/role-mood-flag/` |
| Claude Code 全局 | `~/.claude/skills/role-mood-flag/` |

将整个 `role-mood-flag` 文件夹解压到上述任一目录即可生效，之后直接对 Agent 说例如：
> 「用 role-mood-flag 技能，给 `<职业名>` 设计一个 14×17 专属职业旗帜并接入 HUD」

## 命令行直接使用 `MoodFlagTool.java`

只需本机已安装 JDK 11+（Minecraft 1.21 模组开发均自带 JDK 21），无需编译或安装任何依赖：

```bash
# 1. 从 JSON 配置渲染 14x17 PNG 并自动执行严格像素校验
java scripts/MoodFlagTool.java render examples/corrupt_cop.json out/mood_corrupt_cop.png

# 2. 校验已有旗帜 PNG 是否符合官方外轮廓、暗紫底色与 6 阶对称色阶
java scripts/MoodFlagTool.java verify out/mood_corrupt_cop.png

# 3. 生成多方案 12x/4x/2x/1x 对比预览图（可附带官方参考目录对照）
java scripts/MoodFlagTool.java preview out/compare.png examples/corrupt_cop.json --refs "<hud目录>"

# 4. 分析单张旗帜的 ASCII 像素图与色阶，或把整个 hud 目录拼成总览表防撞色
java scripts/MoodFlagTool.java inspect out/mood_corrupt_cop.png
java scripts/MoodFlagTool.java inspect "<hud目录>" out/all_flags.png
```
