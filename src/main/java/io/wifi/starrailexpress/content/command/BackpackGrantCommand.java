package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class BackpackGrantCommand {
    private BackpackGrantCommand() {}

    private static final SuggestionProvider<CommandSourceStack> CARD_TYPE_SUGGESTIONS =
            (context, builder) -> {
                List<String> types = new ArrayList<>();
                for (FactionCardType t : FactionCardType.values()) {
                    if (t != FactionCardType.NONE) types.add(t.questKey);
                }
                types.add("selfselect");
                return SharedSuggestionProvider.suggest(types, builder);
            };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:backpack")
                .then(Commands.literal("grant")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests(CARD_TYPE_SUGGESTIONS)
                                .executes(context -> grant(
                                        List.of(context.getSource().getPlayerOrException()),
                                        StringArgumentType.getString(context, "type"),
                                        1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 999))
                                        .executes(context -> grant(
                                                List.of(context.getSource().getPlayerOrException()),
                                                StringArgumentType.getString(context, "type"),
                                                IntegerArgumentType.getInteger(context, "count")))
                                        .then(Commands.argument("target", EntityArgument.players())
                                                .executes(context -> grant(
                                                        EntityArgument.getPlayers(context, "target"),
                                                        StringArgumentType.getString(context, "type"),
                                                        IntegerArgumentType.getInteger(context, "count")))))))
                .then(Commands.literal("take")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests(CARD_TYPE_SUGGESTIONS)
                                .executes(context -> take(
                                        List.of(context.getSource().getPlayerOrException()),
                                        StringArgumentType.getString(context, "type"),
                                        1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 999))
                                        .executes(context -> take(
                                                List.of(context.getSource().getPlayerOrException()),
                                                StringArgumentType.getString(context, "type"),
                                                IntegerArgumentType.getInteger(context, "count")))
                                        .then(Commands.argument("target", EntityArgument.players())
                                                .executes(context -> take(
                                                        EntityArgument.getPlayers(context, "target"),
                                                        StringArgumentType.getString(context, "type"),
                                                        IntegerArgumentType.getInteger(context, "count"))))))));
    }

    private static int grant(Collection<ServerPlayer> targets, String rawType, int count) {
        if ("selfselect".equalsIgnoreCase(rawType)) {
            for (ServerPlayer target : targets) {
                int before = BackpackManager.getSelfSelectCount(target);
                BackpackManager.addSelfSelectCard(target, count);
                int gained = BackpackManager.getSelfSelectCount(target) - before;
                target.sendSystemMessage(Component.literal(gained > 0
                        ? "§a获得 " + gained + " 张 自选职业卡"
                        : "§c仓库已满（上限 " + BackpackManager.getMaxCardsPerType() + " 张），未获得自选职业卡"));
            }
            return targets.size();
        }
        FactionCardType type = FactionCardType.fromString(rawType);
        if (type == FactionCardType.NONE) {
            return 0;
        }
        for (ServerPlayer target : targets) {
            int before = BackpackManager.getCardCount(target, type);
            BackpackManager.addCard(target, type, count);
            int gained = BackpackManager.getCardCount(target, type) - before;
            String cardName = Component.translatable(type.displayName).getString();
            target.sendSystemMessage(Component.literal(gained > 0
                    ? "§a获得 " + gained + " 张 " + cardName + " 卡"
                    : "§c仓库已满（上限 " + BackpackManager.getMaxCardsPerType() + " 张），未获得" + cardName + " 卡"));
        }
        return targets.size();
    }

    /** 收回职业卡：阵营卡按持有量扣除（不足则失败提示）；自选卡扣减对应数量（不低于 0）。 */
    private static int take(Collection<ServerPlayer> targets, String rawType, int count) {
        if ("selfselect".equalsIgnoreCase(rawType)) {
            for (ServerPlayer target : targets) {
                int current = BackpackManager.getSelfSelectCount(target);
                int removed = Math.min(current, count);
                BackpackManager.addSelfSelectCard(target, -removed);
                target.sendSystemMessage(Component.literal(removed > 0
                        ? "§c被收回 " + removed + " 张 自选职业卡"
                        : "§c收回失败：你没有自选职业卡"));
            }
            return targets.size();
        }
        FactionCardType type = FactionCardType.fromString(rawType);
        if (type == FactionCardType.NONE) {
            return 0;
        }
        for (ServerPlayer target : targets) {
            boolean ok = BackpackManager.removeCard(target, type, count);
            String name = Component.translatable(type.displayName).getString();
            target.sendSystemMessage(Component.literal(ok
                    ? "§c被收回 " + count + " 张 " + name + " 卡"
                    : "§c收回失败：你的 " + name + " 卡不足 " + count + " 张"));
        }
        return targets.size();
    }
}
