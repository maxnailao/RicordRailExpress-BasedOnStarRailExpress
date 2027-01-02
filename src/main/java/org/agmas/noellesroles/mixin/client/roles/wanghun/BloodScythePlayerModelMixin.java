package org.agmas.noellesroles.mixin.client.roles.wanghun;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheClient;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheRenderer;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 保留玩家皮肤和原版身体，只调整握持时的双臂。 */
@Mixin(PlayerModel.class)
public abstract class BloodScythePlayerModelMixin {
    @Unique private boolean wanghun$posed;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void wanghun$reset(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        if (!wanghun$posed) return;
        var model = (PlayerModel<?>) (Object) this;
        model.rightArm.yScale = model.leftArm.yScale = model.rightSleeve.yScale = model.leftSleeve.yScale = 1;
        wanghun$posed = false;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void wanghun$pose(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        if(WanghunWorldEffects.bound(player.getUUID())) {
            var model=(PlayerModel<?>)(Object)this;
            float partial=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            double sink=WanghunWorldEffects.sink(player.getUUID(),partial);
            float struggle=.035F*(float)Math.sin((player.tickCount+partial)*.8);
            model.leftArm.xRot=model.rightArm.xRot=-.8F+(float)sink*.08F;
            model.leftArm.zRot=-.22F+struggle;model.rightArm.zRot=.22F-struggle;
            model.leftSleeve.copyFrom(model.leftArm);model.rightSleeve.copyFrom(model.rightArm);
            return;
        }
        if(!BloodScytheClient.holding(player))return;
        BloodScytheRenderer.poseArms((PlayerModel<?>) (Object) this, player,
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        wanghun$posed = true;
    }
}
