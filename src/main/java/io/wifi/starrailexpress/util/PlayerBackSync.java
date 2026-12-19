package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.data.PlayerEconomyManager;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;

/**
 * 背饰皮肤实体数据同步
 * <p>
 * 与 {@link PlayerHatSync} 相同，背饰没有固定手持物品载体，
 * 通过玩家的 SynchedEntityData 跨客户端实时同步当前装备的背饰皮肤名，
 * 确保其他玩家客户端也能正确渲染背饰（含分骨骼绑定套装）。
 * </p>
 */
public final class PlayerBackSync {

    /** 未装备背饰时的默认值 */
    public static final String DEFAULT = "default";

    public static final EntityDataAccessor<String> EQUIPPED_BACK =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.STRING);

    private PlayerBackSync() {
    }

    /**
     * 强制提前完成类初始化，必须在模组初始化阶段（任何实体构造之前）调用，
     * 防止首次构造玩家时因 SynchedEntityData ID 延迟分配导致数组越界。
     */
    public static void ensureInitialized() {
        if (EQUIPPED_BACK == null) {
            throw new IllegalStateException("PlayerBackSync accessor failed to initialize");
        }
        io.wifi.starrailexpress.SRE.LOGGER.info("[BackSync] EQUIPPED_BACK accessor id = {}",
                EQUIPPED_BACK.id());
    }

    /** 在 Player.defineSynchedData 中注册数据项（通过 Mixin 调用） */
    public static void define(SynchedEntityData.Builder builder) {
        builder.define(EQUIPPED_BACK, DEFAULT);
    }

    /** 读取玩家当前装备的背饰皮肤（客户端/服务端均可用） */
    public static String getBack(Player player) {
        return player.getEntityData().get(EQUIPPED_BACK);
    }

    /** 服务端设置玩家装备的背饰皮肤，自动同步给所有追踪客户端 */
    public static void setBack(Player player, String backSkin) {
        if (player.level().isClientSide()) {
            return;
        }
        String value = backSkin == null || backSkin.isBlank() ? DEFAULT : backSkin;
        player.getEntityData().set(EQUIPPED_BACK, value);
        io.wifi.starrailexpress.SRE.LOGGER.info("[BackSync] setBack {} -> {} (clientSide={})",
                player.getName().getString(), value, player.level().isClientSide());
    }

    /**
     * 当装备皮肤类型为背饰时同步实体数据。
     * 供 ItemSkinManager.setEquippedSkinForItemType 统一调用。
     */
    public static void onSkinEquipped(Player player, String itemTypeName, String skinName) {
        if (!ItemSkinManager.SkinTypes.BACK.equals(PlayerEconomyManager.normalizeItemName(itemTypeName))) {
            return;
        }
        setBack(player, skinName);
    }
}
