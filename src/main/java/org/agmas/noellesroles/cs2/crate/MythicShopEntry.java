package org.agmas.noellesroles.cs2.crate;

/**
 * 神话商店单条上架商品记录。
 *
 * @param skinId     物品完整 ID（如 {@code knife/knife_anxing}、{@code hat/hat_ricord_yuhuang}）
 * @param shardPrice 兑换所需神话碎片价格（>= 1）
 */
public record MythicShopEntry(String skinId, int shardPrice) {
    public MythicShopEntry {
        if (skinId == null || skinId.isBlank()) {
            throw new IllegalArgumentException("skinId must not be blank");
        }
        shardPrice = Math.max(1, Math.min(999_999, shardPrice));
    }
}
