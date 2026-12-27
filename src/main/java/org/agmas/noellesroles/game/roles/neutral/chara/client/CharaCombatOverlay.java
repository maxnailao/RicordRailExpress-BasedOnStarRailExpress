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
        scene = next;
        started = Util.getMillis();
    }

    static void render(GuiGraphics g, Font font) {
        if (scene == null) return;
        float t = (Util.getMillis() - started) / (scene == Scene.PEACE ? 3400F : 1450F);
        if (t >= 1) {
            scene = null;
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2, y = h / 2;
        int fade = (int) (255 * Math.min(1, (1 - t) * 4));
        int red = fade << 24 | 0xFF122B;
        g.fill(0, 0, w, h, (fade / 3) << 24);
        if (scene == Scene.SLASH || scene == Scene.FALL) {
            for (int i = 0; i < w * Math.min(1, t * 5); i += 2) {
                double u = (double) i / w;
                int cy = (int) (y + h * (.28 - .56 * u - .15 * Math.sin(Math.PI * u)));
                int radius = (int) (12 * Math.sin(Math.PI * u) * Math.max(0, 1 - t * 1.5));
                if (radius < 1) continue;
                g.fill(i, cy - radius, i + 2, cy + radius, red);
                g.fill(i, cy - radius / 3, i + 2, cy + radius / 3 + 1, fade << 24 | 0xFFDDC5);
            }
        }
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
}
