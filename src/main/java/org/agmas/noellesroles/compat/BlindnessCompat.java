package org.agmas.noellesroles.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;

/**
 * 失明症模组兼容桥：所有对 blindness 类的引用均严格隔离在内部类 {@link Impl} 中懒加载，
 * 并带有异常熔断兜底，保证未安装 blindness 模组（或其版本/前置缺失）时游戏正常启动与运行，
 * 仅盲人角色的失明视线与导盲杖不生效。
 */
public final class BlindnessCompat {
    private static final boolean MOD_PRESENT = FabricLoader.getInstance().isModLoaded("blindness");
    private static volatile boolean broken = false;

    private BlindnessCompat() {}

    public static boolean isLoaded() {
        return MOD_PRESENT && !broken;
    }

    public static void setBlind(Player player, boolean blind) {
        if (!isLoaded() || player == null) return;
        try {
            Impl.setBlind(player, blind);
        } catch (Throwable t) {
            markBroken("setBlind", t);
        }
    }

    public static boolean isBlind(Player player) {
        if (!isLoaded() || player == null) return false;
        try {
            return Impl.isBlind(player);
        } catch (Throwable t) {
            markBroken("isBlind", t);
            return false;
        }
    }

    public static void giveGuidanceCane(Player player) {
        if (!isLoaded() || player == null) return;
        try {
            Impl.giveGuidanceCane(player);
        } catch (Throwable t) {
            markBroken("giveGuidanceCane", t);
        }
    }

    public static ItemStack guidanceCaneStack() {
        if (!isLoaded()) return ItemStack.EMPTY;
        try {
            return Impl.guidanceCaneStack();
        } catch (Throwable t) {
            markBroken("guidanceCaneStack", t);
            return ItemStack.EMPTY;
        }
    }

    public static boolean isGuidanceCane(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isLoaded()) return false;
        try {
            return Impl.isGuidanceCane(stack);
        } catch (Throwable t) {
            markBroken("isGuidanceCane", t);
            return false;
        }
    }

    private static void markBroken(String op, Throwable t) {
        if (!broken) {
            broken = true;
            Noellesroles.LOGGER.warn("Blindness mod compat failed during {} — disabling blindness integration as fallback: {}",
                    op, t.toString());
        }
    }

    private static final class Impl {
        /**
         * 每次调用时从注册表查找导盲杖，不用 static final 缓存：
         * 商店注册可能早于失明症模组完成物品注册，永久缓存 null 会导致商店条目丢失。
         */
        private static Item guidanceCaneItem() {
            return BuiltInRegistries.ITEM
                    .getOptional(ResourceLocation.fromNamespaceAndPath("blindness", "guidance_cane"))
                    .orElse(null);
        }

        static ItemStack guidanceCaneStack() {
            Item item = guidanceCaneItem();
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        }

        static boolean isGuidanceCane(ItemStack stack) {
            Item item = guidanceCaneItem();
            return item != null && stack.is(item);
        }

        static void setBlind(Player player, boolean blind) {
            com.ikunkk02afk.blindness.component.BlindnessComponents.PLAYER.get(player).setBlindnessEnabled(blind);
        }

        static boolean isBlind(Player player) {
            return com.ikunkk02afk.blindness.component.BlindnessComponents.PLAYER.get(player).blindnessEnabled();
        }

        static void giveGuidanceCane(Player player) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("blindness", "guidance_cane"))
                    .ifPresent(item -> {
                        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                            if (player.getInventory().getItem(i).is(item)) {
                                return;
                            }
                        }
                        ItemStack stack = new ItemStack(item);
                        if (!player.getInventory().add(stack)) {
                            player.drop(stack, false);
                        }
                    });
        }
    }
}