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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * <b>幕间转场 V4：午夜包厢丝绒黄铜流苏窗帘拉开 + 飞驰站台月光轨迹（~760ms）</b>。
 */
public final class VoteFlowTransition {
    private static final float DURATION_MS = 760.0F;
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

        // 顶部牵引先走、下摆带丝绒布料惯性滞后
        float topOpen = SRETheme.easeInOutCubic(Mth.clamp(t * 1.12F, 0.0F, 1.0F));
        float botOpen = SRETheme.easeInOutCubic(Mth.clamp((t - 0.08F) * 1.10F, 0.0F, 1.0F));
        float fade = 1.0F - SRETheme.easeOutCubic(Math.max(0.0F, (t - 0.62F) / 0.38F));
        float halfW = width * 0.5F;
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 500.0F);
        try {

        // 1. 窗外飞驰而过的站台月光与暖灯速度线（拉开瞬间从窗缝透出）
        if (t > 0.06F) {
            BufferBuilder streaks = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            float streakAlpha = Mth.sin(t * Mth.PI) * 0.55F;
            for (int i = 0; i < 14; i++) {
                float sy = height * (0.14F + (i * 0.061F) % 0.72F);
                float speed = width * (0.85F + (i % 4) * 0.35F);
                float sx = width - ((t * speed + i * 97.0F) % (width + 220.0F)) + 60.0F;
                float len = 48.0F + (i % 3) * 36.0F;
                int col = (i % 3 == 0) ? SRETheme.GILT : 0xFFAECFF5;
                CinemaUiBridge.putStrokeSegment(streaks, m, sx, sy, sx + len, sy, 1.4F,
                        SRETheme.withAlpha(col, streakAlpha * (0.45F + (i % 3) * 0.18F)));
            }
            CinemaUiBridge.finishBatch(streaks, true);
        }

        // 2. 左右两片多层折痕深红曜石天鹅绒窗帘 + 金丝滚边
        BufferBuilder velvet = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int segs = 12;
        float dy = height / (float) segs;
        int darkVelvet = SRETheme.withAlpha(0xFF140B12, 0.96F * fade);
        int richVelvet = SRETheme.withAlpha(0xFF28111B, 0.96F * fade);
        int goldTrim = SRETheme.withAlpha(SRETheme.GILT, 0.90F * fade);

        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                float y0 = i * dy;
                float y1 = (i + 1) * dy;
                // 窗帘束带曲线：腰部略收、下摆垂荡
                float waist0 = Mth.sin(u0 * Mth.PI) * (18.0F * (1.0F - topOpen * 0.45F));
                float waist1 = Mth.sin(u1 * Mth.PI) * (18.0F * (1.0F - topOpen * 0.45F));
                float open0 = Mth.lerp(u0 * u0, topOpen, botOpen);
                float open1 = Mth.lerp(u1 * u1, topOpen, botOpen);
                float edge0 = halfW + side * (open0 * (halfW + 34.0F) + waist0);
                float edge1 = halfW + side * (open1 * (halfW + 34.0F) + waist1);
                float outerX = side < 0 ? -16.0F : (width + 16.0F);
                int cMid = (i % 2 == 0) ? richVelvet : darkVelvet;
                if (side < 0) {
                    CinemaUiBridge.putQuad(velvet, m, outerX, y0, darkVelvet, edge0, y0, cMid,
                            edge1, y1, cMid, outerX, y1, darkVelvet);
                } else {
                    CinemaUiBridge.putQuad(velvet, m, edge0, y0, cMid, outerX, y0, darkVelvet,
                            outerX, y1, darkVelvet, edge1, y1, cMid);
                }
                // 垂坠丝绒内缘金线滚边
                CinemaUiBridge.putStrokeSegment(velvet, m, edge0, y0, edge1, y1, 2.2F, goldTrim);
            }
            // 黄铜束带流苏球
            float knotY = height * 0.56F;
            float knotX = halfW + side * (Mth.lerp(0.32F, topOpen, botOpen) * (halfW + 34.0F) + 14.0F);
            CinemaUiBridge.putDiamond(velvet, m, knotX, knotY, 4.5F, goldTrim);
            CinemaUiBridge.putStrokeSegment(velvet, m, knotX, knotY + 4.0F, knotX - side * 4.0F, knotY + 20.0F,
                    1.6F, SRETheme.withAlpha(SRETheme.GOLD, 0.85F * fade));
        }
        // 顶部黄铜帘杆
        CinemaUiBridge.putRect(velvet, m, 0, 0, width, 3.0F, SRETheme.withAlpha(SRETheme.GOLD, 0.72F * fade));
        CinemaUiBridge.finishBatch(velvet, false);

        // 3. 中央暖金晨光绽放与「下一站」剧场铭文
        float bloom = Mth.sin(Mth.clamp(t * 1.15F, 0.0F, 1.0F) * Mth.PI);
        CinemaUiBridge.fillRadialGlow(g, halfW, height * 0.5F, width * (0.18F + topOpen * 0.35F), height * 0.55F,
                SRETheme.withAlpha(0xFFFFE4A8, 0.30F * bloom), 0x00FFE4A8, true);

        if (t < 0.64F) {
            float textFade = 1.0F - SRETheme.easeOutCubic(t / 0.64F);
            Component next = Component.translatable("gui.sre.vote_flow.next_stop");
            int textY = height / 2 - 8 + Math.round((1.0F - textFade) * 10.0F);
            CinemaUiBridge.drawHeadline(g, next.getString(), width / 2, textY, 17, width - 80,
                    SRETheme.withAlpha(SRETheme.IVORY, textFade), true);
            CinemaUiBridge.drawDivider(g, width / 2, textY + 28, Math.round(150 * textFade), textFade * 0.88F);
        }
        } finally {
            g.flush();
            g.pose().popPose();
        }
    }
}
