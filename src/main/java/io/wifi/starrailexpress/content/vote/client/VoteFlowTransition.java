/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.content.vote.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.loading.CinemaUiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * <b>幕间转场：斜向金属车厢移门对开 + 暖金车头探照灯掠屏（~650ms）</b>。
 */
public final class VoteFlowTransition {
    private static final float DURATION_MS = 650.0F;
    private static boolean armed;
    private static long startedAt;

    private VoteFlowTransition() {
    }

    public static void armModeToMap() {
        armed = true;
    }

    public static void beginIfArmed() {
        if (armed) {
            armed = false;
            startedAt = System.currentTimeMillis();
        }
    }

    public static void render(GuiGraphics g, int width, int height) {
        if (startedAt == 0L || width <= 0 || height <= 0) {
            return;
        }
        if (!CinemaUiBridge.motionEnabled()) {
            startedAt = 0L;
            return;
        }
        float t = (System.currentTimeMillis() - startedAt) / DURATION_MS;
        if (t >= 1.0F) {
            startedAt = 0L;
            return;
        }

        float open = SRETheme.easeInOutCubic(t);
        float fade = 1.0F - SRETheme.easeOutCubic(Math.max(0.0F, (t - 0.55F) / 0.45F));
        float skew = Math.min(72.0F, width * 0.08F);
        float halfW = width * 0.5F;
        float slide = open * (halfW + skew + 16.0F);

        BufferBuilder doors = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int doorTop = SRETheme.withAlpha(0xFF141118, 0.96F * fade);
        int doorBot = SRETheme.withAlpha(0xFF08070D, 0.98F * fade);
        int brassEdge = SRETheme.withAlpha(SRETheme.GILT, 0.88F * fade);

        // 左扇斜切金属移门
        float lxTop = halfW - slide + skew * 0.5F;
        float lxBot = halfW - slide - skew * 0.5F;
        CinemaUiBridge.putQuad(doors, m,
                -skew, 0, doorTop,
                lxTop, 0, doorTop,
                lxBot, height, doorBot,
                -skew, height, doorBot);
        CinemaUiBridge.putStrokeSegment(doors, m, lxTop, 0, lxBot, height, 2.2F, brassEdge);

        // 右扇斜切金属移门
        float rxTop = halfW + slide + skew * 0.5F;
        float rxBot = halfW + slide - skew * 0.5F;
        CinemaUiBridge.putQuad(doors, m,
                rxTop, 0, doorTop,
                width + skew, 0, doorTop,
                width + skew, height, doorBot,
                rxBot, height, doorBot);
        CinemaUiBridge.putStrokeSegment(doors, m, rxTop, 0, rxBot, height, 2.2F, brassEdge);
        CinemaUiBridge.finishBatch(doors, false);

        // 自左向右掠过的暖金车头光带
        float sweepX = Mth.lerp(SRETheme.easeOutCubic(t), -width * 0.15F, width * 1.15F);
        CinemaUiBridge.fillRadialGlow(g, sweepX, height * 0.5F, width * 0.24F, height * 0.72F,
                SRETheme.withAlpha(0xFFFFDF9E, 0.42F * (1.0F - t)),
                0x00FFDF9E, true);

        // 中央短暂浮现「下一站」铭文
        if (t < 0.62F) {
            float textFade = 1.0F - SRETheme.easeOutCubic(t / 0.62F);
            Component next = Component.translatable("gui.sre.vote_flow.next_stop");
            int textY = height / 2 - 8 + Math.round((1.0F - textFade) * 10.0F);
            CinemaUiBridge.drawHeadline(g, next.getString(), width / 2, textY, 16, width - 80,
                    SRETheme.withAlpha(SRETheme.IVORY, textFade), true);
            CinemaUiBridge.drawDivider(g, width / 2, textY + 22, Math.round(140 * textFade), textFade * 0.85F);
        }
    }
}
