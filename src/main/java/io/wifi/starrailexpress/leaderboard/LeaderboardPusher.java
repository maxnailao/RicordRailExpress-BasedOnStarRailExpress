package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.replay.board.XiaoNaoBoardStats;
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
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 把排行榜的**增量**推给网站。
 *
 * <h2>为什么是增量</h2>
 * 服务器上的统计是累计值（打完一局 games+1）。如果每次都把「全部玩家的累计值」发一遍，
 * 玩家越多、包越大，而其中 99% 的数字和上次一样。所以这里只发「比上次成功推送多了多少」：
 *
 * <pre>
 *   增量 = 当前累计 − 上次成功推送的基线
 * </pre>
 *
 * 网站收到后**累加**到自己的库里，两边始终一致。
 *
 * <h2>基线落盘与「断服不丢数据」</h2>
 * 基线的含义是「网站上已经有多少」，存在 {@code config/leaderboard_push_state.json}，
 * <b>只在推送成功后写入</b>。因此：
 * <ul>
 * <li>推送失败 / 服务器在推送前关掉 → 基线还是旧的，这段数据仍然「没被发出去」；</li>
 * <li>下次开服，第一次推送算出的增量 = 当前累计 − 旧基线，<b>自然把断服前那段补上</b>；</li>
 * <li>数据本身一直在 {@code play_stats/*.json} 里，从没丢过。</li>
 * </ul>
 *
 * <h2>性能</h2>
 * 主线程只做「到点没」和抓小脑榜快照；读 usercache、扫统计文件、拼 JSON、发 HTTP
 * 全在单独的后台线程。统计文件按 mtime 缓存，没改过的不重复读盘。
 * 增量全为 0 时直接跳过 HTTP，一个字节都不发。
 */
public final class LeaderboardPusher {

    private static final String STATS_DIR = "play_stats";
    private static final String STATE_FILE = "leaderboard_push_state.json";
    private static final int TOP_LIMIT = 200;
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

    /** 统计文件缓存：文件名 -> (mtime, 解析结果)。没变过的文件不再重复读盘。 */
    private static final Map<String, CachedStat> STAT_CACHE = new ConcurrentHashMap<>();

    /** 内存里的基线缓存（null = 还没有基线文件，视为首次同步） */
    private static volatile PushState cachedState = null;

    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
    private static volatile boolean warnedOnce = false;
    /** 下一次推送强制全量（忽略本地基线） */
    private static volatile boolean forceFullNext = false;
    /** 待执行的推送时间点（0 = 没有待执行） */
    private static volatile long pendingAt = 0L;
    /** 待执行的推送是否要全量 */
    private static volatile boolean pendingFull = false;
    /** 已经处理过的自然日，用来触发「每日 00:00 全量」 */
    private static volatile String lastFullDaySeen = "";
    /** 兜底定时推送的下一个时间点 */
    private static volatile long nextFallbackAt = 0L;

    /** 对局结束后延迟多久再推（等统计文件落盘，PlayerStatsManager 每 5 秒写一次） */
    private static final long GAME_END_DELAY_MS = 10_000L;
    private static volatile boolean warnedUsercache = false;
    private static volatile boolean loggedUsercache = false;
    /** 上一次成功推送的玩家目录内容；没变化就不再重复上传 */
    private static volatile String lastDirectoryJson = null;

    private LeaderboardPusher() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            cachedState = null;   // 重新从磁盘读，避免用上一个进程的旧值
            warnedOnce = false;
            pendingAt = 0L;
            pendingFull = false;
            forceFullNext = false;
            lastDirectoryJson = null;
            long now = System.currentTimeMillis();
            lastFullDaySeen = dayKey(now);
            nextFallbackAt = now + 60_000L;
            if (!SREConfig.instance().leaderboardPushEnabled) {
                return;
            }
            SRE.LOGGER.info("排行榜推送已启用：{}（对局结束后推送 + 每日 00:00 全量）",
                    SREConfig.instance().leaderboardPushUrl);
            // 开服 1 分钟后先同步一次：既能把玩家名单（绑定/活跃时间）补上，
            // 也能补上「上个自然日还没做过全量」的情况。
            pendingAt = now + 60_000L;
            PushState state = currentState();
            if (state == null || !dayKey(state.lastFullPushAt()).equals(dayKey(now))) {
                pendingFull = true;
                SRE.LOGGER.info("今日尚未做过全量同步，开服 1 分钟后补一次全量");
            } else {
                SRE.LOGGER.info("开服 1 分钟后同步一次玩家名单");
            }

            // 开服时把服务端的地图 ID 列表推给网站（地图战绩页需要）
            MapStatsBridge.onServerStarted(server);
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            pendingAt = 0L;
            pendingFull = false;
            IN_FLIGHT.set(false);
        });

        ServerTickEvents.END_SERVER_TICK.register(LeaderboardPusher::tick);

        // 彩票：玩家进服时先问网站上有没有待发的奖励
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> LotteryBridge.onJoin(handler.getPlayer()));
    }

    /**
     * 请求立刻推一次（不等定时器）。
     *
     * @param full true = 忽略本地基线，整份覆盖网站（resync）
     * @return false 表示推送未启用，调用方应提示用户
     */
    public static boolean requestPush(boolean full) {
        if (!SREConfig.instance().leaderboardPushEnabled) {
            return false;
        }
        if (full) {
            pendingFull = true;
        }
        pendingAt = System.currentTimeMillis();   // 下一个 tick（50ms 内）就会触发
        return true;
    }

    /**
     * 一局结束时调用：延迟几秒把这一局的数据推上去。
     *
     * <p>为什么不立刻推：玩家统计由 {@code PlayerStatsManager} 每 5 秒写一次盘，
     * 刚结束就扫描会漏掉本局。延迟 10 秒既能让统计落盘，也天然把「连续多局」合并成一次推送。
     */
    public static void onGameEnded() {
        if (!SREConfig.instance().leaderboardPushEnabled) {
            return;
        }
        long at = System.currentTimeMillis() + GAME_END_DELAY_MS;
        long current = pendingAt;
        if (current == 0L || at < current) {
            pendingAt = at;   // 取更早的那个，避免被后续对局无限推迟
        }
    }

    /**
     * 游戏内验证：把「玩家在游戏里输入的验证码」推给网站。
     *
     * <p>请求在后台线程执行，结果回主线程反馈给玩家；不占用服务器 tick。
     */
    public static void verifyInGame(ServerPlayer player, String code, Consumer<String> feedback) {
        String url = SREConfig.instance().verifyPushUrl;
        String token = SREConfig.instance().leaderboardPushToken;
        if (url == null || url.isBlank() || token == null || token.isBlank()) {
            player.getServer().execute(() -> feedback.accept("§c网站验证功能未配置（verifyPushUrl / token）"));
            return;
        }
        String name = player.getGameProfile().getName();
        String uuid = player.getUUID().toString();

        EXECUTOR.execute(() -> {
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
                if (status / 100 == 2) {
                    message = "§a验证成功！现在可以回到网站继续操作了。";
                } else {
                    String reason = body;
                    try {
                        JsonObject json = JsonParser.parseString(body).getAsJsonObject();
                        if (json.has("reason")) {
                            reason = json.get("reason").getAsString();
                        }
                    } catch (Exception ignored) {
                        // 不是 JSON 就直接用原文
                    }
                    message = "§c验证失败：" + reason;
                }
                SRE.LOGGER.info("游戏内验证 {} -> HTTP {} {}", name, status, body);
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

    /** 给 /sre:leaderboard status 用的几行说明 */
    public static java.util.List<String> describeState() {
        java.util.List<String> lines = new java.util.ArrayList<>();
        SREConfig config = SREConfig.instance();
        lines.add("§6排行榜推送");
        lines.add("  开关：" + (config.leaderboardPushEnabled ? "§a已启用" : "§c未启用"));
        lines.add("  地址：" + config.leaderboardPushUrl);
        int fallback = config.leaderboardPushFallbackMinutes;
        lines.add("  触发：对局结束后延迟 " + (GAME_END_DELAY_MS / 1000) + " 秒 + 每日 00:00 全量"
                + (fallback > 0 ? " + 兜底每 " + fallback + " 分钟" : ""));
        lines.add("  token：" + (config.leaderboardPushToken == null || config.leaderboardPushToken.isBlank()
                ? "§c未配置" : "§a已配置"));
        PushState state = cachedState;
        if (state == null) {
            lines.add("  基线：§e尚无（下一次推送会走全量）");
        } else {
            lines.add("  基线：对局 " + state.games().size() + " 人 / 击杀 " + state.kills().size()
                    + " 人 / 小脑 " + state.xiaonao().size() + " 人");
        }
        lines.add("  缓存：统计文件 " + STAT_CACHE.size() + " 个");
        return lines;
    }


    /** 按 UTC+8 归日，和网站端保持一致 */
    private static String dayKey(long epochMillis) {
        return java.time.Instant.ofEpochMilli(epochMillis)
                .atZone(java.time.ZoneOffset.ofHours(8))
                .toLocalDate()
                .toString();
    }

    private static void tick(MinecraftServer server) {
        if (!SREConfig.instance().leaderboardPushEnabled) {
            return;
        }
        long now = System.currentTimeMillis();

        // ① 每日 00:00 全量：跨自然日时排队一次
        String today = dayKey(now);
        if (!today.equals(lastFullDaySeen)) {
            lastFullDaySeen = today;
            pendingFull = true;
            if (pendingAt == 0L) {
                pendingAt = now + 3_000L;
            }
            SRE.LOGGER.info("进入新的自然日 {}，排队一次全量同步", today);
        }

        // ② 兜底定时（默认关闭；只在「长时间没有对局结束」时有意义）
        int fallbackMinutes = SREConfig.instance().leaderboardPushFallbackMinutes;
        if (fallbackMinutes > 0 && now >= nextFallbackAt) {
            nextFallbackAt = now + fallbackMinutes * 60_000L;
            if (pendingAt == 0L) {
                pendingAt = now;
            }
        }

        // ③ 没有排队或者还没到点
        if (pendingAt == 0L || now < pendingAt) {
            return;
        }
        if (!IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }
        pendingAt = 0L;
        boolean full = pendingFull;
        pendingFull = false;
        if (full) {
            forceFullNext = true;
        }

        // 主线程只做这一件必须在这里做的事：小脑榜是普通 HashMap，取快照要在主线程
        // 只做浅拷贝（O(n)，不排序）；排序/筛选全部放到后台线程
        List<XiaoNaoBoardStats.Entry> xiaoNao = XiaoNaoBoardStats.snapshotEntries();
        Path statsDir = FabricLoader.getInstance().getConfigDir().resolve(STATS_DIR);
        Path serverDir = server.getServerDirectory();

        EXECUTOR.execute(() -> {
            try {
                push(statsDir, serverDir, xiaoNao, now);
            } catch (Exception exception) {
                SRE.LOGGER.warn("推送排行榜失败（下一轮会重试）", exception);
            } finally {
                IN_FLIGHT.set(false);
            }
        });
    }

    private static void push(Path statsDir, Path serverDir,
            List<XiaoNaoBoardStats.Entry> xiaoNao, long now) {
        String url = SREConfig.instance().leaderboardPushUrl;
        String token = SREConfig.instance().leaderboardPushToken;
        if (url == null || url.isBlank() || token == null || token.isBlank()) {
            warnOnce("排行榜推送地址或 token 为空，已跳过（见 config 的 leaderboardPushUrl / leaderboardPushToken）");
            return;
        }

        Map<UUID, UcName> names = readUsercache(serverDir);

        // 当前累计
        Map<String, Integer> currentGames = new LinkedHashMap<>();
        Map<String, Integer> currentKills = new LinkedHashMap<>();
        Map<String, Long> playtimeByUuid = new HashMap<>();
        Map<String, Long> lastActiveByUuid = new HashMap<>();
        Map<String, String> nameByUuid = new HashMap<>();

        if (Files.isDirectory(statsDir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(statsDir, "*.json")) {
                Set<String> seen = new HashSet<>();
                for (Path file : stream) {
                    String key = file.getFileName().toString();
                    seen.add(key);
                    StatsFile stats = readStatsFileCached(key, file, names);
                    if (stats == null) {
                        continue;
                    }
                    nameByUuid.put(stats.uuid(), stats.name());
                    playtimeByUuid.merge(stats.uuid(), stats.playtime(), Math::max);
                    lastActiveByUuid.merge(stats.uuid(), stats.mtime(), Math::max);
                    if (stats.games() > 0) {
                        currentGames.merge(stats.uuid(), stats.games(), Integer::max);
                    }
                    if (stats.kills() > 0) {
                        currentKills.merge(stats.uuid(), stats.kills(), Integer::max);
                    }
                }
                STAT_CACHE.keySet().retainAll(seen);
            } catch (IOException exception) {
                SRE.LOGGER.warn("扫描本地统计文件失败，本次跳过", exception);
                return;
            }
        }

        Map<String, Integer> currentXiaoNao = new LinkedHashMap<>();
        for (XiaoNaoBoardStats.Entry entry : xiaoNao) {
            if (entry == null || entry.count() <= 0) {
                continue;
            }
            if (isTestBot(entry.name())) {
                continue;
            }
            currentXiaoNao.put(entry.uuid().toString(), entry.count());
            nameByUuid.putIfAbsent(entry.uuid().toString(), entry.name());
        }

        // 和「上次成功推送的基线」相减，只留正增量
        PushState loaded = currentState();
        boolean forcedFull = forceFullNext;
        forceFullNext = false;
        boolean firstSync = loaded == null || forcedFull;
        long lastFullPushAt = loaded == null ? 0L : loaded.lastFullPushAt();
        if (firstSync) {
            lastFullPushAt = now;   // 本次就是全量
        }
        PushState base = firstSync
                ? new PushState(Map.of(), Map.of(), Map.of(), 0L, lastFullPushAt)
                : loaded;
        List<Row> games = delta(currentGames, base.games, nameByUuid, playtimeByUuid, lastActiveByUuid);
        List<Row> kills = delta(currentKills, base.kills, nameByUuid, playtimeByUuid, lastActiveByUuid);
        List<Row> xiaoNaoRows = delta(currentXiaoNao, base.xiaonao, nameByUuid, java.util.Map.of(),
                java.util.Map.of());

        if (games.isEmpty() && kills.isEmpty() && xiaoNaoRows.isEmpty()) {
            SRE.LOGGER.info("排行榜无增量，跳过本次上传（{} 分钟窗口内没有新对局）",
                    SREConfig.instance().leaderboardPushIntervalMinutes);
            pushDirectory(serverDir);   // 名单仍然照常同步（它不带统计数据）
            return;
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("server", "sre-main");
        payload.addProperty("generatedAt", now);
        payload.addProperty("mode", firstSync ? "full" : "delta");
        // 只有全量推送（每日 00:00 / 手动 resync）才附带游玩时长
        payload.add("games", toJson(sorted(games), firstSync));
        payload.add("xiaonao", toJson(sorted(xiaoNaoRows), firstSync));
        payload.add("kills", toJson(sorted(kills), firstSync));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(REQUEST_TIMEOUT_MS))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("X-Ingest-Token", token)
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 == 2) {
                // 只有成功了才推进基线：失败时基线保持旧值，下次会把这段一起补上
                PushState next = new PushState(currentGames, currentKills, currentXiaoNao, now,
                        firstSync ? now : lastFullPushAt);
                // 先更新内存再落盘：即使写盘失败，本进程也不会把同一段增量重复发一次
                cachedState = next;
                saveState(next);
                SRE.LOGGER.info("排行榜增量已上传：对局 +{} / 小脑 +{} / 击杀 +{} 名玩家",
                        games.size(), xiaoNaoRows.size(), kills.size());
            } else {
                SRE.LOGGER.warn("推送排行榜被拒绝：HTTP {} {}（基线未推进，下轮重试）",
                        response.statusCode(), response.body());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(exception);
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }

        pushDirectory(serverDir);
    }

    /** 当前累计 − 基线，只保留 > 0 的；给名字补上 */
    private static List<Row> delta(Map<String, Integer> current, Map<String, Integer> base,
            Map<String, String> names, Map<String, Long> playtime, Map<String, Long> lastActive) {
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : current.entrySet()) {
            int before = base.getOrDefault(entry.getKey(), 0);
            int value = entry.getValue() - before;
            if (value <= 0) {
                continue;
            }
            String name = names.getOrDefault(entry.getKey(), entry.getKey());
            if (isTestBot(name)) {
                continue;
            }
            rows.add(new Row(entry.getKey(), name, value, entry.getValue(),
                    playtime.getOrDefault(entry.getKey(), 0L),
                    lastActive.getOrDefault(entry.getKey(), 0L)));
        }
        return rows;
    }

    /* ---------------- 基线状态（config/leaderboard_push_state.json） ---------------- */

    private record PushState(Map<String, Integer> games, Map<String, Integer> kills,
            Map<String, Integer> xiaonao, long savedAt, long lastFullPushAt) {
    }

    private static PushState currentState() {
        PushState state = cachedState;
        if (state == null) {
            state = loadState();
            cachedState = state;
        }
        return state;
    }

    private static PushState loadState() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(STATE_FILE);
        if (!Files.isRegularFile(file)) {
            return null;   // 没有基线 = 首次同步，要发全量让网站以它为准
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            return new PushState(
                    readMap(root, "games"),
                    readMap(root, "kills"),
                    readMap(root, "xiaonao"),
                    root.has("savedAt") ? root.get("savedAt").getAsLong() : 0L,
                    root.has("lastFullPushAt") ? root.get("lastFullPushAt").getAsLong() : 0L);
        } catch (Exception exception) {
            SRE.LOGGER.warn("读取排行榜推送基线失败，按空基线处理（会重发一次全量）", exception);
            return new PushState(Map.of(), Map.of(), Map.of(), 0L, 0L);
        }
    }

    private static Map<String, Integer> readMap(JsonObject root, String key) {
        Map<String, Integer> out = new HashMap<>();
        if (!root.has(key) || !root.get(key).isJsonObject()) {
            return out;
        }
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject(key).entrySet()) {
            try {
                out.put(entry.getKey(), entry.getValue().getAsInt());
            } catch (Exception ignored) {
                // 跳过坏数据
            }
        }
        return out;
    }

    private static void saveState(PushState state) {
        try {
            JsonObject root = new JsonObject();
            root.addProperty("savedAt", state.savedAt());
            root.addProperty("lastFullPushAt", state.lastFullPushAt());
            root.add("games", toJsonObject(state.games()));
            root.add("kills", toJsonObject(state.kills()));
            root.add("xiaonao", toJsonObject(state.xiaonao()));
            Path file = FabricLoader.getInstance().getConfigDir().resolve(STATE_FILE);
            Path tmp = file.resolveSibling(STATE_FILE + ".tmp");
            Files.writeString(tmp, root.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception exception) {
            SRE.LOGGER.warn("保存排行榜推送基线失败（下次会多算一段增量）", exception);
        }
    }

    private static JsonObject toJsonObject(Map<String, Integer> map) {
        JsonObject object = new JsonObject();
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            object.addProperty(entry.getKey(), entry.getValue());
        }
        return object;
    }

    /* ---------------- 玩家目录（绑定游戏 ID 用，全量但很小） ---------------- */

    private static void pushDirectory(Path serverDir) {
        String url = SREConfig.instance().playerDirectoryPushUrl;
        String token = SREConfig.instance().leaderboardPushToken;
        if (url == null || url.isBlank() || token == null || token.isBlank()) {
            return;
        }

        Set<String> opNames;
        try {
            opNames = readOps(serverDir);
        } catch (Exception exception) {
            SRE.LOGGER.warn("读取 ops.json 失败，本次目录里所有玩家都按非 OP 处理", exception);
            opNames = Set.of();
        }

        Map<UUID, UcName> names = readUsercache(serverDir);
        JsonArray players = new JsonArray();
        for (Map.Entry<UUID, UcName> entry : names.entrySet()) {
            String name = entry.getValue().name();
            if (name == null || name.isBlank() || isTestBot(name)) {
                continue;
            }
            JsonObject item = new JsonObject();
            item.addProperty("name", name);
            item.addProperty("uuid", entry.getKey().toString());
            item.addProperty("op", opNames.contains(name.toLowerCase(java.util.Locale.ROOT)));
            // 最近活跃时间：优先用统计文件的修改时间（在线时每 5 秒写一次），
            // 没有统计文件的再用 usercache 推算。网站据此判断「14 天没上线」。
            long lastActive = entry.getValue().lastJoinApprox();
            CachedStat cachedStat = STAT_CACHE.get(entry.getKey() + ".json");
            if (cachedStat != null && cachedStat.mtime() > lastActive) {
                lastActive = cachedStat.mtime();
            }
            item.addProperty("lastActive", lastActive);
            players.add(item);
        }

        JsonObject payload = new JsonObject();
        payload.add("players", players);

        // 名单几乎不变（名字、OP、最后活跃时间），没必要每轮都传一遍。
        // 这一条挡掉的正是「定时器还在跑、但其实没有任何变化」的无效请求。
        String payloadJson = payload.toString();
        if (payloadJson.equals(lastDirectoryJson)) {
            return;
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(REQUEST_TIMEOUT_MS))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("X-Ingest-Token", token)
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 == 2) {
                lastDirectoryJson = payloadJson;
            } else {
                SRE.LOGGER.warn("推送玩家目录被拒绝：HTTP {} {}", response.statusCode(), response.body());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (IOException exception) {
            SRE.LOGGER.warn("推送玩家目录失败（下一轮会重试）", exception);
        }
    }

    /* ---------------- 工具 ---------------- */

    private static void warnOnce(String message) {
        if (!warnedOnce) {
            warnedOnce = true;
            SRE.LOGGER.warn(message);
        }
    }

    private static boolean isTestBot(String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.length() > 16) {
            return false;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch < '0' || ch > '9') {
                return false;
            }
        }
        return true;
    }

    private static StatsFile readStatsFileCached(String key, Path file, Map<UUID, UcName> names) {
        try {
            long mtime = Files.getLastModifiedTime(file).toMillis();
            CachedStat cached = STAT_CACHE.get(key);
            if (cached != null && cached.mtime() == mtime) {
                StatsFile old = cached.stats();
                String name = null;
                try {
                    UcName uc = names.get(UUID.fromString(old.uuid()));
                    name = uc == null ? null : uc.name();
                } catch (IllegalArgumentException ignored) {
                    // uuid 坏了就当没有
                }
                return (name != null && !name.isBlank()) ? old.withName(name) : old;
            }
            StatsFile stats = readStatsFile(file, names, mtime);
            if (stats != null) {
                STAT_CACHE.put(key, new CachedStat(mtime, stats));
            }
            return stats;
        } catch (Exception exception) {
            return null;
        }
    }

    private static StatsFile readStatsFile(Path file, Map<UUID, UcName> names, long mtime) {
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            PlayerStatsData data = PlayerStatsSerializer.fromJson(json);
            if (data == null) {
                return null;
            }
            String uuidText = data.getUuid();
            if (uuidText == null || uuidText.isBlank()) {
                String fileName = file.getFileName().toString();
                uuidText = fileName.substring(0, fileName.length() - ".json".length());
            }
            UUID uuid;
            try {
                uuid = UUID.fromString(uuidText);
            } catch (IllegalArgumentException exception) {
                return null;
            }
            UcName uc = names.get(uuid);
            String name = uc == null ? null : uc.name();
            if (name == null || name.isBlank()) {
                name = uuidText.substring(0, 8);
            }
            if (isTestBot(name)) {
                return null;
            }
            // 游玩时长：统计文件里按 tick 累加（20 tick = 1 秒）
            return new StatsFile(uuidText, name, data.getTotalGamesPlayed(), data.getTotalKills(),
                    Math.max(0L, data.getTotalPlayTime()), mtime);
        } catch (Exception exception) {
            SRE.LOGGER.debug("跳过无法解析的统计文件 {}", file.getFileName());
            return null;
        }
    }

    private record UcName(String name, long lastJoinApprox) {
    }

    /**
     * 找 usercache.json。
     *
     * <p>不同启动方式下服务器根目录可能不同（面板服、指定 --universe、开发环境等），
     * 所以这里依次尝试：服务器根目录 → Fabric 游戏目录。都找不到就打一条 WARN，
     * 方便直接把路径贴出来排查。
     */
    private static Path resolveUsercache(Path serverDir) {
        Path fromServer = serverDir.resolve("usercache.json");
        if (Files.isRegularFile(fromServer)) {
            return fromServer;
        }
        Path fromGame = FabricLoader.getInstance().getGameDir().resolve("usercache.json");
        if (Files.isRegularFile(fromGame)) {
            return fromGame;
        }
        if (!warnedUsercache) {
            warnedUsercache = true;
            SRE.LOGGER.warn("找不到 usercache.json，玩家名会显示成 UUID 前缀、玩家目录为空。尝试过：{} 和 {}",
                    fromServer, fromGame);
        }
        return null;
    }

    private static Map<UUID, UcName> readUsercache(Path serverDir) {
        Map<UUID, UcName> out = new HashMap<>();
        Path file = resolveUsercache(serverDir);
        if (file == null) {
            return out;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!root.isJsonArray()) {
                return out;
            }
            for (JsonElement element : root.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject object = element.getAsJsonObject();
                if (!object.has("uuid") || !object.has("name")) {
                    continue;
                }
                try {
                    // 注意：expiresOn 是日期字符串（不是毫秒），这里**不要**解析它。
                    // 曾经用 getAsLong() 解析，异常被下面的 catch 吞掉，导致整个名单变成 0 人。
                    // 最近活跃时间统一由统计文件的 mtime 提供（玩过的人都有）。
                    out.put(UUID.fromString(object.get("uuid").getAsString()),
                            new UcName(object.get("name").getAsString(), 0L));
                } catch (Exception ignored) {
                    // 跳过格式异常的行
                }
            }
        } catch (Exception exception) {
            SRE.LOGGER.debug("读取 usercache.json 失败", exception);
        }
        if (!loggedUsercache) {
            loggedUsercache = true;
            if (out.isEmpty()) {
                SRE.LOGGER.warn("usercache 解析出 0 人（文件存在但内容没读到）：{} — 玩家名会退化成 UUID 前缀", file);
            } else {
                SRE.LOGGER.info("已读取 usercache：{} 人（{}）", out.size(), file);
            }
        }
        return out;
    }

    private static Set<String> readOps(Path serverDir) throws IOException {
        Set<String> ops = new HashSet<>();
        Path file = serverDir.resolve("ops.json");
        if (!Files.isRegularFile(file)) {
            return ops;
        }
        JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        if (!root.isJsonArray()) {
            return ops;
        }
        for (JsonElement element : root.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject object = element.getAsJsonObject();
            if (!object.has("name")) {
                continue;
            }
            String name = object.get("name").getAsString().trim();
            if (!name.isEmpty()) {
                ops.add(name.toLowerCase(java.util.Locale.ROOT));
            }
        }
        return ops;
    }

    /** 只排序、不截断：增量必须全部送达，否则那部分数据会永久丢失 */
    private static List<Row> sorted(List<Row> rows) {
        rows.sort(Comparator.comparingInt((Row row) -> row.value).reversed()
                .thenComparing(row -> row.name, String.CASE_INSENSITIVE_ORDER));
        return rows;
    }

    private static JsonArray toJson(List<Row> rows) {
        return toJson(rows, false);
    }

    /**
     * @param withPlaytime 是否带上累计游玩时长。
     *                     时长按 tick 累加、几乎每局都在变，跟着每次推送发纯属浪费带宽，
     *                     所以只在每日 00:00 的全量推送里带一次。
     */
    private static JsonArray toJson(List<Row> rows, boolean withPlaytime) {
        JsonArray array = new JsonArray();
        for (Row row : rows) {
            JsonObject item = new JsonObject();
            item.addProperty("uuid", row.uuid);
            item.addProperty("name", row.name);
            item.addProperty("value", row.value);
            // 生涯累计：网站若还没有这个人的记录，会直接用它填充，避免从 0 开始
            item.addProperty("total", row.total);
            // 最近活跃：名单里查不到这个 uuid 时，网站靠它判断是否「14 天没上线」
            item.addProperty("lastActive", row.lastActive);
            if (withPlaytime) {
                // 累计游玩时长（毫秒）。只在全量推送里带，网站覆盖存储、不做累加
                item.addProperty("playtimeMs", row.playtime * 50L);
            }
            array.add(item);
        }
        return array;
    }

    private record StatsFile(String uuid, String name, int games, int kills, long playtime, long mtime) {
        StatsFile withName(String newName) {
            return new StatsFile(uuid, newName, games, kills, playtime, mtime);
        }
    }

    private record CachedStat(long mtime, StatsFile stats) {
    }

    private record Row(String uuid, String name, int value, int total, long playtime, long lastActive) {
    }
}
