package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * 服务端→客户端：同步某位玩家当前抱在怀里摆弄的箱子 ID（空字符串表示已放下）。
 */
public record CrateInspectStateS2CPayload(UUID playerUuid, String boxId) implements CustomPacketPayload {

    public static final Type<CrateInspectStateS2CPayload> ID =
            new Type<>(SRE.id("cs2_crate_inspect_s2c"));

    public static final StreamCodec<FriendlyByteBuf, CrateInspectStateS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeUUID(payload.playerUuid);
                        buf.writeUtf(payload.boxId != null ? payload.boxId : "", 64);
                    },
                    buf -> new CrateInspectStateS2CPayload(buf.readUUID(), buf.readUtf(64)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
