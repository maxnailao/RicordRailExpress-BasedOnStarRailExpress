package org.agmas.noellesroles;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.dual_gunner.DualGunnerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.OptionalInt;

public class CustomWinnerClass {

    public static void registerCustomWinners() {
        AllowGameEnd.EVENT.register((serverLevel, winStatus, isLooseEnd) -> {
            if (isLooseEnd) {
                return WinStatus.NOT_MODIFY;
            }
            var refugeeCCA = RefugeeComponent.KEY.get(serverLevel);
            if (refugeeCCA.isPendingRestore || refugeeCCA.isCharaRewindActive()) {
                return WinStatus.NONE;
            }
            if (winStatus == WinStatus.TIME && CharaMeta.isGenocideRunning(serverLevel)) {
                return WinStatus.NONE;
            }
            var gameComponent = SREGameWorldComponent.KEY.get(serverLevel);

            // 亡命徒变体（屠夫/清算者）在场时，拦截杀手/乘客的常规胜利与超时结局，让游戏继续；
            // 亡命徒死亡后不再拦截，恢复正常胜负判定
            boolean regularEnding = winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS
                    || winStatus == WinStatus.TIME;
            if (regularEnding) {
                for (var player : serverLevel.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(player)
                            && ModRoles.isLooseEndVariant(gameComponent.getRole(player))) {
                        return WinStatus.NONE;
                    }
                }
            }

            boolean hasFurandoru = false;
            boolean hasThiefAlive = false;
            boolean hasPelicanAlive = false;
            boolean hasKidnapperAlive = false;
            boolean hasWanghunAlive = false;
            boolean hasMonokumaAlive = false;
            boolean hasDualGunnerAlive = false;

            boolean deferredNone = false;
            int alivePlayerCount = 0;
            for (var player : serverLevel.players()) {
                if (gameComponent.isRole(player, ModRoles.kidnapper) && !GameUtils.isPlayerEliminated(player)) {
                    hasKidnapperAlive = true;
                }
                if (gameComponent.getRole(player) instanceof org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole
                        && !GameUtils.isPlayerEliminated(player)) {
                    hasWanghunAlive = true;
                }
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    alivePlayerCount++;
                    SRERole role = gameComponent.getRole(player);
                    if (role != null) {
                        if (role instanceof org.agmas.noellesroles.game.apocalypse.CustomWinnerRoleInterface cwr) {
                            WinStatus result = cwr.checkWin(player, winStatus);
                            if (result != WinStatus.NOT_MODIFY) {
                                if (result == WinStatus.NONE && role instanceof org.agmas.noellesroles.game.roles.neutral.chara.CharaRole) {
                                    deferredNone = true;
                                } else {
                                    return result;
                                }
                            }
                        }
                        if (role instanceof CustomWinnerRole cwr) {
                            WinStatus resultWinStatus = cwr.checkWin(player, winStatus);
                            if (resultWinStatus != WinStatus.NOT_MODIFY) {
                                if (resultWinStatus == WinStatus.NONE) {
                                    deferredNone = true;
                                } else {
                                    if (resultWinStatus == WinStatus.CUSTOM) {
                                        cwr.win(player);
                                    }
                                    return resultWinStatus;
                                }
                            }
                        }
                    }
                    if (gameComponent.isRole(player, ModRoles.THIEF)) {
                        hasThiefAlive = true;
                    }
                    if (gameComponent.isRole(player, RedHouseRoles.FURANDORU)) {
                        hasFurandoru = true;
                    }
                    if (gameComponent.isRole(player, ModRoles.PELICAN)) {
                        hasPelicanAlive = true;
                    }
                    if (gameComponent.isRole(player, ModRoles.MONOKUMA)) {
                        hasMonokumaAlive = true;
                    }
                    if (gameComponent.isRole(player, ModRoles.DUAL_GUNNER)) {
                        hasDualGunnerAlive = true;
                    }
                }
            }

            if (hasFurandoru) {
                if (alivePlayerCount <= 1 || winStatus.equals(WinStatus.TIME)) {
                    RoleUtils.customWinnerWin(serverLevel, "furandoru", RedHouseRoles.FURANDORU.color());
                    return WinStatus.CUSTOM;
                }
                if (!winStatus.equals(WinStatus.NONE))
                    return WinStatus.NONE;
            }
            if (hasThiefAlive && ThiefPlayerComponent.checkThiefVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }

            if (CandleBearerPlayerComponent.checkCandleBearerVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }

            if (org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent
                    .checkDoomedSinnerVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }

            for (ServerPlayer player : serverLevel.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(player) || !gameComponent.isRole(player, ModRoles.RAVEN)) continue;
                RavenPlayerComponent raven = ModComponents.RAVEN.get(player);
                if (raven.kills >= raven.requiredKills && raven.requiredKills > 0) {
                    RoleUtils.customWinnerWin(serverLevel, WinStatus.CUSTOM, ModRoles.RAVEN_ID.getPath(), OptionalInt.of(ModRoles.RAVEN.color()));
                    return WinStatus.CUSTOM;
                }
            }

            if (hasDualGunnerAlive && DualGunnerPlayerComponent.checkDualGunnerVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }

            // 阿蒙「终幕·寻找阿蒙」：存在持有寄宿体的存活阿蒙时进入终幕并阻止常规结算；
            // 终幕结束（撑过 2 分钟或杀光众人）由组件自身宣布 CUSTOM 胜利。
            WinStatus amonResult = org.agmas.noellesroles.role_data.neutral.AmonRoleData
                    .handleGameEnd(serverLevel, winStatus);
            if (amonResult != WinStatus.NOT_MODIFY) {
                return amonResult;
            }

            // 鹈鹕存活时检查独立胜利
            if (PelicanPlayerComponent.checkPelicanVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }

            // 蜜蜂家族独立胜利
            if (org.agmas.noellesroles.game.roles.neutral.beefamily.BeeFamilyManager
                    .checkBeeFamilyVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }
            // 蜜蜂家族存活时阻止游戏结束
            if (org.agmas.noellesroles.game.roles.neutral.beefamily.BeeFamilyManager
                    .shouldPreventGameEnd(serverLevel)
                    && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS)) {
                return WinStatus.NONE;
            }

            // 教父家族独立胜利
            if (org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager.checkMafiaVictory(serverLevel)) {
                return WinStatus.CUSTOM;
            }
            // 教父存活时阻止游戏结束
            if (org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager.shouldPreventGameEnd(serverLevel)
                    && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS)) {
                return WinStatus.NONE;
            }
            // 鹈鹕是唯一存活玩家时独立胜利（仅鹈鹕存活，或仅鹈鹕+黑白存活）
            if (hasPelicanAlive && (alivePlayerCount == 1 || (alivePlayerCount == 2 && hasMonokumaAlive))) {
                RoleUtils.customWinnerWin(serverLevel,
                        ModRoles.PELICAN_ID.getPath(),
                        ModRoles.PELICAN.color());
                return WinStatus.CUSTOM;
            }
            // 鹈鹕存活时阻止乘客/杀手胜利导致游戏结束（参考纵火犯）
            if (hasPelicanAlive && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS)) {
                return WinStatus.NONE;
            }
            // 布谷鸟胜利：在常规结局和年兽/纵火犯胜利时判定，优先级大于纵火犯和年兽
            if (regularEnding && CharaMeta.isGenocideRunning(serverLevel)) return WinStatus.NONE;
            if (regularEnding || winStatus == WinStatus.NIAN_SHOU) {
                if (CuckooPlayerComponent.checkCuckooVictory(serverLevel)) {
                    return WinStatus.CUSTOM;
                }
            }

            if (winStatus.equals(WinStatus.TIME) || winStatus.equals(WinStatus.PASSENGERS)
                    || winStatus.equals(WinStatus.LOOSE_END)) {
                var players = serverLevel.players();
                for (var player : players) {
                    if (GameUtils.isPlayerAliveAndSurvival(player))
                        if (gameComponent.isRole(player, ModRoles.NIAN_SHOU)) {
                            // 年兽存活时，使用 RoleUtils.customWinnerWin 设置 CustomWinnerID
                            // RoleUtils.customWinnerWin(serverLevel, WinStatus.NIAN_SHOU, "nianshou",
                            // null);
                            return WinStatus.NIAN_SHOU;
                        }
                }
            }
            if (winStatus.equals(WinStatus.LOOSE_END)) {
                var players = serverLevel.players();
                for (var player : players) {
                    if (GameUtils.isPlayerAliveAndSurvival(player))
                        if (ModRoles.isLooseEndVariant(gameComponent.getRole(player))) {
                            return WinStatus.LOOSE_END;
                        }
                }
                return hasKidnapperAlive || hasWanghunAlive ? WinStatus.NONE : WinStatus.PASSENGERS;
            }
            // 在既有独立胜利检查之后拦截常规阵营结局；超时同样属于好人胜利。
            if ((hasKidnapperAlive || hasWanghunAlive) && regularEnding) {
                return WinStatus.NONE;
            }
            return deferredNone ? WinStatus.NONE : WinStatus.NOT_MODIFY;
        });

        // NONE 会中断后续监听器。等默认阶段的独立胜利全部判定后，双枪客才阻止普通阵营提前获胜。
        var dualGunnerPhase = Noellesroles.id("dual_gunner_faction_check");
        AllowGameEnd.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, dualGunnerPhase);
        AllowGameEnd.EVENT.register(dualGunnerPhase, (serverLevel, winStatus, isLooseEnd) -> {
            if (isLooseEnd || (winStatus != WinStatus.KILLERS && winStatus != WinStatus.PASSENGERS)) {
                return WinStatus.NOT_MODIFY;
            }
            var gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
            for (var player : serverLevel.players()) {
                if (gameComponent.isRole(player, ModRoles.DUAL_GUNNER) && !GameUtils.isPlayerEliminated(player)) {
                    return WinStatus.NONE;
                }
            }
            return WinStatus.NOT_MODIFY;
        });
    }
}
