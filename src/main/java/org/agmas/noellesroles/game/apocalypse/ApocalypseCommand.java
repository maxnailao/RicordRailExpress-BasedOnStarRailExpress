package org.agmas.noellesroles.game.apocalypse;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.utils.RoleUtils;

final class ApocalypseCommand {
    private ApocalypseCommand() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var trigger = Commands.argument("player", EntityArgument.player());
            var seal = Commands.argument("player", EntityArgument.player()).executes(context -> {
                ServerPlayer player = EntityArgument.getPlayer(context, "player");
                Knight type = Knight.forRole(RoleUtils.getPlayerRole(player), false);
                if (type != null && ApocalypseManager.issueSeal(player, type, true)) return 1;
                context.getSource().sendFailure(ApocalypseManager.message("invalid"));
                return 0;
            });
            for (Knight type : Knight.values()) {
                trigger.then(Commands.literal(type.id()).executes(context -> {
                    if (ApocalypseManager.reveal(EntityArgument.getPlayer(context, "player"), type, true)) return 1;
                    context.getSource().sendFailure(ApocalypseManager.message("invalid"));
                    return 0;
                }));
                seal.then(Commands.literal(type.id()).executes(context -> {
                    if (ApocalypseManager.issueSeal(EntityArgument.getPlayer(context, "player"), type, true)) return 1;
                    context.getSource().sendFailure(ApocalypseManager.message("invalid"));
                    return 0;
                }));
            }
            dispatcher.register(Commands.literal("sre:apocalypse").requires(source -> source.hasPermission(2))
                    .then(Commands.literal("trigger").then(trigger))
                    .then(Commands.literal("seal").then(seal))
                    .then(Commands.literal("status").executes(context -> {
                        ServerLevel level = context.getSource().getLevel();
                        context.getSource().sendSuccess(() -> ApocalypseManager.message("status",
                                ApocalypseManager.revealed(level), ApocalypseManager.hosts(level)), false);
                        return 1;
                    }))
                    .then(Commands.literal("reset").executes(context -> {
                        ApocalypseManager.reset(context.getSource().getLevel());
                        context.getSource().sendSuccess(() -> ApocalypseManager.message("reset"), false);
                        return 1;
                    })));
        });
    }
}
