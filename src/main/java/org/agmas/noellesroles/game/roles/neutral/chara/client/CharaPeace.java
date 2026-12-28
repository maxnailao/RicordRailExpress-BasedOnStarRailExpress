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
        if (t < 1500) {
            float a = Math.min(1, t / 1100F);
            int gold = (int) (60 * a) << 24 | 0xFFCD46;
            g.fillGradient(0, 0, w, h / 2, 0x00FFCD46, gold);
            g.fillGradient(0, h / 2, w, h, gold, 0x00FFCD46);
            if (a > .02F) g.drawCenteredString(mc.font, CharaClientArchive.text("peace"), w / 2, h / 2 + 36,
                    (int) (255 * a) << 24 | 0xFFDC55);
            return true;
        }
        if (!turned) {
            turned = true;
            mc.getSoundManager().stop(CharaSounds.CHARA_PACIFIST_WIN.getLocation(), SoundSource.MUSIC);
            if (CharaClientConfig.full()) CharaClientArchive.sound(CharaSounds.FEAR_STING);
        }
        if (t >= 4400) return false;
        float fade = Math.min(1, (4400 - t) / 300F);
        if (t < 1620) {
            g.fill(0, 0, w, h, t / 40 % 2 == 0 ? 0xEF260003 : 0xFA000000);
            return true;
        }
        g.fill(0, 0, w, h, (int) (177 * fade) << 24 | 0x080002);
        g.pose().pushPose();
        if (t < 2280 && CharaClientConfig.full() && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake)
            g.pose().translate(Math.sin(t * .16) * 1.6, Math.cos(t * .17), 0);
        if (fade > .02F) g.drawCenteredString(mc.font, CharaFont.text(mc.player.getScoreboardName()), w / 2, h / 2 - 4,
                (int) (255 * fade) << 24 | 0xFFFFFF);
        for (int side = 0; side < 2; side++) {
            int end = (int) (w * Math.clamp((t - 1620 - side * 360) / 300F, 0, 1));
            for (int i = 0; i < end; i += 2) {
                int x = side == 0 ? i : w - i - 2, y = i * h / w;
                int red = (int) ((190 + 50 * Math.sin(t * .012)) * fade) << 24 | 0xEF0022;
                g.fill(x, y - 2, x + 2, y + 2, end < w && i >= end - 14 ? -1 : red);
            }
        }
        g.pose().popPose();
        if (t > 2280) {
            float a = Math.min(1, (t - 2280) / 340F) * fade;
            g.setColor(1, .28F, .36F, a);
            CharaSprite.HEART_BREAK.draw(g, 0, w / 2F, h / 2F, 2.5F + .15F * (float) Math.sin(t * .009));
            g.setColor(1, 1, 1, 1);
            int x = w / 2 - 10, y = h / 2 + 26, color = (int) (255 * a) << 24 | 0xFF263E;
            g.fill(x, y + 3, x + 10, y + 5, color);
            g.fill(x, y + 8, x + 10, y + 10, color);
            for (int i = -3; i <= 3; i++) {
                int dx = 18 - Math.abs(i) * 2;
                g.fill(x + dx, y + 6 + i * 2, x + dx + 2, y + 8 + i * 2, color);
            }
        }
        return true;
    }
}
