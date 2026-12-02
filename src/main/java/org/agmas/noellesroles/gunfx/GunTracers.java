package org.agmas.noellesroles.gunfx;

import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

/**
 * 枪械射击轨迹广播（所有枪通用）：把弹道终点发给射手与周围观察者，
 * 客户端 {@link GunTracerRenderer} 渲染渐隐轨迹线。
 * 由服务端配置 {@link NoellesRolesConfig#gunTracerEffect} 控制（默认开启）。
 */
public final class GunTracers {

    private GunTracers() {
    }

    /** @param hit 命中的实体（null=未命中，按视线方向延伸该枪的射程）。 */
    public static void broadcast(ServerPlayer shooter, @Nullable Entity hit, ItemStack gun) {
        // 服务端侧开关：关闭时不广播任何轨迹线
        if (!NoellesRolesConfig.instance().gunTracerEffect) {
            return;
        }
        Vec3 to = hit != null
                ? hit.getBoundingBox().getCenter()
                : shooter.getEyePosition().add(shooter.getViewVector(1.0F).normalize().scale(rangeFor(gun)));
        broadcast(shooter, to, false);
    }

    public static void broadcastCustom(ServerPlayer shooter, @Nullable Entity hit, double range, boolean smoke) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 to = hit != null ? hit.getBoundingBox().getCenter()
                : eye.add(shooter.getViewVector(1.0F).normalize().scale(range));
        if (hit == null) {
            var collision = shooter.level().clip(new ClipContext(eye, to,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            if (collision.getType() == HitResult.Type.BLOCK) {
                to = collision.getLocation();
            }
        }
        broadcast(shooter, to, smoke);
    }

    private static void broadcast(ServerPlayer shooter, Vec3 to, boolean smoke) {
        GunTracerS2CPacket packet = new GunTracerS2CPacket(shooter.getId(), to.x, to.y, to.z, smoke);
        for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(tracking, packet);
        }
        ServerPlayNetworking.send(shooter, packet);
    }

    /**
     * 未命中实体时的弹道延伸距离：按每把枪各自的射程取值
     * （对应各枪客户端 {@code getGunTarget} 的射线检测距离）。
     * <ul>
     * <li>狙击枪：200 格</li>
     * <li>巡警手枪：15 格</li>
     * <li>左轮手枪 / 标准左轮 / 德林加手枪：20 格</li>
     * <li>其余枪械：兜底 20 格（多数手持枪械的通用射程）</li>
     * </ul>
     */
    public static double rangeFor(ItemStack gun) {
        if (gun.is(TMMItems.SNIPER_RIFLE)) {
            return 200.0D;
        }
        if (gun.is(ModItems.PATROLLER_REVOLVER)) {
            return 15.0D;
        }
        if (gun.is(TMMItems.REVOLVER)
                || gun.is(TMMItems.STANDARD_REVOLVER)
                || gun.is(TMMItems.DERRINGER)) {
            return 20.0D;
        }
        return 20.0D;
    }
}
