package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

public final class CharaPeace {
    private long start;
    private boolean turned;

    public boolean scarred() { return turned; }

    public static void cross(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 0; i < w; i += 2) {
            int dy = i * h / w;
            int edge = i % 7 == 0 ? 3 : 2;
            g.fill(x + i, y + dy - edge, x + i + 2, y + dy + 1, 0xFFB00014);
            g.fill(x + i, y + h - dy - 1, x + i + 2, y + h - dy + edge, 0xFFE00019);
        }
    }

    public boolean render(GuiGraphics g, boolean preview) {
        if (!CharaClientConfig.enabled()) return false;
        if (start == 0) start = Util.getMillis();
        long t = Util.getMillis() - start;
        var mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        if (t < 1550) {
            if (!preview) g.drawCenteredString(mc.font, CharaClientArchive.text("peace"), w / 2, h / 2 + 36, 0xFFFFDC55);
            return true;
        }
        if (!CharaClientConfig.full()) {
            turned = true;
            if (t < 4400) cross(g, w / 2 - 62, h / 2 - 30, 124, 60);
            return t < 4400;
        }
        if (!turned) {
            turned = true;
            if (preview) CharaCombatOverlay.start(null);
            else mc.getSoundManager().stop(CharaSounds.CHARA_PACIFIST_WIN.getLocation(), SoundSource.MUSIC);
            CharaClientArchive.sound(CharaSounds.FEAR_STING);
        }
        if (t >= 4400) return false;
        g.fill(0, 0, w, h, t < 1950 && t / 85 % 2 == 0 ? 0xF5000000 : 0x98080000);
        if (preview) {
            g.drawCenteredString(mc.font, CharaFont.text(mc.player.getScoreboardName()), w / 2, h / 2 + 47, -1);
            cross(g, w / 2 - 60, h / 2 + 41, 120, 20);
        }
        cross(g, w / 4, h / 5, w / 2, h * 3 / 5);
        if (t > 1850 && t < 2430) CharaSprite.CHARA_WEIRD.draw(g, 0, w / 2, h / 2, Math.min(7, h / 34));
        return true;
    }
}
