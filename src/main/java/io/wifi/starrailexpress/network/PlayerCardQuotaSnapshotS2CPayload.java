package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 服务端 → 管理员客户端：在线玩家职业卡每日已用次数与独立每日上限快照。
 *
 * <p>数组固定 5 槽位，依次对应：
 * {@code 0=自选卡, 1=平民卡, 2=杀手卡, 3=中立卡, 4=杀手方中立卡}。
 */
public record PlayerCardQuotaSnapshotS2CPayload(List<PlayerQuota> entries) implements CustomPacketPayload {

    public static final int SLOT_COUNT = 5;
    private static final int MAX_PLAYERS = 256;

    public record PlayerQuota(UUID uuid, String name, int[] owned, int[] used, int[] limitOverrides) {
    }

    public static final Type<PlayerCardQuotaSnapshotS2CPayload> ID =
            new Type<>(SRE.id("player_card_quota_snapshot"));

    public static final StreamCodec<FriendlyByteBuf, PlayerCardQuotaSnapshotS2CPayload> CODEC =
            StreamCodec.ofMember(PlayerCardQuotaSnapshotS2CPayload::encode, PlayerCardQuotaSnapshotS2CPayload::decode);

    private void encode(FriendlyByteBuf buf) {
        int n = Math.min(entries.size(), MAX_PLAYERS);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            PlayerQuota q = entries.get(i);
            buf.writeUUID(q.uuid());
            buf.writeUtf(q.name(), 64);
            for (int s = 0; s < SLOT_COUNT; s++) {
                buf.writeVarInt(s < q.owned().length ? q.owned()[s] : 0);
                buf.writeVarInt(s < q.used().length ? q.used()[s] : 0);
                buf.writeVarInt(s < q.limitOverrides().length ? q.limitOverrides()[s] : -1);
            }
        }
    }

    private static PlayerCardQuotaSnapshotS2CPayload decode(FriendlyByteBuf buf) {
        int n = Math.min(Math.max(0, buf.readVarInt()), MAX_PLAYERS);
        List<PlayerQuota> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            UUID uuid = buf.readUUID();
            String name = buf.readUtf(64);
            int[] owned = new int[SLOT_COUNT];
            int[] used = new int[SLOT_COUNT];
            int[] overrides = new int[SLOT_COUNT];
            for (int s = 0; s < SLOT_COUNT; s++) {
                owned[s] = buf.readVarInt();
                used[s] = buf.readVarInt();
                overrides[s] = buf.readVarInt();
            }
            list.add(new PlayerQuota(uuid, name, owned, used, overrides));
        }
        return new PlayerCardQuotaSnapshotS2CPayload(list);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
