package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/**
 * /giveShard &lt;player&gt; add|set|take|get [amount]
 * <p>
 * 操作 CS2 仓库里的神话碎片（{@link CS2InventoryComponent#addMythicShards(int)}）。
 * 仅 OP（权限等级 ≥ 2）可用。
 * </p>
 */
public final class GiveShardCommand {

    private GiveShardCommand() {}

    private static final int MAX_AMOUNT = 1_000_000;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("giveShard")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.players())
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, MAX_AMOUNT))
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "amount"), Mode.ADD))))
                        .then(Commands.literal("take")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, MAX_AMOUNT))
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "amount"), Mode.TAKE))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, MAX_AMOUNT))
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "amount"), Mode.SET))))
                        .then(Commands.literal("get")
                                .executes(ctx -> executeGet(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "player"))))));
    }

    private enum Mode {
        ADD, TAKE, SET
    }

    private static int execute(CommandSourceStack source, Collection<ServerPlayer> targets,
                               int amount, Mode mode) {
        for (ServerPlayer target : targets) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(target);
            switch (mode) {
                case ADD -> inv.addMythicShards(amount);
                case TAKE -> {
                    int current = inv.getMythicShards();
                    int removed = Math.min(current, amount);
                    if (removed > 0) {
                        inv.spendMythicShards(removed);
                    }
                }
                case SET -> {
                    int current = inv.getMythicShards();
                    if (amount > current) {
                        inv.addMythicShards(amount - current);
                    } else if (amount < current) {
                        inv.spendMythicShards(current - amount);
                    }
                }
            }
            inv.sync();
            int now = inv.getMythicShards();
            target.displayClientMessage(
                    Component.literal("§d[神话碎片] §a当前神话碎片: §e" + now).withStyle(ChatFormatting.GOLD), true);
        }
        final int n = targets.size();
        final String label = switch (mode) {
            case ADD -> "发放";
            case TAKE -> "扣除";
            case SET -> "设定";
        };
        source.sendSuccess(() -> Component.literal("§a[神话碎片] 已" + label + " " + n
                + " 名玩家的神话碎片（" + amount + "）"), true);
        return targets.size();
    }

    private static int executeGet(CommandSourceStack source, Collection<ServerPlayer> targets) {
        int total = 0;
        for (ServerPlayer target : targets) {
            total += CS2InventoryComponent.KEY.get(target).getMythicShards();
        }
        final int t = total;
        source.sendSuccess(() -> Component.literal("§a[神话碎片] 合计: " + t), true);
        return total;
    }
}
