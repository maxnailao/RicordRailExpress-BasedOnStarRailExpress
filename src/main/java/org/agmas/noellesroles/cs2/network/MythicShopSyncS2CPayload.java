package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.cs2.crate.MythicShopEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端→客户端：同步神话商店当前上架商品列表与各自神话碎片价格。
 */
public record MythicShopSyncS2CPayload(List<MythicShopEntry> entries, String feedback)
        implements CustomPacketPayload {

    public static final Type<MythicShopSyncS2CPayload> ID =
            new Type<>(SRE.id("cs2_mythic_shop_sync"));

    public static final StreamCodec<FriendlyByteBuf, MythicShopSyncS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        List<MythicShopEntry> list = payload.entries != null ? payload.entries : List.of();
                        buf.writeVarInt(list.size());
                        for (MythicShopEntry e : list) {
                            buf.writeUtf(e.skinId(), 128);
                            buf.writeVarInt(e.shardPrice());
                        }
                        buf.writeUtf(payload.feedback != null ? payload.feedback : "", 128);
                    },
                    buf -> {
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<MythicShopEntry> list = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            String id = buf.readUtf(128);
                            int price = Math.max(1, buf.readVarInt());
                            if (!id.isBlank()) {
                                list.add(new MythicShopEntry(id, price));
                            }
                        }
                        String fb = buf.readUtf(128);
                        return new MythicShopSyncS2CPayload(list, fb);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
