package io.wifi.starrailexpress.sponsor;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/** Synchronizes the sponsor roster and its optional page link. */
public record SponsorListPayload(List<String> names, String pageUrl) implements CustomPacketPayload {
    public static final Type<SponsorListPayload> ID = new Type<>(SRE.id("sponsor_list_sync"));
    public static final StreamCodec<FriendlyByteBuf, SponsorListPayload> CODEC =
            CustomPacketPayload.codec(SponsorListPayload::write, SponsorListPayload::new);

    private SponsorListPayload(FriendlyByteBuf buffer) {
        this(read(buffer), buffer.readUtf(2048));
    }

    private static List<String> read(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > 4096) {
            throw new IllegalArgumentException("Invalid sponsor list size: " + size);
        }
        List<String> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(buffer.readUtf(64));
        }
        return list;
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(names.size());
        for (String name : names) {
            buffer.writeUtf(name, 64);
        }
        buffer.writeUtf(pageUrl, 2048);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
