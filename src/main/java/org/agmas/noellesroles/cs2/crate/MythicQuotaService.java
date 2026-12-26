package org.agmas.noellesroles.cs2.crate;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Optional;

/**
 * 开箱 1% 当期神话饰品每周配额服务接口。
 * <p>
 * 负责管理当期神话饰品池、每周产出配额、自动按 ISO 自然周重置及开箱概率判定。
 * </p>
 */
public interface MythicQuotaService {

    /** 每次开箱触发当期神话饰品的概率（默认 1% = 0.01） */
    double dropChance();

    /** 本周神话饰品最大全服产出配额 */
    int weeklyQuota();

    /** 本周已产出次数 */
    int usedThisWeek();

    /** 当前 ISO 周标识（如 {@code 2026-W52}） */
    String currentWeekKey();

    /** 当期神话饰品池（物品完整 ID 列表，如 {@code knife/knife_sushuikunai}、{@code hat/...}） */
    List<String> currentPool();

    /**
     * 在开箱时按 1% 概率尝试抽取当期神话饰品并扣减本周配额。
     * <p>配额已满或当期池为空时返回 {@link Optional#empty()}。</p>
     */
    Optional<String> tryRollMythicBonus(ServerPlayer player, RandomSource random);

    /**
     * 管理员更新每周配额与当期神话饰品池（立即持久化生效）。
     *
     * @param weeklyQuota 新的每周配额（>= 0）
     * @param resetUsed   是否将本周已出次数清零
     * @param poolIds     新的当期神话饰品 ID 列表
     */
    void updateConfig(int weeklyQuota, boolean resetUsed, List<String> poolIds);

    /**
     * 重新从磁盘加载配置。
     */
    void reload();
}
