package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RoleRateUpSyncPayload(String json) implements CustomPacketPayload {
    public static final Type<RoleRateUpSyncPayload> ID = new Type<>(SRE.id("role_rate_up_sync"));
    public static final StreamCodec<FriendlyByteBuf, RoleRateUpSyncPayload> CODEC =
            CustomPacketPayload.codec(RoleRateUpSyncPayload::write, RoleRateUpSyncPayload::new);

    private RoleRateUpSyncPayload(FriendlyByteBuf buffer) {
        this(buffer.readUtf(1_048_576));
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(json, 1_048_576);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
