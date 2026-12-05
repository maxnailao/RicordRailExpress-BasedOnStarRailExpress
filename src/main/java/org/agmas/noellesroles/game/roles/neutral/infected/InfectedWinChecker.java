package org.agmas.noellesroles.game.roles.neutral.infected;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

/**
 * 疫使胜利检测器
 * 使用纵火犯的逻辑来防止游戏结束
 */
public class InfectedWinChecker {
    
    private static final int TICK_INTERVAL = 20;    // 每20 tick（1秒）执行一次检查（原来每tick执行，减少95%）
    
    /**
     * 检查场上是否存在医生、故障机器人或其它免疫中毒的职业（都能阻止疫使时刻并让乘客获胜）
     */
    private static boolean hasDoctor(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (gameWorldComponent.isRole(player, ModRoles.DOCTOR)) {
                return true;
            }
            if (gameWorldComponent.isRole(player, ModRoles.GLITCH_ROBOT)) {
                return true;
            }
            // 免疫中毒的职业（如蜜蜂家族）同样不会因感染致死，等价于故障机器人
            var role = gameWorldComponent.getRole(player);
            if (role != null && !role.canBePoisoned()) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * 检查场上是否没有纵火犯（忽略乘客）
     */
    private static boolean noPyromaniac(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        ResourceLocation arsonistId = ResourceLocation.fromNamespaceAndPath("stupid_express", "arsonist");
        
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            var role = gameWorldComponent.getRole(player);
            if (role != null) {
                ResourceLocation roleId = role.identifier();
                if (roleId != null && roleId.equals(arsonistId)) {
                    return false;  // 发现纵火犯
                }
            }
        }
        return true;  // 没有纵火犯
    }
    
    /**
     * 检查场上是否没有平民（乘客）和纵火犯
     * 当没有这些角色时，疫使可以正常结束游戏
     */
    private static boolean noPassengersAndPyromaniac(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        // 纵火犯的标识符
        ResourceLocation arsonistId = ResourceLocation.fromNamespaceAndPath("stupid_express", "arsonist");
        
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            // 跳过疫使
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                continue;
            }
            // 跳过被感染者（他们会被疫使控制）
            InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.get(player);
            if (infectedComponent != null && infectedComponent.infectedTicks > 0) {
                continue;
            }
            var role = gameWorldComponent.getRole(player);
            if (role != null) {
                // 检查是否是乘客阵营（平民）
                if (role.isInnocent()) {
                    return false;
                }
                // 检查是否是纵火犯（通过 ResourceLocation 比较）
                ResourceLocation roleId = role.identifier();
                if (roleId != null && roleId.equals(arsonistId)) {
                    return false;
                }
            }
        }
        return true;
    }
    
    /**
     * 清除所有玩家的感染状态
     */
    private static void clearAllInfection(ServerLevel level) {
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.get(player);
            if (infectedComponent != null && infectedComponent.infectedTicks > 0) {
                infectedComponent.cure();
            }
        }
    }

    /**
     * 注册疫使胜利检测事件
     */
    public static void registerEvent() {
        // 胜利检测事件
        AllowGameEnd.EVENT.register((serverWorld, winStatus, isLooseEndsMode) -> {
            // 亡命时刻失败回溯正在排队：这一 tick 的胜负先不结算，否则会在回溯前把对局直接结束。
            if (RefugeeComponent.KEY.get(serverWorld).isPendingRestore) {
                return WinStatus.NONE;
            }
            // 时间耗尽时疫使不阻止，判定乘客胜利
            if (winStatus == WinStatus.TIME) {
                return WinStatus.NOT_MODIFY;
            }

            boolean wasAccelerated = MomentManager.isActive(serverWorld, MomentType.INFECTED);
            if (wasAccelerated && MomentManager.isPaused(serverWorld, MomentType.INFECTED)) {
                return WinStatus.NOT_MODIFY;
            }

            var gameWorldComponent = SREGameWorldComponent.KEY.get(serverWorld);
            var players = serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival);
            
            boolean infectedAlive = false;
            int infectedCount = 0;
            int totalAlive = players.size();
            int infectedInfectedCount = 0; // 被感染的非疫使玩家数量
            
            for (ServerPlayer player : players) {
                if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                    infectedAlive = true;
                    infectedCount++;
                }
                
                // 检查玩家是否被感染
                InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.get(player);
                if (infectedComponent != null && infectedComponent.infectedTicks > 0) {
                    if (!gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                        infectedInfectedCount++;
                    }
                }
            }
            
            // 只有疫使存活（必须进入疫使时刻才能胜利）
            if (infectedAlive && totalAlive == infectedCount && wasAccelerated) {
                // 清除所有感染状态
                clearAllInfection(serverWorld);
                // 疫使胜利 - 算作杀手胜利
                RoleUtils.customWinnerWin(serverWorld, WinStatus.KILLERS,
                    org.agmas.noellesroles.role.ModRoles.INFECTED.identifier().getPath(),
                    java.util.OptionalInt.of(org.agmas.noellesroles.role.ModRoles.INFECTED.color()));
                return WinStatus.KILLERS;
            }

            // 疫使存活且其他所有玩家都被感染（必须进入疫使时刻才能胜利）
            if (infectedAlive && infectedInfectedCount == totalAlive - infectedCount && wasAccelerated) {
                // 清除所有感染状态
                clearAllInfection(serverWorld);
                // 疫使胜利 - 算作杀手胜利
                RoleUtils.customWinnerWin(serverWorld, WinStatus.KILLERS,
                    org.agmas.noellesroles.role.ModRoles.INFECTED.identifier().getPath(),
                    java.util.OptionalInt.of(org.agmas.noellesroles.role.ModRoles.INFECTED.color()));
                return WinStatus.KILLERS;
            }

            // 如果是杀手胜利，疫使不阻止
            if (winStatus == WinStatus.KILLERS) {
                return WinStatus.NOT_MODIFY;
            }

            // 防止乘客胜利 - 疫使存活时阻止游戏结束判定
            if (infectedAlive && winStatus == WinStatus.PASSENGERS) {
                // 条件4：纵火犯阵亡+有医生，无论是否进入疫使时刻都判定乘客胜利
                if (noPyromaniac(serverWorld, gameWorldComponent) && hasDoctor(serverWorld, gameWorldComponent)) {
                    return WinStatus.PASSENGERS;
                }
                
                // wasAccelerated=true时的特殊处理
                if (wasAccelerated) {
                    // 条件3：无乘客和纵火犯时疫使胜利
                    if (noPassengersAndPyromaniac(serverWorld, gameWorldComponent)) {
                        // 清除所有感染状态
                        clearAllInfection(serverWorld);
                        RoleUtils.customWinnerWin(serverWorld, WinStatus.KILLERS,
                            ModRoles.INFECTED.identifier().getPath(),
                            java.util.OptionalInt.of(ModRoles.INFECTED.color()));
                        return WinStatus.KILLERS;
                    }
                    // 条件3：有纵火犯存在时阻止游戏结束
                    return WinStatus.NONE;
                }
                
                // wasAccelerated=false时阻止乘客胜利
                return WinStatus.NONE;
            }

            return WinStatus.NOT_MODIFY;
        });

        ServerTickEvents.END_WORLD_TICK.register(level -> {
            if (level.getGameTime() % TICK_INTERVAL == 0) {
                checkMoment(level);
            }
        });
    }

    private static void checkMoment(ServerLevel level) {
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || MomentManager.isPaused(level, MomentType.INFECTED)) {
            return;
        }

        var alive = level.getPlayers(GameUtils::isPlayerAliveAndSurvival);
        ServerPlayer infected = null;
        boolean canStart = true;
        for (ServerPlayer player : alive) {
            var role = game.getRole(player);
            if (game.isRole(player, ModRoles.INFECTED)) {
                infected = player;
            }
            if (game.isRole(player, ModRoles.DOCTOR) || game.isRole(player, ModRoles.GLITCH_ROBOT)
                    || (role != null && (role.isKiller() || !role.canBePoisoned()))
                    || ModRoles.isLooseEndVariant(role) || player.hasEffect(ModEffects.SAFE_TIME)) {
                canStart = false;
            }
        }

        if (infected == null) {
            boolean stashed = level.players().stream()
                    .anyMatch(player -> PelicanManager.isStashed(player) && game.isRole(player, ModRoles.INFECTED));
            if (!stashed && MomentManager.isActive(level, MomentType.INFECTED)) {
                setAccelerated(level, false);
                MomentManager.end(level, MomentType.INFECTED);
            }
            return;
        }

        if (canStart && MomentManager.canTrigger(level, MomentType.INFECTED)) {
            forceStartMoment(infected);
        }
        if (MomentManager.isActive(level, MomentType.INFECTED)) {
            checkAndTriggerLastInfected(level);
        }
    }

    public static boolean forceStartMoment(ServerPlayer infected) {
        ServerLevel level = infected.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRole(infected, ModRoles.INFECTED) || MomentManager.isPaused(level, MomentType.INFECTED)
                || !MomentManager.trigger(level, MomentType.INFECTED)) {
            return false;
        }

        setAccelerated(level, true);
        Component message = Component.translatable("message.noellesroles.infected.time.triggered")
                .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD);
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, new BroadcastMessageS2CPacket(message));
            if (game.isRole(player, ModRoles.INFECTED) && GameUtils.isPlayerAliveAndSurvival(player)) {
                SREAbilityPlayerComponent.KEY.get(player).resetAllCooldowns();
            }
        }
        SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.event.infected.plague_time",
                GameReplayUtils.getReplayPlayerDisplayText(infected, true)));
        return true;
    }

    private static void setAccelerated(ServerLevel level, boolean accelerated) {
        InfectedPlayerComponent.setSpreadAcceleratedForAll(level, accelerated);
        var game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (game.isRole(player, ModRoles.INFECTED)) {
                var component = ModComponents.INFECTED.get(player);
                component.spreadAccelerated = accelerated;
                component.sync();
            }
        }
    }

    public static void onInfectedReleasedFromPelican(ServerLevel level) {
        checkMoment(level);
    }

    /**
     * 检查场上所有非疫使玩家是否都被感染，如果是则触发全部致死并刷新疫使冷却至3秒。
     */
    static void checkAndTriggerLastInfected(ServerLevel serverWorld) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverWorld);
        var players = serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival);
        ServerPlayer infectedPlayer = null;
        int totalNonInfected = 0;
        for (ServerPlayer player : players) {
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                infectedPlayer = player;
                continue;
            }
            InfectedPlayerComponent ic = ModComponents.INFECTED.get(player);
            if (ic.infectedTicks <= 0) totalNonInfected++;
        }
        if (infectedPlayer == null || totalNonInfected > 0) return;
        SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.get(infectedPlayer);
        abilityComponent.resetAllCooldowns();
        abilityComponent.cooldown = GameConstants.getInTicks(0, 3);
        abilityComponent.getSkillState(SRE.id("infected_infect")).cooldown = abilityComponent.cooldown;
        abilityComponent.sync();
        for (ServerPlayer player : players) {
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) continue;
            InfectedPlayerComponent ic = ModComponents.INFECTED.get(player);
            if (ic.infectedTicks > 0 && InfectedPlayerComponent.canDieFromInfection(player)) {
                GameUtils.killPlayer(player, true, infectedPlayer,
                        InfectedPlayerComponent.INFECTION_DEATH_REASON, true);
            }
        }
    }

}
