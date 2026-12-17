package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.PlayerBackSync;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.cs2.CS2SkinInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;

/**
 * 背饰穿戴/卸下管理指令（不写入 CS2 仓库，仅直接控制目标玩家当前穿戴状态）：
 * <ul>
 *     <li>{@code /sre:back equip <玩家> [背饰ID]} —— 令指定玩家穿上背饰（省略 ID 默认 {@code back_cat_maid}）</li>
 *     <li>{@code /sre:back unequip <玩家>} —— 令指定玩家脱下当前背饰</li>
 *     <li>{@code /sre:back toggle <玩家> [背饰ID]} —— 切换指定玩家的背饰穿戴状态</li>
 *     <li>{@code /maid <玩家> [on|off]} —— 猫耳黑白女仆装快捷穿脱指令（省略 on/off 为切换）</li>
 * </ul>
 * 仅 OP（权限等级 ≥ 2）可用。
 */
public final class BackAccessoryCommand {

    public static final String DEFAULT_BACK_ID = "back_cat_maid";

    private BackAccessoryCommand() {}

    private static final SuggestionProvider<CommandSourceStack> BACK_ID_SUGGESTIONS =
            (context, builder) -> {
                var ids = new ArrayList<String>();
                HashMap<String, ItemSkinManager.Skin> backSkins = ItemSkinManager.getSkins(ItemSkinManager.SkinTypes.BACK);
                if (backSkins != null) {
                    for (String name : backSkins.keySet()) {
                        if (!"default".equalsIgnoreCase(name)) {
                            ids.add(name);
                        }
                    }
                }
                if (ids.isEmpty()) {
                    ids.add(DEFAULT_BACK_ID);
                }
                return SharedSuggestionProvider.suggest(ids, builder);
            };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // 完整背饰指令：/sre:back equip|unequip|toggle <targets> [backId]
        dispatcher.register(Commands.literal("sre:back")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("equip")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> equip(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "targets"),
                                        DEFAULT_BACK_ID))
                                .then(Commands.argument("backId", StringArgumentType.word())
                                        .suggests(BACK_ID_SUGGESTIONS)
                                        .executes(ctx -> equip(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                StringArgumentType.getString(ctx, "backId"))))))
                .then(Commands.literal("unequip")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> unequip(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "targets")))))
                .then(Commands.literal("toggle")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> toggle(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "targets"),
                                        DEFAULT_BACK_ID))
                                .then(Commands.argument("backId", StringArgumentType.word())
                                        .suggests(BACK_ID_SUGGESTIONS)
                                        .executes(ctx -> toggle(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                StringArgumentType.getString(ctx, "backId")))))));

        // 快捷女仆装穿脱指令：/maid <targets> [on|off]
        dispatcher.register(Commands.literal("maid")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> toggle(ctx.getSource(),
                                EntityArgument.getPlayers(ctx, "targets"),
                                DEFAULT_BACK_ID))
                        .then(Commands.literal("on")
                                .executes(ctx -> equip(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "targets"),
                                        DEFAULT_BACK_ID)))
                        .then(Commands.literal("off")
                                .executes(ctx -> unequip(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "targets"))))));
    }

    private static String normalizeBackId(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_BACK_ID;
        }
        return raw.startsWith("back/") ? raw.substring("back/".length()) : raw;
    }

    private static int equip(CommandSourceStack source, Collection<ServerPlayer> targets, String rawBackId) {
        String backId = normalizeBackId(rawBackId);
        HashMap<String, ItemSkinManager.Skin> backSkins = ItemSkinManager.getSkins(ItemSkinManager.SkinTypes.BACK);
        if (backSkins == null || !backSkins.containsKey(backId)) {
            source.sendFailure(Component.literal("§c未知的背饰 ID: " + backId));
            return 0;
        }

        String displayName = CS2SkinInfo.getName("back/" + backId);
        for (ServerPlayer target : targets) {
            ItemSkinManager.setEquippedSkinForItemType(target, ItemSkinManager.SkinTypes.BACK, backId);
            ItemSkinManager.sync(target);
            target.displayClientMessage(
                    Component.literal("§a已为你穿上背饰：§e" + displayName).withStyle(ChatFormatting.GOLD), true);
        }

        source.sendSuccess(() -> Component.literal("§a已为 " + targets.size() + " 名玩家穿上背饰 [" + displayName + "]"), true);
        return targets.size();
    }

    private static int unequip(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer target : targets) {
            ItemSkinManager.setEquippedSkinForItemType(target, ItemSkinManager.SkinTypes.BACK, PlayerBackSync.DEFAULT);
            ItemSkinManager.sync(target);
            target.displayClientMessage(
                    Component.literal("§7已为你脱下背饰").withStyle(ChatFormatting.GRAY), true);
        }

        source.sendSuccess(() -> Component.literal("§a已为 " + targets.size() + " 名玩家脱下背饰"), true);
        return targets.size();
    }

    private static int toggle(CommandSourceStack source, Collection<ServerPlayer> targets, String rawBackId) {
        String backId = normalizeBackId(rawBackId);
        HashMap<String, ItemSkinManager.Skin> backSkins = ItemSkinManager.getSkins(ItemSkinManager.SkinTypes.BACK);
        if (backSkins == null || !backSkins.containsKey(backId)) {
            source.sendFailure(Component.literal("§c未知的背饰 ID: " + backId));
            return 0;
        }

        String displayName = CS2SkinInfo.getName("back/" + backId);
        int equippedCount = 0;
        int unequippedCount = 0;
        for (ServerPlayer target : targets) {
            String current = PlayerBackSync.getBack(target);
            if (backId.equalsIgnoreCase(current)) {
                ItemSkinManager.setEquippedSkinForItemType(target, ItemSkinManager.SkinTypes.BACK, PlayerBackSync.DEFAULT);
                ItemSkinManager.sync(target);
                target.displayClientMessage(
                        Component.literal("§7已为你脱下背饰：§f" + displayName).withStyle(ChatFormatting.GRAY), true);
                unequippedCount++;
            } else {
                ItemSkinManager.setEquippedSkinForItemType(target, ItemSkinManager.SkinTypes.BACK, backId);
                ItemSkinManager.sync(target);
                target.displayClientMessage(
                        Component.literal("§a已为你穿上背饰：§e" + displayName).withStyle(ChatFormatting.GOLD), true);
                equippedCount++;
            }
        }

        final int eq = equippedCount;
        final int un = unequippedCount;
        source.sendSuccess(() -> Component.literal(
                "§a已切换背饰 [" + displayName + "]：穿上 " + eq + " 人，脱下 " + un + " 人"), true);
        return targets.size();
    }
}
