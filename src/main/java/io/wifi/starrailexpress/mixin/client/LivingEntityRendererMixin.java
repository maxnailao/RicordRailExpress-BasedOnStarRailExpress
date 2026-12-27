package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.disguise.PlayerModelOverride;
import net.exmo.sre.planecrash.client.PlaneCrashClientEffects;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>, X extends Entity> extends EntityRenderer<T> {
    protected LivingEntityRendererMixin(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    public void tmm$noFeaturesOnPsycho(
            RenderLayer<T, M> instance, PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i, X t,
            float limbAngle,
            float limbDistance,
            float tickDelta,
            float animationProgress,
            float headYaw,
            float headPitch, Operation<Void> original,
            T livingEntity) {
        if (livingEntity instanceof AbstractClientPlayer clientPlayer) {
            PlayerModelOverride override = PlayerModelOverride.resolve(clientPlayer);
            if (override != null && override.shouldSkipRenderLayer(clientPlayer, instance)) {
                return;
            }
        }
        boolean isPsycho = livingEntity instanceof Player player
                && (SREPlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0
                        || io.wifi.starrailexpress.util.PlayerPsychoSync.isBloodhoundFrenzy(player)
                        || player.hasEffect(org.agmas.noellesroles.init.ModEffects.BLOODHOUND_FRENZY));
        boolean isItemRenderer = instance instanceof ItemInHandLayer<?, ?>;
        if (!isPsycho || isItemRenderer) {
            original.call(instance, matrixStack, vertexConsumerProvider, i, t, limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void sre$applyPatSquash(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        io.wifi.starrailexpress.client.pat.PatAnimClient.applySquash(entity, poseStack, partialTick);
    }

    @Inject(method = "isEntityUpsideDown", at = @At("HEAD"), cancellable = true)
    private static void sre$flipPlayerRendering(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player && GravityFlipEffect.isFlipped(entity)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("TAIL"))
    private void sre$planeCrashLean(LivingEntity entity, PoseStack poseStack, float bob, float yBodyRot,
            float partialTick, float scale, CallbackInfo ci) {
        if (entity instanceof Player) {
            PlaneCrashClientEffects.applyPlayerLean(poseStack, entity, partialTick);
        }
    }

}
