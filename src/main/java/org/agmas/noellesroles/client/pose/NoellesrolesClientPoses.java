package org.agmas.noellesroles.client.pose;

import io.wifi.starrailexpress.client.pose.PlayerPoseRegistry;
import io.wifi.starrailexpress.client.render.SniperLaserDotRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.JidongzheClient;
import org.agmas.noellesroles.client.RoadRollerClient;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.agmas.noellesroles.client.handcuffs.HandcuffsClientState;
import org.agmas.noellesroles.client.renderer.IllusionDecoyRenderer;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.content.item.TestKidnapRopeItem;
import org.agmas.noellesroles.content.item.ora.OraPunchManager;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaKnifeAnim;
import org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent;

/**
 * Noellesroles 所有玩家骨骼姿态的普通 Java 注册集（全部复用到 {@link PlayerPoseRegistry}，零独立 Mixin）：
 * <ul>
 *   <li>幻术师分身坐姿、木乃伊现身前平举；</li>
 *   <li>Chara 匕首第三人称、欧拉连打交替出拳；</li>
 *   <li>DIO 压路机压制、机动者滑铲；</li>
 *   <li>手铐（前铐/后铐 + 离散挣扎脉冲）、绑匪绳索捆绑坐姿；</li>
 *   <li>雪原猎手伏地狙击全姿态。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class NoellesrolesClientPoses {

    /** 幻术师分身坐姿常量（与 HumanoidModel riding 分支一致） */
    private static final float DECOY_ARM_X = -0.62831855F;
    private static final float SIT_LEG_X = -1.4137167F;
    private static final float SIT_LEG_Y = 0.31415927F;
    private static final float SIT_LEG_Z = 0.07853982F;

    /** 机动者滑铲常量 */
    private static final float SLIDE_BODY_X = 0.20F;
    private static final float SLIDE_BODY_TWIST_Y = 0.16F;
    private static final float SLIDE_BODY_Z = 0.08F;
    private static final float SLIDE_HEAD_X = 0.05F;
    private static final float SLIDE_LEAD_ARM_X = -0.90F;
    private static final float SLIDE_LEAD_ARM_Z = 0.34F;
    private static final float SLIDE_TRAIL_ARM_X = -0.65F;
    private static final float SLIDE_TRAIL_ARM_Z = -0.46F;
    private static final float SLIDE_FRONT_LEG_X = -1.05F;
    private static final float SLIDE_FRONT_LEG_Z = 0.16F;
    private static final float SLIDE_REAR_LEG_X = 0.55F;
    private static final float SLIDE_REAR_LEG_Z = -0.10F;

    private NoellesrolesClientPoses() {
    }

    public static void register() {
        PlayerPoseRegistry.register("noellesroles:illusion_decoy_sit", PlayerPoseRegistry.PRIORITY_BASE,
                NoellesrolesClientPoses::applyIllusionDecoySit);
        PlayerPoseRegistry.register("noellesroles:munaiyi_reveal", PlayerPoseRegistry.PRIORITY_BASE + 10,
                NoellesrolesClientPoses::applyMunaiyiReveal);

        PlayerPoseRegistry.register("noellesroles:chara_knife", PlayerPoseRegistry.PRIORITY_ITEM + 10,
                NoellesrolesClientPoses::applyCharaKnife);
        PlayerPoseRegistry.register("noellesroles:ora_fist", PlayerPoseRegistry.PRIORITY_ITEM + 20,
                NoellesrolesClientPoses::applyOraFist);

        PlayerPoseRegistry.register("noellesroles:road_roller", PlayerPoseRegistry.PRIORITY_ACTION,
                NoellesrolesClientPoses::applyRoadRoller);
        PlayerPoseRegistry.register("noellesroles:jidongzhe_slide", PlayerPoseRegistry.PRIORITY_ACTION + 10,
                NoellesrolesClientPoses::applyJidongzheSlide);

        PlayerPoseRegistry.register("noellesroles:handcuffs", PlayerPoseRegistry.PRIORITY_RESTRAINT + 10,
                NoellesrolesClientPoses::applyHandCuffs);
        PlayerPoseRegistry.register("noellesroles:kidnap_bound", PlayerPoseRegistry.PRIORITY_RESTRAINT + 20,
                NoellesrolesClientPoses::applyKidnapBound);

        PlayerPoseRegistry.register("noellesroles:snow_hunter_prone", PlayerPoseRegistry.PRIORITY_FULL_BODY,
                NoellesrolesClientPoses::applySnowHunterProne);
    }

    // ==================== 1. 幻术师分身坐姿 ====================

    private static boolean applyIllusionDecoySit(Player player, PlayerModel<?> model,
                                                 float limbSwing, float limbSwingAmount,
                                                 float ageInTicks, float netHeadYaw, float headPitch) {
        if (!(player instanceof AbstractClientPlayer) || !IllusionDecoyRenderer.isMarkedSitting(player.getUUID())) {
            return false;
        }
        model.rightArm.xRot += DECOY_ARM_X;
        model.leftArm.xRot += DECOY_ARM_X;
        model.rightLeg.xRot = SIT_LEG_X;
        model.rightLeg.yRot = SIT_LEG_Y;
        model.rightLeg.zRot = SIT_LEG_Z;
        model.leftLeg.xRot = SIT_LEG_X;
        model.leftLeg.yRot = -SIT_LEG_Y;
        model.leftLeg.zRot = -SIT_LEG_Z;
        return true;
    }

    // ==================== 2. 木乃伊现身前平举 ====================

    private static boolean applyMunaiyiReveal(Player player, PlayerModel<?> model,
                                              float limbSwing, float limbSwingAmount,
                                              float ageInTicks, float netHeadYaw, float headPitch) {
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        MunaiyiDesertPlayerComponent comp = MunaiyiDesertPlayerComponent.KEY.maybeGet(player).orElse(null);
        if (comp == null || comp.getFullRevealTicks() <= 0) {
            return false;
        }
        model.rightArm.xRot = -(float) (Math.PI / 2.0D);
        model.rightArm.yRot = -0.1F;
        model.rightArm.zRot = 0.0F;
        model.leftArm.xRot = -(float) (Math.PI / 2.0D);
        model.leftArm.yRot = 0.1F;
        model.leftArm.zRot = 0.0F;
        return true;
    }

    // ==================== 3. Chara 匕首第三人称 ====================

    private static boolean applyCharaKnife(Player player, PlayerModel<?> model,
                                           float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float netHeadYaw, float headPitch) {
        if (!player.getMainHandItem().is(CharaItems.KNIFE)) {
            return false;
        }
        CharaKnifeAnim.applyThirdPerson(model, player, limbSwingAmount);
        return true;
    }

    // ==================== 4. 欧拉连打交替挥拳 ====================

    private static boolean applyOraFist(Player player, PlayerModel<?> model,
                                        float limbSwing, float limbSwingAmount,
                                        float ageInTicks, float netHeadYaw, float headPitch) {
        if (!OraPunchManager.isRushing(player)) {
            return false;
        }
        float wave = ageInTicks * 1.85F;
        model.rightArm.xRot = -2.05F + Mth.sin(wave) * 1.35F;
        model.leftArm.xRot = -2.05F + Mth.sin(wave + (float) Math.PI) * 1.35F;
        model.rightArm.zRot = 0.18F;
        model.leftArm.zRot = -0.18F;
        model.rightArm.yRot = -0.12F;
        model.leftArm.yRot = 0.12F;
        return true;
    }

    // ==================== 5. DIO 压路机俯身压制 ====================

    private static boolean applyRoadRoller(Player player, PlayerModel<?> model,
                                           float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float netHeadYaw, float headPitch) {
        if (!RoadRollerClient.isPressing(player.getUUID())) {
            return false;
        }
        float pulse = (float) Math.sin(ageInTicks * 1.8D) * 0.12F;
        model.body.xRot = 0.5F;
        model.head.xRot = 0.65F;
        model.rightArm.xRot = -0.75F + pulse;
        model.leftArm.xRot = -0.75F + pulse;
        model.rightArm.zRot = 0.18F;
        model.leftArm.zRot = -0.18F;
        model.rightLeg.xRot = -0.45F;
        model.leftLeg.xRot = -0.45F;
        return true;
    }

    // ==================== 6. 机动者滑铲 ====================

    private static boolean applyJidongzheSlide(Player player, PlayerModel<?> model,
                                               float limbSwing, float limbSwingAmount,
                                               float ageInTicks, float netHeadYaw, float headPitch) {
        if (!JidongzheClient.isSlidingPose(player.getId())) {
            return false;
        }
        JidongzheClient.logPoseAppliedOnce(player.getId());
        model.body.xRot = SLIDE_BODY_X;
        model.body.yRot += SLIDE_BODY_TWIST_Y;
        model.body.zRot = SLIDE_BODY_Z;
        model.head.xRot = SLIDE_HEAD_X;

        model.rightArm.xRot = SLIDE_LEAD_ARM_X;
        model.rightArm.yRot = 0.0F;
        model.rightArm.zRot = SLIDE_LEAD_ARM_Z;
        model.leftArm.xRot = SLIDE_TRAIL_ARM_X;
        model.leftArm.yRot = 0.0F;
        model.leftArm.zRot = SLIDE_TRAIL_ARM_Z;

        model.rightLeg.xRot = SLIDE_FRONT_LEG_X;
        model.rightLeg.yRot = 0.0F;
        model.rightLeg.zRot = SLIDE_FRONT_LEG_Z;
        model.leftLeg.xRot = SLIDE_REAR_LEG_X;
        model.leftLeg.yRot = 0.0F;
        model.leftLeg.zRot = SLIDE_REAR_LEG_Z;
        return true;
    }

    // ==================== 7. 手铐前铐 / 后铐 ====================

    private static boolean applyHandCuffs(Player player, PlayerModel<?> model,
                                          float limbSwing, float limbSwingAmount,
                                          float ageInTicks, float netHeadYaw, float headPitch) {
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        if (!HandCuffsItem.hasHandCuff(player)) {
            return false;
        }
        applyCuffedArm(player, model.rightArm, true, model.crouching);
        applyCuffedArm(player, model.leftArm, false, model.crouching);
        return true;
    }

    private static void applyCuffedArm(Player player, ModelPart arm, boolean isRight, boolean crouching) {
        boolean front = HandCuffsItem.isCuffedFromFront(player);
        float sign = isRight ? 1.0F : -1.0F;

        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        HandcuffsClientState.PlayerCuffVisual visual = HandcuffsClientState.get(player);

        float pulse = visual != null ? visual.pulse(partialTick) : 0.0F;
        float lockProg = visual != null ? visual.lockProgress(partialTick) : 1.0F;

        float jolt = (float) Math.sin(pulse * Math.PI);
        float lockRecoil = lockProg < 1.0F ? (float) Math.sin(lockProg * Math.PI) * 0.10F : 0.0F;

        float pullOutY = jolt * 0.11F;
        float pullOutZ = jolt * 0.055F;
        float pullLiftX = jolt * 0.045F;

        if (front) {
            float crouchComp = crouching ? 0.18F : 0.0F;
            arm.xRot = -0.86F + crouchComp - lockRecoil - pullLiftX;
            arm.yRot = sign * (-0.46F + pullOutY);
            arm.zRot = sign * (-0.14F + pullOutZ);
        } else {
            float crouchComp = crouching ? 0.24F : 0.0F;
            arm.xRot = 0.72F + crouchComp + lockRecoil + pullLiftX;
            arm.yRot = sign * (0.46F - pullOutY);
            arm.zRot = sign * (0.14F - pullOutZ);
        }
    }

    // ==================== 8. 绑匪绳索捆绑坐姿 ====================

    private static boolean applyKidnapBound(Player player, PlayerModel<?> model,
                                            float limbSwing, float limbSwingAmount,
                                            float ageInTicks, float netHeadYaw, float headPitch) {
        if (!TestKidnapRopeItem.isBoundVisual(player)) {
            return false;
        }
        // 第一人称手臂渲染会以 ageInTicks=0 调用 setupAnim：避开第一人称手部偏移，同时保留背包纸娃娃预览
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.options.getCameraType().isFirstPerson() && ageInTicks == 0.0F) {
            return false;
        }

        float breath = Mth.sin(ageInTicks * 0.05F) * 0.015F;

        // 双臂自然垂向背后收拢，肩膀紧贴躯干不外翻；头部保留原版相机朝向
        model.rightArm.x = -4.45F;
        model.rightArm.z = 0.50F;
        model.rightArm.xRot = 0.40F + breath;
        model.rightArm.yRot = 0.08F;
        model.rightArm.zRot = -0.20F;

        model.leftArm.x = 4.45F;
        model.leftArm.z = 0.50F;
        model.leftArm.xRot = 0.40F + breath;
        model.leftArm.yRot = -0.08F;
        model.leftArm.zRot = 0.20F;

        model.rightLeg.xRot = SIT_LEG_X;
        model.rightLeg.yRot = SIT_LEG_Y;
        model.rightLeg.zRot = SIT_LEG_Z;

        model.leftLeg.xRot = SIT_LEG_X;
        model.leftLeg.yRot = -SIT_LEG_Y;
        model.leftLeg.zRot = -SIT_LEG_Z;
        return true;
    }

    // ==================== 9. 雪原猎手伏地狙击 ====================

    private static boolean applySnowHunterProne(Player player, PlayerModel<?> model,
                                                float limbSwing, float limbSwingAmount,
                                                float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInWater() || !SnowHunterCamouflageManager.isInSniperStance(player)) {
            return false;
        }
        float s = Mth.clamp(model.swimAmount, 0.0F, 1.0F);
        if (s <= 0.001F) {
            return false;
        }

        boolean holdingSniper = io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(player.getMainHandItem());
        boolean scoped = holdingSniper && SniperLaserDotRenderer.isPlayerAiming(player);
        boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
        float side = rightHanded ? 1.0F : -1.0F;

        float yawRad = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
        float pitchRad = Mth.clamp(headPitch, -45.0F, 45.0F) * Mth.DEG_TO_RAD;

        float crawlWeight = Mth.clamp(limbSwingAmount, 0.0F, 0.45F);
        float crawlWave = Mth.sin(limbSwing * 0.6662F) * crawlWeight;

        // 躯干
        model.body.xRot = Mth.lerp(s, model.body.xRot, 0.0F);
        model.body.yRot = Mth.lerp(s, model.body.yRot, 0.0F);
        model.body.zRot = Mth.lerp(s, model.body.zRot, 0.0F);

        // 头部
        float targetHeadX = -Mth.HALF_PI + pitchRad;
        float targetHeadY = holdingSniper ? (scoped ? -0.14F : -0.09F) * side : 0.0F;
        float targetHeadZ = -yawRad;
        model.head.xRot = Mth.lerp(s, model.head.xRot, targetHeadX);
        model.head.yRot = Mth.lerp(s, model.head.yRot, targetHeadY);
        model.head.zRot = Mth.lerp(s, model.head.zRot, targetHeadZ);
        model.head.x = Mth.lerp(s, 0.0F, holdingSniper ? (scoped ? -0.55F : -0.35F) * side : 0.0F);
        model.head.z = Mth.lerp(s, 0.0F, 0.65F);

        // 双腿
        ModelPart dominantLeg = rightHanded ? model.rightLeg : model.leftLeg;
        ModelPart supportLeg = rightHanded ? model.leftLeg : model.rightLeg;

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

        // 双臂
        ModelPart dominantArm = rightHanded ? model.rightArm : model.leftArm;
        ModelPart supportArm = rightHanded ? model.leftArm : model.rightArm;

        if (holdingSniper) {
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
        return true;
    }
}
