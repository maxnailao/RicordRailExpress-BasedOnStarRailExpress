package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 只发送按键状态，蓄力时间与命中均由服务端判断。 */
public record PalmChargePacket(boolean held) implements CustomPacketPayload {
    public static final Type<PalmChargePacket> ID = new Type<>(Noellesroles.id("palm_charge"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PalmChargePacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, PalmChargePacket::held,
            PalmChargePacket::new);

    @Override
    public Type<PalmChargePacket> type() {
        return ID;
    }
}
