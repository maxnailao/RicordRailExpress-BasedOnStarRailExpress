package org.agmas.noellesroles.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.transition.LooseEndAwakenPayload;
import org.agmas.noellesroles.game.transition.LooseEndPreviewPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionRules;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

public final class LooseEndTestCommand {
    private static final int DEFAULT_SECONDS = 14;

    private LooseEndTestCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("loose_end_test")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("preview")
                                .executes(context -> preview(context.getSource(), DEFAULT_SECONDS))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(4, 60))
                                        .executes(context -> preview(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "seconds")))))
                        .then(Commands.literal("burst").executes(context -> burst(context.getSource())))
                        .then(Commands.literal("activate")
                                .executes(context -> activate(context.getSource(), DEFAULT_SECONDS))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(0, 60))
                                        .executes(context -> activate(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "seconds")))))));
    }

    private static int preview(CommandSourceStack source, int seconds) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var target = RefugeeComponent.pickLooseEndVariant(player);
        ServerPlayNetworking.send(player, new LooseEndPreviewPayload(seconds * 1000, displayRole(player),
                target.identifier(), false));
        return 1;
    }

    private static int burst(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var target = RefugeeComponent.pickLooseEndVariant(player);
        ServerPlayNetworking.send(player, new LooseEndAwakenPayload(player.getUUID(), displayRole(player),
                target.identifier(), player.getX(), player.getY(), player.getZ(), true, false));
        return 1;
    }

    private static int activate(CommandSourceStack source, int seconds) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() != GameStatus.ACTIVE) {
            source.sendSuccess(() -> Component.literal("当前没有进行中的对局，已切换到亡命徒演出预览。"), false);
            return preview(source, Math.max(4, seconds));
        }
        if (ModRoles.isLooseEndVariant(game.getRole(player))) {
            source.sendFailure(Component.literal("你已经是亡命徒，当前可以使用预览指令。"));
            return 0;
        }
        WorldModifierComponent.KEY.get(level).addModifier(player.getUUID(), SEModifiers.REFUGEE);
        player.setGameMode(GameType.SPECTATOR);
        player.setCamera(player);
        RefugeeComponent.KEY.get(level).addPendingRevival(player.getUUID(), player.getX(), player.getY(),
                player.getZ(), seconds * 20);
        return 1;
    }

    private static ResourceLocation displayRole(ServerPlayer player) {
        var role = SREGameWorldComponent.KEY.get(player.serverLevel()).getRole(player);
        return role == null ? TMMRoles.CIVILIAN.identifier() : RoleTransitionRules.captureOldDisplayRole(player, role);
    }
}
