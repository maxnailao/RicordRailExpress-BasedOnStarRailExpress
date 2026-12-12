package io.wifi.starrailexpress.mixin.client.items;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.model.GeneralModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 {@link ItemRenderer#renderStatic} 与 {@link ItemRenderer#render} 入口记录当前正在渲染的
 * 持有者实体与物品栈，供 {@link GeneralModel} 在几何发射与手持变换阶段同步解析：
 * <ul>
 *   <li>普通情况：按该 stack 自身的皮肤解析模型与 third_person/first_person 变换，互不跨玩家污染；</li>
 *   <li>伪装/变形情况：按持有者当前伪装目标玩家的已装备刀/枪/球棒/手雷皮肤渲染，同时覆盖几何与 3D 变换。</li>
 * </ul>
 */
@Mixin(ItemRenderer.class)
public class ItemRendererRenderStackMixin {

    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
            at = @At("HEAD"))
    private void sre$captureRenderEntity(@Nullable LivingEntity entity, ItemStack stack, ItemDisplayContext context,
            boolean leftHand, PoseStack poseStack, MultiBufferSource buffer, @Nullable Level level,
            int combinedLight, int combinedOverlay, int seed, CallbackInfo ci) {
        GeneralModel.pushCurrentRenderEntity(entity);
    }

    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
            at = @At("TAIL"))
    private void sre$releaseRenderEntity(@Nullable LivingEntity entity, ItemStack stack, ItemDisplayContext context,
            boolean leftHand, PoseStack poseStack, MultiBufferSource buffer, @Nullable Level level,
            int combinedLight, int combinedOverlay, int seed, CallbackInfo ci) {
        GeneralModel.popCurrentRenderEntity();
    }

    @Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;"
            + "ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II"
            + "Lnet/minecraft/client/resources/model/BakedModel;)V", at = @At("HEAD"))
    private void sre$captureStack(@Nullable ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, BakedModel model,
            CallbackInfo ci) {
        GeneralModel.resetStickerFrontZ();
        GeneralModel.pushCurrentRenderStack(stack);
    }

    @Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;"
            + "ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II"
            + "Lnet/minecraft/client/resources/model/BakedModel;)V", at = @At("TAIL"))
    private void sre$clearStack(@Nullable ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, BakedModel model,
            CallbackInfo ci) {
        GeneralModel.popCurrentRenderStack();
    }
}