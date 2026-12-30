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
    private final List<ServerPlayer> publicMarks = new ArrayList<>();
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
            eachPlayer(level, DualityCombat.packet(tag)::send);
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
            eachPlayer(level, DualityCombat.packet(tag)::send);
        }
        radius = 7;
        zones.clear();
        players = List.of();
        publicMarks.clear();
        if (number > 0) start(level, 0, 0);
        var r = currentRound(level);
        if (r != null) for (var progress : r.progress.values()) {
            progress.dual.silence = progress.dual.gold = progress.dual.sight = 0;
            progress.dual.strikes.clear();
            progress.dual.trialMark = progress.dual.contemptExpose = 0;
            progress.dual.trialJudge = null;
            progress.dual.contemptTriggered = false;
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
    void setBalance(float value) { omenBalance = Math.clamp(value, -100f, 100f); }
    boolean active() { return number != 0; }
    boolean blood() { return omenBalance < -25; }
    boolean judgeDominant() { return blood() || (!players.isEmpty() && players.size() <= 4); }
    private float strength() { return blood() ? 1.3f : omenBalance > 25 ? .5f : 1; }

    static boolean debugBalance(ServerLevel level, int balance) {
        if (!running(level)) return false;
        var omen = round(level).omen;
        if (omen.number == 0) omen.start(level, 1, balance);
        else omen.setBalance(balance);
        return true;
    }

    static boolean debugTrigger(ServerLevel level, ServerPlayer actor, String kind) {
        if (!running(level)) return false;
        var r = round(level);
        var omen = r.omen;
        switch (kind) {
            case "tide" -> {
                if (omen.number != 2) omen.start(level, 2, omen.omenBalance);
                omen.tide = 20;
                return true;
            }
            case "eclipse" -> {
                if (omen.number != 4) omen.start(level, 4, omen.omenBalance);
                omen.eclipse = 102;
                return true;
            }
            case "ash" -> {
                if (omen.number != 1) omen.start(level, 1, omen.omenBalance);
                if (actor != null) {
                    omen.anchors.put(actor.getUUID(), actor.position());
                    omen.stationary.put(actor.getUUID(), 100);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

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
        boolean combatPaused = silencePaused || ApocalypseManager.combatPaused(level);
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
                    eachPlayer(live, player -> {
                        if (!inside(player) && r.progress(player).dual.kills > 0) exposed.add(player.getUUID());
                    });
                    ReplayEventLog.record("replay.event.apocalypse.tide");
                }
            }
            if (number == 4) {
                if (SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive()) eclipse = 0;
                else if (elapsed % 300 == 290) eclipse = 102;
                else if (eclipse > 0) eclipse--;
            }
        }
        var warrants = new HashSet<UUID>();
        if (r.revealed.contains(Knight.JUDGEMENT)) eachPlayer(level, judge -> {
            if (!alive(judge) || RoleUtils.getPlayerRole(judge) != Knight.JUDGEMENT.role()) return;
            var state = r.progress(judge).dual;
            DualityCombat.refreshWarrant(level, judge, state, r);
            if (state.warrantTarget != null) warrants.add(state.warrantTarget);
        });
        var firstJudge = firstLivingBloodJudge(level);
        var firstState = firstJudge == null ? null : r.progress(firstJudge).dual;
        boolean judgePresent = firstJudge != null;
        int judgeRemaining = judgePresent ? BloodJudgeRole.countRemainingTargets(level, firstJudge) : 0;
        int judgeKills = judgePresent ? r.progress(firstJudge).dual.judgeKills : 0;
        boolean judgeSuppressed = judgePresent && ApocalypseChronicleSavedData.get(level).seventhSealReady()
                && !SeventhSealManager.isActiveOrResolved(level);
        var hidden = live.stream().filter(checkedPlayer(this::inside)).mapToInt(Entity::getId).toArray();
        publicMarks.clear();
        for (var p : level.players()) {
            try {
                var role = RoleUtils.getPlayerRole(p);
                boolean safe = inside(p);
                var s = r.progress(p).dual;
                if (!combatPaused) DualityCombat.tick(p, s, r);
                if (!paused) {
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
                if (!safe && (s.gold > 0 || exposed.contains(p.getUUID())) && alive(p)) publicMarks.add(p);
                var tag = new CompoundTag();
                tag.putString("event", "state");
                boolean ownJudge = p.isAlive() && alive(p) && role == Knight.JUDGEMENT.role();
                tag.putBoolean("judgePresent", judgePresent);
                tag.putInt("judgeRemaining", ownJudge && p != firstJudge
                        ? BloodJudgeRole.countRemainingTargets(level, p) : judgeRemaining);
                tag.putInt("judgeKills", ownJudge ? s.judgeKills : judgeKills);
                tag.putBoolean("judgeSuppressed", judgeSuppressed);
                var judgeState = ownJudge ? s : firstState;
                tag.putInt("judgeTimeLeft", judgeState == null ? 0 : seconds(judgeState.judgeTimeRemaining));
                tag.putInt("judgeTimeTotal", judgeState == null ? 0 : seconds(judgeState.judgeTimeTotal));
                tag.putBoolean("judgeDisarmed", judgeState != null && judgeState.judgeBufferDisarmed);
                tag.putBoolean("isWarrant", warrants.contains(p.getUUID()));
                tag.putInt("trialMark", seconds(s.trialMark));
                if (ownJudge) {
                    var target = s.warrantTarget == null ? null : findPlayer(level, s.warrantTarget);
                    tag.putString("warrantName", target == null ? "" : target.getScoreboardName());
                }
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
                if (ownJudge) tag.putInt("gun", seconds(s.gunCd));
                if (!tag.equals(sent.get(p.getUUID()))) {
                    DualityCombat.packet(tag).send(p);
                    sent.put(p.getUUID(), tag);
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Omen tick failed for {}", p.getUUID(), error);
            }
        }
    }

    private static boolean hiddenFromEsp(ServerPlayer target) {
        var role = RoleUtils.getPlayerRole(target);
        if (role == org.agmas.noellesroles.role.ModRoles.ZHUIMU
                || role == org.agmas.noellesroles.role.ModRoles.PIGE) return true;
        if (role == org.agmas.noellesroles.role.ModRoles.MUNAIYI_DESERT) {
            var mummy = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
                    .maybeGet(target).orElse(null);
            if (mummy != null && !mummy.isRevealed()) return true;
        }
        var hide = org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.KEY
                .maybeGet(target).orElse(null);
        if (hide != null && hide.isHiding()) return true;
        var tegong = org.agmas.noellesroles.component.ModComponents.TEGONG.maybeGet(target).orElse(null);
        return tegong != null && tegong.skillActive;
    }

    void highlights(ServerPlayer viewer, Knight own, Round r, BiConsumer<Entity, Integer> mark) {
        boolean judge = own == Knight.JUDGEMENT;
        UUID warrant = judge ? r.progress(viewer).dual.warrantTarget : null;
        for (var target : judge ? players : publicMarks) {
            try {
                if (viewer == target || judge && (inside(target) || hiddenFromEsp(target))) continue;
                var state = r.progress(target).dual;
                if (judge && target.getUUID().equals(warrant)) {
                    mark.accept(target, r.ticks / 4 % 2 == 0 ? 0xFFFFD866 : 0xFFFF243C);
                } else if (judge && (state.contemptExpose > 0 || DualityCombat.guilty(target, r))) {
                    mark.accept(target, r.ticks / 6 % 2 == 0 ? 0xFF2E7BFF : 0xFFFF243C);
                } else if (judge) {
                    if (r.ticks % 80 < 30) mark.accept(target, 0xFFA82838);
                } else if (state.gold > 0) {
                    mark.accept(target, 0xFFF4C860);
                } else if (exposed.contains(target.getUUID())) {
                    mark.accept(target, 0xFF7E1022);
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot highlight duality target {}", target.getUUID(), error);
            }
        }
    }
}
