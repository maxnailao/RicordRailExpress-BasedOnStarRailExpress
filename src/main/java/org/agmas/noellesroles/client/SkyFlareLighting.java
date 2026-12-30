package org.agmas.noellesroles.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.SkyFlareEntity;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 原版点光源衰减距离不足 35 格。在客户端叠加只读方块光，避免放置临时光源方块、
 * 穿墙扩散和覆盖地图。只在主线程读取世界，射线在后台使用独立的碰撞形状快照。
 */
public final class SkyFlareLighting {
    private static final int R = SkyFlareEntity.RADIUS;
    private static final int SIDE = R * 2 + 1;
    private static final Map<SkyFlareEntity, Source> SOURCES = new HashMap<>();
    private static volatile Overlay active;

    private record Overlay(LayerLightEventListener engine, Long2ObjectOpenHashMap<DataLayer> sections) {}

    public static void register() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof SkyFlareEntity flare) SOURCES.put(flare, new Source());
        });
        ClientChunkEvents.CHUNK_LOAD.register(SkyFlareLighting::chunkChanged);
        ClientChunkEvents.CHUNK_UNLOAD.register(SkyFlareLighting::chunkChanged);
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> {
            SOURCES.clear();
            active = null;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) {
                if (!SOURCES.isEmpty()) {
                    SOURCES.clear();
                    active = null;
                }
            } else if (!SOURCES.isEmpty()) {
                tick(client.level);
            }
        });
    }

    public static void blockChanged(BlockPos pos) {
        if (SOURCES.isEmpty()) return;
        SOURCES.forEach((flare, source) -> {
            if (pos.closerToCenterThan(flare.position(), R + 1)) {
                // 门、围栏等形状也可能由位置相邻的方块决定。
                for (int x = (pos.getX() - 1) >> 4; x <= (pos.getX() + 1) >> 4; x++)
                    for (int y = (pos.getY() - 1) >> 4; y <= (pos.getY() + 1) >> 4; y++)
                        for (int z = (pos.getZ() - 1) >> 4; z <= (pos.getZ() + 1) >> 4; z++)
                            source.dirty.add(SectionPos.asLong(x, y, z));
            }
        });
    }

    private static void chunkChanged(ClientLevel level, LevelChunk chunk) {
        if (SOURCES.isEmpty()) return;
        var pos = chunk.getPos();
        SOURCES.forEach((flare, source) -> {
            if (Math.abs(flare.getX() - pos.getMiddleBlockX()) <= R + 8
                    && Math.abs(flare.getZ() - pos.getMiddleBlockZ()) <= R + 8) {
                int y = flare.getBlockY();
                for (int cy = (y - R) >> 4; cy <= (y + R) >> 4; cy++)
                    source.dirty.add(SectionPos.asLong(pos.x, cy, pos.z));
            }
        });
    }

    private static void tick(ClientLevel world) {
        boolean changed = SOURCES.keySet().removeIf(e -> e.isRemoved() || e.level() != world);
        long deadline = System.nanoTime() + 2_000_000L;
        for (var entry : SOURCES.entrySet()) {
            SkyFlareEntity flare = entry.getKey();
            if (flare.isLit()) changed |= entry.getValue().update(world, flare, deadline);
        }
        if (!changed) return;

        var combined = new Long2ObjectOpenHashMap<DataLayer>();
        for (var source : SOURCES.values()) {
            source.light.long2ObjectEntrySet().forEach(e ->
                    combined.merge(e.getLongKey(), e.getValue(), SkyFlareLighting::merge));
        }
        var previous = active;
        active = combined.isEmpty() ? null : new Overlay(world.getLightEngine().getLayerListener(LightLayer.BLOCK), combined);

        // 通知渲染器丢弃旧光照缓存，多枚重叠时仅重建亮度实际变化的区段。
        var keys = new LongOpenHashSet(combined.keySet());
        if (previous != null) keys.addAll(previous.sections.keySet());
        for (long key : keys) {
            DataLayer old = previous == null ? null : previous.sections.get(key);
            DataLayer now = combined.get(key);
            if (old != now && (old == null || now == null || !Arrays.equals(old.getData(), now.getData()))) {
                world.getChunkSource().onLightUpdate(LightLayer.BLOCK, SectionPos.of(key));
            }
        }
    }

    public static int brightness(Object engine, BlockPos pos, int original) {
        Overlay overlay = active;
        if (overlay == null || overlay.engine != engine || original == 15) return original;
        var layer = overlay.sections.get(SectionPos.asLong(pos));
        return layer == null ? original : Math.max(original,
                layer.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15));
    }

    public static DataLayer section(Object engine, SectionPos pos, DataLayer original) {
        Overlay overlay = active;
        if (overlay == null || overlay.engine != engine) return original;
        DataLayer layer = overlay.sections.get(pos.asLong());
        return layer == null ? original : merge(original, layer);
    }

    private static DataLayer merge(DataLayer base, DataLayer added) {
        if (base == null || base.isEmpty()) return added.copy();
        DataLayer result = base.copy();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    result.set(x, y, z, Math.max(base.get(x, y, z), added.get(x, y, z)));
                }
            }
        }
        return result;
    }

    private static final class Source {
        private Long2ObjectOpenHashMap<DataLayer> light = new Long2ObjectOpenHashMap<>();
        private CompletableFuture<Long2ObjectOpenHashMap<DataLayer>> pending;
        private Snapshot snapshot;
        private final LongOpenHashSet dirty = new LongOpenHashSet();
        private final ArrayDeque<Long> work = new ArrayDeque<>();
        private int nextRefresh;

        boolean update(ClientLevel level, SkyFlareEntity flare, long deadline) {
            if (pending != null) {
                if (!pending.isDone()) return false;
                light = pending.join();
                pending = null;
                return true;
            }
            // 后台射线只读快照。必须等上次计算完成，才能原地更新碰撞形状。
            if (snapshot == null || !flare.position().equals(snapshot.origin)) {
                var min = flare.blockPosition().offset(-R, -R, -R);
                snapshot = new Snapshot(flare.position(), min, new VoxelShape[SIDE * SIDE * SIDE]);
                work.clear();
                dirty.clear();
                var max = min.offset(2 * R, 2 * R, 2 * R);
                for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++)
                    for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++)
                        for (int y = min.getY() >> 4; y <= max.getY() >> 4; y++)
                            work.add(SectionPos.asLong(x, y, z));
            } else if (work.isEmpty()) {
                if (dirty.isEmpty() || flare.tickCount < nextRefresh) return false;
                work.addAll(dirty);
                dirty.clear();
            }
            while (!work.isEmpty()) {
                if (System.nanoTime() >= deadline) return false;
                snapshot.capture(level, work.removeFirst());
            }
            nextRefresh = flare.tickCount + 5;
            pending = CompletableFuture.supplyAsync(snapshot::compute, Util.backgroundExecutor())
                        .exceptionally(error -> {
                            Noellesroles.LOGGER.error("计算信号枪照明失败", error);
                            return new Long2ObjectOpenHashMap<>();
                        });
            return false;
        }
    }

    private record Snapshot(Vec3 origin, BlockPos min, VoxelShape[] shapes) {
        void capture(ClientLevel world, long key) {
            int x = SectionPos.x(key), y = SectionPos.y(key), z = SectionPos.z(key);
            var max = min.offset(2 * R, 2 * R, 2 * R);
            int x0 = Math.max(x * 16, min.getX()), x1 = Math.min(x * 16 + 15, max.getX());
            int y0 = Math.max(y * 16, min.getY()), y1 = Math.min(y * 16 + 15, max.getY());
            int z0 = Math.max(z * 16, min.getZ()), z1 = Math.min(z * 16 + 15, max.getZ());
            if (x0 > x1 || y0 > y1 || z0 > z1) return;
            LevelChunk chunk = world.getChunkSource().getChunkNow(x, z);
            int idx = world.getSectionIndexFromSectionY(y);
            LevelChunkSection section = chunk != null && idx >= 0 && idx < chunk.getSectionsCount()
                    ? chunk.getSection(idx) : null;
            if (section == null || section.hasOnlyAir()) {
                for (int row = y0; row <= y1; row++) for (int col = z0; col <= z1; col++) {
                    int start = index(new BlockPos(x0, row, col));
                    Arrays.fill(shapes, start, start + x1 - x0 + 1, null);
                }
                return;
            }
            for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
                int i = index(pos);
                shapes[i] = null;
                var state = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                if (state.isAir() || !pos.closerToCenterThan(origin, R + 1)) continue;
                var shape = state.getCollisionShape(world, pos);
                if (!shape.isEmpty()) shapes[i] = shape;
            }
        }

        int index(BlockPos p) {
            return ((p.getY() - min.getY()) * SIDE + p.getZ() - min.getZ()) * SIDE + p.getX() - min.getX();
        }

        Long2ObjectOpenHashMap<DataLayer> compute() {
            var light = new Long2ObjectOpenHashMap<DataLayer>();
            for (BlockPos pos : BlockPos.betweenClosed(min, min.offset(2 * R, 2 * R, 2 * R))) {
                Vec3 target = Vec3.atCenterOf(pos);
                double distance = origin.distanceToSqr(target);
                if (distance > R * R || !visible(target)) continue;
                var layer = light.computeIfAbsent(SectionPos.asLong(pos), key -> new DataLayer());
                int value = 15 - (int) (5 * Math.sqrt(distance) / R);
                layer.set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, value);
            }
            return light;
        }

        private boolean visible(Vec3 target) {
            return BlockGetter.traverseBlocks(origin, target, target, (end, p) -> {
                VoxelShape shape = shapes[index(p)];
                return shape != null && shape.clip(origin, end, p) != null ? Boolean.FALSE : null;
            }, end -> Boolean.TRUE);
        }
    }
}
