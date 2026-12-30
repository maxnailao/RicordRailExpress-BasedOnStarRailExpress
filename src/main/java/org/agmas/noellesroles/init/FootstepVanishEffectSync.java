package org.agmas.noellesroles.init;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class FootstepVanishEffectSync {
    private static final List<Holder<MobEffect>> EFFECTS = List.of(
            ModEffects.FOOTSTEP_VANISH, ModEffects.JINGMOQIANXING, ModEffects.JINGBU);
    private static final Map<ServerPlayer, Integer> ACTIVE = new WeakHashMap<>();

    private FootstepVanishEffectSync() {}

    public static void init() {
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer player && player != viewer) {
                sync(player, false);
                for (var effect : EFFECTS) {
                    if (player.hasEffect(effect)) viewer.connection.send(update(player, effect));
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var player : server.getPlayerList().getPlayers()) {
                if (player.tickCount % 10 == 0) sync(player, player.tickCount % 60 == 0);
            }
        });
    }

    public static void applySilentStep(ServerPlayer player, int ticks) {
        player.addEffect(new MobEffectInstance(ModEffects.JINGMOQIANXING, ticks, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.JINGBU, ticks, 0, false, false, true));
        sync(player, false);
    }

    public static void removeSilentStep(ServerPlayer player) {
        player.removeEffect(ModEffects.JINGMOQIANXING);
        player.removeEffect(ModEffects.JINGBU);
        sync(player, false);
    }

    private static ClientboundUpdateMobEffectPacket update(ServerPlayer player, Holder<MobEffect> type) {
        // 客户端短时续期，避免移除包丢失后永久静音。
        var hidden = new MobEffectInstance(type, 100, player.getEffect(type).getAmplifier(), false, false, false);
        return new ClientboundUpdateMobEffectPacket(player.getId(), hidden, false);
    }

    private static void sync(ServerPlayer player, boolean refresh) {
        int old = ACTIVE.getOrDefault(player, 0);
        int mask = 0;
        for (int i = 0; i < EFFECTS.size(); i++) {
            var effect = EFFECTS.get(i);
            int bit = 1 << i;
            boolean active = player.hasEffect(effect);
            if (active) mask |= bit;
            if (active == ((old & bit) != 0) && !(refresh && active)) continue;
            var packet = active ? update(player, effect) : new ClientboundRemoveMobEffectPacket(player.getId(), effect);
            for (var viewer : PlayerLookup.tracking(player)) viewer.connection.send(packet);
        }
        if (mask != old) {
            if (mask == 0) ACTIVE.remove(player);
            else ACTIVE.put(player, mask);
        }
    }
}
