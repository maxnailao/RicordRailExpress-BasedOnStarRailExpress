package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端→服务端：管理员请求同步每周神话配额与当期神话饰品池（OP>=2）。
 */
public record MythicAdminSyncRequestC2SPayload(boolean openScreen) implements CustomPacketPayload {

    public static final Type<MythicAdminSyncRequestC2SPayload> ID =
            new Type<>(SRE.id("cs2_mythic_admin_sync_req"));

    public static final StreamCodec<FriendlyByteBuf, MythicAdminSyncRequestC2SPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> buf.writeBoolean(payload.openScreen),
                    buf -> new MythicAdminSyncRequestC2SPayload(buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
