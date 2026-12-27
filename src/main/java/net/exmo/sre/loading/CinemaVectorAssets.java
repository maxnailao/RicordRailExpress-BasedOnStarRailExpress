package net.exmo.sre.loading;

import com.mojang.logging.LogUtils;
import io.github.humbleui.skija.Canvas;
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
    static final int COPPER = 0xFF4A3B2A;
    static final int BRASS = 0xFFD9A441;
    static final int GILT = 0xFFF2CE82;
    static final int IVORY = 0xFFEFE6D5;
    static final int MUTED = 0xFFAA9474;
    static final int WAX = 0xFF8E1F28;
    static final int SIGNAL = 0xFFC9363E;
    static final int EMBER = 0xFFEB5A5E;

    enum Sprite {
        OUTER_DIAL(140, 140), INNER_DIAL(140, 140), ARC(140, 140),
        HALO(96, 96), SHEEN(44, 100), SEAL(54, 54), DIAMOND(20, 20),
        PUNCH(20, 20), CORNER(38, 38), GEAR(24, 24), TRAIN(24, 24), PUZZLE(24, 24),
        CHAT(24, 24), BUG(24, 24), HOME(24, 24),
        CAR_CABOOSE(TrainCarriageArt.WIDTH, TrainCarriageArt.HEIGHT),
        CAR_DISPATCH(TrainCarriageArt.WIDTH, TrainCarriageArt.HEIGHT),
        CAR_DINING(TrainCarriageArt.WIDTH, TrainCarriageArt.HEIGHT),
        CAR_SLEEPER(TrainCarriageArt.WIDTH, TrainCarriageArt.HEIGHT),
        CAR_LOCOMOTIVE(TrainCarriageArt.WIDTH, TrainCarriageArt.HEIGHT);

        final int width, height, scale;

        Sprite(int width, int height) {
            this.width = width;
            this.height = height;
            this.scale = 3;
        }
    }

    private static final int[] METAL = {0xFF49301C, 0xFFAC743C, 0xFFF3CF83, 0xFF8C5729, 0xFFEAC379, 0xFF5E3C22};
    private static final EnumMap<Sprite, CinemaTexture> CACHE = new EnumMap<>(Sprite.class);
    private static final EnumSet<Sprite> FAILED = EnumSet.noneOf(Sprite.class);
    private static volatile boolean dirty;

    private static final Sprite[] CARS = {Sprite.CAR_CABOOSE, Sprite.CAR_DISPATCH, Sprite.CAR_DINING,
            Sprite.CAR_SLEEPER, Sprite.CAR_LOCOMOTIVE};
    private static final int CAR_STRIDE = TrainCarriageArt.HEIGHT + 2;
    private static final Sprite[] PREWARM_ORDER = {
            Sprite.CAR_CABOOSE,
            Sprite.OUTER_DIAL, Sprite.INNER_DIAL, Sprite.ARC, Sprite.PUNCH
    };

    private CinemaVectorAssets() { }

    static void invalidateOnRender() { dirty = true; }

    /** Bakes at most one uncached vector sprite per frame during loading to prevent handoff hitches. */
    static void warmNextSprite() {
        for (Sprite sprite : PREWARM_ORDER) {
            if (!CACHE.containsKey(sprite) && !FAILED.contains(sprite)) {
                texture(sprite);
                return;
            }
        }
    }

    static boolean draw(GuiGraphics graphics, Sprite sprite, int x, int y, int width, int height, int color) {
        return draw(graphics, sprite, x, y, width, height, color, false);
    }

    static boolean draw(GuiGraphics graphics, Sprite sprite, int x, int y, int width, int height, int color, boolean mirrored) {
        if (width <= 0 || height <= 0 || (color >>> 24) == 0) return false;
        int row = sprite.ordinal() - Sprite.CAR_CABOOSE.ordinal();
        CinemaTexture texture = texture(row >= 0 ? Sprite.CAR_CABOOSE : sprite);
        if (texture == null) return false;
        if (row < 0) {
            texture.draw(graphics, x, y, width, height, color, mirrored);
        } else {
            float top = row * CAR_STRIDE + 1;
            float totalHeight = CAR_STRIDE * CARS.length;
            texture.drawUv(graphics, x, y, x + width, y + height, mirrored ? 1 : 0, top / totalHeight,
                    mirrored ? 0 : 1, (top + sprite.height) / totalHeight, color);
        }
        return true;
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
                if (sprite == Sprite.CAR_CABOOSE) {
                    texture = CinemaTexture.bake(client, "art/train_cars", sprite.width * sprite.scale,
                            CAR_STRIDE * CARS.length * sprite.scale, canvas -> {
                                canvas.scale(sprite.scale, sprite.scale);
                                for (int i = 0; i < CARS.length; i++) {
                                    canvas.save();
                                    canvas.translate(0, i * CAR_STRIDE + 1);
                                    canvas.clipRect(Rect.makeWH(sprite.width, sprite.height));
                                    paint(canvas, CARS[i]);
                                    canvas.restore();
                                }
                            });
                } else {
                    texture = CinemaTexture.bake(client, "art/" + sprite.name().toLowerCase(java.util.Locale.ROOT),
                            sprite.width * sprite.scale, sprite.height * sprite.scale, canvas -> {
                                canvas.scale(sprite.scale, sprite.scale);
                                paint(canvas, sprite);
                            });
                }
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
            case OUTER_DIAL -> dial(c, true);
            case INNER_DIAL -> dial(c, false);
            case ARC -> {
                try (var p = pen(GILT).setMode(PaintMode.STROKE).setStrokeWidth(1.6F)) {
                    c.drawArc(21, 21, 119, 119, -90, 106, false, p);
                    circle(c, 70, 21, 2.1F, EMBER);
                }
            }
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
            case CAR_CABOOSE -> TrainCarriageArt.paintCaboose(c);
            case CAR_DISPATCH -> TrainCarriageArt.paintDispatch(c);
            case CAR_DINING -> TrainCarriageArt.paintDining(c);
            case CAR_SLEEPER -> TrainCarriageArt.paintSleeper(c);
            case CAR_LOCOMOTIVE -> TrainCarriageArt.paintLocomotive(c);
            default -> icon(c, sprite);
        }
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
