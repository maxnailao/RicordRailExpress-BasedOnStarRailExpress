package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.hud.roles.BroadcasterHud;
import org.agmas.noellesroles.packet.SnowHunterRadarS2CPacket;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * 雪原猎手雷达技能全场顶部扫描 HUD 动画（所有玩家及观战者均可见）。
 * <p>
 * 雷达生效期间，在屏幕中央上方（自动避让顶部计时器、广播栏与状态进度条）展示动态旋转雷达屏：
 * <ul>
 *     <li>半透明深海战术圆盘 + 三重测距同心圆 + 十字准星与外圈刻度；</li>
 *     <li>顺时针高速旋转的冰青色雷达扫描扇面与高亮前沿扫描线；</li>
 *     <li>每圈向外扩散的声呐脉冲波纹 + 扫描掠过时亮起并缓慢余晖衰减的警示回波光点；</li>
 *     <li>外圈实时缩减的剩余时间倒计时弧 + 底部紧凑扫描倒计时铭牌。</li>
 * </ul>
 */
public final class SnowHunterRadarHud {

    private static final float RADAR_RADIUS = 21.0f;
    private static final long SWEEP_PERIOD_MS = 1600L;
    private static final long FADE_IN_MS = 220L;
    private static final long FADE_OUT_MS = 320L;
    private static final int RING_SEGMENTS = 56;
    private static final int SWEEP_SEGMENTS = 26;
    private static final float SWEEP_TRAIL_RAD = (float) Math.toRadians(72.0);

    /**
     * 装饰性雷达回波点（仅视觉演出，不泄露任何真实玩家坐标）：
     * 每项为 { 方位角(度，0°=12点钟方向顺时针), 半径比例(0~1) }。
     */
    private static final float[][] RADAR_BLIPS = {
            { 38.0f, 0.62f },
            { 112.0f, 0.44f },
            { 168.0f, 0.78f },
            { 234.0f, 0.56f },
            { 296.0f, 0.73f },
            { 334.0f, 0.34f }
    };

    private static boolean active = false;
    private static long startMs = 0L;
    private static long durationMs = 0L;
    private static int lastSweepCycle = -1;

    private static boolean fadingOut = false;
    private static long fadeOutStartMs = 0L;
    private static float fadeOutStartAlpha = 0.0f;
    private static float fadeOutSweepAngle = -Mth.HALF_PI;
    private static float fadeOutRemainingFrac = 0.0f;

    private SnowHunterRadarHud() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SnowHunterRadarS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> trigger(payload.durationTicks())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        OnGameFinishedClient.EVENT.register(SnowHunterRadarHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    /**
     * 触发或提前终止雷达动画。
     *
     * @param durationTicks 雷达持续 tick（{@code > 0} 开启/刷新，{@code <= 0} 平滑淡出结束）
     */
    public static void trigger(int durationTicks) {
        long now = Util.getMillis();
        if (durationTicks <= 0) {
            if (active) {
                long elapsed = Math.max(0L, now - startMs);
                float curAlpha = computeActiveAlpha(elapsed, durationMs);
                fadeOutStartAlpha = curAlpha;
                fadeOutStartMs = now;
                fadeOutSweepAngle = computeSweepAngle(elapsed);
                fadeOutRemainingFrac = durationMs > 0L
                        ? Mth.clamp(1.0f - (elapsed / (float) durationMs), 0.0f, 1.0f)
                        : 0.0f;
                active = false;
                fadingOut = curAlpha > 0.02f;
            }
            return;
        }

        boolean wasRunning = active;
        active = true;
        fadingOut = false;
        startMs = now;
        durationMs = durationTicks * 50L;
        lastSweepCycle = 0;

        if (!wasRunning) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        SoundEvents.NOTE_BLOCK_PLING.value(), 1.65f, 0.30f));
            }
        }
    }

    public static void clear() {
        active = false;
        fadingOut = false;
        startMs = 0L;
        durationMs = 0L;
        lastSweepCycle = -1;
    }

    private static float computeActiveAlpha(long elapsed, long totalDuration) {
        float fadeIn = Mth.clamp(elapsed / (float) FADE_IN_MS, 0.0f, 1.0f);
        float fadeOut = Mth.clamp((totalDuration - elapsed) / (float) FADE_OUT_MS, 0.0f, 1.0f);
        return easeOutCubic(Math.min(fadeIn, fadeOut));
    }

    private static float computeSweepAngle(long elapsedMs) {
        float phase = (elapsedMs % SWEEP_PERIOD_MS) / (float) SWEEP_PERIOD_MS;
        return -Mth.HALF_PI + phase * Mth.TWO_PI;
    }

    private static void render(GuiGraphics g) {
        if (!active && !fadingOut) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            clear();
            return;
        }

        long now = Util.getMillis();
        float alpha;
        float scale;
        float sweepAngle;
        float sweepPhase;
        float remainingFrac;
        float remainingSec;
        long elapsed;

        if (active) {
            elapsed = Math.max(0L, now - startMs);
            if (elapsed >= durationMs) {
                active = false;
                fadingOut = false;
                return;
            }
            alpha = computeActiveAlpha(elapsed, durationMs);
            float inT = Mth.clamp(elapsed / (float) FADE_IN_MS, 0.0f, 1.0f);
            scale = 0.84f + 0.16f * easeOutCubic(inT);
            sweepPhase = (elapsed % SWEEP_PERIOD_MS) / (float) SWEEP_PERIOD_MS;
            sweepAngle = -Mth.HALF_PI + sweepPhase * Mth.TWO_PI;
            remainingFrac = Mth.clamp(1.0f - (elapsed / (float) durationMs), 0.0f, 1.0f);
            remainingSec = Math.max(0.0f, (durationMs - elapsed) / 1000.0f);

            // 每完成一整圈扫描，播放一声轻微的雷达声呐提示音
            int cycle = (int) (elapsed / SWEEP_PERIOD_MS);
            if (cycle > lastSweepCycle) {
                lastSweepCycle = cycle;
                if (mc.getSoundManager() != null && (durationMs - elapsed) > 400L) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(
                            SoundEvents.NOTE_BLOCK_CHIME.value(), 1.92f, 0.13f));
                }
            }
        } else {
            long fadeElapsed = Math.max(0L, now - fadeOutStartMs);
            if (fadeElapsed >= FADE_OUT_MS) {
                fadingOut = false;
                return;
            }
            float outT = Mth.clamp(fadeElapsed / (float) FADE_OUT_MS, 0.0f, 1.0f);
            float inv = 1.0f - outT * outT;
            alpha = fadeOutStartAlpha * inv;
            scale = 0.90f + 0.10f * inv;
            sweepAngle = fadeOutSweepAngle + outT * 0.45f;
            sweepPhase = ((sweepAngle + Mth.HALF_PI) % Mth.TWO_PI) / Mth.TWO_PI;
            if (sweepPhase < 0.0f) sweepPhase += 1.0f;
            remainingFrac = fadeOutRemainingFrac * inv;
            remainingSec = 0.0f;
            elapsed = fadeElapsed;
        }

        if (alpha <= 0.01f) {
            return;
        }

        int screenW = g.guiWidth();
        // 屏幕中央上方，自动避让顶部计时器、广播栏和状态栏
        int broadcastBottom = BroadcasterHud.getOccupiedBottomY();
        int statusBottom = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        int topY = Math.max(40, Math.max(broadcastBottom + 6, statusBottom + 6));

        float cx = screenW / 2.0f;
        float cy = topY + RADAR_RADIUS + 4.0f;

        // 末尾 2 秒由冰青色平滑过渡为警示猩红色
        float warnT = active ? Mth.clamp((2.0f - remainingSec) / 2.0f, 0.0f, 1.0f) : 0.0f;
        float themeR = Mth.lerp(warnT, 0.28f, 1.00f);
        float themeG = Mth.lerp(warnT, 0.90f, 0.34f);
        float themeB = Mth.lerp(warnT, 1.00f, 0.30f);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        Matrix4f matrix = g.pose().last().pose();

        // 1. 外层柔光环境光晕 + 深海战术暗底圆盘
        drawFilledDisc(matrix, RADAR_RADIUS + 4.6f, themeR, themeG, themeB, 0.11f * alpha);
        drawFilledDisc(matrix, RADAR_RADIUS + 0.8f, 0.03f, 0.08f, 0.11f, 0.82f * alpha);

        // 2. 同心测距网格圆环（1/3、2/3、外缘）
        drawCircularRing(matrix, RADAR_RADIUS * 0.33f - 0.38f, RADAR_RADIUS * 0.33f + 0.38f,
                0.0f, 1.0f, themeR, themeG, themeB, 0.24f * alpha);
        drawCircularRing(matrix, RADAR_RADIUS * 0.67f - 0.38f, RADAR_RADIUS * 0.67f + 0.38f,
                0.0f, 1.0f, themeR, themeG, themeB, 0.28f * alpha);
        drawCircularRing(matrix, RADAR_RADIUS - 0.55f, RADAR_RADIUS + 0.35f,
                0.0f, 1.0f, themeR, themeG, themeB, 0.52f * alpha);

        // 3. 细十字准星轴线与 12 方向外圈刻度
        drawRadialLine(matrix, -RADAR_RADIUS + 1.5f, 0.0f, RADAR_RADIUS - 1.5f, 0.0f,
                0.55f, themeR, themeG, themeB, 0.22f * alpha);
        drawRadialLine(matrix, 0.0f, -RADAR_RADIUS + 1.5f, 0.0f, RADAR_RADIUS - 1.5f,
                0.55f, themeR, themeG, themeB, 0.22f * alpha);
        for (int i = 0; i < 12; i++) {
            float tickAngle = (i / 12.0f) * Mth.TWO_PI;
            float cos = Mth.cos(tickAngle);
            float sin = Mth.sin(tickAngle);
            boolean major = (i % 3 == 0);
            float rIn = major ? RADAR_RADIUS - 2.8f : RADAR_RADIUS - 1.6f;
            float rOut = RADAR_RADIUS - 0.2f;
            drawRadialLine(matrix, cos * rIn, sin * rIn, cos * rOut, sin * rOut,
                    major ? 0.85f : 0.55f, themeR, themeG, themeB, (major ? 0.62f : 0.32f) * alpha);
        }

        // 4. 声呐扩散脉冲波纹（随每圈旋转从圆心向外扩散）
        float pulseR = sweepPhase * (RADAR_RADIUS - 0.8f);
        float pulseAlpha = (1.0f - sweepPhase) * (1.0f - sweepPhase) * 0.42f * alpha;
        if (pulseR > 1.5f && pulseAlpha > 0.01f) {
            drawCircularRing(matrix, Math.max(0.5f, pulseR - 1.1f), pulseR,
                    0.0f, 1.0f, themeR, themeG, themeB, pulseAlpha);
        }

        // 5. 顺时针旋转雷达扫描余晖扇面 + 高亮前沿扫描指针
        drawSweepSector(matrix, RADAR_RADIUS - 0.6f, sweepAngle, SWEEP_TRAIL_RAD,
                themeR, themeG, themeB, 0.52f * alpha);
        float tipX = Mth.cos(sweepAngle) * (RADAR_RADIUS - 0.5f);
        float tipY = Mth.sin(sweepAngle) * (RADAR_RADIUS - 0.5f);
        drawRadialLine(matrix, 0.0f, 0.0f, tipX, tipY, 1.25f,
                0.90f, 0.99f, 1.00f, 0.94f * alpha);

        // 6. 扫描掠过时点亮的雷达目标回波点（余晖缓慢消退）
        for (float[] blip : RADAR_BLIPS) {
            float blipAngle = -Mth.HALF_PI + (float) Math.toRadians(blip[0]);
            float delta = sweepAngle - blipAngle;
            delta = ((delta % Mth.TWO_PI) + Mth.TWO_PI) % Mth.TWO_PI;
            // 扫描刚掠过（delta 接近 0）最亮，随后在约 78% 圈内衰减至余光
            float trailFrac = delta / (Mth.TWO_PI * 0.78f);
            if (trailFrac < 1.0f) {
                float intensity = (1.0f - trailFrac) * (1.0f - trailFrac);
                float br = blip[1] * (RADAR_RADIUS - 2.2f);
                float bx = Mth.cos(blipAngle) * br;
                float by = Mth.sin(blipAngle) * br;

                // 柔和赤金外晕
                drawFilledDiscAt(matrix, bx, by, 2.8f + (1.0f - intensity) * 1.4f,
                        1.00f, 0.34f, 0.28f, 0.34f * intensity * alpha);
                // 清晰警示核心点
                drawFilledDiscAt(matrix, bx, by, 1.25f + 0.35f * intensity,
                        1.00f, 0.82f, 0.68f, 0.95f * intensity * alpha);
            }
        }

        // 7. 中心发射器高亮核点
        drawFilledDisc(matrix, 2.1f, themeR, themeG, themeB, 0.45f * alpha);
        drawFilledDisc(matrix, 1.15f, 0.92f, 0.99f, 1.00f, 0.96f * alpha);

        // 8. 外圈剩余时间倒计时弧（背景槽 + 动态消耗弧）
        drawCircularRing(matrix, RADAR_RADIUS + 1.4f, RADAR_RADIUS + 3.0f,
                0.0f, 1.0f, 0.08f, 0.16f, 0.22f, 0.62f * alpha);
        if (remainingFrac > 0.004f) {
            drawCircularRing(matrix, RADAR_RADIUS + 1.4f, RADAR_RADIUS + 3.0f,
                    0.0f, remainingFrac, themeR, themeG, themeB, 0.92f * alpha);
        }

        // 9. 四角细小战术取景括号（强化狙击镜/雷达器械质感）
        drawTacticalCornerBrackets(g, Math.round(RADAR_RADIUS + 5.0f), alpha, themeR, themeG, themeB);

        g.pose().popPose();

        // 10. 雷达正下方紧凑状态铭牌（闪烁红点 + "雷达扫描 7.4s"）
        if (active) {
            int labelAlpha = Math.round(230 * alpha);
            if (labelAlpha > 8) {
                String text = String.format(Locale.ROOT, "雷达扫描 %.1fs", remainingSec);
                int textW = mc.font.width(text);
                int pillW = textW + 16;
                int pillH = 12;
                int pillX = Math.round(cx) - pillW / 2;
                int pillY = Math.round(cy + RADAR_RADIUS + 6.5f);

                int bgA = Math.round(158 * alpha);
                int borderRgb = warnT > 0.3f ? 0xFF5349 : 0x45D6F0;
                int borderA = Math.round(145 * alpha);
                g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, (bgA << 24) | 0x07131B);
                g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, (borderA << 24) | borderRgb);
                g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, (borderA << 24) | borderRgb);

                // 左侧闪烁扫描指示灯
                float blink = 0.45f + 0.55f * Mth.sin(elapsed * 0.014f);
                int dotA = Math.round(255 * alpha * blink);
                g.fill(RenderType.guiOverlay(), pillX + 4, pillY + 4, pillX + 7, pillY + 7, (dotA << 24) | 0xFF4740);

                int textRgb = warnT > 0.35f ? 0xFFD4CF : 0xD8F8FF;
                g.drawString(mc.font, text, pillX + 10, pillY + 2, (labelAlpha << 24) | textRgb, true);
            }
        }
    }

    /** 在局部坐标系 (0,0) 四角绘制 5px 战术取景括号 */
    private static void drawTacticalCornerBrackets(GuiGraphics g, int r, float alpha,
            float tr, float tg, float tb) {
        int a = Math.round(170 * alpha);
        if (a <= 6) return;
        int rgb = (Math.round(tr * 255) << 16) | (Math.round(tg * 255) << 8) | Math.round(tb * 255);
        int col = (a << 24) | rgb;
        int len = 5;

        // 左上
        g.fill(RenderType.guiOverlay(), -r, -r, -r + len, -r + 1, col);
        g.fill(RenderType.guiOverlay(), -r, -r, -r + 1, -r + len, col);
        // 右上
        g.fill(RenderType.guiOverlay(), r - len, -r, r, -r + 1, col);
        g.fill(RenderType.guiOverlay(), r - 1, -r, r, -r + len, col);
        // 左下
        g.fill(RenderType.guiOverlay(), -r, r - 1, -r + len, r, col);
        g.fill(RenderType.guiOverlay(), -r, r - len, -r + 1, r, col);
        // 右下
        g.fill(RenderType.guiOverlay(), r - len, r - 1, r, r, col);
        g.fill(RenderType.guiOverlay(), r - 1, r - len, r, r, col);
    }

    /** 绘制平滑渐隐的雷达扫描扇面（前沿最亮，向逆时针尾迹平滑消散至透明） */
    private static void drawSweepSector(Matrix4f matrix, float radius, float leadAngle, float trailRad,
            float r, float g, float b, float maxAlpha) {
        if (maxAlpha <= 0.005f || radius <= 0.2f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < SWEEP_SEGMENTS; i++) {
            float t0 = i / (float) SWEEP_SEGMENTS;
            float t1 = (i + 1) / (float) SWEEP_SEGMENTS;
            float a0 = leadAngle - trailRad * t0;
            float a1 = leadAngle - trailRad * t1;

            // 二次衰减曲线让扫描余晖更有层次感
            float alpha0 = maxAlpha * (1.0f - t0) * (1.0f - t0);
            float alpha1 = maxAlpha * (1.0f - t1) * (1.0f - t1);
            float centerAlpha = (alpha0 + alpha1) * 0.28f;

            bb.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(r, g, b, centerAlpha);
            bb.addVertex(matrix, Mth.cos(a0) * radius, Mth.sin(a0) * radius, 0.0f).setColor(r, g, b, alpha0);
            bb.addVertex(matrix, Mth.cos(a1) * radius, Mth.sin(a1) * radius, 0.0f).setColor(r, g, b, alpha1);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制任意角度的细线段（使用四边形实现抗锯齿友好粗细） */
    private static void drawRadialLine(Matrix4f matrix, float x0, float y0, float x1, float y1,
            float thickness, float r, float g, float b, float a) {
        if (a <= 0.005f) {
            return;
        }
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) {
            return;
        }
        float nx = (-dy / len) * (thickness * 0.5f);
        float ny = (dx / len) * (thickness * 0.5f);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, x0 + nx, y0 + ny, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, x0 - nx, y0 - ny, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, x1 - nx, y1 - ny, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, x1 + nx, y1 + ny, 0.0f).setColor(r, g, b, a);
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawFilledDisc(Matrix4f matrix, float radius, float r, float g, float b, float a) {
        drawFilledDiscAt(matrix, 0.0f, 0.0f, radius, r, g, b, a);
    }

    private static void drawFilledDiscAt(Matrix4f matrix, float ox, float oy, float radius,
            float r, float g, float b, float a) {
        if (a <= 0.005f || radius <= 0.1f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, ox, oy, 0.0f).setColor(r, g, b, a);
        int segs = radius > 8.0f ? 44 : 16;
        for (int i = 0; i <= segs; i++) {
            float angle = (i / (float) segs) * Mth.TWO_PI;
            bb.addVertex(matrix, ox + Mth.cos(angle) * radius, oy + Mth.sin(angle) * radius, 0.0f)
                    .setColor(r, g, b, a);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制从 12 点钟方向顺时针延伸的平滑圆弧/圆环 */
    private static void drawCircularRing(Matrix4f matrix, float innerR, float outerR,
            float startFraction, float endFraction,
            float r, float g, float b, float a) {
        float span = Mth.clamp(endFraction - startFraction, 0.0f, 1.0f);
        if (span <= 0.001f || a <= 0.005f) {
            return;
        }
        int steps = Math.max(4, Math.round(RING_SEGMENTS * span));
        float startAngle = -Mth.HALF_PI + startFraction * Mth.TWO_PI;
        float sweepAngle = span * Mth.TWO_PI;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float angle = startAngle + sweepAngle * t;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            bb.addVertex(matrix, cos * outerR, sin * outerR, 0.0f).setColor(r, g, b, a);
            bb.addVertex(matrix, cos * innerR, sin * innerR, 0.0f).setColor(r, g, b, a);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - inv * inv * inv;
    }
}
