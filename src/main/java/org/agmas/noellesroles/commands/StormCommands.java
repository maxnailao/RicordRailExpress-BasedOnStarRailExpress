package org.agmas.noellesroles.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.scene.BlizzardManager;

public final class StormCommands {
    private StormCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("stopsnow_now")
                    .requires(source -> source.hasPermission(2))
                    .executes(ctx -> stop(ctx.getSource(), false)));
            dispatcher.register(Commands.literal("stopsandstorm_now")
                    .requires(source -> source.hasPermission(2))
                    .executes(ctx -> stop(ctx.getSource(), true)));
            dispatcher.register(Commands.literal("sandstorm_now")
                    .requires(source -> source.hasPermission(2))
                    .executes(ctx -> start(ctx.getSource(), 20))
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(1, Integer.MAX_VALUE / 20))
                            .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")))));
        });
    }

    private static int start(CommandSourceStack source, int seconds) {
        var level = source.getServer().overworld();
        if (!SREGameWorldComponent.KEY.get(level).isRunning()) {
            source.sendFailure(Component.translatable("command.sre.storm.no_game"));
            return 0;
        }
        if (!BlizzardManager.triggerSandstorm(level, seconds)) {
            source.sendFailure(Component.translatable("command.sre.storm.already_active"));
            return 0;
        }
        return 1;
    }

    private static int stop(CommandSourceStack source, boolean sand) {
        var level = source.getServer().overworld();
        boolean stopped = sand ? BlizzardManager.stopSandstorm(level) : BlizzardManager.forceStopAll(level);
        if (!stopped) {
            source.sendSuccess(() -> Component.translatable(sand ? "command.sre.storm.no_sand"
                    : "command.sre.storm.no_snow"), false);
        }
        return 1;
    }
}
