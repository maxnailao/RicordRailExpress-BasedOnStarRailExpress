package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.math.Axis;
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
        float angle = (float) Math.atan2(h, w);
        int length = (int) Math.ceil(Math.hypot(w, h));
        diagonal(g, x, y, angle, length, 0xFFB00014, false);
        diagonal(g, x, y + h, -angle, length, 0xFFE00019, false);
    }

    private static void diagonal(GuiGraphics g, int x, int y, float angle, int length, int color, boolean tip) {
        if (length <= 0) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotation(angle));
        g.fill(0, -2, length, 2, color);
        if (tip) g.fill(Math.max(0, length - 14), -2, length, 2, -1);
        g.pose().popPose();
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
            int red = (int) ((190 + 50 * Math.sin(t * .012)) * fade) << 24 | 0xEF0022;
            int length = (int) Math.ceil(Math.hypot(w, h) * end / w);
            float angle = (float) Math.atan2(h, side == 0 ? w : -w);
            diagonal(g, side == 0 ? 0 : w, 0, angle, length, red, end < w);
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
