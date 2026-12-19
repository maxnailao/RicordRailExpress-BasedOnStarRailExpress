package io.wifi.starrailexpress.client.util;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.init.RoleShopHandler;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Builds the client-side index used to show which roles sell or start with an item. */
public final class ShopItemTooltipIndex {
    private record IndexKey(Item item, @Nullable String variant) {}

    private static long builtVersion = -1;
    private static Map<IndexKey, List<SRERole>> shopRolesByKey = Map.of();
    private static Map<IndexKey, List<SRERole>> startRolesByKey = Map.of();

    private ShopItemTooltipIndex() {}

    public static List<SRERole> rolesFor(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.is(Items.AIR)) return List.of();
        ensureBuilt();
        return shopRolesByKey.getOrDefault(keyOf(stack), List.of());
    }

    public static List<SRERole> startingRolesFor(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.is(Items.AIR)) return List.of();
        ensureBuilt();
        return startRolesByKey.getOrDefault(keyOf(stack), List.of());
    }

    public static List<SRERole> rolesFor(Item item) {
        if (item == null || item == Items.AIR) return List.of();
        ensureBuilt();
        return shopRolesByKey.getOrDefault(new IndexKey(item, null), List.of());
    }

    public static List<SRERole> startingRolesFor(Item item) {
        if (item == null || item == Items.AIR) return List.of();
        ensureBuilt();
        return startRolesByKey.getOrDefault(new IndexKey(item, null), List.of());
    }

    private static IndexKey keyOf(ItemStack stack) {
        return new IndexKey(stack.getItem(), TaczXm20Compat.getTaczVariantKey(stack));
    }

    private static void ensureBuilt() {
        long version = RoleShopHandler.shopVersion;
        if (builtVersion == version && (!shopRolesByKey.isEmpty() || !startRolesByKey.isEmpty())) return;
        Map<IndexKey, List<SRERole>> shops = new HashMap<>();
        Map<IndexKey, List<SRERole>> starts = new HashMap<>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role == null) continue;
            try {
                List<ShopEntry> entries = ShopContent.getShopEntries(role.identifier());
                if (entries != null) for (ShopEntry entry : entries) {
                    if (entry != null) add(shops, entry.stack(), role);
                }
            } catch (Exception ignored) {}
            try {
                List<ItemStack> items = RoleInitialItems.getInitialItemsForRole(role);
                if (items != null) for (ItemStack stack : items) add(starts, stack, role);
            } catch (Exception ignored) {}
        }
        sort(shops);
        sort(starts);
        shopRolesByKey = shops;
        startRolesByKey = starts;
        builtVersion = version;
    }

    private static void add(Map<IndexKey, List<SRERole>> index, ItemStack stack, SRERole role) {
        if (stack == null || stack.isEmpty() || stack.is(Items.AIR) || stack.is(Items.BARRIER)) return;
        List<SRERole> roles = index.computeIfAbsent(keyOf(stack), ignored -> new ArrayList<>());
        if (!roles.contains(role)) roles.add(role);
    }

    private static void sort(Map<IndexKey, List<SRERole>> index) {
        Comparator<SRERole> comparator = Comparator.comparing(role -> RoleUtils.getRoleName(role).getString(), String.CASE_INSENSITIVE_ORDER);
        index.values().forEach(list -> list.sort(comparator));
    }
}
