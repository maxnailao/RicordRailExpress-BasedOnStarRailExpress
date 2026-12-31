package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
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
    private static final double SLASH_HEIGHT = .25;
    private static final double EDGE_STEP = .125;
    private static final int HISTORY = 4;
    private record Sample(long tick, int id, Vec3 position, AABB bounds) {}
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();

    private static BlockHitResult blockHit(Entity source, Vec3 from, Vec3 to) {
        return source.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, source));
    }

    static boolean clear(Entity source, Vec3 from, Vec3 to) {
        return blockHit(source, from, to).getType() == HitResult.Type.MISS;
    }

    static Vec3 clip(Entity source, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < 1.0E-8) return from;
        var hit = blockHit(source, from, to);
        // 起点在方块内时原版会返回向前偏移的命中点，不能用这段短线再扩出刀宽。
        return hit.isInside() ? from : hit.getLocation();
    }

    // AABB.clip 只求入射面，起点已在箱内或恰好在端点接触时需单独处理。
    private static @Nullable Vec3 contact(AABB box, Vec3 from, Vec3 to) {
        if (box.distanceToSqr(from) == 0) return from;
        return box.clip(from, to).orElse(box.distanceToSqr(to) == 0 ? to : null);
    }

    private static Vec3 nearest(AABB box, Vec3 point) {
        return new Vec3(Math.clamp(point.x, box.minX, box.maxX), Math.clamp(point.y, box.minY, box.maxY),
                Math.clamp(point.z, box.minZ, box.maxZ));
    }

    // 水平扩箱的四角会让斜斩多出最多约 0.31 格。沿线求与最近角的圆弧交点，
    // 保留相切和极短的重叠区间，不依赖取样恰好落在角内。
    private static @Nullable Vec3 roundCorner(AABB body, Vec3 start, Vec3 end) {
        var offset = nearest(body, start).subtract(start);
        double outside = offset.horizontalDistanceSqr() - SLASH_WIDTH * SLASH_WIDTH;
        if (outside <= 0) return start;
        var delta = end.subtract(start);
        double along = delta.x * offset.x + delta.z * offset.z;
        double discriminant = along * along - delta.horizontalDistanceSqr() * outside;
        if (along <= 0 || discriminant < -1.0E-10) return null;
        double t = outside / (along + Math.sqrt(Math.max(0, discriminant)));
        return t <= 1 ? start.lerp(end, t) : null;
    }

    // 中心线已在第一处方块截断。擦边时，入射点对应的身体部位可能被台沿挡住。
    private static @Nullable Vec3 edgeContact(Entity source, AABB body, Vec3 from, Vec3 to,
                                              double width, double height, boolean round) {
        var bounds = body.inflate(width, height, width);
        var entry = contact(bounds, from, to);
        if (entry == null || from.equals(to)) return null;
        var exit = contact(bounds, to, from);
        if (exit == null) exit = entry;
        if (round) {
            var first = roundCorner(body, entry, exit);
            if (first == null) return null;
            exit = roundCorner(body, exit, entry);
            if (exit == null) return null;
            entry = first;
        }
        if (clear(source, from, nearest(body, entry))) return entry;
        // 只在斩线与容差箱重叠的区间取样，检查的点同时属于身体和当处的刀锋。
        int steps = Math.max(2, (int) Math.ceil(entry.distanceTo(exit) / EDGE_STEP));
        for (int i = 0; i <= steps; i++) {
            var point = entry.lerp(exit, (double) i / steps);
            if (i != 0 && clear(source, from, nearest(body, point))) return point;
            if (i != 0 && i != steps / 2 && i != steps) continue;
            var slice = new AABB(point, point).inflate(width, height, width).intersect(body);
            if (visibleSlice(source, from, slice, p -> !round
                    || p.subtract(point).horizontalDistanceSqr() <= width * width)) return point;
        }
        return null;
    }

    private static boolean visibleSlice(Entity source, Vec3 from, AABB slice, Predicate<Vec3> inside) {
        var center = slice.getCenter();
        if (inside.test(center) && clear(source, from, center)) return true;
        for (int corner = 0; corner < 8; corner++) {
            var point = new Vec3((corner & 1) == 0 ? slice.minX : slice.maxX,
                    (corner & 2) == 0 ? slice.minY : slice.maxY,
                    (corner & 4) == 0 ? slice.minZ : slice.maxZ);
            if (inside.test(point) && clear(source, from, point)) return true;
        }
        return false;
    }

    static boolean visible(Player source, Entity target) {
        return source.hasLineOfSight(target)
                || visibleSlice(source, source.getEyePosition(), target.getBoundingBox(), p -> true);
    }

    static boolean slashHits(Entity caster, AABB body, Vec3 from, Vec3 to) {
        return from.distanceToSqr(to) >= 1.0E-8 && (contact(body, from, to) != null
                || edgeContact(caster, body, from, to, SLASH_WIDTH, SLASH_HEIGHT, true) != null);
    }

    static double slashGapSq(AABB body, Vec3 point) {
        var offset = nearest(body, point).subtract(point);
        double horizontal = Math.max(0, offset.horizontalDistance() - SLASH_WIDTH);
        double vertical = Math.max(0, Math.abs(offset.y) - SLASH_HEIGHT);
        return horizontal * horizontal + vertical * vertical;
    }

    private static @Nullable Vec3 knifeEdge(Player owner, AABB box, Vec3 eye, Vec3 end) {
        return edgeContact(owner, box, eye, end, .2, .1, false);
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
        return pick(owner, filter, range, PERFECT, true);
    }

    static @Nullable Entity aim(Player owner, Predicate<Entity> filter, double range) {
        return pick(owner, filter, e -> range, range, false);
    }

    private static @Nullable Entity pick(Player owner, Predicate<Entity> filter, ToDoubleFunction<Entity> range,
                                         double maxReach, boolean knife) {
        var eye = owner.getEyePosition();
        var look = owner.getLookAngle();
        var tip = clip(owner, eye, eye.add(look.scale(maxReach)));
        double tipDistanceSq = eye.distanceToSqr(tip);
        var area = owner.getBoundingBox().expandTowards(tip.subtract(eye)).inflate(1);
        Entity best = null;
        double closest = Double.POSITIVE_INFINITY;
        for (var entity : owner.level().getEntities(owner, area, filter)) {
            double reach = range.applyAsDouble(entity);
            if (owner.distanceToSqr(entity) > reach * reach) continue;
            var box = entity.getBoundingBox();
            var end = tipDistanceSq <= reach * reach ? tip : eye.add(look.scale(reach));
            var hit = contact(box, eye, end);
            boolean direct = hit != null;
            if (!direct && knife && entity instanceof Player) hit = knifeEdge(owner, box, eye, end);
            if (hit == null) continue;
            // 准星直指的目标优先于只擦到容差边缘的旁人。
            double score = eye.distanceToSqr(hit) + (direct ? 0 : maxReach * maxReach + 1);
            if (score < closest) {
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
        var end = clip(owner, eye, eye.add(look.scale(reach)));
        if (inReach(owner, eye, end, target.position(), target.getBoundingBox(), reach)) return true;
        int ticks = Math.clamp((owner.connection.latency() + 49) / 50, 0, HISTORY);
        if (ticks == 0) return false;
        for (var sample : samples) {
            long age = released - sample.tick;
            if (sample.id != target.getId() || age < 0 || age > ticks
                    || sample.position.distanceToSqr(target.position()) > 4) continue;
            if (inReach(owner, eye, end, sample.position, sample.bounds, reach))
                return visible(owner, target);
        }
        return false;
    }

    private static boolean inReach(Player owner, Vec3 eye, Vec3 end, Vec3 position, AABB box, double reach) {
        if (owner.position().distanceToSqr(position) > reach * reach) return false;
        return contact(box, eye, end) != null || knifeEdge(owner, box, eye, end) != null;
    }
}
