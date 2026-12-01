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
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;

/** Shared visual frame for the mode/map voting journey. */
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

    private VoteFlowFrame() {}

    public static void renderBackground(GuiGraphics g, int width, int height) {
        UiSurface.backdrop(g, width, height);
        int horizon = Math.max(44, height / 5);
        g.fillGradient(0, horizon, width, height,
                SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0x00), SRETheme.withAlpha(SRETheme.BLACK, 0x55));
        // 整屏只留这一处运动：沿地平线扫过的黄铜光点（同屏脉冲不超过 2 处）
        float time = (System.currentTimeMillis() % 30_000L) / 1000.0F;
        int signalX = Math.round((time * 32.0F) % Math.max(1, width + 120)) - 60;
        for (int radius = 30; radius >= 6; radius -= 6) {
            int glow = Math.max(2, 15 - radius / 3);
            g.fill(signalX - radius, horizon - radius / 3, signalX + radius, horizon + radius / 3,
                    withAlpha(GOLD, glow));
        }
    }

    public static Bounds layout(int width, int height) {
        int w = Math.min(Math.max(1, width - 24), Mth.clamp((int) (width * 0.90F), 430, 960));
        int h = Math.min(Math.max(1, height - 24), Mth.clamp((int) (height * 0.86F), 250, 520));
        return new Bounds((width - w) / 2, (height - h) / 2, w, h);
    }

    public static void renderProgress(GuiGraphics g, Font font, Bounds b, int activeStep, String modeLabel,
            int seconds) {
        int y = b.y + 8;
        int left = b.x + 8;
        int right = b.x + b.w - 8;
        int segment = (right - left) / 3;
        g.fill(left, y + 23, right, y + 24, SRETheme.withAlpha(SRETheme.CARD_BORDER, 0x40));
        for (int i = 0; i < 3; i++) {
            int x = left + i * segment;
            boolean done = i < activeStep;
            boolean active = i == activeStep;
            int color = done || active ? GOLD : MUTED;
            g.drawString(font, "0" + (i + 1), x, y + 3, done || active ? GOLD_DIM : MUTED, false);
            if (done || active) g.fill(x, y + 23, x + segment - 10, y + 24, color);
            if (active) g.fill(x, y + 22, x + 4, y + 26, GOLD);
            Component label = switch (i) {
                case 0 -> Component.translatable("gui.sre.vote_flow.mode");
                case 1 -> Component.translatable("gui.sre.vote_flow.map");
                default -> Component.translatable("gui.sre.vote_flow.start");
            };
            if (i == 0 && modeLabel != null && !modeLabel.isBlank() && activeStep > 0) {
                label = Component.literal(modeLabel);
            }
            g.drawString(font, MapUiGraphics.clip(font, label.getString(), segment - 30), x + 20, y + 3,
                    active ? TEXT : color, false);
        }
        if (seconds >= 0) {
            Component timer = Component.translatable("gui.sre.vote_flow.time", seconds)
                    .withStyle(ChatFormatting.BOLD);
            int color = seconds <= 10 ? RED : BLUE;
            g.drawString(font, timer, right - font.width(timer), b.y + 40, color, false);
        }
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h, int alpha) {
        UiSurface.card(g, x, y, w, h, withAlpha(PANEL_TOP, alpha), withAlpha(BORDER, alpha));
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
        float t = Mth.clamp(value, 0.0F, 1.0F);
        float f = 1.0F - t;
        return 1.0F - f * f * f;
    }

    public record Bounds(int x, int y, int w, int h) {}
}
