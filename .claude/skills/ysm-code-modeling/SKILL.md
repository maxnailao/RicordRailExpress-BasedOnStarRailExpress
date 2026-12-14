---
name: ysm-code-modeling
description: Build and validate Yes Steve Model player packs with code and offline rendering, without requiring Blockbench or a graphical model editor.
---

# YSM Code Modeling

Use the official YSM documentation for the target mod version:
- https://yesstevemodel.github.io/wiki/type/
- https://yesstevemodel.github.io/wiki/struct/
- https://yesstevemodel.github.io/wiki/ysm-uv-standard/

Build a new geometry and texture from the requested reference. Do not reuse user-excluded models. An official default skeleton and its permitted animations may be used for compatibility; strip its geometry before building a new character.

Deliver Bedrock 1.12.0 geometry, Bedrock 1.8.0 animations, PNG textures, and a spec-2 ysm.json whose paths resolve within the model directory. Folder and zip packs are valid YSM formats. An encrypted .ysm must be exported by the mod; never rename a zip to .ysm.

16 units equal one block; ground is y=0, front is -z. Keep animated joints and item locators at their actual anatomical positions. Retain the official names and parent relationships for inherited animations. Put leg straps under the corresponding leg, sleeves under arms, and hair under the head. First-person geometry must contain only the arm trees, with zero top-level arm rotation.

Use tilted cuboids for slopes and flowing hair; avoid stair-step curves. Thin cutout faces need alpha-tested rendering and consistent front/back UVs. Use explicit face UVs for sub-unit dimensions. For a texture whose geometry resolution equals PNG resolution, every visible face needs integer UV coordinates and integer nonzero sizes with absolute dimensions at least one pixel. Do not share directional illustrations between opposite faces without checking orientation.

For refined anime cuboid characters, separate fringe, temple, rear and ponytail groups. Build independent longitudinal strands following the scalp, with thicker roots and narrowing tips; avoid horizontal stacked slabs, uniform blocks and a single hair mass. Chamfer the head in multiple directions. Connect clothing and limbs through shared tapered profiles, vary garment thickness along the body, and fit accessories to the local surface angle. Subtle pose offsets must preserve animated joint continuity. Inspect these features in the exported geometry rather than judging cube count alone.

Soft color means harmonious hues and continuous shade transitions, not raising every dark material to pale gray. Preserve the character's clothing/skin/hair tonal separation. If the user sets an accent-area limit, measure visible material ownership after alpha/depth testing; skin saturation alone is not an accent proxy.

When a user approves an eye construction method, retain the method rather than freezing that character's appearance. Generate layered cuboid eyes from character-specific parameters: aspect ratio, spacing, eyelid and liner shape, pupil proportions, iris palette, and highlight placement. Derive those parameters from the current character reference; an approved eye profile is an example, not a universal default.

Validate JSON, parent ordering and cycles, unique names, every file reference, texture resolution, UV bounds and minimum sizes, animation bone references, locators, and zip CRC. Render front, side, rear, three-quarter, face closeup, first-person arms, and representative motion poses from the exported files. Inspect rendered images. Report software renders separately from in-game verification; do not claim game compatibility has been tested without running the consuming mod.
