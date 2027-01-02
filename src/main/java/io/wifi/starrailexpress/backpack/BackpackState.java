package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

import java.util.EnumMap;
import java.util.Map;

/**
 * 场外背包数据模型（Gson POJO）。卡牌以计数形式存储，复用通行证的 {@link FactionCardType}。
 * 序列化格式与 {@code progression} 分区里的 {@code factionCards} 字节兼容，迁移值可直接搬运。
 */
public final class BackpackState {
    /** 每种职业卡（含自选卡）的默认持有上限（实际生效值以 {@link #getMaxCardsPerType()} 为准）。 */
    public static final int MAX_CARDS_PER_TYPE = 10;

    /**
     * 当前生效的每种职业卡（含自选卡）最大持有上限。
     * {@code <= 0} 表示不限制持有数量。
     */
    public static int getMaxCardsPerType() {
        try {
            io.wifi.starrailexpress.SREConfig cfg = io.wifi.starrailexpress.SREConfig.HANDLER.instance();
            if (cfg != null) {
                return Math.max(0, cfg.maxCardsPerType);
            }
        } catch (Throwable ignored) {
        }
        return MAX_CARDS_PER_TYPE;
    }
    /** 等级奖励只覆盖 1..10 级（第 L 级对应第 L-1 位）。 */
    public static final int LEVEL_REWARD_MASK_ALL = 0x3FF;

    public Map<FactionCardType, Integer> cards = new EnumMap<>(FactionCardType.class);
    /** 一次性「移动」迁移守卫：通行证卡牌已搬入背包后置 true。 */
    public boolean migrated = false;
    /** 自选职业卡数量 */
    public int selfSelectCards = 0;
    // Persist the receipt and unfilled amounts in the same save as the granted cards.
    public String lotteryReceipt = "";
    public Map<FactionCardType, Integer> lotteryReserve = new EnumMap<>(FactionCardType.class);
    public int lotterySelectReserve;

    boolean queueLottery(String receipt, int normal, int big) {
        if (receipt == null || receipt.isBlank() || receipt.equals(lotteryReceipt)
                || normal < 0 || big < 0 || (normal == 0 && big == 0)) return false;
        int each = Math.addExact(normal, Math.multiplyExact(big, 20));
        int select = Math.addExact(lotterySelectReserve, Math.multiplyExact(big, 3));
        var reserve = new EnumMap<FactionCardType, Integer>(FactionCardType.class);
        reserve.putAll(lotteryReserve);
        for (FactionCardType type : new FactionCardType[] {
                FactionCardType.CIVILIAN, FactionCardType.KILLER, FactionCardType.NEUTRAL })
            reserve.merge(type, each, Math::addExact);
        lotteryReserve = reserve;
        lotterySelectReserve = select;
        lotteryReceipt = receipt;
        return true;
    }

    boolean fillLottery(int cap) {
        int limit = cap > 0 ? cap : Integer.MAX_VALUE;
        int select = Math.min(lotterySelectReserve, Math.max(0, limit - selfSelectCards));
        selfSelectCards += select;
        lotterySelectReserve -= select;
        boolean changed = select > 0;
        var entries = lotteryReserve.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            int current = cards.getOrDefault(entry.getKey(), 0);
            int count = Math.min(entry.getValue(), Math.max(0, limit - current));
            if (count <= 0) continue;
            cards.put(entry.getKey(), current + count);
            changed = true;
            if (count == entry.getValue()) entries.remove();
            else entry.setValue(entry.getValue() - count);
        }
        return changed;
    }
    /**
     * 首次登录服务器的时间（epoch ms；{@code 0} = 尚未记录）。
     *
     * <p>用于等级奖励资格判定（2026-12-01 00:00 起首次登录的玩家）。
     * 新玩家首次进服时记录当前时间；老玩家由 MySQL 最早一条数据记录的创建时间回填。
     */
    public long firstJoinAt = 0;
    /**
     * 已领取的等级奖励位图：第 L 级对应 {@code 1 << (L-1)}，只使用 1..10 级。
     */
    public int levelRewardMask = 0;
    /**
     * 「本局首个死亡」累计次数（0/1）。
     *
     * <p>每次成为一局中第一个有效死亡（排除掉线/后室、掉下列车）时 +1，
     * 到 2 时发放杀手卡并清零。
     */
    public int firstDeathCount = 0;
    /** 各阵营卡最近一次成功激活的墙钟时间（epoch ms）。用于同种类使用间隔。 */
    public Map<FactionCardType, Long> cardLastUsedAt = new EnumMap<>(FactionCardType.class);
    /**
     * 各类职业卡的「还需间隔几局」计数（局数制冷却；{@code 0} 表示可用）。
     *
     * <p>只有卡片**真正生效**（开局分配到了对应阵营/职业）才会写入；没生效退卡不写。
     * 每局开始时对参战玩家减 1，因此「生效于第 R 局、计数 2」= 第 R+1、R+2 局不能再买同类卡。
     */
    public Map<FactionCardType, Integer> cardCooldownRounds = new EnumMap<>(FactionCardType.class);
    /**
     * 每日用量所属日期（本地时区 {@code yyyy-MM-dd}）。
     *
     * <p>与下面两个「今日已用」计数配套：读到旧日期就把计数清零，实现跨天自动重置。
     * 用本地日期而不是 UTC —— 玩家体感的"每天"是本地今天。
     */
    public String dailyUsageDay = "";
    /** 当天各阵营卡已用张数（每种独立计数）。 */
    public Map<FactionCardType, Integer> dailyCardUses = new EnumMap<>(FactionCardType.class);
    /** 当天已用自选职业卡张数。 */
    public int dailySelfSelectUses = 0;
    /**
     * 管理员为该玩家单独设置的各阵营卡每日使用上限覆盖值：
     * 未设置或 {@code -1} 表示跟随全服默认；{@code -2} 表示不限次数；{@code 0} 表示禁用；{@code 1..99} 表示每日最多 N 次。
     */
    public Map<FactionCardType, Integer> dailyCardLimitOverrides = new EnumMap<>(FactionCardType.class);
    /**
     * 管理员为该玩家单独设置的自选职业卡每日使用上限覆盖值
     * （{@code null} 或 {@code -1} 跟随全服，{@code -2} 不限，{@code 0} 禁用，{@code 1..99} 每日 N 次）。
     */
    public Integer dailySelfSelectLimitOverride = null;
    /**
     * 本次读取/迁移时裁掉的、超出存储上限的卡牌数（transient：不写入存档）。
     *
     * <p>读取旧存档（超过 10 张）时由 {@link #trimOverflowCards()} 写入，
     * {@code BackpackManager} 读取后负责落库、提示玩家并清零。
     */
    public transient int overflowCardsCleared = 0;
    public long version;

    public static BackpackState createDefault() {
        BackpackState state = new BackpackState();
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                state.cards.put(type, 0);
            }
        }
        return state;
    }

    public BackpackState normalized() {
        if (cards == null) {
            cards = new EnumMap<>(FactionCardType.class);
        }
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                cards.putIfAbsent(type, 0);
            }
        }
        // 钳制负值
        cards.replaceAll((type, count) -> count == null ? 0 : Math.max(0, count));
        selfSelectCards = Math.max(0, selfSelectCards);
        lotterySelectReserve = Math.max(0, lotterySelectReserve);
        if (lotteryReserve == null) lotteryReserve = new EnumMap<>(FactionCardType.class);
        lotteryReserve.values().removeIf(n -> n == null || n <= 0);
        // 旧存档可能超过存储上限：读到就自动裁到上限（见 overflowCardsCleared）
        trimOverflowCards();
        firstJoinAt = Math.max(0L, firstJoinAt);
        levelRewardMask &= LEVEL_REWARD_MASK_ALL;
        firstDeathCount = Math.max(0, Math.min(1, firstDeathCount));
        cardLastUsedAt = normalizeLastUsedAt(cardLastUsedAt);
        if (cardCooldownRounds == null) {
            cardCooldownRounds = new EnumMap<>(FactionCardType.class);
        }
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                cardCooldownRounds.putIfAbsent(type, 0);
            }
        }
        cardCooldownRounds.replaceAll((type, rounds) -> rounds == null ? 0 : Math.max(0, rounds));
        // 每日用量：补全键并钳制负值（跨天重置不在这里做，见 DailyCardUsage）
        if (dailyCardUses == null) {
            dailyCardUses = new EnumMap<>(FactionCardType.class);
        }
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                dailyCardUses.putIfAbsent(type, 0);
            }
        }
        dailyCardUses.replaceAll((type, count) -> count == null ? 0 : Math.max(0, count));
        dailySelfSelectUses = Math.max(0, dailySelfSelectUses);
        if (dailyCardLimitOverrides == null) {
            dailyCardLimitOverrides = new EnumMap<>(FactionCardType.class);
        }
        dailyCardLimitOverrides.entrySet().removeIf(e -> e.getKey() == null || e.getKey() == FactionCardType.NONE
                || e.getValue() == null || e.getValue() == DailyCardUsage.LIMIT_FOLLOW_GLOBAL);
        dailyCardLimitOverrides.replaceAll((type, v) -> DailyCardUsage.normalizeOverride(v));
        if (dailySelfSelectLimitOverride != null) {
            int norm = DailyCardUsage.normalizeOverride(dailySelfSelectLimitOverride);
            dailySelfSelectLimitOverride = norm == DailyCardUsage.LIMIT_FOLLOW_GLOBAL ? null : norm;
        }
        if (dailyUsageDay == null) {
            dailyUsageDay = "";
        }
        return this;
    }

    public long lastUsedAt(FactionCardType type) {
        if (cardLastUsedAt == null || type == null || type == FactionCardType.NONE) {
            return 0L;
        }
        Long value = cardLastUsedAt.get(type);
        return value == null ? 0L : Math.max(0L, value);
    }

    public void markUsed(FactionCardType type, long epochMs) {
        if (type == null || type == FactionCardType.NONE || epochMs <= 0L) {
            return;
        }
        if (cardLastUsedAt == null) {
            cardLastUsedAt = new EnumMap<>(FactionCardType.class);
        }
        cardLastUsedAt.put(type, epochMs);
    }

    /** 该职业卡还差几局才能再次使用；{@code 0} 表示可用。 */
    public int cooldownRounds(FactionCardType type) {
        if (cardCooldownRounds == null || type == null || type == FactionCardType.NONE) {
            return 0;
        }
        Integer value = cardCooldownRounds.get(type);
        return value == null ? 0 : Math.max(0, value);
    }

    /** 写入局数冷却（{@code <=0} 视为清除）。 */
    public void setCooldownRounds(FactionCardType type, int rounds) {
        if (type == null || type == FactionCardType.NONE) {
            return;
        }
        if (cardCooldownRounds == null) {
            cardCooldownRounds = new EnumMap<>(FactionCardType.class);
        }
        cardCooldownRounds.put(type, Math.max(0, rounds));
    }

    /** 每局开始时把冷却减 1，返回是否有变化。 */
    public boolean tickCooldownRounds() {
        if (cardCooldownRounds == null || cardCooldownRounds.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (Map.Entry<FactionCardType, Integer> entry : cardCooldownRounds.entrySet()) {
            int value = entry.getValue() == null ? 0 : entry.getValue();
            if (value > 0) {
                entry.setValue(value - 1);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * 把超出 {@link #MAX_CARDS_PER_TYPE} 的卡牌裁到上限（旧存档 / 迁移合并后可能出现）。
     *
     * <p>裁掉的张数累加进 {@link #overflowCardsCleared}，由管理器负责落库与提示；
     * 幂等，可安全地在 {@link #normalized()} 里重复调用。
     *
     * @return 本次裁掉的张数（0 表示没有超限）
     */
    public int trimOverflowCards() {
        int cap = getMaxCardsPerType();
        if (cap <= 0) {
            return 0;
        }
        int removed = 0;
        if (cards != null) {
            for (FactionCardType type : FactionCardType.values()) {
                if (type == FactionCardType.NONE) {
                    continue;
                }
                Integer raw = cards.get(type);
                int count = raw == null ? 0 : raw;
                if (count > cap) {
                    removed += count - cap;
                    cards.put(type, cap);
                }
            }
        }
        if (selfSelectCards > cap) {
            removed += selfSelectCards - cap;
            selfSelectCards = cap;
        }
        if (removed > 0) {
            this.overflowCardsCleared += removed;
        }
        return removed;
    }

    /** 该等级的奖励是否已领取过（只对 1..10 级有意义）。 */
    public boolean hasLevelReward(int level) {
        return level >= 1 && level <= 10 && (levelRewardMask & (1 << (level - 1))) != 0;
    }

    /** 标记该等级奖励已领取。 */
    public void markLevelReward(int level) {
        if (level >= 1 && level <= 10) {
            levelRewardMask |= 1 << (level - 1);
        }
    }

    public void copyFrom(BackpackState other) {
        this.cards = new EnumMap<>(FactionCardType.class);
        if (other.cards != null) {
            this.cards.putAll(other.cards);
        }
        this.migrated = other.migrated;
        this.selfSelectCards = other.selfSelectCards;
        this.lotteryReceipt = other.lotteryReceipt;
        this.lotterySelectReserve = other.lotterySelectReserve;
        this.lotteryReserve = new EnumMap<>(FactionCardType.class);
        if (other.lotteryReserve != null) this.lotteryReserve.putAll(other.lotteryReserve);
        this.firstJoinAt = other.firstJoinAt;
        this.levelRewardMask = other.levelRewardMask;
        this.firstDeathCount = other.firstDeathCount;
        this.version = other.version;
        this.cardLastUsedAt = new EnumMap<>(FactionCardType.class);
        if (other.cardLastUsedAt != null) this.cardLastUsedAt.putAll(other.cardLastUsedAt);
        this.cardCooldownRounds = new EnumMap<>(FactionCardType.class);
        if (other.cardCooldownRounds != null) this.cardCooldownRounds.putAll(other.cardCooldownRounds);
        this.dailyUsageDay = other.dailyUsageDay;
        this.dailyCardUses = new EnumMap<>(FactionCardType.class);
        if (other.dailyCardUses != null) this.dailyCardUses.putAll(other.dailyCardUses);
        this.dailySelfSelectUses = other.dailySelfSelectUses;
        this.dailyCardLimitOverrides = new EnumMap<>(FactionCardType.class);
        if (other.dailyCardLimitOverrides != null) this.dailyCardLimitOverrides.putAll(other.dailyCardLimitOverrides);
        this.dailySelfSelectLimitOverride = other.dailySelfSelectLimitOverride;
        // 保留「读取旧存档时裁掉了多少张」的统计，供管理器落库/提示
        this.overflowCardsCleared = other.overflowCardsCleared;
        normalized();
    }

    private static Map<FactionCardType, Long> normalizeLastUsedAt(Map<FactionCardType, Long> raw) {
        EnumMap<FactionCardType, Long> used = new EnumMap<>(FactionCardType.class);
        if (raw == null) {
            return used;
        }
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
            FactionCardType type = parseType(entry.getKey());
            if (type == FactionCardType.NONE) {
                continue;
            }
            long epoch = toEpoch(entry.getValue());
            if (epoch > 0L) {
                used.put(type, epoch);
            }
        }
        return used;
    }

    private static FactionCardType parseType(Object key) {
        if (key instanceof FactionCardType type) {
            return type;
        }
        if (key == null) {
            return FactionCardType.NONE;
        }
        return FactionCardType.fromString(String.valueOf(key));
    }

    private static long toEpoch(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return 0L;
    }
}
