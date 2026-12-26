package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptionTracker;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;
import java.util.function.BiConsumer;

import static org.agmas.noellesroles.game.apocalypse.ApocalypseManager.*;

public final class TrumpetOmenManager {
    private record Sanctuary(Vec3 center, long end) {}
    private final List<Sanctuary> zones = new ArrayList<>();
    private final Map<UUID, Vec3> anchors = new HashMap<>();
    private final Map<UUID, Integer> stationary = new HashMap<>();
    private final Map<UUID, CompoundTag> sent = new HashMap<>();
    private List<ServerPlayer> players = List.of();
    private final Set<UUID> exposed = new HashSet<>();
    private int number, elapsed, tide, tideInterval, reveal, eclipse;
    private int segment;
    private long zoneTime;
    private float omenBalance;
    private double radius = 7;
    private boolean silencePaused;
    int deaths;

    public static void pauseForSeventhSeal(ServerLevel level, boolean paused) {
        round(level).omen.silencePaused = paused;
    }

    static int debug(ServerLevel level, int number, int balance) {
        if (!running(level)) return 0;
        var omen = round(level).omen;
        if (number == 0) {
            omen.start(level, 0, 0);
            var tag = new CompoundTag();
            tag.putString("event", round(level).revealed.isEmpty() ? "stop" : "off");
            for (var player : level.players()) DualityCombat.packet(tag).send(player);
        }
        else omen.start(level, number, balance);
        return 1;
    }

    void start(ServerLevel level, int next, float balance) {
        segment++;
        number = next;
        omenBalance = balance;
        elapsed = reveal = eclipse = 0;
        tide = tideInterval = blood() ? 180 : 240;
        stationary.clear();
        anchors.clear();
        exposed.clear();
        sent.clear();
        ReplayEventLog.record("replay.event.apocalypse.trumpet", number, (int) balance);
    }

    void forget(ServerPlayer p) {
        sent.remove(p.getUUID());
        anchors.remove(p.getUUID());
        stationary.remove(p.getUUID());
    }

    void stop(ServerLevel level) {
        if (number != 0 || !sent.isEmpty()) {
            var tag = new CompoundTag();
            tag.putString("event", "stop");
            for (var p : level.players()) DualityCombat.packet(tag).send(p);
        }
        radius = 7;
        zones.clear();
        players = List.of();
        if (number > 0) start(level, 0, 0);
        var r = currentRound(level);
        if (r != null) for (var progress : r.progress.values()) {
            progress.dual.silence = progress.dual.gold = progress.dual.sight = 0;
            progress.dual.strike = null;
        }
        sent.clear();
    }

    void sanctuary(ServerPlayer p, int duration) {
        zones.add(new Sanctuary(p.position(), zoneTime + duration));
        DualityCombat.fx(p, "sanctuary", p.position(), duration, p.getId(), (float)radius);
        DualityCombat.log(p, "sanctuary");
    }

    boolean inside(Entity p) {
        for (var zone : zones) if (zone.center.distanceToSqr(p.position()) <= radius * radius) return true;
        return false;
    }

    void push(float amount) { omenBalance = Math.clamp(omenBalance + amount, -100f, 100f); }
    boolean active() { return number != 0; }
    boolean blood() { return omenBalance < -25; }
    private float strength() { return blood() ? 1.3f : omenBalance > 25 ? .5f : 1; }

    public static float bitterness(Player player) {
        if (!(player instanceof ServerPlayer p)) return 0;
        var r = currentRound(p.serverLevel());
        return r != null && r.omen.number == 3 && !r.omen.inside(p) ? r.omen.strength() : 0;
    }

    public static float benefit(Player player) { return 1 - .5f * bitterness(player); }

    public static int price(int base, float penalty) {
        return base <= 0 ? base : Math.round(base * (1 + .15f * penalty));
    }

    public static void consumed(Player player) {
        if (player instanceof ServerPlayer p && bitterness(p) > 0)
            DualityCombat.fx(p, "smoke", p.getEyePosition(), 6, p.getId());
    }

    void tick(ServerLevel level, Round r, List<ServerPlayer> live, boolean paused) {
        boolean dual = r.revealed.contains(Knight.SOUL) || r.revealed.contains(Knight.JUDGEMENT);
        if (!dual && number == 0 && zones.isEmpty()) {
            if (!sent.isEmpty() || !players.isEmpty()) stop(level);
            return;
        }
        players = live;
        paused |= silencePaused;
        if (!paused) {
            zoneTime++;
            if (number > 0 && ++elapsed >= ticks(config().trumpetSeconds)) start(level, number % 4 + 1, omenBalance);
            if (elapsed % 20 == 0 && number > 0) push(-Math.copySign(Math.min(.5f, Math.abs(omenBalance)), omenBalance));
            for (var zone : zones) if ((zone.end - zoneTime) % 20 == 0) push(3);
            zones.removeIf(z -> z.end <= zoneTime);
            radius += Math.clamp((omenBalance > 25 ? 8.5 : 7) - radius, -.125, .125);
            if (number == 2) {
                if (reveal > 0 && --reveal == 0) exposed.clear();
                int interval = blood() ? 180 : 240;
                // 已发出的潮声预警始终保留整秒，未预警时从上一次潮汐计时。
                if (interval != tideInterval && tide > 20) {
                    tide = Math.max(21, tide + interval - tideInterval);
                    tideInterval = interval;
                }
                if (--tide <= 0) {
                    tide = tideInterval = blood() ? 180 : 240;
                    reveal = Math.round(36 * strength());
                    for (var p : live) if (!inside(p) && r.progress(p).dual.kills > 0) exposed.add(p.getUUID());
                    ReplayEventLog.record("replay.event.apocalypse.tide");
                }
            }
            if (number == 4) {
                if (SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive()) eclipse = 0;
                else if (elapsed % 300 == 290) eclipse = 102;
                else if (eclipse > 0) eclipse--;
            }
        }
        var hidden = live.stream().filter(this::inside).mapToInt(Entity::getId).toArray();
        for (var p : level.players()) {
            try {
                var role = RoleUtils.getPlayerRole(p);
                boolean safe = inside(p);
                var s = r.progress(p).dual;
                if (!paused) {
                    DualityCombat.tick(p, s, r);
                    if (safe && alive(p) && role != null && role.isInnocent() && r.ticks % 20 == 0)
                        SREPlayerMoodComponent.KEY.get(p).addMood(.01f);
                    if (number == 1 && !safe && alive(p) && !ApocalypseKnightRole.isKnight(role)) {
                        var anchor = anchors.computeIfAbsent(p.getUUID(), id -> p.position());
                        if (anchor.distanceToSqr(p.position()) > .0025) {
                            anchors.put(p.getUUID(), p.position());
                            stationary.remove(p.getUUID());
                        }
                        int still = stationary.merge(p.getUUID(), 1, Integer::sum);
                        if (still >= 100 && still % 20 == 0) SREPlayerMoodComponent.KEY.get(p).addMood(-.015f * strength());
                    } else stationary.remove(p.getUUID());
                }
                var tag = new CompoundTag();
                tag.putString("event", "state");
                tag.putInt("number", number);
                tag.putInt("segment", segment);
                tag.putInt("total", ticks(config().trumpetSeconds));
                tag.putInt("left", (ticks(config().trumpetSeconds) - elapsed + 19) / 20);
                tag.putFloat("balance", omenBalance);
                tag.putBoolean("safe", safe);
                tag.putIntArray("hidden", hidden);
                tag.putBoolean("paused", paused);
                tag.putInt("still", Math.min(10, stationary.getOrDefault(p.getUUID(), 0) / 10));
                tag.putBoolean("tide", number == 2 && tide <= 20);
                tag.putBoolean("guilt", !safe && exposed.contains(p.getUUID()));
                boolean immune = safe || p.hasEffect(MobEffects.NIGHT_VISION) || SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive();
                tag.putInt("eclipse", immune ? 0 : eclipse > 92 ? 3 : eclipse > 12 ? 2 : eclipse > 0 ? 1 : 0);
                tag.putInt("silence", seconds(s.silence));
                if (alive(p) && role == Knight.SOUL.role()) {
                    tag.putInt("charges", config().reviveLimit - s.reviveCount);
                    tag.putInt("revive", seconds(s.reviveCd));
                    tag.putInt("zone", seconds(s.sanctuaryCd));
                    tag.putBoolean("aim", s.corpse != null || DualityCombat.aimedBody(p) != null);
                }
                if (alive(p) && role == Knight.JUDGEMENT.role()) tag.putInt("gun", seconds(s.gunCd));
                if (!tag.equals(sent.get(p.getUUID()))) {
                    DualityCombat.packet(tag).send(p);
                    sent.put(p.getUUID(), tag);
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Omen tick failed for {}", p.getUUID(), error);
            }
        }
    }

    void highlights(ServerPlayer viewer, Knight own, Round r, BiConsumer<Entity, Integer> mark) {
        boolean sight = own == Knight.JUDGEMENT && r.progress(viewer).dual.sight > 0;
        for (var p : players) {
            if (viewer == p || inside(p)) continue;
            var state = r.progress(p).dual;
            if (state.gold > 0) mark.accept(p, 0xFFF4C860);
            else if (sight && DualityCombat.guilty(p, r)) {
                boolean blue = state.kills == 0 || CorruptionTracker.hasRealGun(p) && r.ticks / 10 % 2 == 1;
                mark.accept(p, blue ? 0xFF2E7BFF : 0xFFC81E32);
            } else if (exposed.contains(p.getUUID())) mark.accept(p, 0xFF7E1022);
        }
    }
}
