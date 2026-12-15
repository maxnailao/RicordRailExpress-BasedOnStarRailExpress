package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenRoleRateUpScreenPayload(boolean admin) implements CustomPacketPayload {
    public static final Type<OpenRoleRateUpScreenPayload> ID = new Type<>(SRE.id("open_role_rate_up_screen"));
    public static final StreamCodec<FriendlyByteBuf, OpenRoleRateUpScreenPayload> CODEC =
            CustomPacketPayload.codec(OpenRoleRateUpScreenPayload::write, OpenRoleRateUpScreenPayload::new);

    private OpenRoleRateUpScreenPayload(FriendlyByteBuf buffer) {
        this(buffer.readBoolean());
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeBoolean(admin);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
