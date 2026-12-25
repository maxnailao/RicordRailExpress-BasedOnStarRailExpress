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
 * 单个赛季的完整通行证定义（落盘于 {@code config/sre_pass/seasons/<seasonId>.json}）。
 * 服务端/客户端共用，无任何客户端类依赖。
 */
public final class BattlePassSeasonConfig {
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

    public String seasonId = "s1_midnight_express";
    public String title = "第一赛季 · 午夜特快";
    public String subtitle = "曜石黄铜启程篇";
    /** 主题强调色十六进制（如 #D4AF37） */
    public String accentColor = "#D4AF37";
    /** 开始时间（ISO-8601 或 yyyy-MM-dd，留空表示不限开始时间） */
    public String startAt = "";
    /** 结束时间（ISO-8601 或 yyyy-MM-dd，留空表示不自动过期） */
    public String endAt = "";
    /** 总级数（默认 50） */
    public int maxLevel = 50;
    /** 默认每级所需经验（默认 1000） */
    public int xpPerLevel = 1000;
    /** 解锁进阶轨所需曜金券数量（默认 600） */
    public int premiumPriceVouchers = 600;

    public OverflowConfig overflow = new OverflowConfig();
    public WeeklyMilestoneConfig weeklyMilestone = new WeeklyMilestoneConfig();
    public List<TierConfig> tiers = new ArrayList<>();
    public List<QuestTemplate> dailyQuestPool = new ArrayList<>();
    public List<QuestTemplate> weeklyQuestPool = new ArrayList<>();
    public List<QuestTemplate> seasonQuests = new ArrayList<>();
    public List<ExchangeOffer> exchangeShop = new ArrayList<>();

    public static final class OverflowConfig {
        public boolean enabled = true;
        /** 满级后每满多少经验可领 1 次循环补给包 */
        public int xpStep = 1000;
        /** 单赛季最多可领循环次数（0 表示无上限） */
        public int maxClaims = 30;
        /** 基础循环补给包奖励 */
        public List<PassReward> baseRewards = new ArrayList<>();
        /** 每逢第 5 轮额外追加的奖励（如曜金券） */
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
        /** 本周完成几个周常任务即可领取周常活跃礼 */
        public int requiredWeeklyCount = 4;
        /** 额外赠送的通行证经验 */
        public int bonusXp = 500;
        /** 周常活跃礼奖励（默认 25 曜金券） */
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

    public static final class TierConfig {
        public int level = 1;
        /** 是否作为大里程碑加宽高亮展示 */
        public boolean milestone = false;
        public List<PassReward> free = new ArrayList<>();
        public List<PassReward> premium = new ArrayList<>();

        public TierConfig() {
        }

        public TierConfig(int level, boolean milestone) {
            this.level = level;
            this.milestone = milestone;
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
        /** 可选子键，如 PLAY_FACTION 时的 killer / civilian / neutral */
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
        /** 每名玩家本赛季限购次数（0 表示不限） */
        public int limitPerPlayer = 1;
        /** 最低通行证等级要求（0 表示无要求） */
        public int requireLevel = 0;
        /** 是否要求已解锁当期进阶轨 */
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
                rebuilt.add(new TierConfig(lv, lv % 10 == 0 || lv == maxLevel));
            }
        }
        tiers = rebuilt;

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

    /** 根据累计赛季总经验计算当前通行证等级（0..maxLevel）。 */
    public int levelForTotalXp(int totalSeasonXp) {
        if (totalSeasonXp <= 0) return 0;
        return Math.min(maxLevel, totalSeasonXp / Math.max(100, xpPerLevel));
    }

    /** 当前等级内的经验进度（0..xpPerLevel-1；满级后返回循环包内进度）。 */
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

    /** 当前进度条分母（未满级为 xpPerLevel，满级为 overflow.xpStep）。 */
    public int xpStepDenominator(int totalSeasonXp) {
        int maxBaseXp = maxLevel * Math.max(100, xpPerLevel);
        if (totalSeasonXp < maxBaseXp || overflow == null || !overflow.enabled) {
            return Math.max(100, xpPerLevel);
        }
        return Math.max(100, overflow.xpStep);
    }

    /** 根据累计赛季总经验计算已解锁的满级循环里程总次数。 */
    public int overflowEarnedForTotalXp(int totalSeasonXp) {
        if (overflow == null || !overflow.enabled) return 0;
        int maxBaseXp = maxLevel * Math.max(100, xpPerLevel);
        if (totalSeasonXp <= maxBaseXp) return 0;
        int raw = (totalSeasonXp - maxBaseXp) / Math.max(100, overflow.xpStep);
        return overflow.maxClaims > 0 ? Math.min(overflow.maxClaims, raw) : raw;
    }

    /** 获取第 roundIndex（从 1 开始）次满级循环补给包的全部奖励。 */
    public List<PassReward> rewardsForOverflowRound(int roundIndex) {
        List<PassReward> out = new ArrayList<>();
        if (overflow == null) return out;
        for (PassReward r : overflow.baseRewards) {
            out.add(r.copy());
        }
        if (roundIndex > 0 && roundIndex % 5 == 0) {
            for (PassReward r : overflow.everyFifthBonusRewards) {
                out.add(r.copy());
            }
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

    /** 解析起始时间毫秒（未填或解析失败返回 0）。 */
    public long startEpochMs() {
        return parseTimeMs(startAt, false);
    }

    /** 解析结束时间毫秒（未填或解析失败返回 0）。 */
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
            if (hex.length() == 6) {
                return 0xFF000000 | Integer.parseInt(hex, 16);
            }
            if (hex.length() == 8) {
                return (int) Long.parseLong(hex, 16);
            }
        } catch (Exception ignored) {
        }
        return 0xFFD4AF37;
    }

    /** 全面配置校验，返回全部中文错误列表（空列表代表通过）。 */
    public List<String> validate() {
        normalized();
        List<String> errors = new ArrayList<>();
        if (seasonId.isEmpty()) errors.add("赛季 ID 不能为空");
        if (title.isBlank()) errors.add("赛季名称不能为空");
        long s = startEpochMs();
        long e = endEpochMs();
        if (!startAt.isBlank() && s <= 0L) errors.add("开始时间格式无效（推荐 yyyy-MM-dd 或 ISO-8601）");
        if (!endAt.isBlank() && e <= 0L) errors.add("结束时间格式无效（推荐 yyyy-MM-dd 或 ISO-8601）");
        if (s > 0L && e > 0L && e <= s) errors.add("结束时间必须晚于开始时间");

        for (TierConfig tier : tiers) {
            for (PassReward r : tier.free) {
                String err = r.validate();
                if (err != null) errors.add("Lv." + tier.level + " 免费轨：" + err);
            }
            for (PassReward r : tier.premium) {
                String err = r.validate();
                if (err != null) errors.add("Lv." + tier.level + " 进阶轨：" + err);
            }
        }
        for (PassReward r : overflow.baseRewards) {
            String err = r.validate();
            if (err != null) errors.add("满级循环基础奖励：" + err);
        }
        for (PassReward r : overflow.everyFifthBonusRewards) {
            String err = r.validate();
            if (err != null) errors.add("满级循环每5轮追加奖励：" + err);
        }
        for (PassReward r : weeklyMilestone.rewards) {
            String err = r.validate();
            if (err != null) errors.add("周常活跃里程碑奖励：" + err);
        }
        for (ExchangeOffer offer : exchangeShop) {
            if (offer.rewards.isEmpty()) {
                errors.add("兑换阁商品「" + offer.name + "」至少需要 1 项奖励");
            }
            for (PassReward r : offer.rewards) {
                String err = r.validate();
                if (err != null) errors.add("兑换阁「" + offer.name + "」：" + err);
            }
        }
        return errors;
    }

    private static long parseTimeMs(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) return 0L;
        String t = raw.trim();
        try {
            return OffsetDateTime.parse(t).toInstant().toEpochMilli();
        } catch (Exception ignored) {
        }
        try {
            return Instant.parse(t).toEpochMilli();
        } catch (Exception ignored) {
        }
        try {
            LocalDate d = LocalDate.parse(t, DateTimeFormatter.ISO_LOCAL_DATE);
            ZonedDateTime zdt = endOfDay
                    ? d.atTime(23, 59, 59).atZone(ZoneId.systemDefault())
                    : d.atStartOfDay(ZoneId.systemDefault());
            return zdt.toInstant().toEpochMilli();
        } catch (Exception ignored) {
        }
        return 0L;
    }

    /** 任务目标类型的中文显示名。 */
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

    // ====================== 一键生成标准 50 级赛季骨架 ======================

    /**
     * 生成一套数值完全对齐设计规范的标准 50 级赛季骨架：
     * <ul>
     *     <li>进阶轨解锁价 600 曜金券；</li>
     *     <li>免费轨合计返还 200 曜金券（Lv.10/20/30/40/50 各 40）；</li>
     *     <li>进阶轨合计回血 500 曜金券（双轨打满共返 700，支持续杯 + 100 盈余）；</li>
     *     <li>附带完整每日/每周/赛季任务池、周常活跃礼、满级循环包与赛季兑换阁样例。</li>
     * </ul>
     */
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

        // 满级循环里程
        cfg.overflow = new OverflowConfig();
        cfg.overflow.enabled = true;
        cfg.overflow.xpStep = 1000;
        cfg.overflow.maxClaims = 30;
        cfg.overflow.baseRewards.add(PassReward.coin(150));
        cfg.overflow.baseRewards.add(PassReward.draw(1));
        cfg.overflow.everyFifthBonusRewards.add(PassReward.voucher(15));
        cfg.overflow.everyFifthBonusRewards.add(PassReward.shard(5));

        // 周常活跃里程碑
        cfg.weeklyMilestone = new WeeklyMilestoneConfig();
        cfg.weeklyMilestone.requiredWeeklyCount = 4;
        cfg.weeklyMilestone.bonusXp = 500;
        cfg.weeklyMilestone.rewards.add(PassReward.voucher(25));

        // 50 级双轨阶梯（免费轨返 200 曜金券，进阶轨返 500 曜金券）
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
            boolean milestone = (lv % 10 == 0 || lv == 1 || lv == 25 || lv == 50);
            TierConfig tier = new TierConfig(lv, milestone);

            // 免费轨
            if (lv % 10 == 0) {
                tier.free.add(PassReward.voucher(40));
                if (lv == 50) {
                    tier.free.add(PassReward.selfSelectCard(1));
                    tier.free.add(PassReward.draw(3));
                } else {
                    tier.free.add(PassReward.draw(1));
                }
            } else if (lv % 5 == 0) {
                tier.free.add(PassReward.draw(1));
                tier.free.add(PassReward.coin(120 + lv * 4));
            } else if (lv == 3 || lv == 17 || lv == 33) {
                tier.free.add(PassReward.factionCard(FactionCardType.CIVILIAN, 1));
            } else if (lv == 12 || lv == 28 || lv == 42) {
                tier.free.add(PassReward.factionCard(FactionCardType.NEUTRAL, 1));
            } else if (lv % 4 == 0) {
                tier.free.add(PassReward.shard(5));
            } else {
                tier.free.add(PassReward.coin(80 + lv * 3));
            }

            // 进阶轨
            Integer pv = premiumVoucherNodes.get(lv);
            if (pv != null) {
                tier.premium.add(PassReward.voucher(pv));
                if (lv == 50) {
                    tier.premium.add(PassReward.selfSelectCard(2));
                    tier.premium.add(PassReward.shard(45));
                    tier.premium.add(PassReward.draw(5));
                } else if (lv == 25) {
                    tier.premium.add(PassReward.selfSelectCard(1));
                    tier.premium.add(PassReward.shard(20));
                } else if (lv % 10 == 0) {
                    tier.premium.add(PassReward.draw(2));
                    tier.premium.add(PassReward.shard(15));
                } else {
                    tier.premium.add(PassReward.coin(200 + lv * 5));
                }
            } else if (lv == 1) {
                tier.premium.add(PassReward.factionCard(FactionCardType.KILLER, 1));
                tier.premium.add(PassReward.draw(2));
            } else if (lv == 8 || lv == 22 || lv == 38) {
                tier.premium.add(PassReward.factionCard(FactionCardType.KILLER, 1));
            } else if (lv == 14 || lv == 34) {
                tier.premium.add(PassReward.selfSelectCard(1));
            } else if (lv % 3 == 0) {
                tier.premium.add(PassReward.draw(1));
                tier.premium.add(PassReward.coin(150 + lv * 4));
            } else if (lv % 2 == 0) {
                tier.premium.add(PassReward.shard(8));
            } else {
                tier.premium.add(PassReward.coin(180 + lv * 4));
            }

            cfg.tiers.add(tier);
        }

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

        // 赛季兑换阁样例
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
        offer2.id = "ex_mythic_shards_bundle";
        offer2.name = "曜金神话碎片补给";
        offer2.description = "兑换 50 枚神话碎片，助力直购神话外观";
        offer2.costVouchers = 180;
        offer2.limitPerPlayer = 2;
        offer2.requireLevel = 20;
        offer2.requirePremium = false;
        offer2.rewards.add(PassReward.shard(50));

        ExchangeOffer offer3 = new ExchangeOffer();
        offer3.id = "ex_midnight_draws";
        offer3.name = "午夜十连抽奖券";
        offer3.description = "一次性获得 10 次午夜轮盘抽奖机会";
        offer3.costVouchers = 150;
        offer3.limitPerPlayer = 3;
        offer3.requireLevel = 15;
        offer3.requirePremium = false;
        offer3.rewards.add(PassReward.draw(10));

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

    /** 赛季列表简报（用于管理员编辑器左栏展示）。 */
    public record SeasonSummary(String seasonId, String title, String startAt, String endAt, int maxLevel, boolean active) {
    }

    public static List<BattlePassSeasonConfig> sortByStartTime(List<BattlePassSeasonConfig> list) {
        List<BattlePassSeasonConfig> copy = new ArrayList<>(list);
        copy.sort(Comparator.comparingLong(BattlePassSeasonConfig::startEpochMs)
                .thenComparing(s -> s.seasonId == null ? "" : s.seasonId));
        return copy;
    }
}
