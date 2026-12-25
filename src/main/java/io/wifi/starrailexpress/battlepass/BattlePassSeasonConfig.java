package io.wifi.starrailexpress.battlepass;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 单个赛季的完整通行证定义（V2：支持铁道道岔三线支线、密室火漆三选一案卷、午夜密约；严禁神话碎片）。
 */
public final class BattlePassSeasonConfig {
    // ── 任务目标类型 ──
    public static final String OBJ_PLAY_MATCH = "PLAY_MATCH";
    public static final String OBJ_WIN_MATCH = "WIN_MATCH";
    public static final String OBJ_SURVIVE_MATCH = "SURVIVE_MATCH";
    public static final String OBJ_COMPLETE_TRAIN_TASK = "COMPLETE_TRAIN_TASK";
    public static final String OBJ_VALID_KILL = "VALID_KILL";
    public static final String OBJ_PLAY_FACTION = "PLAY_FACTION";
    public static final String OBJ_WIN_FACTION = "WIN_FACTION";
    public static final String OBJ_REPORT_OR_MEETING = "REPORT_OR_MEETING";
    public static final String OBJ_EARN_MVP = "EARN_MVP";

    public static final List<String> ALL_OBJECTIVES = List.of(
            OBJ_PLAY_MATCH, OBJ_WIN_MATCH, OBJ_SURVIVE_MATCH,
            OBJ_COMPLETE_TRAIN_TASK, OBJ_VALID_KILL,
            OBJ_PLAY_FACTION, OBJ_WIN_FACTION,
            OBJ_REPORT_OR_MEETING, OBJ_EARN_MVP
    );

    // ── V2 铁道道岔三条轨路 ──
    public static final String BRANCH_SHADOW = "shadow";
    public static final String BRANCH_VIGIL = "vigil";
    public static final String BRANCH_MIST = "mist";
    public static final List<String> ALL_BRANCHES = List.of(BRANCH_SHADOW, BRANCH_VIGIL, BRANCH_MIST);

    // ── V2 午夜火漆密约目标 ──
    public static final String PACT_SURVIVE_CLEAN = "SURVIVE_CLEAN";
    public static final String PACT_KILL_AND_WIN = "KILL_AND_WIN";
    public static final String PACT_TASKS_3 = "TASKS_3";
    public static final String PACT_MVP_OR_DOUBLE = "MVP_OR_DOUBLE";
    public static final List<String> ALL_PACTS = List.of(
            PACT_SURVIVE_CLEAN, PACT_KILL_AND_WIN, PACT_TASKS_3, PACT_MVP_OR_DOUBLE
    );

    public String seasonId = "s1_midnight_express";
    public String title = "第一赛季 · 午夜特快";
    public String subtitle = "曜石黄铜启程篇";
    public String accentColor = "#D4AF37";
    public String startAt = "";
    public String endAt = "";
    public int maxLevel = 50;
    public int xpPerLevel = 1000;
    public int premiumPriceVouchers = 600;

    public OverflowConfig overflow = new OverflowConfig();
    public WeeklyMilestoneConfig weeklyMilestone = new WeeklyMilestoneConfig();
    public List<TierConfig> tiers = new ArrayList<>();
    /** 5 大车段道岔配置（每 10 级为一段：段 0 = Lv.1~10 ... 段 4 = Lv.41~50） */
    public List<SegmentBranchConfig> segmentBranches = new ArrayList<>();
    /** 密室火漆三选一案卷额外惊喜加码池（无神话碎片） */
    public List<PassReward> dossierBonusPool = new ArrayList<>();
    public List<QuestTemplate> dailyQuestPool = new ArrayList<>();
    public List<QuestTemplate> weeklyQuestPool = new ArrayList<>();
    public List<QuestTemplate> seasonQuests = new ArrayList<>();
    public List<ExchangeOffer> exchangeShop = new ArrayList<>();

    public static final class OverflowConfig {
        public boolean enabled = true;
        public int xpStep = 1000;
        public int maxClaims = 30;
        public List<PassReward> baseRewards = new ArrayList<>();
        public List<PassReward> everyFifthBonusRewards = new ArrayList<>();

        public OverflowConfig normalized() {
            xpStep = Math.max(100, xpStep);
            maxClaims = Math.max(0, maxClaims);
            if (baseRewards == null) baseRewards = new ArrayList<>();
            baseRewards.removeIf(r -> r == null);
            baseRewards.forEach(PassReward::normalized);
            if (everyFifthBonusRewards == null) everyFifthBonusRewards = new ArrayList<>();
            everyFifthBonusRewards.removeIf(r -> r == null);
            everyFifthBonusRewards.forEach(PassReward::normalized);
            return this;
        }
    }

    public static final class WeeklyMilestoneConfig {
        public int requiredWeeklyCount = 4;
        public int bonusXp = 500;
        public List<PassReward> rewards = new ArrayList<>();

        public WeeklyMilestoneConfig normalized() {
            requiredWeeklyCount = Math.max(1, requiredWeeklyCount);
            bonusXp = Math.max(0, bonusXp);
            if (rewards == null) rewards = new ArrayList<>();
            rewards.removeIf(r -> r == null);
            rewards.forEach(PassReward::normalized);
            return this;
        }
    }

    /** 单个 10 级车段的铁道道岔支线配置。 */
    public static final class SegmentBranchConfig {
        /** 车段编号（0..4，每段涵盖 10 级） */
        public int segmentIndex = 0;
        /** 车厢段名称（如 守车段 / 调度段 / 餐车段 / 卧铺段 / 头等机车段） */
        public String carriageName = "守车段";
        /** 选择暗影快线在该段中点/终点触发的额外支线礼 */
        public List<PassReward> shadowBonus = new ArrayList<>();
        /** 选择守夜专线在该段触发的额外支线礼 */
        public List<PassReward> vigilBonus = new ArrayList<>();
        /** 选择迷雾支线在该段触发的额外支线礼（另带 25% 检票暴击） */
        public List<PassReward> mistBonus = new ArrayList<>();

        public SegmentBranchConfig() {
        }

        public SegmentBranchConfig(int segmentIndex, String carriageName) {
            this.segmentIndex = segmentIndex;
            this.carriageName = carriageName;
        }

        public List<PassReward> rewardsForBranch(String branch) {
            return switch (branch == null ? "" : branch.toLowerCase(Locale.ROOT)) {
                case BRANCH_SHADOW -> shadowBonus;
                case BRANCH_VIGIL -> vigilBonus;
                case BRANCH_MIST -> mistBonus;
                default -> List.of();
            };
        }

        public SegmentBranchConfig normalized() {
            segmentIndex = Math.max(0, segmentIndex);
            if (carriageName == null || carriageName.isBlank()) {
                carriageName = defaultCarriageName(segmentIndex);
            }
            if (shadowBonus == null) shadowBonus = new ArrayList<>();
            if (vigilBonus == null) vigilBonus = new ArrayList<>();
            if (mistBonus == null) mistBonus = new ArrayList<>();
            shadowBonus.removeIf(r -> r == null);
            vigilBonus.removeIf(r -> r == null);
            mistBonus.removeIf(r -> r == null);
            shadowBonus.forEach(PassReward::normalized);
            vigilBonus.forEach(PassReward::normalized);
            mistBonus.forEach(PassReward::normalized);
            return this;
        }
    }

    public static final class TierConfig {
        public int level = 1;
        public boolean milestone = false;
        /** 是否为「密室火漆三选一案卷站」（点击领取时弹出三封滴蜡信封拆封） */
        public boolean sealedDossier = false;
        public List<PassReward> free = new ArrayList<>();
        public List<PassReward> premium = new ArrayList<>();

        public TierConfig() {
        }

        public TierConfig(int level, boolean milestone, boolean sealedDossier) {
            this.level = level;
            this.milestone = milestone;
            this.sealedDossier = sealedDossier;
        }

        public TierConfig normalized() {
            level = Math.max(1, level);
            if (free == null) free = new ArrayList<>();
            if (premium == null) premium = new ArrayList<>();
            free.removeIf(r -> r == null);
            premium.removeIf(r -> r == null);
            free.forEach(PassReward::normalized);
            premium.forEach(PassReward::normalized);
            return this;
        }
    }

    public static final class QuestTemplate {
        public String id = "q_default";
        public String title = "默认任务";
        public String description = "完成指定对局目标";
        public String objectiveType = OBJ_PLAY_MATCH;
        public String objectiveKey = "";
        public int target = 1;
        public int rewardXp = 200;
        public int rewardVouchers = 0;
        public int rewardCoins = 0;

        public QuestTemplate() {
        }

        public QuestTemplate(String id, String title, String description,
                             String objectiveType, String objectiveKey,
                             int target, int rewardXp, int rewardVouchers, int rewardCoins) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.objectiveType = objectiveType;
            this.objectiveKey = objectiveKey == null ? "" : objectiveKey;
            this.target = target;
            this.rewardXp = rewardXp;
            this.rewardVouchers = rewardVouchers;
            this.rewardCoins = rewardCoins;
        }

        public QuestTemplate normalized() {
            id = (id == null || id.isBlank()) ? ("q_" + Math.abs(hashCode())) : id.trim();
            title = (title == null || title.isBlank()) ? id : title.trim();
            description = description == null ? "" : description.trim();
            objectiveType = (objectiveType == null || objectiveType.isBlank())
                    ? OBJ_PLAY_MATCH : objectiveType.trim().toUpperCase(Locale.ROOT);
            objectiveKey = objectiveKey == null ? "" : objectiveKey.trim().toLowerCase(Locale.ROOT);
            target = Math.max(1, target);
            rewardXp = Math.max(0, rewardXp);
            rewardVouchers = Math.max(0, rewardVouchers);
            rewardCoins = Math.max(0, rewardCoins);
            return this;
        }
    }

    public static final class ExchangeOffer {
        public String id = "offer_1";
        public String name = "赛季兑换礼";
        public String description = "";
        public int costVouchers = 100;
        public int limitPerPlayer = 1;
        public int requireLevel = 0;
        public boolean requirePremium = false;
        public List<PassReward> rewards = new ArrayList<>();

        public ExchangeOffer() {
        }

        public ExchangeOffer normalized() {
            id = (id == null || id.isBlank()) ? ("offer_" + Math.abs(hashCode())) : id.trim();
            name = (name == null || name.isBlank()) ? id : name.trim();
            description = description == null ? "" : description.trim();
            costVouchers = Math.max(1, costVouchers);
            limitPerPlayer = Math.max(0, limitPerPlayer);
            requireLevel = Math.max(0, requireLevel);
            if (rewards == null) rewards = new ArrayList<>();
            rewards.removeIf(r -> r == null);
            rewards.forEach(PassReward::normalized);
            return this;
        }
    }

    // ====================== 规范化、计算与校验 ======================

    public BattlePassSeasonConfig normalized() {
        seasonId = sanitizeSeasonId(seasonId);
        if (title == null || title.isBlank()) title = seasonId;
        if (subtitle == null) subtitle = "";
        if (accentColor == null || accentColor.isBlank()) accentColor = "#D4AF37";
        if (startAt == null) startAt = "";
        if (endAt == null) endAt = "";
        maxLevel = Math.max(1, Math.min(200, maxLevel));
        xpPerLevel = Math.max(100, xpPerLevel);
        premiumPriceVouchers = Math.max(0, premiumPriceVouchers);

        if (overflow == null) overflow = new OverflowConfig();
        overflow.normalized();
        if (weeklyMilestone == null) weeklyMilestone = new WeeklyMilestoneConfig();
        weeklyMilestone.normalized();

        if (tiers == null) tiers = new ArrayList<>();
        Map<Integer, TierConfig> byLevel = new LinkedHashMap<>();
        for (TierConfig t : tiers) {
            if (t == null) continue;
            t.normalized();
            if (t.level >= 1 && t.level <= maxLevel) {
                byLevel.put(t.level, t);
            }
        }
        List<TierConfig> rebuilt = new ArrayList<>(maxLevel);
        for (int lv = 1; lv <= maxLevel; lv++) {
            TierConfig existing = byLevel.get(lv);
            if (existing != null) {
                rebuilt.add(existing);
            } else {
                boolean isTen = (lv % 10 == 0 || lv == maxLevel);
                rebuilt.add(new TierConfig(lv, isTen, isTen));
            }
        }
        tiers = rebuilt;

        // 规范化车段道岔（每 10 级一段）
        int segCount = Math.max(1, (maxLevel + 9) / 10);
        if (segmentBranches == null) segmentBranches = new ArrayList<>();
        Map<Integer, SegmentBranchConfig> segMap = new LinkedHashMap<>();
        for (SegmentBranchConfig sb : segmentBranches) {
            if (sb == null) continue;
            sb.normalized();
            if (sb.segmentIndex >= 0 && sb.segmentIndex < segCount) {
                segMap.put(sb.segmentIndex, sb);
            }
        }
        List<SegmentBranchConfig> rebuiltSegs = new ArrayList<>(segCount);
        for (int i = 0; i < segCount; i++) {
            SegmentBranchConfig ex = segMap.get(i);
            rebuiltSegs.add(ex != null ? ex : defaultSegmentBranch(i));
        }
        segmentBranches = rebuiltSegs;

        // 规范化密室加码池
        if (dossierBonusPool == null) dossierBonusPool = new ArrayList<>();
        dossierBonusPool.removeIf(r -> r == null);
        dossierBonusPool.forEach(PassReward::normalized);
        if (dossierBonusPool.isEmpty()) {
            dossierBonusPool.addAll(defaultDossierBonuses());
        }

        if (dailyQuestPool == null) dailyQuestPool = new ArrayList<>();
        dailyQuestPool.removeIf(q -> q == null);
        dailyQuestPool.forEach(QuestTemplate::normalized);

        if (weeklyQuestPool == null) weeklyQuestPool = new ArrayList<>();
        weeklyQuestPool.removeIf(q -> q == null);
        weeklyQuestPool.forEach(QuestTemplate::normalized);

        if (seasonQuests == null) seasonQuests = new ArrayList<>();
        seasonQuests.removeIf(q -> q == null);
        seasonQuests.forEach(QuestTemplate::normalized);

        if (exchangeShop == null) exchangeShop = new ArrayList<>();
        exchangeShop.removeIf(o -> o == null);
        exchangeShop.forEach(ExchangeOffer::normalized);
        return this;
    }

    public static String sanitizeSeasonId(String raw) {
        if (raw == null || raw.isBlank()) return "s1_midnight_express";
        String cleaned = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
        return cleaned.isEmpty() ? "s1_midnight_express" : cleaned;
    }

    public static int segmentOfLevel(int level) {
        return Math.max(0, (Math.max(1, level) - 1) / 10);
    }

    public SegmentBranchConfig getSegmentBranch(int segmentIndex) {
        if (segmentIndex < 0 || segmentIndex >= segmentBranches.size()) {
            return defaultSegmentBranch(Math.max(0, segmentIndex));
        }
        return segmentBranches.get(segmentIndex);
    }

    public int levelForTotalXp(int totalSeasonXp) {
        if (totalSeasonXp <= 0) return 0;
        return Math.min(maxLevel, totalSeasonXp / Math.max(100, xpPerLevel));
    }

    public int xpIntoCurrentStep(int totalSeasonXp) {
        int clamped = Math.max(0, totalSeasonXp);
        int maxBaseXp = maxLevel * Math.max(100, xpPerLevel);
        if (clamped < maxBaseXp) {
            return clamped % Math.max(100, xpPerLevel);
        }
        if (overflow == null || !overflow.enabled) {
            return Math.max(100, xpPerLevel);
        }
        int step = Math.max(100, overflow.xpStep);
        int extra = clamped - maxBaseXp;
        if (overflow.maxClaims > 0 && extra >= overflow.maxClaims * step) {
            return step;
        }
        return extra % step;
    }

    public int xpStepDenominator(int totalSeasonXp) {
        int maxBaseXp = maxLevel * Math.max(100, xpPerLevel);
        if (totalSeasonXp < maxBaseXp || overflow == null || !overflow.enabled) {
            return Math.max(100, xpPerLevel);
        }
        return Math.max(100, overflow.xpStep);
    }

    public int overflowEarnedForTotalXp(int totalSeasonXp) {
        if (overflow == null || !overflow.enabled) return 0;
        int maxBaseXp = maxLevel * Math.max(100, xpPerLevel);
        if (totalSeasonXp <= maxBaseXp) return 0;
        int raw = (totalSeasonXp - maxBaseXp) / Math.max(100, overflow.xpStep);
        return overflow.maxClaims > 0 ? Math.min(overflow.maxClaims, raw) : raw;
    }

    public List<PassReward> rewardsForOverflowRound(int roundIndex) {
        List<PassReward> out = new ArrayList<>();
        if (overflow == null) return out;
        for (PassReward r : overflow.baseRewards) out.add(r.copy());
        if (roundIndex > 0 && roundIndex % 5 == 0) {
            for (PassReward r : overflow.everyFifthBonusRewards) out.add(r.copy());
        }
        return out;
    }

    public TierConfig getTier(int level) {
        if (level < 1 || level > tiers.size()) return null;
        TierConfig t = tiers.get(level - 1);
        if (t != null && t.level == level) return t;
        for (TierConfig item : tiers) {
            if (item != null && item.level == level) return item;
        }
        return null;
    }

    public ExchangeOffer getOffer(String offerId) {
        if (offerId == null || offerId.isBlank()) return null;
        for (ExchangeOffer o : exchangeShop) {
            if (o != null && offerId.equals(o.id)) return o;
        }
        return null;
    }

    public long startEpochMs() {
        return parseTimeMs(startAt, false);
    }

    public long endEpochMs() {
        return parseTimeMs(endAt, true);
    }

    public boolean isExpiredAt(long nowMs) {
        long end = endEpochMs();
        return end > 0L && nowMs > end;
    }

    public boolean isActiveWindowAt(long nowMs) {
        long start = startEpochMs();
        long end = endEpochMs();
        if (start > 0L && nowMs < start) return false;
        if (end > 0L && nowMs > end) return false;
        return true;
    }

    public int accentColorArgb() {
        try {
            String hex = accentColor == null ? "" : accentColor.trim();
            if (hex.startsWith("#")) hex = hex.substring(1);
            if (hex.length() == 6) return 0xFF000000 | Integer.parseInt(hex, 16);
            if (hex.length() == 8) return (int) Long.parseLong(hex, 16);
        } catch (Exception ignored) {
        }
        return 0xFFD4AF37;
    }

    /** 全面校验（严格禁止任何神话碎片混入任何配置位）。 */
    public List<String> validate() {
        normalized();
        List<String> errors = new ArrayList<>();
        if (seasonId.isEmpty()) errors.add("赛季 ID 不能为空");
        if (title.isBlank()) errors.add("赛季名称不能为空");
        long s = startEpochMs();
        long e = endEpochMs();
        if (!startAt.isBlank() && s <= 0L) errors.add("开始时间格式无效（推荐 yyyy-MM-dd）");
        if (!endAt.isBlank() && e <= 0L) errors.add("结束时间格式无效（推荐 yyyy-MM-dd）");
        if (s > 0L && e > 0L && e <= s) errors.add("结束时间必须晚于开始时间");

        for (TierConfig tier : tiers) {
            validateRewardList(tier.free, "Lv." + tier.level + " 免费轨", errors);
            validateRewardList(tier.premium, "Lv." + tier.level + " 进阶轨", errors);
        }
        for (SegmentBranchConfig sb : segmentBranches) {
            validateRewardList(sb.shadowBonus, sb.carriageName + "暗影快线", errors);
            validateRewardList(sb.vigilBonus, sb.carriageName + "守夜专线", errors);
            validateRewardList(sb.mistBonus, sb.carriageName + "迷雾支线", errors);
        }
        validateRewardList(dossierBonusPool, "密室案卷加码池", errors);
        validateRewardList(overflow.baseRewards, "满级循环基础奖励", errors);
        validateRewardList(overflow.everyFifthBonusRewards, "满级循环每5轮追加奖励", errors);
        validateRewardList(weeklyMilestone.rewards, "周常活跃里程碑奖励", errors);
        for (ExchangeOffer offer : exchangeShop) {
            if (offer.rewards.isEmpty()) {
                errors.add("兑换阁商品「" + offer.name + "」至少需要 1 项奖励");
            }
            validateRewardList(offer.rewards, "兑换阁「" + offer.name + "」", errors);
        }
        return errors;
    }

    private static void validateRewardList(List<PassReward> list, String where, List<String> errors) {
        if (list == null) return;
        for (PassReward r : list) {
            String err = r.validate();
            if (err != null) errors.add(where + "：" + err);
        }
    }

    private static long parseTimeMs(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) return 0L;
        String t = raw.trim();
        try { return OffsetDateTime.parse(t).toInstant().toEpochMilli(); } catch (Exception ignored) {}
        try { return Instant.parse(t).toEpochMilli(); } catch (Exception ignored) {}
        try {
            LocalDate d = LocalDate.parse(t, DateTimeFormatter.ISO_LOCAL_DATE);
            ZonedDateTime zdt = endOfDay
                    ? d.atTime(23, 59, 59).atZone(ZoneId.systemDefault())
                    : d.atStartOfDay(ZoneId.systemDefault());
            return zdt.toInstant().toEpochMilli();
        } catch (Exception ignored) {}
        return 0L;
    }

    // ====================== 中文文案辅助 ======================

    public static String defaultCarriageName(int segIdx) {
        return switch (segIdx) {
            case 0 -> "I · 守车段 (Lv.1-10)";
            case 1 -> "II · 调度段 (Lv.11-20)";
            case 2 -> "III · 餐车段 (Lv.21-30)";
            case 3 -> "IV · 卧铺段 (Lv.31-40)";
            case 4 -> "V · 头等机车段 (Lv.41-50)";
            default -> "第 " + (segIdx + 1) + " 车段";
        };
    }

    public static String branchChineseName(String branch) {
        return switch (branch == null ? "" : branch.toLowerCase(Locale.ROOT)) {
            case BRANCH_SHADOW -> "暗影快线";
            case BRANCH_VIGIL -> "守夜专线";
            case BRANCH_MIST -> "迷雾支线";
            default -> "未扳道岔";
        };
    }

    public static String branchDesc(String branch) {
        return switch (branch == null ? "" : branch.toLowerCase(Locale.ROOT)) {
            case BRANCH_SHADOW -> "杀手卡与高额金币倾向";
            case BRANCH_VIGIL -> "平民/自选卡与稳健抽奖倾向";
            case BRANCH_MIST -> "中立卡 + 25%检票暴击加码";
            default -> "点击扳动本车段黄铜道岔";
        };
    }

    public static int branchColor(String branch) {
        return switch (branch == null ? "" : branch.toLowerCase(Locale.ROOT)) {
            case BRANCH_SHADOW -> 0xFFE05A5A;
            case BRANCH_VIGIL -> 0xFF5FB0F0;
            case BRANCH_MIST -> 0xFFC882F5;
            default -> 0xFFD4AF37;
        };
    }

    public static String pactChineseName(String pactId) {
        return switch (pactId == null ? "" : pactId) {
            case PACT_SURVIVE_CLEAN -> "完美脱身";
            case PACT_KILL_AND_WIN -> "铁面裁决";
            case PACT_TASKS_3 -> "金牌乘务";
            case PACT_MVP_OR_DOUBLE -> "暗夜焦点";
            default -> "未签密约";
        };
    }

    public static String pactDesc(String pactId) {
        return switch (pactId == null ? "" : pactId) {
            case PACT_SURVIVE_CLEAN -> "本局无好人误杀且存活至对局结束";
            case PACT_KILL_AND_WIN -> "本局完成至少 1 次有效阵营击杀并获胜";
            case PACT_TASKS_3 -> "本局累计完成至少 3 个局内列车任务";
            case PACT_MVP_OR_DOUBLE -> "本局获得 MVP 或完成至少 2 次有效阵营击杀";
            default -> "在下方挑选一项个人高光挑战并盖章";
        };
    }

    public static String objectiveChineseName(String obj) {
        return switch (obj == null ? "" : obj) {
            case OBJ_PLAY_MATCH -> "完成有效对局";
            case OBJ_WIN_MATCH -> "获得对局胜利";
            case OBJ_SURVIVE_MATCH -> "存活至对局结束";
            case OBJ_COMPLETE_TRAIN_TASK -> "完成局内列车任务";
            case OBJ_VALID_KILL -> "完成有效阵营击杀";
            case OBJ_PLAY_FACTION -> "以指定阵营完赛";
            case OBJ_WIN_FACTION -> "以指定阵营获胜";
            case OBJ_REPORT_OR_MEETING -> "报告尸体/召开会议/投票";
            case OBJ_EARN_MVP -> "获得本局 MVP";
            default -> "对局目标";
        };
    }

    private static SegmentBranchConfig defaultSegmentBranch(int segIdx) {
        SegmentBranchConfig sb = new SegmentBranchConfig(segIdx, defaultCarriageName(segIdx));
        sb.shadowBonus.add(PassReward.factionCard(FactionCardType.KILLER, 1));
        sb.shadowBonus.add(PassReward.coin(220 + segIdx * 40));
        sb.vigilBonus.add(segIdx >= 2 ? PassReward.selfSelectCard(1) : PassReward.factionCard(FactionCardType.CIVILIAN, 1));
        sb.vigilBonus.add(PassReward.draw(2));
        sb.mistBonus.add(PassReward.factionCard(FactionCardType.NEUTRAL, 1));
        sb.mistBonus.add(PassReward.voucher(15));
        return sb;
    }

    private static List<PassReward> defaultDossierBonuses() {
        return List.of(
                PassReward.voucher(15),
                PassReward.voucher(25),
                PassReward.draw(2),
                PassReward.draw(3),
                PassReward.coin(320),
                PassReward.selfSelectCard(1)
        );
    }

    // ====================== 一键生成标准 50 级赛季骨架（彻底不含神话碎片） ======================

    public static BattlePassSeasonConfig createStandard50Skeleton(String seasonId, String title, String subtitle) {
        BattlePassSeasonConfig cfg = new BattlePassSeasonConfig();
        cfg.seasonId = sanitizeSeasonId(seasonId);
        cfg.title = (title == null || title.isBlank()) ? "第一赛季 · 午夜特快" : title.trim();
        cfg.subtitle = (subtitle == null || subtitle.isBlank()) ? "曜石黄铜启程篇" : subtitle.trim();
        cfg.accentColor = "#D4AF37";

        LocalDate today = LocalDate.now();
        cfg.startAt = today.format(DateTimeFormatter.ISO_LOCAL_DATE);
        cfg.endAt = today.plusDays(60).format(DateTimeFormatter.ISO_LOCAL_DATE);
        cfg.maxLevel = 50;
        cfg.xpPerLevel = 1000;
        cfg.premiumPriceVouchers = 600;

        // 满级循环里程（不含神话碎片）
        cfg.overflow = new OverflowConfig();
        cfg.overflow.enabled = true;
        cfg.overflow.xpStep = 1000;
        cfg.overflow.maxClaims = 30;
        cfg.overflow.baseRewards.add(PassReward.coin(180));
        cfg.overflow.baseRewards.add(PassReward.draw(1));
        cfg.overflow.everyFifthBonusRewards.add(PassReward.voucher(15));
        cfg.overflow.everyFifthBonusRewards.add(PassReward.draw(2));

        // 周常活跃里程碑
        cfg.weeklyMilestone = new WeeklyMilestoneConfig();
        cfg.weeklyMilestone.requiredWeeklyCount = 4;
        cfg.weeklyMilestone.bonusXp = 500;
        cfg.weeklyMilestone.rewards.add(PassReward.voucher(25));

        // 50 级双轨阶梯（免费轨返 200 曜金券，进阶轨返 500 曜金券，0 神话碎片；每 10 级为密室火漆三选一案卷站）
        Map<Integer, Integer> premiumVoucherNodes = Map.ofEntries(
                Map.entry(5, 40),
                Map.entry(10, 50),
                Map.entry(15, 40),
                Map.entry(20, 50),
                Map.entry(25, 50),
                Map.entry(30, 60),
                Map.entry(35, 50),
                Map.entry(40, 60),
                Map.entry(45, 40),
                Map.entry(50, 60)
        );
        cfg.tiers = new ArrayList<>(50);
        for (int lv = 1; lv <= 50; lv++) {
            boolean isDossier = (lv % 10 == 0);
            boolean milestone = (isDossier || lv == 1 || lv == 25);
            TierConfig tier = new TierConfig(lv, milestone, isDossier);

            // 免费轨（绝不含神话碎片）
            if (lv % 10 == 0) {
                tier.free.add(PassReward.voucher(40));
                if (lv == 50) {
                    tier.free.add(PassReward.selfSelectCard(1));
                    tier.free.add(PassReward.draw(3));
                } else {
                    tier.free.add(PassReward.draw(2));
                }
            } else if (lv % 5 == 0) {
                tier.free.add(PassReward.draw(1));
                tier.free.add(PassReward.coin(140 + lv * 4));
            } else if (lv == 3 || lv == 17 || lv == 33) {
                tier.free.add(PassReward.factionCard(FactionCardType.CIVILIAN, 1));
            } else if (lv == 12 || lv == 28 || lv == 42) {
                tier.free.add(PassReward.factionCard(FactionCardType.NEUTRAL, 1));
            } else if (lv % 4 == 0) {
                tier.free.add(PassReward.draw(1));
            } else {
                tier.free.add(PassReward.coin(90 + lv * 3));
            }

            // 进阶轨（绝不含神话碎片）
            Integer pv = premiumVoucherNodes.get(lv);
            if (pv != null) {
                tier.premium.add(PassReward.voucher(pv));
                if (lv == 50) {
                    tier.premium.add(PassReward.selfSelectCard(2));
                    tier.premium.add(PassReward.draw(6));
                    tier.premium.add(PassReward.coin(1200));
                } else if (lv == 25) {
                    tier.premium.add(PassReward.selfSelectCard(1));
                    tier.premium.add(PassReward.draw(3));
                } else if (lv % 10 == 0) {
                    tier.premium.add(PassReward.draw(3));
                    tier.premium.add(PassReward.coin(400));
                } else {
                    tier.premium.add(PassReward.coin(220 + lv * 5));
                }
            } else if (lv == 1) {
                tier.premium.add(PassReward.factionCard(FactionCardType.KILLER, 1));
                tier.premium.add(PassReward.draw(2));
            } else if (lv == 8 || lv == 22 || lv == 38) {
                tier.premium.add(PassReward.factionCard(FactionCardType.KILLER, 1));
            } else if (lv == 14 || lv == 34) {
                tier.premium.add(PassReward.selfSelectCard(1));
            } else if (lv % 3 == 0) {
                tier.premium.add(PassReward.draw(2));
                tier.premium.add(PassReward.coin(180 + lv * 4));
            } else if (lv % 2 == 0) {
                tier.premium.add(PassReward.draw(1));
                tier.premium.add(PassReward.coin(160 + lv * 3));
            } else {
                tier.premium.add(PassReward.coin(200 + lv * 4));
            }

            cfg.tiers.add(tier);
        }

        // 5 大车段三线道岔附加礼
        cfg.segmentBranches = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            cfg.segmentBranches.add(defaultSegmentBranch(i));
        }

        // 密室火漆案卷惊喜加码池
        cfg.dossierBonusPool = new ArrayList<>(defaultDossierBonuses());

        // 每日任务池
        cfg.dailyQuestPool = new ArrayList<>(List.of(
                new QuestTemplate("d_play_2", "准点登车", "完成 2 场有效对局", OBJ_PLAY_MATCH, "", 2, 200, 0, 50),
                new QuestTemplate("d_win_1", "首班凯旋", "赢得 1 场有效对局", OBJ_WIN_MATCH, "", 1, 200, 0, 60),
                new QuestTemplate("d_survive_1", "平安抵站", "存活至对局结束 1 次", OBJ_SURVIVE_MATCH, "", 1, 200, 0, 50),
                new QuestTemplate("d_task_3", "乘务值守", "累计完成 3 个局内列车任务", OBJ_COMPLETE_TRAIN_TASK, "", 3, 200, 0, 60),
                new QuestTemplate("d_kill_1", "精准裁决", "完成 1 次有效阵营击杀", OBJ_VALID_KILL, "", 1, 200, 0, 60),
                new QuestTemplate("d_meeting_2", "车厢听证", "参与报告、摇铃或投票 2 次", OBJ_REPORT_OR_MEETING, "", 2, 200, 0, 40)
        ));

        // 每周任务池
        cfg.weeklyQuestPool = new ArrayList<>(List.of(
                new QuestTemplate("w_play_10", "周度常客", "累计完成 10 场有效对局", OBJ_PLAY_MATCH, "", 10, 450, 0, 150),
                new QuestTemplate("w_win_4", "常胜车厢", "累计赢得 4 场有效对局", OBJ_WIN_MATCH, "", 4, 450, 0, 180),
                new QuestTemplate("w_task_15", "铁道勤务", "累计完成 15 个局内列车任务", OBJ_COMPLETE_TRAIN_TASK, "", 15, 450, 0, 160),
                new QuestTemplate("w_kill_6", "冷静猎手", "完成 6 次有效阵营击杀", OBJ_VALID_KILL, "", 6, 450, 0, 180),
                new QuestTemplate("w_survive_5", "夜行幸存", "累计存活至结算 5 次", OBJ_SURVIVE_MATCH, "", 5, 450, 0, 150),
                new QuestTemplate("w_civ_3", "头等乘客", "以平民阵营完成 3 场对局", OBJ_PLAY_FACTION, "civilian", 3, 450, 0, 140),
                new QuestTemplate("w_mvp_2", "全场焦点", "在有效对局中获得 2 次 MVP", OBJ_EARN_MVP, "", 2, 450, 0, 200)
        ));

        // 赛季挑战（全赛季常驻，共 100 曜金券）
        cfg.seasonQuests = new ArrayList<>(List.of(
                new QuestTemplate("s_play_40", "横跨星轨", "本赛季累计完成 40 场有效对局", OBJ_PLAY_MATCH, "", 40, 1000, 20, 300),
                new QuestTemplate("s_win_20", "首席乘务", "本赛季累计获得 20 场胜利", OBJ_WIN_MATCH, "", 20, 1200, 20, 400),
                new QuestTemplate("s_task_80", "列车维修师", "本赛季累计完成 80 个局内列车任务", OBJ_COMPLETE_TRAIN_TASK, "", 80, 1000, 15, 300),
                new QuestTemplate("s_kill_25", "暗夜仲裁", "本赛季累计完成 25 次有效阵营击杀", OBJ_VALID_KILL, "", 25, 1000, 15, 350),
                new QuestTemplate("s_survive_20", "长夜守望", "本赛季累计存活至结算 20 次", OBJ_SURVIVE_MATCH, "", 20, 900, 15, 300),
                new QuestTemplate("s_mvp_8", "午夜之星", "本赛季累计获得 8 次有效对局 MVP", OBJ_EARN_MVP, "", 8, 1200, 15, 500)
        ));

        // 赛季兑换阁样例（彻底不含神话碎片）
        ExchangeOffer offer1 = new ExchangeOffer();
        offer1.id = "ex_self_select_pack";
        offer1.name = "特快自选职业卡礼盒";
        offer1.description = "内含 2 张自选职业卡，赛季限兑 3 次";
        offer1.costVouchers = 120;
        offer1.limitPerPlayer = 3;
        offer1.requireLevel = 10;
        offer1.requirePremium = false;
        offer1.rewards.add(PassReward.selfSelectCard(2));

        ExchangeOffer offer2 = new ExchangeOffer();
        offer2.id = "ex_midnight_draws";
        offer2.name = "午夜十连抽奖券";
        offer2.description = "一次性获得 10 次午夜轮盘抽奖机会";
        offer2.costVouchers = 150;
        offer2.limitPerPlayer = 3;
        offer2.requireLevel = 15;
        offer2.requirePremium = false;
        offer2.rewards.add(PassReward.draw(10));

        ExchangeOffer offer3 = new ExchangeOffer();
        offer3.id = "ex_express_treasury";
        offer3.name = "头等金库补给箱";
        offer3.description = "1500 场外金币 + 3 次午夜抽奖，赛季限兑 3 次";
        offer3.costVouchers = 110;
        offer3.limitPerPlayer = 3;
        offer3.requireLevel = 5;
        offer3.requirePremium = false;
        offer3.rewards.add(PassReward.coin(1500));
        offer3.rewards.add(PassReward.draw(3));

        ExchangeOffer offer4 = new ExchangeOffer();
        offer4.id = "ex_first_class_cards";
        offer4.name = "头等舱全阵营卡套组";
        offer4.description = "杀手/平民/中立阵营卡各 1 张 + 500 金币（需进阶轨）";
        offer4.costVouchers = 100;
        offer4.limitPerPlayer = 2;
        offer4.requireLevel = 25;
        offer4.requirePremium = true;
        offer4.rewards.add(PassReward.factionCard(FactionCardType.KILLER, 1));
        offer4.rewards.add(PassReward.factionCard(FactionCardType.CIVILIAN, 1));
        offer4.rewards.add(PassReward.factionCard(FactionCardType.NEUTRAL, 1));
        offer4.rewards.add(PassReward.coin(500));

        cfg.exchangeShop = new ArrayList<>(List.of(offer1, offer2, offer3, offer4));
        return cfg.normalized();
    }

    public record SeasonSummary(String seasonId, String title, String startAt, String endAt, int maxLevel, boolean active) {
    }

    public static List<BattlePassSeasonConfig> sortByStartTime(List<BattlePassSeasonConfig> list) {
        List<BattlePassSeasonConfig> copy = new ArrayList<>(list);
        copy.sort(Comparator.comparingLong(BattlePassSeasonConfig::startEpochMs)
                .thenComparing(s -> s.seasonId == null ? "" : s.seasonId));
        return copy;
    }
}
