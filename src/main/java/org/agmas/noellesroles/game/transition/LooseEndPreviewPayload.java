package org.agmas.noellesroles.game.transition;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public record LooseEndPreviewPayload(int durationMs, ResourceLocation oldRoleId, ResourceLocation newRoleId, boolean charaHijack)
        implements CustomPacketPayload {
    public static final Type<LooseEndPreviewPayload> ID = new Type<>(Noellesroles.id("loose_end_preview"));
    public static final StreamCodec<FriendlyByteBuf, LooseEndPreviewPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LooseEndPreviewPayload::durationMs,
            ResourceLocation.STREAM_CODEC, LooseEndPreviewPayload::oldRoleId,
            ResourceLocation.STREAM_CODEC, LooseEndPreviewPayload::newRoleId,
            ByteBufCodecs.BOOL, LooseEndPreviewPayload::charaHijack,
            LooseEndPreviewPayload::new);

    @Override
    public Type<LooseEndPreviewPayload> type() {
        return ID;
    }
}
