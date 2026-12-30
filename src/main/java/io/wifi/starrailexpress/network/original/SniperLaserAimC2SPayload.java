package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端 → 服务端：同步狙击枪开镜/关镜瞄准状态，供服务端广播全员可见的红点激光。
 */
public record SniperLaserAimC2SPayload(boolean aiming) implements CustomPacketPayload {
    public static final Type<SniperLaserAimC2SPayload> TYPE = new Type<>(SRE.id("sniper_laser_aim_c2s"));
    public static final StreamCodec<FriendlyByteBuf, SniperLaserAimC2SPayload> STREAM_CODEC = StreamCodec.ofMember(
            SniperLaserAimC2SPayload::write,
            SniperLaserAimC2SPayload::new
    );

    private static final Set<UUID> AIMING_PLAYERS = ConcurrentHashMap.newKeySet();
    private static boolean hooksRegistered = false;
    private static int tickCounter = 0;

    private SniperLaserAimC2SPayload(FriendlyByteBuf buf) {
        this(buf.readBoolean());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(aiming);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void registerServerHooks() {
        if (hooksRegistered) {
            return;
        }
        hooksRegistered = true;

        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer shooter && AIMING_PLAYERS.contains(shooter.getUUID())
                    && isValidScopedSniper(shooter)) {
                ServerPlayNetworking.send(viewer, new SniperLaserSyncS2CPayload(shooter.getUUID(), true));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                AIMING_PLAYERS.remove(handler.getPlayer().getUUID()));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (AIMING_PLAYERS.isEmpty()) {
                return;
            }
            if ((++tickCounter % 4) != 0) {
                return;
            }
            Iterator<UUID> it = AIMING_PLAYERS.iterator();
            while (it.hasNext()) {
                UUID id = it.next();
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null || !isValidScopedSniper(player)) {
                    it.remove();
                    if (player != null) syncTracking(player, false);
                }
            }
        });
    }

    public static boolean isAiming(UUID playerId) {
        return AIMING_PLAYERS.contains(playerId);
    }

    private static boolean isValidScopedSniper(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        ItemStack mainHand = player.getMainHandItem();
        return SniperRifleItem.isSniperRifle(mainHand) && SniperRifleItem.hasScopeAttached(mainHand);
    }

    private static void syncTracking(ServerPlayer shooter, boolean aiming) {
        var packet = new SniperLaserSyncS2CPayload(shooter.getUUID(), aiming);
        for (ServerPlayer viewer : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<SniperLaserAimC2SPayload> {
        @Override
        public void receive(@NotNull SniperLaserAimC2SPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                UUID id = player.getUUID();
                boolean nextState = payload.aiming() && isValidScopedSniper(player);
                boolean changed = nextState ? AIMING_PLAYERS.add(id) : AIMING_PLAYERS.remove(id);
                if (changed) {
                    syncTracking(player, nextState);
                }
            });
        }
    }
}
