package io.wifi.starrailexpress.game.data;

import com.google.gson.Gson;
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
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class ServerMapConfig {
    private static final Gson gson = new Gson();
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
        if (Files.notExists(path)) {
            config.saveConfig(server);
            return config;
        }

        // 重载时保留上一份可用配置，解析失败不能覆盖磁盘上的原文件。
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            MapConfig loaded = gson.fromJson(reader, MapConfig.class);
            if (loaded == null || loaded.getMaps() == null) {
                throw new JsonParseException("Missing maps array in " + path);
            }
            config.maps = loaded.getMaps();
            int before = config.maps.size();
            config.maps.removeIf(entry -> !MapEntry.hasValidId(entry));
            if (config.maps.size() != before) {
                SRE.LOGGER.warn("Skipped {} map entries with invalid IDs in {}", before - config.maps.size(), path);
            }
            for (MapEntry entry : config.maps) {
                if (entry.gameModes != null) entry.gameModes.removeIf(java.util.Objects::isNull);
            }
            return config;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    public void saveConfig(MinecraftServer sl) {
        try {
            // 确保配置目录存在
            Path configPath = sl.getWorldPath(LevelResource.ROOT).resolve("train_vote_maps.json");

            Files.createDirectories(configPath.getParent());

            MapConfig tempConfig = new MapConfig();
            tempConfig.maps = this.maps;

            try (Writer writer = Files.newBufferedWriter(configPath, StandardCharsets.UTF_8)) {
                gson.toJson(tempConfig, writer);
            }
        } catch (IOException e) {
            e.printStackTrace();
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
