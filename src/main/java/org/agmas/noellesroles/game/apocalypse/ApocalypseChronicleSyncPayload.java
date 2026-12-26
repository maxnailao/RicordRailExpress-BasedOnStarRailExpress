package org.agmas.noellesroles.game.apocalypse;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import net.minecraft.nbt.CompoundTag;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public record ApocalypseChronicleSyncPayload(Event event, CompoundTag snapshot) implements CustomPacketPayload {
    public static final Type<ApocalypseChronicleSyncPayload> ID =
            new Type<>(Noellesroles.id("apocalypse_chronicle"));
    public static final StreamCodec<FriendlyByteBuf, ApocalypseChronicleSyncPayload> CODEC =
            StreamCodec.ofMember(ApocalypseChronicleSyncPayload::write, ApocalypseChronicleSyncPayload::read);

    public enum Event { SYNC, TRANSITION, CYCLE, OMEN, CLEAR, DUALITY, SILENCE, DAWN, ASHES }

    private void write(FriendlyByteBuf buf) {
        buf.writeEnum(event);
        if (event == Event.SYNC || event == Event.DUALITY) buf.writeNbt(snapshot);
    }

    private static ApocalypseChronicleSyncPayload read(FriendlyByteBuf buf) {
        Event event = buf.readEnum(Event.class);
        return new ApocalypseChronicleSyncPayload(event, event == Event.SYNC || event == Event.DUALITY ? buf.readNbt() : null);
    }

    public static ApocalypseChronicleSyncPayload effect(Event event) {
        return new ApocalypseChronicleSyncPayload(event, null);
    }

    public void send(ServerPlayer player) {
        try {
            if (ServerPlayNetworking.canSend(player, ID)) ServerPlayNetworking.send(player, this);
        } catch (RuntimeException | LinkageError error) {
            Noellesroles.LOGGER.warn("Cannot sync chronicle to {}", player.getUUID(), error);
        }
    }

    void broadcast(ServerLevel level) {
        for (var player : level.getServer().getPlayerList().getPlayers()) send(player);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
