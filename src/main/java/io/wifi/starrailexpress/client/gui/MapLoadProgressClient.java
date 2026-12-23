package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.network.original.MapLoadProgressPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import static io.wifi.starrailexpress.network.original.MapLoadProgressPayload.*;

/** 在客户端主线程维护本轮加载进度，阶段切换时保留已显示的进度。 */
@Environment(EnvType.CLIENT)
public final class MapLoadProgressClient {
    private static boolean registered;
    private static MapLoadProgressPayload latest;
    private static long startedMs;
    private static long lastUpdateMs;
    private static float progress;

    private MapLoadProgressClient() {}

    public static void register() {
        if (registered) return;
        ClientPlayNetworking.registerGlobalReceiver(MapLoadProgressPayload.ID,
                (payload, context) -> context.client().execute(() -> accept(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        registered = true;
    }

    public static void accept(MapLoadProgressPayload payload) {
        if (payload == null) {
            clear();
            return;
        }
        long now = System.currentTimeMillis();
        boolean mapChanged = !mapId().isEmpty() && !payload.mapId().isEmpty() && !mapId().equals(payload.mapId());
        if (!isActive() || mapChanged
                || (payload.stage() == STAGE_DISPATCH && stage() != STAGE_DISPATCH)) {
            startedMs = now;
            progress = 0;
        }
        latest = payload;
        lastUpdateMs = now;
        if (!payload.active()) {
            if (isCompleted()) {
                progress = 1.0F;
            }
            return;
        }
        float fraction = Math.min(1F, (float) current() / Math.max(1, total()));
        float target = switch (stage()) {
            case STAGE_CHUNKS -> 0.08F + 0.66F * fraction;
            case STAGE_BLOCKS -> 0.74F + 0.20F * fraction;
            case STAGE_ENTERING -> 0.94F + 0.06F * fraction;
            default -> 0.02F + 0.06F * fraction;
        };
        progress = Math.max(progress, target);
    }

    public static void clear() {
        latest = null;
        startedMs = lastUpdateMs = 0L;
        progress = 0F;
    }

    public static boolean isActive() {
        return latest != null && latest.active();
    }

    public static boolean isActivelyLoading() {
        return isActive() && System.currentTimeMillis() - lastUpdateMs < 18_000L;
    }

    public static long lastUpdateMs() {
        return lastUpdateMs;
    }

    public static boolean isCompleted() {
        return latest != null && !latest.active() && latest.stage() == STAGE_ENTERING
                && latest.total() > 0 && latest.current() >= latest.total();
    }

    public static int stage() {
        return latest == null ? STAGE_DISPATCH : latest.stage();
    }

    public static int current() {
        return latest == null ? 0 : latest.current();
    }

    public static int total() {
        return latest == null ? 0 : latest.total();
    }

    public static String mapId() {
        return latest == null ? "" : latest.mapId();
    }

    public static float normalizedProgress() {
        return isActive() ? progress : 0F;
    }

    public static float elapsedSeconds() {
        return isActive() ? Math.max(0L, System.currentTimeMillis() - startedMs) / 1000F : 0F;
    }

    public static String stageLabel() {
        return switch (stage()) {
            case STAGE_CHUNKS -> "铺设地图区块" + counts();
            case STAGE_BLOCKS -> "校准车厢机关" + counts();
            case STAGE_ENTERING -> "列车鸣笛入站";
            default -> "签发车票与站台调度";
        };
    }

    private static String counts() {
        return total() > 0 ? " (" + current() + "/" + total() + ")" : "";
    }
}
