package io.wifi.starrailexpress.battlepass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.battlepass.network.PassToastS2CPayload;
import io.wifi.starrailexpress.content.mail.Mail;
import io.wifi.starrailexpress.content.mail.MailboxComponent;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 赛季通行证玩家进度服务端权威管理器。
 * <ul>
 *     <li>支持 MySQL 跨服同步（{@code data_key="battle_pass"}）与本地 JSON 原子回退；</li>
 *     <li>负责双轨领奖、一键全领、满级循环包、曜金券购进阶、赛季兑换阁购买；</li>
 *     <li>负责每日/每周/赛季任务刷新与进度推进、周常活跃里程碑；</li>
 *     <li>负责赛季切换时的「在线即时补发 + 离线登录懒结算补发」，通过现有列车邮箱投递。</li>
 * </ul>
 */
public final class BattlePassDataManager {
    public static final String PART = "battle_pass";
    private static final Gson GSON = new GsonBuilder().create();
    private static final long FLUSH_INTERVAL_MS = 5_000L;
    private static final long FLUSH_TIMEOUT_MS = 4_000L;
    private static final Path LOCAL_DIR = Paths.get("config", "sre_pass", "players");
    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private BattlePassDataManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onDisconnect(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(BattlePassDataManager::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(BattlePassDataManager::flushAllBlocking);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ENTRIES.clear());
    }

    public static BattlePassPlayerState get(ServerPlayer player) {
        return getEntry(player.getUUID()).state;
    }

    public static void sendSync(ServerPlayer player) {
        if (player == null) return;
        BattlePassConfigManager.sendActiveConfig(player);
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        send(player, entry);
    }

    /** 管理员手动切换或定时自动切期后，对当前全部在线玩家立即结算旧赛季并切到新赛季。 */
    public static void onActiveSeasonSwitched(MinecraftServer server) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Entry entry = ENTRIES.get(player.getUUID());
            if (entry != null && entry.loaded) {
                ensureSeasonAndTasksUpToDate(player, entry);
            }
        }
    }

    // ====================== 经验、等级与任务推进 ======================

    /**
     * 给予玩家本赛季通行证经验。
     *
     * @param countsTowardDailyMatchCap 是否计入「每日纯对局经验软上限」（任务奖励传 false，对局产出传 true）
     * @return 实际入账的经验值
     */
    public static int addExperience(ServerPlayer player, int amount, boolean countsTowardDailyMatchCap, String reason) {
        if (player == null || amount <= 0) return 0;
        BattlePassGlobalConfig global = BattlePassConfigManager.getGlobal();
        if (!global.enabled) return 0;

        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        int effective = amount;
        if (countsTowardDailyMatchCap && global.dailyMatchXpCap > 0) {
            int remaining = Math.max(0, global.dailyMatchXpCap - entry.state.dailyMatchXpEarned);
            effective = Math.min(effective, remaining);
            if (effective <= 0) {
                return 0;
            }
            entry.state.dailyMatchXpEarned += effective;
        }

        int lvBefore = season.levelForTotalXp(entry.state.totalSeasonXp);
        int ovBefore = season.overflowEarnedForTotalXp(entry.state.totalSeasonXp);

        entry.state.totalSeasonXp = safeAdd(entry.state.totalSeasonXp, effective);
        int lvAfter = season.levelForTotalXp(entry.state.totalSeasonXp);
        int ovAfter = season.overflowEarnedForTotalXp(entry.state.totalSeasonXp);

        markDirty(player, entry);

        if (lvAfter > lvBefore) {
            sendToast(player, "通行证升级", "Lv." + lvAfter + " · " + season.title,
                    "获得 +" + effective + " XP（" + reason + "），前往通行证领奖", season.accentColorArgb());
            player.sendSystemMessage(Component.literal(
                    "[赛季通行证] 恭喜升至 Lv." + lvAfter + "！打开大厅「赛季通行证」领取奖励。")
                    .withStyle(ChatFormatting.GOLD));
        } else if (ovAfter > ovBefore) {
            sendToast(player, "满级循环达成", "循环里程 +" + (ovAfter - ovBefore),
                    "可在通行证轨程末端领取循环补给包", 0xFFF4C95D);
        }
        return effective;
    }

    /** 管理员设定玩家当前通行证等级（0..maxLevel）。 */
    public static void setLevelByAdmin(ServerPlayer player, int targetLevel) {
        if (player == null) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();
        int clamped = Math.max(0, Math.min(season.maxLevel, targetLevel));
        entry.state.totalSeasonXp = clamped * Math.max(100, season.xpPerLevel);
        markDirty(player, entry);
        sendToast(player, "通行证等级调整", "当前 Lv." + clamped, "由管理员设定", season.accentColorArgb());
    }

    /** 有效对局 MVP 额外发放曜金券（受每周 MVP 上限约束），返回实际发放枚数。 */
    public static int grantMvpVouchers(ServerPlayer player) {
        if (player == null) return 0;
        BattlePassGlobalConfig global = BattlePassConfigManager.getGlobal();
        if (!global.enabled || global.mvpVoucherPerMatch <= 0) return 0;

        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);

        int grant = global.mvpVoucherPerMatch;
        if (global.weeklyMvpVoucherCap > 0) {
            int rem = Math.max(0, global.weeklyMvpVoucherCap - entry.state.weeklyMvpVouchersEarned);
            grant = Math.min(grant, rem);
        }
        if (grant <= 0) return 0;

        entry.state.weeklyMvpVouchersEarned += grant;
        GildedVoucherManager.add(player, grant, "battle_pass:mvp");
        markDirty(player, entry);
        sendToast(player, "本局 MVP 嘉奖", "曜金券 +" + grant,
                "本周 MVP 曜金券：" + entry.state.weeklyMvpVouchersEarned
                        + (global.weeklyMvpVoucherCap > 0 ? "/" + global.weeklyMvpVoucherCap : ""),
                0xFFF4C95D);
        return grant;
    }

    /** 推进指定目标类型的日/周/赛季任务，完成时自动结算任务经验、曜金券与金币。 */
    public static void recordQuestProgress(ServerPlayer player, String objectiveType, String objectiveKey, int delta) {
        if (player == null || objectiveType == null || delta <= 0) return;
        if (!BattlePassConfigManager.getGlobal().enabled) return;

        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);

        boolean changed = false;
        changed |= advanceQuestList(player, entry.state.dailyQuests, objectiveType, objectiveKey, delta, "每日任务");
        changed |= advanceQuestList(player, entry.state.weeklyQuests, objectiveType, objectiveKey, delta, "每周任务");
        changed |= advanceQuestList(player, entry.state.seasonQuests, objectiveType, objectiveKey, delta, "赛季挑战");

        if (changed) {
            markDirty(player, entry);
        }
    }

    private static boolean advanceQuestList(ServerPlayer player,
                                            List<BattlePassPlayerState.QuestProgress> list,
                                            String objectiveType, String objectiveKey,
                                            int delta, String categoryLabel) {
        boolean changed = false;
        for (BattlePassPlayerState.QuestProgress q : list) {
            if (q == null || q.completed) continue;
            if (!objectiveType.equalsIgnoreCase(q.objectiveType)) continue;
            if (!matchesKey(q.objectiveKey, objectiveKey)) continue;

            q.progress = Math.min(q.target, q.progress + delta);
            changed = true;
            if (q.progress >= q.target) {
                q.completed = true;
                List<String> rewardParts = new ArrayList<>();
                if (q.rewardXp > 0) {
                    addExperience(player, q.rewardXp, false, categoryLabel + "：" + q.title);
                    rewardParts.add("+" + q.rewardXp + " XP");
                }
                if (q.rewardVouchers > 0) {
                    GildedVoucherManager.add(player, q.rewardVouchers, "battle_pass:quest:" + q.id);
                    rewardParts.add("+" + q.rewardVouchers + " 曜金券");
                }
                if (q.rewardCoins > 0) {
                    PlayerEconomyManager.addCoinNum(player, q.rewardCoins);
                    rewardParts.add("+" + q.rewardCoins + " 金币");
                }
                sendToast(player, categoryLabel + "完成", q.title,
                        String.join("  ", rewardParts), 0xFF6CD6A4);
            }
        }
        return changed;
    }

    private static boolean matchesKey(String requiredKey, String actualKey) {
        if (requiredKey == null || requiredKey.isBlank()) return true;
        if (actualKey == null || actualKey.isBlank()) return false;
        for (String part : requiredKey.split("[,|;]")) {
            if (actualKey.equalsIgnoreCase(part.trim())) return true;
        }
        return false;
    }

    // ====================== 领奖、进阶解锁与兑换阁 ======================

    public static void claimTier(ServerPlayer player, int level, boolean premium) {
        if (player == null || !BattlePassConfigManager.getGlobal().enabled) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        int curLv = season.levelForTotalXp(entry.state.totalSeasonXp);
        if (level < 1 || level > curLv) {
            notifyError(player, "尚未达到 Lv." + level + "，无法领取");
            return;
        }
        if (premium && !entry.state.premiumUnlocked) {
            notifyError(player, "尚未解锁本赛季进阶通行证");
            return;
        }
        BattlePassSeasonConfig.TierConfig tier = season.getTier(level);
        if (tier == null) return;
        List<PassReward> rewards = premium ? tier.premium : tier.free;
        if (rewards.isEmpty()) {
            notifyError(player, "该等级此轨道暂无奖励");
            return;
        }
        var claimedSet = premium ? entry.state.claimedPremiumLevels : entry.state.claimedFreeLevels;
        if (claimedSet.contains(level)) {
            notifyError(player, "该奖励已领取");
            return;
        }
        PassRewardGrantService.CheckResult check = PassRewardGrantService.canGrantAll(player, rewards);
        if (!check.ok()) {
            notifyError(player, check.reason());
            return;
        }
        claimedSet.add(level);
        List<String> granted = PassRewardGrantService.grantAll(
                player, rewards, "battle_pass:" + season.seasonId + ":lv" + level + (premium ? ":prem" : ":free"));
        markDirty(player, entry);
        sendToast(player, (premium ? "进阶轨 Lv." : "免费轨 Lv.") + level,
                "领取成功", String.join(" / ", granted), premium ? 0xFFF4C95D : 0xFFD4AF37);
    }

    public static void claimOverflow(ServerPlayer player) {
        if (player == null || !BattlePassConfigManager.getGlobal().enabled) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        int earned = season.overflowEarnedForTotalXp(entry.state.totalSeasonXp);
        if (entry.state.overflowClaimedCount >= earned) {
            notifyError(player, "暂无可领取的满级循环里程");
            return;
        }
        int nextRound = entry.state.overflowClaimedCount + 1;
        List<PassReward> rewards = season.rewardsForOverflowRound(nextRound);
        PassRewardGrantService.CheckResult check = PassRewardGrantService.canGrantAll(player, rewards);
        if (!check.ok()) {
            notifyError(player, check.reason());
            return;
        }
        entry.state.overflowClaimedCount = nextRound;
        List<String> granted = PassRewardGrantService.grantAll(
                player, rewards, "battle_pass:" + season.seasonId + ":overflow" + nextRound);
        markDirty(player, entry);
        sendToast(player, "满级循环第 " + nextRound + " 轮", "领取成功", String.join(" / ", granted), 0xFFF4C95D);
    }

    public static void claimWeeklyMilestone(ServerPlayer player) {
        if (player == null || !BattlePassConfigManager.getGlobal().enabled) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        if (entry.state.weeklyMilestoneClaimed) {
            notifyError(player, "本周活跃里程碑已领取");
            return;
        }
        if (!entry.state.canClaimWeeklyMilestone(season)) {
            notifyError(player, "还需完成更多周常任务（" + entry.state.countCompletedWeeklyQuests()
                    + "/" + season.weeklyMilestone.requiredWeeklyCount + "）");
            return;
        }
        PassRewardGrantService.CheckResult check = PassRewardGrantService.canGrantAll(player, season.weeklyMilestone.rewards);
        if (!check.ok()) {
            notifyError(player, check.reason());
            return;
        }
        entry.state.weeklyMilestoneClaimed = true;
        List<String> granted = new ArrayList<>();
        if (season.weeklyMilestone.bonusXp > 0) {
            addExperience(player, season.weeklyMilestone.bonusXp, false, "周常活跃里程碑");
            granted.add("+" + season.weeklyMilestone.bonusXp + " XP");
        }
        granted.addAll(PassRewardGrantService.grantAll(
                player, season.weeklyMilestone.rewards, "battle_pass:" + season.seasonId + ":weekly_milestone"));
        markDirty(player, entry);
        sendToast(player, "周常活跃里程碑", "领取成功", String.join(" / ", granted), 0xFFF4C95D);
    }

    /** 一键领取所有当前可领的免费轨、已解锁进阶轨、满级循环包与周常活跃里程碑；遇到职业卡爆仓自动跳过并保留未领态。 */
    public static void claimAll(ServerPlayer player) {
        if (player == null || !BattlePassConfigManager.getGlobal().enabled) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        int curLv = season.levelForTotalXp(entry.state.totalSeasonXp);
        int claimedSlots = 0;
        int skippedForCap = 0;
        List<String> summary = new ArrayList<>();

        for (int lv = 1; lv <= curLv; lv++) {
            BattlePassSeasonConfig.TierConfig tier = season.getTier(lv);
            if (tier == null) continue;
            if (!tier.free.isEmpty() && !entry.state.claimedFreeLevels.contains(lv)) {
                if (PassRewardGrantService.canGrantAll(player, tier.free).ok()) {
                    entry.state.claimedFreeLevels.add(lv);
                    summary.addAll(PassRewardGrantService.grantAll(
                            player, tier.free, "battle_pass:" + season.seasonId + ":lv" + lv + ":free"));
                    claimedSlots++;
                } else {
                    skippedForCap++;
                }
            }
            if (entry.state.premiumUnlocked && !tier.premium.isEmpty() && !entry.state.claimedPremiumLevels.contains(lv)) {
                if (PassRewardGrantService.canGrantAll(player, tier.premium).ok()) {
                    entry.state.claimedPremiumLevels.add(lv);
                    summary.addAll(PassRewardGrantService.grantAll(
                            player, tier.premium, "battle_pass:" + season.seasonId + ":lv" + lv + ":prem"));
                    claimedSlots++;
                } else {
                    skippedForCap++;
                }
            }
        }

        int ovEarned = season.overflowEarnedForTotalXp(entry.state.totalSeasonXp);
        while (entry.state.overflowClaimedCount < ovEarned) {
            int nextRound = entry.state.overflowClaimedCount + 1;
            List<PassReward> r = season.rewardsForOverflowRound(nextRound);
            if (!PassRewardGrantService.canGrantAll(player, r).ok()) {
                skippedForCap++;
                break;
            }
            entry.state.overflowClaimedCount = nextRound;
            summary.addAll(PassRewardGrantService.grantAll(
                    player, r, "battle_pass:" + season.seasonId + ":overflow" + nextRound));
            claimedSlots++;
        }

        if (entry.state.canClaimWeeklyMilestone(season)) {
            if (PassRewardGrantService.canGrantAll(player, season.weeklyMilestone.rewards).ok()) {
                entry.state.weeklyMilestoneClaimed = true;
                if (season.weeklyMilestone.bonusXp > 0) {
                    addExperience(player, season.weeklyMilestone.bonusXp, false, "周常活跃里程碑");
                }
                summary.addAll(PassRewardGrantService.grantAll(
                        player, season.weeklyMilestone.rewards, "battle_pass:" + season.seasonId + ":weekly_milestone"));
                claimedSlots++;
            } else {
                skippedForCap++;
            }
        }

        if (claimedSlots == 0) {
            if (skippedForCap > 0) {
                notifyError(player, "有 " + skippedForCap + " 项奖励因职业卡已达仓库上限暂无法领取，请先消耗部分职业卡");
            } else {
                notifyError(player, "当前没有可领取的奖励");
            }
            return;
        }

        markDirty(player, entry);
        String detail = "共领取 " + claimedSlots + " 项奖励"
                + (skippedForCap > 0 ? "（另有 " + skippedForCap + " 项因职业卡满仓已保留）" : "");
        sendToast(player, "一键领取完成", season.title, detail, 0xFFF4C95D);
        player.sendSystemMessage(Component.literal("[赛季通行证] " + detail + "："
                + String.join("、", summary.size() > 8 ? summary.subList(0, 8) : summary)
                + (summary.size() > 8 ? " 等共 " + summary.size() + " 条" : ""))
                .withStyle(ChatFormatting.GOLD));
    }

    public static void buyPremiumWithVouchers(ServerPlayer player) {
        if (player == null || !BattlePassConfigManager.getGlobal().enabled) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        if (entry.state.premiumUnlocked) {
            notifyError(player, "你已解锁本赛季进阶通行证");
            return;
        }
        int price = Math.max(0, season.premiumPriceVouchers);
        if (price > 0 && !GildedVoucherManager.spend(player, price, "battle_pass:buy_premium:" + season.seasonId)) {
            notifyError(player, "曜金券不足！需要 " + price + " 枚，当前余额 " + GildedVoucherManager.getBalance(player) + " 枚");
            return;
        }
        entry.state.premiumUnlocked = true;
        markDirty(player, entry);
        sendToast(player, "进阶通行证已解锁", season.title,
                "已开通头等沙龙进阶轨，可补领当前等级前全部进阶奖励", 0xFFF4C95D);
        player.sendSystemMessage(Component.literal("[赛季通行证] 成功解锁「" + season.title + "」进阶通行证！")
                .withStyle(ChatFormatting.GOLD));
    }

    public static boolean grantPremiumByAdmin(ServerPlayer player, String source) {
        if (player == null) return false;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();
        if (entry.state.premiumUnlocked) {
            return false;
        }
        entry.state.premiumUnlocked = true;
        markDirty(player, entry);
        sendToast(player, "进阶通行证已授权", season.title, "已为你开通本赛季进阶轨", 0xFFF4C95D);
        player.sendSystemMessage(Component.literal("[赛季通行证] 你已获授权解锁「" + season.title + "」进阶通行证！")
                .withStyle(ChatFormatting.GOLD));
        SRE.LOGGER.info("[BattlePass] Admin unlocked premium for {} (source={})",
                player.getGameProfile().getName(), source);
        return true;
    }

    public static void buyExchangeOffer(ServerPlayer player, String offerId) {
        if (player == null || !BattlePassConfigManager.getGlobal().enabled) return;
        Entry entry = getEntry(player.getUUID());
        ensureSeasonAndTasksUpToDate(player, entry);
        BattlePassSeasonConfig season = BattlePassConfigManager.getActiveSeason();

        BattlePassSeasonConfig.ExchangeOffer offer = season.getOffer(offerId);
        if (offer == null) {
            notifyError(player, "兑换商品不存在或已下架");
            return;
        }
        int curLv = season.levelForTotalXp(entry.state.totalSeasonXp);
        if (curLv < offer.requireLevel) {
            notifyError(player, "需达到通行证 Lv." + offer.requireLevel + " 才可兑换");
            return;
        }
        if (offer.requirePremium && !entry.state.premiumUnlocked) {
            notifyError(player, "需先解锁本赛季进阶通行证才可兑换");
            return;
        }
        int bought = entry.state.shopPurchased.getOrDefault(offer.id, 0);
        if (offer.limitPerPlayer > 0 && bought >= offer.limitPerPlayer) {
            notifyError(player, "该商品已达本赛季限购上限（" + offer.limitPerPlayer + " 次）");
            return;
        }
        PassRewardGrantService.CheckResult check = PassRewardGrantService.canGrantAll(player, offer.rewards);
        if (!check.ok()) {
            notifyError(player, check.reason());
            return;
        }
        if (!GildedVoucherManager.spend(player, offer.costVouchers, "battle_pass:exchange:" + offer.id)) {
            notifyError(player, "曜金券不足！需要 " + offer.costVouchers + " 枚，当前余额 "
                    + GildedVoucherManager.getBalance(player) + " 枚");
            return;
        }
        entry.state.shopPurchased.put(offer.id, bought + 1);
        List<String> granted = PassRewardGrantService.grantAll(
                player, offer.rewards, "battle_pass:" + season.seasonId + ":exchange:" + offer.id);
        markDirty(player, entry);
        sendToast(player, "赛季兑换阁", offer.name,
                "花费 " + offer.costVouchers + " 曜金券，获得：" + String.join(" / ", granted), 0xFFF4C95D);
    }

    /** 列车邮箱领取回调：核销玩家存档里的赛季末未领补发包（天然幂等、支持 13 类全品类奖励）。 */
    public static boolean claimMailBundle(ServerPlayer player, String bundleId) {
        if (player == null || bundleId == null || bundleId.isBlank()) return false;
        Entry entry = getEntry(player.getUUID());
        BattlePassPlayerState.PendingMailBundle bundle = entry.state.pendingMailBundles.get(bundleId);
        if (bundle == null || bundle.rewards.isEmpty()) {
            player.sendSystemMessage(Component.literal("[赛季通行证] 该补发奖励包已领取或不存在。")
                    .withStyle(ChatFormatting.YELLOW));
            return false;
        }
        List<PassReward> remaining = new ArrayList<>();
        List<String> granted = new ArrayList<>();
        for (PassReward r : bundle.rewards) {
            List<PassReward> single = List.of(r);
            if (PassRewardGrantService.canGrantAll(player, single).ok()) {
                granted.addAll(PassRewardGrantService.grantAll(
                        player, single, "battle_pass:mail_settle:" + bundle.seasonId));
            } else {
                remaining.add(r);
            }
        }
        if (remaining.isEmpty()) {
            entry.state.pendingMailBundles.remove(bundleId);
            markDirty(player, entry);
            player.sendSystemMessage(Component.literal(
                    "[赛季通行证] 已领取「" + bundle.seasonTitle + "」赛季末补发奖励共 " + granted.size() + " 项！")
                    .withStyle(ChatFormatting.GOLD));
            return true;
        }
        // 若有职业卡因满仓暂时放不下，保留剩余项并自动再寄一封提示邮件防止玩家丢失
        bundle.rewards = remaining;
        markDirty(player, entry);
        String newBundleId = bundleId;
        StringBuilder body = new StringBuilder();
        body.append("上期赛季「").append(bundle.seasonTitle).append("」仍有 ").append(remaining.size())
                .append(" 项职业卡奖励因仓库已满暂未发放，请消耗部分职业卡后再次领取：\n");
        for (PassReward r : remaining) {
            body.append("- ").append(r.label()).append("\n");
        }
        Mail retryMail = new Mail(
                UUID.randomUUID(),
                "赛季通行证结算处",
                "【补发提醒】" + bundle.seasonTitle + " 剩余职业卡奖励",
                body.toString(),
                List.of(),
                List.of("sre:passadmin _claimmail {player} " + newBundleId),
                System.currentTimeMillis(),
                0L);
        MailboxComponent.KEY.get(player).sendMail(retryMail);
        player.sendSystemMessage(Component.literal(
                "[赛季通行证] 已发放 " + granted.size() + " 项补发奖励；另有 " + remaining.size()
                        + " 项因职业卡满仓已重新投递至列车邮箱，腾出空间后即可继续领取。")
                .withStyle(ChatFormatting.YELLOW));
        return true;
    }

    // ====================== 赛季切期补发 & 任务自动刷新 ======================

    private static void ensureSeasonAndTasksUpToDate(ServerPlayer player, Entry entry) {
        BattlePassSeasonConfig active = BattlePassConfigManager.getActiveSeason();
        if (active == null) return;
        BattlePassGlobalConfig global = BattlePassConfigManager.getGlobal();

        boolean changed = false;
        // 1. 检查赛季切换（首次进入新赛季 / 跨季切换）
        if (entry.state.seasonId == null || entry.state.seasonId.isBlank()) {
            entry.state.seasonId = active.seasonId;
            changed = true;
        } else if (!active.seasonId.equals(entry.state.seasonId)) {
            settleOldSeasonToMailbox(player, entry.state);
            entry.state.resetForSeason(active.seasonId);
            changed = true;
        }

        // 2. 每日刷新（本地时区 yyyy-MM-dd）
        String today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        if (!today.equals(entry.state.dailyDate) || entry.state.dailyQuests.isEmpty()) {
            entry.state.dailyDate = today;
            entry.state.dailyMatchXpEarned = 0;
            entry.state.dailyQuests = pickQuests(
                    active.dailyQuestPool,
                    global.dailyQuestCount,
                    today.hashCode() ^ player.getUUID().getMostSignificantBits() ^ active.seasonId.hashCode());
            changed = true;
        }

        // 3. 每周刷新（本地时区 ISO 周 yyyy-Www）
        String weekKey = currentWeekKey();
        if (!weekKey.equals(entry.state.weeklyKey) || entry.state.weeklyQuests.isEmpty()) {
            entry.state.weeklyKey = weekKey;
            entry.state.weeklyMilestoneClaimed = false;
            entry.state.weeklyMvpVouchersEarned = 0;
            entry.state.weeklyQuests = pickQuests(
                    active.weeklyQuestPool,
                    global.weeklyQuestCount,
                    weekKey.hashCode() ^ player.getUUID().getLeastSignificantBits() ^ active.seasonId.hashCode());
            changed = true;
        }

        // 4. 赛季挑战同步（新增的赛季挑战自动补齐，已有进度保留）
        if (syncSeasonQuests(entry.state, active)) {
            changed = true;
        }

        if (changed) {
            markDirty(player, entry);
        }
    }

    /** 汇总旧赛季所有已解锁但未领取的奖励，通过现有列车邮箱打包补发。 */
    private static void settleOldSeasonToMailbox(ServerPlayer player, BattlePassPlayerState state) {
        String oldId = state.seasonId;
        BattlePassSeasonConfig oldCfg = BattlePassConfigManager.getSeason(oldId);
        if (oldCfg == null) {
            SRE.LOGGER.info("[BattlePass] Old season config '{}' not found for {}, skipping mail settle",
                    oldId, player.getGameProfile().getName());
            return;
        }

        List<PassReward> unclaimed = new ArrayList<>();
        int curLv = oldCfg.levelForTotalXp(state.totalSeasonXp);
        for (int lv = 1; lv <= curLv; lv++) {
            BattlePassSeasonConfig.TierConfig tier = oldCfg.getTier(lv);
            if (tier == null) continue;
            if (!tier.free.isEmpty() && !state.claimedFreeLevels.contains(lv)) {
                tier.free.forEach(r -> unclaimed.add(r.copy()));
            }
            if (state.premiumUnlocked && !tier.premium.isEmpty() && !state.claimedPremiumLevels.contains(lv)) {
                tier.premium.forEach(r -> unclaimed.add(r.copy()));
            }
        }
        int ovEarned = oldCfg.overflowEarnedForTotalXp(state.totalSeasonXp);
        for (int round = state.overflowClaimedCount + 1; round <= ovEarned; round++) {
            unclaimed.addAll(oldCfg.rewardsForOverflowRound(round));
        }
        if (state.canClaimWeeklyMilestone(oldCfg)) {
            oldCfg.weeklyMilestone.rewards.forEach(r -> unclaimed.add(r.copy()));
        }

        if (unclaimed.isEmpty()) {
            return;
        }

        String bundleId = oldId + "_" + UUID.randomUUID().toString().substring(0, 8);
        BattlePassPlayerState.PendingMailBundle bundle = new BattlePassPlayerState.PendingMailBundle();
        bundle.bundleId = bundleId;
        bundle.seasonId = oldId;
        bundle.seasonTitle = oldCfg.title;
        bundle.createdAt = System.currentTimeMillis();
        bundle.rewards = unclaimed;
        state.pendingMailBundles.put(bundleId, bundle);

        StringBuilder body = new StringBuilder();
        body.append("赛季「").append(oldCfg.title).append("」已圆满落幕（你的最终等级：Lv.").append(curLv).append("）。\n");
        body.append("系统已自动为你打包以下 ").append(unclaimed.size()).append(" 项已解锁但未领取的奖励，点击下方领取即可直接入账：\n\n");
        Map<String, Integer> mergedLabels = new LinkedHashMap<>();
        for (PassReward r : unclaimed) {
            mergedLabels.merge(r.label(), 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : mergedLabels.entrySet()) {
            body.append("- ").append(e.getKey());
            if (e.getValue() > 1) body.append("（共 ").append(e.getValue()).append(" 份）");
            body.append("\n");
        }

        Mail mail = new Mail(
                UUID.randomUUID(),
                "赛季通行证结算处",
                "【赛季补发】" + oldCfg.title + " 未领取奖励",
                body.toString(),
                List.of(),
                List.of("sre:passadmin _claimmail {player} " + bundleId),
                System.currentTimeMillis(),
                0L);
        MailboxComponent.KEY.get(player).sendMail(mail);
        player.sendSystemMessage(Component.literal(
                "[赛季通行证] 上期赛季「" + oldCfg.title + "」已结束，您有 " + unclaimed.size()
                        + " 项未领取的奖励已自动发送至列车邮箱，请前往查收！")
                .withStyle(ChatFormatting.GOLD));
    }

    private static List<BattlePassPlayerState.QuestProgress> pickQuests(
            List<BattlePassSeasonConfig.QuestTemplate> pool, int count, long seed) {
        if (pool == null || pool.isEmpty()) return new ArrayList<>();
        List<BattlePassSeasonConfig.QuestTemplate> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled, new Random(seed));
        int take = Math.min(Math.max(1, count), shuffled.size());
        List<BattlePassPlayerState.QuestProgress> result = new ArrayList<>(take);
        for (int i = 0; i < take; i++) {
            result.add(BattlePassPlayerState.QuestProgress.fromTemplate(shuffled.get(i)));
        }
        return result;
    }

    private static boolean syncSeasonQuests(BattlePassPlayerState state, BattlePassSeasonConfig season) {
        if (season.seasonQuests == null || season.seasonQuests.isEmpty()) return false;
        Map<String, BattlePassPlayerState.QuestProgress> existing = new LinkedHashMap<>();
        for (BattlePassPlayerState.QuestProgress q : state.seasonQuests) {
            if (q != null && q.id != null) existing.put(q.id, q);
        }
        boolean changed = false;
        for (BattlePassSeasonConfig.QuestTemplate tpl : season.seasonQuests) {
            if (!existing.containsKey(tpl.id)) {
                state.seasonQuests.add(BattlePassPlayerState.QuestProgress.fromTemplate(tpl));
                changed = true;
            }
        }
        return changed;
    }

    private static String currentWeekKey() {
        LocalDate now = LocalDate.now();
        WeekFields wf = WeekFields.ISO;
        int week = now.get(wf.weekOfWeekBasedYear());
        int year = now.get(wf.weekBasedYear());
        return String.format(Locale.ROOT, "%04d-W%02d", year, week);
    }

    // ====================== 生命周期、MySQL + 本地回退持久化 ======================

    private static void onJoin(ServerPlayer player) {
        BattlePassConfigManager.sendActiveConfig(player);
        Entry entry = getEntry(player.getUUID());
        entry.online = true;
        if (!isDatabaseEnabled()) {
            BattlePassPlayerState local = loadLocalFile(player.getUUID());
            if (local != null && !entry.dirty) {
                entry.state = local;
                entry.updatedAt = Math.max(entry.updatedAt, local.version);
            }
            entry.loaded = true;
            ensureSeasonAndTasksUpToDate(player, entry);
            send(player, entry);
            return;
        }
        send(player, entry);
        reloadFromDatabase(player, entry);
    }

    private static void reloadFromDatabase(ServerPlayer player, Entry entry) {
        if (!isDatabaseEnabled() || entry.loadInFlight) return;
        entry.loadInFlight = true;
        MysqlPlayerDataStore.loadBatchAsync(player.getUUID(), List.of(PART))
                .whenComplete((records, throwable) -> {
                    entry.loadInFlight = false;
                    MinecraftServer server = player.getServer();
                    if (server == null) return;
                    server.execute(() -> {
                        if (ENTRIES.get(player.getUUID()) != entry) return;
                        if (throwable != null) {
                            SRE.LOGGER.warn("[BattlePass] Failed to load DB data for {}", player.getUUID(), throwable);
                            BattlePassPlayerState fallback = loadLocalFile(player.getUUID());
                            if (fallback != null && !entry.dirty) {
                                entry.state = fallback;
                            }
                            entry.loaded = true;
                            ensureSeasonAndTasksUpToDate(player, entry);
                            send(player, entry);
                            return;
                        }
                        if (!entry.dirty) {
                            MysqlPlayerDataStore.SyncRecord record = records.get(PART);
                            if (record != null && record.payload() != null && !record.payload().isBlank()) {
                                entry.state = fromJson(record.payload());
                                entry.updatedAt = Math.max(entry.updatedAt, record.updatedAt());
                                entry.dirty = false;
                            }
                        }
                        entry.loaded = true;
                        ensureSeasonAndTasksUpToDate(player, entry);
                        send(player, entry);
                    });
                });
    }

    private static void onDisconnect(ServerPlayer player) {
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry != null) {
            if (entry.dirty) {
                flushAsync(player.getUUID(), entry);
            }
            ENTRIES.remove(player.getUUID(), entry);
        }
    }

    private static void tick(MinecraftServer server) {
        BattlePassConfigManager.tickAutoSwitch(server);
        long now = System.currentTimeMillis();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Entry entry = ENTRIES.get(player.getUUID());
            if (entry == null || !entry.online || !entry.dirty || entry.saveInFlight
                    || now - entry.lastFlushAt < FLUSH_INTERVAL_MS) {
                continue;
            }
            flushAsync(player.getUUID(), entry);
        }
    }

    public static boolean flushBlocking(UUID playerUuid) {
        Entry entry = ENTRIES.get(playerUuid);
        if (entry == null) return false;
        String json = toJson(entry.state, entry.updatedAt);
        if (isDatabaseEnabled()) {
            boolean ok = MysqlPlayerDataStore.saveBatchBlocking(
                    playerUuid, Map.of(PART, json), Math.max(1L, entry.updatedAt), FLUSH_TIMEOUT_MS);
            if (ok) entry.dirty = false;
            return ok;
        }
        boolean ok = saveLocalFile(playerUuid, json);
        if (ok) entry.dirty = false;
        return ok;
    }

    private static void flushAsync(UUID uuid, Entry entry) {
        if (entry.loadInFlight) return;
        entry.saveInFlight = true;
        entry.dirty = false;
        entry.lastFlushAt = System.currentTimeMillis();
        long updatedAt = Math.max(1L, entry.updatedAt);
        String json = toJson(entry.state, updatedAt);
        if (isDatabaseEnabled()) {
            MysqlPlayerDataStore.saveBatchAsync(uuid, Map.of(PART, json), updatedAt)
                    .whenComplete((success, throwable) -> {
                        entry.saveInFlight = false;
                        if (throwable != null || !Boolean.TRUE.equals(success)) {
                            entry.dirty = true;
                            if (throwable != null) {
                                SRE.LOGGER.warn("[BattlePass] Failed to save DB data for {}", uuid, throwable);
                            }
                        }
                    });
        } else {
            boolean ok = saveLocalFile(uuid, json);
            entry.saveInFlight = false;
            if (!ok) entry.dirty = true;
        }
    }

    private static void flushAllBlocking(MinecraftServer server) {
        for (UUID uuid : ENTRIES.keySet()) {
            flushBlocking(uuid);
        }
    }

    private static Entry getEntry(UUID uuid) {
        return ENTRIES.computeIfAbsent(uuid, ignored -> new Entry());
    }

    private static void markDirty(ServerPlayer player, Entry entry) {
        entry.updatedAt = Math.max(System.currentTimeMillis(), entry.updatedAt + 1L);
        entry.state.version = entry.updatedAt;
        entry.dirty = true;
        send(player, entry);
    }

    private static void send(ServerPlayer player, Entry entry) {
        ServerPlayNetworking.send(player,
                new PlayerDataPartSyncPayload(player.getUUID(), PART, toJson(entry.state, entry.updatedAt), entry.updatedAt));
    }

    public static void sendToast(ServerPlayer player, String badge, String title, String detail, int accentColor) {
        if (player == null) return;
        ServerPlayNetworking.send(player, new PassToastS2CPayload(badge, title, detail, accentColor));
    }

    private static void notifyError(ServerPlayer player, String msg) {
        if (player == null) return;
        player.displayClientMessage(Component.literal("[赛季通行证] " + msg).withStyle(ChatFormatting.RED), false);
        sendToast(player, "提示", "无法完成操作", msg, 0xFFD85A5A);
    }

    private static boolean isDatabaseEnabled() {
        return SREConfig.instance().mysqlPlayerSyncEnabled && MysqlPlayerDataStore.isAvailable();
    }

    private static BattlePassPlayerState loadLocalFile(UUID uuid) {
        Path file = LOCAL_DIR.resolve(uuid + ".pass.json");
        if (!Files.isRegularFile(file)) return null;
        try {
            return fromJson(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            SRE.LOGGER.warn("[BattlePass] Failed to read local file {}", file, e);
            return null;
        }
    }

    private static boolean saveLocalFile(UUID uuid, String json) {
        try {
            Files.createDirectories(LOCAL_DIR);
            Path target = LOCAL_DIR.resolve(uuid + ".pass.json");
            Path tmp = LOCAL_DIR.resolve(uuid + ".pass.json.tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException fallback) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            SRE.LOGGER.warn("[BattlePass] Failed to write local file for {}", uuid, e);
            return false;
        }
    }

    private static BattlePassPlayerState fromJson(String json) {
        try {
            BattlePassPlayerState state = GSON.fromJson(json, BattlePassPlayerState.class);
            return state == null ? BattlePassPlayerState.createDefault() : state.normalized();
        } catch (RuntimeException e) {
            return BattlePassPlayerState.createDefault();
        }
    }

    private static String toJson(BattlePassPlayerState state, long updatedAt) {
        state.version = updatedAt;
        return GSON.toJson(state.normalized());
    }

    private static int safeAdd(int a, int b) {
        long r = (long) a + (long) b;
        return r > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0L, r);
    }

    private static final class Entry {
        private BattlePassPlayerState state = BattlePassPlayerState.createDefault();
        private volatile boolean online;
        private volatile boolean dirty;
        private volatile boolean loaded;
        private volatile boolean loadInFlight;
        private volatile boolean saveInFlight;
        private volatile long updatedAt;
        private volatile long lastFlushAt;
    }
}
