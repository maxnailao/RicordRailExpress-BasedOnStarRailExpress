/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.game.roles.neutral.monokuma;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants.DeathReasons;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRules;

public class MonokumaEventHandler {
    public static void register() {
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (!(killer instanceof ServerPlayer shooter) || killer == victim
                    || !DeathReasons.REVOLVER.equals(reason) || !shooter.getMainHandItem().is(TMMItems.REVOLVER)) {
                return true;
            }
            return !WorldModifierComponent.KEY.get(shooter.level()).isModifier(shooter, SEModifiers.BLACK_WHITE)
                    || shooter.getRandom().nextBoolean();
        });
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(MonokumaEventHandler::allowDeath);
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (victim instanceof ServerPlayer dead && killer instanceof ServerPlayer bear
                    && killer != victim && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(bear)) {
                RoleData.ifPresent(MonokumaRoleData.class, bear, data -> data.onTrialKill(dead));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                RoleData.ifPresent(MonokumaRoleData.class, handler.getPlayer(), MonokumaRoleData::clear));
    }

    private static boolean allowDeath(Player victim, Player killer, ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer player) || DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)
                || DeathReasons.DEATH_AFK.equals(reason) || DeathReasons.DISCONNECT.equals(reason)
                || DeathReasons.SHOT_INNOCENT.equals(reason) || DeathReasons.BACKFIRE.equals(reason)
                || ArsonistRules.IGNITED.equals(reason)) return true;

        var level = player.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning()) return true;
        if (game.isRole(player, ModRoles.MONOKUMA)) {
            if (!isPrimeBear(player) || killer != null && ModRoles.isLooseEndVariant(game.getRole(killer))) return true;
            boolean good = false;
            boolean bad = false;
            for (ServerPlayer survivor : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(survivor)) continue;
                var role = game.getRole(survivor);
                if (role == null) continue;
                good |= role.isInnocent();
                bad |= role.isKiller();
                if (good && bad) return false;
            }
            return true;
        }

        var modifiers = WorldModifierComponent.KEY.get(level);
        if (!modifiers.isModifier(player, SEModifiers.BLACK_WHITE)
                || RefugeeComponent.KEY.get(level).isAnyRevivals) return true;

        var server = level.getServer();
        // 黑白转职可能触发其他职业的清理逻辑，留到当前攻击流程返回后执行。
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (player.hasDisconnected() || player.level() != level || !game.isRunning()
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                    || !modifiers.isModifier(player, SEModifiers.BLACK_WHITE)) return;
            try {
                modifiers.removeModifier(player, SEModifiers.BLACK_WHITE);
                RoleUtils.dropAndClearAllSatisfiedItems(player, TMMItemTags.GUNS);
                RoleUtils.changeRole(player, ModRoles.MONOKUMA);
                RoleData.ifPresent(MonokumaRoleData.class, player, MonokumaRoleData::onHitTriggered);
                ReplayEventLog.record("replay.event.modifier.black_white", ReplayEventLog.player(player));
            } catch (RuntimeException e) {
                Noellesroles.LOGGER.error("Failed to start Monokuma trial", e);
            }
        }));
        return false;
    }

    public static boolean isPrimeBear(Player player) {
        var data = RoleData.getNullable(MonokumaRoleData.class, player);
        return data != null && data.phase == 3 && data.isPrime;
    }

    public static boolean isMonokumaBearForm(Player player) {
        var data = RoleData.getNullable(MonokumaRoleData.class, player);
        return data != null && data.phase == 3;
    }

    public static boolean isInFrenzy(Player player) {
        var data = RoleData.getNullable(MonokumaRoleData.class, player);
        return data != null && data.phase == 2;
    }
}
