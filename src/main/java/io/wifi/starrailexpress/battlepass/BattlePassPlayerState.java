package io.wifi.starrailexpress.battlepass;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 玩家个人赛季通行证持久化状态（Gson POJO，客户端/服务端共用）。
 */
public final class BattlePassPlayerState {
    /** 当前归属的赛季 ID */
    public String seasonId = "";
    /** 本赛季累计总经验（等级与满级循环数均由其确定性计算） */
    public int totalSeasonXp = 0;
    /** 是否已解锁本赛季进阶轨 */
    public boolean premiumUnlocked = false;
    /** 已领取免费轨的等级集合（1..maxLevel） */
    public Set<Integer> claimedFreeLevels = new HashSet<>();
    /** 已领取进阶轨的等级集合（1..maxLevel） */
    public Set<Integer> claimedPremiumLevels = new HashSet<>();
    /** 已领取满级循环里程的次数 */
    public int overflowClaimedCount = 0;

    // ── 每日防刷与每日任务 ──
    public String dailyDate = "";
    public int dailyMatchXpEarned = 0;
    public List<QuestProgress> dailyQuests = new ArrayList<>();

    // ── 每周任务、周常活跃里程碑与 MVP 券上限 ──
    public String weeklyKey = "";
    public List<QuestProgress> weeklyQuests = new ArrayList<>();
    public boolean weeklyMilestoneClaimed = false;
    public int weeklyMvpVouchersEarned = 0;

    // ── 赛季挑战（全赛季常驻） ──
    public List<QuestProgress> seasonQuests = new ArrayList<>();

    // ── 赛季兑换阁个人已购次数 {offerId -> count} ──
    public Map<String, Integer> shopPurchased = new HashMap<>();

    // ── 赛季末未领奖励邮箱补发包（bundleId -> 待核销奖励包；跨赛季保留至玩家领完） ──
    public Map<String, PendingMailBundle> pendingMailBundles = new LinkedHashMap<>();

    public long version = 0L;

    public static final class QuestProgress {
        public String id = "";
        public String title = "";
        public String description = "";
        public String objectiveType = BattlePassSeasonConfig.OBJ_PLAY_MATCH;
        public String objectiveKey = "";
        public int progress = 0;
        public int target = 1;
        public int rewardXp = 0;
        public int rewardVouchers = 0;
        public int rewardCoins = 0;
        public boolean completed = false;

        public QuestProgress() {
        }

        public static QuestProgress fromTemplate(BattlePassSeasonConfig.QuestTemplate tpl) {
            QuestProgress q = new QuestProgress();
            q.id = tpl.id;
            q.title = tpl.title;
            q.description = tpl.description;
            q.objectiveType = tpl.objectiveType;
            q.objectiveKey = tpl.objectiveKey;
            q.progress = 0;
            q.target = Math.max(1, tpl.target);
            q.rewardXp = Math.max(0, tpl.rewardXp);
            q.rewardVouchers = Math.max(0, tpl.rewardVouchers);
            q.rewardCoins = Math.max(0, tpl.rewardCoins);
            q.completed = false;
            return q;
        }

        public QuestProgress normalized() {
            if (id == null) id = "";
            if (title == null) title = id;
            if (description == null) description = "";
            if (objectiveType == null) objectiveType = BattlePassSeasonConfig.OBJ_PLAY_MATCH;
            if (objectiveKey == null) objectiveKey = "";
            target = Math.max(1, target);
            progress = Math.max(0, Math.min(target, progress));
            rewardXp = Math.max(0, rewardXp);
            rewardVouchers = Math.max(0, rewardVouchers);
            rewardCoins = Math.max(0, rewardCoins);
            if (progress >= target) completed = true;
            return this;
        }
    }

    public static final class PendingMailBundle {
        public String bundleId = "";
        public String seasonId = "";
        public String seasonTitle = "";
        public long createdAt = 0L;
        public List<PassReward> rewards = new ArrayList<>();

        public PendingMailBundle normalized() {
            if (bundleId == null) bundleId = "";
            if (seasonId == null) seasonId = "";
            if (seasonTitle == null) seasonTitle = seasonId;
            if (rewards == null) rewards = new ArrayList<>();
            rewards.removeIf(r -> r == null);
            rewards.forEach(PassReward::normalized);
            return this;
        }
    }

    public static BattlePassPlayerState createDefault() {
        return new BattlePassPlayerState().normalized();
    }

    public BattlePassPlayerState normalized() {
        if (seasonId == null) seasonId = "";
        totalSeasonXp = Math.max(0, totalSeasonXp);
        if (claimedFreeLevels == null) claimedFreeLevels = new HashSet<>();
        if (claimedPremiumLevels == null) claimedPremiumLevels = new HashSet<>();
        overflowClaimedCount = Math.max(0, overflowClaimedCount);
        if (dailyDate == null) dailyDate = "";
        dailyMatchXpEarned = Math.max(0, dailyMatchXpEarned);
        if (dailyQuests == null) dailyQuests = new ArrayList<>();
        dailyQuests.removeIf(q -> q == null);
        dailyQuests.forEach(QuestProgress::normalized);

        if (weeklyKey == null) weeklyKey = "";
        if (weeklyQuests == null) weeklyQuests = new ArrayList<>();
        weeklyQuests.removeIf(q -> q == null);
        weeklyQuests.forEach(QuestProgress::normalized);
        weeklyMvpVouchersEarned = Math.max(0, weeklyMvpVouchersEarned);

        if (seasonQuests == null) seasonQuests = new ArrayList<>();
        seasonQuests.removeIf(q -> q == null);
        seasonQuests.forEach(QuestProgress::normalized);

        if (shopPurchased == null) shopPurchased = new HashMap<>();
        if (pendingMailBundles == null) pendingMailBundles = new LinkedHashMap<>();
        pendingMailBundles.values().forEach(b -> {
            if (b != null) b.normalized();
        });
        return this;
    }

    /** 计算玩家在指定赛季配置下当前有多少个可领取项目（供大厅红点与一键领取按钮计数）。 */
    public int countClaimable(BattlePassSeasonConfig cfg) {
        if (cfg == null) return 0;
        int curLv = cfg.levelForTotalXp(totalSeasonXp);
        int count = 0;
        for (int lv = 1; lv <= curLv; lv++) {
            BattlePassSeasonConfig.TierConfig tier = cfg.getTier(lv);
            if (tier == null) continue;
            if (!tier.free.isEmpty() && !claimedFreeLevels.contains(lv)) {
                count++;
            }
            if (premiumUnlocked && !tier.premium.isEmpty() && !claimedPremiumLevels.contains(lv)) {
                count++;
            }
        }
        int overflowEarned = cfg.overflowEarnedForTotalXp(totalSeasonXp);
        if (overflowEarned > overflowClaimedCount) {
            count += (overflowEarned - overflowClaimedCount);
        }
        if (canClaimWeeklyMilestone(cfg)) {
            count++;
        }
        return count;
    }

    public int countCompletedWeeklyQuests() {
        int c = 0;
        for (QuestProgress q : weeklyQuests) {
            if (q != null && q.completed) c++;
        }
        return c;
    }

    public boolean canClaimWeeklyMilestone(BattlePassSeasonConfig cfg) {
        if (cfg == null || cfg.weeklyMilestone == null || weeklyMilestoneClaimed) return false;
        return countCompletedWeeklyQuests() >= cfg.weeklyMilestone.requiredWeeklyCount;
    }

    /** 切换赛季时清空赛季周期字段（保留 pendingMailBundles 供邮箱补发核销）。 */
    public void resetForSeason(String newSeasonId) {
        this.seasonId = newSeasonId == null ? "" : newSeasonId;
        this.totalSeasonXp = 0;
        this.premiumUnlocked = false;
        this.claimedFreeLevels.clear();
        this.claimedPremiumLevels.clear();
        this.overflowClaimedCount = 0;
        this.dailyDate = "";
        this.dailyMatchXpEarned = 0;
        this.dailyQuests.clear();
        this.weeklyKey = "";
        this.weeklyQuests.clear();
        this.weeklyMilestoneClaimed = false;
        this.weeklyMvpVouchersEarned = 0;
        this.seasonQuests.clear();
        this.shopPurchased.clear();
    }
}
