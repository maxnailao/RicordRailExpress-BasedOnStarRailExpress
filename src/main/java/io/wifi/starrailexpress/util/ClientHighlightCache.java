package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.world.entity.player.Player;

/**
 * 本能透视高亮缓存的清理入口。
 *
 * <p>
 * CCA 组件的 {@code readFromSyncNbt} 有两类调用者：
 * <ul>
 * <li>客户端收到同步包（{@code applySyncPacket}）—— 客户端；</li>
 * <li>{@code TimeRewind} 做时间回溯时的 {@code readFromRewindNbt}（默认实现转调它）
 * —— <b>服务端</b>。亡命徒被击杀后的整局回溯就走这条路径。</li>
 * </ul>
 *
 * <p>
 * 服务端与客户端跑同一份 jar，但专用服务端上没有 {@code SREClient} 依赖的客户端类
 * （Fabric 客户端模块、{@code ModelLoadingPlugin}、{@code Narrator} 等）。
 * 在服务端可达的代码里直接写 {@code SREClient.cachedHighLightMap.clear()} 会让
 * {@code SREClient} 在第一次执行到该行时初始化并抛 {@link NoClassDefFoundError}，
 * 连带把整个 server tick 一起带崩——这正是 2026-12-02 那次「亡命徒被击杀后崩服」
 * 的堆栈（{@code BloodhoundPlayerComponent.readFromSyncNbt} → {@code ModelLoadingPlugin}）。
 *
 * <p>
 * 服务端本来也不需要维护客户端的高亮缓存，因此这里统一做“只在逻辑客户端清理”的判断：
 * 服务端调用是空操作，客户端调用则让高亮在下一帧立刻按最新组件状态重建。
 */
public final class ClientHighlightCache {

    private ClientHighlightCache() {
    }

    /**
     * 若当前处于逻辑客户端，清空本能透视高亮缓存，使下一帧立即重建。
     *
     * @param player 组件所属玩家；为 {@code null} 时什么也不做
     */
    public static void clearOnClient(Player player) {
        if (player == null || player.level() == null || !player.level().isClientSide) {
            return;
        }
        SREClient.cachedHighLightMap.clear();
    }
}
