package io.wifi.starrailexpress.battlepass;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.cs2.CS2MvpScoreManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 赛季通行证对局追踪与防刷守卫。
 * <p>
 * 对局过程中仅暂存每位玩家的有效表现（有效阵营击杀、局内任务、会议互动、掉线记录）；
 * 对局结束时统一校验「最低人数门槛」与「最低时长门槛」，通过后才一次性结算对局经验、
 * 每日对局经验软上限、MVP 曜金券与日/周/赛季任务进度，杜绝少人刷局、秒开秒退、挂机蹭分与好人乱杀刷任务。
 */
public final class PassMatchTracker {
    private static volatile boolean matchActive = false;
    private static volatile long matchStartMs = 0L;
    private static volatile int initialPlayerCount = 0;

    private static final Set<UUID> PARTICIPANTS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> DISCONNECTED = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> VALID_KILLS = new ConcurrentHashMap<>();
    private static final Set<UUID> FRIENDLY_FIRE = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> TRAIN_TASKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> MEETING_ACTIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, RoundResult> ROUND_RESULTS = new ConcurrentHashMap<>();

    private record RoundResult(SRERole role, boolean winner, boolean alive) {
    }

    private PassMatchTracker() {
    }

    public static void registerEvents() {
        OnGameStarted.EVENT.register(PassMatchTracker::onMatchStart);
        OnPlayerKilledPlayer.EVENT.register(PassMatchTracker::onPlayerKilled);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (matchActive) {
                UUID id = handler.getPlayer().getUUID();
                if (PARTICIPANTS.contains(id)) {
                    DISCONNECTED.add(id);
                }
            }
        });
    }

    private static void onMatchStart(ServerLevel level) {
        clearState();
        if (level == null) return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        if (gw == null) return;
        int count = 0;
        for (ServerPlayer p : level.players()) {
            if (gw.getRole(p) != null) {
                PARTICIPANTS.add(p.getUUID());
                count++;
            }
        }
        if (count == 0) {
            for (ServerPlayer p : level.players()) {
                PARTICIPANTS.add(p.getUUID());
                count++;
            }
        }
        initialPlayerCount = count;
        matchStartMs = System.currentTimeMillis();
        matchActive = true;
    }

    private static void onPlayerKilled(ServerPlayer victim, ServerPlayer killer,
                                       OnPlayerKilledPlayer.DeathReason reason) {
        if (!matchActive || victim == null || killer == null) return;
        if (killer.level().isClientSide() || victim.getUUID().equals(killer.getUUID())) return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(killer.level());
        if (gw == null || !gw.isRunning()) return;
        SRERole killerRole = gw.getRole(killer);
        SRERole victimRole = gw.getRole(victim);
        if (killerRole == null || victimRole == null) return;

        if (isValidFactionKill(killerRole, victimRole)) {
            VALID_KILLS.merge(killer.getUUID(), 1, Integer::sum);
        } else if (killerRole.isInnocent() && victimRole.isInnocent()) {
            FRIENDLY_FIRE.add(killer.getUUID());
        }
    }

    /** 有效阵营击杀判定：杀手杀非杀手、好人/警长杀非好人、独立中立杀他人（排除同阵营误杀与自杀）。 */
    private static boolean isValidFactionKill(SRERole killerRole, SRERole victimRole) {
        if (killerRole.isKillerTeam()) {
            return !victimRole.isKillerTeam();
        }
        if (killerRole.isInnocent()) {
            return !victimRole.isInnocent();
        }
        if (killerRole.isNeutrals()) {
            return true;
        }
        return false;
    }

    public static void onTrainTaskFinished(ServerPlayer player) {
        if (!matchActive || player == null) return;
        TRAIN_TASKS.merge(player.getUUID(), 1, Integer::sum);
    }

    public static void onMeetingInteraction(ServerPlayer player) {
        if (!matchActive || player == null) return;
        MEETING_ACTIONS.merge(player.getUUID(), 1, Integer::sum);
    }

    /** 由 GameUtils.recordWinStats 对每位参战玩家登记胜负与角色，统一在 flushMatchSettlement 结算。 */
    public static void recordPlayerRoundResult(ServerPlayer player, SRERole role, boolean isWinner) {
        if (player == null) return;
        boolean alive = !GameUtils.isPlayerEliminated(player) && player.isAlive();
        ROUND_RESULTS.put(player.getUUID(), new RoundResult(role, isWinner, alive));
    }

    /** 对局全部胜负统计完毕后统一做防刷校验、MVP 判定、对局经验与任务结算。 */
    public static void flushMatchSettlement(ServerLevel level, SREGameWorldComponent gameComponent) {
        if (!matchActive) {
            ROUND_RESULTS.clear();
            return;
        }
        try {
            BattlePassGlobalConfig global = BattlePassConfigManager.getGlobal();
            if (!global.enabled) {
                return;
            }
            long durationSec = Math.max(0L, (System.currentTimeMillis() - matchStartMs) / 1000L);
            int playersAtStart = Math.max(initialPlayerCount, ROUND_RESULTS.size());

            if (global.minPlayers > 0 && playersAtStart < global.minPlayers) {
                notifySkipped(level, "开局人数不足 " + global.minPlayers + " 人（本局 " + playersAtStart + " 人）");
                return;
            }
            if (global.minDurationSeconds > 0 && durationSec < global.minDurationSeconds) {
                notifySkipped(level, "对局时长不足 " + global.minDurationSeconds + " 秒（本局 " + durationSec + " 秒）");
                return;
            }

            UUID mvpUuid = null;
            try {
                mvpUuid = CS2MvpScoreManager.getMvp(level, gameComponent);
            } catch (Exception e) {
                SRE.LOGGER.warn("[BattlePass] Failed to resolve MVP during settlement", e);
            }

            Map<UUID, ServerPlayer> onlineMap = new HashMap<>();
            for (ServerPlayer p : level.players()) {
                onlineMap.put(p.getUUID(), p);
            }

            Set<UUID> settledIds = new HashSet<>(ROUND_RESULTS.keySet());
            for (UUID uuid : settledIds) {
                ServerPlayer player = onlineMap.get(uuid);
                if (player == null) continue;
                RoundResult res = ROUND_RESULTS.get(uuid);
                if (res == null) continue;

                // 反挂机判定：正在挂机中的玩家不发完赛经验与任务
                boolean afk = isPlayerAfk(player);
                if (afk) {
                    player.sendSystemMessage(Component.literal(
                            "[赛季通行证] 检测到本局处于挂机状态，本局通行证经验与任务进度不予结算。")
                            .withStyle(ChatFormatting.YELLOW));
                    continue;
                }

                // 中途退局后未在结算前重连的不结算（上面 onlineMap 已滤掉离线的；若途中掉过线则仅免完赛分但仍保留有效表现）
                boolean hadDisconnect = DISCONNECTED.contains(uuid);
                int kills = VALID_KILLS.getOrDefault(uuid, 0);
                int tasks = TRAIN_TASKS.getOrDefault(uuid, 0);
                int meetings = MEETING_ACTIONS.getOrDefault(uuid, 0);
                boolean isMvp = uuid.equals(mvpUuid);

                int rawXp = 0;
                List<String> breakdown = new ArrayList<>();
                if (!hadDisconnect && global.xpMatchFinish > 0) {
                    rawXp += global.xpMatchFinish;
                    breakdown.add("完赛 +" + global.xpMatchFinish);
                }
                if (res.winner() && global.xpMatchWin > 0) {
                    rawXp += global.xpMatchWin;
                    breakdown.add("胜利 +" + global.xpMatchWin);
                }
                if (res.alive() && global.xpMatchSurvive > 0) {
                    rawXp += global.xpMatchSurvive;
                    breakdown.add("存活 +" + global.xpMatchSurvive);
                }
                if (kills > 0 && global.xpValidKill > 0) {
                    int kXp = kills * global.xpValidKill;
                    if (global.xpValidKillCapPerMatch > 0) {
                        kXp = Math.min(kXp, global.xpValidKillCapPerMatch);
                    }
                    rawXp += kXp;
                    breakdown.add("有效击杀 +" + kXp);
                }
                if (tasks > 0 && global.xpTrainTask > 0) {
                    int tXp = tasks * global.xpTrainTask;
                    if (global.xpTrainTaskCapPerMatch > 0) {
                        tXp = Math.min(tXp, global.xpTrainTaskCapPerMatch);
                    }
                    rawXp += tXp;
                    breakdown.add("列车任务 +" + tXp);
                }
                if (isMvp && global.xpMvpBonus > 0) {
                    rawXp += global.xpMvpBonus;
                    breakdown.add("MVP +" + global.xpMvpBonus);
                }

                int gainedXp = rawXp > 0
                        ? BattlePassDataManager.addExperience(player, rawXp, true, "对局结算")
                        : 0;
                int mvpVoucher = isMvp ? BattlePassDataManager.grantMvpVouchers(player) : 0;

                // V2 核验午夜火漆密约（对局高光心理赌约）
                BattlePassDataManager.PactOutcome pactOutcome = BattlePassDataManager.settleMidnightPact(
                        player, rawXp, res.alive(), res.winner(), kills, tasks, isMvp,
                        FRIENDLY_FIRE.contains(uuid));

                // 推进通行证任务进度
                if (!hadDisconnect) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_PLAY_MATCH, "", 1);
                }
                if (res.winner()) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_WIN_MATCH, "", 1);
                }
                if (res.alive()) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_SURVIVE_MATCH, "", 1);
                }
                if (res.role() != null) {
                    FactionCardType faction = FactionCardType.fromRole(res.role());
                    if (faction != FactionCardType.NONE) {
                        if (!hadDisconnect) {
                            BattlePassDataManager.recordQuestProgress(
                                    player, BattlePassSeasonConfig.OBJ_PLAY_FACTION, faction.questKey, 1);
                        }
                        if (res.winner()) {
                            BattlePassDataManager.recordQuestProgress(
                                    player, BattlePassSeasonConfig.OBJ_WIN_FACTION, faction.questKey, 1);
                        }
                    }
                }
                if (kills > 0) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_VALID_KILL, "", kills);
                }
                if (tasks > 0) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_COMPLETE_TRAIN_TASK, "", tasks);
                }
                if (meetings > 0) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_REPORT_OR_MEETING, "", meetings);
                }
                if (isMvp) {
                    BattlePassDataManager.recordQuestProgress(player, BattlePassSeasonConfig.OBJ_EARN_MVP, "", 1);
                }

                if (gainedXp > 0 || mvpVoucher > 0 || pactOutcome.hadPact()) {
                    String extraCapNote = (rawXp > gainedXp && global.dailyMatchXpCap > 0)
                            ? "（已达今日对局 XP 上限 " + global.dailyMatchXpCap + "）" : "";
                    String summary = "[赛季通行证] 本局结算：+" + gainedXp + " XP"
                            + (mvpVoucher > 0 ? ("，MVP 曜金券 +" + mvpVoucher) : "")
                            + extraCapNote
                            + (breakdown.isEmpty() ? "" : " [" + String.join(" / ", breakdown) + "]")
                            + (pactOutcome.hadPact() ? (" | 密约：" + pactOutcome.summary()) : "");
                    player.sendSystemMessage(Component.literal(summary).withStyle(ChatFormatting.GOLD));
                }
            }
        } catch (Exception e) {
            SRE.LOGGER.error("[BattlePass] Error during match settlement", e);
        } finally {
            clearState();
        }
    }

    private static boolean isPlayerAfk(ServerPlayer player) {
        try {
            SREPlayerAFKComponent afk = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
            return afk != null && afk.isAFK();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void notifySkipped(ServerLevel level, String reason) {
        for (ServerPlayer p : level.players()) {
            if (ROUND_RESULTS.containsKey(p.getUUID())) {
                p.sendSystemMessage(Component.literal("[赛季通行证] 本局未计入通行证进度：" + reason)
                        .withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static void clearState() {
        matchActive = false;
        matchStartMs = 0L;
        initialPlayerCount = 0;
        PARTICIPANTS.clear();
        DISCONNECTED.clear();
        VALID_KILLS.clear();
        FRIENDLY_FIRE.clear();
        TRAIN_TASKS.clear();
        MEETING_ACTIONS.clear();
        ROUND_RESULTS.clear();
    }
}
