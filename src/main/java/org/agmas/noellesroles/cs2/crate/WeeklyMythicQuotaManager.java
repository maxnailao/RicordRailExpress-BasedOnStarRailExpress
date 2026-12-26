package org.agmas.noellesroles.cs2.crate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.Noellesroles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * {@link MythicQuotaService} 的默认持久化实现。
 * <p>
 * 配置文件位于 {@code <gameDir>/config/sre_crate_mythic.json}，
 * 按 ISO 周自动重置本周已出计数，写盘采用后台单线程异步执行避免阻塞服务端主线程。
 * </p>
 */
public final class WeeklyMythicQuotaManager implements MythicQuotaService {

    public static final double DEFAULT_DROP_CHANCE = 0.01; // 1%
    public static final int DEFAULT_WEEKLY_QUOTA = 5;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SRE-MythicQuota-IO");
        t.setDaemon(true);
        return t;
    });

    private static WeeklyMythicQuotaManager instance;

    private final Path configFile;
    private double dropChance = DEFAULT_DROP_CHANCE;
    private int weeklyQuota = DEFAULT_WEEKLY_QUOTA;
    private String currentWeekKey = computeIsoWeekKey();
    private int usedThisWeek = 0;
    private final List<String> currentPool = new ArrayList<>();

    private static final class PersistedData {
        double dropChance = DEFAULT_DROP_CHANCE;
        int weeklyQuota = DEFAULT_WEEKLY_QUOTA;
        String currentWeekKey = "";
        int usedThisWeek = 0;
        List<String> currentPool = new ArrayList<>();
    }

    private WeeklyMythicQuotaManager() {
        this.configFile = FabricLoader.getInstance().getGameDir()
                .resolve("config")
                .resolve("sre_crate_mythic.json");
        reload();
    }

    public static synchronized WeeklyMythicQuotaManager getInstance() {
        if (instance == null) {
            instance = new WeeklyMythicQuotaManager();
        }
        return instance;
    }

    public static String computeIsoWeekKey() {
        LocalDate now = LocalDate.now();
        int weekYear = now.get(IsoFields.WEEK_BASED_YEAR);
        int weekNum = now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return String.format(Locale.ROOT, "%04d-W%02d", weekYear, weekNum);
    }

    private synchronized void ensureCurrentWeek() {
        String nowKey = computeIsoWeekKey();
        if (!nowKey.equals(currentWeekKey)) {
            Noellesroles.LOGGER.info("[CrateMythic] New ISO week {} (was {}), resetting weekly mythic count from {} to 0",
                    nowKey, currentWeekKey, usedThisWeek);
            currentWeekKey = nowKey;
            usedThisWeek = 0;
            saveAsync();
        }
    }

    @Override
    public synchronized double dropChance() {
        return dropChance;
    }

    @Override
    public synchronized int weeklyQuota() {
        ensureCurrentWeek();
        return weeklyQuota;
    }

    @Override
    public synchronized int usedThisWeek() {
        ensureCurrentWeek();
        return usedThisWeek;
    }

    @Override
    public synchronized String currentWeekKey() {
        ensureCurrentWeek();
        return currentWeekKey;
    }

    @Override
    public synchronized List<String> currentPool() {
        return List.copyOf(currentPool);
    }

    @Override
    public synchronized Optional<String> tryRollMythicBonus(ServerPlayer player, RandomSource random) {
        ensureCurrentWeek();
        if (weeklyQuota <= 0 || usedThisWeek >= weeklyQuota) {
            return Optional.empty();
        }
        if (currentPool.isEmpty() || dropChance <= 0.0) {
            return Optional.empty();
        }
        if (random.nextDouble() >= dropChance) {
            return Optional.empty();
        }
        String picked = currentPool.get(random.nextInt(currentPool.size()));
        usedThisWeek++;
        saveAsync();
        Noellesroles.LOGGER.info("[CrateMythic] Player {} triggered 1% mythic bonus -> {} (week {}, used {}/{})",
                player.getName().getString(), picked, currentWeekKey, usedThisWeek, weeklyQuota);
        return Optional.of(picked);
    }

    @Override
    public synchronized void updateConfig(int newWeeklyQuota, boolean resetUsed, List<String> poolIds) {
        ensureCurrentWeek();
        this.weeklyQuota = Math.max(0, Math.min(9999, newWeeklyQuota));
        if (resetUsed) {
            this.usedThisWeek = 0;
        }
        this.currentPool.clear();
        if (poolIds != null) {
            LinkedHashSet<String> dedup = new LinkedHashSet<>();
            for (String raw : poolIds) {
                if (raw == null) continue;
                String trimmed = raw.trim();
                if (!trimmed.isEmpty() && trimmed.contains("/")) {
                    dedup.add(trimmed);
                }
            }
            this.currentPool.addAll(dedup);
        }
        saveAsync();
        Noellesroles.LOGGER.info("[CrateMythic] Config updated: quota={}, used={}, poolSize={}",
                weeklyQuota, usedThisWeek, currentPool.size());
    }

    @Override
    public synchronized void reload() {
        String nowKey = computeIsoWeekKey();
        if (!Files.exists(configFile)) {
            this.dropChance = DEFAULT_DROP_CHANCE;
            this.weeklyQuota = DEFAULT_WEEKLY_QUOTA;
            this.currentWeekKey = nowKey;
            this.usedThisWeek = 0;
            this.currentPool.clear();
            this.currentPool.addAll(CrateRegistry.defaultFeaturedMythicPool());
            saveAsync();
            Noellesroles.LOGGER.info("[CrateMythic] Created default mythic quota config ({} items, quota={})",
                    currentPool.size(), weeklyQuota);
            return;
        }
        try {
            String json = Files.readString(configFile);
            PersistedData data = GSON.fromJson(json, PersistedData.class);
            if (data == null) {
                data = new PersistedData();
            }
            this.dropChance = data.dropChance > 0.0 && data.dropChance <= 1.0
                    ? data.dropChance : DEFAULT_DROP_CHANCE;
            this.weeklyQuota = Math.max(0, data.weeklyQuota);
            this.currentWeekKey = (data.currentWeekKey == null || data.currentWeekKey.isBlank())
                    ? nowKey : data.currentWeekKey;
            this.usedThisWeek = Math.max(0, data.usedThisWeek);
            this.currentPool.clear();
            if (data.currentPool != null) {
                for (String id : data.currentPool) {
                    if (id != null && !id.isBlank() && id.contains("/")) {
                        this.currentPool.add(id.trim());
                    }
                }
            }
            if (!nowKey.equals(this.currentWeekKey)) {
                this.currentWeekKey = nowKey;
                this.usedThisWeek = 0;
                saveAsync();
            }
            Noellesroles.LOGGER.info("[CrateMythic] Loaded mythic quota config: week={}, used={}/{}, poolSize={}",
                    currentWeekKey, usedThisWeek, weeklyQuota, currentPool.size());
        } catch (Exception e) {
            Noellesroles.LOGGER.error("[CrateMythic] Failed to load {}", configFile, e);
        }
    }

    private void saveAsync() {
        PersistedData snapshot = new PersistedData();
        snapshot.dropChance = this.dropChance;
        snapshot.weeklyQuota = this.weeklyQuota;
        snapshot.currentWeekKey = this.currentWeekKey;
        snapshot.usedThisWeek = this.usedThisWeek;
        snapshot.currentPool = new ArrayList<>(this.currentPool);
        final String json = GSON.toJson(snapshot);
        final Path target = this.configFile;
        IO_EXECUTOR.execute(() -> {
            try {
                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }
                Files.writeString(target, json);
            } catch (IOException e) {
                Noellesroles.LOGGER.error("[CrateMythic] Failed to save {}", target, e);
            }
        });
    }
}
