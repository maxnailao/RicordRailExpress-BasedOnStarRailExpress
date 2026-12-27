package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.handcuffs.Handcuffs3DModel;
import org.agmas.noellesroles.client.handcuffs.HandcuffsClientState;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 3D 手铐分腕渲染层：
 * <ul>
 *   <li>将左右 3D 锻钢铐环分别绑定到 {@code model.leftArm} 与 {@code model.rightArm} 的手腕骨骼，
 *       自动适配纤细（3px）与宽体（4px）手臂，且两个锁芯盒与万向环座自动朝向对侧手腕。</li>
 *   <li>在左右万向环座的实际模型空间挂点之间动态渲染 3~5 节 90° 交替互扣的 3D 钢链环，
 *       放松时自然重力下垂，挣扎拉扯时瞬间绷直并高频微抖。</li>
 *   <li>支持上铐瞬间的下颚棘轮卡扣锁紧动画，以及解铐/挣脱瞬间的弹开滑落退场演出。</li>
 * </ul>
 */
public class HandCuffsFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    /** 手腕在手臂局部空间的 Y 坐标（像素：0=肩轴心，10=手掌末端，7.8=手腕骨节处） */
    private static final float WRIST_Y_PX = 7.8F;
    private static final float PX = 1.0F / 16.0F;

    public HandCuffsFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible()) return;

        boolean hasNativeCuff = HandCuffsItem.hasHandCuff(player);
        HandcuffsClientState.PlayerCuffVisual visual = HandcuffsClientState.get(player);
        boolean unlocking = !hasNativeCuff && visual != null && visual.isUnlocking();

        if (!hasNativeCuff && !unlocking) {
            // 兼容自定义物品手铐（非原生 HandCuffsItem 时保持原版自定义贴图兜底）
            ItemStack customCuff = io.wifi.starrailexpress.customitem.CustomItemRuntime.getCuffOn(player);
            if (!customCuff.isEmpty()) {
                renderCustomCuffFallback(poseStack, buffer, light, player, customCuff);
            }
            return;
        }

        PlayerModel<AbstractClientPlayer> model = this.getParentModel();
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        float leftWristX = (slim ? 0.5F : 1.0F) * PX;
        float rightWristX = (slim ? -0.5F : -1.0F) * PX;
        float wristY = WRIST_Y_PX * PX;
        float baseScale = slim ? 0.80F : 0.90F;

        float lockProg = visual != null ? visual.lockProgress(partialTick) : 1.0F;
        float unlockProg = unlocking ? visual.unlockProgress(partialTick) : 0.0F;
        // 仅在音效/按键触发的离散脉冲期间让铁链绷直微震，平时保持自然垂弧与稳定佩戴
        float pulse = visual != null ? visual.pulse(partialTick) : 0.0F;
        float jitterPhase = visual != null ? visual.phase(partialTick) : (ageInTicks * 0.12F);

        // 上铐瞬间：轻微张开并带弹性回弹扣紧（0.0 -> 1.0）
        float lockOpenDeg = 0.0F;
        float lockScaleMul = 1.0F;
        if (!unlocking && lockProg < 1.0F) {
            float ease = 1.0F - (float) Math.pow(1.0F - lockProg, 3.0);
            lockOpenDeg = (1.0F - ease) * 34.0F;
            float overshoot = (float) Math.sin(lockProg * Math.PI) * 0.08F;
            lockScaleMul = Mth.lerp(ease, 1.24F, 1.0F) - overshoot * 0.45F;
        }

        // 解铐瞬间：下颚棘轮弹开、双环向外滑落并快速收小消散
        float unlockOpenDeg = 0.0F;
        float unlockDropY = 0.0F;
        float unlockSpread = 0.0F;
        float unlockScaleMul = 1.0F;
        if (unlocking) {
            float easeOut = 1.0F - (float) Math.pow(1.0F - unlockProg, 2.0);
            unlockOpenDeg = easeOut * 46.0F;
            unlockDropY = easeOut * 0.16F;
            unlockSpread = easeOut * 0.07F;
            unlockScaleMul = Math.max(0.05F, 1.0F - unlockProg * 0.85F);
        }

        float cuffScale = baseScale * lockScaleMul * unlockScaleMul;
        float jawOpenDeg = unlocking ? unlockOpenDeg : lockOpenDeg;

        // 计算左右手臂局部变换矩阵与双腕在实体模型空间中的绝对位置
        Matrix4f leftArmMat = buildArmMatrix(model.leftArm);
        Matrix4f rightArmMat = buildArmMatrix(model.rightArm);
        Vector3f leftWristModel = transformPoint(leftArmMat, leftWristX, wristY, 0.0F);
        Vector3f rightWristModel = transformPoint(rightArmMat, rightWristX, wristY, 0.0F);

        // 计算左右铐环绕局部 Y 轴的偏航角，让两边的锁芯盒与万向环座严格正对彼此
        float leftYaw = computeYawTowardTarget(leftArmMat, leftWristX, wristY, rightWristModel);
        float rightYaw = computeYawTowardTarget(rightArmMat, rightWristX, wristY, leftWristModel);

        // 渲染左腕 3D 铐环（绑定到 model.leftArm）
        Vector3f leftSwivelAnchor = renderWristCuff(
                poseStack, buffer, light, model.leftArm, leftArmMat,
                leftWristX + unlockSpread, wristY + unlockDropY,
                leftYaw, cuffScale, jawOpenDeg, pulse, jitterPhase, 1.0F);

        // 渲染右腕 3D 铐环（绑定到 model.rightArm）
        Vector3f rightSwivelAnchor = renderWristCuff(
                poseStack, buffer, light, model.rightArm, rightArmMat,
                rightWristX - unlockSpread, wristY + unlockDropY,
                rightYaw, cuffScale, jawOpenDeg, pulse, jitterPhase, -1.0F);

        // 在两个万向环座挂点之间动态绘制 3~5 节 3D 锻钢链环（解铐前半段仍可见链条松脱下垂）
        if (!unlocking || unlockProg < 0.65F) {
            float chainScale = cuffScale * (unlocking ? (1.0F - unlockProg * 0.4F) : 1.0F);
            // 实体渲染空间中 +Y 为向下（重力方向）
            Handcuffs3DModel.renderDynamicChain(
                    poseStack, buffer, light,
                    leftSwivelAnchor, rightSwivelAnchor,
                    new Vector3f(0.0F, 1.0F, 0.0F),
                    chainScale, unlocking ? 0.0F : pulse, jitterPhase);
        }
    }

    /**
     * 在指定手臂骨骼的手腕处渲染单个 3D 铐环，并返回其万向环座在实体模型空间中的精确挂点坐标。
     */
    private static Vector3f renderWristCuff(PoseStack poseStack, MultiBufferSource buffer, int light,
                                            ModelPart arm, Matrix4f armMat,
                                            float wristX, float wristY, float yawRad,
                                            float scale, float jawOpenDeg, float struggle,
                                            float jitterPhase, float sideSign) {
        // 挣扎时铐环随手腕拉扯产生轻微高频颤动
        float jitterRoll = struggle > 0.01F
                ? (float) Math.sin(jitterPhase * 1.6F + sideSign) * 3.5F * struggle : 0.0F;

        poseStack.pushPose();
        arm.translateAndRotate(poseStack);
        poseStack.translate(wristX, wristY, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(yawRad));
        if (jitterRoll != 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(jitterRoll));
        }
        poseStack.scale(scale, scale, scale);
        // 使用 leftSide=true（锁芯与万向环朝 +X），再借由 yawRad 将 +X 严格对准对侧手腕
        Handcuffs3DModel.renderCuff(poseStack, buffer, light, true, jawOpenDeg);
        poseStack.popPose();

        // 计算局部挂点 (+SWIVEL_ANCHOR_PX * PX * scale, 0, 0) 在实体模型空间的精确位置
        Matrix4f cuffMat = new Matrix4f(armMat);
        cuffMat.translate(wristX, wristY, 0.0F);
        cuffMat.rotateY(yawRad);
        Vector4f anchor = cuffMat.transform(new Vector4f(Handcuffs3DModel.SWIVEL_ANCHOR_PX * PX * scale, 0.0F, 0.0F, 1.0F));
        return new Vector3f(anchor.x, anchor.y, anchor.z);
    }

    private static Matrix4f buildArmMatrix(ModelPart arm) {
        PoseStack tmp = new PoseStack();
        arm.translateAndRotate(tmp);
        return new Matrix4f(tmp.last().pose());
    }

    private static Vector3f transformPoint(Matrix4f mat, float x, float y, float z) {
        Vector4f v = mat.transform(new Vector4f(x, y, z, 1.0F));
        return new Vector3f(v.x, v.y, v.z);
    }

    /**
     * 将对侧手腕位置反变换到当前手臂的局部坐标系，计算使铐环 +X 方向（锁芯与万向环）直指对侧手腕的 Y 轴偏航角。
     */
    private static float computeYawTowardTarget(Matrix4f armMat, float wristX, float wristY, Vector3f targetModelPos) {
        Matrix4f inv = new Matrix4f(armMat).invert();
        Vector4f localTarget = inv.transform(new Vector4f(targetModelPos.x, targetModelPos.y, targetModelPos.z, 1.0F));
        float dx = localTarget.x - wristX;
        float dz = localTarget.z;
        if (dx * dx + dz * dz < 1.0E-6F) {
            return wristX >= 0.0F ? (float) Math.PI : 0.0F;
        }
        // Axis.YP.rotation(theta) 将 (+1,0,0) 旋至 (cos(theta), 0, -sin(theta))
        return (float) Math.atan2(-dz, dx);
    }

    /** 兼容非 HandCuffsItem 的自定义束缚道具 */
    private void renderCustomCuffFallback(PoseStack poseStack, MultiBufferSource buffer, int light,
                                          AbstractClientPlayer player, ItemStack cuffStack) {
        PlayerModel<AbstractClientPlayer> model = this.getParentModel();
        Matrix4f leftMat = buildArmMatrix(model.leftArm);
        Matrix4f rightMat = buildArmMatrix(model.rightArm);
        Vector3f left = transformPoint(leftMat, 0.0F, 10.0F * PX, 0.0F);
        Vector3f right = transformPoint(rightMat, 0.0F, 10.0F * PX, 0.0F);
        Vector3f span = new Vector3f(right).sub(left);
        Vector3f mid = new Vector3f(left).add(right).mul(0.5F);

        Quaternionf quat = null;
        if (span.lengthSquared() > 1.0E-6F) {
            Vector3f xAxis = new Vector3f(span).normalize();
            Vector3f yAxis = new Vector3f(0.0F, -1.0F, 0.0F);
            Vector3f zAxis = new Vector3f(xAxis).cross(yAxis);
            if (zAxis.lengthSquared() > 1.0E-6F) {
                zAxis.normalize();
                yAxis = new Vector3f(zAxis).cross(xAxis);
                Matrix3f basis = new Matrix3f();
                basis.setColumn(0, xAxis);
                basis.setColumn(1, yAxis);
                basis.setColumn(2, zAxis);
                quat = new Quaternionf().setFromNormalized(basis);
            }
        }

        poseStack.pushPose();
        if (quat == null) {
            model.body.translateAndRotate(poseStack);
            poseStack.translate(0.0F, 0.0F, -0.4F);
        } else {
            poseStack.translate(mid.x, mid.y, mid.z);
            poseStack.mulPose(quat);
            poseStack.scale(0.9F, 0.9F, 0.9F);
        }
        ItemRenderer ir = Minecraft.getInstance().getItemRenderer();
        ir.renderStatic(cuffStack, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, poseStack, buffer, player.level(), 0);
        poseStack.popPose();
    }

    @Override
    protected ResourceLocation getTextureLocation(AbstractClientPlayer entity) {
        return Handcuffs3DModel.TEXTURE;
    }
}
