package io.wifi.starrailexpress.mixin.client.pose;

import io.wifi.starrailexpress.client.pose.PlayerPoseRegistry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家骨骼姿态统一分发入口（唯一 {@link PlayerModel#setupAnim} 姿态 Mixin）。
 * <p>
 * 仅在 {@code setupAnim} 末尾调用 {@link PlayerPoseRegistry#dispatch}，不取消任何原版逻辑；
 * 具体姿态全部在普通 Java 类中注册，避免各功能各自新增 Mixin 强入侵。
 */
@Environment(EnvType.CLIENT)
@Mixin(value = PlayerModel.class, priority = 1100)
public abstract class PlayerPoseMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void sre$dispatchPlayerPoses(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                         float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        PlayerPoseRegistry.dispatch(
                entity,
                (PlayerModel<?>) (Object) this,
                limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch
        );
    }
}
