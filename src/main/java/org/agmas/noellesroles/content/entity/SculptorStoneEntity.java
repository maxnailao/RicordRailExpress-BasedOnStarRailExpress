package org.agmas.noellesroles.content.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.SculptorRole;

/**
 * 雕刻家放在地上的「未雕刻石料」。
 *
 * <p>
 * 外观是两格高的石头（渲染器叠两块原版石头模型），没有重力、不会被摧毁。
 * 手持雕刻工具右键它时，服务端会下发打开雕刻选人界面的包。
 * </p>
 */
public class SculptorStoneEntity extends Entity {

    public SculptorStoneEntity(EntityType<? extends SculptorStoneEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide) {
            // 局末 / 大厅里残留的石料自动消失；区块卸载后再加载时也会在这里清掉
            io.wifi.starrailexpress.cca.SREGameWorldComponent game =
                    io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(this.level());
            if (game == null || !game.isRunning()) {
                this.discard();
                return;
            }
        }
        super.tick();
        // 石头放在地上后就不再移动，避免被流体 / 活塞 / 爆炸推动
        this.setDeltaMovement(Vec3.ZERO);
    }

    /** 保留雕刻工具的选取范围，玩家可以直接穿过石料。 */
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        // 石料固定不动
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void kill() {
        // 石料不会被 /kill 或外部逻辑直接抹除，只能由局末清理 discard
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        boolean hasTool = player.getItemInHand(hand).is(org.agmas.noellesroles.init.ModItems.SCULPTOR_TOOL)
                || player.getMainHandItem().is(org.agmas.noellesroles.init.ModItems.SCULPTOR_TOOL)
                || player.getOffhandItem().is(org.agmas.noellesroles.init.ModItems.SCULPTOR_TOOL);
        if (!hasTool) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide && player instanceof ServerPlayer serverPlayer) {
            SculptorRole.openCarveScreen(serverPlayer, this);
        }
        return InteractionResult.SUCCESS;
    }
}
