package org.agmas.noellesroles.cs2.crate;

/**
 * 箱子奖池中的单条奖励定义。
 *
 * @param rewardId 物品完整 ID（如 {@code knife/knife_cheese}、{@code musicbox/triumph_01}、{@code sticker/xxx}）
 * @param quality  品质索引（0=普通, 1=罕见, 2=稀有, 3=史诗, 4=传说, 5=神话）
 * @param weight   该条目在所属品质桶中的相对权重（默认 1.0）
 */
public record CrateRewardEntry(String rewardId, int quality, double weight) {
    public CrateRewardEntry {
        if (rewardId == null || rewardId.isBlank()) {
            throw new IllegalArgumentException("rewardId must not be blank");
        }
        if (quality < 0 || quality > 5) {
            throw new IllegalArgumentException("quality must be in [0, 5], got " + quality);
        }
        if (weight <= 0.0) {
            weight = 1.0;
        }
    }

    public CrateRewardEntry(String rewardId, int quality) {
        this(rewardId, quality, 1.0);
    }
}
