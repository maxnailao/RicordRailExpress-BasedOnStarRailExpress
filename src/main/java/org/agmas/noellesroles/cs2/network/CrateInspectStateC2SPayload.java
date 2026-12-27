package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端→服务端：上报当前在仓库/开箱界面选中并抱在怀里摆弄的箱子 ID（空字符串表示放下）。
 */
public record CrateInspectStateC2SPayload(String boxId) implements CustomPacketPayload {

    public static final Type<CrateInspectStateC2SPayload> ID =
            new Type<>(SRE.id("cs2_crate_inspect_c2s"));

    public static final StreamCodec<FriendlyByteBuf, CrateInspectStateC2SPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> buf.writeUtf(payload.boxId != null ? payload.boxId : "", 64),
                    buf -> new CrateInspectStateC2SPayload(buf.readUtf(64)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
