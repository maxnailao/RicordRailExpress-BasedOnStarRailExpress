package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.cs2.crate.MythicShopEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端→服务端：管理员保存神话商店上架列表与定价（OP>=2）。
 */
public record MythicShopAdminSaveC2SPayload(List<MythicShopEntry> entries)
        implements CustomPacketPayload {

    public static final Type<MythicShopAdminSaveC2SPayload> ID =
            new Type<>(SRE.id("cs2_mythic_shop_admin_save"));

    public static final StreamCodec<FriendlyByteBuf, MythicShopAdminSaveC2SPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        List<MythicShopEntry> list = payload.entries != null ? payload.entries : List.of();
                        buf.writeVarInt(list.size());
                        for (MythicShopEntry e : list) {
                            buf.writeUtf(e.skinId(), 128);
                            buf.writeVarInt(e.shardPrice());
                        }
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
                        return new MythicShopAdminSaveC2SPayload(list);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
