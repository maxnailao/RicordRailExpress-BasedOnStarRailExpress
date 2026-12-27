package io.wifi.starrailexpress.content.mail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.SRE;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 在线 / 离线统一邮件投递与历史玩家目录服务。
 * <ul>
 *     <li>在线玩家：直接写入 {@link MailboxComponent} 并立即同步 + 发送暖金提醒；</li>
 *     <li>离线玩家：<b>双引擎持久化</b>——始终原子写入本地待收队列 {@code config/sre_mail/pending/<uuid>.json}
 *     （单机/未开 MySQL 同样 100% 支持给单个离线玩家或全服离线玩家发邮件），若已开启 MySQL 同步则同时写入远端库；</li>
 *     <li>上线合并：玩家登录时自动把 {@code pending/<uuid>.json} 合并进 {@link MailboxComponent}（按邮件 UUID 去重）并清理待收文件；</li>
 *     <li>玩家目录：自动在 {@code config/sre_mail/known_players.json} 记录每一位来过的玩家，并融合在线玩家、{@code usercache.json} 与 {@code GameProfileCache}。</li>
 * </ul>
 */
public final class OfflineMailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OfflineMailService.class);
    private static final String DB_KEY = "mailbox";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final long BLOCKING_TIMEOUT_MS = 8000L;

    private static final Path BASE_DIR = Paths.get("config", "sre_mail");
    private static final Path PENDING_DIR = BASE_DIR.resolve("pending");
    private static final Path KNOWN_PLAYERS_FILE = BASE_DIR.resolve("known_players.json");

    private static boolean eventsRegistered = false;

    public record KnownPlayer(UUID uuid, String name, boolean online, long lastSeenMs) {
    }

    private OfflineMailService() {
    }

    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null) return;
            recordKnownPlayer(player.getUUID(), player.getGameProfile().getName());
            // 延后到主线程执行，确保 CCA 组件初始化完毕
            server.execute(() -> drainPendingToPlayer(player));
        });
    }

    /** 离线投递始终可用（本地待收队列 + 可选 MySQL 双重保障）。 */
    public static boolean isAvailable() {
        return true;
    }

    public static String unavailableReason() {
        return "";
    }

    /** 统一投递入口：玩家在线直接进邮箱并提醒，离线写入本地待收队列（及 MySQL 若开启）。 */
    public static boolean deliverAny(MinecraftServer server, UUID playerUuid, Mail mail) {
        if (playerUuid == null || mail == null) return false;
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayer(playerUuid);
            if (online != null) {
                MailboxComponent box = MailboxComponent.KEY.get(online);
                if (!box.sendMail(mail)) return false;
                box.sync();
                online.sendSystemMessage(Component.literal(
                        "[列车邮箱] 收到新邮件「" + mail.title + "」（来自 " + mail.sender + "），请前往大厅邮箱查收。")
                        .withStyle(ChatFormatting.GOLD));
                return true;
            }
        }
        return deliver(server, playerUuid, mail);
    }

    /**
     * 把一封邮件写进**离线**玩家的邮箱（本地待收队列 + 可选 MySQL）。
     *
     * @return 至少写入本地或 MySQL 成功即返回 true
     */
    public static synchronized boolean deliver(MinecraftServer server, UUID playerUuid, Mail mail) {
        if (playerUuid == null || mail == null) return false;
        boolean localOk = queuePending(playerUuid, mail);
        boolean dbOk = false;
        if (MysqlPlayerDataStore.isAvailable()) {
            try {
                Map<String, MysqlPlayerDataStore.SyncRecord> records =
                        MysqlPlayerDataStore.loadBatchAsync(playerUuid, List.of(DB_KEY)).get(BLOCKING_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
                MysqlPlayerDataStore.SyncRecord record = records.get(DB_KEY);
                JsonArray arr = parseArray(record == null ? null : record.payload());
                if (!containsMailId(arr, mail.id)) {
                    arr.add(JsonParser.parseString(mail.toJson()));
                }
                dbOk = MysqlPlayerDataStore.saveBatchForceBlocking(
                        playerUuid, Map.of(DB_KEY, GSON.toJson(arr)),
                        System.currentTimeMillis(), BLOCKING_TIMEOUT_MS);
                if (!dbOk) {
                    LOGGER.warn("离线邮件 MySQL 投递被拒绝（revision 冲突，已保留本地待收备份）: player={}, mail={}",
                            playerUuid, mail.id);
                }
            } catch (Exception e) {
                LOGGER.warn("离线邮件 MySQL 投递失败（已保留本地待收备份）: player={}, mail={}",
                        playerUuid, mail.id, e);
            }
        }
        return localOk || dbOk;
    }

    /** 玩家上线时将本地待收箱的离线邮件合并进 MailboxComponent（按 UUID 去重）并清理已入箱文件。 */
    public static synchronized int drainPendingToPlayer(ServerPlayer player) {
        if (player == null) return 0;
        UUID uuid = player.getUUID();
        List<Mail> pending = readLocalPending(uuid);
        if (pending == null) return 0;
        if (pending.isEmpty()) return 0;

        MailboxComponent box = MailboxComponent.KEY.get(player);
        Set<UUID> existingIds = new HashSet<>();
        for (Mail m : box.getMails()) {
            existingIds.add(m.id);
        }

        int added = 0;
        List<Mail> remaining = new ArrayList<>();
        for (Mail m : pending) {
            if (m == null || m.isExpired() || existingIds.contains(m.id)) {
                continue;
            }
            if (!box.sendMail(m)) {
                remaining.add(m);
                continue;
            }
            existingIds.add(m.id);
            added++;
        }
        if (remaining.size() != pending.size()) writeLocalPending(uuid, remaining);
        if (added > 0) {
            box.sync();
            player.sendSystemMessage(Component.literal(
                    "[列车邮箱] 你在离线期间收到 " + added + " 封新邮件，请前往大厅「邮箱」查收！")
                    .withStyle(ChatFormatting.GOLD));
        }
        return added;
    }

    /** 查询指定玩家（在线或离线）当前可见的邮件列表。 */
    public static List<Mail> peek(MinecraftServer server, UUID playerUuid) {
        if (playerUuid == null) return List.of();
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayer(playerUuid);
            if (online != null) {
                return new ArrayList<>(MailboxComponent.KEY.get(online).getMails());
            }
        }
        Map<UUID, Mail> merged = new LinkedHashMap<>();
        if (MysqlPlayerDataStore.isAvailable()) {
            try {
                Map<String, MysqlPlayerDataStore.SyncRecord> records =
                        MysqlPlayerDataStore.loadBatchAsync(playerUuid, List.of(DB_KEY)).get(BLOCKING_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
                MysqlPlayerDataStore.SyncRecord record = records.get(DB_KEY);
                if (record != null && record.payload() != null) {
                    for (JsonElement e : parseArray(record.payload())) {
                        Mail m = Mail.fromJsonMeta(GSON.toJson(e));
                        if (!m.isExpired()) merged.put(m.id, m);
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("读取离线 MySQL 邮箱失败: player={}", playerUuid, e);
            }
        }
        var pending = readLocalPending(playerUuid);
        if (pending != null) for (Mail m : pending) {
            if (!m.isExpired()) merged.putIfAbsent(m.id, m);
        }
        return new ArrayList<>(merged.values());
    }

    /** 管理员删除指定玩家（在线或离线）的某一封邮件。 */
    public static synchronized boolean adminDeleteMail(MinecraftServer server, UUID playerUuid, UUID mailId) {
        if (playerUuid == null || mailId == null) return false;
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayer(playerUuid);
            if (online != null) {
                MailboxComponent box = MailboxComponent.KEY.get(online);
                boolean removed = box.forceDeleteMail(mailId);
                if (removed) box.sync();
                return removed;
            }
        }
        boolean changed = false;
        List<Mail> pending = readLocalPending(playerUuid);
        if (pending == null) return false;
        if (pending.removeIf(m -> mailId.equals(m.id))) {
            if (!writeLocalPending(playerUuid, pending)) return false;
            changed = true;
        }
        if (MysqlPlayerDataStore.isAvailable()) {
            try {
                Map<String, MysqlPlayerDataStore.SyncRecord> records =
                        MysqlPlayerDataStore.loadBatchAsync(playerUuid, List.of(DB_KEY)).get(BLOCKING_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
                MysqlPlayerDataStore.SyncRecord record = records.get(DB_KEY);
                if (record != null && record.payload() != null) {
                    JsonArray arr = parseArray(record.payload());
                    JsonArray next = new JsonArray();
                    boolean found = false;
                    for (JsonElement el : arr) {
                        if (el.isJsonObject() && el.getAsJsonObject().has("id")
                                && mailId.toString().equals(el.getAsJsonObject().get("id").getAsString())) {
                            found = true;
                        } else {
                            next.add(el);
                        }
                    }
                    if (found) {
                        return MysqlPlayerDataStore.saveBatchForceBlocking(
                                playerUuid, Map.of(DB_KEY, GSON.toJson(next)),
                                System.currentTimeMillis(), BLOCKING_TIMEOUT_MS);
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("管理员删除离线 MySQL 邮件失败: player={}, mail={}", playerUuid, mailId, e);
                return false;
            }
        }
        return changed;
    }

    /** 管理员清空指定玩家（在线或离线）的全部邮件。 */
    public static synchronized int adminClearMailbox(MinecraftServer server, UUID playerUuid) {
        if (playerUuid == null) return 0;
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayer(playerUuid);
            if (online != null) {
                MailboxComponent box = MailboxComponent.KEY.get(online);
                int n = box.getMails().size();
                box.clearAllMails();
                box.sync();
                return n;
            }
        }
        int count = peek(server, playerUuid).size();
        if (MysqlPlayerDataStore.isAvailable()) {
            try {
                if (!MysqlPlayerDataStore.saveBatchForceBlocking(
                        playerUuid, Map.of(DB_KEY, "[]"),
                        System.currentTimeMillis(), BLOCKING_TIMEOUT_MS)) return -1;
            } catch (Exception e) {
                LOGGER.warn("管理员清空离线 MySQL 邮箱失败: player={}", playerUuid, e);
                return -1;
            }
        }
        return deleteLocalPendingFile(playerUuid) ? count : -1;
    }

    // =========================================================================
    // 玩家名册与单个离线玩家精准解析
    // =========================================================================

    /** 记录上线玩家的 UUID 与名称到本地目录，确保离线也能随时被找到。 */
    public static synchronized void recordKnownPlayer(UUID uuid, String name) {
        if (uuid == null || name == null || name.isBlank()) return;
        Map<UUID, StoredPlayer> map = loadStoredKnownPlayers();
        map.put(uuid, new StoredPlayer(name, System.currentTimeMillis()));
        saveStoredKnownPlayers(map);
    }

    /** 按玩家名（忽略大小写）或 UUID 解析单个在线/离线玩家。 */
    @Nullable
    public static KnownPlayer resolvePlayer(MinecraftServer server, String query) {
        if (query == null || query.isBlank()) return null;
        String trimmed = query.trim();

        // 1. 直接解析 UUID
        try {
            UUID directUuid = UUID.fromString(trimmed);
            if (server != null) {
                ServerPlayer online = server.getPlayerList().getPlayer(directUuid);
                if (online != null) {
                    return new KnownPlayer(directUuid, online.getGameProfile().getName(), true, System.currentTimeMillis());
                }
            }
            for (KnownPlayer kp : allKnownPlayers(server)) {
                if (directUuid.equals(kp.uuid())) return kp;
            }
            return new KnownPlayer(directUuid, directUuid.toString().substring(0, 8), false, 0L);
        } catch (IllegalArgumentException ignored) {
        }

        // 2. 先查在线玩家
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.getGameProfile().getName().equalsIgnoreCase(trimmed)) {
                    return new KnownPlayer(p.getUUID(), p.getGameProfile().getName(), true, System.currentTimeMillis());
                }
            }
        }

        // 3. 查合并后的历史已知玩家目录（known_players.json + usercache.json）
        for (KnownPlayer kp : allKnownPlayers(server)) {
            if (kp.name().equalsIgnoreCase(trimmed)) {
                return kp;
            }
        }

        // 4. 兜底查服务端 GameProfileCache
        if (server != null) {
            GameProfileCache cache = server.getProfileCache();
            if (cache != null) {
                Optional<GameProfile> opt = cache.get(trimmed);
                if (opt.isPresent()) {
                    GameProfile gp = opt.get();
                    recordKnownPlayer(gp.getId(), gp.getName());
                    return new KnownPlayer(gp.getId(), gp.getName(), false, 0L);
                }
            }
        }
        return null;
    }

    /** 返回全服所有已知玩家（在线优先，其后按最近活跃时间倒序）。 */
    public static List<KnownPlayer> allKnownPlayers(MinecraftServer server) {
        Map<UUID, KnownPlayer> map = new LinkedHashMap<>();
        Set<UUID> onlineIds = new HashSet<>();
        long now = System.currentTimeMillis();

        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                onlineIds.add(p.getUUID());
                map.put(p.getUUID(), new KnownPlayer(p.getUUID(), p.getGameProfile().getName(), true, now));
            }
        }

        for (Map.Entry<UUID, StoredPlayer> e : loadStoredKnownPlayers().entrySet()) {
            if (!onlineIds.contains(e.getKey())) {
                map.putIfAbsent(e.getKey(), new KnownPlayer(e.getKey(), e.getValue().name, false, e.getValue().lastSeenMs));
            }
        }

        for (Map.Entry<UUID, String> e : readUsercache(server).entrySet()) {
            if (!onlineIds.contains(e.getKey())) {
                map.putIfAbsent(e.getKey(), new KnownPlayer(e.getKey(), e.getValue(), false, 0L));
            }
        }

        List<KnownPlayer> result = new ArrayList<>(map.values());
        result.sort(Comparator
                .comparing(KnownPlayer::online).reversed()
                .thenComparing(Comparator.comparingLong(KnownPlayer::lastSeenMs).reversed())
                .thenComparing(kp -> kp.name().toLowerCase()));
        return result;
    }

    /** 兼容旧调用：返回服务器见过的全部玩家 UUID -> 名字。 */
    public static Map<UUID, String> knownPlayers(MinecraftServer server) {
        Map<UUID, String> out = new LinkedHashMap<>();
        for (KnownPlayer kp : allKnownPlayers(server)) {
            out.put(kp.uuid(), kp.name());
        }
        return out;
    }

    // =========================================================================
    // 本地文件读写（原子写入防损坏）
    // =========================================================================

    private static Path pendingFile(UUID uuid) {
        return PENDING_DIR.resolve(uuid.toString() + ".json");
    }

    public static synchronized boolean queuePending(UUID uuid, Mail mail) {
        List<Mail> existing = readLocalPending(uuid);
        if (existing == null) return false;
        boolean dup = existing.stream().anyMatch(m -> m.id.equals(mail.id));
        if (!dup) {
            existing.add(mail);
        }
        return writeLocalPending(uuid, existing);
    }

    private static List<Mail> readLocalPending(UUID uuid) {
        List<Mail> out = new ArrayList<>();
        Path file = pendingFile(uuid);
        if (!Files.isRegularFile(file)) return out;
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            for (JsonElement el : parseArray(raw)) {
                out.add(Mail.fromJsonMeta(GSON.toJson(el)));
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("读取本地离线待收邮件失败，保留原文件: {}", file, e);
            return null;
        }
        return out;
    }

    private static boolean writeLocalPending(UUID uuid, List<Mail> mails) {
        if (mails == null || mails.isEmpty()) {
            return deleteLocalPendingFile(uuid);
        }
        JsonArray arr = new JsonArray();
        for (Mail m : mails) {
            if (m != null && !m.isExpired()) {
                arr.add(JsonParser.parseString(m.toJson()));
            }
        }
        return writeAtomic(pendingFile(uuid), PRETTY_GSON.toJson(arr));
    }

    private static boolean deleteLocalPendingFile(UUID uuid) {
        try {
            Files.deleteIfExists(pendingFile(uuid));
            return true;
        } catch (IOException error) {
            LOGGER.warn("无法清理待收邮件 {}", uuid, error);
            return false;
        }
    }

    private record StoredPlayer(String name, long lastSeenMs) {
    }

    private static Map<UUID, StoredPlayer> loadStoredKnownPlayers() {
        Map<UUID, StoredPlayer> out = new LinkedHashMap<>();
        if (!Files.isRegularFile(KNOWN_PLAYERS_FILE)) return out;
        try {
            String raw = Files.readString(KNOWN_PLAYERS_FILE, StandardCharsets.UTF_8);
            JsonElement el = JsonParser.parseString(raw);
            if (el.isJsonObject()) {
                for (var entry : el.getAsJsonObject().entrySet()) {
                    try {
                        UUID id = UUID.fromString(entry.getKey());
                        if (entry.getValue().isJsonObject()) {
                            JsonObject obj = entry.getValue().getAsJsonObject();
                            String name = obj.has("name") ? obj.get("name").getAsString() : "";
                            long seen = obj.has("lastSeenMs") ? obj.get("lastSeenMs").getAsLong() : 0L;
                            if (!name.isBlank()) out.put(id, new StoredPlayer(name, seen));
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[Mail] Failed to load known_players.json", e);
        }
        return out;
    }

    private static void saveStoredKnownPlayers(Map<UUID, StoredPlayer> map) {
        JsonObject root = new JsonObject();
        for (var e : map.entrySet()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", e.getValue().name);
            obj.addProperty("lastSeenMs", e.getValue().lastSeenMs);
            root.add(e.getKey().toString(), obj);
        }
        writeAtomic(KNOWN_PLAYERS_FILE, PRETTY_GSON.toJson(root));
    }

    private static Map<UUID, String> readUsercache(MinecraftServer server) {
        Map<UUID, String> out = new LinkedHashMap<>();
        if (server == null) return out;
        Path cache = server.getServerDirectory().resolve("usercache.json");
        if (!Files.isRegularFile(cache)) return out;
        try (Reader reader = Files.newBufferedReader(cache, StandardCharsets.UTF_8)) {
            JsonElement el = JsonParser.parseReader(reader);
            if (!el.isJsonArray()) return out;
            for (JsonElement e : el.getAsJsonArray()) {
                if (!e.isJsonObject()) continue;
                var obj = e.getAsJsonObject();
                if (!obj.has("uuid") || !obj.has("name")) continue;
                try {
                    out.put(UUID.fromString(obj.get("uuid").getAsString()),
                            obj.get("name").getAsString());
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (IOException e) {
            LOGGER.warn("读取 usercache.json 失败", e);
        }
        return out;
    }

    private static boolean containsMailId(JsonArray arr, UUID id) {
        String idStr = id.toString();
        for (JsonElement el : arr) {
            if (el.isJsonObject() && el.getAsJsonObject().has("id")
                    && idStr.equals(el.getAsJsonObject().get("id").getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static JsonArray parseArray(String json) {
        if (json == null || json.isBlank()) {
            return new JsonArray();
        }
        try {
            JsonElement el = JsonParser.parseString(json);
            if (el.isJsonArray()) {
                return el.getAsJsonArray();
            }
            JsonArray arr = new JsonArray();
            arr.add(el);
            return arr;
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("邮箱 JSON 解析失败，保留原始数据", error);
        }
    }

    private static boolean writeAtomic(Path target, String content) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException fallback) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            LOGGER.warn("写入离线邮件文件失败: {}", target, e);
            return false;
        }
    }
}
