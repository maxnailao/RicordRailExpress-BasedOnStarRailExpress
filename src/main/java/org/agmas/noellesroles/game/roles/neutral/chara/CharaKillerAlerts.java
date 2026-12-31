package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 每局独立。死亡、换职和断线只清除观察状态，保留冷却和本局次数。 */
final class CharaKillerAlerts {
    private record Watch(UUID charaId, Vec3 origin, double requiredDistanceSq, long expireAt) {
        boolean escaped(Vec3 killer, Vec3 chara) {
            // 以预警时的 Chara 位置复核杀手自己的位移，避免 Chara 后退触发撤离。
            return killer.distanceToSqr(origin) >= requiredDistanceSq && killer.distanceToSqr(chara) >= requiredDistanceSq;
        }
    }

    private static final class State {
        boolean instinct;
        int scans;
        long nearReady, instinctReady, hitReady, parryReady, dangerReady;
        UUID nearTarget;
        long nearSince;
        final List<Watch> watches = new ArrayList<>();

        void clearTracking() {
            nearTarget = null;
            watches.clear();
        }

        boolean nearby(UUID target, long now) {
            if (!Objects.equals(nearTarget, target)) {
                nearTarget = target;
                nearSince = now;
            }
            return target != null && now - nearSince >= 30 && now >= nearReady;
        }
    }

    private final Map<UUID, State> killers = new HashMap<>();
    private final Map<UUID, Long> commentReady = new HashMap<>();
    private boolean exposed;

    private State state(ServerPlayer player) {
        return killers.computeIfAbsent(player.getUUID(), ignored -> new State());
    }

    private static boolean eligible(ServerLevel level, ServerPlayer player) {
        if (player == null || player.hasDisconnected() || player.serverLevel() != level
                || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        var game = SREGameWorldComponent.KEY.get(level);
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.isKillerTeam(player) && !(game.getRole(player) instanceof CharaRole)
                && !CharaMeta.isPacified(level, player);
    }

    static void setInstinct(ServerPlayer player, boolean enabled) {
        var level = player.serverLevel();
        if (enabled && eligible(level, player)) CharaMeta.round(level).alerts.state(player).instinct = true;
        else {
            var round = CharaMeta.ROUNDS.get(level);
            if (round != null) {
                var state = round.alerts.killers.get(player.getUUID());
                if (state != null) state.instinct = false;
            }
        }
    }

    void forget(UUID id, boolean keepInstinct) {
        var state = killers.get(id);
        if (state != null) {
            if (!keepInstinct) state.instinct = false;
            state.clearTracking();
        }
        for (var other : killers.values()) {
            if (id.equals(other.nearTarget)) other.nearTarget = null;
            other.watches.removeIf(watch -> id.equals(watch.charaId()));
        }
    }

    void clearTracking() {
        killers.values().forEach(State::clearTracking);
    }

    static void onContact(ServerPlayer player, ServerPlayer attacker, CharaRoleData data, boolean parried) {
        var level = player.serverLevel();
        if (data.level < 2 || data.level >= 19 || !eligible(level, attacker)) return;
        var round = CharaMeta.round(level);
        if (round.running || CharaMeta.killerAlertsPaused(level)) return;
        var alerts = round.alerts;
        var state = alerts.state(attacker);
        long now = level.getGameTime();
        if (parried) {
            if (now >= state.parryReady) {
                state.parryReady = now + 360;
                CharaPackets.say(attacker, "killer_parried");
            }
        } else {
            attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false, true));
            if (now >= state.hitReady) {
                state.hitReady = now + 360;
                attacker.playNotifySound(CharaSounds.HEART_CRACK, SoundSource.PLAYERS, .55F, .85F);
                CharaPackets.say(attacker, "killer_hit_survived");
            }
        }
        if (alerts.exposed) return;
        alerts.exposed = true;
        each(level, ally -> {
            if (ally == attacker || !eligible(level, ally)) return;
            CharaMeta.heartbeat(ally, .24F, .62F);
            CharaPackets.say(ally, "killer_ally_warn");
        });
    }

    private static boolean facing(ServerPlayer viewer, ServerPlayer target, double threshold) {
        return viewer.getLookAngle().normalize().dot(target.getEyePosition().subtract(viewer.getEyePosition()).normalize()) >= threshold;
    }

    private static boolean threatening(ServerPlayer chara, CharaRoleData data, long now) {
        return data.guardUntil > now
                || chara.isUsingItem() && chara.getUseItem().is(CharaItems.KNIFE) && CharaItems.awakened(chara.getUseItem())
                || chara.getMainHandItem().is(CharaItems.CUT) && data.genocideActMode == CharaPackets.GenocideChoice.ERASE;
    }

    void tick(ServerLevel level, long now) {
        var charas = new LinkedHashMap<ServerPlayer, CharaRoleData>();
        each(level, player -> {
            var d = data(player);
            if (d != null && d.level >= 7 && d.level < 19 && !player.hasDisconnected()
                    && GameUtils.isPlayerAliveAndSurvival(player)) charas.put(player, d);
        });
        if (charas.isEmpty()) {
            clearTracking();
            return;
        }
        each(level, killer -> {
            if (!eligible(level, killer)) {
                var previous = killers.get(killer.getUUID());
                if (previous != null) {
                    previous.instinct = false;
                    previous.clearTracking();
                }
                return;
            }
            var state = state(killer);
            checkFlee(killer, state, charas, now);
            scan(killer, state, charas, now);
        });
    }

    private static void scan(ServerPlayer killer, State state, Map<ServerPlayer, CharaRoleData> charas, long now) {
        boolean scanning = state.instinct && state.scans < 2 && now >= state.instinctReady;
        ServerPlayer danger = null, swept = null, nearest = null;
        double bestDistSq = Double.POSITIVE_INFINITY;
        for (var entry : charas.entrySet()) {
            var chara = entry.getKey();
            var d = entry.getValue();
            double distSq = killer.distanceToSqr(chara);
            if (distSq > 256) continue;
            double height = Math.abs(killer.getY() - chara.getY());
            if (now >= state.dangerReady && danger == null && d.level >= 13 && distSq <= 100 && threatening(chara, d, now)
                    && facing(chara, killer, .72) && chara.hasLineOfSight(killer)) danger = chara;
            if (scanning && swept == null && height <= 4.5 && facing(killer, chara, .88)) swept = chara;
            if (height <= 4 && distSq <= (d.level >= 13 ? 256 : 144)) {
                // 同一目标仍在范围内时，另一名 Chara 经过不会重置计时。
                boolean tracked = chara.getUUID().equals(state.nearTarget);
                if (tracked || distSq < bestDistSq) {
                    nearest = chara;
                    bestDistSq = tracked ? -1 : distSq;
                }
            }
        }
        boolean near = state.nearby(nearest == null ? null : nearest.getUUID(), now);
        if (danger != null) {
            state.dangerReady = now + 900;
            state.nearReady = Math.max(state.nearReady, now + 400);
            alert(killer, state, danger, now, "killer_danger_close", .34F, .66F);
        } else if (swept != null) {
            state.scans++;
            state.instinctReady = now + 1300;
            alert(killer, state, swept, now, "killer_instinct_chill", .22F, .65F);
        } else if (near) {
            state.nearReady = now + 1200;
            alert(killer, state, nearest, now, "killer_sense_near", .26F, .74F);
        }
    }

    private static void alert(ServerPlayer killer, State state, ServerPlayer chara, long now, String key, float volume, float pitch) {
        CharaMeta.heartbeat(killer, volume, pitch);
        CharaPackets.say(killer, key);
        double required = Math.sqrt(killer.distanceToSqr(chara)) + 5;
        state.watches.add(new Watch(chara.getUUID(), chara.position(), required * required, now + 80));
    }

    private void checkFlee(ServerPlayer killer, State state, Map<ServerPlayer, CharaRoleData> charas, long now) {
        for (int i = state.watches.size() - 1; i >= 0; i--) {
            var watch = state.watches.get(i);
            if (now > watch.expireAt() || !(killer.serverLevel().getPlayerByUUID(watch.charaId()) instanceof ServerPlayer chara)
                    || !charas.containsKey(chara)) {
                state.watches.remove(i);
                continue;
            }
            if (!watch.escaped(killer.position(), chara.position())) continue;
            // 同一次撤离命中多个观察窗也只判定一次概率。
            state.watches.removeIf(other -> other.charaId().equals(watch.charaId()));
            if (now >= commentReady.getOrDefault(watch.charaId(), 0L) && facing(chara, killer, .50)
                    && chara.hasLineOfSight(killer) && chara.getRandom().nextFloat() < .75F) {
                CharaPackets.say(chara, "chara_killer_fled");
                commentReady.put(watch.charaId(), now + 1200);
            }
            return;
        }
    }
}
