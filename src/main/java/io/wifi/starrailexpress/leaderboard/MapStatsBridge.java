package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 把「这一局打的是哪张图、哪一方赢」推给网站，用于地图战绩页。
 *
 * <p>另外在开服时把服务端所有地图 ID 推一次，网站据此知道有哪些地图、哪些还没对上中文名。
 */
public final class MapStatsBridge {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sre-mapstats");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicLong SEQ = new AtomicLong();

    private MapStatsBridge() {
    }

    /** 与彩票同一套地址推导：.../sre-api/leaderboard → .../sre-api/ */
    private static String apiBase() {
        String url = SREConfig.instance().leaderboardPushUrl;
        if (url == null || url.isBlank()) {
            return null;
        }
        int idx = url.indexOf("/sre-api/");
        if (idx < 0) {
            return null;
        }
        return url.substring(0, idx) + "/sre-api/";
    }

    private static String token() {
        String token = SREConfig.instance().leaderboardPushToken;
        return token == null || token.isBlank() ? null : token;
    }

    private static void postJson(String path, String body) {
        String base = apiBase();
        String tok = token();
        if (base == null || tok == null) {
            return;
        }
        POOL.submit(() -> {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(base + path))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .header("X-Ingest-Token", tok)
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = CLIENT.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() >= 300) {
                    SRE.LOGGER.warn("地图战绩上报失败 {} {}: {}", path, response.statusCode(), response.body());
                }
            } catch (Exception exception) {
                SRE.LOGGER.warn("地图战绩上报异常 {}", path, exception);
            }
        });
    }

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
            postJson("maps", payload.toString());
        } catch (RuntimeException exception) {
            SRE.LOGGER.warn("收集地图 ID 失败", exception);
        }
    }

    /** 一局结束：上报地图 ID 与胜方 */
    public static void onGameEnded(ServerLevel world, String winStatus) {
        if (!SREConfig.instance().leaderboardPushEnabled || world == null) {
            return;
        }
        String mapId = AreasWorldComponent.KEY.get(world).mapName;
        if (mapId == null || mapId.isBlank()) {
            return;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("roundId", mapId + "-" + System.currentTimeMillis() + "-" + SEQ.incrementAndGet());
        payload.addProperty("mapId", mapId);
        payload.addProperty("winner", winStatus == null ? "" : winStatus);
        payload.addProperty("endedAt", System.currentTimeMillis());
        postJson("match", payload.toString());
    }
}
