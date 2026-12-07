package org.agmas.noellesroles.game.transition;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record LooseEndOmenPayload(int durationMs) implements CustomPacketPayload {
    public static final Type<LooseEndOmenPayload> ID = new Type<>(Noellesroles.id("loose_end_omen"));
    public static final StreamCodec<FriendlyByteBuf, LooseEndOmenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LooseEndOmenPayload::durationMs, LooseEndOmenPayload::new);

    @Override
    public Type<LooseEndOmenPayload> type() {
        return ID;
    }
}
