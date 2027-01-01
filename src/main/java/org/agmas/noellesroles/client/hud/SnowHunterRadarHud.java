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
 * 雪原猎手雷达技能全场顶部扫描 HUD 动画与声呐音效（所有玩家及观战者均可见）。
 * <p>
 * 雷达生效期间，在全屏营造被狙击手热成像/声呐雷达锁定的压迫感：
 * <ul>
 *     <li><b>压迫氛围层</b>：屏幕四周冷暗黑 + 暗红战术暗角随雷达声呐脉动呼吸，四角浮现狙击雷达锁定取景框与缓速激光扫描线；</li>
 *     <li><b>顶部中央雷达仪</b>：深寒暗底圆盘 + 三重测距环 + 反向旋转机械刻度外环 + 82° 绯红/冰青余晖扫描扇面 + 双重声呐扩散波纹；</li>
 *     <li><b>目标锁定回波</b>：扫描线掠过回波点时爆闪高亮并弹出红框锁定准星；</li>
 *     <li><b>真实雷达音效</b>：启动时信标充能 + 金属声呐 Ping + 沉重心跳重低音；每圈旋转触发清脆雷达声呐 Ping、电子“嘀”锁定音与低频压迫脉动，结束时播放雷达关闭音。</li>
 * </ul>
 */
public final class SnowHunterRadarHud {

    private static final float RADAR_RADIUS = 25.0f;
    private static final long SWEEP_PERIOD_MS = 1250L;
    private static final long FADE_IN_MS = 200L;
    private static final long FADE_OUT_MS = 340L;
    private static final int RING_SEGMENTS = 64;
    private static final int SWEEP_SEGMENTS = 30;
    private static final float SWEEP_TRAIL_RAD = (float) Math.toRadians(82.0);

    /**
     * 装饰性雷达回波点（仅视觉演出，不泄露真实玩家坐标）：
     * { 方位角(度，0°=12点钟方向顺时针), 半径比例(0~1), 是否高危锁定点(1=带红框锁标) }
     */
    private static final float[][] RADAR_BLIPS = {
            { 34.0f, 0.64f, 1.0f },
            { 98.0f, 0.42f, 0.0f },
            { 156.0f, 0.78f, 1.0f },
            { 218.0f, 0.54f, 0.0f },
            { 274.0f, 0.72f, 1.0f },
            { 326.0f, 0.36f, 0.0f }
    };

    private static boolean active = false;
    private static boolean selfMode = false;
    private static long startMs = 0L;
    private static long durationMs = 0L;
    private static int lastSweepCycle = -1;
    private static int lastSubBeepSlot = -1;
    private static boolean shutdownSoundPlayed = false;

    private static boolean fadingOut = false;
    private static long fadeOutStartMs = 0L;
    private static float fadeOutStartAlpha = 0.0f;
    private static float fadeOutSweepAngle = -Mth.HALF_PI;
    private static float fadeOutRemainingFrac = 0.0f;

    private SnowHunterRadarHud() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SnowHunterRadarS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> trigger(payload.durationTicks(), payload.isSelf())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        OnGameFinishedClient.EVENT.register(SnowHunterRadarHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    /**
     * 触发或提前终止雷达动画。
     *
     * @param durationTicks 雷达持续 tick（{@code > 0} 开启/刷新，{@code <= 0} 平滑淡出结束）
     * @param isSelf        是否为激活雷达的雪原猎手本人（本人保留全屏边缘压迫特效；他人仅显示中央顶部雷达）
     */
    public static void trigger(int durationTicks, boolean isSelf) {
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
                playShutdownSound();
            }
            return;
        }

        boolean wasRunning = active;
        active = true;
        selfMode = isSelf;
        fadingOut = false;
        startMs = now;
        durationMs = durationTicks * 50L;
        lastSweepCycle = 0;
        lastSubBeepSlot = -1;
        shutdownSoundPlayed = false;

        if (!wasRunning) {
            playActivationSound();
        }
    }

    public static boolean isSelfLockActive() {
        return active && selfMode;
    }

    public static float getSelfLockRemainingSec() {
        if (!active || !selfMode || durationMs <= 0L) {
            return 0.0f;
        }
        long elapsed = Math.max(0L, Util.getMillis() - startMs);
        return Math.max(0.0f, (durationMs - elapsed) / 1000.0f);
    }

    public static float getSelfLockRemainingFrac() {
        if (!active || !selfMode || durationMs <= 0L) {
            return 0.0f;
        }
        long elapsed = Math.max(0L, Util.getMillis() - startMs);
        return Mth.clamp(1.0f - (elapsed / (float) durationMs), 0.0f, 1.0f);
    }

    public static float getSelfLockSweepPhase() {
        if (!active || !selfMode) {
            return 0.0f;
        }
        long elapsed = Math.max(0L, Util.getMillis() - startMs);
        return (elapsed % SWEEP_PERIOD_MS) / (float) SWEEP_PERIOD_MS;
    }

    public static long getSelfLockElapsedMs() {
        if (!active || !selfMode) {
            return 0L;
        }
        return Math.max(0L, Util.getMillis() - startMs);
    }

    public static void clear() {
        active = false;
        selfMode = false;
        fadingOut = false;
        startMs = 0L;
        durationMs = 0L;
        lastSweepCycle = -1;
        lastSubBeepSlot = -1;
        shutdownSoundPlayed = false;
    }

    /** 雷达启动音效：电子充能 + 金属声呐主 Ping + 沉重低频压迫心跳 */
    private static void playActivationSound() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_ACTIVATE, 1.48f, 0.58f));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.90f, 0.62f));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.86f, 0.72f));
    }

    /** 每圈雷达声呐主扫描音：经典“嘀/叮”高音金属声呐 + 电子底噪 + 压迫低频心跳 */
    private static void playSweepPingSound(float urgency) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        float pingPitch = Mth.lerp(urgency, 1.86f, 2.00f);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), pingPitch, 0.52f));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.98f, 0.34f));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT,
                Mth.lerp(urgency, 0.88f, 1.04f), Mth.lerp(urgency, 0.52f, 0.74f)));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_AMBIENT, 1.42f, 0.28f));
    }

    /** 扫描线掠过高危目标点时的短促电子雷达锁定“嘀”音 */
    private static void playTargetLockBeep(float urgency, int slotInCycle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        float basePitch = (slotInCycle % 2 == 0) ? 1.72f : 1.88f;
        float pitch = Math.min(2.0f, basePitch + urgency * 0.14f);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), pitch, 0.32f));
    }

    /** 雷达结束关闭音 */
    private static void playShutdownSound() {
        if (shutdownSoundPlayed) return;
        shutdownSoundPlayed = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_DEACTIVATE, 1.15f, 0.44f));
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
        // 雪原猎手本人若雷达已拆毁或被黑客黑入，立即中断本地雷达锁定音效与状态
        if (selfMode) {
            var comp = org.agmas.noellesroles.component.ModComponents.SNOW_HUNTER.maybeGet(mc.player).orElse(null);
            if (comp == null || !comp.isRadarDeployed()
                    || org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent.isHacked(mc.player)) {
                clear();
                return;
            }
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
                playShutdownSound();
                return;
            }
            alpha = computeActiveAlpha(elapsed, durationMs);
            float inT = Mth.clamp(elapsed / (float) FADE_IN_MS, 0.0f, 1.0f);
            scale = 0.80f + 0.20f * easeOutCubic(inT);
            sweepPhase = (elapsed % SWEEP_PERIOD_MS) / (float) SWEEP_PERIOD_MS;
            sweepAngle = -Mth.HALF_PI + sweepPhase * Mth.TWO_PI;
            remainingFrac = Mth.clamp(1.0f - (elapsed / (float) durationMs), 0.0f, 1.0f);
            remainingSec = Math.max(0.0f, (durationMs - elapsed) / 1000.0f);

            float urgency = Mth.clamp((2.5f - remainingSec) / 2.5f, 0.0f, 1.0f);

            // 每完成一整圈扫描，触发一次完整雷达声呐 Ping + 压迫心跳
            int cycle = (int) (elapsed / SWEEP_PERIOD_MS);
            if (cycle > lastSweepCycle) {
                lastSweepCycle = cycle;
                if ((durationMs - elapsed) > 360L) {
                    playSweepPingSound(urgency);
                }
            }
            // 每圈扫描中段掠过高危目标点时（36% 与 74% 相位），发出电子雷达“嘀”锁定音
            int subSlot = cycle * 2 + (sweepPhase >= 0.74f ? 1 : (sweepPhase >= 0.36f ? 0 : -1));
            if ((sweepPhase >= 0.36f) && subSlot > lastSubBeepSlot && (durationMs - elapsed) > 320L) {
                lastSubBeepSlot = subSlot;
                playTargetLockBeep(urgency, subSlot);
            }
            if ((durationMs - elapsed) <= 220L) {
                playShutdownSound();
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

        // 雪原猎手本人的雷达锁定动画已整合到左下角圆形战术雷达联动，不再绘制顶部雷达与边缘特效；
        // 其他玩家视角保持顶部中央雷达提示完全不变。
        if (selfMode) {
            return;
        }

        if (alpha <= 0.01f) {
            return;
        }

        int screenW = g.guiWidth();
        int screenH = g.guiHeight();

        // 末尾 2.5 秒进入猩红高危警示态；每圈起始 260ms 产生声呐爆发闪脉冲
        float warnT = active ? Mth.clamp((2.5f - remainingSec) / 2.5f, 0.0f, 1.0f) : 0.0f;
        float pingBurst = Math.max(0.0f, 1.0f - (sweepPhase / 0.22f));
        pingBurst = pingBurst * pingBurst;

        // 2. 顶部中央雷达仪位置（已移除上方雷达广播后整体上移，仍自动避让可能并存的广播栏或状态栏）
        int broadcastBottom = BroadcasterHud.getOccupiedBottomY();
        int statusBottom = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        int topY = Math.max(22, Math.max(broadcastBottom + 3, statusBottom + 3));

        // 激活瞬间 180ms 轻微震颤，增强冲击与警觉感
        float shakeX = 0.0f;
        float shakeY = 0.0f;
        if (active && elapsed < 180L) {
            float decay = 1.0f - elapsed / 180.0f;
            shakeX = Mth.sin(elapsed * 0.16f) * 2.2f * decay;
            shakeY = Mth.cos(elapsed * 0.21f) * 1.6f * decay;
        }

        float cx = screenW / 2.0f + shakeX;
        float cy = topY + RADAR_RADIUS + 3.0f + shakeY;

        // 配色：冷峻战术猩红主导 + 冰冷钢青网格（最后 2.5 秒进一步炽红化）
        float gridR = Mth.lerp(warnT, 0.34f, 0.96f);
        float gridG = Mth.lerp(warnT, 0.84f, 0.26f);
        float gridB = Mth.lerp(warnT, 0.96f, 0.26f);

        float sweepR = Mth.lerp(warnT, 0.95f, 1.00f);
        float sweepG = Mth.lerp(warnT, 0.26f, 0.16f);
        float sweepB = Mth.lerp(warnT, 0.26f, 0.18f);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        Matrix4f matrix = g.pose().last().pose();

        // 2.1 外层血红/冰青呼吸压迫光晕 + 深黑战术圆盘底
        drawFilledDisc(matrix, RADAR_RADIUS + 6.5f + pingBurst * 2.5f,
                sweepR, sweepG, sweepB, (0.14f + 0.14f * pingBurst) * alpha);
        drawFilledDisc(matrix, RADAR_RADIUS + 1.2f, 0.04f, 0.04f, 0.07f, 0.88f * alpha);

        // 2.2 三重测距网格同心圆 + 外缘金属框
        drawCircularRing(matrix, RADAR_RADIUS * 0.33f - 0.38f, RADAR_RADIUS * 0.33f + 0.38f,
                0.0f, 1.0f, gridR, gridG, gridB, 0.24f * alpha);
        drawCircularRing(matrix, RADAR_RADIUS * 0.67f - 0.38f, RADAR_RADIUS * 0.67f + 0.38f,
                0.0f, 1.0f, gridR, gridG, gridB, 0.30f * alpha);
        drawCircularRing(matrix, RADAR_RADIUS - 0.65f, RADAR_RADIUS + 0.45f,
                0.0f, 1.0f, sweepR, sweepG, sweepB, (0.58f + 0.22f * pingBurst) * alpha);

        // 2.3 十字狙击准星轴线 + 16 方向精密刻度
        drawRadialLine(matrix, -RADAR_RADIUS + 1.4f, 0.0f, RADAR_RADIUS - 1.4f, 0.0f,
                0.60f, gridR, gridG, gridB, 0.25f * alpha);
        drawRadialLine(matrix, 0.0f, -RADAR_RADIUS + 1.4f, 0.0f, RADAR_RADIUS - 1.4f,
                0.60f, gridR, gridG, gridB, 0.25f * alpha);
        for (int i = 0; i < 16; i++) {
            float tickAngle = (i / 16.0f) * Mth.TWO_PI;
            float cos = Mth.cos(tickAngle);
            float sin = Mth.sin(tickAngle);
            boolean major = (i % 4 == 0);
            float rIn = major ? RADAR_RADIUS - 3.6f : RADAR_RADIUS - 1.8f;
            float rOut = RADAR_RADIUS - 0.2f;
            drawRadialLine(matrix, cos * rIn, sin * rIn, cos * rOut, sin * rOut,
                    major ? 1.0f : 0.55f,
                    major ? sweepR : gridR, major ? sweepG : gridG, major ? sweepB : gridB,
                    (major ? 0.78f : 0.34f) * alpha);
        }

        // 2.4 双重声呐冲击扩散波纹（每圈从中心高速扩张至外缘，增强雷达脉冲压迫感）
        float pulseR1 = sweepPhase * (RADAR_RADIUS - 0.6f);
        float pulseA1 = (1.0f - sweepPhase) * (1.0f - sweepPhase) * 0.58f * alpha;
        if (pulseR1 > 1.5f && pulseA1 > 0.01f) {
            drawCircularRing(matrix, Math.max(0.5f, pulseR1 - 1.4f), pulseR1,
                    0.0f, 1.0f, sweepR, sweepG, sweepB, pulseA1);
        }
        float echoPhase = (sweepPhase + 0.5f) % 1.0f;
        float pulseR2 = echoPhase * (RADAR_RADIUS - 1.0f);
        float pulseA2 = (1.0f - echoPhase) * (1.0f - echoPhase) * 0.26f * alpha;
        if (pulseR2 > 1.5f && pulseA2 > 0.01f) {
            drawCircularRing(matrix, Math.max(0.5f, pulseR2 - 0.9f), pulseR2,
                    0.0f, 1.0f, gridR, gridG, gridB, pulseA2);
        }

        // 2.5 顺时针旋转雷达扫描余晖扇面（猩红警示波束）+ 锐利炽白前沿扫描线
        drawSweepSector(matrix, RADAR_RADIUS - 0.5f, sweepAngle, SWEEP_TRAIL_RAD,
                sweepR, sweepG, sweepB, 0.62f * alpha);
        float tipX = Mth.cos(sweepAngle) * (RADAR_RADIUS - 0.4f);
        float tipY = Mth.sin(sweepAngle) * (RADAR_RADIUS - 0.4f);
        drawRadialLine(matrix, 0.0f, 0.0f, tipX, tipY, 1.55f,
                1.00f, 0.88f, 0.86f, 0.96f * alpha);

        // 2.6 目标回波点：掠过瞬间爆闪 + 高危目标弹出红框锁定准星
        for (float[] blip : RADAR_BLIPS) {
            float blipAngle = -Mth.HALF_PI + (float) Math.toRadians(blip[0]);
            float delta = sweepAngle - blipAngle;
            delta = ((delta % Mth.TWO_PI) + Mth.TWO_PI) % Mth.TWO_PI;
            float trailFrac = delta / (Mth.TWO_PI * 0.82f);
            if (trailFrac < 1.0f) {
                float intensity = (1.0f - trailFrac) * (1.0f - trailFrac);
                float br = blip[1] * (RADAR_RADIUS - 2.6f);
                float bx = Mth.cos(blipAngle) * br;
                float by = Mth.sin(blipAngle) * br;

                // 猩红扩散光晕
                drawFilledDiscAt(matrix, bx, by, 3.2f + (1.0f - intensity) * 1.8f,
                        1.00f, 0.20f, 0.20f, 0.44f * intensity * alpha);
                // 高亮锁定核心
                drawFilledDiscAt(matrix, bx, by, 1.45f + 0.45f * intensity,
                        1.00f, 0.92f, 0.80f, 0.98f * intensity * alpha);

                // 高危回波点在刚扫过时亮起微型锁定框
                if (blip[2] > 0.5f && intensity > 0.25f) {
                    int lx = Math.round(bx);
                    int ly = Math.round(by);
                    int boxR = Math.round(3.0f + (1.0f - intensity) * 2.0f);
                    int lockA = Math.round(210 * intensity * alpha);
                    int lockCol = (lockA << 24) | 0xFF3A3A;
                    g.fill(RenderType.guiOverlay(), lx - boxR, ly - boxR, lx - boxR + 2, ly - boxR + 1, lockCol);
                    g.fill(RenderType.guiOverlay(), lx - boxR, ly - boxR, lx - boxR + 1, ly - boxR + 2, lockCol);
                    g.fill(RenderType.guiOverlay(), lx + boxR - 1, ly - boxR, lx + boxR + 1, ly - boxR + 1, lockCol);
                    g.fill(RenderType.guiOverlay(), lx + boxR, ly - boxR, lx + boxR + 1, ly - boxR + 2, lockCol);
                    g.fill(RenderType.guiOverlay(), lx - boxR, ly + boxR, lx - boxR + 2, ly + boxR + 1, lockCol);
                    g.fill(RenderType.guiOverlay(), lx - boxR, ly + boxR - 1, lx - boxR + 1, ly + boxR + 1, lockCol);
                    g.fill(RenderType.guiOverlay(), lx + boxR - 1, ly + boxR, lx + boxR + 1, ly + boxR + 1, lockCol);
                    g.fill(RenderType.guiOverlay(), lx + boxR, ly + boxR - 1, lx + boxR + 1, ly + boxR + 1, lockCol);
                }
            }
        }

        // 2.7 中心发射器高亮核点
        drawFilledDisc(matrix, 2.6f, sweepR, sweepG, sweepB, 0.55f * alpha);
        drawFilledDisc(matrix, 1.25f, 1.00f, 0.94f, 0.92f, 0.98f * alpha);

        // 2.8 逆时针缓慢旋转的机械外环分段弧（狙击镜/战术雷达压迫感）
        float counterPhase = 1.0f - ((elapsed % 5000L) / 5000.0f);
        for (int k = 0; k < 4; k++) {
            float segStart = (counterPhase + k * 0.25f) % 1.0f;
            float segEnd = segStart + 0.11f;
            if (segEnd <= 1.0f) {
                drawCircularRing(matrix, RADAR_RADIUS + 4.1f, RADAR_RADIUS + 5.1f,
                        segStart, segEnd, gridR, gridG, gridB, 0.42f * alpha);
            } else {
                drawCircularRing(matrix, RADAR_RADIUS + 4.1f, RADAR_RADIUS + 5.1f,
                        segStart, 1.0f, gridR, gridG, gridB, 0.42f * alpha);
                drawCircularRing(matrix, RADAR_RADIUS + 4.1f, RADAR_RADIUS + 5.1f,
                        0.0f, segEnd - 1.0f, gridR, gridG, gridB, 0.42f * alpha);
            }
        }

        // 2.9 外圈剩余时间倒计时弧（暗槽 + 亮红/冰青动态消耗弧）
        drawCircularRing(matrix, RADAR_RADIUS + 1.5f, RADAR_RADIUS + 3.4f,
                0.0f, 1.0f, 0.14f, 0.05f, 0.07f, 0.72f * alpha);
        if (remainingFrac > 0.004f) {
            drawCircularRing(matrix, RADAR_RADIUS + 1.5f, RADAR_RADIUS + 3.4f,
                    0.0f, remainingFrac, sweepR, sweepG, sweepB, 0.95f * alpha);
        }

        // 2.10 雷达仪四角锐利战术括号
        drawTacticalCornerBrackets(g, Math.round(RADAR_RADIUS + 6.5f), 6, alpha, sweepR, sweepG, sweepB);

        g.pose().popPose();

        // 3. 雷达正下方警示铭牌（雪原猎手本人保持「雷达锁定扫描中 · x.xs」，其他玩家显示「雪原猎手雷达扫描中」）
        if (active) {
            int labelAlpha = Math.round(240 * alpha);
            if (labelAlpha > 8) {
                String text = selfMode
                        ? String.format(Locale.ROOT, "雷达锁定 · %.1fs", remainingSec)
                        : "雪原猎手雷达锁定中";
                int textW = mc.font.width(text);
                int pillW = textW + 24;
                int pillH = 13;
                int pillX = Math.round(cx) - pillW / 2;
                int pillY = Math.round(cy + RADAR_RADIUS + 8.0f);

                int bgA = Math.round(188 * alpha);
                int borderA = Math.round((175 + 60 * pingBurst) * alpha);
                int borderRgb = 0xE63238;
                g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, (bgA << 24) | 0x0B0609);
                g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, (borderA << 24) | borderRgb);
                g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, (borderA << 24) | borderRgb);
                g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + 2, pillY + pillH, (borderA << 24) | borderRgb);
                g.fill(RenderType.guiOverlay(), pillX + pillW - 2, pillY, pillX + pillW, pillY + pillH, (borderA << 24) | borderRgb);

                // 左右双侧同步闪烁猩红警示灯
                float blink = 0.35f + 0.65f * Mth.sin(elapsed * 0.018f);
                int dotA = Math.round(255 * alpha * blink);
                int dotCol = (dotA << 24) | 0xFF3330;
                g.fill(RenderType.guiOverlay(), pillX + 5, pillY + 5, pillX + 8, pillY + 8, dotCol);
                g.fill(RenderType.guiOverlay(), pillX + pillW - 8, pillY + 5, pillX + pillW - 5, pillY + 8, dotCol);

                int textRgb = (warnT > 0.35f && blink > 0.65f) ? 0xFFFFD8D4 : 0xFFE8F4FA;
                g.drawString(mc.font, text, pillX + 12, pillY + 3, (labelAlpha << 24) | textRgb, true);
            }
        }
    }

    /**
     * 全屏雷达压迫氛围层：
     * - 屏幕四边深暗冷黑 + 暗红警戒呼吸暗角（使用 RenderType.guiOverlay() 绝不触发深度裁切方框）
     * - 随每圈声呐脉冲闪烁的细红警戒边线
     * - 四角狙击镜锁定取景框 + 极轻缓速横向扫描激光线
     */
    private static void renderOppressiveScreenOverlay(GuiGraphics g, int w, int h,
            float alpha, float sweepPhase, float pingBurst, float warnT, long elapsed) {
        float breath = 0.78f + 0.22f * Mth.sin(elapsed * 0.0085f);
        float strength = alpha * (0.72f * breath + 0.28f * pingBurst + 0.16f * warnT);
        strength = Mth.clamp(strength, 0.0f, 1.0f);
        if (strength <= 0.01f) return;

        int edgeX = Math.max(24, Math.round(w * 0.17f));
        int edgeY = Math.max(20, Math.round(h * 0.19f));

        int outerA = Math.round(145 * strength);
        int midA = Math.round(52 * strength);
        int outerDark = (outerA << 24) | 0x0A0306;
        int midDark = (midA << 24) | 0x160508;
        int fadeZero = 0x00160508;

        // 上下渐变暗角
        g.fillGradient(RenderType.guiOverlay(), 0, 0, w, edgeY / 2, outerDark, midDark, 0);
        g.fillGradient(RenderType.guiOverlay(), 0, edgeY / 2, w, edgeY, midDark, fadeZero, 0);
        g.fillGradient(RenderType.guiOverlay(), 0, h - edgeY, w, h - edgeY / 2, fadeZero, midDark, 0);
        g.fillGradient(RenderType.guiOverlay(), 0, h - edgeY / 2, w, h, midDark, outerDark, 0);

        // 左右水平暗角（分条模拟平滑过渡）
        int strips = 10;
        for (int i = 0; i < strips; i++) {
            float t = 1.0f - (i / (float) strips);
            int a = Math.round(112 * strength * t * t);
            if (a <= 2) continue;
            int col = (a << 24) | 0x0A0306;
            int x0 = i * edgeX / strips;
            int x1 = Math.max(x0 + 1, (i + 1) * edgeX / strips);
            g.fill(RenderType.guiOverlay(), x0, 0, x1, h, col);
            g.fill(RenderType.guiOverlay(), w - x1, 0, w - x0, h, col);
        }

        // 四边细红警戒线（每次声呐 Ping 亮起）
        int rimA = Math.round((68 + 85 * pingBurst + 45 * warnT) * alpha);
        int rimCol = (Math.min(220, rimA) << 24) | 0xC42028;
        g.fill(RenderType.guiOverlay(), 0, 0, w, 1, rimCol);
        g.fill(RenderType.guiOverlay(), 0, h - 1, w, h, rimCol);
        g.fill(RenderType.guiOverlay(), 0, 0, 1, h, rimCol);
        g.fill(RenderType.guiOverlay(), w - 1, 0, w, h, rimCol);

        // 四角大型狙击锁定取景括号（强化“被全域雷达锁定”的心理压迫）
        int pad = 12;
        int len = 18;
        int cornerA = Math.round((110 + 75 * pingBurst) * alpha);
        int cornerCol = (Math.min(230, cornerA) << 24) | 0xE8383E;
        // 左上
        g.fill(RenderType.guiOverlay(), pad, pad, pad + len, pad + 2, cornerCol);
        g.fill(RenderType.guiOverlay(), pad, pad, pad + 2, pad + len, cornerCol);
        // 右上
        g.fill(RenderType.guiOverlay(), w - pad - len, pad, w - pad, pad + 2, cornerCol);
        g.fill(RenderType.guiOverlay(), w - pad - 2, pad, w - pad, pad + len, cornerCol);
        // 左下
        g.fill(RenderType.guiOverlay(), pad, h - pad - 2, pad + len, h - pad, cornerCol);
        g.fill(RenderType.guiOverlay(), pad, h - pad - len, pad + 2, h - pad, cornerCol);
        // 右下
        g.fill(RenderType.guiOverlay(), w - pad - len, h - pad - 2, w - pad, h - pad, cornerCol);
        g.fill(RenderType.guiOverlay(), w - pad - 2, h - pad - len, w - pad, h - pad, cornerCol);

        // 极轻缓速自上而下激光扫描线（随每圈雷达脉冲扫过整个视野，不挡视野又有强压迫感）
        int scanY = Math.round(sweepPhase * h);
        int scanA = Math.round(32 * alpha * (1.0f - Math.abs(sweepPhase - 0.5f) * 1.4f));
        if (scanA > 3) {
            g.fill(RenderType.guiOverlay(), 0, scanY, w, scanY + 1, (scanA << 24) | 0xFF4242);
            int trailA = Math.max(2, scanA / 3);
            g.fill(RenderType.guiOverlay(), 0, Math.max(0, scanY - 6), w, scanY, (trailA << 24) | 0xFF2B2B);
        }
    }

    /** 在局部坐标系 (0,0) 四角绘制战术取景括号 */
    private static void drawTacticalCornerBrackets(GuiGraphics g, int r, int len, float alpha,
            float tr, float tg, float tb) {
        int a = Math.round(190 * alpha);
        if (a <= 6) return;
        int rgb = (Math.round(tr * 255) << 16) | (Math.round(tg * 255) << 8) | Math.round(tb * 255);
        int col = (a << 24) | rgb;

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

            float alpha0 = maxAlpha * (1.0f - t0) * (1.0f - t0);
            float alpha1 = maxAlpha * (1.0f - t1) * (1.0f - t1);
            float centerAlpha = (alpha0 + alpha1) * 0.30f;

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
        int segs = radius > 8.0f ? 48 : 16;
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
