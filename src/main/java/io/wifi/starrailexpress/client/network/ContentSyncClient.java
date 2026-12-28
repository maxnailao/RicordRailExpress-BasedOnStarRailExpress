/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.network;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import io.wifi.starrailexpress.synccontent.ContentDataS2CPayload;
import io.wifi.starrailexpress.synccontent.ContentHandshakeS2CPayload;
import io.wifi.starrailexpress.synccontent.ContentRequestC2SPayload;
import io.wifi.starrailexpress.synccontent.SyncCodec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 自定义内容同步的客户端：**本地磁盘缓存 + 按需请求**。
 *
 * <p>
 * 收到握手后：本地已有同哈希缓存 → 直接应用（服务端一个字节都不用发）；没有 → 向服务端请求
 * 完整内容。收到内容后解压、校验哈希、应用到对应系统，并把内容按哈希写进本地缓存
 * （{@code config/sre_sync_cache/<通道>/}，每通道最多 {@link #MAX_CACHED_PER_CHANNEL} 份，
 * 按最近使用时间淘汰）——所以「再次加入同一台配置未变的服务器」是完全零流量的。
 *
 * <p>
 * 每个通道在后台将 JSON 解析成独立配置，返回主线程发布索引的操作。
 *
 * <p>
 * 断开连接时调用 {@link #clearSession()}：只清「本次会话已应用」的记录与内存态，
 * **保留磁盘缓存**（这正是下次零流量的前提）。
 */
@Environment(EnvType.CLIENT)
public final class ContentSyncClient {

    /** 每个通道在本地保留的缓存份数（不同服务器配置不同，故保留多份）。 */
    public static final int MAX_CACHED_PER_CHANNEL = 5;

    /** 单包压缩数据上限（与服务端 {@code ContentSyncServer.MAX_CHUNK_BYTES} 对应）。 */
    public static final int MAX_CHUNK_BYTES = 512 * 1024;

    /** 只解析配置，不在后台访问游戏状态。 */
    public interface Applier {
        Runnable prepare(String json);
    }

    private static final Path CACHE_ROOT = FabricLoader.getInstance().getConfigDir().resolve("sre_sync_cache");

    private static final Map<ContentChannel, Applier> APPLIERS = new EnumMap<>(ContentChannel.class);
    /** 本次会话已应用的哈希（含空内容的 ""）。 */
    private static final Map<ContentChannel, String> APPLIED_HASHES = new EnumMap<>(ContentChannel.class);
    /** 本次会话已应用的内容（供各系统查询，等价于旧的 getSyncedJson()）。 */
    private static final Map<ContentChannel, String> APPLIED_JSON = new EnumMap<>(ContentChannel.class);
    private static final Gson GSON = new Gson();
    private static final Map<ContentChannel, Assembly> ASSEMBLIES = new EnumMap<>(ContentChannel.class);
    private static final Map<ContentChannel, String> EXPECTED = new EnumMap<>(ContentChannel.class);
    private static final Map<ContentChannel, Prepared> READY = new EnumMap<>(ContentChannel.class);
    private static final Map<ContentChannel, Runnable> PUBLISHED = new EnumMap<>(ContentChannel.class);
    private static CompletableFuture<Void> queue = CompletableFuture.completedFuture(null);
    private static volatile long session;

    private record Prepared(String hash, String json, Runnable commit, boolean persist) {}

    static <T> T parseConfig(String json, String key, Class<T> type, Supplier<T> empty) {
        if (json.isEmpty()) return empty.get();
        var root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            throw new IllegalArgumentException("Expected array: " + key);
        }
        return GSON.fromJson(root, type);
    }

    private ContentSyncClient() {
    }

    /** 分块接收状态。 */
    private static final class Assembly {
        private final byte[][] chunks;
        private int received;

        private Assembly(int totalChunks) {
            this.chunks = new byte[Math.max(1, totalChunks)][];
        }
    }

    // ==================== 注册 ====================

    /** 注册三个同步包的接收器（客户端初始化时调用一次）。 */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ContentHandshakeS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleHandshake(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ContentDataS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleData(payload)));
    }

    /** 注册某通道的应用回调（各系统的客户端网络类在自己 register() 里调用）。 */
    public static void registerChannel(ContentChannel channel, Applier applier) {
        APPLIERS.put(channel, applier);
    }

    static boolean usesLocalServer() {
        return net.minecraft.client.Minecraft.getInstance().getSingleplayerServer() != null;
    }

    // ==================== 握手 / 数据 ====================

    private static void handleHandshake(ContentHandshakeS2CPayload payload) {
        if (payload.protocolVersion() != ContentChannel.PROTOCOL_VERSION) {
            SRE.LOGGER.warn("[ContentSync] Protocol version mismatch: server {} / client {}",
                    payload.protocolVersion(), ContentChannel.PROTOCOL_VERSION);
        }
        // 已发布的配置只在依赖发生变化时重建。
        for (ContentChannel channel : ContentChannel.LOAD_ORDER) {
            String hash = payload.hashes().get(channel.id());
            if (hash == null || !APPLIERS.containsKey(channel)) continue;
            if (!hash.isEmpty() && !SyncCodec.isValidHash(hash)) continue;
            if (!hash.equals(EXPECTED.put(channel, hash))) {
                ASSEMBLIES.remove(channel);
                READY.remove(channel);
            }
            if (hash.equals(APPLIED_HASHES.get(channel)) || READY.containsKey(channel)) continue;
            prepare(channel, hash, null);
        }
        publishReady();
    }

    private static void handleData(ContentDataS2CPayload payload) {
        ContentChannel channel = ContentChannel.byId(payload.channel());
        if (channel == null || payload.hash() == null || !payload.hash().equals(EXPECTED.get(channel))) return;
        int count = payload.totalChunks();
        int index = payload.chunkIndex();
        if (count < 1 || count > io.wifi.starrailexpress.synccontent.ContentSyncServer.MAX_COMPRESSED_BYTES / MAX_CHUNK_BYTES
                || index < 0 || index >= count || payload.data() == null || payload.data().length > MAX_CHUNK_BYTES) return;
        Assembly parts = ASSEMBLIES.get(channel);
        if (parts == null || parts.chunks.length != count) {
            parts = new Assembly(count);
            ASSEMBLIES.put(channel, parts);
        }
        if (parts.chunks[index] != null) return;
        parts.chunks[index] = payload.data();
        if (++parts.received == count) {
            ASSEMBLIES.remove(channel);
            prepare(channel, payload.hash(), parts.chunks);
        }
    }

    private static String decode(byte[][] chunks) throws IOException {
        if (chunks.length == 1) return SyncCodec.inflateToString(chunks[0]);
        int total = 0;
        for (byte[] chunk : chunks) total += chunk.length;
        byte[] merged = new byte[total];
        int offset = 0;
        for (byte[] chunk : chunks) {
            System.arraycopy(chunk, 0, merged, offset, chunk.length);
            offset += chunk.length;
        }
        return SyncCodec.inflateToString(merged);
    }

    private static void enqueue(Runnable work) {
        queue = queue.thenRunAsync(work, net.minecraft.Util.ioPool()).exceptionally(error -> {
            SRE.LOGGER.error("[ContentSync] Cache task failed", error);
            return null;
        });
    }

    private static void prepare(ContentChannel channel, String hash, @Nullable byte[][] chunks) {
        long generation = session;
        Applier applier = APPLIERS.get(channel);
        Minecraft client = Minecraft.getInstance();
        enqueue(() -> {
            if (generation != session) return;
            try {
                String json = hash.isEmpty() ? "" : chunks == null ? readCache(channel, hash) : decode(chunks);
                if (json == null) {
                    client.execute(() -> {
                        if (generation == session && hash.equals(EXPECTED.get(channel))
                                && !hash.equals(APPLIED_HASHES.get(channel)) && client.getConnection() != null) {
                            ClientPlayNetworking.send(new ContentRequestC2SPayload(channel.id(), hash));
                        }
                    });
                    return;
                }
                if (chunks != null && !hash.isEmpty() && !SyncCodec.hash(channel, json).equals(hash)) {
                    throw new IOException("Content hash mismatch");
                }
                Prepared ready = new Prepared(hash, json, applier.prepare(json), chunks != null && !hash.isEmpty());
                client.execute(() -> {
                    if (generation != session || !hash.equals(EXPECTED.get(channel))
                            || hash.equals(APPLIED_HASHES.get(channel))) return;
                    READY.put(channel, ready);
                    publishReady();
                });
            } catch (Exception error) {
                SRE.LOGGER.error("[ContentSync] Failed to prepare {}", channel.id(), error);
            }
        });
    }

    /** 物品先于职业、职业先于修饰符。未变的依赖项复用已解析配置，整批只重建一次。 */
    private static void publishReady() {
        var refresh = java.util.EnumSet.noneOf(ContentChannel.class);
        for (ContentChannel channel : ContentChannel.LOAD_ORDER) {
            Prepared ready = READY.get(channel);
            if (ready == null && !refresh.contains(channel)) continue;
            boolean waiting = false;
            for (ContentChannel parent : ContentChannel.LOAD_ORDER) {
                String target = EXPECTED.get(parent);
                if (target != null && parent.dependentsTransitive().contains(channel)
                        && !target.equals(APPLIED_HASHES.get(parent))) {
                    waiting = true;
                    break;
                }
            }
            if (waiting) continue;
            Runnable previous = PUBLISHED.get(channel);
            if (ready == null && (previous == null || !EXPECTED.get(channel).equals(APPLIED_HASHES.get(channel)))) continue;
            READY.remove(channel);
            try {
                Runnable commit = ready == null ? previous : ready.commit();
                commit.run();
                if (ready != null) {
                    PUBLISHED.put(channel, commit);
                    APPLIED_HASHES.put(channel, ready.hash());
                    APPLIED_JSON.put(channel, ready.json());
                    if (ready.persist()) enqueue(() -> writeCache(channel, ready.hash(), ready.json()));
                }
                refresh.addAll(channel.dependents());
            } catch (RuntimeException error) {
                SRE.LOGGER.error("[ContentSync] Failed to publish {}", channel.id(), error);
                try {
                    if (previous != null) previous.run();
                    else APPLIERS.get(channel).prepare("").run();
                    if (ready == null) APPLIED_HASHES.remove(channel);
                    refresh.addAll(channel.dependents());
                } catch (RuntimeException rollback) {
                    APPLIED_HASHES.remove(channel);
                    APPLIED_JSON.remove(channel);
                    PUBLISHED.remove(channel);
                    SRE.LOGGER.error("[ContentSync] Failed to restore {}", channel.id(), rollback);
                }
            }
        }
    }

    /** 本次会话该通道已应用的内容（未同步返回 null）。 */
    @Nullable
    public static String appliedJson(ContentChannel channel) {
        return APPLIED_JSON.get(channel);
    }

    /** 本次会话该通道已应用的哈希（未同步返回 null）。 */
    @Nullable
    public static String appliedHash(ContentChannel channel) {
        return APPLIED_HASHES.get(channel);
    }

    // ==================== 本地缓存 ====================

    private static Path channelCacheDir(ContentChannel channel) {
        return CACHE_ROOT.resolve(channel.id());
    }

    private static Path cacheFile(ContentChannel channel, String hash) {
        return channelCacheDir(channel).resolve(hash + ".json");
    }

    /** 读缓存并校验哈希（文件损坏 / 不是同一份内容都按未命中处理）。 */
    @Nullable
    private static String readCache(ContentChannel channel, String hash) {
        Path file = cacheFile(channel, hash);
        if (!SyncCodec.isValidHash(hash) || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            if (!SyncCodec.hash(channel, json).equals(hash)) {
                Files.deleteIfExists(file);
                return null;
            }
            touch(file);
            return json;
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to read cached content {}", file, e);
            return null;
        }
    }

    private static void writeCache(ContentChannel channel, String hash, String json) {
        try {
            Path dir = channelCacheDir(channel);
            Files.createDirectories(dir);
            Path file = cacheFile(channel, hash);
            Files.writeString(file, json, StandardCharsets.UTF_8);
            touch(file);
            enforceLimit(dir);
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to persist synced content for {}", channel.id(), e);
        }
    }

    private static void touch(Path file) {
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
        }
    }

    /** 超过上限时按最近使用时间淘汰最旧的缓存。 */
    private static void enforceLimit(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(Files::isRegularFile).toList();
            if (files.size() <= MAX_CACHED_PER_CHANNEL) {
                return;
            }
            files.stream()
                    .sorted(Comparator.comparingLong(ContentSyncClient::lastModified))
                    .limit(files.size() - MAX_CACHED_PER_CHANNEL)
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to clean cache dir {}", dir, e);
        }
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    // ==================== 会话清理 ====================

    /**
     * 断开连接 / 离开世界时调用：清掉「本次会话已应用」的记录与未接收完的分块，
     * 磁盘缓存保留（下次加入同一台服务器可以直接命中）。
     */
    public static void clearSession() {
        session++;
        EXPECTED.clear();
        READY.clear();
        PUBLISHED.clear();
        APPLIED_HASHES.clear();
        APPLIED_JSON.clear();
        ASSEMBLIES.clear();
    }

    /** 清掉全部本地缓存（调试 / 排障用）。 */
    public static void clearDiskCache() {
        try {
            if (!Files.isDirectory(CACHE_ROOT)) {
                return;
            }
            try (Stream<Path> stream = Files.walk(CACHE_ROOT)) {
                stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                });
            }
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to clear disk cache", e);
        }
    }
}
