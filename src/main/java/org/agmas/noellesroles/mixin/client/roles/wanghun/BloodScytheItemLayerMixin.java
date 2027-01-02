package org.agmas.noellesroles.mixin.client.roles.wanghun;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheClient;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 第三人称在身体坐标下绘制整把镰刀，两只手不会重复绘制模型。 */
@Mixin(ItemInHandLayer.class)
public abstract class BloodScytheItemLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void wanghun$render(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                               PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(entity instanceof Player player) || !BloodScytheClient.holding(player)) return;
        if (arm == player.getMainArm() && BloodScytheItem.isScythe(stack))
            BloodScytheRenderer.thirdPerson(player, poses, buffers, light);
        ci.cancel();
    }
}
