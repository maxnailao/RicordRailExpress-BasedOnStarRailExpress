# 14×17 Official Dark-Mask Mood Flag Pixel Specification

Derived directly from the canonical official HUD sprites:
`mood_pelican.png`, `mood_arsonist.png`, `mood_roulette_devil.png`, `mood_candlebearer.png`.

## 1. Canvas & Alpha Contract

- **Dimensions**: `14 × 17` pixels, 32-bit ARGB PNG.
- **Alpha values**: strictly `0` (transparent) or `255` (opaque). Never use semi-transparent pixels or soft anti-aliasing.
- **Pixel budget**: `194` opaque pixels, `44` transparent pixels (`238` total).

## 2. Canonical 14×17 Pixel Template

Legend:
- `.` = Transparent (`#00000000`, `44` px)
- `A B C F J` = **114 invariant dark-purple/black shell pixels** (MUST NOT change)
- `K G E H D N` = **44 symmetric 6-step frame trim pixels** (role-themed)
- `f` = **24 editable brow/eye/cheek pixels** (`y=4..8`)
- `m` = **12 editable mouth/jaw emblem pixels** (`y=10..11`)

```text
     x: 01234567890123
y=00:   .ABCCAAAACCBA.
y=01:   BBDAACCCCAADBB
y=02:   BEECFFFFFFCEEB
y=03:   AGHAAAAAAAAHGA
y=04:   ADHAfCCCCfAHDA
y=05:   ABGCffFFffCGBA
y=06:   .BGfffFFfffGB.
y=07:   .JKfffFFfffKJ.
y=08:   .JGfffFFfffGJ.
y=09:   .JHCCFFFFCCHJ.
y=10:   .BHCmmmmmmCHB.
y=11:   .BECmmmmmmCEB.
y=12:   .BEDBCCCCBDEB.
y=13:   ..BENBBBBNEB..
y=14:   ...ADNJJNDA...
y=15:   ....ADDDDA....
y=16:   .....AAAA.....
```

## 3. Invariant Shell Palette (5 Colors, 114 Pixels)

| Token | Hex (ARGB) | Role in Shell | Count |
| --- | --- | --- | --- |
| `A` | `#FF000000` | Pure black outer border, brow visor bar (`y=3, x=3..10`), chin tip (`y=16, x=5..8`) | 34 |
| `C` | `#FF120913` | Deepest dark-plum inner shadow (cap crease, brow dip, mouth borders, lower jaw shadow) | 28 |
| `B` | `#FF1F1620` | Dark-plum mask body (ears/temples, outer vertical walls, inner chin) | 26 |
| `F` | `#FF231724` | Mid dark-purple face plate (forehead `y=2`, nose bridge `x=6..7 y=5..8`, upper lip `y=9`) | 18 |
| `J` | `#FF2E222F` | Lighter dark-purple cheek rim (`x=1,12 y=7..9`) and chin center highlight (`x=6..7 y=14`) | 8 |

## 4. 6-Step Frame Trim Ramp (`K > G > E > H > D > N`)

All 44 frame pixels are strictly left-right mirrored (`x` ↔ `13 - x`). Keep brightness monotonically descending from `K` to `N`:

| Step | Coordinates (left half; mirror `13 - x`) | Lighting Role | Typical HSB Rule |
| --- | --- | --- | --- |
| `K` | `(2,7)` | Peak cheekbone specular glint | High brightness (`80–100%`), sharply reduced saturation (`3–28%`) |
| `G` | `(1,3)`, `(2,5)`, `(2,6)`, `(2,8)` | Bright horn tips & upper cheeks | Bright highlight (`62–100%` B) |
| `E` | `(1,2)`, `(2,2)`, `(2,11)`, `(2,12)`, `(3,13)` | Core theme midtone (horns & jawline) | Primary role hue (`36–98%` B; `35–55%` for dark themes) |
| `H` | `(2,3)`, `(2,4)`, `(2,9)`, `(2,10)` | Mid-shadow under horns & cheeks | ~`65–75%` of `E`'s brightness |
| `D` | `(2,1)`, `(1,4)`, `(3,12)`, `(4,14)`, `(5,15)`, `(6,15)` | Deep shadow (horn roots & chin under-rim) | ~`40–50%` of `E`'s brightness (`15–49%` B) |
| `N` | `(4,13)`, `(5,14)` | Darkest transition crease into dark-plum chin | ~`18–25%` of `E`'s brightness (`7–19%` B) |

### Official Ramp Benchmarks

| Reference Flag | Hue Family | `K` Peak | `G` Hi | `E` Mid | `H` Shd | `D` Deep | `N` Crease |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `mood_pelican` | Olive green (`H≈76°`) | `#C0CF95` | `#A8CD40` | `#708A27` | `#46551A` | `#283110` | `#101309` |
| `mood_arsonist` | Flame orange (`H≈31°`) | `#F7EADD` | `#FDC180` | `#C86C07` | `#955209` | `#5F3509` | `#241709` |
| `mood_roulette_devil` | Indigo blue (`H≈226°`) | `#A6AFCC` | `#5F75BD` | `#35467C` | `#222C4D` | `#161C2F` | `#0B0D13` |
| `mood_candlebearer` | Warm gold (`H≈40°`) | `#FDFBF6` | `#FEE7B7` | `#F9AC14` | `#C3860A` | `#7C560A` | `#30240C` |
| `mood_corrupt_cop` | Obsidian gunmetal (`H≈216°`) | `#C5D2E0` | `#74869E` | `#3E4B5E` | `#283140` | `#171D26` | `#0A0D12` |

## 5. Face (`y=4..8`) & Mouth (`y=10..11`) Pixel Grammar

1. **Eye/frame separation**: Keeping `x=3` and `x=10` as `F` (`#231724`) on `y=6..8` creates a clean 1-pixel dark-purple moat so glowing eyes never bleed into the `G`/`K` cheek rim (used by `candlebearer`, `vig`, `corrupt_cop`). Only paint `(3,7)/(10,7)` when deliberately linking cheek markings into the cheekbone glint (like `pelican` or `roulette_devil`).
2. **Brow anchors (`y=4..5`)**: `(4,4)/(9,4)` and `(4..5,5)/(8..9,5)` set the expression's emotional read:
   - Outward-high → inward-low diagonal (`\` / `/`) reads as fierce, wrathful, or cold-blooded.
   - Soft inner curve reads as calm, mysterious, or smiling.
3. **Asymmetric accents**: Keep the 44-pixel outer frame symmetric, and reserve asymmetry (such as `corrupt_cop`'s left-red / right-blue siren eyes) for high-storytelling interior accents.
4. **Mouth archetypes (`6×2` grid at `x=4..9, y=10..11`)**:
   - **Downturned scowl** (inverse of `vig`'s smile): bright arched top on `y=10` (`s S W W S s`), dropped corners on `y=11` (`r C C C C u`).
   - **Clenched grin / teeth** (`arsonist`, `roulette_devil`): alternating dark/bright teeth pixels across `y=10..11`.
   - **Small beak / medallion / flame** (`pelican`, `candlebearer`): centered `2×2` or `4×2` core on `x=6..7` flanked by `C`.
5. **Palette discipline**: Target 14–20 total colors (5 shell + 6 frame + 3–9 crisp face/mouth colors). Always verify readability at `1×` and `2×` on both dark and light HUD backgrounds.
