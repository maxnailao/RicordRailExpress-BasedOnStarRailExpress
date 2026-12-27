package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;

final class CharaCombatOverlay {
    private static final String[] HEART = {
            ".###...###.", "#####.#####", "###########", "###########", ".#########.",
            "..#######..", "...#####...", "....###....", ".....#....."
    };
    private static Scene scene;
    private static long started;

    static void start(Scene next) {
        if (scene == Scene.ERASE && next != null && Util.getMillis() - started < 5000) return;
        scene = next;
        started = Util.getMillis();
    }

    static void render(GuiGraphics g, Font font) {
        if (scene == null) return;
        float t = (Util.getMillis() - started) / (scene == Scene.ERASE ? 5000F : scene == Scene.PEACE ? 3400F : 1500F);
        if (t >= 1) {
            start(null);
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2, y = h / 2;
        if (!CharaClientConfig.full()) {
            if (scene == Scene.MISS || scene == Scene.LOAD || scene == Scene.ERASE)
                g.drawCenteredString(font, scene.name(), x, y + 34, 0xFFFF2233);
            else if (scene == Scene.FALL || scene == Scene.REFUSE || scene == Scene.PEACE)
                g.drawCenteredString(font, CharaClientArchive.text(scene.name().toLowerCase(java.util.Locale.ROOT)), x, y + 34, 0xFFFF4455);
            return;
        }
        if (scene == Scene.ERASE || scene == Scene.LOAD || scene == Scene.MISS) {
            meta(g, font, t, w, h);
            return;
        }
        int fade = (int) (255 * Math.min(1, (1 - t) * 4));
        int red = fade << 24 | 0xFF122B;
        g.fill(0, 0, w, h, (fade / 3) << 24);
        if (scene == Scene.CUT || scene == Scene.SLASH || scene == Scene.FALL) {
            for (int i = 0; i < w * Math.min(1, t * 5); i += 2) {
                double u = (double) i / w;
                int cy = (int) (y + h * (.28 - .56 * u - .15 * Math.sin(Math.PI * u)));
                int radius = (int) (12 * Math.sin(Math.PI * u) * Math.max(0, 1 - t * 1.5));
                if (radius < 1) continue;
                g.fill(i, cy - radius, i + 2, cy + radius, red);
                g.fill(i, cy - radius / 3, i + 2, cy + radius / 3 + 1, fade << 24 | 0xFFDDC5);
            }
        }
        if (scene == Scene.CUT) return;
        boolean peace = scene == Scene.PEACE;
        int color = peace ? fade << 24 | 0xFFDD45 : red;
        double split = peace ? 0 : scene == Scene.REFUSE ? Math.max(0, Math.sin(t * 4.6)) * 9
                : Math.max(0, t - .18) * 38;
        for (int j = 0; j < HEART.length; j++) {
            for (int i = 0; i < 11; i++) {
                if (HEART[j].charAt(i) != '#') continue;
                int direction = i < 5 + j % 2 ? -1 : 1;
                boolean shards = !peace && scene != Scene.REFUSE && t > .32;
                int px = x + (i - 5) * 3 + (int) (direction * split * (shards ? 1 + i % 3 : 1));
                int py = y + (j - 4) * 3 + (shards ? (int) ((j % 5 - 2) * split + t * t * 34) : 0);
                g.fill(px - 1, py - 1, px + 2, py + 2, color);
            }
        }
        if (scene == Scene.SLASH) {
            g.pose().pushPose();
            g.pose().translate(x, y - 38, 0);
            g.pose().scale(2, 2, 1);
            for (int i = 0; i < 9; i++)
                g.drawString(font, "9", i * 6 - 27, (int) (3 * Math.sin(23 * t - i)), color, true);
            g.pose().popPose();
        } else {
            String key = peace ? "peace" : scene == Scene.REFUSE ? "refuse" : "fall";
            g.drawCenteredString(font, Component.translatable("message.noellesroles.chara." + key), x, y + 26, color);
        }
    }

    static float shake() {
        if (scene != Scene.ERASE) return 0;
        return .85F * Math.max(0, 1 - (Util.getMillis() - started) / 1100F);
    }

    private static void meta(GuiGraphics g, Font font, float t, int w, int h) {
        if (scene == Scene.ERASE) {
            g.fill(0, 0, w, h, 0xEE090000);
            for (int row = 0; row < h / 11 + 1; row++) {
                int offset = (int) (t * (540 + row % 5 * 80)) % 58;
                for (int x = -offset; x < w * Math.min(1, t * 3) - row % 4 * 8; x += 58) {
                    g.drawString(font, "999999999", x, row * 11,
                            (row + x) % 3 == 0 ? 0xFFAB0019 : 0xFFFF1A25, false);
                }
            }
            CharaEffects.slash(g, Math.min(.98F, t * 1.7F));
        } else if (scene == Scene.LOAD) {
            for (int y = 0; y < h; y += 4) {
                int band = (y + (int) (t * 420)) % 47;
                g.fill(0, y, w, y + 2, band < 7 ? 0x809A0017 : 0x66000000);
                int edge = 3 + band % 5;
                g.fill(0, y, edge, y + 4, 0xFFDF001A);
                g.fill(w - edge, y, w, y + 4, 0xFFDF001A);
            }
            g.fill(0, 0, w, 4, 0xFFDF001A);
            g.fill(0, h - 4, w, h, 0xFFDF001A);
            g.drawCenteredString(font, "<< LOAD", w / 2 + (int) (3 * Math.sin(96 * t)), h / 2, 0xFFFF3333);
        } else {
            int x = w / 2, y = h / 2 - 20;
            for (int i = 12; i > 0; i -= 2)
                g.fill(x - i, y - i / 2, x + i, y + i / 2, 0x4400CDFF);
            g.fill(x - 2, y - 4, x + 2, y + 4, -1);
            g.pose().pushPose();
            g.pose().translate(x, y + 10 - t * 6, 0);
            g.pose().scale(2, 2, 1);
            g.drawCenteredString(font, "MISS", 0, 0, 0xFF55DEFF);
            g.pose().popPose();
        }
    }
}
