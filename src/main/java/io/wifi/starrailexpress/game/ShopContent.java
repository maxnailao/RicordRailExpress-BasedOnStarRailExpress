package io.wifi.starrailexpress.game;

import java.util.function.BiFunction;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ShopContent {
    private static List<ShopEntry> defaultKnifeEntries = new ArrayList<>();

    public static List<ShopEntry> getDefaultKnifeEntries() {
        if (defaultKnifeEntries.isEmpty())
            register();
        return new ArrayList<>(defaultKnifeEntries);
    }

    public static void register() {
        {
            defaultKnifeEntries.clear();
            // 杀手刀使用动态商店条目：murder 模式下带 3 点耐久、可替换耗尽的刀、首购后 -50%。
            // Killer knife uses the dynamic entry: 3 durability in murder modes, replaces
            // depleted
            // knives, and -50% after the first purchase. See KillerKnifeShopEntry /
            // DynamicShopComponent.
            defaultKnifeEntries.add(new KillerKnifeShopEntry(SREConfig.instance().knifePrice));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.REVOLVER.getDefaultInstance(),
                    SREConfig.instance().revolverPrice, ShopEntry.Type.WEAPON));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.GRENADE.getDefaultInstance(),
                    SREConfig.instance().grenadePrice, ShopEntry.Type.WEAPON));

            defaultKnifeEntries.add(new ShopEntry(ModItems.SHORT_SHOTGUN.getDefaultInstance(),
                    SREConfig.instance().shortShotgunPrice, ShopEntry.Type.WEAPON));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.PSYCHO_MODE.getDefaultInstance(),
                    SREConfig.instance().psychoModePrice, ShopEntry.Type.WEAPON) {
                @Override
                public boolean canBuy(@NotNull Player player) {
                    if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) {
                        return false;
                    }
                    return super.canBuy(player);
                }

                @Override
                public boolean onBuy(@NotNull Player player) {
                    if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) {
                        return false;
                    }

                    return SREPlayerShopComponent.usePsychoMode(player);
                }
            });
            // defaultEntries.add(new ShopEntry(TMMItems.POISON_VIAL.getDefaultInstance(),
            // TMMConfig.poisonVialPrice, ShopEntry.Type.POISON));
            // defaultEntries.add(new ShopEntry(TMMItems.SCORPION.getDefaultInstance(),
            // TMMConfig.scorpionPrice, ShopEntry.Type.POISON));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.FIRECRACKER.getDefaultInstance(),
                    SREConfig.instance().firecrackerPrice, ShopEntry.Type.TOOL));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(),
                    SREConfig.instance().lockpickPrice, ShopEntry.Type.TOOL));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(),
                    SREConfig.instance().crowbarPrice, ShopEntry.Type.TOOL));
            defaultKnifeEntries.add(new ShopEntry(TMMItems.BODY_BAG.getDefaultInstance(),
                    SREConfig.instance().bodyBagPrice, ShopEntry.Type.TOOL));

            // defaultKnifeEntries.add(new
            // ShopEntry(TMMItems.MONITOR_BROKEN.getDefaultInstance(),
            // SREConfig.instance().monitorBrokenPrice, ShopEntry.Type.TOOL) {
            // @Override
            // public boolean onBuy(@NotNull Player player) {
            // return SREPlayerShopComponent.useMonitorBroken(player,
            // SREConfig.instance().monitorBrokenDuration * 20);
            // }
            // });
            defaultKnifeEntries.add(new ShopEntry(TMMItems.BLACKOUT.getDefaultInstance(),
                    SREConfig.instance().blackoutPrice, ShopEntry.Type.TOOL) {
                @Override
                public boolean onBuy(@NotNull Player player) {
                    return SREPlayerShopComponent.useBlackout(player);
                }
            });
            defaultKnifeEntries.add(new ShopEntry(new ItemStack(TMMItems.NOTE, 4), SREConfig.instance().notePrice,
                    ShopEntry.Type.TOOL));
        }
    }

    public static ShopEntry getBlackoutShopEntry() {
        return getBlackoutShopEntry(1f);
    }

    /** 杀手关灯，按指定基础价计，每次加价 20%，最多加价 3 次。 */
    public static ShopEntry getBlackoutShopEntry(int basePrice) {
        return getBlackoutShopEntry(basePrice, -20);
    }

    /** 杀手关灯，指定基础价与每次加价幅度（discount 为负表示加价），最多加价 3 次。 */
    public static ShopEntry getBlackoutShopEntry(int basePrice, int discount) {
        return getBlackoutShopEntry(basePrice, discount, 3);
    }

    /** 杀手关灯，每次加价 20%，最多加价 3 次。 */
    public static ShopEntry getBlackoutShopEntry(int basePrice, int discount, int maxDiscountCount) {
        return new DiscountShopEntry(TMMItems.BLACKOUT.getDefaultInstance(),
                basePrice, discount, maxDiscountCount, false,
                ShopEntry.Type.TOOL) {
            @Override
            public boolean onBuy(@NotNull Player player) {
                if (SREPlayerShopComponent.useBlackout(player)) {
                    super.applyPurchaseDiscount(player);
                    return true;
                }
                return false;
            }
        };
    }

    public static ShopEntry getBlackoutShopEntry(float priceModifier) {
        return getBlackoutShopEntry(priceModifier, -20);
    }

    public static ShopEntry getBlackoutShopEntry(float priceModifier, int discount) {
        return getBlackoutShopEntry(priceModifier, discount, 3);
    }

    /** 杀手关灯，按配置价格的倍率计，每次加价 20%，最多加价 3 次。 */
    public static ShopEntry getBlackoutShopEntry(float priceModifier, int discount, int maxDiscountCount) {
        return getBlackoutShopEntry((int) (SREConfig.instance().blackoutPrice * priceModifier), discount,
                maxDiscountCount);
    }

    private record ModifierEntries(SREModifier modifier, BiFunction<ResourceLocation, Player, List<ShopEntry>> entries) {}
    private static final List<ModifierEntries> MODIFIER_ENTRIES = new ArrayList<>();

    public static void registerModifierEntries(SREModifier modifier,
            BiFunction<ResourceLocation, Player, List<ShopEntry>> entries) {
        MODIFIER_ENTRIES.add(new ModifierEntries(modifier, entries));
    }

    public static Map<ResourceLocation, List<ShopEntry>> customEntries = new HashMap<>();

    public static List<ShopEntry> getShopEntries(ResourceLocation role) {
        return getShopEntries(role, null);
    }

    public static List<ShopEntry> getShopEntries(SRERole sreRole, @org.jetbrains.annotations.Nullable Player player) {
        if (sreRole == null) {
            return List.of();
        }
        return getShopEntries(sreRole.identifier(), player);
    }

    public static List<ShopEntry> getShopEntries(ResourceLocation role, @org.jetbrains.annotations.Nullable Player player) {
        SRERole sreRole = TMMRoles.ROLES.get(role);
        if (sreRole == null) {
            return List.of();
        }

        final var shopEntries = sreRole.getShopEntries(player);
        List<ShopEntry> result = List.of();
        if (shopEntries != null) {
            result = shopEntries;
        } else if (customEntries.containsKey(role)) {
            result = customEntries.get(role);
        } else {
            if (sreRole.canUseKiller()) {
                result = getDefaultKnifeEntries();
            }
        }
        if (player != null && !MODIFIER_ENTRIES.isEmpty()) {
            var modifiers = WorldModifierComponent.KEY.get(player.level());
            boolean copied = false;
            for (var hook : MODIFIER_ENTRIES) {
                if (!modifiers.isModifier(player, hook.modifier())) continue;
                var extra = hook.entries().apply(role, player);
                if (extra.isEmpty()) continue;
                if (!copied) {
                    result = new ArrayList<>(result);
                    copied = true;
                }
                result.addAll(extra);
            }
        }
        return result;
    }

    public static ShopEntry createSheriffBulletEntry() {
        return new ShopEntry(ModItems.BULLET.getDefaultInstance(), SREConfig.instance().sheriffBulletPrice,
                ShopEntry.Type.WEAPON) {
            @Override
            public boolean canBuy(@NotNull Player player) {
                int maxCarry = Math.max(0, SREConfig.instance().sheriffBulletMaxCarry);
                return super.canBuy(player) && SREItemUtils.countItem(player, ModItems.BULLET) < maxCarry;
            }
        };
    }
}
