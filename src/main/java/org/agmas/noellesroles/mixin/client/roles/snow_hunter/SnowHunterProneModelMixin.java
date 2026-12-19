package org.agmas.noellesroles.mixin.client.roles.snow_hunter;

import io.wifi.starrailexpress.client.render.SniperLaserDotRenderer;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 雪原猎手「狙击姿态」伏地卧姿动作：
 * <ul>
 *   <li>躯干平直贴地，无多余扭转与下沉；</li>
 *   <li>双腿自然微张成利落的伏地八字（脚跟平贴地面，不插进地底）；</li>
 *   <li>头部抬首平视准星方向，持狙时微幅贴腮对准瞄准镜光轴；</li>
 *   <li>双臂前伸贴近枪身（主手内收握持握把，辅助手前伸托住护木），完整追踪准星水平与俯仰方向，不再向下扎地。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
@Mixin(value = PlayerModel.class, priority = 1500)
public abstract class SnowHunterProneModelMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void noellesroles$applySnowHunterPronePose(LivingEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;

        // 共享 PlayerModel 实例：每帧先复原 head.x / head.z，防止残留到其他玩家
        model.head.x = 0.0F;
        model.head.z = 0.0F;

        if (!(entity instanceof Player player) || player.isInWater()) {
            model.hat.copyFrom(model.head);
            return;
        }
        if (!SnowHunterCamouflageManager.isInSniperStance(player)) {
            model.hat.copyFrom(model.head);
            return;
        }

        float s = Mth.clamp(model.swimAmount, 0.0F, 1.0F);
        if (s <= 0.001F) {
            model.hat.copyFrom(model.head);
            return;
        }

        boolean holdingSniper = io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(player.getMainHandItem());
        boolean scoped = holdingSniper && SniperLaserDotRenderer.isPlayerAiming(player);
        boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
        float side = rightHanded ? 1.0F : -1.0F;

        float yawRad = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
        float pitchRad = Mth.clamp(headPitch, -45.0F, 45.0F) * Mth.DEG_TO_RAD;

        float crawlWeight = Mth.clamp(limbSwingAmount, 0.0F, 0.45F);
        float crawlWave = Mth.sin(limbSwing * 0.6662F) * crawlWeight;

        // ==================== 1. 躯干（平整贴地） ====================
        model.body.xRot = Mth.lerp(s, model.body.xRot, 0.0F);
        model.body.yRot = Mth.lerp(s, model.body.yRot, 0.0F);
        model.body.zRot = Mth.lerp(s, model.body.zRot, 0.0F);

        // ==================== 2. 头部（抬首平视 + 轻微贴腮） ====================
        // 伏地 -90° 基准下：XP(-PI/2 + pitchRad) 精准平视目标，ZP(-yawRad) 跟随水平准星
        float targetHeadX = -Mth.HALF_PI + pitchRad;
        float targetHeadY = holdingSniper ? (scoped ? -0.14F : -0.09F) * side : 0.0F;
        float targetHeadZ = -yawRad;
        model.head.xRot = Mth.lerp(s, model.head.xRot, targetHeadX);
        model.head.yRot = Mth.lerp(s, model.head.yRot, targetHeadY);
        model.head.zRot = Mth.lerp(s, model.head.zRot, targetHeadZ);
        model.head.x = Mth.lerp(s, 0.0F, holdingSniper ? (scoped ? -0.55F : -0.35F) * side : 0.0F);
        model.head.z = Mth.lerp(s, 0.0F, 0.65F);

        // ==================== 3. 双腿（利落平贴的伏地八字） ====================
        ModelPart dominantLeg = rightHanded ? model.rightLeg : model.leftLeg;
        ModelPart supportLeg = rightHanded ? model.leftLeg : model.rightLeg;

        // xRot 略取正值 (+0.03) 保证双腿平浮于地面之上而不向下插入方块
        float domLegX = 0.03F + crawlWave * 0.10F;
        float domLegY = 0.14F * side;
        float domLegZ = (0.14F * side) + crawlWave * 0.08F * side;

        float supLegX = 0.03F - crawlWave * 0.10F;
        float supLegY = -0.16F * side;
        float supLegZ = (-0.22F * side) - crawlWave * 0.08F * side;

        dominantLeg.xRot = Mth.lerp(s, dominantLeg.xRot, domLegX);
        dominantLeg.yRot = Mth.lerp(s, dominantLeg.yRot, domLegY);
        dominantLeg.zRot = Mth.lerp(s, dominantLeg.zRot, domLegZ);

        supportLeg.xRot = Mth.lerp(s, supportLeg.xRot, supLegX);
        supportLeg.yRot = Mth.lerp(s, supportLeg.yRot, supLegY);
        supportLeg.zRot = Mth.lerp(s, supportLeg.zRot, supLegZ);

        // ==================== 4. 双臂（平直前伸据枪，贴近枪身不扎地） ====================
        ModelPart dominantArm = rightHanded ? model.rightArm : model.leftArm;
        ModelPart supportArm = rightHanded ? model.leftArm : model.rightArm;

        if (holdingSniper) {
            // -PI 为严格水平正前，取 -2.86 / -2.96 让双臂自然贴近胸前与护木而不插进地面
            float domArmX = -2.86F + pitchRad;
            float domArmY = -0.14F * side;
            float domArmZ = (0.36F * side) - yawRad;

            float supArmX = -2.98F + pitchRad;
            float supArmY = 0.20F * side;
            float supArmZ = (-0.42F * side) - yawRad;

            dominantArm.xRot = Mth.lerp(s, dominantArm.xRot, domArmX);
            dominantArm.yRot = Mth.lerp(s, dominantArm.yRot, domArmY);
            dominantArm.zRot = Mth.lerp(s, dominantArm.zRot, domArmZ);

            supportArm.xRot = Mth.lerp(s, supportArm.xRot, supArmX);
            supportArm.yRot = Mth.lerp(s, supportArm.yRot, supArmY);
            supportArm.zRot = Mth.lerp(s, supportArm.zRot, supArmZ);
        } else {
            float domArmX = -2.90F + crawlWave * 0.20F;
            float domArmY = -0.10F * side;
            float domArmZ = 0.20F * side;

            float supArmX = -2.90F - crawlWave * 0.20F;
            float supArmY = 0.10F * side;
            float supArmZ = -0.20F * side;

            dominantArm.xRot = Mth.lerp(s, dominantArm.xRot, domArmX);
            dominantArm.yRot = Mth.lerp(s, dominantArm.yRot, domArmY);
            dominantArm.zRot = Mth.lerp(s, dominantArm.zRot, domArmZ);

            supportArm.xRot = Mth.lerp(s, supportArm.xRot, supArmX);
            supportArm.yRot = Mth.lerp(s, supportArm.yRot, supArmY);
            supportArm.zRot = Mth.lerp(s, supportArm.zRot, supArmZ);
        }

        // ==================== 5. 同步外层贴图 ====================
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }
}
