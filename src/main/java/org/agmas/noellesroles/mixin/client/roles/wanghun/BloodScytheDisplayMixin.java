package org.agmas.noellesroles.mixin.client.roles.wanghun;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 物品栏保留确认过的像素图标，掉落物和展示框显示同一三维模型。 */
@Mixin(ItemRenderer.class)
public abstract class BloodScytheDisplayMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void wanghun$display(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack poses,
                                MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (!BloodScytheItem.isScythe(stack) || context == ItemDisplayContext.GUI || context.firstPerson()
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return;
        poses.pushPose();
        float scale = context == ItemDisplayContext.GROUND ? .22F : .3F;
        poses.scale(scale, scale, scale);
        poses.translate(.4F, 0, 0);
        poses.mulPose(Axis.YP.rotationDegrees(20));
        BloodScytheModel.render(poses, buffers, light);
        poses.popPose();
        ci.cancel();
    }
}
