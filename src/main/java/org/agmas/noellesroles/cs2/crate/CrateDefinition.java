package org.agmas.noellesroles.cs2.crate;

import net.minecraft.world.item.Item;
import org.agmas.noellesroles.cs2.CS2BoxConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * 补给箱统一契约接口。
 * <p>
 * 定义单个箱子的唯一 ID、显示名称、严格一对一绑定的钥匙 ID 与显示名、
 * 主品质、视觉强调色、默认商城上架策略及动态奖池提供器。
 * </p>
 */
public interface CrateDefinition {

    /** 箱子唯一 ID（如 {@code wooden_crate}） */
    String id();

    /** 箱子中文显示名称（如 {@code 木质箱子}） */
    String displayName();

    /** 严格一对一绑定的钥匙 ID（如 {@code wooden_key}） */
    String keyId();

    /** 配套钥匙中文显示名称（如 {@code 木质钥匙}） */
    String keyDisplayName();

    /** 箱子主品质索引（0=普通..5=神话） */
    int primaryQuality();

    /** 仓库/商店/弹窗中用于标识箱子的 ARGB 主题色 */
    int accentColor();

    /** 仓库/商店/弹窗中展示的箱子图标（对应 MC 原版方块/物品） */
    Item boxIcon();

    /** 仓库/商店/弹窗中展示的配套钥匙图标（对应 MC 原版矿物/物品） */
    Item keyIcon();

    /** 默认商城是否上架该箱子与钥匙 */
    boolean defaultShopPurchasable();

    /** 默认商城箱子售价（仅当 {@link #defaultShopPurchasable()} 为 true 时启用） */
    int defaultBoxShopPrice();

    /** 默认商城钥匙售价（仅当 {@link #defaultShopPurchasable()} 为 true 时启用） */
    int defaultKeyShopPrice();

    /** 默认快速出售价格 */
    int defaultSellPrice();

    /** 开启该箱子时是否发放 1 枚神话碎片（音乐盒箱子与贴纸箱子不发放） */
    default boolean grantsMythicShardOnOpen() {
        return true;
    }

    /** 开启该箱子时是否参与额外 1% 当期神话饰品池（红石箱子自带专属神话池，不参与） */
    default boolean supportsMythicBonusPool() {
        return true;
    }

    /** 动态奖池提供器 */
    CratePoolProvider poolProvider();

    /**
     * 将当前箱子定义编译为 {@link CS2BoxConfig}（概率严格归一化，总和恒为 1.0）。
     */
    default CS2BoxConfig toBoxConfig() {
        List<CrateRewardEntry> entries = poolProvider().resolveEntries();
        @SuppressWarnings("unchecked")
        List<String>[] buckets = new List[6];
        double[] weights = new double[6];
        for (int i = 0; i < 6; i++) {
            buckets[i] = new ArrayList<>();
        }
        double totalWeight = 0.0;
        for (CrateRewardEntry entry : entries) {
            int q = Math.max(0, Math.min(5, entry.quality()));
            buckets[q].add(entry.rewardId());
            weights[q] += entry.weight();
            totalWeight += entry.weight();
        }
        double[] probs = new double[6];
        if (totalWeight > 0.0) {
            for (int i = 0; i < 6; i++) {
                probs[i] = weights[i] / totalWeight;
            }
        }
        return new CS2BoxConfig(
                id(),
                displayName(),
                keyId(),
                probs[0], probs[1], probs[2], probs[3], probs[4], probs[5],
                buckets[0], buckets[1], buckets[2], buckets[3], buckets[4], buckets[5]);
    }
}
