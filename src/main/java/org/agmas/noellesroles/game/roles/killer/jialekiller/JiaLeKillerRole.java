package org.agmas.noellesroles.game.roles.killer.jialekiller;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.gui.PlayerBodyEntityContainer;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeShopEntry;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * JiaLe 杀手：杀手阵营的「疯子」。
 *
 * <ul>
 *     <li>击杀 1/3/5/7 名玩家时各获得一次选择机会，可从 22 个其他职业的道具/技能中任选一个；</li>
 *     <li>道具型能力直接发放道具，主动型能力按 G 释放，Shift+G 在已解锁的主动能力之间切换
 *     （还有选择次数时打开选择界面）；</li>
 *     <li>商店：刀 130、撬锁器 80、疯魔 500。</li>
 * </ul>
 *
 * <p>本类只放「角色级」逻辑（击杀、商店、尸体交互、疯魔收尾）；具体能力效果在
 * {@link JiaLeAbilityActions}，数据和冷却在 {@link JiaLeKillerRoleData}。</p>
 */
public class JiaLeKillerRole extends NormalRole {

    /** 商店价格：与需求文档一致，不跟随全局配置。 */
    public static final int KNIFE_PRICE = 130;
    public static final int LOCKPICK_PRICE = 80;
    public static final int PSYCHO_PRICE = 500;

    public JiaLeKillerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }

    // ==================== 击杀 ====================

    @Override
    public void onKill(Player victim, boolean spawnBody, @Nullable Player killer,
            ResourceLocation deathReason) {
        if (killer instanceof ServerPlayer serverKiller) {
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(serverKiller);
            if (data != null) {
                data.onKill(serverKiller);
            }
        }
    }

    // ==================== 疯魔 ====================

    @Override
    public void onPsychoOver(Player player, SREPlayerPsychoComponent psychoComponent) {
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        if (data != null) {
            data.onPsychoOver();
        }
    }

    // ==================== 商店 ====================

    @Override
    public @Nullable List<ShopEntry> getShopEntries() {
        return getShopEntries(null);
    }

    @Override
    public @Nullable List<ShopEntry> getShopEntries(@Nullable Player player) {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new KillerKnifeShopEntry(KNIFE_PRICE));
        shop.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), LOCKPICK_PRICE, ShopEntry.Type.TOOL));

        // 滑头鬼能力解锁后才会出现关灯条目。
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        if (data != null && data.hasAbility(JiaLeAbility.BLACKOUT)) {
            shop.add(new ShopEntry(TMMItems.BLACKOUT.getDefaultInstance(), SREConfig.instance().blackoutPrice,
                    ShopEntry.Type.TOOL) {
                @Override
                public boolean onBuy(@NotNull Player buyer) {
                    return SREPlayerShopComponent.useBlackout(buyer);
                }
            });
        }

        shop.add(new ShopEntry(TMMItems.PSYCHO_MODE.getDefaultInstance(), PSYCHO_PRICE, ShopEntry.Type.WEAPON) {
            @Override
            public boolean canBuy(@NotNull Player buyer) {
                return !buyer.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE) && super.canBuy(buyer);
            }

            @Override
            public boolean onBuy(@NotNull Player buyer) {
                return buyPsycho(buyer);
            }
        });
        return shop;
    }

    /**
     * 500 金币疯魔：
     * <ul>
     *     <li>购买者本身是 JiaLe ID → 疯魔时长 +10 秒；</li>
     *     <li>否则开启疯魔时，把所有存活且还不是杀手的 JiaLe ID 玩家转化为普通杀手，
     *     清空资金与全部道具，只留 120 金币。</li>
     * </ul>
     */
    private static boolean buyPsycho(Player buyer) {
        if (!(buyer instanceof ServerPlayer sp)) {
            return false;
        }
        if (sp.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) {
            return false;
        }
        boolean buyerIsJiaLe = JiaLeKillerEvents.isJiaLeName(sp);
        int ticks = GameConstants.getPsychoTimer() + (buyerIsJiaLe ? 10 * 20 : 0);
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(sp);
        if (!psycho.startPsycho_time(ticks, GameConstants.getPsychoModeArmour())) {
            return false;
        }
        sp.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE, 60 * 20);
        if (!buyerIsJiaLe) {
            convertJiaLePlayers(sp);
        }
        return true;
    }

    private static void convertJiaLePlayers(ServerPlayer buyer) {
        if (!(buyer.level() instanceof ServerLevel level)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer target : level.players()) {
            if (target == buyer || !JiaLeKillerEvents.isJiaLeName(target)) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            SRERole current = gameWorld.getRole(target);
            if (current != null && current.canUseKiller()) {
                continue;
            }
            // 先转为普通杀手，再清空全部道具（避免换职时补发的初始物品留在背包里），资金重置为 120。
            RoleUtils.changeRole(target, TMMRoles.KILLER);
            target.getInventory().clearContent();
            target.containerMenu.broadcastChanges();
            SREPlayerShopComponent.KEY.get(target).setBalance(120);
            RoleUtils.sendWelcomeAnnouncement(target);
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.converted")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                    false);
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.converted")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                    true);
        }
    }

    // ==================== 食尸鬼·食尸（尸体交互） ====================

    @Override
    public boolean canSeeBodyItems(Player player, PlayerBodyEntity body) {
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        return data != null && GameUtils.isPlayerAliveAndSurvival(player) && data.canLootCorpse(body);
    }

    @Override
    public void startOpenPlayerBody(Player player) {
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        if (data != null) {
            data.resetGhoulSession();
        }
    }

    @Override
    public boolean canGetBodyContent(int slotId, int button, ClickType clickType, Player player,
            PlayerBodyEntityContainer container, int rows, NonNullList<Slot> slots) {
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        if (data == null || !data.hasAbility(JiaLeAbility.GHOUL_EAT)) {
            return false;
        }
        if (slotId < 0 || slotId >= slots.size()) {
            return false;
        }
        Slot slot = slots.get(slotId);
        if (slot == null || !slot.hasItem()) {
            return true;
        }
        ItemStack stack = slot.getItem();
        if (isBannedBodyItem(stack)) {
            return false;
        }
        if (data.ghoulItemsTaken >= 2) {
            return false;
        }
        switch (clickType) {
            case THROW:
                return false;
            case PICKUP:
            case SWAP:
            case CLONE:
            case QUICK_MOVE:
            case QUICK_CRAFT:
                data.ghoulItemsTaken++;
                if (!RoleUtils.insertStackInFreeSlot(player, stack.copy())) {
                    player.drop(stack.copy(), false);
                }
                slot.set(ItemStack.EMPTY);
                slots.set(slotId, slot);
                if (data.ghoulItemsTaken >= 2 && player instanceof ServerPlayer sp) {
                    sp.closeContainer();
                }
                return false;
            default:
                return true;
        }
    }

    @Override
    public boolean canTakePlayerBodyItem(Player player, Container container, int slot, ItemStack stack) {
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        if (data == null || !data.hasAbility(JiaLeAbility.GHOUL_EAT)) {
            return false;
        }
        if (data.ghoulItemsTaken >= 2 || isBannedBodyItem(stack)) {
            return false;
        }
        return true;
    }

    @Override
    public void stopOpenPlayerBody(Player player) {
        JiaLeKillerRoleData data = JiaLeKillerRoleData.of(player);
        if (data != null) {
            data.resetGhoulSession();
        }
    }

    @Override
    public void onClosedPlayerBodyChest(Player player, PlayerBodyEntity corpseEntity,
            PlayerBodyEntityContainer container) {
        if (player instanceof ServerPlayer sp && corpseEntity != null) {
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(sp);
            if (data != null && data.hasAbility(JiaLeAbility.GHOUL_EAT)) {
                data.onCorpseChestClosed(sp, corpseEntity);
            }
        }
    }

    private static boolean isBannedBodyItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(ModItems.RIOT_SHIELD)
                || stack.is(TMMItems.DRAWING_BOARD)
                || stack.is(ModItems.KIDNAP_ROPE)
                || stack.is(Items.COMMAND_BLOCK)
                || stack.is(Items.REPEATING_COMMAND_BLOCK)
                || stack.is(Items.CHAIN_COMMAND_BLOCK);
    }
}
