package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.network.MapIntroData;
import io.wifi.starrailexpress.network.SyncMapConfigPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public class ReloadMapConfigCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:reload")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("vote_map_config").executes(ReloadMapConfigCommand::reloadMapConfig)));
    }

    static void reloadMaps(net.minecraft.server.MinecraftServer server) {
        io.wifi.starrailexpress.mapbackground.MapBackgroundServer.reload(server);
        ServerMapConfig.reload(server);
        MapIntroData.invalidate();
        SyncMapConfigPayload.sendToAllPlayers();
    }

    private static int reloadMapConfig(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        try {
            reloadMaps(source.getServer());
            source.sendSuccess(
                    () -> Component.translatable("commands.sre.reloadmapconfig.success")
                            .withStyle(style -> style.withColor(0x00FF00)),
                    true);
            SRE.LOGGER.info("Map config is reloaded by {}!", source.getTextName());
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("commands.sre.reloadmapconfig.fail", e.getMessage()));
            SRE.LOGGER.error("Map config reload failed.", e);
            return 0;
        }

    }
}