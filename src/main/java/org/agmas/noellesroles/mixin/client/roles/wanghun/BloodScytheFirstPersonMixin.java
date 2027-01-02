package org.agmas.noellesroles.mixin.client.roles.wanghun;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheClient;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 接管镰刃的双手第一人称，避免原版举刀和副手物品遮挡。 */
@Mixin(ItemInHandRenderer.class)
public abstract class BloodScytheFirstPersonMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void wanghun$render(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                               float swing, ItemStack stack, float equipped, PoseStack poses,
                               MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!BloodScytheClient.holding(player)) return;
        if (hand == InteractionHand.MAIN_HAND) BloodScytheRenderer.firstPerson(player, partial, poses, buffers, light);
        ci.cancel();
    }
}
