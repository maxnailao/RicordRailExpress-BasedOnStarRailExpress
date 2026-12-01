package io.wifi.starrailexpress.leaderboard;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /sre:verify <验证码>} —— 在游戏内完成网站账号验证。
 *
 * <p>网站注册时会给出一个 6 位验证码。只有真的以该游戏 ID 登录服务器的人才能执行这条命令，
 * 因此它能证明「这个游戏 ID 属于你」，同时用于：
 * <ul>
 *   <li>注册：验证通过后才真正创建网站账号</li>
 *   <li>绑定：给已登录账号再绑一个游戏 ID 时做归属证明</li>
 * </ul>
 *
 * <p>任何玩家都能用，不需要 OP。网络请求在后台线程，不占服务器 tick。
 */
public final class VerifyCommand {

    private VerifyCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:verify")
                .then(Commands.argument("code", StringArgumentType.word())
                        .executes(context -> {
                            ServerPlayer player;
                            try {
                                player = context.getSource().getPlayerOrException();
                            } catch (Exception exception) {
                                context.getSource().sendFailure(Component.literal("这条命令只能由玩家执行"));
                                return 0;
                            }
                            String code = StringArgumentType.getString(context, "code").trim();
                            if (!code.matches("\\d{6}")) {
                                context.getSource().sendFailure(Component.literal("§c验证码是 6 位数字"));
                                return 0;
                            }
                            context.getSource().sendSuccess(
                                    () -> Component.literal("§7正在向网站验证…"), false);
                            LeaderboardPusher.verifyInGame(player, code, message ->
                                    context.getSource().sendSuccess(() -> Component.literal(message), false));
                            return 1;
                        })));
    }
}
