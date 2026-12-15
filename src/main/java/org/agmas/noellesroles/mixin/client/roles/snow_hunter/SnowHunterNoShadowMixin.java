package org.agmas.noellesroles.mixin.client.roles.snow_hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 隐藏雪原猎手处于「狙击姿态」时脚下的原版圆形实体阴影，避免伏地伪装时在地面露出明显的黑色圆圈。
 */
@Environment(EnvType.CLIENT)
@Mixin(EntityRenderDispatcher.class)
public abstract class SnowHunterNoShadowMixin {

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void noellesroles$hideSnowHunterProneShadow(PoseStack poseStack, MultiBufferSource buffer,
            Entity entity, float weight, float partialTicks, LevelReader level, float size, CallbackInfo ci) {
        if (entity instanceof Player player && SnowHunterCamouflageManager.isInSniperStance(player)) {
            ci.cancel();
        }
    }
}
