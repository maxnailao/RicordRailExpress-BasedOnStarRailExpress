package org.agmas.noellesroles.client.transition;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaFont;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaGenocideHud;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite;
import net.minecraft.util.FastColor;
import org.agmas.noellesroles.Noellesroles;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static org.agmas.noellesroles.client.transition.LooseEndCinematicClient.*;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.color;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.easeOut;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.smooth;

final class LooseEndCinematicHud {
    private static final ResourceLocation CHARA_FLAG = Noellesroles.id("hud/mood_chara");
    static final int BANNER_HEIGHT = 39;
    private static final int BANNER_START_MS = 160;
    private static final int IMPACT_MS = 75;
    private static final int FINAL_CLIMB_MS = 3000;
    private static final int VARIANT_REVEAL_MS = 210;
    private static final int LOCK_RELEASE_MS = 1050;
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
        int climb = countdownClimbMs(total);
        float climbProgress = 1F - left / (float) climb;
        float late = smooth(climbProgress);
        float erosion = left > climb ? 0.92F * (total - left) / (total - climb)
                : Mth.lerp(1F - left / (float) climb, 0.92F, 1F);
        float beat = heartbeat == 0 ? 0F : smooth(1F - (now - heartbeat) / (float) HEARTBEAT_MS);
        float breath = 0.5F + 0.5F * (float) Math.sin(now * 0.004);
        int w = Math.round(Mth.lerp(late, 35, 56));
        int h = Math.round(Mth.lerp(late, 42, 68));
        int flagBottom = base - Math.round(late * 18F);
        int y = flagBottom - h;
        int x = cx - w / 2;

        if (climbProgress > 0.01F) {
            float fire = 0.22F * late;
            int height = g.guiHeight();
            g.fillGradient(0, height * 2 / 3, g.guiWidth(), height, color(SHADOW, 0F),
                    color(0x550813, fire * (0.86F + 0.14F * breath)));
            rising(g, now, 0, 28, 1850, 0.52F * late, 49 + late * 36F);
        }
        if (beat > 0F) {
            vignette(g, (0.09F + late * 0.25F) * beat);
            rising(g, now - heartbeat, 28, PARTICLE_X.length, 465, 0.75F * late * beat, 78 + late * 48F);
        }
        halo(g, cx, y + h / 2, w + 17, h / 2 + 13, 0.33F + 0.12F * breath + 0.17F * late);
        float breach = left <= FINAL_CLIMB_MS ? smooth(1F - left / (float) FINAL_CLIMB_MS) : 0F;
        if (left <= FINAL_CLIMB_MS) {
            portalShadow(g, cx, y + h / 2, h, now, breach);
        }
        long leftAge = leftBroken ? leftBreak == 0 ? 340 : now - leftBreak : -1;
        long rightAge = rightBroken ? rightBreak == 0 ? 340 : now - rightBreak : -1;
        if (leftAge < 340) {
            chain(g, cx, y + h / 2, -1, w, h, false, 0.9F, leftAge);
        }
        if (rightAge < 340) {
            chain(g, cx, y + h / 2, 1, w, h, false, 0.9F, rightAge);
        }

        float shakeX = 1.1F * breach * (float) Math.sin(now * 0.055);
        float shakeY = 1.0F * breach * (float) Math.cos(now * 0.071);
        var pose = g.pose();
        int clipX = Math.round(shakeX);
        int clipY = Math.round(shakeY);
        pose.translate(shakeX, shakeY, 0F);
        try {
            if (left <= 18000 && glitch(now)) {
                g.blitSprite(CHARA_FLAG, x, y, w, h);
                rimCracks(g, x, y, w, h, now, 1F);
                pixelBlade(g, cx, y + h / 2, w / 2, -.8F, 2, .78F);
            } else countdownFlag(g, oldFlag, x, y, w, h, now, erosion, late, clipX, clipY);
        } finally {
            pose.translate(-shakeX, -shakeY, 0F);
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
            rimCracks(g, x + clipX, y + clipY, w, h, now, late);
        }
        int seconds = Math.min(TIMES.length - 1, (int) ((left + 999) / 1000));
        ribbon(g, font, cx, flagBottom + 10, TIMES[seconds], timerWidth, left / (float) total, beat, now);
    }

    private static void countdownFlag(GuiGraphics g, ResourceLocation oldFlag, int x, int y, int w, int h,
            long now, float erosion, float late, int clipX, int clipY) {
        int flagBottom = y + h;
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
                g.enableScissor(x1 + clipX, seam + clipY, x2 + clipX, flagBottom + clipY);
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
    }

    private static void portalShadow(GuiGraphics g, int x, int y, int height, long now, float opening) {
        int reach = height / 2 + 7 + Math.round(15F * opening);
        float pulse = 0.76F + 0.24F * (float) Math.sin(now * 0.017);
        for (int row = -reach; row < reach; row += 3) {
            int index = (row + reach) / 3;
            int center = x + VEINS[index % VEINS.length];
            int py = y + row;
            float taper = 1F - Math.abs(row) / (float) reach;
            int span = 1 + Math.round((4F + 16F * taper) * opening);
            int rim = 2 + index % 3;
            g.fill(center - span - rim, py, center + span + rim + 1, py + 3,
                    color(0x110409, (0.38F + 0.54F * opening) * (0.7F + 0.3F * taper)));
            int core = Math.round(span * 0.49F * opening);
            if (core > 0) {
                g.fill(center - span, py, center + span + 1, py + 3, color(0x690B19, pulse * opening * 0.82F));
                g.fill(center - core, py, center + core + 1, py + 3, color(BLOOD, pulse * opening * 0.79F));
                if ((index & 3) != 1) {
                    g.fill(center, py, center + 1 + index % 2, py + 2, color(WHITE, pulse * opening * 0.85F));
                }
            }
        }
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
            float left, float beat, long now) {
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
        if (glitch(now)) {
            CharaFont.overwrite(g, time, time, .5F, now, x, y + 1, scale, -1, true);
            return;
        }
        if (beat > 0F) {
            RoleTransitionBanner.centered(g, font, time, width, x, y + 1 - Math.round((1F - beat) * 5F),
                    scale + (1F - beat) * 1.4F, color(BLOOD, beat * 0.68F));
        }
        RoleTransitionBanner.centered(g, font, time, width, x, y + 1, scale, color(WHITE, 1F));
    }

    static void hijack(GuiGraphics g, Font font, long age, String title, int tw, String sub, int sw,
            boolean preview, boolean local) {
        int cx = g.guiWidth() / 2, top = 40;
        int fy = Math.max(top + 44, g.guiHeight() - 154);
        boolean enabled = CharaClientConfig.enabled();
        if (age < 420 && enabled) {
            burst(g, font, age, title, tw, sub, sw, top);
            if (local) g.blitSprite(BLOOD_FLAG, cx - 28, fy, 56, 68);
            return;
        }
        long elapsed = Math.max(0, age - 420);
        float progress = enabled ? smooth(elapsed / 540F) : 1F;
        float fade = preview && age > 2050 ? 1F - smooth((age - 2050) / 450F) : 1F;
        if (fade < .03F) return;
        int half = Math.min(cx - 4, 140);
        int boxMaxW = Math.max(40, half * 2 - 16);
        int offset = enabled ? Math.round((CharaClientConfig.full() ? 6 : 2)
                * (1F - smooth(elapsed / 300F))) : 0;
        String target = Component.translatable("hud.noellesroles.chara.genocide.title").getString();
        String identity = CharaGenocideHud.subtitle(preview);
        int subRgb = CharaGenocideHud.subtitleColor(preview) & 0xFFFFFF;
        for (int side = -1; side <= 1; side += 2) {
            int x = cx - side * offset;
            int y = top + side * offset / 2;
            int edge = side < 0 ? y : y + 20;
            g.enableScissor(0, edge, g.guiWidth(), side < 0 ? y + 20 : y + 39);
            try {
                g.fill(x - half, y, x + half, y + 39, color(0xff243d, fade));
                g.fill(x - half + 2, y + 2, x + half - 2, y + 37, color(0x080406, 0.98F * fade));
                CharaFont.overwrite(g, title, target, progress, elapsed, x, y + 5, 1.45F,
                        color(0xFFFFFF, fade), false, boxMaxW);
                CharaFont.overwrite(g, sub, identity, progress, elapsed, x, y + 25, 1F,
                        color(subRgb, fade), false, boxMaxW);
            } finally {
                g.disableScissor();
            }
            if (local && enabled && elapsed < 760) {
                float flagFade = 1F - smooth((elapsed - 460) / 300F);
                int width = Math.max(2, Math.round(56 * Math.abs(1 - 2 * smooth(elapsed / 320F))));
                int flagY = fy + side * offset;
                int start = side < 0 ? flagY : flagY + 34;
                g.enableScissor(0, start, g.guiWidth(), start + 34);
                try {
                    g.setColor(1F, 1F, 1F, flagFade);
                    g.blitSprite(elapsed < 160 ? BLOOD_FLAG : CHARA_FLAG, x - width / 2, flagY, width, 68);
                    g.setColor(1F, 1F, 1F, 1F);
                } finally {
                    g.disableScissor();
                }
            }
        }
        if (local && enabled) {
            sparks(g, cx, fy + 34, elapsed, 620, 26, 0, 1F);
            pixelBlade(g, cx, fy + 34, 48, -.85F, 5, 1 - progress);
        }
        if (enabled && elapsed < 330)
            pixelBlade(g, cx, top + 19, half, -.17F, 6, 1 - smooth(elapsed / 330F));
    }

    private static final int ICE = 0x94EAF4;
    private static final int FROST = 0xEBFCFF;

    static void rewind(GuiGraphics g, Font font, long age, String subtitle, int from, int to) {
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int width = Math.min(260, g.guiWidth() - 48);
        float fade = 1 - smooth((age - 1620) / (float) (REWIND_MS - 1620));
        if (fade < .025F) return;
        String title = Component.translatable("hud.noellesroles.chara.genocide_rewind").getString();
        if (!CharaClientConfig.enabled()) {
            rewindText(g, font, title, cx, cy - 15, 1.75F, color(FROST, fade), width);
            rewindText(g, font, subtitle, cx, cy + 9, 1F, color(0xE2EAEE, fade), width);
            return;
        }

        boolean full = CharaClientConfig.full();
        // 大厅预览没有黑幕，压暗背景以保持细字对比度。
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), -1, color(0x02070B, .84F * smooth(age / 300F) * fade));
        g.flush();
        if (age < 800) rewindEdges(g, age, full);
        org.agmas.noellesroles.game.roles.neutral.chara.client.CharaAfterlife.rewind(g, age, fade);
        if (age < 380) {
            if (full) rewindTear(g, cx, cy, age);
            return;
        }

        boolean clock = from >= 0 && to >= 0 && from != to;
        int y = cy + (clock ? 0 : 7);
        float alpha = smooth((age - 380) / 130F) * fade;
        int half = Math.round(width * .5F * easeOut((age - 380) / 345F) * fade);
        if (half > 1) {
            rewindRule(g, cx, y - 45, half, alpha);
            rewindRule(g, cx, cy + (clock ? 45 : 38), half, alpha);
        }
        if (alpha < .025F) return;
        float progress = smooth((age - 485) / 335F);
        int heading = color(FastColor.ARGB32.lerp(progress, BLOOD, ICE), alpha);
        int main = color(FastColor.ARGB32.lerp(progress, full ? BLOOD : ICE, FROST), alpha);
        if (full && progress > 0 && progress < 1) {
            CharaFont.overwrite(g, "[ TIMELINE REJECTED ]", "<< TIME REWIND >>", progress, age,
                    cx, y - 34, .82F, heading, false, width);
            CharaFont.overwrite(g, "LOAD FAILED", title, progress, age, cx, y - 17, 1.75F, main, false, width);
        } else {
            boolean rejected = full && progress == 0;
            rewindText(g, font, rejected ? "[ TIMELINE REJECTED ]" : "<< TIME REWIND >>",
                    cx, y - 34, .82F, full ? heading : color(ICE, alpha), width);
            rewindText(g, font, rejected ? "LOAD FAILED" : title, cx, y - 17, 1.75F, main, width);
        }
        if (full && age >= 760 && age < 990) {
            float t = (age - 760) / 230F;
            int scan = y - 19 + Math.round(t * 21);
            float light = .34F * Mth.sin(t * Mth.PI);
            int span = Math.round(half * .62F);
            g.fillGradient(cx - span, scan - 4, cx + span, scan, color(FROST, 0), color(FROST, light));
            g.fill(cx - span, scan, cx + span, scan + 1, color(FROST, light * 1.5F));
        }
        if (clock) {
            int seconds = from + Math.round((to - from) * easeOut((age - 545) / 970F));
            rewindClock(g, font, cx, y + 7, seconds, color(ICE, alpha));
        }
        float subAlpha = smooth((age - 570) / 250F) * fade;
        if (subAlpha >= .025F)
            rewindText(g, font, subtitle, cx, y + (clock ? 26 : 10), 1F, color(0xE2EAEE, subAlpha), width);
    }

    private static void rewindEdges(GuiGraphics g, long age, boolean full) {
        int w = g.guiWidth(), h = g.guiHeight();
        int tint = FastColor.ARGB32.lerp(smooth(age / 380F), full ? 0x8D0E22 : 0x224455, 0x44899C);
        float alpha = .32F * smooth(age / 80F) * (1 - smooth((age - 285) / 515F));
        int edge = color(tint, alpha), clear = color(tint, 0);
        g.fillGradient(0, 0, w, h / 4, edge, clear);
        g.fillGradient(0, h * 3 / 4, w, h, clear, edge);
        for (int i = 0; i < 16; i++) {
            int x = w * i / 96, end = w * (i + 1) / 96;
            int ink = color(tint, alpha * .65F * (1 - smooth(i / 16F)));
            g.fill(x, 0, end, h, ink);
            g.fill(w - end, 0, w - x, h, ink);
        }
    }

    private static void rewindTear(GuiGraphics g, int cx, int cy, long age) {
        float t = age / 380F, spread = easeOut(t * 1.6F);
        float fade = 1 - smooth((t - .5F) * 2);
        int half = Math.round(cx * .84F * spread);
        int tint = FastColor.ARGB32.lerp(smooth(t * 1.6F), 0xED1230, FROST);
        g.fill(cx - half, cy, cx + half, cy + (t < .44F ? 2 : 1), color(tint, .95F * fade));
        for (int i = 0; i < 8; i++) {
            int sign = (i & 1) == 0 ? -1 : 1;
            int x = cx + sign * Math.round((19 + i / 2 * 11) * spread);
            int y = cy + Math.round(((i * 13 % 31) - 15) * spread + t * t * 6);
            g.fill(x, y, x + 2, y + 2, color((i + i / 2) % 2 == 0 ? 0xBF1634 : ICE, fade));
        }
        int jitter = (int) (age / 32 % 3) - 1;
        g.setColor(1F, 1F, 1F, fade);
        try {
            CharaSprite.HEART_BREAK.draw(g, 0, cx + jitter, cy, 1.15F + .16F * fade);
        } finally {
            g.setColor(1F, 1F, 1F, 1F);
        }
    }

    private static void rewindRule(GuiGraphics g, int cx, int y, int half, float alpha) {
        g.fill(cx - half, y, cx + half, y + 1, color(ICE, alpha * .64F));
        for (int side = -1; side <= 1; side += 2) {
            int x = cx + side * half;
            g.fill(x - 1, y - 1, x + 1, y + 1, color(FROST, alpha));
            g.fill(x, y - 2, x + 1, y + 2, color(ICE, alpha * .68F));
        }
    }

    private static void rewindClock(GuiGraphics g, Font font, int cx, int y, int seconds, int ink) {
        int minutes = seconds / 60, rest = seconds % 60;
        String digits = (minutes < 10 ? "0" : "") + minutes + ":" + (rest < 10 ? "0" : "") + rest;
        int left = cx - Math.round(font.width(CharaFont.text(digits)) * .475F) - 6;
        for (int i = 0; i < 4; i++) {
            g.fill(left + i, y + 4 - i, left + i + 1, y + 5 + i, ink);
            g.fill(left + i + 5, y + 4 - i, left + i + 6, y + 5 + i, ink);
        }
        rewindText(g, font, digits, cx + 7, y, .95F, ink, g.guiWidth() - 48);
    }

    private static void rewindText(GuiGraphics g, Font font, String raw, int cx, int y,
                                   float scale, int ink, int maxWidth) {
        var text = CharaFont.text(raw);
        int width = font.width(text);
        scale = Math.min(scale, maxWidth / (float) Math.max(1, width));
        g.pose().pushPose();
        try {
            g.pose().translate(cx, y, 0);
            g.pose().scale(scale, scale, 1F);
            g.drawString(font, text, -width / 2 + 1, 1, (ink & 0xFF000000) | 0x050E19, false);
            g.drawString(font, text, -width / 2, 0, ink, false);
        } finally {
            g.pose().popPose();
        }
    }

    static void omen(GuiGraphics g, long age) {
        if (age >= 750) {
            return;
        }
        float pressure = Mth.sin(Mth.PI * age / 750F);
        vignette(g, 0.23F * pressure * (0.82F + 0.18F * Mth.sin(age * 0.047F)));
        rising(g, age, 0, 10, 750, pressure * 0.34F, 23F);
    }

    static void burst(GuiGraphics g, Font font, long age, String title, int titleWidth,
            String subtitle, int subtitleWidth, int top) {
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() / 2 + g.guiHeight() / 9;
        if (age < IMPACT_MS) {
            float t = age / (float) IMPACT_MS;
            float dark = (0.88F + 0.12F * smooth(t * 8F)) * (1F - smooth((t - 0.27F) / 0.73F));
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), color(0x0A0205, 0.78F * dark));
            int span = Math.round(cx * (0.61F + 0.34F * easeOut(t)));
            pixelBlade(g, cx, y, span, -0.0625F * (1F - t), 8 - Math.round(3F * t), 1F - 0.24F * t);
            return;
        }
        if (age < 420) {
            float t = age / 420F;
            float edge = 1F - smooth(t);
            int span = Math.round(cx * easeOut(t * 3.5F));
            int core = Math.max(1, Math.round(10F * edge));
            g.fillGradient(cx - span, y - core * 3, cx + span, y,
                    color(BLOOD, 0F), color(BLOOD, edge * 0.67F));
            g.fillGradient(cx - span, y, cx + span, y + core * 3,
                    color(BLOOD, edge * 0.67F), color(BLOOD, 0F));
            g.fill(cx - span, y - core / 2, cx + span, y + 1 + core / 2, color(WHITE, edge));
            vignette(g, 0.54F * edge);
            sparks(g, cx, y, age - IMPACT_MS, 420 - IMPACT_MS, 36, 0, 1F);
        }
        if (age < BANNER_START_MS) {
            return;
        }
        long bannerAge = age - BANNER_START_MS;
        float alpha = smooth(bannerAge / 320F) * (1F - smooth((age - 2880) / 720F));
        int half = Math.min(g.guiWidth() / 2 - 8, Math.max(83, Math.max(titleWidth, subtitleWidth) + 18));
        if (half <= 8) {
            return;
        }
        int span = Math.max(1, Math.round(half * easeOut(bannerAge / 320F)));
        int wave = cx - span + Math.round(span * 2F * (bannerAge % 1320) / 1320F);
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
        rising(g, age, 0, 25, 990, alpha * 0.60F, 62F);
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
        int center = g.guiHeight() - 68 - 18 - 34;
        float fuse = smooth(age / 420F);
        float release = smooth((age - LOCK_RELEASE_MS) / (float) (LOCAL_LOCK_MS - LOCK_RELEASE_MS));
        float vanish = 1F - release;
        int w = 56 - Math.round(8F * release);
        int h = 68 - Math.round(10F * release);
        int y = center - h / 2 - Math.round(9F * release);
        int x = cx - w / 2;
        float shine = (1F - smooth(Math.abs(age - 420F) / 415F)) * vanish;
        if (age >= VARIANT_REVEAL_MS && age < VARIANT_REVEAL_MS + 430) {
            float cut = (age - VARIANT_REVEAL_MS) / 430F;
            int span = 29 + Math.round(25F * easeOut(cut));
            float alpha = (1F - smooth(cut)) * 0.83F;
            pixelBlade(g, cx, center, span, 0.94F, 5, alpha);
            pixelBlade(g, cx, center, span, -1.05F, 5, alpha);
        }
        if (age < 420) {
            g.setColor(1F, 0.56F + 0.44F * fuse, 0.58F + 0.42F * fuse, 1F - fuse * 0.6F);
            g.blitSprite(BLOOD_FLAG, x, y, w, h);
            g.setColor(1F, 1F, 1F, 1F);
        }
        if (age >= VARIANT_REVEAL_MS) {
            g.setColor(1F, 1F, 1F, (0.32F + 0.68F * smooth((age - VARIANT_REVEAL_MS) / 140F)) * vanish);
            g.blitSprite(flag, x, y, w, h);
            g.setColor(1F, 1F, 1F, 1F);
        }
        rimCracks(g, x, y, w, h, age, shine);
        sparks(g, cx, center, age - VARIANT_REVEAL_MS, 840, 26, 0, vanish);
        sparks(g, cx, center, age - LOCK_RELEASE_MS, LOCAL_LOCK_MS - LOCK_RELEASE_MS, 10, 0, 0.79F, 34F);
    }

    private static void pixelBlade(GuiGraphics g, int x, int y, int span, float slope, int width, float alpha) {
        for (int dx = -span; dx < span; dx += 3) {
            int end = x + Math.min(dx + 3, span);
            int px = x + dx;
            int py = y + Math.round(dx * slope);
            float taper = 1F - Math.abs(dx) / (float) span;
            int edge = 1 + Math.round(width * taper);
            int center = 1 + Math.round(edge * 0.47F);
            g.fill(px, py - edge, end, py + edge + 1, color(0x810B22, alpha * 0.83F));
            g.fill(px, py - center, end, py + center + 1, color(BLOOD, alpha));
            if (edge > 1) {
                int core = Math.round(edge * 0.19F);
                g.fill(px, py - core, end, py + core + 1, color(WHITE, alpha));
            }
        }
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

    private static void rising(GuiGraphics g, long age, int first, int end, int duration, float alpha, float travel) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        float phase = age % duration / (float) duration;
        for (int i = first; i < end; i++) {
            float cycle = phase + PARTICLE_PHASE[i];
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
        sparks(g, x, y, age, duration, count, direction, alpha, direction == 0 ? 100F : 45F);
    }

    private static void sparks(GuiGraphics g, int x, int y, long age, int duration, int count,
            int direction, float alpha, float reach) {
        if (age < 0 || age >= duration) {
            return;
        }
        float t = age / (float) duration;
        float flight = easeOut(t) * reach;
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
