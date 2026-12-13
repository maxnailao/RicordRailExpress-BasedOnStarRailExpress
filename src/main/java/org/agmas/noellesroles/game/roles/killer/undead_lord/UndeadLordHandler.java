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

package org.agmas.noellesroles.game.roles.killer.undead_lord;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGiveKillerBalance;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.UndeadLordRoleData;

/** 统一注册尸体复苏与局末清理；职业赋予/撤销由 RoleData 生命周期负责，避免重复初始化。 */
public class UndeadLordHandler {
    private static boolean registered;

    public static void init() {
        if (registered) return;
        registered = true;
        OnGiveKillerBalance.EVENT.register((victim, killer, reason) -> {
            if (!SREGameWorldComponent.KEY.get(killer.level()).isRole(killer, ModRoles.UNDEAD_LORD)) return 0;
            // GameMode 会再加通用击杀奖励，这里只补差额，感染与直接击杀共用一次结算。
            return NoellesRolesConfig.HANDLER.instance().undeadLordKillCoinReward - GameConstants.getMoneyPerKill();
        });
        OnGameEnd.EVENT.register((level, world) -> {
            for (ServerPlayer player : level.players()) {
                var data = RoleData.getNullable(UndeadLordRoleData.class, player);
                if (data != null) data.clear();
            }
        });
        OnRoleSkillUse.AFTER.register((player, role) -> {
            var data = RoleData.getNullable(UndeadLordRoleData.class, player);
            if (data != null) {
                var skill = data.takeUsedSkill();
                if (skill != null) {
                    var config = NoellesRolesConfig.HANDLER.instance();
                    int seconds = skill.equals(UndeadLordRole.COMMAND_SKILL_ID)
                            ? config.undeadLordCommandCooldownSeconds : config.undeadLordSummonCooldownSeconds;
                    SREAbilityPlayerComponent.KEY.get(player).setSkillCooldown(skill, UndeadLordRole.secondsToTicks(seconds));
                }
            }
            return true;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (!(player instanceof ServerPlayer lord) || !(entity instanceof PlayerBodyEntity body)
                    || !lord.server.isSameThread() || !UndeadLordRole.canAct(lord)) {
                return InteractionResult.PASS;
            }
            if (!UndeadLordRole.canReachCorpse(lord, body) || body.getPlayerUuid() == null) {
                return InteractionResult.FAIL;
            }
            var bodyData = PlayerBodyEntityComponent.KEY.get(body);
            if (bodyData.isFakeBody || DoomedSinnerBodyEntity.isDoomedSinnerBody(body)) {
                return fail(lord, "message.noellesroles.undead_lord.fake_body");
            }
            if (body.isNonInteractable() || body.isLocked()) {
                return InteractionResult.FAIL;
            }
            // 已复活玩家遗留的尸体不能再使用；离线死者的合法尸体仍可复苏。
            ServerPlayer deceased = lord.server.getPlayerList().getPlayer(body.getPlayerUuid());
            if (pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(level)
                    .getRevivalTime(body.getPlayerUuid()) >= 0) return InteractionResult.FAIL;
            if (deceased != null && (GameUtils.isPlayerAliveAndSurvival(deceased)
                    || DefibrillatorComponent.KEY.get(deceased).isDead)) return InteractionResult.FAIL;
            var data = RoleData.getNullable(UndeadLordRoleData.class, lord);
            if (data == null) return InteractionResult.PASS;
            if (data.getSouls() < 1) return fail(lord, "message.noellesroles.undead_lord.no_souls");
            if (!data.canRaiseFromCorpse()) {
                return fail(lord, "message.noellesroles.undead_lord.max_reached", data.maxActiveUndead());
            }
            if (data.getRaiseCooldownTicks() > 0) {
                return fail(lord, "message.noellesroles.undead_lord.cooldown",
                        (data.getRaiseCooldownTicks() + 19) / 20);
            }

            if (!data.spawnUndeadAt(lord.serverLevel(), body.position(), body.getPlayerUuid(),
                    UndeadEntity.DEFAULT_LIFETIME)) return InteractionResult.FAIL;
            body.discard();
            data.finishCorpseRaise();
            level.playSound(null, lord.blockPosition(), SoundEvents.SOUL_ESCAPE.value(),
                    SoundSource.HOSTILE, 1.0f, 0.6f);
            lord.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.raised")
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            return InteractionResult.CONSUME;
        });
    }

    private static InteractionResult fail(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(ChatFormatting.RED), true);
        return InteractionResult.FAIL;
    }
}
