package io.wifi.starrailexpress.battlepass.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.battlepass.BattlePassConfigManager;
import io.wifi.starrailexpress.battlepass.BattlePassDataManager;
import io.wifi.starrailexpress.battlepass.BattlePassGlobalConfig;
import io.wifi.starrailexpress.battlepass.BattlePassSeasonConfig;
import io.wifi.starrailexpress.battlepass.GildedVoucherManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * 赛季通行证网络协议注册与服务端接收器（严禁引用任何客户端类）。
 */
public final class BattlePassServerNetwork {
    private static final Gson GSON = new GsonBuilder().create();
    private static boolean typesRegistered = false;

    private BattlePassServerNetwork() {
    }

    public static void registerPayloadTypes() {
        if (typesRegistered) return;
        typesRegistered = true;
        PayloadTypeRegistry.playS2C().register(PassSeasonConfigS2CPayload.ID, PassSeasonConfigS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PassToastS2CPayload.ID, PassToastS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PassDossierRevealS2CPayload.ID, PassDossierRevealS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PassAdminDataS2CPayload.ID, PassAdminDataS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PassActionC2SPayload.ID, PassActionC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PassAdminActionC2SPayload.ID, PassAdminActionC2SPayload.CODEC);
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(PassActionC2SPayload.ID, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> handlePlayerAction(player, payload));
        });
        ServerPlayNetworking.registerGlobalReceiver(PassAdminActionC2SPayload.ID, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> handleAdminAction(player, ctx.server(), payload));
        });
    }

    private static void handlePlayerAction(ServerPlayer player, PassActionC2SPayload payload) {
        if (player == null || payload == null) return;
        switch (payload.action()) {
            case PassActionC2SPayload.ACT_REQUEST_SYNC -> BattlePassDataManager.sendSync(player);
            case PassActionC2SPayload.ACT_CLAIM_FREE -> BattlePassDataManager.claimTier(player, payload.intParam(), false);
            case PassActionC2SPayload.ACT_CLAIM_PREMIUM -> BattlePassDataManager.claimTier(player, payload.intParam(), true);
            case PassActionC2SPayload.ACT_CLAIM_OVERFLOW -> BattlePassDataManager.claimOverflow(player);
            case PassActionC2SPayload.ACT_CLAIM_ALL -> BattlePassDataManager.claimAll(player);
            case PassActionC2SPayload.ACT_BUY_PREMIUM -> BattlePassDataManager.buyPremiumWithVouchers(player);
            case PassActionC2SPayload.ACT_CLAIM_WEEKLY_MILESTONE -> BattlePassDataManager.claimWeeklyMilestone(player);
            case PassActionC2SPayload.ACT_BUY_EXCHANGE -> BattlePassDataManager.buyExchangeOffer(player, payload.strParam());
            case PassActionC2SPayload.ACT_SELECT_BRANCH -> BattlePassDataManager.selectSegmentBranch(player, payload.intParam(), payload.strParam());
            case PassActionC2SPayload.ACT_CLAIM_BRANCH -> BattlePassDataManager.claimSegmentBranch(player, payload.intParam());
            case PassActionC2SPayload.ACT_SIGN_PACT -> BattlePassDataManager.signMidnightPact(player, payload.strParam(), payload.intParam() != 0);
            case PassActionC2SPayload.ACT_OPEN_DOSSIER -> {
                String[] parts = payload.strParam().split(":");
                boolean prem = parts.length > 0 && "premium".equalsIgnoreCase(parts[0]);
                int picked = 0;
                if (parts.length > 1) {
                    try { picked = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) {}
                }
                BattlePassDataManager.openSealedDossier(player, payload.intParam(), prem, picked);
            }
            default -> {
            }
        }
    }

    private static void handleAdminAction(ServerPlayer admin, MinecraftServer server, PassAdminActionC2SPayload payload) {
        if (admin == null || payload == null) return;
        if (!admin.hasPermissions(2)) {
            BattlePassDataManager.sendToast(admin, "权限不足", "禁止操作", "仅 OP（权限等级 >= 2）可编辑子夜航迹", 0xFFD85A5A);
            return;
        }
        String activeId = BattlePassConfigManager.getActiveSeason().seasonId;
        switch (payload.action()) {
            case PassAdminActionC2SPayload.ACT_OPEN_EDITOR ->
                    BattlePassConfigManager.sendAdminData(admin, true, activeId, "", false);

            case PassAdminActionC2SPayload.ACT_SELECT_SEASON ->
                    BattlePassConfigManager.sendAdminData(admin, false, payload.arg1(), "已加载赛季：" + payload.arg1(), false);

            case PassAdminActionC2SPayload.ACT_SAVE_SEASON -> {
                try {
                    BattlePassSeasonConfig cfg = GSON.fromJson(payload.payloadJson(), BattlePassSeasonConfig.class);
                    List<String> errors = BattlePassConfigManager.saveSeason(cfg, server);
                    if (!errors.isEmpty()) {
                        String msg = "保存失败：" + String.join("；", errors.subList(0, Math.min(3, errors.size())));
                        BattlePassConfigManager.sendAdminData(admin, false,
                                cfg != null ? cfg.seasonId : activeId, msg, true);
                    } else {
                        BattlePassConfigManager.sendAdminData(admin, false, cfg.seasonId,
                                "已校验并保存赛季「" + cfg.title + "」至硬盘 JSON 并同步全服", false);
                    }
                } catch (Exception e) {
                    BattlePassConfigManager.sendAdminData(admin, false, activeId,
                            "JSON 解析失败：" + e.getMessage(), true);
                }
            }

            case PassAdminActionC2SPayload.ACT_SAVE_GLOBAL -> {
                try {
                    BattlePassGlobalConfig cfg = GSON.fromJson(payload.payloadJson(), BattlePassGlobalConfig.class);
                    boolean ok = BattlePassConfigManager.saveGlobal(cfg, server);
                    BattlePassConfigManager.sendAdminData(admin, false, payload.arg1().isBlank() ? activeId : payload.arg1(),
                            ok ? "全局规则与防刷门槛已保存并同步全服" : "写入 global.json 失败", !ok);
                } catch (Exception e) {
                    BattlePassConfigManager.sendAdminData(admin, false, activeId,
                            "全局配置解析失败：" + e.getMessage(), true);
                }
            }

            case PassAdminActionC2SPayload.ACT_CREATE_BLANK -> {
                String newId = BattlePassSeasonConfig.sanitizeSeasonId(payload.arg1());
                if (BattlePassConfigManager.getSeason(newId) != null) {
                    BattlePassConfigManager.sendAdminData(admin, false, newId, "赛季 ID 已存在：" + newId, true);
                    return;
                }
                BattlePassSeasonConfig blank = new BattlePassSeasonConfig();
                blank.seasonId = newId;
                blank.title = payload.arg2().isBlank() ? ("新赛季 · " + newId) : payload.arg2().trim();
                blank.subtitle = "自定义赛季";
                blank.normalized();
                List<String> errs = BattlePassConfigManager.saveSeason(blank, server);
                BattlePassConfigManager.sendAdminData(admin, false, newId,
                        errs.isEmpty() ? ("已创建空白赛季：" + newId) : ("创建失败：" + errs.get(0)), !errs.isEmpty());
            }

            case PassAdminActionC2SPayload.ACT_GENERATE_50 -> {
                String newId = BattlePassSeasonConfig.sanitizeSeasonId(payload.arg1());
                String title = payload.arg2().isBlank() ? ("赛季 · " + newId) : payload.arg2().trim();
                BattlePassSeasonConfig skel = BattlePassSeasonConfig.createStandard50Skeleton(newId, title, "标准 50 级赛季骨架");
                List<String> errs = BattlePassConfigManager.saveSeason(skel, server);
                BattlePassConfigManager.sendAdminData(admin, false, newId,
                        errs.isEmpty() ? ("已一键生成 50 级标准骨架：" + newId) : ("生成失败：" + errs.get(0)), !errs.isEmpty());
            }

            case PassAdminActionC2SPayload.ACT_CLONE_SEASON -> {
                String sourceId = payload.arg1();
                String targetId = BattlePassSeasonConfig.sanitizeSeasonId(payload.arg2());
                BattlePassSeasonConfig src = BattlePassConfigManager.getSeason(sourceId);
                if (src == null) {
                    BattlePassConfigManager.sendAdminData(admin, false, activeId, "源赛季不存在：" + sourceId, true);
                    return;
                }
                if (BattlePassConfigManager.getSeason(targetId) != null) {
                    BattlePassConfigManager.sendAdminData(admin, false, targetId, "目标赛季 ID 已存在：" + targetId, true);
                    return;
                }
                BattlePassSeasonConfig cloned = GSON.fromJson(GSON.toJson(src), BattlePassSeasonConfig.class);
                cloned.seasonId = targetId;
                cloned.title = src.title + "（复制）";
                cloned.normalized();
                List<String> errs = BattlePassConfigManager.saveSeason(cloned, server);
                BattlePassConfigManager.sendAdminData(admin, false, targetId,
                        errs.isEmpty() ? ("已复制赛季 " + sourceId + " -> " + targetId) : ("复制失败：" + errs.get(0)), !errs.isEmpty());
            }

            case PassAdminActionC2SPayload.ACT_SWITCH_ACTIVE -> {
                String targetId = payload.arg1();
                boolean ok = BattlePassConfigManager.switchActiveSeason(targetId, server);
                BattlePassConfigManager.sendAdminData(admin, false, ok ? targetId : activeId,
                        ok ? ("已切换当前赛季为 " + targetId + "，在线玩家旧季未领奖励已自动发往邮箱")
                                : ("切换失败，找不到赛季：" + targetId), !ok);
            }

            case PassAdminActionC2SPayload.ACT_RELOAD_DISK -> {
                BattlePassConfigManager.reloadAndBroadcast(server);
                String nowActive = BattlePassConfigManager.getActiveSeason().seasonId;
                BattlePassConfigManager.sendAdminData(admin, false, nowActive,
                        "已从硬盘热重载全部赛季配置并广播至全服", false);
            }

            case PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_GIVE,
                 PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_TAKE,
                 PassAdminActionC2SPayload.ACT_PLAYER_ADD_XP,
                 PassAdminActionC2SPayload.ACT_PLAYER_UNLOCK_PREMIUM,
                 PassAdminActionC2SPayload.ACT_PLAYER_RESET_PACT ->
                    handlePlayerOps(admin, server, payload, activeId);

            default -> {
            }
        }
    }

    private static void handlePlayerOps(ServerPlayer admin, MinecraftServer server,
                                        PassAdminActionC2SPayload payload, String activeId) {
        if (server == null) return;
        ServerPlayer target = server.getPlayerList().getPlayerByName(payload.arg1().trim());
        if (target == null) {
            BattlePassConfigManager.sendAdminData(admin, false, activeId,
                    "找不到在线玩家：" + payload.arg1(), true);
            return;
        }
        int num = 0;
        if (!payload.arg2().isBlank()) {
            try {
                num = Integer.parseInt(payload.arg2().trim());
            } catch (NumberFormatException e) {
                BattlePassConfigManager.sendAdminData(admin, false, activeId, "数量格式必须是整数", true);
                return;
            }
        }
        String msg;
        boolean err = false;
        switch (payload.action()) {
            case PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_GIVE -> {
                if (num <= 0) { msg = "发放数量必须大于 0"; err = true; }
                else {
                    GildedVoucherManager.add(target, num, "admin_editor:" + admin.getGameProfile().getName());
                    msg = "已向 " + target.getGameProfile().getName() + " 发放 " + num + " 曜金券（余额 "
                            + GildedVoucherManager.getBalance(target) + "）";
                }
            }
            case PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_TAKE -> {
                if (num <= 0) { msg = "扣除数量必须大于 0"; err = true; }
                else {
                    int actual = GildedVoucherManager.take(target, num, "admin_editor:" + admin.getGameProfile().getName());
                    msg = "已扣除 " + target.getGameProfile().getName() + " 的 " + actual + " 曜金券（余额 "
                            + GildedVoucherManager.getBalance(target) + "）";
                }
            }
            case PassAdminActionC2SPayload.ACT_PLAYER_ADD_XP -> {
                if (num <= 0) { msg = "经验必须大于 0"; err = true; }
                else {
                    BattlePassDataManager.addExperience(target, num, false, "管理员发放");
                    msg = "已向 " + target.getGameProfile().getName() + " 发放 " + num + " 航迹经验";
                }
            }
            case PassAdminActionC2SPayload.ACT_PLAYER_UNLOCK_PREMIUM -> {
                boolean unlocked = BattlePassDataManager.grantPremiumByAdmin(
                        target, "admin_editor:" + admin.getGameProfile().getName());
                msg = unlocked
                        ? ("已为 " + target.getGameProfile().getName() + " 解锁本赛季鎏金航迹")
                        : (target.getGameProfile().getName() + " 已经解锁过本赛季鎏金航迹");
                err = !unlocked;
            }
            case PassAdminActionC2SPayload.ACT_PLAYER_RESET_PACT -> {
                BattlePassDataManager.resetDailyPactByAdmin(target);
                msg = "已重置 " + target.getGameProfile().getName() + " 的今日午夜火漆密约次数";
            }
            default -> { msg = "未知操作"; err = true; }
        }
        BattlePassConfigManager.sendAdminData(admin, false, activeId, msg, err);
    }
}
