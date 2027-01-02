package org.agmas.noellesroles.game.roles.neutral.chara;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** 由各枪械保留原有射程、耗弹与冷却判定。 */
public interface GunTarget {
    /**
     * 默认转发至 {@link Entity#distanceTo(Entity)}：
     * 避免生产环境重映射后 {@code Entity.distanceTo -> method_5739} 与自定义接口方法名脱钩引发 {@link AbstractMethodError}。
     */
    default float distanceTo(Entity entity) {
        return this instanceof Entity self ? self.distanceTo(entity) : Float.MAX_VALUE;
    }

    /**
     * 默认转发至 {@link Entity#distanceToSqr(Entity)}（同上，防止重映射后接口方法抽象缺失）。
     */
    default double distanceToSqr(Entity entity) {
        return this instanceof Entity self ? self.distanceToSqr(entity) : Double.MAX_VALUE;
    }

    boolean shotByGun(ServerPlayer shooter);
}
