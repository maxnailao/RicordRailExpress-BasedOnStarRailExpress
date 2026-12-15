package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;

import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * 新手教程的单人快捷启动命令。
 *
 * <p>教程模式不要求地图支持、不要求准备区、单人即可开始。
 * 教程世界可以在命令方块里执行 {@code /tmm:tutorial} 来启动。</p>
 */
public class TutorialCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:tutorial")
                .requires(source -> source.hasPermission(2))
                .executes(context -> start(context.getSource())));
    }

    private static int start(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game.isRunning()) {
            source.sendFailure(Component.translatable("game.start_error.game_running"));
            return 0;
        }
        if (level.players().isEmpty()) {
            source.sendFailure(Component.translatable("game.start_error.not_enough_players",
                    SREGameModes.TUTORIAL_MODE.minPlayerCount));
            return 0;
        }

        GameUtils.startGame(level, SREGameModes.TUTORIAL_MODE,
                GameConstants.getInTicks(SREGameModes.TUTORIAL_MODE.defaultStartTime, 0));
        source.sendSuccess(
                () -> Component.translatable("commands.sre.tutorial.started")
                        .withStyle(style -> style.withColor(0x00FF00)),
                true);
        return 1;
    }
}
