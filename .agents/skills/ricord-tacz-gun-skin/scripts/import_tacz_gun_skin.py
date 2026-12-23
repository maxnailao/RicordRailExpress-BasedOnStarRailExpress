#!/usr/bin/env python3
"""
RicordRailExpress TaCZ Bedrock 枪皮一键导入与校验脚本。

功能：
1. 拷贝并规范 geo 模型 identifier -> assets/tacz/rre_skins/geo/<skin_id>.json
2. 拷贝动画并重映射 sound_effects 命名空间 -> assets/tacz/rre_skins/anim/<skin_id>.animation.json
3. 拷贝或生成 display 偏移卡 -> assets/tacz/rre_skins/display/<skin_id>.json
4. 更新 assets/tacz/rre_skins/skins.json 清单（幂等覆盖同 id 条目）
5. 拷贝 .ogg 音频并合并入 assets/tacz/sounds.json（保留已有条目）
6. 拷贝 3D UV 贴图与 2D 图标贴图，并生成 RRE SkinAssetIndex 所需的 2D 物品模型 JSON
7. 合并中英文翻译键到 assets/tacz/lang/zh_cn.json 与 en_us.json
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
from pathlib import Path


DEFAULT_DISPLAY = {
    "display_offset": [0.0, 0.0, 0.0],
    "transform": {
        "scale": {
            "thirdperson": [0.6, 0.6, 0.6],
            "ground": [0.6, 0.6, 0.6],
            "fixed": [1.2, 1.2, 1.2],
        }
    },
}

REQUIRED_BONES = ("idle_view", "thirdperson_hand", "righthand_pos", "lefthand_pos")
RECOMMENDED_CLIPS = ("static_idle", "idle", "draw", "reload", "inspect")


def find_single(directory: Path, patterns: tuple[str, ...], required: bool = True) -> Path | None:
    for pat in patterns:
        matches = sorted(directory.glob(pat))
        if matches:
            return matches[0]
    if required:
        raise FileNotFoundError(f"在 {directory} 中未找到匹配 {patterns} 的文件")
    return None


def remap_animation_sounds(anim_data: dict, sound_folder: str, available_stems: set[str]) -> tuple[int, list[str]]:
    remapped = 0
    missing: list[str] = []
    animations = anim_data.get("animations", {})
    if not isinstance(animations, dict):
        return 0, []

    for clip_name, clip in animations.items():
        if not isinstance(clip, dict):
            continue
        se = clip.get("sound_effects")
        if not isinstance(se, dict):
            continue
        for ts, entry in se.items():
            items = entry if isinstance(entry, list) else [entry]
            for obj in items:
                if not isinstance(obj, dict):
                    continue
                effect = obj.get("effect")
                if not isinstance(effect, str) or not effect.strip():
                    continue
                # 提取末尾音轨名，统一重映射到 tacz:<sound_folder>/<stem>
                stem = re.split(r"[:/]", effect.strip())[-1]
                target = f"tacz:{sound_folder}/{stem}"
                if effect != target:
                    obj["effect"] = target
                    remapped += 1
                if available_stems and stem not in available_stems:
                    missing.append(f"{clip_name}@{ts} -> {target}")
    return remapped, missing


def validate_geo(geo_data: dict) -> list[str]:
    warnings: list[str] = []
    geoms = geo_data.get("minecraft:geometry")
    if not isinstance(geoms, list) or not geoms:
        return ["Geo 文件缺少 minecraft:geometry 数组（可能为旧版格式）"]
    bones = geoms[0].get("bones", [])
    bone_names = {b.get("name") for b in bones if isinstance(b, dict)}
    for req in REQUIRED_BONES:
        if req not in bone_names:
            warnings.append(f"Geo 缺少推荐定位骨骼: {req}")
    return warnings


def validate_anim(anim_data: dict) -> list[str]:
    warnings: list[str] = []
    clips = set(anim_data.get("animations", {}).keys())
    for req in RECOMMENDED_CLIPS:
        if req not in clips:
            warnings.append(f"动画缺少推荐片段: {req}")
    if "melee_3" not in clips and "shoot" not in clips:
        warnings.append("动画缺少开火片段: melee_3 或 shoot")
    return warnings


def main() -> int:
    parser = argparse.ArgumentParser(description="将 TaCZ Bedrock 枪皮资源一键导入 TACZ-ForRicordRailExpress")
    parser.add_argument("--tacz-root", required=True, help="TACZ-ForRicordRailExpress 项目根目录")
    parser.add_argument("--src-dir", required=True, help="待导入的皮肤素材目录（含 geo/anim/display/png/sounds）")
    parser.add_argument("--skin-id", required=True, help="皮肤 ID（全小写下划线，如 revolver_rsh12）")
    parser.add_argument("--skin-type", default="revolver", help="皮肤大类（默认 revolver）")
    parser.add_argument("--sound-folder", default=None, help="音效子目录名（默认从 skin-id 推断）")
    parser.add_argument("--shoot-sound", default=None, help="开火音效文件名（不含 .ogg，如 rsh12_shoot）")
    parser.add_argument("--name-zh", required=True, help="中文显示名称")
    parser.add_argument("--desc-zh", required=True, help="中文简介")
    parser.add_argument("--name-en", default=None, help="英文显示名称（默认同中文）")
    parser.add_argument("--desc-en", default=None, help="英文简介（默认同中文）")
    parser.add_argument("--third-person", default="node", choices=("node", "transform"), help="第三人称定位模式")
    args = parser.parse_args()

    tacz_root = Path(args.tacz_root).resolve()
    res_dir = tacz_root / "src" / "main" / "resources"
    src_dir = Path(args.src_dir).resolve()
    skin_id = args.skin_id.strip().lower()
    skin_type = args.skin_type.strip().lower()
    sound_folder = (args.sound_folder or skin_id.replace(f"{skin_type}_", "", 1)).strip().lower()
    name_en = args.name_en or args.name_zh
    desc_en = args.desc_en or args.desc_zh

    if not res_dir.is_dir():
        print(f"[ERROR] 未找到资源目录: {res_dir}", file=sys.stderr)
        return 1
    if not src_dir.is_dir():
        print(f"[ERROR] 未找到素材目录: {src_dir}", file=sys.stderr)
        return 1

    # 1. 定位源文件
    geo_src = find_single(src_dir, ("*.geo.json", f"{skin_id}.json"))
    anim_src = find_single(src_dir, ("*.animation.json",))
    disp_src = find_single(src_dir, ("*.display.json", "display.json"), required=False)
    icon_src = find_single(src_dir, ("*_icon.png", "icon.png"), required=False)
    tex_candidates = [p for p in sorted(src_dir.glob("*.png")) if p != icon_src]
    if not tex_candidates:
        raise FileNotFoundError(f"在 {src_dir} 中未找到 3D 贴图 .png 文件")
    tex_src = tex_candidates[0]
    if icon_src is None:
        icon_src = tex_src
        print("[WARN] 未找到独立 *_icon.png，将临时复用 3D 贴图作为 2D 图标，建议后续替换为 128x128 透明背景图标。")

    sounds_src_dir = src_dir / "sounds"
    ogg_files = sorted(sounds_src_dir.glob("*.ogg")) if sounds_src_dir.is_dir() else sorted(src_dir.glob("*.ogg"))
    available_stems = {p.stem for p in ogg_files}

    # 2. Geo
    geo_data = json.loads(geo_src.read_text(encoding="utf-8"))
    if isinstance(geo_data.get("minecraft:geometry"), list) and geo_data["minecraft:geometry"]:
        geo_data["minecraft:geometry"][0].setdefault("description", {})["identifier"] = f"geometry.{skin_id}"
    geo_dst = res_dir / "assets" / "tacz" / "rre_skins" / "geo" / f"{skin_id}.json"
    geo_dst.parent.mkdir(parents=True, exist_ok=True)
    geo_dst.write_text(json.dumps(geo_data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # 3. Animation + 音效重映射
    anim_data = json.loads(anim_src.read_text(encoding="utf-8"))
    remapped_count, missing_sounds = remap_animation_sounds(anim_data, sound_folder, available_stems)
    anim_dst = res_dir / "assets" / "tacz" / "rre_skins" / "anim" / f"{skin_id}.animation.json"
    anim_dst.parent.mkdir(parents=True, exist_ok=True)
    anim_dst.write_text(json.dumps(anim_data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # 4. Display
    disp_dst = res_dir / "assets" / "tacz" / "rre_skins" / "display" / f"{skin_id}.json"
    disp_dst.parent.mkdir(parents=True, exist_ok=True)
    if disp_src is not None:
        shutil.copy2(disp_src, disp_dst)
    else:
        disp_dst.write_text(json.dumps(DEFAULT_DISPLAY, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # 5. Sounds & sounds.json
    sounds_dst_dir = res_dir / "assets" / "tacz" / "sounds" / sound_folder
    sounds_json_path = res_dir / "assets" / "tacz" / "sounds.json"
    sounds_json = json.loads(sounds_json_path.read_text(encoding="utf-8")) if sounds_json_path.is_file() else {}
    if ogg_files:
        sounds_dst_dir.mkdir(parents=True, exist_ok=True)
        for ogg in ogg_files:
            shutil.copy2(ogg, sounds_dst_dir / ogg.name)
            sounds_json[f"{sound_folder}/{ogg.stem}"] = {"sounds": [f"tacz:{sound_folder}/{ogg.stem}"]}
        sounds_json_path.write_text(json.dumps(sounds_json, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    shoot_stem = args.shoot_sound
    if not shoot_stem:
        for cand in sorted(available_stems):
            if "shoot" in cand or "fire" in cand:
                shoot_stem = cand
                break
    shoot_sound_id = f"tacz:{sound_folder}/{shoot_stem}" if shoot_stem else None

    # 6. Manifest: assets/tacz/rre_skins/skins.json
    manifest_path = res_dir / "assets" / "tacz" / "rre_skins" / "skins.json"
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.is_file() else {"skins": []}
    skins_list = [s for s in manifest.get("skins", []) if isinstance(s, dict) and s.get("id") != skin_id]
    entry = {
        "id": skin_id,
        "type": skin_type,
        "geo": skin_id,
        "anim": skin_id,
        "display": skin_id,
        "thirdPerson": args.third_person,
    }
    if shoot_sound_id:
        entry["shootSound"] = shoot_sound_id
    skins_list.append(entry)
    manifest["skins"] = skins_list
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # 7. RRE Textures & 2D Item Models
    tex_dst_dir = res_dir / "assets" / "starrailexpress" / "textures" / "item" / "skins" / skin_type
    tex_dst_dir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(tex_src, tex_dst_dir / f"{skin_id}.png")
    shutil.copy2(icon_src, tex_dst_dir / f"{skin_id}_icon.png")

    model_dst_dir = res_dir / "assets" / "starrailexpress" / "models" / "item" / "skins" / skin_type
    model_dst_dir.mkdir(parents=True, exist_ok=True)
    (model_dst_dir / f"{skin_id}.json").write_text(
        json.dumps(
            {
                "parent": "item/generated",
                "textures": {"layer0": f"starrailexpress:item/skins/{skin_type}/{skin_id}_icon"},
            },
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )
    (model_dst_dir / f"{skin_id}_in_hand.json").write_text(
        json.dumps(
            {
                "parent": "item/handheld",
                "textures": {"layer0": f"starrailexpress:item/skins/{skin_type}/{skin_id}_icon"},
            },
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )

    # 8. Lang files
    for lang_code, name_val, desc_val in (("zh_cn", args.name_zh, args.desc_zh), ("en_us", name_en, desc_en)):
        lang_path = res_dir / "assets" / "tacz" / "lang" / f"{lang_code}.json"
        lang_data = json.loads(lang_path.read_text(encoding="utf-8")) if lang_path.is_file() else {}
        lang_data[f"screen.sre.skins.{skin_type}.{skin_id}.name"] = name_val
        lang_data[f"screen.sre.skins.{skin_type}.{skin_id}.desc"] = desc_val
        lang_path.write_text(json.dumps(lang_data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # 9. 校验报告
    warnings = validate_geo(geo_data) + validate_anim(anim_data)
    print(f"[OK] 成功导入 {skin_type}/{skin_id}:")
    print(f"     - 音频: {len(ogg_files)} 个 .ogg (shootSound={shoot_sound_id})")
    print(f"     - 动画: {len(anim_data.get('animations', {}))} 段, 重映射 {remapped_count} 处 sound_effects")
    if warnings:
        print("[WARN] 校验提示:")
        for w in warnings:
            print(f"     - {w}")
    if missing_sounds:
        print("[WARN] 动画引用了以下未在源目录找到的 .ogg 文件:")
        for m in missing_sounds:
            print(f"     - {m}")
    print("\n下一步：请在 RreSkinRegistry.java 的 init() 中添加 registerBedrockSkin(...) 并构建 TACZ-ForRicordRailExpress。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
