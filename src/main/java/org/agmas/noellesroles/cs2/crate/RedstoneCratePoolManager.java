package org.agmas.noellesroles.cs2.crate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.noellesroles.Noellesroles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * {@link RedstonePoolService} 的持久化实现。
 * <p>
 * 配置文件位于 {@code <gameDir>/config/sre_redstone_crate_pool.json}，
 * 首次初始化自动填充默认神话皮肤列表；管理员可在 GUI 中自由增删任意皮肤/饰品并即时热生效。
 * </p>
 */
public final class RedstoneCratePoolManager implements RedstonePoolService {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SRE-RedstonePool-IO");
        t.setDaemon(true);
        return t;
    });

    private static RedstoneCratePoolManager instance;

    private final Path configFile;
    private final List<String> pool = new ArrayList<>();

    private static final class PersistedPool {
        List<String> skins = new ArrayList<>();
    }

    private RedstoneCratePoolManager() {
        this.configFile = FabricLoader.getInstance().getGameDir()
                .resolve("config")
                .resolve("sre_redstone_crate_pool.json");
        reload();
    }

    public static synchronized RedstoneCratePoolManager getInstance() {
        if (instance == null) {
            instance = new RedstoneCratePoolManager();
        }
        return instance;
    }

    @Override
    public synchronized List<String> currentPool() {
        if (pool.isEmpty()) {
            return CrateRegistry.defaultRedstonePool();
        }
        return List.copyOf(pool);
    }

    @Override
    public synchronized void replacePool(List<String> skinIds) {
        pool.clear();
        if (skinIds != null) {
            LinkedHashSet<String> dedup = new LinkedHashSet<>();
            for (String raw : skinIds) {
                if (raw == null) continue;
                String s = raw.trim();
                if (!s.isEmpty() && s.contains("/")) {
                    dedup.add(s);
                }
            }
            pool.addAll(dedup);
        }
        saveAsync();
        Noellesroles.LOGGER.info("[RedstonePool] Updated redstone_crate pool ({} items)", pool.size());
    }

    @Override
    public synchronized void resetToDefault() {
        pool.clear();
        pool.addAll(CrateRegistry.defaultRedstonePool());
        saveAsync();
        Noellesroles.LOGGER.info("[RedstonePool] Reset redstone_crate pool to default ({} items)", pool.size());
    }

    @Override
    public synchronized void reload() {
        pool.clear();
        if (!Files.exists(configFile)) {
            pool.addAll(CrateRegistry.defaultRedstonePool());
            saveAsync();
            Noellesroles.LOGGER.info("[RedstonePool] Created default redstone_crate pool ({} items)", pool.size());
            return;
        }
        try {
            String json = Files.readString(configFile);
            PersistedPool data = GSON.fromJson(json, PersistedPool.class);
            if (data != null && data.skins != null) {
                LinkedHashSet<String> dedup = new LinkedHashSet<>();
                for (String raw : data.skins) {
                    if (raw == null) continue;
                    String s = raw.trim();
                    if (!s.isEmpty() && s.contains("/")) {
                        dedup.add(s);
                    }
                }
                pool.addAll(dedup);
            }
            if (pool.isEmpty()) {
                pool.addAll(CrateRegistry.defaultRedstonePool());
            }
            Noellesroles.LOGGER.info("[RedstonePool] Loaded redstone_crate pool ({} items)", pool.size());
        } catch (Exception e) {
            Noellesroles.LOGGER.error("[RedstonePool] Failed to load {}", configFile, e);
            pool.addAll(CrateRegistry.defaultRedstonePool());
        }
    }

    private void saveAsync() {
        PersistedPool snapshot = new PersistedPool();
        snapshot.skins = new ArrayList<>(pool);
        final String json = GSON.toJson(snapshot);
        final Path target = this.configFile;
        IO_EXECUTOR.execute(() -> {
            try {
                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }
                Files.writeString(target, json);
            } catch (IOException e) {
                Noellesroles.LOGGER.error("[RedstonePool] Failed to save {}", target, e);
            }
        });
    }
}
