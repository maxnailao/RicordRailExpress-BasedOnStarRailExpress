package io.wifi.starrailexpress.mixin.client.items;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.sticker.StickerItemRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 {@link ItemRenderer#render} 收尾（{@code popPose()} 之前）叠加贴纸。
 *
 * <p>
 * 选这个注入点而不是 TAIL：TAIL 时 pose 已经弹回调用方空间，没法再按「物品本地坐标」画；
 * 而这里 pose 刚好是「模型顶点在 [0,1]³、已 translate(-0.5)」的状态，
 * 贴纸的本地平面坐标可以直接用（见 {@link StickerItemRenderer}）。
 *
 * <p>
 * 原版 {@code render} 只有一个 {@code popPose()}，所以这里只会画一次，
 * 不会因为多 pass（附魔/发光）重复叠加。
 */
@Mixin(ItemRenderer.class)
public class StickerItemRendererMixin {

    @Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;"
            + "ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II"
            + "Lnet/minecraft/client/resources/model/BakedModel;)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", shift = At.Shift.BEFORE))
    private void sre$renderStickers(ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, BakedModel model,
            CallbackInfo ci) {
        StickerItemRenderer.render(stack, context, poseStack, buffer, light, overlay);
    }
}
