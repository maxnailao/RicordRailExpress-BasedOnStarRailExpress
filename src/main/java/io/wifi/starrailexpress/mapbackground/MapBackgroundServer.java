package io.wifi.starrailexpress.mapbackground;

import com.google.common.hash.Hashing;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Asset;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Chunk;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Manifest;
import io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.Request;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.CHUNK_BYTES;

public final class MapBackgroundServer {
    // One read batch at a time, with at most two 128 KiB chunks per server tick.
    static final int CHUNKS_PER_TICK = 2;
    private static State current;

    private MapBackgroundServer() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (server.isDedicatedServer()) {
                current = new State(server, FabricLoader.getInstance().getConfigDir().resolve("sre/map_backgrounds"));
                current.reload();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (active(server) != null) {
                current = null;
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            State state = active(server);
            if (state != null) {
                state.sendManifest(handler.player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            State state = active(server);
            if (state != null) {
                state.pending.remove(handler.player);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            State state = active(server);
            if (state != null) {
                state.sendBatch();
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (request, context) -> {
            State state = active(context.server());
            if (state != null) {
                state.enqueue(context.player(), request);
            }
        });
    }

    private static State active(MinecraftServer server) {
        return current != null && current.server == server ? current : null;
    }

    public static void reload(MinecraftServer server) {
        State state = active(server);
        if (state != null) {
            state.reload();
        }
    }

    private static final class State {
        private final MinecraftServer server;
        private final Path root;
        private final Map<ServerPlayer, Request> pending = new LinkedHashMap<>();
        private Index index = new Index(new Manifest(Map.of()), Map.of());
        private boolean reading;
        private boolean scanning;
        private boolean scanAgain;

        private State(MinecraftServer server, Path root) {
            this.server = server;
            this.root = root;
        }

        private void sendManifest(ServerPlayer player) {
            if (ServerPlayNetworking.canSend(player, Manifest.ID)) {
                ServerPlayNetworking.send(player, index.manifest());
            }
        }

        private void reload() {
            if (scanning) {
                scanAgain = true;
                return;
            }
            scanning = true;
            Util.ioPool().execute(() -> {
                Index next = scan(root);
                server.execute(() -> {
                    if (current != this) {
                        return;
                    }
                    scanning = false;
                    if (scanAgain) {
                        scanAgain = false;
                        reload();
                        return;
                    }
                    if (next != null) {
                        index = next;
                        server.getPlayerList().getPlayers().forEach(this::sendManifest);
                    }
                });
            });
        }

        private void enqueue(ServerPlayer player, Request request) {
            Entry entry = index.files().get(request.hash());
            int offset = request.offset();
            if (entry != null && offset >= 0 && offset < entry.asset().size() && offset % CHUNK_BYTES == 0
                    && ServerPlayNetworking.canSend(player, Chunk.ID)) {
                pending.put(player, request);
            }
        }

        private void sendBatch() {
            if (reading || pending.isEmpty()) {
                return;
            }
            List<Job> jobs = new ArrayList<>(CHUNKS_PER_TICK);
            var iterator = pending.entrySet().iterator();
            for (int slot = 0; slot < CHUNKS_PER_TICK && iterator.hasNext(); slot++) {
                var next = iterator.next();
                Request request = next.getValue();
                Entry entry = index.files().get(request.hash());
                if (entry != null) {
                    jobs.add(new Job(next.getKey(), request, entry));
                }
                iterator.remove();
            }
            if (jobs.isEmpty()) {
                return;
            }
            reading = true;
            Util.ioPool().execute(() -> {
                List<Chunk> chunks = jobs.stream().map(MapBackgroundServer::readChunk).toList();
                server.execute(() -> deliver(jobs, chunks));
            });
        }

        private void deliver(List<Job> jobs, List<Chunk> chunks) {
            reading = false;
            if (current != this) {
                return;
            }
            for (int i = 0; i < jobs.size(); i++) {
                Job job = jobs.get(i);
                if (server.getPlayerList().getPlayer(job.player().getUUID()) == job.player()
                        && index.files().containsKey(job.request().hash())) {
                    ServerPlayNetworking.send(job.player(), chunks.get(i));
                }
            }
        }
    }

    record Entry(Path path, Asset asset) {
    }

    record Index(Manifest manifest, Map<String, Entry> files) {
    }

    private record Job(ServerPlayer player, Request request, Entry entry) {
    }

    static Index scan(Path root) {
        Map<String, Asset> images = new HashMap<>();
        Map<String, Entry> files = new HashMap<>();
        try {
            Files.createDirectories(root);
            try (var paths = Files.walk(root)) {
                var iterator = paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> path.getFileName().toString().endsWith(".png")).iterator();
                while (iterator.hasNext() && images.size() < MapBackgroundNetwork.MAX_IMAGES) {
                    Path path = iterator.next();
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    String key = relative.substring(0, relative.length() - 4);
                    if (key.length() > MapBackgroundNetwork.MAX_KEY_LENGTH
                            || !MapBackgroundNetwork.normalizeKey(key).equals(key)) {
                        continue;
                    }
                    try {
                        long size = Files.size(path);
                        if (size < 1 || size > MapBackgroundNetwork.MAX_FILE_BYTES) {
                            SRE.LOGGER.warn("Skipping map background with unsupported file size: {}", path);
                            continue;
                        }
                        String hash = com.google.common.io.Files.asByteSource(path.toFile()).hash(Hashing.sha256()).toString();
                        Asset asset = new Asset(hash, (int) size);
                        images.put(key, asset);
                        files.putIfAbsent(hash, new Entry(path, asset));
                    } catch (IOException exception) {
                        SRE.LOGGER.warn("Could not index map background {}", path, exception);
                    }
                }
            }
            return new Index(new Manifest(Map.copyOf(images)), Map.copyOf(files));
        } catch (IOException | java.io.UncheckedIOException exception) {
            SRE.LOGGER.warn("Could not scan map backgrounds in {}", root, exception);
            return null;
        }
    }

    private static Chunk readChunk(Job job) {
        Request request = job.request();
        Entry entry = job.entry();
        byte[] data;
        try {
            data = readFileChunk(entry, request.offset());
        } catch (IOException exception) {
            data = new byte[0];
            SRE.LOGGER.debug("Map background became unavailable: {}", entry.path(), exception);
        }
        return new Chunk(request.offset(), request.serial(), data);
    }

    static byte[] readFileChunk(Entry entry, int offset) throws IOException {
        int length = Math.min(CHUNK_BYTES, entry.asset().size() - offset);
        ByteBuffer buffer = ByteBuffer.allocate(length);
        try (FileChannel channel = FileChannel.open(entry.path(), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            if (channel.size() != entry.asset().size()) {
                throw new IOException("Map background size changed");
            }
            channel.position(offset);
            while (buffer.hasRemaining()) {
                if (channel.read(buffer) < 0) {
                    throw new IOException("Incomplete map background");
                }
            }
        }
        return buffer.array();
    }
}
