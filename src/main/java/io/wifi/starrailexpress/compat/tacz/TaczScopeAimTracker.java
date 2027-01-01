package io.wifi.starrailexpress.compat.tacz;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 实时追踪 TaCZ XM-20 第一人称瞄准镜分划（{@code division}）在屏幕上的真实晃动位置：
 * <ul>
 *     <li>在 {@code BedrockAttachmentModel.render} 阶段记录分划中心经手部模型视图与投影矩阵变换后的 NDC 坐标；</li>
 *     <li>在世界渲染阶段用世界相机投影矩阵将同一屏幕 NDC 反投影为世界射线，保证红色激光点逐帧精准对齐晃动的瞄准镜中心；</li>
 *     <li>同时缓存实时晃动世界射线对应的 {@code (pitch, yaw)}，供开火瞬间发给服务端同步真实弹着点。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class TaczScopeAimTracker {

    private static final long RETICLE_MAX_AGE_NANOS = 120_000_000L;
    private static final long AIM_MAX_AGE_NANOS = 150_000_000L;

    public record SwayedWorldAim(Vec3 origin, Vec3 direction, float pitchDeg, float yawDeg) {
    }

    private static volatile float lastNdcX = 0.0f;
    private static volatile float lastNdcY = 0.0f;
    private static volatile long lastNdcTimeNanos = 0L;

    private static volatile SwayedWorldAim latestWorldAim = null;
    private static volatile long latestWorldAimNanos = 0L;

    private TaczScopeAimTracker() {
    }

    /** 由第一人称倍镜渲染阶段写入当前分划中心在屏幕上的 NDC 坐标（[-1, 1]）。 */
    public static void recordScopeReticleNdc(float ndcX, float ndcY) {
        if (!Float.isFinite(ndcX) || !Float.isFinite(ndcY)) {
            return;
        }
        // 仅在开镜时（分划进入视野中心区域）记录，避免腰射时倍镜在右下角导致异常偏移
        if (Math.abs(ndcX) > 0.85f || Math.abs(ndcY) > 0.85f) {
            return;
        }
        lastNdcX = ndcX;
        lastNdcY = ndcY;
        lastNdcTimeNanos = System.nanoTime();
    }

    public static void clear() {
        lastNdcX = 0.0f;
        lastNdcY = 0.0f;
        lastNdcTimeNanos = 0L;
        latestWorldAim = null;
        latestWorldAimNanos = 0L;
    }

    /**
     * 使用当前帧的世界相机与世界投影矩阵，将瞄准镜分划的屏幕 NDC 反投影为精确世界射线并缓存。
     * 若当前无新鲜倍镜分划数据（例如未装倍镜或刚退出开镜），返回 {@code null}。
     */
    public static SwayedWorldAim resolveLocalSwayedAim(Camera camera, Matrix4f worldProjection) {
        if (camera == null || worldProjection == null) {
            return null;
        }
        if ((System.nanoTime() - lastNdcTimeNanos) > RETICLE_MAX_AGE_NANOS) {
            return null;
        }
        float m00 = worldProjection.m00();
        float m11 = worldProjection.m11();
        if (Math.abs(m00) < 1.0E-5f || Math.abs(m11) < 1.0E-5f) {
            return null;
        }

        float tanX = lastNdcX / m00;
        float tanY = lastNdcY / m11;

        Vector3f lookF = camera.getLookVector();
        Vector3f leftF = camera.getLeftVector();
        Vector3f upF = camera.getUpVector();

        Vec3 forward = new Vec3(lookF.x(), lookF.y(), lookF.z());
        Vec3 right = new Vec3(-leftF.x(), -leftF.y(), -leftF.z());
        Vec3 up = new Vec3(upF.x(), upF.y(), upF.z());

        Vec3 dir = forward.add(right.scale(tanX)).add(up.scale(tanY));
        if (dir.lengthSqr() < 1.0E-7D) {
            return null;
        }
        dir = dir.normalize();

        // 与 Minecraft Entity.calculateViewVector(pitch, yaw) 严格互逆：
        // x = -sin(yaw)*cos(pitch), y = -sin(pitch), z = cos(yaw)*cos(pitch)
        float yawDeg = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitchDeg = (float) Math.toDegrees(-Math.asin(Mth.clamp(dir.y, -1.0D, 1.0D)));

        SwayedWorldAim aim = new SwayedWorldAim(camera.getPosition(), dir, pitchDeg, yawDeg);
        latestWorldAim = aim;
        latestWorldAimNanos = System.nanoTime();
        return aim;
    }

    /** 供客户端开火瞬间读取最新晃动瞄准角；超时则返回 null（回退默认视角中心）。 */
    public static SwayedWorldAim getFreshWorldAim() {
        SwayedWorldAim aim = latestWorldAim;
        if (aim == null) {
            return null;
        }
        if ((System.nanoTime() - latestWorldAimNanos) > AIM_MAX_AGE_NANOS) {
            return null;
        }
        return aim;
    }
}
