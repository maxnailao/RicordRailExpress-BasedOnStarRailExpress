package org.agmas.noellesroles.commands;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchManager;
import org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchPlayerComponent;
import org.agmas.noellesroles.game.transition.RoleTransitionRules;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

public final class PreWitchTestCommand {
    private PreWitchTestCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("prewitch_test")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> activate(context.getSource(), context.getSource().getPlayerOrException()))
                        .then(Commands.literal("activate")
                                .executes(context -> activate(context.getSource(),
                                        context.getSource().getPlayerOrException())))
                        .then(Commands.literal("preview")
                                .executes(context -> preview(context.getSource(),
                                        context.getSource().getPlayerOrException(), false))
                                .then(Commands.literal("quick")
                                        .executes(context -> preview(context.getSource(),
                                                context.getSource().getPlayerOrException(), true))))
                        .then(Commands.literal("reset")
                                .executes(context -> reset(context.getSource(),
                                        context.getSource().getPlayerOrException())))));
    }

    private static int activate(CommandSourceStack source, ServerPlayer player) {
        var game = SREGameWorldComponent.KEY.get(player.serverLevel());
        if (!game.isRunning()) {
            sendPreview(player, false);
            source.sendSuccess(() -> Component.literal(
                    "当前未在对局中，已直接为你预览「预备魔女 → 魔女」转职动画；开局后再执行即可触发真实转职。"), false);
            return 1;
        }

        preparePreWitch(player, game);
        PreWitchManager.forceTransform(player);
        if (!game.isRole(player, ModRoles.MAJO)) {
            source.sendFailure(Component.literal("转职未完成，当前职业仍未变为魔女。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("已触发「预备魔女 → 魔女」转职。"), false);
        return 1;
    }

    private static int preview(CommandSourceStack source, ServerPlayer player, boolean quick) {
        sendPreview(player, quick);
        source.sendSuccess(() -> Component.literal(quick
                ? "正在预览「预备魔女 → 魔女」速切动画。"
                : "正在预览「预备魔女 → 魔女」隆重动画。"), false);
        return 1;
    }

    private static int reset(CommandSourceStack source, ServerPlayer player) {
        var game = SREGameWorldComponent.KEY.get(player.serverLevel());
        if (!game.isRunning()) {
            source.sendFailure(Component.literal("请在对局中执行重置。"));
            return 0;
        }
        preparePreWitch(player, game);
        source.sendSuccess(() -> Component.literal("已切回预备魔女，可以再次执行 /prewitch_test activate。"), false);
        return 1;
    }

    private static void preparePreWitch(ServerPlayer player, SREGameWorldComponent game) {
        if (!game.isRole(player, ModRoles.PRE_WITCH)) {
            RoleUtils.changeRole(player, ModRoles.PRE_WITCH, false, false, false, false);
        }
        PreWitchPlayerComponent.KEY.get(player).resetForTestTransform();
    }

    private static void sendPreview(ServerPlayer player, boolean quick) {
        ServerPlayNetworking.send(player, RoleTransitionRules.createPreWitchPreview(quick));
    }
}
