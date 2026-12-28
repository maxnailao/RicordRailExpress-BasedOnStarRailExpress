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
            if (pos.closerToCenterThan(flare.position(), R + 1)) source.dirty = true;
        });
    }

    private static void chunkChanged(ClientLevel level, LevelChunk chunk) {
        if (SOURCES.isEmpty()) return;
        var pos = chunk.getPos();
        SOURCES.forEach((flare, source) -> {
            if (Math.abs(flare.getX() - pos.getMiddleBlockX()) <= R + 8
                    && Math.abs(flare.getZ() - pos.getMiddleBlockZ()) <= R + 8) source.dirty = true;
        });
    }

    private static void tick(ClientLevel world) {
        boolean changed = SOURCES.keySet().removeIf(e -> e.isRemoved() || e.level() != world);
        for (var entry : SOURCES.entrySet()) {
            SkyFlareEntity flare = entry.getKey();
            if (flare.isLit()) changed |= entry.getValue().update(world, flare);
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
        private Vec3 origin;
        private boolean dirty;
        private int nextRefresh;

        boolean update(ClientLevel level, SkyFlareEntity flare) {
            if (pending != null) {
                if (!pending.isDone()) return false;
                light = pending.join();
                pending = null;
                return true;
            }
            // 开关门等变更合并处理；静态场景仅在悬停时计算一次。
            if (!flare.position().equals(origin) || (dirty && flare.tickCount >= nextRefresh)) {
                dirty = false;
                nextRefresh = flare.tickCount + 5;
                origin = flare.position();
                Snapshot next = capture(level, origin);
                pending = CompletableFuture.supplyAsync(next::compute, Util.backgroundExecutor())
                        .exceptionally(error -> {
                            Noellesroles.LOGGER.error("计算信号枪照明失败", error);
                            return new Long2ObjectOpenHashMap<>();
                        });
            }
            return false;
        }
    }

    private static Snapshot capture(ClientLevel world, Vec3 origin) {
        BlockPos min = BlockPos.containing(origin).offset(-R, -R, -R);
        BlockPos max = min.offset(2 * R, 2 * R, 2 * R);
        Snapshot snapshot = new Snapshot(origin, min, new VoxelShape[SIDE * SIDE * SIDE]);
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int cy = min.getY() >> 4; cy <= max.getY() >> 4; cy++) {
                    int index = world.getSectionIndexFromSectionY(cy);
                    if (index < 0 || index >= chunk.getSectionsCount()) continue;
                    LevelChunkSection section = chunk.getSection(index);
                    if (section.hasOnlyAir()) continue;
                    for (BlockPos pos : BlockPos.betweenClosed(
                            Math.max(cx * 16, min.getX()), Math.max(cy * 16, min.getY()), Math.max(cz * 16, min.getZ()),
                            Math.min(cx * 16 + 15, max.getX()), Math.min(cy * 16 + 15, max.getY()), Math.min(cz * 16 + 15, max.getZ()))) {
                        var state = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                        if (state.isAir() || !pos.closerToCenterThan(origin, R + 1)) continue;
                        var shape = state.getCollisionShape(world, pos);
                        if (!shape.isEmpty()) snapshot.shapes[snapshot.index(pos)] = shape;
                    }
                }
            }
        }
        return snapshot;
    }

    private record Snapshot(Vec3 origin, BlockPos min, VoxelShape[] shapes) {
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
