package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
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
                .then(Commands.literal("chance")
                        .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0.0, 100.0))
                                .executes(ctx -> setChance(ctx.getSource(),
                                        DoubleArgumentType.getDouble(ctx, "percent")))))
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
        ServerPlayNetworking.send(player, new org.agmas.noellesroles.cs2.network.RedstonePoolSyncS2CPayload(
                org.agmas.noellesroles.cs2.crate.RedstoneCratePoolManager.getInstance().currentPool(), ""));
        ServerPlayNetworking.send(player, new MythicAdminSyncS2CPayload(
                true, mgr.dropChance(), mgr.allCrateQuotas(), mgr.allCrateUsedThisWeek(), mgr.currentWeekKey(), mgr.currentPool(), ""));
        return 1;
    }

    private static int setChance(CommandSourceStack source, double percent) {
        WeeklyMythicQuotaManager mgr = WeeklyMythicQuotaManager.getInstance();
        double ratio = Math.max(0.0, Math.min(1.0, percent / 100.0));
        mgr.updateConfig(ratio, mgr.allCrateQuotas(), false, mgr.currentPool());
        String fmt = String.format(java.util.Locale.ROOT, "%.2f%%", mgr.dropChance() * 100.0);
        source.sendSuccess(() -> Component.literal("§a[神话配额] 已将开箱当期红皮触发概率调整为 §e" + fmt + "§a 并立即生效"), true);
        return 1;
    }

    private static int showStatus(CommandSourceStack source) {
        WeeklyMythicQuotaManager mgr = WeeklyMythicQuotaManager.getInstance();
        int shopCount = org.agmas.noellesroles.cs2.crate.MythicShopManager.getInstance().entries().size();
        int redstoneCount = org.agmas.noellesroles.cs2.crate.RedstoneCratePoolManager.getInstance().currentPool().size();
        StringBuilder sb = new StringBuilder();
        sb.append("§6[神话配额] §f周期: §e").append(mgr.currentWeekKey())
                .append(" §f| 概率: §a").append(String.format(java.util.Locale.ROOT, "%.2f%%", mgr.dropChance() * 100.0))
                .append(" §f| 当期饰品池: §b").append(mgr.currentPool().size()).append(" 项")
                .append(" §f| 神话商店: §d").append(shopCount).append(" 项")
                .append(" §f| 红石箱池: §c").append(redstoneCount).append(" 项\n§7各箱本周剩余配额: ");
        boolean first = true;
        for (var def : org.agmas.noellesroles.cs2.crate.CrateRegistry.all()) {
            if (!first) sb.append(" §8| ");
            first = false;
            int rem = mgr.remainingThisWeek(def.id());
            int q = mgr.weeklyQuota(def.id());
            sb.append("§f").append(def.displayName()).append(" §e").append(rem).append("/").append(q);
        }
        final String msg = sb.toString();
        source.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static int reloadAll(CommandSourceStack source) {
        org.agmas.noellesroles.cs2.crate.RedstoneCratePoolManager.getInstance().reload();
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
        source.sendSuccess(() -> Component.literal("已重载箱子奖池、红石箱子池、商店、神话货架与当期神话配额配置")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }
}
