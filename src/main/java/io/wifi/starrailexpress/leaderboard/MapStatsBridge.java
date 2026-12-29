package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.MapManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

public final class MapStatsBridge {
    private MapStatsBridge() {}

    /** 开服：把服务端所有地图 ID 推上去，网站据此建对照表 */
    public static void onServerStarted(MinecraftServer server) {
        if (!SREConfig.instance().leaderboardPushEnabled || server == null) {
            return;
        }
        try {
            ServerLevel level = server.overworld();
            List<String> ids = MapManager.getAvailableMaps(level, false);
            if (ids.isEmpty()) {
                return;
            }
            JsonArray arr = new JsonArray();
            for (String id : ids) {
                arr.add(id);
            }
            JsonObject payload = new JsonObject();
            payload.add("maps", arr);
            SRE.LOGGER.info("上报地图 ID {} 个", ids.size());
            var config = SREConfig.instance();
            String url = WebsiteEndpoints.sibling(config.leaderboardPushUrl, "maps");
            String token = config.leaderboardPushToken;
            if (token != null && !token.isBlank() && !url.isBlank())
                java.util.concurrent.CompletableFuture.runAsync(() -> LeaderboardPusher.post(url, token, payload));
        } catch (RuntimeException exception) {
            SRE.LOGGER.warn("收集地图 ID 失败", exception);
        }
    }
}
