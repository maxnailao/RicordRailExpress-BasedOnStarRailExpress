---
name: role-mood-flag
description: >-
  Design, prototype, pixel-verify, and wire custom 14x17 dark-mask role mood flags
  (mood_<role_id>.png) for RicordRailExpress / Wathe / NoellesRoles mods. Use when
  designing a new role HUD flag, refining an existing 14x17 mood sprite, checking
  official dark-purple shell / 6-step frame ramp compliance, or registering a role
  mood icon in HudMoodRenderer.
---

# Role Mood Flag Designer (`14×17` Dark Mask)

Create pixel-accurate `14×17` HUD mood flags (`mood_<role_id>.png`) that strictly match the official dark-mask architecture (`mood_pelican.png`, `mood_arsonist.png`, `mood_roulette_devil.png`, `mood_candlebearer.png`), pass automated pixel verification, and integrate cleanly into `HudMoodRenderer`.

## Prerequisites

- **JDK 11+ / Java 21** (`java` on `PATH`) to run the zero-dependency helper [MoodFlagTool.java](./scripts/MoodFlagTool.java) directly with `java <path>/MoodFlagTool.java ...`.
- Read [pixel-spec.md](./references/pixel-spec.md) before designing colors or facial pixels.
- Read [mod-integration.md](./references/mod-integration.md) when wiring the finished flag into a Wathe / StarRailExpress / NoellesRoles repository.

## Workflow

### 1. Gather Role Identity & Collision Context

Before drawing any pixels:

1. **Identify the role**: confirm `role_id` (snake_case, e.g. `corrupt_cop`), faction/team (`RoleTeam`), theme color, backstory, signature props, and emotional vibe.
2. **Scan existing flags for collisions**: if working inside a mod repo with `src/main/resources/assets/noellesroles/textures/gui/sprites/hud/`, generate a temporary contact sheet and inspect it visually so the new flag's frame hue and eye/mouth silhouette do not collide with existing roles:
   ```bash
   java <skill_dir>/scripts/MoodFlagTool.java inspect "<hud_dir>" "<temp_dir>/all_flags.png"
   ```
   Inspect `<temp_dir>/all_flags.png` with an image viewer / `read_file`.

### 2. Design 3–5 Prototype Specs

Write candidate JSON specs (see [corrupt_cop.json](./examples/corrupt_cop.json)) obeying every hard rule in [pixel-spec.md](./references/pixel-spec.md):

- **Exact `14×17` silhouette**: 194 opaque pixels, 44 transparent pixels, zero semi-transparent anti-aliasing.
- **114 invariant dark-purple/black shell pixels**: never alter `A` (`#000000`), `B` (`#1F1620`), `C` (`#120913`), `F` (`#231724`), `J` (`#2E222F`) outside the editable face (`y=4..8`, `x=3..5, 8..10`) and mouth (`y=10..11`, `x=4..9`) cavities.
- **6-step symmetric frame ramp** (`K > G > E > H > D > N`): follow the official luminance curve (desaturated peak glint `K` at cheekbones `(2,7)/(11,7)` down to deep crease `N` at `(4,13)/(5,14)`).
- **Disciplined pixel economy**: keep eyes separated from the frame by a clean `F` (`#231724`) moat on `x=3,10` unless an intentional cheek-flare motif is used; optimize readability at **1× and 2× HUD scale**, not only at 12× zoom.

### 3. Visually Compare Prototypes Side-by-Side

Render a comparison sheet with 12× zoomed views, 4×/2×/1× dark & daylight HUD strips, and official reference flags:

```bash
java <skill_dir>/scripts/MoodFlagTool.java preview "<temp_dir>/compare.png" \
  "<temp_dir>/v1.json" "<temp_dir>/v2.json" "<temp_dir>/v3.json" \
  --refs "<hud_dir>"
```

Inspect `<temp_dir>/compare.png` visually and iterate until:
- The role's identity reads instantly at 2×/1× on both dark and bright backgrounds.
- Frame contrast, metallic/velvet depth, and dark-purple shell integration sit naturally beside `pelican`, `arsonist`, `roulette_devil`, `candlebearer`, and `vig`.

### 4. Render Final PNG & Run Strict Verification

Render the chosen spec directly to the target path (auto-verifies after writing):

```bash
java <skill_dir>/scripts/MoodFlagTool.java render "<temp_dir>/final.json" \
  "<output_dir>/mood_<role_id>.png"
```

Or verify any hand-edited PNG independently:

```bash
java <skill_dir>/scripts/MoodFlagTool.java verify "<output_dir>/mood_<role_id>.png" \
  --refs "<hud_dir>"
```

Confirm the output reports `VERIFIED OK` with `114/114` shell pixels matched, `194` opaque / `44` transparent pixels, symmetric 6-step frame ramp, and zero semi-transparent pixels.

### 5. Wire Into Mod Code (Optional — Mod Repositories Only)

When working inside RicordRailExpress / Wathe / NoellesRoles, follow [mod-integration.md](./references/mod-integration.md) to:
1. Place the sprite at `src/main/resources/assets/noellesroles/textures/gui/sprites/hud/mood_<role_id>.png`.
2. Register `<role_id>` in `HudMoodRenderer.java` (either in `ROLE_MOOD_FLAG_IDS` for `NEUTRAL_INDEPENDENT_WIN`, or in `getMoodIconByTeam` for other teams).
3. Run an offline incremental compile check (`compileJava processResources --offline`).

### 6. Clean Up Temporary Files

Remove all temporary JSON specs and preview PNGs generated outside the target asset path before finishing.
