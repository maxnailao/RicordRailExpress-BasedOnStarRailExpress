package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 仅在战无不胜施放成功后通知施放者。 */
public record WuyageMusicS2CPacket() implements CustomPacketPayload {
    public static final int DURATION_SECONDS = 30;
    public static final Type<WuyageMusicS2CPacket> ID = new Type<>(Noellesroles.id("wuyage_music"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WuyageMusicS2CPacket> CODEC =
            StreamCodec.unit(new WuyageMusicS2CPacket());

    @Override
    public Type<WuyageMusicS2CPacket> type() {
        return ID;
    }
}
