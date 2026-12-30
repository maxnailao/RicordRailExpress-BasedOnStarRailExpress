package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.backpack.BackpackManager;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Only acknowledge a batch after its receipt has been read back from a persisted backpack. */
public final class LotteryBridge {
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private LotteryBridge() {}

    public static void onLoaded(ServerPlayer player, String savedReceipt) {
        var config = SREConfig.instance();
        String base = WebsiteEndpoints.sibling(config.leaderboardPushUrl, "lottery");
        String token = config.leaderboardPushToken;
        var server = player.getServer();
        if (!config.leaderboardPushEnabled || server == null || base.isBlank() || token == null || token.isBlank()) return;
        String name = player.getGameProfile().getName();
        var uuid = player.getUUID();
        CompletableFuture.runAsync(() -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/pending?v=2&gameId="
                        + URLEncoder.encode(name, StandardCharsets.UTF_8)))
                        .timeout(Duration.ofSeconds(8)).header("X-Ingest-Token", token).GET().build();
                for (int attempt = 0; attempt < 2; attempt++) {
                    var response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    if (response.statusCode() != 200) {
                        SRE.LOGGER.warn("读取彩票奖励失败 HTTP {}", response.statusCode());
                        return;
                    }
                    JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                    String receipt = json.get("receipt").getAsString();
                    if (receipt.isBlank() || !name.equals(json.get("gameId").getAsString())) return;
                    if (receipt.equals(savedReceipt)) {
                        JsonObject claim = new JsonObject();
                        claim.addProperty("gameId", name);
                        claim.addProperty("receipt", receipt);
                        if (attempt != 0 || !LeaderboardPusher.post(base + "/claim", token, claim)) return;
                        continue;
                    }
                    int normal = json.get("normal").getAsInt();
                    int big = json.get("big").getAsInt();
                    server.execute(() -> {
                        if (server.getPlayerList().getPlayer(uuid) == player)
                            BackpackManager.receiveLottery(player, receipt, normal, big);
                    });
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                SRE.LOGGER.warn("读取彩票奖励失败，下次登录重试", e);
            }
        });
    }
}
