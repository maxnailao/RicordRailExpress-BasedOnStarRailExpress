package io.wifi.starrailexpress.battlepass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 独立货币「曜金券（gilded_voucher）」服务端管理器。
 * <p>
 * 优先复用 {@link MysqlPlayerDataStore} 进行跨服同步；
 * 当未启用 MySQL 或数据库不可用时，自动回退到本地 {@code config/sre_pass/players/<uuid>.voucher.json} 原子落盘，
 * 确保单机/局域网与独立服务器均可稳定持久化。
 */
public final class GildedVoucherManager {
    public static final String PART = "gilded_voucher";
    private static final Gson GSON = new GsonBuilder().create();
    private static final long FLUSH_INTERVAL_MS = 5_000L;
    private static final long FLUSH_TIMEOUT_MS = 4_000L;
    private static final Path LOCAL_DIR = Paths.get("config", "sre_pass", "players");
    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private GildedVoucherManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onDisconnect(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(GildedVoucherManager::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(GildedVoucherManager::flushAllBlocking);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ENTRIES.clear());
    }

    // ====================== 公开服务端 API ======================

    public static int getBalance(ServerPlayer player) {
        if (player == null) return 0;
        return getEntry(player.getUUID()).state.balance;
    }

    public static GildedVoucherState getSnapshot(ServerPlayer player) {
        if (player == null) return GildedVoucherState.createDefault();
        return getEntry(player.getUUID()).state.copy();
    }

    public static boolean isLoaded(UUID uuid) {
        Entry entry = ENTRIES.get(uuid);
        return entry != null && entry.loaded;
    }

    /** 只有完整落盘的余额和回执才能上报。 */
    public static boolean readyForWebsite(UUID uuid) {
        Entry e = ENTRIES.get(uuid);
        return e != null && e.online && e.loaded && !e.loadInFlight && !e.saveInFlight
                && !e.dirty && !e.loadFailed && e.database == isDatabaseEnabled()
                && (!SREConfig.instance().mysqlPlayerSyncEnabled || e.database);
    }

    public static void applyWebsiteReply(ServerPlayer player, String wallet, boolean prepare,
                                         java.util.SortedMap<Integer, Integer> grants) {
        UUID uuid = player.getUUID();
        Entry e = ENTRIES.get(uuid);
        if (!readyForWebsite(uuid) || !e.state.webWallet.equals(wallet)) return;
        if (prepare && wallet.isEmpty()) {
            e.state.webWallet = UUID.randomUUID().toString();
        } else {
            if (wallet.isEmpty()) return;
            int previous = e.state.webCheckInDay;
            for (var grant : grants.entrySet()) {
                if (grant.getKey() <= previous) continue;
                if (!e.state.creditCheckIn(grant.getKey(), grant.getValue())) break;
            }
            if (previous == e.state.webCheckInDay) return;
        }
        markDirty(player, e);
        flushAsync(uuid, e);
    }

    /** 增加曜金券（amount <= 0 时忽略）。 */
    public static boolean add(ServerPlayer player, int amount, String reason) {
        if (player == null || amount <= 0) return false;
        Entry entry = getEntry(player.getUUID());
        entry.state.balance = safeAdd(entry.state.balance, amount);
        entry.state.totalEarned = safeAdd(entry.state.totalEarned, amount);
        markDirty(player, entry);
        SRE.LOGGER.debug("[GildedVoucher] +{} for {} ({}), balance={}",
                amount, player.getGameProfile().getName(), reason, entry.state.balance);
        return true;
    }

    /** 消费曜金券；余额不足返回 false 且不扣款。 */
    public static boolean spend(ServerPlayer player, int amount, String reason) {
        if (player == null || amount <= 0) return false;
        Entry entry = getEntry(player.getUUID());
        if (entry.state.balance < amount) {
            return false;
        }
        entry.state.balance -= amount;
        entry.state.totalSpent = safeAdd(entry.state.totalSpent, amount);
        markDirty(player, entry);
        SRE.LOGGER.debug("[GildedVoucher] -{} for {} ({}), balance={}",
                amount, player.getGameProfile().getName(), reason, entry.state.balance);
        return true;
    }

    /** 管理员强制扣除（最多扣到 0，返回实际扣除数）。 */
    public static int take(ServerPlayer player, int amount, String reason) {
        if (player == null || amount <= 0) return 0;
        Entry entry = getEntry(player.getUUID());
        int actual = Math.min(entry.state.balance, amount);
        if (actual <= 0) return 0;
        entry.state.balance -= actual;
        entry.state.totalSpent = safeAdd(entry.state.totalSpent, actual);
        markDirty(player, entry);
        SRE.LOGGER.debug("[GildedVoucher] take -{} for {} ({}), balance={}",
                actual, player.getGameProfile().getName(), reason, entry.state.balance);
        return actual;
    }

    /** 管理员直接设定余额。 */
    public static void set(ServerPlayer player, int newBalance, String reason) {
        if (player == null) return;
        Entry entry = getEntry(player.getUUID());
        entry.state.balance = Math.max(0, newBalance);
        markDirty(player, entry);
        SRE.LOGGER.debug("[GildedVoucher] set {} for {} ({})",
                entry.state.balance, player.getGameProfile().getName(), reason);
    }

    public static boolean flushBlocking(UUID playerUuid) {
        Entry entry = ENTRIES.get(playerUuid);
        if (entry == null) return false;
        String json = toJson(entry.state, entry.updatedAt);
        if (isDatabaseEnabled()) {
            boolean ok = MysqlPlayerDataStore.saveBatchBlocking(
                    playerUuid,
                    Map.of(PART, json),
                    Math.max(1L, entry.updatedAt),
                    FLUSH_TIMEOUT_MS);
            if (ok) {
                entry.dirty = false;
            }
            return ok;
        }
        boolean ok = saveLocalFile(playerUuid, json);
        if (ok) {
            entry.dirty = false;
        }
        return ok;
    }

    // ====================== 生命周期与同步 ======================

    private static void onJoin(ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        entry.online = true;
        entry.database = isDatabaseEnabled();
        if (!entry.database) {
            GildedVoucherState local = loadLocalFile(player.getUUID(), entry);
            if (local != null && !entry.dirty) {
                entry.state = local;
                entry.updatedAt = Math.max(entry.updatedAt, local.version);
            }
            entry.loaded = true;
            send(player, entry);
            return;
        }
        send(player, entry);
        reloadFromDatabase(player, entry);
    }

    private static void reloadFromDatabase(ServerPlayer player, Entry entry) {
        if (!isDatabaseEnabled() || entry.loadInFlight) return;
        entry.loadInFlight = true;
        MysqlPlayerDataStore.loadBatchAsync(player.getUUID(), List.of(PART))
                .whenComplete((records, throwable) -> {
                    entry.loadInFlight = false;
                    MinecraftServer server = player.getServer();
                    if (server == null) return;
                    server.execute(() -> {
                        if (ENTRIES.get(player.getUUID()) != entry) return;
                        if (throwable != null) {
                            entry.loadFailed = true;
                            SRE.LOGGER.warn("[GildedVoucher] Failed to load DB data for {}", player.getUUID(), throwable);
                            GildedVoucherState fallback = loadLocalFile(player.getUUID(), entry);
                            if (fallback != null && !entry.dirty) {
                                entry.state = fallback;
                            }
                            entry.loaded = true;
                            send(player, entry);
                            return;
                        }
                        if (entry.dirty) {
                            // 载入前已产生本地变化，不能据此确认历史签到。
                            entry.loadFailed = true;
                            entry.loaded = true;
                            return;
                        }
                        MysqlPlayerDataStore.SyncRecord record = records.get(PART);
                        if (record != null && record.payload() != null && !record.payload().isBlank()) {
                            entry.state = fromJson(record.payload(), entry);
                            entry.updatedAt = Math.max(entry.updatedAt, record.updatedAt());
                            entry.dirty = false;
                        } else {
                            // 首次启用 MySQL 时自动从本地 JSON 迁移曜金券余额
                            GildedVoucherState local = loadLocalFile(player.getUUID(), entry);
                            if (local != null) {
                                entry.state = local;
                                entry.updatedAt = Math.max(System.currentTimeMillis(),
                                        Math.max(entry.updatedAt, local.version));
                                entry.state.version = entry.updatedAt;
                                entry.dirty = true;
                                SRE.LOGGER.info("[GildedVoucher] 玩家 {} 在 MySQL 尚无记录，已自动从本地文件迁移曜金券数据",
                                        player.getGameProfile().getName());
                            }
                        }
                        entry.loaded = true;
                        send(player, entry);
                    });
                });
    }

    private static void onDisconnect(ServerPlayer player) {
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry != null) {
            if (entry.dirty) {
                flushAsync(player.getUUID(), entry);
            }
            ENTRIES.remove(player.getUUID(), entry);
        }
    }

    private static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Entry entry = ENTRIES.get(player.getUUID());
            if (entry == null || !entry.online || !entry.dirty || entry.saveInFlight
                    || now - entry.lastFlushAt < FLUSH_INTERVAL_MS) {
                continue;
            }
            flushAsync(player.getUUID(), entry);
        }
    }

    private static void flushAsync(UUID uuid, Entry entry) {
        if (entry.loadInFlight) return;
        entry.saveInFlight = true;
        entry.dirty = false;
        entry.lastFlushAt = System.currentTimeMillis();
        long updatedAt = Math.max(1L, entry.updatedAt);
        String json = toJson(entry.state, updatedAt);

        if (isDatabaseEnabled()) {
            MysqlPlayerDataStore.saveBatchAsync(uuid, Map.of(PART, json), updatedAt)
                    .whenComplete((success, throwable) -> {
                        if (throwable != null || !Boolean.TRUE.equals(success)) {
                            entry.dirty = true;
                            if (throwable != null) {
                                SRE.LOGGER.warn("[GildedVoucher] Failed to save DB data for {}", uuid, throwable);
                            }
                        }
                        entry.saveInFlight = false;
                    });
        } else {
            boolean ok = saveLocalFile(uuid, json);
            entry.saveInFlight = false;
            if (!ok) {
                entry.dirty = true;
            }
        }
    }

    private static void flushAllBlocking(MinecraftServer server) {
        for (UUID uuid : ENTRIES.keySet()) {
            flushBlocking(uuid);
        }
    }

    private static Entry getEntry(UUID uuid) {
        return ENTRIES.computeIfAbsent(uuid, ignored -> new Entry());
    }

    private static void markDirty(ServerPlayer player, Entry entry) {
        entry.updatedAt = Math.max(System.currentTimeMillis(), entry.updatedAt + 1L);
        entry.state.version = entry.updatedAt;
        entry.dirty = true;
        send(player, entry);
    }

    private static void send(ServerPlayer player, Entry entry) {
        ServerPlayNetworking.send(player,
                new PlayerDataPartSyncPayload(player.getUUID(), PART, toJson(entry.state, entry.updatedAt), entry.updatedAt));
    }

    private static boolean isDatabaseEnabled() {
        return SREConfig.instance().mysqlPlayerSyncEnabled && MysqlPlayerDataStore.isAvailable();
    }

    private static GildedVoucherState loadLocalFile(UUID uuid, Entry entry) {
        Path file = LOCAL_DIR.resolve(uuid + ".voucher.json");
        if (Files.notExists(file)) return null;
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            return fromJson(raw, entry);
        } catch (IOException e) {
            entry.loadFailed = true;
            SRE.LOGGER.warn("[GildedVoucher] Failed to read local file {}", file, e);
            return null;
        }
    }

    private static boolean saveLocalFile(UUID uuid, String json) {
        try {
            Files.createDirectories(LOCAL_DIR);
            Path target = LOCAL_DIR.resolve(uuid + ".voucher.json");
            Path tmp = LOCAL_DIR.resolve(uuid + ".voucher.json.tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException atomicFallback) {
            try {
                Path target = LOCAL_DIR.resolve(uuid + ".voucher.json");
                Path tmp = LOCAL_DIR.resolve(uuid + ".voucher.json.tmp");
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException e) {
                SRE.LOGGER.warn("[GildedVoucher] Failed to write local file for {}", uuid, e);
                return false;
            }
        }
    }

    private static GildedVoucherState fromJson(String json, Entry entry) {
        try {
            GildedVoucherState state = GSON.fromJson(json, GildedVoucherState.class);
            if (state == null) entry.loadFailed = true;
            return state == null ? GildedVoucherState.createDefault() : state.normalized();
        } catch (RuntimeException e) {
            entry.loadFailed = true;
            return GildedVoucherState.createDefault();
        }
    }

    private static String toJson(GildedVoucherState state, long updatedAt) {
        state.version = updatedAt;
        return GSON.toJson(state.normalized());
    }

    private static int safeAdd(int a, int b) {
        long r = (long) a + (long) b;
        return r > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0L, r);
    }

    private static final class Entry {
        private GildedVoucherState state = GildedVoucherState.createDefault();
        private volatile boolean online;
        private boolean database, loadFailed;
        private volatile boolean dirty;
        private volatile boolean loaded;
        private volatile boolean loadInFlight;
        private volatile boolean saveInFlight;
        private volatile long updatedAt;
        private volatile long lastFlushAt;
    }
}
