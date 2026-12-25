package io.wifi.starrailexpress.battlepass.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.wifi.starrailexpress.battlepass.BattlePassConfigManager;
import io.wifi.starrailexpress.battlepass.BattlePassDataManager;
import io.wifi.starrailexpress.battlepass.BattlePassSeasonConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;

/**
 * 赛季通行证管理员指令集：{@code /sre:passadmin}。
 */
public final class BattlePassAdminCommand {

    private BattlePassAdminCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:passadmin")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            BattlePassConfigManager.reloadAndBroadcast(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "[赛季通行证] 已热重载硬盘配置并同步全服，当前赛季："
                                            + BattlePassConfigManager.getActiveSeason().seasonId)
                                    .withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                .then(Commands.literal("switch")
                        .then(Commands.argument("seasonId", StringArgumentType.word())
                                .executes(ctx -> {
                                    String sid = StringArgumentType.getString(ctx, "seasonId");
                                    boolean ok = BattlePassConfigManager.switchActiveSeason(sid, ctx.getSource().getServer());
                                    if (!ok) {
                                        ctx.getSource().sendFailure(Component.literal("[赛季通行证] 找不到赛季：" + sid));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "[赛季通行证] 已切换生效赛季为 " + sid + "，在线玩家未领奖励已发送至列车邮箱")
                                            .withStyle(ChatFormatting.GOLD), true);
                                    return 1;
                                })))
                .then(Commands.literal("unlock")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                    int cnt = 0;
                                    for (ServerPlayer p : targets) {
                                        if (BattlePassDataManager.grantPremiumByAdmin(p, "cmd:" + ctx.getSource().getTextName())) {
                                            cnt++;
                                        }
                                    }
                                    final int fCnt = cnt;
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "[赛季通行证] 已为 " + fCnt + " 名玩家解锁当期进阶通行证")
                                            .withStyle(ChatFormatting.GOLD), true);
                                    return fCnt;
                                })))
                .then(Commands.literal("addxp")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(ctx -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                            int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                            for (ServerPlayer p : targets) {
                                                BattlePassDataManager.addExperience(p, amount, false, "管理员指令");
                                            }
                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                    "[赛季通行证] 已向 " + targets.size() + " 名玩家发放 " + amount + " 通行证经验")
                                                    .withStyle(ChatFormatting.GREEN), true);
                                            return targets.size();
                                        }))))
                .then(Commands.literal("setlevel")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("level", IntegerArgumentType.integer(0))
                                        .executes(ctx -> {
                                            Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                            int lv = IntegerArgumentType.getInteger(ctx, "level");
                                            for (ServerPlayer p : targets) {
                                                BattlePassDataManager.setLevelByAdmin(p, lv);
                                            }
                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                    "[赛季通行证] 已将 " + targets.size() + " 名玩家的通行证等级设为 Lv." + lv)
                                                    .withStyle(ChatFormatting.GREEN), true);
                                            return targets.size();
                                        }))))
                .then(Commands.literal("generate")
                        .then(Commands.argument("seasonId", StringArgumentType.word())
                                .executes(ctx -> generate(ctx.getSource(), StringArgumentType.getString(ctx, "seasonId"), ""))
                                .then(Commands.argument("title", StringArgumentType.greedyString())
                                        .executes(ctx -> generate(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "seasonId"),
                                                StringArgumentType.getString(ctx, "title"))))))
                .then(Commands.literal("editor")
                        .executes(ctx -> {
                            ServerPlayer admin = ctx.getSource().getPlayerOrException();
                            BattlePassConfigManager.sendAdminData(
                                    admin, true, BattlePassConfigManager.getActiveSeason().seasonId, "", false);
                            return 1;
                        }))
                // 内部受保护核销指令：供列车邮箱 claimCommands 调用
                .then(Commands.literal("_claimmail")
                        .then(Commands.argument("target", EntityArgument.player())
                                .then(Commands.argument("bundleId", StringArgumentType.word())
                                        .executes(ctx -> {
                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                            String bundleId = StringArgumentType.getString(ctx, "bundleId");
                                            return BattlePassDataManager.claimMailBundle(target, bundleId) ? 1 : 0;
                                        })))));
    }

    private static int generate(CommandSourceStack source, String rawId, String title) {
        String id = BattlePassSeasonConfig.sanitizeSeasonId(rawId);
        BattlePassSeasonConfig cfg = BattlePassSeasonConfig.createStandard50Skeleton(
                id, title.isBlank() ? ("赛季 · " + id) : title, "标准 50 级赛季骨架");
        List<String> errs = BattlePassConfigManager.saveSeason(cfg, source.getServer());
        if (!errs.isEmpty()) {
            source.sendFailure(Component.literal("[赛季通行证] 生成失败：" + String.join("；", errs)));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(
                "[赛季通行证] 已生成 50 级标准赛季配置：config/sre_pass/seasons/" + id + ".json")
                .withStyle(ChatFormatting.GOLD), true);
        return 1;
    }
}
