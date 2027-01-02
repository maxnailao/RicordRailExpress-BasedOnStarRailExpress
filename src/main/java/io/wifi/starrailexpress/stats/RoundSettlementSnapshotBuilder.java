package io.wifi.starrailexpress.stats;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaReplay;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.replay.ReplayEventTypes.EventType;
import io.wifi.starrailexpress.api.replay.ReplayTimelineEvent;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.HighlightAward;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.PlayerEntry;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.TimelineEntry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.role.ModRoles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.ToIntFunction;

/** 在服务端清理本局职业和统计前生成结算快照。 */
public final class RoundSettlementSnapshotBuilder {
    private RoundSettlementSnapshotBuilder() {}

    /** 未预先记录 MVP 时，只计算获奖者，不写入统计。 */
    public static void broadcast(ServerLevel world, SREGameRoundEndComponent roundEnd,
                                 SREGameWorldComponent gameComponent) {
        broadcast(world, roundEnd, gameComponent, Optional.empty());
    }

    /** 优先使用本局已记录的 MVP，向全服在线玩家发送同一份快照。 */
    public static void broadcast(ServerLevel world, SREGameRoundEndComponent roundEnd,
                                 SREGameWorldComponent gameComponent, Optional<UUID> mvpUuid) {
        Map<UUID, Integer> tasks = new HashMap<>();
        List<TimelineEntry> timeline = readTimeline(tasks);
        List<PlayerEntry> players = new ArrayList<>();
        List<MvpRecorder.Candidate> candidates = new ArrayList<>();
        String looseEndWinnerName = "";
        var mode = gameComponent.getGameMode();
        for (var info : roundEnd.players) {
            try {
                UUID id = info.player().getId();
                String name = info.player().getName();
                if (id.equals(gameComponent.getLooseEndWinner())) {
                    looseEndWinnerName = name;
                }
                SRERole role = gameComponent.getRole(id);
                String roleId = role == null ? "" : role.identifier().toString();
                boolean winner = info.hasWin() || roundEnd.CustomWinnerPlayers.contains(id);
                if (!winner && mode != null && !mode.shouldRecordPlayerStats() && role != null) {
                    var online = world.getServer().getPlayerList().getPlayer(id);
                    winner = online != null && GameUtils.isPlayerWinning(world, online, roundEnd,
                            gameComponent, mode.onlyOneWinner());
                }
                int kills = gameComponent.getPlayerKills(id);
                int completed = tasks.getOrDefault(id, 0);
                boolean killedBySnowHunter = info.wasDead() && (info.killedBySnowHunter()
                        || org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterSettlementTracker
                                .wasKilledBySnowHunterThisRound(id));
                players.add(new PlayerEntry(id, name, roleId, teamBucket(world, id, role), winner, info.wasDead(),
                        killedBySnowHunter, kills, completed));
                if (mvpUuid.isEmpty() && role != null) {
                    candidates.add(new MvpRecorder.Candidate(id, roleId, winner, role.canUseKiller(), kills, completed));
                }
            } catch (RuntimeException | LinkageError ex) {
                SRE.LOGGER.warn("Unable to read settlement player", ex);
            }
        }

        var status = roundEnd.getWinStatus();
        if (mvpUuid.isEmpty() && status != GameUtils.WinStatus.NONE && status != GameUtils.WinStatus.NO_PLAYER) {
            mvpUuid = Optional.ofNullable(MvpRecorder.selectMvp(candidates));
        }
        String mapId = AreasWorldComponent.KEY.maybeGet(world).map(areas -> areas.mapName).orElse("");
        int duration = GameUtils.startTime > 0 ? (int) ((System.currentTimeMillis() - GameUtils.startTime) / 1000L) : 0;
        boolean custom = status == GameUtils.WinStatus.CUSTOM || status == GameUtils.WinStatus.CUSTOM_COMPONENT;
        var payload = new RoundSettlementSnapshotPayload(mapId, mode == null ? "" : mode.identifier.toString(),
                duration, status.ordinal(), custom ? roundEnd.CustomWinnerID : "", custom ? roundEnd.CustomWinnerColor : 0,
                looseEndWinnerName, mvpUuid, players, awards(players), timeline);
        for (var player : world.getServer().getPlayerList().getPlayers()) {
            try {
                ServerPlayNetworking.send(player, payload);
            } catch (RuntimeException | LinkageError ex) {
                SRE.LOGGER.warn("Unable to send settlement to {}", player.getUUID(), ex);
            }
        }
    }

    private static int teamBucket(ServerLevel world, UUID playerId, SRERole role) {
        if (role == ModRoles.CHARA && CharaMeta.isSettlementFrisk(world, playerId)) {
            return RoundSettlementSnapshotPayload.TEAM_CIVILIAN;
        }
        if (role != null && ModRoles.isLooseEndVariant(role)) return RoundSettlementSnapshotPayload.TEAM_LOOSE_END;
        return switch (RoleTeam.of(role)) {
            case CIVILIAN -> RoundSettlementSnapshotPayload.TEAM_CIVILIAN;
            case SHERIFF -> RoundSettlementSnapshotPayload.TEAM_VIGILANTE;
            case KILLER -> RoundSettlementSnapshotPayload.TEAM_KILLER;
            case null -> RoundSettlementSnapshotPayload.TEAM_LOOSE_END;
            default -> RoundSettlementSnapshotPayload.TEAM_NEUTRAL;
        };
    }

    private static List<HighlightAward> awards(List<PlayerEntry> players) {
        List<HighlightAward> awards = new ArrayList<>(3);
        addTop(awards, players, "gui.sre.settlement.award.top_killer", PlayerEntry::kills);
        addTop(awards, players, "gui.sre.settlement.award.top_tasks", PlayerEntry::tasks);
        var survivors = players.stream().filter(p -> !p.dead()).limit(2).toList();
        if (survivors.size() == 1) {
            var p = survivors.getFirst();
            awards.add(new HighlightAward("gui.sre.settlement.award.sole_survivor", p.uuid(), p.name(), p.roleId(), "1"));
        }
        return awards;
    }

    private static void addTop(List<HighlightAward> awards, List<PlayerEntry> players, String key,
                               ToIntFunction<PlayerEntry> value) {
        players.stream().filter(p -> value.applyAsInt(p) > 0).max(Comparator.comparingInt(value))
                .ifPresent(p -> awards.add(new HighlightAward(key, p.uuid(), p.name(), p.roleId(),
                        Integer.toString(value.applyAsInt(p)))));
    }

    private static List<TimelineEntry> readTimeline(Map<UUID, Integer> tasks) {
        record Highlight(ReplayTimelineEvent event, String charaType) {}
        List<Highlight> highlights = new ArrayList<>();
        List<TimelineEntry> entries = new ArrayList<>();
        try {
            var replay = SRE.REPLAY_MANAGER;
            if (replay == null || replay.currentReplayData == null) return List.of();
            for (var event : replay.getTimelineEvents(true)) {
                if (event == null || event.type() == null) continue;
                // 与 MVP 统计使用相同的完整任务记录，展示时排除隐藏事件。
                if (event.type() == EventType.TASK_COMPLETE && event.actor() != null && event.actor().uuid() != null) {
                    tasks.merge(event.actor().uuid(), 1, Integer::sum);
                }
                if (event.hidden()) continue;
                switch (event.type()) {
                    case GAME_START, GAME_END, PLAYER_KILL, PLAYER_POISONED, PLAYER_REVIVAL,
                            CHANGE_ROLE, BLACKOUT_START, BLACKOUT_END, BOMB_DEFUSE, BOMB_DETONATE ->
                            highlights.add(new Highlight(event, null));
                    case CUSTOM_EVENT -> {
                        String charaType = CharaReplay.classifyForSettlement(event.text());
                        if (charaType != null) highlights.add(new Highlight(event, charaType));
                    }
                }
            }
            highlights.sort(Comparator.comparingLong(h -> h.event().relativeTimestamp()));
            if (highlights.size() > 40) highlights.subList(37, highlights.size() - 3).clear();
            for (var highlight : highlights) {
                var event = highlight.event();
                String charaType = highlight.charaType();
                try {
                    entries.add(new TimelineEntry((int) (Math.max(0L, event.relativeTimestamp()) / 1000L),
                            charaType != null ? charaType : event.type().name(),
                            charaType != null ? ModRoles.CHARA.identifier().toString()
                                    : event.actor() == null ? "" : event.actor().roleId(),
                            event.target() == null ? "" : event.target().roleId(),
                            event.text() == null ? event.type().name() : event.text().getString()));
                } catch (RuntimeException | LinkageError ex) {
                    SRE.LOGGER.warn("Unable to read settlement event {}", event.id(), ex);
                }
            }
        } catch (RuntimeException | LinkageError ex) {
            SRE.LOGGER.warn("Unable to read settlement replay", ex);
        }
        return entries;
    }
}
