package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 管理员客户端 → 服务端：请求所有在线玩家的职业卡每日使用次数与个人上限覆盖快照。
 */
public record PlayerCardQuotaQueryC2SPayload() implements CustomPacketPayload {

    public static final Type<PlayerCardQuotaQueryC2SPayload> ID =
            new Type<>(SRE.id("player_card_quota_query"));

    public static final StreamCodec<FriendlyByteBuf, PlayerCardQuotaQueryC2SPayload> CODEC =
            StreamCodec.unit(new PlayerCardQuotaQueryC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
