package org.agmas.noellesroles.game.roles.innocence.coward;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;

/**
 * 胆小鬼「被枪声吓死」判定入口。
 *
 * <p>
 * 监听 {@link OnRevolverUsed}：任何走标准手枪开火流程的武器（左轮/德林加/沙鹰/消音/双枪等）
 * 开火后，对射手 20 格内的胆小鬼各做一次恐惧判定。匪徒左轮、燧发枪、零一五、处刑枪
 * 有各自的网络包，不经过该事件，因此在它们的开火收尾处直接调用 {@link #onGunFired(ServerPlayer)}。
 * </p>
 *
 * <p>
 * 具体概率与冷却在 {@link CowardRoleData} 内统一处理。
 * </p>
 */
public final class CowardScareHandler {

    private CowardScareHandler() {
    }

    public static void register() {
        OnRevolverUsed.EVENT.register((shooter, target) -> onGunFired(shooter));
    }

    /**
     * 一名玩家用手枪开火：对 20 格内所有存活且职业为胆小鬼的玩家做一次恐惧判定。
     *
     * @param shooter 开枪者（可能为 {@code null}）
     */
    public static void onGunFired(ServerPlayer shooter) {
        if (shooter == null) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(shooter.level());
        if (!gameWorld.isRunning()) {
            return;
        }

        double radiusSqr = CowardRoleData.GUN_SCARE_RADIUS * CowardRoleData.GUN_SCARE_RADIUS;
        for (ServerPlayer player : shooter.serverLevel().players()) {
            if (player == shooter) {
                continue;
            }
            if (!gameWorld.isRole(player, ModRoles.COWARD)) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (player.distanceToSqr(shooter) > radiusSqr) {
                continue;
            }
            CowardRoleData data = RoleData.getNullable(CowardRoleData.class, player);
            if (data != null) {
                data.tryGunScare();
            }
        }
    }
}
