package io.wifi.starrailexpress.compat.tacz;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端缓存并校验 XM-20 开火瞬间的晃动瞄准角（防作弊限幅 ≤ 15°），
 * 在 {@code LivingEntityShoot.shoot} 执行期间将其同时提供给 TaCZ 子弹生成与自定义 3D 弹道广播。
 */
public final class TaczSwayAimServer {

    private static final long MAX_PENDING_AGE_MS = 500L;
    private static final float MAX_SWAY_DELTA_DEG = 15.0F;

    public record SwayAim(float pitch, float yaw, long receivedMs) {
    }

    private static final Map<UUID, SwayAim> PENDING = new ConcurrentHashMap<>();
    private static final ThreadLocal<SwayAim> ACTIVE_SHOT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SHOT_INITIALIZED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private TaczSwayAimServer() {
    }

    public static void handlePacket(ServerPlayer player, TaczSwayAimC2SPacket packet) {
        if (player == null || !Float.isFinite(packet.pitch()) || !Float.isFinite(packet.yaw())) {
            return;
        }
        if (!TaczXm20Compat.isTaczXm20(player.getMainHandItem())) {
            PENDING.remove(player.getUUID());
            return;
        }
        // 防作弊安全限幅：晃动角偏离玩家服务端真实朝向不超过 15°
        float basePitch = player.getXRot();
        float baseYaw = player.getYRot();
        float dPitch = Mth.clamp(packet.pitch() - basePitch, -MAX_SWAY_DELTA_DEG, MAX_SWAY_DELTA_DEG);
        float dYaw = Mth.clamp(Mth.wrapDegrees(packet.yaw() - baseYaw), -MAX_SWAY_DELTA_DEG, MAX_SWAY_DELTA_DEG);
        float clampedPitch = Mth.clamp(basePitch + dPitch, -90.0F, 90.0F);
        float clampedYaw = baseYaw + dYaw;
        PENDING.put(player.getUUID(), new SwayAim(clampedPitch, clampedYaw, System.currentTimeMillis()));
    }

    /** 幂等取出本次开火对应的晃动瞄准角（无论 pitch / yaw 哪个 ModifyVariable 先执行结果完全一致）。 */
    public static SwayAim getOrBeginShot(ServerPlayer player) {
        if (Boolean.TRUE.equals(SHOT_INITIALIZED.get())) {
            return ACTIVE_SHOT.get();
        }
        SHOT_INITIALIZED.set(Boolean.TRUE);
        ACTIVE_SHOT.remove();
        if (player == null || !TaczXm20Compat.isTaczXm20(player.getMainHandItem())) {
            return null;
        }
        SwayAim aim = PENDING.remove(player.getUUID());
        if (aim != null && (System.currentTimeMillis() - aim.receivedMs()) <= MAX_PENDING_AGE_MS) {
            ACTIVE_SHOT.set(aim);
            return aim;
        }
        return null;
    }

    public static SwayAim getActiveShot() {
        return ACTIVE_SHOT.get();
    }

    public static void endShot() {
        ACTIVE_SHOT.remove();
        SHOT_INITIALIZED.remove();
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            PENDING.remove(playerId);
        }
    }

    /** 将本次开火的晃动角转换为标准世界方向向量（若无晃动记录则回退玩家当前视线）。 */
    public static Vec3 resolveActiveShotDirection(ServerPlayer player) {
        SwayAim aim = ACTIVE_SHOT.get();
        if (aim == null) {
            return player.getViewVector(1.0F).normalize();
        }
        return Vec3.directionFromRotation(aim.pitch(), aim.yaw()).normalize();
    }
}
