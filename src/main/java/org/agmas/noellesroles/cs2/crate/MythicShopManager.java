package org.agmas.noellesroles.cs2.crate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.noellesroles.Noellesroles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * {@link MythicShopService} 的持久化实现。
 * <p>
 * 配置文件位于 {@code <gameDir>/config/sre_mythic_shop.json}，
 * 管理员可在 GUI 中自由上架/下架并设定每件商品的神话碎片价格，修改后异步落盘并全服热同步。
 * </p>
 */
public final class MythicShopManager implements MythicShopService {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SRE-MythicShop-IO");
        t.setDaemon(true);
        return t;
    });

    private static MythicShopManager instance;

    private final Path configFile;
    private final LinkedHashMap<String, MythicShopEntry> catalog = new LinkedHashMap<>();

    private static final class PersistedCatalog {
        List<ItemDto> items = new ArrayList<>();
    }

    private static final class ItemDto {
        String skinId;
        int shardPrice;

        ItemDto() {}

        ItemDto(String skinId, int shardPrice) {
            this.skinId = skinId;
            this.shardPrice = shardPrice;
        }
    }

    private MythicShopManager() {
        this.configFile = FabricLoader.getInstance().getGameDir()
                .resolve("config")
                .resolve("sre_mythic_shop.json");
        reload();
    }

    public static synchronized MythicShopManager getInstance() {
        if (instance == null) {
            instance = new MythicShopManager();
        }
        return instance;
    }

    @Override
    public synchronized List<MythicShopEntry> entries() {
        return List.copyOf(catalog.values());
    }

    @Override
    public synchronized Optional<MythicShopEntry> findBySkinId(String skinId) {
        if (skinId == null) return Optional.empty();
        return Optional.ofNullable(catalog.get(skinId));
    }

    @Override
    public synchronized void replaceEntries(List<MythicShopEntry> newEntries) {
        catalog.clear();
        if (newEntries != null) {
            for (MythicShopEntry entry : newEntries) {
                if (entry == null || entry.skinId() == null || !entry.skinId().contains("/")) continue;
                catalog.put(entry.skinId(), new MythicShopEntry(entry.skinId(), entry.shardPrice()));
            }
        }
        saveAsync();
        Noellesroles.LOGGER.info("[MythicShop] Updated catalog: {} items listed", catalog.size());
    }

    @Override
    public synchronized void reload() {
        catalog.clear();
        if (!Files.exists(configFile)) {
            saveAsync();
            Noellesroles.LOGGER.info("[MythicShop] Created empty mythic shop config at {}", configFile);
            return;
        }
        try {
            String json = Files.readString(configFile);
            PersistedCatalog data = GSON.fromJson(json, PersistedCatalog.class);
            if (data != null && data.items != null) {
                for (ItemDto dto : data.items) {
                    if (dto == null || dto.skinId == null || dto.skinId.isBlank() || !dto.skinId.contains("/")) {
                        continue;
                    }
                    String id = dto.skinId.trim();
                    catalog.put(id, new MythicShopEntry(id, Math.max(1, dto.shardPrice)));
                }
            }
            Noellesroles.LOGGER.info("[MythicShop] Loaded {} mythic shop items", catalog.size());
        } catch (Exception e) {
            Noellesroles.LOGGER.error("[MythicShop] Failed to load {}", configFile, e);
        }
    }

    private void saveAsync() {
        PersistedCatalog snapshot = new PersistedCatalog();
        for (MythicShopEntry e : catalog.values()) {
            snapshot.items.add(new ItemDto(e.skinId(), e.shardPrice()));
        }
        final String json = GSON.toJson(snapshot);
        final Path target = this.configFile;
        IO_EXECUTOR.execute(() -> {
            try {
                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }
                Files.writeString(target, json);
            } catch (IOException e) {
                Noellesroles.LOGGER.error("[MythicShop] Failed to save {}", target, e);
            }
        });
    }
}
