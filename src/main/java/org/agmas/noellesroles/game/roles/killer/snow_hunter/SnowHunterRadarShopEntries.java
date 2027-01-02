package org.agmas.noellesroles.game.roles.killer.snow_hunter;

import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 雪原猎手商店中的「扩大雷达扫描范围」与「缩小雷达扫描范围」动态条目：
 * <ul>
 *     <li>雷达共 4 档：25格（初始）→ 50格（25金币）→ 75格（50金币）→ 100格（75金币）；</li>
 *     <li>「缩小雷达扫描范围」固定免费（0 金币），主动下调一档且保留已解锁最高档位；</li>
 *     <li>已解锁过的档位（例如升满后再缩小）再次扩大回该档位时，商店显示价格为 0 且不消耗金币。</li>
 * </ul>
 */
public final class SnowHunterRadarShopEntries {

    private SnowHunterRadarShopEntries() {
    }

    public static ShopEntry createDeployEntry() {
        ItemStack icon = new ItemStack(ModItems.RADIO_RADAR);
        icon.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.noellesroles.snow_hunter.radar_deploy")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.YELLOW)));
        return new DeployRadarShopEntry(icon);
    }

    public static ShopEntry createDemolishEntry() {
        ItemStack icon = new ItemStack(Items.BARRIER);
        icon.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.noellesroles.snow_hunter.radar_demolish")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.RED)));
        return new DemolishRadarShopEntry(icon);
    }

    public static ShopEntry createExpandEntry() {
        ItemStack icon = new ItemStack(Items.RECOVERY_COMPASS);
        icon.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.noellesroles.snow_hunter.radar_expand")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.AQUA)));
        return new ExpandRadarShopEntry(icon);
    }

    public static ShopEntry createShrinkEntry() {
        ItemStack icon = new ItemStack(Items.COMPASS);
        icon.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.noellesroles.snow_hunter.radar_shrink")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
        return new ShrinkRadarShopEntry(icon);
    }

    private static final class ExpandRadarShopEntry extends ShopEntry {
        ExpandRadarShopEntry(ItemStack stack) {
            super(stack, SnowHunterPlayerComponent.RADAR_UPGRADE_COSTS[0], ShopEntry.Type.TOOL);
        }

        @Override
        public boolean usesDynamicPrice() {
            return true;
        }

        @Override
        public int dynamicPrice(@NotNull Player player) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            if (comp == null) {
                return SnowHunterPlayerComponent.RADAR_UPGRADE_COSTS[0];
            }
            return comp.getNextExpandPrice();
        }

        @Override
        public ItemStack displayStack(@NotNull Player player) {
            ItemStack copy = this.stack().copy();
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            int curRange = comp != null ? comp.getRadarRange() : SnowHunterPlayerComponent.RADAR_RANGES[0];
            List<Component> lore = new ArrayList<>();
            lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_current", curRange)
                    .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
            if (comp != null && !comp.canExpandRadar()) {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_maxed")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)));
            } else {
                int nextTier = comp != null ? comp.radarTier + 1 : 1;
                int nextRange = SnowHunterPlayerComponent.RADAR_RANGES[Math.min(nextTier, SnowHunterPlayerComponent.RADAR_RANGES.length - 1)];
                int cost = comp != null ? comp.getNextExpandPrice() : SnowHunterPlayerComponent.RADAR_UPGRADE_COSTS[0];
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_expand_next", curRange, nextRange)
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.AQUA)));
                if (cost == 0) {
                    lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_expand_free")
                            .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GREEN)));
                }
            }
            copy.set(DataComponents.LORE, new ItemLore(lore));
            return copy;
        }

        @Override
        public boolean canBuy(@NotNull Player player) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            if (comp == null || !comp.canExpandRadar()) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_already_max"));
                return false;
            }
            return true;
        }

        @Override
        public boolean onBuy(@NotNull Player player) {
            if (!(player instanceof ServerPlayer sp)) {
                return false;
            }
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(sp).orElse(null);
            if (comp == null || !comp.expandRadar(sp)) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_already_max"));
                return false;
            }
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.radar_range_changed", comp.getRadarRange())
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
    }

    private static final class ShrinkRadarShopEntry extends ShopEntry {
        ShrinkRadarShopEntry(ItemStack stack) {
            super(stack, 0, ShopEntry.Type.TOOL);
        }

        @Override
        public boolean usesDynamicPrice() {
            return true;
        }

        @Override
        public int dynamicPrice(@NotNull Player player) {
            return 0;
        }

        @Override
        public ItemStack displayStack(@NotNull Player player) {
            ItemStack copy = this.stack().copy();
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            int curRange = comp != null ? comp.getRadarRange() : SnowHunterPlayerComponent.RADAR_RANGES[0];
            List<Component> lore = new ArrayList<>();
            lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_current", curRange)
                    .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
            if (comp == null || !comp.canShrinkRadar()) {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_min")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
            } else {
                int prevRange = SnowHunterPlayerComponent.RADAR_RANGES[Math.max(0, comp.radarTier - 1)];
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_shrink_next", curRange, prevRange)
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.YELLOW)));
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_shrink_keep")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GREEN)));
            }
            copy.set(DataComponents.LORE, new ItemLore(lore));
            return copy;
        }

        @Override
        public boolean canBuy(@NotNull Player player) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            if (comp == null || !comp.canShrinkRadar()) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_already_min"));
                return false;
            }
            return true;
        }

        @Override
        public boolean onBuy(@NotNull Player player) {
            if (!(player instanceof ServerPlayer sp)) {
                return false;
            }
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(sp).orElse(null);
            if (comp == null || !comp.shrinkRadar(sp)) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_already_min"));
                return false;
            }
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.radar_range_changed", comp.getRadarRange())
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return true;
        }
    }

    private static final class DeployRadarShopEntry extends ShopEntry {
        DeployRadarShopEntry(ItemStack stack) {
            super(stack, 0, ShopEntry.Type.TOOL);
        }

        @Override
        public boolean usesDynamicPrice() {
            return true;
        }

        @Override
        public int dynamicPrice(@NotNull Player player) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            return comp != null ? comp.getDeployRadarPrice() : 0;
        }

        @Override
        public ItemStack displayStack(@NotNull Player player) {
            ItemStack copy = this.stack().copy();
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            boolean deployed = comp != null && comp.isRadarDeployed();
            int cost = comp != null ? comp.getDeployRadarPrice() : 0;
            List<Component> lore = new ArrayList<>();
            if (deployed) {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_deploy_active")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GREEN)));
            } else {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_deploy_desc")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
                if (!SnowHunterPlayerComponent.hasClearSkyForRadar(player)) {
                    lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_blocked_above")
                            .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.RED)));
                }
            }
            if (cost > 0) {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_deploy_cost_paid", cost)
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)));
            } else {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_deploy_cost_free")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.AQUA)));
            }
            copy.set(DataComponents.LORE, new ItemLore(lore));
            return copy;
        }

        @Override
        public boolean canBuy(@NotNull Player player) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            if (comp != null && comp.isRadarDeployed()) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_already_deployed"));
                return false;
            }
            if (!SnowHunterPlayerComponent.hasClearSkyForRadar(player)) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_blocked_above"));
                return false;
            }
            return true;
        }

        @Override
        public boolean onBuy(@NotNull Player player) {
            if (!(player instanceof ServerPlayer sp)) {
                return false;
            }
            if (!SnowHunterPlayerComponent.hasClearSkyForRadar(sp)) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_blocked_above"));
                return false;
            }
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(sp).orElse(null);
            if (comp == null || !comp.deployRadar(sp)) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_already_deployed"));
                return false;
            }
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.radar_deployed")
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
    }

    private static final class DemolishRadarShopEntry extends ShopEntry {
        DemolishRadarShopEntry(ItemStack stack) {
            super(stack, 0, ShopEntry.Type.TOOL);
        }

        @Override
        public boolean usesDynamicPrice() {
            return true;
        }

        @Override
        public int dynamicPrice(@NotNull Player player) {
            return 0;
        }

        @Override
        public ItemStack displayStack(@NotNull Player player) {
            ItemStack copy = this.stack().copy();
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            boolean deployed = comp != null && comp.isRadarDeployed();
            List<Component> lore = new ArrayList<>();
            if (deployed) {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_demolish_desc")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.YELLOW)));
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_demolish_free")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GREEN)));
            } else {
                lore.add(Component.translatable("tooltip.noellesroles.snow_hunter.radar_demolish_none")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
            }
            copy.set(DataComponents.LORE, new ItemLore(lore));
            return copy;
        }

        @Override
        public boolean canBuy(@NotNull Player player) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
            if (comp == null || !comp.isRadarDeployed()) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_none_deployed"));
                return false;
            }
            return true;
        }

        @Override
        public boolean onBuy(@NotNull Player player) {
            if (!(player instanceof ServerPlayer sp)) {
                return false;
            }
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(sp).orElse(null);
            if (comp == null || !comp.demolishRadar(sp)) {
                setFailedMessage(Component.translatable("message.noellesroles.snow_hunter.radar_none_deployed"));
                return false;
            }
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.radar_demolished")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return true;
        }
    }
}
