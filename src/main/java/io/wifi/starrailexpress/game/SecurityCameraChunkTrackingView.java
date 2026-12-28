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

import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

import java.util.Set;
import java.util.function.Consumer;

/**
 * 把「原区块追踪视图」与「监控摄像头视野区块」合并后的视图。
 * 服务端据此把摄像头区块也纳入指定玩家的区块追踪集合，从而推送给客户端渲染。
 */
public class SecurityCameraChunkTrackingView implements ChunkTrackingView {

    private final ChunkTrackingView delegate;
    private final Set<ChunkPos> extra;

    public SecurityCameraChunkTrackingView(ChunkTrackingView delegate, Set<ChunkPos> extra) {
        this.delegate = delegate;
        this.extra = extra;
    }

    /** 并入摄像头区块之前的原始视图，用于退出监控时精确还原。 */
    public ChunkTrackingView delegate() {
        return this.delegate;
    }

    public SecurityCameraChunkTrackingView withDelegate(ChunkTrackingView base) {
        return new SecurityCameraChunkTrackingView(base, extra);
    }

    /**
     * 原版 difference 只会为两个 Positioned 视图计算差集，遇到包装视图会先卸载全部旧区块。
     * 进入、切换和退出监控时，若本体视野不变，只需检查两边额外的区块。
     * 本体移动或视距改变时保留原有流程，让客户端在本地与远端缓存之间重新分配区块。
     */
    public static boolean applyCameraDifference(ChunkTrackingView previous, ChunkTrackingView next,
            Consumer<ChunkPos> add, Consumer<ChunkPos> remove) {
        var before = previous instanceof SecurityCameraChunkTrackingView view ? view : null;
        var after = next instanceof SecurityCameraChunkTrackingView view ? view : null;
        if (before == null && after == null) {
            return false;
        }
        ChunkTrackingView oldBase = before == null ? previous : before.delegate;
        ChunkTrackingView newBase = after == null ? next : after.delegate;
        if (!oldBase.equals(newBase)) {
            return false;
        }
        if (before != null) {
            for (ChunkPos pos : before.extra) {
                if (!next.contains(pos)) {
                    remove.accept(pos);
                }
            }
        }
        if (after != null) {
            for (ChunkPos pos : after.extra) {
                if (!previous.contains(pos)) {
                    add.accept(pos);
                }
            }
        }
        return true;
    }

    @Override
    public boolean contains(int x, int z, boolean boundaryOnly) {
        if (this.delegate.contains(x, z, boundaryOnly)) {
            return true;
        }
        return this.extra.contains(new ChunkPos(x, z));
    }

    @Override
    public void forEach(Consumer<ChunkPos> consumer) {
        this.delegate.forEach(consumer);
        for (ChunkPos chunkPos : this.extra) {
            if (!delegate.contains(chunkPos)) {
                consumer.accept(chunkPos);
            }
        }
    }
}
