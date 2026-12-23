# ricord-tacz-gun-skin

面向 **RicordRailExpress + TACZ-ForRicordRailExpress** 的 TaCZ Bedrock 3D 枪皮标准导入 Skill。

## 包含文件

- `SKILL.md`：Agent 主流程手册（YAML frontmatter + 5 步标准导入与验收清单）
- `scripts/import_tacz_gun_skin.py`：一键资产迁移与校验脚本（处理 `skins.json`、`geo`、`anim` 音效命名空间重映射、`display`、`sounds.json`、RRE 2D 模型/贴图与中英文 `lang`）
- `examples/`：`skins.json` 条目、Display 卡与 RRE 2D 图标模型模板
- `references/architecture.md`：双模组零硬依赖桥接架构与渲染/皮肤同步管线说明
- `references/model-and-animation-spec.md`：Bedrock 骨骼节点、动画片段名、音效规范与姿势坐标说明
- `references/troubleshooting.md`：实战踩坑与快速排查手册

## 安装方式

将 `ricord-tacz-gun-skin` 目录放到任意支持的 Skill 发现路径即可：
- 项目工作区：`<repo>/.agents/skills/ricord-tacz-gun-skin/`（已默认置于 RicordRailExpress 仓库）
- 全局用户目录：`~/.gemini/config/skills/ricord-tacz-gun-skin/`
