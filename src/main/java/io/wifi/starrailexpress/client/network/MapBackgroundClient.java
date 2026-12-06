package io.wifi.starrailexpress.client.network;

import com.google.common.hash.Hashing;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.humbleui.skija.Image;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.gui.endfield.render.skija.MapPainter;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Asset;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Chunk;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Manifest;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Request;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import static io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.CHUNK_BYTES;

public final class MapBackgroundClient {
    private static final long CACHE_BYTES = 384 * 1024 * 1024L;
    private static final long CHUNK_TIMEOUT = TimeUnit.SECONDS.toNanos(10);
    private static final int CHUNK_RETRIES = 2;
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;

    private static Map<String, Asset> images = Map.of();
    private static long manifestVersion;
    private static String lastMapId;
    private static Asset lastAsset;
    private static int serial;
    private static Selection selected;
    private static boolean decoding;

    private MapBackgroundClient() {
    }

    private enum Kind {
        TEXTURE, SHOWCASE
    }

    private enum State {
        START, DECODING, DOWNLOAD, FINISHED
    }

    private static final class Selection {
        private final Asset asset;
        private final Kind kind;
        private final int serial;
        private State state = State.START;
        private byte[] bytes;
        private int offset;
        private int retries;
        private long deadline;
        private AutoCloseable prepared;

        private Selection(Asset asset, Kind kind) {
            this.asset = asset;
            this.kind = kind;
            serial = ++MapBackgroundClient.serial;
        }
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Manifest.ID, (manifest, context) ->
                receiveManifest(manifest.images()));
        ClientPlayNetworking.registerGlobalReceiver(Chunk.ID, (chunk, context) -> receiveChunk(chunk));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clearSelection();
            receiveManifest(Map.of());
        });
    }

    private static void receiveManifest(Map<String, Asset> next) {
        if (!images.equals(next)) {
            images = next;
            lastMapId = null;
            lastAsset = null;
            manifestVersion++;
            if (selected != null && !images.containsValue(selected.asset)) {
                clearSelection();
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
        return (NativeImage) take(mapId, Kind.TEXTURE);
    }

    public static Image takeShowcase(String mapId) {
        return (Image) take(mapId, Kind.SHOWCASE);
    }

    public static void clearSelection() {
        if (selected != null) {
            close(selected.prepared);
            selected = null;
        }
    }

    private static AutoCloseable take(String mapId, Kind kind) {
        Asset asset = asset(mapId);
        if (asset == null) {
            clearSelection();
            return null;
        }
        if (selected == null || !selected.asset.equals(asset) || selected.kind != kind) {
            clearSelection();
            selected = new Selection(asset, kind);
        }
        if (selected.state == State.START && !decoding) {
            decodeAsync(selected, null);
        } else if (selected.state == State.DOWNLOAD && System.nanoTime() - selected.deadline >= 0) {
            if (selected.retries < CHUNK_RETRIES) {
                selected.retries++;
                requestChunk(selected);
            } else {
                selected.bytes = null;
                selected.state = State.FINISHED;
            }
        }
        AutoCloseable prepared = selected.prepared;
        selected.prepared = null;
        return prepared;
    }

    private static void requestChunk(Selection selection) {
        if (!ClientPlayNetworking.canSend(Request.ID)) {
            selection.bytes = null;
            selection.state = State.FINISHED;
            return;
        }
        selection.deadline = System.nanoTime() + CHUNK_TIMEOUT;
        ClientPlayNetworking.send(new Request(selection.asset.hash(), selection.offset, selection.serial));
    }

    private static void receiveChunk(Chunk chunk) {
        Selection selection = selected;
        if (selection == null || selection.state != State.DOWNLOAD || chunk.serial() != selection.serial
                || chunk.offset() != selection.offset) {
            return;
        }
        int remaining = selection.asset.size() - selection.offset;
        if (chunk.data().length != Math.min(CHUNK_BYTES, remaining)) {
            selection.bytes = null;
            selection.state = State.FINISHED;
            return;
        }
        if (selection.bytes == null) {
            selection.bytes = new byte[selection.asset.size()];
        }
        System.arraycopy(chunk.data(), 0, selection.bytes, selection.offset, chunk.data().length);
        selection.offset += chunk.data().length;
        selection.retries = 0;
        if (selection.offset == selection.asset.size()) {
            byte[] received = selection.bytes;
            selection.bytes = null;
            decodeAsync(selection, received);
        } else {
            requestChunk(selection);
        }
    }

    private static void decodeAsync(Selection selection, byte[] received) {
        decoding = true;
        selection.state = State.DECODING;
        Util.ioPool().execute(() -> {
            AutoCloseable result = prepare(selection, received);
            Minecraft.getInstance().execute(() -> {
                decoding = false;
                if (selection != selected) {
                    close(result);
                } else if (result == null && received == null) {
                    selection.state = State.DOWNLOAD;
                    requestChunk(selection);
                } else {
                    selection.prepared = result;
                    selection.state = State.FINISHED;
                }
            });
        });
    }

    private static AutoCloseable prepare(Selection selection, byte[] received) {
        Path directory = FabricLoader.getInstance().getGameDir().resolve("sre_map_background_cache");
        Path file = directory.resolve(selection.asset.hash() + ".png");
        try {
            byte[] bytes = received;
            if (bytes == null) {
                if (!Files.isRegularFile(file) || Files.size(file) != selection.asset.size()) {
                    return null;
                }
                try (var input = Files.newInputStream(file)) {
                    bytes = input.readNBytes(selection.asset.size() + 1);
                }
                if (bytes.length != selection.asset.size()) {
                    return null;
                }
            }
            if (!validPngDimensions(bytes) || !Hashing.sha256().hashBytes(bytes).toString().equals(selection.asset.hash())) {
                return null;
            }
            AutoCloseable result = switch (selection.kind) {
                case TEXTURE -> NativeImage.read(new ByteArrayInputStream(bytes));
                case SHOWCASE -> MapPainter.prepareBackground(bytes);
            };
            if (result != null) {
                updateCache(file, received);
            }
            return result;
        } catch (IOException | RuntimeException exception) {
            SRE.LOGGER.debug("Could not prepare server map background {}", selection.asset.hash(), exception);
            return null;
        }
    }

    static boolean validPngDimensions(byte[] bytes) {
        if (bytes.length < 24) {
            return false;
        }
        ByteBuffer header = ByteBuffer.wrap(bytes);
        if (header.getLong() != PNG_SIGNATURE || header.getInt() != 13 || header.getInt() != 0x49484452) {
            return false;
        }
        int width = header.getInt();
        int height = header.getInt();
        return width > 0 && height > 0 && width <= MapBackgroundNetwork.MAX_DIMENSION
                && height <= MapBackgroundNetwork.MAX_DIMENSION
                && width * height <= MapBackgroundNetwork.MAX_PIXELS;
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
            for (Path path : (Iterable<Path>) paths.filter(p -> p.getFileName().toString().matches("[0-9a-f]{64}\\.png"))::iterator) {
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
