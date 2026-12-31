package io.wifi.starrailexpress.client.render.entity;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

/**
 * 饰品（头饰 / 背饰 / 企鹅身体 / 头戴玩偶）客户端渲染可见性与轮廓隔离工具。
 * <ul>
 *     <li>响应仓库 / 设置中的「饰品显示」三态切换：隐藏 / 只显示自己 / 显示全部；</li>
 *     <li>开启直觉时跳过除本地玩家以外所有玩家的饰品渲染，减少顶点数与绘制调用以提升帧数；</li>
 *     <li>自动剥离 {@link OutlineBufferSource}，保证直觉或任何透视高亮下只描绘玩家本体轮廓，不产生饰品轮廓。</li>
 * </ul>
 */
public final class CosmeticVisibility {

    private static long cachedGameTime = Long.MIN_VALUE;
    private static boolean cachedInstinctToggle = false;
    private static boolean cachedInstinctActive = false;

    private CosmeticVisibility() {
    }

    public static boolean isLocalPlayer(@Nullable Entity entity) {
        if (entity == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null && entity == mc.player;
    }

    /**
     * 按游戏 tick 缓存 {@link SREClient#isInstinctEnabled()}，按键切换状态变化时同帧立刻刷新，
     * 避免每帧为每个玩家的每个饰品层重复扫描世界实体与雾区。
     */
    public static boolean isInstinctActiveCached() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            return false;
        }
        long gt = mc.level.getGameTime();
        boolean toggle = SREClient.isInstinctToggleEnabled;
        if (gt != cachedGameTime || toggle != cachedInstinctToggle) {
            cachedGameTime = gt;
            cachedInstinctToggle = toggle;
            cachedInstinctActive = SREClient.isInstinctEnabled();
        }
        return cachedInstinctActive;
    }

    /**
     * 判断玩家是否处于需要隐藏身份特征的外观状态（如渡鸦狩猎变成小黑人、或携带伪装药水效果）。
     * 处于此类状态时必须隐藏全部头饰、背饰、披风等装饰，防止凭饰品直接认出本体身份。
     */
    public static boolean isIdentityMaskedForm(@Nullable Entity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        try {
            if (RoleUtils.isPlayerTheJob(player, ModRoles.RAVEN)) {
                var raven = ModComponents.RAVEN.maybeGet(player).orElse(null);
                if (raven != null && raven.isHunting()) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return player.hasEffect(ModEffects.DISGUISE);
    }

    /**
     * 判断当前帧是否应为该实体渲染饰品。
     *
     * @param entity             渲染目标实体
     * @param hasPreviewOverride 是否处于仓库 / 图鉴 3D 预览舱的本地覆盖渲染
     */
    public static boolean shouldRenderCosmetic(@Nullable Entity entity, boolean hasPreviewOverride) {
        if (entity == null) {
            return false;
        }
        boolean local = isLocalPlayer(entity);
        if (hasPreviewOverride && local) {
            return true;
        }
        // 渡鸦狩猎（小黑人）及伪装效果期间强制隐藏全部饰品，防止通过饰品暴露身份
        if (isIdentityMaskedForm(entity)) {
            return false;
        }
        // 开启直觉时隐藏除自己以外所有玩家的饰品（优化渲染提帧 + 绝不产生饰品轮廓）
        if (!local && isInstinctActiveCached()) {
            return false;
        }
        SREClientConfig cfg = SREClientConfig.instance();
        if (cfg == null) {
            return true;
        }
        return switch (cfg.getCosmeticDisplayMode()) {
            case HIDE -> false;
            case SELF_ONLY -> local;
            case ALL -> true;
        };
    }

    /**
     * 若当前 {@code bufferSource} 为轮廓包装缓冲（{@link OutlineBufferSource}），
     * 改用底层常规 {@link MultiBufferSource.BufferSource} 渲染饰品，
     * 使饰品本体正常可见，但绝不会写入实体描边轮廓缓冲。
     */
    public static MultiBufferSource unwrapOutlineBuffer(MultiBufferSource bufferSource) {
        if (bufferSource instanceof OutlineBufferSource) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.renderBuffers() != null) {
                return mc.renderBuffers().bufferSource();
            }
        }
        return bufferSource;
    }
}
