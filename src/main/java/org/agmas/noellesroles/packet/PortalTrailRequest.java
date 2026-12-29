package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record PortalTrailRequest() implements CustomPacketPayload {
    public static final Type<PortalTrailRequest> ID = new Type<>(Noellesroles.id("portal_trail_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PortalTrailRequest> CODEC =
            StreamCodec.unit(new PortalTrailRequest());

    @Override
    public Type<PortalTrailRequest> type() {
        return ID;
    }
}
