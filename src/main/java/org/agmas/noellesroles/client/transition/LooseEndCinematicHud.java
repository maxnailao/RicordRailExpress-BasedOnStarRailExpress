package org.agmas.noellesroles.client.transition;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static org.agmas.noellesroles.client.transition.LooseEndCinematicClient.*;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.color;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.easeOut;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.smooth;

final class LooseEndCinematicHud {
    static final int BANNER_HEIGHT = 39;
    private static final int BLOOD = 0xFF3040;
    private static final int HOT = 0xFF9A4A;
    private static final int WHITE = 0xFFF0DE;
    private static final int SHADOW = 0x25060D;
    private static final int IRON = 0x241E26;
    private static final int IRON_EDGE = 0x635260;

    private static final int[] VEINS = { 0, 1, -2, 2, 4, 1, -3, -1, 2, 1, -2, 3, 0, -1 };
    private static final float[] PARTICLE_X = new float[48];
    private static final float[] PARTICLE_Y = new float[48];
    private static final float[] PARTICLE_PHASE = new float[48];
    private static final String[] TIMES = new String[121];
    private static int timerWidth;

    static {
        for (int i = 0; i < PARTICLE_X.length; i++) {
            PARTICLE_X[i] = ((i * 37 + 13) % 53) / 53F;
            PARTICLE_Y[i] = ((i * 23 + 5) % 47) / 47F;
            PARTICLE_PHASE[i] = ((i * 17 + 11) % 59) / 59F;
        }
        for (int second = 0; second < TIMES.length; second++) {
            int minutes = second / 60;
            int remainder = second % 60;
            TIMES[second] = new String(new char[] { '0', (char) ('0' + minutes), ':',
                    (char) ('0' + remainder / 10), (char) ('0' + remainder % 10) });
        }
    }

    private LooseEndCinematicHud() {
    }

    static void measureTimer(Font font) {
        timerWidth = font.width(TIMES[0]);
    }

    static void countdown(GuiGraphics g, Font font, ResourceLocation oldFlag, long left, int total,
            long now, long heartbeat, boolean leftBroken, boolean rightBroken, long leftBreak, long rightBreak) {
        int cx = g.guiWidth() / 2;
        int base = g.guiHeight() - 68;
        int climb = Math.min(CLIMB_MS, Math.max(1, total * 4 / 5));
        float late = smooth(1F - left / (float) climb);
        float erosion = left > climb ? 0.92F * (total - left) / (total - climb)
                : Mth.lerp(1F - left / (float) climb, 0.92F, 1F);
        float beat = heartbeat == 0 ? 0F : smooth(1F - (now - heartbeat) / (float) HEARTBEAT_MS);
        float breath = 0.5F + 0.5F * (float) Math.sin(now * 0.004);
        int w = Math.round(Mth.lerp(late, 35, 56));
        int h = Math.round(Mth.lerp(late, 42, 68));
        int flagBottom = base - Math.round(late * 18F);
        int y = flagBottom - h;
        int x = cx - w / 2;

        if (beat > 0F) {
            vignette(g, (0.20F + late * 0.27F) * beat);
            rising(g, now - heartbeat, 48, 565F, 0.72F * beat, 70 + late * 38F);
        }
        halo(g, cx, y + h / 2, w + 17, h / 2 + 13, 0.33F + 0.12F * breath + 0.17F * late);
        long leftAge = leftBroken ? leftBreak == 0 ? 340 : now - leftBreak : -1;
        long rightAge = rightBroken ? rightBreak == 0 ? 340 : now - rightBreak : -1;
        if (leftAge < 340) {
            chain(g, cx, y + h / 2, -1, w, h, false, 0.9F, leftAge);
        }
        if (rightAge < 340) {
            chain(g, cx, y + h / 2, 1, w, h, false, 0.9F, rightAge);
        }

        float cold = 0.40F * erosion;
        if (erosion < 1F) {
            g.setColor(1F - cold, 1F - cold * 0.55F, 1F - cold * 0.12F, 1F);
            g.blitSprite(oldFlag, x, y, w, h);
            g.setColor(1F, 1F, 1F, 1F);
        }
        if (erosion >= 1F) {
            g.blitSprite(BLOOD_FLAG, x, y, w, h);
        } else if (erosion > 0F) {
            float edgeWeight = smooth(erosion * 13F) * smooth((1F - erosion) * 12F);
            for (int column = 0; column < VEINS.length; column++) {
                int x1 = x + column * w / VEINS.length;
                int x2 = x + (column + 1) * w / VEINS.length;
                float offset = VEINS[column] + 1.1F * (float) Math.sin(now * 0.0042 + column * 1.53);
                int seam = flagBottom - Math.clamp(Math.round(h * erosion + offset * edgeWeight), 0, h);
                if (seam >= flagBottom) {
                    continue;
                }
                g.enableScissor(x1, seam, x2, flagBottom);
                g.blitSprite(BLOOD_FLAG, x, y, w, h);
                g.disableScissor();
                if (column > 0 && column < VEINS.length - 1 && seam > y + 1 && seam < flagBottom - 2) {
                    float spark = 0.52F + 0.48F * (float) Math.sin(now * 0.007 + column * 1.91);
                    g.fill(x1, seam, x2, seam + (late > 0.55F ? 2 : 1), color(BLOOD, edgeWeight));
                    g.fill(x1, seam, x1 + 1, seam + 1, color(HOT, spark * edgeWeight));
                    float drip = ((now + column * 211L) % 1270) / 1270F;
                    if (drip < 0.32F && (column & 1) == 0) {
                        int dy = seam + 1 + Math.round(18F * drip * drip * 9F);
                        g.fill(x1, dy, x1 + 1, dy + 2, color(BLOOD, (1F - drip / 0.32F) * edgeWeight));
                    }
                }
            }
        }

        if (leftAge < 340) {
            chain(g, cx, y + h / 2, -1, w, h, true, 0.63F, leftAge);
        }
        if (rightAge < 340) {
            chain(g, cx, y + h / 2, 1, w, h, true, 0.63F, rightAge);
        }
        if (leftBreak != 0) {
            sparks(g, cx - w / 3, y + h * 2 / 3, now - leftBreak, 690, 16, -1, 1F);
        }
        if (rightBreak != 0) {
            sparks(g, cx + w / 3, y + h * 2 / 3, now - rightBreak, 690, 16, 1, 1F);
        }
        if (late > 0.05F) {
            rimCracks(g, x, y, w, h, now, late);
        }
        int seconds = Math.min(TIMES.length - 1, (int) ((left + 999) / 1000));
        ribbon(g, font, cx, flagBottom + 10, TIMES[seconds], timerWidth, left / (float) total, beat);
    }

    private static void halo(GuiGraphics g, int x, int y, int radiusX, int radiusY, float alpha) {
        for (int ring = 3; ring >= 1; ring--) {
            float spread = 0.45F + ring * 0.18F;
            int height = Math.round(radiusY * spread);
            for (int row = -height; row < height; row += 3) {
                float dy = row / (float) height;
                int span = Math.round(radiusX * spread * Mth.sqrt(1F - dy * dy));
                g.fill(x - span, y + row, x + span, y + row + 3,
                        color(SHADOW, alpha * (1F - Math.abs(dy)) * 0.36F));
            }
        }
    }

    private static void chain(GuiGraphics g, int x, int y, int direction, int w, int h,
            boolean front, float alpha, long age) {
        for (int i = -6; i <= 6; i++) {
            if (front && Math.abs(i) > 3) {
                continue;
            }
            float drop = smooth((age - Math.abs(i) * 11F) / 260F);
            int ink = color(IRON, alpha * (1F - drop));
            int edge = color(IRON_EDGE, alpha * (1F - drop));
            int px = x + i * (w + 16) / 12 + Math.round(i * drop * 2F);
            int py = y + direction * i * (h + 5) / 15 + Math.round(drop * (11 + Math.abs(i)));
            g.fill(px - 2, py - 2, px + 3, py - 1, edge);
            g.fill(px - 3, py - 1, px - 1, py + 2, ink);
            g.fill(px + 2, py - 1, px + 4, py + 2, ink);
            g.fill(px - 2, py + 2, px + 3, py + 3, ink);
            g.fill(px + (direction > 0 ? 2 : -3), py, px + (direction > 0 ? 6 : 1), py + 1, edge);
        }
    }

    private static void rimCracks(GuiGraphics g, int x, int y, int w, int h, long now, float late) {
        for (int i = 0; i < 10; i++) {
            int px = x - 3 + (i % 2) * (w + 5);
            int py = y + 4 + Math.round(h * PARTICLE_PHASE[i] * 0.84F);
            float flash = smooth(((float) Math.sin(now * 0.021 + i * 8.37) - 0.21F) / 0.79F) * late;
            g.fill(px, py, px + 2, py + 2, color(BLOOD, flash));
            g.fill(px + i % 2, py + 2, px + i % 2 + 1, py + 4, color(WHITE, flash * 0.9F));
        }
    }

    private static void ribbon(GuiGraphics g, Font font, int x, int y, String time, int width,
            float left, float beat) {
        float scale = 1.52F;
        int digits = Mth.ceil(width * scale / 2F);
        int span = 8 + Math.round(29F * smooth(left));
        for (int side = -1; side <= 1; side += 2) {
            int center = x + side * (digits + 7);
            for (int i = 0; i < span; i += 3) {
                int px = center + side * i;
                int length = 2 + (i % 2) + (i < 4 ? 2 : 0);
                float alpha = 1F - i / (float) span;
                g.fill(px, y + 7 - length / 2, px + 2, y + 7 + length / 2, color(BLOOD, alpha * 0.85F));
            }
        }
        int ink = color(0x2E0B13, 0.92F);
        g.fill(x - digits - 3, y + 2, x + digits + 4, y + 13, ink);
        g.fill(x - digits - 1, y, x + digits + 2, y + 15, ink);
        g.fill(x - digits + 1, y + 14, x + digits, y + 15, color(BLOOD, 0.55F));
        if (beat > 0F) {
            RoleTransitionBanner.centered(g, font, time, width, x, y + 1 - Math.round((1F - beat) * 5F),
                    scale + (1F - beat) * 1.4F, color(BLOOD, beat * 0.68F));
        }
        RoleTransitionBanner.centered(g, font, time, width, x, y + 1, scale, color(WHITE, 1F));
    }

    static void omen(GuiGraphics g, long age) {
        if (age >= 750) {
            return;
        }
        float pressure = Mth.sin(Mth.PI * age / 750F);
        vignette(g, 0.23F * pressure * (0.82F + 0.18F * Mth.sin(age * 0.047F)));
        rising(g, age, 10, 750F, pressure * 0.34F, 23F);
    }

    static void burst(GuiGraphics g, Font font, long age, String title, int titleWidth,
            String subtitle, int subtitleWidth, int top) {
        int cx = g.guiWidth() / 2;
        int middle = g.guiHeight() / 2;
        if (age < 420) {
            float t = age / 420F;
            float edge = 1F - smooth(t);
            int span = Math.round(cx * easeOut(t * 3.5F));
            int core = Math.max(1, Math.round(10F * edge));
            int y = middle + g.guiHeight() / 9;
            g.fillGradient(cx - span, y - core * 3, cx + span, y,
                    color(BLOOD, 0F), color(BLOOD, edge * 0.67F));
            g.fillGradient(cx - span, y, cx + span, y + core * 3,
                    color(BLOOD, edge * 0.67F), color(BLOOD, 0F));
            g.fill(cx - span, y - core / 2, cx + span, y + 1 + core / 2, color(WHITE, edge));
            vignette(g, 0.54F * edge);
            sparks(g, cx, y, age, 420, 36, 0, 1F);
        }
        if (age < 180) {
            return;
        }
        float alpha = smooth((age - 180) / 320F) * (1F - smooth((age - 2880) / 720F));
        int half = Math.min(g.guiWidth() / 2 - 8, Math.max(83, Math.max(titleWidth, subtitleWidth) + 18));
        if (half <= 8) {
            return;
        }
        int span = Math.max(1, Math.round(half * easeOut((age - 180F) / 320F)));
        int wave = cx - span + Math.round(span * 2F * ((age - 180) % 1320) / 1320F);
        int barBottom = top + BANNER_HEIGHT;
        for (int dx = -span; dx < span; dx += 3) {
            int px = cx + dx;
            int tip = Math.abs(dx) % 7;
            int tear = Math.max(0, (Math.abs(dx) - span + 16) / 3);
            int upper = top + tip / 2 + tear;
            int lower = barBottom - (tip + 2) % 4 - tear;
            g.fillGradient(px, upper, px + 3, lower, color(0x17070C, alpha * 0.96F), color(0x420B16, alpha * 0.91F));
            float flow = 0.29F + 0.58F * smooth(1F - Math.abs(px - wave) / 32F);
            g.fill(px, upper + 1, px + 3, upper + 2, color(BLOOD, flow * alpha));
            g.fill(px, lower - 2, px + 3, lower - 1, color(BLOOD, flow * alpha * 0.82F));
            g.fill(px, upper + 3, px + 3, upper + 4, color(HOT, flow * alpha * 0.38F));
            g.fill(px, lower - 4, px + 3, lower - 3, color(HOT, flow * alpha * 0.47F));
        }
        if (span > 49) {
            drawChainEnd(g, cx - span + 12, top + 18, -1, alpha);
            drawChainEnd(g, cx + span - 12, top + 18, 1, alpha);
        }
        g.enableScissor(cx - span, top, cx + span, barBottom);
        float titleScale = Math.min(1.62F, (span * 2F - 18F) / Math.max(1, titleWidth));
        float subtitleScale = Math.min(0.94F, (span * 2F - 12F) / Math.max(1, subtitleWidth));
        RoleTransitionBanner.centered(g, font, title, titleWidth, cx, top + 8, titleScale, color(0xFF5A67, alpha));
        g.enableScissor(wave - 13, top + 5, wave + 13, top + 26);
        RoleTransitionBanner.centered(g, font, title, titleWidth, cx, top + 8, titleScale, color(WHITE, alpha));
        g.disableScissor();
        RoleTransitionBanner.centered(g, font, subtitle, subtitleWidth, cx, top + 25, subtitleScale,
                color(0xE3BB9C, alpha * smooth((age - 330) / 330F)));
        g.disableScissor();
        rising(g, age, 25, 990F, alpha * 0.60F, 62F);
    }

    private static void drawChainEnd(GuiGraphics g, int x, int y, int direction, float alpha) {
        for (int link = 0; link < 3; link++) {
            int px = x + (link * 4) * direction;
            int py = y + link * 2;
            g.renderOutline(px - 2, py - 2, 5, 4, color(link == 2 ? 0x71323A : IRON_EDGE, alpha * 0.72F));
            g.fill(px - 1, py + 4, px + 1, py + 6 + link, color(BLOOD, alpha * 0.5F));
        }
    }

    static void lock(GuiGraphics g, ResourceLocation flag, long age) {
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() - 68 - 18 - 68;
        float fuse = smooth(age / 420F);
        float vanish = 1F - smooth((age - 1100) / 220F);
        float shine = (1F - smooth(Math.abs(age - 420F) / 415F)) * vanish;
        if (age < 420) {
            g.setColor(1F, 0.56F + 0.44F * fuse, 0.58F + 0.42F * fuse, 1F - fuse * 0.6F);
            g.blitSprite(BLOOD_FLAG, cx - 28, y, 56, 68);
            g.setColor(1F, 1F, 1F, 1F);
        }
        if (age >= 210) {
            g.setColor(1F, 1F, 1F, smooth((age - 210) / 210F) * vanish);
            g.blitSprite(flag, cx - 28, y, 56, 68);
            g.setColor(1F, 1F, 1F, 1F);
        }
        rimCracks(g, cx - 28, y, 56, 68, age, shine);
        sparks(g, cx, y + 34, age - 210, 1010, 26, 0, vanish);
    }

    private static void vignette(GuiGraphics g, float alpha) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.fillGradient(0, 0, w, h / 4, color(0x450714, alpha * 0.66F), color(SHADOW, 0F));
        g.fillGradient(0, h * 2 / 3, w, h, color(SHADOW, 0F), color(0x550813, alpha));
        for (int i = 0; i < 9; i++) {
            int left = i * w / 52;
            int right = (i + 1) * w / 52;
            int ink = color(0x490914, alpha * (1F - i / 9F) * 0.61F);
            g.fill(left, 0, right, h, ink);
            g.fill(w - right, 0, w - left, h, ink);
        }
    }

    private static void rising(GuiGraphics g, long age, int count, float duration, float alpha, float travel) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        for (int i = 0; i < count; i++) {
            float cycle = age / duration + PARTICLE_PHASE[i];
            float t = cycle - Mth.floor(cycle);
            int x = Math.round(w * PARTICLE_X[i] + 7F * Mth.sin(t * 5.1F + i));
            int y = h - Math.round(t * travel * (0.65F + PARTICLE_Y[i] * 0.55F));
            int size = i % 7 == 0 ? 2 : 1;
            float opacity = Mth.sin(Mth.PI * t) * alpha;
            g.fill(x, y, x + size, y + size + (i % 4 == 0 ? 1 : 0), color(i % 5 == 0 ? HOT : BLOOD, opacity));
        }
    }

    private static void sparks(GuiGraphics g, int x, int y, long age, int duration, int count,
            int direction, float alpha) {
        if (age < 0 || age >= duration) {
            return;
        }
        float t = age / (float) duration;
        float flight = easeOut(t) * (direction == 0 ? 100F : 45F);
        for (int i = 0; i < count; i++) {
            float dx = PARTICLE_X[i] * 2F - 1F;
            float dy = PARTICLE_Y[i] * 2F - 1F;
            int px = x + Math.round((dx + direction * 0.43F) * flight);
            int py = y + Math.round(dy * flight * 0.65F + 18F * t * t);
            int size = i % 5 == 0 ? 2 : 1;
            int tint = i % 4 == 0 ? WHITE : i % 3 == 0 ? HOT : BLOOD;
            g.fill(px, py, px + size + (i % 7 == 0 ? 2 : 0), py + size, color(tint, (1F - t) * alpha));
        }
    }
}
