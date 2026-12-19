package org.agmas.noellesroles.mixin.client.roles.snow_hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 雪原猎手「狙击姿态」伏地贴地高度校准：
 * 不额外施加会破坏准星俯仰对齐的躯干倾角，仅在原版 {@code -90°} 水平伏地基准上沿模型 +Z（世界向上）微抬少许，
 * 避免人物四肢与腹部陷进地面，同时保证第三人称狙击枪坐标轴与世界水平面 100% 对齐。
 */
@Environment(EnvType.CLIENT)
@Mixin(PlayerRenderer.class)
public abstract class SnowHunterProneRenderMixin {

    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("TAIL"))
    private void noellesroles$snowHunterProneBodyOffset(AbstractClientPlayer player, PoseStack poseStack,
            float ageInTicks, float rotationYaw, float partialTick, float scale, CallbackInfo ci) {
        if (!SnowHunterCamouflageManager.isInSniperStance(player) || player.isInWater()) {
            return;
        }
        float swim = player.getSwimAmount(partialTick);
        if (swim <= 0.01F) {
            return;
        }
        // 沿模型 +Z（即世界向上）轻抬 0.08 格，让躯干、双腿与手臂整洁平贴在地面表面而不穿模下沉
        poseStack.translate(0.0F, 0.0F, 0.08F * swim);
    }
}
