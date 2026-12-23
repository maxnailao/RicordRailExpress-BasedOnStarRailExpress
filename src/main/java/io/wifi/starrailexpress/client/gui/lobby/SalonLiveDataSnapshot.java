package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.data.ClientRoleRateUpCache;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleCardScreen;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapIntroDetail;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.content.mail.MailboxComponent;
import io.wifi.starrailexpress.event.client.EventClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stats;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** 午夜观景大厅的一次采样，供同一帧的仪表、翻牌和交互提示共用。 */
@Environment(EnvType.CLIENT)
public record SalonLiveDataSnapshot(
        @Nullable UUID playerUuid,
        String playerName,
        long daysPlayed,
        float dayProgress,
        int totalGames,
        int totalWins,
        String worldName,
        String connectionText,
        String coordsText,
        boolean participating,
        int readyCount,
        int participatingCount,
        int optedOutCount,
        int minPlayerCount,
        boolean autoStartActive,
        int autoStartSeconds,
        boolean mapVotingActive,
        int mapVotingSeconds,
        @Nullable String showcaseMapId,
        String showcaseMapName,
        @Nullable MapDisplayInfo showcaseMapInfo,
        int unreadMailCount,
        int claimableMailCount,
        int activeEventCount,
        boolean hasRateUp,
        @Nullable String rateUpRoleId,
        String rateUpLabel,
        int rateUpCount,
        int activeRoleCardIndex,
        String activeRoleCardLabel,
        boolean operator,
        boolean gameplayTipsEnabled,
        boolean worldPaused
) {
    /** 连接切换时玩家、世界和各组件可能先后就绪，逐项保留已可用的数据。 */
    public static SalonLiveDataSnapshot capture(Minecraft client) {
        var player = client == null ? null : client.player;
        var level = client == null ? null : client.level;
        UUID uuid = player == null ? null : player.getUUID();
        String name = player == null ? "旅客" : read(() -> player.getGameProfile().getName(), "旅客");
        String coords = player == null ? "--" : player.getBlockX() + ", " + player.getBlockY() + ", " + player.getBlockZ();
        var stats = uuid == null ? null : ClientPlayerStatsCache.getOrEmpty(uuid);
        long vanillaTicks = player == null ? 0L : read(() -> player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)), 0);
        long totalPlayTicks = Math.max(0L, Math.max(vanillaTicks, stats == null ? 0L : stats.getTotalPlayTime()));

        var server = client == null ? null : client.getSingleplayerServer();
        var remote = client == null ? null : client.getCurrentServer();
        String world = server != null ? read(() -> server.getWorldData().getLevelName(), "单人世界")
                : remote != null && remote.name != null ? remote.name : "多人游戏";
        var info = player == null || player.connection == null || uuid == null ? null : player.connection.getPlayerInfo(uuid);
        String connection = server != null ? "本地" : info != null ? info.getLatency() + " ms" : "连接中";

        boolean participating = player != null && (level == null
                || read(() -> ParticipationComponent.KEY.get(level).isParticipating(player), true));
        int ready = level == null ? 0 : read(() -> GameUtils.getReadyPlayerCount(level), 0);
        int joined = level == null ? 0 : read(() -> GameUtils.getParticipatingPlayerCount(level), 0);
        int optedOut = level == null ? 0 : read(() -> GameUtils.getOptedOutPlayerCount(level), 0);
        int minimum = level == null ? 1 : read(() -> SREGameWorldComponent.KEY.get(level).getGameMode().minPlayerCount, 1);
        var auto = level == null ? null : read(() -> AutoStartComponent.KEY.get(level), null);
        var voting = level == null ? null : read(() -> MapVotingComponent.KEY.get(level), null);
        var mailbox = player == null ? null : read(() -> MailboxComponent.KEY.get(player), null);
        int unread = mailbox == null ? 0 : read(mailbox::getUnreadCount, 0);
        int claimable = mailbox == null ? 0 : read(mailbox::getClaimableCount, 0);

        var map = MapIntroClientCache.highestWeightConfiguredMap();
        String mapId = map == null ? null : map.id();
        String mapName = mapId == null ? "待定路线" : MapIntroDetail.mapDisplayName(mapId, map).getString();
        int activeEvents = 0;
        for (var entry : EventClient.entries()) {
            if (entry != null && EventClient.inWindow(entry)) activeEvents++;
        }

        var state = ClientRoleRateUpCache.snapshot();
        boolean hasRates = state.enabled && state.hasAnyRates();
        int count = hasRates ? state.roleRates.size() + state.modifierRates.size() : 0;
        String roleId = null;
        String rateLabel = "查看概率加成";
        if (hasRates) {
            var best = state.roleRates.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
            if (best == null) {
                rateLabel = "当期 " + count + " 项UP";
            } else {
                roleId = best.getKey();
                rateLabel = resolveRoleName(roleId) + " +" + best.getValue() + "%";
            }
        }

        int card = RoleCardScreen.activeUsedKindIndex();
        String cardLabel = switch (card) {
            case 0 -> "已备:杀手卡";
            case 1 -> "已备:平民卡";
            case 2 -> "已备:中立卡";
            case 3 -> "已备:狼人卡";
            case 4 -> "已备:自选卡";
            default -> "未激活";
        };
        var config = read(SREClientConfig::instance, null);
        return new SalonLiveDataSnapshot(uuid, name, totalPlayTicks / 24_000L, (totalPlayTicks % 24_000L) / 24_000F,
                stats == null ? 0 : stats.getTotalGamesPlayed(), stats == null ? 0 : stats.getTotalWins(),
                world, connection, coords, participating, ready, joined, optedOut, minimum,
                auto != null && auto.isAutoStartActive(), auto == null ? 0 : seconds(auto.getTime()),
                voting != null && voting.isVotingActive(), voting == null ? 0 : seconds(voting.getVotingTimeLeft()),
                mapId, mapName, map, unread, claimable, activeEvents, hasRates, roleId, rateLabel, count,
                card, cardLabel, player != null && player.hasPermissions(2),
                config == null || config.gameplayTipsEnabled, client != null && client.isPaused());
    }

    private static <T> T read(Supplier<T> source, T fallback) {
        try {
            T result = source.get();
            return result == null ? fallback : result;
        } catch (RuntimeException unavailable) {
            return fallback;
        }
    }

    private static int seconds(int ticks) {
        return ticks <= 0 ? 0 : 1 + (ticks - 1) / 20;
    }

    /** 投票优先于自动发车倒计时。 */
    public String lobbyStatusSummary() {
        if (mapVotingActive) return "地图投票 " + mapVotingSeconds + "s";
        if (autoStartActive && readyCount >= Math.max(1, minPlayerCount)) {
            return autoStartSeconds <= 0 ? "即将发车" : "发车 " + autoStartSeconds + "s";
        }
        return autoStartActive ? "自动发车待满" : "候车大厅待命";
    }

    /** 优先使用注册职业的显示名，缺少翻译时只显示可读的路径。 */
    public static String resolveRoleName(@Nullable String roleId) {
        ResourceLocation id = roleId == null ? null : ResourceLocation.tryParse(roleId.trim());
        if (id == null || id.getPath().isBlank()) return "未知职业";
        String key = "announcement.star.role." + id.getPath();
        var role = TMMRoles.ROLES.get(id);
        if (role != null) {
            String name = read(() -> role.getName().getString(), "");
            if (!name.isBlank() && !name.equals(key)) return name;
        }
        return I18n.exists(key) ? I18n.get(key) : id.getPath().replace('_', ' ');
    }
}
