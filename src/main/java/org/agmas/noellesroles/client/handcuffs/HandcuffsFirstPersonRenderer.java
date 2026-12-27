package org.agmas.noellesroles.client.handcuffs;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 第一人称被铐演出渲染器：
 * <ul>
 *   <li><b>前铐（Front-Cuffed）</b>：在屏幕下方中央渲染玩家本人的 3D 双臂（自动匹配宽/纤细皮肤与袖子层），
 *       双腕佩戴 3D 锻钢手铐与动态 3 节互扣铁链；支持上铐瞬间卡扣锁紧、潜行/按键挣扎时双臂向外猛拉与铁链绷直高频颤动、
 *       以及解铐/挣脱瞬间双铐弹开甩脱退场。</li>
 *   <li><b>后铐（Back-Cuffed）</b>：双手被反剪在背后，第一人称彻底隐藏双手与持物，配合镜头肩背紧绷微抖与铁链哗啦音效。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class HandcuffsFirstPersonRenderer {
    private static final float PX = 1.0F / 16.0F;
    private static final float WRIST_Y = 8.4F * PX;

    private HandcuffsFirstPersonRenderer() {}

    /**
     * 若本地玩家处于被铐或解铐退场动画期间，接管第一人称手部渲染并返回 {@code true}。
     */
    public static boolean tryRenderCuffedFirstPerson(float partialTick, PoseStack poseStack,
                                                     MultiBufferSource buffer, LocalPlayer player, int packedLight) {
        if (player == null || player.isSpectator() || player.isInvisible()) {
            return false;
        }
        boolean cuffed = HandCuffsItem.hasHandCuff(player);
        HandcuffsClientState.PlayerCuffVisual visual = HandcuffsClientState.get(player);
        boolean unlocking = !cuffed && visual != null && visual.isUnlocking();

        if (!cuffed && !unlocking) {
            return false;
        }

        boolean front = cuffed
                ? HandCuffsItem.isCuffedFromFront(player)
                : (visual != null && visual.frontCuffed);

        if (!front) {
            // 后铐：双手反剪于背后，第一人称完全隐藏手臂与手持物（由相机微抖与音效呈现束缚感）
            return true;
        }

        // 前铐：在屏幕下方渲染被 3D 锻钢手铐与动态钢链锁在一起的本人双臂
        renderFrontCuffedHands(partialTick, poseStack, buffer, player, packedLight, visual, unlocking);
        return true;
    }

    private static void renderFrontCuffedHands(float partialTick, PoseStack poseStack,
                                               MultiBufferSource buffer, LocalPlayer player, int packedLight,
                                               HandcuffsClientState.PlayerCuffVisual visual, boolean unlocking) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer playerRenderer)) {
            return;
        }

        PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
        ResourceLocation skinTex = player.getSkin().texture();
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;

        float lockProg = visual != null ? visual.lockProgress(partialTick) : 1.0F;
        float unlockProg = unlocking ? visual.unlockProgress(partialTick) : 0.0F;
        float struggle = visual != null ? visual.struggle(partialTick) : (player.isShiftKeyDown() ? 0.85F : 0.0F);
        float pulse = visual != null ? visual.pulse(partialTick) : 0.0F;
        float phase = visual != null ? visual.phase(partialTick) : ((player.tickCount + partialTick) * 0.25F);

        // 呼吸起伏 + 走路轻微整体晃动（双腕被锁为一体，同步起伏）
        float time = player.tickCount + partialTick;
        float breatheY = Mth.sin(time * 0.11F) * 0.008F;
        float walkSpeed = player.walkAnimation.speed(partialTick);
        float walkPos = player.walkAnimation.position(partialTick);
        float walkBobX = Mth.cos(walkPos * 0.6662F) * 0.020F * walkSpeed;
        float walkBobY = Math.abs(Mth.sin(walkPos * 0.6662F)) * -0.018F * walkSpeed;

        // 上铐瞬间：双臂从屏幕外侧猛地收拢锁死（带回弹）
        float lockOffsetX = 0.0F;
        float lockDropY = 0.0F;
        float lockJawOpen = 0.0F;
        float lockScaleMul = 1.0F;
        if (!unlocking && lockProg < 1.0F) {
            float ease = 1.0F - (float) Math.pow(1.0F - lockProg, 3.0);
            lockOffsetX = (1.0F - ease) * 0.14F;
            lockDropY = (1.0F - ease) * -0.14F;
            lockJawOpen = (1.0F - ease) * 36.0F;
            lockScaleMul = Mth.lerp(ease, 1.24F, 1.0F);
        }

        // 挣扎拉扯：仅跟随每次音效脉冲短促向外绷紧“震一下”，不持续晃动
        float jolt = Mth.sin(pulse * (float) Math.PI);
        float struggleSpread = jolt * 0.036F;
        float struggleLift = jolt * 0.024F + struggle * 0.010F;
        float jitterX = Mth.sin(phase * 2.4F) * 0.005F * jolt;
        float jitterY = Mth.cos(phase * 2.8F) * 0.004F * jolt;
        float jitterYawDeg = Mth.sin(phase * 2.2F) * 2.0F * jolt;

        // 解铐瞬间：双臂向外甩开、双铐弹开下坠脱离视野
        float unlockSpread = 0.0F;
        float unlockDrop = 0.0F;
        float unlockJawOpen = 0.0F;
        float unlockScaleMul = 1.0F;
        if (unlocking) {
            float easeOut = 1.0F - (float) Math.pow(1.0F - unlockProg, 2.0);
            unlockSpread = easeOut * 0.24F;
            unlockDrop = -easeOut * 0.30F;
            unlockJawOpen = easeOut * 48.0F;
            unlockScaleMul = Math.max(0.05F, 1.0F - unlockProg * 0.75F);
        }

        float baseScale = (slim ? 0.82F : 0.90F) * lockScaleMul * unlockScaleMul;
        float jawOpenDeg = unlocking ? unlockJawOpen : lockJawOpen;
        float leftWristX = (slim ? 0.5F : 1.0F) * PX;
        float rightWristX = (slim ? -0.5F : -1.0F) * PX;

        // 保存并重置左右臂骨骼原姿态，避免污染第三人称缓存
        ArmPoseSnapshot savedLeft = ArmPoseSnapshot.capture(model.leftArm, model.leftSleeve);
        ArmPoseSnapshot savedRight = ArmPoseSnapshot.capture(model.rightArm, model.rightSleeve);
        model.leftArm.resetPose();
        model.leftSleeve.resetPose();
        model.rightArm.resetPose();
        model.rightSleeve.resetPose();
        model.leftArm.setPos(0.0F, 0.0F, 0.0F);
        model.leftSleeve.setPos(0.0F, 0.0F, 0.0F);
        model.rightArm.setPos(0.0F, 0.0F, 0.0F);
        model.rightSleeve.setPos(0.0F, 0.0F, 0.0F);

        try {
            poseStack.pushPose();
            poseStack.translate(walkBobX + jitterX, breatheY + walkBobY + struggleLift + lockDropY + unlockDrop + jitterY, 0.0F);

            // 构建左右臂在相机空间中的局部矩阵（位于下方中央、斜向前内聚）
            float armBaseX = 0.34F + lockOffsetX + struggleSpread + unlockSpread;
            float armBaseY = -0.49F;
            float armBaseZ = -0.14F;
            float yawInDeg = 22.0F - struggleSpread * 75.0F - unlockSpread * 60.0F;
            float pitchUpDeg = -69.0F - struggle * 5.0F;

            Matrix4f leftArmMat = buildFirstPersonArmMatrix(
                    -armBaseX, armBaseY, armBaseZ, -yawInDeg - jitterYawDeg, pitchUpDeg, -14.0F);
            Matrix4f rightArmMat = buildFirstPersonArmMatrix(
                    armBaseX, armBaseY, armBaseZ, yawInDeg + jitterYawDeg, pitchUpDeg, 14.0F);

            Vector3f leftWristCam = transformPoint(leftArmMat, leftWristX, WRIST_Y, 0.0F);
            Vector3f rightWristCam = transformPoint(rightArmMat, rightWristX, WRIST_Y, 0.0F);

            float leftCuffYaw = computeYawToward(leftArmMat, leftWristX, WRIST_Y, rightWristCam);
            float rightCuffYaw = computeYawToward(rightArmMat, rightWristX, WRIST_Y, leftWristCam);

            // 1. 绘制左臂 + 左腕 3D 铐环
            renderSingleFirstPersonArmAndCuff(
                    poseStack, buffer, packedLight, skinTex,
                    model.leftArm, model.leftSleeve, leftArmMat,
                    leftWristX, leftCuffYaw, baseScale, jawOpenDeg, unlocking, unlockProg);

            // 2. 绘制右臂 + 右腕 3D 铐环
            renderSingleFirstPersonArmAndCuff(
                    poseStack, buffer, packedLight, skinTex,
                    model.rightArm, model.rightSleeve, rightArmMat,
                    rightWristX, rightCuffYaw, baseScale, jawOpenDeg, unlocking, unlockProg);

            // 3. 计算左右万向环挂点，在两腕之间实时绘制 3 节互扣 3D 锻钢链条（相机空间向下为 (0, -1, 0)）
            if (!unlocking || unlockProg < 0.60F) {
                Vector3f leftAnchor = computeSwivelAnchor(leftArmMat, leftWristX, leftCuffYaw, baseScale);
                Vector3f rightAnchor = computeSwivelAnchor(rightArmMat, rightWristX, rightCuffYaw, baseScale);
                Handcuffs3DModel.renderDynamicChain(
                        poseStack, buffer, packedLight,
                        leftAnchor, rightAnchor,
                        new Vector3f(0.0F, -1.0F, 0.0F),
                        baseScale, unlocking ? 0.0F : pulse, phase);
            }

            poseStack.popPose();
        } finally {
            savedLeft.restore(model.leftArm, model.leftSleeve);
            savedRight.restore(model.rightArm, model.rightSleeve);
        }
    }

    private static void renderSingleFirstPersonArmAndCuff(PoseStack poseStack, MultiBufferSource buffer, int light,
                                                          ResourceLocation skinTex, ModelPart arm, ModelPart sleeve,
                                                          Matrix4f armMat, float wristX, float cuffYawRad,
                                                          float cuffScale, float jawOpenDeg,
                                                          boolean unlocking, float unlockProg) {
        poseStack.pushPose();
        poseStack.last().pose().mul(armMat);
        // 同步法线矩阵以保证第一人称光照明暗正确
        poseStack.last().normal().mul(new org.joml.Matrix3f(armMat));

        // 渲染玩家手臂皮肤与外套袖子
        arm.render(poseStack, buffer.getBuffer(RenderType.entitySolid(skinTex)), light, OverlayTexture.NO_OVERLAY);
        sleeve.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(skinTex)), light, OverlayTexture.NO_OVERLAY);

        // 在手腕局部坐标绘制 3D 锻钢铐环
        float cuffDrop = unlocking ? (unlockProg * 0.14F) : 0.0F;
        poseStack.pushPose();
        poseStack.translate(wristX, WRIST_Y + cuffDrop, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(cuffYawRad));
        poseStack.scale(cuffScale, cuffScale, cuffScale);
        Handcuffs3DModel.renderCuff(poseStack, buffer, light, true, jawOpenDeg);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static Matrix4f buildFirstPersonArmMatrix(float tx, float ty, float tz,
                                                      float yawDeg, float pitchDeg, float rollDeg) {
        Matrix4f m = new Matrix4f();
        m.translate(tx, ty, tz);
        m.rotateY((float) Math.toRadians(yawDeg));
        m.rotateX((float) Math.toRadians(pitchDeg));
        m.rotateZ((float) Math.toRadians(rollDeg));
        return m;
    }

    private static Vector3f transformPoint(Matrix4f mat, float x, float y, float z) {
        Vector4f v = mat.transform(new Vector4f(x, y, z, 1.0F));
        return new Vector3f(v.x, v.y, v.z);
    }

    private static float computeYawToward(Matrix4f armMat, float wristX, float wristY, Vector3f targetPos) {
        Matrix4f inv = new Matrix4f(armMat).invert();
        Vector4f localTarget = inv.transform(new Vector4f(targetPos.x, targetPos.y, targetPos.z, 1.0F));
        float dx = localTarget.x - wristX;
        float dz = localTarget.z;
        if (dx * dx + dz * dz < 1.0E-6F) {
            return wristX >= 0.0F ? (float) Math.PI : 0.0F;
        }
        return (float) Math.atan2(-dz, dx);
    }

    private static Vector3f computeSwivelAnchor(Matrix4f armMat, float wristX, float cuffYawRad, float scale) {
        Matrix4f m = new Matrix4f(armMat);
        m.translate(wristX, WRIST_Y, 0.0F);
        m.rotateY(cuffYawRad);
        Vector4f v = m.transform(new Vector4f(Handcuffs3DModel.SWIVEL_ANCHOR_PX * PX * scale, 0.0F, 0.0F, 1.0F));
        return new Vector3f(v.x, v.y, v.z);
    }

    private record ArmPoseSnapshot(float ax, float ay, float az, float axr, float ayr, float azr,
                                   float sx, float sy, float sz, float sxr, float syr, float szr) {
        static ArmPoseSnapshot capture(ModelPart arm, ModelPart sleeve) {
            return new ArmPoseSnapshot(
                    arm.x, arm.y, arm.z, arm.xRot, arm.yRot, arm.zRot,
                    sleeve.x, sleeve.y, sleeve.z, sleeve.xRot, sleeve.yRot, sleeve.zRot);
        }

        void restore(ModelPart arm, ModelPart sleeve) {
            arm.setPos(ax, ay, az);
            arm.setRotation(axr, ayr, azr);
            sleeve.setPos(sx, sy, sz);
            sleeve.setRotation(sxr, syr, szr);
        }
    }
}
