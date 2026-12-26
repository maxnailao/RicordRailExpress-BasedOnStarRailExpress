package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端→客户端：同步每周神话配额与当期神话饰品池配置。
 */
public record MythicAdminSyncS2CPayload(
        boolean openScreen,
        int weeklyQuota,
        int usedThisWeek,
        String weekKey,
        List<String> poolIds,
        String feedback
) implements CustomPacketPayload {

    public static final Type<MythicAdminSyncS2CPayload> ID =
            new Type<>(SRE.id("cs2_mythic_admin_sync"));

    public static final StreamCodec<FriendlyByteBuf, MythicAdminSyncS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeBoolean(payload.openScreen);
                        buf.writeVarInt(payload.weeklyQuota);
                        buf.writeVarInt(payload.usedThisWeek);
                        buf.writeUtf(payload.weekKey != null ? payload.weekKey : "", 32);
                        List<String> ids = payload.poolIds != null ? payload.poolIds : List.of();
                        buf.writeVarInt(ids.size());
                        for (String id : ids) {
                            buf.writeUtf(id != null ? id : "", 128);
                        }
                        buf.writeUtf(payload.feedback != null ? payload.feedback : "", 128);
                    },
                    buf -> {
                        boolean open = buf.readBoolean();
                        int quota = buf.readVarInt();
                        int used = buf.readVarInt();
                        String week = buf.readUtf(32);
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<String> ids = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            ids.add(buf.readUtf(128));
                        }
                        String fb = buf.readUtf(128);
                        return new MythicAdminSyncS2CPayload(open, quota, used, week, ids, fb);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
