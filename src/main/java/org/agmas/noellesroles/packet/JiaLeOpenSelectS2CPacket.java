package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/**
 * JiaLe 杀手选择界面开启包（S2C，无字段）。
 */
public record JiaLeOpenSelectS2CPacket() implements CustomPacketPayload {

    public static final Type<JiaLeOpenSelectS2CPacket> ID = new Type<>(
            Noellesroles.id("jiale_open_select"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JiaLeOpenSelectS2CPacket> CODEC = StreamCodec
            .unit(new JiaLeOpenSelectS2CPacket());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
