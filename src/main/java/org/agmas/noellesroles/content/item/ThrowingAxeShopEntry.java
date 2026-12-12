package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

/**
 * 飞斧的动态商店条目（强盗专属）。
 *
 * <ul>
 * <li>首次购买价格为 {@link SREConfig#knifePrice}（默认 130 金币）；</li>
 * <li>首次购买后，为后续购买挂上 {@link #DISCOUNT_PERCENT}% 折扣（减价 30%，即 7 折 ≈ 91 金币），
 * 写入玩家的 {@link DynamicShopComponent}。</li>
 * </ul>
 */
public class ThrowingAxeShopEntry extends ShopEntry {
    /** 二次及以后的折扣百分比（30 = 降价 30%）。 */
    public static final int DISCOUNT_PERCENT = 30;

    public ThrowingAxeShopEntry() {
        super(ModItems.THROWING_AXE.getDefaultInstance(), SREConfig.instance().knifePrice, ShopEntry.Type.WEAPON);
    }

    @Override
    public boolean onBuy(@NotNull Player player) {
        boolean success = super.onBuy(player);
        if (success) {
            applyRepurchaseDiscount(player);
        }
        return success;
    }

    /**
     * 首次购买后为后续购买挂上折扣。 / After the first purchase, attach the discount for later buys.
     */
    private void applyRepurchaseDiscount(@NotNull Player player) {
        DynamicShopComponent dynamicShop = DynamicShopComponent.KEY.get(player);
        ResourceLocation axeId = DynamicShopComponent.itemId(this.stack());
        if (dynamicShop.getPurchaseCount(axeId) == 0) {
            dynamicShop.setPercentDiscount(axeId, DISCOUNT_PERCENT);
        }
        dynamicShop.recordPurchase(axeId);
    }
}
