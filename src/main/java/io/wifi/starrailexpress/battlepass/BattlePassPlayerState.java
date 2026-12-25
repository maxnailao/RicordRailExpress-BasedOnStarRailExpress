package io.wifi.starrailexpress.battlepass;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 玩家个人赛季通行证持久化状态（V2：新增铁道道岔选择、车段支线领奖记录与午夜火漆密约状态）。
 */
public final class BattlePassPlayerState {
    public String seasonId = "";
    public int totalSeasonXp = 0;
    public boolean premiumUnlocked = false;
    public Set<Integer> claimedFreeLevels = new HashSet<>();
    public Set<Integer> claimedPremiumLevels = new HashSet<>();
    public int overflowClaimedCount = 0;

    // ── V2 铁道道岔抉择（segmentIndex -> shadow|vigil|mist）与已领车段支线礼集合 ──
    public Map<Integer, String> segmentBranches = new HashMap<>();
    public Set<Integer> claimedSegmentBranches = new HashSet<>();

    // ── V2 午夜火漆密约（对局高光心理赌约） ──
    public String pactDate = "";
    public int pactsUsedToday = 0;
    /** 当前已签署等待下一场有效对局核验的密约目标（空串 = 未签） */
    public String activePactObjective = "";
    /** true = 猩红火漆豪赌 (2.5x)，false = 金蜡稳健 (1.6x) */
    public boolean activePactRisky = false;
    /** 上一次密约结案简报 */
    public String lastPactSummary = "";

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

    // ── 赛季末未领奖励邮箱补发包（跨赛季保留至玩家核销） ──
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

        if (segmentBranches == null) segmentBranches = new HashMap<>();
        if (claimedSegmentBranches == null) claimedSegmentBranches = new HashSet<>();
        if (pactDate == null) pactDate = "";
        pactsUsedToday = Math.max(0, pactsUsedToday);
        if (activePactObjective == null) activePactObjective = "";
        if (lastPactSummary == null) lastPactSummary = "";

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

    public String branchForSegment(int segIdx) {
        return segmentBranches.getOrDefault(segIdx, "");
    }

    /** 检查某车段（每 10 级一段，达到该段第 5 级即 seg*10+5 即可领该车段道岔礼）是否可领。 */
    public boolean canClaimSegmentBranch(BattlePassSeasonConfig cfg, int segIdx) {
        if (cfg == null || claimedSegmentBranches.contains(segIdx)) return false;
        String chosen = branchForSegment(segIdx);
        if (chosen.isEmpty()) return false;
        int unlockLv = Math.min(cfg.maxLevel, segIdx * 10 + 5);
        int curLv = cfg.levelForTotalXp(totalSeasonXp);
        if (curLv < unlockLv) return false;
        return !cfg.getSegmentBranch(segIdx).rewardsForBranch(chosen).isEmpty();
    }

    /** 计算当前所有可领项总数（双轨 + 满级循环 + 周常活跃礼 + 车段道岔支线礼）。 */
    public int countClaimable(BattlePassSeasonConfig cfg) {
        if (cfg == null) return 0;
        int curLv = cfg.levelForTotalXp(totalSeasonXp);
        int count = 0;
        for (int lv = 1; lv <= curLv; lv++) {
            BattlePassSeasonConfig.TierConfig tier = cfg.getTier(lv);
            if (tier == null) continue;
            if (!tier.free.isEmpty() && !claimedFreeLevels.contains(lv)) count++;
            if (premiumUnlocked && !tier.premium.isEmpty() && !claimedPremiumLevels.contains(lv)) count++;
        }
        int segCount = Math.max(1, (cfg.maxLevel + 9) / 10);
        for (int s = 0; s < segCount; s++) {
            if (canClaimSegmentBranch(cfg, s)) count++;
        }
        int overflowEarned = cfg.overflowEarnedForTotalXp(totalSeasonXp);
        if (overflowEarned > overflowClaimedCount) {
            count += (overflowEarned - overflowClaimedCount);
        }
        if (canClaimWeeklyMilestone(cfg)) count++;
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

    public boolean hasActivePact() {
        return activePactObjective != null && !activePactObjective.isBlank();
    }

    public void resetForSeason(String newSeasonId) {
        this.seasonId = newSeasonId == null ? "" : newSeasonId;
        this.totalSeasonXp = 0;
        this.premiumUnlocked = false;
        this.claimedFreeLevels.clear();
        this.claimedPremiumLevels.clear();
        this.overflowClaimedCount = 0;
        this.segmentBranches.clear();
        this.claimedSegmentBranches.clear();
        this.pactDate = "";
        this.pactsUsedToday = 0;
        this.activePactObjective = "";
        this.activePactRisky = false;
        this.lastPactSummary = "";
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
