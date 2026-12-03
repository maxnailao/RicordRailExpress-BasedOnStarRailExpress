package org.agmas.noellesroles.game.apocalypse;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

public record RedBountyPayload(UUID target) implements CustomPacketPayload {
    public static final Type<RedBountyPayload> ID = new Type<>(Noellesroles.id("apocalypse_red_bounty"));
    public static final StreamCodec<FriendlyByteBuf, RedBountyPayload> CODEC = StreamCodec.ofMember(
            (payload, buffer) -> buffer.writeUUID(payload.target()), buffer -> new RedBountyPayload(buffer.readUUID()));

    public static void register() {
        PayloadTypeRegistry.playC2S().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) ->
                RedKnightRole.markBounty(context.player(), payload.target()));
    }

    @Override
    public Type<RedBountyPayload> type() {
        return ID;
    }
}
