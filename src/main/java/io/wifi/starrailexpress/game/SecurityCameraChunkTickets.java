/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.CameraBlock;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity;
import io.wifi.starrailexpress.mixin.server.ChunkMapInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 远距离监控摄像头的区块票据管理。
 *
 * <p>开局只扫描已加载区块的方块实体，预加载游玩区域内距监控台超过
 * {@value #MIN_DISTANCE_FROM_MONITOR} 格的摄像头。玩家观看时将监控台和所选镜头的视野并入个人追踪。
 * 区块票据仅在对局进行时生效，预加载票据与观众票据分别释放。
 */
public final class SecurityCameraChunkTickets {

    /** 达到此距离的远端摄像头在开局预加载。 */
    private static final int MIN_DISTANCE_FROM_MONITOR = 40;
    /** 摄像头正前方的视野长度（格）。 */
    private static final int VIEW_DISTANCE = 32;
    /** 视野带相对镜头中轴的横向半宽（格）。 */
    private static final int VIEW_HALF_WIDTH = 24;
    /** 镜头背后额外保留的一小段，避免镜头贴边时出现空洞。 */
    private static final int BEHIND_MARGIN = 16;
    /** 单次最多强加载的区块数，避免异常地图配置把服务器压垮。 */
    private static final int MAX_PINNED_CHUNKS = 512;
    /** 单次最多扫描的区块数（playArea 异常巨大时直接放弃，不产生 O(面积) 的开销）。 */
    private static final int MAX_SCAN_CHUNKS = 4096;
    // 1.21.1 的 ChunkHolder#getChunkToSend 要求 BLOCK_TICKING，半径 0 的 FULL 区块无法下发。
    private static final int TICKET_RADIUS = 1;

    private static final TicketType<ChunkPos> TICKET = TicketType.create(
            "sre_security_camera", Comparator.comparingLong(ChunkPos::toLong));

    private static final TicketType<UUID> VIEW_TICKET = TicketType.create(
            "sre_security_camera_view", UUID::compareTo);
    private static final Map<ServerLevel, Set<Long>> PINNED = new HashMap<>();
    private static final Map<UUID, View> VIEWS = new HashMap<>();

    public record View(ServerLevel level, BlockPos monitorPos, BlockPos cameraPos, Set<ChunkPos> chunks,
            boolean ticketed, boolean followingPlayer) {
    }

    private SecurityCameraChunkTickets() {
    }

    /**
     * 游戏正式开始时调用：先撤销上一局可能残留的票据，再按当前地图的游玩区域重新计算。
     * 只允许在对局 ACTIVE 时加载，游戏未开始（或开始流程被拦截）时直接跳过。
     */
    public static void onGameStarted(ServerLevel level) {
        if (level == null) {
            return;
        }
        release(level);
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AABB playArea = areas == null ? null : areas.getPlayArea();
        if (playArea == null) {
            return;
        }

        Set<Long> wanted = new HashSet<>();
        int cameraCount = collect(level, playArea, wanted);
        if (wanted.isEmpty()) {
            return;
        }

        Set<Long> pinned = new HashSet<>();
        for (long packed : wanted) {
            if (pinned.size() >= MAX_PINNED_CHUNKS) {
                SRE.LOGGER.warn("监控摄像头强加载区块数超过上限 {}，本局只加载前 {} 个区块",
                        MAX_PINNED_CHUNKS, MAX_PINNED_CHUNKS);
                break;
            }
            ChunkPos pos = new ChunkPos(packed);
            level.getChunkSource().addRegionTicket(TICKET, pos, TICKET_RADIUS, pos);
            pinned.add(packed);
        }
        PINNED.put(level, pinned);
        SRE.LOGGER.info("已为 {} 台远距离监控摄像头强加载 {} 个区块", cameraCount, pinned.size());
    }

    /** 游戏结束（含 STOPPING）时立即撤销；重复调用是安全的。 */
    public static void release(ServerLevel level) {
        if (level == null) {
            return;
        }
        Set<Long> pinned = PINNED.remove(level);
        if (pinned != null && !pinned.isEmpty()) {
            for (long packed : pinned) {
                ChunkPos pos = new ChunkPos(packed);
                level.getChunkSource().removeRegionTicket(TICKET, pos, TICKET_RADIUS, pos);
            }
            SRE.LOGGER.info("已卸载监控摄像头强加载的 {} 个区块", pinned.size());
        }
        for (ServerPlayer player : level.players()) {
            SecurityMonitorBlock.exitSecurityMode(player);
        }
    }

    public static View getView(ServerPlayer player) {
        return VIEWS.get(player.getUUID());
    }

    public static void trackForPlayer(ServerLevel level, ServerPlayer player, BlockPos monitorPos, BlockPos cameraPos) {
        Set<ChunkPos> chunks = new HashSet<>(collectViewChunks(level, cameraPos));
        chunks.addAll(collectViewChunks(level, monitorPos));
        boolean ticketed = SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
        applyView(player, new View(level, monitorPos.immutable(), cameraPos.immutable(), Set.copyOf(chunks), ticketed, false));
    }

    /** 目标玩家所在区域已经加载。第一人称观察额外同步周围两圈，不需要额外强加载。 */
    public static View trackTarget(ServerPlayer player, ServerPlayer target) {
        ChunkPos center = target.chunkPosition();
        Set<ChunkPos> chunks = ChunkPos.rangeClosed(center, 2).collect(java.util.stream.Collectors.toUnmodifiableSet());
        View view = new View(player.serverLevel(), player.blockPosition(), target.blockPosition(), chunks, false, true);
        applyView(player, view);
        return view;
    }

    private static void applyView(ServerPlayer player, View view) {
        View previous = VIEWS.put(player.getUUID(), view);
        updateViewTickets(player.getUUID(), previous, view);

        ChunkMap chunkMap = view.level().getChunkSource().chunkMap;
        ChunkTrackingView base = player.getChunkTrackingView();
        if (base instanceof SecurityCameraChunkTrackingView wrapper) {
            base = wrapper.delegate();
        }
        ((ChunkMapInvoker) chunkMap).sre$applyChunkTrackingView(
                player, new SecurityCameraChunkTrackingView(base, view.chunks()));
        chunkMap.move(player);
    }

    public static boolean untrackForPlayer(ServerPlayer player) {
        View view = VIEWS.remove(player.getUUID());
        if (view == null) {
            return false;
        }
        updateViewTickets(player.getUUID(), view, null);
        if (player.serverLevel() == view.level()
                && player.getChunkTrackingView() instanceof SecurityCameraChunkTrackingView wrapper) {
            ChunkMap chunkMap = view.level().getChunkSource().chunkMap;
            ((ChunkMapInvoker) chunkMap).sre$applyChunkTrackingView(player, wrapper.delegate());
            if (!player.hasDisconnected()) {
                chunkMap.move(player);
            }
        }
        return true;
    }

    public static void refreshTrackedEntities(ServerLevel level) {
        if (VIEWS.isEmpty() || level.getGameTime() % 10L != 0L) {
            return;
        }
        ChunkMap chunkMap = level.getChunkSource().chunkMap;
        for (ServerPlayer player : level.players()) {
            if (getView(player) != null) {
                // 区块异步发送后，即使玩家与镜头前的实体都没移动，也要重新判断可见性。
                chunkMap.move(player);
            }
        }
    }

    private static void updateViewTickets(UUID playerId, View previous, View next) {
        boolean sameLevel = previous != null && next != null && previous.level() == next.level();
        if (next != null && next.ticketed()) {
            for (ChunkPos pos : next.chunks()) {
                if (!sameLevel || !previous.ticketed() || !previous.chunks().contains(pos)) {
                    next.level().getChunkSource().addRegionTicket(VIEW_TICKET, pos, TICKET_RADIUS, playerId);
                }
            }
        }
        if (previous != null && previous.ticketed()) {
            for (ChunkPos pos : previous.chunks()) {
                if (!sameLevel || !next.ticketed() || !next.chunks().contains(pos)) {
                    previous.level().getChunkSource().removeRegionTicket(VIEW_TICKET, pos, TICKET_RADIUS, playerId);
                }
            }
        }
    }

    private static Set<ChunkPos> collectViewChunks(ServerLevel level, BlockPos pos) {
        AABB playArea = AreasWorldComponent.KEY.get(level).getPlayArea();
        if (playArea == null || pos.getX() + 0.5D < playArea.minX || pos.getX() + 0.5D > playArea.maxX
                || pos.getZ() + 0.5D < playArea.minZ || pos.getZ() + 0.5D > playArea.maxZ) {
            return Set.of(new ChunkPos(pos));
        }
        Set<Long> packed = new HashSet<>();
        addViewChunks(level, pos, playArea, packed);
        Set<ChunkPos> result = new HashSet<>();
        for (long chunk : packed) {
            result.add(new ChunkPos(chunk));
        }
        return result;
    }

    /**
     * 扫描游玩区域内已加载区块里的监控台，收集远端摄像头视野覆盖的区块。
     *
     * @return 本局真正需要票据的远端摄像头数量（只用于日志，不额外扫描一遍地图）
     */
    private static int collect(ServerLevel level, AABB area, Set<Long> out) {
        int minCX = (int) Math.floor(area.minX / 16.0D);
        int maxCX = (int) Math.floor(area.maxX / 16.0D);
        int minCZ = (int) Math.floor(area.minZ / 16.0D);
        int maxCZ = (int) Math.floor(area.maxZ / 16.0D);
        long columns = (long) (maxCX - minCX + 1) * (maxCZ - minCZ + 1);
        if (columns > MAX_SCAN_CHUNKS) {
            SRE.LOGGER.warn("游玩区域跨越 {} 个区块，超过扫描上限，跳过监控摄像头区块强加载", columns);
            return 0;
        }

        int cameraCount = 0;
        for (int cx = minCX; cx <= maxCX && out.size() < MAX_PINNED_CHUNKS; cx++) {
            for (int cz = minCZ; cz <= maxCZ && out.size() < MAX_PINNED_CHUNKS; cz++) {
                // 只读已加载区块：开局时地图重置已经把游玩区域的区块载入，不为扫描额外制造加载。
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof SecurityMonitorBlockEntity monitor)) {
                        continue;
                    }
                    BlockPos monitorPos = blockEntity.getBlockPos();
                    for (BlockPos offset : monitor.getCameraPositions()) {
                        if (out.size() >= MAX_PINNED_CHUNKS) {
                            return cameraCount;
                        }
                        BlockPos cameraPos = monitorPos.offset(offset);
                        double x = cameraPos.getX() + 0.5D;
                        double z = cameraPos.getZ() + 0.5D;
                        // 区块是按水平坐标加载的，「游玩区域内」也按 XZ 判定，不受配置里 Y 范围误差影响。
                        if (x < area.minX || x > area.maxX || z < area.minZ || z > area.maxZ) {
                            continue;
                        }
                        double dx = cameraPos.getX() - monitorPos.getX();
                        double dz = cameraPos.getZ() - monitorPos.getZ();
                        if (dx * dx + dz * dz <= (double) MIN_DISTANCE_FROM_MONITOR * MIN_DISTANCE_FROM_MONITOR) {
                            continue;
                        }
                        cameraCount++;
                        addViewChunks(level, cameraPos, area, out);
                    }
                }
            }
        }
        return cameraCount;
    }

    /** 把摄像头所在区块及朝向前方视野带覆盖的区块加入集合，并裁剪到游玩区域。 */
    private static void addViewChunks(ServerLevel level, BlockPos cameraPos, AABB area, Set<Long> out) {
        out.add(ChunkPos.asLong(cameraPos.getX() >> 4, cameraPos.getZ() >> 4));

        Direction facing = null;
        LevelChunk cameraChunk = level.getChunkSource()
                .getChunkNow(cameraPos.getX() >> 4, cameraPos.getZ() >> 4);
        if (cameraChunk != null) {
            BlockState state = cameraChunk.getBlockState(cameraPos);
            if (state.getBlock() instanceof CameraBlock) {
                facing = state.getValue(CameraBlock.FACING).getOpposite();
            } else if (state.getBlock() instanceof SecurityMonitorBlock) {
                facing = state.getValue(SecurityMonitorBlock.FACING);
            }
        }

        int x = cameraPos.getX();
        int z = cameraPos.getZ();
        int minX, maxX, minZ, maxZ;
        if (facing == null) {
            // 拿不到朝向（区块还没载入）时退化为以镜头为中心的方形，仍然覆盖视野。
            minX = x - VIEW_DISTANCE;
            maxX = x + VIEW_DISTANCE;
            minZ = z - VIEW_DISTANCE;
            maxZ = z + VIEW_DISTANCE;
        } else {
            int frontX = x + facing.getStepX() * VIEW_DISTANCE;
            int frontZ = z + facing.getStepZ() * VIEW_DISTANCE;
            minX = Math.min(x, frontX);
            maxX = Math.max(x, frontX);
            minZ = Math.min(z, frontZ);
            maxZ = Math.max(z, frontZ);
            if (facing.getStepX() != 0) {
                minZ -= VIEW_HALF_WIDTH;
                maxZ += VIEW_HALF_WIDTH;
                minX = Math.min(minX, x - facing.getStepX() * BEHIND_MARGIN);
                maxX = Math.max(maxX, x - facing.getStepX() * BEHIND_MARGIN);
            } else {
                minX -= VIEW_HALF_WIDTH;
                maxX += VIEW_HALF_WIDTH;
                minZ = Math.min(minZ, z - facing.getStepZ() * BEHIND_MARGIN);
                maxZ = Math.max(maxZ, z - facing.getStepZ() * BEHIND_MARGIN);
            }
        }

        minX = Math.max(minX, (int) Math.floor(area.minX));
        maxX = Math.min(maxX, (int) Math.floor(area.maxX));
        minZ = Math.max(minZ, (int) Math.floor(area.minZ));
        maxZ = Math.min(maxZ, (int) Math.floor(area.maxZ));
        if (minX > maxX || minZ > maxZ) {
            return;
        }
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                out.add(ChunkPos.asLong(cx, cz));
                if (out.size() >= MAX_PINNED_CHUNKS) {
                    return;
                }
            }
        }
    }

}
