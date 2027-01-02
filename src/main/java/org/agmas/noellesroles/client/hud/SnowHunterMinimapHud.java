package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.renderer.SnowHunterRadarLockRenderer;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent;
import org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity;
import org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterPlayerComponent;
import org.agmas.noellesroles.packet.SnowHunterMinimapScanS2CPacket;
import org.agmas.noellesroles.packet.SnowHunterRadarLockS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 雪原猎手常驻左下角战地风格高精战术圆形小地图雷达 HUD。
 * <ul>
 *     <li>多层极地战术仪外壳：微光底晕 + 精密 36 刻度盘 + 缓速旋转机械外环 + 四角战术取景括号；</li>
 *     <li>多层径向深海渐变内盘 + 8 向极坐标测距网格 + 战地双层视锥边界 + 旋转 N/E/S/W 方位标；</li>
 *     <li>每 5 秒发射双层声呐扩散波（炽白冰青前沿 + 渐变光带 + 二次回波），扫过目标瞬间以红框锁标点亮；</li>
 *     <li>按相对高度区分红色标记：上方正三角 ▲、脚下倒三角 ▼、同水平面圆形 ●；</li>
 *     <li>底部同步显示量程、4 档解锁进度条与下次扫描倒计时。</li>
 * </ul>
 */
public final class SnowHunterMinimapHud {

    private static final float RADAR_RADIUS = 50.0f;
    private static final float USABLE_RADIUS = 43.0f;
    private static final long DEFAULT_SCAN_PERIOD_MS = 5000L;
    private static final long WAVE_DURATION_MS = 1200L;
    private static final double HEIGHT_THRESHOLD = 2.2;
    private static final int RING_SEGMENTS = 72;

    private record CachedBlip(double x, double y, double z, float revealFrac, byte colorCode) {
    }

    private static final List<CachedBlip> cachedBlips = new ArrayList<>();
    private static long lastScanMs = 0L;
    private static int scanRangeBlocks = SnowHunterPlayerComponent.RADAR_RANGES[0];
    private static long activeScanPeriodMs = DEFAULT_SCAN_PERIOD_MS;

    private SnowHunterMinimapHud() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SnowHunterMinimapScanS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> handleScanPacket(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        OnGameFinishedClient.EVENT.register(SnowHunterMinimapHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void handleScanPacket(SnowHunterMinimapScanS2CPacket payload) {
        if (payload.rangeBlocks() <= 0) {
            clear();
            return;
        }
        lastScanMs = Util.getMillis();
        scanRangeBlocks = payload.rangeBlocks();
        activeScanPeriodMs = payload.intervalTicks() > 0
                ? payload.intervalTicks() * 50L
                : DEFAULT_SCAN_PERIOD_MS;
        cachedBlips.clear();
        double ox = payload.originX();
        double oz = payload.originZ();
        double invRange = 1.0 / Math.max(1.0, (double) scanRangeBlocks);
        for (SnowHunterMinimapScanS2CPacket.Blip b : payload.blips()) {
            double dx = b.x() - ox;
            double dz = b.z() - oz;
            float distFrac = (float) Mth.clamp(Math.sqrt(dx * dx + dz * dz) * invRange, 0.02, 1.0);
            cachedBlips.add(new CachedBlip(b.x(), b.y(), b.z(), distFrac, b.colorCode()));
        }
    }

    public static void clear() {
        cachedBlips.clear();
        lastScanMs = 0L;
        scanRangeBlocks = SnowHunterPlayerComponent.RADAR_RANGES[0];
        activeScanPeriodMs = DEFAULT_SCAN_PERIOD_MS;
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            if (!cachedBlips.isEmpty() || lastScanMs != 0L) {
                clear();
            }
            return;
        }
        if (!SREClient.isPlayerAliveAndInSurvival()) {
            return;
        }
        // 警卫/平民阵营玩家准星瞄准无线电雷达时显示拆毁提示
        renderRadarCrosshairHint(g, mc, self);
        if (!SREClient.gameComponent.isRole(self, ModRoles.SNOW_HUNTER)) {
            return;
        }

        SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(self).orElse(null);
        int activeRange = comp != null ? comp.getRadarRange() : scanRangeBlocks;
        int activeTier = comp != null ? comp.radarTier : 0;
        int unlockedTier = comp != null ? comp.radarMaxUnlockedTier : 0;
        // 当前已扫描的红点仍按上一次实际扫描量程映射，等待下次 5 秒扫描后再切换新量程
        int effectiveRange = Math.max(1, scanRangeBlocks > 0 ? scanRangeBlocks : activeRange);

        long now = Util.getMillis();
        int screenH = g.guiHeight();
        float cx = 18.0f + RADAR_RADIUS;
        float cy = screenH - 28.0f - RADAR_RADIUS;

        // 未部署无线电雷达：显示黄字 "No Connection"；被黑客黑入或距雷达超出 150 格：显示红字 "SIGNAL LOST"
        boolean radarDeployed = comp != null && comp.isRadarDeployed();
        if (!radarDeployed) {
            if (!cachedBlips.isEmpty() || lastScanMs != 0L) {
                cachedBlips.clear();
                lastScanMs = 0L;
            }
            renderNoConnectionRadar(g, mc, cx, cy, now, activeRange, activeTier, unlockedTier);
            return;
        }
        double radarDistNow = comp.getDistanceToDeployedRadar(self);
        boolean hacked = BlackkePlayerComponent.isHacked(self);
        boolean outOfRange = comp.isRadarOutOfRange(self);
        if (hacked || outOfRange) {
            if (!cachedBlips.isEmpty() || lastScanMs != 0L) {
                cachedBlips.clear();
                lastScanMs = 0L;
            }
            renderSignalLostRadar(g, mc, cx, cy, now, activeRange, activeTier, unlockedTier, radarDistNow, outOfRange);
            return;
        }

        // 雷达锁定技能激活期间：左下角雷达无缝切换为高速声呐锁定联动模式（替代原顶部雷达动画）
        boolean radarLockActive = (comp != null && comp.isSkillActive()) || SnowHunterRadarHud.isSelfLockActive();
        if (radarLockActive) {
            renderRadarLockMinimap(g, mc, self, comp, cx, cy, now, activeRange, activeTier, unlockedTier);
            return;
        }

        long scanPeriodMs = lastScanMs > 0L
                ? Math.max(1000L, activeScanPeriodMs)
                : Math.max(1000L, (comp != null ? comp.currentScanIntervalTicks : SnowHunterPlayerComponent.MINIMAP_SCAN_INTERVAL_NEAR) * 50L);
        long elapsed = lastScanMs > 0L ? Math.max(0L, now - lastScanMs) : scanPeriodMs;
        float cycleFrac = Mth.clamp(elapsed / (float) scanPeriodMs, 0.0f, 1.0f);
        float waveFrac = lastScanMs > 0L ? Mth.clamp(elapsed / (float) WAVE_DURATION_MS, 0.0f, 1.0f) : 1.0f;
        boolean waveActive = lastScanMs > 0L && elapsed < WAVE_DURATION_MS;
        float waveFlash = waveActive ? (1.0f - waveFrac) * (1.0f - waveFrac) : 0.0f;
        float remainingSec = lastScanMs > 0L
                ? Math.max(0.0f, (scanPeriodMs - Math.min(elapsed, scanPeriodMs)) / 1000.0f)
                : 0.0f;
        double radarDist = comp != null ? comp.getDistanceToDeployedRadar(self) : -1.0D;
        int periodSec = Math.max(1, Math.round(scanPeriodMs / 1000.0f));

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        Matrix4f matrix = g.pose().last().pose();

        // 1. 外围冰青微光氛围晕 + 装甲倒角金属外壳
        drawFilledDisc(matrix, RADAR_RADIUS + 8.0f, 0.16f, 0.62f, 0.82f, 0.10f + 0.14f * waveFlash);
        drawFilledDisc(matrix, RADAR_RADIUS + 4.4f, 0.02f, 0.05f, 0.08f, 0.78f);

        // 2. 多层径向渐变战术深海盘面（中心微亮极地青灰，外缘深邃午夜蓝，避免平涂感）
        drawFilledDisc(matrix, RADAR_RADIUS + 0.4f, 0.03f, 0.06f, 0.10f, 0.90f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.82f, 0.05f, 0.11f, 0.16f, 0.50f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.54f, 0.07f, 0.17f, 0.24f, 0.36f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.26f, 0.11f, 0.25f, 0.34f, 0.24f);

        // 3. 轻柔背景环境微扫光束（让雷达盘面在 5 秒等待期内始终富有战术生命力）
        float ambientAngle = -Mth.HALF_PI + ((now % 6400L) / 6400.0f) * Mth.TWO_PI;
        drawSweepSector(matrix, RADAR_RADIUS - 1.2f, ambientAngle, (float) Math.toRadians(34.0),
                0.30f, 0.82f, 0.98f, 0.10f);

        // 4. 战地风格双层视角扇形锥（柔光扇区 + 左右锐利视野边界线）
        float fovRad = (float) Math.toRadians(68.0);
        drawFovCone(matrix, RADAR_RADIUS - 1.5f, fovRad, 0.34f, 0.86f, 1.00f, 0.16f);
        float leftFovAngle = -Mth.HALF_PI - fovRad * 0.5f;
        float rightFovAngle = -Mth.HALF_PI + fovRad * 0.5f;
        drawLine(matrix, 0.0f, 0.0f,
                Mth.cos(leftFovAngle) * (RADAR_RADIUS - 2.0f), Mth.sin(leftFovAngle) * (RADAR_RADIUS - 2.0f),
                0.70f, 0.50f, 0.90f, 1.00f, 0.28f);
        drawLine(matrix, 0.0f, 0.0f,
                Mth.cos(rightFovAngle) * (RADAR_RADIUS - 2.0f), Mth.sin(rightFovAngle) * (RADAR_RADIUS - 2.0f),
                0.70f, 0.50f, 0.90f, 1.00f, 0.28f);

        // 5. 三重精密测距同心圆 + 8 向极坐标基准网
        drawCircularRing(matrix, USABLE_RADIUS * 0.33f - 0.35f, USABLE_RADIUS * 0.33f + 0.35f,
                0.0f, 1.0f, 0.36f, 0.78f, 0.92f, 0.24f);
        drawCircularRing(matrix, USABLE_RADIUS * 0.66f - 0.35f, USABLE_RADIUS * 0.66f + 0.35f,
                0.0f, 1.0f, 0.36f, 0.78f, 0.92f, 0.30f);
        drawCircularRing(matrix, USABLE_RADIUS - 0.32f, USABLE_RADIUS + 0.32f,
                0.0f, 1.0f, 0.40f, 0.84f, 0.96f, 0.20f);

        // 主十字轴 + 45° 斜轴
        drawLine(matrix, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f, 0.0f,
                0.55f, 0.38f, 0.80f, 0.94f, 0.22f);
        drawLine(matrix, 0.0f, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f,
                0.55f, 0.38f, 0.80f, 0.94f, 0.22f);
        float diagR = (RADAR_RADIUS - 5.0f) * 0.7071f;
        drawLine(matrix, -diagR, -diagR, diagR, diagR, 0.45f, 0.34f, 0.74f, 0.88f, 0.11f);
        drawLine(matrix, -diagR, diagR, diagR, -diagR, 0.45f, 0.34f, 0.74f, 0.88f, 0.11f);

        // 6. 36 方向精密刻度环（每 10° 细刻、30° 中刻、90° 粗刻）
        for (int i = 0; i < 36; i++) {
            float angle = (i / 36.0f) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            boolean cardinal = (i % 9 == 0);
            boolean medium = (i % 3 == 0);
            float rIn = cardinal ? RADAR_RADIUS - 4.4f : (medium ? RADAR_RADIUS - 2.9f : RADAR_RADIUS - 1.6f);
            float thick = cardinal ? 1.05f : (medium ? 0.65f : 0.45f);
            float alpha = cardinal ? 0.78f : (medium ? 0.42f : 0.22f);
            drawLine(matrix, cos * rIn, sin * rIn, cos * (RADAR_RADIUS - 0.3f), sin * (RADAR_RADIUS - 0.3f),
                    thick, 0.48f, 0.88f, 1.00f, alpha);
        }

        // 双层内/外金属边框
        drawCircularRing(matrix, RADAR_RADIUS - 0.95f, RADAR_RADIUS + 0.55f,
                0.0f, 1.0f, 0.40f, 0.86f, 1.00f, 0.78f + 0.20f * waveFlash);
        drawCircularRing(matrix, RADAR_RADIUS + 3.6f, RADAR_RADIUS + 4.3f,
                0.0f, 1.0f, 0.24f, 0.56f, 0.70f, 0.48f);

        // 7. 逆时针缓速旋转的四段机械外环（专业光学战术仪质感）
        float mechPhase = 1.0f - ((now % 14000L) / 14000.0f);
        for (int k = 0; k < 4; k++) {
            float s0 = (mechPhase + k * 0.25f) % 1.0f;
            float s1 = s0 + 0.12f;
            if (s1 <= 1.0f) {
                drawCircularRing(matrix, RADAR_RADIUS + 4.7f, RADAR_RADIUS + 5.7f,
                        s0, s1, 0.42f, 0.86f, 1.00f, 0.38f + 0.24f * waveFlash);
            } else {
                drawCircularRing(matrix, RADAR_RADIUS + 4.7f, RADAR_RADIUS + 5.7f,
                        s0, 1.0f, 0.42f, 0.86f, 1.00f, 0.38f + 0.24f * waveFlash);
                drawCircularRing(matrix, RADAR_RADIUS + 4.7f, RADAR_RADIUS + 5.7f,
                        0.0f, s1 - 1.0f, 0.42f, 0.86f, 1.00f, 0.38f + 0.24f * waveFlash);
            }
        }

        // 8. 嵌入式 5 秒扫描充能进度槽与高光弧
        drawCircularRing(matrix, RADAR_RADIUS + 1.3f, RADAR_RADIUS + 3.0f,
                0.0f, 1.0f, 0.06f, 0.14f, 0.20f, 0.76f);
        float progressFrac = 1.0f - cycleFrac;
        if (progressFrac > 0.004f) {
            drawCircularRing(matrix, RADAR_RADIUS + 1.45f, RADAR_RADIUS + 2.85f,
                    0.0f, progressFrac, 0.36f, 0.88f, 1.00f, 0.90f);
        }

        // 9. 双层高质感声呐扩散扫描波动画（主炽白前沿 + 冰青光带尾迹 + 二次回波）
        if (waveActive) {
            float waveR = easeOutQuad(waveFrac) * (RADAR_RADIUS - 0.8f);
            float fade = 1.0f - waveFrac;
            float ringAlpha = (0.16f + 0.84f * fade) * Mth.clamp(waveFrac * 6.0f, 0.0f, 1.0f);
            if (waveR > 1.2f) {
                float trailIn = Math.max(0.4f, waveR - 10.5f);
                drawCircularRingGradient(matrix, trailIn, waveR,
                        0.20f, 0.82f, 0.98f, 0.0f, ringAlpha * 0.34f);
                drawCircularRing(matrix, Math.max(0.4f, waveR - 1.55f), waveR,
                        0.0f, 1.0f, 0.82f, 0.98f, 1.00f, ringAlpha * 0.96f);
            }
            // 次级声呐余波
            if (waveFrac > 0.20f) {
                float echoFrac = (waveFrac - 0.20f) / 0.80f;
                float echoR = easeOutQuad(echoFrac) * (RADAR_RADIUS - 1.4f);
                float echoA = (1.0f - echoFrac) * (1.0f - echoFrac) * 0.36f;
                if (echoR > 1.5f && echoA > 0.01f) {
                    drawCircularRing(matrix, Math.max(0.4f, echoR - 0.95f), echoR,
                            0.0f, 1.0f, 0.38f, 0.86f, 1.00f, echoA);
                }
            }
        }

        // 10. 旋转四向罗盘底座（N / E / S / W 随玩家朝向精准旋转）
        float yawRad = (float) Math.toRadians(self.getYRot());
        float sinYaw = Mth.sin(yawRad);
        float cosYaw = Mth.cos(yawRad);
        float compassR = RADAR_RADIUS - 7.0f;
        // N: (0, -1) -> (sinYaw, cosYaw)
        float northX = sinYaw * compassR;
        float northY = cosYaw * compassR;
        float southX = -northX;
        float southY = -northY;
        // E: (+1, 0) -> right = -cosYaw, forward = -sinYaw -> screenY = +sinYaw
        float eastX = -cosYaw * compassR;
        float eastY = sinYaw * compassR;
        float westX = -eastX;
        float westY = -eastY;

        // 北向醒目战术徽章底盘
        drawFilledDiscAt(matrix, northX, northY, 5.2f, 0.05f, 0.13f, 0.19f, 0.92f);
        drawCircularRingAt(matrix, northX, northY, 4.4f, 5.2f, 0.44f, 0.90f, 1.00f, 0.78f);

        // 11. 扫描波命中的红色目标点（按相对高度：上方 ▲、脚下 ▼、同平面 ●）
        double selfX = self.getX();
        double selfY = self.getY();
        double selfZ = self.getZ();
        int visibleCount = 0;
        if (lastScanMs > 0L && elapsed <= scanPeriodMs + 400L) {
            long fadeStartMs = Math.max(WAVE_DURATION_MS, scanPeriodMs - 750L);
            float cycleFade = elapsed < fadeStartMs
                    ? 1.0f
                    : Mth.clamp(1.0f - (elapsed - fadeStartMs) / 950.0f, 0.22f, 1.0f);
            float waveRadiusFrac = waveActive ? easeOutQuad(waveFrac) : 1.0f;

            for (CachedBlip blip : cachedBlips) {
                if (waveActive && waveRadiusFrac < blip.revealFrac()) {
                    continue;
                }
                double dx = blip.x() - selfX;
                double dz = blip.z() - selfZ;
                double forward = dx * (-sinYaw) + dz * cosYaw;
                double right = dx * (-cosYaw) + dz * (-sinYaw);

                float sx = (float) (right / effectiveRange) * USABLE_RADIUS;
                float sy = (float) (-forward / effectiveRange) * USABLE_RADIUS;
                float maxR = RADAR_RADIUS - 3.0f;
                if (sx * sx + sy * sy > maxR * maxR) {
                    continue;
                }
                visibleCount++;

                // 估算波峰掠过该目标的时间，制造爆闪 + 阵营色框锁标反馈
                float approxRevealWaveT = 1.0f - Mth.sqrt(Math.max(0.0f, 1.0f - blip.revealFrac()));
                long revealTimeMs = (long) (approxRevealWaveT * WAVE_DURATION_MS);
                long sinceReveal = Math.max(0L, elapsed - revealTimeMs);
                float pingT = sinceReveal < 420L ? (1.0f - sinceReveal / 420.0f) : 0.0f;
                float alpha = cycleFade;

                // 阵营配色：杀手阵营红色 / 杀手中立紫色 / 其他绿色
                float baseR, baseG, baseB;
                int bracketRgb;
                if (blip.colorCode() == SnowHunterMinimapScanS2CPacket.COLOR_KILLER_RED) {
                    baseR = 1.00f; baseG = 0.16f; baseB = 0.18f; bracketRgb = 0xFF3A40;
                } else if (blip.colorCode() == SnowHunterMinimapScanS2CPacket.COLOR_NEUTRAL_KILLER_PURPLE) {
                    baseR = 0.80f; baseG = 0.34f; baseB = 1.00f; bracketRgb = 0xCC58FF;
                } else {
                    baseR = 0.22f; baseG = 0.95f; baseB = 0.46f; bracketRgb = 0x42F57E;
                }

                // 柔和阵营色外晕
                drawFilledDiscAt(matrix, sx, sy, 4.6f + 1.4f * pingT,
                        baseR, baseG, baseB, (0.24f + 0.30f * pingT) * alpha);

                if (pingT > 0.01f) {
                    float pingR = 3.2f + (1.0f - pingT) * 6.5f;
                    drawCircularRingAt(matrix, sx, sy, Math.max(0.5f, pingR - 0.9f), pingR,
                            Math.min(1.0f, baseR + 0.15f), Math.min(1.0f, baseG + 0.15f), Math.min(1.0f, baseB + 0.15f),
                            0.85f * pingT);
                    // 四角微型锁定框
                    int lx = Math.round(sx);
                    int ly = Math.round(sy);
                    int br = Math.round(3.6f + pingT * 2.2f);
                    int ba = Math.round(220 * pingT);
                    int bCol = (ba << 24) | bracketRgb;
                    g.fill(RenderType.guiOverlay(), lx - br, ly - br, lx - br + 2, ly - br + 1, bCol);
                    g.fill(RenderType.guiOverlay(), lx - br, ly - br, lx - br + 1, ly - br + 2, bCol);
                    g.fill(RenderType.guiOverlay(), lx + br - 1, ly - br, lx + br + 1, ly - br + 1, bCol);
                    g.fill(RenderType.guiOverlay(), lx + br, ly - br, lx + br + 1, ly - br + 2, bCol);
                    g.fill(RenderType.guiOverlay(), lx - br, ly + br, lx - br + 2, ly + br + 1, bCol);
                    g.fill(RenderType.guiOverlay(), lx - br, ly + br - 1, lx - br + 1, ly + br + 1, bCol);
                    g.fill(RenderType.guiOverlay(), lx + br - 1, ly + br, lx + br + 1, ly + br + 1, bCol);
                    g.fill(RenderType.guiOverlay(), lx + br, ly + br - 1, lx + br + 1, ly + br + 1, bCol);
                }

                double dy = blip.y() - selfY;
                float blipR = Mth.lerp(pingT * 0.48f, baseR, 1.0f);
                float blipG = Mth.lerp(pingT * 0.48f, baseG, 1.0f);
                float blipB = Mth.lerp(pingT * 0.48f, baseB, 1.0f);
                float coreR = Mth.lerp(0.65f, baseR, 1.0f);
                float coreG = Mth.lerp(0.65f, baseG, 1.0f);
                float coreB = Mth.lerp(0.65f, baseB, 1.0f);

                if (dy > HEIGHT_THRESHOLD) {
                    // 目标在上方：阵营色正三角 ▲
                    drawTriangle(matrix, sx, sy, 4.1f, true, 0.04f, 0.06f, 0.08f, 0.88f * alpha);
                    drawTriangle(matrix, sx, sy, 3.1f, true, blipR, blipG, blipB, 0.99f * alpha);
                    drawFilledDiscAt(matrix, sx, sy + 0.35f, 0.85f, coreR, coreG, coreB, 0.82f * alpha);
                } else if (dy < -HEIGHT_THRESHOLD) {
                    // 目标在脚下：阵营色倒三角 ▼
                    drawTriangle(matrix, sx, sy, 4.1f, false, 0.04f, 0.06f, 0.08f, 0.88f * alpha);
                    drawTriangle(matrix, sx, sy, 3.1f, false, blipR, blipG, blipB, 0.99f * alpha);
                    drawFilledDiscAt(matrix, sx, sy - 0.35f, 0.85f, coreR, coreG, coreB, 0.82f * alpha);
                } else {
                    // 同水平面：阵营色圆形 ●
                    drawFilledDiscAt(matrix, sx, sy, 3.3f, 0.04f, 0.06f, 0.08f, 0.86f * alpha);
                    drawFilledDiscAt(matrix, sx, sy, 2.4f, blipR, blipG, blipB, 0.99f * alpha);
                    drawFilledDiscAt(matrix, sx, sy, 0.85f, coreR, coreG, coreB, 0.82f * alpha);
                }
            }
        }

        // 12. 中心自身前向战术箭头（带暗色描边与柔和极光核）
        drawFilledDisc(matrix, 5.2f, 0.35f, 0.88f, 1.00f, 0.18f);
        drawPlayerChevron(matrix, 4.9f, 0.03f, 0.08f, 0.12f, 0.94f);
        drawPlayerChevron(matrix, 3.6f, 0.90f, 0.98f, 1.00f, 1.00f);

        // 13. 雷达仪外围四角极地冰青战术括号（与右下角技能卡片风格统一）
        drawCornerBrackets(g, Math.round(RADAR_RADIUS + 6.5f), 8, 0.86f + 0.14f * waveFlash);

        g.pose().popPose();

        // 14. 绘制四向罗盘文字（N 冰青高亮，E/S/W 精致暗青）
        drawCenteredGlyph(g, mc, "N", cx + northX, cy + northY, 0xFF9DF2FF, true);
        drawCenteredGlyph(g, mc, "E", cx + eastX, cy + eastY, 0x996EB6CC, false);
        drawCenteredGlyph(g, mc, "S", cx + southX, cy + southY, 0x996EB6CC, false);
        drawCenteredGlyph(g, mc, "W", cx + westX, cy + westY, 0x996EB6CC, false);

        // 15. 顶部遥测信息铭牌：Wi-Fi 信号图标 + 实时距雷达格数 + 当前扫描周期（5s / 7s / 10s）
        int signalLevel = comp != null ? comp.getRadarSignalLevel(self) : 3;
        renderRadarTelemetryHeader(g, mc, cx, cy, now, waveActive, false, radarDist, periodSec, signalLevel);

        // 16. 底部精致遥测信息栏（量程 + 4 档能量格 + 下次扫描倒计时 + 侦测人数）
        String rangeText = activeRange + "m";
        String timerText = waveActive
                ? "···"
                : String.format(Locale.ROOT, "%.1fs", remainingSec);
        int rangeW = mc.font.width(rangeText);
        int timerW = mc.font.width(timerText);
        int tierCount = SnowHunterPlayerComponent.RADAR_RANGES.length;
        int tiersW = tierCount * 6 - 2;
        int pillW = Math.max(rangeW + tiersW + timerW + 24, 96);
        int pillH = 14;
        int pillX = Math.round(cx) - pillW / 2;
        int pillY = Math.round(cy + RADAR_RADIUS + 5.5f);

        // 深蓝战术玻璃底座 + 上下描边 + 左右高亮竖条
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, 0xD207111A);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, 0xBB56D8F8);
        g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, 0x77368CA8);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + 2, pillY + pillH, 0xDD62E4FF);
        g.fill(RenderType.guiOverlay(), pillX + pillW - 2, pillY, pillX + pillW, pillY + pillH, 0xDD62E4FF);

        // 左侧量程
        g.drawString(mc.font, rangeText, pillX + 5, pillY + 3, 0xFFF0FBFF, true);

        // 中部 4 档分段条
        int tierStartX = pillX + 5 + rangeW + (pillW - 10 - rangeW - timerW - tiersW) / 2;
        int tierY = pillY + 5;
        for (int i = 0; i < tierCount; i++) {
            int bx = tierStartX + i * 6;
            int barCol;
            if (i <= activeTier) {
                barCol = 0xFF60E8FF; // 当前生效档位
            } else if (i <= unlockedTier) {
                barCol = 0xFF2B6F85; // 已解锁但主动缩小
            } else {
                barCol = 0x48384D5C; // 未解锁
            }
            g.fill(RenderType.guiOverlay(), bx, tierY, bx + 4, tierY + 4, barCol);
        }

        // 右侧扫描倒计时
        g.drawString(mc.font, timerText, pillX + pillW - timerW - 5, pillY + 3,
                waveActive ? 0xFFFFFFFF : 0xFF8CDDF4, false);

        // 若当前侦测到目标，在圆盘右上外缘点亮紧凑红点计数徽章（避开顶部遥测铭牌）
        if (visibleCount > 0) {
            String cntText = String.valueOf(visibleCount);
            int badgeW = mc.font.width(cntText) + 11;
            int badgeX = Math.round(cx + RADAR_RADIUS - badgeW + 10.0f);
            int badgeY = Math.round(cy - RADAR_RADIUS + 2.0f);
            g.fill(RenderType.guiOverlay(), badgeX, badgeY, badgeX + badgeW, badgeY + 10, 0xCC1B0609);
            g.fill(RenderType.guiOverlay(), badgeX, badgeY, badgeX + badgeW, badgeY + 1, 0xCCFF4248);
            g.fill(RenderType.guiOverlay(), badgeX + 3, badgeY + 3, badgeX + 6, badgeY + 6, 0xFFFF3438);
            g.drawString(mc.font, cntText, badgeX + 8, badgeY + 1, 0xFFFFD8D8, false);
        }
    }

    private static void drawCenteredGlyph(GuiGraphics g, Minecraft mc, String glyph,
            float x, float y, int color, boolean shadow) {
        int gx = Math.round(x) - mc.font.width(glyph) / 2;
        int gy = Math.round(y) - 4;
        g.drawString(mc.font, glyph, gx, gy, color, shadow);
    }

    /**
     * 绘制雷达圆盘顶部的实时遥测铭牌：
     * 左侧展示类 Wi-Fi 信号等级图标（3格≤50m / 2格50~100m / 1格100~150m / 0格失联），
     * 右侧展示「距雷达 XXm | 周期 Ns」（雷达锁定时额外提示 LOCK）。
     */
    private static void renderRadarTelemetryHeader(GuiGraphics g, Minecraft mc,
            float cx, float cy, long now, boolean flashActive, boolean lockMode,
            double radarDist, int periodSec, int signalLevel) {
        int distInt = radarDist >= 0.0D ? (int) Math.round(radarDist) : 0;
        String distText = "距雷达 " + distInt + "m";
        String sepText = " | ";
        String periodText = lockMode ? ("LOCK · " + periodSec + "s") : ("周期 " + periodSec + "s");

        int distColor;
        if (signalLevel <= 0) {
            distColor = 0xFFFF464E;
        } else if (signalLevel >= 3) {
            distColor = 0xFF7BE8FF;
        } else if (signalLevel == 2) {
            distColor = 0xFFFFD466;
        } else {
            distColor = 0xFFFF8855;
        }
        int periodColor = lockMode ? 0xFFFFD89A : (flashActive ? 0xFFFFFFFF : 0xFFB8EEFF);

        int wifiSlotW = 14;
        int distW = mc.font.width(distText);
        int sepW = mc.font.width(sepText);
        int periodW = mc.font.width(periodText);
        int pillW = wifiSlotW + distW + sepW + periodW + 10;
        int pillH = 12;
        int pillX = Math.max(4, Math.round(cx) - pillW / 2);
        int pillY = Math.round(cy - RADAR_RADIUS - 16.0f);

        int bgCol = lockMode ? 0xD41B0709 : 0xCC07111A;
        int topBorder = lockMode ? 0xDDFF5A42 : 0xBB4ECDF0;
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, bgCol);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, topBorder);
        g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH,
                lockMode ? 0x66B8382A : 0x662B6F85);

        // 左侧类 Wi-Fi 信号强度图标
        drawWifiSignalIcon(g, pillX + 8.5f, pillY + 9.4f, signalLevel, flashActive);

        int tx = pillX + wifiSlotW + 4;
        int ty = pillY + 2;
        g.drawString(mc.font, distText, tx, ty, distColor, false);
        g.drawString(mc.font, sepText, tx + distW, ty, 0x886E8898, false);
        g.drawString(mc.font, periodText, tx + distW + sepW, ty, periodColor, false);
    }

    /**
     * 绘制矢量 Wi-Fi 扇形信号等级图标（底部圆点 + 3 级同心上扬弧线；0 级时带红色斜杠断连标记）。
     *
     * @param baseX 图标底部圆点中心 X
     * @param baseY 图标底部圆点中心 Y
     * @param level 信号等级：3=满格(≤50m), 2=中格(50~100m), 1=弱格(100~150m), 0=失联(>150m或黑入)
     */
    private static void drawWifiSignalIcon(GuiGraphics g, float baseX, float baseY, int level, boolean flash) {
        float activeR, activeG, activeB;
        if (level >= 3) {
            activeR = 0.36f; activeG = 0.92f; activeB = 1.00f; // 满格：冰青
        } else if (level == 2) {
            activeR = 1.00f; activeG = 0.83f; activeB = 0.38f; // 中格：琥珀黄
        } else if (level == 1) {
            activeR = 1.00f; activeG = 0.52f; activeB = 0.30f; // 弱格：橙红
        } else {
            activeR = 1.00f; activeG = 0.24f; activeB = 0.28f; // 断连：警报红
        }
        if (flash && level > 0) {
            activeR = Mth.lerp(0.45f, activeR, 1.0f);
            activeG = Mth.lerp(0.45f, activeG, 1.0f);
            activeB = Mth.lerp(0.45f, activeB, 1.0f);
        }

        g.pose().pushPose();
        g.pose().translate(baseX, baseY, 0.0f);
        Matrix4f mat = g.pose().last().pose();

        // 底部信号发射点
        if (level > 0) {
            drawFilledDiscAt(mat, 0.0f, 0.0f, 1.15f, activeR, activeG, activeB, 0.98f);
        } else {
            drawFilledDiscAt(mat, 0.0f, 0.0f, 1.10f, 0.85f, 0.20f, 0.24f, 0.45f);
        }

        // 3 级上扬扇形弧（居中于 -90°，展开 ±46°）
        float[] radii = { 2.75f, 4.75f, 6.75f };
        for (int i = 0; i < 3; i++) {
            boolean lit = level >= (i + 1);
            float r = lit ? activeR : (level == 0 ? 0.85f : 0.45f);
            float gr = lit ? activeG : (level == 0 ? 0.20f : 0.56f);
            float b = lit ? activeB : (level == 0 ? 0.24f : 0.65f);
            float a = lit ? 0.96f : 0.26f;
            drawWifiArc(mat, radii[i] - 0.55f, radii[i] + 0.55f, r, gr, b, a);
        }

        // 0 级断连：红色斜杠穿过 Wi-Fi 图标
        if (level <= 0) {
            drawLine(mat, -4.6f, -6.4f, 4.6f, 0.9f, 1.15f, 1.00f, 0.22f, 0.26f, 0.96f);
        }

        g.pose().popPose();
    }

    /** 绘制向上开口的 Wi-Fi 扇形弧段（角度区间 [-136°, -44°]）。 */
    private static void drawWifiArc(Matrix4f matrix, float innerR, float outerR,
            float r, float g, float b, float a) {
        if (a <= 0.005f || outerR <= innerR) {
            return;
        }
        int segs = 12;
        float startAng = (float) Math.toRadians(-136.0);
        float endAng = (float) Math.toRadians(-44.0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segs; i++) {
            float t = i / (float) segs;
            float ang = Mth.lerp(t, startAng, endAng);
            float cos = Mth.cos(ang);
            float sin = Mth.sin(ang);
            buf.addVertex(matrix, cos * outerR, sin * outerR, 0.0f).setColor(r, g, b, a);
            buf.addVertex(matrix, cos * innerR, sin * innerR, 0.0f).setColor(r, g, b, a);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /**
     * 当警卫/平民阵营玩家用准星瞄准无线电雷达实体时，在准星下方显示拆毁提示。
     */
    private static void renderRadarCrosshairHint(GuiGraphics g, Minecraft mc, LocalPlayer self) {
        if (mc.screen != null || SREClient.gameComponent == null) {
            return;
        }
        var role = SREClient.gameComponent.getRole(self);
        if (role == null) {
            return;
        }
        boolean isGoodTeam = role.isInnocent() || role.isVigilanteTeam();
        if (!isGoodTeam || role.canUseKiller() || role.isNeutralForKiller()) {
            return;
        }
        if (!isAimingAtRadioRadar(mc, self, 6.5D)) {
            return;
        }
        Component hint = Component.translatable("hud.noellesroles.snow_hunter.radar_crosshair_hint");
        int textW = mc.font.width(hint);
        int padX = 7;
        int padY = 3;
        int boxW = textW + padX * 2;
        int boxH = mc.font.lineHeight + padY * 2;
        int bx = (g.guiWidth() - boxW) / 2;
        int by = g.guiHeight() / 2 + 16;

        g.fill(RenderType.guiOverlay(), bx, by, bx + boxW, by + boxH, 0xC60A1018);
        g.fill(RenderType.guiOverlay(), bx, by, bx + boxW, by + 1, 0xDDFFB84D);
        g.fill(RenderType.guiOverlay(), bx, by + boxH - 1, bx + boxW, by + boxH, 0x77FFB84D);
        g.drawString(mc.font, hint, bx + padX, by + padY, 0xFFFFE5A0, true);
    }

    private static boolean isAimingAtRadioRadar(Minecraft mc, LocalPlayer self, double maxRange) {
        if (mc.crosshairPickEntity instanceof RadioRadarEntity radar && !radar.isRemoved()) {
            return true;
        }
        if (mc.level == null) {
            return false;
        }
        Vec3 eye = self.getEyePosition(1.0F);
        Vec3 look = self.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(maxRange));
        HitResult blockHit = mc.level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
        double reachSq = maxRange * maxRange;
        if (blockHit.getType() != HitResult.Type.MISS) {
            reachSq = blockHit.getLocation().distanceToSqr(eye);
            end = blockHit.getLocation();
        }
        AABB box = self.getBoundingBox().expandTowards(look.scale(maxRange)).inflate(1.0D);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                self, eye, end, box,
                e -> e instanceof RadioRadarEntity && !e.isRemoved() && e.isPickable(),
                reachSq);
        return entityHit != null && entityHit.getEntity() instanceof RadioRadarEntity;
    }

    /**
     * 雷达锁定技能激活期间的左下角战术雷达联动演出：
     * <ul>
     *     <li>将原顶部雷达的 360° 绯红高速扫频扇面、1 秒同步脉冲冲击波、加速外环机械卡扣与倒计时整合至左下角雷达盘面；</li>
     *     <li>实时同步「雷达锁定」1 秒脉冲捕获的全图目标位置（按阵营着色：杀手红 / 杀手中立紫 / 其余绿；超出当前量程的目标吸附于边缘指示方向）。</li>
     * </ul>
     */
    private static void renderRadarLockMinimap(GuiGraphics g, Minecraft mc, LocalPlayer self,
            SnowHunterPlayerComponent comp, float cx, float cy, long now,
            int activeRange, int activeTier, int unlockedTier) {
        float remainingSec;
        float remainingFrac;
        float sweepPhase;
        long lockElapsedMs;
        if (SnowHunterRadarHud.isSelfLockActive()) {
            remainingSec = SnowHunterRadarHud.getSelfLockRemainingSec();
            remainingFrac = SnowHunterRadarHud.getSelfLockRemainingFrac();
            sweepPhase = SnowHunterRadarHud.getSelfLockSweepPhase();
            lockElapsedMs = SnowHunterRadarHud.getSelfLockElapsedMs();
        } else {
            int ticks = comp != null ? Math.max(0, comp.skillActiveTicks) : 0;
            remainingSec = ticks / 20.0f;
            remainingFrac = Mth.clamp(ticks / (float) SnowHunterPlayerComponent.SKILL_DURATION, 0.0f, 1.0f);
            sweepPhase = (now % 1250L) / 1250.0f;
            lockElapsedMs = Math.max(0L, (SnowHunterPlayerComponent.SKILL_DURATION - ticks) * 50L);
        }

        // 启动瞬间 160ms 微震颤反馈
        float shakeX = 0.0f;
        float shakeY = 0.0f;
        if (lockElapsedMs < 160L) {
            float decay = 1.0f - lockElapsedMs / 160.0f;
            shakeX = Mth.sin(lockElapsedMs * 0.16f) * 1.8f * decay;
            shakeY = Mth.cos(lockElapsedMs * 0.21f) * 1.4f * decay;
        }
        float rcx = cx + shakeX;
        float rcy = cy + shakeY;

        float warnT = Mth.clamp((2.5f - remainingSec) / 2.5f, 0.0f, 1.0f);
        float sweepAngle = -Mth.HALF_PI + sweepPhase * Mth.TWO_PI;
        long lastPulseMs = SnowHunterRadarLockRenderer.getLastPulseMs();
        long sincePulse = lastPulseMs > 0L ? Math.max(0L, now - lastPulseMs) : 9999L;
        float pulseFrac = sincePulse < 780L ? (sincePulse / 780.0f) : 1.0f;
        float pulseBurst = sincePulse < 320L ? (1.0f - sincePulse / 320.0f) * (1.0f - sincePulse / 320.0f) : 0.0f;

        // 配色：冷峻极地红金锁定态（最后 2.5s 进一步炽红化）
        float accentR = Mth.lerp(warnT, 0.98f, 1.00f);
        float accentG = Mth.lerp(warnT, 0.34f, 0.18f);
        float accentB = Mth.lerp(warnT, 0.26f, 0.22f);
        float gridR = Mth.lerp(warnT, 0.42f, 0.94f);
        float gridG = Mth.lerp(warnT, 0.84f, 0.34f);
        float gridB = Mth.lerp(warnT, 0.96f, 0.30f);

        g.pose().pushPose();
        g.pose().translate(rcx, rcy, 0.0f);
        Matrix4f matrix = g.pose().last().pose();

        // 1. 强能红金外围锁定光晕 + 装甲外壳 + 深邃战术内盘
        drawFilledDisc(matrix, RADAR_RADIUS + 9.0f, accentR, accentG, accentB, 0.16f + 0.20f * pulseBurst);
        drawFilledDisc(matrix, RADAR_RADIUS + 4.4f, 0.04f, 0.02f, 0.04f, 0.84f);
        drawFilledDisc(matrix, RADAR_RADIUS + 0.4f, 0.06f, 0.04f, 0.07f, 0.92f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.78f, 0.10f, 0.06f, 0.09f, 0.50f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.44f, 0.14f, 0.08f, 0.11f, 0.34f);

        // 2. 战地视锥扇形
        float fovRad = (float) Math.toRadians(68.0);
        drawFovCone(matrix, RADAR_RADIUS - 1.5f, fovRad, accentR, accentG + 0.22f, accentB, 0.14f);

        // 3. 三重精密测距环 + 8 向坐标网
        drawCircularRing(matrix, USABLE_RADIUS * 0.33f - 0.35f, USABLE_RADIUS * 0.33f + 0.35f,
                0.0f, 1.0f, gridR, gridG, gridB, 0.26f);
        drawCircularRing(matrix, USABLE_RADIUS * 0.66f - 0.35f, USABLE_RADIUS * 0.66f + 0.35f,
                0.0f, 1.0f, gridR, gridG, gridB, 0.32f);
        drawCircularRing(matrix, USABLE_RADIUS - 0.32f, USABLE_RADIUS + 0.32f,
                0.0f, 1.0f, gridR, gridG, gridB, 0.24f);
        drawLine(matrix, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f, 0.0f, 0.55f, gridR, gridG, gridB, 0.24f);
        drawLine(matrix, 0.0f, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f, 0.55f, gridR, gridG, gridB, 0.24f);
        float diagR = (RADAR_RADIUS - 5.0f) * 0.7071f;
        drawLine(matrix, -diagR, -diagR, diagR, diagR, 0.45f, gridR, gridG, gridB, 0.12f);
        drawLine(matrix, -diagR, diagR, diagR, -diagR, 0.45f, gridR, gridG, gridB, 0.12f);

        // 4. 36 刻度环 + 红金高能外框
        for (int i = 0; i < 36; i++) {
            float angle = (i / 36.0f) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            boolean cardinal = (i % 9 == 0);
            boolean medium = (i % 3 == 0);
            float rIn = cardinal ? RADAR_RADIUS - 4.4f : (medium ? RADAR_RADIUS - 2.9f : RADAR_RADIUS - 1.6f);
            float thick = cardinal ? 1.05f : (medium ? 0.65f : 0.45f);
            float alpha = cardinal ? 0.85f : (medium ? 0.46f : 0.22f);
            drawLine(matrix, cos * rIn, sin * rIn, cos * (RADAR_RADIUS - 0.3f), sin * (RADAR_RADIUS - 0.3f),
                    thick, accentR, accentG + 0.18f, accentB, alpha);
        }
        drawCircularRing(matrix, RADAR_RADIUS - 0.95f, RADAR_RADIUS + 0.60f,
                0.0f, 1.0f, accentR, accentG + 0.12f, accentB, 0.86f + 0.14f * pulseBurst);
        drawCircularRing(matrix, RADAR_RADIUS + 3.6f, RADAR_RADIUS + 4.3f,
                0.0f, 1.0f, accentR * 0.75f, accentG * 0.75f, accentB * 0.75f, 0.56f);

        // 5. 高速逆时针旋转四段锁定机械外环
        float mechPhase = 1.0f - ((now % 4200L) / 4200.0f);
        for (int k = 0; k < 4; k++) {
            float s0 = (mechPhase + k * 0.25f) % 1.0f;
            float s1 = s0 + 0.14f;
            if (s1 <= 1.0f) {
                drawCircularRing(matrix, RADAR_RADIUS + 4.7f, RADAR_RADIUS + 5.9f,
                        s0, s1, 1.00f, 0.78f - 0.45f * warnT, 0.28f, 0.55f + 0.38f * pulseBurst);
            } else {
                drawCircularRing(matrix, RADAR_RADIUS + 4.7f, RADAR_RADIUS + 5.9f,
                        s0, 1.0f, 1.00f, 0.78f - 0.45f * warnT, 0.28f, 0.55f + 0.38f * pulseBurst);
                drawCircularRing(matrix, RADAR_RADIUS + 4.7f, RADAR_RADIUS + 5.9f,
                        0.0f, s1 - 1.0f, 1.00f, 0.78f - 0.45f * warnT, 0.28f, 0.55f + 0.38f * pulseBurst);
            }
        }

        // 6. 嵌入式 8 秒「雷达锁定」剩余时长进度弧
        drawCircularRing(matrix, RADAR_RADIUS + 1.3f, RADAR_RADIUS + 3.0f,
                0.0f, 1.0f, 0.16f, 0.05f, 0.06f, 0.80f);
        if (remainingFrac > 0.004f) {
            drawCircularRing(matrix, RADAR_RADIUS + 1.45f, RADAR_RADIUS + 2.85f,
                    0.0f, remainingFrac, 1.00f, Mth.lerp(warnT, 0.76f, 0.24f), 0.24f, 0.96f);
        }

        // 7. 整合自原顶部雷达的 82° 绯红高速扫频扇面 + 炽白扫描前沿指针
        drawSweepSector(matrix, RADAR_RADIUS - 1.2f, sweepAngle, (float) Math.toRadians(82.0),
                accentR, accentG, accentB, 0.40f);
        drawLine(matrix, 0.0f, 0.0f,
                Mth.cos(sweepAngle) * (RADAR_RADIUS - 1.0f), Mth.sin(sweepAngle) * (RADAR_RADIUS - 1.0f),
                1.35f, 1.00f, 0.86f, 0.72f, 0.95f);

        // 8. 每秒 1 次「雷达锁定」脉冲扩散冲击波（与世界 3D 轮廓刷新严格同步）
        if (pulseFrac < 1.0f) {
            float waveR = easeOutQuad(pulseFrac) * (RADAR_RADIUS - 0.8f);
            float fade = 1.0f - pulseFrac;
            if (waveR > 1.2f) {
                float trailIn = Math.max(0.4f, waveR - 9.5f);
                drawCircularRingGradient(matrix, trailIn, waveR,
                        1.00f, 0.42f, 0.24f, 0.0f, fade * 0.36f);
                drawCircularRing(matrix, Math.max(0.4f, waveR - 1.6f), waveR,
                        0.0f, 1.0f, 1.00f, 0.90f, 0.62f, fade * 0.96f);
            }
        }

        // 9. 旋转罗盘底盘
        float yawRad = (float) Math.toRadians(self.getYRot());
        float sinYaw = Mth.sin(yawRad);
        float cosYaw = Mth.cos(yawRad);
        float compassR = RADAR_RADIUS - 7.0f;
        float northX = sinYaw * compassR;
        float northY = cosYaw * compassR;
        float southX = -northX;
        float southY = -northY;
        float eastX = -cosYaw * compassR;
        float eastY = sinYaw * compassR;
        float westX = -eastX;
        float westY = -eastY;
        drawFilledDiscAt(matrix, northX, northY, 5.2f, 0.14f, 0.04f, 0.06f, 0.92f);
        drawCircularRingAt(matrix, northX, northY, 4.4f, 5.2f, accentR, accentG + 0.15f, accentB, 0.82f);

        // 10. 实时绘制「雷达锁定」全图目标点（按阵营色区分：杀手红 / 杀手中立紫 / 其余绿；超距目标吸附边缘）
        double selfX = self.getX();
        double selfY = self.getY();
        double selfZ = self.getZ();
        float effectiveRange = Math.max(1.0f, activeRange);
        List<SnowHunterRadarLockS2CPacket.TargetSnapshot> lockSnaps = SnowHunterRadarLockRenderer.getSnapshots();
        int lockCount = lockSnaps.size();
        for (SnowHunterRadarLockS2CPacket.TargetSnapshot snap : lockSnaps) {
            double dx = snap.x() - selfX;
            double dz = snap.z() - selfZ;
            double forward = dx * (-sinYaw) + dz * cosYaw;
            double right = dx * (-cosYaw) + dz * (-sinYaw);

            float sx = (float) (right / effectiveRange) * USABLE_RADIUS;
            float sy = (float) (-forward / effectiveRange) * USABLE_RADIUS;
            float maxR = RADAR_RADIUS - 3.6f;
            float distSq = sx * sx + sy * sy;
            boolean edgeClamped = false;
            if (distSq > maxR * maxR) {
                float invDist = maxR / Mth.sqrt(distSq);
                sx *= invDist;
                sy *= invDist;
                edgeClamped = true;
            }

            // 阵营色（与 3D 雷达锁定轮廓完全一致）
            float tr, tg, tb;
            int bracketRgb;
            if (snap.colorCode() == SnowHunterRadarLockS2CPacket.COLOR_KILLER_RED) {
                tr = 1.00f; tg = 0.22f; tb = 0.24f; bracketRgb = 0xFF3A40;
            } else if (snap.colorCode() == SnowHunterRadarLockS2CPacket.COLOR_NEUTRAL_KILLER_PURPLE) {
                tr = 0.80f; tg = 0.34f; tb = 1.00f; bracketRgb = 0xCC58FF;
            } else {
                tr = 0.24f; tg = 0.96f; tb = 0.48f; bracketRgb = 0x42F57E;
            }

            float blipAlpha = edgeClamped ? 0.78f : 0.98f;
            drawFilledDiscAt(matrix, sx, sy, (edgeClamped ? 3.4f : 4.4f) + 1.2f * pulseBurst,
                    tr, tg, tb, (0.24f + 0.28f * pulseBurst) * blipAlpha);

            // 脉冲刷新瞬间弹出四角微型锁定框
            if (!edgeClamped && pulseBurst > 0.04f) {
                int lx = Math.round(sx);
                int ly = Math.round(sy);
                int br = Math.round(3.6f + pulseBurst * 2.4f);
                int ba = Math.round(230 * pulseBurst);
                int bCol = (ba << 24) | bracketRgb;
                g.fill(RenderType.guiOverlay(), lx - br, ly - br, lx - br + 2, ly - br + 1, bCol);
                g.fill(RenderType.guiOverlay(), lx - br, ly - br, lx - br + 1, ly - br + 2, bCol);
                g.fill(RenderType.guiOverlay(), lx + br - 1, ly - br, lx + br + 1, ly - br + 1, bCol);
                g.fill(RenderType.guiOverlay(), lx + br, ly - br, lx + br + 1, ly - br + 2, bCol);
                g.fill(RenderType.guiOverlay(), lx - br, ly + br, lx - br + 2, ly + br + 1, bCol);
                g.fill(RenderType.guiOverlay(), lx - br, ly + br - 1, lx - br + 1, ly + br + 1, bCol);
                g.fill(RenderType.guiOverlay(), lx + br - 1, ly + br, lx + br + 1, ly + br + 1, bCol);
                g.fill(RenderType.guiOverlay(), lx + br, ly + br - 1, lx + br + 1, ly + br + 1, bCol);
            }

            double dy = snap.y() - selfY;
            float szScale = edgeClamped ? 0.78f : 1.0f;
            if (dy > HEIGHT_THRESHOLD) {
                drawTriangle(matrix, sx, sy, 3.9f * szScale, true, 0.08f, 0.02f, 0.03f, 0.86f * blipAlpha);
                drawTriangle(matrix, sx, sy, 2.9f * szScale, true, tr, tg, tb, blipAlpha);
            } else if (dy < -HEIGHT_THRESHOLD) {
                drawTriangle(matrix, sx, sy, 3.9f * szScale, false, 0.08f, 0.02f, 0.03f, 0.86f * blipAlpha);
                drawTriangle(matrix, sx, sy, 2.9f * szScale, false, tr, tg, tb, blipAlpha);
            } else {
                drawFilledDiscAt(matrix, sx, sy, 3.1f * szScale, 0.08f, 0.02f, 0.03f, 0.84f * blipAlpha);
                drawFilledDiscAt(matrix, sx, sy, 2.2f * szScale, tr, tg, tb, blipAlpha);
            }
        }

        // 11. 中心自身前向箭头 + 红金四角战术括号
        drawFilledDisc(matrix, 5.2f, 1.00f, 0.78f, 0.35f, 0.22f);
        drawPlayerChevron(matrix, 4.9f, 0.08f, 0.02f, 0.03f, 0.94f);
        drawPlayerChevron(matrix, 3.6f, 1.00f, 0.95f, 0.88f, 1.00f);
        drawCornerBracketsColor(g, Math.round(RADAR_RADIUS + 6.5f), 8, 0.88f + 0.12f * pulseBurst,
                warnT > 0.35f ? 0xFF3A42 : 0xFF9C42);

        g.pose().popPose();

        // 12. 罗盘方位字
        drawCenteredGlyph(g, mc, "N", rcx + northX, rcy + northY, 0xFFFFB28A, true);
        drawCenteredGlyph(g, mc, "E", rcx + eastX, rcy + eastY, 0x99D89688, false);
        drawCenteredGlyph(g, mc, "S", rcx + southX, rcy + southY, 0x99D89688, false);
        drawCenteredGlyph(g, mc, "W", rcx + westX, rcy + westY, 0x99D89688, false);

        // 13. 顶部锁定遥测铭牌（Wi-Fi 信号图标 + 距雷达格数与周期）
        double lockRadarDist = comp != null ? comp.getDistanceToDeployedRadar(self) : -1.0D;
        int lockPeriodSec = Math.max(1, Math.round(
                (comp != null ? comp.currentScanIntervalTicks : SnowHunterPlayerComponent.MINIMAP_SCAN_INTERVAL_NEAR) / 20.0f));
        int lockSignalLevel = comp != null ? comp.getRadarSignalLevel(self) : 3;
        renderRadarTelemetryHeader(g, mc, rcx, rcy, now, pulseBurst > 0.25f, true, lockRadarDist, lockPeriodSec, lockSignalLevel);

        // 14. 底部遥测栏（量程 + 红金能量格 + 雷达锁定剩余时间）
        String rangeText = activeRange + "m";
        String timerText = String.format(Locale.ROOT, "%.1fs", remainingSec);
        int rangeW = mc.font.width(rangeText);
        int timerW = mc.font.width(timerText);
        int tierCount = SnowHunterPlayerComponent.RADAR_RANGES.length;
        int tiersW = tierCount * 6 - 2;
        int pillW = Math.max(rangeW + tiersW + timerW + 24, 96);
        int pillH = 14;
        int pillX = Math.round(rcx) - pillW / 2;
        int pillY = Math.round(rcy + RADAR_RADIUS + 5.5f);

        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, 0xD61A070A);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, 0xDDFF7842);
        g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, 0x88B8382A);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + 2, pillY + pillH, 0xEEFF5842);
        g.fill(RenderType.guiOverlay(), pillX + pillW - 2, pillY, pillX + pillW, pillY + pillH, 0xEEFF5842);

        g.drawString(mc.font, rangeText, pillX + 5, pillY + 3, 0xFFFFE4C4, true);
        int tierStartX = pillX + 5 + rangeW + (pillW - 10 - rangeW - timerW - tiersW) / 2;
        int tierY = pillY + 5;
        for (int i = 0; i < tierCount; i++) {
            int bx = tierStartX + i * 6;
            int barCol = i <= activeTier ? 0xFFFFA844 : (i <= unlockedTier ? 0x668C4828 : 0x40422020);
            g.fill(RenderType.guiOverlay(), bx, tierY, bx + 4, tierY + 4, barCol);
        }
        g.drawString(mc.font, timerText, pillX + pillW - timerW - 5, pillY + 3,
                warnT > 0.35f ? 0xFFFF4A52 : 0xFFFFD268, false);

        // 右上外缘锁定目标总数徽章（避开顶部遥测铭牌）
        if (lockCount > 0) {
            String cntText = String.valueOf(lockCount);
            int badgeW = mc.font.width(cntText) + 11;
            int badgeX = Math.round(rcx + RADAR_RADIUS - badgeW + 10.0f);
            int badgeY = Math.round(rcy - RADAR_RADIUS + 2.0f);
            g.fill(RenderType.guiOverlay(), badgeX, badgeY, badgeX + badgeW, badgeY + 10, 0xD222080A);
            g.fill(RenderType.guiOverlay(), badgeX, badgeY, badgeX + badgeW, badgeY + 1, 0xDDFF9A42);
            g.fill(RenderType.guiOverlay(), badgeX + 3, badgeY + 3, badgeX + 6, badgeY + 6, 0xFFFFC84A);
            g.drawString(mc.font, cntText, badgeX + 8, badgeY + 1, 0xFFFFEED0, false);
        }
    }

    /** 尚未部署无线电雷达时的待机未连接盘面（显示醒目黄字 "No Connection"） */
    private static void renderNoConnectionRadar(GuiGraphics g, Minecraft mc, float cx, float cy, long now,
            int activeRange, int activeTier, int unlockedTier) {
        float warnPulse = 0.5f + 0.5f * Mth.sin((now % 1600L) / 1600.0f * Mth.TWO_PI);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        Matrix4f matrix = g.pose().last().pose();

        // 琥珀黄微光外晕 + 深暗褐黑盘面
        drawFilledDisc(matrix, RADAR_RADIUS + 8.0f, 0.85f, 0.64f, 0.12f, 0.10f + 0.10f * warnPulse);
        drawFilledDisc(matrix, RADAR_RADIUS + 4.4f, 0.06f, 0.05f, 0.02f, 0.82f);
        drawFilledDisc(matrix, RADAR_RADIUS + 0.4f, 0.08f, 0.06f, 0.03f, 0.91f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.72f, 0.14f, 0.11f, 0.04f, 0.42f);

        // 暗黄测距同心圆与十字轴
        drawCircularRing(matrix, USABLE_RADIUS * 0.33f - 0.35f, USABLE_RADIUS * 0.33f + 0.35f,
                0.0f, 1.0f, 0.95f, 0.76f, 0.22f, 0.18f);
        drawCircularRing(matrix, USABLE_RADIUS * 0.66f - 0.35f, USABLE_RADIUS * 0.66f + 0.35f,
                0.0f, 1.0f, 0.95f, 0.76f, 0.22f, 0.22f);
        drawCircularRing(matrix, USABLE_RADIUS - 0.32f, USABLE_RADIUS + 0.32f,
                0.0f, 1.0f, 0.95f, 0.76f, 0.22f, 0.16f);
        drawLine(matrix, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f, 0.0f,
                0.55f, 0.92f, 0.74f, 0.22f, 0.16f);
        drawLine(matrix, 0.0f, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f,
                0.55f, 0.92f, 0.74f, 0.22f, 0.16f);

        // 36 方向琥珀黄刻度环与边框
        for (int i = 0; i < 36; i++) {
            float angle = (i / 36.0f) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            boolean cardinal = (i % 9 == 0);
            boolean medium = (i % 3 == 0);
            float rIn = cardinal ? RADAR_RADIUS - 4.4f : (medium ? RADAR_RADIUS - 2.9f : RADAR_RADIUS - 1.6f);
            float thick = cardinal ? 1.05f : (medium ? 0.65f : 0.45f);
            float alpha = cardinal ? 0.68f : (medium ? 0.36f : 0.18f);
            drawLine(matrix, cos * rIn, sin * rIn, cos * (RADAR_RADIUS - 0.3f), sin * (RADAR_RADIUS - 0.3f),
                    thick, 1.00f, 0.80f, 0.26f, alpha);
        }

        drawCircularRing(matrix, RADAR_RADIUS - 0.95f, RADAR_RADIUS + 0.55f,
                0.0f, 1.0f, 1.00f, 0.80f, 0.26f, 0.72f + 0.20f * warnPulse);
        drawCircularRing(matrix, RADAR_RADIUS + 3.6f, RADAR_RADIUS + 4.3f,
                0.0f, 1.0f, 0.72f, 0.54f, 0.16f, 0.48f);
        drawCircularRing(matrix, RADAR_RADIUS + 1.3f, RADAR_RADIUS + 3.0f,
                0.0f, 1.0f, 0.22f, 0.16f, 0.04f, 0.78f);

        // 黄色四角战术括号
        drawCornerBracketsColor(g, Math.round(RADAR_RADIUS + 6.5f), 8, 0.76f + 0.20f * warnPulse, 0xFFD448);

        g.pose().popPose();

        // 中央醒目黄字 "No Connection"
        String noConnText = "No Connection";
        int textW = mc.font.width(noConnText);
        int bandHalfW = Math.min(Math.round(RADAR_RADIUS - 2.0f), textW / 2 + 5);
        int icx = Math.round(cx);
        int icy = Math.round(cy);
        g.fill(RenderType.guiOverlay(), icx - bandHalfW, icy - 7, icx + bandHalfW, icy + 7, 0xD81A1404);
        g.fill(RenderType.guiOverlay(), icx - bandHalfW, icy - 7, icx + bandHalfW, icy - 6, 0xCCFFD24A);
        g.fill(RenderType.guiOverlay(), icx - bandHalfW, icy + 6, icx + bandHalfW, icy + 7, 0xCCFFD24A);
        int textAlpha = Math.round(215 + 40 * warnPulse);
        int yellowCol = (textAlpha << 24) | 0xFFD448;
        g.drawString(mc.font, noConnText, icx - textW / 2, icy - 4, yellowCol, true);

        // 顶部待机铭牌
        String topTag = "STANDBY";
        int topTagW = mc.font.width(topTag);
        int topPillW = topTagW + 14;
        int topPillH = 10;
        int topPillX = icx - topPillW / 2;
        int topPillY = Math.round(cy - RADAR_RADIUS - 13.5f);
        g.fill(RenderType.guiOverlay(), topPillX, topPillY, topPillX + topPillW, topPillY + topPillH, 0xD4181205);
        g.fill(RenderType.guiOverlay(), topPillX, topPillY, topPillX + topPillW, topPillY + 1, 0xCCFFD24A);
        int ledCol = ((Math.round(255 * (0.40f + 0.60f * warnPulse)) << 24) | 0xFFD448);
        g.fill(RenderType.guiOverlay(), topPillX + 3, topPillY + 3, topPillX + 6, topPillY + 6, ledCol);
        g.drawString(mc.font, topTag, topPillX + 9, topPillY + 1, 0xFFFFE58A, false);

        // 底部遥测栏（待机黄色样式）
        String rangeText = activeRange + "m";
        String offText = "---";
        int rangeW = mc.font.width(rangeText);
        int offW = mc.font.width(offText);
        int tierCount = SnowHunterPlayerComponent.RADAR_RANGES.length;
        int tiersW = tierCount * 6 - 2;
        int pillW = Math.max(rangeW + tiersW + offW + 24, 96);
        int pillH = 14;
        int pillX = icx - pillW / 2;
        int pillY = Math.round(cy + RADAR_RADIUS + 5.5f);

        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, 0xD6181305);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, 0xCCFFD24A);
        g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, 0x88A07A1C);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + 2, pillY + pillH, 0xDDFFD24A);
        g.fill(RenderType.guiOverlay(), pillX + pillW - 2, pillY, pillX + pillW, pillY + pillH, 0xDDFFD24A);

        g.drawString(mc.font, rangeText, pillX + 5, pillY + 3, 0xFFFFE8A6, true);
        int tierStartX = pillX + 5 + rangeW + (pillW - 10 - rangeW - offW - tiersW) / 2;
        int tierY = pillY + 5;
        for (int i = 0; i < tierCount; i++) {
            int bx = tierStartX + i * 6;
            int barCol = i <= activeTier ? 0xCCFFD24A : (i <= unlockedTier ? 0x66785E1A : 0x40403618);
            g.fill(RenderType.guiOverlay(), bx, tierY, bx + 4, tierY + 4, barCol);
        }
        g.drawString(mc.font, offText, pillX + pillW - offW - 5, pillY + 3, 0xFFFFD24A, false);
    }

    /** 被黑客黑入或距雷达实体超出 150 格时的红警失联雷达盘面（显示醒目红字 "SIGNAL LOST" + 0 格 Wi-Fi 断连图标） */
    private static void renderSignalLostRadar(GuiGraphics g, Minecraft mc, float cx, float cy, long now,
            int activeRange, int activeTier, int unlockedTier, double radarDist, boolean outOfRange) {
        float alarmPulse = 0.5f + 0.5f * Mth.sin((now % 900L) / 900.0f * Mth.TWO_PI);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        Matrix4f matrix = g.pose().last().pose();

        // 红色告警氛围晕 + 深暗红失联盘面
        drawFilledDisc(matrix, RADAR_RADIUS + 8.0f, 0.90f, 0.10f, 0.14f, 0.14f + 0.16f * alarmPulse);
        drawFilledDisc(matrix, RADAR_RADIUS + 4.4f, 0.07f, 0.02f, 0.03f, 0.84f);
        drawFilledDisc(matrix, RADAR_RADIUS + 0.4f, 0.10f, 0.02f, 0.03f, 0.92f);
        drawFilledDisc(matrix, RADAR_RADIUS * 0.72f, 0.17f, 0.03f, 0.05f, 0.48f);

        // 黯淡红色测距圆环与残缺十字轴
        drawCircularRing(matrix, USABLE_RADIUS * 0.33f - 0.35f, USABLE_RADIUS * 0.33f + 0.35f,
                0.0f, 1.0f, 0.95f, 0.22f, 0.26f, 0.18f);
        drawCircularRing(matrix, USABLE_RADIUS * 0.66f - 0.35f, USABLE_RADIUS * 0.66f + 0.35f,
                0.0f, 1.0f, 0.95f, 0.22f, 0.26f, 0.22f);
        drawCircularRing(matrix, USABLE_RADIUS - 0.32f, USABLE_RADIUS + 0.32f,
                0.0f, 1.0f, 0.95f, 0.22f, 0.26f, 0.16f);
        drawLine(matrix, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f, 0.0f,
                0.55f, 0.92f, 0.22f, 0.26f, 0.18f);
        drawLine(matrix, 0.0f, -RADAR_RADIUS + 3.0f, 0.0f, RADAR_RADIUS - 3.0f,
                0.55f, 0.92f, 0.22f, 0.26f, 0.18f);

        // 36 方向红色刻度环与告警外框
        for (int i = 0; i < 36; i++) {
            float angle = (i / 36.0f) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            boolean cardinal = (i % 9 == 0);
            boolean medium = (i % 3 == 0);
            float rIn = cardinal ? RADAR_RADIUS - 4.4f : (medium ? RADAR_RADIUS - 2.9f : RADAR_RADIUS - 1.6f);
            float thick = cardinal ? 1.05f : (medium ? 0.65f : 0.45f);
            float alpha = cardinal ? 0.72f : (medium ? 0.38f : 0.18f);
            drawLine(matrix, cos * rIn, sin * rIn, cos * (RADAR_RADIUS - 0.3f), sin * (RADAR_RADIUS - 0.3f),
                    thick, 1.00f, 0.26f, 0.30f, alpha);
        }

        drawCircularRing(matrix, RADAR_RADIUS - 0.95f, RADAR_RADIUS + 0.55f,
                0.0f, 1.0f, 1.00f, 0.24f, 0.28f, 0.78f + 0.22f * alarmPulse);
        drawCircularRing(matrix, RADAR_RADIUS + 3.6f, RADAR_RADIUS + 4.3f,
                0.0f, 1.0f, 0.75f, 0.16f, 0.20f, 0.52f);
        drawCircularRing(matrix, RADAR_RADIUS + 1.3f, RADAR_RADIUS + 3.0f,
                0.0f, 1.0f, 0.24f, 0.04f, 0.06f, 0.80f);

        // 盘面内横向信号噪点干扰条（限制在圆形盘内）
        long glitchBucket = now / 90L;
        for (int i = 0; i < 8; i++) {
            long h = (glitchBucket * 1103515245L + i * 2654435761L) ^ 0x5DEECE66DL;
            float gy = (((h >>> 16) & 0xFF) / 255.0f * 2.0f - 1.0f) * (RADAR_RADIUS - 7.0f);
            float maxHalf = Mth.sqrt(Math.max(4.0f, (RADAR_RADIUS - 3.0f) * (RADAR_RADIUS - 3.0f) - gy * gy));
            float segW = maxHalf * (0.35f + (((h >>> 24) & 0x3F) / 63.0f) * 0.60f);
            float offsetX = ((((h >>> 8) & 0xFF) / 255.0f) * 2.0f - 1.0f) * (maxHalf - segW);
            float ga = 0.14f + 0.24f * (((h >>> 30) & 0xF) / 15.0f);
            drawLine(matrix, offsetX - segW, gy, offsetX + segW, gy, 1.15f, 1.00f, 0.22f, 0.26f, ga);
        }

        // 红色四角战术括号
        drawCornerBracketsColor(g, Math.round(RADAR_RADIUS + 6.5f), 8, 0.80f + 0.20f * alarmPulse, 0xFF3A42);

        g.pose().popPose();

        // 中央醒目红字 "SIGNAL LOST"（带暗红底带与脉冲高亮，确保清晰醒目）
        String lostText = "SIGNAL LOST";
        int lostW = mc.font.width(lostText);
        int bandHalfW = Math.min(Math.round(RADAR_RADIUS - 4.0f), lostW / 2 + 6);
        int icx = Math.round(cx);
        int icy = Math.round(cy);
        g.fill(RenderType.guiOverlay(), icx - bandHalfW, icy - 7, icx + bandHalfW, icy + 7, 0xD81A0306);
        g.fill(RenderType.guiOverlay(), icx - bandHalfW, icy - 7, icx + bandHalfW, icy - 6, 0xCCFF323A);
        g.fill(RenderType.guiOverlay(), icx - bandHalfW, icy + 6, icx + bandHalfW, icy + 7, 0xCCFF323A);
        int textAlpha = Math.round(215 + 40 * alarmPulse);
        int lostCol = (textAlpha << 24) | 0xFF2E36;
        g.drawString(mc.font, lostText, icx - lostW / 2, icy - 4, lostCol, true);

        // 顶部红警遥测铭牌（Wi-Fi 0 格断连图标 + 距雷达格数 + 断连状态）
        int distInt = radarDist >= 0.0D ? (int) Math.round(radarDist) : 0;
        String topTag = outOfRange ? ("距雷达 " + distInt + "m | >150m") : ("距雷达 " + distInt + "m | OFFLINE");
        int wifiSlotW = 14;
        int topTagW = mc.font.width(topTag);
        int topPillW = wifiSlotW + topTagW + 10;
        int topPillH = 12;
        int topPillX = Math.max(4, icx - topPillW / 2);
        int topPillY = Math.round(cy - RADAR_RADIUS - 16.0f);
        g.fill(RenderType.guiOverlay(), topPillX, topPillY, topPillX + topPillW, topPillY + topPillH, 0xD41B0508);
        g.fill(RenderType.guiOverlay(), topPillX, topPillY, topPillX + topPillW, topPillY + 1, 0xCCFF3840);
        g.fill(RenderType.guiOverlay(), topPillX, topPillY + topPillH - 1, topPillX + topPillW, topPillY + topPillH, 0x66A8222A);
        drawWifiSignalIcon(g, topPillX + 8.5f, topPillY + 9.4f, 0, alarmPulse > 0.65f);
        g.drawString(mc.font, topTag, topPillX + wifiSlotW + 4, topPillY + 2, 0xFFFF7A80, false);

        // 底部遥测栏（红警失联样式）
        String rangeText = activeRange + "m";
        String errText = "ERR";
        int rangeW = mc.font.width(rangeText);
        int errW = mc.font.width(errText);
        int tierCount = SnowHunterPlayerComponent.RADAR_RANGES.length;
        int tiersW = tierCount * 6 - 2;
        int pillW = Math.max(rangeW + tiersW + errW + 24, 96);
        int pillH = 14;
        int pillX = icx - pillW / 2;
        int pillY = Math.round(cy + RADAR_RADIUS + 5.5f);

        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + pillH, 0xD61A0508);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + pillW, pillY + 1, 0xCCFF3A42);
        g.fill(RenderType.guiOverlay(), pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, 0x88A8222A);
        g.fill(RenderType.guiOverlay(), pillX, pillY, pillX + 2, pillY + pillH, 0xDDFF3A42);
        g.fill(RenderType.guiOverlay(), pillX + pillW - 2, pillY, pillX + pillW, pillY + pillH, 0xDDFF3A42);

        g.drawString(mc.font, rangeText, pillX + 5, pillY + 3, 0xFFFFB2B6, true);
        int tierStartX = pillX + 5 + rangeW + (pillW - 10 - rangeW - errW - tiersW) / 2;
        int tierY = pillY + 5;
        for (int i = 0; i < tierCount; i++) {
            int bx = tierStartX + i * 6;
            int barCol = i <= activeTier ? 0xCCFF3840 : (i <= unlockedTier ? 0x667A2028 : 0x40421C20);
            g.fill(RenderType.guiOverlay(), bx, tierY, bx + 4, tierY + 4, barCol);
        }
        g.drawString(mc.font, errText, pillX + pillW - errW - 5, pillY + 3, 0xFFFF464E, false);
    }

    private static void drawCornerBrackets(GuiGraphics g, int r, int len, float alpha) {
        drawCornerBracketsColor(g, r, len, alpha, 0x5ADCF8);
    }

    private static void drawCornerBracketsColor(GuiGraphics g, int r, int len, float alpha, int rgb) {
        int a = Math.round(195 * Mth.clamp(alpha, 0.0f, 1.0f));
        if (a <= 6) return;
        int col = (a << 24) | (rgb & 0x00FFFFFF);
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

    /** 玩家自身中心箭头（朝向正上方 -Y） */
    private static void drawPlayerChevron(Matrix4f matrix, float s, float r, float g, float b, float a) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, 0.0f, -s * 1.18f, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, -s * 0.86f, s * 0.86f, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, 0.0f, s * 0.28f, 0.0f).setColor(r, g, b, a);

        bb.addVertex(matrix, 0.0f, -s * 1.18f, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, 0.0f, s * 0.28f, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, s * 0.86f, s * 0.86f, 0.0f).setColor(r, g, b, a);
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawTriangle(Matrix4f matrix, float ox, float oy, float size, boolean upward,
            float r, float g, float b, float a) {
        if (a <= 0.005f) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float halfW = size * 0.96f;
        float tipY = upward ? (oy - size * 1.06f) : (oy + size * 1.06f);
        float baseY = upward ? (oy + size * 0.72f) : (oy - size * 0.72f);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, ox, tipY, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, ox - halfW, baseY, 0.0f).setColor(r, g, b, a);
        bb.addVertex(matrix, ox + halfW, baseY, 0.0f).setColor(r, g, b, a);
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawFovCone(Matrix4f matrix, float radius, float fovRad,
            float r, float g, float b, float centerAlpha) {
        int segs = 22;
        float startAngle = -Mth.HALF_PI - fovRad * 0.5f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segs; i++) {
            float a0 = startAngle + (i / (float) segs) * fovRad;
            float a1 = startAngle + ((i + 1) / (float) segs) * fovRad;
            bb.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(r, g, b, centerAlpha);
            bb.addVertex(matrix, Mth.cos(a0) * radius, Mth.sin(a0) * radius, 0.0f).setColor(r, g, b, 0.0f);
            bb.addVertex(matrix, Mth.cos(a1) * radius, Mth.sin(a1) * radius, 0.0f).setColor(r, g, b, 0.0f);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawSweepSector(Matrix4f matrix, float radius, float leadAngle, float trailRad,
            float r, float g, float b, float maxAlpha) {
        if (maxAlpha <= 0.005f || radius <= 0.2f) return;
        int segs = 16;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float a0 = leadAngle - trailRad * t0;
            float a1 = leadAngle - trailRad * t1;
            float alpha0 = maxAlpha * (1.0f - t0) * (1.0f - t0);
            float alpha1 = maxAlpha * (1.0f - t1) * (1.0f - t1);
            bb.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(r, g, b, (alpha0 + alpha1) * 0.25f);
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

    private static void drawLine(Matrix4f matrix, float x0, float y0, float x1, float y1,
            float thickness, float r, float g, float b, float a) {
        if (a <= 0.005f) return;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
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
        if (a <= 0.005f || radius <= 0.1f) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, ox, oy, 0.0f).setColor(r, g, b, a);
        int segs = radius > 10.0f ? 60 : 18;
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

    private static void drawCircularRing(Matrix4f matrix, float innerR, float outerR,
            float startFraction, float endFraction,
            float r, float g, float b, float a) {
        float span = Mth.clamp(endFraction - startFraction, 0.0f, 1.0f);
        if (span <= 0.001f || a <= 0.005f) return;
        int steps = Math.max(6, Math.round(RING_SEGMENTS * span));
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

    /** 内缘到外缘透明度渐变的扫描波光带 */
    private static void drawCircularRingGradient(Matrix4f matrix, float innerR, float outerR,
            float r, float g, float b, float innerAlpha, float outerAlpha) {
        if (outerR <= innerR || (innerAlpha <= 0.004f && outerAlpha <= 0.004f)) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            float angle = (i / (float) RING_SEGMENTS) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            bb.addVertex(matrix, cos * outerR, sin * outerR, 0.0f).setColor(r, g, b, outerAlpha);
            bb.addVertex(matrix, cos * innerR, sin * innerR, 0.0f).setColor(r, g, b, innerAlpha);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawCircularRingAt(Matrix4f matrix, float ox, float oy, float innerR, float outerR,
            float r, float g, float b, float a) {
        if (a <= 0.005f || outerR <= innerR) return;
        int steps = 22;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            float angle = (i / (float) steps) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            bb.addVertex(matrix, ox + cos * outerR, oy + sin * outerR, 0.0f).setColor(r, g, b, a);
            bb.addVertex(matrix, ox + cos * innerR, oy + sin * innerR, 0.0f).setColor(r, g, b, a);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static float easeOutQuad(float t) {
        float c = Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - (1.0f - c) * (1.0f - c);
    }
}
