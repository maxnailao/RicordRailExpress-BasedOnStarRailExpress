package org.agmas.noellesroles.mixin.client.roles.phantom;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.doctor4t.ratatouille.client.render.feature.PlushOnHeadFeatureRenderer;
import io.wifi.starrailexpress.client.render.entity.CosmeticVisibility;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlushOnHeadFeatureRenderer.class)
public abstract class PhantomRattatoulieMixin {

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
    public void phantomRatMixin(PoseStack matrices, MultiBufferSource vertexConsumerProvider, int i,
            LivingEntity livingEntity, float f, float g, float h, float j, float k, float l, CallbackInfo ci) {
        if (livingEntity.isInvisible()) {
            ci.cancel();
            return;
        }
        if (livingEntity instanceof AbstractClientPlayer player
                && !CosmeticVisibility.shouldRenderCosmetic(player, false)) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), argsOnly = true)
    private MultiBufferSource sre$stripPlushOutlineBuffer(MultiBufferSource bufferSource) {
        return CosmeticVisibility.unwrapOutlineBuffer(bufferSource);
    }
}
