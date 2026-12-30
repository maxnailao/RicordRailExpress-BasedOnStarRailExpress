package org.agmas.noellesroles.game.roles.innocence.zapi;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.DrinkTask;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.Task;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class ZapiRole extends NormalRole {
    public static final int COST = 100;
    private static final int MUG_TICKS = 10 * 20;
    private static final Map<ServerLevel, Map<UUID, Recipient>> RECIPIENTS = new WeakHashMap<>();

    public ZapiRole(ResourceLocation id) {
        super(id, 0xFFB638, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    private static boolean alive(ServerPlayer p) {
        return p != null && p.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)
                && SREGameWorldComponent.getInstance(p).getRole(p) != null;
    }

    private static boolean available(ServerPlayer p) {
        var game = SREGameWorldComponent.getInstance(p);
        return game.isRunning() && game.isSkillAvailable && game.isRole(p, ModRoles.ZAPI)
                && alive(p) && !p.hasEffect(ModEffects.SKILL_BANED) && !p.hasEffect(ModEffects.SAFE_TIME);
    }

    public static boolean mention(RoleSkill.RoleSkillContext context) {
        var from = context.player();
        if (!available(from) || context.target() == null) return false;
        if (!(from.serverLevel().getPlayerByUUID(context.target()) instanceof ServerPlayer to)
                || to == from || !alive(to)) return false;
        var shop = SREPlayerShopComponent.KEY.get(from);
        if (shop.balance < COST) {
            from.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", COST), true);
            return false;
        }
        var inventory = to.getInventory();
        int slot = inventory.getFreeSlot();
        if (slot < 0 || slot >= 9 || !inventory.add(slot, ModItems.ZAPI_VIDEO.getDefaultInstance())) {
            from.displayClientMessage(Component.translatable("message.noellesroles.zapi.full", to.getDisplayName()), true);
            return false;
        }
        shop.spendCoins(COST, MoneyFlow.ExpenseType.SKILL);
        var state = recipient(to);
        state.skips++;
        // 被 @ 前已接到的任务不消耗这次机会。
        if (state.skips == 1) state.previous = SREPlayerTaskComponent.KEY.get(to).tasks.get(Task.DRINK);
        to.displayClientMessage(Component.translatable("message.noellesroles.zapi.received", from.getDisplayName()), false);
        from.displayClientMessage(Component.translatable("message.noellesroles.zapi.sent", to.getDisplayName()), false);
        return true;
    }

    public static boolean mugs(RoleSkill.RoleSkillContext context) {
        var from = context.player();
        if (!available(from)) return false;
        for (var target : from.serverLevel().players()) {
            if (target == from || target.distanceToSqr(from) > 36 || !alive(target)) continue;
            var effect = new MobEffectInstance(ModEffects.ZAPI_MUG, MUG_TICKS, 0, false, false, false);
            target.addEffect(effect);
            recipient(target).mug = true;
            var packet = new ClientboundUpdateMobEffectPacket(target.getId(), effect, false);
            PlayerLookup.tracking(target).forEach(viewer -> viewer.connection.send(packet));
        }
        return true;
    }

    private static Recipient recipient(ServerPlayer player) {
        return RECIPIENTS.computeIfAbsent(player.serverLevel(), level -> new HashMap<>())
                .computeIfAbsent(player.getUUID(), id -> new Recipient());
    }

    public static void registerEvents() {
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer p) {
                var effect = p.getEffect(ModEffects.ZAPI_MUG);
                if (effect != null) viewer.connection.send(new ClientboundUpdateMobEffectPacket(p.getId(), effect, false));
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var states = RECIPIENTS.get(level);
            if (states == null || states.isEmpty()) return;
            states.entrySet().removeIf(entry -> {
                if (!(level.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer p)) return true;
                return entry.getValue().tick(p);
            });
        });
        OnGameEnd.EVENT.register((level, game) -> {
            for (var player : level.players()) player.removeEffect(ModEffects.ZAPI_STAMINA);
            var states = RECIPIENTS.remove(level);
            if (states == null) return;
            states.forEach((id, state) -> {
                if (level.getPlayerByUUID(id) instanceof ServerPlayer p) {
                    if (state.mug) state.removeMug(p);
                }
            });
        });
    }

    private static final class Recipient {
        int skips;
        SREPlayerTaskComponent.TrainTask previous;
        boolean mug;

        boolean tick(ServerPlayer player) {
            boolean active = alive(player);
            if (mug && (!active || !player.hasEffect(ModEffects.ZAPI_MUG))) removeMug(player);
            if (!active) return true;
            if (skips > 0) {
                var tasks = SREPlayerTaskComponent.KEY.get(player);
                var current = tasks.tasks.get(Task.DRINK);
                if (current != previous && current instanceof DrinkTask drink && !drink.fulfilled) {
                    tasks.drinkCocktail();
                    skips--;
                    player.displayClientMessage(Component.translatable("message.noellesroles.zapi.skipped"), true);
                }
                previous = current;
            }
            return !mug && skips == 0;
        }

        void removeMug(ServerPlayer player) {
            mug = false;
            player.removeEffect(ModEffects.ZAPI_MUG);
            var packet = new ClientboundRemoveMobEffectPacket(player.getId(), ModEffects.ZAPI_MUG);
            PlayerLookup.tracking(player).forEach(viewer -> viewer.connection.send(packet));
        }
    }
}
