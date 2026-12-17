package io.wifi.starrailexpress.client.util;

import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.DevItems;
import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import org.agmas.noellesroles.utils.RoleUtils;

public class TMMItemTooltips {
    public static final int COOLDOWN_COLOR = 0xC90000;
    public static final int LETTER_COLOR = 0xC5AE8B;
    public static final int REGULAR_TOOLTIP_COLOR = 0x808080;

    public static void addTooltips() {
        ItemTooltipCallback.EVENT.register((itemStack, tooltipContext, tooltipType, tooltipList) -> {
            addCooldownText(TMMItems.KNIFE, tooltipList, itemStack);
            addCooldownText(TMMItems.REVOLVER, tooltipList, itemStack);
            addCooldownText(TMMItems.DERRINGER, tooltipList, itemStack);
            addCooldownText(TMMItems.GRENADE, tooltipList, itemStack);
            addCooldownText(TMMItems.LOCKPICK, tooltipList, itemStack);
            addCooldownText(TMMItems.CROWBAR, tooltipList, itemStack);
            addCooldownText(TMMItems.BODY_BAG, tooltipList, itemStack);
            addCooldownText(TMMItems.PSYCHO_MODE, tooltipList, itemStack);
            addCooldownText(TMMItems.BLACKOUT, tooltipList, itemStack);

            addTooltipForItem(TMMItems.KNIFE, itemStack, tooltipList);
            addTooltipForItem(org.agmas.noellesroles.init.ModItems.DESPERADO_KNIFE, itemStack, tooltipList);
            addTooltipForItem(org.agmas.noellesroles.init.ModItems.DESPERADO_GUN, itemStack, tooltipList);
            addKnifeDurabilityHint(itemStack, tooltipList);
            addTooltipForItem(TMMItems.REVOLVER, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DERRINGER, itemStack, tooltipList);
            addTooltipForItem(TMMItems.GRENADE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.PSYCHO_MODE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.POISON_VIAL, itemStack, tooltipList);
            addTooltipForItem(TMMItems.SCORPION, itemStack, tooltipList);
            addTooltipForItem(TMMItems.FIRECRACKER, itemStack, tooltipList);
            addTooltipForItem(TMMItems.LOCKPICK, itemStack, tooltipList);
            addTooltipForItem(TMMItems.CROWBAR, itemStack, tooltipList);
            addTooltipForItem(TMMItems.BODY_BAG, itemStack, tooltipList);
            addTooltipForItem(TMMItems.BLACKOUT, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DISGUISE_1, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DISGUISE_2, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DISGUISE_3, itemStack, tooltipList);
            addTooltipForItem(TMMItems.NOTE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.MONITOR_BROKEN, itemStack, tooltipList);
            addTooltipForItem(TMMItems.SNIPER_RIFLE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.XM_20, itemStack, tooltipList);
            addTooltipForItem(TMMItems.MAGNUM_BULLET, itemStack, tooltipList);
            addTooltipForItem(TMMItems.SCOPE, itemStack, tooltipList);

            addTooltipForItem(SREBlocks.TRAIN_LIGHT.asItem(), itemStack, tooltipList);
            addTooltipForItem(SREBlocks.REMOTE_REDSTONE.asItem(), itemStack, tooltipList);
            addTooltipForItem(DevItems.BINDING_TOOL, itemStack, tooltipList);
            addShopRoleTooltip(itemStack, tooltipList);
        });
    }

    private static void addShopRoleTooltip(@NotNull ItemStack stack, List<Component> tooltip) {
        if (stack.isEmpty()) return;
        List<SRERole> shop = ShopItemTooltipIndex.rolesFor(stack.getItem());
        List<SRERole> start = ShopItemTooltipIndex.startingRolesFor(stack.getItem());
        if (shop.isEmpty() && start.isEmpty()) return;
        if (!Screen.hasShiftDown()) {
            tooltip.add(Component.translatable("tooltip.starrailexpress.item.shift_more",
                    Component.literal("Shift").withStyle(ChatFormatting.YELLOW))
                    .withStyle(Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
            return;
        }
        appendRoleSection(tooltip, "tooltip.starrailexpress.item.start_header", start);
        appendRoleSection(tooltip, "tooltip.starrailexpress.item.shop_header", shop);
    }

    private static void appendRoleSection(List<Component> tooltip, String key, List<SRERole> roles) {
        if (roles.isEmpty()) return;
        tooltip.add(Component.translatable(key).withStyle(Style.EMPTY.withColor(LETTER_COLOR)));
        int shown = Math.min(roles.size(), 10);
        for (int i = 0; i < shown; i++) {
            tooltip.add(Component.literal("  ").append(RoleUtils.getRoleNameWithColor(roles.get(i).identifier())));
        }
        if (roles.size() > shown) {
            tooltip.add(Component.translatable("tooltip.starrailexpress.item.shop_more", roles.size() - shown)
                    .withStyle(Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
        }
    }

    /**
     * 当「有限耐久」模式开启时，为刀追加耐久提醒说明；若该刀已被标记耐久，则同时显示剩余耐久。
     * When limited-durability mode is on, append a durability reminder to the knife; if the stack is a
     * durability-stamped knife, also show the remaining points.
     */
    private static void addKnifeDurabilityHint(@NotNull ItemStack itemStack, List<Component> tooltipList) {
        if (!itemStack.is(TMMItems.KNIFE) || !SREConfig.instance().knifeDurabilityMode) {
            return;
        }
        tooltipList.add(Component.translatable("item.starrailexpress.knife.durability_hint",
                KillerKnifeDurability.MAX_DURABILITY).withStyle(Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
        if (KillerKnifeDurability.isMarkedKnife(itemStack)) {
            int remaining = Math.max(0, itemStack.getMaxDamage() - itemStack.getDamageValue());
            tooltipList.add(Component.translatable("item.starrailexpress.knife.durability_remaining",
                    remaining, itemStack.getMaxDamage())
                    .withStyle(Style.EMPTY.withColor(remaining > 0 ? REGULAR_TOOLTIP_COLOR : COOLDOWN_COLOR)));
        }
    }

    private static void addTooltipForItem(Item item, @NotNull ItemStack itemStack, List<Component> tooltipList) {
        if (itemStack.is(item)) {
            tooltipList.addAll(TextUtils.getTooltipForItem(item, Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
        }
    }

    private static void addCooldownText(Item item, List<Component> tooltipList, @NotNull ItemStack itemStack) {
        if (!itemStack.is(item))
            return;
        if (Minecraft.getInstance().player == null)
            return;
        ItemCooldowns itemCooldownManager = Minecraft.getInstance().player.getCooldowns();
        if (itemCooldownManager.isOnCooldown(item)) {
            ItemCooldowns.CooldownInstance knifeEntry = itemCooldownManager.cooldowns.get(item);
            int timeLeft = knifeEntry.endTime - itemCooldownManager.tickCount;
            if (timeLeft > 0) {
                int minutes = (int) Math.floor((double) timeLeft / 1200);
                int seconds = (timeLeft - (minutes * 1200)) / 20;
                String countdown = (minutes > 0 ? minutes + "m" : "") + (seconds > 0 ? seconds + "s" : "");
                tooltipList.add(Component.translatable("tip.cooldown", countdown).withColor(COOLDOWN_COLOR));
            }
        }
    }
}
