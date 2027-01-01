package org.agmas.noellesroles.mixin.client.roles.snow_hunter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import org.agmas.noellesroles.client.GunmuRenderer;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import org.agmas.noellesroles.init.ModEffects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.C4BackFeatureRenderer;
import org.agmas.noellesroles.client.HandCuffsFeatureRenderer;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 雪原猎手「狙击姿态」伪装激活后（满 10 秒）的半透明与饰品隐藏渲染：
 * <ul>
 *   <li>使用 {@link RenderType#itemEntityTranslucentCull}（带背面剔除的半透明渲染层，避免模型内部面重叠穿帮）并施加约 43% 不透明度；</li>
 *   <li>隐藏所有装扮/饰品渲染层（帽子 {@code HatFeatureRenderer}、头戴玩偶、表情头盔、盔甲、披风、鞘翅等），仅保留手持物品层与手铐/C4 等玩法状态层。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
@Mixin(LivingEntityRenderer.class)
public abstract class SnowHunterCamouflageRenderMixin<T extends LivingEntity, M extends EntityModel<T>>
        extends EntityRenderer<T> {

    /** 通用半透明不透明度（0x6E / 255 ≈ 43%） */
    @Unique
    private static final int NOELLESROLES$CAMO_ALPHA = 0x6E;

    /** 雪原猎手狙击姿态伪装不透明度（80% 透明度 = 20% 不透明度，0x33 / 255 = 20%） */
    @Unique
    private static final int NOELLESROLES$SNOW_HUNTER_CAMO_ALPHA = 0x33;

    protected SnowHunterCamouflageRenderMixin(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$maskName(T entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player p && (p.hasEffect(ModEffects.SNAP_FADE) || GunmuRoleData.form(p) == GunmuRoleData.MASK)) {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private static boolean noellesroles$translucent(Player player) {
        return player.hasEffect(ModEffects.SNAP_FADE) || GunmuRoleData.form(player) == GunmuRoleData.MASK
                || SnowHunterCamouflageManager.isCamouflaged(player);
    }

    @Inject(method = "getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$snowHunterCamoRenderType(T livingEntity, boolean bodyVisible,
            boolean translucent, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
        if (bodyVisible && !translucent
                && livingEntity instanceof Player player
                && noellesroles$translucent(player)) {
            cir.setReturnValue(RenderType.itemEntityTranslucentCull(this.getTextureLocation(livingEntity)));
        }
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void noellesroles$snowHunterCamoAlpha(EntityModel<T> model, PoseStack poseStack,
            VertexConsumer vertexConsumer, int packedLight, int overlay, int color,
            Operation<Void> original, T livingEntity, float yaw, float partialTick,
            PoseStack stack, MultiBufferSource buffers) {
        int finalColor = color;
        if (livingEntity instanceof Player player && noellesroles$translucent(player)) {
            int existingAlpha = (color >>> 24) & 0xFF;
            var fade = player.getEffect(ModEffects.SNAP_FADE);
            int camoAlpha = SnowHunterCamouflageManager.isCamouflaged(player)
                    ? NOELLESROLES$SNOW_HUNTER_CAMO_ALPHA
                    : NOELLESROLES$CAMO_ALPHA;
            int targetAlpha = fade == null ? Math.min(existingAlpha, camoAlpha)
                    : (int) (existingAlpha * Math.clamp((fade.getDuration() - partialTick) / 400f, 0f, 1f));
            finalColor = (targetAlpha << 24) | (color & 0x00FFFFFF);
        }
        original.call(model, poseStack, vertexConsumer, packedLight, overlay, finalColor);
        if (livingEntity instanceof Player player && !player.isInvisible()
                && GunmuRoleData.form(player) == GunmuRoleData.MASK && model instanceof PlayerModel<?> skin) {
            GunmuRenderer.mask(skin, poseStack, buffers, packedLight);
        }
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void noellesroles$hideCosmeticsWhenCamouflaged(
            RenderLayer<T, M> layer, PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            Entity entity, float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch, Operation<Void> original,
            T livingEntity) {
        if (livingEntity instanceof Player player && noellesroles$translucent(player)) {
            if (player.hasEffect(ModEffects.SNAP_FADE)) return;
            boolean keepLayer = layer instanceof ItemInHandLayer<?, ?>
                    || layer instanceof C4BackFeatureRenderer
                    || layer instanceof HandCuffsFeatureRenderer
                    || layer instanceof org.agmas.noellesroles.client.kidnap.KidnapRopeFeatureRenderer;
            if (!keepLayer) {
                return;
            }
        }
        original.call(layer, poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount,
                partialTicks, ageInTicks, netHeadYaw, headPitch);
    }
}
