package org.agmas.noellesroles.game.roles.neutral.chara;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** 由各枪械保留原有射程、耗弹与冷却判定。 */
public interface GunTarget {
    float distanceTo(Entity entity);
    double distanceToSqr(Entity entity);
    boolean shotByGun(ServerPlayer shooter);
}
