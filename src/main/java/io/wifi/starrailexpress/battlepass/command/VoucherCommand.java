package io.wifi.starrailexpress.battlepass.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.battlepass.GildedVoucherManager;
import io.wifi.starrailexpress.battlepass.GildedVoucherState;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/**
 * 曜金券管理与查询指令：{@code /sre:voucher}。
 */
public final class VoucherCommand {

    private VoucherCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:voucher")
                .then(Commands.literal("query")
                        .executes(ctx -> querySelf(ctx.getSource()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(s -> s.hasPermission(2))
                                .executes(ctx -> queryOther(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("give")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(ctx -> give(
                                                ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                IntegerArgumentType.getInteger(ctx, "amount"))))))
                .then(Commands.literal("take")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(ctx -> take(
                                                ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                IntegerArgumentType.getInteger(ctx, "amount"))))))
                .then(Commands.literal("set")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                        .executes(ctx -> set(
                                                ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                IntegerArgumentType.getInteger(ctx, "amount")))))));
    }

    private static int querySelf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("请指定目标玩家：/sre:voucher query <玩家>"));
            return 0;
        }
        return queryOther(source, player);
    }

    private static int queryOther(CommandSourceStack source, ServerPlayer target) {
        GildedVoucherState st = GildedVoucherManager.getSnapshot(target);
        source.sendSuccess(() -> Component.literal(
                "[曜金券] " + target.getGameProfile().getName()
                        + " 当前余额：" + st.balance
                        + "（累计获得 " + st.totalEarned + " / 累计消费 " + st.totalSpent + "）")
                .withStyle(ChatFormatting.GOLD), false);
        return st.balance;
    }

    private static int give(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        int count = 0;
        for (ServerPlayer p : targets) {
            if (GildedVoucherManager.add(p, amount, "command:" + source.getTextName())) {
                p.sendSystemMessage(Component.literal("[曜金券] 你获得了 " + amount + " 枚曜金券（当前余额："
                        + GildedVoucherManager.getBalance(p) + "）").withStyle(ChatFormatting.GOLD));
                count++;
            }
        }
        final int finalCount = count;
        source.sendSuccess(() -> Component.literal(
                "[曜金券] 已向 " + finalCount + " 名玩家发放 " + amount + " 枚曜金券").withStyle(ChatFormatting.GREEN), true);
        return finalCount;
    }

    private static int take(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        int count = 0;
        for (ServerPlayer p : targets) {
            int taken = GildedVoucherManager.take(p, amount, "command:" + source.getTextName());
            if (taken > 0) {
                p.sendSystemMessage(Component.literal("[曜金券] 已被扣除 " + taken + " 枚曜金券（当前余额："
                        + GildedVoucherManager.getBalance(p) + "）").withStyle(ChatFormatting.YELLOW));
                count++;
            }
        }
        final int finalCount = count;
        source.sendSuccess(() -> Component.literal(
                "[曜金券] 已对 " + finalCount + " 名玩家扣除至多 " + amount + " 枚曜金券").withStyle(ChatFormatting.GREEN), true);
        return finalCount;
    }

    private static int set(CommandSourceStack source, Collection<ServerPlayer> targets, int amount) {
        for (ServerPlayer p : targets) {
            GildedVoucherManager.set(p, amount, "command:" + source.getTextName());
            p.sendSystemMessage(Component.literal("[曜金券] 你的曜金券余额已被设为 " + amount)
                    .withStyle(ChatFormatting.GOLD));
        }
        source.sendSuccess(() -> Component.literal(
                "[曜金券] 已将 " + targets.size() + " 名玩家的曜金券设为 " + amount).withStyle(ChatFormatting.GREEN), true);
        return targets.size();
    }
}
