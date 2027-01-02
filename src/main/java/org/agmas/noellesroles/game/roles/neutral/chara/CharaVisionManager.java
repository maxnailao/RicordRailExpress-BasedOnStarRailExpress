package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.*;

import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 玩家感知与旁观者形态同步，不持有客户端状态。 */
final class CharaVisionManager {
    private final CharaMeta meta;
    final Map<UUID, Long> noise = new HashMap<>(), parried = new HashMap<>();
    final Map<UUID, Long> bellRevealed = new HashMap<>();
    final Set<UUID> seeing = new HashSet<>();
    private ListTag snapshot = new ListTag();
    final Set<UUID> observers = new HashSet<>();
    CharaVisionManager(CharaMeta meta) { this.meta = meta; }
    static void noisy(ServerPlayer p) {
        var r = CharaMeta.ROUNDS.get(p.level());
        if (r != null) r.vision.noise.put(p.getUUID(), p.level().getGameTime());
    }

    void clearVision(ServerPlayer p) {
        if (seeing.remove(p.getUUID()) && !p.hasDisconnected())
            ServerPlayNetworking.send(p, new CharaPackets.Vision(List.of()));
    }

    private static int noiseDurationTicks(int lv) {
        return lv >= 13 ? 200 : lv >= 7 ? 160 : 120;
    }

    private static int noiseRangeSq(int lv) {
        int range = lv >= 13 ? 64 : lv >= 7 ? 48 : 32;
        return range * range;
    }

    private static int instinctRangeSq(int lv, boolean sneaking) {
        if (lv >= 13) return sneaking ? 676 : 2304;
        if (lv >= 7) return sneaking ? 324 : 900;
        return sneaking ? 144 : 324;
    }

    private static int gunThreatRangeSq(int lv, boolean sneaking) {
        return lv >= 13 ? (sneaking ? 400 : 784) : (sneaking ? 256 : 484);
    }

    private static boolean holdingGun(ServerPlayer target) {
        return CharaItems.gun(target.getMainHandItem()) || CharaItems.gun(target.getOffhandItem());
    }

    static CharaPackets.Entry entry(net.minecraft.world.entity.Entity target, int color,
            boolean instinct, boolean distant, boolean blue, boolean priority) {
        return new CharaPackets.Entry(target.getUUID(), color, instinct, distant,
                target.getX(), target.getY() + 1, target.getZ(), blue, priority);
    }

    private CharaPackets.Entry sense(ServerPlayer viewer, ServerPlayer target, CharaRoleData d,
            long now, double dist, boolean endgameSprint) {
        var id = target.getUUID();
        boolean judge = meta.judges.containsKey(id);
        if (meta.running && viewer != meta.owner) {
            boolean ally = meta.judges.containsKey(viewer.getUUID());
            if (ally && target == meta.owner && meta.pulse < meta.lockUntil)
                return entry(target, 0xFFFF1E34, false, true, false, true);
            if (judge && (ally || dist <= 324))
                return entry(target, ally ? 0xFF55E0FF : 0xFF4AD8FF, false, false, false, false);
            return null;
        }
        if (!meta.running) {
            if (d == null) return null;
            if (d.level == 1) {
                var ward = meta.peace.wards.get(id);
                int color = ward != null && ward.owner() == viewer && CharaMeta.hasWard(target) ? 0xFFFFD84D
                        : d.spared.contains(id) ? 0xFFE8A3 : meta.peace.pacifiedKillers.contains(id) ? 0x66D9FF : 0;
                return color == 0 ? null : entry(target, color, true, false, false, false);
            }
            if (d.level < 2 || d.level > 18) return null;
        }
        var level = viewer.serverLevel();
        boolean preyMark = CharaMeta.isPreyMarkedBy(level, viewer.getUUID(), id);
        boolean marked = preyMark || CharaMeta.isAnySlotBroken(level, target)
                || viewer == meta.owner && bellRevealed.getOrDefault(id, 0L) > now
                || meta.vulnerableUntil.getOrDefault(id, 0L) > now || parried.getOrDefault(id, 0L) > now;
        boolean rival = CharaArchiveSavedData.get(level).nemesis(viewer, id);
        if (meta.running) {
            int step = meta.pulse / 10;
            if (judge) {
                int color = marked || step % 2 != 0 ? 0xFFFFD84D : 0xFF38E8FF;
                return entry(target, color, false, true, true, marked || rival);
            }
            var other = data(target);
            boolean wounded = other != null && other.hp < other.maxHp;
            if (marked || rival || wounded) return entry(target, 0xFFFF2438, false, true, false, true);
            if (endgameSprint) return entry(target, 0xFFFF5A6A, false, true, false, false);
            boolean onPulse = step % 7 < 4;
            return entry(target, onPulse ? 0xFFFF7A88 : 0xFFE84C60, !onPulse && !target.isInvisibleTo(viewer), true, false, false);
        }
        boolean distant = d.level >= 13 && dist > 400;
        if (marked) return entry(target, 0xFFFF263B, false, distant, false, true);
        if (rival && (dist <= 576 || d.level >= 13))
            return entry(target, 0xFFFF7A29, d.level < 13 || dist > 576, distant, false, true);
        Long noiseAt = noise.get(id);
        if (noiseAt != null && now - noiseAt <= noiseDurationTicks(d.level) && dist <= noiseRangeSq(d.level))
            return entry(target, 0xFFFF5A5A, true, distant, false, true);
        boolean sneaking = target.isShiftKeyDown();
        if (d.level >= 7 && dist <= gunThreatRangeSq(d.level, sneaking) && holdingGun(target))
            return entry(target, 0xFFFFA030, true, false, false, true);
        if (dist <= instinctRangeSq(d.level, sneaking))
            return entry(target, 0xFFC91C32, true, false, false, false);
        return null;
    }

    private record Candidate(CharaPackets.Entry entry, double distSq, boolean isOwner) {}

    private static final Comparator<Candidate> VISION_ORDER = Comparator
            .comparing(Candidate::isOwner).reversed()
            .thenComparing(candidate -> !candidate.entry.blueIcon())
            .thenComparing(candidate -> !candidate.entry.priority())
            .thenComparing(candidate -> candidate.entry.instinctOnly())
            .thenComparingDouble(Candidate::distSq);

    void vision(ServerLevel level) {
        long now = level.getGameTime();
        noise.values().removeIf(t -> now - t > 200);
        parried.values().removeIf(t -> t <= now);
        bellRevealed.values().removeIf(t -> t <= now);
        boolean lock = meta.running && meta.owner != null && !meta.judges.isEmpty() && meta.pulse >= meta.nextLock && !meta.owner.isInvisible();
        if (lock) {
            meta.lockUntil = meta.pulse + 50;
            meta.nextLock = meta.pulse + meta.lockInterval();
        }
        var aliveTargets = new ArrayList<ServerPlayer>();
        var publicTargets = new ArrayList<ServerPlayer>();
        var game = SREGameWorldComponent.KEY.get(level);
        if (meta.running) {
            each(level, target -> {
                if (target == meta.owner || meta.judges.containsKey(target.getUUID())) publicTargets.add(target);
                if (target != meta.owner && GameUtils.isPlayerAliveAndSurvival(target)
                        && !WraithStashManager.isStashed(target) && !CharaMeta.isExemptRole(game, target))
                    aliveTargets.add(target);
            });
        }
        boolean endgameSprint = aliveTargets.size() <= 3 || meta.timeRemaining() <= 600;
        each(level, viewer -> {
            var d = data(viewer);
            if (!GameUtils.isPlayerAliveAndSurvival(viewer) || !meta.running && (d == null || d.level >= 19)) {
                clearVision(viewer);
                return;
            }
            if (lock && meta.judges.containsKey(viewer.getUUID()))
                CharaPackets.sendFx(viewer, new CharaPackets.WorldFx(CharaPackets.FxType.PULSE, meta.owner.position().add(0, 1, 0)));
            if (lock && viewer == meta.owner) CharaPackets.say(meta.owner, "genocide_locked_chara");
            boolean finalKill = !meta.running && d.level >= 13 && d.level < 19
                    && d.oneKillAway(CharaMeta.countSurvivors(level, viewer, null, null));
            var candidates = new LinkedHashMap<ServerPlayer, Candidate>();
            var previews = new ArrayList<ServerPlayer>();
            // 审判时只有持刀者需要感知全部猎物；其余人只检查审判者与持刀者。
            var targets = !meta.running ? level.players() : viewer == meta.owner ? aliveTargets : publicTargets;
            each(targets, target -> {
                if (viewer == target || !GameUtils.isPlayerAliveAndSurvival(target)
                        || (!(meta.running && viewer == meta.owner) && target.isInvisibleTo(viewer))) return;
                double dist = viewer.distanceToSqr(target);
                if (!meta.running && game.isRole(target, ModRoles.WANGHUN)) {
                    if (!WanghunRole.visibleTo(target, viewer)) return;
                    var wanghun = WanghunRole.data(target);
                    if (wanghun != null && wanghun.phase == WanghunRules.Phase.PHASE_ONE && dist <= 9
                            && !viewer.isInvisibleTo(target) && viewer.hasLineOfSight(target) && target.hasLineOfSight(viewer))
                        CharaCrossRole.meetWanghun(viewer, d);
                }
                var sensed = sense(viewer, target, d, now, dist, endgameSprint);
                if (sensed != null) candidates.put(target, new Candidate(sensed, dist, target == meta.owner));
                if (finalKill && dist > 400 && (sensed == null || !sensed.distant())) previews.add(target);
            });
            if (!previews.isEmpty()) {
                previews.sort(Comparator.comparingDouble(viewer::distanceToSqr));
                for (var target : previews.subList(0, Math.min(2, previews.size()))) {
                    var previous = candidates.get(target);
                    var beacon = previous == null ? entry(target, 0xFFC91C32, true, true, false, false)
                            : entry(target, previous.entry.color(), previous.entry.instinctOnly(), true,
                                    previous.entry.blueIcon(), previous.entry.priority());
                    candidates.put(target, new Candidate(beacon, viewer.distanceToSqr(target), target == meta.owner));
                }
            }
            var entries = new ArrayList<CharaPackets.Entry>();
            candidates.values().stream().sorted(VISION_ORDER).limit(32).map(Candidate::entry).forEach(entries::add);
            if (!meta.running && d.canGainFromBody() && entries.size() < 32) {
                int bodyRange = corpseSenseRange(d.level);
                var bodies = level.getEntitiesOfClass(PlayerBodyEntity.class,
                        viewer.getBoundingBox().inflate(bodyRange), body -> senseBody(viewer, body));
                bodies.sort(Comparator.comparingDouble(viewer::distanceToSqr));
                for (var body : bodies) {
                    entries.add(entry(body, 0xFFB83254, true, false, false, false));
                    if (entries.size() >= 32) break;
                }
            }
            if (entries.isEmpty()) clearVision(viewer);
            else {
                seeing.add(viewer.getUUID());
                ServerPlayNetworking.send(viewer, new CharaPackets.Vision(List.copyOf(entries)));
            }
        });
    }

    static void flashVessel(ServerPlayer victim, ServerPlayer attacker) {
        if (attacker == null || victim == null || victim == attacker || victim.hasDisconnected() || !CharaRole.fallen(attacker)) return;
        var tag = new CompoundTag();
        tag.putUUID("skinFlash", attacker.getUUID());
        tag.putInt("skinFlashMs", 180);
        ServerPlayNetworking.send(victim, new CharaPackets.State(tag));
    }

    void syncForms(ServerLevel level) {
        long tick = level.getGameTime();
        var viewers = new java.util.ArrayList<ServerPlayer>();
        each(level, p -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) viewers.add(p);
            else observers.remove(p.getUUID());
        });
        if (viewers.isEmpty()) return;
        boolean joined = viewers.stream().anyMatch(p -> !observers.contains(p.getUUID()));
        if (!joined && tick % 10 != 0) return;
        if (joined && meta.running) meta.broadcast(level, "", null);
        var next = new ListTag();
        each(level, p -> {
            var d = CharaRole.data(p);
            if (d == null) return;
            var entry = new CompoundTag();
            entry.putUUID("id", p.getUUID());
            entry.putInt("lv", d.level);
            entry.putInt("stage", d.hopeStage);
            entry.putInt("hp", d.hp);
            entry.putInt("maxHp", d.maxHp);
            entry.putBoolean("soulless", d.soulless);
            next.add(entry);
        });
        boolean refresh = !next.equals(snapshot) || tick % 40 == 0;
        snapshot = next;
        if (!refresh && !joined) return;
        var tag = new CompoundTag();
        tag.put("charaForms", next);
        each(level, p -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) && (observers.add(p.getUUID()) || refresh))
                ServerPlayNetworking.send(p, new CharaPackets.State(tag));
        });
    }
}
