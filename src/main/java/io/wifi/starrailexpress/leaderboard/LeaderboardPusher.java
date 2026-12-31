package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.data.PlayerStatsData;
import io.wifi.starrailexpress.util.PlayerStatsSerializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.function.Consumer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Publish completed rounds independently of career saves, restarts and manual resync. */
public final class LeaderboardPusher {
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int REQUEST_TIMEOUT_MS = 20000;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MS))
            .build();

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "sre-leaderboard-push");
        thread.setDaemon(true);
        return thread;
    });
    private static final RoundOutbox OUTBOX = new RoundOutbox(
            FabricLoader.getInstance().getConfigDir().resolve("sre-round-outbox"));
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static volatile MinecraftServer active;
    private static volatile int pending;
    private static volatile boolean retryDirectory;
    private static RoundReport current;
    private static long nextAttempt, nextSync, nextDay, afterRound;

    private LeaderboardPusher() {}

    public static void register() {
        WebsitePassBridge.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            active = server;
            current = null;
            nextAttempt = nextDay = nextSync = afterRound = 0;
            retryDirectory = false;
            MapStatsBridge.onServerStarted(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            active = null;
            current = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(LeaderboardPusher::tick);
    }

    public static void beginRound(List<ServerPlayer> players) {
        current = null;
        if (!SREConfig.instance().leaderboardPushEnabled) return;
        current = new RoundReport();
        for (ServerPlayer player : players) current.join(player.getUUID(), player.getGameProfile().getName());
    }

    public static void game(UUID id) { if (current != null) current.game(id); }
    public static void kill(UUID id) { if (current != null) current.kill(id); }
    public static void mistake(UUID id) { if (current != null) current.mistake(id); }

    public static void onGameEnded(long now, String map, String winner) {
        RoundReport round = current;
        current = null;
        if (round == null) return;
        JsonObject reports = round.settle(now, map, winner);
        if (reports.size() == 0) return;
        try {
            // Commit the small settlement before returning, even if shutdown follows immediately.
            OUTBOX.enqueue(reports);
        } catch (IOException | RuntimeException e) {
            SRE.LOGGER.error("对局上报写盘失败，将在内存中重试，请检查磁盘空间和权限", e);
            UNSAVED.add(reports);
        }
        nextAttempt = 0;
        afterRound = now + 10_000L;
    }

    private static final Queue<JsonObject> UNSAVED = new java.util.concurrent.ConcurrentLinkedQueue<>();

    public static boolean requestPush(boolean resync) {
        if (!SREConfig.instance().leaderboardPushEnabled) return false;
        nextAttempt = nextSync = 0;
        if (resync && active != null) MapStatsBridge.onServerStarted(active);
        return true;
    }

    public static List<String> describeState() {
        var config = SREConfig.instance();
        return List.of("§6网站同步", "  推送 " + (config.leaderboardPushEnabled ? "已启用" : "已关闭"),
                "  接收地址 " + WebsiteEndpoints.resolve(config.leaderboardPushUrl),
                "  待重试对局 " + (pending + UNSAVED.size()) + (BUSY.get() ? "（同步中）" : ""),
                "  计分按对局结算时间，重同步只补发队列和刷新资料");
    }

    private static void tick(MinecraftServer server) {
        var config = SREConfig.instance();
        if (server != active || !config.leaderboardPushEnabled) return;
        long now = System.currentTimeMillis();
        boolean due = now >= nextSync || now >= nextDay || (afterRound > 0 && now >= afterRound);
        if ((!due && now < nextAttempt) || !BUSY.compareAndSet(false, true)) return;
        nextAttempt = now + 30_000L;
        if (due) {
            int minutes = config.leaderboardPushFallbackMinutes > 0 ? config.leaderboardPushFallbackMinutes
                    : config.leaderboardPushIntervalMinutes;
            nextSync = now + Math.max(1, minutes) * 60_000L;
            nextDay = ((now + 28_800_000L) / 86_400_000L + 1) * 86_400_000L - 28_800_000L;
            if (now >= afterRound) afterRound = 0;
        }
        String url = WebsiteEndpoints.resolve(config.leaderboardPushUrl);
        String directory = WebsiteEndpoints.resolve(config.playerDirectoryPushUrl);
        String token = config.leaderboardPushToken;
        Path root = server.getServerDirectory();
        EXECUTOR.execute(() -> {
            try {
                while (UNSAVED.peek() != null) {
                    OUTBOX.enqueue(UNSAVED.peek());
                    UNSAVED.remove();
                }
                if (token == null || token.isBlank() || url.isBlank()) {
                    SRE.LOGGER.warn("网站同步未配置接收地址或密钥，已保留队列");
                    return;
                }
                pending = OUTBOX.drain((route, payload) -> {
                    String target = route.equals("leaderboard") ? url : WebsiteEndpoints.sibling(url, route);
                    return active == server ? deliver(target, token, payload) : RoundOutbox.Result.UNAVAILABLE;
                }, (file, error) -> SRE.LOGGER.warn("对局队列文件暂未处理 {}", file.getFileName(), error));
                if (active == server && (due || retryDirectory)) {
                    retryDirectory = true;
                    retryDirectory = !syncProfiles(root, url, directory, token);
                }
            } catch (Exception e) {
                SRE.LOGGER.warn("网站同步失败，稍后重试", e);
            } finally {
                BUSY.set(false);
            }
        });
    }

    static boolean post(String url, String token, JsonObject payload) {
        return deliver(url, token, payload) == RoundOutbox.Result.CONFIRMED;
    }

    private static RoundOutbox.Result deliver(String url, String token, JsonObject payload) {
        try {
            if (url.isBlank()) return RoundOutbox.Result.UNAVAILABLE;
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(REQUEST_TIMEOUT_MS))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("X-Ingest-Token", token)
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build();
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 == 2) {
                JsonObject reply = JsonParser.parseString(response.body()).getAsJsonObject();
                if (reply.has("ok") && reply.get("ok").getAsBoolean()
                        && (!payload.has("roundId") || payload.get("roundId").equals(reply.get("roundId")))
                        && (!payload.has("receipt") || payload.get("receipt").equals(reply.get("receipt")))
                        && (!payload.has("players") || payload.has("roundId") ||
                            (reply.has("total") && reply.get("total").getAsInt() == payload.getAsJsonArray("players").size())))
                    return RoundOutbox.Result.CONFIRMED;
            }
            SRE.LOGGER.warn("网站同步未获确认 {} HTTP {}", request.uri().getPath(), response.statusCode());
            if (response.statusCode() == 400 || response.statusCode() == 413 || response.statusCode() == 422)
                return RoundOutbox.Result.REJECTED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            SRE.LOGGER.warn("网站同步失败 {}", e.getClass().getSimpleName());
        }
        return RoundOutbox.Result.UNAVAILABLE;
    }

    // Career files supply play time and activity only. Missing files cannot zero any board.
    private static boolean syncProfiles(Path root, String url, String directory, String token) throws IOException {
        Path file = root.resolve("usercache.json");
        if (!Files.isRegularFile(file)) file = FabricLoader.getInstance().getGameDir().resolve("usercache.json");
        if (!Files.isRegularFile(file)) return false;
        Set<UUID> ops = new HashSet<>();
        Path opsFile = root.resolve("ops.json");
        if (Files.isRegularFile(opsFile)) {
            for (JsonElement element : JsonParser.parseString(Files.readString(opsFile)).getAsJsonArray())
                ops.add(UUID.fromString(element.getAsJsonObject().get("uuid").getAsString()));
        }
        JsonArray players = new JsonArray(), info = new JsonArray();
        Path stats = FabricLoader.getInstance().getConfigDir().resolve("play_stats");
        for (JsonElement element : JsonParser.parseString(Files.readString(file)).getAsJsonArray()) {
            JsonObject entry = element.getAsJsonObject();
            String name = entry.get("name").getAsString().strip();
            UUID id = UUID.fromString(entry.get("uuid").getAsString());
            if (name.isBlank() || name.matches("[0-9]{1,16}")) continue;
            JsonObject player = new JsonObject();
            player.addProperty("name", name);
            player.addProperty("uuid", id.toString());
            player.addProperty("op", ops.contains(id));
            players.add(player);
            Path data = stats.resolve(id + ".json");
            if (!Files.isRegularFile(data)) continue;
            try {
                player.addProperty("lastActive", Files.getLastModifiedTime(data).toMillis());
                PlayerStatsData parsed = PlayerStatsSerializer.fromJson(Files.readString(data));
                if (parsed == null) continue;
                JsonObject row = player.deepCopy();
                row.addProperty("value", 0);
                row.addProperty("playtimeMs", Math.max(0L, parsed.getTotalPlayTime()) * 50L);
                info.add(row);
            } catch (IOException | RuntimeException e) {
                SRE.LOGGER.debug("跳过无法读取的时长文件 {}", data.getFileName());
            }
        }
        if (players.size() == 0) return true;
        JsonObject body = new JsonObject();
        body.add("players", players);
        boolean accepted = directory.isBlank() || post(directory, token, body);
        if (info.size() == 0) return accepted;
        JsonObject metadata = new JsonObject();
        metadata.addProperty("mode", "metadata");
        metadata.addProperty("generatedAt", System.currentTimeMillis());
        metadata.add("games", info);
        metadata.add("kills", new JsonArray());
        metadata.add("xiaonao", new JsonArray());
        return post(url, token, metadata) && accepted;
    }

    public static void verifyInGame(ServerPlayer player, String code, Consumer<String> feedback) {
        String url = WebsiteEndpoints.resolve(SREConfig.instance().verifyPushUrl);
        String token = SREConfig.instance().leaderboardPushToken;
        if (url == null || url.isBlank() || token == null || token.isBlank()) {
            player.getServer().execute(() -> feedback.accept("§c网站验证功能未配置（verifyPushUrl / token）"));
            return;
        }
        String name = player.getGameProfile().getName();
        String uuid = player.getUUID().toString();

        java.util.concurrent.CompletableFuture.runAsync(() -> {
            String message;
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("name", name);
                payload.addProperty("uuid", uuid);
                payload.addProperty("code", code);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofMillis(REQUEST_TIMEOUT_MS))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .header("X-Ingest-Token", token)
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = CLIENT.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int status = response.statusCode();
                String body = response.body() == null ? "" : response.body();
                if (status / 100 == 2 && JsonParser.parseString(body).getAsJsonObject().get("ok").getAsBoolean()) {
                    message = "§a验证成功！现在可以回到网站继续操作了。";
                } else {
                    String reason = "HTTP " + status;
                    try {
                        JsonObject json = JsonParser.parseString(body).getAsJsonObject();
                        if (json.has("reason")) {
                            reason = json.get("reason").getAsString();
                        }
                    } catch (Exception ignored) {
                        // 保留 HTTP 状态码
                    }
                    message = "§c验证失败：" + reason;
                }
                SRE.LOGGER.info("游戏内验证 HTTP {}", status);
            } catch (Exception exception) {
                message = "§c验证失败：连不上网站（" + exception.getMessage() + "）";
                SRE.LOGGER.warn("游戏内验证请求失败", exception);
            }
            final String out = message;
            MinecraftServer server = player.getServer();
            if (server != null) {
                server.execute(() -> feedback.accept(out));
            }
        });
    }
}
