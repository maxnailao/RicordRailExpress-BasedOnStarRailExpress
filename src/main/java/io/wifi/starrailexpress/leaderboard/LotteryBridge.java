package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.SREConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 彩票和游戏服之间的桥。
 *
 * <p>两件事：
 * <ul>
 *   <li>每局结束时，把这一局在场的玩家上报给网站，每人 +1 次抽奖机会（每天最多 5 次）；</li>
 *   <li>玩家进服时，问网站有没有待发的彩票奖励，有就直接发到背包。</li>
 * </ul>
 *
 * <p>奖励内容由网站算好：普通中奖 = 各阵营卡 × 中奖注数；大型中奖 = 各阵营卡 ×20 + 自选卡 ×3。
 * 这里只负责「发」。
 */
public final class LotteryBridge {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sre-lottery");
        t.setDaemon(true);
        return t;
    });

    /** 每局一个唯一 id，网站据此去重（重复上报不会多发机会） */
    private static final AtomicLong ROUND_SEQ = new AtomicLong();

    /** 普通中奖：每种阵营卡各 1 张 */
    private static final FactionCardType[] REWARD_TYPES = {
            FactionCardType.CIVILIAN, FactionCardType.KILLER, FactionCardType.NEUTRAL
    };
    private static final int BIG_CARD_COUNT = 20;   // 大型中奖：每种 20 张
    private static final int BIG_SELF_SELECT = 3;   // 大型中奖：自选卡 3 张

    private LotteryBridge() {
    }

    /**
     * 由排行榜的推送地址推出彩票接口地址。
     *
     * <p>例如 {@code https://host/sre-api/leaderboard} → {@code https://host/sre-api/lottery}。
     */
    private static String apiBase() {
        String url = SREConfig.instance().leaderboardPushUrl;
        if (url == null || url.isBlank()) {
            return null;
        }
        int idx = url.indexOf("/sre-api/");
        if (idx < 0) {
            return null;
        }
        return url.substring(0, idx) + "/sre-api/lottery";
    }

    private static String token() {
        String token = SREConfig.instance().leaderboardPushToken;
        return token == null || token.isBlank() ? null : token;
    }

    /** 一局结束：上报参与者，每人 +1 次抽奖机会 */
    public static void onGameEnded(ServerLevel world) {
        if (world == null || !SREConfig.instance().leaderboardPushEnabled) {
            return;
        }
        String base = apiBase();
        String tok = token();
        if (base == null || tok == null) {
            return;
        }

        JsonArray players = new JsonArray();
        for (ServerPlayer player : world.players()) {
            String name = player.getGameProfile().getName();
            if (name != null && !name.isBlank()) {
                players.add(name);
            }
        }
        if (players.isEmpty()) {
            return;
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("roundId", world.getServer().getWorldData().getLevelName() + "-"
                + System.currentTimeMillis() + "-" + ROUND_SEQ.incrementAndGet());
        payload.add("players", players);
        String body = payload.toString();

        POOL.submit(() -> {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(base + "/play"))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .header("X-Ingest-Token", tok)
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() >= 300) {
                    SRE.LOGGER.warn("彩票机会上报失败 {}: {}", response.statusCode(), response.body());
                }
            } catch (Exception exception) {
                SRE.LOGGER.warn("彩票机会上报异常", exception);
            }
        });
    }

    /** 玩家进服：取回并发放彩票奖励 */
    public static void onJoin(ServerPlayer player) {
        if (player == null) {
            return;
        }
        String base = apiBase();
        String tok = token();
        if (base == null || tok == null) {
            return;
        }
        String gameId = player.getGameProfile().getName();

        POOL.submit(() -> {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(base + "/pending?gameId=" + java.net.URLEncoder
                                .encode(gameId, StandardCharsets.UTF_8)))
                        .timeout(Duration.ofSeconds(8))
                        .header("X-Ingest-Token", tok)
                        .GET()
                        .build();
                HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() >= 300) {
                    return;
                }
                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                int normal = json.has("normal") ? json.get("normal").getAsInt() : 0;
                int big = json.has("big") ? json.get("big").getAsInt() : 0;
                if (normal <= 0 && big <= 0) {
                    return;
                }
                // 回到主线程发奖，避免和玩家数据并发
                player.getServer().execute(() -> grant(player, normal, big, base, tok, gameId));
            } catch (Exception exception) {
                SRE.LOGGER.warn("读取彩票奖励失败", exception);
            }
        });
    }

    private static void grant(ServerPlayer player, int normal, int big, String base, String tok, String gameId) {
        try {
            int each = normal + big * BIG_CARD_COUNT;
            for (FactionCardType type : REWARD_TYPES) {
                if (each > 0) {
                    BackpackManager.addCard(player, type, each);
                }
            }
            if (big > 0) {
                BackpackManager.addSelfSelectCard(player, big * BIG_SELF_SELECT);
            }
            List<String> parts = new ArrayList<>();
            if (normal > 0) {
                parts.add("普通彩票 " + normal + " 注");
            }
            if (big > 0) {
                parts.add("大型彩票 " + big + " 注");
            }
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§6[彩票] §f恭喜中奖：" + String.join("、", parts) + "，奖励已放入背包。"));
            SRE.LOGGER.info("彩票奖励已发放给 {}（普通 {} / 大型 {}）", gameId, normal, big);

            // 发完再告诉网站清掉，避免重复发放
            POOL.submit(() -> {
                try {
                    JsonObject body = new JsonObject();
                    body.addProperty("gameId", gameId);
                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(base + "/claim"))
                            .timeout(Duration.ofSeconds(8))
                            .header("Content-Type", "application/json; charset=utf-8")
                            .header("X-Ingest-Token", tok)
                            .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                            .build();
                    CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                } catch (Exception exception) {
                    SRE.LOGGER.warn("彩票奖励回执失败（下次进服会再发一次）", exception);
                }
            });
        } catch (RuntimeException exception) {
            SRE.LOGGER.error("发放彩票奖励失败", exception);
        }
    }
}
