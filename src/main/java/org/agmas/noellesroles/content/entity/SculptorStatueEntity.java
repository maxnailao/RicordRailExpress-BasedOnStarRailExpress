package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.SculptorRole;

import java.util.UUID;

/**
 * 雕像假人复用傀儡的外观和武器命中判定。皮肤 UUID 仅供渲染，受击消息只发给雕刻者。
 * 一次有效刀击或枪击即移除假人，不进入玩家死亡或傀儡本体的结算流程。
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
        if (level() instanceof ServerLevel level && (!SREGameWorldComponent.KEY.get(level).isRunning()
                || SculptorRole.statueCreator(level, getUUID()) == null)) {
            // 上一局卸载的区块可能在本局才重新加载。
            discard();
            return;
        }
        super.tick();
        if (!this.level().isClientSide) {
            this.setDeltaMovement(0.0D, 0.0D, 0.0D);
            this.fallDistance = 0.0F;
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && level() instanceof ServerLevel level) {
            SculptorRole.forgetStatue(level, getUUID());
        }
        super.remove(reason);
    }

    /** 独立枪械在各自的射击流程中处理弹药和冷却，这里只判定射程与假人命中。 */
    public static boolean destroyByGun(Entity target, Player shooter, double range) {
        return target instanceof SculptorStatueEntity statue && statue.distanceToSqr(shooter) <= range * range
                && statue.playerHurt(shooter, GameConstants.DeathReasons.PUPPETEER_GUN);
    }

    @Override
    public boolean playerHurt(Player attacker, ResourceLocation deathReason) {
        if (!(level() instanceof ServerLevel level) || isRemoved() || attacker == null
                || attacker.level() != level || deathReason == null) {
            return false;
        }
        String path = deathReason.getPath();
        boolean gunHit = GameConstants.DeathReasons.PUPPETEER_GUN.equals(deathReason)
                || GameConstants.DeathReasons.GUN_SHOT.equals(deathReason) || path.equals("gun_puppeteer_body");
        if (!gunHit) {
            if (!path.contains("knife") && !path.contains("cutlass")) {
                return false;
            }
            // 飞刀发射后攻击者可能已切换物品。
            if (!GameConstants.DeathReasons.THROWING_KNIFE.equals(deathReason) && !consumeKnifeUse(attacker)) {
                return false;
            }
        }

        UUID creator = SculptorRole.statueCreator(level, getUUID());
        discard();
        if (creator != null && level.getPlayerByUUID(creator) instanceof ServerPlayer sculptor
                && SculptorRole.isSculptor(sculptor)) {
            Component message = Component.translatable(gunHit ? "message.noellesroles.sculptor.statue_shot"
                    : "message.noellesroles.sculptor.statue_hit", attacker.getDisplayName());
            ServerPlayNetworking.send(sculptor, new BroadcastMessageS2CPacket(message));
        }
        return true;
    }

    private boolean consumeKnifeUse(Player attacker) {
        ItemStack knife = attacker.getMainHandItem();
        if (!(knife.getItem() instanceof KnifeItem) || attacker.getCooldowns().isOnCooldown(knife.getItem())) {
            return false;
        }
        if (!KillerKnifeDurability.isDurabilityModeEnabled(level()) || !KillerKnifeDurability.isMarkedKnife(knife)) {
            return true;
        }
        if (KillerKnifeDurability.isDepleted(knife)) {
            attacker.displayClientMessage(Component.translatable("message.sre.knife.depleted")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return false;
        }
        if (attacker instanceof ServerPlayer serverPlayer && KillerKnifeDurability.consumeOne(knife, serverPlayer)) {
            attacker.displayClientMessage(Component.translatable("message.sre.knife.broken")
                    .withStyle(ChatFormatting.DARK_RED), true);
        }
        return true;
    }

    /** 武器命中走专用流程，其他伤害不生效。 */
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
        // 仅通过武器命中和对局清理移除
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
