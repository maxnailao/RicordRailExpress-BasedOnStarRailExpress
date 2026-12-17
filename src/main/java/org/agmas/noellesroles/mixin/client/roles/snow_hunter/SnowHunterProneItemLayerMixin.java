package org.agmas.noellesroles.mixin.client.roles.snow_hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 雪原猎手「狙击姿态」第三人称狙击枪精准据枪渲染：
 * <p>
 * 使用 {@link ItemDisplayContext#NONE} 避开模型 {@code thirdperson_righthand} 自带的偏转角，
 * 以 1:1 无衰减的真实视角偏航（{@code netHeadYaw}）与俯仰（{@code headPitch}）对齐枪管，
 * 使第三人称狙击枪枪口严格平行并精准指向准星方向，枪托抵住主侧肩窝、枪身悬于地面之上不穿模。
 */
@Environment(EnvType.CLIENT)
@Mixin(ItemInHandLayer.class)
public abstract class SnowHunterProneItemLayerMixin {

    @Shadow
    @Final
    private ItemInHandRenderer itemInHandRenderer;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void noellesroles$renderProneSniperRifle(LivingEntity entity, ItemStack itemStack,
            ItemDisplayContext displayContext, HumanoidArm arm, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (!io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(itemStack)) {
            return;
        }
        if (!(entity instanceof Player player) || player.isInWater()) {
            return;
        }
        if (!SnowHunterCamouflageManager.isInSniperStance(player)) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        float partialTick = client != null ? client.getTimer().getGameTimeDeltaPartialTick(true) : 1.0F;
        float swim = player.getSwimAmount(partialTick);
        if (swim < 0.35F) {
            return;
        }

        boolean leftHanded = arm == HumanoidArm.LEFT;
        float side = leftHanded ? -1.0F : 1.0F;

        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float headPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());

        float yawRad = netHeadYaw * Mth.DEG_TO_RAD;
        float pitchRad = headPitch * Mth.DEG_TO_RAD;

        poseStack.pushPose();
        // 1. 主侧肩窝/眼轴锚点（模型空间：-X 为右，-Y 为正前，+Z 为朝天；+0.13 抬高使枪身清晰架在地面之上）
        poseStack.translate(-0.15F * side, -0.04F, 0.13F);

        // 2. 100% 精确追踪准星方向：先绕世界竖直轴（Model +Z）偏航，再绕水平横轴（Model +X）俯仰
        poseStack.mulPose(Axis.ZP.rotation(-yawRad));
        poseStack.mulPose(Axis.XP.rotation(pitchRad));

        // 3. 沿枪轴前推至枪托抵肩、瞄镜对眼、护木落在双手前撑位置
        poseStack.translate(0.0F, -0.52F, 0.0F);

        // 4. 将 sniper_rifle.json 原始模型轴（枪口 -Z，瞄镜 +Y）精准映射至伏地模型空间（正前 -Y，朝天 +Z）
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        // 5. 统一缩放并用 NONE 模式渲染，彻底消除 thirdperson_righthand 预设倾角导致的准星偏差
        poseStack.scale(0.46F, 0.46F, 0.46F);

        this.itemInHandRenderer.renderItem(entity, itemStack, ItemDisplayContext.NONE, false, poseStack, buffer, packedLight);
        poseStack.popPose();
        ci.cancel();
    }
}
