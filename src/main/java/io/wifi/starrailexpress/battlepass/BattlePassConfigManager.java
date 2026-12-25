package io.wifi.starrailexpress.battlepass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.battlepass.network.PassAdminDataS2CPayload;
import io.wifi.starrailexpress.battlepass.network.PassSeasonConfigS2CPayload;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.title.SpecialTitles;
import io.wifi.starrailexpress.content.title.TitleSavedData;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.cs2.CS2BoxConfig;
import org.agmas.noellesroles.cs2.CS2BoxManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 赛季通行证服务端配置管理器：
 * <ul>
 *     <li>全局配置：{@code config/sre_pass/global.json}</li>
 *     <li>赛季配置目录：{@code config/sre_pass/seasons/<seasonId>.json}（历史文件永久归档，专供离线玩家跨季邮件补发）</li>
 * </ul>
 */
public final class BattlePassConfigManager {
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Gson COMPACT_GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static final Path BASE_DIR = Paths.get("config", "sre_pass");
    private static final Path GLOBAL_FILE = BASE_DIR.resolve("global.json");
    private static final Path SEASONS_DIR = BASE_DIR.resolve("seasons");

    private static volatile BattlePassGlobalConfig globalConfig = BattlePassGlobalConfig.createDefault();
    private static final Map<String, BattlePassSeasonConfig> SEASONS = new LinkedHashMap<>();
    private static long lastAutoSwitchCheckMs = 0L;

    private BattlePassConfigManager() {
    }

    public static synchronized void init() {
        try {
            Files.createDirectories(SEASONS_DIR);
        } catch (IOException e) {
            SRE.LOGGER.error("[BattlePass] Failed to create config directories", e);
        }
        reloadFromDisk();
        SRE.LOGGER.info("[BattlePass] Loaded {} season(s), active={}", SEASONS.size(), globalConfig.activeSeasonId);
    }

    public static synchronized void reloadFromDisk() {
        SEASONS.clear();

        if (Files.isRegularFile(GLOBAL_FILE)) {
            try {
                String raw = Files.readString(GLOBAL_FILE, StandardCharsets.UTF_8);
                BattlePassGlobalConfig parsed = PRETTY_GSON.fromJson(raw, BattlePassGlobalConfig.class);
                globalConfig = parsed == null ? BattlePassGlobalConfig.createDefault() : parsed.normalized();
            } catch (Exception e) {
                SRE.LOGGER.error("[BattlePass] Failed to parse global.json, keeping default", e);
                globalConfig = BattlePassGlobalConfig.createDefault();
            }
        } else {
            globalConfig = BattlePassGlobalConfig.createDefault();
            writeAtomic(GLOBAL_FILE, PRETTY_GSON.toJson(globalConfig));
        }

        if (Files.isDirectory(SEASONS_DIR)) {
            try (var stream = Files.list(SEASONS_DIR)) {
                List<Path> files = stream
                        .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
                        .sorted()
                        .toList();
                for (Path file : files) {
                    try {
                        String raw = Files.readString(file, StandardCharsets.UTF_8);
                        BattlePassSeasonConfig cfg = PRETTY_GSON.fromJson(raw, BattlePassSeasonConfig.class);
                        if (cfg != null) {
                            cfg.normalized();
                            SEASONS.put(cfg.seasonId, cfg);
                        }
                    } catch (Exception e) {
                        SRE.LOGGER.error("[BattlePass] Failed to load season file {}", file, e);
                    }
                }
            } catch (IOException e) {
                SRE.LOGGER.error("[BattlePass] Failed to list seasons dir", e);
            }
        }

        if (SEASONS.isEmpty()) {
            BattlePassSeasonConfig s1 = BattlePassSeasonConfig.createStandard50Skeleton(
                    "s1_midnight_express", "第一赛季 · 午夜特快", "曜石黄铜启程篇");
            SEASONS.put(s1.seasonId, s1);
            writeAtomic(seasonFile(s1.seasonId), PRETTY_GSON.toJson(s1));
            globalConfig.activeSeasonId = s1.seasonId;
            writeAtomic(GLOBAL_FILE, PRETTY_GSON.toJson(globalConfig));
        } else if (!SEASONS.containsKey(globalConfig.activeSeasonId)) {
            String firstId = SEASONS.keySet().iterator().next();
            globalConfig.activeSeasonId = firstId;
            writeAtomic(GLOBAL_FILE, PRETTY_GSON.toJson(globalConfig));
        }
    }

    public static BattlePassGlobalConfig getGlobal() {
        return globalConfig;
    }

    public static synchronized BattlePassSeasonConfig getActiveSeason() {
        BattlePassSeasonConfig active = SEASONS.get(globalConfig.activeSeasonId);
        if (active != null) return active;
        if (!SEASONS.isEmpty()) return SEASONS.values().iterator().next();
        BattlePassSeasonConfig fallback = BattlePassSeasonConfig.createStandard50Skeleton(
                "s1_midnight_express", "第一赛季 · 午夜特快", "曜石黄铜启程篇");
        SEASONS.put(fallback.seasonId, fallback);
        return fallback;
    }

    public static synchronized BattlePassSeasonConfig getSeason(String seasonId) {
        if (seasonId == null || seasonId.isBlank()) return null;
        return SEASONS.get(seasonId);
    }

    public static synchronized List<BattlePassSeasonConfig> getAllSeasons() {
        return Collections.unmodifiableList(BattlePassSeasonConfig.sortByStartTime(new ArrayList<>(SEASONS.values())));
    }

    public static synchronized List<BattlePassSeasonConfig.SeasonSummary> getSummaries() {
        List<BattlePassSeasonConfig.SeasonSummary> list = new ArrayList<>();
        String activeId = globalConfig.activeSeasonId;
        for (BattlePassSeasonConfig cfg : getAllSeasons()) {
            list.add(new BattlePassSeasonConfig.SeasonSummary(
                    cfg.seasonId, cfg.title, cfg.startAt, cfg.endAt, cfg.maxLevel, cfg.seasonId.equals(activeId)));
        }
        return list;
    }

    /** 保存并热生效一份赛季配置；返回空列表表示成功，否则返回校验错误列表。 */
    public static synchronized List<String> saveSeason(BattlePassSeasonConfig cfg, MinecraftServer server) {
        if (cfg == null) return List.of("赛季配置为空");
        List<String> errors = cfg.validate();
        if (!errors.isEmpty()) {
            return errors;
        }
        if (!writeAtomic(seasonFile(cfg.seasonId), PRETTY_GSON.toJson(cfg))) {
            return List.of("写入硬盘配置文件失败，请检查服务端写权限");
        }
        SEASONS.put(cfg.seasonId, cfg);
        if (server != null && cfg.seasonId.equals(globalConfig.activeSeasonId)) {
            broadcastActiveConfig(server);
        }
        return List.of();
    }

    public static synchronized boolean saveGlobal(BattlePassGlobalConfig cfg, MinecraftServer server) {
        if (cfg == null) return false;
        cfg.normalized();
        if (!SEASONS.containsKey(cfg.activeSeasonId) && !SEASONS.isEmpty()) {
            cfg.activeSeasonId = globalConfig.activeSeasonId;
        }
        boolean seasonChanged = !cfg.activeSeasonId.equals(globalConfig.activeSeasonId);
        if (!writeAtomic(GLOBAL_FILE, PRETTY_GSON.toJson(cfg))) {
            return false;
        }
        globalConfig = cfg;
        if (server != null) {
            broadcastActiveConfig(server);
            if (seasonChanged) {
                BattlePassDataManager.onActiveSeasonSwitched(server);
            }
        }
        return true;
    }

    public static synchronized boolean switchActiveSeason(String seasonId, MinecraftServer server) {
        if (seasonId == null || !SEASONS.containsKey(seasonId)) {
            return false;
        }
        if (seasonId.equals(globalConfig.activeSeasonId)) {
            return true;
        }
        BattlePassGlobalConfig next = globalConfig.copy();
        next.activeSeasonId = seasonId;
        if (!writeAtomic(GLOBAL_FILE, PRETTY_GSON.toJson(next))) {
            return false;
        }
        globalConfig = next;
        SRE.LOGGER.info("[BattlePass] Active season switched to {}", seasonId);
        if (server != null) {
            broadcastActiveConfig(server);
            BattlePassDataManager.onActiveSeasonSwitched(server);
        }
        return true;
    }

    public static synchronized void reloadAndBroadcast(MinecraftServer server) {
        String prevActive = globalConfig.activeSeasonId;
        reloadFromDisk();
        if (server != null) {
            broadcastActiveConfig(server);
            if (!prevActive.equals(globalConfig.activeSeasonId)) {
                BattlePassDataManager.onActiveSeasonSwitched(server);
            }
        }
    }

    /** 每 10 秒检查一次是否到达赛季自动切期时间。 */
    public static void tickAutoSwitch(MinecraftServer server) {
        if (server == null || !globalConfig.enabled || !globalConfig.autoSeasonSwitch) return;
        long now = System.currentTimeMillis();
        if (now - lastAutoSwitchCheckMs < 10_000L) return;
        lastAutoSwitchCheckMs = now;

        BattlePassSeasonConfig active = getActiveSeason();
        if (active == null || !active.isExpiredAt(now)) return;

        BattlePassSeasonConfig candidate = null;
        synchronized (BattlePassConfigManager.class) {
            for (BattlePassSeasonConfig cfg : getAllSeasons()) {
                if (cfg.seasonId.equals(active.seasonId)) continue;
                if (cfg.isActiveWindowAt(now)) {
                    candidate = cfg;
                    break;
                }
            }
        }
        if (candidate != null) {
            SRE.LOGGER.info("[BattlePass] Auto-switching expired season {} -> {}", active.seasonId, candidate.seasonId);
            switchActiveSeason(candidate.seasonId, server);
        }
    }

    // ====================== 网络同步 ======================

    public static void sendActiveConfig(ServerPlayer player) {
        if (player == null) return;
        PassSeasonConfigS2CPayload payload = buildActivePayload();
        ServerPlayNetworking.send(player, payload);
    }

    public static void broadcastActiveConfig(MinecraftServer server) {
        if (server == null) return;
        PassSeasonConfigS2CPayload payload = buildActivePayload();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static synchronized PassSeasonConfigS2CPayload buildActivePayload() {
        return new PassSeasonConfigS2CPayload(
                COMPACT_GSON.toJson(getActiveSeason()),
                COMPACT_GSON.toJson(globalConfig)
        );
    }

    /** 构造管理员编辑器数据包并下发给指定管理员。 */
    public static synchronized void sendAdminData(ServerPlayer admin, boolean openScreen,
                                                  String selectedSeasonId, String feedback, boolean error) {
        if (admin == null) return;
        BattlePassSeasonConfig selected = getSeason(selectedSeasonId);
        if (selected == null) selected = getActiveSeason();
        String summariesJson = COMPACT_GSON.toJson(getSummaries());
        String seasonJson = PRETTY_GSON.toJson(selected);
        String globalJson = PRETTY_GSON.toJson(globalConfig);
        String catalogJson = buildAssetCatalogJson(admin.getServer());
        ServerPlayNetworking.send(admin, new PassAdminDataS2CPayload(
                openScreen, summariesJson, seasonJson, globalJson, catalogJson,
                feedback == null ? "" : feedback, error));
    }

    private static String buildAssetCatalogJson(MinecraftServer server) {
        JsonObject root = new JsonObject();
        JsonArray boxes = new JsonArray();
        JsonObject boxNames = new JsonObject();
        try {
            for (CS2BoxConfig b : CS2BoxManager.getInstance().getAllBoxes()) {
                boxes.add(b.getBoxId());
                boxNames.addProperty(b.getBoxId(), b.getBoxName() == null ? b.getBoxId() : b.getBoxName());
            }
        } catch (Exception ignored) {
        }
        root.add("boxes", boxes);
        root.add("boxNames", boxNames);

        JsonArray stickers = new JsonArray();
        try {
            for (var s : StickerCatalog.all()) {
                stickers.add(s.id());
            }
        } catch (Exception ignored) {
        }
        root.add("stickers", stickers);

        JsonArray musicBoxes = new JsonArray();
        try {
            for (var entry : MusicBoxRegistry.getAll()) {
                musicBoxes.add(entry.id());
            }
        } catch (Exception ignored) {
        }
        root.add("musicBoxes", musicBoxes);

        JsonArray titles = new JsonArray();
        JsonObject titleMeta = new JsonObject();
        try {
            for (var st : SpecialTitles.all()) {
                titles.add(st.id());
                JsonObject m = new JsonObject();
                m.addProperty("text", st.asTitle().displayText());
                m.addProperty("rgb", st.asTitle().rgb());
                titleMeta.add(st.id(), m);
            }
            if (server != null) {
                for (var t : TitleSavedData.get(server).all()) {
                    titles.add(t.id());
                    JsonObject m = new JsonObject();
                    m.addProperty("text", t.displayText());
                    m.addProperty("rgb", t.rgb());
                    titleMeta.add(t.id(), m);
                }
            }
        } catch (Exception ignored) {
        }
        root.add("titles", titles);
        root.add("titleMeta", titleMeta);

        JsonArray players = new JsonArray();
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                players.add(p.getGameProfile().getName());
            }
        }
        root.add("onlinePlayers", players);
        return COMPACT_GSON.toJson(root);
    }

    private static Path seasonFile(String seasonId) {
        return SEASONS_DIR.resolve(BattlePassSeasonConfig.sanitizeSeasonId(seasonId) + ".json");
    }

    private static boolean writeAtomic(Path target, String content) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException fallback) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            SRE.LOGGER.error("[BattlePass] Failed to write config file {}", target, e);
            return false;
        }
    }
}
