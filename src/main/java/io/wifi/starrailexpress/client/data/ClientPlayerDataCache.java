package io.wifi.starrailexpress.client.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.progression.ProgressionState;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientPlayerDataCache {
    private static final Gson GSON = new GsonBuilder().create();
    private static final Map<UUID, Map<String, PartRecord>> PARTS = new ConcurrentHashMap<>();

    private ClientPlayerDataCache() {
    }

    public static void update(UUID playerUuid, String part, String json, long updatedAt) {
        if (playerUuid == null || part == null || part.isBlank() || json == null) {
            return;
        }
        PARTS.computeIfAbsent(playerUuid, ignored -> new ConcurrentHashMap<>())
                .compute(part, (ignored, previous) -> {
                    if (previous != null && previous.updatedAt > updatedAt) {
                        return previous;
                    }
                    return new PartRecord(json, updatedAt, "economy".equals(part) ? decodeEconomy(json) : null);
                });
    }

    public static EconomyState economy(UUID playerUuid) {
        return read(playerUuid, "economy", EconomyState.class, new EconomyState());
    }

    /** 渲染专用只读查询：同步时解码一次，不在每件物品、每帧重建整份经济数据。 */
    public static String getEquippedSkin(UUID playerUuid, String itemType) {
        EconomyState state = cachedEconomy(playerUuid);
        return state == null ? "default" : state.getEquippedSkin(itemType);
    }

    /** 只返回查询结果，不向调用者暴露可变的缓存状态。 */
    public static boolean isSkinUnlocked(UUID playerUuid, String itemType, String skinName) {
        if ("default".equals(skinName)) {
            return true;
        }
        EconomyState state = cachedEconomy(playerUuid);
        return state != null && state.isSkinUnlocked(itemType, skinName);
    }

    private static EconomyState cachedEconomy(UUID playerUuid) {
        if (playerUuid == null) {
            return null;
        }
        Map<String, PartRecord> parts = PARTS.get(playerUuid);
        PartRecord record = parts == null ? null : parts.get("economy");
        return record == null ? null : record.economy;
    }

    private static EconomyState decodeEconomy(String json) {
        try {
            return GSON.fromJson(json, EconomyState.class);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static ProgressionState progression(UUID playerUuid) {
        return read(playerUuid, "progression", ProgressionState.class, ProgressionState.createDefault());
    }

    public static BackpackState backpack(UUID playerUuid) {
        return read(playerUuid, "backpack", BackpackState.class, BackpackState.createDefault());
    }

    public static io.wifi.starrailexpress.battlepass.GildedVoucherState voucher(UUID playerUuid) {
        return read(playerUuid, io.wifi.starrailexpress.battlepass.GildedVoucherManager.PART,
                io.wifi.starrailexpress.battlepass.GildedVoucherState.class,
                io.wifi.starrailexpress.battlepass.GildedVoucherState.createDefault());
    }

    public static io.wifi.starrailexpress.battlepass.BattlePassPlayerState battlePass(UUID playerUuid) {
        return read(playerUuid, io.wifi.starrailexpress.battlepass.BattlePassDataManager.PART,
                io.wifi.starrailexpress.battlepass.BattlePassPlayerState.class,
                io.wifi.starrailexpress.battlepass.BattlePassPlayerState.createDefault()).normalized();
    }

    public static void clear() {
        PARTS.clear();
    }

    private static <T> T read(UUID playerUuid, String part, Class<T> type, T fallback) {
        if (playerUuid == null) {
            return fallback;
        }
        PartRecord record = PARTS.getOrDefault(playerUuid, Map.of()).get(part);
        if (record == null || record.json == null || record.json.isBlank()) {
            return fallback;
        }
        try {
            T decoded = GSON.fromJson(record.json, type);
            return decoded == null ? fallback : decoded;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private record PartRecord(String json, long updatedAt, EconomyState economy) {
    }

    public static final class EconomyState {
        public Map<String, String> equipped = new ConcurrentHashMap<>();
        public Map<String, Map<String, Boolean>> unlocked = new ConcurrentHashMap<>();
        public int lootChance;
        public int coinNum;
        public long version;

        public String getEquippedSkin(String itemType) {
            if (itemType == null || itemType.isBlank() || equipped == null) {
                return "default";
            }
            String skin = equipped.get(itemType);
            return skin == null ? "default" : skin;
        }

        public boolean isSkinUnlocked(String itemType, String skinName) {
            if ("default".equals(skinName)) {
                return true;
            }
            if (itemType == null || skinName == null) {
                return false;
            }
            Map<String, Boolean> skins = unlocked == null ? null : unlocked.get(itemType);
            return skins != null && Boolean.TRUE.equals(skins.get(skinName));
        }
    }
}
