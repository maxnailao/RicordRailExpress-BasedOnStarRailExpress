package io.wifi.starrailexpress.stats;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.ReplayEventTypes;
import io.wifi.starrailexpress.api.replay.ReplayTimelineEvent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 停局后的本局 MVP 判定与统计写入。
 *
 * <p>结算舞台（舞台重建、黑幕、谢幕与 MVP 回放）已移除，这里只保留「谁是本局 MVP」这一件事，
 * 以及它落到 {@link PlayerStats} 上的两笔账：玩家总 MVP 次数 +1、其本局职业的 MVP 次数 +1。
 *
 * <p>判定口径沿用舞台时期的快照：MVP 只从获胜者中选，贡献分 = 击杀数 + 非杀手的任务完成数；
 * 同分依次比较击杀数、UUID，保证每局结果确定。
 *
 * <p>必须在胜负统计写完、职业与本局统计清空之前调用，否则拿不到本局击杀、职业与回放时间线。
 */
public final class MvpRecorder {

    private MvpRecorder() { }

    /**
     * 判定本局 MVP 并写进统计。
     *
     * @return 本局 MVP 的 UUID；无有效对局、没有 MVP 或无回放数据时为 {@code null}
     */
    public static UUID record(ServerLevel world, SREGameRoundEndComponent result, SREGameWorldComponent game) {
        if (result.players.isEmpty()
                || result.getWinStatus() == GameUtils.WinStatus.NONE
                || result.getWinStatus() == GameUtils.WinStatus.NO_PLAYER) return null;
        GameReplayManager replay = SRE.REPLAY_MANAGER;
        if (replay == null || replay.currentReplayData == null) return null;

        // 任务完成数只用于贡献分：杀手身份的任务不计入（见 Candidate#score）。
        Map<UUID, Integer> tasks = new HashMap<>();
        for (ReplayTimelineEvent event : replay.getTimelineEvents(true)) {
            if (event.type() == ReplayEventTypes.EventType.TASK_COMPLETE && event.actor() != null)
                tasks.merge(event.actor().uuid(), 1, Integer::sum);
        }

        List<Candidate> candidates = new ArrayList<>();
        for (var entry : result.players) {
            UUID id = entry.player().getId();
            SRERole role = game.getRole(id);
            if (role == null && !replay.currentReplayData.getPlayerRoles().containsKey(id)) continue;
            ServerPlayer online = world.getServer().getPlayerList().getPlayer(id);
            boolean winner = entry.hasWin() || result.CustomWinnerPlayers.contains(id)
                    || (!game.getGameMode().shouldRecordPlayerStats() && online != null
                            && GameUtils.isPlayerWinning(world, online, result, game,
                                    game.getGameMode().onlyOneWinner()));
            String roleId = role == null
                    ? replay.currentReplayData.getPlayerRoles().get(id)
                    : role.identifier().toString();
            candidates.add(new Candidate(id, roleId == null ? "" : roleId, winner,
                    role != null && role.canUseKiller(), game.getPlayerKills(id), tasks.getOrDefault(id, 0)));
        }

        UUID mvp = selectMvp(candidates);
        recordMvp(world, game, candidates, mvp);
        return mvp;
    }

    /** 只在获胜者中选 MVP；贡献分、击杀数、UUID 依次作为排序依据。 */
    public static UUID selectMvp(List<Candidate> candidates) {
        return candidates.stream().filter(Candidate::winner)
                .sorted(Comparator.comparingInt(Candidate::score).reversed()
                        .thenComparing(Comparator.comparingInt(Candidate::kills).reversed())
                        .thenComparing(candidate -> candidate.id().toString()))
                .map(Candidate::id).findFirst().orElse(null);
    }

    /**
     * 把本局 MVP 写进玩家统计：玩家总 MVP 次数 +1，其本局职业的 MVP 次数 +1。
     * <p>只写在线条目：统计条目在断线时才落盘，给离线 UUID 建条目会连同这一局一起丢掉。
     * 不计入统计的游戏模式（{@link io.wifi.starrailexpress.api.GameMode#shouldRecordPlayerStats()} 为假）
     * 同样不记 MVP，避免只涨 MVP 不涨场次的畸形数据。</p>
     */
    private static void recordMvp(ServerLevel world, SREGameWorldComponent game,
                                  List<Candidate> candidates, UUID mvp) {
        if (mvp == null || !game.getGameMode().shouldRecordPlayerStats()) return;
        ServerPlayer player = world.getServer().getPlayerList().getPlayer(mvp);
        if (player == null) return;
        PlayerStats stats = PlayerStatsManager.get(player);
        stats.incrementTotalMvps();
        Candidate actor = null;
        for (Candidate candidate : candidates) {
            if (candidate.id().equals(mvp)) {
                actor = candidate;
                break;
            }
        }
        if (actor == null || actor.role() == null || actor.role().isBlank()) return;
        ResourceLocation roleId = ResourceLocation.tryParse(actor.role());
        if (roleId != null) stats.getOrCreateRoleStats(roleId).incrementMvpsAsRole();
    }

    /** MVP 候选：只用判定需要的字段，不再带舞台渲染用的名字、颜色与死亡状态。 */
    public record Candidate(UUID id, String role, boolean winner, boolean killer, int kills, int tasks) {
        /** 贡献分：击杀数 + 非杀手的任务完成数。 */
        public int score() {
            return kills + (killer ? 0 : tasks);
        }
    }
}
