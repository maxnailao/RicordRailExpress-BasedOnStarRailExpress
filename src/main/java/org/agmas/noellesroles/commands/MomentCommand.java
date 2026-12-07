package org.agmas.noellesroles.commands;

import pro.fazeclan.river.stupid_express.constants.SERoles;

import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRoleData;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.game.roles.neutral.infected.InfectedWinChecker;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptCopPlayerComponent;
import org.agmas.noellesroles.utils.RoleUtils;

/** Starts one of the round moments through its existing role or event entry point. */
public class MomentCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            var root = Commands.literal("moment").requires(source -> source.hasPermission(2));
            for (Moment moment : Moment.values()) {
                root.then(Commands.literal(moment.argument)
                        .executes(context -> execute(context.getSource(), moment, context.getSource().getPlayer()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> execute(context.getSource(), moment,
                                        EntityArgument.getPlayer(context, "player")))));
            }
            root.then(Commands.literal("fake_steve").executes(context -> startFakeSteve(context.getSource())));
            dispatcher.register(root);
        });
    }

    private static int startFakeSteve(CommandSourceStack source) {
        var level = source.getLevel();
        if (SREGameWorldComponent.KEY.get(level).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.not_active"));
            return 0;
        }
        if (MomentManager.isPaused(level, MomentType.FAKE_STEVE)) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.paused"));
            return 0;
        }
        if (MomentManager.hasTriggered(level, MomentType.FAKE_STEVE)) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.fake_steve.already_started"));
            return 0;
        }
        if (!FakeSteveDirector.queueApparition(level)) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.fake_steve.failed"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.noellesroles.moment.fake_steve.success"), true);
        return 1;
    }

    private static int execute(CommandSourceStack source, Moment moment, ServerPlayer target) {
        if (target == null) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.player_required"));
            return 0;
        }
        var game = SREGameWorldComponent.KEY.get(target.serverLevel());
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.not_active"));
            return 0;
        }
        if (!target.isAlive() || !GameUtils.isPlayerAliveAndSurvival(target)) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.target_not_alive",
                    target.getDisplayName()));
            return 0;
        }
        // 时刻默认一局只能触发一次：即使当前效果已结束，本局也不允许管理员再触发一遍。
        if (MomentManager.hasTriggered(target.serverLevel(), moment.type)) {
            source.sendSuccess(() -> Component.translatable("commands.noellesroles.moment.already_active",
                    target.getDisplayName(), moment.role.getName()), false);
            return 1;
        }

        if (MomentManager.isPaused(target.serverLevel(), moment.type)) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.paused"));
            return 0;
        }

        // 使用完整转职流程初始化职业数据、物品和同步；相同职业不重新分配。
        if (!game.isRole(target, moment.role)) {
            RoleUtils.changeRole(target, moment.role);
            RoleUtils.sendWelcomeAnnouncement(target, moment.role);
        }
        if (!moment.start(target)) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.failed",
                    target.getDisplayName(), moment.role.getName()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.noellesroles.moment.success",
                target.getDisplayName(), moment.role.getName()), true);
        return 1;
    }

    private enum Moment {
        AMON("amon", ModRoles.AMON, MomentType.AMON),
        DEVIL_SISTER("devil_sister", RedHouseRoles.FURANDORU, MomentType.FURANDORU),
        CORRUPT_COP("corrupt_cop", ModRoles.CORRUPT_COP, MomentType.CORRUPT_COP),
        ARSONIST("arsonist", SERoles.ARSONIST, MomentType.ARSONIST),
        INFECTED("infected", ModRoles.INFECTED, MomentType.INFECTED);

        private final String argument;
        private final SRERole role;
        private final MomentType type;

        Moment(String argument, SRERole role, MomentType type) {
            this.argument = argument;
            this.role = role;
            this.type = type;
        }

        private boolean start(ServerPlayer target) {
            return switch (this) {
                case AMON -> RoleData.getOptional(AmonRoleData.class, target).map(AmonRoleData::forceStartMoment).orElse(false);
                case DEVIL_SISTER -> GhostPlayerComponent.KEY.get(target).forceStartFuranMoment();
                case CORRUPT_COP -> CorruptCopPlayerComponent.KEY.get(target).forceStartMoment();
                case ARSONIST -> {
                    var data = ArsonistRoleData.of(target);
                    yield data != null && data.forceStartMoment();
                }
                case INFECTED -> InfectedWinChecker.forceStartMoment(target);
            };
        }
    }
}
