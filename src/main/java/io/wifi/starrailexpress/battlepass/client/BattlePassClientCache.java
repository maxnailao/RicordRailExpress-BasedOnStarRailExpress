package io.wifi.starrailexpress.battlepass.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.battlepass.BattlePassGlobalConfig;
import io.wifi.starrailexpress.battlepass.BattlePassPlayerState;
import io.wifi.starrailexpress.battlepass.BattlePassSeasonConfig;
import io.wifi.starrailexpress.battlepass.GildedVoucherState;
import io.wifi.starrailexpress.battlepass.network.PassActionC2SPayload;
import io.wifi.starrailexpress.battlepass.network.PassAdminActionC2SPayload;
import io.wifi.starrailexpress.battlepass.network.PassAdminDataS2CPayload;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 赛季通行证客户端状态缓存与发包入口。
 */
@Environment(EnvType.CLIENT)
public final class BattlePassClientCache {
    private static final Gson GSON = new GsonBuilder().create();
    private static final Type SUMMARY_LIST_TYPE = new TypeToken<List<BattlePassSeasonConfig.SeasonSummary>>() {
    }.getType();

    private static volatile BattlePassSeasonConfig activeSeason =
            BattlePassSeasonConfig.createStandard50Skeleton("s1_midnight_express", "第一赛季 · 午夜特快", "曜石黄铜启程篇");
    private static volatile BattlePassGlobalConfig globalConfig = BattlePassGlobalConfig.createDefault();
    private static volatile boolean synced = false;

    // 管理员编辑器最近一次下发的数据快照
    private static volatile AdminSnapshot lastAdminSnapshot = null;

    public record AssetCatalog(
            List<String> boxes,
            List<String> stickers,
            List<String> musicBoxes,
            List<String> titles,
            List<String> onlinePlayers
    ) {
        public static AssetCatalog empty() {
            return new AssetCatalog(List.of(), List.of(), List.of(), List.of(), List.of());
        }
    }

    public record AdminSnapshot(
            List<BattlePassSeasonConfig.SeasonSummary> summaries,
            BattlePassSeasonConfig selectedSeason,
            BattlePassGlobalConfig globalConfig,
            AssetCatalog catalog,
            String feedbackMessage,
            boolean feedbackError,
            long receivedAtMs
    ) {
    }

    private BattlePassClientCache() {
    }

    public static void clear() {
        synced = false;
        lastAdminSnapshot = null;
    }

    public static void updateConfig(String seasonJson, String globalJson) {
        if (seasonJson != null && !seasonJson.isBlank()) {
            try {
                BattlePassSeasonConfig cfg = GSON.fromJson(seasonJson, BattlePassSeasonConfig.class);
                if (cfg != null) {
                    activeSeason = cfg.normalized();
                }
            } catch (Exception ignored) {
            }
        }
        if (globalJson != null && !globalJson.isBlank()) {
            try {
                BattlePassGlobalConfig g = GSON.fromJson(globalJson, BattlePassGlobalConfig.class);
                if (g != null) {
                    globalConfig = g.normalized();
                }
            } catch (Exception ignored) {
            }
        }
        synced = true;
    }

    public static AdminSnapshot updateAdminData(PassAdminDataS2CPayload payload) {
        List<BattlePassSeasonConfig.SeasonSummary> summaries = new ArrayList<>();
        try {
            List<BattlePassSeasonConfig.SeasonSummary> parsed = GSON.fromJson(payload.summariesJson(), SUMMARY_LIST_TYPE);
            if (parsed != null) summaries.addAll(parsed);
        } catch (Exception ignored) {
        }
        BattlePassSeasonConfig selected = activeSeason;
        try {
            BattlePassSeasonConfig parsed = GSON.fromJson(payload.selectedSeasonJson(), BattlePassSeasonConfig.class);
            if (parsed != null) selected = parsed.normalized();
        } catch (Exception ignored) {
        }
        BattlePassGlobalConfig g = globalConfig;
        try {
            BattlePassGlobalConfig parsed = GSON.fromJson(payload.globalJson(), BattlePassGlobalConfig.class);
            if (parsed != null) g = parsed.normalized();
        } catch (Exception ignored) {
        }
        AssetCatalog catalog = parseCatalog(payload.catalogJson());
        AdminSnapshot snap = new AdminSnapshot(
                summaries, selected, g, catalog,
                payload.feedbackMessage() == null ? "" : payload.feedbackMessage(),
                payload.feedbackError(),
                System.currentTimeMillis());
        lastAdminSnapshot = snap;
        return snap;
    }

    private static AssetCatalog parseCatalog(String json) {
        if (json == null || json.isBlank()) return AssetCatalog.empty();
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            return new AssetCatalog(
                    readStrArray(root, "boxes"),
                    readStrArray(root, "stickers"),
                    readStrArray(root, "musicBoxes"),
                    readStrArray(root, "titles"),
                    readStrArray(root, "onlinePlayers")
            );
        } catch (Exception e) {
            return AssetCatalog.empty();
        }
    }

    private static List<String> readStrArray(JsonObject obj, String key) {
        List<String> out = new ArrayList<>();
        if (obj != null && obj.has(key) && obj.get(key).isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray(key);
            for (JsonElement el : arr) {
                if (el.isJsonPrimitive()) out.add(el.getAsString());
            }
        }
        return out;
    }

    public static AdminSnapshot lastAdminSnapshot() {
        return lastAdminSnapshot;
    }

    public static BattlePassSeasonConfig season() {
        return activeSeason;
    }

    public static BattlePassGlobalConfig global() {
        return globalConfig;
    }

    public static boolean isSynced() {
        return synced;
    }

    public static BattlePassPlayerState playerState() {
        Minecraft mc = Minecraft.getInstance();
        UUID uuid = mc.player == null ? null : mc.player.getUUID();
        return ClientPlayerDataCache.battlePass(uuid);
    }

    public static GildedVoucherState voucherState() {
        Minecraft mc = Minecraft.getInstance();
        UUID uuid = mc.player == null ? null : mc.player.getUUID();
        return ClientPlayerDataCache.voucher(uuid);
    }

    public static int currentLevel() {
        return activeSeason.levelForTotalXp(playerState().totalSeasonXp);
    }

    public static int claimableCount() {
        if (!globalConfig.enabled) return 0;
        return playerState().countClaimable(activeSeason);
    }

    public static String remainingWindowText() {
        long end = activeSeason.endEpochMs();
        if (end <= 0L) return "长期开放";
        long rem = end - System.currentTimeMillis();
        if (rem <= 0L) return "本季已截止";
        Duration d = Duration.ofMillis(rem);
        long days = d.toDays();
        int hours = d.toHoursPart();
        if (days > 0) return "剩余 " + days + " 天 " + hours + " 小时";
        return "剩余 " + hours + " 小时 " + d.toMinutesPart() + " 分";
    }

    // ====================== C2S 操作快捷封装 ======================

    public static void requestSync() {
        sendAction(PassActionC2SPayload.ACT_REQUEST_SYNC, 0, "");
    }

    public static void claimFree(int level) {
        sendAction(PassActionC2SPayload.ACT_CLAIM_FREE, level, "");
    }

    public static void claimPremium(int level) {
        sendAction(PassActionC2SPayload.ACT_CLAIM_PREMIUM, level, "");
    }

    public static void claimOverflow() {
        sendAction(PassActionC2SPayload.ACT_CLAIM_OVERFLOW, 0, "");
    }

    public static void claimAll() {
        sendAction(PassActionC2SPayload.ACT_CLAIM_ALL, 0, "");
    }

    public static void buyPremium() {
        sendAction(PassActionC2SPayload.ACT_BUY_PREMIUM, 0, "");
    }

    public static void claimWeeklyMilestone() {
        sendAction(PassActionC2SPayload.ACT_CLAIM_WEEKLY_MILESTONE, 0, "");
    }

    public static void buyExchange(String offerId) {
        sendAction(PassActionC2SPayload.ACT_BUY_EXCHANGE, 0, offerId == null ? "" : offerId);
    }

    public static void openAdminEditor() {
        sendAdminAction(PassAdminActionC2SPayload.ACT_OPEN_EDITOR, "", "", "");
    }

    public static void sendAction(String act, int intParam, String strParam) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        ClientPlayNetworking.send(new PassActionC2SPayload(act, intParam, strParam));
    }

    public static void sendAdminAction(String act, String arg1, String arg2, String json) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        ClientPlayNetworking.send(new PassAdminActionC2SPayload(act, arg1, arg2, json));
    }
}
