package org.agmas.noellesroles.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.agmas.noellesroles.client.handcuffs.HandcuffsFirstPersonRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称手铐演出拦截：
 * 前铐时渲染被 3D 锻钢手铐与动态铁链锁在一起的本人双臂；
 * 后铐时隐藏双手与手持物，凸显双臂反剪在背后的束缚感。
 */
@Environment(EnvType.CLIENT)
@Mixin(value = ItemInHandRenderer.class, priority = 1500)
public abstract class HandCuffsFirstPersonMixin {

    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void noellesroles$renderCuffedFirstPersonHands(float partialTick, PoseStack poseStack,
                                                           MultiBufferSource.BufferSource bufferSource,
                                                           LocalPlayer player, int packedLight, CallbackInfo ci) {
        if (HandcuffsFirstPersonRenderer.tryRenderCuffedFirstPerson(
                partialTick, poseStack, bufferSource, player, packedLight)) {
            ci.cancel();
        }
    }
}
