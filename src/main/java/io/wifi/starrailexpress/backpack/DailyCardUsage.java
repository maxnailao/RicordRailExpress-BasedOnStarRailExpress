package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

import java.time.LocalDate;

/**
 * 每人每天的「卡片使用次数」上限。
 *
 * <h2>计数口径</h2>
 * <ul>
 *   <li>阵营卡：<b>每种类型各自独立计数</b>（杀手卡、平民卡、中立卡、狼中卡互不影响）；</li>
 *   <li>自选卡：统一计数；</li>
 *   <li><b>用了没生效不算</b>：选卡占位时先预占 1 次额度，只要最终未生效（主动取消、模式不支持、地图/人数不满足、
 *       名额/阵营预算已满、中途离线或对局终止等任何退卡路径），都会同步调用 {@link #undoSelfSelect} /
 *       {@link #undoFaction} 把当天的已用次数退回。</li>
 * </ul>
 */
public final class DailyCardUsage {

    private DailyCardUsage() {
    }

    /** 今天的日期键（本地时区）。 */
    public static String today() {
        return LocalDate.now().toString();
    }

    /** 当前是否启用了每日卡片使用上限。 */
    public static boolean isLimitEnabled() {
        SREConfig config = SREConfig.HANDLER.instance();
        return config != null && config.enableDailyCardLimit;
    }

    /** 每人每天每种阵营卡的上限（{@code <= 0} 表示不限）。 */
    public static int getFactionLimit() {
        SREConfig config = SREConfig.HANDLER.instance();
        return config == null ? 2 : config.dailyFactionCardLimit;
    }

    /** 每人每天自选职业卡的上限（{@code <= 0} 表示不限）。 */
    public static int getSelfSelectLimit() {
        SREConfig config = SREConfig.HANDLER.instance();
        return config == null ? 2 : config.dailySelfSelectCardLimit;
    }

    /** 若计数属于旧日期则清零。返回是否发生了重置。 */
    public static boolean rolloverIfNeeded(BackpackState state) {
        if (state == null) {
            return false;
        }
        String today = today();
        if (today.equals(state.dailyUsageDay)) {
            return false;
        }
        resetToday(state);
        return true;
    }

    /** 强制将指定背包状态的今日卡片已用次数全部清零（跨天或管理员手动重置调用）。 */
    public static void resetToday(BackpackState state) {
        if (state == null) {
            return;
        }
        state.dailyUsageDay = today();
        if (state.dailyCardUses == null) {
            state.dailyCardUses = new java.util.EnumMap<>(FactionCardType.class);
        }
        state.dailyCardUses.replaceAll((type, count) -> 0);
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                state.dailyCardUses.put(type, 0);
            }
        }
        state.dailySelfSelectUses = 0;
    }

    // ==================== 阵营卡 ====================

    /** 今天该种阵营卡已用张数（已处理跨天重置）。 */
    public static int usedFaction(BackpackState state, FactionCardType type) {
        if (state == null || type == null || type == FactionCardType.NONE) {
            return 0;
        }
        rolloverIfNeeded(state);
        Integer v = state.dailyCardUses == null ? null : state.dailyCardUses.get(type);
        return v == null ? 0 : Math.max(0, v);
    }

    /** 今天该种阵营卡还能用几张（未启用上限或上限 <= 0 时返回 {@link Integer#MAX_VALUE}）。 */
    public static int remainingFaction(BackpackState state, FactionCardType type) {
        if (!isLimitEnabled()) {
            return Integer.MAX_VALUE;
        }
        int limit = getFactionLimit();
        if (limit <= 0) {
            return Integer.MAX_VALUE;
        }
        return Math.max(0, limit - usedFaction(state, type));
    }

    /** 今天该种阵营卡是否已达上限。 */
    public static boolean factionLimitReached(BackpackState state, FactionCardType type) {
        if (!isLimitEnabled()) {
            return false;
        }
        int limit = getFactionLimit();
        return limit > 0 && usedFaction(state, type) >= limit;
    }

    /** 记一次阵营卡使用。 */
    public static void recordFaction(BackpackState state, FactionCardType type) {
        if (state == null || type == null || type == FactionCardType.NONE) {
            return;
        }
        rolloverIfNeeded(state);
        if (state.dailyCardUses == null) {
            state.dailyCardUses = new java.util.EnumMap<>(FactionCardType.class);
        }
        state.dailyCardUses.merge(type, 1, Integer::sum);
    }

    /** 撤销一次阵营卡今日使用（卡片未生效退回或主动取消时调用）。 */
    public static void undoFaction(BackpackState state, FactionCardType type) {
        if (state == null || type == null || type == FactionCardType.NONE) {
            return;
        }
        rolloverIfNeeded(state);
        if (state.dailyCardUses != null) {
            state.dailyCardUses.computeIfPresent(type, (key, count) -> Math.max(0, count - 1));
        }
    }

    // ==================== 自选卡 ====================

    /** 今天已用自选卡张数（已处理跨天重置）。 */
    public static int usedSelfSelect(BackpackState state) {
        if (state == null) {
            return 0;
        }
        rolloverIfNeeded(state);
        return Math.max(0, state.dailySelfSelectUses);
    }

    /** 今天还能用几张自选卡（未启用上限或上限 <= 0 时返回 {@link Integer#MAX_VALUE}）。 */
    public static int remainingSelfSelect(BackpackState state) {
        if (!isLimitEnabled()) {
            return Integer.MAX_VALUE;
        }
        int limit = getSelfSelectLimit();
        if (limit <= 0) {
            return Integer.MAX_VALUE;
        }
        return Math.max(0, limit - usedSelfSelect(state));
    }

    /** 今天自选卡是否已达上限。 */
    public static boolean selfSelectLimitReached(BackpackState state) {
        if (!isLimitEnabled()) {
            return false;
        }
        int limit = getSelfSelectLimit();
        return limit > 0 && usedSelfSelect(state) >= limit;
    }

    /** 记一次自选卡使用。 */
    public static void recordSelfSelect(BackpackState state) {
        if (state == null) {
            return;
        }
        rolloverIfNeeded(state);
        state.dailySelfSelectUses = Math.max(0, state.dailySelfSelectUses) + 1;
    }

    /**
     * 撤销一次自选卡使用（退还卡时调用：没生效不算次数）。
     */
    public static void undoSelfSelect(BackpackState state) {
        if (state == null) {
            return;
        }
        rolloverIfNeeded(state);
        if (state.dailySelfSelectUses > 0) {
            state.dailySelfSelectUses--;
        }
    }
}
