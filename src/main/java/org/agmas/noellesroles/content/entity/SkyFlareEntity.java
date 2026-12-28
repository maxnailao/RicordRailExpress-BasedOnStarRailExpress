package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 信号枪的照明弹。服务端负责飞行、悬停与发光判定，客户端只显示光球和地形光照。 */
public final class SkyFlareEntity extends Entity {
    public static final int RADIUS = 35;
    private static final double SPEED = 7.0 / 20;
    private static final int HEIGHT = 25;
    private static final int MAX_FLIGHT = 10 * 20;
    private static final int DURATION = 30 * 20;
    private static final int PULSE_INTERVAL = 5 * 20;
    private static final int GLOW_TICKS = 2 * 20;
    private static final EntityDataAccessor<Boolean> LIT =
            SynchedEntityData.defineId(SkyFlareEntity.class, EntityDataSerializers.BOOLEAN);

    private Vec3 step = Vec3.ZERO;
    private int litTicks;

    public SkyFlareEntity(EntityType<?> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public void launch(Vec3 origin, Vec3 direction) {
        setPos(origin);
        step = direction.normalize().scale(SPEED);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LIT, false);
    }

    public boolean isLit() {
        return entityData.get(LIT);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (!isLit()) {
            fly();
            if (!isLit()) return;
        }
        if (litTicks >= DURATION) {
            discard();
            return;
        }
        if (litTicks++ % PULSE_INTERVAL == 0) {
            for (ServerPlayer player : level.players()) {
                Vec3 eyes = player.getEyePosition();
                if (position().distanceToSqr(eyes) <= RADIUS * RADIUS
                        && GameUtils.isPlayerAliveAndSurvival(player)
                        && clip(position(), eyes).getType() == HitResult.Type.MISS) {
                    player.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0, false, false, true));
                }
            }
        }
    }

    private void fly() {
        Vec3 next = position().add(step);
        HitResult hit = clip(position(), next);
        boolean blocked = hit.getType() != HitResult.Type.MISS;
        if (blocked) next = hit.getLocation().subtract(step.scale(1.0E-5));

        // 只沿弹体正下方找实际地面，不能用最高方块（屋顶）或发射者的初始高度。
        if (step.y > 0) {
            double targetY = hoverHeight(next);
            if (next.y >= targetY) {
                // 斜射跨过台阶或屋檐时，插值点下方可能仍是更高的地面。
                Vec3 hover = next;
                if (targetY > getY()) {
                    Vec3 candidate = next.add(step.scale((targetY - next.y) / step.y));
                    if (candidate.y + 1.0E-7 >= hoverHeight(candidate)) hover = candidate;
                }
                setPos(hover);
                entityData.set(LIT, true);
                return;
            }
        }
        setPos(next);
        if (blocked || tickCount >= MAX_FLIGHT) discard();
    }

    private double hoverHeight(Vec3 point) {
        HitResult ground = clip(point, new Vec3(point.x, level().getMinBuildHeight() - 1, point.z));
        return ground.getType() == HitResult.Type.BLOCK ? ground.getLocation().y + HEIGHT : Double.POSITIVE_INFINITY;
    }

    private HitResult clip(Vec3 from, Vec3 to) {
        return level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }

    // 仅在本局存活，实体类型已禁用落盘。
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
