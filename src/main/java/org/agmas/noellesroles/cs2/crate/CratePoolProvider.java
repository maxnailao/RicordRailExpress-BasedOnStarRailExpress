package org.agmas.noellesroles.cs2.crate;

import java.util.List;

/**
 * 箱子奖池提供器接口。
 * <p>
 * 延迟从皮肤/音乐盒/贴纸注册表动态构建奖池，避免静态 JSON 与游戏内注册表脱节。
 * </p>
 */
@FunctionalInterface
public interface CratePoolProvider {

    /**
     * 构建当前箱子的全部可用奖励条目。
     */
    List<CrateRewardEntry> resolveEntries();
}
