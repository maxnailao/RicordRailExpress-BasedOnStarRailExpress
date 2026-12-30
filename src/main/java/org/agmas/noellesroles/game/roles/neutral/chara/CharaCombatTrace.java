package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.GhostPhantomEntity;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

public final class CharaCombatTrace {
    public static final double NORMAL = 3, PERFECT = 4.25;
    public static final double SLASH_WIDTH = .75;
    private static final int HISTORY = 4;
    private record Sample(long tick, int id, Vec3 position, AABB bounds) {}
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();

    static boolean clear(Entity source, Vec3 from, Vec3 to) {
        return source.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, source)).getType() == HitResult.Type.MISS;
    }

    // AABB.clip 只求入射面，眼睛已在碰撞箱内时没有入射点。
    static @Nullable Vec3 contact(AABB box, Vec3 from, Vec3 to) {
        return box.contains(from) ? from : box.clip(from, to).orElse(null);
    }

    static Vec3 nearest(AABB box, Vec3 point) {
        return new Vec3(Math.clamp(point.x, box.minX, box.maxX), Math.clamp(point.y, box.minY, box.maxY),
                Math.clamp(point.z, box.minZ, box.maxZ));
    }

    private static @Nullable Vec3 knifeContact(AABB box, Vec3 eye, Vec3 end) {
        return contact(box.inflate(.2, .1, .2), eye, end);
    }

    private static boolean targetable(Entity e) {
        if (e instanceof Player p) return GameUtils.isPlayerAliveAndSurvival(p);
        return e instanceof PuppeteerBodyEntity || e instanceof GhostPhantomEntity || e instanceof CipherDroneEntity
                || e instanceof TrainDummyEntity dummy && dummy.canReceiveHits() || CuckooEggHandler.isEggInteraction(e);
    }

    public static @Nullable Entity pick(Player owner, Predicate<Entity> perfect) {
        return pick(owner, CharaCombatTrace::targetable, e -> e instanceof Player ? (perfect.test(e) ? PERFECT : NORMAL)
                : e instanceof TrainDummyEntity ? NORMAL : 4);
    }

    static @Nullable Entity pick(Player owner, Predicate<Entity> filter, ToDoubleFunction<Entity> range) {
        var eye = owner.getEyePosition();
        var look = owner.getLookAngle();
        var area = owner.getBoundingBox().expandTowards(look.scale(PERFECT)).inflate(1);
        Entity best = null;
        double closest = Double.POSITIVE_INFINITY;
        for (var entity : owner.level().getEntities(owner, area, filter)) {
            double reach = range.applyAsDouble(entity);
            if (owner.distanceToSqr(entity) > reach * reach) continue;
            var box = entity.getBoundingBox();
            var end = eye.add(look.scale(reach));
            var hit = contact(box, eye, end);
            boolean direct = hit != null;
            if (!direct && entity instanceof Player) hit = knifeContact(box, eye, end);
            if (hit == null) continue;
            // 准星直指的目标优先于只擦到容差边缘的旁人。
            double score = eye.distanceToSqr(hit) + (direct ? 0 : PERFECT * PERFECT + 1);
            if (score < closest && clear(owner, eye, nearest(box, hit))) {
                best = entity;
                closest = score;
            }
        }
        return best;
    }

    void clearHistory() {
        samples.clear();
    }

    void remember(ServerPlayer owner, long now) {
        while (!samples.isEmpty() && samples.getFirst().tick < now - HISTORY) samples.removeFirst();
        if (owner.connection.latency() <= 0) return;
        CharaRole.each(owner.serverLevel(), p -> {
            if (p != owner && owner.distanceToSqr(p) <= 36 && GameUtils.isPlayerAliveAndSurvival(p))
                samples.addLast(new Sample(now, p.getId(), p.position(), p.getBoundingBox()));
        });
    }

    boolean accepts(ServerPlayer owner, ServerPlayer target, Vec3 look, double reach, long released) {
        var eye = owner.getEyePosition();
        var end = eye.add(look.scale(reach));
        if (inReach(owner, eye, end, target.position(), target.getBoundingBox(), reach)) return true;
        int ticks = Math.clamp((owner.connection.latency() + 49) / 50, 0, HISTORY);
        if (ticks == 0 || !owner.hasLineOfSight(target)) return false;
        for (var sample : samples) {
            long age = released - sample.tick;
            if (sample.id != target.getId() || age < 0 || age > ticks
                    || sample.position.distanceToSqr(target.position()) > 4) continue;
            if (inReach(owner, eye, end, sample.position, sample.bounds, reach)) return true;
        }
        return false;
    }

    private static boolean inReach(Player owner, Vec3 eye, Vec3 end, Vec3 position, AABB box, double reach) {
        if (owner.position().distanceToSqr(position) > reach * reach) return false;
        var point = contact(box, eye, end);
        if (point == null) point = knifeContact(box, eye, end);
        return point != null && clear(owner, eye, nearest(box, point));
    }
}
