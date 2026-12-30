package org.agmas.noellesroles.game.roles.neutral.corruptcop;

import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.exmo.sre.meeting.MeetingApi;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.CorruptCopSpawnS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CorruptionTracker {
    public static final ResourceLocation BADGE = Noellesroles.id("corrupt_badge");
    public static final ResourceLocation CHARGE = Noellesroles.id("corrupt_cop_charge_fx");
    public static final ResourceLocation ASCEND = Noellesroles.id("corrupt_cop_ascend_fx");
    public static final ResourceLocation PULSE = Noellesroles.id("corrupt_cop_moment_pulse_fx");
    public static final int PRICE = 400;
    public static final int ENFORCEMENT = 4;
    public static final int PATIENCE = 8;
    private static final Set<UUID> enforced = new HashSet<>();
    private static int injustices;

    private CorruptionTracker() {}

    public static void register() {
        GameInitializeEvent.EVENT.register((level, game, ready) -> reset());
        OnGameEnd.EVENT.register((level, game) -> reset());
        ResetPlayerEvent.EVENT.register(player -> enforced.remove(player.getUUID()));
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (!(killer instanceof ServerPlayer) || killer == victim) return;
            var role = SREGameWorldComponent.KEY.get(victim.level()).getRole(victim);
            if (role != null && !role.isInnocent()) enforcement(killer);
        });
        var entries = List.<ShopEntry>of(new ShopEntry(ModItems.CORRUPT_BADGE.getDefaultInstance(), PRICE, ShopEntry.Type.TOOL) {
            @Override
            public boolean canDisplay(Player player) {
                return available(player) && SREPlayerShopComponent.KEY.get(player).balance
                        >= DynamicShopComponent.KEY.get(player).effectivePrice(this);
            }

            @Override
            public boolean canBuy(Player player) {
                return canDisplay(player);
            }

            @Override
            public boolean onBuy(Player player) {
                if (!(player instanceof ServerPlayer) || !canBuy(player) || !super.onBuy(player)) return false;
                DynamicShopComponent.KEY.get(player).recordPurchase(BADGE);
                return true;
            }
        });
        ShopContent.registerModifierEntries(TraitorAndModifiers.CORRUPTION, (role, player) -> {
            if (!ModRoles.SHERIFF_ID.equals(role) && !ModRoles.PATROLLER_ID.equals(role)) return List.of();
            var actual = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
            // 职业图鉴直接读取原始列表，不经过背包的可见性过滤。
            return actual != null && role.equals(actual.identifier()) && entries.getFirst().canDisplay(player)
                    ? entries : List.of();
        });
    }

    private static void reset() {
        injustices = 0;
        enforced.clear();
    }

    private static boolean available(Player player) {
        return eligible(player) && DynamicShopComponent.KEY.get(player).getPurchaseCount(BADGE) == 0
                && !SREItemUtils.hasItem(player, ModItems.CORRUPT_BADGE);
    }

    private static boolean eligible(Player player) {
        var game = SREGameWorldComponent.KEY.get(player.level());
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && (game.isRole(player, ModRoles.SHERIFF) || game.isRole(player, ModRoles.PATROLLER))
                && player.isAlive() && !player.isSpectator() && GameUtils.isPlayerAliveAndSurvival(player)
                && WorldModifierComponent.KEY.get(player.level()).isModifier(player, TraitorAndModifiers.CORRUPTION);
    }

    public static void injustice(ServerLevel level) {
        if (SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE) {
            injustices = Math.min(2, injustices + 1);
        }
    }

    public static void enforcement(Player player) {
        if (player instanceof ServerPlayer sp && eligible(sp) && enforced.add(sp.getUUID())) tick(sp);
    }

    /** 由存活玩家的修饰符分发器调用，低两位记录误杀次数。 */
    public static void tick(ServerPlayer player) {
        if (!eligible(player)) return;
        boolean blood = enforced.contains(player.getUUID());
        boolean patient = SREGameTimeComponent.KEY.get(player.level()).getTicksFromGameStart() >= 2400;
        int sources = injustices | (blood ? ENFORCEMENT : 0) | (patient ? PATIENCE : 0);
        var shop = DynamicShopComponent.KEY.get(player);
        if (shop.reductionSources(BADGE) != sources) {
            shop.setFlatReduction(BADGE, injustices * 75 + (blood ? 50 : 0) + (patient ? 25 : 0), sources);
        }
    }

    public static boolean canCharge(ServerPlayer player) {
        var refugee = RefugeeComponent.KEY.get(player.level());
        return eligible(player) && !refugee.rewindActive() && !refugee.isPendingRestore
                && !TraitorAndModifiers.CORRUPTION_TRIGGERED.contains(player.getUUID())
                && !MeetingApi.isMeetingActive() && !CowboyDuelManager.isProtected(player)
                && !TimeRewind.isSmoothRewinding(player);
    }

    public static boolean isRealGun(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(TMMItemTags.GUNS) && !stack.is(ModItems.FAKE_REVOLVER);
    }

    public static boolean hasRealGun(Player player) {
        return SREItemUtils.hasItem(player, stack -> {
            if (!stack.is(Items.BUNDLE)) return isRealGun(stack);
            var contents = stack.get(DataComponents.BUNDLE_CONTENTS);
            return contents != null && contents.itemCopyStream().anyMatch(CorruptionTracker::isRealGun);
        });
    }

    public static void ascend(ServerPlayer player) {
        var stack = player.getUseItem();
        if (!canCharge(player) || !stack.is(ModItems.CORRUPT_BADGE)
                || stack != player.getItemInHand(player.getUsedItemHand())
                || !TraitorAndModifiers.CORRUPTION_TRIGGERED.add(player.getUUID())) return;
        boolean armed = hasRealGun(player);
        boolean hadInjustice = injustices > 0;
        stack.shrink(1);
        DynamicShopComponent.KEY.get(player).clearModifier(BADGE);
        var level = player.serverLevel();
        WorldModifierComponent.KEY.get(level).removeModifier(player.getUUID(), TraitorAndModifiers.CORRUPTION);
        RoleUtils.changeRole(player, ModRoles.CORRUPT_COP);
        org.agmas.noellesroles.game.apocalypse.ApocalypseManager.onCorruptCopAscended(player);
        if (!armed) SREPlayerShopComponent.KEY.get(player).addToBalance(100);
        ParticleFx.sendCustom(level, ASCEND, player.position(), 48, player.getYRot());
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1F, .65F);
        level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, .8F, .72F);
        for (var target : level.getServer().getPlayerList().getPlayers()) {
            try {
                ServerPlayNetworking.send(target, new CorruptCopSpawnS2CPacket(target == player, hadInjustice));
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Corrupt cop announcement failed for {}", target.getUUID(), error);
            }
        }
    }
}
