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
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.CHUNK_BYTES;

public final class MapBackgroundServer {
    private static final int CHUNKS_PER_TICK = 8;
    private static State current;

    private MapBackgroundServer() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            current = new State(server, FabricLoader.getInstance().getConfigDir().resolve("sre/map_backgrounds"));
            current.reload();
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
        private final LinkedHashMap<ServerPlayer, Request> pending = new LinkedHashMap<>();
        private Index index = new Index(new Manifest(Map.of()), Map.of());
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
                        SRE.LOGGER.info("Loaded {} map backgrounds from {}", index.manifest().images().size(), root);
                        server.getPlayerList().getPlayers().forEach(this::sendManifest);
                    }
                });
            });
        }

        private void enqueue(ServerPlayer player, Request request) {
            byte[] image = index.files().get(request.hash());
            int offset = request.offset();
            if (image != null && offset >= 0 && offset < image.length && offset % CHUNK_BYTES == 0
                    && ServerPlayNetworking.canSend(player, Chunk.ID)) {
                pending.put(player, request);
            }
        }

        private void sendBatch() {
            for (int slot = 0; slot < CHUNKS_PER_TICK && !pending.isEmpty(); slot++) {
                var next = pending.pollFirstEntry();
                ServerPlayer player = next.getKey();
                Request request = next.getValue();
                byte[] image = index.files().get(request.hash());
                if (image == null || server.getPlayerList().getPlayer(player.getUUID()) != player) {
                    continue;
                }
                int end = Math.min(request.offset() + CHUNK_BYTES, image.length);
                ServerPlayNetworking.send(player, new Chunk(request.offset(), request.serial(),
                        Arrays.copyOfRange(image, request.offset(), end)));
                if (end < image.length) {
                    pending.put(player, new Request(request.hash(), end, request.serial()));
                }
            }
        }
    }

    record Index(Manifest manifest, Map<String, byte[]> files) {
    }

    private static String extension(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    static Index scan(Path root) {
        Map<String, Asset> images = new HashMap<>();
        Map<String, byte[]> files = new HashMap<>();
        try {
            Files.createDirectories(root);
            try (var paths = Files.walk(root)) {
                var iterator = paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> switch (extension(path)) {
                            case "png", "jpg", "jpeg" -> true;
                            default -> false;
                        })
                        .sorted(Comparator.comparing((Path path) -> !extension(path).equals("png"))
                                .thenComparing(Path::toString))
                        .iterator();
                while (iterator.hasNext() && images.size() < MapBackgroundNetwork.MAX_IMAGES) {
                    Path path = iterator.next();
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    String key = MapBackgroundNetwork.normalizeKey(relative.substring(0, relative.lastIndexOf('.')));
                    if (key.isEmpty() || key.length() > MapBackgroundNetwork.MAX_KEY_LENGTH) {
                        SRE.LOGGER.warn("Skipping map background with empty or oversized key: {}", path);
                        continue;
                    }
                    if (images.containsKey(key)) {
                        SRE.LOGGER.warn("Skipping duplicate map background for key {}: {}", key, path);
                        continue;
                    }
                    try {
                        long size = Files.size(path);
                        if (size < 1 || size > MapBackgroundNetwork.MAX_FILE_BYTES) {
                            SRE.LOGGER.warn("Skipping map background with unsupported file size: {}", path);
                            continue;
                        }
                        byte[] encoded = MapBackgroundImage.compress(path);
                        String hash = Hashing.sha256().hashBytes(encoded).toString();
                        Asset asset = new Asset(hash, encoded.length);
                        images.put(key, asset);
                        files.putIfAbsent(hash, encoded);
                    } catch (IOException | RuntimeException exception) {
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

}
