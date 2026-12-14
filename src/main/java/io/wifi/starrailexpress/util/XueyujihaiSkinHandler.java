package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 血狱棘骸（传承枪皮）服务端处理器。
 *
 * <p>只负责两件服务端能决定的事：
 * <ul>
 *     <li>皮肤判定：兼容物品栈 {@code SKIN} 组件与玩家装备系统两种来源；</li>
 *     <li>击杀特效：向击杀者发送一条 {@link CustomParticleS2CPayload}，形状由客户端
 *         {@code XueyujihaiKillFx} 生成（不新增网络包，也不在服务端循环发包）。</li>
 * </ul>
 *
 * <p>本类不得引用任何客户端类，保证专用服务端可加载。
 */
public final class XueyujihaiSkinHandler {

    private XueyujihaiSkinHandler() {
    }

    /** 皮肤 ID（与 SRESkinRegistry / CS2SkinInfo / 素材文件名完全一致）。 */
    public static final String SKIN_ID = "revolver_xueyujihai";

    /** 客户端自定义击杀特效 id：服务端发 id，客户端按 id 摆形状。 */
    public static final ResourceLocation KILL_FX_ID = SRE.id("xueyujihai_kill");

    /**
     * 玩家当前手持物是否装备了血狱棘骸。
     *
     * <p>与圣宣/坚守者同款判定：物品栈组件优先，其次按物品皮肤类型查询玩家装备数据，
     * 因为 sheriff_revolver / standard_revolver / desert_eagle 等枪械的皮肤类型都是 "revolver"。
     */
    public static boolean hasSkinEquipped(Player player, ItemStack itemStack) {
        if (player == null || itemStack == null || itemStack.isEmpty()) {
            return false;
        }
        // 1. 物品栈显式携带皮肤组件（指令/创造模式设置）
        String compSkin = itemStack.get(SREDataComponentTypes.SKIN);
        if (SKIN_ID.equals(compSkin)) {
            return true;
        }
        // 2. 取皮肤类型；没有 SkinableItem 载体的物品退回注册路径
        String skinType;
        if (itemStack.getItem() instanceof SkinableItem skinable && skinable.getItemSkinType() != null) {
            skinType = skinable.getItemSkinType();
        } else {
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(itemStack.getItem());
            skinType = key == null ? "" : key.getPath();
        }
        // 3. 按皮肤类型实时查询玩家装备数据（权威来源，避免过期组件导致特效失效）
        String equipped = PlayerEconomyManager.getEquippedSkinForItemType(player, skinType);
        boolean result = SKIN_ID.equals(equipped);
        if (player instanceof ServerPlayer serverPlayer) {
            SRE.LOGGER.info("[XueyuShoot] player={} item={} type={} comp={} equipped={} -> {}",
                    serverPlayer.getName().getString(),
                    BuiltInRegistries.ITEM.getKey(itemStack.getItem()),
                    skinType, compSkin, equipped, result);
        }
        return result;
    }

    /**
     * 血狱棘骸专属枪声：命中玩家与空枪（未命中）使用完全同一个声音，且仅射击者本人能听到。
     *
     * <p>用 {@link ClientboundSoundPacket} 直接发给射击者，避免 {@code level.playSound}
     * 把专属枪声广播给周围所有人（其它玩家应听到普通枪声，由调用方另行广播）。
     * 做法与圣宣皮肤一致。
     */
    public static void playShootSound(ServerPlayer shooter) {
        float pitch = 1.0F + shooter.getRandom().nextFloat() * 0.04F - 0.02F;
        shooter.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.ITEM_REVOLVER_XUEYU_SHOOT),
                SoundSource.PLAYERS, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                4.0F, pitch, shooter.getRandom().nextLong()));
    }

    /**
     * 枪杀玩家后向击杀者发送击杀特效。
     *
     * <p>只发给击杀者本人，与星光/恶魔之刃/猩红之爪的击杀特效口径一致；
     * 位置取受害者身体中心，客户端按该原点长出「血狱棘笼」。
     */
    public static void sendKillFx(ServerPlayer killer, LivingEntity victim) {
        if (killer == null || victim == null) {
            return;
        }
        Vec3 center = victim.position().add(0.0D, victim.getBbHeight() * 0.5D, 0.0D);
        CustomParticleS2CPayload payload = new CustomParticleS2CPayload(List.of(
                CustomParticleS2CPayload.Entry.at(KILL_FX_ID,
                        center.x, center.y, center.z, 0)));
        PacketTracker.sendToClient(killer, payload);
    }
}
