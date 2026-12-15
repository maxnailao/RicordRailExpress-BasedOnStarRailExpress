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
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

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

    /** 圆环细分段数（96 段在 4K 屏幕下也完全顺滑，单次 GPU 批渲染仅几百个三角形）。 */
    private static final int RING_SEGMENTS = 96;
    private static final float[] UNIT_COS = new float[RING_SEGMENTS + 1];
    private static final float[] UNIT_SIN = new float[RING_SEGMENTS + 1];

    static {
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double angle = (Math.PI * 2.0 * i) / RING_SEGMENTS;
            UNIT_COS[i] = (float) Math.cos(angle);
            UNIT_SIN[i] = (float) Math.sin(angle);
        }
    }

    private static final int BLACK = 0xFF000000;
    private static final int HAIRLINE = 0xD80A0C10;
    private static final int HEAVY_POST = 0xF5050608;
    private static final int LASER_RED = 0xFFFF2424;
    private static final int LASER_HALO = 0x55FF1E1E;
    private static final int LASER_CORE = 0xFFFFD8D8;

    private static boolean wantScoped = false;
    private static float progress = 0f;
    private static long lastNanos = 0L;

    /** 零开销热路径状态查询（不再在每个实体/每帧多次调用 System.nanoTime）。 */
    public static boolean isInScopeView() {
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
        lastNanos = System.nanoTime();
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
        return progress;
    }

    public static float getFovMultiplier() {
        float eased = easeOutCubic(progress);
        return Mth.lerp(eased, 1f, SCOPED_FOV_MULTIPLIER);
    }

    public static float getLookSensitivityMultiplier() {
        float eased = easeOutCubic(progress);
        return Mth.lerp(eased, 1f, SCOPED_LOOK_MULTIPLIER);
    }

    public static boolean shouldHideHands() {
        return progress >= HAND_HIDE_PROGRESS;
    }

    public static boolean shouldHideCrosshair() {
        return progress >= CROSSHAIR_HIDE_PROGRESS;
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

        // 整套镜筒遮罩 + 连续渐变暗角 + 金属镜框 + 镀膜玻璃 + 军规十字分划板合并为单次 GPU Draw Call，
        // 彻底消除旧版逐像素扫描线数千次 GuiGraphics.fill() 导致的严重掉帧。
        context.flush();
        context.pose().pushPose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = context.pose().last().pose();
        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        buildLensMaskAndVignette(builder, mat, screenWidth, screenHeight, centerX, centerY, radius, alpha);
        buildTacticalCrosshair(builder, mat, centerX, centerY, radius, alpha);

        BufferUploader.drawWithShader(builder.buildOrThrow());

        RenderSystem.enableCull();
        renderScopeTelemetry(context, centerX, centerY, radius, alpha);

        context.pose().popPose();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void advance() {
        if (!wantScoped && progress <= 0f) {
            lastNanos = 0L;
            return;
        }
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
     * 单批 GPU 顶点构建：镜筒外圈全黑遮罩 + 极淡镀膜玻璃底色 + 连续平滑光学暗角 + 细金属镜框内环。
     */
    private static void buildLensMaskAndVignette(BufferBuilder builder, Matrix4f mat,
            int screenWidth, int screenHeight, float cx, float cy, float radius, float alpha) {
        float outerCoverRadius = (float) Math.hypot(screenWidth, screenHeight) + 16.0f;
        float vignetteBand = Math.max(8.0f, radius * 0.16f);
        float innerGlassRadius = Math.max(4.0f, radius - vignetteBand);
        float midVignetteRadius = radius - vignetteBand * 0.35f;
        float rimInnerRadius = Math.max(2.0f, radius - Math.max(2.0f, radius * 0.014f));

        int black = withAlpha(BLACK, alpha);
        int glassTint = withAlpha(0x120B1822, alpha);
        int vigOuter = withAlpha(0xD4000000, alpha);
        int vigMid = withAlpha(0x5A000000, alpha);
        int vigZero = 0x00000000;
        int rimHighlight = withAlpha(0x36445266, alpha);

        // 1. 极淡镀膜玻璃底色（镜内整圆）
        addDisc(builder, mat, cx, cy, radius, glassTint);

        // 2. 两段连续插值光学暗角（顶点平滑渐变，比旧版阶梯扫描线更细腻且零额外开销）
        addRing(builder, mat, cx, cy, innerGlassRadius, midVignetteRadius, vigZero, vigMid);
        addRing(builder, mat, cx, cy, midVignetteRadius, radius, vigMid, vigOuter);

        // 3. 镜筒内缘微弱冷色金属反光圈
        addRing(builder, mat, cx, cy, rimInnerRadius, radius, rimHighlight, rimHighlight);

        // 4. 镜筒外圈全黑遮罩（覆盖整个视口四角）
        addRing(builder, mat, cx, cy, radius, outerCoverRadius, black, black);
    }

    /**
     * 写实军规密位十字分划板（全部合批写入同一 BufferBuilder）。
     */
    private static void buildTacticalCrosshair(BufferBuilder builder, Matrix4f mat,
            int cx, int cy, int radius, float alpha) {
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
        addRect(builder, mat, cx - innerEdge, cy, cx - centerGap, cy + 1, fineLine);
        addRect(builder, mat, cx + centerGap + 1, cy, cx + innerEdge, cy + 1, fineLine);
        addRect(builder, mat, cx, cy - innerEdge, cx + 1, cy - centerGap, fineLine);
        addRect(builder, mat, cx, cy + centerGap + 1, cx + 1, cy + innerEdge, fineLine);

        // 2. 四向加粗主柱（Duplex Stadia Posts）
        int postThickness = 3;
        addHLine(builder, mat, cx - innerEdge, cx - postStart, cy, post, postThickness);
        addHLine(builder, mat, cx + postStart, cx + innerEdge, cy, post, postThickness);
        addVLine(builder, mat, cy - innerEdge, cy - postStart, cx, post, postThickness);
        addVLine(builder, mat, cy + postStart, cy + innerEdge, cx, post, postThickness);

        // 主柱与细丝衔接处的阶梯收窄过渡
        int taper = Math.max(4, milStep / 2);
        addHLine(builder, mat, cx - postStart, cx - postStart + taper, cy, post, 2);
        addHLine(builder, mat, cx + postStart - taper, cx + postStart, cy, post, 2);
        addVLine(builder, mat, cy - postStart, cy - postStart + taper, cx, post, 2);
        addVLine(builder, mat, cy + postStart - taper, cy + postStart, cx, post, 2);

        // 3. 水平密位刻度线（左右各 4 档）
        for (int i = 1; i <= 4; i++) {
            int offset = i * milStep;
            if (offset >= postStart - 3) {
                break;
            }
            int halfTick = (i % 2 == 0) ? 4 : 2;
            addRect(builder, mat, cx - offset, cy - halfTick, cx - offset + 1, cy + halfTick + 1, fineLine);
            addRect(builder, mat, cx + offset, cy - halfTick, cx + offset + 1, cy + halfTick + 1, fineLine);
        }

        // 4. 上方辅助密位短刻度（2 档）
        for (int i = 1; i <= 2; i++) {
            int offset = i * milStep;
            if (offset >= postStart - 3) {
                break;
            }
            int halfTick = (i == 2) ? 3 : 2;
            addRect(builder, mat, cx - halfTick, cy - offset, cx + halfTick + 1, cy - offset + 1, fineLine);
        }

        // 5. 下方弹道下坠补偿刻度（BDC）
        for (int i = 1; i <= 4; i++) {
            int offset = i * milStep;
            if (offset >= postStart - 3) {
                break;
            }
            int halfWidth = 2 + i * 2;
            addRect(builder, mat, cx - halfWidth, cy + offset, cx + halfWidth + 1, cy + offset + 1, fineLine);
            if (i % 2 == 0) {
                addRect(builder, mat, cx - halfWidth, cy + offset - 1, cx - halfWidth + 1, cy + offset + 2, fineLine);
                addRect(builder, mat, cx + halfWidth, cy + offset - 1, cx + halfWidth + 1, cy + offset + 2, fineLine);
            }
        }

        // 6. 镜内右下角经典测距标尺
        int rangeBaseX = cx + Math.round(radius * 0.24f);
        int rangeBaseY = cy + Math.round(radius * 0.34f);
        int rangeColor = withAlpha(0x7A10141A, alpha);
        if (radius >= 95) {
            addRect(builder, mat, rangeBaseX, rangeBaseY, rangeBaseX + 26, rangeBaseY + 1, rangeColor);
            int[] heights = { 10, 7, 5, 4 };
            for (int i = 0; i < heights.length; i++) {
                int rx = rangeBaseX + i * 8;
                int h = heights[i];
                addRect(builder, mat, rx, rangeBaseY - h, rx + 1, rangeBaseY, rangeColor);
                addRect(builder, mat, rx, rangeBaseY - h, rx + 4, rangeBaseY - h + 1, rangeColor);
            }
        }

        // 7. 中心自发光红点
        addRect(builder, mat, cx - 2, cy - 2, cx + 3, cy + 3, redHalo);
        addRect(builder, mat, cx - 1, cy - 1, cx + 2, cy + 2, redDot);
        addRect(builder, mat, cx, cy, cx + 1, cy + 1, redCore);
    }

    private static void addDisc(BufferBuilder builder, Matrix4f mat, float cx, float cy, float radius, int argb) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float x0 = cx + UNIT_COS[i] * radius;
            float y0 = cy + UNIT_SIN[i] * radius;
            float x1 = cx + UNIT_COS[i + 1] * radius;
            float y1 = cy + UNIT_SIN[i + 1] * radius;

            builder.addVertex(mat, cx, cy, 0.0f).setColor(argb);
            builder.addVertex(mat, x0, y0, 0.0f).setColor(argb);
            builder.addVertex(mat, x1, y1, 0.0f).setColor(argb);
        }
    }

    private static void addRing(BufferBuilder builder, Matrix4f mat, float cx, float cy,
            float innerR, float outerR, int innerArgb, int outerArgb) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float c0 = UNIT_COS[i], s0 = UNIT_SIN[i];
            float c1 = UNIT_COS[i + 1], s1 = UNIT_SIN[i + 1];

            float ix0 = cx + c0 * innerR, iy0 = cy + s0 * innerR;
            float ox0 = cx + c0 * outerR, oy0 = cy + s0 * outerR;
            float ix1 = cx + c1 * innerR, iy1 = cy + s1 * innerR;
            float ox1 = cx + c1 * outerR, oy1 = cy + s1 * outerR;

            builder.addVertex(mat, ix0, iy0, 0.0f).setColor(innerArgb);
            builder.addVertex(mat, ox0, oy0, 0.0f).setColor(outerArgb);
            builder.addVertex(mat, ox1, oy1, 0.0f).setColor(outerArgb);

            builder.addVertex(mat, ix0, iy0, 0.0f).setColor(innerArgb);
            builder.addVertex(mat, ox1, oy1, 0.0f).setColor(outerArgb);
            builder.addVertex(mat, ix1, iy1, 0.0f).setColor(innerArgb);
        }
    }

    private static void addRect(BufferBuilder builder, Matrix4f mat, float x1, float y1, float x2, float y2, int argb) {
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        builder.addVertex(mat, x1, y1, 0.0f).setColor(argb);
        builder.addVertex(mat, x1, y2, 0.0f).setColor(argb);
        builder.addVertex(mat, x2, y2, 0.0f).setColor(argb);

        builder.addVertex(mat, x1, y1, 0.0f).setColor(argb);
        builder.addVertex(mat, x2, y2, 0.0f).setColor(argb);
        builder.addVertex(mat, x2, y1, 0.0f).setColor(argb);
    }

    private static void addHLine(BufferBuilder builder, Matrix4f mat, int x1, int x2, int y, int color, int thickness) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int half = thickness / 2;
        addRect(builder, mat, minX, y - half, maxX, y + half + (thickness % 2), color);
    }

    private static void addVLine(BufferBuilder builder, Matrix4f mat, int y1, int y2, int x, int color, int thickness) {
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);
        int half = thickness / 2;
        addRect(builder, mat, x - half, minY, x + half + (thickness % 2), maxY, color);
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

    private static int withAlpha(int argb, float alpha) {
        int a = Mth.clamp(Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(alpha, 0f, 1f)), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
