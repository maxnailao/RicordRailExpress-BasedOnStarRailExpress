package org.agmas.noellesroles.game.roles.innocence.veteran;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSoulEchoes;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class VeteranKnifeHandler {

    private static final double INITIAL_KNIFE_TRIGGER_RADIUS_SQR = 14.0D * 14.0D;
    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final Set<UUID> grantedInitialKnife = new HashSet<>();
    private static int tickCounter = 0;

    public static void register() {
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> {
            grantedInitialKnife.clear();
            tickCounter = 0;
        });
        OnGameEnd.EVENT.register((world, gameWorldComponent) -> {
            grantedInitialKnife.clear();
            tickCounter = 0;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;
            if (tickCounter % CHECK_INTERVAL_TICKS != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tryGrantInitialKnife(player);
            }
        });

        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (killer == null)
                return;
            if (victim == null)
                return;
            if (killer.level().isClientSide())
                return;

            // 检查是否是刀击杀
            if (!deathReason.equals(GameConstants.DeathReasons.KNIFE))
                return;

            // 检查击杀者是否是退伍军人
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(killer.level());
            if (!gameWorld.isRole(killer, ModRoles.VETERAN))
                return;
            ConfigWorldComponent.onPlayerUsedSkill((ServerPlayer) killer);
            // 移除玩家手中的刀
            removeKnifeFromPlayer(killer);
        });
    }

    private static void tryGrantInitialKnife(ServerPlayer player) {
        if (grantedInitialKnife.contains(player.getUUID())) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }

        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.VETERAN)) {
            return;
        }
        Player holder = findNearbyKnifeHolder(player);
        if (holder == null) {
            return;
        }

        player.addItem(TMMItems.KNIFE.getDefaultInstance().copy());
        grantedInitialKnife.add(player.getUUID());
        CharaSoulEchoes.onVeteranSensedCharaKnife(player, holder);
    }

    /** 终局阶段若退伍军人本局尚未领到初始小刀，补发一次并登记，避免未曾近身持刀者时无法参战。 */
    public static void grantInitialKnifeIfMissing(ServerPlayer player) {
        if (player == null || grantedInitialKnife.contains(player.getUUID())) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.VETERAN)) {
            return;
        }
        if (!hasAnyVeteranKnife(player)) {
            player.addItem(TMMItems.KNIFE.getDefaultInstance().copy());
        }
        grantedInitialKnife.add(player.getUUID());
    }

    private static boolean hasAnyVeteranKnife(Player player) {
        if (isVeteranKnife(player.getMainHandItem()) || isVeteranKnife(player.getOffhandItem())) {
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isVeteranKnife(player.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
    }

    private static Player findNearbyKnifeHolder(ServerPlayer veteran) {
        for (Player other : veteran.level().players()) {
            if (other == veteran) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(other)) {
                continue;
            }
            if (other.distanceToSqr(veteran) > INITIAL_KNIFE_TRIGGER_RADIUS_SQR) {
                continue;
            }
            if (isHeldKnife(other.getMainHandItem()) || isHeldKnife(other.getOffhandItem())) {
                return other;
            }
        }
        return null;
    }

    public static boolean isHeldKnife(ItemStack stack) {
        return stack.is(TMMItems.KNIFE)
                || stack.is(ModItems.SP_KNIFE)
                || stack.is(ModItems.STALKER_KNIFE)
                || stack.is(ModItems.STALKER_KNIFE_OFFHAND)
                || stack.is(ModItems.NINJA_KNIFE)
                || stack.is(ModItems.DESPERADO_KNIFE)
                || stack.is(ModItems.THROWING_KNIFE)
                || stack.is(ModItems.THROWING_AXE)
                || stack.is(ModItems.FIRE_AXE)
                || stack.is(ModItems.DREAM_AXE)
                || stack.is(ModItems.DREAM_DIAMOND_SWORD)
                || stack.is(ModItems.DREAM_MACE)
                || stack.is(ModItems.BONE_STAFF)
                || stack.is(CharaItems.KNIFE);
    }

    /** 仅认退伍军人自己的刀，避免把亡命徒刀/潜行者刀与冲刺技能串在一起。 */
    public static boolean isVeteranKnife(ItemStack stack) {
        return stack.is(TMMItems.KNIFE) || stack.is(ModItems.SP_KNIFE);
    }

    /** 移除退伍军人身上的一把小刀（优先主副手，再查背包，防止切格规避断刀惩罚）。 */
    public static void removeKnife(Player player) {
        if (player == null) {
            return;
        }
        if (removeKnifeFromHands(player)) {
            return;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (isVeteranKnife(stack)) {
                stack.shrink(1);
                return;
            }
        }
    }

    private static boolean removeSPKnifeFromPlayer(Player player) {
        // 先检查主手
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(ModItems.SP_KNIFE) || mainHand.is(TMMItems.KNIFE)) {
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            return true;
        }

        // 再检查副手
        ItemStack offHand = player.getOffhandItem();
        if (offHand.is(ModItems.SP_KNIFE) || offHand.is(TMMItems.KNIFE)) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    private static boolean removeKnifeFromHands(Player player) {
        boolean removed = removeSPKnifeFromPlayer(player);
        if (removed) {
            return true;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(TMMItems.KNIFE)) {
            mainHand.setCount(0);
            return true;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.is(TMMItems.KNIFE)) {
            offHand.setCount(0);
            return true;
        }
        return false;
    }

    /**
     * 从玩家身上移除刀
     */
    private static void removeKnifeFromPlayer(Player player) {
        removeKnifeFromHands(player);
    }
}
