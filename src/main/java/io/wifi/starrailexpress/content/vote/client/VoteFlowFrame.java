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

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * <b>月夜列车 · Art-Deco 站台调度流程顶栏与共享剧场底幕</b>。
 *
 * <p>保留既有全部公开常量与方法签名，同时将顶栏升级为星轨铁路节点轨道与实时走针怀表倒计时。</p>
 */
public final class VoteFlowFrame {
    public static final int BG_TOP = SRETheme.SCREEN_TOP;
    public static final int BG_BOTTOM = SRETheme.SCREEN_BOTTOM;
    public static final int PANEL_TOP = SRETheme.SURFACE_TOP_SOFT;
    public static final int PANEL_BOTTOM = SRETheme.SURFACE_BOTTOM;
    public static final int BORDER = SRETheme.BORDER;
    public static final int GOLD = SRETheme.GOLD;
    public static final int GOLD_DIM = SRETheme.GOLD_DIM;
    public static final int TEXT = SRETheme.TEXT;
    public static final int MUTED = SRETheme.MUTED;
    public static final int BLUE = SRETheme.BLUE;
    public static final int RED = SRETheme.RED;

    private VoteFlowFrame() {
    }

    /** 午夜车站剧场底幕：深邃曜石夜空 + 穹顶暖琥珀月华 + 星轨细环 + 微光尘粒 + 影院暗角。 */
    public static void renderBackground(GuiGraphics g, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        g.fillGradient(0, 0, width, height, 0xFF0B0D16, 0xFF06070C);

        if (CinemaUiBridge.fast()) return;
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        // 顶部车站玻璃穹顶暖琥珀微光
        CinemaUiBridge.fillRadialGlow(g, width * 0.62F, height * 0.14F, width * 0.44F, height * 0.36F,
                0x2CD9A441, 0x00D9A441, true);
        // 左侧地平微蓝月华
        CinemaUiBridge.fillRadialGlow(g, width * 0.16F, height * 0.72F, width * 0.36F, height * 0.30F,
                0x1A5A88B8, 0x005A88B8, true);

        // 精致车站星盘底纹与水平铜轨
        var buf = CinemaUiBridge.quads(g, true);
        Matrix4f m = g.pose().last().pose();
        float cx = width * 0.72F;
        float cy = height * 0.50F;
        float r1 = Math.min(width, height) * 0.28F;
        float r2 = Math.min(width, height) * 0.46F;
        CinemaUiBridge.putRing(buf, m, cx, cy, r1 - 0.8F, r1, 0x18F3CF83, 64);
        CinemaUiBridge.putRing(buf, m, cx, cy, r2 - 0.8F, r2, 0x10D9A441, 76);

        // 缓慢漂移的午夜金尘微粒
        int fps = net.minecraft.client.Minecraft.getInstance().getFps();
        int dust = fps > 0 && fps < 45 ? Math.round(24 * Math.max(.45F, fps / 45F)) : 24;
        for (int i = 0; i < dust; i++) {
            float seed = i * 0.6180339F;
            float phase = (t * (0.045F + (i % 5) * 0.012F) + seed * 11.3F) % 1.0F;
            float px = ((seed * 19.7F + phase * 0.18F) % 1.0F) * width;
            float py = ((seed * 13.1F + Mth.sin(t * 0.6F + i) * 0.018F) % 1.0F) * height;
            float pr = 1.0F + (i % 3) * 0.55F;
            CinemaUiBridge.putDiamond(buf, m, px, py, pr,
                    SRETheme.withAlpha(i % 2 == 0 ? SRETheme.GILT : 0xFFE6ECF8, 0.16F + (i % 4) * 0.07F));
        }

        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.78F);
    }

    public static Bounds layout(int width, int height) {
        int w = Math.min(Math.max(1, width - 24), Mth.clamp((int) (width * 0.90F), 430, 980));
        int h = Math.min(Math.max(1, height - 20), Mth.clamp((int) (height * 0.88F), 250, 540));
        return new Bounds((width - w) / 2, (height - h) / 2, w, h);
    }

    /** 兼容既有 6 参签名，默认最大刻度 30 秒，调用方如有准确总时长可用 7 参重载。 */
    public static void renderProgress(GuiGraphics g, Font font, Bounds b, int activeStep, String modeLabel,
                                      int seconds) {
        renderProgress(g, font, b, activeStep, modeLabel, seconds, 30);
    }

    /**
     * Art-Deco 铁路站点进度顶栏 + 右侧实时走针复古怀表倒计时。
     */
    public static void renderProgress(GuiGraphics g, Font font, Bounds b, int activeStep, String modeLabel,
                                      int seconds, int maxSeconds) {
        int y = b.y + 6;
        int left = b.x + 10;
        int watchReserve = seconds >= 0 ? 52 : 10;
        int right = b.x + b.w - watchReserve;
        int trackSpan = Math.max(120, right - left);
        int railY = y + 24;

        // 连续双轨暗铜底线
        g.fill(left, railY, right, railY + 1, 0x448B6B3B);
        g.fill(left, railY + 2, right, railY + 3, 0x225A452E);

        int segment = trackSpan / 3;
        // 已推进的鎏金进度轨
        int litEnd = activeStep >= 2 ? right : Math.min(right, left + (activeStep + 1) * segment - 18);
        g.fillGradient(left, railY, litEnd, railY + 2, SRETheme.GOLD, SRETheme.GILT);

        for (int i = 0; i < 3; i++) {
            int x = left + i * segment;
            boolean done = i < activeStep;
            boolean active = i == activeStep;
            int nodeX = x + 6;

            if (active) {
                CinemaUiBridge.fillRadialGlow(g, nodeX, railY + 1, 22.0F, 12.0F,
                        0x44F3CF83, 0x00F3CF83, true);
            }
            CinemaUiBridge.drawDiamond(g, nodeX, railY + 1, active ? 4 : 3,
                    active ? SRETheme.GILT : (done ? SRETheme.GOLD : SRETheme.BRONZE));

            String indexNum = "0" + (i + 1);
            g.drawString(font, indexNum, x, y + 4,
                    active ? SRETheme.GILT : (done ? SRETheme.GOLD_DIM : SRETheme.MUTED), false);

            Component label = switch (i) {
                case 0 -> Component.translatable("gui.sre.vote_flow.mode");
                case 1 -> Component.translatable("gui.sre.vote_flow.map");
                default -> Component.translatable("gui.sre.vote_flow.start");
            };
            if (i == 0 && modeLabel != null && !modeLabel.isBlank() && activeStep > 0) {
                label = Component.literal(modeLabel);
            }
            int labelColor = active ? SRETheme.IVORY : (done ? SRETheme.GOLD : SRETheme.MUTED);
            g.drawString(font, MapUiGraphics.clip(font, label.getString(), Math.max(24, segment - 28)),
                    x + 18, y + 4, labelColor, false);
        }

        // 右侧复古黄铜实时走针怀表倒计时
        if (seconds >= 0) {
            int watchSize = b.h < 300 ? 36 : 42;
            float watchCx = b.x + b.w - watchSize * 0.5F - 6.0F;
            float watchCy = b.y + watchSize * 0.5F + 2.0F;
            UiSurface.drawPocketWatch(g, font, watchCx, watchCy, watchSize,
                    seconds, Math.max(maxSeconds, Math.max(15, seconds)), 1.0F);
        }
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h, int alpha) {
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, Mth.clamp(alpha / 255.0F, 0.0F, 1.0F));
    }

    public static void scaledCentered(GuiGraphics g, Font font, Component text, float centerX, float y,
                                      float scale, int color) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(centerX, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        pose.translate(-font.width(text) / 2.0F, 0.0F, 0.0F);
        g.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    public static int withAlpha(int color, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (color & SRETheme.RGB);
    }

    public static float ease(float value) {
        return SRETheme.easeOutCubic(value);
    }

    public record Bounds(int x, int y, int w, int h) {
    }
}
