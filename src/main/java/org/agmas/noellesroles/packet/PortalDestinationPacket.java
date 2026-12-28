package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 客户端只提交地图平面坐标，站立高度由服务端查找。 */
public record PortalDestinationPacket(int x, int z) implements CustomPacketPayload {
    public static final Type<PortalDestinationPacket> ID = new Type<>(Noellesroles.id("portal_destination"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PortalDestinationPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, PortalDestinationPacket::x, ByteBufCodecs.INT, PortalDestinationPacket::z,
            PortalDestinationPacket::new);

    @Override
    public Type<PortalDestinationPacket> type() {
        return ID;
    }
}
