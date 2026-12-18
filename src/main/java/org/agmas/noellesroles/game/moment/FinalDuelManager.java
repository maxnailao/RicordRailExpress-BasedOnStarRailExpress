package org.agmas.noellesroles.game.moment;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameInitialized;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.packet.FinalDuelBannerS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** 最终决斗按世界记录本局抽签，曲目记忆跨局保留。 */
public final class FinalDuelManager {
    public static final List<MomentType> TRACKS = List.of(MomentType.FINAL_DUEL_YUAI_SIFENG, MomentType.FINAL_DUEL_YUAI_DJ);
    private static final Map<ServerLevel, Round> ROUNDS = new IdentityHashMap<>();
    private static MomentType lastPlayedTrack;

    private static final class Round {
        boolean startedWithMoreThanTwo;
        long checkAt = -1;
        boolean checked;
        boolean triggered;
    }

    private FinalDuelManager() {
    }

    public static void register() {
        // MomentManager 在相同生命周期事件中先清栈停播，避免局末短暂恢复旧音乐。
        OnGameInitialized.EVENT.register(ROUNDS::remove);
        OnGameEnd.EVENT.register((level, game) -> ROUNDS.remove(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> ROUNDS.remove(level));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ROUNDS.clear());
        OnGameTrueStarted.EVENT.register(level -> {
            var game = SREGameWorldComponent.KEY.get(level);
            if (isMurderRound(game)) {
                var round = ROUNDS.computeIfAbsent(level, key -> new Round());
                round.startedWithMoreThanTwo = survivors(level, game).size() > 2;
            }
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((player, killer, reason) -> {
            if (player.level() instanceof ServerLevel level) {
                Round round = ROUNDS.get(level);
                if (round != null && round.startedWithMoreThanTwo && !round.checked) {
                    round.checkAt = level.getGameTime() + 2;
                }
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(FinalDuelManager::check);
    }

    private static boolean isMurderRound(SREGameWorldComponent game) {
        return game.getGameStatus() == GameStatus.ACTIVE && game.getGameMode() instanceof SREMurderGameMode;
    }

    private static void check(ServerLevel level) {
        Round round = ROUNDS.get(level);
        if (round == null || round.checkAt < 0 || level.getGameTime() < round.checkAt) return;
        round.checkAt = -1;
        var game = SREGameWorldComponent.KEY.get(level);
        if (!isMurderRound(game)) return;
        var alive = survivors(level, game);
        if (alive.size() != 2 || !opponents(alive.getFirst().role(), alive.getLast().role())) return;

        // 先消耗本局机会，未抽中或复活后再减员都不能重抽。
        round.checked = true;
        var config = NoellesRolesConfig.instance();
        if (config.enableFinalDuelEvent && config.finalDuelEventChance > 0
                && level.random.nextInt(100) < config.finalDuelEventChance) {
            trigger(level, null, alive);
        }
    }

    private record Duelist(ServerPlayer player, SRERole role) {
        String bannerName() {
            String displayName = player.getDisplayName().getString();
            // 名片、称号和玩家名拼接后可能超过包长，优先保留完整玩家名。
            return displayName.length() <= FinalDuelBannerS2CPacket.MAX_NAME_LENGTH
                    ? displayName : player.getGameProfile().getName();
        }

        int sidePriority() {
            return role.isKillerTeam() ? 0 : passenger(role) ? 2 : 1;
        }
    }

    // 第三人只用于排除 1v1，横幅直接复用本次判定的两名玩家和职业。
    private static List<Duelist> survivors(ServerLevel level, SREGameWorldComponent game) {
        List<Duelist> alive = new ArrayList<>(3);
        for (ServerPlayer player : level.players()) {
            try {
                SRERole role = game.getRole(player);
                if (role == null || !GameUtils.isPlayerAliveAndSurvival(player)) continue;
                alive.add(new Duelist(player, role));
                if (alive.size() == 3) break;
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot determine duel participation for {}", player.getUUID(), error);
                return List.of();
            }
        }
        return alive;
    }

    private static boolean opponents(SRERole a, SRERole b) {
        if (a.identifier().equals(b.identifier())) return false;
        if (ModRoles.isLooseEndVariant(a) && ModRoles.isLooseEndVariant(b)) return false;
        if (a.isKillerTeam() && b.isKillerTeam()) return false;
        return !passenger(a) || !passenger(b);
    }

    private static boolean passenger(SRERole role) {
        return role.isInnocent() || role.isVigilanteTeam() || role.isNeutralForInnocent();
    }

    /** 手动触发可自由切歌，也会取消尚未执行的自然抽签。 */
    @Nullable
    public static MomentType trigger(ServerLevel level, @Nullable MomentType requested) {
        return trigger(level, requested, null);
    }

    @Nullable
    private static MomentType trigger(ServerLevel level, @Nullable MomentType requested, @Nullable List<Duelist> alive) {
        if (SREGameWorldComponent.KEY.get(level).getGameStatus() != GameStatus.ACTIVE) return null;
        MomentType track = requested;
        if (track == null) {
            track = lastPlayedTrack == null ? TRACKS.get(level.random.nextInt(TRACKS.size()))
                    : (lastPlayedTrack == TRACKS.getFirst() ? TRACKS.getLast() : TRACKS.getFirst());
        }
        if (!track.isFinalDuel() || !MomentManager.trigger(level, track)) return null;
        Round round = ROUNDS.computeIfAbsent(level, key -> new Round());
        round.checkAt = -1;
        round.checked = true;
        round.triggered = true;
        lastPlayedTrack = track;
        announce(level, track, alive == null ? survivors(level, SREGameWorldComponent.KEY.get(level)) : alive);
        return track;
    }

    public static boolean stop(ServerLevel level) {
        MomentType track = current(level);
        if (track == null) return false;
        MomentManager.end(level, track);
        return true;
    }

    public static boolean hasTriggered(ServerLevel level) {
        Round round = ROUNDS.get(level);
        return round != null && round.triggered;
    }

    @Nullable
    public static MomentType current(ServerLevel level) {
        for (MomentType track : TRACKS) {
            if (MomentManager.isActive(level, track)) return track;
        }
        return null;
    }

    @Nullable
    public static MomentType lastPlayedTrack() {
        return lastPlayedTrack;
    }

    public static Component trackName(@Nullable MomentType track) {
        return Component.translatable("event.noellesroles.final_duel." + (track == null ? "none" : track.id()));
    }

    private static FinalDuelBannerS2CPacket buildBannerPacket(MomentType track, List<Duelist> alive) {
        if (alive.size() == 2) {
            Duelist a = alive.getFirst();
            Duelist b = alive.getLast();
            int order = Integer.compare(a.sidePriority(), b.sidePriority());
            if (order == 0) order = a.player().getUUID().compareTo(b.player().getUUID());
            Duelist left = order <= 0 ? a : b;
            Duelist right = order <= 0 ? b : a;
            return new FinalDuelBannerS2CPacket(track.ordinal(), true,
                    left.player().getUUID(), left.bannerName(), right.player().getUUID(), right.bannerName());
        }
        return new FinalDuelBannerS2CPacket(
                track.ordinal(),
                false,
                FinalDuelBannerS2CPacket.EMPTY_UUID,
                "",
                FinalDuelBannerS2CPacket.EMPTY_UUID,
                "");
    }

    private static void announce(ServerLevel level, MomentType track, List<Duelist> alive) {
        FinalDuelBannerS2CPacket bannerPacket = buildBannerPacket(track, alive);
        var title = Component.translatable("event.noellesroles.final_duel.title")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        var subtitle = Component.translatable("event.noellesroles.final_duel.subtitle", trackName(track))
                .withStyle(ChatFormatting.AQUA);
        var message = Component.translatable("event.noellesroles.final_duel.broadcast", title, subtitle)
                .withStyle(ChatFormatting.RED);
        for (ServerPlayer player : level.players()) {
            try {
                if (ServerPlayNetworking.canSend(player, FinalDuelBannerS2CPacket.ID)) {
                    ServerPlayNetworking.send(player, bannerPacket);
                }
                player.sendSystemMessage(message);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot announce final duel to {}", player.getUUID(), error);
            }
        }
    }
}
