package io.wifi.starrailexpress.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.compat.tacz.TaczScopeAimTracker;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 狙击枪右键开镜时的全员可见红色激光点 + 正面隐约可见红外线束渲染器。
 * <ul>
 *   <li>服务端仅同步开镜布尔状态，客户端每帧沿持枪者视线做精确方块与实体包围盒求交（落点精准贴合头/胸/四肢而非脚底）。</li>
 *   <li>红点所有人可见；当观察者正对狙击枪方向时，额外隐约浮现整条红外激光束与枪口微弱红光反光。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class SniperLaserDotRenderer {
    private static final double MAX_LASER_RANGE = 200.0;
    private static final int MAX_BARRIER_SKIPS = 8;
    private static final int CIRCLE_SEGMENTS = 14;
    private static final float[] CIRCLE_COS = new float[CIRCLE_SEGMENTS + 1];
    private static final float[] CIRCLE_SIN = new float[CIRCLE_SEGMENTS + 1];

    static {
        for (int i = 0; i <= CIRCLE_SEGMENTS; i++) {
            double a = (Math.PI * 2.0 * i) / CIRCLE_SEGMENTS;
            CIRCLE_COS[i] = (float) Math.cos(a);
            CIRCLE_SIN[i] = (float) Math.sin(a);
        }
    }

    private static final List<Player> remoteShooters = new ArrayList<>();
    private static final Set<UUID> REMOTE_AIMING_PLAYERS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, RifleWorldAnchors> XM20_WORLD_ANCHORS = new ConcurrentHashMap<>();
    private static final long ANCHOR_MAX_AGE_NANOS = 150_000_000L;
    private static boolean registered = false;

    private record RifleWorldAnchors(Vec3 laserPos, Vec3 scopePos, Vec3 muzzlePos, long timestampNanos) {}

    private record LaserTrace(Vec3 muzzlePos, Vec3 scopePos, Vec3 hitPos, Vec3 rayDir,
            boolean isLocalShooter, boolean hitEntity, boolean snowHunterSniperStance, Player shooter) {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        WorldRenderEvents.AFTER_TRANSLUCENT.register(SniperLaserDotRenderer::render);
        ClientTickEvents.END_CLIENT_TICK.register(SniperLaserDotRenderer::updateRemoteShooters);
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof Player player) {
                REMOTE_AIMING_PLAYERS.remove(player.getUUID());
                XM20_WORLD_ANCHORS.remove(player.getUUID());
                remoteShooters.remove(player);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    // TaCZ 的开镜状态由实体同步。每刻筛选远端射手，实际射线仍按每帧的视线计算。
    private static void updateRemoteShooters(Minecraft client) {
        remoteShooters.clear();
        if (client.level == null || (!TaczXm20Compat.isLoaded() && REMOTE_AIMING_PLAYERS.isEmpty())) {
            return;
        }
        for (Player player : client.level.players()) {
            if (player != client.player && isPlayerAiming(player)) {
                remoteShooters.add(player);
            }
        }
    }

    public static void recordXm20WorldAnchors(Player player, Vec3 laserPos, Vec3 scopePos, Vec3 muzzlePos) {
        if (player == null || laserPos == null || scopePos == null || muzzlePos == null) {
            return;
        }
        XM20_WORLD_ANCHORS.put(player.getUUID(), new RifleWorldAnchors(laserPos, scopePos, muzzlePos, System.nanoTime()));
    }

    public static Vec3 getXm20MuzzlePos(Player player) {
        if (player == null) {
            return null;
        }
        RifleWorldAnchors anchors = XM20_WORLD_ANCHORS.get(player.getUUID());
        if (anchors != null && (System.nanoTime() - anchors.timestampNanos()) <= ANCHOR_MAX_AGE_NANOS) {
            return anchors.muzzlePos();
        }
        return null;
    }

    public static void setPlayerAiming(UUID playerId, boolean aiming) {
        if (aiming) {
            REMOTE_AIMING_PLAYERS.add(playerId);
        } else {
            REMOTE_AIMING_PLAYERS.remove(playerId);
        }
    }

    public static void clear() {
        remoteShooters.clear();
        REMOTE_AIMING_PLAYERS.clear();
        XM20_WORLD_ANCHORS.clear();
    }

    /** 供客户端渲染判断指定玩家当前是否处于狙击枪开镜瞄准状态（本人与远端玩家均适用）。 */
    public static boolean isPlayerAiming(Player player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (TaczXm20Compat.isAimingTaczXm20(player)) {
            return true;
        }
        Minecraft client = Minecraft.getInstance();
        boolean aiming = (client != null && player == client.player)
                ? ScopeOverlayRenderer.isWantScoped()
                : REMOTE_AIMING_PLAYERS.contains(player.getUUID());
        if (!aiming) {
            return false;
        }
        ItemStack mainHand = player.getMainHandItem();
        return SniperRifleItem.isSniperRifle(mainHand) && SniperRifleItem.hasScopeAttached(mainHand);
    }

    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || context.matrixStack() == null) {
            return;
        }

        boolean localAiming = isPlayerAiming(client.player);
        if (!localAiming && remoteShooters.isEmpty()) {
            return;
        }

        float partialTick = client.getTimer().getGameTimeDeltaPartialTick(true);
        List<LaserTrace> traces = new ArrayList<>(remoteShooters.size() + 1);
        if (localAiming) {
            LaserTrace trace = traceLaser(level, client.player, partialTick, true,
                    context.camera(), context.projectionMatrix());
            if (trace != null) traces.add(trace);
        }
        for (Player shooter : remoteShooters) {
            if (shooter.level() != level || !isPlayerAiming(shooter)) continue;
            LaserTrace trace = traceLaser(level, shooter, partialTick, false, null, null);
            if (trace != null) traces.add(trace);
        }

        if (traces.isEmpty()) {
            return;
        }

        PoseStack poseStack = context.matrixStack();
        Vec3 camPos = context.camera().getPosition();
        Vector3f camLookF = context.camera().getLookVector();
        Vec3 camLook = new Vec3(camLookF.x(), camLookF.y(), camLookF.z()).normalize();
        float pulse = 0.94f + 0.06f * Mth.sin((System.currentTimeMillis() % 6283L) * 0.012f);

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean hasGeometry = false;

        for (LaserTrace trace : traces) {
            // 1. 落点红色激光点（所有人可见；命中实体时略微收紧半径更贴合人体）
            if (trace.hitPos != null) {
                double dist = camPos.distanceTo(trace.hitPos);
                float baseRadius = trace.hitEntity
                        ? (float) Mth.clamp(0.044 + dist * 0.0018, 0.044, 0.17)
                        : (float) Mth.clamp(0.052 + dist * 0.0021, 0.052, 0.21);

                // 向观察者方向微偏，避免贴墙或贴玩家皮肤时发生 Z-fighting
                Vec3 toCam = camPos.subtract(trace.hitPos);
                double surfaceOffset = trace.hitEntity ? 0.042 : 0.028;
                Vec3 renderPos = toCam.lengthSqr() > 1.0E-6
                        ? trace.hitPos.add(toCam.normalize().scale(surfaceOffset))
                        : trace.hitPos;

                poseStack.pushPose();
                poseStack.translate(renderPos.x - camPos.x, renderPos.y - camPos.y, renderPos.z - camPos.z);
                poseStack.mulPose(context.camera().rotation());
                Matrix4f dotMatrix = poseStack.last().pose();

                addGlowDisc(builder, dotMatrix, baseRadius * 2.2f * pulse, 1.0f, 0.06f, 0.06f, 0.44f, 0.0f);
                addGlowDisc(builder, dotMatrix, baseRadius * 1.0f, 1.0f, 0.12f, 0.12f, 0.96f, 0.16f);
                addGlowDisc(builder, dotMatrix, baseRadius * 0.40f, 1.0f, 0.85f, 0.85f, 1.0f, 0.35f);

                poseStack.popPose();
                hasGeometry = true;
            }

            // 2. 正对着狙击枪时，隐约可见整条红外线束 + 枪口微弱红点眩光（类似现实前向散射效果）
            if (!trace.isLocalShooter) {
                Vec3 beamStart = trace.muzzlePos;
                Vec3 beamEnd = trace.hitPos != null ? trace.hitPos : beamStart.add(trace.rayDir.scale(MAX_LASER_RANGE));
                if (beamEnd.distanceToSqr(beamStart) > 0.25) {
                    Vec3 camToMuzzle = beamStart.subtract(camPos);
                    double distToMuzzle = camToMuzzle.length();
                    if (distToMuzzle > 0.4) {
                        Vec3 camToMuzzleDir = camToMuzzle.scale(1.0 / distToMuzzle);
                        // 观察者面向狙击枪的程度（正看狙击枪时接近 1.0）
                        double viewerFacingGun = camLook.dot(camToMuzzleDir);
                        // 狙击枪指向观察者的程度（枪口正对观察者时接近 1.0）
                        double gunAimingAtViewer = trace.rayDir.dot(camToMuzzleDir.scale(-1.0));

                        // 当观察者大致面向狙击枪且处于枪口前方扇区内，隐约显现整条红外线
                        float facingFactor = smoothstep(0.28f, 0.88f, (float) viewerFacingGun);
                        float aimFactor = smoothstep(0.20f, 0.94f, (float) gunAimingAtViewer);
                        // 越贴近正面直视狙击枪，可见度越高；侧看或背对几乎不可见
                        float beamVisibility = facingFactor * aimFactor;

                        if (beamVisibility > 0.015f) {
                            poseStack.pushPose();
                            Matrix4f worldMatrix = poseStack.last().pose();

                            Vec3 p0 = beamStart.subtract(camPos);
                            Vec3 p1 = beamEnd.subtract(camPos);

                            // 外层极淡空气散射红晕
                            addBeamRibbon(builder, worldMatrix, p0, p1,
                                    0.022f,
                                    1.0f, 0.08f, 0.08f,
                                    0.12f * beamVisibility * pulse,
                                    0.05f * beamVisibility * pulse);
                            // 内层细锐红外线芯
                            addBeamRibbon(builder, worldMatrix, p0, p1,
                                    0.0055f,
                                    1.0f, 0.25f, 0.25f,
                                    0.30f * beamVisibility * pulse,
                                    0.14f * beamVisibility * pulse);

                            poseStack.popPose();
                            hasGeometry = true;

                            // 当狙击枪几乎正对观察者时，枪口处产生微弱的红激光emitter/镜片眩光
                            float glintFactor = smoothstep(0.72f, 0.985f, (float) gunAimingAtViewer)
                                    * smoothstep(0.45f, 0.92f, (float) viewerFacingGun);
                            if (glintFactor > 0.02f) {
                                float glintRadius = (float) Mth.clamp(0.09 + distToMuzzle * 0.003, 0.09, 0.28)
                                        * (0.6f + 0.4f * glintFactor) * pulse;
                                poseStack.pushPose();
                                poseStack.translate(p0.x, p0.y, p0.z);
                                poseStack.mulPose(context.camera().rotation());
                                Matrix4f glintMatrix = poseStack.last().pose();

                                addGlowDisc(builder, glintMatrix, glintRadius * 1.9f,
                                        1.0f, 0.08f, 0.08f, 0.30f * glintFactor, 0.0f);
                                addGlowDisc(builder, glintMatrix, glintRadius * 0.55f,
                                        1.0f, 0.72f, 0.72f, 0.55f * glintFactor, 0.0f);

                                poseStack.popPose();
                            }
                        }
                    }
                }
            }

            // 3. 雪原猎手「狙击姿态」开镜反光：远处玩家正视狙击手时，在瞄准镜物镜处渲染明显的星芒光学反光
            if (!trace.isLocalShooter && trace.snowHunterSniperStance) {
                Vec3 scopePos = trace.scopePos;
                Vec3 camToScope = scopePos.subtract(camPos);
                double distToScope = camToScope.length();
                if (distToScope > 6.0) {
                    Vec3 camToScopeDir = camToScope.scale(1.0 / distToScope);
                    double viewerFacingScope = camLook.dot(camToScopeDir);
                    double scopeFacingViewer = trace.rayDir.dot(camToScopeDir.scale(-1.0));

                    // 距离越远越明显（6m 起显，14m 达满亮度）；观察者正视狙击手且位于物镜前向半球内时高亮闪耀
                    float distFactor = smoothstep(6.0f, 14.0f, (float) distToScope);
                    float facingFactor = smoothstep(0.68f, 0.94f, (float) viewerFacingScope);
                    float lensAngleFactor = smoothstep(-0.05f, 0.55f, (float) scopeFacingViewer);
                    float glintIntensity = distFactor * facingFactor * lensAngleFactor;

                    if (glintIntensity > 0.02f && hasScopeLineOfSight(level, camPos, scopePos, trace.shooter)) {
                        float shimmer = 0.88f + 0.12f * Mth.sin((System.currentTimeMillis() % 6283L) * 0.021f);
                        float baseSize = (float) Mth.clamp(0.18 + distToScope * 0.0115, 0.18, 1.85);
                        Vec3 flareWorldPos = scopePos.subtract(camToScopeDir.scale(0.08));

                        poseStack.pushPose();
                        poseStack.translate(flareWorldPos.x - camPos.x, flareWorldPos.y - camPos.y, flareWorldPos.z - camPos.z);
                        poseStack.mulPose(context.camera().rotation());
                        Matrix4f flareMatrix = poseStack.last().pose();

                        // 外层冷青白光学晕（在雪地与暗景下都具高对比度）
                        addGlowDisc(builder, flareMatrix, baseSize * 2.15f * shimmer,
                                0.68f, 0.92f, 1.0f, 0.40f * glintIntensity, 0.0f);
                        // 中层白金炫光核
                        addGlowDisc(builder, flareMatrix, baseSize * 1.05f * shimmer,
                                1.0f, 0.98f, 0.84f, 0.82f * glintIntensity, 0.0f);
                        // 中心纯白强光点
                        addGlowDisc(builder, flareMatrix, baseSize * 0.42f,
                                1.0f, 1.0f, 1.0f, Math.min(1.0f, 1.0f * glintIntensity), 0.25f * glintIntensity);

                        // 经典横向宽幅电影级狙击镜拉丝反光（主十字 + 45° 斜星芒）
                        addFlareSpike(builder, flareMatrix, 1.0f, 0.0f,
                                baseSize * 3.85f * shimmer, baseSize * 0.22f,
                                0.88f, 0.97f, 1.0f, 0.95f * glintIntensity, 0.0f);
                        addFlareSpike(builder, flareMatrix, 0.0f, 1.0f,
                                baseSize * 2.35f * shimmer, baseSize * 0.16f,
                                0.90f, 0.97f, 1.0f, 0.85f * glintIntensity, 0.0f);

                        float diag = 0.70710678f;
                        addFlareSpike(builder, flareMatrix, diag, diag,
                                baseSize * 1.70f * shimmer, baseSize * 0.11f,
                                0.76f, 0.94f, 1.0f, 0.68f * glintIntensity, 0.0f);
                        addFlareSpike(builder, flareMatrix, -diag, diag,
                                baseSize * 1.70f * shimmer, baseSize * 0.11f,
                                0.76f, 0.94f, 1.0f, 0.68f * glintIntensity, 0.0f);

                        poseStack.popPose();
                        hasGeometry = true;
                    }
                }
            }
        }

        if (hasGeometry) {
            BufferUploader.drawWithShader(builder.buildOrThrow());
        } else {
            // 释放未使用的 BufferBuilder
            var mesh = builder.build();
            if (mesh != null) {
                mesh.close();
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * 渲染面向相机的光束丝带（由两个三角形组成，中心亮、沿途微弱衰减）。
     */
    private static void addBeamRibbon(BufferBuilder builder, Matrix4f matrix,
            Vec3 p0, Vec3 p1, float halfWidth,
            float r, float g, float b, float startAlpha, float endAlpha) {
        Vec3 seg = p1.subtract(p0);
        if (seg.lengthSqr() < 1.0E-6) {
            return;
        }
        Vec3 mid = p0.add(p1).scale(0.5);
        // 相机在原点 (0,0,0)，故 mid 即相机到光束中点的向量
        Vec3 side = seg.cross(mid);
        if (side.lengthSqr() < 1.0E-8) {
            side = seg.cross(new Vec3(0.0, 1.0, 0.0));
            if (side.lengthSqr() < 1.0E-8) {
                side = seg.cross(new Vec3(1.0, 0.0, 0.0));
            }
        }
        side = side.normalize().scale(halfWidth);

        float x0a = (float) (p0.x - side.x), y0a = (float) (p0.y - side.y), z0a = (float) (p0.z - side.z);
        float x0b = (float) (p0.x + side.x), y0b = (float) (p0.y + side.y), z0b = (float) (p0.z + side.z);
        float x1a = (float) (p1.x - side.x), y1a = (float) (p1.y - side.y), z1a = (float) (p1.z - side.z);
        float x1b = (float) (p1.x + side.x), y1b = (float) (p1.y + side.y), z1b = (float) (p1.z + side.z);

        // 三角形 1
        builder.addVertex(matrix, x0a, y0a, z0a).setColor(r, g, b, startAlpha);
        builder.addVertex(matrix, x0b, y0b, z0b).setColor(r, g, b, startAlpha);
        builder.addVertex(matrix, x1b, y1b, z1b).setColor(r, g, b, endAlpha);
        // 三角形 2
        builder.addVertex(matrix, x0a, y0a, z0a).setColor(r, g, b, startAlpha);
        builder.addVertex(matrix, x1b, y1b, z1b).setColor(r, g, b, endAlpha);
        builder.addVertex(matrix, x1a, y1a, z1a).setColor(r, g, b, endAlpha);
    }

    private static void addGlowDisc(BufferBuilder builder, Matrix4f matrix, float radius,
            float r, float g, float b, float centerAlpha, float edgeAlpha) {
        for (int i = 0; i < CIRCLE_SEGMENTS; i++) {
            float x0 = CIRCLE_COS[i] * radius;
            float y0 = CIRCLE_SIN[i] * radius;
            float x1 = CIRCLE_COS[i + 1] * radius;
            float y1 = CIRCLE_SIN[i + 1] * radius;

            builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(r, g, b, centerAlpha);
            builder.addVertex(matrix, x0, y0, 0.0f).setColor(r, g, b, edgeAlpha);
            builder.addVertex(matrix, x1, y1, 0.0f).setColor(r, g, b, edgeAlpha);
        }
    }

    /** 绘制中心亮、两端渐隐的星芒光针（用于狙击镜光学反光十字/斜芒）。 */
    private static void addFlareSpike(BufferBuilder builder, Matrix4f matrix,
            float dirX, float dirY, float halfLength, float halfWidth,
            float r, float g, float b, float centerAlpha, float tipAlpha) {
        float perpX = -dirY * halfWidth;
        float perpY = dirX * halfWidth;
        float tipX = dirX * halfLength;
        float tipY = dirY * halfLength;

        // 正方向尖端（两个三角形）
        builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, centerAlpha);
        builder.addVertex(matrix, perpX, perpY, 0.0f).setColor(r, g, b, tipAlpha);
        builder.addVertex(matrix, tipX, tipY, 0.0f).setColor(r, g, b, tipAlpha);

        builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, centerAlpha);
        builder.addVertex(matrix, tipX, tipY, 0.0f).setColor(r, g, b, tipAlpha);
        builder.addVertex(matrix, -perpX, -perpY, 0.0f).setColor(r, g, b, tipAlpha);

        // 反方向尖端（两个三角形）
        builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, centerAlpha);
        builder.addVertex(matrix, -perpX, -perpY, 0.0f).setColor(r, g, b, tipAlpha);
        builder.addVertex(matrix, -tipX, -tipY, 0.0f).setColor(r, g, b, tipAlpha);

        builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, centerAlpha);
        builder.addVertex(matrix, -tipX, -tipY, 0.0f).setColor(r, g, b, tipAlpha);
        builder.addVertex(matrix, perpX, perpY, 0.0f).setColor(r, g, b, tipAlpha);
    }

    /** 校验观察者相机到狙击镜之间是否存在视线遮挡（跳过透明屏障与灯光方块，避免隔墙穿出反光）。 */
    private static boolean hasScopeLineOfSight(Level level, Vec3 camPos, Vec3 scopePos, Player shooter) {
        Vec3 delta = scopePos.subtract(camPos);
        double totalDist = delta.length();
        if (totalDist < 0.2) {
            return true;
        }
        Vec3 dir = delta.scale(1.0 / totalDist);
        Vec3 clipStart = camPos;
        double targetDistSqr = Math.max(0.0, (totalDist - 0.35) * (totalDist - 0.35));

        for (int skip = 0; skip < MAX_BARRIER_SKIPS; skip++) {
            BlockHitResult hit = level.clip(new ClipContext(
                    clipStart, scopePos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, shooter));
            if (hit.getType() == HitResult.Type.MISS) {
                return true;
            }
            if (hit.getLocation().distanceToSqr(camPos) >= targetDistSqr) {
                return true;
            }
            if (isBarrierBlock(level, hit.getBlockPos())) {
                clipStart = hit.getLocation().add(dir.scale(0.2));
                if (clipStart.distanceToSqr(camPos) >= targetDistSqr) {
                    return true;
                }
                continue;
            }
            return false;
        }
        return false;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private static LaserTrace traceLaser(Level level, Player shooter, float partialTick, boolean isLocal,
            net.minecraft.client.Camera worldCamera, Matrix4f worldProjection) {
        Vec3 eye = shooter.getEyePosition(partialTick);
        Vec3 dir = shooter.getViewVector(partialTick).normalize();

        // 估算持枪枪口与瞄准镜物镜位置（用于他人视角的红外线束与狙击镜反光）
        Vec3 upRef = Math.abs(dir.y) > 0.98 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 right = dir.cross(upRef).normalize();
        Vec3 camUp = right.cross(dir).normalize();
        boolean snowHunterSniperStance = org.agmas.noellesroles.client.SnowHunterCamouflageManager.isInSniperStance(shooter);

        Minecraft client = Minecraft.getInstance();
        boolean firstPersonLocal = isLocal && client != null && client.options.getCameraType().isFirstPerson();
        float swayX = 0.0F;
        float swayY = 0.0F;

        // 本机第一人称 TaCZ XM-20 开镜：直接将实时晃动的 3D 倍镜分划中心反投影为精确世界射线，
        // 保证红点在行走/跳跃/转向/呼吸晃动时始终逐帧死锁在倍镜十字中心，且同步给开火弹着点！
        boolean usedTaczReticleRay = false;
        if (firstPersonLocal && TaczXm20Compat.isAimingTaczXm20(shooter)
                && worldCamera != null && worldProjection != null) {
            TaczScopeAimTracker.SwayedWorldAim swayed = TaczScopeAimTracker.resolveLocalSwayedAim(worldCamera, worldProjection);
            if (swayed != null) {
                eye = swayed.origin();
                dir = swayed.direction();
                right = dir.cross(Math.abs(dir.y) > 0.98 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
                camUp = right.cross(dir).normalize();
                usedTaczReticleRay = true;
            }
        }

        // 非 TaCZ 倍镜（旧版内置狙击枪或第三人称/远端玩家）：沿用与原版 bobView 对齐的步态晃动同步
        boolean bobEnabled = !isLocal || (client != null && client.options.bobView().get());
        float walkDelta = shooter.walkDist - shooter.walkDistO;
        float walkCycle = -(shooter.walkDist + walkDelta * partialTick);
        float bobAmp = Mth.lerp(partialTick, shooter.oBob, shooter.bob);
        if (!isLocal && bobAmp < 1.0E-4F) {
            // 远端玩家客户端不推进 bob，按步幅速度估算自然持枪摆动
            bobAmp = Math.min(0.10F, shooter.walkAnimation.speed(partialTick) * 0.095F);
        }
        float stanceDamp = snowHunterSniperStance ? 0.40F : 1.0F;
        if (!usedTaczReticleRay && bobEnabled && bobAmp > 1.0E-4F) {
            float sinPhase = Mth.sin(walkCycle * Mth.PI);
            float cosPhase = Mth.cos(walkCycle * Mth.PI);
            float cosPitch = Mth.cos(walkCycle * Mth.PI - 0.2F);

            // 与 GameRenderer.bobView 对齐的视图偏移与俯仰角（反变换回世界射线）
            float tx = sinPhase * bobAmp * 0.5F * stanceDamp;
            float ty = -Math.abs(cosPhase * bobAmp) * stanceDamp;
            float pitchRad = Math.abs(cosPitch * bobAmp) * 5.0F * Mth.DEG_TO_RAD * stanceDamp;
            // 步频左右轻微偏航晃动，使移动瞄准时的激光点更自然贴合手持抖动
            float yawSwayRad = sinPhase * bobAmp * (firstPersonLocal ? 1.8F : 2.6F) * Mth.DEG_TO_RAD * stanceDamp;

            swayX = tx;
            swayY = ty;
            if (firstPersonLocal) {
                eye = eye.add(right.scale(-tx)).add(camUp.scale(-ty));
            }
            dir = dir.scale(Mth.cos(pitchRad))
                    .add(camUp.scale(-Mth.sin(pitchRad)))
                    .add(right.scale(-yawSwayRad))
                    .normalize();
            right = dir.cross(Math.abs(dir.y) > 0.98 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
            camUp = right.cross(dir).normalize();
        }

        Vec3 end = eye.add(dir.scale(MAX_LASER_RANGE));
        Vec3 muzzlePos = snowHunterSniperStance
                ? eye.add(dir.scale(0.88)).add(right.scale(0.14 + swayX * 0.35)).add(camUp.scale(-0.04 + swayY * 0.35))
                : eye.add(dir.scale(0.68)).add(right.scale(0.16 + swayX * 0.45)).add(camUp.scale(-0.14 + swayY * 0.45));
        Vec3 scopePos = eye.add(dir.scale(0.54)).add(right.scale(0.14 + swayX * 0.30)).add(camUp.scale(0.05 + swayY * 0.30));
        if (shooter.getMainHandItem().is(TMMItems.XM_20)) {
            RifleWorldAnchors anchors = XM20_WORLD_ANCHORS.get(shooter.getUUID());
            if (anchors != null && (System.nanoTime() - anchors.timestampNanos()) <= ANCHOR_MAX_AGE_NANOS) {
                muzzlePos = anchors.laserPos();
                scopePos = anchors.scopePos();
            }
        }

        // 1. 方块射线检测（穿透空气屏障/灯光方块，与 SniperProjectileUtil 一致）
        Vec3 clipStart = eye;
        Vec3 blockHitPos = null;
        double closestDistSqr = MAX_LASER_RANGE * MAX_LASER_RANGE;

        for (int skip = 0; skip < MAX_BARRIER_SKIPS; skip++) {
            BlockHitResult blockHit = level.clip(new ClipContext(
                    clipStart, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            if (blockHit.getType() == HitResult.Type.MISS) {
                break;
            }
            if (isBarrierBlock(level, blockHit.getBlockPos())) {
                clipStart = blockHit.getLocation().add(dir.scale(0.2));
                if (clipStart.distanceToSqr(eye) >= closestDistSqr) {
                    break;
                }
                continue;
            }
            blockHitPos = blockHit.getLocation();
            closestDistSqr = eye.distanceToSqr(blockHitPos);
            break;
        }

        // 2. 精确实体包围盒求交（先做快速射线垂直距离初筛，避免远距开镜时对大量无关实体做 AABB 分配与求交）
        Vec3 traceEnd = blockHitPos != null ? blockHitPos : end;
        double maxTraceDist = Math.sqrt(closestDistSqr);
        AABB searchBox = shooter.getBoundingBox().expandTowards(traceEnd.subtract(eye)).inflate(1.0);
        Vec3 entityHitPos = null;

        for (Entity candidate : level.getEntities(shooter, searchBox,
                e -> e != shooter && e.isAlive() && !e.isSpectator() && e.isPickable())) {
            // 快速点到射线投影剪枝：跳过明显偏离视线轴线的实体
            double rx = candidate.getX() - eye.x;
            double ry = (candidate.getY() + candidate.getBbHeight() * 0.5) - eye.y;
            double rz = candidate.getZ() - eye.z;
            double proj = rx * dir.x + ry * dir.y + rz * dir.z;
            if (proj < -1.5 || proj > maxTraceDist + 1.5) {
                continue;
            }
            double px = rx - dir.x * proj;
            double py = ry - dir.y * proj;
            double pz = rz - dir.z * proj;
            double rad = Math.max(candidate.getBbWidth(), candidate.getBbHeight()) + 0.75;
            if (px * px + py * py + pz * pz > rad * rad) {
                continue;
            }

            // 按当前渲染帧插值平移实体包围盒，消除移动目标的滞后
            Vec3 lerpedPos = candidate.getPosition(partialTick);
            Vec3 delta = lerpedPos.subtract(candidate.position());
            AABB box = candidate.getBoundingBox().move(delta).inflate(0.03);

            Optional<Vec3> clip = box.clip(eye, traceEnd);
            if (clip.isPresent()) {
                double d2 = eye.distanceToSqr(clip.get());
                if (d2 < closestDistSqr) {
                    closestDistSqr = d2;
                    maxTraceDist = Math.sqrt(d2);
                    entityHitPos = clip.get();
                }
            } else if (box.contains(eye)) {
                closestDistSqr = 0.0;
                maxTraceDist = 0.0;
                entityHitPos = eye.add(dir.scale(0.25));
            }
        }

        if (entityHitPos != null) {
            return new LaserTrace(muzzlePos, scopePos, entityHitPos.subtract(dir.scale(0.015)), dir, isLocal, true,
                    snowHunterSniperStance, shooter);
        }
        if (blockHitPos != null) {
            return new LaserTrace(muzzlePos, scopePos, blockHitPos.subtract(dir.scale(0.02)), dir, isLocal, false,
                    snowHunterSniperStance, shooter);
        }
        return new LaserTrace(muzzlePos, scopePos, null, dir, isLocal, false, snowHunterSniperStance, shooter);
    }

    private static boolean isBarrierBlock(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.BARRIER)
                || level.getBlockState(pos).is(Blocks.LIGHT)
                || level.getBlockState(pos).is(SREBlocks.TRAIN_LIGHT)
                || level.getBlockState(pos).is(SREBlocks.REMOTE_REDSTONE)
                || level.getBlockState(pos).is(TMMBlocks.BARRIER_PANEL)
                || level.getBlockState(pos).is(TMMBlocks.LIGHT_BARRIER);
    }
}
