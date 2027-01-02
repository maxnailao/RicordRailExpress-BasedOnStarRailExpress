package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.game.GameConstants;
import org.agmas.noellesroles.init.ModItems;

public class ThrowingKnifeEntity extends AbstractArrow {

    private ItemStack it = null;

    public ThrowingKnifeEntity(EntityType<? extends AbstractArrow> entityType, Level level) {
        super(entityType, level);
        it = ModItems.THROWING_KNIFE.getDefaultInstance();
        this.setNoGravity(true);
    }

    public ThrowingKnifeEntity(EntityType<? extends AbstractArrow> entityType, LivingEntity livingEntity, Level level,
            ItemStack itemStack) {
        super(entityType, livingEntity, level, itemStack, null);
        it = itemStack.copy();
        this.setNoGravity(true);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && Math.random() < 0.2) {
            level().addParticle(ParticleTypes.CRIT, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
        }
        if (this.tickCount > 20 * 8) {
            this.remove(RemovalReason.DISCARDED);

        }
    }

    @Override
    protected void onHitEntity(EntityHitResult entityHitResult) {
        if (entityHitResult.getEntity() instanceof SculptorStatueEntity statue && it != null
                && it.is(ModItems.THROWING_KNIFE) && getOwner() instanceof ServerPlayer owner
                && statue.playerHurt(owner, GameConstants.DeathReasons.THROWING_KNIFE)) {
            discard();
            return;
        }
        // 密客无人机：飞刀/手里剑命中即击落，且不再走 super 的普通弹射物伤害
        if (entityHitResult.getEntity() instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone) {
            if (getOwner() instanceof ServerPlayer owner && drone.destroyByPlayer(owner)) {
                Vec3 location = entityHitResult.getLocation();
                owner.serverLevel().sendParticles(ParticleTypes.CRIT, location.x, location.y + 0.5, location.z,
                        10, 0.3, 0.3, 0.3, 0.15);
                owner.serverLevel().playSound(null, location.x, location.y, location.z,
                        SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
            this.remove(RemovalReason.KILLED);
            return;
        }
        // 雪原猎手无线电雷达：飞刀/手里剑命中即摧毁
        if (entityHitResult.getEntity() instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
            radar.destroyByAttack(getOwner());
            this.remove(RemovalReason.KILLED);
            return;
        }
        super.onHitEntity(entityHitResult);
        if (getOwner() == null)
            return;
        if (entityHitResult.getEntity() instanceof ServerPlayer serverPlayer) {
            if (!serverPlayer.getUUID().equals(getOwner().getUUID())) {
                Vec3 location = entityHitResult.getLocation();
                ServerLevel serverLevel = serverPlayer.serverLevel();
                serverLevel.sendParticles(ParticleTypes.CRIT, location.x, location.y + 1.25f, location.z, 10, 0.3, 0.3,
                        0.3, 0.15);
                serverLevel.players().forEach(player -> {
                    serverLevel.playSound(player, location.x, location.y, location.z, SoundEvents.CHAIN_HIT,
                            SoundSource.PLAYERS, 1.0f, 1.0f);
                });
                ResourceLocation deathReason = it == null || it.isEmpty()
                        ? GameConstants.DeathReasons.THROWING_KNIFE
                        : BuiltInRegistries.ITEM.getKey(it.getItem());
                GameUtils.killPlayer(serverPlayer, true, (ServerPlayer) getOwner(),
                        deathReason);
                this.remove(RemovalReason.KILLED);
            }
        }
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return ModItems.THROWING_KNIFE.getDefaultInstance();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag compoundTag) {
        super.addAdditionalSaveData(compoundTag);
    }
    // @Override
    // protected Item getDefaultItem() {
    // return ModItems.THROWING_KNIFE;
    // }
}
