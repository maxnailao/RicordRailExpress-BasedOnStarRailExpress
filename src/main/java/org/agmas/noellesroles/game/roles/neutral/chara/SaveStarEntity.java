package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

public final class SaveStarEntity extends Entity implements GunTarget {
    private record Channel(int start, int last) {}
    private final Map<UUID, Channel> channels = new HashMap<>();
    private ServerPlayer owner;

    public SaveStarEntity(EntityType<? extends SaveStarEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    void place(ServerPlayer player) {
        owner = player;
        setPos(player.position());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        var d = CharaRole.data(owner);
        if (d == null || d.star != this || owner.level() != level() || owner.hasDisconnected()
                || !GameUtils.isGameRunning(owner)) {
            if (d != null && d.star == this) d.clearStar();
            else discard();
            return;
        }
        if (d.level >= 13 && tickCount % 8 == 0) owner.serverLevel().sendParticles(
                net.minecraft.core.particles.DustParticleOptions.REDSTONE, getX(), getY() + .6, getZ(), 3, .12, .22, .12, 0);
        channels.values().removeIf(c -> tickCount - c.last > 3);
        if (tickCount % 80 == 0) {
            for (var p : level().players()) {
                if (p instanceof ServerPlayer listener && distanceToSqr(p) <= 64)
                    listener.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                            .22F * (1 - distanceTo(p) / 9), 1.45F);
            }
        }
    }

    private boolean aiming(ServerPlayer p, double range) {
        return !isRemoved() && p != owner && p.level() == level() && CharaRole.active(p)
                && p.distanceToSqr(this) <= range * range && p.hasLineOfSight(this)
                && ProjectileUtil.getHitResultOnViewVector(p, e -> e == this, range)
                instanceof EntityHitResult hit && hit.getEntity() == this;
    }

    void release(ServerPlayer p) {
        channels.remove(p.getUUID());
    }

    void hold(ServerPlayer p) {
        if (p.isSpectator() || !aiming(p, 3)) {
            channels.remove(p.getUUID());
            return;
        }
        var c = channels.computeIfAbsent(p.getUUID(), id -> new Channel(tickCount, tickCount));
        if (tickCount - c.start >= 30) shatter(p);
        else channels.put(p.getUUID(), new Channel(c.start, tickCount));
    }

    @Override public boolean shotByGun(ServerPlayer p) {
        return aiming(p, 200) && shatter(p);
    }

    void warnBreakMethod(ServerPlayer p) {
        if (aiming(p, 3.5)) CharaPackets.hud(p, "star_hold_tip", 0xFFFFDA6A);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    private boolean shatter(ServerPlayer breaker) {
        var d = CharaRole.data(owner);
        if (d == null || d.star != this || isRemoved()) return false;
        var ability = SREAbilityPlayerComponent.KEY.get(owner);
        ability.setCooldown(Math.max(1500, ability.getCooldown()));
        d.restraint.broken(owner, d, breaker);
        owner.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 100, 0));
        owner.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
        d.clearStar();
        CharaReplay.starCorrupt(owner, breaker);
        if (!org.agmas.noellesroles.content.item.HandCuffsItem.hasHandCuff(owner))
            CharaRole.tell(owner, "corrupt");
        CharaRole.sound(owner, CharaSounds.SAVE_CORRUPTED);
        level().playSound(owner, getX(), getY(), getZ(), CharaSounds.SAVE_CORRUPTED, SoundSource.PLAYERS, .72F, 1F);
        if (breaker != null && breaker != owner && !breaker.hasDisconnected() && breaker.distanceToSqr(this) > 144)
            breaker.playNotifySound(CharaSounds.SAVE_CORRUPTED, SoundSource.PLAYERS, .55F, 1F);
        return true;
    }
}
