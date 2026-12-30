package org.agmas.noellesroles.game.roles.innocence.dagou;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.disguise.EntityDisguiseState;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.TraitorAndModifiers;

import java.util.UUID;

public final class DogRoleData extends SimpleRoleData {
    private static final int FLIGHT = 6, DOWN = 60, BITE = 300;
    private EntityDisguiseState appearance;
    private Vec3 origin, direction;
    private int flightTick;
    private ServerPlayer bitten;
    private MobEffectInstance slow;
    private Vec3 offset;
    private long releaseAt;

    public DogRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public void init() {
        if (!(player instanceof ServerPlayer sp)) return;
        var tasks = SREPlayerTaskComponent.KEY.get(sp);
        if (tasks.tasks.keySet().stream().anyMatch(t -> t != SREPlayerTaskComponent.Task.EAT)) tasks.init();
        ensureDog(sp);
    }

    private void ensureDog(ServerPlayer sp) {
        // 转职也可能带入素食主义者；临时变形结束后再恢复犬形。
        var modifiers = WorldModifierComponent.KEY.get(sp.level());
        if (modifiers.isModifier(sp, TraitorAndModifiers.VEGETARIAN)) {
            modifiers.removeModifier(sp, TraitorAndModifiers.VEGETARIAN);
        }
        if (EntityDisguise.isDisguised(sp)) return;
        var tag = new CompoundTag();
        tag.putUUID("Owner", sp.getUUID());
        tag.putByte("CollarColor", (byte) 14);
        if (EntityDisguise.disguise(sp, EntityType.WOLF, tag, 0, p -> !DogRole.isDog(p))) {
            appearance = EntityDisguise.get(sp);
        }
    }

    private static boolean alive(ServerPlayer sp) {
        return !sp.isRemoved() && sp.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)
                && SREGameWorldComponent.getInstance(sp).getRole(sp) != null;
    }

    private boolean canAct(ServerPlayer sp) {
        return DogRole.isDog(sp) && alive(sp) && SREGameWorldComponent.getInstance(sp).isSkillAvailable
                && !sp.hasEffect(ModEffects.SKILL_BANED) && !sp.hasEffect(ModEffects.SAFE_TIME)
                && !sp.hasEffect(ModEffects.DOG_DOWN);
    }

    public boolean bark() {
        if (!(player instanceof ServerPlayer sp) || !canAct(sp)) return false;
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                NRSounds.DOG_BARK, SoundSource.PLAYERS, 1f, 1f);
        return true;
    }

    private boolean canMove(ServerPlayer sp) {
        return canAct(sp) && bitten == null && origin == null && !sp.isPassenger()
                && !sp.hasEffect(ModEffects.MOVE_BANED);
    }

    public boolean pounce() {
        if (!(player instanceof ServerPlayer sp) || !canMove(sp)) return false;
        origin = sp.position();
        direction = Vec3.directionFromRotation(0, sp.getYRot());
        flightTick = 0;
        return true;
    }

    /** 在六个游戏刻内沿抛物线移动，逐段检查碰撞，低天花板下压低弧线。 */
    private void fly(ServerPlayer dog) {
        double t = ++flightTick / (double) FLIGHT;
        Vec3 start = dog.position();
        Vec3 next = origin.add(direction.scale(3 * t)).add(0, 1.8 * t * (1 - t), 0);
        if (start.distanceToSqr(next) > 2 || dog.hasEffect(ModEffects.MOVE_BANED)) {
            origin = null;
            return;
        }
        if (!clearPath(dog, next)) {
            next = new Vec3(next.x, Math.min(next.y, start.y), next.z);
            if (!clearPath(dog, next)) {
                origin = null;
                return;
            }
        }
        AABB sweep = dog.getBoundingBox().expandTowards(next.subtract(start)).inflate(.06);
        ServerPlayer hit = null;
        double nearest = Double.MAX_VALUE;
        for (var other : dog.serverLevel().getEntitiesOfClass(ServerPlayer.class, sweep)) {
            if (other == dog || !alive(other) || !dog.hasLineOfSight(other)) continue;
            double distance = dog.distanceToSqr(other);
            if (distance < nearest) {
                hit = other;
                nearest = distance;
            }
        }
        dog.setDeltaMovement(Vec3.ZERO);
        dog.teleportTo(next.x, next.y, next.z);
        if (hit != null) {
            hit.addEffect(new MobEffectInstance(ModEffects.DOG_DOWN, DOWN, 0, false, false, false));
            hit.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, DOWN, 0, false, false, false));
            hit.setPose(Pose.SWIMMING);
            hit.setDeltaMovement(0, hit.getDeltaMovement().y, 0);
            hit.hurtMarked = true;
            origin = null;
        } else if (flightTick >= FLIGHT) {
            origin = null;
        }
    }

    private static boolean clearPath(ServerPlayer sp, Vec3 next) {
        var sweep = sp.getBoundingBox().expandTowards(next.subtract(sp.position()));
        return sp.level().getWorldBorder().isWithinBounds(sweep) && sp.level().noCollision(sp, sweep);
    }

    public boolean bite(UUID targetId) {
        if (!(player instanceof ServerPlayer sp) || !canMove(sp)) return false;
        if (targetId == null || !(sp.serverLevel().getPlayerByUUID(targetId) instanceof ServerPlayer target)
                || target == sp || !alive(target) || !sp.hasLineOfSight(target)
                || target.getBoundingBox().inflate(.1).clip(sp.getEyePosition(),
                        sp.getEyePosition().add(sp.getLookAngle().scale(3))).isEmpty()) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.dagou.aim"), true);
            return false;
        }
        Vec3 side = sp.position().subtract(target.position()).multiply(1, 0, 1);
        offset = (side.lengthSqr() < .001 ? Vec3.directionFromRotation(0, sp.getYRot()).scale(-1)
                : side.normalize()).scale(.68);
        if (!follow(sp, target)) return false;
        sp.addEffect(new MobEffectInstance(ModEffects.DOG_GRIP, BITE, 0, false, false, false));
        bitten = target;
        releaseAt = sp.level().getGameTime() + BITE;
        slow = new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BITE, 1, false, false, true);
        target.addEffect(slow);
        target.displayClientMessage(Component.translatable("message.noellesroles.dagou.bitten"), true);
        return true;
    }

    /** 保持犬头朝向脚边。靠墙时尝试绕到侧面，不能放置时松口。 */
    private boolean follow(ServerPlayer sp, ServerPlayer target) {
        for (int i = 0; i < 5; i++) {
            Vec3 side = i == 4 ? Vec3.ZERO : offset.yRot(i * (float) (Math.PI / 2));
            Vec3 next = target.position().add(side);
            AABB box = sp.getBoundingBox().move(next.subtract(sp.position()));
            if (!sp.level().getWorldBorder().isWithinBounds(box) || !sp.level().noCollision(sp, box)) continue;
            if (bitten == null && !clearPath(sp, next)) continue;
            if (i < 4) offset = side;
            sp.setDeltaMovement(Vec3.ZERO);
            if (next.distanceToSqr(sp.position()) > .0001) {
                float yaw = (float) Math.toDegrees(Math.atan2(offset.x, -offset.z));
                sp.connection.teleport(next.x, next.y, next.z, yaw, 10);
            }
            sp.fallDistance = 0;
            return true;
        }
        return false;
    }

    private void release() {
        if (bitten != null && bitten.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == slow
                && slow.getAmplifier() == 1 && slow.getDuration() <= BITE && !slow.isInfiniteDuration()) {
            bitten.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        if (bitten != null) player.removeEffect(ModEffects.DOG_GRIP);
        bitten = null;
        slow = null;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        if (!DogRole.isDog(sp) || !alive(sp)) {
            clear();
            return;
        }
        if (sp.tickCount % 10 == 0) ensureDog(sp);
        if (origin != null) fly(sp);
        if (bitten != null && (sp.level().getGameTime() >= releaseAt || !alive(bitten)
                || !sp.hasEffect(ModEffects.DOG_GRIP) || bitten.level() != sp.level() || sp.hasEffect(ModEffects.DOG_DOWN) || !follow(sp, bitten))) {
            release();
        }
    }

    @Override
    public void clear() {
        origin = null;
        release();
        if (player instanceof ServerPlayer sp && appearance != null && EntityDisguise.get(sp) == appearance) {
            EntityDisguise.clear(sp);
        }
        appearance = null;
    }

    // 外观、姿态、移动和药水由现有同步机制下发。
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
