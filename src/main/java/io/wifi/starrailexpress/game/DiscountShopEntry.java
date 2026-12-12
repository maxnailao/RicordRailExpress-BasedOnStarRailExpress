package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;

/**
 * 二次及后续购买价格会改变的动态商店条目（正折扣降价、负折扣涨价）。
 */
public class DiscountShopEntry extends ShopEntry {
    /** 是否按照原价计算 discount */
    public boolean discountAsOriginal = false;
    public int discount = 0;
    public int maxDiscountCount = 1;
    public int maxPrice = Integer.MAX_VALUE;
    public int minPrice = 0;

    /**
     * 第二次半价的 ShopEntry
     *
     * @param stack 物品
     * @param price 原价
     */
    public DiscountShopEntry(ItemStack stack, int price) {
        this(stack, price, 50, false, ShopEntry.Type.WEAPON);
    }

    /**
     * 可打折/涨价 ShopEntry
     *
     * @param stack              物品
     * @param price              原价
     * @param discount           打折力度（%），负数表示涨价
     * @param discountAsOriginal 是否按照原价累计打折
     * @param type               物品类型
     */
    public DiscountShopEntry(ItemStack stack, int price, int discount, boolean discountAsOriginal,
            ShopEntry.Type type) {
        super(stack, price, type);
        this.discountAsOriginal = discountAsOriginal;
        this.discount = discount;
    }

    /**
     * 可打折/涨价 ShopEntry
     *
     * @param stack              物品
     * @param price              原价
     * @param discount           打折力度（%），负数表示涨价
     * @param maxDiscountCount   最大变价次数
     * @param discountAsOriginal 是否按照原价累计打折
     * @param type               物品类型
     */
    public DiscountShopEntry(ItemStack stack, int price, int discount, int maxDiscountCount, boolean discountAsOriginal,
            ShopEntry.Type type) {
        this(stack, price, discount, discountAsOriginal, type);
        this.maxDiscountCount = maxDiscountCount;
    }

    public DiscountShopEntry(ItemStack stack, int price, int discount, int maxDiscountCount, int minPrice, int maxPrice,
            boolean discountAsOriginal, ShopEntry.Type type) {
        this(stack, price, discount, maxDiscountCount, discountAsOriginal, type);
        this.minPrice = minPrice;
        this.maxPrice = maxPrice;
    }

    public int minPrice() {
        return minPrice;
    }

    public int maxPrice() {
        return maxPrice;
    }

    public int maxDiscountCount() {
        return maxDiscountCount;
    }

    public int discount() {
        return discount;
    }

    @Override
    public boolean onBuy(@NotNull Player player) {
        boolean durabilityMode = KillerKnifeDurability.isDurabilityModeEnabled(player.level());

        boolean success;
        if (stack().is(TMMItems.KNIFE) && durabilityMode) {
            if (KillerKnifeDurability.refreshDepletedKnives(player)) {
                success = true;
            } else {
                ItemStack fresh = this.stack().copy();
                KillerKnifeDurability.applyFreshDurability(fresh);
                success = RoleUtils.insertStackInFreeSlot(player, fresh);
            }
        } else {
            success = super.onBuy(player);
        }

        if (success) {
            applyPurchaseDiscount(player);
        }
        return success;
    }

    /**
     * 购买后根据已购买次数更新后续价格折扣/加价。
     */
    public void applyPurchaseDiscount(@NotNull Player player) {
        DynamicShopComponent dynamicShop = DynamicShopComponent.KEY.get(player);
        final ResourceLocation stackId = DynamicShopComponent.itemId(this.stack());
        int buyCount = dynamicShop.getPurchaseCount(stackId);
        if (buyCount < maxDiscountCount) {
            try {
                if (discountAsOriginal) {
                    int discountPercent = calcDiscountPercent(buyCount + 1);
                    int truePrice = price() * (100 - discountPercent) / 100;

                    if (truePrice > maxPrice) {
                        discountPercent = ((price() - maxPrice) * 100 / price());
                    } else if (truePrice < minPrice) {
                        discountPercent = ((price() - minPrice) * 100 / price());
                    }
                    dynamicShop.setPercentDiscount(stackId, discountPercent);
                } else {
                    int nowDiscount = calcDiscountPercent(buyCount);
                    int nowPrice = price() * (100 - nowDiscount) / 100;
                    int truePrice = nowPrice * (100 - discount) / 100;

                    if (truePrice > maxPrice) {
                        truePrice = maxPrice;
                    } else if (truePrice < minPrice) {
                        truePrice = minPrice;
                    }
                    int discountPercent = (price() - truePrice) * 100 / price();
                    dynamicShop.setPercentDiscount(stackId, discountPercent);
                }
            } catch (ArithmeticException e) {
                SRE.LOGGER.error(
                        "Error while calc discount! Infomation: Stack {}, Original Price {}, Buy Count {}, Max Discount Count {}, Discount Percent Per {}, Min Price {}, Max Price {}",
                        stackId, price(), buyCount, maxDiscountCount, discount, minPrice, maxPrice, e);
                maxDiscountCount = buyCount;
            }
        }
        dynamicShop.recordPurchase(stackId);
    }

    private int calcDiscountPercent(int buyCount) {
        return buyCount * discount;
    }
}
