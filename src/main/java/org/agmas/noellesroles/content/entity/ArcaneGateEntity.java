package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.ModRoles;

/** 两端分别由原版实体追踪同步，穿越判定统一由施法者处理。 */
public final class ArcaneGateEntity extends Entity {
    public static final float RADIUS = 1.1f;
    private ServerPlayer owner;
    private long expiry;

    public ArcaneGateEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public ArcaneGateEntity(ServerPlayer owner, Vec3 feet, long expiry) {
        this(ModEntities.ARCANE_GATE, owner.level());
        this.owner = owner;
        this.expiry = expiry;
        moveTo(feet.x, feet.y, feet.z, owner.getYRot(), 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        var game = SREGameWorldComponent.KEY.get(level());
        if (owner == null || owner.isRemoved() || owner.level() != level() || !game.isRunning()
                || !game.isRole(owner, ModRoles.QIYIDAZHUAN) || !GameUtils.isPlayerAliveAndSurvival(owner)
                || level().getGameTime() >= expiry) discard();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
