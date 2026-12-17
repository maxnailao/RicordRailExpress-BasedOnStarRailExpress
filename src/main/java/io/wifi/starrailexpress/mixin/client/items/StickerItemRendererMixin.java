package io.wifi.starrailexpress.mixin.client.items;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.sticker.StickerItemRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.client.model.GeneralModel;

@Mixin(ItemRenderer.class)
public class StickerItemRendererMixin {
    // Indigo 和 Sodium 会自行 popPose 并取消原版 render，不能依赖原版的 popPose 或 TAIL。
    @WrapMethod(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;"
            + "ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II"
            + "Lnet/minecraft/client/resources/model/BakedModel;)V")
    private void sre$renderStickers(ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model,
            Operation<Void> original) {
        var previous = GeneralModel.currentStickerDepth();
        GeneralModel.pushCurrentRenderStack(stack);
        GeneralModel.setStickerDepth(GeneralModel.DEFAULT_DEPTH);
        try {
            original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
            StickerItemRenderer.render(stack, context, leftHand, pose, buffers, light, overlay, model);
        } finally {
            GeneralModel.setStickerDepth(previous);
            GeneralModel.popCurrentRenderStack();
        }
    }
}
