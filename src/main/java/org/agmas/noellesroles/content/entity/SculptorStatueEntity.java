package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;

import java.util.UUID;

/**
 * 雕刻家雕出来的「雕像假人」。
 *
 * <p>
 * 继承 {@link PuppeteerBodyEntity} 是为了直接复用「假玩家尸体」的既有能力：
 * </p>
 * <ul>
 * <li>玩家模型 + 玩家皮肤（渲染器按 {@code OWNER_UUID} 解析皮肤）；</li>
 * <li>刀目标检测（{@code PuppeteerBodyKnifeTargetMixin}）与刀命中包处理
 * （{@code PuppeteerBodyKnifePayloadMixin}）已经包含 {@code PuppeteerBodyEntity}；</li>
 * <li>玩家会与它发生碰撞，看起来就是一具站立的假人。</li>
 * </ul>
 *
 * <p>
 * 但这里把「被刀命中就死亡 / 通知傀儡师」改写成只播报、不死亡：
 * </p>
 * <ul>
 * <li>不会掉血、不会倒下、不会被任何伤害摧毁；</li>
 * <li>被刀命中时刀正常消耗耐久、进入刀冷却；</li>
 * <li>全服播报「玩家 xxx 用刀 击中了 雕像假人」；</li>
 * <li>不结算击杀奖励（它不是玩家）。</li>
 * </ul>
 *
 * <p>
 * 残局清理由 {@code SculptorRole.registerEvents()} 在开局 / 局末统一 discard；
 * 石料与雕像也都在 {@code EntityClearUtils#clearAllEntities} 的清理范围内。
 * </p>
 */
public class SculptorStatueEntity extends PuppeteerBodyEntity {

    public SculptorStatueEntity(EntityType<? extends SculptorStatueEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        // 阻止 PuppeteerBodyEntity#tick 因为「主人不存在 / 存活超时」自动 discard
        this.setPersistenceRequired();
    }

    /**
     * 只写入渲染用的主人 UUID / 名字，不建立真正的傀儡主从关系。
     * 渲染器会按这个 UUID 找玩家皮肤。
     */
    public void setOwnerSnapshot(UUID ownerUuid, String ownerName) {
        this.setOwnerUuidSnapshot(ownerUuid, ownerName);
    }

    /**
     * 雕像只是「有主人 UUID 的替身」，不参与真正的傀儡主从逻辑。
     * 服务端返回 null，避免难民存档、傀儡师/渡鸦本体结算等把雕像当成真主人的傀儡；
     * 客户端仍返回真实玩家，让渲染器优先拿到缓存中的皮肤（取不到时再走 OwnerUuid 缓存）。
     */
    @Override
    public Player getOwner() {
        return this.level().isClientSide ? super.getOwner() : null;
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide) {
            // 局末 / 大厅里残留的雕像自动消失；区块卸载后再加载时也会在这里清掉
            io.wifi.starrailexpress.cca.SREGameWorldComponent game =
                    io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(this.level());
            if (game == null || !game.isRunning()) {
                this.discard();
                return;
            }
        }
        super.tick();
        if (!this.level().isClientSide) {
            this.setDeltaMovement(0.0D, 0.0D, 0.0D);
            this.fallDistance = 0.0F;
        }
    }

    /**
     * 刀命中入口：只播报、不死亡。
     *
     * <p>
     * {@code PuppeteerBodyKnifePayloadMixin} 对傀儡本体调用时传入的是
     * {@link GameConstants.DeathReasons#PUPPETEER_KNIFE}，枪 / 爆炸则传其他死因。
     * 这里只在刀类死因时播报并消耗刀的耐久，其余伤害静默无效。
     * </p>
     */
    @Override
    public boolean playerHurt(Player attacker, ResourceLocation deathReason) {
        if (this.level().isClientSide || attacker == null) {
            return false;
        }
        boolean knifeHit = deathReason != null
                && (GameConstants.DeathReasons.KNIFE.equals(deathReason)
                        || GameConstants.DeathReasons.PUPPETEER_KNIFE.equals(deathReason)
                        || deathReason.getPath().contains("knife")
                        || deathReason.getPath().contains("cutlass"));
        if (!knifeHit) {
            return false;
        }

        ItemStack knife = attacker.getMainHandItem();
        boolean durabilityKnife = KillerKnifeDurability.isDurabilityModeEnabled(this.level())
                && KillerKnifeDurability.isMarkedKnife(knife);
        if (durabilityKnife && KillerKnifeDurability.isDepleted(knife)) {
            attacker.displayClientMessage(
                    Component.translatable("message.sre.knife.depleted")
                            .withStyle(ChatFormatting.DARK_RED),
                    true);
            return false;
        }

        broadcastKnifeHit(attacker);

        if (durabilityKnife && attacker instanceof ServerPlayer serverPlayer
                && KillerKnifeDurability.consumeOne(knife, serverPlayer)) {
            attacker.displayClientMessage(
                    Component.translatable("message.sre.knife.broken")
                            .withStyle(ChatFormatting.DARK_RED),
                    true);
        }
        return true;
    }

    private void broadcastKnifeHit(Player attacker) {
        if (!(this.level() instanceof ServerLevel serverLevel) || serverLevel.getServer() == null) {
            return;
        }
        Component message = Component.translatable("message.noellesroles.sculptor.statue_hit",
                attacker.getDisplayName());
        // 走模组的事件播报栏（BroadcasterHud），而不是聊天栏系统消息
        BroadcastMessageS2CPacket packet = new BroadcastMessageS2CPacket(message);
        for (ServerPlayer player : serverLevel.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** 雕像不会被任何直接伤害摧毁（刀命中走 playerHurt 的专用分支）。 */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public void kill() {
        // 雕像不会被 /kill 或任何外部逻辑直接抹除，只能由局末清理 discard
    }

    @Override
    public void die(DamageSource source) {
        // 同上
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        // 雕像固定不动
    }

    @Override
    public void knockback(double strength, double x, double z) {
        // 雕像固定不动
    }
}
