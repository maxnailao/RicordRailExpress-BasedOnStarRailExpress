package org.agmas.noellesroles.mixin.client.roles.snow_hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 雪原猎手「狙击姿态」第一人称狙击枪据枪姿态：
 * 伏地且未全开镜时，将狙击枪略微向中线收拢并放低至稳固的脚架依托位姿，
 * 赋予清晰的战术伏地手感。
 */
@Environment(EnvType.CLIENT)
@Mixin(ItemInHandRenderer.class)
public abstract class SnowHunterFirstPersonMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void noellesroles$applyProneFirstPersonSniperPose(AbstractClientPlayer player, float partialTicks,
            float pitch, InteractionHand hand, float swingProgress, ItemStack stack, float equippedProgress,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (hand != InteractionHand.MAIN_HAND || stack.isEmpty() || !stack.is(TMMItems.SNIPER_RIFLE)) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || player != client.player || player.isInWater()) {
            return;
        }
        if (!SnowHunterCamouflageManager.isInSniperStance(player)) {
            return;
        }

        float swim = Mth.clamp(player.getSwimAmount(partialTicks), 0.0F, 1.0F);
        if (swim <= 0.001F) {
            return;
        }

        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        // 脚架依托感：向中线内收、微降枪身、轻度战术横倾贴近准线
        poseStack.translate(-0.11F * side * swim, -0.055F * swim, -0.04F * swim);
        poseStack.mulPose(Axis.ZP.rotationDegrees(4.0F * side * swim));
        poseStack.mulPose(Axis.XP.rotationDegrees(2.2F * swim));
        poseStack.mulPose(Axis.YP.rotationDegrees(3.5F * side * swim));
    }
}
