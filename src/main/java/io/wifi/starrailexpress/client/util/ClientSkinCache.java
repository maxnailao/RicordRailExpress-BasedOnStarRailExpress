package io.wifi.starrailexpress.client.util;

import io.sre.client.events.ClientPlayerInfoUpdatePacketEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ClientSkinCache {
    public static final Map<UUID, PlayerInfo> PLAYER_ENTRIES_CACHE = new HashMap<>();
    /** 服务端下发的玩家头顶名牌文本（NameTagSyncPayload），随连接刷新 */
    public static final ConcurrentHashMap<UUID, String> displayTags = new ConcurrentHashMap<>();

    public static PlayerInfo getCachedPlayerInfo(UUID uid) {
        if (uid == null)
            return null;
        PlayerInfo pf = PLAYER_ENTRIES_CACHE.getOrDefault(uid, null);
        return pf;
    }

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((a, b) -> {
            // 加入游戏清空信息
            ClientSkinCache.PLAYER_ENTRIES_CACHE.clear();
            displayTags.clear();
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getGameTime() % 20 != 0 || PLAYER_ENTRIES_CACHE.isEmpty()) return;
            var connection = Minecraft.getInstance().getConnection();
            if (connection == null) return;
            PLAYER_ENTRIES_CACHE.keySet().removeIf(id -> connection.getPlayerInfo(id) == null);
        });
        
        ClientPlayerInfoUpdatePacketEvents.UPDATE.register((action, playerinfo) -> {
            if (action.contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
                if (playerinfo.getProfile() != null && playerinfo.getSkin() != null) {
                    var id = playerinfo.getProfile().getId();
                    if (Minecraft.getInstance().player == null || id.equals(Minecraft.getInstance().player.getUUID()))
                        return;
                    PLAYER_ENTRIES_CACHE.put(id,
                            playerinfo);
                }
            }
        });
    }

}
