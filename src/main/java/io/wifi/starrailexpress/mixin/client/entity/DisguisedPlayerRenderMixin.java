/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mixin.client.entity;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.disguise.EntityDisguiseRenderer;
import io.wifi.starrailexpress.client.disguise.PlayerModelOverride;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.PandaDisguiseRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 玩家外观/伪装统一渲染入口：
 * <ol>
 *   <li>优先检查 {@link PlayerModelOverride}（如骷髅等需要保留完整玩家动画与饰品层的人形外观）：
 *       仅在渲染期间临时替换 {@code this.model} 与贴图，原版持枪/饰品/武器皮肤/特效全部自动生效；</li>
 *   <li>其余非人形或通用实体伪装（牛、羊、方块、黑白熊等）交给对应伪装渲染器接管整个 {@code render}。</li>
 * </ol>
 */
@Mixin(value = PlayerRenderer.class, priority = 500)
public abstract class DisguisedPlayerRenderMixin
        extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    protected DisguisedPlayerRenderMixin(EntityRendererProvider.Context context,
            PlayerModel<AbstractClientPlayer> entityModel, float shadowRadius) {
        super(context, entityModel, shadowRadius);
    }

    @WrapMethod(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void sre$renderEntityDisguise(AbstractClientPlayer player, float yaw, float tickDelta,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, Operation<Void> original) {
        if (PandaDisguiseRenderer.render(player, yaw, tickDelta, poseStack, bufferSource, packedLight)) {
            return;
        }
        PlayerModelOverride override = PlayerModelOverride.resolve(player);
        if (override != null) {
            PlayerModel<AbstractClientPlayer> saved = this.model;
            this.model = override.getModel(player);
            try {
                original.call(player, yaw, tickDelta, poseStack, bufferSource, packedLight);
            } finally {
                this.model = saved;
            }
            return;
        }
        if (EntityDisguiseRenderer.render(player, yaw, tickDelta, poseStack, bufferSource, packedLight)) {
            return;
        }
        original.call(player, yaw, tickDelta, poseStack, bufferSource, packedLight);
    }

    @Inject(method = "setModelProperties(Lnet/minecraft/client/player/AbstractClientPlayer;)V", at = @At("TAIL"))
    private void sre$hideOuterLayersForModelOverride(AbstractClientPlayer player, CallbackInfo ci) {
        PlayerModelOverride override = PlayerModelOverride.resolve(player);
        if (override != null && override.hideOuterPlayerLayers()) {
            this.model.hat.visible = false;
            this.model.jacket.visible = false;
            this.model.leftPants.visible = false;
            this.model.rightPants.visible = false;
            this.model.leftSleeve.visible = false;
            this.model.rightSleeve.visible = false;
        }
    }

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true)
    private void sre$overrideModelTexture(AbstractClientPlayer player, CallbackInfoReturnable<ResourceLocation> cir) {
        PlayerModelOverride override = PlayerModelOverride.resolve(player);
        if (override != null) {
            cir.setReturnValue(override.getTexture(player));
        }
    }

    @Inject(method = "renderRightHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V",
            at = @At("HEAD"), cancellable = true)
    private void sre$renderDisguisedRightHand(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            AbstractClientPlayer player, CallbackInfo ci) {
        PlayerModelOverride override = PlayerModelOverride.resolve(player);
        if (override != null) {
            override.renderFirstPersonHand(player, true, poseStack, bufferSource, packedLight);
            ci.cancel();
            return;
        }
        if (EntityDisguiseRenderer.renderFirstPersonHand(player, true, poseStack, bufferSource, packedLight)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderLeftHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V",
            at = @At("HEAD"), cancellable = true)
    private void sre$renderDisguisedLeftHand(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            AbstractClientPlayer player, CallbackInfo ci) {
        PlayerModelOverride override = PlayerModelOverride.resolve(player);
        if (override != null) {
            override.renderFirstPersonHand(player, false, poseStack, bufferSource, packedLight);
            ci.cancel();
            return;
        }
        if (EntityDisguiseRenderer.renderFirstPersonHand(player, false, poseStack, bufferSource, packedLight)) {
            ci.cancel();
        }
    }
}
