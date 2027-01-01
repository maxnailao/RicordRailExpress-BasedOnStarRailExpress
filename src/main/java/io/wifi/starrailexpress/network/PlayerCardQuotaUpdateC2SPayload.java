package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * 管理员客户端 → 服务端：写入指定在线玩家 5 种职业卡的今日已用次数与独立每日上限。
 *
 * <p>槽位顺序：{@code 0=自选卡, 1=平民卡, 2=杀手卡, 3=中立卡, 4=杀手方中立卡}。
 */
public record PlayerCardQuotaUpdateC2SPayload(UUID targetUuid, int[] used, int[] limitOverrides)
        implements CustomPacketPayload {

    public static final int SLOT_COUNT = PlayerCardQuotaSnapshotS2CPayload.SLOT_COUNT;

    public static final Type<PlayerCardQuotaUpdateC2SPayload> ID =
            new Type<>(SRE.id("player_card_quota_update"));

    public static final StreamCodec<FriendlyByteBuf, PlayerCardQuotaUpdateC2SPayload> CODEC =
            StreamCodec.ofMember(PlayerCardQuotaUpdateC2SPayload::encode, PlayerCardQuotaUpdateC2SPayload::decode);

    private void encode(FriendlyByteBuf buf) {
        buf.writeUUID(targetUuid);
        for (int s = 0; s < SLOT_COUNT; s++) {
            buf.writeVarInt(s < used.length ? used[s] : 0);
            buf.writeVarInt(s < limitOverrides.length ? limitOverrides[s] : -1);
        }
    }

    private static PlayerCardQuotaUpdateC2SPayload decode(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();
        int[] used = new int[SLOT_COUNT];
        int[] overrides = new int[SLOT_COUNT];
        for (int s = 0; s < SLOT_COUNT; s++) {
            used[s] = buf.readVarInt();
            overrides[s] = buf.readVarInt();
        }
        return new PlayerCardQuotaUpdateC2SPayload(uuid, used, overrides);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
