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

    /** 个人每日上限覆盖值：跟随全服配置。 */
    public static final int LIMIT_FOLLOW_GLOBAL = -1;
    /** 个人每日上限覆盖值：不限次数。 */
    public static final int LIMIT_UNLIMITED = -2;

    private DailyCardUsage() {
    }

    /** 规范化个人上限覆盖值：{@code -1} 跟随全服，{@code -2} 不限，{@code 0..99} 每日 N 次。 */
    public static int normalizeOverride(int value) {
        if (value == LIMIT_UNLIMITED) {
            return LIMIT_UNLIMITED;
        }
        if (value < 0) {
            return LIMIT_FOLLOW_GLOBAL;
        }
        return Math.min(99, value);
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

    /** 读取该玩家该种阵营卡的个人上限覆盖值（-1=跟随全服，-2=不限，0..99=每日N次）。 */
    public static int getFactionLimitOverride(BackpackState state, FactionCardType type) {
        if (state == null || type == null || type == FactionCardType.NONE || state.dailyCardLimitOverrides == null) {
            return LIMIT_FOLLOW_GLOBAL;
        }
        Integer v = state.dailyCardLimitOverrides.get(type);
        return v == null ? LIMIT_FOLLOW_GLOBAL : normalizeOverride(v);
    }

    /** 设置该玩家该种阵营卡的个人上限覆盖值。 */
    public static void setFactionLimitOverride(BackpackState state, FactionCardType type, int override) {
        if (state == null || type == null || type == FactionCardType.NONE) {
            return;
        }
        if (state.dailyCardLimitOverrides == null) {
            state.dailyCardLimitOverrides = new java.util.EnumMap<>(FactionCardType.class);
        }
        int norm = normalizeOverride(override);
        if (norm == LIMIT_FOLLOW_GLOBAL) {
            state.dailyCardLimitOverrides.remove(type);
        } else {
            state.dailyCardLimitOverrides.put(type, norm);
        }
    }

    /**
     * 计算该玩家该种阵营卡的实际生效每日上限：
     * {@code -1} 表示不限次数，{@code 0} 表示禁用（0 次/天），{@code 1..99} 表示每日最多 N 次。
     */
    public static int getEffectiveFactionLimit(BackpackState state, FactionCardType type) {
        int ov = getFactionLimitOverride(state, type);
        if (ov == LIMIT_UNLIMITED) {
            return -1;
        }
        if (ov >= 0) {
            return ov;
        }
        if (!isLimitEnabled()) {
            return -1;
        }
        int global = getFactionLimit();
        return global <= 0 ? -1 : global;
    }

    /** 今天该种阵营卡已用张数（已处理跨天重置）。 */
    public static int usedFaction(BackpackState state, FactionCardType type) {
        if (state == null || type == null || type == FactionCardType.NONE) {
            return 0;
        }
        rolloverIfNeeded(state);
        Integer v = state.dailyCardUses == null ? null : state.dailyCardUses.get(type);
        return v == null ? 0 : Math.max(0, v);
    }

    /** 管理员直接设置该玩家今日该种阵营卡已用张数。 */
    public static void setFactionUsed(BackpackState state, FactionCardType type, int used) {
        if (state == null || type == null || type == FactionCardType.NONE) {
            return;
        }
        rolloverIfNeeded(state);
        if (state.dailyCardUses == null) {
            state.dailyCardUses = new java.util.EnumMap<>(FactionCardType.class);
        }
        state.dailyCardUses.put(type, Math.max(0, Math.min(99, used)));
    }

    /** 今天该种阵营卡还能用几张（不限时返回 {@link Integer#MAX_VALUE}）。 */
    public static int remainingFaction(BackpackState state, FactionCardType type) {
        int eff = getEffectiveFactionLimit(state, type);
        if (eff < 0) {
            return Integer.MAX_VALUE;
        }
        return Math.max(0, eff - usedFaction(state, type));
    }

    /** 今天该种阵营卡是否已达上限。 */
    public static boolean factionLimitReached(BackpackState state, FactionCardType type) {
        int eff = getEffectiveFactionLimit(state, type);
        return eff >= 0 && usedFaction(state, type) >= eff;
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

    /** 读取该玩家自选卡的个人上限覆盖值（-1=跟随全服，-2=不限，0..99=每日N次）。 */
    public static int getSelfSelectLimitOverride(BackpackState state) {
        if (state == null || state.dailySelfSelectLimitOverride == null) {
            return LIMIT_FOLLOW_GLOBAL;
        }
        return normalizeOverride(state.dailySelfSelectLimitOverride);
    }

    /** 设置该玩家自选卡的个人上限覆盖值。 */
    public static void setSelfSelectLimitOverride(BackpackState state, int override) {
        if (state == null) {
            return;
        }
        int norm = normalizeOverride(override);
        state.dailySelfSelectLimitOverride = norm == LIMIT_FOLLOW_GLOBAL ? null : norm;
    }

    /** 清除该玩家全部个人每日上限覆盖值（恢复跟随全服配置）。 */
    public static void clearLimitOverrides(BackpackState state) {
        if (state == null) {
            return;
        }
        state.dailySelfSelectLimitOverride = null;
        if (state.dailyCardLimitOverrides != null) {
            state.dailyCardLimitOverrides.clear();
        }
    }

    /**
     * 计算该玩家自选卡的实际生效每日上限：
     * {@code -1} 表示不限次数，{@code 0} 表示禁用（0 次/天），{@code 1..99} 表示每日最多 N 次。
     */
    public static int getEffectiveSelfSelectLimit(BackpackState state) {
        int ov = getSelfSelectLimitOverride(state);
        if (ov == LIMIT_UNLIMITED) {
            return -1;
        }
        if (ov >= 0) {
            return ov;
        }
        if (!isLimitEnabled()) {
            return -1;
        }
        int global = getSelfSelectLimit();
        return global <= 0 ? -1 : global;
    }

    /** 今天已用自选卡张数（已处理跨天重置）。 */
    public static int usedSelfSelect(BackpackState state) {
        if (state == null) {
            return 0;
        }
        rolloverIfNeeded(state);
        return Math.max(0, state.dailySelfSelectUses);
    }

    /** 管理员直接设置该玩家今日自选卡已用张数。 */
    public static void setSelfSelectUsed(BackpackState state, int used) {
        if (state == null) {
            return;
        }
        rolloverIfNeeded(state);
        state.dailySelfSelectUses = Math.max(0, Math.min(99, used));
    }

    /** 今天还能用几张自选卡（不限时返回 {@link Integer#MAX_VALUE}）。 */
    public static int remainingSelfSelect(BackpackState state) {
        int eff = getEffectiveSelfSelectLimit(state);
        if (eff < 0) {
            return Integer.MAX_VALUE;
        }
        return Math.max(0, eff - usedSelfSelect(state));
    }

    /** 今天自选卡是否已达上限。 */
    public static boolean selfSelectLimitReached(BackpackState state) {
        int eff = getEffectiveSelfSelectLimit(state);
        return eff >= 0 && usedSelfSelect(state) >= eff;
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
