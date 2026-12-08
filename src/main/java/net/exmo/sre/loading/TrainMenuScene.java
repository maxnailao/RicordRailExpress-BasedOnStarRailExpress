package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.function.Consumer;

import static net.exmo.sre.loading.LoadingFx.*;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

final class TrainMenuScene {
    private static final int STEEL = 0xFF141C28;
    private static final int BLACK = 0xFF080C13;
    private static final int ROOF = 0xFF323C49;
    private static final int BRASS = 0xFF9B734A;
    private static final int GILT = 0xFFF1C183;
    private static final int RED = 0xFFFF3644;
    private final MidnightTrainScene weather = new MidnightTrainScene();
    private float time, distance;

    record Car(float x, float width, float height, float y, float lift, float ignition) { }

    void render(GuiGraphics g, int w, int h, int rail, float dt, float pan, float density,
                Car[] cars, float brake, boolean warning, boolean moving) {
        time += dt;
        distance += dt * (w * 0.32F + 32);
        weather.update(dt, 0.62F);
        weather.drawSky(g, w, h, 1, -(distance + pan * 0.23F) * 0.055F, true);
        pines(g, w, h, rail, pan);
        viaduct(g, w, h, rail, pan);

        BufferBuilder light = beginQuads(g);
        for (int i = 0; i < cars.length; i++) {
            int index = i;
            paintCar(g, light, cars[i], p -> beams(p, index, brake));
        }
        finishBatch(light, true);

        BufferBuilder hull = beginQuads(g);
        for (int i = 0; i < cars.length; i++) {
            Car car = cars[i];
            int index = i;
            paintCar(g, hull, car, p -> {
                if (index == 0) locomotive(p);
                else carriage(p, index, warning);
            });
        }
        finishBatch(hull, false);
        renderWindowLight(g, cars);

        BufferBuilder lanterns = beginTriangles(g);
        paintCar(g, lanterns, cars[0], p -> {
            float lamp = 0.25F + p.car.ignition * 0.68F;
            putRadialGlow(p.batch, p.matrix, 9, 47, 25 + p.car.lift * 45, 18 + p.car.lift * 21,
                    tint(0xFFFFD991, lamp), 0x00FFC970, 30);
            if (moving) steam(p);
        });
        paintCar(g, lanterns, cars[3], p -> {
            float pulse = warning ? 0.72F + Mth.sin(time * 6.8F) * 0.25F : 0.23F + p.car.lift * 0.57F;
            putRadialGlow(p.batch, p.matrix, 126, 15, 20 + pulse * 22, 19 + pulse * 17,
                    tint(warning ? RED : GILT, pulse), 0, 24);
        });
        paintCar(g, lanterns, cars[4], p -> putRadialGlow(p.batch, p.matrix, 190, 63,
                28 + brake * 28, 19 + brake * 15, tint(RED, 0.39F + 0.53F * Math.max(brake, p.car.lift)), 0, 26));
        finishBatch(lanterns, true);

        if (moving) sparks(g, cars, brake);
        weather.renderWeather(g, w, h, 0.72F, density);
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
        BufferBuilder mist = beginTriangles(g);
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < 5; i++) {
            float x = w * (0.16F + i * 0.21F) + Mth.sin(time * 0.18F + i * 2) * w * 0.085F;
            putRadialGlow(mist, m, x, h * (0.46F + (i % 3) * 0.045F), w * 0.32F, h * 0.078F,
                    0x265A7AA4, 0x005A7AA4, 32);
        }
        for (int layer = 0; layer < 2; layer++) {
            int step = Math.max(8, h / (layer == 0 ? 32 : 24));
            float offset = (distance * (0.29F + layer * 0.33F) - pan * (0.2F + layer * 0.16F)) % (step * 31);
            for (int i = -32; i < w / step + 33; i++) {
                float x = i * step + offset;
                if (x < -step * 2 || x > w + step * 2) continue;
                int seed = Math.floorMod(i * 19, 31);
                float base = rail - (layer == 0 ? h * 0.22F : h * 0.15F);
                float size = h * (0.028F + seed * 0.0021F);
                int tree = layer == 0 ? 0xFF253547 : 0xFF162330;
                for (int b = 0; b < 4; b++) {
                    float y = base - size * (1 - b * 0.20F);
                    float half = size * (0.12F + b * 0.045F);
                    putTriangle(mist, m, x, y, tree, x - half, y + size * 0.48F, tree, x + half, y + size * 0.44F, tree);
                    putTriangle(mist, m, x, y + size * 0.05F, 0xFF425269, x - half, y + size * 0.48F,
                            tree, x + half * 0.21F, y + size * 0.28F, tree);
                }
            }
        }
        finishBatch(mist, false);
    }

    private void viaduct(GuiGraphics g, int w, int h, int rail, float pan) {
        BufferBuilder stone = beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float stride = Math.max(42, h * 0.235F);
        float height = Math.max(20, h * 0.21F);
        float rim = Math.max(2, h * 0.012F);
        float offset = (distance - pan * 0.72F) % stride;
        putVGradient(stone, m, 0, rail, w, h, 0xFF17202D, 0xFF080A11);
        for (float left = -stride * 2 + offset; left < w; left += stride) {
            float cx = left + stride / 2;
            float rx = stride * 0.40F, ry = height * 0.61F;
            float spring = rail + height * 0.82F;
            putVGradient(stone, m, left, rail, left + stride, rail + height * 1.5F, 0xFF333B46, 0xFF121720);
            for (int i = 0; i < 16; i++) {
                float a = i * Mth.PI / 16, b = (i + 1) * Mth.PI / 16;
                float x0 = cx - Mth.cos(a) * rx, x1 = cx - Mth.cos(b) * rx;
                float y0 = spring - Mth.sin(a) * ry, y1 = spring - Mth.sin(b) * ry;
                putQuad(stone, m, x0, y0, 0xFF0B111B, x0, h + 10, BLACK,
                        x1, h + 10, BLACK, x1, y1, 0xFF0B111B);
                int key = i % 2 == 0 ? 0xFF5E6268 : 0xFF484F5A;
                putStrokeSegment(stone, m, x0, y0 - rim / 2, x1, y1 - rim / 2, rim, key);
            }
            for (int i = 0; i < 5; i++) {
                float y = rail + height * (0.17F + i * 0.16F);
                float extent = i == 0 ? stride * 0.94F : stride * 0.13F;
                putRect(stone, m, left + 1, y, left + extent, y + 0.65F, 0x605E626D);
            }
            putVGradient(stone, m, left + 1, rail + 4, left + 2 + rim, h, 0x504D5765, 0x004D5765);
        }
        putVGradient(stone, m, 0, rail, w, rail + rim * 2.7F, 0xFF555F6C, 0xFF20252D);
        putRect(stone, m, 0, rail, w, rail + 0.8F, 0xFF9DAAB3);
        putRect(stone, m, 0, rail + rim * 2.7F, w, rail + rim * 3.1F, 0xFF68503B);
        finishBatch(stone, false);
    }

    private void beams(Painter p, int index, float brake) {
        float lift = p.car.lift, lit = p.car.ignition;
        if (index == 0) {
            for (int i = 0; i < 4; i++) {
                float distance = (92 + lift * 125) * (1 - i * 0.13F);
                p.beam(10, 45 - i * 0.45F, 11, 50 + i * 0.45F, -distance, 91 - i * 5,
                        -distance, 17 + i * 7, tint(0xFFFFCD82, (0.07F + lift * 0.19F) * lit));
            }
        } else if (index == 4) {
            for (int i = 0; i < 3; i++) {
                p.beam(188, 59, 188, 66, 251 + brake * 35, 96 - i * 7,
                        251 + brake * 35, 29 + i * 8, tint(RED, (0.083F + brake * 0.21F + lift * 0.08F) * lit));
            }
        }
    }

    private void renderWindowLight(GuiGraphics g, Car[] cars) {
        BufferBuilder light = beginQuads(g);
        paintCar(g, light, cars[1], p -> {
            float lift = p.car.lift;
            for (int i = 0; i < 4; i++) {
                float x = 23 + i * 39;
                p.beam(x + 3, 62, x + 27, 62, x + 48 + lift * 41, 112 + lift * 25,
                        x + 23 + lift * 26, 105 + lift * 18, tint(0xFFFFC076, (0.045F + lift * 0.21F) * p.car.ignition));
            }
        });
        paintCar(g, light, cars[2], p -> {
            float x = 42 + (0.5F + Mth.sin(time * 2.3F) * 0.5F) * 105;
            int glow = tint(0xFFFF3D43, p.car.lift * 0.35F);
            putHGradient(p.batch, p.matrix, x - 23, 39, x, 64, 0, glow);
            putHGradient(p.batch, p.matrix, x, 39, x + 23, 64, glow, 0);
        });
        finishBatch(light, true);
    }

    private void locomotive(Painter p) {
        undercarriage(p, true);
        p.quad(2, 76, 13, 89, 39, 89, 38, 74, 0xFF362B28);
        for (int i = 0; i < 6; i++) p.line(11 + i * 4, 77, 18 + i * 4, 89, 1.2F, BLACK);
        p.quad(10, 49, 13, 76, 166, 80, 149, 36, STEEL);
        p.quad(10, 49, 30, 54, 148, 46, 149, 36, ROOF);
        p.gradient(22, 53, 145, 76, 0xFF363D48, BLACK);
        p.quad(15, 50, 18, 74, 33, 75, 30, 53, 0xFF202A37);
        p.line(13, 75, 174, 77, 1.3F, BRASS);
        p.line(28, 56, 144, 53, 0.75F, GILT);
        p.line(30, 61, 145, 58, 0.60F, BRASS);
        for (int i = 0; i < 4; i++) {
            float x = 43 + i * 22;
            p.line(x, 44 - i * 1.8F, x + 2.5F, 72, 1.05F, 0xFFAC865B);
            p.line(x + 2, 43 - i * 1.8F, x + 4, 71, 0.8F, BLACK);
        }
        p.gradient(135, 29, 184, 80, ROOF, BLACK);
        p.quad(129, 30, 137, 23, 184, 23, 193, 30, 0xFF343D48);
        p.line(130, 30, 193, 30, 1.1F, GILT);
        window(p, 147, 36, 28, 28, 0.94F, false);
        p.rect(162, 37, 163.4F, 62, 0xFF463628);
        p.gradient(55, 18, 68, 43, 0xFF3D444A, BLACK);
        p.rect(52, 16, 71, 20, BLACK);
        p.rect(53, 16, 70, 17, BRASS);
        p.rect(4, 44, 14, 50, BRASS);
        p.rect(4, 45, 9, 49, 0xFFFFEAC0);
        p.line(39, 67, 123, 65, 0.9F, tint(GILT, 0.25F + p.car.lift * 0.60F));
        float sweep = 45 + (0.5F + Mth.sin(time * 3.1F) * 0.5F) * 79;
        putHGradient(p.batch, p.matrix, sweep - 10, 65.5F, sweep + 4, 68,
                0, tint(0xFFFFDF97, p.car.lift * 0.9F));
        p.gem(122, 41, 2.6F, tint(GILT, 0.5F + p.car.lift * 0.5F));
        p.rect(189, 49, 204, 77, BLACK);
        for (int i = 0; i < 4; i++) p.rect(190 + i * 4, 50, 191 + i * 4, 76, 0xFF29303A);
    }

    private void carriage(Painter p, int index, boolean warning) {
        boolean rear = index == 4;
        float end = rear ? 178 : 194;
        undercarriage(p, false);
        p.gradient(5, 37, end, 84, 0xFF35404F, BLACK);
        p.quad(1, 38, 13, 27, end - 13, 27, end + 2, 38, ROOF);
        p.line(14, 27, end - 13, 27, 0.95F, 0xFF7A8593);
        p.rect(2, 36, end, 38, BRASS);
        p.rect(9, 40, end - 3, 41, tint(GILT, 0.36F + p.car.lift * 0.55F));
        p.gradient(7, 68, end - 2, 83, 0xFF202732, BLACK);
        p.rect(7, 68, end - 2, 69, BRASS);
        p.rect(7, 79, end - 2, 80, 0xFF745539);
        p.rect(7, 81.5F, end - 2, 82, 0xFF927052);
        for (int x = 15; x < end - 8; x += 11) {
            p.rect(x, 79, x + 1.4F, 80.4F, 0xFFD0A275);
            p.rect(x, 34, x + 1.3F, 35, 0xFF60616A);
        }
        p.line(17, 40, 17, 78, 0.8F, 0xFF625A52);
        p.line(end - 11, 40, end - 11, 78, 0.8F, 0xFF625A52);
        switch (index) {
            case 1 -> sleeper(p);
            case 2 -> dining(p);
            case 3 -> dispatch(p, warning);
            case 4 -> observation(p);
            default -> throw new IllegalArgumentException("Unknown carriage " + index);
        }
        if (!rear) {
            p.rect(193, 49, 205, 77, BLACK);
            for (int i = 0; i < 3; i++) p.rect(194 + i * 4, 50, 195 + i * 4, 76, 0xFF29303A);
        }
        p.gem(100, 74, 2.2F, tint(GILT, 0.56F + p.car.lift * 0.44F));
    }

    private void undercarriage(Painter p, boolean engine) {
        p.rect(10, 79, 193, 88, 0xFF0A0D14);
        int count = engine ? 5 : 4;
        for (int i = 0; i < count; i++) {
            float x = engine ? 32 + i * 32 : i < 2 ? 32 + i * 18 : 145 + (i - 2) * 18;
            float radius = engine && i > 0 && i < 4 ? 10 : 6.5F;
            float y = 99 - radius;
            putRing(p.batch, p.matrix, x, y, 0.05F, radius, BLACK, 25);
            putRing(p.batch, p.matrix, x, y, radius - 1.2F, radius, 0xFF5B626C, 25);
            for (int j = 0; j < 6; j++) {
                float angle = -time * 22 + j * Mth.TWO_PI / 6;
                p.line(x, y, x + Mth.cos(angle) * (radius - 1.4F), y + Mth.sin(angle) * (radius - 1.4F), 0.8F, 0xFF856949);
            }
            p.gem(x, y, 1.9F, 0xFFB69D77);
        }
        if (engine) {
            float crank = Mth.sin(time * 22) * 3.6F;
            p.line(62, 89 + crank, 132, 89 + crank, 1.75F, 0xFFBA9271);
        }
    }

    private void sleeper(Painter p) {
        for (int i = 0; i < 4; i++) {
            float x = 23 + i * 39;
            window(p, x, 43, 29, 23, 1, true);
            float blind = 13 * (1 - p.car.lift);
            p.gradient(x + 2, 46, x + 27, 46 + blind, 0xFF392A2A, 0xDF72503A);
            for (float y = 49; y < 46 + blind; y += 3) p.rect(x + 2, y, x + 27, y + 0.9F, 0xFFAE7752);
            p.gem(x + 31, 56, 1.65F, 0xFFEEB46E);
        }
    }

    private void dining(Painter p) {
        for (int i = 0; i < 3; i++) {
            float x = 21 + i * 53;
            window(p, x, 42, 49, 24, 1.06F, false);
            float sway = Mth.sin(time * 2.5F + i * 1.9F) * 0.8F;
            float center = x + 22 + sway;
            int dark = 0xFF1C151B;
            int rim = tint(0xFFE56253, p.car.lift * 0.88F);
            p.quad(center - 4, 54, center - 11, 64, center + 11, 64, center + 4, 54, dark);
            p.gem(center, 51.5F, 5, dark);
            p.line(center - 6, 56, center - 10, 64, 0.8F, rim);
            if (i == 0) {
                p.rect(center - 4, 45, center + 3.5F, 49, dark);
                p.line(center - 8, 49, center + 8, 50, 1.4F, dark);
            } else if (i == 1) {
                p.line(center + 4, 60, center + 14, 53, 2, dark);
                p.gem(center + 14, 51, 2.3F, 0xFF673937);
                p.line(center + 14, 51, center + 13, 55, 0.7F, dark);
            } else {
                p.quad(center - 6, 52, center - 3, 46, center + 2, 45, center + 6, 51, dark);
            }
            p.rect(x + 29, 61.5F, x + 47, 64, 0xFF6A3A2C);
            p.gem(x + 40, 56.8F, 1.5F, 0xFFFFE5A7);
        }
        p.gem(100, 74, 5, tint(RED, p.car.lift));
    }

    private void dispatch(Painter p, boolean warning) {
        float signal = 0.88F + Mth.sin(time * 9.1F) * 0.11F * (1 - p.car.lift);
        window(p, 27, 43, 39, 24, signal, true);
        window(p, 75, 43, 45, 24, signal, true);
        window(p, 136, 45, 29, 22, 0.65F, false);
        p.rect(78, 61, 117, 65, 0xFF482C26);
        p.line(105, 61, 105, 53, 1.2F, 0xFF473025);
        p.quad(101, 51, 98, 56, 113, 56, 109, 51, 0xFF624330);
        p.rect(102, 55, 109, 56, 0xFFFFD895);
        p.line(126, 28, 126, 10, 1.2F, BRASS);
        p.line(117, 14, 135, 14, 1, BRASS);
        p.line(160, 28, 160, 9, 1, 0xFF756955);
        p.line(156, 13, 164, 13, 1, 0xFF756955);
        p.line(126, 12, 160, 10, 0.55F, 0xFF68626A);
        p.gem(126, 15, 5.2F, BLACK);
        p.gem(126, 15, 3.6F, warning ? RED : lerpArgb(p.car.lift, BRASS, GILT));
        p.gem(126, 15, 1.6F, warning ? 0xFFFFC0AF : 0xFFFFEDB7);
    }

    private void observation(Painter p) {
        window(p, 25, 43, 42, 24, 0.95F, true);
        window(p, 72, 43, 44, 24, 0.88F, true);
        window(p, 125, 43, 31, 24, 0.83F, true);
        for (int i = 0; i < 3; i++) p.rect(45 + i * 46, 44, 46.1F + i * 46, 66, 0xFF5D4130);
        p.rect(172, 76, 194, 83, 0xFF211D21);
        int bar = lerpArgb(p.car.lift, BRASS, GILT);
        p.line(171, 62, 192, 62, 1.25F, bar);
        p.line(171, 74, 192, 74, 0.8F, bar);
        for (int i = 0; i < 5; i++) {
            float x = 172 + i * 4.8F;
            p.line(x, 62, x, 77, 0.85F, bar);
            p.gem(x + 2, 69, 1.4F, bar);
        }
        p.rect(185, 56, 194, 67, BLACK);
        p.rect(187, 59, 193, 65, RED);
        p.rect(189, 60, 192, 64, 0xFFFFAE8B);
    }

    private static void window(Painter p, float x, float y, float w, float h, float power, boolean arch) {
        float cut = arch ? 5 : 2;
        float lamp = clamp01((0.24F + p.car.ignition * 0.65F + p.car.lift * 0.23F) * power);
        p.quad(x - 1, y + cut, x + cut, y - 1, x + w - cut, y - 1, x + w + 1, y + cut, BRASS);
        p.rect(x - 1, y + cut, x + w + 1, y + h + 1, BRASS);
        int edge = lerpArgb(lamp, 0xFF151D29, 0xFFB65F28);
        int gold = lerpArgb(lamp, 0xFF2A2730, 0xFFFFC16D);
        p.quad(x, y + cut, x + cut, y, x + w - cut, y, x + w, y + cut, edge);
        p.gradient(x, y + cut, x + w, y + h, edge, gold);
        p.rect(x + 2, y + h - 1.1F, x + w - 2, y + h, lerpArgb(lamp, STEEL, 0xFFFFE4A0));
        p.line(x + 1, y + cut + 1, x + 1, y + h - 1, 0.65F, tint(GILT, lamp * 0.37F));
    }

    private void steam(Painter p) {
        for (int i = 0; i < 16; i++) {
            float age = (time * 0.84F + i / 16F) % 1;
            float wind = Mth.sin(i * 4.5F + time * 2) * age * 13;
            float x = 61 + age * 115 + wind, y = 17 - age * 70;
            float size = 4 + age * 32;
            putRadialGlow(p.batch, p.matrix, x, y, size, size * 0.62F,
                    tint(0xFF97AAC3, (1 - age) * 0.21F), 0, 12);
        }
    }

    private void sparks(GuiGraphics g, Car[] cars, float brake) {
        BufferBuilder sparks = beginQuads(g);
        paintCar(g, sparks, cars[0], p -> {
            int count = 5 + (int) (p.car.lift * 13);
            for (int i = 0; i < count; i++) {
                float age = (time * (1.08F + i * 0.021F) + i * 0.618F) % 1;
                float x = 60 + age * (36 + i % 5 * 18);
                float y = 17 - age * (32 + i % 4 * 10);
                p.line(x, y, x + age * 8 + 0.6F, y - age * 4, 0.9F, tint(GILT, (1 - age) * p.car.ignition));
            }
        });
        paintCar(g, sparks, cars[4], p -> {
            for (int i = 0; i < 13; i++) {
                float age = (time * 2.2F + i * 0.618F) % 1;
                float x = 163 + age * (21 + i * 3), y = 98 - age * (2 + i % 3 * 3);
                p.line(x, y, x + 3 + age * 7, y - 1, 0.85F,
                        tint(i < 3 && brake < 0.1F ? GILT : RED, (1 - age) * (i < 3 ? 0.27F + brake * 0.73F : brake)));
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
    }
}
