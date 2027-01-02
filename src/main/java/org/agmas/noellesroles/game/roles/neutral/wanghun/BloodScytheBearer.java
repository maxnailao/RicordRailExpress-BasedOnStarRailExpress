package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.server.level.ServerPlayer;

/**
 * 亡魂职业数据的镰刃挂载入口。
 * 后续由亡魂 RoleData 实现，统一校验审判、破盾、暂存、护盾和击杀距离加成。
 * 物品自身不执行普通死亡，避免提前绕开二阶段的暂存与回归语义。
 */
public interface BloodScytheBearer extends RoleData {
    boolean canWieldBloodScythe();

    /** 返回当前审判的距离加成，物品侧仍限制在零至一格。 */
    float bloodScytheReachBonus();

    /** 服务端确认命中后交给职业处理。成功接受命中返回 true，不能直接信任客户端。 */
    boolean onBloodScytheHit(ServerPlayer attacker, ServerPlayer target);
}
