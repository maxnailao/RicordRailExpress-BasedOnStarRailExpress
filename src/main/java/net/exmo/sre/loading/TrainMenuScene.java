package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.function.Consumer;

import static net.exmo.sre.loading.CinemaVectorAssets.Sprite;
import static net.exmo.sre.loading.LoadingFx.*;

final class TrainMenuScene {
    private static final int BLACK = 0xFF090A0F;
    private static final int BRASS = 0xFFD9A441;
    private static final int GILT = 0xFFF0C878;
    private static final int RED = 0xFFFF3644;

    private static final float CAR_W = TrainCarriageArt.WIDTH;
    private static final float CAR_H = TrainCarriageArt.HEIGHT;
    private static final float TAIL_LAMP_X = 11.0F;
    private static final float TAIL_LAMP_Y = 55.0F;
    private static final float HEAD_LAMP_X = 228.0F;
    private static final float HEAD_LAMP_Y = 52.0F;
    private static final float CHIMNEY_X = 166.0F;
    private static final float CHIMNEY_Y = 15.0F;
    private static final float DISPATCH_LAMP_X = 154.0F;
    private static final float DISPATCH_LAMP_Y = 14.5F;

    private static final Sprite[] CAR_SPRITES = {
            Sprite.CAR_CABOOSE,
            Sprite.CAR_DISPATCH,
            Sprite.CAR_DINING,
            Sprite.CAR_SLEEPER,
            Sprite.CAR_LOCOMOTIVE
    };

    private final MidnightTrainScene weather = MidnightTrainScene.shared();
    private float time, distance;

    record Car(float x, float width, float height, float y, float lift, float ignition) {
        float tailLampX() { return x + width * TAIL_LAMP_X / CAR_W; }
    }

    void render(GuiGraphics g, int w, int h, int rail, float dt, float pan, float density,
                Car[] cars, float brake, boolean warning, boolean moving) {
        time += dt;
        distance += dt * (w * 0.32F + 32);
        weather.update(dt, 0.62F);
        weather.drawSky(g, w, h, 1, (distance + pan * 0.23F) * 0.055F, true);
        pines(g, w, h, rail, pan);
        viaduct(g, w, h, rail, pan);

        // 1. Volumetric headlight & crimson tail light cones
        BufferBuilder beams = beginQuads(g);
        paintCar(g, beams, cars[4], this::headlight);
        paintCar(g, beams, cars[0], p -> tailLight(p, brake));
        finishBatch(beams, true);

        // 2. True-circle spinning spoked wheels, locomotive connecting rods & glowing window interiors behind hull
        BufferBuilder under = beginQuads(g);
        for (int i = 0; i < cars.length; i++) {
            int index = i;
            paintCar(g, under, cars[i], p -> {
                undercarriageWheels(p, index == 4);
                windowInteriors(p, index);
            });
        }
        finishBatch(under, false);

        // 3. High-DPI 3x-oversampled Skija sculpted Art-Deco carriage hulls (transparent windows reveal live glow!)
        for (int i = 0; i < cars.length; i++) {
            Car car = cars[i];
            int cx = Math.round(car.x);
            int cy = Math.round(car.y);
            int cw = Math.max(1, Math.round(car.x + car.width) - cx);
            int ch = Math.max(1, Math.round(car.y + car.height) - cy);
            if (!CinemaVectorAssets.draw(g, CAR_SPRITES[i], cx, cy, cw, ch, -1)) {
                fallbackHull(g, car);
            }
            // Subtle traveling brass metallic sheen on hovered/focused carriage
            if (car.lift > 0.03F) {
                float sweep = (time * 0.65F + i * 0.21F) % 1.0F;
                float sheenAlpha = Mth.sin(sweep * Mth.PI) * car.lift * 0.28F;
                int sx = Math.round(car.x + car.width * (0.08F + sweep * 0.72F));
                int sw = Math.max(4, Math.round(car.width * 0.16F));
                CinemaVectorAssets.draw(g, Sprite.SHEEN, sx, cy + Math.round(car.height * 0.30F),
                        sw, Math.max(2, Math.round(car.height * 0.50F)), withAlpha(GILT, sheenAlpha));
            }
        }

        // 4. Warm slanted amber window light shafts spilling onto viaduct & drifting snow
        BufferBuilder shafts = beginQuads(g);
        paintCar(g, shafts, cars[0], p -> windowShafts(p, 60, 54, 42, 3, 0.10F));
        paintCar(g, shafts, cars[1], p -> windowShafts(p, 24, 62, 48, 2, 0.11F));
        paintCar(g, shafts, cars[2], p -> windowShafts(p, 21, 70, 58, 3, 0.18F));
        paintCar(g, shafts, cars[3], p -> windowShafts(p, 21, 51, 39, 4, 0.28F));
        finishBatch(shafts, true);

        // 5. Additive lantern halos, window bloom & chimney steam plumes
        BufferBuilder lanterns = beginTriangles(g);
        paintCar(g, lanterns, cars[4], p -> {
            lampGlow(p, HEAD_LAMP_X, HEAD_LAMP_Y, 26 + 18 * p.car.lift, 20 + 13 * p.car.lift,
                    0xFFF9E4, (0.58F + 0.34F * p.car.lift) * p.car.ignition);
            if (moving) steam(p);
        });
        paintCar(g, lanterns, cars[1], p -> {
            float pulse = warning ? 0.68F + Mth.sin(time * 6.8F) * 0.26F
                    : 0.30F + p.car.lift * 0.54F;
            lampGlow(p, DISPATCH_LAMP_X, DISPATCH_LAMP_Y, 20 + pulse * 22, 17 + pulse * 16,
                    warning ? RED : GILT, pulse);
        });
        paintCar(g, lanterns, cars[0], p -> lampGlow(p, TAIL_LAMP_X, TAIL_LAMP_Y,
                22 + brake * 28, 17 + brake * 16, RED, 0.38F + 0.56F * Math.max(brake, p.car.lift)));
        finishBatch(lanterns, true);

        // 6. Chimney embers, rear brake sparks, foreground storm & cinema vignette
        if (moving) sparks(g, cars, brake);
        weather.renderWeather(g, w, h, 0.79F, density);
        drawVignette(g, w, h, 1.0F);
    }

    private static void fallbackHull(GuiGraphics g, Car car) {
        int x0 = Math.round(car.x), y0 = Math.round(car.y + car.height * 0.30F);
        int x1 = Math.round(car.x + car.width), y1 = Math.round(car.y + car.height * 0.85F);
        g.fillGradient(x0, y0, x1, y1, 0xFF1A1516, BLACK);
        g.fill(x0, y0, x1, y0 + 1, BRASS);
    }

    private static void paintCar(GuiGraphics g, BufferBuilder batch, Car car, Consumer<Painter> draw) {
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(car.x, car.y, 0);
            pose.scale(car.width / CAR_W, car.height / CAR_H, 1);
            draw.accept(new Painter(batch, pose.last().pose(), car));
        } finally {
            pose.popPose();
        }
    }

    private void pines(GuiGraphics g, int w, int h, int rail, float pan) {
        BufferBuilder trees = beginTriangles(g);
        Matrix4f m = g.pose().last().pose();
        for (int layer = 0; layer < 2; layer++) {
            int step = Math.max(7, h / (layer == 0 ? 44 : 32));
            float offset = (distance * (0.19F + layer * 0.16F) + pan * (0.22F + layer * 0.19F)) % (step * 31);
            for (int i = -32; i < w / step + 33; i++) {
                float x = i * step - offset;
                if (x < -step * 2 || x > w + step * 2) continue;
                int seed = Math.floorMod(i * 19, 31);
                float base = rail - h * (0.09F - layer * 0.037F);
                float size = h * (0.023F + seed * 0.0017F);
                int tree = layer == 0 ? 0xBB0B121D : 0xE6080D16;
                for (int b = 0; b < 3; b++) {
                    float y = base - size * (1 - b * 0.23F);
                    float half = size * (0.10F + b * 0.055F);
                    putTriangle(trees, m, x, y, tree, x - half, y + size * 0.53F, tree,
                            x + half, y + size * 0.49F, tree);
                }
            }
        }
        finishBatch(trees, false);

        BufferBuilder mist = beginQuads(g);
        putVGradient(mist, m, 0, rail - h * 0.17F, w, rail - h * 0.07F, 0, 0x27415569);
        putVGradient(mist, m, 0, rail - h * 0.07F, w, rail, 0x27415569, 0);
        finishBatch(mist, false);
    }

    private void viaduct(GuiGraphics g, int w, int h, int rail, float pan) {
        BufferBuilder stone = beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float stride = Math.max(50, h * 0.39F);
        float offset = (distance + pan * 0.72F) % stride;
        putVGradient(stone, m, 0, rail, w, h, 0xFF0D1019, 0xFF04060B);
        for (float cx = -offset; cx - stride / 2 < w; cx += stride) {
            float rx = stride * 0.39F;
            float ry = h * 0.144F;
            float spring = rail + h * 0.184F;
            for (int i = 0; i < 24; i++) {
                float a = i * Mth.PI / 24, b = (i + 1) * Mth.PI / 24;
                float x0 = cx - Mth.cos(a) * rx, x1 = cx - Mth.cos(b) * rx;
                float y0 = spring - Mth.sin(a) * ry, y1 = spring - Mth.sin(b) * ry;
                putQuad(stone, m, x0, y0, 0xFF04060B, x0, h, 0xFF090D15,
                        x1, h, 0xFF090D15, x1, y1, 0xFF04060B);
                putStrokeSegment(stone, m, x0, y0 + 1, x1, y1 + 1, 1.8F, 0xFF111722);
                putStrokeSegment(stone, m, x0, y0 - 0.7F, x1, y1 - 0.7F, 0.65F, 0x70435366);
            }
            putVGradient(stone, m, cx - rx, spring, cx - rx + 0.85F, h, 0xFF181C26, 0xFF0A0D15);
            putVGradient(stone, m, cx + rx - 0.85F, spring, cx + rx, h, 0xFF181C26, 0xFF0A0D15);
        }
        putVGradient(stone, m, 0, rail, w, rail + 7, 0xFF181519, 0xFF070A12);
        float ties = (distance + pan * 0.72F) % 10;
        for (float x = -ties; x < w; x += 10) {
            putRect(stone, m, x, rail + 0.5F, x + 1.4F, rail + 3.4F, 0x8C7A5C2E);
        }
        putHGradient(stone, m, 0, rail - 0.5F, w, rail + 0.5F, 0xFF7A5C2E, BRASS);
        putRect(stone, m, 0, rail + 1.6F, w, rail + 2.35F, 0x997A5C2E);
        finishBatch(stone, false);
    }

    private void headlight(Painter p) {
        float reach = 320 + p.car.lift * 120;
        float swing = Mth.sin(time * 1.65F) * 5.5F;
        float intensity = (0.58F + p.car.lift * 0.34F) * p.car.ignition;
        p.cone(HEAD_LAMP_X, HEAD_LAMP_Y, HEAD_LAMP_X + reach, 62 + swing, 5.5F, 50, 0xFFCB75, intensity);
        p.cone(HEAD_LAMP_X, HEAD_LAMP_Y, HEAD_LAMP_X + reach * 0.62F, 57 + swing, 2.2F, 16, 0xFFF5D4, intensity * 0.48F);
    }

    private static void tailLight(Painter p, float brake) {
        float intensity = (0.31F + brake * 0.56F + p.car.lift * 0.15F) * p.car.ignition;
        p.cone(TAIL_LAMP_X, TAIL_LAMP_Y, -125 - brake * 58, 61, 4.8F, 40, RED, intensity);
    }

    private static void windowShafts(Painter p, float start, float pitch, float width, int count, float strength) {
        float lift = p.car.lift;
        for (int i = 0; i < count; i++) {
            float x = start + i * pitch;
            p.beam(x + 3, 66, x + width - 3, 66, x - 22 - lift * 18, 114 + lift * 12,
                    x - 62 - lift * 26, 110 + lift * 12,
                    withAlpha(0xFFFFC976, (0.048F + lift * strength) * p.car.ignition));
        }
    }

    private void undercarriageWheels(Painter p, boolean locomotive) {
        if (locomotive) {
            // Trailing wheel under cab
            wheel(p, 38, 7.0F, 8);
            // 3 large Art-Deco spoked driving wheels
            wheel(p, 92, 11.2F, 10);
            wheel(p, 122, 11.2F, 10);
            wheel(p, 152, 11.2F, 10);
            // 2 front pilot wheels
            wheel(p, 186, 6.2F, 6);
            wheel(p, 206, 6.2F, 6);

            // Live clockwise articulated gilded brass coupling & main piston rods
            float angle = time * 20.0F;
            float crankX = Mth.cos(angle) * 4.2F;
            float crankY = Mth.sin(angle) * 4.2F;
            float cy = 99.0F - 11.2F + crankY;
            p.line(92 + crankX, cy, 152 + crankX, cy, 1.9F, 0xFF9C723C);
            p.line(92 + crankX, cy - 0.55F, 152 + crankX, cy - 0.55F, 0.7F, GILT);
            // Main rod to piston cylinder block (174, 82)
            p.line(122 + crankX, cy, 174, 82, 1.55F, 0xFFB88A4B);
            p.gem(92 + crankX, cy, 1.7F, GILT);
            p.gem(122 + crankX, cy, 2.0F, GILT);
            p.gem(152 + crankX, cy, 1.7F, GILT);
        } else {
            // Dual 4-wheel passenger bogie trucks
            wheel(p, 42, 6.8F, 6);
            wheel(p, 64, 6.8F, 6);
            wheel(p, 182, 6.8F, 6);
            wheel(p, 204, 6.8F, 6);
        }
    }

    private void wheel(Painter p, float x, float radius, int spokes) {
        float y = 99.0F - radius;
        putRing(p.batch, p.matrix, x, y, 0, radius, BLACK, 28);
        putRing(p.batch, p.matrix, x, y, radius - 1.4F, radius, 0xFF56422C, 28);
        putRing(p.batch, p.matrix, x, y, radius - 0.55F, radius, 0xCCBA8C46, 28);
        float spin = time * 20.0F;
        for (int j = 0; j < spokes; j++) {
            float angle = spin + j * Mth.TWO_PI / spokes;
            p.line(x, y, x + Mth.cos(angle) * (radius - 1.5F),
                    y + Mth.sin(angle) * (radius - 1.5F), 0.72F, 0xFF8C6B3F);
        }
        p.gem(x, y, radius * 0.22F, GILT);
    }

    private void windowInteriors(Painter p, int index) {
        switch (index) {
            case 0 -> {
                warmPane(p, 59, 41, 44, 26, 0.92F, 0);
                warmPane(p, 113, 41, 44, 26, 0.86F, 0);
                warmPane(p, 167, 41, 44, 26, 0.84F, 0);
            }
            case 1 -> {
                float flicker = 0.92F + Mth.sin(time * 8.4F) * 0.06F * (1 - p.car.lift * 0.5F);
                warmPane(p, 23, 41, 50, 26, flicker, 0);
                warmPane(p, 85, 41, 50, 26, flicker * 1.04F, 0);
                warmPane(p, 149, 41, 28, 26, 0.84F, 0);
                warmPane(p, 193, 40, 18, 27, 0.78F, 0);
            }
            case 2 -> {
                float sweep = 21 + (0.5F + Mth.sin(time * 2.2F) * 0.5F) * 198;
                float[] xs = {21, 91, 161};
                for (float wx : xs) {
                    warmPane(p, wx - 1, 39, 60, 28, 1.08F, 0);
                    float glow = clamp01(1 - Math.abs(sweep - (wx + 29)) / 68) * p.car.lift;
                    if (glow > 0.01F) {
                        p.gradient(wx, 44, wx + 58, 66,
                                withAlpha(0xFF5A60, glow * 0.22F), withAlpha(0xC9363E, glow * 0.62F));
                    }
                }
            }
            case 3 -> {
                float blind = 11.5F * (1 - p.car.lift);
                for (int i = 0; i < 4; i++) {
                    warmPane(p, 20 + i * 51, 39, 41, 29, 1.02F, blind);
                }
            }
            case 4 -> {
                float cabPulse = 0.94F + Mth.sin(time * 5.2F) * 0.06F;
                warmPane(p, 21, 38, 34, 25, cabPulse, 0);
            }
            default -> { }
        }
    }

    private static void warmPane(Painter p, float x, float y, float w, float h, float power, float blind) {
        float lamp = clamp01((0.20F + p.car.ignition * 0.68F + p.car.lift * 0.24F) * power);
        int upper = lerpArgb(lamp, 0xFF281A17, 0xFFFFD885);
        int lower = lerpArgb(lamp, 0xFF1D1414, 0xFFE38E36);
        p.gradient(x, y, x + w, y + h, upper, lower);
        // Soft inner ceiling lamp highlight
        p.gradient(x + w * 0.2F, y + 3, x + w * 0.8F, y + h * 0.55F,
                withAlpha(0xFFFFF4CC, lamp * 0.48F), 0x00FFF4CC);
        // Animated rising Venetian blind for sleeper compartments
        if (blind > 0.1F) {
            float top = y + 5;
            p.gradient(x, top, x + w, top + blind, 0xE6281917, 0xDF4D3124);
            p.rect(x, top + blind - 0.8F, x + w, top + blind, withAlpha(0xC89644, clamp01(blind)));
        }
    }

    private static void lampGlow(Painter p, float x, float y, float rx, float ry, int color, float alpha) {
        putRadialGlow(p.batch, p.matrix, x, y, rx, ry, withAlpha(color, alpha), color & 0xFFFFFF, 28);
    }

    private void steam(Painter p) {
        for (int i = 0; i < 20; i++) {
            float age = (time * 0.78F + i / 20F) % 1;
            float x = CHIMNEY_X - age * (115 + i % 5 * 11);
            float y = CHIMNEY_Y - age * (52 + i % 4 * 7);
            float size = 4.5F + age * 30;
            lampGlow(p, x, y, size, size * 0.58F, 0xA7B2C1, (1 - age) * (1 - age) * 0.14F);
        }
    }

    private void sparks(GuiGraphics g, Car[] cars, float brake) {
        BufferBuilder sparks = beginQuads(g);
        paintCar(g, sparks, cars[4], p -> {
            int count = 8 + (int) (p.car.lift * 11);
            for (int i = 0; i < count; i++) {
                float age = (time * (1.08F + i * 0.021F) + i * 0.618F) % 1;
                float x = CHIMNEY_X - age * (46 + i % 5 * 20);
                float y = CHIMNEY_Y - age * (32 + i % 4 * 10);
                p.line(x, y, x + 0.8F + age * 9, y + age * 4, 0.9F, withAlpha(GILT, (1 - age) * p.car.ignition));
            }
        });
        paintCar(g, sparks, cars[0], p -> {
            float flare = Math.max(brake, p.car.lift * 0.42F);
            for (int i = 0; i < 17; i++) {
                float age = (time * (1.55F + i * 0.047F) + i * 0.618F) % 1;
                float x = 42 - age * (28 + i * 4.5F), y = 98 - age * (2 + i % 4 * 4);
                p.line(x, y, x + 3 + age * 8.5F, y + 0.6F, 0.95F,
                        withAlpha(i < 3 && flare < 0.1F ? GILT : RED, (1 - age) * (i < 3 ? 0.24F + flare * 0.76F : flare)));
            }
        });
        finishBatch(sparks, true);
    }

    private record Painter(BufferBuilder batch, Matrix4f matrix, Car car) {
        void rect(float x, float y, float right, float bottom, int color) {
            if (bottom > y) putRect(batch, matrix, x, y, right, bottom, color);
        }

        void gradient(float x, float y, float right, float bottom, int top, int base) {
            putVGradient(batch, matrix, x, y, right, bottom, top, base);
        }

        void line(float x, float y, float right, float bottom, float width, int color) {
            putStrokeSegment(batch, matrix, x, y, right, bottom, width, color);
        }

        void gem(float x, float y, float radius, int color) {
            putDiamond(batch, matrix, x, y, radius, color);
        }

        void beam(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int color) {
            int edge = color & 0xFFFFFF;
            putQuad(batch, matrix, x0, y0, color, x1, y1, color, x2, y2, edge, x3, y3, edge);
        }

        void cone(float x, float y, float endX, float endY, float nearWidth, float farWidth, int rgb, float intensity) {
            float px = x, py = y, spread = nearWidth;
            int edge = rgb & 0xFFFFFF;
            int core = withAlpha(rgb, intensity);
            for (int i = 1; i <= 12; i++) {
                float t = i / 12F;
                float nx = Mth.lerp(t, x, endX), ny = Mth.lerp(t, y, endY);
                float nextSpread = Mth.lerp(t, nearWidth, farWidth);
                int nextCore = withAlpha(rgb, intensity * (1 - t) * (1 - t));
                putQuad(batch, matrix, px, py - spread, edge, px, py, core,
                        nx, ny, nextCore, nx, ny - nextSpread, edge);
                putQuad(batch, matrix, px, py, core, px, py + spread, edge,
                        nx, ny + nextSpread, edge, nx, ny, nextCore);
                px = nx;
                py = ny;
                spread = nextSpread;
                core = nextCore;
            }
        }
    }
}
