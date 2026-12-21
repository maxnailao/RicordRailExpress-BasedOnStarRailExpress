package io.wifi.starrailexpress.game.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import com.google.gson.JsonParseException;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class ServerMapConfig {
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private transient boolean loadFailed;
    private static ServerMapConfig instance;

    private List<MapEntry> maps = new ArrayList<>(MapConfig.createDefaultConfig().getMaps());

    public static synchronized ServerMapConfig getInstance(ServerLevel sl) {
        return getInstance(sl.getServer());
    }

    public static synchronized ServerMapConfig getInstance(MinecraftServer sl) {
        if (instance == null) {
            try {
                instance = loadOrCreateConfig(sl);
            } catch (JsonParseException | UncheckedIOException error) {
                SRE.LOGGER.error("Cannot load train_vote_maps.json, using in-memory defaults", error);
                instance = new ServerMapConfig();
                instance.loadFailed = true;
            }
        }
        return instance;
    }

    public static synchronized void reload(MinecraftServer sl) {
        instance = loadOrCreateConfig(sl);
    }

    public static synchronized void reload(ServerLevel sl) {
        reload(sl.getServer());
    }

    public static synchronized void clear() {
        instance = null;
        cache_maps = new ArrayList<>();
    }

    public List<MapEntry> getRandomMaps() {
        return getRandomMaps(SREConfig.instance().mapRandomCount);
    }

    public static List<MapEntry> cache_maps = new ArrayList<>();

    public List<MapEntry> getRandomMaps(int count) {
        if (SRE.SERVER == null) {
            return getRandomMaps(count, null);
        }

        return getRandomMaps(count, MapVotingComponent.KEY.get(SRE.SERVER.overworld()).getPresetGameMode());
    }

    public List<MapEntry> getRandomMaps(int count, String gameMode) {

        ArrayList<MapEntry> a = new ArrayList<>(this.maps);
        int pCount = -1;
        if (SRE.SERVER != null) {
            pCount = SRE.SERVER.getPlayerCount();
        }
        final int playerCount = pCount;
        a.removeIf(
                mapEntry -> !mapEntry.canSelect
                        || mapEntry.weight <= 0
                        || (!mapEntry.isSupportedGameMode(gameMode))
                        || (playerCount >= 0
                                &&
                                ((mapEntry.maxCount >= 0 && playerCount > mapEntry.maxCount)
                                        || (mapEntry.minCount >= 0 && playerCount < mapEntry.minCount))));
        if (count < 0) {
            cache_maps = a;
            return a;
        }

        List<MapEntry> mapEntries = new ArrayList<>(Math.min(count, a.size()));
        int targetCount = Math.min(count, a.size());
        while (mapEntries.size() < targetCount && !a.isEmpty()) {
            long totalWeight = 0;
            for (MapEntry mapEntry : a) {
                totalWeight += mapEntry.weight;
            }

            long selected = ThreadLocalRandom.current().nextLong(totalWeight);
            int selectedIndex = 0;
            for (; selectedIndex < a.size(); selectedIndex++) {
                selected -= a.get(selectedIndex).weight;
                if (selected < 0) {
                    break;
                }
            }

            mapEntries.add(a.remove(selectedIndex));
        }
        cache_maps = mapEntries;
        return mapEntries;
    }

    private static ServerMapConfig loadOrCreateConfig(MinecraftServer server) {
        ServerMapConfig config = new ServerMapConfig();
        Path path = server.getWorldPath(LevelResource.ROOT).resolve("train_vote_maps.json");
        boolean create = Files.notExists(path);
        if (!create) {
            config.readConfig(path);
        }
        int added = config.discoverUnregisteredMaps(server);
        if (create || added > 0) {
            config.saveConfig(server);
        }
        if (added > 0) {
            SRE.LOGGER.info("Registered {} new maps with voting disabled", added);
        }
        return config;
    }

    private void readConfig(Path path) {
        // 重载时保留上一份可用配置，解析失败不能覆盖磁盘上的原文件。
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            MapConfig loaded = gson.fromJson(reader, MapConfig.class);
            if (loaded == null || loaded.getMaps() == null) {
                throw new JsonParseException("Missing maps array in " + path);
            }
            maps = loaded.getMaps();
            int before = maps.size();
            maps.removeIf(entry -> !MapEntry.hasValidId(entry));
            if (maps.size() != before) {
                SRE.LOGGER.warn("Skipped {} map entries with invalid IDs in {}", before - maps.size(), path);
            }
            for (MapEntry entry : maps) {
                if (entry.gameModes != null) entry.gameModes.removeIf(java.util.Objects::isNull);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private boolean canRegister(String id) {
        return MapPackageRepository.isValidMapId(id) && !"random".equalsIgnoreCase(id.trim())
                && getMapById(id) == null;
    }

    private void addDisabledMap(String id, MapEntry entry) {
        entry.id = id;
        if (entry.description == null) entry.description = "";
        if (entry.color == null) entry.color = "0xFFFFFFFF";
        if (entry.displayName == null || entry.displayName.isBlank()) entry.displayName = id;
        entry.canSelect = false;
        entry.weight = 1;
        if (entry.gameModes == null) entry.gameModes = new ArrayList<>();
        entry.gameModes.removeIf(java.util.Objects::isNull);
        maps.add(entry);
    }

    public boolean ensureMapRegistered(MinecraftServer server, String id) {
        if (!canRegister(id)) return false;
        addDisabledMap(id, new MapEntry());
        saveConfig(server);
        return true;
    }

    private int discoverUnregisteredMaps(MinecraftServer server) {
        int before = maps.size();
        for (String id : MapPackageRepository.listAllMapIds(server, true)) {
            if (!canRegister(id)) continue;
            MapEntry entry = MapPackageRepository.peekManifestSync(server, id)
                    .map(peek -> peek.manifest().toVoteEntry())
                    .orElseGet(MapEntry::new);
            addDisabledMap(id, entry);
        }
        return maps.size() - before;
    }

    public void saveConfig(MinecraftServer server) {
        Path path = server.getWorldPath(LevelResource.ROOT).resolve("train_vote_maps.json");
        if (loadFailed) {
            SRE.LOGGER.error("Cannot save {} until the invalid configuration is repaired and reloaded", path);
            return;
        }
        try {
            Files.createDirectories(path.getParent());
            Path tmp = Files.createTempFile(path.getParent(), "train_vote_maps-", ".tmp");
            try {
                Files.writeString(tmp, gson.toJson(this), StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException | RuntimeException error) {
            SRE.LOGGER.error("Cannot save {}", path, error);
        }
    }

    public List<MapConfig.MapEntry> getMaps() {
        return maps;
    }

    public MapConfig.MapEntry getMapById(String id) {
        if (maps != null) {
            for (MapConfig.MapEntry entry : maps) {
                if (entry.getId().equals(id)) {
                    return entry;
                }
            }
        }
        return null;
    }
}
