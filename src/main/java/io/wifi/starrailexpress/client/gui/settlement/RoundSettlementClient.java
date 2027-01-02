package io.wifi.starrailexpress.client.gui.settlement;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.client.gui.screen.MapVoteScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation.RoleRotationScreen;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.util.LocalPlayerSkinCache;
import io.wifi.starrailexpress.client.util.SREClientUtils;
import io.wifi.starrailexpress.content.vote.client.GameModeVoteScreen;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * <b>对局三幕纯 2D 谢幕结算客户端生命周期控制器</b>。
 *
 * <p>
 * 严格按 {@link SREGameWorldComponent.GameStatus} 四态分支管理结算触发，彻底消除
 * {@code isRunning()} 在 {@code STOPPING} 态为 {@code true} 引发的竞态丢结算问题：
 * <ul>
 * <li>{@code STARTING / ACTIVE}：立即关闭结算屏并清空挂起状态；</li>
 * <li>{@code STOPPING}：保留挂起标志与快照，等待切回 {@code INACTIVE}；</li>
 * <li>{@code INACTIVE} 收到快照后立即弹出 {@link RoundSettlementScreen}。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class RoundSettlementClient {

    /** 若快照包稍晚于结束通知到达，最多宽限等待 220ms 后使用客户端回退快照开屏。 */
    private static final long SNAPSHOT_GRACE_MS = 220L;
    private static final Map<UUID, PlayerInfo> endingPlayers = new HashMap<>();

    private static boolean registered;
    private static boolean pendingOpen;
    private static boolean handlingCurrentEnd;
    private static long armedAt;
    private static long inactiveSeenAt;
    @Nullable
    private static RoundSettlementSnapshotPayload cachedSnapshot;

    private RoundSettlementClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        ClientPlayNetworking.registerGlobalReceiver(RoundSettlementSnapshotPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    cachedSnapshot = payload;
                    if ("chara".equals(payload.customWinnerId()) && context.client().screen instanceof org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEraseChoiceScreen
                            && !pendingOpen) armForEnding();
                    if (context.client().screen instanceof RoundSettlementScreen screen) {
                        screen.applySnapshot(payload);
                    }
                }));

        ClientTickEvents.END_CLIENT_TICK.register(RoundSettlementClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    /** 由 {@link RoundTextRenderer#startEnd()} 调用：标记本局结束交由新结算演出接管。 */
    public static void armForEnding() {
        // 切回大厅时名单可能重建。保留结算时的玩家档案，让尚未加载好的皮肤也能在后续帧更新。
        endingPlayers.clear();
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            for (PlayerInfo info : connection.getOnlinePlayers()) {
                endingPlayers.put(info.getProfile().getId(), info);
            }
        }
        pendingOpen = true;
        handlingCurrentEnd = true;
        armedAt = System.currentTimeMillis();
        inactiveSeenAt = 0L;
    }

    /** 结算头像始终取玩家档案，不依赖臭企鹅等职业的实体渲染。 */
    public static ResourceLocation resolveAvatarSkin(UUID uuid) {
        PlayerInfo info = endingPlayers.get(uuid);
        if (info != null) {
            var skin = info.getSkin();
            if (skin != null && skin.texture() != null && !LocalPlayerSkinCache.isDefaultSkin(skin)) {
                return skin.texture();
            }
        }
        return UiSurface.resolvePlayerSkin(uuid);
    }

    /** 当前是否由新版 2D 剧场结算接管（用于抑制旧 HUD 结算叠加层与重复音效）。 */
    public static boolean isHandlingCurrentEnd() {
        Minecraft mc = Minecraft.getInstance();
        return handlingCurrentEnd || (mc != null && mc.screen instanceof RoundSettlementScreen);
    }

    public static boolean shouldSuppressWorldFade() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.screen instanceof RoundSettlementScreen && isHandlingCurrentEnd();
    }

    public static boolean shouldHoldCurtain(SREGameWorldComponent game) {
        return pendingOpen && game != null && game.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE;
    }

    static void onScreenClosed() {
        endingPlayers.clear();
        handlingCurrentEnd = false;
        pendingOpen = false;
        RoundTextRenderer.endTime = 0;
    }

    public static void clear() {
        endingPlayers.clear();
        pendingOpen = false;
        handlingCurrentEnd = false;
        armedAt = 0L;
        inactiveSeenAt = 0L;
        cachedSnapshot = null;
    }

    private static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            clear();
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(client.level);
        if (game == null) {
            return;
        }
        SREGameWorldComponent.GameStatus status = game.getGameStatus();
        switch (status) {
            case STARTING, ACTIVE -> {
                if (client.screen instanceof RoundSettlementScreen) {
                    client.setScreen(null);
                }
                if (pendingOpen || handlingCurrentEnd || cachedSnapshot != null) {
                    clear();
                }
                return;
            }
            case STOPPING -> {
                // 停局过渡期间保留快照与挂起状态，静候切入 INACTIVE
                inactiveSeenAt = 0L;
                return;
            }
            case INACTIVE -> {
                if (!pendingOpen) {
                    return;
                }
                long now = System.currentTimeMillis();
                if (inactiveSeenAt == 0L) {
                    inactiveSeenAt = now;
                }
                // 超时安全兜底（例如极端情况下 12 秒仍被其它界面挡住则放弃自动弹出）
                if (now - armedAt > 12_000L) {
                    clear();
                    return;
                }
                boolean handoff = client.screen instanceof org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEraseChoiceScreen choice && !choice.preview();
                if (cachedSnapshot == null && (now - inactiveSeenAt) < SNAPSHOT_GRACE_MS) {
                    return;
                }
                // 绝不顶掉已进入的新一轮投票或选角界面
                if (client.screen instanceof GameModeVoteScreen
                        || client.screen instanceof MapVoteScreen
                        || client.screen instanceof RoleRotationScreen) {
                    clear();
                    return;
                }
                if (!handoff && client.screen != null && !(client.screen instanceof RoundSettlementScreen)) {
                    return;
                }
                SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(client.level);
                RoundSettlementSnapshotPayload payload = cachedSnapshot != null
                        ? cachedSnapshot
                        : buildFallbackSnapshot(client, roundEnd, game);
                pendingOpen = false;
                handlingCurrentEnd = true;
                game.setFade(0);
                io.wifi.starrailexpress.client.SREClient.syncFadeMasterVolume(client, game);
                client.setScreen(new RoundSettlementScreen(payload));
            }
        }
    }

    private static RoundSettlementSnapshotPayload buildFallbackSnapshot(
            Minecraft client, SREGameRoundEndComponent roundEnd, SREGameWorldComponent game) {
        String mapId = "";
        if (client.level != null) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(client.level);
            if (areas != null && areas.mapName != null) {
                mapId = areas.mapName;
            }
        }
        String modeId = game.getGameMode() != null && game.getGameMode().identifier != null
                ? game.getGameMode().identifier.toString() : "";
        String looseWinner = game.getLooseEndWinner() != null
                ? SREClientUtils.getPlayerNameByUid(game.getLooseEndWinner()) : "";

        List<RoundSettlementSnapshotPayload.PlayerEntry> entries = new ArrayList<>();
        if (roundEnd != null && roundEnd.players != null) {
            for (SREGameRoundEndComponent.RoundEndData data : roundEnd.players) {
                if (data == null || data.player() == null) {
                    continue;
                }
                UUID uid = data.player().getId();
                String name = data.player().getName() != null ? data.player().getName() : "Unknown";
                SRERole role = RoundTextRenderer.lastRole.get(uid);
                String roleId = role != null && role.identifier() != null ? role.identifier().toString() : "";
                int bucket = classifyTeamBucket(uid, role);
                entries.add(new RoundSettlementSnapshotPayload.PlayerEntry(
                        uid, name, roleId, bucket, data.hasWin(), data.wasDead(), data.killedBySnowHunter(), 0, 0));
            }
        }
        int winOrd = roundEnd != null && roundEnd.getWinStatus() != null ? roundEnd.getWinStatus().ordinal() : 0;
        String customId = roundEnd != null && roundEnd.CustomWinnerID != null ? roundEnd.CustomWinnerID : "";
        int customCol = roundEnd != null ? roundEnd.CustomWinnerColor : 0;

        return new RoundSettlementSnapshotPayload(
                mapId, modeId, 0, winOrd, customId, customCol, looseWinner,
                Optional.empty(), entries, List.of(), List.of());
    }

    private static int classifyTeamBucket(UUID uid, @Nullable SRERole role) {
        if (role == null) {
            return RoundSettlementSnapshotPayload.TEAM_CIVILIAN;
        }
        if (role == org.agmas.noellesroles.role.ModRoles.CHARA
                && org.agmas.noellesroles.game.roles.neutral.chara.client.CharaIdentityClient.frisk(uid)) {
            return RoundSettlementSnapshotPayload.TEAM_CIVILIAN;
        }
        if (org.agmas.noellesroles.role.ModRoles.isLooseEndVariant(role)) {
            return RoundSettlementSnapshotPayload.TEAM_LOOSE_END;
        }
        RoleTeam team = RoleTeam.of(role);
        if (team == RoleTeam.KILLER) {
            return RoundSettlementSnapshotPayload.TEAM_KILLER;
        }
        if (team == RoleTeam.SHERIFF || role.isVigilanteTeam()) {
            return RoundSettlementSnapshotPayload.TEAM_VIGILANTE;
        }
        if (role.isNeutrals() || (team != null && team != RoleTeam.CIVILIAN)) {
            return RoundSettlementSnapshotPayload.TEAM_NEUTRAL;
        }
        return RoundSettlementSnapshotPayload.TEAM_CIVILIAN;
    }
}
