package io.wifi.starrailexpress.client.util;

import io.sre.client.events.ClientPlayerInfoUpdatePacketEvents;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ClientSkinCache {
    public static final Map<UUID, PlayerInfo> PLAYER_ENTRIES_CACHE = new ConcurrentHashMap<>();
    /** 服务端下发的玩家头顶名牌文本（NameTagSyncPayload），随连接刷新 */
    public static final ConcurrentHashMap<UUID, String> displayTags = new ConcurrentHashMap<>();

    public static PlayerInfo getCachedPlayerInfo(UUID uid) {
        if (uid == null)
            return null;
        PlayerInfo cached = PLAYER_ENTRIES_CACHE.get(uid);
        Minecraft client = Minecraft.getInstance();
        var connection = client != null ? client.getConnection() : null;
        if (connection != null) {
            PlayerInfo live = connection.getPlayerInfo(uid);
            if (live != null) {
                if (cached != live) {
                    PLAYER_ENTRIES_CACHE.put(uid, live);
                }
                return live;
            }
        }
        return cached;
    }

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((a, b) -> {
            // 断开连接时清空缓存
            ClientSkinCache.PLAYER_ENTRIES_CACHE.clear();
            displayTags.clear();
        });
        ClientTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getGameTime() % 20 != 0) return;
            var connection = Minecraft.getInstance().getConnection();
            if (connection == null) return;
            // 补齐已在线但因进服时序未命中 ADD_PLAYER 回调的玩家（含本地玩家本人）
            for (PlayerInfo info : connection.getOnlinePlayers()) {
                if (info != null && info.getProfile() != null && info.getProfile().getId() != null) {
                    UUID id = info.getProfile().getId();
                    if (PLAYER_ENTRIES_CACHE.get(id) != info) {
                        PLAYER_ENTRIES_CACHE.put(id, info);
                    }
                }
            }
            if (PLAYER_ENTRIES_CACHE.isEmpty()) return;
            // 对局中保留断线玩家皮肤供尸体/伪装渲染；对局外保留上一局结算名单供 TAB 结算页渲染头像
            SREGameWorldComponent game = SREClient.gameComponent;
            if (game != null && game.isRunning()) return;
            Set<UUID> protectedIds = null;
            SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
            if (roundEnd != null && !roundEnd.players.isEmpty()) {
                protectedIds = new HashSet<>(roundEnd.players.size());
                for (SREGameRoundEndComponent.RoundEndData entry : roundEnd.players) {
                    if (entry != null && entry.player() != null && entry.player().getId() != null) {
                        protectedIds.add(entry.player().getId());
                    }
                }
            }
            final Set<UUID> keep = protectedIds;
            PLAYER_ENTRIES_CACHE.keySet().removeIf(id ->
                    connection.getPlayerInfo(id) == null && (keep == null || !keep.contains(id)));
        });

        ClientPlayerInfoUpdatePacketEvents.UPDATE.register((action, playerinfo) -> {
            if (action.contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
                if (playerinfo != null && playerinfo.getProfile() != null && playerinfo.getProfile().getId() != null
                        && playerinfo.getSkin() != null) {
                    var id = playerinfo.getProfile().getId();
                    var connection = Minecraft.getInstance().getConnection();
                    PlayerInfo live = connection != null ? connection.getPlayerInfo(id) : null;
                    PLAYER_ENTRIES_CACHE.put(id, live != null ? live : playerinfo);
                }
            }
        });
    }

}
