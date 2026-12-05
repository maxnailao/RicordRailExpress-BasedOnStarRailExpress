import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/**
 * Zero-dependency Java 11+/21 single-file tool for designing, rendering,
 * previewing, inspecting, and strictly verifying 14x17 dark-mask role mood flags.
 *
 * Usage:
 *   java MoodFlagTool.java render  <spec.json> <output.png> [--refs <hud_dir>]
 *   java MoodFlagTool.java verify  <target.png> [--refs <hud_dir>]
 *   java MoodFlagTool.java preview <out_sheet.png> <spec_or_png...> [--refs <hud_dir>]
 *   java MoodFlagTool.java inspect <png_or_dir> [out_contact_sheet.png]
 */
public class MoodFlagTool {
    static final int W = 14;
    static final int H = 17;

    // Canonical 14x17 template derived from official pelican/arsonist/roulette_devil/candlebearer sprites:
    //   '.' = transparent (44 px)
    //   'A','B','C','F','J' = invariant dark-purple/black shell (114 px)
    //   'K','G','E','H','D','N' = symmetric 6-step frame ramp (44 px)
    //   'f' = editable brow/eye/cheek pixels (24 px)
    //   'm' = editable mouth/jaw pixels (12 px)
    static final String[] CANONICAL_TEMPLATE = {
        ".ABCCAAAACCBA.",
        "BBDAACCCCAADBB",
        "BEECFFFFFFCEEB",
        "AGHAAAAAAAAHGA",
        "ADHAfCCCCfAHDA",
        "ABGCffFFffCGBA",
        ".BGfffFFfffGB.",
        ".JKfffFFfffKJ.",
        ".JGfffFFfffGJ.",
        ".JHCCFFFFCCHJ.",
        ".BHCmmmmmmCHB.",
        ".BECmmmmmmCEB.",
        ".BEDBCCCCBDEB.",
        "..BENBBBBNEB..",
        "...ADNJJNDA...",
        "....ADDDDA....",
        ".....AAAA....."
    };

    static final Map<Character, Integer> SHELL_COLORS = Map.of(
        'A', 0xFF000000,
        'B', 0xFF1F1620,
        'C', 0xFF120913,
        'F', 0xFF231724,
        'J', 0xFF2E222F
    );

    static final char[] FRAME_STEPS = {'K', 'G', 'E', 'H', 'D', 'N'};
    static final String[] DEFAULT_REFS = {
        "mood_pelican.png",
        "mood_arsonist.png",
        "mood_roulette_devil.png",
        "mood_candlebearer.png",
        "mood_vig.png"
    };
    static final String[] CANONICAL_REFS = {
        "mood_pelican.png",
        "mood_arsonist.png",
        "mood_roulette_devil.png",
        "mood_candlebearer.png"
    };

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));

        if (args.length < 1) {
            printUsage();
            System.exit(1);
        }
        String cmd = args[0].toLowerCase(Locale.ROOT);
        try {
            switch (cmd) {
                case "render" -> cmdRender(args);
                case "verify" -> cmdVerify(args);
                case "preview" -> cmdPreview(args);
                case "inspect" -> cmdInspect(args);
                default -> {
                    System.err.println("Unknown command: " + cmd);
                    printUsage();
                    System.exit(1);
                }
            }
        } catch (Exception e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(1);
        }
    }

    static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  java MoodFlagTool.java render  <spec.json> <output.png> [--refs <hud_dir>]");
        System.out.println("  java MoodFlagTool.java verify  <target.png> [--refs <hud_dir>]");
        System.out.println("  java MoodFlagTool.java preview <out_sheet.png> <spec_or_png...> [--refs <hud_dir>]");
        System.out.println("  java MoodFlagTool.java inspect <png_or_dir> [out_contact_sheet.png]");
    }

    // ==================== COMMANDS ====================

    static void cmdRender(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException("render requires <spec.json> <output.png>");
        Path specPath = Path.of(args[1]);
        Path outPath = Path.of(args[2]);
        Path refsDir = parseRefsOption(args, 3);

        Spec spec = loadSpec(specPath);
        BufferedImage img = renderSpec(spec);
        if (outPath.getParent() != null) Files.createDirectories(outPath.getParent());
        ImageIO.write(img, "PNG", outPath.toFile());
        System.out.println("Rendered: " + outPath.toAbsolutePath());

        boolean ok = verifyImage(ImageIO.read(outPath.toFile()), outPath.toString(), refsDir);
        if (!ok) System.exit(1);
    }

    static void cmdVerify(String[] args) throws Exception {
        if (args.length < 2) throw new IllegalArgumentException("verify requires <target.png>");
        Path target = Path.of(args[1]);
        Path refsDir = parseRefsOption(args, 2);
        BufferedImage img = readPng(target);
        boolean ok = verifyImage(img, target.toString(), refsDir);
        if (!ok) System.exit(1);
    }

    static void cmdPreview(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException("preview requires <out_sheet.png> <item1> [...]");
        Path outPath = Path.of(args[1]);
        List<String> itemArgs = new ArrayList<>();
        Path refsDir = null;
        for (int i = 2; i < args.length; i++) {
            if ("--refs".equals(args[i]) && i + 1 < args.length) {
                refsDir = Path.of(args[++i]);
            } else {
                itemArgs.add(args[i]);
            }
        }
        if (itemArgs.isEmpty()) throw new IllegalArgumentException("preview requires at least one spec.json or .png item");

        List<NamedImage> items = new ArrayList<>();
        for (String pStr : itemArgs) {
            Path p = Path.of(pStr);
            if (pStr.toLowerCase(Locale.ROOT).endsWith(".json")) {
                Spec spec = loadSpec(p);
                String label = (spec.name != null && !spec.name.isBlank()) ? spec.name : stripExt(p.getFileName().toString());
                items.add(new NamedImage(label, renderSpec(spec)));
            } else {
                String label = stripExt(p.getFileName().toString()).replaceFirst("^mood_", "");
                items.add(new NamedImage(label, readPng(p)));
            }
        }

        List<NamedImage> refs = new ArrayList<>();
        if (refsDir != null && Files.isDirectory(refsDir)) {
            for (String refName : DEFAULT_REFS) {
                Path rp = refsDir.resolve(refName);
                if (Files.isRegularFile(rp)) {
                    refs.add(new NamedImage(stripExt(refName).replaceFirst("^mood_", ""), readPng(rp)));
                }
            }
        }

        int cols = Math.max(items.size(), Math.min(5, Math.max(1, refs.size())));
        int scale = 12;
        int cellW = W * scale + 38;
        int cellH = H * scale + 48;
        int stripH = 76;
        int refRows = refs.isEmpty() ? 0 : (refs.size() + cols - 1) / cols;
        int totalH = cellH + stripH + refRows * cellH + 12;

        BufferedImage sheet = new BufferedImage(cols * cellW, totalH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x23, 0x25, 0x2B));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font("SansSerif", Font.BOLD, 12));

        // Top row: candidate variants at 12x
        for (int i = 0; i < items.size(); i++) {
            int ox = i * cellW + 18;
            drawSprite(g, items.get(i).img, ox, 30, scale, true);
            g.setColor(Color.WHITE);
            g.drawString(items.get(i).name, ox, 20);
        }

        // Middle strip: 4x, 2x, 1x on dark HUD + 2x on bright daylight background
        int stripY = cellH + 4;
        g.setColor(new Color(0x16, 0x18, 0x1D));
        g.fillRect(0, stripY, sheet.getWidth(), stripH);
        for (int i = 0; i < items.size(); i++) {
            int ox = i * cellW + 18;
            BufferedImage spr = items.get(i).img;
            drawSprite(g, spr, ox, stripY + 4, 4, false);
            drawSprite(g, spr, ox + 64, stripY + 20, 2, false);
            drawSprite(g, spr, ox + 98, stripY + 28, 1, false);
            g.setColor(new Color(0x7B, 0x8F, 0xA3));
            g.fillRect(ox + 120, stripY + 12, 46, 52);
            drawSprite(g, spr, ox + 129, stripY + 21, 2, false);
        }

        // Bottom row(s): official references at 12x
        for (int i = 0; i < refs.size(); i++) {
            int c = i % cols;
            int r = i / cols;
            int ox = c * cellW + 18;
            int oy = cellH + stripH + 8 + r * cellH + 30;
            drawSprite(g, refs.get(i).img, ox, oy, scale, true);
            g.setColor(new Color(0xAA, 0xBB, 0xCC));
            g.drawString("ref: " + refs.get(i).name, ox, oy - 10);
        }

        g.dispose();
        if (outPath.getParent() != null) Files.createDirectories(outPath.getParent());
        ImageIO.write(sheet, "PNG", outPath.toFile());
        System.out.println("Wrote preview sheet: " + outPath.toAbsolutePath());
    }

    static void cmdInspect(String[] args) throws Exception {
        if (args.length < 2) throw new IllegalArgumentException("inspect requires <png_or_dir> [out_contact_sheet.png]");
        Path target = Path.of(args[1]);
        if (Files.isDirectory(target)) {
            if (args.length < 3) {
                throw new IllegalArgumentException("inspect on a directory requires [out_contact_sheet.png]");
            }
            Path outPath = Path.of(args[2]);
            List<Path> files = new ArrayList<>();
            try (var stream = Files.list(target)) {
                stream.filter(p -> {
                    String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    return n.startsWith("mood_") && n.endsWith(".png");
                }).sorted(Comparator.comparing(p -> p.getFileName().toString())).forEach(files::add);
            }
            if (files.isEmpty()) throw new IllegalArgumentException("No mood_*.png files found in " + target);

            int scale = 8;
            int cols = 8;
            int rows = (files.size() + cols - 1) / cols;
            int cellW = W * scale + 20;
            int cellH = H * scale + 32;
            BufferedImage sheet = new BufferedImage(cols * cellW, rows * cellH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = sheet.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0x2B, 0x2D, 0x33));
            g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
            g.setFont(new Font("SansSerif", Font.PLAIN, 10));
            for (int i = 0; i < files.size(); i++) {
                BufferedImage img = readPng(files.get(i));
                int c = i % cols, r = i / cols;
                int ox = c * cellW + 10, oy = r * cellH + 20;
                drawSprite(g, img, ox, oy, scale, true);
                g.setColor(Color.WHITE);
                String label = stripExt(files.get(i).getFileName().toString()).replaceFirst("^mood_", "");
                if (label.length() > 16) label = label.substring(0, 16);
                g.drawString(label, ox, oy - 5);
            }
            g.dispose();
            if (outPath.getParent() != null) Files.createDirectories(outPath.getParent());
            ImageIO.write(sheet, "PNG", outPath.toFile());
            System.out.println("Wrote contact sheet (" + files.size() + " flags): " + outPath.toAbsolutePath());
        } else {
            BufferedImage img = readPng(target);
            System.out.println("=== " + target.getFileName() + " (" + img.getWidth() + "x" + img.getHeight() + ") ===");
            Map<Integer, Character> pal = new LinkedHashMap<>();
            // Reserve canonical shell and 6-step frame letters first
            for (var e : SHELL_COLORS.entrySet()) pal.put(e.getValue(), e.getKey());
            if (img.getWidth() == W && img.getHeight() == H) {
                int[][] fPos = {{2, 7}, {1, 3}, {1, 2}, {2, 3}, {2, 1}, {4, 13}};
                for (int i = 0; i < FRAME_STEPS.length; i++) {
                    int fc = img.getRGB(fPos[i][0], fPos[i][1]);
                    if (((fc >>> 24) & 0xFF) == 255) pal.putIfAbsent(fc, FRAME_STEPS[i]);
                }
            }
            String pool = "LMOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz0123456789";
            int pi = 0;
            Set<Integer> used = new LinkedHashSet<>();
            for (int y = 0; y < img.getHeight(); y++) {
                StringBuilder row = new StringBuilder(String.format("y=%02d: ", y));
                for (int x = 0; x < img.getWidth(); x++) {
                    int argb = img.getRGB(x, y);
                    if (((argb >>> 24) & 0xFF) == 0) {
                        row.append('.');
                    } else {
                        used.add(argb);
                        Character ch = pal.get(argb);
                        if (ch == null) {
                            while (pi < pool.length() && pal.containsValue(pool.charAt(pi))) pi++;
                            ch = pool.charAt(pi % pool.length());
                            pi++;
                            pal.put(argb, ch);
                        }
                        row.append(ch);
                    }
                }
                System.out.println(row);
            }
            System.out.println("Palette (" + used.size() + " opaque colors):");
            for (int argb : used) {
                System.out.println("  " + pal.get(argb) + " = " + fmtColor(argb));
            }
            if (img.getWidth() == W && img.getHeight() == H) {
                printFrameRamp(img);
            }
        }
    }

    // ==================== VERIFICATION ====================

    static boolean verifyImage(BufferedImage img, String label, Path refsDir) throws Exception {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (img.getWidth() != W || img.getHeight() != H) {
            errors.add("Expected 14x17 dimensions, got " + img.getWidth() + "x" + img.getHeight());
            printVerifyResult(label, errors, warnings, 0, 0, 0);
            return false;
        }

        int opaque = 0;
        int shellMatches = 0;
        int shellTotal = 0;
        Map<Character, Set<Integer>> frameColors = new LinkedHashMap<>();
        for (char step : FRAME_STEPS) frameColors.put(step, new LinkedHashSet<>());

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                char tpl = CANONICAL_TEMPLATE[y].charAt(x);
                int p = img.getRGB(x, y);
                int a = (p >>> 24) & 0xFF;

                if (a != 0 && a != 255) {
                    errors.add("Semi-transparent pixel at (" + x + "," + y + ") alpha=" + a);
                }
                if (a == 255) opaque++;

                if (tpl == '.') {
                    if (a != 0) errors.add("Expected transparent pixel at (" + x + "," + y + "), got " + hex(p));
                } else {
                    if (a != 255) errors.add("Expected opaque pixel at (" + x + "," + y + ")");
                    if (SHELL_COLORS.containsKey(tpl)) {
                        shellTotal++;
                        int expected = SHELL_COLORS.get(tpl);
                        if (p == expected) {
                            shellMatches++;
                        } else {
                            errors.add("Shell mismatch at (" + x + "," + y + ") token " + tpl
                                + ": got " + hex(p) + ", expected " + hex(expected));
                        }
                    } else if (frameColors.containsKey(tpl)) {
                        frameColors.get(tpl).add(p);
                        int mx = W - 1 - x;
                        if (x < W / 2 && img.getRGB(mx, y) != p) {
                            warnings.add("Frame step " + tpl + " asymmetric at (" + x + "," + y + ") vs (" + mx + "," + y + ")");
                        }
                    }
                }
            }
        }

        // Check each frame step consistency & brightness monotonicity K >= G >= E >= H >= D >= N
        float prevB = 2.0f;
        char prevStep = 0;
        for (char step : FRAME_STEPS) {
            Set<Integer> cs = frameColors.get(step);
            if (cs.size() > 1) {
                warnings.add("Frame step " + step + " uses " + cs.size() + " distinct colors (official flags use 1)");
            }
            if (!cs.isEmpty()) {
                int c = cs.iterator().next();
                float b = brightness(c);
                if (b > prevB + 0.01f) {
                    warnings.add(String.format("Frame luminance non-monotonic: %c (B=%.0f%%) > %c (B=%.0f%%)",
                        step, b * 100, prevStep, prevB * 100));
                }
                prevB = b;
                prevStep = step;
            }
        }

        // Optional cross-check against reference PNGs on disk
        if (refsDir != null && Files.isDirectory(refsDir)) {
            List<BufferedImage> refImgs = new ArrayList<>();
            for (String refName : CANONICAL_REFS) {
                Path rp = refsDir.resolve(refName);
                if (Files.isRegularFile(rp)) refImgs.add(readPng(rp));
            }
            if (!refImgs.isEmpty()) {
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) {
                        char tpl = CANONICAL_TEMPLATE[y].charAt(x);
                        int a = (img.getRGB(x, y) >>> 24) & 0xFF;
                        int r0 = refImgs.get(0).getRGB(x, y);
                        boolean allSame = true;
                        for (BufferedImage ri : refImgs) {
                            if (((ri.getRGB(x, y) >>> 24) & 0xFF) != a) {
                                errors.add("Alpha mismatch vs reference dir at (" + x + "," + y + ")");
                            }
                            if (ri.getRGB(x, y) != r0) allSame = false;
                        }
                        if (SHELL_COLORS.containsKey(tpl) && allSame && ((r0 >>> 24) & 0xFF) == 255
                                && img.getRGB(x, y) != r0) {
                            errors.add("Ref-invariant shell mismatch at (" + x + "," + y + "): got "
                                + hex(img.getRGB(x, y)) + ", expected " + hex(r0));
                        }
                    }
                }
            }
        }

        printVerifyResult(label, errors, warnings, opaque, shellMatches, shellTotal);
        if (errors.isEmpty()) printFrameRamp(img);
        return errors.isEmpty();
    }

    static void printVerifyResult(String label, List<String> errors, List<String> warnings,
                                  int opaque, int shellMatches, int shellTotal) {
        if (errors.isEmpty()) {
            System.out.println("VERIFIED OK: " + label);
            System.out.println("  Dimensions: 14x17, opaque: " + opaque + ", transparent: " + (W * H - opaque));
            System.out.println("  Invariant dark-purple/black shell: " + shellMatches + "/" + shellTotal);
        } else {
            System.err.println("VERIFICATION FAILED: " + label + " (" + errors.size() + " errors)");
            for (int i = 0; i < Math.min(20, errors.size()); i++) {
                System.err.println("  [ERROR] " + errors.get(i));
            }
            if (errors.size() > 20) System.err.println("  ... and " + (errors.size() - 20) + " more");
        }
        for (String w : warnings) {
            System.out.println("  [WARN]  " + w);
        }
    }

    static void printFrameRamp(BufferedImage img) {
        int[][] pos = {{2, 7}, {1, 3}, {1, 2}, {2, 3}, {2, 1}, {4, 13}};
        String[] names = {"K(2,7) peak", "G(1,3) hi  ", "E(1,2) mid ", "H(2,3) shd ", "D(2,1) deep", "N(4,13) drk"};
        System.out.println("  6-Step Frame Ramp:");
        for (int i = 0; i < pos.length; i++) {
            System.out.println("    " + names[i] + ": " + fmtColor(img.getRGB(pos[i][0], pos[i][1])));
        }
    }

    // ==================== SPEC PARSING & RENDERING ====================

    static class Spec {
        String name;
        Map<Character, Integer> palette = new HashMap<>();
        List<String> grid = new ArrayList<>();
    }

    static class NamedImage {
        final String name;
        final BufferedImage img;
        NamedImage(String name, BufferedImage img) { this.name = name; this.img = img; }
    }

    @SuppressWarnings("unchecked")
    static Spec loadSpec(Path path) throws Exception {
        String json = Files.readString(path, StandardCharsets.UTF_8);
        Object rootObj = new MiniJsonParser(json).parseValue();
        if (!(rootObj instanceof Map<?, ?> root)) {
            throw new IllegalArgumentException("Spec JSON root must be an object: " + path);
        }
        Spec spec = new Spec();
        spec.palette.putAll(SHELL_COLORS);
        if (root.get("name") instanceof String s) spec.name = s;

        for (String mapKey : new String[]{"frame", "palette"}) {
            if (root.get(mapKey) instanceof Map<?, ?> m) {
                for (var e : m.entrySet()) {
                    String k = String.valueOf(e.getKey());
                    if (k.length() != 1) throw new IllegalArgumentException("Palette key must be 1 char: " + k);
                    spec.palette.put(k.charAt(0), parseHexColor(String.valueOf(e.getValue())));
                }
            }
        }
        if (!(root.get("grid") instanceof List<?> rows) || rows.size() != H) {
            throw new IllegalArgumentException("Spec 'grid' must be an array of 17 strings of length 14");
        }
        for (int y = 0; y < H; y++) {
            String row = String.valueOf(rows.get(y));
            if (row.length() != W) {
                throw new IllegalArgumentException("Grid row " + y + " length is " + row.length() + ", expected 14");
            }
            spec.grid.add(row);
        }
        return spec;
    }

    static BufferedImage renderSpec(Spec spec) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < H; y++) {
            String row = spec.grid.get(y);
            for (int x = 0; x < W; x++) {
                char ch = row.charAt(x);
                if (ch == '.') {
                    img.setRGB(x, y, 0x00000000);
                } else {
                    Integer c = spec.palette.get(ch);
                    if (c == null) {
                        throw new IllegalArgumentException("Undefined palette token '" + ch + "' at (" + x + "," + y + ")");
                    }
                    img.setRGB(x, y, c);
                }
            }
        }
        return img;
    }

    // ==================== UTILITIES ====================

    static BufferedImage readPng(Path path) throws IOException {
        BufferedImage img = ImageIO.read(path.toFile());
        if (img == null) throw new IOException("Unable to read image: " + path);
        return img;
    }

    static Path parseRefsOption(String[] args, int startIdx) {
        for (int i = startIdx; i < args.length - 1; i++) {
            if ("--refs".equals(args[i])) return Path.of(args[i + 1]);
        }
        return null;
    }

    static int parseHexColor(String s) {
        String clean = s.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (clean.length() == 6) return (int) (0xFF000000L | Long.parseLong(clean, 16));
        if (clean.length() == 8) return (int) Long.parseLong(clean, 16);
        throw new IllegalArgumentException("Invalid hex color: " + s);
    }

    static String hex(int argb) {
        return String.format("#%08X", argb);
    }

    static float brightness(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        // Relative luminance (Rec. 709) accurately orders desaturated specular highlights (K) above saturated highs (G)
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255.0f;
    }

    static String fmtColor(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        float[] hsb = Color.RGBtoHSB(r, g, b, null);
        return String.format("#%02X%02X%02X (H=%3.0f S=%3.0f%% B=%3.0f%%)",
            r, g, b, hsb[0] * 360f, hsb[1] * 100f, hsb[2] * 100f);
    }

    static String stripExt(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    static void drawSprite(Graphics2D g, BufferedImage img, int ox, int oy, int scale, boolean checker) {
        int iw = Math.min(W, img.getWidth());
        int ih = Math.min(H, img.getHeight());
        for (int y = 0; y < ih; y++) {
            for (int x = 0; x < iw; x++) {
                if (checker) {
                    g.setColor(((x + y) % 2 == 0) ? new Color(0x36, 0x39, 0x42) : new Color(0x2D, 0x30, 0x38));
                    g.fillRect(ox + x * scale, oy + y * scale, scale, scale);
                }
                int argb = img.getRGB(x, y);
                if (((argb >>> 24) & 0xFF) > 0) {
                    g.setColor(new Color(argb, true));
                    g.fillRect(ox + x * scale, oy + y * scale, scale, scale);
                }
            }
        }
    }

    // Minimal self-contained JSON parser (objects, arrays, strings, numbers, booleans, null)
    static class MiniJsonParser {
        private final String s;
        private int pos = 0;
        MiniJsonParser(String s) { this.s = s; }

        Object parseValue() {
            skipWs();
            if (pos >= s.length()) throw new IllegalArgumentException("Unexpected end of JSON");
            char c = s.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> { expect("true"); yield Boolean.TRUE; }
                case 'f' -> { expect("false"); yield Boolean.FALSE; }
                case 'n' -> { expect("null"); yield null; }
                default -> parseNumber();
            };
        }

        Map<String, Object> parseObject() {
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek('}')) { pos++; return map; }
            while (true) {
                skipWs();
                String key = parseString();
                skipWs();
                if (!peek(':')) throw new IllegalArgumentException("Expected ':' at " + pos);
                pos++;
                Object val = parseValue();
                map.put(key, val);
                skipWs();
                if (peek('}')) { pos++; return map; }
                if (!peek(',')) throw new IllegalArgumentException("Expected ',' or '}' at " + pos);
                pos++;
            }
        }

        List<Object> parseArray() {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) { pos++; return list; }
            while (true) {
                list.add(parseValue());
                skipWs();
                if (peek(']')) { pos++; return list; }
                if (!peek(',')) throw new IllegalArgumentException("Expected ',' or ']' at " + pos);
                pos++;
            }
        }

        String parseString() {
            if (!peek('"')) throw new IllegalArgumentException("Expected '\"' at " + pos);
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"', '\\', '/' -> sb.append(e);
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> sb.append(e);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        Double parseNumber() {
            int start = pos;
            while (pos < s.length() && "-0123456789.eE+".indexOf(s.charAt(pos)) >= 0) pos++;
            return Double.parseDouble(s.substring(start, pos));
        }

        void expect(String lit) {
            if (!s.startsWith(lit, pos)) throw new IllegalArgumentException("Expected " + lit + " at " + pos);
            pos += lit.length();
        }

        void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        boolean peek(char c) {
            return pos < s.length() && s.charAt(pos) == c;
        }
    }
}
