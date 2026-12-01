package io.wifi.starrailexpress.leaderboard;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * 排行榜推送的即时命令。
 *
 * <ul>
 * <li>{@code /sre:leaderboard push} —— 立刻推一次（正常的增量推送，不等 10 分钟）</li>
 * <li>{@code /sre:leaderboard resync} —— 强制全量重同步（忽略本地基线，把当前生涯数据整份推上去，
 * 用于网站数据被清空 / 名字对不上时修复）</li>
 * <li>{@code /sre:leaderboard status} —— 看配置和基线状态</li>
 * </ul>
 *
 * <p>需要权限等级 3（OP）。
 */
public final class LeaderboardCommand {

    private LeaderboardCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:leaderboard")
                .requires(source -> source.hasPermission(3))
                .executes(LeaderboardCommand::status)
                .then(Commands.literal("status").executes(LeaderboardCommand::status))
                .then(Commands.literal("push").executes(context -> {
                    if (!LeaderboardPusher.requestPush(false)) {
                        context.getSource().sendFailure(Component.literal(
                                "排行榜推送未启用：先把 config 里的 leaderboardPushEnabled 设为 true"));
                        return 0;
                    }
                    context.getSource().sendSuccess(() -> Component.literal(
                            "§a已请求立即推送（增量），几秒内执行。"), true);
                    return 1;
                }))
                .then(Commands.literal("resync").executes(context -> {
                    if (!LeaderboardPusher.requestPush(true)) {
                        context.getSource().sendFailure(Component.literal(
                                "排行榜推送未启用：先把 config 里的 leaderboardPushEnabled 设为 true"));
                        return 0;
                    }
                    context.getSource().sendSuccess(() -> Component.literal(
                            "§e已请求全量重同步：下一次推送会忽略本地基线，把当前生涯数据整份覆盖到网站。"), true);
                    return 1;
                })));
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        for (String line : LeaderboardPusher.describeState()) {
            context.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }
}
