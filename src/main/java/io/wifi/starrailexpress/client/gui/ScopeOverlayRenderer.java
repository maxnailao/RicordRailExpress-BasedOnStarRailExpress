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

package io.wifi.starrailexpress.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

@Environment(EnvType.CLIENT)
public class ScopeOverlayRenderer {

    /** 开镜约 160ms，关镜约 110ms。 */
    private static final float SCOPE_IN_SECONDS = 0.16f;
    private static final float SCOPE_OUT_SECONDS = 0.11f;
    /** 满开镜 FOV 为原值的 1/3（约 3x）。 */
    private static final float SCOPED_FOV_MULTIPLIER = 1f / 3f;
    /** 开镜后鼠标灵敏度，无电影视角滤波，只有倍率缩放。 */
    private static final float SCOPED_LOOK_MULTIPLIER = 0.42f;
    private static final float HAND_HIDE_PROGRESS = 0.38f;
    private static final float CROSSHAIR_HIDE_PROGRESS = 0.18f;

    private static final int BLACK = 0xFF000000;
    private static final int HAIRLINE = 0xD80A0C10;
    private static final int HEAVY_POST = 0xF5050608;
    private static final int LASER_RED = 0xFFFF2424;
    private static final int LASER_HALO = 0x55FF1E1E;
    private static final int LASER_CORE = 0xFFFFD8D8;

    private static boolean wantScoped = false;
    private static float progress = 0f;
    private static long lastNanos = 0L;

    public static boolean isInScopeView() {
        advance();
        return wantScoped || progress > 0.001f;
    }

    public static boolean isWantScoped() {
        return wantScoped;
    }

    public static void setInScopeView(boolean inScopeView) {
        if (wantScoped == inScopeView) {
            return;
        }
        wantScoped = inScopeView;
        syncAimStateToServer(inScopeView);
        playToggleSound(inScopeView);
    }

    /** 切枪 / 卸镜时立刻关掉，避免倍镜残留在别的物品上。 */
    public static void forceClose() {
        boolean wasScoped = wantScoped;
        wantScoped = false;
        progress = 0f;
        lastNanos = 0L;
        if (wasScoped) {
            syncAimStateToServer(false);
        }
    }

    private static void syncAimStateToServer(boolean aiming) {
        if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(
                io.wifi.starrailexpress.network.original.SniperLaserAimC2SPayload.TYPE)) {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                    new io.wifi.starrailexpress.network.original.SniperLaserAimC2SPayload(aiming));
        }
    }

    public static float getScopeProgress() {
        advance();
        return progress;
    }

    public static float getFovMultiplier() {
        float eased = easeOutCubic(getScopeProgress());
        return Mth.lerp(eased, 1f, SCOPED_FOV_MULTIPLIER);
    }

    public static float getLookSensitivityMultiplier() {
        float eased = easeOutCubic(getScopeProgress());
        return Mth.lerp(eased, 1f, SCOPED_LOOK_MULTIPLIER);
    }

    public static boolean shouldHideHands() {
        return getScopeProgress() >= HAND_HIDE_PROGRESS;
    }

    public static boolean shouldHideCrosshair() {
        return getScopeProgress() >= CROSSHAIR_HIDE_PROGRESS;
    }

    public static void renderScopeOverlay(GuiGraphics context, DeltaTracker tickCounter) {
        advance();
        if (progress <= 0.001f) {
            return;
        }

        float appear = easeOutCubic(progress);
        float alpha = Mth.clamp(progress / 0.34f, 0f, 1f);
        float lensScale = Mth.lerp(appear, 1.12f, 1.0f);

        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int centerX = screenWidth / 2;
        int centerY = screenHeight / 2;
        int radius = Math.max(16, Mth.floor(Math.min(screenWidth, screenHeight) * 0.43f * lensScale));

        context.pose().pushPose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        renderLensMaskAndVignette(context, centerX, centerY, radius, alpha);
        renderTacticalCrosshair(context, centerX, centerY, radius, alpha);
        renderScopeTelemetry(context, centerX, centerY, radius, alpha);

        context.pose().popPose();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void advance() {
        long now = System.nanoTime();
        if (lastNanos == 0L) {
            lastNanos = now;
            return;
        }
        float dt = (now - lastNanos) / 1_000_000_000f;
        lastNanos = now;
        if (dt <= 0f) {
            return;
        }
        dt = Math.min(dt, 0.05f);
        if (wantScoped) {
            progress = Math.min(1f, progress + dt / SCOPE_IN_SECONDS);
        } else if (progress > 0f) {
            progress = Math.max(0f, progress - dt / SCOPE_OUT_SECONDS);
        }
    }

    private static float easeOutCubic(float t) {
        t = Mth.clamp(t, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private static void playToggleSound(boolean opening) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        client.player.playSound(
                opening ? SoundEvents.SPYGLASS_USE : SoundEvents.SPYGLASS_STOP_USING,
                0.8f,
                opening ? 0.82f : 1.08f);
    }

    /**
     * 镜筒外圈全黑遮罩 + 光学目镜边缘暗角过渡 + 细金属镜框内环，营造真实窥镜立体感。
     */
    private static void renderLensMaskAndVignette(GuiGraphics context, int cx, int cy, int radius, float alpha) {
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int black = withAlpha(BLACK, alpha);
        int vignetteBand = Math.max(8, Math.round(radius * 0.14f));
        int innerGlassRadius = radius - vignetteBand;
        int rimThickness = Math.max(2, Math.round(radius * 0.014f));
        int rimHighlight = withAlpha(0x36445266, alpha);
        int glassTint = withAlpha(0x120B1822, alpha);

        context.fill(0, 0, screenWidth, Math.max(0, cy - radius), black);
        context.fill(0, Math.min(screenHeight, cy + radius), screenWidth, screenHeight, black);

        int y0 = Math.max(0, cy - radius);
        int y1 = Math.min(screenHeight, cy + radius);
        double r2 = (double) radius * radius;
        double innerR2 = (double) innerGlassRadius * innerGlassRadius;
        double rimR2 = (double) (radius - rimThickness) * (radius - rimThickness);

        // 3 档渐进光学暗角（避免硬切黑圆，模拟真实光学目镜边缘失光）
        int v1 = withAlpha(0xB8000000, alpha);
        int v2 = withAlpha(0x64000000, alpha);
        int v3 = withAlpha(0x28000000, alpha);
        double rMid1 = radius - vignetteBand * 0.25;
        double rMid2 = radius - vignetteBand * 0.60;
        double rMid1Sq = rMid1 * rMid1;
        double rMid2Sq = rMid2 * rMid2;

        for (int y = y0; y < y1; y++) {
            int dy = y - cy;
            double dy2 = (double) dy * dy;
            int dxOuter = (int) Math.sqrt(Math.max(0.0, r2 - dy2));
            int left = cx - dxOuter;
            int right = cx + dxOuter;

            if (left > 0) {
                context.fill(0, y, left, y + 1, black);
            }
            if (right < screenWidth) {
                context.fill(right, y, screenWidth, y + 1, black);
            }

            // 极淡镀膜玻璃底色
            context.fill(Math.max(0, left), y, Math.min(screenWidth, right), y + 1, glassTint);

            // 边缘三层柔化暗角
            int dx1 = dy2 < rMid1Sq ? (int) Math.sqrt(rMid1Sq - dy2) : 0;
            int dx2 = dy2 < rMid2Sq ? (int) Math.sqrt(rMid2Sq - dy2) : 0;
            int dxIn = dy2 < innerR2 ? (int) Math.sqrt(innerR2 - dy2) : 0;

            fillSpan(context, left, cx - dx1, y, v1);
            fillSpan(context, cx + dx1, right, y, v1);

            fillSpan(context, cx - dx1, cx - dx2, y, v2);
            fillSpan(context, cx + dx2, cx + dx1, y, v2);

            fillSpan(context, cx - dx2, cx - dxIn, y, v3);
            fillSpan(context, cx + dxIn, cx + dx2, y, v3);

            // 镜筒内缘微弱冷色金属反光圈
            int dxRim = dy2 < rimR2 ? (int) Math.sqrt(rimR2 - dy2) : 0;
            fillSpan(context, left, cx - dxRim, y, rimHighlight);
            fillSpan(context, cx + dxRim, right, y, rimHighlight);
        }
    }

    private static void fillSpan(GuiGraphics context, int x1, int x2, int y, int color) {
        if (x2 > x1) {
            context.fill(x1, y, x2, y + 1, color);
        }
    }

    /**
     * 写实军规密位十字分划板（Duplex Mil-Dot + BDC 下坠刻度 + 发光中心红点）。
     */
    private static void renderTacticalCrosshair(GuiGraphics context, int cx, int cy, int radius, float alpha) {
        int fineLine = withAlpha(HAIRLINE, alpha);
        int post = withAlpha(HEAVY_POST, alpha);
        int redHalo = withAlpha(LASER_HALO, alpha);
        int redDot = withAlpha(LASER_RED, alpha);
        int redCore = withAlpha(LASER_CORE, alpha);

        int innerEdge = Math.max(12, radius - 4);
        int postStart = Math.max(24, Math.round(radius * 0.44f));
        int milStep = Math.max(10, Math.round(radius * 0.095f));
        int centerGap = 3;

        // 1. 贯穿视场的精细黑十字丝线（中心保留微小透视空隙给红点）
        context.fill(cx - innerEdge, cy, cx - centerGap, cy + 1, fineLine);
        context.fill(cx + centerGap + 1, cy, cx + innerEdge, cy + 1, fineLine);
        context.fill(cx, cy - innerEdge, cx + 1, cy - centerGap, fineLine);
        context.fill(cx, cy + centerGap + 1, cx + 1, cy + innerEdge, fineLine);

        // 2. 四向加粗主柱（Duplex Stadia Posts，从外圈向内收束，经典狙击镜造型）
        int postThickness = 3;
        hLine(context, cx - innerEdge, cx - postStart, cy, post, postThickness);
        hLine(context, cx + postStart, cx + innerEdge, cy, post, postThickness);
        vLine(context, cy - innerEdge, cy - postStart, cx, post, postThickness);
        vLine(context, cy + postStart, cy + innerEdge, cx, post, postThickness);

        // 主柱与细丝衔接处的阶梯收窄过渡（2px 过渡段，提升精致度）
        int taper = Math.max(4, milStep / 2);
        hLine(context, cx - postStart, cx - postStart + taper, cy, post, 2);
        hLine(context, cx + postStart - taper, cx + postStart, cy, post, 2);
        vLine(context, cy - postStart, cy - postStart + taper, cx, post, 2);
        vLine(context, cy + postStart - taper, cy + postStart, cx, post, 2);

        // 3. 水平密位刻度线（左右各 4 档，长短交替）
        for (int i = 1; i <= 4; i++) {
            int offset = i * milStep;
            if (offset >= postStart - 3) {
                break;
            }
            int halfTick = (i % 2 == 0) ? 4 : 2;
            context.fill(cx - offset, cy - halfTick, cx - offset + 1, cy + halfTick + 1, fineLine);
            context.fill(cx + offset, cy - halfTick, cx + offset + 1, cy + halfTick + 1, fineLine);
        }

        // 4. 上方辅助密位短刻度（2 档）
        for (int i = 1; i <= 2; i++) {
            int offset = i * milStep;
            if (offset >= postStart - 3) {
                break;
            }
            int halfTick = (i == 2) ? 3 : 2;
            context.fill(cx - halfTick, cy - offset, cx + halfTick + 1, cy - offset + 1, fineLine);
        }

        // 5. 下方弹道下坠补偿刻度（BDC：越往下横杠越宽，方便远距预瞄）
        for (int i = 1; i <= 4; i++) {
            int offset = i * milStep;
            if (offset >= postStart - 3) {
                break;
            }
            int halfWidth = 2 + i * 2;
            context.fill(cx - halfWidth, cy + offset, cx + halfWidth + 1, cy + offset + 1, fineLine);
            // 偶数刻度两侧加极细端头
            if (i % 2 == 0) {
                context.fill(cx - halfWidth, cy + offset - 1, cx - halfWidth + 1, cy + offset + 2, fineLine);
                context.fill(cx + halfWidth, cy + offset - 1, cx + halfWidth + 1, cy + offset + 2, fineLine);
            }
        }

        // 6. 镜内右下角经典测距弧线标尺（简化 SVD/PSO 风格测距阶梯，极淡不挡视野）
        int rangeBaseX = cx + Math.round(radius * 0.24f);
        int rangeBaseY = cy + Math.round(radius * 0.34f);
        int rangeColor = withAlpha(0x7A10141A, alpha);
        if (radius >= 95) {
            context.fill(rangeBaseX, rangeBaseY, rangeBaseX + 26, rangeBaseY + 1, rangeColor);
            int[] heights = { 10, 7, 5, 4 };
            for (int i = 0; i < heights.length; i++) {
                int rx = rangeBaseX + i * 8;
                int h = heights[i];
                context.fill(rx, rangeBaseY - h, rx + 1, rangeBaseY, rangeColor);
                context.fill(rx, rangeBaseY - h, rx + 4, rangeBaseY - h + 1, rangeColor);
            }
        }

        // 7. 中心自发光红点（与外界 3D 红点激光呼应）
        context.fill(cx - 2, cy - 2, cx + 3, cy + 3, redHalo);
        context.fill(cx - 1, cy - 1, cx + 2, cy + 2, redDot);
        context.fill(cx, cy, cx + 1, cy + 1, redCore);
    }

    /** 镜内极简光学刻度读数（倍率 + 激光激活提示），低调嵌入下缘不遮挡视野。 */
    private static void renderScopeTelemetry(GuiGraphics context, int cx, int cy, int radius, float alpha) {
        if (radius < 90 || alpha < 0.25f) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        if (font == null) {
            return;
        }

        int labelColor = withAlpha(0xAA8E9AA8, alpha);
        int laserColor = withAlpha(0xCCFF4848, alpha);
        int textY = cy + Math.round(radius * 0.72f);

        context.drawString(font, "3.0x", cx - Math.round(radius * 0.36f), textY, labelColor, false);
        context.drawString(font, "LSR", cx + Math.round(radius * 0.22f), textY, laserColor, false);
    }

    private static void hLine(GuiGraphics context, int x1, int x2, int y, int color, int thickness) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int half = thickness / 2;
        context.fill(minX, y - half, maxX, y + half + (thickness % 2), color);
    }

    private static void vLine(GuiGraphics context, int y1, int y2, int x, int color, int thickness) {
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);
        int half = thickness / 2;
        context.fill(x - half, minY, x + half + (thickness % 2), maxY, color);
    }

    private static int withAlpha(int argb, float alpha) {
        int a = Mth.clamp(Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(alpha, 0f, 1f)), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
