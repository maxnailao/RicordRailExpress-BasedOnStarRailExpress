package org.agmas.noellesroles.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterPlayerComponent;
import org.agmas.noellesroles.packet.SnowHunterRadarLockS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 雪原猎手「雷达锁定」3D 金黄色静止轮廓透视渲染器（纯 WorldRenderEvents，无 Mixin）。
 * <ul>
 *     <li>技能开启后共进行 8 次扫描（每 1 秒一次），每次扫描在目标当时所处位置绘制穿墙可见的金黄色人形轮廓；</li>
 *     <li>目标在两次扫描之间移动时，轮廓停留在扫描瞬间位置不跟随刷新；</li>
 *     <li>下一次扫描脉冲到达时整体刷新轮廓位置并伴随短暂高亮闪光，技能结束后立即清空所有轮廓。</li>
 * </ul>
 */
public final class SnowHunterRadarLockRenderer {

    private static final List<SnowHunterRadarLockS2CPacket.TargetSnapshot> snapshots = new ArrayList<>();
    private static long lastPulseMs = 0L;
    private static int activePulseIndex = 0;

    private SnowHunterRadarLockRenderer() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SnowHunterRadarLockS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> handlePacket(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        OnGameFinishedClient.EVENT.register(SnowHunterRadarLockRenderer::clear);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(SnowHunterRadarLockRenderer::render);
    }

    private static void handlePacket(SnowHunterRadarLockS2CPacket payload) {
        if (payload.pulseIndex() <= 0 || payload.targets().isEmpty()) {
            clear();
            return;
        }
        snapshots.clear();
        snapshots.addAll(payload.targets());
        activePulseIndex = payload.pulseIndex();
        lastPulseMs = Util.getMillis();
    }

    public static List<SnowHunterRadarLockS2CPacket.TargetSnapshot> getSnapshots() {
        return java.util.Collections.unmodifiableList(snapshots);
    }

    public static long getLastPulseMs() {
        return lastPulseMs;
    }

    public static void clear() {
        snapshots.clear();
        activePulseIndex = 0;
        lastPulseMs = 0L;
    }

    private static void render(WorldRenderContext context) {
        if (snapshots.isEmpty() || activePulseIndex <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) {
            clear();
            return;
        }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || !SREClient.isPlayerAliveAndInSurvival()
                || !SREClient.gameComponent.isRole(self, ModRoles.SNOW_HUNTER)
                || org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent.isHacked(self)) {
            clear();
            return;
        }
        long elapsedSincePulse = Math.max(0L, Util.getMillis() - lastPulseMs);
        SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(self).orElse(null);
        if (comp == null || !comp.isRadarDeployed() || comp.isRadarSignalLost(self)) {
            clear();
            return;
        }
        // 避免首包比 CCA 同步早到达时误清空；超过 1.4 秒仍未处于激活态时兜底清理
        if (!comp.isSkillActive() && elapsedSincePulse > 1400L) {
            clear();
            return;
        }
        // 每次 1s 脉冲刷新时前 220ms 产生提亮闪光，随后保持清晰稳定的阵营分色轮廓（杀手红 / 杀手中立紫 / 其余绿）
        float flash = elapsedSincePulse < 220L ? (1.0f - elapsedSincePulse / 220.0f) : 0.0f;
        float decay = Mth.clamp(1.0f - (elapsedSincePulse / 1350.0f) * 0.22f, 0.72f, 1.0f);
        float fillA = (0.22f + 0.14f * flash) * decay;
        float lineA = Math.min(1.0f, (0.94f + 0.06f * flash) * decay);

        Vec3 camPos = context.camera().getPosition();
        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // Pass 1: 半透明阵营色人形剪影填充（确保远距离穿墙一眼识别人体轮廓与阵营）
        BufferBuilder fillBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (SnowHunterRadarLockS2CPacket.TargetSnapshot snap : snapshots) {
            float[] rgb = resolveFactionRgb(snap.colorCode(), flash, false);
            poseStack.pushPose();
            poseStack.translate(snap.x() - camPos.x, snap.y() - camPos.y, snap.z() - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-snap.bodyYaw()));
            Matrix4f mat = poseStack.last().pose();
            emitHumanoidFill(fillBuf, mat, snap.poseCode(), rgb[0], rgb[1], rgb[2], fillA);
            poseStack.popPose();
        }
        MeshData fillMesh = fillBuf.build();
        if (fillMesh != null) {
            BufferUploader.drawWithShader(fillMesh);
        }

        // Pass 2: 锐利阵营色人形边框线（穿墙高亮轮廓线）
        RenderSystem.lineWidth(2.4f);
        BufferBuilder lineBuf = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (SnowHunterRadarLockS2CPacket.TargetSnapshot snap : snapshots) {
            float[] rgb = resolveFactionRgb(snap.colorCode(), flash, true);
            poseStack.pushPose();
            poseStack.translate(snap.x() - camPos.x, snap.y() - camPos.y, snap.z() - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-snap.bodyYaw()));
            Matrix4f mat = poseStack.last().pose();
            emitHumanoidEdges(lineBuf, mat, snap.poseCode(), rgb[0], rgb[1], rgb[2], lineA);
            poseStack.popPose();
        }
        MeshData lineMesh = lineBuf.build();
        if (lineMesh != null) {
            BufferUploader.drawWithShader(lineMesh);
        }

        RenderSystem.lineWidth(1.0f);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 按阵营编码返回对应轮廓 RGB：杀手=红、杀手中立=紫、其余=绿 */
    private static float[] resolveFactionRgb(byte colorCode, float flash, boolean brightEdge) {
        float baseR, baseG, baseB;
        switch (colorCode) {
            case SnowHunterRadarLockS2CPacket.COLOR_KILLER_RED -> {
                baseR = 1.00f;
                baseG = brightEdge ? 0.22f : 0.16f;
                baseB = brightEdge ? 0.24f : 0.18f;
            }
            case SnowHunterRadarLockS2CPacket.COLOR_NEUTRAL_KILLER_PURPLE -> {
                baseR = brightEdge ? 0.78f : 0.68f;
                baseG = brightEdge ? 0.34f : 0.24f;
                baseB = 1.00f;
            }
            default -> {
                baseR = brightEdge ? 0.26f : 0.18f;
                baseG = brightEdge ? 0.98f : 0.88f;
                baseB = brightEdge ? 0.48f : 0.36f;
            }
        }
        float mix = flash * 0.55f;
        return new float[] {
                Mth.lerp(mix, baseR, 1.0f),
                Mth.lerp(mix, baseG, 1.0f),
                Mth.lerp(mix, baseB, 1.0f)
        };
    }

    /** 根据静止姿势码输出 6 个标准玩家部位（头、躯干、双臂、双腿）的半透明面 */
    private static void emitHumanoidFill(BufferBuilder bb, Matrix4f mat, byte poseCode,
            float r, float g, float b, float a) {
        if (poseCode == 2) {
            // 伏地 / 游泳卧姿
            addBoxFill(bb, mat, -0.24f, 0.05f, 0.35f, 0.24f, 0.53f, 0.83f, r, g, b, a);   // 头
            addBoxFill(bb, mat, -0.24f, 0.06f, -0.38f, 0.24f, 0.34f, 0.35f, r, g, b, a);  // 躯干
            addBoxFill(bb, mat, -0.46f, 0.06f, -0.25f, -0.24f, 0.30f, 0.35f, r, g, b, a); // 右臂
            addBoxFill(bb, mat, 0.24f, 0.06f, -0.25f, 0.46f, 0.30f, 0.35f, r, g, b, a);   // 左臂
            addBoxFill(bb, mat, -0.23f, 0.04f, -1.05f, -0.02f, 0.28f, -0.38f, r, g, b, a); // 右腿
            addBoxFill(bb, mat, 0.02f, 0.04f, -1.05f, 0.23f, 0.28f, -0.38f, r, g, b, a);   // 左腿
            return;
        }
        float yOff = (poseCode == 1) ? -0.24f : 0.0f;
        float legTop = (poseCode == 1) ? 0.62f : 0.75f;
        float torsoTop = legTop + 0.72f;
        // 双腿
        addBoxFill(bb, mat, -0.23f, 0.00f, -0.12f, -0.01f, legTop, 0.12f, r, g, b, a);
        addBoxFill(bb, mat, 0.01f, 0.00f, -0.12f, 0.23f, legTop, 0.12f, r, g, b, a);
        // 躯干
        addBoxFill(bb, mat, -0.24f, legTop, -0.13f, 0.24f, torsoTop, 0.13f, r, g, b, a);
        // 双臂
        addBoxFill(bb, mat, -0.46f, legTop + 0.04f, -0.12f, -0.24f, torsoTop, 0.12f, r, g, b, a);
        addBoxFill(bb, mat, 0.24f, legTop + 0.04f, -0.12f, 0.46f, torsoTop, 0.12f, r, g, b, a);
        // 头部
        addBoxFill(bb, mat, -0.24f, torsoTop, -0.24f + yOff * 0.18f, 0.24f, torsoTop + 0.48f, 0.24f + yOff * 0.18f, r, g, b, a);
    }

    /** 根据静止姿势码输出 6 个标准玩家部位的线框轮廓 */
    private static void emitHumanoidEdges(BufferBuilder bb, Matrix4f mat, byte poseCode,
            float r, float g, float b, float a) {
        if (poseCode == 2) {
            addBoxEdges(bb, mat, -0.24f, 0.05f, 0.35f, 0.24f, 0.53f, 0.83f, r, g, b, a);
            addBoxEdges(bb, mat, -0.24f, 0.06f, -0.38f, 0.24f, 0.34f, 0.35f, r, g, b, a);
            addBoxEdges(bb, mat, -0.46f, 0.06f, -0.25f, -0.24f, 0.30f, 0.35f, r, g, b, a);
            addBoxEdges(bb, mat, 0.24f, 0.06f, -0.25f, 0.46f, 0.30f, 0.35f, r, g, b, a);
            addBoxEdges(bb, mat, -0.23f, 0.04f, -1.05f, -0.02f, 0.28f, -0.38f, r, g, b, a);
            addBoxEdges(bb, mat, 0.02f, 0.04f, -1.05f, 0.23f, 0.28f, -0.38f, r, g, b, a);
            return;
        }
        float yOff = (poseCode == 1) ? -0.24f : 0.0f;
        float legTop = (poseCode == 1) ? 0.62f : 0.75f;
        float torsoTop = legTop + 0.72f;
        addBoxEdges(bb, mat, -0.23f, 0.00f, -0.12f, -0.01f, legTop, 0.12f, r, g, b, a);
        addBoxEdges(bb, mat, 0.01f, 0.00f, -0.12f, 0.23f, legTop, 0.12f, r, g, b, a);
        addBoxEdges(bb, mat, -0.24f, legTop, -0.13f, 0.24f, torsoTop, 0.13f, r, g, b, a);
        addBoxEdges(bb, mat, -0.46f, legTop + 0.04f, -0.12f, -0.24f, torsoTop, 0.12f, r, g, b, a);
        addBoxEdges(bb, mat, 0.24f, legTop + 0.04f, -0.12f, 0.46f, torsoTop, 0.12f, r, g, b, a);
        addBoxEdges(bb, mat, -0.24f, torsoTop, -0.24f + yOff * 0.18f, 0.24f, torsoTop + 0.48f, 0.24f + yOff * 0.18f, r, g, b, a);
    }

    private static void addBoxFill(BufferBuilder bb, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a) {
        // Bottom (-Y)
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y0, z1).setColor(r, g, b, a);
        // Top (+Y)
        bb.addVertex(m, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z0).setColor(r, g, b, a);
        // North (-Z)
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z0).setColor(r, g, b, a);
        // South (+Z)
        bb.addVertex(m, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y0, z1).setColor(r, g, b, a);
        // West (-X)
        bb.addVertex(m, x0, y0, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        // East (+X)
        bb.addVertex(m, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z1).setColor(r, g, b, a);
    }

    private static void addBoxEdges(BufferBuilder bb, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a) {
        // 底面 4 条边
        line(bb, m, x0, y0, z0, x1, y0, z0, r, g, b, a);
        line(bb, m, x1, y0, z0, x1, y0, z1, r, g, b, a);
        line(bb, m, x1, y0, z1, x0, y0, z1, r, g, b, a);
        line(bb, m, x0, y0, z1, x0, y0, z0, r, g, b, a);
        // 顶面 4 条边
        line(bb, m, x0, y1, z0, x1, y1, z0, r, g, b, a);
        line(bb, m, x1, y1, z0, x1, y1, z1, r, g, b, a);
        line(bb, m, x1, y1, z1, x0, y1, z1, r, g, b, a);
        line(bb, m, x0, y1, z1, x0, y1, z0, r, g, b, a);
        // 4 条竖边
        line(bb, m, x0, y0, z0, x0, y1, z0, r, g, b, a);
        line(bb, m, x1, y0, z0, x1, y1, z0, r, g, b, a);
        line(bb, m, x1, y0, z1, x1, y1, z1, r, g, b, a);
        line(bb, m, x0, y0, z1, x0, y1, z1, r, g, b, a);
    }

    private static void line(BufferBuilder bb, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a) {
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
    }
}
