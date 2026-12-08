package org.agmas.noellesroles.game.roles.killer.jialekiller;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.ModRoles;

/**
 * JiaLe 杀手的全局事件：小丑疯魔、巫毒绑定、局末清理。
 *
 * <p>只注册一次（由 {@code ModEventsRegister} 调用），不在职业实例上注册。</p>
 */
public final class JiaLeKillerEvents {

    private JiaLeKillerEvents() {
    }

    public static void register() {
        // 小丑疯魔：沿用亡语杀手的「允许死亡」阶段。
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer player)) {
                return true;
            }
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
            if (data == null) {
                return true;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.JIALE_KILLER)) {
                return true;
            }

            // 小丑疯魔期间免疫死亡，12 秒结束后由 onPsychoOver 统一处决。
            if (data.jesterDeathPending && SREPlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0) {
                return false;
            }

            // 小丑疯魔[削弱]：被平民击杀时触发 12 秒疯魔。
            if (killer != null && gameWorld.isInnocent(killer) && data.tryJesterMadness(player)) {
                return false;
            }
            return true;
        });

        // 死亡时关闭假死技能，避免客户端残留“尸体形态”。
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer player)) {
                return;
            }
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
            if (data != null) {
                data.cancelFakeDeath(player);
            }
        });

        // 巫毒绑定：抄 VoodooDeathHandler，用「死亡后」事件结算。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer player)) {
                return;
            }
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
            if (data == null) {
                return;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.JIALE_KILLER)) {
                return;
            }
            data.cancelFakeDeath(player);
            data.tryVoodoo(player);
        });

        // 局末清掉恼鬼与假死/尸体形态，避免实体残留到下一局。
        OnGameEnd.EVENT.register((level, gameWorld) -> {
            for (ServerPlayer player : level.players()) {
                JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
                if (data != null) {
                    data.discardVexes(player);
                }
                var insane = org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.KEY
                        .get(player);
                if (insane.isActive) {
                    insane.isActive = false;
                    insane.sync();
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                            new org.agmas.noellesroles.packet.ToggleInsaneSkillC2SPacket(false));
                }
            }
        });
    }

    /** 供外部（例如商店/提示）复用的姓名判断。 */
    public static boolean isJiaLeName(Player player) {
        if (player == null || player.getGameProfile() == null) {
            return false;
        }
        String name = player.getGameProfile().getName();
        return "JiaLe1145141".equalsIgnoreCase(name) || "JiaLe0402".equalsIgnoreCase(name);
    }
}
