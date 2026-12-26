package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端→服务端：管理员保存每周神话配额与当期神话饰品池（OP>=2）。
 */
public record MythicAdminSaveC2SPayload(
        int weeklyQuota,
        boolean resetUsed,
        List<String> poolIds
) implements CustomPacketPayload {

    public static final Type<MythicAdminSaveC2SPayload> ID =
            new Type<>(SRE.id("cs2_mythic_admin_save"));

    public static final StreamCodec<FriendlyByteBuf, MythicAdminSaveC2SPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeVarInt(payload.weeklyQuota);
                        buf.writeBoolean(payload.resetUsed);
                        List<String> ids = payload.poolIds != null ? payload.poolIds : List.of();
                        buf.writeVarInt(ids.size());
                        for (String id : ids) {
                            buf.writeUtf(id != null ? id : "", 128);
                        }
                    },
                    buf -> {
                        int quota = buf.readVarInt();
                        boolean reset = buf.readBoolean();
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<String> ids = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            ids.add(buf.readUtf(128));
                        }
                        return new MythicAdminSaveC2SPayload(quota, reset, ids);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
