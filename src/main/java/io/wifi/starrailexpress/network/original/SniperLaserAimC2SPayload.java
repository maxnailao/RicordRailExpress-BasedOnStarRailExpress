package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer joined = handler.getPlayer();
            for (UUID activeId : AIMING_PLAYERS) {
                ServerPlayer active = server.getPlayerList().getPlayer(activeId);
                if (active != null && active.serverLevel() == joined.serverLevel() && isValidScopedSniper(active)) {
                    ServerPlayNetworking.send(joined, new SniperLaserSyncS2CPayload(activeId, true));
                }
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUUID();
            if (AIMING_PLAYERS.remove(id)) {
                broadcastToAll(server, id, false);
            }
        });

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
                    broadcastToAll(server, id, false);
                }
            }
        });
    }

    private static boolean isValidScopedSniper(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        ItemStack mainHand = player.getMainHandItem();
        return SniperRifleItem.isSniperRifle(mainHand) && SniperRifleItem.hasScopeAttached(mainHand);
    }

    private static void broadcastToLevel(ServerLevel level, UUID shooterId, boolean aiming) {
        SniperLaserSyncS2CPayload packet = new SniperLaserSyncS2CPayload(shooterId, aiming);
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }

    private static void broadcastToAll(MinecraftServer server, UUID shooterId, boolean aiming) {
        SniperLaserSyncS2CPayload packet = new SniperLaserSyncS2CPayload(shooterId, aiming);
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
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
                if (changed || !nextState) {
                    broadcastToLevel(player.serverLevel(), id, nextState);
                }
            });
        }
    }
}
