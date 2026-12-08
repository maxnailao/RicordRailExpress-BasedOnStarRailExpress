package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.function.Consumer;

import static net.exmo.sre.loading.LoadingFx.*;

final class TrainMenuScene {
    private static final int IRON = 0xFF151214;
    private static final int BLACK = 0xFF090A0F;
    private static final int ROOF = 0xFF201B1C;
    private static final int BRASS = 0xFFD9A441;
    private static final int GILT = 0xFFF0C878;
    private static final int RED = 0xFFFF3644;
    private static final float TAIL_LAMP_X = 13;
    private static final float HEAD_LAMP_X = 187;
    private static final float CHIMNEY_X = 132;
    private final MidnightTrainScene weather = new MidnightTrainScene();
    private float time, distance;

    record Car(float x, float width, float height, float y, float lift, float ignition) {
        float tailLampX() { return x + width * TAIL_LAMP_X / 200; }
    }

    void render(GuiGraphics g, int w, int h, int rail, float dt, float pan, float density,
                Car[] cars, float brake, boolean warning, boolean moving) {
        time += dt;
        distance += dt * (w * 0.32F + 32);
        weather.update(dt, 0.62F);
        weather.drawSky(g, w, h, 1, (distance + pan * 0.23F) * 0.055F, true);
        pines(g, w, h, rail, pan);
        viaduct(g, w, h, rail, pan);

        BufferBuilder beams = beginQuads(g);
        paintCar(g, beams, cars[4], this::headlight);
        paintCar(g, beams, cars[0], p -> tailLight(p, brake));
        finishBatch(beams, true);

        BufferBuilder hull = beginQuads(g);
        for (int i = 0; i < cars.length; i++) {
            int index = i;
            paintCar(g, hull, cars[i], p -> {
                if (index == 4) locomotive(p);
                else carriage(p, index, brake, warning);
            });
        }
        finishBatch(hull, false);

        BufferBuilder shafts = beginQuads(g);
        paintCar(g, shafts, cars[2], p -> windowShafts(p, 23, 54, 42, 3, 0.13F));
        paintCar(g, shafts, cars[3], p -> windowShafts(p, 23, 40, 29, 4, 0.33F));
        finishBatch(shafts, true);

        BufferBuilder lanterns = beginTriangles(g);
        paintCar(g, lanterns, cars[4], p -> {
            lampGlow(p, HEAD_LAMP_X, 51, 23 + 14 * p.car.lift, 18 + 10 * p.car.lift,
                    0xFFF9E4, (0.54F + 0.33F * p.car.lift) * p.car.ignition);
            if (moving) steam(p);
        });
        paintCar(g, lanterns, cars[1], p -> {
            float pulse = warning ? 0.65F + Mth.sin(time * 6.8F) * 0.26F
                    : 0.28F + p.car.lift * 0.51F;
            lampGlow(p, 125, 15, 19 + pulse * 20, 16 + pulse * 15, warning ? RED : GILT, pulse);
        });
        paintCar(g, lanterns, cars[0], p -> lampGlow(p, TAIL_LAMP_X, 59,
                20 + brake * 25, 15 + brake * 14, RED, 0.34F + 0.57F * Math.max(brake, p.car.lift)));
        finishBatch(lanterns, true);

        if (moving) sparks(g, cars, brake);
        weather.renderWeather(g, w, h, 0.79F, density);
        drawVignette(g, w, h, 1.0F);
    }

    private static void paintCar(GuiGraphics g, BufferBuilder batch, Car car, Consumer<Painter> draw) {
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(car.x, car.y, 0);
            pose.scale(car.width / 200, car.height / 100, 1);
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
        float reach = 280 + p.car.lift * 95;
        float swing = Mth.sin(time * 1.65F) * 6;
        float intensity = (0.56F + p.car.lift * 0.33F) * p.car.ignition;
        p.cone(HEAD_LAMP_X, 51, HEAD_LAMP_X + reach, 61 + swing, 5, 46, 0xFFCB75, intensity);
        p.cone(HEAD_LAMP_X, 51, HEAD_LAMP_X + reach * 0.63F, 56 + swing, 2, 15, 0xFFF3C8, intensity * 0.45F);
    }

    private static void tailLight(Painter p, float brake) {
        float intensity = (0.29F + brake * 0.56F + p.car.lift * 0.15F) * p.car.ignition;
        p.cone(TAIL_LAMP_X, 59, -104 - brake * 48, 64, 5, 39, RED, intensity);
    }

    private static void windowShafts(Painter p, float start, float pitch, float width, int count, float strength) {
        float lift = p.car.lift;
        for (int i = 0; i < count; i++) {
            float x = start + i * pitch;
            p.beam(x + 2, 64, x + width - 2, 64, x - 20 - lift * 18, 114 + lift * 12,
                    x - 58 - lift * 25, 111 + lift * 12,
                    withAlpha(0xFFFFC976, (0.065F + lift * strength) * p.car.ignition));
        }
    }

    private void locomotive(Painter p) {
        undercarriage(p, true);
        gangway(p, 0);

        p.gradient(12, 35, 62, 80, ROOF, BLACK);
        p.quad(9, 35, 19, 25, 57, 25, 68, 35, IRON);
        p.line(19, 25, 57, 25, 1.1F, BRASS);
        p.line(10, 35, 65, 35, 0.85F, GILT);
        window(p, 20, 41, 28, 23, 0.92F, 5, 0);
        p.line(37, 43, 37, 64, 0.9F, 0xFF523620);

        p.gradient(54, 43, 168, 80, IRON, BLACK);
        p.quad(54, 43, 64, 33, 151, 33, 171, 43, ROOF);
        p.quad(154, 36, 176, 41, 190, 51, 165, 54, IRON);
        p.quad(165, 49, 190, 51, 196, 75, 165, 80, BLACK);
        p.quad(167, 77, 196, 74, 199, 88, 171, 88, IRON);
        p.line(64, 33, 151, 33, 1.1F, BRASS);
        p.line(151, 33, 176, 41, 1, BRASS);
        p.line(176, 41, HEAD_LAMP_X, 49, 0.95F, GILT);

        int trim = lerpArgb(p.car.lift, BRASS, GILT);
        p.line(14, 70, 172, 70, 1.45F, trim);
        p.line(172, 70, 192, 66, 1.45F, trim);
        p.line(58, 63, 165, 63, 0.75F, 0xFFA47741);
        p.line(165, 63, 190, 59, 0.75F, BRASS);
        p.line(175, 85, 197, 85, 0.85F, BRASS);
        p.gem(102, 51, 3.0F, trim);
        p.line(82, 51, 96, 51, 0.65F, 0xFF7A5C2E);
        p.line(108, 51, 122, 51, 0.65F, 0xFF7A5C2E);
        p.gradient(CHIMNEY_X - 6, 19, CHIMNEY_X + 6, 34, ROOF, BLACK);
        p.rect(CHIMNEY_X - 9, 16, CHIMNEY_X + 9, 20, BLACK);
        p.line(CHIMNEY_X - 9, 16, CHIMNEY_X + 9, 16, 1.1F, BRASS);
        p.gem(HEAD_LAMP_X, 51, 5.5F, BRASS);
        p.gem(HEAD_LAMP_X, 51, 3.65F, lerpArgb(p.car.ignition, 0xFF8B5E34, 0xFFFFF4DA));
    }

    private void carriage(Painter p, int index, float brake, boolean warning) {
        boolean rear = index == 0;
        float left = rear ? 28 : 5;
        float roofLeft = rear ? 17 : 2;
        float roofY = index == 3 ? 23 : index == 2 ? 26 : 28;
        undercarriage(p, false);
        gangway(p, 194);

        p.gradient(left, 37, 194, 84, IRON, BLACK);
        p.quad(roofLeft, 38, roofLeft + 14, roofY, 181, roofY, 196, 38, ROOF);
        p.line(roofLeft + 14, roofY, 181, roofY, 1.05F, BRASS);
        p.line(roofLeft + 2, 38, 195, 38, 0.74F, GILT);
        p.line(left + 2, 72, 191, 72, 1.15F, lerpArgb(p.car.lift, BRASS, GILT));
        p.line(left + 2, 80, 192, 80, 0.75F, 0xFF7A5C2E);
        p.line(184, 42, 184, 79, 0.75F, 0xFF47351F);
        p.gem(104, 76, 1.8F, GILT);

        switch (index) {
            case 0 -> observation(p, brake);
            case 1 -> dispatch(p, warning);
            case 2 -> dining(p);
            case 3 -> sleeper(p);
            default -> throw new IllegalArgumentException("Unknown carriage " + index);
        }
    }

    private static void gangway(Painter p, float x) {
        p.rect(x, 48, x + 11, 78, BLACK);
        for (int i = 1; i <= 3; i++) {
            p.rect(x + i * 2.5F, 49, x + i * 2.5F + 0.8F, 77, 0xFF231D20);
        }
    }

    private void undercarriage(Painter p, boolean engine) {
        p.rect(10, 79, 193, 88, BLACK);
        int count = engine ? 5 : 4;
        for (int i = 0; i < count; i++) {
            float x = engine ? 29 + i * 33 : i < 2 ? 32 + i * 18 : 145 + (i - 2) * 18;
            float radius = engine && i > 0 && i < 4 ? 10 : 6.5F;
            float y = 99 - radius;
            putRing(p.batch, p.matrix, x, y, 0, radius, BLACK, 26);
            putRing(p.batch, p.matrix, x, y, radius - 1, radius, 0xFF3C322E, 26);
            for (int j = 0; j < 6; j++) {
                float angle = time * 22 + j * Mth.TWO_PI / 6;
                p.line(x, y, x + Mth.cos(angle) * (radius - 1.4F),
                        y + Mth.sin(angle) * (radius - 1.4F), 0.72F, 0xFF886A44);
            }
            p.gem(x, y, 1.8F, 0xFFC49A61);
        }
        if (engine) {
            float crankX = Mth.cos(time * 22) * 3.4F;
            float crankY = Mth.sin(time * 22) * 3.4F;
            p.line(62 + crankX, 89 + crankY, 128 + crankX, 89 + crankY, 1.6F, 0xFFB28755);
        }
    }

    private static void sleeper(Painter p) {
        for (int i = 0; i < 4; i++) {
            window(p, 23 + i * 40, 39, 29, 29, 1, 8, 11 * (1 - p.car.lift));
        }
    }

    private void dining(Painter p) {
        float sweep = 23 + (0.5F + Mth.sin(time * 2.3F) * 0.5F) * 150;
        for (int i = 0; i < 3; i++) {
            float x = 23 + i * 54;
            window(p, x, 42, 42, 24, 1.07F, 5, 0);
            float center = x + 21;
            float glow = clamp01(1 - Math.abs(sweep - center) / 62) * p.car.lift;
            p.gradient(x + 1, 48, x + 41, 65, withAlpha(0xFF5660, glow * 0.19F), withAlpha(0xC0303B, glow * 0.64F));
            p.line(center, 45, center, 51, 0.7F, 0xFF995722);
            for (int dot = -1; dot <= 1; dot++) {
                p.gem(center + dot * 4, 52 + Math.abs(dot), 1.2F, 0xFFFFE7AE);
            }
        }
    }

    private static void dispatch(Painter p, boolean warning) {
        window(p, 26, 43, 42, 24, 0.93F, 6, 0);
        window(p, 79, 43, 42, 24, 0.94F, 6, 0);
        window(p, 138, 45, 30, 22, 0.74F, 4, 0);
        p.line(125, 29, 125, 7, 1.5F, BRASS);
        p.line(113, 13, 137, 13, 0.85F, GILT);
        p.line(125, 10, 151, 24, 0.64F, 0xFF8F7045);
        p.gem(125, 15, 5.2F, BLACK);
        p.gem(125, 15, 3.6F, warning ? RED : lerpArgb(p.car.lift, BRASS, GILT));
        p.gem(125, 15, 1.6F, warning ? 0xFFFFB8A8 : 0xFFFFEDB7);
    }

    private static void observation(Painter p, float brake) {
        window(p, 44, 43, 36, 24, 0.91F, 6, 0);
        window(p, 92, 43, 36, 24, 0.84F, 6, 0);
        window(p, 140, 43, 30, 24, 0.81F, 6, 0);
        p.rect(7, 77, 36, 84, IRON);
        int bar = lerpArgb(p.car.lift, BRASS, GILT);
        p.line(7, 62, 32, 62, 1.25F, bar);
        p.line(7, 74, 32, 74, 0.82F, bar);
        for (int i = 0; i < 5; i++) {
            float x = 7 + i * 5.6F;
            p.line(x, 62, x, 78, 1, bar);
            p.gem(x + 2.8F, 68, 1.65F, bar);
        }
        p.gem(TAIL_LAMP_X, 59, 5.6F, BLACK);
        p.gem(TAIL_LAMP_X, 59, 4.4F, lerpArgb(brake, 0xFFC9363E, RED));
        p.gem(TAIL_LAMP_X, 59, 1.9F, lerpArgb(brake, 0xFFFF9981, 0xFFFFD8B6));
    }

    private static void window(Painter p, float x, float y, float w, float h, float power, float arch, float blind) {
        float lamp = clamp01((0.19F + p.car.ignition * 0.68F + p.car.lift * 0.24F) * power);
        int top = lerpArgb(lamp, 0xFF281A18, 0xFFFFCE6B);
        int bottom = lerpArgb(lamp, 0xFF201716, 0xFFDF8E36);
        int crown = lerpArgb(blind / arch, top, 0xFF39271E);
        float spring = y + arch;
        for (int i = 0; i < 16; i++) {
            float a = i * Mth.PI / 16, b = (i + 1) * Mth.PI / 16;
            float x0 = x + (1 - Mth.cos(a)) * w / 2, x1 = x + (1 - Mth.cos(b)) * w / 2;
            float y0 = spring - Mth.sin(a) * arch, y1 = spring - Mth.sin(b) * arch;
            p.quad(x0, y0, x0, spring, x1, spring, x1, y1, crown);
            p.line(x0, y0, x1, y1, 0.82F, BRASS);
        }
        p.gradient(x, spring, x + w, y + h, top, bottom);
        if (blind > 0.01F) {
            p.gradient(x, spring, x + w, spring + blind, crown, 0xFF513529);
            p.rect(x, spring + blind - 0.66F, x + w, spring + blind, withAlpha(0xAD7946, clamp01(blind)));
        }
        p.line(x, spring, x, y + h, 0.8F, BRASS);
        p.line(x + w, spring, x + w, y + h, 0.8F, BRASS);
        p.line(x, y + h, x + w, y + h, 1, lerpArgb(lamp, BRASS, GILT));
    }

    private static void lampGlow(Painter p, float x, float y, float rx, float ry, int color, float alpha) {
        putRadialGlow(p.batch, p.matrix, x, y, rx, ry, withAlpha(color, alpha), color & 0xFFFFFF, 28);
    }

    private void steam(Painter p) {
        for (int i = 0; i < 19; i++) {
            float age = (time * 0.78F + i / 19F) % 1;
            float x = CHIMNEY_X - age * (96 + i % 5 * 9);
            float y = 15 - age * (51 + i % 4 * 7);
            float size = 4 + age * 28;
            lampGlow(p, x, y, size, size * 0.59F, 0xA7B2C1, (1 - age) * (1 - age) * 0.14F);
        }
    }

    private void sparks(GuiGraphics g, Car[] cars, float brake) {
        BufferBuilder sparks = beginQuads(g);
        paintCar(g, sparks, cars[4], p -> {
            int count = 7 + (int) (p.car.lift * 10);
            for (int i = 0; i < count; i++) {
                float age = (time * (1.08F + i * 0.021F) + i * 0.618F) % 1;
                float x = CHIMNEY_X - age * (36 + i % 5 * 18);
                float y = 15 - age * (32 + i % 4 * 10);
                p.line(x, y, x + 0.6F + age * 8, y + age * 4, 0.9F, withAlpha(GILT, (1 - age) * p.car.ignition));
            }
        });
        paintCar(g, sparks, cars[0], p -> {
            float flare = Math.max(brake, p.car.lift * 0.42F);
            for (int i = 0; i < 17; i++) {
                float age = (time * (1.55F + i * 0.047F) + i * 0.618F) % 1;
                float x = 32 - age * (25 + i * 4), y = 98 - age * (2 + i % 4 * 4);
                p.line(x, y, x + 3 + age * 8, y + 0.6F, 0.95F,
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

        void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int color) {
            putQuad(batch, matrix, x0, y0, color, x1, y1, color, x2, y2, color, x3, y3, color);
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
