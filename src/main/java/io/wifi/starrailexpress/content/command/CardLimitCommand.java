package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.backpack.BackpackManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/**
 * 管理员动态调整「每人每天卡片使用上限」与重置今日额度的专用命令（权限 2 即可，配套 {@code CardLimitConfigScreen} GUI）。
 *
 * <ul>
 *   <li>{@code /sre:cardlimit status} — 查看当前配置</li>
 *   <li>{@code /sre:cardlimit toggle <true|false>} — 开启/关闭每日卡片使用上限</li>
 *   <li>{@code /sre:cardlimit selfselect <0..99>} — 设置每人每天自选卡可用次数（0 = 不限）</li>
 *   <li>{@code /sre:cardlimit faction <0..99>} — 设置每人每天每种阵营卡可用次数（0 = 不限）</li>
 *   <li>{@code /sre:cardlimit maxhold <0..999>} — 设置每人每种职业卡（含自选卡）最大拥有数量上限（0 = 不限）</li>
 *   <li>{@code /sre:cardlimit apply <enabled> <selfLimit> <factionLimit> [maxHold]} — GUI 一键保存并全服热同步</li>
 *   <li>{@code /sre:cardlimit reset [targets]} — 重置在线玩家或指定玩家的今日已用次数</li>
 * </ul>
 */
public final class CardLimitCommand {

    private CardLimitCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:cardlimit")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> showStatus(ctx.getSource()))
                .then(Commands.literal("status")
                        .executes(ctx -> showStatus(ctx.getSource())))
                .then(Commands.literal("toggle")
                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(ctx -> setEnabled(
                                        ctx.getSource(),
                                        BoolArgumentType.getBool(ctx, "enabled")))))
                .then(Commands.literal("selfselect")
                        .then(Commands.argument("limit", IntegerArgumentType.integer(0, 99))
                                .executes(ctx -> setSelfSelectLimit(
                                        ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "limit")))))
                .then(Commands.literal("faction")
                        .then(Commands.argument("limit", IntegerArgumentType.integer(0, 99))
                                .executes(ctx -> setFactionLimit(
                                        ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "limit")))))
                .then(Commands.literal("maxhold")
                        .then(Commands.argument("limit", IntegerArgumentType.integer(0, 999))
                                .executes(ctx -> setMaxHoldLimit(
                                        ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "limit")))))
                .then(Commands.literal("apply")
                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                .then(Commands.argument("selfLimit", IntegerArgumentType.integer(0, 99))
                                        .then(Commands.argument("factionLimit", IntegerArgumentType.integer(0, 99))
                                                .executes(ctx -> applyAll(
                                                        ctx.getSource(),
                                                        BoolArgumentType.getBool(ctx, "enabled"),
                                                        IntegerArgumentType.getInteger(ctx, "selfLimit"),
                                                        IntegerArgumentType.getInteger(ctx, "factionLimit"),
                                                        SREConfig.instance().maxCardsPerType))
                                                .then(Commands.argument("maxHold", IntegerArgumentType.integer(0, 999))
                                                        .executes(ctx -> applyAll(
                                                                ctx.getSource(),
                                                                BoolArgumentType.getBool(ctx, "enabled"),
                                                                IntegerArgumentType.getInteger(ctx, "selfLimit"),
                                                                IntegerArgumentType.getInteger(ctx, "factionLimit"),
                                                                IntegerArgumentType.getInteger(ctx, "maxHold"))))))))
                .then(Commands.literal("reset")
                        .executes(ctx -> resetAllOnline(ctx.getSource()))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> resetTargets(
                                        ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "targets"))))));
    }

    private static int showStatus(CommandSourceStack source) {
        SREConfig cfg = SREConfig.instance();
        String statusText = cfg.enableDailyCardLimit ? "§a已启用" : "§7已关闭（不限次数）";
        String selfText = cfg.dailySelfSelectCardLimit <= 0 ? "不限" : (cfg.dailySelfSelectCardLimit + " 次/天");
        String factionText = cfg.dailyFactionCardLimit <= 0 ? "不限" : (cfg.dailyFactionCardLimit + " 次/天（每种独立）");
        String maxHoldText = cfg.maxCardsPerType <= 0 ? "不限" : (cfg.maxCardsPerType + " 张/种");
        source.sendSuccess(() -> Component.literal(
                "§6[职业卡上限] §f每日总开关: " + statusText
                        + " §7| §f自选卡: §b" + selfText
                        + " §7| §f阵营卡: §e" + factionText
                        + " §7| §f拥有上限: §d" + maxHoldText
                        + " §8（未生效对局自动退回且不计次）"),
                false);
        return 1;
    }

    private static int setEnabled(CommandSourceStack source, boolean enabled) {
        SREConfig cfg = SREConfig.instance();
        cfg.enableDailyCardLimit = enabled;
        saveAndSync(source.getServer());
        source.sendSuccess(() -> Component.literal(
                "§a已" + (enabled ? "开启" : "关闭") + "每日卡片使用次数上限（已同步全服）"), true);
        return 1;
    }

    private static int setSelfSelectLimit(CommandSourceStack source, int limit) {
        SREConfig cfg = SREConfig.instance();
        cfg.dailySelfSelectCardLimit = limit;
        saveAndSync(source.getServer());
        String desc = limit <= 0 ? "不限次数" : ("每人每天最多 " + limit + " 次");
        source.sendSuccess(() -> Component.literal(
                "§a已将【自选职业卡】每日上限设为：" + desc + "（未生效不计次，已同步全服）"), true);
        return 1;
    }

    private static int setFactionLimit(CommandSourceStack source, int limit) {
        SREConfig cfg = SREConfig.instance();
        cfg.dailyFactionCardLimit = limit;
        saveAndSync(source.getServer());
        String desc = limit <= 0 ? "不限次数" : ("每人每天每种最多 " + limit + " 次");
        source.sendSuccess(() -> Component.literal(
                "§a已将【阵营职业卡】每日上限设为：" + desc + "（未生效不计次，已同步全服）"), true);
        return 1;
    }

    private static int setMaxHoldLimit(CommandSourceStack source, int limit) {
        SREConfig cfg = SREConfig.instance();
        cfg.maxCardsPerType = limit;
        saveAndSync(source.getServer());
        String desc = limit <= 0 ? "不限张数" : ("每种最多拥有 " + limit + " 张");
        source.sendSuccess(() -> Component.literal(
                "§a已将【职业卡拥有数量上限】设为：" + desc + "（已保存并同步全服）"), true);
        return 1;
    }

    private static int applyAll(CommandSourceStack source, boolean enabled, int selfLimit, int factionLimit, int maxHold) {
        SREConfig cfg = SREConfig.instance();
        cfg.enableDailyCardLimit = enabled;
        cfg.dailySelfSelectCardLimit = selfLimit;
        cfg.dailyFactionCardLimit = factionLimit;
        cfg.maxCardsPerType = Math.max(0, maxHold);
        saveAndSync(source.getServer());
        String selfDesc = selfLimit <= 0 ? "不限" : (selfLimit + " 次/天");
        String factionDesc = factionLimit <= 0 ? "不限" : (factionLimit + " 次/天");
        String maxHoldDesc = maxHold <= 0 ? "不限" : (maxHold + " 张/种");
        source.sendSuccess(() -> Component.literal(
                "§a已更新职业卡上限配置：每日总开关=" + (enabled ? "开启" : "关闭")
                        + "，自选卡=" + selfDesc
                        + "，阵营卡=" + factionDesc
                        + "，拥有上限=" + maxHoldDesc
                        + "（已保存并同步全服）"),
                true);
        return 1;
    }

    private static int resetAllOnline(CommandSourceStack source) {
        int count = BackpackManager.resetAllOnlineDailyUsage(source.getServer());
        source.sendSuccess(() -> Component.literal(
                "§a已重置当前在线 " + count + " 名玩家的今日职业卡与自选卡已用次数。"), true);
        return count;
    }

    private static int resetTargets(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer target : targets) {
            BackpackManager.resetDailyUsage(target);
            target.displayClientMessage(
                    Component.literal("管理员已重置你今日的职业卡与自选卡已用次数。")
                            .withStyle(ChatFormatting.GREEN),
                    false);
        }
        source.sendSuccess(() -> Component.literal(
                "§a已重置 " + targets.size() + " 名玩家的今日职业卡与自选卡已用次数。"), true);
        return targets.size();
    }

    private static void saveAndSync(MinecraftServer server) {
        SREConfig.HANDLER.save();
        if (server != null) {
            SREConfig.HANDLER.syncToClient(server);
        }
    }
}
