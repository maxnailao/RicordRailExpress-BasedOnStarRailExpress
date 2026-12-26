package org.agmas.noellesroles.cs2.crate;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 开箱 1% 当期神话饰品每周配额服务接口（按箱子独立配额制）。
 * <p>
 * 每个箱子每周拥有独立的配额上限与独立的已出次数，跨 ISO 自然周自动全部清零。
 * </p>
 */
public interface MythicQuotaService {

    /** 每次开箱触发当期神话饰品的概率（默认 1% = 0.01） */
    double dropChance();

    /** 指定箱子的本周配额上限 */
    int weeklyQuota(String boxId);

    /** 指定箱子本周已产出次数 */
    int usedThisWeek(String boxId);

    /** 指定箱子本周剩余配额 */
    default int remainingThisWeek(String boxId) {
        return Math.max(0, weeklyQuota(boxId) - usedThisWeek(boxId));
    }

    /** 全部箱子的每周配额映射（按 CrateRegistry 顺序） */
    Map<String, Integer> allCrateQuotas();

    /** 全部箱子本周已出次数映射（按 CrateRegistry 顺序） */
    Map<String, Integer> allCrateUsedThisWeek();

    /** 当前 ISO 周标识（如 {@code 2026-W52}） */
    String currentWeekKey();

    /** 当期神话饰品池（物品完整 ID 列表） */
    List<String> currentPool();

    /**
     * 开启指定箱子时按 1% 概率尝试抽取当期神话饰品并扣减该箱子本周独立配额。
     * <p>该箱子配额已满或当期池为空时返回 {@link Optional#empty()}。</p>
     */
    Optional<String> tryRollMythicBonus(String boxId, ServerPlayer player, RandomSource random);

    /**
     * 管理员批量更新触发概率、各箱子每周配额与当期神话饰品池（立即持久化生效）。
     *
     * @param dropChance  触发概率（0.0 ~ 1.0，例如 0.01 = 1%）
     * @param crateQuotas 各箱子 ID -> 每周配额（>= 0）
     * @param resetUsed   是否将所有箱子本周已出次数清零
     * @param poolIds     新的当期神话饰品 ID 列表
     */
    void updateConfig(double dropChance, Map<String, Integer> crateQuotas, boolean resetUsed, List<String> poolIds);

    /** 兼容旧签名：保留当前触发概率并更新各箱配额与当期池 */
    default void updateConfig(Map<String, Integer> crateQuotas, boolean resetUsed, List<String> poolIds) {
        updateConfig(dropChance(), crateQuotas, resetUsed, poolIds);
    }

    /** 重新从磁盘加载配置 */
    void reload();
}
