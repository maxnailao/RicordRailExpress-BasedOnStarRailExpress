package io.wifi.starrailexpress.client.serverlist;

import com.google.gson.Gson;
import io.wifi.starrailexpress.SREClientConfig;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 从官网 /sre-api/servers 实时同步服务器列表。
 *
 * <p>只在多人游戏界面打开时拉取；客户端先读磁盘缓存，再带 If-None-Match 条件请求。
 * 网络线程只更新不可变快照，渲染线程在 tick 里消费 dirty 标记并重建列表。</p>
 */
public final class ServerDirectoryService {
    private static final Logger LOGGER = LoggerFactory.getLogger("SRE-ServerList");
    private static final Gson GSON = new Gson();
    private static final int MAX_ENTRIES = 100;
    private static final int MAX_BODY_CHARS = 512 * 1024;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static final ScheduledExecutorService POLLER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "SRE-ServerDirectory");
        thread.setDaemon(true);
        return thread;
    });

    private static final AtomicBoolean FETCHING = new AtomicBoolean(false);
    private static volatile Snapshot snapshot = Snapshot.EMPTY;
    private static volatile String etag = "";
    private static volatile boolean dirty;
    private static volatile boolean screenOpen;
    private static Path cacheFile;
    private static ScheduledFuture<?> pollFuture;

    private ServerDirectoryService() {
    }

    public static void init() {
        if (cacheFile != null) {
            return;
        }
        try {
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("starrailexpress");
            cacheFile = dir.resolve("server_directory_cache.json");
            loadCache();
        } catch (Throwable throwable) {
            LOGGER.debug("[server-list] cache init failed", throwable);
        }
    }

    public static Snapshot snapshot() {
        SREClientConfig config = SREClientConfig.instance();
        if (config != null && !config.serverDirectoryEnabled) {
            return Snapshot.EMPTY;
        }
        return snapshot;
    }

    public static boolean consumeDirty() {
        boolean value = dirty;
        dirty = false;
        return value;
    }

    public static void onScreenOpened() {
        init();
        screenOpen = true;
        if (!snapshot.entries().isEmpty()) {
            // 缓存可能在 refreshEntries 之后才加载；让下一次 tick 重建一次，保证首屏可见。
            dirty = true;
        }
        refresh(false);
        if (pollFuture == null || pollFuture.isDone()) {
            SREClientConfig config = SREClientConfig.instance();
            int seconds = config == null ? 30 : Math.max(15, Math.min(300, config.serverDirectoryPollSeconds));
            pollFuture = POLLER.scheduleWithFixedDelay(() -> {
                if (screenOpen) {
                    refresh(false);
                }
            }, seconds, seconds, TimeUnit.SECONDS);
        }
    }

    public static void onScreenClosed() {
        screenOpen = false;
    }

    private static void refresh(boolean force) {
        SREClientConfig config = SREClientConfig.instance();
        if (config == null || !config.serverDirectoryEnabled) {
            return;
        }
        if (!FETCHING.compareAndSet(false, true)) {
            return;
        }

        try {
            String url = io.wifi.starrailexpress.leaderboard.WebsiteEndpoints.resolve(config.serverDirectoryUrl);
            if (url.isEmpty()) {
                FETCHING.set(false);
                return;
            }
            if (!url.startsWith("https://") && !url.startsWith("http://127.0.0.1")) {
                LOGGER.warn("[server-list] refusing non-https url: {}", url);
                FETCHING.set(false);
                return;
            }

            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache");
            if (!force && !etag.isBlank()) {
                builder.header("If-None-Match", etag);
            }

            CLIENT.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenAccept(ServerDirectoryService::handleResponse)
                    .exceptionally(throwable -> {
                        LOGGER.debug("[server-list] refresh failed: {}", throwable.toString());
                        return null;
                    })
                    .whenComplete((unused, throwable) -> FETCHING.set(false));
        } catch (Throwable throwable) {
            FETCHING.set(false);
            LOGGER.debug("[server-list] request build failed", throwable);
        }
    }

    private static void handleResponse(HttpResponse<String> response) {
        try {
            int status = response.statusCode();
            if (status == 304) {
                return;
            }
            if (status != 200) {
                LOGGER.debug("[server-list] unexpected HTTP {}", status);
                return;
            }
            String body = response.body();
            if (body == null || body.length() > MAX_BODY_CHARS) {
                return;
            }
            Manifest manifest;
            try {
                manifest = GSON.fromJson(body, Manifest.class);
            } catch (Throwable throwable) {
                LOGGER.warn("[server-list] invalid json: {}", throwable.getMessage());
                return;
            }
            if (manifest == null || manifest.servers == null) {
                return;
            }

            String nextEtag = response.headers().firstValue("ETag").orElse("");
            apply(manifest, nextEtag, System.currentTimeMillis(), true);
            writeCache(body, nextEtag, System.currentTimeMillis());
        } catch (Throwable throwable) {
            LOGGER.debug("[server-list] response handling failed", throwable);
        }
    }

    private static void apply(Manifest manifest, String nextEtag, long fetchedAt, boolean markDirty) {
        List<ServerDirectoryEntry> entries = normalize(manifest.servers);
        Snapshot previous = snapshot;
        Snapshot next = new Snapshot(manifest.revision, manifest.updatedAt, List.copyOf(entries), fetchedAt);
        snapshot = next;
        etag = nextEtag == null ? "" : nextEtag;
        if (markDirty && (previous.revision() != next.revision() || !previous.entries().equals(next.entries()))) {
            dirty = true;
        }
    }

    private static List<ServerDirectoryEntry> normalize(List<ServerDirectoryEntry> raw) {
        LinkedHashMap<String, ServerDirectoryEntry> unique = new LinkedHashMap<>();
        Set<String> addresses = new HashSet<>();
        for (ServerDirectoryEntry server : raw) {
            if (server == null || server.isHidden()) {
                continue;
            }
            String id = clean(server.id(), 64);
            String name = clean(server.name(), 48);
            String address = normalizeAddress(server.address());
            if (id.isEmpty() || name.isEmpty() || address == null || unique.containsKey(id) || addresses.contains(address)) {
                continue;
            }
            String group = server.isMainGroup() ? "main" : "sub";
            String status = server.isMaintenance() ? "maintenance" : "online";
            List<String> tags = new ArrayList<>();
            if (server.tags() != null) {
                for (String tag : server.tags()) {
                    String value = clean(tag, 16);
                    if (!value.isEmpty() && !tags.contains(value)) {
                        tags.add(value);
                    }
                    if (tags.size() >= 8) {
                        break;
                    }
                }
            }
            unique.put(id, new ServerDirectoryEntry(
                    id,
                    name,
                    clean(server.nameEn(), 48),
                    address,
                    group,
                    clean(server.description(), 300),
                    List.copyOf(tags),
                    status,
                    clean(server.minClientVersion(), 24)));
            addresses.add(address);
            if (unique.size() >= MAX_ENTRIES) {
                break;
            }
        }
        return new ArrayList<>(unique.values());
    }

    private static String clean(String value, int max) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(Math.min(value.length(), max));
        for (int i = 0; i < value.length() && builder.length() < max; i++) {
            char c = value.charAt(i);
            if (c >= 0x20 && c != 0x7F) {
                builder.append(c);
            }
        }
        return builder.toString().strip();
    }

    /**
     * 与官网一致的地址格式：域名/IP[:端口]，IPv6 使用 [addr]:port。
     * 这里再校验一次，避免被投毒的清单写入异常地址。
     */
    private static String normalizeAddress(String value) {
        String address = value == null ? "" : value.strip();
        if (address.isEmpty() || address.length() > 255) {
            return null;
        }
        if (address.startsWith("minecraft://")) {
            address = address.substring("minecraft://".length());
        }
        if (address.chars().anyMatch(c -> Character.isWhitespace(c) || c == '/' || c == '?' || c == '#')) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("^(\\[[0-9a-fA-F:]+\\]|[A-Za-z0-9.-]+)(?::(\\d{1,5}))?$")
                .matcher(address);
        if (!matcher.matches()) {
            return null;
        }
        boolean bracketed = matcher.group(1).startsWith("[");
        String host = bracketed ? matcher.group(1).substring(1, matcher.group(1).length() - 1) : matcher.group(1);
        host = host.toLowerCase(java.util.Locale.ROOT);
        if (host.isEmpty() || host.equals("localhost") || host.equals("0.0.0.0") || host.equals("::1")) {
            return null;
        }
        int port = 25565;
        if (matcher.group(2) != null) {
            try {
                port = Integer.parseInt(matcher.group(2));
            } catch (NumberFormatException exception) {
                return null;
            }
            if (port < 1 || port > 65535) {
                return null;
            }
        }
        return (bracketed ? "[" + host + "]" : host) + (matcher.group(2) == null ? "" : ":" + port);
    }

    private static void loadCache() {
        if (cacheFile == null || !Files.isRegularFile(cacheFile)) {
            return;
        }
        try {
            String raw = Files.readString(cacheFile, StandardCharsets.UTF_8);
            if (raw.length() > MAX_BODY_CHARS) {
                return;
            }
            CacheFile cache = GSON.fromJson(raw, CacheFile.class);
            if (cache == null || cache.body == null || cache.body.isBlank()) {
                return;
            }
            Manifest manifest = GSON.fromJson(cache.body, Manifest.class);
            if (manifest == null || manifest.servers == null) {
                return;
            }
            apply(manifest, cache.etag == null ? "" : cache.etag,
                    cache.fetchedAt > 0 ? cache.fetchedAt : System.currentTimeMillis(), false);
        } catch (Throwable throwable) {
            LOGGER.debug("[server-list] cache load failed", throwable);
        }
    }

    private static void writeCache(String body, String nextEtag, long fetchedAt) {
        if (cacheFile == null) {
            return;
        }
        try {
            Files.createDirectories(cacheFile.getParent());
            CacheFile cache = new CacheFile();
            cache.etag = nextEtag == null ? "" : nextEtag;
            cache.fetchedAt = fetchedAt;
            cache.body = body;
            Path temporary = cacheFile.resolveSibling(cacheFile.getFileName() + ".tmp");
            Files.writeString(temporary, GSON.toJson(cache), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(temporary, cacheFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, cacheFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable throwable) {
            LOGGER.debug("[server-list] cache write failed", throwable);
        }
    }

    public record Snapshot(long revision, long updatedAt, List<ServerDirectoryEntry> entries, long fetchedAt) {
        public static final Snapshot EMPTY = new Snapshot(0L, 0L, List.of(), 0L);
    }

    private static final class Manifest {
        int schema;
        long revision;
        long updatedAt;
        List<ServerDirectoryEntry> servers;
    }

    private static final class CacheFile {
        String etag;
        long fetchedAt;
        String body;
    }
}
