package io.wifi.starrailexpress.client.render.entity;

import io.wifi.starrailexpress.network.LaowuScarfHissS2CPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端老吴围巾哈气动画状态管理。
 * 收到 {@link LaowuScarfHissS2CPayload} 后记录目标玩家实体 ID 与开始时间，
 * 供 {@link HatFeatureRenderer} 驱动 {@link LaowuScarfModel} 的哈气表情与骨骼动画。
 */
public final class LaowuScarfAnimClient {
    /** 哈气动画总时长（毫秒），与 哈气1 (1.17s) / 哈气2 (1.20s) 音频时长同步 */
    public static final long HISS_DURATION_MS = 1250L;

    private static final Map<Integer, Long> HISS_START_TIMES = new ConcurrentHashMap<>();

    private LaowuScarfAnimClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LaowuScarfHissS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> trigger(payload.targetEntityId())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HISS_START_TIMES.clear());
    }

    public static void trigger(int entityId) {
        HISS_START_TIMES.put(entityId, Util.getMillis());
    }

    /**
     * 获取指定实体当前的哈气动画进度 [0.0, 1.0)；未处于哈气状态时返回 -1.0f。
     */
    public static float getHissProgress(int entityId) {
        Long start = HISS_START_TIMES.get(entityId);
        if (start == null) {
            return -1.0f;
        }
        long elapsed = Util.getMillis() - start;
        if (elapsed < 0L || elapsed >= HISS_DURATION_MS) {
            HISS_START_TIMES.remove(entityId, start);
            return -1.0f;
        }
        return elapsed / (float) HISS_DURATION_MS;
    }
}
