package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.title.SpecialTitles;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.rules.ArmorRules;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.SeventhSealStateS2CPacket.*;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;
import java.util.function.Consumer;

import static org.agmas.noellesroles.game.apocalypse.ApocalypseManager.*;

public final class SeventhSealManager {
    public static final ResourceLocation BETRAYED = Noellesroles.id("seventh_seal_betrayed");
    public static final String DAWN_ID = "seventh_seal_dawn";
    private static final Map<ServerLevel, SeventhSealManager> GAMES = new IdentityHashMap<>();
    // 语音和网络线程只读取主线程发布的不可变名单。
    private static volatile Set<UUID> speakers = Set.of();
    private static volatile Set<ServerLevel> pausedWorlds = Set.of();

    public static Set<UUID> speakers() { return speakers; }

    private static void publish() {
        var ids = new HashSet<UUID>();
        var worlds = new HashSet<ServerLevel>();
        for (var game : GAMES.values()) {
            if (game.locked() && active(game.level)) {
                worlds.add(game.level);
                ids.addAll(game.votes.keySet());
            }
        }
        speakers = Set.copyOf(ids);
        pausedWorlds = Set.copyOf(worlds);
    }

    private final ServerLevel level;
    private final Map<UUID, Choice> votes = new HashMap<>();
    private final Map<UUID, Choice> simVotes = new HashMap<>();
    private final Set<UUID> observers = new HashSet<>();
    private final List<UUID> sacrifices = new ArrayList<>();
    private final Set<UUID> ash = new HashSet<>();
    private final List<String> names = new ArrayList<>();
    private Phase phase = Phase.CLEAR;
    private int remaining, elapsed, struck;
    private boolean priorFreeze, priorSkills, resolved;
    private Era era;

    private SeventhSealManager(ServerLevel level) {
        this.level = level;
    }

    static void register() {
        var first = Noellesroles.id("seventh_seal_first");
        AllowGameEnd.EVENT.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        AllowGameEnd.EVENT.register(first, (world, status, loose) ->
                intercept(world, status) ? WinStatus.NONE : WinStatus.NOT_MODIFY);
        AllowPlayerWin.EVENT.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        AllowPlayerWin.EVENT.register(first, (world, p, role, status, result, game) ->
                status == WinStatus.CUSTOM && DAWN_ID.equals(result.CustomWinnerID)
                        ? TrueFalseResult.TRUE : TrueFalseResult.PASS);
        OnRoleSkillUse.BEFORE.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        OnRoleSkillUse.BEFORE.register(first, (p, role) -> !frozen(p.level()));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !frozen(entity.level()));
        ArmorRules.canStickArmor.add(info -> BETRAYED.equals(info.deathReason()));
        ServerPlayNetworking.registerGlobalReceiver(SeventhSealVoteC2SPacket.ID, (packet, context) ->
                context.server().execute(() -> {
                    var p = context.player();
                    var game = GAMES.get(p.serverLevel());
                    if (game != null) game.vote(p, packet.reveal());
                }));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var world : server.getAllLevels()) {
                var game = GAMES.get(world);
                if (game != null) game.tick();
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ApocalypseChronicleSavedData.get(handler.player.serverLevel()).deliver(handler.player);
            sync(handler.player);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> sync(p));
        ServerWorldEvents.UNLOAD.register((server, world) -> clear(world));
        OnGameInitialized.EVENT.register(SeventhSealManager::clear);
    }

    private static void sync(ServerPlayer p) {
        var game = GAMES.get(p.serverLevel());
        if (game != null) game.sendState(p);
    }

    static boolean active(ServerLevel world) {
        return SREGameWorldComponent.KEY.get(world).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
    }

    public static boolean anyFrozen(net.minecraft.server.MinecraftServer server) {
        for (var world : server.getAllLevels()) if (frozen(world)) return true;
        return false;
    }

    public static boolean frozen(Level world) {
        if (!(world instanceof ServerLevel server)) return false;
        return pausedWorlds.contains(server);
    }

    private boolean locked() {
        return switch (phase) {
            case SILENCE, REVEAL, DAWN, ASHES -> true;
            default -> false;
        };
    }

    public static boolean ashen(Level level, UUID id) {
        var game = level instanceof ServerLevel s ? GAMES.get(s) : null;
        return game != null && game.ash.contains(id);
    }

    public static int cooldownStep(Level level) {
        return battle(level) && level.getGameTime() % 3 == 0 ? 2 : 1;
    }

    public static boolean battle(Level level) {
        var game = level instanceof ServerLevel s ? GAMES.get(s) : null;
        return game != null && game.phase == Phase.BATTLE;
    }

    static boolean isActiveOrResolved(ServerLevel level) {
        var game = GAMES.get(level);
        return game != null && (game.phase != Phase.CLEAR || game.resolved);
    }

    public static boolean intercept(ServerLevel level, WinStatus proposed) {
        if (!active(level)) return false;
        var game = GAMES.get(level);
        boolean ending = proposed != WinStatus.NONE && proposed != WinStatus.NOT_MODIFY;
        if (isActiveOrResolved(level)) {
            if (game.phase == Phase.BUFFER && ending) game.open();
            return game.locked();
        }
        if (!ending || proposed == WinStatus.CUSTOM || !ApocalypseChronicleSavedData.get(level).seventhSealReady())
            return false;
        var round = currentRound(level);
        boolean timeout = proposed == WinStatus.TIME;
        if ((round != null && round.sixthSealWaitMatchEnd) || (timeout && hasLivingBloodJudge(level)))
            return loosenFromJudgeDefeat(level, timeout ? "timeout" : "match_end");
        return false;
    }

    static boolean loosenFromJudgeDefeat(ServerLevel level, String reason) {
        if (!active(level) || isActiveOrResolved(level)) return false;
        return bufferInternal(level, config().seventhSealDefeatBufferSeconds, reason);
    }

    static boolean buffer(ServerLevel level, int seconds) {
        return bufferInternal(level, seconds, null);
    }

    private static boolean bufferInternal(ServerLevel level, int seconds, String reason) {
        if (!active(level)) return false;
        var game = GAMES.computeIfAbsent(level, SeventhSealManager::new);
        if (game.resolved || game.phase != Phase.CLEAR) return false;
        var data = ApocalypseChronicleSavedData.get(level);
        data.changeAct(level, ApocalypseChronicleSavedData.Act.ACT_3_SEVENTH_SEAL);
        data.resumeSeventhSeal(level);
        String key = "killed".equals(reason) ? "seventh.judge_fallen"
                : "timeout".equals(reason) ? "seventh.judge_timeout" : "seventh.loosen";
        level.getServer().getPlayerList().broadcastSystemMessage(message(key, seconds), false);
        game.enter(Phase.BUFFER, ticks(seconds));
        var tag = new CompoundTag();
        tag.putString("reason", reason == null ? "" : reason);
        tag.putInt("seconds", seconds);
        ApocalypseChronicleSyncPayload.effect(ApocalypseChronicleSyncPayload.Event.SEVENTH_LOOSEN, tag).broadcast(level);
        log("loosen");
        level.getServer().overworld().getDataStorage().save();
        return true;
    }

    static void recover(ServerLevel level) {
        if (GAMES.containsKey(level)) return;
        var game = new SeventhSealManager(level);
        GAMES.put(level, game);
        game.remaining = Math.max(1, ticks(config().seventhSealRecoverySeconds)
                - (int) SREGameTimeComponent.KEY.get(level).getTicksFromGameStart());
    }

    static boolean skip(ServerLevel level) {
        var game = GAMES.get(level);
        if (game == null || game.resolved || game.remaining <= 0) return false;
        game.remaining = 1;
        return true;
    }

    static boolean observer(ServerPlayer player) {
        var game = GAMES.get(player.serverLevel());
        if (game == null || game.phase != Phase.SILENCE && game.phase != Phase.BUFFER) return false;
        game.observers.add(player.getUUID());
        game.votes.remove(player.getUUID());
        publish();
        game.each(game::sendState);
        return true;
    }

    static boolean force(ServerLevel level, int reveal, int keep) {
        if (!active(level)) return false;
        var game = GAMES.computeIfAbsent(level, SeventhSealManager::new);
        if (game.locked() || game.resolved) return false;
        ApocalypseChronicleSavedData.get(level).changeAct(level, ApocalypseChronicleSavedData.Act.ACT_3_SEVENTH_SEAL);
        for (int i = 0; i < reveal + keep; i++)
            game.simVotes.put(UUID.randomUUID(), i < reveal ? Choice.REVEAL : Choice.KEEP_SEAL);
        game.open();
        return true;
    }

    private void open() {
        ApocalypseChronicleSavedData.get(level).resumeSeventhSeal(level);
        var roles = SREGameWorldComponent.KEY.get(level).getRoles();
        each(p -> {
            if (!observers.contains(p.getUUID()) && roles.containsKey(p.getUUID()) && (!GameUtils.isPlayerEliminated(p) || PelicanManager.isStashed(p))) {
                votes.put(p.getUUID(), Choice.UNDECIDED);
                p.stopUsingItem();
                p.setDeltaMovement(Vec3.ZERO);
            }
        });
        if (total() == 0 && observers.isEmpty()) {
            era = Era.ASHES;
            resolved = true;
            enter(Phase.CLEAR, 0);
            log("none");
            return;
        }
        var time = SREGameTimeComponent.KEY.get(level);
        var game = SREGameWorldComponent.KEY.get(level);
        priorSkills = game.isSkillAvailable;
        if (priorSkills) game.disableSkillsAndSync();
        priorFreeze = time.levelGameTimeFrozen;
        time.setLevelGameTimeFrozen(true);
        enter(Phase.SILENCE, 300);
        log("silence", total(), threshold());
    }

    private int total() {
        return votes.size() + simVotes.size();
    }

    private int threshold() {
        return Math.floorDiv(total(), 2) + 1;
    }

    private void vote(ServerPlayer player, boolean reveal) {
        if (phase != Phase.SILENCE || remaining <= 0) return;
        var old = votes.get(player.getUUID());
        if (old == null || old != Choice.UNDECIDED && !config().seventhSealAllowChangeVote) return;
        votes.put(player.getUUID(), reveal ? Choice.REVEAL : Choice.KEEP_SEAL);
        sendState(player);
    }

    private void reveal() {
        var stones = new ArrayList<Boolean>();
        var pool = new HashMap<>(votes);
        pool.putAll(simVotes);
        pool.forEach((id, choice) -> {
            stones.add(choice == Choice.REVEAL);
            if (choice == Choice.REVEAL) sacrifices.add(id);
        });
        Collections.shuffle(stones);
        Collections.shuffle(sacrifices);
        int r = sacrifices.size(), n = total();
        era = 2 * r > n ? Era.DAWN : Era.ASHES;
        var bolts = new ArrayList<Vec3>();
        if (era == Era.ASHES) {
            for (var id : sacrifices) {
                var p = findPlayer(level, id);
                if (p != null) bolts.add(p.position());
                else if (simVotes.containsKey(id) && !level.players().isEmpty()) {
                    var anchor = level.players().getFirst();
                    double a = Math.toRadians(anchor.getYRot() + level.random.nextDouble() * 100 - 50);
                    double distance = 4 + level.random.nextDouble() * 5;
                    bolts.add(anchor.position().add(-Math.sin(a) * distance, 0, Math.cos(a) * distance));
                }
            }
        }
        var packet = new SeventhSealRevealS2CPacket(stones, r, n, threshold(), era, bolts);
        enter(Phase.REVEAL, 60);
        each(p -> send(p, packet));
        log("reveal", r, n);
    }

    private void tick() {
        if (!active(level)) {
            if (pausedWorlds.contains(level)) publish();
            return;
        }
        if (resolved) {
            if (phase == Phase.CLEAR && (total() > 0 || !observers.isEmpty())) {
                enter(Phase.BATTLE, 0);
                log("battle");
            }
            return;
        }
        if (phase == Phase.CLEAR && SREGameTimeComponent.KEY.get(level).isTimeFrozen()) return;
        elapsed++;
        if (phase == Phase.SILENCE && elapsed == 12) MomentManager.silence(level, true);
        if (phase == Phase.ASHES) {
            while (struck < sacrifices.size() && (remaining == 1 || elapsed * 50 >= 600 + struck * 120)) {
                sacrifice(sacrifices.get(struck++));
            }
            if (elapsed == Math.max(44, 12 + ((sacrifices.size()-1)*12+4)/5) && !names.isEmpty())
                announce("list", String.join(", ", names));
        }
        if (--remaining > 0) return;
        switch (phase) {
            case CLEAR, BUFFER -> open();
            case SILENCE -> reveal();
            case REVEAL -> {
                if (era == Era.DAWN) enter(Phase.DAWN, 190);
                else {
                    announce(sacrifices.isEmpty() ? "none" : "closed", sacrifices.size(), total());
                    enter(Phase.ASHES, sacrifices.isEmpty() ? 12 : Math.max(70, 14 + sacrifices.size() * 12 / 5));
                }
            }
            case DAWN -> {
                resolved = true;
                log("dawn");
                RoleUtils.customWinnerWin(level, DAWN_ID, 0xFFF3C6);
                publish();
            }
            case ASHES -> {
                resolved = true;
                thaw();
                enter(Phase.CLEAR, 0);
                // 下一次正常胜负检查先行，只有仍在场的对局才进入血战。
            }
            default -> {}
        }
    }

    private void sacrifice(UUID id) {
        if (simVotes.containsKey(id)) return;
        var p = findPlayer(level, id);
        if (p == null) return;
        try {
            RouletteDevilSessions.cancel(id, level.getServer());
            if (PelicanManager.isStashed(p)) PelicanManager.releasePlayer(p);
            if (!GameUtils.isPlayerEliminated(p)) {
                // 共用终死账本，覆盖回光返照、除颤器、时间回溯和各职业复活。
                ash.add(id);
                org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems.sealFinalDeath(p);
                GameUtils.forceKillPlayer(p, true, null, BETRAYED);
                names.add(p.getScoreboardName());
                log("sacrifice", p.getScoreboardName());
            }
        } catch (RuntimeException | LinkageError error) {
            Noellesroles.LOGGER.error("Seventh seal execution failed for {}", id, error);
        }
    }

    private void thaw() {
        SREGameTimeComponent.KEY.get(level).setLevelGameTimeFrozen(priorFreeze);
        if (active(level)) {
            if (priorSkills) SREGameWorldComponent.KEY.get(level).enableSkillsAndSync();
            MomentManager.silence(level, false);
        }
    }

    private void enter(Phase next, int duration) {
        phase = next;
        publish();
        remaining = duration;
        elapsed = 0;
        each(this::sendState);
    }

    private void sendState(ServerPlayer p) {
        var own = phase == Phase.SILENCE ? votes.getOrDefault(p.getUUID(), Choice.OBSERVER) : Choice.OBSERVER;
        send(p, new SeventhSealStateS2CPacket(phase, remaining, total(), threshold(), own));
    }

    private static void send(ServerPlayer p, CustomPacketPayload packet) {
        if (ServerPlayNetworking.canSend(p, packet.type())) ServerPlayNetworking.send(p, packet);
    }

    private void each(Consumer<ServerPlayer> action) {
        for (var p : List.copyOf(level.players())) {
            try {
                action.accept(p);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Seventh seal update failed for {}", p.getUUID(), error);
            }
        }
    }

    private void announce(String key, Object... args) {
        level.getServer().getPlayerList().broadcastSystemMessage(message("seventh." + key, args), false);
    }

    private static void log(String key, Object... args) {
        ReplayEventLog.record("message.noellesroles.apocalypse.seventh." + key, args);
    }

    static boolean end(ServerLevel level, boolean settled) {
        var game = GAMES.get(level);
        if (game == null) return false;
        var data = ApocalypseChronicleSavedData.get(level);
        clear(level);
        if (!game.resolved || !settled) {
            data.interruptSeventhSeal(level);
            return false;
        }
        boolean dawn = game.era == Era.DAWN;
        if (config().seventhSealTitlesEnabled) {
            rewardCarriers(data, game.era);
            for (var id : game.votes.keySet()) {
                if (dawn || game.votes.get(id) != Choice.REVEAL)
                    data.reward(id, (dawn ? SpecialTitles.DAWN : SpecialTitles.SURVIVOR).id());
            }
        }
        var key = dawn ? "cycle_dawn" : "cycle_ashes";
        game.announce(key, data.cycleNumber());
        log(key, data.cycleNumber());
        data.finishCycle(level, game.era, true);
        deliverAndSave(level, data);
        return true;
    }

    static void finishJudgeVictory(ServerLevel level, ApocalypseChronicleSavedData data, UUID winner) {
        if (config().seventhSealTitlesEnabled) {
            rewardCarriers(data, Era.ASHES);
            data.reward(winner, SpecialTitles.ASHES.id());
        }
        level.getServer().getPlayerList().broadcastSystemMessage(
                message("seventh.judge_ashes_cycle", data.cycleNumber()).withColor(0xFF7048), false);
        log("judge_ashes_cycle", data.cycleNumber());
        data.finishCycle(level, Era.ASHES, true);
        deliverAndSave(level, data);
    }

    private static void rewardCarriers(ApocalypseChronicleSavedData data, Era era) {
        for (var seal : Knight.values()) {
            var record = data.inscription(seal);
            if (record != null && !record.carrierUuid().equals(new UUID(0, 0)))
                data.reward(record.carrierUuid(), (era == Era.DAWN ? SpecialTitles.DAWN : SpecialTitles.ASHES).id());
        }
    }

    private static void deliverAndSave(ServerLevel level, ApocalypseChronicleSavedData data) {
        for (var p : level.getServer().getPlayerList().getPlayers()) {
            try {
                data.deliver(p);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Seventh seal award deferred for {}", p.getUUID(), error);
            }
        }
        level.getServer().overworld().getDataStorage().save();
    }

    static boolean clear(ServerLevel level) {
        var game = GAMES.remove(level);
        if (game == null) return false;
        publish();
        if (game.locked()) game.thaw();
        game.enter(Phase.CLEAR, 0);
        return true;
    }
}
