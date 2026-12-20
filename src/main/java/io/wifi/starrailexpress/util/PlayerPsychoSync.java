package io.wifi.starrailexpress.util;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;

/**
 * 自定义疯魔状态的实体数据同步。
 * <p>
 * 寻血猎犬的「狂野猎人」是独立于 {@code SREPlayerPsychoComponent} 的自定义疯魔，
 * 不占用 {@code psychoTicks}；而玩家身上的药水效果只会同步给本人客户端。
 * 为了让所有客户端都能看到其疯魔皮肤（渲染层需要跨端读取），
 * 这里用玩家的 {@link SynchedEntityData} 广播一个布尔标记。
 * </p>
 */
public final class PlayerPsychoSync {

    public static final EntityDataAccessor<Boolean> BLOODHOUND_FRENZY =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);

    private PlayerPsychoSync() {
    }

    /** 强制提前完成类初始化，必须在模组初始化阶段（任何实体构造之前）调用。 */
    public static void ensureInitialized() {
        if (BLOODHOUND_FRENZY == null) {
            throw new IllegalStateException("PlayerPsychoSync accessor failed to initialize");
        }
    }

    /** 在 Player.defineSynchedData 中注册数据项（通过 Mixin 调用） */
    public static void define(SynchedEntityData.Builder builder) {
        builder.define(BLOODHOUND_FRENZY, false);
    }

    /** 玩家当前是否处于寻血猎犬「狂野猎人」疯魔状态（客户端/服务端均可用） */
    public static boolean isBloodhoundFrenzy(Player player) {
        return player != null && Boolean.TRUE.equals(player.getEntityData().get(BLOODHOUND_FRENZY));
    }

    /** 服务端设置寻血猎犬狂野猎人状态，自动同步给所有追踪客户端 */
    public static void setBloodhoundFrenzy(Player player, boolean active) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        player.getEntityData().set(BLOODHOUND_FRENZY, active);
    }
}
