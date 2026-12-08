package net.exmo.sre.loading;

import com.mojang.logging.LogUtils;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.EnumMap;
import java.util.EnumSet;

final class CinemaVectorAssets {
    static final int INK = 0xFF111014;
    static final int WOOD = 0xFF281E1A;
    static final int COPPER = 0xFF4A3B2A;
    static final int BRASS = 0xFFD9A441;
    static final int GILT = 0xFFF2CE82;
    static final int IVORY = 0xFFEFE6D5;
    static final int MUTED = 0xFFAA9474;
    static final int WAX = 0xFF8E1F28;
    static final int SIGNAL = 0xFFC9363E;
    static final int EMBER = 0xFFEB5A5E;

    enum Sprite {
        CABIN(960, 540, 2), TICKET(264, 150), WATCH(224, 166), DOSSIER(250, 158), DOSSIER_BACK(250, 158),
        INSERT(168, 74), PAPER(124, 115), BRAKE(132, 72), CURTAIN(220, 360, 2),
        OUTER_DIAL(140, 140), INNER_DIAL(140, 140), ARC(140, 140),
        SHADOW(120, 40), HALO(96, 96), SHEEN(44, 100), SEAL(54, 54), DIAMOND(20, 20),
        PUNCH(20, 20), CORNER(38, 38), GEAR(24, 24), TRAIN(24, 24), PUZZLE(24, 24),
        CHAT(24, 24), BUG(24, 24), HOME(24, 24);

        final int width, height, scale;

        Sprite(int width, int height) { this(width, height, 3); }

        Sprite(int width, int height, int scale) {
            this.width = width;
            this.height = height;
            this.scale = scale;
        }
    }

    private static final int[] METAL = {0xFF49301C, 0xFFAC743C, 0xFFF3CF83, 0xFF8C5729, 0xFFEAC379, 0xFF5E3C22};
    private static final EnumMap<Sprite, CinemaTexture> CACHE = new EnumMap<>(Sprite.class);
    private static final EnumSet<Sprite> FAILED = EnumSet.noneOf(Sprite.class);
    private static volatile boolean dirty;

    private CinemaVectorAssets() { }

    static void invalidateOnRender() { dirty = true; }

    static boolean draw(GuiGraphics graphics, Sprite sprite, int x, int y, int width, int height, int color) {
        return draw(graphics, sprite, x, y, width, height, color, false);
    }

    static boolean draw(GuiGraphics graphics, Sprite sprite, int x, int y, int width, int height, int color, boolean mirrored) {
        if (width <= 0 || height <= 0 || (color >>> 24) == 0) return false;
        CinemaTexture texture = texture(sprite);
        if (texture == null) return false;
        texture.draw(graphics, x, y, width, height, color, mirrored);
        return true;
    }

    static void prepareCurtain(boolean cabin) {
        texture(Sprite.CURTAIN);
        if (cabin) texture(Sprite.CABIN);
    }

    private static CinemaTexture texture(Sprite sprite) {
        Minecraft client = Minecraft.getInstance();
        if (dirty) {
            CACHE.values().forEach(texture -> texture.release(client));
            CACHE.clear();
            FAILED.clear();
            dirty = false;
        }
        if (FAILED.contains(sprite)) return null;
        CinemaTexture texture = CACHE.get(sprite);
        if (texture == null) {
            try {
                texture = CinemaTexture.bake(client, "art/" + sprite.name().toLowerCase(java.util.Locale.ROOT),
                        sprite.width * sprite.scale, sprite.height * sprite.scale, canvas -> {
                            canvas.scale(sprite.scale, sprite.scale);
                            paint(canvas, sprite);
                        });
                CACHE.put(sprite, texture);
            } catch (RuntimeException | LinkageError error) {
                FAILED.add(sprite);
                LogUtils.getLogger().warn("Cannot bake cinema sprite {}", sprite, error);
                return null;
            }
        }
        return texture;
    }

    private static void paint(Canvas c, Sprite sprite) {
        switch (sprite) {
            case CABIN -> cabin(c);
            case TICKET -> ticket(c);
            case WATCH -> watch(c);
            case DOSSIER -> dossier(c);
            case DOSSIER_BACK -> dossierBack(c);
            case INSERT -> insert(c);
            case PAPER -> paper(c);
            case BRAKE -> brake(c);
            case CURTAIN -> curtain(c);
            case OUTER_DIAL -> dial(c, true);
            case INNER_DIAL -> dial(c, false);
            case ARC -> {
                try (var p = pen(GILT).setMode(PaintMode.STROKE).setStrokeWidth(1.6F)) {
                    c.drawArc(21, 21, 119, 119, -90, 106, false, p);
                    circle(c, 70, 21, 2.1F, EMBER);
                }
            }
            case SHADOW -> ovalGlow(c, 60, 20, 59, 19, 0xBB000000);
            case HALO -> ovalGlow(c, 48, 48, 47, 47, 0xE6FFFFFF);
            case SHEEN -> gradientRect(c, 0, 0, 44, 100, 0, 50, 44, 50, 0, 0x44FFFFFF, 0xAEFFFFFF, 0x26FFFFFF, 0);
            case SEAL -> seal(c, 27, 27, 23);
            case DIAMOND -> diamond(c, 10, 10, 8, 9, 0xFFFFFFFF);
            case PUNCH -> {
                circle(c, 10, 10, 9, 0xFF30201A);
                circle(c, 10, 10, 8, 0xFFFFFFFF);
                circle(c, 10, 9, 5.3F, 0xBB160E11);
            }
            case CORNER -> corner(c);
            default -> icon(c, sprite);
        }
    }

    private static Path aperture(float inset) {
        try (var p = new PathBuilder()) {
            return p.moveTo(86 + inset, 309 + inset)
                    .lineTo(86 + inset, 126)
                    .cubicTo(86 + inset, 55 + inset, 219, 28 + inset, 357, 28 + inset)
                    .lineTo(603, 28 + inset)
                    .cubicTo(741, 28 + inset, 874 - inset, 55 + inset, 874 - inset, 126)
                    .lineTo(874 - inset, 309 + inset).closePath().detach();
        }
    }

    private static void cabin(Canvas c) {
        try (Path opening = aperture(0); Path outer = aperture(-16); Path ridge = aperture(-8)) {
            c.save();
            c.clipPath(opening, ClipMode.DIFFERENCE, true);
            gradientRect(c, 0, 0, 960, 330, 0, 0, 960, 240,
                    0xFF100E13, 0xFF2C201C, 0xFF131017, 0xFF281A18, 0xFF100D12);
            for (int x : new int[]{17, 43, 67, 892, 916, 942}) {
                line(c, x, 0, x, 302, 0xFF503725, 1);
                line(c, x + 3, 0, x + 3, 302, 0xFF0C090D, 2);
            }
            stroke(c, outer, 0xFF110D12, 13);
            gradientPath(c, ridge, 170, 0, 735, 335, 13, METAL);
            stroke(c, ridge, 0xB8F3BF71, 1.25F);
            stroke(c, opening, 0xFFEAC480, 4);
            stroke(c, opening, 0xFFD9A441, 1);
            c.restore();
        }
        // The glass stays transparent, including at the Skija-antialiased arch.
        gradientRect(c, 0, 300, 960, 323, 0, 300, 0, 323, 0xFF160F13, 0xFF805332, 0xFF3B261F, 0xFF170F10);
        line(c, 0, 304, 960, 304, 0xFFDAAB65, 1.7F);
        line(c, 0, 313, 960, 313, 0xFF4D3328, 1);
        gradientRect(c, 0, 323, 960, 540, 0, 323, 0, 540, 0xFF1C1513, WOOD, 0xFF201518, 0xFF0F0D12);
        for (int i = 0; i < 28; i++) {
            int y = 325 + i * 8;
            try (var p = new PathBuilder();
                 var grain = p.moveTo(0, y).cubicTo(420, y + (i % 5 - 2) * 14, 610, y - 9, 960, y + 3).detach()) {
                stroke(c, grain, i % 3 == 0 ? 0x326B432C : 0x530C080B, i % 4 == 0 ? 2 : 0.7F);
            }
        }
        line(c, 0, 524, 960, 524, 0xFF76502E, 1.4F);
    }

    private static Path ticketEdge(float inset) {
        try (var p = new PathBuilder()) {
            return p.moveTo(17 + inset, 13 + inset).lineTo(248 - inset, 13 + inset)
                    .quadTo(248 - inset, 23 + inset, 259 - inset, 24 + inset)
                    .lineTo(259 - inset, 125 - inset)
                    .quadTo(248 - inset, 126 - inset, 248 - inset, 137 - inset)
                    .lineTo(17 + inset, 137 - inset)
                    .quadTo(17 + inset, 126 - inset, 5 + inset, 125 - inset)
                    .lineTo(5 + inset, 24 + inset)
                    .quadTo(17 + inset, 23 + inset, 17 + inset, 13 + inset).closePath().detach();
        }
    }

    private static void ticket(Canvas c) {
        try (Path edge = ticketEdge(0); Path border = ticketEdge(7); Path inner = ticketEdge(12)) {
            gradientPath(c, edge, 0, 20, 230, 158, 0, 0xFFB48145, 0xFFE9CCA0, 0xFFFFE8BA, 0xFFC89E63, 0xFFF2D49D);
            stroke(c, edge, 0xFF342117, 2);
            stroke(c, border, 0xFF81502D, 1.45F);
            stroke(c, inner, 0x997B4B2C, 0.7F);
            c.save();
            c.clipPath(inner, true);
            for (int i = 0; i < 52; i++) line(c, 0, 18 + i * 2.5F, 264, 18 + i * 2.5F, 0x13744B33, 0.45F);
            for (int i = 0; i < 13; i++) {
                float radius = 8 + i * 4.5F;
                try (var p = pen(0x23724A29).setMode(PaintMode.STROKE).setStrokeWidth(0.7F)) {
                    c.drawOval(Rect.makeLTRB(83 - radius, 75 - radius * 0.46F, 83 + radius, 75 + radius * 0.46F), p);
                }
            }
            c.restore();
            for (int y = 22; y < 132; y += 8) {
                circle(c, 193, y, 1.7F, 0xFF392820);
                circle(c, 193, y + 1.4F, 0.66F, 0xFFEAC486);
            }
            line(c, 30, 51, 164, 51, 0x9A704327, 1);
            line(c, 30, 104, 164, 104, 0x9A704327, 1);
            diamond(c, 99, 51, 5, 2, WAX);
            diamond(c, 99, 104, 5, 2, WAX);
            seal(c, 225, 82, 20);
        }
    }

    private static void watch(Canvas c) {
        try (var timetable = polygon(11, 45, 190, 29, 214, 132, 27, 158)) {
            gradientPath(c, timetable, 20, 34, 172, 164, 0, 0xFF6C492E, 0xFFC3A879, 0xFF8F6B46, 0xFFD6BA84);
            stroke(c, timetable, 0xFF231818, 2);
            for (int i = 0; i < 11; i++) line(c, 29 + i, 65 + i * 7, 187 + i, 50 + i * 7, 0x8B5A3D2C, 0.85F);
            for (int i = 0; i < 5; i++) line(c, 43 + i * 28, 57 - i * 2, 54 + i * 28, 140 - i * 2, 0x655A3926, 0.8F);
        }
        ring(c, 112, 16, 12, 0xFF2E1D17, 6);
        ring(c, 112, 15, 11, GILT, 2.5F);
        gradientRect(c, 101, 22, 123, 43, 102, 22, 122, 24, METAL);
        for (int x = 104; x <= 120; x += 4) line(c, x, 23, x, 35, 0x9A36231A, 1);
        circle(c, 114, 91, 61, 0x8114090C);
        radial(c, 112, 88, 61, 0xFF321C16, 0xFF996330, GILT, 0xFF78502C);
        ring(c, 112, 88, 57, 0xFF3F281A, 1.5F);
        ring(c, 112, 88, 54, GILT, 1);
        radial(c, 112, 88, 49, 0xFF21181A, 0xFF2A2020, 0xFF170F15);
        ring(c, 112, 88, 45, 0xA3C79957, 0.75F);
        ring(c, 112, 88, 34, 0x5BD3AF70, 0.7F);
        for (int i = 0; i < 12; i++) {
            c.save();
            c.translate(112, 88);
            c.rotate(i * 30);
            c.translate(-112, -88);
            try (var p = pen(0x39E0B46E).setMode(PaintMode.STROKE).setStrokeWidth(0.6F)) {
                c.drawOval(Rect.makeLTRB(102, 56, 122, 120), p);
            }
            c.restore();
        }
        ticks(c, 112, 88, 45, 60, 5);
        diamond(c, 112, 56, 2.4F, 3.8F, EMBER);
        diamond(c, 112, 121, 2.0F, 3.0F, BRASS);
        try (Font font = TitleTypographyAssets.artFont(7); Paint p = pen(GILT)) {
            if (font != null) {
                String[] numbers = {"XII", "III", "VI", "IX"};
                float[] xs = {112, 149, 112, 75}, ys = {51, 91, 130, 91};
                for (int i = 0; i < numbers.length; i++) {
                    c.drawString(numbers[i], xs[i] - font.measureTextWidth(numbers[i]) / 2, ys[i], font, p);
                }
            }
        }
    }

    private static void dossierBack(Canvas c) {
        try (var back = polygon(8, 25, 105, 25, 116, 13, 228, 13, 241, 132, 15, 142)) {
            gradientPath(c, back, 0, 20, 223, 145, 0, 0xFF65402D, 0xFF432B25, 0xFF946543);
            stroke(c, back, 0xFF170E13, 2);
        }
    }

    private static void dossier(Canvas c) {
        try (var folder = polygon(13, 61, 76, 53, 91, 62, 238, 49, 247, 135, 17, 148)) {
            gradientPath(c, folder, 13, 55, 132, 150, 0, 0xFF774B36, 0xFF4C2B27, 0xFF301D21, 0xFF68402F);
            stroke(c, folder, 0xFF1A1216, 2);
            c.save();
            c.clipPath(folder, true);
            for (int i = 0; i < 30; i++) line(c, 0, 50 + i * 4, 250, 44 + i * 4, 0x145F4638, 0.5F);
            line(c, 20, 132, 253, 119, 0x907F583D, 0.85F);
            line(c, 20, 138, 253, 125, 0xA481573B, 1);
            for (int x = 25; x <= 230; x += 5) {
                float y = 137 - (x - 25) * 0.054F;
                line(c, x, y, x + 2, y - 0.2F, 0xFFAB7751, 0.85F);
            }
            c.restore();
        }
        line(c, 27, 117, 230, 75, 0xFF231016, 4.5F);
        line(c, 27, 115, 230, 73, 0xFFA13C3E, 1.9F);
        line(c, 36, 78, 236, 110, 0xFF34131D, 3.3F);
        line(c, 36, 77, 236, 109, 0xFFB03D43, 1.4F);
        seal(c, 155, 92, 22);
        gradientRect(c, 30, 82, 52, 105, 30, 82, 52, 105, METAL);
        ring(c, 41, 94, 5, 0xFF3A251E, 1.6F);
    }

    private static void insert(Canvas c) {
        try (var edge = polygon(3, 15, 153, 3, 166, 67, 6, 72)) {
            gradientPath(c, edge, 9, 13, 130, 70, 0, 0xFFD3B77F, IVORY, 0xFFAF8A5A);
            stroke(c, edge, 0xFF402820, 1.25F);
            for (int i = 0; i < 5; i++) line(c, 16, 25 + i * 7, i == 4 ? 72 : 137, 17 + i * 7, 0x67633E2B, 1);
        }
        try (var clip = new PathBuilder();
             var hook = clip.moveTo(124, 27).lineTo(122, 11).quadTo(122, 1, 130, 2)
                     .quadTo(136, 3, 137, 10).lineTo(139, 24).quadTo(138, 31, 134, 30)
                     .quadTo(130, 29, 130, 23).lineTo(128, 11).detach()) {
            stroke(c, hook, 0xFF4C3120, 3.2F);
            stroke(c, hook, GILT, 1.35F);
        }
    }

    private static void paper(Canvas c) {
        try (var page = polygon(11, 17, 112, 15, 118, 99, 94, 111, 11, 108)) {
            gradientPath(c, page, 17, 10, 120, 116, 0, 0xFFF1DDB0, 0xFFD8BC8C, 0xFFF0DCB2, 0xFFA27B50);
            stroke(c, page, 0xFF412A22, 1.3F);
        }
        line(c, 19, 41, 108, 40, WAX, 1);
        line(c, 19, 44, 108, 43, 0xFF694631, 0.9F);
        for (int i = 0; i < 8; i++) {
            float y = 53 + i * 5;
            line(c, 18, y + 1, 56 - i % 3 * 4, y, 0x9E73563E, 0.85F);
            line(c, 65, y, 108 - i % 4 * 5, y, 0xAC73563E, 0.85F);
        }
        gradientRect(c, 19, 49, 53, 66, 18, 49, 55, 67, 0xFF6C4F34, 0xFFA88456, 0xFF654831);
        line(c, 61, 48, 61, 97, 0x99795637, 0.7F);
        line(c, 11, 103, 93, 101, 0xFFB28E60, 1);
        gradientRect(c, 43, 3, 83, 22, 43, 4, 82, 22, METAL);
        circle(c, 63, 11, 4, 0xFF4C3425);
        ring(c, 63, 11, 4, GILT, 0.8F);
        line(c, 47, 19, 79, 19, 0xFFC19452, 1);
    }

    private static void brake(Canvas c) {
        try (var plate = polygon(9, 3, 123, 3, 131, 11, 131, 61, 123, 69, 9, 69, 1, 61, 1, 11)) {
            gradientPath(c, plate, 0, 3, 40, 70, 0, 0xFF483332, 0xFF19161B, 0xFF281B20, 0xFF161219);
            stroke(c, plate, 0xFF77513B, 1.4F);
            line(c, 10, 52, 121, 52, 0xFF643334, 1);
            for (int x = 13; x < 38; x += 6) {
                line(c, x, 51, x + 7, 44, 0x997D5335, 1.35F);
                line(c, 132 - x, 51, 125 - x, 44, 0x997D5335, 1.35F);
            }
        }
        gradientRect(c, 57, 8, 75, 50, 57, 8, 74, 44, METAL);
        try (var handle = polygon(28, 23, 38, 16, 94, 16, 104, 23, 98, 40, 34, 40)) {
            gradientPath(c, handle, 22, 14, 32, 43, 0, 0xFF5E1A25, EMBER, SIGNAL, 0xFF591825, 0xFF341421);
            stroke(c, handle, 0xFF250E17, 1.4F);
        }
        line(c, 38, 22, 94, 22, 0xFFF58874, 1);
        line(c, 40, 34, 92, 34, 0xFF651724, 1);
        circle(c, 12, 11, 2.5F, BRASS);
        circle(c, 120, 11, 2.5F, BRASS);
    }

    private static void curtain(Canvas c) {
        gradientRect(c, 0, 0, 220, 360, 0, 0, 215, 0, 0xFF110B12, 0xFF36101C, 0xFF210F1C, 0xFF421422);
        for (int i = 0; i < 10; i++) {
            int x = i * 22;
            try (var fold = new PathBuilder();
                 var shape = fold.moveTo(x, 0).lineTo(x + 22, 0).cubicTo(x + 12, 123, x + 29, 247, x + 20, 360)
                         .lineTo(x, 360).cubicTo(x + 5, 233, x - 7, 116, x, 0).closePath().detach()) {
                gradientPath(c, shape, x, 100, x + 23, 100, 0, 0xD1140B13, 0x4FC34653, 0x72401A2B, 0xDA130B14);
            }
        }
        gradientRect(c, 210, 0, 220, 360, 210, 0, 220, 0, METAL);
        line(c, 204, 0, 204, 360, 0xFF633E2F, 1);
        for (int y = 12; y < 360; y += 17) diamond(c, 215, y, 2, 4, 0xFFE7BF7E);
        gradientRect(c, 0, 0, 210, 360, 0, 0, 0, 360, 0x9D0B0810, 0, 0, 0xAE130914);
    }

    private static void dial(Canvas c, boolean outer) {
        int radius = outer ? 63 : 51;
        if (outer) {
            ring(c, 70, 70, 66, 0xFF695039, 0.85F);
            ring(c, 70, 70, 64, GILT, 1.3F);
            ring(c, 70, 70, 55, 0xFF946434, 0.85F);
        } else {
            ring(c, 70, 70, 50, BRASS, 1);
            ring(c, 70, 70, 43, 0xFF5A4132, 0.75F);
            ring(c, 70, 70, 37, 0x886D5137, 0.5F);
        }
        ticks(c, 70, 70, radius, outer ? 72 : 48, outer ? 6 : 4);
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            diamond(c, 70 + (float) Math.sin(a) * radius, 70 - (float) Math.cos(a) * radius,
                    2, 3, outer && i == 0 ? EMBER : GILT);
        }
    }

    private static void ticks(Canvas c, float x, float y, int radius, int count, int majorInterval) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            float dx = (float) Math.sin(a), dy = (float) Math.cos(a);
            boolean major = i % majorInterval == 0;
            int inner = radius - (major ? 5 : 2);
            line(c, x + dx * inner, y - dy * inner, x + dx * radius, y - dy * radius,
                    major ? GILT : 0xB6C89C56, major ? 1.0F : 0.65F);
        }
    }

    private static void seal(Canvas c, float x, float y, float radius) {
        try (var builder = new PathBuilder()) {
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI / 24;
                float r = radius * (0.91F + 0.045F * (float) Math.sin(a * 8) + 0.025F * (float) Math.cos(a * 13));
                if (i == 0) builder.moveTo(x + r, y);
                else builder.lineTo(x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r);
            }
            try (var edge = builder.closePath().detach()) {
                gradientPath(c, edge, x - radius, y - radius, x + radius * 0.5F, y + radius, 0,
                        0xFFF59880, SIGNAL, WAX, 0xFF3D1221);
                stroke(c, edge, 0xAD431524, 1);
            }
        }
        ring(c, x, y, radius * 0.69F, 0xB7681626, 2);
        ring(c, x, y, radius * 0.62F, 0xBEE17865, 1);
        diamond(c, x, y, radius * 0.36F, radius * 0.48F, 0xD76A1928);
        diamond(c, x, y, radius * 0.23F, radius * 0.34F, 0xA9EDA682);
        line(c, x - radius * 0.42F, y, x + radius * 0.42F, y, 0xA9EDA682, 0.85F);
    }

    private static void corner(Canvas c) {
        for (int i = 0; i < 3; i++) {
            int start = 2 + i * 5, end = 35 - i * 9;
            line(c, start, start, end, start, 0xFFFFFFFF, 1);
            line(c, start, start, start, end, 0xFFFFFFFF, 1);
        }
        diamond(c, 9, 9, 3, 3, 0xFFFFFFFF);
    }

    private static void icon(Canvas c, Sprite sprite) {
        int white = 0xFFFFFFFF;
        switch (sprite) {
            case GEAR -> {
                ring(c, 12, 12, 6.7F, white, 1.7F);
                ring(c, 12, 12, 2.3F, white, 1.5F);
                ticksWhite(c, white);
            }
            case TRAIN -> {
                outline(c, 5, 3, 19, 18, white, 1.5F);
                line(c, 6, 11, 18, 11, white, 1.4F);
                line(c, 8, 18, 5, 22, white, 1.45F);
                line(c, 16, 18, 19, 22, white, 1.45F);
                circle(c, 8.5F, 14.5F, 1.1F, white);
                circle(c, 15.5F, 14.5F, 1.1F, white);
            }
            case PUZZLE -> {
                try (var p = new PathBuilder();
                     var piece = p.moveTo(4, 5).lineTo(9, 5).cubicTo(7, 0, 16, 0, 14, 5)
                             .lineTo(20, 5).lineTo(20, 10).cubicTo(25, 8, 25, 16, 20, 14)
                             .lineTo(20, 20).lineTo(14, 20).cubicTo(16, 15, 8, 15, 10, 20)
                             .lineTo(4, 20).closePath().detach()) {
                    stroke(c, piece, white, 1.4F);
                }
            }
            case CHAT -> {
                try (var p = polygon(3, 4, 21, 4, 21, 16, 12, 16, 6, 21, 6, 16, 3, 16)) {
                    stroke(c, p, white, 1.5F);
                }
                for (int x = 7; x < 20; x += 5) circle(c, x, 10, 1, white);
            }
            case BUG -> {
                try (var p = pen(white).setMode(PaintMode.STROKE).setStrokeWidth(1.5F)) {
                    c.drawOval(Rect.makeLTRB(7, 6, 17, 20), p);
                }
                line(c, 12, 6, 12, 20, white, 1);
                for (int y = 8; y < 19; y += 4) {
                    line(c, 7, y, 3, y - 2, white, 1.2F);
                    line(c, 17, y, 21, y - 2, white, 1.2F);
                }
                line(c, 10, 6, 8, 3, white, 1.3F);
                line(c, 14, 6, 16, 3, white, 1.3F);
            }
            case HOME -> {
                try (var p = polygon(3, 11, 12, 3, 21, 11, 19, 11, 19, 21, 5, 21, 5, 11)) {
                    stroke(c, p, white, 1.45F);
                }
                outline(c, 10, 14, 14, 21, white, 1.05F);
            }
            default -> throw new IllegalArgumentException(sprite.name());
        }
    }

    private static void ticksWhite(Canvas c, int white) {
        for (int i = 0; i < 8; i++) {
            c.save();
            c.translate(12, 12);
            c.rotate(i * 45);
            c.translate(-12, -12);
            line(c, 12, 2, 12, 5, white, 2.2F);
            c.restore();
        }
    }

    private static void diamond(Canvas c, float x, float y, float w, float h, int color) {
        try (var shape = polygon(x - w, y, x, y - h, x + w, y, x, y + h); var p = pen(color)) {
            c.drawPath(shape, p);
        }
    }

    private static Path polygon(float... xy) {
        try (var b = new PathBuilder()) {
            b.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) b.lineTo(xy[i], xy[i + 1]);
            return b.closePath().detach();
        }
    }

    private static Paint pen(int color) { return new Paint().setAntiAlias(true).setColor(color); }

    private static void line(Canvas c, float x1, float y1, float x2, float y2, int color, float weight) {
        try (var p = pen(color).setStrokeWidth(weight)) { c.drawLine(x1, y1, x2, y2, p); }
    }

    private static void stroke(Canvas c, Path path, int color, float weight) {
        try (var p = pen(color).setMode(PaintMode.STROKE).setStrokeWidth(weight)) { c.drawPath(path, p); }
    }

    private static void circle(Canvas c, float x, float y, float r, int color) {
        try (var p = pen(color)) { c.drawCircle(x, y, r, p); }
    }

    private static void ring(Canvas c, float x, float y, float r, int color, float weight) {
        try (var p = pen(color).setMode(PaintMode.STROKE).setStrokeWidth(weight)) { c.drawCircle(x, y, r, p); }
    }

    private static void outline(Canvas c, float x, float y, float right, float bottom, int color, float weight) {
        try (var p = pen(color).setMode(PaintMode.STROKE).setStrokeWidth(weight)) {
            c.drawRect(Rect.makeLTRB(x, y, right, bottom), p);
        }
    }

    private static void gradientRect(Canvas c, float l, float t, float r, float b, float x1, float y1, float x2, float y2, int... colors) {
        try (Shader gradient = Shader.makeLinearGradient(x1, y1, x2, y2, colors); var p = pen(-1).setShader(gradient)) {
            c.drawRect(Rect.makeLTRB(l, t, r, b), p);
        }
    }

    private static void gradientPath(Canvas c, Path shape, float x1, float y1, float x2, float y2, float weight, int... colors) {
        try (Shader gradient = Shader.makeLinearGradient(x1, y1, x2, y2, colors); var p = pen(-1).setShader(gradient)) {
            if (weight > 0) p.setMode(PaintMode.STROKE).setStrokeWidth(weight);
            c.drawPath(shape, p);
        }
    }

    private static void radial(Canvas c, float x, float y, float radius, int... colors) {
        try (Shader gradient = Shader.makeRadialGradient(x, y, radius, colors); var p = pen(-1).setShader(gradient)) {
            c.drawCircle(x, y, radius, p);
        }
    }

    private static void ovalGlow(Canvas c, float x, float y, float rx, float ry, int color) {
        c.save();
        c.translate(x, y);
        c.scale(rx, ry);
        radial(c, 0, 0, 1, color, color & 0x38FFFFFF, color & 0x00FFFFFF);
        c.restore();
    }
}
