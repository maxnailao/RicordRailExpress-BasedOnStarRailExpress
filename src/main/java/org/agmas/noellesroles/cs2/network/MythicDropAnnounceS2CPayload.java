package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 服务端→全服客户端：玩家开箱抽出 1% 当期神话饰品的全服顶部横幅通报。
 */
public record MythicDropAnnounceS2CPayload(
        String playerName,
        String rewardId,
        String rewardDisplayName,
        String crateDisplayName
) implements CustomPacketPayload {

    public static final Type<MythicDropAnnounceS2CPayload> ID =
            new Type<>(SRE.id("cs2_mythic_drop_announce"));

    public static final StreamCodec<FriendlyByteBuf, MythicDropAnnounceS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeUtf(payload.playerName != null ? payload.playerName : "", 64);
                        buf.writeUtf(payload.rewardId != null ? payload.rewardId : "", 128);
                        buf.writeUtf(payload.rewardDisplayName != null ? payload.rewardDisplayName : "", 128);
                        buf.writeUtf(payload.crateDisplayName != null ? payload.crateDisplayName : "", 64);
                    },
                    buf -> new MythicDropAnnounceS2CPayload(
                            buf.readUtf(64),
                            buf.readUtf(128),
                            buf.readUtf(128),
                            buf.readUtf(64)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
