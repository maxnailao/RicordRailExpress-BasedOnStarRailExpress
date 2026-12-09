package io.wifi.starrailexpress.client.data;

import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.network.EquippedCosmeticsSyncPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端全员公开已装备外观缓存（UUID → {itemType → skinName}）。
 * <p>
 * 由服务端 {@link EquippedCosmeticsSyncPayload} 实时维护；玩家离场或被击杀后在本次会话期间保留最后缓存，
 * 避免窃皮者/千面人/阿蒙伪装成已死亡或超出实体追踪距离的玩家时丢失其帽子与武器皮肤。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class ClientEquippedCosmeticsCache {

    private static final Map<UUID, Map<String, String>> CACHE = new ConcurrentHashMap<>();

    private ClientEquippedCosmeticsCache() {
    }

    public static void applySync(EquippedCosmeticsSyncPayload payload) {
        if (payload == null) {
            return;
        }
        if (payload.fullSync()) {
            CACHE.clear();
        }
        if (payload.entries() == null) {
            return;
        }
        for (Map.Entry<UUID, Map<String, String>> entry : payload.entries().entrySet()) {
            UUID uuid = entry.getKey();
            if (uuid == null) {
                continue;
            }
            Map<String, String> normalized = new ConcurrentHashMap<>();
            Map<String, String> raw = entry.getValue();
            if (raw != null) {
                for (Map.Entry<String, String> skinEntry : raw.entrySet()) {
                    if (skinEntry.getKey() == null || skinEntry.getKey().isBlank()) {
                        continue;
                    }
                    String key = PlayerEconomyManager.normalizeItemName(skinEntry.getKey());
                    String val = skinEntry.getValue();
                    normalized.put(key, (val == null || val.isBlank()) ? "default" : val);
                }
            }
            CACHE.put(uuid, normalized);
        }
    }

    /** 是否已同步过该玩家的公开装备数据（用于区分"已知目标装的是 default"与"尚未同步"）。 */
    public static boolean hasPlayer(@Nullable UUID playerUuid) {
        if (playerUuid == null) {
            return false;
        }
        if (CACHE.containsKey(playerUuid)) {
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null && playerUuid.equals(mc.player.getUUID());
    }

    /**
     * 查询目标玩家当前装备的某类皮肤名（如 knife / revolver / bat / grenade / hat）。
     * 若未在公开缓存中找到且目标为本地玩家，则回退到本地经济缓存。
     */
    public static String getEquippedSkin(@Nullable UUID playerUuid, @Nullable String itemType) {
        if (playerUuid == null || itemType == null || itemType.isBlank()) {
            return "default";
        }
        String normalizedType = PlayerEconomyManager.normalizeItemName(itemType);
        Map<String, String> skins = CACHE.get(playerUuid);
        if (skins != null) {
            String skin = skins.get(normalizedType);
            return (skin == null || skin.isBlank()) ? "default" : skin;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && playerUuid.equals(mc.player.getUUID())) {
            return ClientPlayerDataCache.getEquippedSkin(playerUuid, normalizedType);
        }
        return "default";
    }

    public static void clear() {
        CACHE.clear();
    }
}
