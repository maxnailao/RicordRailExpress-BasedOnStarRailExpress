package io.wifi.starrailexpress.client.data;

import io.wifi.starrailexpress.network.PlayerCardQuotaSnapshotS2CPayload;

import java.util.Collections;
import java.util.List;

/**
 * 管理员客户端缓存：保存服务端下发的在线玩家职业卡今日用量与独立上限快照。
 */
public final class PlayerCardQuotaCache {

    private static volatile List<PlayerCardQuotaSnapshotS2CPayload.PlayerQuota> entries = List.of();
    private static volatile long version = 0L;

    private PlayerCardQuotaCache() {
    }

    public static void apply(PlayerCardQuotaSnapshotS2CPayload payload) {
        entries = payload == null || payload.entries() == null
                ? List.of()
                : Collections.unmodifiableList(payload.entries());
        version++;
    }

    public static List<PlayerCardQuotaSnapshotS2CPayload.PlayerQuota> entries() {
        return entries;
    }

    public static long version() {
        return version;
    }

    public static void clear() {
        entries = List.of();
        version++;
    }
}
