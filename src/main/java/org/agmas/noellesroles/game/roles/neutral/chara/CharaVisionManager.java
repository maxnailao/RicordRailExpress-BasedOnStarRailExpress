package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;

import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 玩家感知与旁观者形态同步，不持有客户端状态。 */
final class CharaVisionManager {
    private final CharaMeta meta;
    final Map<UUID, Long> noise = new HashMap<>(), parried = new HashMap<>();
    final Map<UUID, Long> bellRevealed = new HashMap<>();
    final Map<UUID, Vec3> lastPos = new HashMap<>();
    final Set<UUID> seeing = new HashSet<>();
    private ListTag snapshot = new ListTag();
    final Set<UUID> observers = new HashSet<>();
    CharaVisionManager(CharaMeta meta) { this.meta = meta; }
    static void noisy(ServerPlayer p) {
        var r = CharaMeta.ROUNDS.get(p.level());
        if (r != null) r.vision.noise.put(p.getUUID(), p.level().getGameTime() + 80);
    }

    void clearVision(ServerPlayer p) {
        if (seeing.remove(p.getUUID()) && !p.hasDisconnected())
            ServerPlayNetworking.send(p, new CharaPackets.Vision(List.of()));
    }

    static CharaPackets.Entry entry(net.minecraft.world.entity.Entity target, int color,
                                            boolean instinct, boolean distant, boolean blue) {
        return new CharaPackets.Entry(target.getUUID(), color, instinct, distant,
                target.getX(), target.getY() + 1, target.getZ(), blue);
    }

    CharaPackets.Entry sense(ServerPlayer viewer, ServerPlayer target, CharaRoleData d, long now) {
        var id = target.getUUID();
        double dist = viewer.distanceToSqr(target);
        boolean judge = meta.judges.containsKey(id);
        if (d != null && d.level >= 2 && (CharaMeta.isPreyMarkedBy(viewer.level(), viewer.getUUID(), id)
                || CharaMeta.isAnySlotBroken(viewer.level(), target)
                || viewer == meta.owner && bellRevealed.getOrDefault(id, 0L) > now))
            return entry(target, 0xFFFF263B, false, false, false);
        if (meta.running && viewer != meta.owner) {
            boolean ally = meta.judges.containsKey(viewer.getUUID());
            if (ally && target == meta.owner && meta.pulse < meta.lockUntil)
                return entry(target, 0xFFFF1E34, false, true, false);
            if (judge && (ally || dist <= 324))
                return entry(target, ally ? 0xFF55E0FF : 0xFF4AD8FF, false, false, false);
            return null;
        }
        if (d == null) return null;
        if (d.level == 1) {
            var ward = meta.peace.wards.get(id);
            int color = ward != null && ward.owner() == viewer && CharaMeta.hasWard(target) ? 0xFFFFD84D
                    : d.spared.contains(id) ? 0xFFE8A3 : meta.peace.pacifiedKillers.contains(id) ? 0x66D9FF : 0;
            return color == 0 ? null : entry(target, color, true, false, false);
        }
        boolean marked = meta.vulnerableUntil.getOrDefault(id, 0L) > now || parried.getOrDefault(id, 0L) > now;
        boolean rival = (meta.running || dist <= 576) && CharaArchiveSavedData.get(viewer.serverLevel()).nemesis(viewer, id);
        if (meta.running) {
            var other = data(target);
            if (marked || rival || other != null && other.hp < other.maxHp)
                return entry(target, 0xFFFF2438, false, true, false);
            int step = meta.pulse / 10;
            if (judge && step % 7 < 4)
                return entry(target, step % 2 == 0 ? 0xFF38E8FF : 0xFFFFD84D, false, true, true);
            return !judge && step % 10 < 3 ? entry(target, 0xFFFF8894, false, true, false) : null;
        }
        if (marked) return entry(target, 0xFFFF263B, false, false, false);
        if (rival) return entry(target, 0xFFFF7A29, true, false, false);
        if (d.level >= 7 && d.level <= 18) {
            if (dist <= 1296 && noise.getOrDefault(id, 0L) > now)
                return entry(target, 0xFFFF5A5A, true, false, false);
            var last = lastPos.get(id);
            if (!target.isShiftKeyDown() && dist <= (d.level >= 13 ? 400 : 196)
                    && last != null && last.distanceToSqr(target.position()) > .04)
                return entry(target, 0xFFC91C32, true, false, false);
        }
        return null;
    }

    void vision(ServerLevel level) {
        long now = level.getGameTime();
        noise.values().removeIf(t -> t <= now);
        parried.values().removeIf(t -> t <= now);
        bellRevealed.values().removeIf(t -> t <= now);
        boolean lock = meta.running && meta.owner != null && !meta.judges.isEmpty() && meta.pulse >= meta.nextLock && !meta.owner.isInvisible();
        if (lock) {
            meta.lockUntil = meta.pulse + 50;
            meta.nextLock = meta.pulse + meta.lockInterval();
        }
        each(level, viewer -> {
            var d = data(viewer);
            if (!GameUtils.isPlayerAliveAndSurvival(viewer) || !meta.running && (d == null || d.level >= 19)) {
                clearVision(viewer);
                return;
            }
            if (lock && meta.judges.containsKey(viewer.getUUID()))
                ServerPlayNetworking.send(viewer, new CharaPackets.WorldFx(CharaPackets.FxType.PULSE, meta.owner.position().add(0, 1, 0)));
            if (lock && viewer == meta.owner) CharaPackets.say(meta.owner, "genocide_locked_chara");
            var entries = new ArrayList<CharaPackets.Entry>();
            each(level, target -> {
                if (viewer == target || !GameUtils.isPlayerAliveAndSurvival(target) || target.isInvisibleTo(viewer)) return;
                var e = sense(viewer, target, d, now);
                if (e == null) return;
                if (target == meta.owner || meta.judges.containsKey(target.getUUID())) entries.addFirst(e);
                else entries.add(e);
            });
            if (!meta.running && d.level > 1 && entries.size() < 32) {
                for (var body : level.getEntitiesOfClass(io.wifi.starrailexpress.content.entity.PlayerBodyEntity.class,
                        viewer.getBoundingBox().inflate(16), b -> senseBody(viewer, b))) {
                    entries.add(entry(body, 0xA61426, true, false, false));
                    if (entries.size() >= 32) break;
                }
            }
            if (entries.isEmpty()) clearVision(viewer);
            else {
                seeing.add(viewer.getUUID());
                ServerPlayNetworking.send(viewer, new CharaPackets.Vision(List.copyOf(entries.subList(0, Math.min(32, entries.size())))));
            }
        });
        each(level, p -> lastPos.put(p.getUUID(), p.position()));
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
