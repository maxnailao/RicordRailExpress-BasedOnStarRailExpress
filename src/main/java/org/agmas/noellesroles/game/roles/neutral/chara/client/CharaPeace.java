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

    static void smile(GuiGraphics g) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        for (int dx : new int[]{-19, 19}) {
            g.fill(x + dx - 5, y - 26, x + dx + 5, y - 9, 0x66880000);
            g.fill(x + dx - 2, y - 23, x + dx + 2, y - 11, 0xFFFF061B);
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(3, 3, 1);
        g.drawCenteredString(Minecraft.getInstance().font, "=)", 0, 0, 0xFFFF081D);
        g.pose().popPose();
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
            if (t < 4400) g.drawCenteredString(mc.font, "=)", w / 2, h / 2 + 36, 0xFFBF2130);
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
            g.drawCenteredString(mc.font, mc.player.getScoreboardName(), w / 2, h / 2 + 47, -1);
            cross(g, w / 2 - 60, h / 2 + 41, 120, 20);
        }
        if (t > 1850) smile(g);
        return true;
    }
}
