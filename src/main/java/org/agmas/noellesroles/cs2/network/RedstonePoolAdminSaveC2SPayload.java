package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端→服务端：管理员保存红石箱子内部自定义奖池（OP>=2）。
 */
public record RedstonePoolAdminSaveC2SPayload(List<String> poolIds)
        implements CustomPacketPayload {

    public static final Type<RedstonePoolAdminSaveC2SPayload> ID =
            new Type<>(SRE.id("cs2_redstone_pool_admin_save"));

    public static final StreamCodec<FriendlyByteBuf, RedstonePoolAdminSaveC2SPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        List<String> ids = payload.poolIds != null ? payload.poolIds : List.of();
                        buf.writeVarInt(ids.size());
                        for (String id : ids) {
                            buf.writeUtf(id != null ? id : "", 128);
                        }
                    },
                    buf -> {
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<String> ids = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            String id = buf.readUtf(128);
                            if (!id.isBlank()) ids.add(id);
                        }
                        return new RedstonePoolAdminSaveC2SPayload(ids);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
