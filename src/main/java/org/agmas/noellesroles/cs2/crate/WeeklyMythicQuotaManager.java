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
 * {@link MythicQuotaService} 的默认持久化实现（箱子独立配额制）。
 * <p>
 * 配置文件位于 {@code <gameDir>/config/sre_crate_mythic.json}，
 * 每个箱子独立记录每周配额与本周已出次数，跨 ISO 自然周自动全部重置。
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
    private String currentWeekKey = computeIsoWeekKey();
    /** 每个箱子独立的每周配额上限 {boxId: quota} */
    private final LinkedHashMap<String, Integer> crateQuotas = new LinkedHashMap<>();
    /** 每个箱子独立的本周已出次数 {boxId: used} */
    private final LinkedHashMap<String, Integer> crateUsedThisWeek = new LinkedHashMap<>();
    private final List<String> currentPool = new ArrayList<>();

    private static final class PersistedData {
        Double dropChance;
        /** 兼容旧版单全局配额字段 */
        Integer weeklyQuota;
        String currentWeekKey = "";
        Map<String, Integer> crateQuotas = new LinkedHashMap<>();
        Map<String, Integer> crateUsedThisWeek = new LinkedHashMap<>();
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

    private void ensureAllCrateEntries(int fallbackQuota) {
        int safeDefault = Math.max(0, Math.min(9999, fallbackQuota));
        for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
            crateQuotas.putIfAbsent(def.id(), safeDefault);
            crateUsedThisWeek.putIfAbsent(def.id(), 0);
        }
    }

    private synchronized void ensureCurrentWeek() {
        String nowKey = computeIsoWeekKey();
        if (!nowKey.equals(currentWeekKey)) {
            Noellesroles.LOGGER.info("[CrateMythic] New ISO week {} (was {}), resetting per-crate weekly mythic counts",
                    nowKey, currentWeekKey);
            currentWeekKey = nowKey;
            for (String boxId : CrateRegistry.allBoxIds()) {
                crateUsedThisWeek.put(boxId, 0);
            }
            saveAsync();
        }
    }

    @Override
    public synchronized double dropChance() {
        return dropChance;
    }

    @Override
    public synchronized int weeklyQuota(String boxId) {
        ensureCurrentWeek();
        if (boxId == null || !CrateRegistry.supportsMythicBonusPool(boxId)) return 0;
        return crateQuotas.getOrDefault(boxId, DEFAULT_WEEKLY_QUOTA);
    }

    @Override
    public synchronized int usedThisWeek(String boxId) {
        ensureCurrentWeek();
        if (boxId == null || !CrateRegistry.supportsMythicBonusPool(boxId)) return 0;
        return crateUsedThisWeek.getOrDefault(boxId, 0);
    }

    @Override
    public synchronized Map<String, Integer> allCrateQuotas() {
        ensureCurrentWeek();
        ensureAllCrateEntries(DEFAULT_WEEKLY_QUOTA);
        LinkedHashMap<String, Integer> ordered = new LinkedHashMap<>();
        for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
            ordered.put(def.id(), crateQuotas.getOrDefault(def.id(), DEFAULT_WEEKLY_QUOTA));
        }
        return Collections.unmodifiableMap(ordered);
    }

    @Override
    public synchronized Map<String, Integer> allCrateUsedThisWeek() {
        ensureCurrentWeek();
        ensureAllCrateEntries(DEFAULT_WEEKLY_QUOTA);
        LinkedHashMap<String, Integer> ordered = new LinkedHashMap<>();
        for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
            ordered.put(def.id(), crateUsedThisWeek.getOrDefault(def.id(), 0));
        }
        return Collections.unmodifiableMap(ordered);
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
    public synchronized Optional<String> tryRollMythicBonus(String boxId, ServerPlayer player, RandomSource random) {
        ensureCurrentWeek();
        if (boxId == null || !CrateRegistry.supportsMythicBonusPool(boxId)) {
            return Optional.empty();
        }
        int quota = crateQuotas.getOrDefault(boxId, DEFAULT_WEEKLY_QUOTA);
        int used = crateUsedThisWeek.getOrDefault(boxId, 0);
        if (quota <= 0 || used >= quota) {
            return Optional.empty();
        }
        if (currentPool.isEmpty() || dropChance <= 0.0) {
            return Optional.empty();
        }
        if (random.nextDouble() >= dropChance) {
            return Optional.empty();
        }
        String picked = currentPool.get(random.nextInt(currentPool.size()));
        int nextUsed = used + 1;
        crateUsedThisWeek.put(boxId, nextUsed);
        saveAsync();
        Noellesroles.LOGGER.info("[CrateMythic] Player {} triggered {}% mythic bonus from '{}' -> {} (week {}, used {}/{})",
                player.getName().getString(), String.format(Locale.ROOT, "%.2f", dropChance * 100.0),
                boxId, picked, currentWeekKey, nextUsed, quota);
        return Optional.of(picked);
    }

    @Override
    public synchronized void updateConfig(double newDropChance, Map<String, Integer> newCrateQuotas,
                                          boolean resetUsed, List<String> poolIds) {
        ensureCurrentWeek();
        if (!Double.isNaN(newDropChance) && !Double.isInfinite(newDropChance)) {
            double clamped = Math.max(0.0, Math.min(1.0, newDropChance));
            this.dropChance = Math.round(clamped * 10000.0) / 10000.0;
        }
        if (newCrateQuotas != null) {
            for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
                String boxId = def.id();
                if (newCrateQuotas.containsKey(boxId)) {
                    int val = newCrateQuotas.get(boxId);
                    crateQuotas.put(boxId, Math.max(0, Math.min(9999, val)));
                }
            }
        }
        ensureAllCrateEntries(DEFAULT_WEEKLY_QUOTA);
        if (resetUsed) {
            for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
                crateUsedThisWeek.put(def.id(), 0);
            }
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
        Noellesroles.LOGGER.info("[CrateMythic] Config updated: dropChance={}%, quotas={}, poolSize={}",
                String.format(Locale.ROOT, "%.2f", this.dropChance * 100.0), crateQuotas, currentPool.size());
    }

    @Override
    public synchronized void reload() {
        String nowKey = computeIsoWeekKey();
        crateQuotas.clear();
        crateUsedThisWeek.clear();
        currentPool.clear();

        if (!Files.exists(configFile)) {
            this.dropChance = DEFAULT_DROP_CHANCE;
            this.currentWeekKey = nowKey;
            ensureAllCrateEntries(DEFAULT_WEEKLY_QUOTA);
            this.currentPool.addAll(CrateRegistry.defaultFeaturedMythicPool());
            saveAsync();
            Noellesroles.LOGGER.info("[CrateMythic] Created default per-crate mythic quota config ({} items)",
                    currentPool.size());
            return;
        }
        try {
            String json = Files.readString(configFile);
            PersistedData data = GSON.fromJson(json, PersistedData.class);
            if (data == null) {
                data = new PersistedData();
            }
            if (data.dropChance != null && !Double.isNaN(data.dropChance) && !Double.isInfinite(data.dropChance)
                    && data.dropChance >= 0.0 && data.dropChance <= 1.0) {
                this.dropChance = Math.round(data.dropChance * 10000.0) / 10000.0;
            } else {
                this.dropChance = DEFAULT_DROP_CHANCE;
            }
            int legacyFallback = data.weeklyQuota != null ? Math.max(0, data.weeklyQuota) : DEFAULT_WEEKLY_QUOTA;
            this.currentWeekKey = (data.currentWeekKey == null || data.currentWeekKey.isBlank())
                    ? nowKey : data.currentWeekKey;

            boolean needSave = false;
            if (data.crateQuotas != null && !data.crateQuotas.isEmpty()) {
                for (Map.Entry<String, Integer> e : data.crateQuotas.entrySet()) {
                    if (CrateRegistry.isValidBoxId(e.getKey()) && e.getValue() != null) {
                        crateQuotas.put(e.getKey(), Math.max(0, Math.min(9999, e.getValue())));
                    }
                }
            } else {
                // 从旧版单一全局配额自动迁移到箱子独立配额
                needSave = true;
            }
            if (data.crateUsedThisWeek != null) {
                for (Map.Entry<String, Integer> e : data.crateUsedThisWeek.entrySet()) {
                    if (CrateRegistry.isValidBoxId(e.getKey()) && e.getValue() != null) {
                        crateUsedThisWeek.put(e.getKey(), Math.max(0, e.getValue()));
                    }
                }
            }
            ensureAllCrateEntries(legacyFallback);

            if (data.currentPool != null) {
                for (String id : data.currentPool) {
                    if (id != null && !id.isBlank() && id.contains("/")) {
                        this.currentPool.add(id.trim());
                    }
                }
            }
            if (!nowKey.equals(this.currentWeekKey)) {
                this.currentWeekKey = nowKey;
                for (String boxId : CrateRegistry.allBoxIds()) {
                    crateUsedThisWeek.put(boxId, 0);
                }
                needSave = true;
            }
            if (needSave) {
                saveAsync();
            }
            Noellesroles.LOGGER.info("[CrateMythic] Loaded per-crate mythic quota config: week={}, dropChance={}%, quotas={}, poolSize={}",
                    currentWeekKey, String.format(Locale.ROOT, "%.2f", this.dropChance * 100.0), crateQuotas, currentPool.size());
        } catch (Exception e) {
            Noellesroles.LOGGER.error("[CrateMythic] Failed to load {}", configFile, e);
            ensureAllCrateEntries(DEFAULT_WEEKLY_QUOTA);
        }
    }

    private void saveAsync() {
        PersistedData snapshot = new PersistedData();
        snapshot.dropChance = this.dropChance;
        snapshot.currentWeekKey = this.currentWeekKey;
        snapshot.crateQuotas = new LinkedHashMap<>(this.crateQuotas);
        snapshot.crateUsedThisWeek = new LinkedHashMap<>(this.crateUsedThisWeek);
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
