"""Convert the Blockbench bear-trap model (bedrock_entity) into GeckoLib assets.

Usage:
    python tools/convert_bear_trap_model.py [path/to/bear_trap.bbmodel]

Outputs (under src/main/resources/assets/noellesroles):
    geo/entity/bear_trap.geo.json
    animations/entity/bear_trap.animation.json
    textures/entity/bear_trap.png     (merged 5-texture atlas, padded)
    textures/item/bear_trap.png       (16x16 inventory icon)

The bbmodel stores per-face UVs that always cover the full 16x16 material tile,
so the atlas packs each material into an 18px-tall slot (1px replicated border)
and every face UV is offset into its material slot.
"""

from __future__ import annotations

import base64
import io
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

DEFAULT_MODEL = Path(r"C:\Users\殷子竣\Desktop\AI建模\捕兽夹\bear_trap.bbmodel")
ASSET_ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/noellesroles"

TILE = 16
PAD = 1
SLOT = TILE + PAD * 2  # 18
ATLAS_H = 128  # power of two; 5 slots use the first 90 rows

# Model is authored around x=8,z=8 (Blockbench world origin) -> recenter on entity origin.
SHIFT_XZ = 8.0
JAW_OPEN_DEGREES = 50.0


def load_model(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def extract_textures(model: dict) -> list[Image.Image]:
    textures = []
    for entry in model["textures"]:
        raw = entry["source"].split(",", 1)[1]
        textures.append(Image.open(io.BytesIO(base64.b64decode(raw))).convert("RGBA").resize((TILE, TILE)))
    return textures


def build_atlas(textures: list[Image.Image]) -> Image.Image:
    atlas = Image.new("RGBA", (SLOT, ATLAS_H), (0, 0, 0, 0))
    for index, texture in enumerate(textures):
        top = index * SLOT
        left = PAD
        atlas.paste(texture, (left, top + PAD))
        # replicate the 1px border so mipmapping does not bleed between slots
        top_row = texture.crop((0, 0, TILE, 1))
        bottom_row = texture.crop((0, TILE - 1, TILE, TILE))
        atlas.paste(top_row, (left, top))
        atlas.paste(bottom_row, (left, top + PAD + TILE))
        left_col = texture.crop((0, 0, 1, TILE))
        right_col = texture.crop((TILE - 1, 0, TILE, TILE))
        atlas.paste(left_col, (0, top + PAD))
        atlas.paste(right_col, (SLOT - 1, top + PAD))
        atlas.putpixel((0, top), texture.getpixel((0, 0)))
        atlas.putpixel((SLOT - 1, top), texture.getpixel((TILE - 1, 0)))
        atlas.putpixel((0, top + SLOT - 1), texture.getpixel((0, TILE - 1)))
        atlas.putpixel((SLOT - 1, top + SLOT - 1), texture.getpixel((TILE - 1, TILE - 1)))
    return atlas


def uv_for_face(face: dict) -> dict:
    u0, v0, u1, v1 = face["uv"]
    texture_index = face["texture"]
    return {
        "uv": [PAD + u0, texture_index * SLOT + PAD + v0],
        "uv_size": [u1 - u0, v1 - v0],
    }


def cube_json(element: dict) -> dict:
    frm = element["from"]
    to = element["to"]
    cube = {
        "origin": [frm[0] - SHIFT_XZ, frm[1], frm[2] - SHIFT_XZ],
        "size": [to[0] - frm[0], to[1] - frm[1], to[2] - frm[2]],
    }
    rotation = element.get("rotation")
    if rotation and any(abs(value) > 1e-6 for value in rotation):
        pivot = element.get("origin") or [SHIFT_XZ, 1.6, SHIFT_XZ]
        cube["rotation"] = rotation
        cube["pivot"] = [pivot[0] - SHIFT_XZ, pivot[1], pivot[2] - SHIFT_XZ]
    cube["uv"] = {name: uv_for_face(face) for name, face in element["faces"].items()}
    return cube


def build_geometry(model: dict) -> dict:
    elements = {element["uuid"]: element for element in model["elements"]}

    def collect_cubes(node) -> list[dict]:
        if isinstance(node, str):
            return [cube_json(elements[node])]
        cubes = []
        for child in node.get("children", []):
            cubes.extend(collect_cubes(child))
        return cubes

    def build_bone(node, parent: str | None = None) -> list[dict]:
        if isinstance(node, str):
            return []
        pivot = node.get("origin") or [SHIFT_XZ, 0.0, SHIFT_XZ]
        bone = {
            "name": node["name"],
            "pivot": [pivot[0] - SHIFT_XZ, pivot[1], pivot[2] - SHIFT_XZ],
            "cubes": [cube_json(elements[child]) for child in node.get("children", []) if isinstance(child, str)],
        }
        if parent:
            bone["parent"] = parent
        bones = [bone]
        for child in node.get("children", []):
            if not isinstance(child, str):
                bones.extend(build_bone(child, node["name"]))
        return bones

    bones: list[dict] = []
    for root in model["outliner"]:
        bones.extend(build_bone(root))

    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.bear_trap",
                    "texture_width": SLOT,
                    "texture_height": ATLAS_H,
                    "visible_bounds_width": 3,
                    "visible_bounds_height": 2,
                    "visible_bounds_offset": [0, 0.5, 0],
                },
                "bones": bones,
            }
        ],
    }


def build_animations() -> dict:
    jaw_l_open = [JAW_OPEN_DEGREES, 0, 0]
    jaw_r_open = [-JAW_OPEN_DEGREES, 0, 0]
    closed = [0, 0, 0]

    def keyframes(open_value: list[float], length: float, snap_at: float | None = None) -> dict:
        if snap_at is None:
            return {"0.0": open_value, f"{length:.2f}": open_value}
        return {"0.0": open_value, f"{snap_at:.2f}": closed, f"{length:.2f}": closed}

    return {
        "format_version": "1.8.0",
        "animations": {
            "animation.bear_trap.open_hold": {
                "loop": True,
                "animation_length": 2.0,
                "bones": {
                    "jaw_l": {"rotation": keyframes(jaw_l_open, 2.0)},
                    "jaw_r": {"rotation": keyframes(jaw_r_open, 2.0)},
                },
            },
            "animation.bear_trap.close": {
                "loop": False,
                "animation_length": 0.5,
                "bones": {
                    "jaw_l": {"rotation": keyframes(jaw_l_open, 0.5, snap_at=0.06)},
                    "jaw_r": {"rotation": keyframes(jaw_r_open, 0.5, snap_at=0.06)},
                },
            },
        },
    }


def build_item_icon(textures: list[Image.Image]) -> Image.Image:
    iron = textures[0]
    steel = textures[1]
    rust = textures[2]
    chain = textures[4]

    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw = ImageDraw.Draw(icon)

    iron_dark = (58, 58, 66, 255)
    iron_light = (108, 108, 118, 255)
    steel_color = steel.getpixel((4, 4))
    steel_bright = steel.getpixel((10, 10))
    rust_color = rust.getpixel((5, 5))
    chain_color = chain.getpixel((6, 6))

    # chain: two links trailing to the right
    draw.point([(11, 13), (12, 13), (12, 12), (13, 12), (13, 11), (14, 11)], fill=chain_color)

    # iron base ring
    draw.ellipse((1, 7, 14, 15), outline=iron_dark, width=2)
    draw.arc((1, 7, 14, 15), 20, 160, fill=iron_light, width=1)

    # springs on both hinges
    draw.rectangle((1, 9, 2, 10), fill=steel_color)
    draw.rectangle((13, 9, 14, 10), fill=steel_color)

    # rusty pressure plate
    draw.rectangle((6, 10, 9, 12), fill=rust_color)
    draw.point((7, 11), fill=(150, 95, 55, 255))
    draw.point((9, 10), fill=iron_light)

    # open jaws (steel arcs) with teeth pointing inward
    draw.line([(3, 9), (3, 6), (5, 4), (8, 3)], fill=steel_color)
    draw.line([(12, 9), (12, 6), (10, 4), (8, 3)], fill=steel_color)
    for tooth in [(4, 5), (6, 4), (8, 3), (10, 4), (11, 5)]:
        draw.point(tooth, fill=steel_bright)
    draw.point((3, 6), fill=steel_bright)
    draw.point((12, 6), fill=steel_bright)
    return icon


def main() -> None:
    model_path = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_MODEL
    model = load_model(model_path)
    textures = extract_textures(model)

    geo_dir = ASSET_ROOT / "geo/entity"
    anim_dir = ASSET_ROOT / "animations/entity"
    texture_dir = ASSET_ROOT / "textures/entity"
    item_dir = ASSET_ROOT / "textures/item"
    for directory in (geo_dir, anim_dir, texture_dir, item_dir):
        directory.mkdir(parents=True, exist_ok=True)

    (geo_dir / "bear_trap.geo.json").write_text(
        json.dumps(build_geometry(model), indent=2, ensure_ascii=False), encoding="utf-8")
    (anim_dir / "bear_trap.animation.json").write_text(
        json.dumps(build_animations(), indent=2, ensure_ascii=False), encoding="utf-8")
    build_atlas(textures).save(texture_dir / "bear_trap.png")
    build_item_icon(textures).save(item_dir / "bear_trap.png")
    print("wrote bear_trap geo/anim/textures + item icon")


if __name__ == "__main__":
    main()
