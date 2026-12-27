package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端→客户端：同步红石箱子当前自定义奖池列表（供管理员 GUI 编辑）。
 */
public record RedstonePoolSyncS2CPayload(List<String> poolIds, String feedback)
        implements CustomPacketPayload {

    public static final Type<RedstonePoolSyncS2CPayload> ID =
            new Type<>(SRE.id("cs2_redstone_pool_sync"));

    public static final StreamCodec<FriendlyByteBuf, RedstonePoolSyncS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        List<String> ids = payload.poolIds != null ? payload.poolIds : List.of();
                        buf.writeVarInt(ids.size());
                        for (String id : ids) {
                            buf.writeUtf(id != null ? id : "", 128);
                        }
                        buf.writeUtf(payload.feedback != null ? payload.feedback : "", 128);
                    },
                    buf -> {
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<String> ids = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            String id = buf.readUtf(128);
                            if (!id.isBlank()) ids.add(id);
                        }
                        String fb = buf.readUtf(128);
                        return new RedstonePoolSyncS2CPayload(ids, fb);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
