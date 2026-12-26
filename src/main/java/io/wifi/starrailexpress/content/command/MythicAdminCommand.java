package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.cs2.CS2BoxManager;
import org.agmas.noellesroles.cs2.ShopConfig;
import org.agmas.noellesroles.cs2.crate.WeeklyMythicQuotaManager;
import org.agmas.noellesroles.cs2.network.MythicAdminSyncS2CPayload;

/**
 * 管理员命令：{@code /sre:mythic}
 * <ul>
 *     <li>{@code /sre:mythic}：打开当期神话饰品与每周配额配置 GUI</li>
 *     <li>{@code /sre:mythic status}：在聊天栏查看当前周期配额与池大小</li>
 *     <li>{@code /sre:mythic reload}：重载箱子注册池、商店配置与神话配额配置</li>
 * </ul>
 */
public final class MythicAdminCommand {

    private MythicAdminCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:mythic")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> openGui(ctx.getSource()))
                .then(Commands.literal("gui")
                        .executes(ctx -> openGui(ctx.getSource())))
                .then(Commands.literal("status")
                        .executes(ctx -> showStatus(ctx.getSource())))
                .then(Commands.literal("reload")
                        .executes(ctx -> reloadAll(ctx.getSource()))));
    }

    private static int openGui(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("该指令需要由玩家执行以打开配置界面"));
            return 0;
        }
        WeeklyMythicQuotaManager mgr = WeeklyMythicQuotaManager.getInstance();
        ServerPlayNetworking.send(player, new org.agmas.noellesroles.cs2.network.MythicShopSyncS2CPayload(
                org.agmas.noellesroles.cs2.crate.MythicShopManager.getInstance().entries(), ""));
        ServerPlayNetworking.send(player, new MythicAdminSyncS2CPayload(
                true, mgr.weeklyQuota(), mgr.usedThisWeek(), mgr.currentWeekKey(), mgr.currentPool(), ""));
        return 1;
    }

    private static int showStatus(CommandSourceStack source) {
        WeeklyMythicQuotaManager mgr = WeeklyMythicQuotaManager.getInstance();
        int shopCount = org.agmas.noellesroles.cs2.crate.MythicShopManager.getInstance().entries().size();
        source.sendSuccess(() -> Component.literal(
                "§6[神话配额] §f周期: §e" + mgr.currentWeekKey()
                        + " §f| 本周已出: §c" + mgr.usedThisWeek() + "/" + mgr.weeklyQuota()
                        + " §f| 概率: §a" + String.format("%.1f%%", mgr.dropChance() * 100.0)
                        + " §f| 当期饰品池: §b" + mgr.currentPool().size() + " 项"
                        + " §f| 神话商店上架: §d" + shopCount + " 项"), false);
        return 1;
    }

    private static int reloadAll(CommandSourceStack source) {
        CS2BoxManager.getInstance().reload();
        WeeklyMythicQuotaManager.getInstance().reload();
        var shopMgr = org.agmas.noellesroles.cs2.crate.MythicShopManager.getInstance();
        shopMgr.reload();
        ShopConfig.getInstance().load(
                net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
                        .resolve("config").resolve("shopprice.json"));
        var latestShop = shopMgr.entries();
        if (source.getServer() != null) {
            for (ServerPlayer online : source.getServer().getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(online,
                        new org.agmas.noellesroles.cs2.network.MythicShopSyncS2CPayload(latestShop, ""));
            }
        }
        source.sendSuccess(() -> Component.literal("已重载箱子奖池、商店、神话货架与当期神话配额配置")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }
}
