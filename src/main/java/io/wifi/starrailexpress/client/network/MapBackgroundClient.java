package io.wifi.starrailexpress.client.network;

import com.google.common.hash.Hashing;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.humbleui.skija.Image;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.gui.endfield.render.skija.MapPainter;
import io.wifi.starrailexpress.mapbackground.MapBackgroundImage;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Asset;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Chunk;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Manifest;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Request;
import net.exmo.sre.loading.texture.ConfigTexture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.CHUNK_BYTES;

public final class MapBackgroundClient {
    private static final long CACHE_BYTES = 384 * 1024 * 1024L;
    private static final long CHUNK_TIMEOUT = TimeUnit.SECONDS.toNanos(10);
    private static final int CHUNK_RETRIES = 2;

    private static Map<String, Asset> images = Map.of();
    private static long manifestVersion;
    private static String lastMapId;
    private static Asset lastAsset;
    private static int serial;
    // 服务端每位玩家只有一条传输通道，各用途独立解码，同一资源共享下载。
    private static final Map<Kind, Selection> selections = new EnumMap<>(Kind.class);
    private static final LinkedHashSet<Asset> requested = new LinkedHashSet<>();
    private static final LinkedHashMap<Asset, Thumbnail> thumbnails = new LinkedHashMap<>(32, 0.75f, true);
    private static final int MAX_THUMBNAILS = 48;

    public record Thumbnail(ResourceLocation texture, int width, int height) {
    }

    private static Download download;

    private MapBackgroundClient() {
    }

    private enum Kind {
        TEXTURE, SHOWCASE, THUMBNAIL
    }

    private enum State {
        START, CACHE, DOWNLOAD, DECODE, FINISHED
    }

    private static final class Selection {
        private final Asset asset;
        private final Kind kind;
        private State state = State.START;
        private CompletableFuture<AutoCloseable> prepared;

        private Selection(Asset asset, Kind kind) {
            this.asset = asset;
            this.kind = kind;
        }

        private void prepare(byte[] received) {
            state = received == null ? State.CACHE : State.DECODE;
            prepared = CompletableFuture.supplyAsync(() -> MapBackgroundClient.prepare(this, received), Util.ioPool());
        }
    }

    private static final class Download {
        private final Asset asset;
        private final int serial = ++MapBackgroundClient.serial;
        private final byte[] bytes;
        private int offset;
        private int retries;
        private long deadline;
        private CompletableFuture<Boolean> saved;

        private Download(Asset asset) {
            this.asset = asset;
            bytes = new byte[asset.size()];
        }
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Manifest.ID, (manifest, context) ->
                receiveManifest(manifest.images()));
        ClientPlayNetworking.registerGlobalReceiver(Chunk.ID, (chunk, context) -> receiveChunk(chunk));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickDownload();
            tickThumbnails();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            download = null;
            receiveManifest(Map.of());
        }));
    }

    private static void receiveManifest(Map<String, Asset> next) {
        if (!images.equals(next)) {
            images = next;
            lastMapId = null;
            lastAsset = null;
            manifestVersion++;
            for (Kind kind : Kind.values()) clear(kind);
            requested.clear();
            var textures = Minecraft.getInstance().getTextureManager();
            for (Thumbnail thumbnail : thumbnails.values()) {
                if (thumbnail != null) textures.release(thumbnail.texture());
            }
            thumbnails.clear();
            if (download != null && !images.containsValue(download.asset)) {
                download = null;
            }
        }
    }

    public static long manifestVersion() {
        return manifestVersion;
    }

    public static Asset asset(String mapId) {
        if (!Objects.equals(lastMapId, mapId)) {
            lastMapId = mapId;
            lastAsset = mapId == null ? null : images.get(MapBackgroundNetwork.normalizeKey(mapId));
        }
        return lastAsset;
    }

    public static NativeImage takeTexture(String mapId) {
        return (NativeImage) take(asset(mapId), Kind.TEXTURE);
    }

    public static Image takeShowcase(String mapId) {
        return (Image) take(asset(mapId), Kind.SHOWCASE);
    }

    public static Thumbnail thumbnail(String mapId) {
        Asset asset = asset(mapId);
        if (asset == null) return null;
        if (!thumbnails.containsKey(asset)) requested.add(asset);
        return thumbnails.get(asset);
    }

    private static void tickThumbnails() {
        Selection active = selections.get(Kind.THUMBNAIL);
        if (active == null && requested.isEmpty()) return;
        Asset asset = active == null ? requested.getFirst() : active.asset;
        NativeImage image = (NativeImage) take(asset, Kind.THUMBNAIL);
        if (selections.get(Kind.THUMBNAIL).state != State.FINISHED) return;
        requested.remove(asset);
        clear(Kind.THUMBNAIL);
        var textures = Minecraft.getInstance().getTextureManager();
        if (thumbnails.size() >= MAX_THUMBNAILS) {
            Thumbnail oldest = thumbnails.pollFirstEntry().getValue();
            if (oldest != null) textures.release(oldest.texture());
        }
        // 失败也缓存，避免坏图反复占用下载通道。
        Thumbnail thumbnail = null;
        if (image != null) {
            ResourceLocation id = textures.register("sre_map_thumbnail", new DynamicTexture(image));
            thumbnail = new Thumbnail(id, image.getWidth(), image.getHeight());
        }
        thumbnails.put(asset, thumbnail);
    }

    public static void clearSelection() {
        clear(Kind.TEXTURE);
    }

    public static void clearShowcase() {
        clear(Kind.SHOWCASE);
    }

    private static void clear(Kind kind) {
        Selection selected = selections.remove(kind);
        if (selected != null && selected.prepared != null) {
            selected.prepared.thenAccept(MapBackgroundClient::close);
        }
    }

    private static AutoCloseable take(Asset asset, Kind kind) {
        if (asset == null) {
            clear(kind);
            return null;
        }
        Selection selected = selections.get(kind);
        if (selected == null || !selected.asset.equals(asset)) {
            clear(kind);
            selected = new Selection(asset, kind);
            selections.put(kind, selected);
        }
        if (selected.state == State.START) {
            if (download != null && download.asset.equals(asset)) {
                selected.state = State.DOWNLOAD;
            } else {
                selected.prepare(null);
            }
        }
        if (selected.prepared != null && selected.prepared.isDone()) {
            AutoCloseable image = selected.prepared.getNow(null);
            selected.prepared = null;
            selected.state = selected.state == State.CACHE && image == null ? State.DOWNLOAD : State.FINISHED;
            if (image != null) {
                return image;
            }
        }
        if (selected.state == State.DOWNLOAD && download == null) {
            if (ClientPlayNetworking.canSend(Request.ID)) {
                download = new Download(asset);
                request(download);
            } else {
                selected.state = State.FINISHED;
            }
        }
        return null;
    }

    private static void request(Download transfer) {
        transfer.deadline = System.nanoTime() + CHUNK_TIMEOUT;
        ClientPlayNetworking.send(new Request(transfer.asset.hash(), transfer.offset, transfer.serial));
    }

    private static void tickDownload() {
        Download transfer = download;
        if (transfer == null) {
            return;
        }
        if (transfer.saved != null) {
            if (transfer.saved.isDone()) {
                finishDownload(transfer, transfer.saved.getNow(false));
            }
        } else if (System.nanoTime() - transfer.deadline >= 0) {
            if (transfer.retries < CHUNK_RETRIES && ClientPlayNetworking.canSend(Request.ID)) {
                transfer.retries++;
                request(transfer);
            } else {
                finishDownload(transfer, false);
            }
        }
    }

    private static void finishDownload(Download transfer, boolean valid) {
        download = null;
        for (Selection selected : selections.values()) {
            if (selected.state != State.DOWNLOAD || !selected.asset.equals(transfer.asset)) continue;
            if (valid) {
                selected.prepare(transfer.bytes);
            } else {
                selected.state = State.FINISHED;
            }
        }
    }

    private static void receiveChunk(Chunk chunk) {
        Download transfer = download;
        if (transfer == null || transfer.saved != null || chunk.serial() != transfer.serial
                || chunk.offset() != transfer.offset) {
            return;
        }
        int remaining = transfer.bytes.length - transfer.offset;
        if (chunk.data().length != Math.min(CHUNK_BYTES, remaining)) {
            finishDownload(transfer, false);
            return;
        }
        System.arraycopy(chunk.data(), 0, transfer.bytes, transfer.offset, chunk.data().length);
        transfer.offset += chunk.data().length;
        transfer.retries = 0;
        transfer.deadline = System.nanoTime() + CHUNK_TIMEOUT;
        if (transfer.offset == transfer.bytes.length) {
            transfer.saved = CompletableFuture.supplyAsync(() -> saveDownload(transfer), Util.ioPool());
        }
    }

    private static Path cacheFile(Asset asset) {
        return FabricLoader.getInstance().getGameDir().resolve("sre_map_background_cache")
                .resolve(asset.hash() + ".jpg");
    }

    private static boolean saveDownload(Download transfer) {
        try {
            if (!Hashing.sha256().hashBytes(transfer.bytes).toString().equals(transfer.asset.hash())) {
                return false;
            }
            MapBackgroundImage.validate(transfer.bytes);
            updateCache(cacheFile(transfer.asset), transfer.bytes);
            return true;
        } catch (IOException | RuntimeException exception) {
            SRE.LOGGER.debug("Could not cache server map background {}", transfer.asset.hash(), exception);
            return false;
        }
    }

    private static AutoCloseable prepare(Selection selection, byte[] received) {
        Path file = cacheFile(selection.asset);
        try {
            byte[] bytes = received;
            if (bytes == null) {
                if (!Files.isRegularFile(file) || Files.size(file) != selection.asset.size()) {
                    return null;
                }
                try (var input = Files.newInputStream(file)) {
                    bytes = input.readNBytes(selection.asset.size() + 1);
                }
                if (bytes.length != selection.asset.size()
                        || !Hashing.sha256().hashBytes(bytes).toString().equals(selection.asset.hash())) {
                    return null;
                }
                MapBackgroundImage.validate(bytes);
            }
            AutoCloseable result = switch (selection.kind) {
                case THUMBNAIL -> ConfigTexture.toNativeImage(MapBackgroundImage.decodeThumbnail(bytes));
                case TEXTURE -> ConfigTexture.toNativeImage(MapBackgroundImage.decode(bytes));
                case SHOWCASE -> MapPainter.prepareBackground(bytes);
            };
            if (result != null && received == null) {
                updateCache(file, null);
            }
            return result;
        } catch (IOException | RuntimeException exception) {
            SRE.LOGGER.debug("Could not prepare server map background {}", selection.asset.hash(), exception);
            return null;
        }
    }

    private static void updateCache(Path file, byte[] received) {
        try {
            if (received == null) {
                Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
                return;
            }
            Path directory = file.getParent();
            Files.createDirectories(directory);
            Path temporary = Files.createTempFile(directory, "background-", ".part");
            try {
                Files.write(temporary, received);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temporary);
            }
            pruneCache(directory);
        } catch (IOException exception) {
            SRE.LOGGER.debug("Could not maintain the map background cache", exception);
        }
    }

    private record CachedFile(Path path, long bytes, FileTime lastUsed) {
    }

    private static void pruneCache(Path directory) throws IOException {
        try (var paths = Files.list(directory)) {
            var cached = new java.util.ArrayList<CachedFile>();
            for (Path path : (Iterable<Path>) paths.filter(p -> p.getFileName().toString().matches("[0-9a-f]{64}\\.(?:jpg|png)"))::iterator) {
                var attributes = Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes.class);
                if (attributes.isRegularFile()) {
                    cached.add(new CachedFile(path, attributes.size(), attributes.lastModifiedTime()));
                }
            }
            long bytes = cached.stream().mapToLong(CachedFile::bytes).sum();
            if (bytes > CACHE_BYTES) {
                cached.sort(Comparator.comparing(CachedFile::lastUsed));
                for (CachedFile file : cached) {
                    if (Files.deleteIfExists(file.path())) {
                        bytes -= file.bytes();
                    }
                    if (bytes <= CACHE_BYTES) {
                        break;
                    }
                }
            }
        }
    }

    private static void close(AutoCloseable image) {
        if (image != null) {
            try {
                image.close();
            } catch (Exception exception) {
                SRE.LOGGER.debug("Could not release a map background", exception);
            }
        }
    }
}
