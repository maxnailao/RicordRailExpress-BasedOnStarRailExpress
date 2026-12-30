// Auto-generated 15-bone animated skeletal model for Cat-Ear Black & White Maid Outfit (Slim Alex Fit)
// Target: Minecraft 1.21.1 Fabric (Official Mojang Mappings) — Zero external library dependencies!
// Put texture at: assets/<your_mod_id>/textures/entity/cat_maid_outfit_v2.png

package io.wifi.starrailexpress.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class NekoMaidOutfitModel {
    public static final ResourceLocation TEXTURE =
            io.wifi.starrailexpress.SRE.id("textures/entity/neko_maid_outfit.png");

    // Child bone pivot offsets in Mojang +Y-down local block coordinates
    private static final float LEFT_EAR_OX = 0.1675f, LEFT_EAR_OY = -0.545f, LEFT_EAR_OZ = -0.04875f;
    private static final float RIGHT_EAR_OX = -0.1675f, RIGHT_EAR_OY = -0.545f, RIGHT_EAR_OZ = -0.04875f;
    private static final float TAIL_BASE_OX = 0.0f, TAIL_BASE_OY = 0.778125f, TAIL_BASE_OZ = 0.178125f;
    private static final float TAIL_UPPER_OX = 0.0f, TAIL_UPPER_OY = 0.021875f, TAIL_UPPER_OZ = 0.2875f;
    private static final float SKIRT_FRONT_OX = 0.0f, SKIRT_FRONT_OY = -0.046875f, SKIRT_FRONT_OZ = -0.146875f;
    private static final float SKIRT_BACK_OX = 0.0f, SKIRT_BACK_OY = -0.046875f, SKIRT_BACK_OZ = 0.146875f;
    private static final float SKIRT_LEFT_OX = 0.265625f, SKIRT_LEFT_OY = -0.046875f, SKIRT_LEFT_OZ = 0.0f;
    private static final float SKIRT_RIGHT_OX = -0.265625f, SKIRT_RIGHT_OY = -0.046875f, SKIRT_RIGHT_OZ = 0.0f;

    private static final float LEFT_ARM_INNER_ANCHOR_X = -0.08375f;
    private static final float RIGHT_ARM_INNER_ANCHOR_X = 0.08375f;
    private static final float CLASSIC_ARM_SCALE_X = 1.275f;

    private NekoMaidOutfitModel() {}

    private static void emitQuads(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float[] quads
    ) {
        if (quads.length == 0) return;
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < quads.length; i += 23) {
            float nx = quads[i + 20];
            float ny = quads[i + 21];
            float nz = quads[i + 22];
            for (int v = 0; v < 4; v++) {
                int o = i + v * 5;
                consumer.addVertex(pose, quads[o], quads[o + 1], quads[o + 2])
                        .setColor(255, 255, 255, 255)
                        .setUv(quads[o + 3], quads[o + 4])
                        .setOverlay(packedOverlay)
                        .setLight(packedLight)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }

    /**
     * Renders one pre-baked bone quad buffer inside the given HumanoidModel ModelPart transform.
     * Packed stride = 23 floats per quad: 4 * (x, y, z, u, v) + (nx, ny, nz).
     */
    public static void renderBone(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            ModelPart parentBone,
            float[] quads
    ) {
        if (quads.length == 0) return;
        poseStack.pushPose();
        parentBone.translateAndRotate(poseStack);
        emitQuads(poseStack, consumer, packedLight, packedOverlay, quads);
        poseStack.popPose();
    }

    private static void renderArmBone(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            ModelPart parentBone,
            float[] quads,
            boolean slimArms,
            float innerAnchorX
    ) {
        if (quads.length == 0) return;
        poseStack.pushPose();
        parentBone.translateAndRotate(poseStack);
        if (!slimArms) {
            poseStack.translate(innerAnchorX, 0.0f, 0.0f);
            poseStack.scale(CLASSIC_ARM_SCALE_X, 1.0f, 1.0f);
            poseStack.translate(-innerAnchorX, 0.0f, 0.0f);
        }
        emitQuads(poseStack, consumer, packedLight, packedOverlay, quads);
        poseStack.popPose();
    }

    /**
     * Renders the complete animated 15-bone Neko Maid Outfit (defaults to Slim/Alex arms).
     */
    public static void renderAnimated(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            PlayerModel<?> parent,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float phaseSeed
    ) {
        renderAnimated(poseStack, consumer, packedLight, packedOverlay, parent,
                limbSwing, limbSwingAmount, ageInTicks, phaseSeed, true);
    }

    /**
     * Renders the complete animated 15-bone Neko Maid Outfit with automatic Slim (3px) / Classic (4px) arm fitting.
     */
    public static void renderAnimated(
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            PlayerModel<?> parent,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float phaseSeed,
            boolean slimArms
    ) {
        float timeSec = ageInTicks * 0.05f;
        float move = Mth.clamp(limbSwingAmount, 0.0f, 1.0f);

        // --- 1. Cat Ear Animation (left-right sway + walking bounce + periodic cute asymmetric ear twitch) ---
        float earSwayZ = 0.095f * Mth.sin(timeSec * 2.2f + phaseSeed);
        float earBreathZ = 0.055f * Mth.sin(timeSec * 3.1f + phaseSeed * 0.5f)
                + 0.085f * move * Mth.abs(Mth.sin(limbSwing * 0.6662f));
        float earPitchX = -0.055f * move * Mth.cos(limbSwing * 1.3324f);

        float twitchPeriod = 7.4f;
        float twitchDur = 0.36f;
        float cycle = (timeSec + Math.abs(phaseSeed) * 1.7f) % twitchPeriod;
        float leftTwitchZ = 0.0f;
        float leftTwitchY = 0.0f;
        float rightTwitchZ = 0.0f;
        float rightTwitchY = 0.0f;
        if (cycle < twitchDur) {
            float u = cycle / twitchDur;
            float env = Mth.sin(u * Mth.PI);
            float flick = Mth.sin(u * Mth.TWO_PI) * env;
            leftTwitchZ = 0.28f * flick;
            leftTwitchY = -0.14f * env;
        } else if (cycle >= twitchPeriod * 0.5f && cycle < twitchPeriod * 0.5f + twitchDur) {
            float u = (cycle - twitchPeriod * 0.5f) / twitchDur;
            float env = Mth.sin(u * Mth.PI);
            float flick = Mth.sin(u * Mth.TWO_PI) * env;
            rightTwitchZ = -0.28f * flick;
            rightTwitchY = 0.14f * env;
        }

        float leftEarRollZ = earSwayZ + earBreathZ + leftTwitchZ;
        float rightEarRollZ = earSwayZ - earBreathZ + rightTwitchZ;

        // Render Head + Enlarged Headdress + Animated Left/Right Cat Ears
        poseStack.pushPose();
        parent.head.translateAndRotate(poseStack);
        emitQuads(poseStack, consumer, packedLight, packedOverlay, HEAD);

        poseStack.pushPose();
        poseStack.translate(LEFT_EAR_OX, LEFT_EAR_OY, LEFT_EAR_OZ);
        poseStack.mulPose(Axis.ZP.rotation(leftEarRollZ));
        poseStack.mulPose(Axis.YP.rotation(leftTwitchY));
        poseStack.mulPose(Axis.XP.rotation(earPitchX));
        emitQuads(poseStack, consumer, packedLight, packedOverlay, LEFT_EAR);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(RIGHT_EAR_OX, RIGHT_EAR_OY, RIGHT_EAR_OZ);
        poseStack.mulPose(Axis.ZP.rotation(rightEarRollZ));
        poseStack.mulPose(Axis.YP.rotation(rightTwitchY));
        poseStack.mulPose(Axis.XP.rotation(earPitchX));
        emitQuads(poseStack, consumer, packedLight, packedOverlay, RIGHT_EAR);
        poseStack.popPose();
        poseStack.popPose();

        // --- 2. 2-Segment Fluid Cat Tail Left-Right Sway Animation ---
        float tailIdle = Mth.sin(timeSec * 2.4f + phaseSeed);
        float tailWalk = Mth.sin(limbSwing * 0.6662f);
        float tailBaseYaw = 0.28f * tailIdle + 0.22f * move * tailWalk;
        float tailBaseRoll = 0.08f * tailIdle + 0.08f * move * tailWalk;
        float tailBasePitch = 0.045f * Mth.cos(timeSec * 4.8f + phaseSeed) - 0.075f * move;

        float tailLagIdle = Mth.sin(timeSec * 2.4f + phaseSeed - 0.90f);
        float tailLagWalk = Mth.sin(limbSwing * 0.6662f - 0.90f);
        float tailUpperYaw = 0.28f * tailLagIdle + 0.22f * move * tailLagWalk;
        float tailUpperRoll = 0.19f * tailLagIdle + 0.16f * move * tailLagWalk;
        float tailUpperPitch = 0.04f * Mth.sin(timeSec * 2.4f + phaseSeed - 0.50f);

        // Render Body + Chained Animated Cat Tail (body -> tail_base -> tail_upper)
        poseStack.pushPose();
        parent.body.translateAndRotate(poseStack);
        emitQuads(poseStack, consumer, packedLight, packedOverlay, BODY);

        poseStack.pushPose();
        poseStack.translate(TAIL_BASE_OX, TAIL_BASE_OY, TAIL_BASE_OZ);
        poseStack.mulPose(Axis.YP.rotation(tailBaseYaw));
        poseStack.mulPose(Axis.ZP.rotation(tailBaseRoll));
        poseStack.mulPose(Axis.XP.rotation(tailBasePitch));
        emitQuads(poseStack, consumer, packedLight, packedOverlay, TAIL_BASE);

        poseStack.pushPose();
        poseStack.translate(TAIL_UPPER_OX, TAIL_UPPER_OY, TAIL_UPPER_OZ);
        poseStack.mulPose(Axis.YP.rotation(tailUpperYaw));
        poseStack.mulPose(Axis.ZP.rotation(tailUpperRoll));
        poseStack.mulPose(Axis.XP.rotation(tailUpperPitch));
        emitQuads(poseStack, consumer, packedLight, packedOverlay, TAIL_UPPER);
        poseStack.popPose();
        poseStack.popPose();
        poseStack.popPose();

        // --- 3. 4-Panel Hinged Dynamic Skirt (Hip-Anchored for Zero Crouch/Sprint/Sit Clipping!) ---
        float hipX = (parent.leftLeg.x + parent.rightLeg.x) * 0.5f;
        float hipY = (parent.leftLeg.y + parent.rightLeg.y) * 0.5f;
        float hipZ = (parent.leftLeg.z + parent.rightLeg.z) * 0.5f;
        float crouchFactor = Mth.clamp(parent.body.xRot / 0.5f, 0.0f, 1.0f);
        float frontLeg = Math.max(0.0f, Math.max(-parent.leftLeg.xRot, -parent.rightLeg.xRot));
        float backLeg = Math.max(0.0f, Math.max(parent.leftLeg.xRot, parent.rightLeg.xRot));
        // Detect sitting/riding smoothly: BOTH legs swing strongly forward (~1.41 rad)
        float bothLegsFwd = Math.min(Math.max(0.0f, -parent.leftLeg.xRot), Math.max(0.0f, -parent.rightLeg.xRot));
        float sitFactor = Mth.clamp((bothLegsFwd - 0.55f) / 0.70f, 0.0f, 1.0f);

        // Settle skirt waist slightly down when crouching; lift slightly up when sitting so lap drape clears horizontal thighs
        float skirtY = hipY + 0.55f * crouchFactor - 0.50f * sitFactor;
        float frontPanelXRot = -Mth.clamp(frontLeg * 0.94f + crouchFactor * 0.08f, 0.0f, 1.42f);
        // When sitting, raise front skirt hinge above horizontal thigh tops (y_mojang ~9.86px) to drape cleanly over the lap
        float frontSitLiftY = -1.65f / 16.0f * sitFactor;
        float frontSitFwdZ = -0.35f / 16.0f * sitFactor;
        float backPanelXRot = Mth.clamp(backLeg * 0.84f + crouchFactor * 0.24f, 0.0f, 1.10f);
        float sideFlareZ = Mth.clamp((frontLeg + backLeg) * 0.14f + crouchFactor * 0.08f + sitFactor * 0.34f, 0.0f, 0.72f);
        float sideSitLiftY = -0.60f / 16.0f * sitFactor;
        float sideSitFwdXRot = -0.45f * sitFactor;

        poseStack.pushPose();
        poseStack.translate(hipX / 16.0f, skirtY / 16.0f, hipZ / 16.0f);
        if (parent.body.zRot != 0.0f) {
            poseStack.mulPose(Axis.ZP.rotation(parent.body.zRot));
        }
        if (parent.body.yRot != 0.0f) {
            poseStack.mulPose(Axis.YP.rotation(parent.body.yRot));
        }
        emitQuads(poseStack, consumer, packedLight, packedOverlay, SKIRT_WAIST);

        poseStack.pushPose();
        poseStack.translate(SKIRT_FRONT_OX, SKIRT_FRONT_OY + frontSitLiftY, SKIRT_FRONT_OZ + frontSitFwdZ);
        poseStack.mulPose(Axis.XP.rotation(frontPanelXRot));
        emitQuads(poseStack, consumer, packedLight, packedOverlay, SKIRT_FRONT);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(SKIRT_BACK_OX, SKIRT_BACK_OY, SKIRT_BACK_OZ);
        poseStack.mulPose(Axis.XP.rotation(backPanelXRot));
        emitQuads(poseStack, consumer, packedLight, packedOverlay, SKIRT_BACK);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(SKIRT_LEFT_OX, SKIRT_LEFT_OY + sideSitLiftY, SKIRT_LEFT_OZ);
        poseStack.mulPose(Axis.ZP.rotation(-sideFlareZ));
        if (sideSitFwdXRot != 0.0f) {
            poseStack.mulPose(Axis.XP.rotation(sideSitFwdXRot));
        }
        emitQuads(poseStack, consumer, packedLight, packedOverlay, SKIRT_LEFT);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(SKIRT_RIGHT_OX, SKIRT_RIGHT_OY + sideSitLiftY, SKIRT_RIGHT_OZ);
        poseStack.mulPose(Axis.ZP.rotation(sideFlareZ));
        if (sideSitFwdXRot != 0.0f) {
            poseStack.mulPose(Axis.XP.rotation(sideSitFwdXRot));
        }
        emitQuads(poseStack, consumer, packedLight, packedOverlay, SKIRT_RIGHT);
        poseStack.popPose();
        poseStack.popPose();

        // --- 4. Limbs (Sleeves, Cuffs, White Socks & Mary Jane Shoes) ---
        renderArmBone(poseStack, consumer, packedLight, packedOverlay, parent.leftArm, LEFT_ARM, slimArms, LEFT_ARM_INNER_ANCHOR_X);
        renderArmBone(poseStack, consumer, packedLight, packedOverlay, parent.rightArm, RIGHT_ARM, slimArms, RIGHT_ARM_INNER_ANCHOR_X);
        renderBone(poseStack, consumer, packedLight, packedOverlay, parent.leftLeg, LEFT_LEG);
        renderBone(poseStack, consumer, packedLight, packedOverlay, parent.rightLeg, RIGHT_LEG);
    }

    // Bone 'head' — 8 cubes, 48 quads
    public static final float[] HEAD = build_HEAD();
    private static float[] build_HEAD() {
        return new float[] {
            0.28625f, -0.559375f, -0.090625f, 0.002734f, 0.002734f, 0.28625f, -0.5325f, -0.090625f, 0.002734f, 0.122266f, -0.28625f, -0.5325f, -0.090625f, 0.122266f, 0.122266f, -0.28625f, -0.559375f, -0.090625f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.28625f, -0.559375f, -0.021875f, 0.002734f, 0.002734f, -0.28625f, -0.5325f, -0.021875f, 0.002734f, 0.122266f, 0.28625f, -0.5325f, -0.021875f, 0.122266f, 0.122266f, 0.28625f, -0.559375f, -0.021875f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.28625f, -0.559375f, -0.021875f, 0.002734f, 0.002734f, 0.28625f, -0.5325f, -0.021875f, 0.002734f, 0.122266f, 0.28625f, -0.5325f, -0.090625f, 0.122266f, 0.122266f, 0.28625f, -0.559375f, -0.090625f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.28625f, -0.559375f, -0.090625f, 0.002734f, 0.002734f, -0.28625f, -0.5325f, -0.090625f, 0.002734f, 0.122266f, -0.28625f, -0.5325f, -0.021875f, 0.122266f, 0.122266f, -0.28625f, -0.559375f, -0.021875f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.28625f, -0.559375f, -0.090625f, 0.002734f, 0.002734f, -0.28625f, -0.559375f, -0.021875f, 0.002734f, 0.122266f, 0.28625f, -0.559375f, -0.021875f, 0.122266f, 0.122266f, 0.28625f, -0.559375f, -0.090625f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.28625f, -0.5325f, -0.021875f, 0.002734f, 0.002734f, -0.28625f, -0.5325f, -0.090625f, 0.002734f, 0.122266f, 0.28625f, -0.5325f, -0.090625f, 0.122266f, 0.122266f, 0.28625f, -0.5325f, -0.021875f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.3075f, -0.55f, -0.084375f, 0.002734f, 0.002734f, 0.3075f, -0.3625f, -0.084375f, 0.002734f, 0.122266f, 0.284375f, -0.3625f, -0.084375f, 0.122266f, 0.122266f, 0.284375f, -0.55f, -0.084375f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            0.284375f, -0.55f, -0.028125f, 0.002734f, 0.002734f, 0.284375f, -0.3625f, -0.028125f, 0.002734f, 0.122266f, 0.3075f, -0.3625f, -0.028125f, 0.122266f, 0.122266f, 0.3075f, -0.55f, -0.028125f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.3075f, -0.55f, -0.028125f, 0.002734f, 0.002734f, 0.3075f, -0.3625f, -0.028125f, 0.002734f, 0.122266f, 0.3075f, -0.3625f, -0.084375f, 0.122266f, 0.122266f, 0.3075f, -0.55f, -0.084375f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            0.284375f, -0.55f, -0.084375f, 0.002734f, 0.002734f, 0.284375f, -0.3625f, -0.084375f, 0.002734f, 0.122266f, 0.284375f, -0.3625f, -0.028125f, 0.122266f, 0.122266f, 0.284375f, -0.55f, -0.028125f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            0.284375f, -0.55f, -0.084375f, 0.002734f, 0.002734f, 0.284375f, -0.55f, -0.028125f, 0.002734f, 0.122266f, 0.3075f, -0.55f, -0.028125f, 0.122266f, 0.122266f, 0.3075f, -0.55f, -0.084375f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            0.284375f, -0.3625f, -0.028125f, 0.002734f, 0.002734f, 0.284375f, -0.3625f, -0.084375f, 0.002734f, 0.122266f, 0.3075f, -0.3625f, -0.084375f, 0.122266f, 0.122266f, 0.3075f, -0.3625f, -0.028125f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.284375f, -0.55f, -0.084375f, 0.002734f, 0.002734f, -0.284375f, -0.3625f, -0.084375f, 0.002734f, 0.122266f, -0.3075f, -0.3625f, -0.084375f, 0.122266f, 0.122266f, -0.3075f, -0.55f, -0.084375f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.3075f, -0.55f, -0.028125f, 0.002734f, 0.002734f, -0.3075f, -0.3625f, -0.028125f, 0.002734f, 0.122266f, -0.284375f, -0.3625f, -0.028125f, 0.122266f, 0.122266f, -0.284375f, -0.55f, -0.028125f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.284375f, -0.55f, -0.028125f, 0.002734f, 0.002734f, -0.284375f, -0.3625f, -0.028125f, 0.002734f, 0.122266f, -0.284375f, -0.3625f, -0.084375f, 0.122266f, 0.122266f, -0.284375f, -0.55f, -0.084375f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.3075f, -0.55f, -0.084375f, 0.002734f, 0.002734f, -0.3075f, -0.3625f, -0.084375f, 0.002734f, 0.122266f, -0.3075f, -0.3625f, -0.028125f, 0.122266f, 0.122266f, -0.3075f, -0.55f, -0.028125f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.3075f, -0.55f, -0.084375f, 0.002734f, 0.002734f, -0.3075f, -0.55f, -0.028125f, 0.002734f, 0.122266f, -0.284375f, -0.55f, -0.028125f, 0.122266f, 0.122266f, -0.284375f, -0.55f, -0.084375f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.3075f, -0.3625f, -0.028125f, 0.002734f, 0.002734f, -0.3075f, -0.3625f, -0.084375f, 0.002734f, 0.122266f, -0.284375f, -0.3625f, -0.084375f, 0.122266f, 0.122266f, -0.284375f, -0.3625f, -0.028125f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.103125f, -0.626037f, -0.142039f, 0.002734f, 0.252734f, 0.103125f, -0.548662f, -0.109989f, 0.002734f, 0.372266f, -0.103125f, -0.548662f, -0.109989f, 0.122266f, 0.372266f, -0.103125f, -0.626037f, -0.142039f, 0.122266f, 0.252734f, -0.0f, 0.38268f, -0.92388f,
            -0.103125f, -0.638713f, -0.111435f, 0.002734f, 0.252734f, -0.103125f, -0.561338f, -0.079386f, 0.002734f, 0.372266f, 0.103125f, -0.561338f, -0.079386f, 0.122266f, 0.372266f, 0.103125f, -0.638713f, -0.111435f, 0.122266f, 0.252734f, -0.0f, -0.38268f, 0.92388f,
            0.103125f, -0.638713f, -0.111435f, 0.002734f, 0.252734f, 0.103125f, -0.561338f, -0.079386f, 0.002734f, 0.372266f, 0.103125f, -0.548662f, -0.109989f, 0.122266f, 0.372266f, 0.103125f, -0.626037f, -0.142039f, 0.122266f, 0.252734f, 1.0f, -0.0f, -0.0f,
            -0.103125f, -0.626037f, -0.142039f, 0.002734f, 0.252734f, -0.103125f, -0.548662f, -0.109989f, 0.002734f, 0.372266f, -0.103125f, -0.561338f, -0.079386f, 0.122266f, 0.372266f, -0.103125f, -0.638713f, -0.111435f, 0.122266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.103125f, -0.626037f, -0.142039f, 0.002734f, 0.002734f, -0.103125f, -0.638713f, -0.111435f, 0.002734f, 0.122266f, 0.103125f, -0.638713f, -0.111435f, 0.122266f, 0.122266f, 0.103125f, -0.626037f, -0.142039f, 0.122266f, 0.002734f, -0.0f, -0.92388f, -0.38268f,
            -0.103125f, -0.561338f, -0.079386f, 0.002734f, 0.002734f, -0.103125f, -0.548662f, -0.109989f, 0.002734f, 0.122266f, 0.103125f, -0.548662f, -0.109989f, 0.122266f, 0.122266f, 0.103125f, -0.561338f, -0.079386f, 0.122266f, 0.002734f, -0.0f, 0.92388f, 0.38268f,
            0.221875f, -0.606048f, -0.131323f, 0.002734f, 0.252734f, 0.221875f, -0.542531f, -0.105013f, 0.002734f, 0.372266f, 0.096875f, -0.542531f, -0.105013f, 0.122266f, 0.372266f, 0.096875f, -0.606048f, -0.131323f, 0.122266f, 0.252734f, -0.0f, 0.38268f, -0.92388f,
            0.096875f, -0.618485f, -0.101296f, 0.002734f, 0.252734f, 0.096875f, -0.554969f, -0.074987f, 0.002734f, 0.372266f, 0.221875f, -0.554969f, -0.074987f, 0.122266f, 0.372266f, 0.221875f, -0.618485f, -0.101296f, 0.122266f, 0.252734f, -0.0f, -0.38268f, 0.92388f,
            0.221875f, -0.618485f, -0.101296f, 0.002734f, 0.252734f, 0.221875f, -0.554969f, -0.074987f, 0.002734f, 0.372266f, 0.221875f, -0.542531f, -0.105013f, 0.122266f, 0.372266f, 0.221875f, -0.606048f, -0.131323f, 0.122266f, 0.252734f, 1.0f, 0.0f, -0.0f,
            0.096875f, -0.606048f, -0.131323f, 0.002734f, 0.252734f, 0.096875f, -0.542531f, -0.105013f, 0.002734f, 0.372266f, 0.096875f, -0.554969f, -0.074987f, 0.122266f, 0.372266f, 0.096875f, -0.618485f, -0.101296f, 0.122266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            0.096875f, -0.606048f, -0.131323f, 0.002734f, 0.002734f, 0.096875f, -0.618485f, -0.101296f, 0.002734f, 0.122266f, 0.221875f, -0.618485f, -0.101296f, 0.122266f, 0.122266f, 0.221875f, -0.606048f, -0.131323f, 0.122266f, 0.002734f, -0.0f, -0.92388f, -0.38268f,
            0.096875f, -0.554969f, -0.074987f, 0.002734f, 0.002734f, 0.096875f, -0.542531f, -0.105013f, 0.002734f, 0.122266f, 0.221875f, -0.542531f, -0.105013f, 0.122266f, 0.122266f, 0.221875f, -0.554969f, -0.074987f, 0.122266f, 0.002734f, -0.0f, 0.92388f, 0.38268f,
            -0.096875f, -0.606048f, -0.131323f, 0.002734f, 0.252734f, -0.096875f, -0.542531f, -0.105013f, 0.002734f, 0.372266f, -0.221875f, -0.542531f, -0.105013f, 0.122266f, 0.372266f, -0.221875f, -0.606048f, -0.131323f, 0.122266f, 0.252734f, -0.0f, 0.38268f, -0.92388f,
            -0.221875f, -0.618485f, -0.101296f, 0.002734f, 0.252734f, -0.221875f, -0.554969f, -0.074987f, 0.002734f, 0.372266f, -0.096875f, -0.554969f, -0.074987f, 0.122266f, 0.372266f, -0.096875f, -0.618485f, -0.101296f, 0.122266f, 0.252734f, -0.0f, -0.38268f, 0.92388f,
            -0.096875f, -0.618485f, -0.101296f, 0.002734f, 0.252734f, -0.096875f, -0.554969f, -0.074987f, 0.002734f, 0.372266f, -0.096875f, -0.542531f, -0.105013f, 0.122266f, 0.372266f, -0.096875f, -0.606048f, -0.131323f, 0.122266f, 0.252734f, 1.0f, 0.0f, -0.0f,
            -0.221875f, -0.606048f, -0.131323f, 0.002734f, 0.252734f, -0.221875f, -0.542531f, -0.105013f, 0.002734f, 0.372266f, -0.221875f, -0.554969f, -0.074987f, 0.122266f, 0.372266f, -0.221875f, -0.618485f, -0.101296f, 0.122266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.221875f, -0.606048f, -0.131323f, 0.002734f, 0.002734f, -0.221875f, -0.618485f, -0.101296f, 0.002734f, 0.122266f, -0.096875f, -0.618485f, -0.101296f, 0.122266f, 0.122266f, -0.096875f, -0.606048f, -0.131323f, 0.122266f, 0.002734f, -0.0f, -0.92388f, -0.38268f,
            -0.221875f, -0.554969f, -0.074987f, 0.002734f, 0.002734f, -0.221875f, -0.542531f, -0.105013f, 0.002734f, 0.122266f, -0.096875f, -0.542531f, -0.105013f, 0.122266f, 0.122266f, -0.096875f, -0.554969f, -0.074987f, 0.122266f, 0.002734f, -0.0f, 0.92388f, 0.38268f,
            0.315625f, -0.5425f, -0.105f, 0.002734f, 0.252734f, 0.315625f, -0.421875f, -0.105f, 0.002734f, 0.372266f, 0.2925f, -0.421875f, -0.105f, 0.122266f, 0.372266f, 0.2925f, -0.5425f, -0.105f, 0.122266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            0.2925f, -0.5425f, -0.07f, 0.002734f, 0.252734f, 0.2925f, -0.421875f, -0.07f, 0.002734f, 0.372266f, 0.315625f, -0.421875f, -0.07f, 0.122266f, 0.372266f, 0.315625f, -0.5425f, -0.07f, 0.122266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.315625f, -0.5425f, -0.07f, 0.002734f, 0.252734f, 0.315625f, -0.421875f, -0.07f, 0.002734f, 0.372266f, 0.315625f, -0.421875f, -0.105f, 0.122266f, 0.372266f, 0.315625f, -0.5425f, -0.105f, 0.122266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            0.2925f, -0.5425f, -0.105f, 0.002734f, 0.252734f, 0.2925f, -0.421875f, -0.105f, 0.002734f, 0.372266f, 0.2925f, -0.421875f, -0.07f, 0.122266f, 0.372266f, 0.2925f, -0.5425f, -0.07f, 0.122266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            0.2925f, -0.5425f, -0.105f, 0.002734f, 0.252734f, 0.2925f, -0.5425f, -0.07f, 0.002734f, 0.372266f, 0.315625f, -0.5425f, -0.07f, 0.122266f, 0.372266f, 0.315625f, -0.5425f, -0.105f, 0.122266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            0.2925f, -0.421875f, -0.07f, 0.002734f, 0.252734f, 0.2925f, -0.421875f, -0.105f, 0.002734f, 0.372266f, 0.315625f, -0.421875f, -0.105f, 0.122266f, 0.372266f, 0.315625f, -0.421875f, -0.07f, 0.122266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.2925f, -0.5425f, -0.105f, 0.002734f, 0.252734f, -0.2925f, -0.421875f, -0.105f, 0.002734f, 0.372266f, -0.315625f, -0.421875f, -0.105f, 0.122266f, 0.372266f, -0.315625f, -0.5425f, -0.105f, 0.122266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.315625f, -0.5425f, -0.07f, 0.002734f, 0.252734f, -0.315625f, -0.421875f, -0.07f, 0.002734f, 0.372266f, -0.2925f, -0.421875f, -0.07f, 0.122266f, 0.372266f, -0.2925f, -0.5425f, -0.07f, 0.122266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.2925f, -0.5425f, -0.07f, 0.002734f, 0.252734f, -0.2925f, -0.421875f, -0.07f, 0.002734f, 0.372266f, -0.2925f, -0.421875f, -0.105f, 0.122266f, 0.372266f, -0.2925f, -0.5425f, -0.105f, 0.122266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.315625f, -0.5425f, -0.105f, 0.002734f, 0.252734f, -0.315625f, -0.421875f, -0.105f, 0.002734f, 0.372266f, -0.315625f, -0.421875f, -0.07f, 0.122266f, 0.372266f, -0.315625f, -0.5425f, -0.07f, 0.122266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.315625f, -0.5425f, -0.105f, 0.002734f, 0.252734f, -0.315625f, -0.5425f, -0.07f, 0.002734f, 0.372266f, -0.2925f, -0.5425f, -0.07f, 0.122266f, 0.372266f, -0.2925f, -0.5425f, -0.105f, 0.122266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.315625f, -0.421875f, -0.07f, 0.002734f, 0.252734f, -0.315625f, -0.421875f, -0.105f, 0.002734f, 0.372266f, -0.2925f, -0.421875f, -0.105f, 0.122266f, 0.372266f, -0.2925f, -0.421875f, -0.07f, 0.122266f, 0.252734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'left_ear' — 5 cubes, 30 quads
    public static final float[] LEFT_EAR = build_LEFT_EAR();
    private static float[] build_LEFT_EAR() {
        return new float[] {
            0.114631f, -0.015432f, -0.04f, 0.002734f, 0.127734f, 0.089039f, 0.046352f, -0.04f, 0.002734f, 0.247266f, -0.095736f, -0.030184f, -0.04f, 0.122266f, 0.247266f, -0.070144f, -0.091969f, -0.04f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.070144f, -0.091969f, 0.04f, 0.002734f, 0.127734f, -0.095736f, -0.030184f, 0.04f, 0.002734f, 0.247266f, 0.089039f, 0.046352f, 0.04f, 0.122266f, 0.247266f, 0.114631f, -0.015432f, 0.04f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.114631f, -0.015432f, 0.04f, 0.002734f, 0.127734f, 0.089039f, 0.046352f, 0.04f, 0.002734f, 0.247266f, 0.089039f, 0.046352f, -0.04f, 0.122266f, 0.247266f, 0.114631f, -0.015432f, -0.04f, 0.122266f, 0.127734f, 0.92388f, 0.38268f, -0.0f,
            -0.070144f, -0.091969f, -0.04f, 0.002734f, 0.127734f, -0.095736f, -0.030184f, -0.04f, 0.002734f, 0.247266f, -0.095736f, -0.030184f, 0.04f, 0.122266f, 0.247266f, -0.070144f, -0.091969f, 0.04f, 0.122266f, 0.127734f, -0.92388f, -0.38268f, -0.0f,
            -0.070144f, -0.091969f, -0.04f, 0.002734f, 0.127734f, -0.070144f, -0.091969f, 0.04f, 0.002734f, 0.247266f, 0.114631f, -0.015432f, 0.04f, 0.122266f, 0.247266f, 0.114631f, -0.015432f, -0.04f, 0.122266f, 0.127734f, 0.38268f, -0.92388f, -0.0f,
            -0.095736f, -0.030184f, 0.04f, 0.002734f, 0.127734f, -0.095736f, -0.030184f, -0.04f, 0.002734f, 0.247266f, 0.089039f, 0.046352f, -0.04f, 0.122266f, 0.247266f, 0.089039f, 0.046352f, 0.04f, 0.122266f, 0.127734f, -0.38268f, 0.92388f, -0.0f,
            0.103302f, -0.076274f, -0.03375f, 0.002734f, 0.127734f, 0.081059f, -0.022573f, -0.03375f, 0.002734f, 0.247266f, -0.043665f, -0.074236f, -0.03375f, 0.122266f, 0.247266f, -0.021422f, -0.127936f, -0.03375f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.021422f, -0.127936f, 0.03375f, 0.002734f, 0.127734f, -0.043665f, -0.074236f, 0.03375f, 0.002734f, 0.247266f, 0.081059f, -0.022573f, 0.03375f, 0.122266f, 0.247266f, 0.103302f, -0.076274f, 0.03375f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.103302f, -0.076274f, 0.03375f, 0.002734f, 0.127734f, 0.081059f, -0.022573f, 0.03375f, 0.002734f, 0.247266f, 0.081059f, -0.022573f, -0.03375f, 0.122266f, 0.247266f, 0.103302f, -0.076274f, -0.03375f, 0.122266f, 0.127734f, 0.92388f, 0.38268f, -0.0f,
            -0.021422f, -0.127936f, -0.03375f, 0.002734f, 0.127734f, -0.043665f, -0.074236f, -0.03375f, 0.002734f, 0.247266f, -0.043665f, -0.074236f, 0.03375f, 0.122266f, 0.247266f, -0.021422f, -0.127936f, 0.03375f, 0.122266f, 0.127734f, -0.92388f, -0.38268f, -0.0f,
            -0.021422f, -0.127936f, -0.03375f, 0.002734f, 0.127734f, -0.021422f, -0.127936f, 0.03375f, 0.002734f, 0.247266f, 0.103302f, -0.076274f, 0.03375f, 0.122266f, 0.247266f, 0.103302f, -0.076274f, -0.03375f, 0.122266f, 0.127734f, 0.38268f, -0.92388f, -0.0f,
            -0.043665f, -0.074236f, 0.03375f, 0.002734f, 0.127734f, -0.043665f, -0.074236f, -0.03375f, 0.002734f, 0.247266f, 0.081059f, -0.022573f, -0.03375f, 0.122266f, 0.247266f, 0.081059f, -0.022573f, 0.03375f, 0.122266f, 0.127734f, -0.38268f, 0.92388f, -0.0f,
            0.085119f, -0.127101f, -0.0275f, 0.002734f, 0.127734f, 0.06742f, -0.084372f, -0.0275f, 0.002734f, 0.247266f, 0.007368f, -0.109246f, -0.0275f, 0.122266f, 0.247266f, 0.025067f, -0.151976f, -0.0275f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            0.025067f, -0.151976f, 0.02625f, 0.002734f, 0.127734f, 0.007368f, -0.109246f, 0.02625f, 0.002734f, 0.247266f, 0.06742f, -0.084372f, 0.02625f, 0.122266f, 0.247266f, 0.085119f, -0.127101f, 0.02625f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.085119f, -0.127101f, 0.02625f, 0.002734f, 0.127734f, 0.06742f, -0.084372f, 0.02625f, 0.002734f, 0.247266f, 0.06742f, -0.084372f, -0.0275f, 0.122266f, 0.247266f, 0.085119f, -0.127101f, -0.0275f, 0.122266f, 0.127734f, 0.92388f, 0.38268f, -0.0f,
            0.025067f, -0.151976f, -0.0275f, 0.002734f, 0.127734f, 0.007368f, -0.109246f, -0.0275f, 0.002734f, 0.247266f, 0.007368f, -0.109246f, 0.02625f, 0.122266f, 0.247266f, 0.025067f, -0.151976f, 0.02625f, 0.122266f, 0.127734f, -0.92388f, -0.38268f, -0.0f,
            0.025067f, -0.151976f, -0.0275f, 0.002734f, 0.127734f, 0.025067f, -0.151976f, 0.02625f, 0.002734f, 0.247266f, 0.085119f, -0.127101f, 0.02625f, 0.122266f, 0.247266f, 0.085119f, -0.127101f, -0.0275f, 0.122266f, 0.127734f, 0.38268f, -0.92388f, -0.0f,
            0.007368f, -0.109246f, 0.02625f, 0.002734f, 0.127734f, 0.007368f, -0.109246f, -0.0275f, 0.002734f, 0.247266f, 0.06742f, -0.084372f, -0.0275f, 0.122266f, 0.247266f, 0.06742f, -0.084372f, 0.02625f, 0.122266f, 0.127734f, -0.38268f, 0.92388f, -0.0f,
            0.085323f, -0.029602f, -0.0475f, 0.127734f, 0.127734f, 0.064275f, 0.021212f, -0.0475f, 0.127734f, 0.247266f, -0.062758f, -0.031407f, -0.0475f, 0.247266f, 0.247266f, -0.041711f, -0.082221f, -0.0475f, 0.247266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.041711f, -0.082221f, -0.03f, 0.127734f, 0.127734f, -0.062758f, -0.031407f, -0.03f, 0.127734f, 0.247266f, 0.064275f, 0.021212f, -0.03f, 0.247266f, 0.247266f, 0.085323f, -0.029602f, -0.03f, 0.247266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.085323f, -0.029602f, -0.03f, 0.127734f, 0.127734f, 0.064275f, 0.021212f, -0.03f, 0.127734f, 0.247266f, 0.064275f, 0.021212f, -0.0475f, 0.247266f, 0.247266f, 0.085323f, -0.029602f, -0.0475f, 0.247266f, 0.127734f, 0.92388f, 0.38268f, -0.0f,
            -0.041711f, -0.082221f, -0.0475f, 0.127734f, 0.127734f, -0.062758f, -0.031407f, -0.0475f, 0.127734f, 0.247266f, -0.062758f, -0.031407f, -0.03f, 0.247266f, 0.247266f, -0.041711f, -0.082221f, -0.03f, 0.247266f, 0.127734f, -0.92388f, -0.38268f, -0.0f,
            -0.041711f, -0.082221f, -0.0475f, 0.127734f, 0.127734f, -0.041711f, -0.082221f, -0.03f, 0.127734f, 0.247266f, 0.085323f, -0.029602f, -0.03f, 0.247266f, 0.247266f, 0.085323f, -0.029602f, -0.0475f, 0.247266f, 0.127734f, 0.38268f, -0.92388f, -0.0f,
            -0.062758f, -0.031407f, -0.03f, 0.127734f, 0.127734f, -0.062758f, -0.031407f, -0.0475f, 0.127734f, 0.247266f, 0.064275f, 0.021212f, -0.0475f, 0.247266f, 0.247266f, 0.064275f, 0.021212f, -0.03f, 0.247266f, 0.127734f, -0.38268f, 0.92388f, -0.0f,
            0.073871f, -0.080347f, -0.04125f, 0.127734f, 0.127734f, 0.055215f, -0.035308f, -0.04125f, 0.127734f, 0.247266f, -0.017541f, -0.065444f, -0.04125f, 0.247266f, 0.247266f, 0.001115f, -0.110483f, -0.04125f, 0.247266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            0.001115f, -0.110483f, -0.02625f, 0.127734f, 0.127734f, -0.017541f, -0.065444f, -0.02625f, 0.127734f, 0.247266f, 0.055215f, -0.035308f, -0.02625f, 0.247266f, 0.247266f, 0.073871f, -0.080347f, -0.02625f, 0.247266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.073871f, -0.080347f, -0.02625f, 0.127734f, 0.127734f, 0.055215f, -0.035308f, -0.02625f, 0.127734f, 0.247266f, 0.055215f, -0.035308f, -0.04125f, 0.247266f, 0.247266f, 0.073871f, -0.080347f, -0.04125f, 0.247266f, 0.127734f, 0.92388f, 0.38268f, -0.0f,
            0.001115f, -0.110483f, -0.04125f, 0.127734f, 0.127734f, -0.017541f, -0.065444f, -0.04125f, 0.127734f, 0.247266f, -0.017541f, -0.065444f, -0.02625f, 0.247266f, 0.247266f, 0.001115f, -0.110483f, -0.02625f, 0.247266f, 0.127734f, -0.92388f, -0.38268f, -0.0f,
            0.001115f, -0.110483f, -0.04125f, 0.127734f, 0.127734f, 0.001115f, -0.110483f, -0.02625f, 0.127734f, 0.247266f, 0.073871f, -0.080347f, -0.02625f, 0.247266f, 0.247266f, 0.073871f, -0.080347f, -0.04125f, 0.247266f, 0.127734f, 0.38268f, -0.92388f, -0.0f,
            -0.017541f, -0.065444f, -0.02625f, 0.127734f, 0.127734f, -0.017541f, -0.065444f, -0.04125f, 0.127734f, 0.247266f, 0.055215f, -0.035308f, -0.04125f, 0.247266f, 0.247266f, 0.055215f, -0.035308f, -0.02625f, 0.247266f, 0.127734f, -0.38268f, 0.92388f, -0.0f,
        };
    }

    // Bone 'right_ear' — 5 cubes, 30 quads
    public static final float[] RIGHT_EAR = build_RIGHT_EAR();
    private static float[] build_RIGHT_EAR() {
        return new float[] {
            0.070144f, -0.091969f, -0.04f, 0.002734f, 0.127734f, 0.095736f, -0.030184f, -0.04f, 0.002734f, 0.247266f, -0.089039f, 0.046352f, -0.04f, 0.122266f, 0.247266f, -0.114631f, -0.015432f, -0.04f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.114631f, -0.015432f, 0.04f, 0.002734f, 0.127734f, -0.089039f, 0.046352f, 0.04f, 0.002734f, 0.247266f, 0.095736f, -0.030184f, 0.04f, 0.122266f, 0.247266f, 0.070144f, -0.091969f, 0.04f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.070144f, -0.091969f, 0.04f, 0.002734f, 0.127734f, 0.095736f, -0.030184f, 0.04f, 0.002734f, 0.247266f, 0.095736f, -0.030184f, -0.04f, 0.122266f, 0.247266f, 0.070144f, -0.091969f, -0.04f, 0.122266f, 0.127734f, 0.92388f, -0.38268f, 0.0f,
            -0.114631f, -0.015432f, -0.04f, 0.002734f, 0.127734f, -0.089039f, 0.046352f, -0.04f, 0.002734f, 0.247266f, -0.089039f, 0.046352f, 0.04f, 0.122266f, 0.247266f, -0.114631f, -0.015432f, 0.04f, 0.122266f, 0.127734f, -0.92388f, 0.38268f, 0.0f,
            -0.114631f, -0.015432f, -0.04f, 0.002734f, 0.127734f, -0.114631f, -0.015432f, 0.04f, 0.002734f, 0.247266f, 0.070144f, -0.091969f, 0.04f, 0.122266f, 0.247266f, 0.070144f, -0.091969f, -0.04f, 0.122266f, 0.127734f, -0.38268f, -0.92388f, -0.0f,
            -0.089039f, 0.046352f, 0.04f, 0.002734f, 0.127734f, -0.089039f, 0.046352f, -0.04f, 0.002734f, 0.247266f, 0.095736f, -0.030184f, -0.04f, 0.122266f, 0.247266f, 0.095736f, -0.030184f, 0.04f, 0.122266f, 0.127734f, 0.38268f, 0.92388f, -0.0f,
            0.021422f, -0.127936f, -0.03375f, 0.002734f, 0.127734f, 0.043665f, -0.074236f, -0.03375f, 0.002734f, 0.247266f, -0.081059f, -0.022573f, -0.03375f, 0.122266f, 0.247266f, -0.103302f, -0.076274f, -0.03375f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.103302f, -0.076274f, 0.03375f, 0.002734f, 0.127734f, -0.081059f, -0.022573f, 0.03375f, 0.002734f, 0.247266f, 0.043665f, -0.074236f, 0.03375f, 0.122266f, 0.247266f, 0.021422f, -0.127936f, 0.03375f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.021422f, -0.127936f, 0.03375f, 0.002734f, 0.127734f, 0.043665f, -0.074236f, 0.03375f, 0.002734f, 0.247266f, 0.043665f, -0.074236f, -0.03375f, 0.122266f, 0.247266f, 0.021422f, -0.127936f, -0.03375f, 0.122266f, 0.127734f, 0.92388f, -0.38268f, 0.0f,
            -0.103302f, -0.076274f, -0.03375f, 0.002734f, 0.127734f, -0.081059f, -0.022573f, -0.03375f, 0.002734f, 0.247266f, -0.081059f, -0.022573f, 0.03375f, 0.122266f, 0.247266f, -0.103302f, -0.076274f, 0.03375f, 0.122266f, 0.127734f, -0.92388f, 0.38268f, 0.0f,
            -0.103302f, -0.076274f, -0.03375f, 0.002734f, 0.127734f, -0.103302f, -0.076274f, 0.03375f, 0.002734f, 0.247266f, 0.021422f, -0.127936f, 0.03375f, 0.122266f, 0.247266f, 0.021422f, -0.127936f, -0.03375f, 0.122266f, 0.127734f, -0.38268f, -0.92388f, -0.0f,
            -0.081059f, -0.022573f, 0.03375f, 0.002734f, 0.127734f, -0.081059f, -0.022573f, -0.03375f, 0.002734f, 0.247266f, 0.043665f, -0.074236f, -0.03375f, 0.122266f, 0.247266f, 0.043665f, -0.074236f, 0.03375f, 0.122266f, 0.127734f, 0.38268f, 0.92388f, -0.0f,
            -0.025067f, -0.151976f, -0.0275f, 0.002734f, 0.127734f, -0.007368f, -0.109246f, -0.0275f, 0.002734f, 0.247266f, -0.06742f, -0.084372f, -0.0275f, 0.122266f, 0.247266f, -0.085119f, -0.127101f, -0.0275f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.085119f, -0.127101f, 0.02625f, 0.002734f, 0.127734f, -0.06742f, -0.084372f, 0.02625f, 0.002734f, 0.247266f, -0.007368f, -0.109246f, 0.02625f, 0.122266f, 0.247266f, -0.025067f, -0.151976f, 0.02625f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            -0.025067f, -0.151976f, 0.02625f, 0.002734f, 0.127734f, -0.007368f, -0.109246f, 0.02625f, 0.002734f, 0.247266f, -0.007368f, -0.109246f, -0.0275f, 0.122266f, 0.247266f, -0.025067f, -0.151976f, -0.0275f, 0.122266f, 0.127734f, 0.92388f, -0.38268f, 0.0f,
            -0.085119f, -0.127101f, -0.0275f, 0.002734f, 0.127734f, -0.06742f, -0.084372f, -0.0275f, 0.002734f, 0.247266f, -0.06742f, -0.084372f, 0.02625f, 0.122266f, 0.247266f, -0.085119f, -0.127101f, 0.02625f, 0.122266f, 0.127734f, -0.92388f, 0.38268f, 0.0f,
            -0.085119f, -0.127101f, -0.0275f, 0.002734f, 0.127734f, -0.085119f, -0.127101f, 0.02625f, 0.002734f, 0.247266f, -0.025067f, -0.151976f, 0.02625f, 0.122266f, 0.247266f, -0.025067f, -0.151976f, -0.0275f, 0.122266f, 0.127734f, -0.38268f, -0.92388f, -0.0f,
            -0.06742f, -0.084372f, 0.02625f, 0.002734f, 0.127734f, -0.06742f, -0.084372f, -0.0275f, 0.002734f, 0.247266f, -0.007368f, -0.109246f, -0.0275f, 0.122266f, 0.247266f, -0.007368f, -0.109246f, 0.02625f, 0.122266f, 0.127734f, 0.38268f, 0.92388f, -0.0f,
            0.041711f, -0.082221f, -0.0475f, 0.127734f, 0.127734f, 0.062758f, -0.031407f, -0.0475f, 0.127734f, 0.247266f, -0.064275f, 0.021212f, -0.0475f, 0.247266f, 0.247266f, -0.085323f, -0.029602f, -0.0475f, 0.247266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.085323f, -0.029602f, -0.03f, 0.127734f, 0.127734f, -0.064275f, 0.021212f, -0.03f, 0.127734f, 0.247266f, 0.062758f, -0.031407f, -0.03f, 0.247266f, 0.247266f, 0.041711f, -0.082221f, -0.03f, 0.247266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.041711f, -0.082221f, -0.03f, 0.127734f, 0.127734f, 0.062758f, -0.031407f, -0.03f, 0.127734f, 0.247266f, 0.062758f, -0.031407f, -0.0475f, 0.247266f, 0.247266f, 0.041711f, -0.082221f, -0.0475f, 0.247266f, 0.127734f, 0.92388f, -0.38268f, 0.0f,
            -0.085323f, -0.029602f, -0.0475f, 0.127734f, 0.127734f, -0.064275f, 0.021212f, -0.0475f, 0.127734f, 0.247266f, -0.064275f, 0.021212f, -0.03f, 0.247266f, 0.247266f, -0.085323f, -0.029602f, -0.03f, 0.247266f, 0.127734f, -0.92388f, 0.38268f, 0.0f,
            -0.085323f, -0.029602f, -0.0475f, 0.127734f, 0.127734f, -0.085323f, -0.029602f, -0.03f, 0.127734f, 0.247266f, 0.041711f, -0.082221f, -0.03f, 0.247266f, 0.247266f, 0.041711f, -0.082221f, -0.0475f, 0.247266f, 0.127734f, -0.38268f, -0.92388f, -0.0f,
            -0.064275f, 0.021212f, -0.03f, 0.127734f, 0.127734f, -0.064275f, 0.021212f, -0.0475f, 0.127734f, 0.247266f, 0.062758f, -0.031407f, -0.0475f, 0.247266f, 0.247266f, 0.062758f, -0.031407f, -0.03f, 0.247266f, 0.127734f, 0.38268f, 0.92388f, -0.0f,
            -0.001115f, -0.110483f, -0.04125f, 0.127734f, 0.127734f, 0.017541f, -0.065444f, -0.04125f, 0.127734f, 0.247266f, -0.055215f, -0.035308f, -0.04125f, 0.247266f, 0.247266f, -0.073871f, -0.080347f, -0.04125f, 0.247266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.073871f, -0.080347f, -0.02625f, 0.127734f, 0.127734f, -0.055215f, -0.035308f, -0.02625f, 0.127734f, 0.247266f, 0.017541f, -0.065444f, -0.02625f, 0.247266f, 0.247266f, -0.001115f, -0.110483f, -0.02625f, 0.247266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            -0.001115f, -0.110483f, -0.02625f, 0.127734f, 0.127734f, 0.017541f, -0.065444f, -0.02625f, 0.127734f, 0.247266f, 0.017541f, -0.065444f, -0.04125f, 0.247266f, 0.247266f, -0.001115f, -0.110483f, -0.04125f, 0.247266f, 0.127734f, 0.92388f, -0.38268f, 0.0f,
            -0.073871f, -0.080347f, -0.04125f, 0.127734f, 0.127734f, -0.055215f, -0.035308f, -0.04125f, 0.127734f, 0.247266f, -0.055215f, -0.035308f, -0.02625f, 0.247266f, 0.247266f, -0.073871f, -0.080347f, -0.02625f, 0.247266f, 0.127734f, -0.92388f, 0.38268f, 0.0f,
            -0.073871f, -0.080347f, -0.04125f, 0.127734f, 0.127734f, -0.073871f, -0.080347f, -0.02625f, 0.127734f, 0.247266f, -0.001115f, -0.110483f, -0.02625f, 0.247266f, 0.247266f, -0.001115f, -0.110483f, -0.04125f, 0.247266f, 0.127734f, -0.38268f, -0.92388f, -0.0f,
            -0.055215f, -0.035308f, -0.02625f, 0.127734f, 0.127734f, -0.055215f, -0.035308f, -0.04125f, 0.127734f, 0.247266f, 0.017541f, -0.065444f, -0.04125f, 0.247266f, 0.247266f, 0.017541f, -0.065444f, -0.02625f, 0.247266f, 0.127734f, 0.38268f, 0.92388f, -0.0f,
        };
    }

    // Bone 'body' — 29 cubes, 174 quads
    public static final float[] BODY = build_BODY();
    private static float[] build_BODY() {
        return new float[] {
            0.27125f, 0.003125f, -0.14625f, 0.002734f, 0.002734f, 0.27125f, 0.7125f, -0.14625f, 0.002734f, 0.122266f, -0.27125f, 0.7125f, -0.14625f, 0.122266f, 0.122266f, -0.27125f, 0.003125f, -0.14625f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.27125f, 0.003125f, 0.14625f, 0.002734f, 0.002734f, -0.27125f, 0.7125f, 0.14625f, 0.002734f, 0.122266f, 0.27125f, 0.7125f, 0.14625f, 0.122266f, 0.122266f, 0.27125f, 0.003125f, 0.14625f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.27125f, 0.003125f, 0.14625f, 0.002734f, 0.002734f, 0.27125f, 0.7125f, 0.14625f, 0.002734f, 0.122266f, 0.27125f, 0.7125f, -0.14625f, 0.122266f, 0.122266f, 0.27125f, 0.003125f, -0.14625f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.27125f, 0.003125f, -0.14625f, 0.002734f, 0.002734f, -0.27125f, 0.7125f, -0.14625f, 0.002734f, 0.122266f, -0.27125f, 0.7125f, 0.14625f, 0.122266f, 0.122266f, -0.27125f, 0.003125f, 0.14625f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.27125f, 0.003125f, -0.14625f, 0.002734f, 0.002734f, -0.27125f, 0.003125f, 0.14625f, 0.002734f, 0.122266f, 0.27125f, 0.003125f, 0.14625f, 0.122266f, 0.122266f, 0.27125f, 0.003125f, -0.14625f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.27125f, 0.7125f, 0.14625f, 0.002734f, 0.002734f, -0.27125f, 0.7125f, -0.14625f, 0.002734f, 0.122266f, 0.27125f, 0.7125f, -0.14625f, 0.122266f, 0.122266f, 0.27125f, 0.7125f, 0.14625f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.23125f, -0.01375f, 0.1125f, 0.627734f, 0.252734f, 0.23125f, 0.034375f, 0.1125f, 0.627734f, 0.372266f, -0.23125f, 0.034375f, 0.1125f, 0.747266f, 0.372266f, -0.23125f, -0.01375f, 0.1125f, 0.747266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.23125f, -0.01375f, 0.15375f, 0.627734f, 0.252734f, -0.23125f, 0.034375f, 0.15375f, 0.627734f, 0.372266f, 0.23125f, 0.034375f, 0.15375f, 0.747266f, 0.372266f, 0.23125f, -0.01375f, 0.15375f, 0.747266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.23125f, -0.01375f, 0.15375f, 0.627734f, 0.252734f, 0.23125f, 0.034375f, 0.15375f, 0.627734f, 0.372266f, 0.23125f, 0.034375f, 0.1125f, 0.747266f, 0.372266f, 0.23125f, -0.01375f, 0.1125f, 0.747266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.23125f, -0.01375f, 0.1125f, 0.627734f, 0.252734f, -0.23125f, 0.034375f, 0.1125f, 0.627734f, 0.372266f, -0.23125f, 0.034375f, 0.15375f, 0.747266f, 0.372266f, -0.23125f, -0.01375f, 0.15375f, 0.747266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.23125f, -0.01375f, 0.1125f, 0.627734f, 0.252734f, -0.23125f, -0.01375f, 0.15375f, 0.627734f, 0.372266f, 0.23125f, -0.01375f, 0.15375f, 0.747266f, 0.372266f, 0.23125f, -0.01375f, 0.1125f, 0.747266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.23125f, 0.034375f, 0.15375f, 0.627734f, 0.252734f, -0.23125f, 0.034375f, 0.1125f, 0.627734f, 0.372266f, 0.23125f, 0.034375f, 0.1125f, 0.747266f, 0.372266f, 0.23125f, 0.034375f, 0.15375f, 0.747266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            0.228125f, -0.015f, -0.1525f, 0.627734f, 0.252734f, 0.228125f, 0.034375f, -0.1525f, 0.627734f, 0.372266f, 0.103125f, 0.034375f, -0.1525f, 0.747266f, 0.372266f, 0.103125f, -0.015f, -0.1525f, 0.747266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            0.103125f, -0.015f, 0.1525f, 0.627734f, 0.252734f, 0.103125f, 0.034375f, 0.1525f, 0.627734f, 0.372266f, 0.228125f, 0.034375f, 0.1525f, 0.747266f, 0.372266f, 0.228125f, -0.015f, 0.1525f, 0.747266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.228125f, -0.015f, 0.1525f, 0.627734f, 0.252734f, 0.228125f, 0.034375f, 0.1525f, 0.627734f, 0.372266f, 0.228125f, 0.034375f, -0.1525f, 0.747266f, 0.372266f, 0.228125f, -0.015f, -0.1525f, 0.747266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            0.103125f, -0.015f, -0.1525f, 0.627734f, 0.252734f, 0.103125f, 0.034375f, -0.1525f, 0.627734f, 0.372266f, 0.103125f, 0.034375f, 0.1525f, 0.747266f, 0.372266f, 0.103125f, -0.015f, 0.1525f, 0.747266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            0.103125f, -0.015f, -0.1525f, 0.627734f, 0.252734f, 0.103125f, -0.015f, 0.1525f, 0.627734f, 0.372266f, 0.228125f, -0.015f, 0.1525f, 0.747266f, 0.372266f, 0.228125f, -0.015f, -0.1525f, 0.747266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            0.103125f, 0.034375f, 0.1525f, 0.627734f, 0.252734f, 0.103125f, 0.034375f, -0.1525f, 0.627734f, 0.372266f, 0.228125f, 0.034375f, -0.1525f, 0.747266f, 0.372266f, 0.228125f, 0.034375f, 0.1525f, 0.747266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.103125f, -0.015f, -0.1525f, 0.627734f, 0.252734f, -0.103125f, 0.034375f, -0.1525f, 0.627734f, 0.372266f, -0.228125f, 0.034375f, -0.1525f, 0.747266f, 0.372266f, -0.228125f, -0.015f, -0.1525f, 0.747266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.228125f, -0.015f, 0.1525f, 0.627734f, 0.252734f, -0.228125f, 0.034375f, 0.1525f, 0.627734f, 0.372266f, -0.103125f, 0.034375f, 0.1525f, 0.747266f, 0.372266f, -0.103125f, -0.015f, 0.1525f, 0.747266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.103125f, -0.015f, 0.1525f, 0.627734f, 0.252734f, -0.103125f, 0.034375f, 0.1525f, 0.627734f, 0.372266f, -0.103125f, 0.034375f, -0.1525f, 0.747266f, 0.372266f, -0.103125f, -0.015f, -0.1525f, 0.747266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.228125f, -0.015f, -0.1525f, 0.627734f, 0.252734f, -0.228125f, 0.034375f, -0.1525f, 0.627734f, 0.372266f, -0.228125f, 0.034375f, 0.1525f, 0.747266f, 0.372266f, -0.228125f, -0.015f, 0.1525f, 0.747266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.228125f, -0.015f, -0.1525f, 0.627734f, 0.252734f, -0.228125f, -0.015f, 0.1525f, 0.627734f, 0.372266f, -0.103125f, -0.015f, 0.1525f, 0.747266f, 0.372266f, -0.103125f, -0.015f, -0.1525f, 0.747266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.228125f, 0.034375f, 0.1525f, 0.627734f, 0.252734f, -0.228125f, 0.034375f, -0.1525f, 0.627734f, 0.372266f, -0.103125f, 0.034375f, -0.1525f, 0.747266f, 0.372266f, -0.103125f, 0.034375f, 0.1525f, 0.747266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            0.2075f, -0.01f, -0.15875f, 0.627734f, 0.252734f, 0.2075f, 0.095f, -0.15875f, 0.627734f, 0.372266f, 0.045f, 0.095f, -0.15875f, 0.747266f, 0.372266f, 0.045f, -0.01f, -0.15875f, 0.747266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            0.045f, -0.01f, -0.1375f, 0.627734f, 0.252734f, 0.045f, 0.095f, -0.1375f, 0.627734f, 0.372266f, 0.2075f, 0.095f, -0.1375f, 0.747266f, 0.372266f, 0.2075f, -0.01f, -0.1375f, 0.747266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.2075f, -0.01f, -0.1375f, 0.627734f, 0.252734f, 0.2075f, 0.095f, -0.1375f, 0.627734f, 0.372266f, 0.2075f, 0.095f, -0.15875f, 0.747266f, 0.372266f, 0.2075f, -0.01f, -0.15875f, 0.747266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            0.045f, -0.01f, -0.15875f, 0.627734f, 0.252734f, 0.045f, 0.095f, -0.15875f, 0.627734f, 0.372266f, 0.045f, 0.095f, -0.1375f, 0.747266f, 0.372266f, 0.045f, -0.01f, -0.1375f, 0.747266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            0.045f, -0.01f, -0.15875f, 0.627734f, 0.252734f, 0.045f, -0.01f, -0.1375f, 0.627734f, 0.372266f, 0.2075f, -0.01f, -0.1375f, 0.747266f, 0.372266f, 0.2075f, -0.01f, -0.15875f, 0.747266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            0.045f, 0.095f, -0.1375f, 0.627734f, 0.252734f, 0.045f, 0.095f, -0.15875f, 0.627734f, 0.372266f, 0.2075f, 0.095f, -0.15875f, 0.747266f, 0.372266f, 0.2075f, 0.095f, -0.1375f, 0.747266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.045f, -0.01f, -0.15875f, 0.627734f, 0.252734f, -0.045f, 0.095f, -0.15875f, 0.627734f, 0.372266f, -0.2075f, 0.095f, -0.15875f, 0.747266f, 0.372266f, -0.2075f, -0.01f, -0.15875f, 0.747266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.2075f, -0.01f, -0.1375f, 0.627734f, 0.252734f, -0.2075f, 0.095f, -0.1375f, 0.627734f, 0.372266f, -0.045f, 0.095f, -0.1375f, 0.747266f, 0.372266f, -0.045f, -0.01f, -0.1375f, 0.747266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.045f, -0.01f, -0.1375f, 0.627734f, 0.252734f, -0.045f, 0.095f, -0.1375f, 0.627734f, 0.372266f, -0.045f, 0.095f, -0.15875f, 0.747266f, 0.372266f, -0.045f, -0.01f, -0.15875f, 0.747266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.2075f, -0.01f, -0.15875f, 0.627734f, 0.252734f, -0.2075f, 0.095f, -0.15875f, 0.627734f, 0.372266f, -0.2075f, 0.095f, -0.1375f, 0.747266f, 0.372266f, -0.2075f, -0.01f, -0.1375f, 0.747266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.2075f, -0.01f, -0.15875f, 0.627734f, 0.252734f, -0.2075f, -0.01f, -0.1375f, 0.627734f, 0.372266f, -0.045f, -0.01f, -0.1375f, 0.747266f, 0.372266f, -0.045f, -0.01f, -0.15875f, 0.747266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.2075f, 0.095f, -0.1375f, 0.627734f, 0.252734f, -0.2075f, 0.095f, -0.15875f, 0.627734f, 0.372266f, -0.045f, 0.095f, -0.15875f, 0.747266f, 0.372266f, -0.045f, 0.095f, -0.1375f, 0.747266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            0.1825f, 0.04875f, -0.15625f, 0.002734f, 0.377734f, 0.1825f, 0.42375f, -0.15625f, 0.002734f, 0.622266f, -0.1825f, 0.42375f, -0.15625f, 0.247266f, 0.622266f, -0.1825f, 0.04875f, -0.15625f, 0.247266f, 0.377734f, -0.0f, 0.0f, -1.0f,
            -0.1825f, 0.04875f, -0.14125f, 0.002734f, 0.002734f, -0.1825f, 0.42375f, -0.14125f, 0.002734f, 0.122266f, 0.1825f, 0.42375f, -0.14125f, 0.122266f, 0.122266f, 0.1825f, 0.04875f, -0.14125f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.1825f, 0.04875f, -0.14125f, 0.002734f, 0.002734f, 0.1825f, 0.42375f, -0.14125f, 0.002734f, 0.122266f, 0.1825f, 0.42375f, -0.15625f, 0.122266f, 0.122266f, 0.1825f, 0.04875f, -0.15625f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.1825f, 0.04875f, -0.15625f, 0.002734f, 0.002734f, -0.1825f, 0.42375f, -0.15625f, 0.002734f, 0.122266f, -0.1825f, 0.42375f, -0.14125f, 0.122266f, 0.122266f, -0.1825f, 0.04875f, -0.14125f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.1825f, 0.04875f, -0.15625f, 0.002734f, 0.002734f, -0.1825f, 0.04875f, -0.14125f, 0.002734f, 0.122266f, 0.1825f, 0.04875f, -0.14125f, 0.122266f, 0.122266f, 0.1825f, 0.04875f, -0.15625f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1825f, 0.42375f, -0.14125f, 0.002734f, 0.002734f, -0.1825f, 0.42375f, -0.15625f, 0.002734f, 0.122266f, 0.1825f, 0.42375f, -0.15625f, 0.122266f, 0.122266f, 0.1825f, 0.42375f, -0.14125f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.18f, -0.003125f, 0.14125f, 0.252734f, 0.002734f, 0.18f, 0.675f, 0.14125f, 0.252734f, 0.122266f, 0.121875f, 0.675f, 0.14125f, 0.372266f, 0.122266f, 0.121875f, -0.003125f, 0.14125f, 0.372266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            0.121875f, -0.003125f, 0.15375f, 0.252734f, 0.002734f, 0.121875f, 0.675f, 0.15375f, 0.252734f, 0.122266f, 0.18f, 0.675f, 0.15375f, 0.372266f, 0.122266f, 0.18f, -0.003125f, 0.15375f, 0.372266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.18f, -0.003125f, 0.15375f, 0.252734f, 0.002734f, 0.18f, 0.675f, 0.15375f, 0.252734f, 0.122266f, 0.18f, 0.675f, 0.14125f, 0.372266f, 0.122266f, 0.18f, -0.003125f, 0.14125f, 0.372266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            0.121875f, -0.003125f, 0.14125f, 0.252734f, 0.002734f, 0.121875f, 0.675f, 0.14125f, 0.252734f, 0.122266f, 0.121875f, 0.675f, 0.15375f, 0.372266f, 0.122266f, 0.121875f, -0.003125f, 0.15375f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            0.121875f, -0.003125f, 0.14125f, 0.252734f, 0.002734f, 0.121875f, -0.003125f, 0.15375f, 0.252734f, 0.122266f, 0.18f, -0.003125f, 0.15375f, 0.372266f, 0.122266f, 0.18f, -0.003125f, 0.14125f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            0.121875f, 0.675f, 0.15375f, 0.252734f, 0.002734f, 0.121875f, 0.675f, 0.14125f, 0.252734f, 0.122266f, 0.18f, 0.675f, 0.14125f, 0.372266f, 0.122266f, 0.18f, 0.675f, 0.15375f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.121875f, -0.003125f, 0.14125f, 0.252734f, 0.002734f, -0.121875f, 0.675f, 0.14125f, 0.252734f, 0.122266f, -0.18f, 0.675f, 0.14125f, 0.372266f, 0.122266f, -0.18f, -0.003125f, 0.14125f, 0.372266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.18f, -0.003125f, 0.15375f, 0.252734f, 0.002734f, -0.18f, 0.675f, 0.15375f, 0.252734f, 0.122266f, -0.121875f, 0.675f, 0.15375f, 0.372266f, 0.122266f, -0.121875f, -0.003125f, 0.15375f, 0.372266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.121875f, -0.003125f, 0.15375f, 0.252734f, 0.002734f, -0.121875f, 0.675f, 0.15375f, 0.252734f, 0.122266f, -0.121875f, 0.675f, 0.14125f, 0.372266f, 0.122266f, -0.121875f, -0.003125f, 0.14125f, 0.372266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.18f, -0.003125f, 0.14125f, 0.252734f, 0.002734f, -0.18f, 0.675f, 0.14125f, 0.252734f, 0.122266f, -0.18f, 0.675f, 0.15375f, 0.372266f, 0.122266f, -0.18f, -0.003125f, 0.15375f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.18f, -0.003125f, 0.14125f, 0.252734f, 0.002734f, -0.18f, -0.003125f, 0.15375f, 0.252734f, 0.122266f, -0.121875f, -0.003125f, 0.15375f, 0.372266f, 0.122266f, -0.121875f, -0.003125f, 0.14125f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.18f, 0.675f, 0.15375f, 0.252734f, 0.002734f, -0.18f, 0.675f, 0.14125f, 0.252734f, 0.122266f, -0.121875f, 0.675f, 0.14125f, 0.372266f, 0.122266f, -0.121875f, 0.675f, 0.15375f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.0275f, 0.13375f, -0.1775f, 0.377734f, 0.252734f, 0.0275f, 0.1825f, -0.1775f, 0.377734f, 0.372266f, -0.0275f, 0.1825f, -0.1775f, 0.497266f, 0.372266f, -0.0275f, 0.13375f, -0.1775f, 0.497266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.0275f, 0.13375f, -0.15625f, 0.377734f, 0.252734f, -0.0275f, 0.1825f, -0.15625f, 0.377734f, 0.372266f, 0.0275f, 0.1825f, -0.15625f, 0.497266f, 0.372266f, 0.0275f, 0.13375f, -0.15625f, 0.497266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.0275f, 0.13375f, -0.15625f, 0.377734f, 0.252734f, 0.0275f, 0.1825f, -0.15625f, 0.377734f, 0.372266f, 0.0275f, 0.1825f, -0.1775f, 0.497266f, 0.372266f, 0.0275f, 0.13375f, -0.1775f, 0.497266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.0275f, 0.13375f, -0.1775f, 0.377734f, 0.252734f, -0.0275f, 0.1825f, -0.1775f, 0.377734f, 0.372266f, -0.0275f, 0.1825f, -0.15625f, 0.497266f, 0.372266f, -0.0275f, 0.13375f, -0.15625f, 0.497266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.0275f, 0.13375f, -0.1775f, 0.377734f, 0.252734f, -0.0275f, 0.13375f, -0.15625f, 0.377734f, 0.372266f, 0.0275f, 0.13375f, -0.15625f, 0.497266f, 0.372266f, 0.0275f, 0.13375f, -0.1775f, 0.497266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.0275f, 0.1825f, -0.15625f, 0.377734f, 0.252734f, -0.0275f, 0.1825f, -0.1775f, 0.377734f, 0.372266f, 0.0275f, 0.1825f, -0.1775f, 0.497266f, 0.372266f, 0.0275f, 0.1825f, -0.15625f, 0.497266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            0.115625f, 0.12625f, -0.1725f, 0.252734f, 0.252734f, 0.115625f, 0.18875f, -0.1725f, 0.252734f, 0.372266f, 0.02125f, 0.18875f, -0.1725f, 0.372266f, 0.372266f, 0.02125f, 0.12625f, -0.1725f, 0.372266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            0.02125f, 0.12625f, -0.15625f, 0.252734f, 0.252734f, 0.02125f, 0.18875f, -0.15625f, 0.252734f, 0.372266f, 0.115625f, 0.18875f, -0.15625f, 0.372266f, 0.372266f, 0.115625f, 0.12625f, -0.15625f, 0.372266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.115625f, 0.12625f, -0.15625f, 0.252734f, 0.252734f, 0.115625f, 0.18875f, -0.15625f, 0.252734f, 0.372266f, 0.115625f, 0.18875f, -0.1725f, 0.372266f, 0.372266f, 0.115625f, 0.12625f, -0.1725f, 0.372266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            0.02125f, 0.12625f, -0.1725f, 0.252734f, 0.252734f, 0.02125f, 0.18875f, -0.1725f, 0.252734f, 0.372266f, 0.02125f, 0.18875f, -0.15625f, 0.372266f, 0.372266f, 0.02125f, 0.12625f, -0.15625f, 0.372266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            0.02125f, 0.12625f, -0.1725f, 0.252734f, 0.252734f, 0.02125f, 0.12625f, -0.15625f, 0.252734f, 0.372266f, 0.115625f, 0.12625f, -0.15625f, 0.372266f, 0.372266f, 0.115625f, 0.12625f, -0.1725f, 0.372266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            0.02125f, 0.18875f, -0.15625f, 0.252734f, 0.252734f, 0.02125f, 0.18875f, -0.1725f, 0.252734f, 0.372266f, 0.115625f, 0.18875f, -0.1725f, 0.372266f, 0.372266f, 0.115625f, 0.18875f, -0.15625f, 0.372266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.02125f, 0.12625f, -0.1725f, 0.252734f, 0.252734f, -0.02125f, 0.18875f, -0.1725f, 0.252734f, 0.372266f, -0.115625f, 0.18875f, -0.1725f, 0.372266f, 0.372266f, -0.115625f, 0.12625f, -0.1725f, 0.372266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.115625f, 0.12625f, -0.15625f, 0.252734f, 0.252734f, -0.115625f, 0.18875f, -0.15625f, 0.252734f, 0.372266f, -0.02125f, 0.18875f, -0.15625f, 0.372266f, 0.372266f, -0.02125f, 0.12625f, -0.15625f, 0.372266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.02125f, 0.12625f, -0.15625f, 0.252734f, 0.252734f, -0.02125f, 0.18875f, -0.15625f, 0.252734f, 0.372266f, -0.02125f, 0.18875f, -0.1725f, 0.372266f, 0.372266f, -0.02125f, 0.12625f, -0.1725f, 0.372266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.115625f, 0.12625f, -0.1725f, 0.252734f, 0.252734f, -0.115625f, 0.18875f, -0.1725f, 0.252734f, 0.372266f, -0.115625f, 0.18875f, -0.15625f, 0.372266f, 0.372266f, -0.115625f, 0.12625f, -0.15625f, 0.372266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.115625f, 0.12625f, -0.1725f, 0.252734f, 0.252734f, -0.115625f, 0.12625f, -0.15625f, 0.252734f, 0.372266f, -0.02125f, 0.12625f, -0.15625f, 0.372266f, 0.372266f, -0.02125f, 0.12625f, -0.1725f, 0.372266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.115625f, 0.18875f, -0.15625f, 0.252734f, 0.252734f, -0.115625f, 0.18875f, -0.1725f, 0.252734f, 0.372266f, -0.02125f, 0.18875f, -0.1725f, 0.372266f, 0.372266f, -0.02125f, 0.18875f, -0.15625f, 0.372266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            0.14875f, 0.11875f, -0.17125f, 0.252734f, 0.252734f, 0.14875f, 0.19875f, -0.17125f, 0.252734f, 0.372266f, 0.0825f, 0.19875f, -0.17125f, 0.372266f, 0.372266f, 0.0825f, 0.11875f, -0.17125f, 0.372266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            0.0825f, 0.11875f, -0.1575f, 0.252734f, 0.252734f, 0.0825f, 0.19875f, -0.1575f, 0.252734f, 0.372266f, 0.14875f, 0.19875f, -0.1575f, 0.372266f, 0.372266f, 0.14875f, 0.11875f, -0.1575f, 0.372266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.14875f, 0.11875f, -0.1575f, 0.252734f, 0.252734f, 0.14875f, 0.19875f, -0.1575f, 0.252734f, 0.372266f, 0.14875f, 0.19875f, -0.17125f, 0.372266f, 0.372266f, 0.14875f, 0.11875f, -0.17125f, 0.372266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            0.0825f, 0.11875f, -0.17125f, 0.252734f, 0.252734f, 0.0825f, 0.19875f, -0.17125f, 0.252734f, 0.372266f, 0.0825f, 0.19875f, -0.1575f, 0.372266f, 0.372266f, 0.0825f, 0.11875f, -0.1575f, 0.372266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            0.0825f, 0.11875f, -0.17125f, 0.252734f, 0.252734f, 0.0825f, 0.11875f, -0.1575f, 0.252734f, 0.372266f, 0.14875f, 0.11875f, -0.1575f, 0.372266f, 0.372266f, 0.14875f, 0.11875f, -0.17125f, 0.372266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            0.0825f, 0.19875f, -0.1575f, 0.252734f, 0.252734f, 0.0825f, 0.19875f, -0.17125f, 0.252734f, 0.372266f, 0.14875f, 0.19875f, -0.17125f, 0.372266f, 0.372266f, 0.14875f, 0.19875f, -0.1575f, 0.372266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.0825f, 0.11875f, -0.17125f, 0.252734f, 0.252734f, -0.0825f, 0.19875f, -0.17125f, 0.252734f, 0.372266f, -0.14875f, 0.19875f, -0.17125f, 0.372266f, 0.372266f, -0.14875f, 0.11875f, -0.17125f, 0.372266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.14875f, 0.11875f, -0.1575f, 0.252734f, 0.252734f, -0.14875f, 0.19875f, -0.1575f, 0.252734f, 0.372266f, -0.0825f, 0.19875f, -0.1575f, 0.372266f, 0.372266f, -0.0825f, 0.11875f, -0.1575f, 0.372266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.0825f, 0.11875f, -0.1575f, 0.252734f, 0.252734f, -0.0825f, 0.19875f, -0.1575f, 0.252734f, 0.372266f, -0.0825f, 0.19875f, -0.17125f, 0.372266f, 0.372266f, -0.0825f, 0.11875f, -0.17125f, 0.372266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.14875f, 0.11875f, -0.17125f, 0.252734f, 0.252734f, -0.14875f, 0.19875f, -0.17125f, 0.252734f, 0.372266f, -0.14875f, 0.19875f, -0.1575f, 0.372266f, 0.372266f, -0.14875f, 0.11875f, -0.1575f, 0.372266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.14875f, 0.11875f, -0.17125f, 0.252734f, 0.252734f, -0.14875f, 0.11875f, -0.1575f, 0.252734f, 0.372266f, -0.0825f, 0.11875f, -0.1575f, 0.372266f, 0.372266f, -0.0825f, 0.11875f, -0.17125f, 0.372266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.14875f, 0.19875f, -0.1575f, 0.252734f, 0.252734f, -0.14875f, 0.19875f, -0.17125f, 0.252734f, 0.372266f, -0.0825f, 0.19875f, -0.17125f, 0.372266f, 0.372266f, -0.0825f, 0.19875f, -0.1575f, 0.372266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            0.069363f, 0.151693f, -0.17f, 0.502734f, 0.252734f, 0.145899f, 0.336469f, -0.17f, 0.502734f, 0.372266f, 0.10548f, 0.353212f, -0.17f, 0.622266f, 0.372266f, 0.028943f, 0.168436f, -0.17f, 0.622266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            0.028943f, 0.168436f, -0.15625f, 0.502734f, 0.252734f, 0.10548f, 0.353212f, -0.15625f, 0.502734f, 0.372266f, 0.145899f, 0.336469f, -0.15625f, 0.622266f, 0.372266f, 0.069363f, 0.151693f, -0.15625f, 0.622266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            0.069363f, 0.151693f, -0.15625f, 0.502734f, 0.252734f, 0.145899f, 0.336469f, -0.15625f, 0.502734f, 0.372266f, 0.145899f, 0.336469f, -0.17f, 0.622266f, 0.372266f, 0.069363f, 0.151693f, -0.17f, 0.622266f, 0.252734f, 0.92388f, -0.38268f, 0.0f,
            0.028943f, 0.168436f, -0.17f, 0.502734f, 0.252734f, 0.10548f, 0.353212f, -0.17f, 0.502734f, 0.372266f, 0.10548f, 0.353212f, -0.15625f, 0.622266f, 0.372266f, 0.028943f, 0.168436f, -0.15625f, 0.622266f, 0.252734f, -0.92388f, 0.38268f, 0.0f,
            0.028943f, 0.168436f, -0.17f, 0.502734f, 0.252734f, 0.028943f, 0.168436f, -0.15625f, 0.502734f, 0.372266f, 0.069363f, 0.151693f, -0.15625f, 0.622266f, 0.372266f, 0.069363f, 0.151693f, -0.17f, 0.622266f, 0.252734f, -0.38268f, -0.92388f, -0.0f,
            0.10548f, 0.353212f, -0.15625f, 0.502734f, 0.252734f, 0.10548f, 0.353212f, -0.17f, 0.502734f, 0.372266f, 0.145899f, 0.336469f, -0.17f, 0.622266f, 0.372266f, 0.145899f, 0.336469f, -0.15625f, 0.622266f, 0.252734f, 0.38268f, 0.92388f, -0.0f,
            -0.028943f, 0.168436f, -0.17f, 0.502734f, 0.252734f, -0.10548f, 0.353212f, -0.17f, 0.502734f, 0.372266f, -0.145899f, 0.336469f, -0.17f, 0.622266f, 0.372266f, -0.069363f, 0.151693f, -0.17f, 0.622266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.069363f, 0.151693f, -0.15625f, 0.502734f, 0.252734f, -0.145899f, 0.336469f, -0.15625f, 0.502734f, 0.372266f, -0.10548f, 0.353212f, -0.15625f, 0.622266f, 0.372266f, -0.028943f, 0.168436f, -0.15625f, 0.622266f, 0.252734f, -0.0f, -0.0f, 1.0f,
            -0.028943f, 0.168436f, -0.15625f, 0.502734f, 0.252734f, -0.10548f, 0.353212f, -0.15625f, 0.502734f, 0.372266f, -0.10548f, 0.353212f, -0.17f, 0.622266f, 0.372266f, -0.028943f, 0.168436f, -0.17f, 0.622266f, 0.252734f, 0.92388f, 0.38268f, -0.0f,
            -0.069363f, 0.151693f, -0.17f, 0.502734f, 0.252734f, -0.145899f, 0.336469f, -0.17f, 0.502734f, 0.372266f, -0.145899f, 0.336469f, -0.15625f, 0.622266f, 0.372266f, -0.069363f, 0.151693f, -0.15625f, 0.622266f, 0.252734f, -0.92388f, -0.38268f, -0.0f,
            -0.069363f, 0.151693f, -0.17f, 0.502734f, 0.252734f, -0.069363f, 0.151693f, -0.15625f, 0.502734f, 0.372266f, -0.028943f, 0.168436f, -0.15625f, 0.622266f, 0.372266f, -0.028943f, 0.168436f, -0.17f, 0.622266f, 0.252734f, 0.38268f, -0.92388f, -0.0f,
            -0.145899f, 0.336469f, -0.15625f, 0.502734f, 0.252734f, -0.145899f, 0.336469f, -0.17f, 0.502734f, 0.372266f, -0.10548f, 0.353212f, -0.17f, 0.622266f, 0.372266f, -0.10548f, 0.353212f, -0.15625f, 0.622266f, 0.252734f, -0.38268f, 0.92388f, -0.0f,
            0.221875f, 0.42f, -0.16f, 0.752734f, 0.127734f, 0.221875f, 0.490625f, -0.16f, 0.752734f, 0.247266f, -0.221875f, 0.490625f, -0.16f, 0.872266f, 0.247266f, -0.221875f, 0.42f, -0.16f, 0.872266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.221875f, 0.42f, -0.14125f, 0.752734f, 0.127734f, -0.221875f, 0.490625f, -0.14125f, 0.752734f, 0.247266f, 0.221875f, 0.490625f, -0.14125f, 0.872266f, 0.247266f, 0.221875f, 0.42f, -0.14125f, 0.872266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.221875f, 0.42f, -0.14125f, 0.752734f, 0.127734f, 0.221875f, 0.490625f, -0.14125f, 0.752734f, 0.247266f, 0.221875f, 0.490625f, -0.16f, 0.872266f, 0.247266f, 0.221875f, 0.42f, -0.16f, 0.872266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.221875f, 0.42f, -0.16f, 0.752734f, 0.127734f, -0.221875f, 0.490625f, -0.16f, 0.752734f, 0.247266f, -0.221875f, 0.490625f, -0.14125f, 0.872266f, 0.247266f, -0.221875f, 0.42f, -0.14125f, 0.872266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.221875f, 0.42f, -0.16f, 0.752734f, 0.127734f, -0.221875f, 0.42f, -0.14125f, 0.752734f, 0.247266f, 0.221875f, 0.42f, -0.14125f, 0.872266f, 0.247266f, 0.221875f, 0.42f, -0.16f, 0.872266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.221875f, 0.490625f, -0.14125f, 0.752734f, 0.127734f, -0.221875f, 0.490625f, -0.16f, 0.752734f, 0.247266f, 0.221875f, 0.490625f, -0.16f, 0.872266f, 0.247266f, 0.221875f, 0.490625f, -0.14125f, 0.872266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            0.275f, 0.4225f, -0.15125f, 0.002734f, 0.002734f, 0.275f, 0.490625f, -0.15125f, 0.002734f, 0.122266f, -0.275f, 0.490625f, -0.15125f, 0.122266f, 0.122266f, -0.275f, 0.4225f, -0.15125f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.275f, 0.4225f, 0.1525f, 0.002734f, 0.002734f, -0.275f, 0.490625f, 0.1525f, 0.002734f, 0.122266f, 0.275f, 0.490625f, 0.1525f, 0.122266f, 0.122266f, 0.275f, 0.4225f, 0.1525f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.275f, 0.4225f, 0.1525f, 0.002734f, 0.002734f, 0.275f, 0.490625f, 0.1525f, 0.002734f, 0.122266f, 0.275f, 0.490625f, -0.15125f, 0.122266f, 0.122266f, 0.275f, 0.4225f, -0.15125f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.275f, 0.4225f, -0.15125f, 0.002734f, 0.002734f, -0.275f, 0.490625f, -0.15125f, 0.002734f, 0.122266f, -0.275f, 0.490625f, 0.1525f, 0.122266f, 0.122266f, -0.275f, 0.4225f, 0.1525f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.275f, 0.4225f, -0.15125f, 0.002734f, 0.002734f, -0.275f, 0.4225f, 0.1525f, 0.002734f, 0.122266f, 0.275f, 0.4225f, 0.1525f, 0.122266f, 0.122266f, 0.275f, 0.4225f, -0.15125f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.275f, 0.490625f, 0.1525f, 0.002734f, 0.002734f, -0.275f, 0.490625f, -0.15125f, 0.002734f, 0.122266f, 0.275f, 0.490625f, -0.15125f, 0.122266f, 0.122266f, 0.275f, 0.490625f, 0.1525f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.21375f, 0.4875f, -0.15875f, 0.752734f, 0.127734f, 0.21375f, 0.7125f, -0.15875f, 0.752734f, 0.247266f, -0.21375f, 0.7125f, -0.15875f, 0.872266f, 0.247266f, -0.21375f, 0.4875f, -0.15875f, 0.872266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.21375f, 0.4875f, -0.14125f, 0.752734f, 0.127734f, -0.21375f, 0.7125f, -0.14125f, 0.752734f, 0.247266f, 0.21375f, 0.7125f, -0.14125f, 0.872266f, 0.247266f, 0.21375f, 0.4875f, -0.14125f, 0.872266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.21375f, 0.4875f, -0.14125f, 0.752734f, 0.127734f, 0.21375f, 0.7125f, -0.14125f, 0.752734f, 0.247266f, 0.21375f, 0.7125f, -0.15875f, 0.872266f, 0.247266f, 0.21375f, 0.4875f, -0.15875f, 0.872266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.21375f, 0.4875f, -0.15875f, 0.752734f, 0.127734f, -0.21375f, 0.7125f, -0.15875f, 0.752734f, 0.247266f, -0.21375f, 0.7125f, -0.14125f, 0.872266f, 0.247266f, -0.21375f, 0.4875f, -0.14125f, 0.872266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.21375f, 0.4875f, -0.15875f, 0.752734f, 0.127734f, -0.21375f, 0.4875f, -0.14125f, 0.752734f, 0.247266f, 0.21375f, 0.4875f, -0.14125f, 0.872266f, 0.247266f, 0.21375f, 0.4875f, -0.15875f, 0.872266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.21375f, 0.7125f, -0.14125f, 0.752734f, 0.127734f, -0.21375f, 0.7125f, -0.15875f, 0.752734f, 0.247266f, 0.21375f, 0.7125f, -0.15875f, 0.872266f, 0.247266f, 0.21375f, 0.7125f, -0.14125f, 0.872266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            -0.0575f, 0.555f, -0.1725f, 0.752734f, 0.252734f, -0.0575f, 0.65125f, -0.1725f, 0.752734f, 0.372266f, -0.175f, 0.65125f, -0.1725f, 0.872266f, 0.372266f, -0.175f, 0.555f, -0.1725f, 0.872266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.175f, 0.555f, -0.1575f, 0.002734f, 0.002734f, -0.175f, 0.65125f, -0.1575f, 0.002734f, 0.122266f, -0.0575f, 0.65125f, -0.1575f, 0.122266f, 0.122266f, -0.0575f, 0.555f, -0.1575f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.0575f, 0.555f, -0.1575f, 0.002734f, 0.002734f, -0.0575f, 0.65125f, -0.1575f, 0.002734f, 0.122266f, -0.0575f, 0.65125f, -0.1725f, 0.122266f, 0.122266f, -0.0575f, 0.555f, -0.1725f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.175f, 0.555f, -0.1725f, 0.002734f, 0.002734f, -0.175f, 0.65125f, -0.1725f, 0.002734f, 0.122266f, -0.175f, 0.65125f, -0.1575f, 0.122266f, 0.122266f, -0.175f, 0.555f, -0.1575f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.175f, 0.555f, -0.1725f, 0.002734f, 0.002734f, -0.175f, 0.555f, -0.1575f, 0.002734f, 0.122266f, -0.0575f, 0.555f, -0.1575f, 0.122266f, 0.122266f, -0.0575f, 0.555f, -0.1725f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.175f, 0.65125f, -0.1575f, 0.002734f, 0.002734f, -0.175f, 0.65125f, -0.1725f, 0.002734f, 0.122266f, -0.0575f, 0.65125f, -0.1725f, 0.122266f, 0.122266f, -0.0575f, 0.65125f, -0.1575f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.13375f, 0.535f, -0.17125f, 0.877734f, 0.252734f, -0.13375f, 0.5575f, -0.17125f, 0.877734f, 0.372266f, -0.17125f, 0.5575f, -0.17125f, 0.997266f, 0.372266f, -0.17125f, 0.535f, -0.17125f, 0.997266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.17125f, 0.535f, -0.1575f, 0.877734f, 0.252734f, -0.17125f, 0.5575f, -0.1575f, 0.877734f, 0.372266f, -0.13375f, 0.5575f, -0.1575f, 0.997266f, 0.372266f, -0.13375f, 0.535f, -0.1575f, 0.997266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.13375f, 0.535f, -0.1575f, 0.877734f, 0.252734f, -0.13375f, 0.5575f, -0.1575f, 0.877734f, 0.372266f, -0.13375f, 0.5575f, -0.17125f, 0.997266f, 0.372266f, -0.13375f, 0.535f, -0.17125f, 0.997266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.17125f, 0.535f, -0.17125f, 0.877734f, 0.252734f, -0.17125f, 0.5575f, -0.17125f, 0.877734f, 0.372266f, -0.17125f, 0.5575f, -0.1575f, 0.997266f, 0.372266f, -0.17125f, 0.535f, -0.1575f, 0.997266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.17125f, 0.535f, -0.17125f, 0.877734f, 0.252734f, -0.17125f, 0.535f, -0.1575f, 0.877734f, 0.372266f, -0.13375f, 0.535f, -0.1575f, 0.997266f, 0.372266f, -0.13375f, 0.535f, -0.17125f, 0.997266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.17125f, 0.5575f, -0.1575f, 0.877734f, 0.252734f, -0.17125f, 0.5575f, -0.17125f, 0.877734f, 0.372266f, -0.13375f, 0.5575f, -0.17125f, 0.997266f, 0.372266f, -0.13375f, 0.5575f, -0.1575f, 0.997266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.1425f, 0.52f, -0.170625f, 0.002734f, 0.002734f, -0.1425f, 0.53625f, -0.170625f, 0.002734f, 0.122266f, -0.165f, 0.53625f, -0.170625f, 0.122266f, 0.122266f, -0.165f, 0.52f, -0.170625f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.165f, 0.52f, -0.158125f, 0.002734f, 0.002734f, -0.165f, 0.53625f, -0.158125f, 0.002734f, 0.122266f, -0.1425f, 0.53625f, -0.158125f, 0.122266f, 0.122266f, -0.1425f, 0.52f, -0.158125f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.1425f, 0.52f, -0.158125f, 0.002734f, 0.002734f, -0.1425f, 0.53625f, -0.158125f, 0.002734f, 0.122266f, -0.1425f, 0.53625f, -0.170625f, 0.122266f, 0.122266f, -0.1425f, 0.52f, -0.170625f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.165f, 0.52f, -0.170625f, 0.002734f, 0.002734f, -0.165f, 0.53625f, -0.170625f, 0.002734f, 0.122266f, -0.165f, 0.53625f, -0.158125f, 0.122266f, 0.122266f, -0.165f, 0.52f, -0.158125f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.165f, 0.52f, -0.170625f, 0.002734f, 0.002734f, -0.165f, 0.52f, -0.158125f, 0.002734f, 0.122266f, -0.1425f, 0.52f, -0.158125f, 0.122266f, 0.122266f, -0.1425f, 0.52f, -0.170625f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.165f, 0.53625f, -0.158125f, 0.002734f, 0.002734f, -0.165f, 0.53625f, -0.170625f, 0.002734f, 0.122266f, -0.1425f, 0.53625f, -0.170625f, 0.122266f, 0.122266f, -0.1425f, 0.53625f, -0.158125f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.06125f, 0.535f, -0.17125f, 0.877734f, 0.252734f, -0.06125f, 0.5575f, -0.17125f, 0.877734f, 0.372266f, -0.09875f, 0.5575f, -0.17125f, 0.997266f, 0.372266f, -0.09875f, 0.535f, -0.17125f, 0.997266f, 0.252734f, -0.0f, 0.0f, -1.0f,
            -0.09875f, 0.535f, -0.1575f, 0.877734f, 0.252734f, -0.09875f, 0.5575f, -0.1575f, 0.877734f, 0.372266f, -0.06125f, 0.5575f, -0.1575f, 0.997266f, 0.372266f, -0.06125f, 0.535f, -0.1575f, 0.997266f, 0.252734f, -0.0f, 0.0f, 1.0f,
            -0.06125f, 0.535f, -0.1575f, 0.877734f, 0.252734f, -0.06125f, 0.5575f, -0.1575f, 0.877734f, 0.372266f, -0.06125f, 0.5575f, -0.17125f, 0.997266f, 0.372266f, -0.06125f, 0.535f, -0.17125f, 0.997266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.09875f, 0.535f, -0.17125f, 0.877734f, 0.252734f, -0.09875f, 0.5575f, -0.17125f, 0.877734f, 0.372266f, -0.09875f, 0.5575f, -0.1575f, 0.997266f, 0.372266f, -0.09875f, 0.535f, -0.1575f, 0.997266f, 0.252734f, -1.0f, 0.0f, 0.0f,
            -0.09875f, 0.535f, -0.17125f, 0.877734f, 0.252734f, -0.09875f, 0.535f, -0.1575f, 0.877734f, 0.372266f, -0.06125f, 0.535f, -0.1575f, 0.997266f, 0.372266f, -0.06125f, 0.535f, -0.17125f, 0.997266f, 0.252734f, -0.0f, -1.0f, -0.0f,
            -0.09875f, 0.5575f, -0.1575f, 0.877734f, 0.252734f, -0.09875f, 0.5575f, -0.17125f, 0.877734f, 0.372266f, -0.06125f, 0.5575f, -0.17125f, 0.997266f, 0.372266f, -0.06125f, 0.5575f, -0.1575f, 0.997266f, 0.252734f, 0.0f, 1.0f, -0.0f,
            -0.0675f, 0.52f, -0.170625f, 0.002734f, 0.002734f, -0.0675f, 0.53625f, -0.170625f, 0.002734f, 0.122266f, -0.09f, 0.53625f, -0.170625f, 0.122266f, 0.122266f, -0.09f, 0.52f, -0.170625f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.09f, 0.52f, -0.158125f, 0.002734f, 0.002734f, -0.09f, 0.53625f, -0.158125f, 0.002734f, 0.122266f, -0.0675f, 0.53625f, -0.158125f, 0.122266f, 0.122266f, -0.0675f, 0.52f, -0.158125f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.0675f, 0.52f, -0.158125f, 0.002734f, 0.002734f, -0.0675f, 0.53625f, -0.158125f, 0.002734f, 0.122266f, -0.0675f, 0.53625f, -0.170625f, 0.122266f, 0.122266f, -0.0675f, 0.52f, -0.170625f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.09f, 0.52f, -0.170625f, 0.002734f, 0.002734f, -0.09f, 0.53625f, -0.170625f, 0.002734f, 0.122266f, -0.09f, 0.53625f, -0.158125f, 0.122266f, 0.122266f, -0.09f, 0.52f, -0.158125f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.09f, 0.52f, -0.170625f, 0.002734f, 0.002734f, -0.09f, 0.52f, -0.158125f, 0.002734f, 0.122266f, -0.0675f, 0.52f, -0.158125f, 0.122266f, 0.122266f, -0.0675f, 0.52f, -0.170625f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.09f, 0.53625f, -0.158125f, 0.002734f, 0.002734f, -0.09f, 0.53625f, -0.170625f, 0.002734f, 0.122266f, -0.0675f, 0.53625f, -0.170625f, 0.122266f, 0.122266f, -0.0675f, 0.53625f, -0.158125f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.0425f, 0.646875f, 0.146875f, 0.252734f, 0.002734f, 0.0425f, 0.721875f, 0.146875f, 0.252734f, 0.122266f, -0.0425f, 0.721875f, 0.146875f, 0.372266f, 0.122266f, -0.0425f, 0.646875f, 0.146875f, 0.372266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.0425f, 0.646875f, 0.203125f, 0.252734f, 0.002734f, -0.0425f, 0.721875f, 0.203125f, 0.252734f, 0.122266f, 0.0425f, 0.721875f, 0.203125f, 0.372266f, 0.122266f, 0.0425f, 0.646875f, 0.203125f, 0.372266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.0425f, 0.646875f, 0.203125f, 0.252734f, 0.002734f, 0.0425f, 0.721875f, 0.203125f, 0.252734f, 0.122266f, 0.0425f, 0.721875f, 0.146875f, 0.372266f, 0.122266f, 0.0425f, 0.646875f, 0.146875f, 0.372266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.0425f, 0.646875f, 0.146875f, 0.252734f, 0.002734f, -0.0425f, 0.721875f, 0.146875f, 0.252734f, 0.122266f, -0.0425f, 0.721875f, 0.203125f, 0.372266f, 0.122266f, -0.0425f, 0.646875f, 0.203125f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.0425f, 0.646875f, 0.146875f, 0.252734f, 0.002734f, -0.0425f, 0.646875f, 0.203125f, 0.252734f, 0.122266f, 0.0425f, 0.646875f, 0.203125f, 0.372266f, 0.122266f, 0.0425f, 0.646875f, 0.146875f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.0425f, 0.721875f, 0.203125f, 0.252734f, 0.002734f, -0.0425f, 0.721875f, 0.146875f, 0.252734f, 0.122266f, 0.0425f, 0.721875f, 0.146875f, 0.372266f, 0.122266f, 0.0425f, 0.721875f, 0.203125f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.174596f, 0.615625f, 0.214617f, 0.252734f, 0.002734f, 0.174596f, 0.728125f, 0.214617f, 0.252734f, 0.122266f, 0.041788f, 0.728125f, 0.159606f, 0.372266f, 0.122266f, 0.041788f, 0.615625f, 0.159606f, 0.372266f, 0.002734f, 0.38268f, 0.0f, -0.92388f,
            0.024328f, 0.615625f, 0.201758f, 0.252734f, 0.002734f, 0.024328f, 0.728125f, 0.201758f, 0.252734f, 0.122266f, 0.157136f, 0.728125f, 0.256769f, 0.372266f, 0.122266f, 0.157136f, 0.615625f, 0.256769f, 0.372266f, 0.002734f, -0.38268f, 0.0f, 0.92388f,
            0.157136f, 0.615625f, 0.256769f, 0.252734f, 0.002734f, 0.157136f, 0.728125f, 0.256769f, 0.252734f, 0.122266f, 0.174596f, 0.728125f, 0.214617f, 0.372266f, 0.122266f, 0.174596f, 0.615625f, 0.214617f, 0.372266f, 0.002734f, 0.92388f, 0.0f, 0.38268f,
            0.041788f, 0.615625f, 0.159606f, 0.252734f, 0.002734f, 0.041788f, 0.728125f, 0.159606f, 0.252734f, 0.122266f, 0.024328f, 0.728125f, 0.201758f, 0.372266f, 0.122266f, 0.024328f, 0.615625f, 0.201758f, 0.372266f, 0.002734f, -0.92388f, 0.0f, -0.38268f,
            0.041788f, 0.615625f, 0.159606f, 0.252734f, 0.002734f, 0.024328f, 0.615625f, 0.201758f, 0.252734f, 0.122266f, 0.157136f, 0.615625f, 0.256769f, 0.372266f, 0.122266f, 0.174596f, 0.615625f, 0.214617f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            0.024328f, 0.728125f, 0.201758f, 0.252734f, 0.002734f, 0.041788f, 0.728125f, 0.159606f, 0.252734f, 0.122266f, 0.174596f, 0.728125f, 0.214617f, 0.372266f, 0.122266f, 0.157136f, 0.728125f, 0.256769f, 0.372266f, 0.002734f, -0.0f, 1.0f, -0.0f,
            -0.041788f, 0.615625f, 0.159606f, 0.252734f, 0.002734f, -0.041788f, 0.728125f, 0.159606f, 0.252734f, 0.122266f, -0.174596f, 0.728125f, 0.214617f, 0.372266f, 0.122266f, -0.174596f, 0.615625f, 0.214617f, 0.372266f, 0.002734f, -0.38268f, 0.0f, -0.92388f,
            -0.157136f, 0.615625f, 0.256769f, 0.252734f, 0.002734f, -0.157136f, 0.728125f, 0.256769f, 0.252734f, 0.122266f, -0.024328f, 0.728125f, 0.201758f, 0.372266f, 0.122266f, -0.024328f, 0.615625f, 0.201758f, 0.372266f, 0.002734f, 0.38268f, 0.0f, 0.92388f,
            -0.024328f, 0.615625f, 0.201758f, 0.252734f, 0.002734f, -0.024328f, 0.728125f, 0.201758f, 0.252734f, 0.122266f, -0.041788f, 0.728125f, 0.159606f, 0.372266f, 0.122266f, -0.041788f, 0.615625f, 0.159606f, 0.372266f, 0.002734f, 0.92388f, 0.0f, -0.38268f,
            -0.174596f, 0.615625f, 0.214617f, 0.252734f, 0.002734f, -0.174596f, 0.728125f, 0.214617f, 0.252734f, 0.122266f, -0.157136f, 0.728125f, 0.256769f, 0.372266f, 0.122266f, -0.157136f, 0.615625f, 0.256769f, 0.372266f, 0.002734f, -0.92388f, 0.0f, 0.38268f,
            -0.174596f, 0.615625f, 0.214617f, 0.252734f, 0.002734f, -0.157136f, 0.615625f, 0.256769f, 0.252734f, 0.122266f, -0.024328f, 0.615625f, 0.201758f, 0.372266f, 0.122266f, -0.041788f, 0.615625f, 0.159606f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.157136f, 0.728125f, 0.256769f, 0.252734f, 0.002734f, -0.174596f, 0.728125f, 0.214617f, 0.252734f, 0.122266f, -0.041788f, 0.728125f, 0.159606f, 0.372266f, 0.122266f, -0.024328f, 0.728125f, 0.201758f, 0.372266f, 0.002734f, -0.0f, 1.0f, -0.0f,
            0.095f, 0.706473f, 0.168166f, 0.252734f, 0.002734f, 0.095f, 0.891249f, 0.244703f, 0.252734f, 0.122266f, 0.03f, 0.891249f, 0.244703f, 0.372266f, 0.122266f, 0.03f, 0.706473f, 0.168166f, 0.372266f, 0.002734f, -0.0f, 0.38268f, -0.92388f,
            0.03f, 0.696428f, 0.192418f, 0.252734f, 0.002734f, 0.03f, 0.881204f, 0.268955f, 0.252734f, 0.122266f, 0.095f, 0.881204f, 0.268955f, 0.372266f, 0.122266f, 0.095f, 0.696428f, 0.192418f, 0.372266f, 0.002734f, -0.0f, -0.38268f, 0.92388f,
            0.095f, 0.696428f, 0.192418f, 0.252734f, 0.002734f, 0.095f, 0.881204f, 0.268955f, 0.252734f, 0.122266f, 0.095f, 0.891249f, 0.244703f, 0.372266f, 0.122266f, 0.095f, 0.706473f, 0.168166f, 0.372266f, 0.002734f, 1.0f, -0.0f, -0.0f,
            0.03f, 0.706473f, 0.168166f, 0.252734f, 0.002734f, 0.03f, 0.891249f, 0.244703f, 0.252734f, 0.122266f, 0.03f, 0.881204f, 0.268955f, 0.372266f, 0.122266f, 0.03f, 0.696428f, 0.192418f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            0.03f, 0.706473f, 0.168166f, 0.252734f, 0.002734f, 0.03f, 0.696428f, 0.192418f, 0.252734f, 0.122266f, 0.095f, 0.696428f, 0.192418f, 0.372266f, 0.122266f, 0.095f, 0.706473f, 0.168166f, 0.372266f, 0.002734f, -0.0f, -0.92388f, -0.38268f,
            0.03f, 0.881204f, 0.268955f, 0.252734f, 0.002734f, 0.03f, 0.891249f, 0.244703f, 0.252734f, 0.122266f, 0.095f, 0.891249f, 0.244703f, 0.372266f, 0.122266f, 0.095f, 0.881204f, 0.268955f, 0.372266f, 0.002734f, -0.0f, 0.92388f, 0.38268f,
            -0.03f, 0.706473f, 0.168166f, 0.252734f, 0.002734f, -0.03f, 0.891249f, 0.244703f, 0.252734f, 0.122266f, -0.095f, 0.891249f, 0.244703f, 0.372266f, 0.122266f, -0.095f, 0.706473f, 0.168166f, 0.372266f, 0.002734f, -0.0f, 0.38268f, -0.92388f,
            -0.095f, 0.696428f, 0.192418f, 0.252734f, 0.002734f, -0.095f, 0.881204f, 0.268955f, 0.252734f, 0.122266f, -0.03f, 0.881204f, 0.268955f, 0.372266f, 0.122266f, -0.03f, 0.696428f, 0.192418f, 0.372266f, 0.002734f, -0.0f, -0.38268f, 0.92388f,
            -0.03f, 0.696428f, 0.192418f, 0.252734f, 0.002734f, -0.03f, 0.881204f, 0.268955f, 0.252734f, 0.122266f, -0.03f, 0.891249f, 0.244703f, 0.372266f, 0.122266f, -0.03f, 0.706473f, 0.168166f, 0.372266f, 0.002734f, 1.0f, -0.0f, -0.0f,
            -0.095f, 0.706473f, 0.168166f, 0.252734f, 0.002734f, -0.095f, 0.891249f, 0.244703f, 0.252734f, 0.122266f, -0.095f, 0.881204f, 0.268955f, 0.372266f, 0.122266f, -0.095f, 0.696428f, 0.192418f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.095f, 0.706473f, 0.168166f, 0.252734f, 0.002734f, -0.095f, 0.696428f, 0.192418f, 0.252734f, 0.122266f, -0.03f, 0.696428f, 0.192418f, 0.372266f, 0.122266f, -0.03f, 0.706473f, 0.168166f, 0.372266f, 0.002734f, -0.0f, -0.92388f, -0.38268f,
            -0.095f, 0.881204f, 0.268955f, 0.252734f, 0.002734f, -0.095f, 0.891249f, 0.244703f, 0.252734f, 0.122266f, -0.03f, 0.891249f, 0.244703f, 0.372266f, 0.122266f, -0.03f, 0.881204f, 0.268955f, 0.372266f, 0.002734f, -0.0f, 0.92388f, 0.38268f,
        };
    }

    // Bone 'tail_base' — 6 cubes, 36 quads
    public static final float[] TAIL_BASE = build_TAIL_BASE();
    private static float[] build_TAIL_BASE() {
        return new float[] {
            0.03625f, -0.033655f, 0.00666f, 0.002734f, 0.127734f, 0.03625f, 0.032749f, -0.020845f, 0.002734f, 0.247266f, -0.03625f, 0.032749f, -0.020845f, 0.122266f, 0.247266f, -0.03625f, -0.033655f, 0.00666f, 0.122266f, 0.127734f, -0.0f, -0.38268f, -0.92388f,
            -0.03625f, 0.018964f, 0.133694f, 0.002734f, 0.127734f, -0.03625f, 0.085368f, 0.106188f, 0.002734f, 0.247266f, 0.03625f, 0.085368f, 0.106188f, 0.122266f, 0.247266f, 0.03625f, 0.018964f, 0.133694f, 0.122266f, 0.127734f, -0.0f, 0.38268f, 0.92388f,
            0.03625f, 0.018964f, 0.133694f, 0.002734f, 0.127734f, 0.03625f, 0.085368f, 0.106188f, 0.002734f, 0.247266f, 0.03625f, 0.032749f, -0.020845f, 0.122266f, 0.247266f, 0.03625f, -0.033655f, 0.00666f, 0.122266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.03625f, -0.033655f, 0.00666f, 0.002734f, 0.127734f, -0.03625f, 0.032749f, -0.020845f, 0.002734f, 0.247266f, -0.03625f, 0.085368f, 0.106188f, 0.122266f, 0.247266f, -0.03625f, 0.018964f, 0.133694f, 0.122266f, 0.127734f, -1.0f, 0.0f, -0.0f,
            -0.03625f, -0.033655f, 0.00666f, 0.002734f, 0.127734f, -0.03625f, 0.018964f, 0.133694f, 0.002734f, 0.247266f, 0.03625f, 0.018964f, 0.133694f, 0.122266f, 0.247266f, 0.03625f, -0.033655f, 0.00666f, 0.122266f, 0.127734f, -0.0f, -0.92388f, 0.38268f,
            -0.03625f, 0.085368f, 0.106188f, 0.002734f, 0.127734f, -0.03625f, 0.032749f, -0.020845f, 0.002734f, 0.247266f, 0.03625f, 0.032749f, -0.020845f, 0.122266f, 0.247266f, 0.03625f, 0.085368f, 0.106188f, 0.122266f, 0.127734f, 0.0f, 0.92388f, -0.38268f,
            0.035f, 0.033125f, 0.0875f, 0.002734f, 0.127734f, 0.035f, 0.10625f, 0.0875f, 0.002734f, 0.247266f, -0.035f, 0.10625f, 0.0875f, 0.122266f, 0.247266f, -0.035f, 0.033125f, 0.0875f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.035f, 0.033125f, 0.225f, 0.002734f, 0.127734f, -0.035f, 0.10625f, 0.225f, 0.002734f, 0.247266f, 0.035f, 0.10625f, 0.225f, 0.122266f, 0.247266f, 0.035f, 0.033125f, 0.225f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.035f, 0.033125f, 0.225f, 0.002734f, 0.127734f, 0.035f, 0.10625f, 0.225f, 0.002734f, 0.247266f, 0.035f, 0.10625f, 0.0875f, 0.122266f, 0.247266f, 0.035f, 0.033125f, 0.0875f, 0.122266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.035f, 0.033125f, 0.0875f, 0.002734f, 0.127734f, -0.035f, 0.10625f, 0.0875f, 0.002734f, 0.247266f, -0.035f, 0.10625f, 0.225f, 0.122266f, 0.247266f, -0.035f, 0.033125f, 0.225f, 0.122266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.035f, 0.033125f, 0.0875f, 0.002734f, 0.127734f, -0.035f, 0.033125f, 0.225f, 0.002734f, 0.247266f, 0.035f, 0.033125f, 0.225f, 0.122266f, 0.247266f, 0.035f, 0.033125f, 0.0875f, 0.122266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.035f, 0.10625f, 0.225f, 0.002734f, 0.127734f, -0.035f, 0.10625f, 0.0875f, 0.002734f, 0.247266f, 0.035f, 0.10625f, 0.0875f, 0.122266f, 0.247266f, 0.035f, 0.10625f, 0.225f, 0.122266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            0.034375f, 0.027822f, 0.173143f, 0.002734f, 0.127734f, 0.034375f, 0.1f, 0.20304f, 0.002734f, 0.247266f, -0.034375f, 0.1f, 0.20304f, 0.122266f, 0.247266f, -0.034375f, 0.027822f, 0.173143f, 0.122266f, 0.127734f, -0.0f, 0.38268f, -0.92388f,
            -0.034375f, -0.018818f, 0.285741f, 0.002734f, 0.127734f, -0.034375f, 0.05336f, 0.315638f, 0.002734f, 0.247266f, 0.034375f, 0.05336f, 0.315638f, 0.122266f, 0.247266f, 0.034375f, -0.018818f, 0.285741f, 0.122266f, 0.127734f, -0.0f, -0.38268f, 0.92388f,
            0.034375f, -0.018818f, 0.285741f, 0.002734f, 0.127734f, 0.034375f, 0.05336f, 0.315638f, 0.002734f, 0.247266f, 0.034375f, 0.1f, 0.20304f, 0.122266f, 0.247266f, 0.034375f, 0.027822f, 0.173143f, 0.122266f, 0.127734f, 1.0f, 0.0f, -0.0f,
            -0.034375f, 0.027822f, 0.173143f, 0.002734f, 0.127734f, -0.034375f, 0.1f, 0.20304f, 0.002734f, 0.247266f, -0.034375f, 0.05336f, 0.315638f, 0.122266f, 0.247266f, -0.034375f, -0.018818f, 0.285741f, 0.122266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.034375f, 0.027822f, 0.173143f, 0.002734f, 0.127734f, -0.034375f, -0.018818f, 0.285741f, 0.002734f, 0.247266f, 0.034375f, -0.018818f, 0.285741f, 0.122266f, 0.247266f, 0.034375f, 0.027822f, 0.173143f, 0.122266f, 0.127734f, -0.0f, -0.92388f, -0.38268f,
            -0.034375f, 0.05336f, 0.315638f, 0.002734f, 0.127734f, -0.034375f, 0.1f, 0.20304f, 0.002734f, 0.247266f, 0.034375f, 0.1f, 0.20304f, 0.122266f, 0.247266f, 0.034375f, 0.05336f, 0.315638f, 0.122266f, 0.127734f, -0.0f, 0.92388f, 0.38268f,
            0.04f, 0.029375f, 0.125f, 0.877734f, 0.127734f, 0.04f, 0.110625f, 0.125f, 0.877734f, 0.247266f, -0.04f, 0.110625f, 0.125f, 0.997266f, 0.247266f, -0.04f, 0.029375f, 0.125f, 0.997266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.04f, 0.029375f, 0.160625f, 0.877734f, 0.127734f, -0.04f, 0.110625f, 0.160625f, 0.877734f, 0.247266f, 0.04f, 0.110625f, 0.160625f, 0.997266f, 0.247266f, 0.04f, 0.029375f, 0.160625f, 0.997266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.04f, 0.029375f, 0.160625f, 0.877734f, 0.127734f, 0.04f, 0.110625f, 0.160625f, 0.877734f, 0.247266f, 0.04f, 0.110625f, 0.125f, 0.997266f, 0.247266f, 0.04f, 0.029375f, 0.125f, 0.997266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.04f, 0.029375f, 0.125f, 0.877734f, 0.127734f, -0.04f, 0.110625f, 0.125f, 0.877734f, 0.247266f, -0.04f, 0.110625f, 0.160625f, 0.997266f, 0.247266f, -0.04f, 0.029375f, 0.160625f, 0.997266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.04f, 0.029375f, 0.125f, 0.877734f, 0.127734f, -0.04f, 0.029375f, 0.160625f, 0.877734f, 0.247266f, 0.04f, 0.029375f, 0.160625f, 0.997266f, 0.247266f, 0.04f, 0.029375f, 0.125f, 0.997266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.04f, 0.110625f, 0.160625f, 0.877734f, 0.127734f, -0.04f, 0.110625f, 0.125f, 0.877734f, 0.247266f, 0.04f, 0.110625f, 0.125f, 0.997266f, 0.247266f, 0.04f, 0.110625f, 0.160625f, 0.997266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            0.065094f, 0.024438f, 0.130625f, 0.877734f, 0.127734f, 0.088294f, 0.080448f, 0.130625f, 0.877734f, 0.247266f, 0.04441f, 0.098626f, 0.130625f, 0.997266f, 0.247266f, 0.02121f, 0.042615f, 0.130625f, 0.997266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            0.02121f, 0.042615f, 0.155625f, 0.877734f, 0.127734f, 0.04441f, 0.098626f, 0.155625f, 0.877734f, 0.247266f, 0.088294f, 0.080448f, 0.155625f, 0.997266f, 0.247266f, 0.065094f, 0.024438f, 0.155625f, 0.997266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.065094f, 0.024438f, 0.155625f, 0.877734f, 0.127734f, 0.088294f, 0.080448f, 0.155625f, 0.877734f, 0.247266f, 0.088294f, 0.080448f, 0.130625f, 0.997266f, 0.247266f, 0.065094f, 0.024438f, 0.130625f, 0.997266f, 0.127734f, 0.92388f, -0.38268f, 0.0f,
            0.02121f, 0.042615f, 0.130625f, 0.877734f, 0.127734f, 0.04441f, 0.098626f, 0.130625f, 0.877734f, 0.247266f, 0.04441f, 0.098626f, 0.155625f, 0.997266f, 0.247266f, 0.02121f, 0.042615f, 0.155625f, 0.997266f, 0.127734f, -0.92388f, 0.38268f, 0.0f,
            0.02121f, 0.042615f, 0.130625f, 0.877734f, 0.127734f, 0.02121f, 0.042615f, 0.155625f, 0.877734f, 0.247266f, 0.065094f, 0.024438f, 0.155625f, 0.997266f, 0.247266f, 0.065094f, 0.024438f, 0.130625f, 0.997266f, 0.127734f, -0.38268f, -0.92388f, -0.0f,
            0.04441f, 0.098626f, 0.155625f, 0.877734f, 0.127734f, 0.04441f, 0.098626f, 0.130625f, 0.877734f, 0.247266f, 0.088294f, 0.080448f, 0.130625f, 0.997266f, 0.247266f, 0.088294f, 0.080448f, 0.155625f, 0.997266f, 0.127734f, 0.38268f, 0.92388f, -0.0f,
            -0.02121f, 0.042615f, 0.130625f, 0.877734f, 0.127734f, -0.04441f, 0.098626f, 0.130625f, 0.877734f, 0.247266f, -0.088294f, 0.080448f, 0.130625f, 0.997266f, 0.247266f, -0.065094f, 0.024438f, 0.130625f, 0.997266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.065094f, 0.024438f, 0.155625f, 0.877734f, 0.127734f, -0.088294f, 0.080448f, 0.155625f, 0.877734f, 0.247266f, -0.04441f, 0.098626f, 0.155625f, 0.997266f, 0.247266f, -0.02121f, 0.042615f, 0.155625f, 0.997266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            -0.02121f, 0.042615f, 0.155625f, 0.877734f, 0.127734f, -0.04441f, 0.098626f, 0.155625f, 0.877734f, 0.247266f, -0.04441f, 0.098626f, 0.130625f, 0.997266f, 0.247266f, -0.02121f, 0.042615f, 0.130625f, 0.997266f, 0.127734f, 0.92388f, 0.38268f, -0.0f,
            -0.065094f, 0.024438f, 0.130625f, 0.877734f, 0.127734f, -0.088294f, 0.080448f, 0.130625f, 0.877734f, 0.247266f, -0.088294f, 0.080448f, 0.155625f, 0.997266f, 0.247266f, -0.065094f, 0.024438f, 0.155625f, 0.997266f, 0.127734f, -0.92388f, -0.38268f, -0.0f,
            -0.065094f, 0.024438f, 0.130625f, 0.877734f, 0.127734f, -0.065094f, 0.024438f, 0.155625f, 0.877734f, 0.247266f, -0.02121f, 0.042615f, 0.155625f, 0.997266f, 0.247266f, -0.02121f, 0.042615f, 0.130625f, 0.997266f, 0.127734f, 0.38268f, -0.92388f, -0.0f,
            -0.088294f, 0.080448f, 0.155625f, 0.877734f, 0.127734f, -0.088294f, 0.080448f, 0.130625f, 0.877734f, 0.247266f, -0.04441f, 0.098626f, 0.130625f, 0.997266f, 0.247266f, -0.04441f, 0.098626f, 0.155625f, 0.997266f, 0.127734f, -0.38268f, 0.92388f, -0.0f,
        };
    }

    // Bone 'tail_upper' — 3 cubes, 18 quads
    public static final float[] TAIL_UPPER = build_TAIL_UPPER();
    private static float[] build_TAIL_UPPER() {
        return new float[] {
            0.033125f, -0.117962f, -0.082686f, 0.002734f, 0.127734f, 0.033125f, 0.02062f, -0.025284f, 0.002734f, 0.247266f, -0.033125f, 0.02062f, -0.025284f, 0.122266f, 0.247266f, -0.033125f, -0.117962f, -0.082686f, 0.122266f, 0.127734f, -0.0f, 0.38268f, -0.92388f,
            -0.033125f, -0.146663f, -0.013395f, 0.002734f, 0.127734f, -0.033125f, -0.008081f, 0.044007f, 0.002734f, 0.247266f, 0.033125f, -0.008081f, 0.044007f, 0.122266f, 0.247266f, 0.033125f, -0.146663f, -0.013395f, 0.122266f, 0.127734f, -0.0f, -0.38268f, 0.92388f,
            0.033125f, -0.146663f, -0.013395f, 0.002734f, 0.127734f, 0.033125f, -0.008081f, 0.044007f, 0.002734f, 0.247266f, 0.033125f, 0.02062f, -0.025284f, 0.122266f, 0.247266f, 0.033125f, -0.117962f, -0.082686f, 0.122266f, 0.127734f, 1.0f, 0.0f, -0.0f,
            -0.033125f, -0.117962f, -0.082686f, 0.002734f, 0.127734f, -0.033125f, 0.02062f, -0.025284f, 0.002734f, 0.247266f, -0.033125f, -0.008081f, 0.044007f, 0.122266f, 0.247266f, -0.033125f, -0.146663f, -0.013395f, 0.122266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.033125f, -0.117962f, -0.082686f, 0.002734f, 0.127734f, -0.033125f, -0.146663f, -0.013395f, 0.002734f, 0.247266f, 0.033125f, -0.146663f, -0.013395f, 0.122266f, 0.247266f, 0.033125f, -0.117962f, -0.082686f, 0.122266f, 0.127734f, -0.0f, -0.92388f, -0.38268f,
            -0.033125f, -0.008081f, 0.044007f, 0.002734f, 0.127734f, -0.033125f, 0.02062f, -0.025284f, 0.002734f, 0.247266f, 0.033125f, 0.02062f, -0.025284f, 0.122266f, 0.247266f, 0.033125f, -0.008081f, 0.044007f, 0.122266f, 0.127734f, -0.0f, 0.92388f, 0.38268f,
            0.0325f, -0.25f, 0.001875f, 0.002734f, 0.127734f, 0.0325f, -0.1125f, 0.001875f, 0.002734f, 0.247266f, -0.0325f, -0.1125f, 0.001875f, 0.122266f, 0.247266f, -0.0325f, -0.25f, 0.001875f, 0.122266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.0325f, -0.25f, 0.073125f, 0.002734f, 0.127734f, -0.0325f, -0.1125f, 0.073125f, 0.002734f, 0.247266f, 0.0325f, -0.1125f, 0.073125f, 0.122266f, 0.247266f, 0.0325f, -0.25f, 0.073125f, 0.122266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.0325f, -0.25f, 0.073125f, 0.002734f, 0.127734f, 0.0325f, -0.1125f, 0.073125f, 0.002734f, 0.247266f, 0.0325f, -0.1125f, 0.001875f, 0.122266f, 0.247266f, 0.0325f, -0.25f, 0.001875f, 0.122266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.0325f, -0.25f, 0.001875f, 0.002734f, 0.127734f, -0.0325f, -0.1125f, 0.001875f, 0.002734f, 0.247266f, -0.0325f, -0.1125f, 0.073125f, 0.122266f, 0.247266f, -0.0325f, -0.25f, 0.073125f, 0.122266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.0325f, -0.25f, 0.001875f, 0.002734f, 0.127734f, -0.0325f, -0.25f, 0.073125f, 0.002734f, 0.247266f, 0.0325f, -0.25f, 0.073125f, 0.122266f, 0.247266f, 0.0325f, -0.25f, 0.001875f, 0.122266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.0325f, -0.1125f, 0.073125f, 0.002734f, 0.127734f, -0.0325f, -0.1125f, 0.001875f, 0.002734f, 0.247266f, 0.0325f, -0.1125f, 0.001875f, 0.122266f, 0.247266f, 0.0325f, -0.1125f, 0.073125f, 0.122266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            0.034375f, -0.329085f, 0.036876f, 0.252734f, 0.127734f, 0.034375f, -0.236697f, -0.001393f, 0.252734f, 0.247266f, -0.034375f, -0.236697f, -0.001393f, 0.372266f, 0.247266f, -0.034375f, -0.329085f, 0.036876f, 0.372266f, 0.127734f, -0.0f, -0.38268f, -0.92388f,
            -0.034375f, -0.301819f, 0.102702f, 0.252734f, 0.127734f, -0.034375f, -0.209431f, 0.064434f, 0.252734f, 0.247266f, 0.034375f, -0.209431f, 0.064434f, 0.372266f, 0.247266f, 0.034375f, -0.301819f, 0.102702f, 0.372266f, 0.127734f, -0.0f, 0.38268f, 0.92388f,
            0.034375f, -0.301819f, 0.102702f, 0.252734f, 0.127734f, 0.034375f, -0.209431f, 0.064434f, 0.252734f, 0.247266f, 0.034375f, -0.236697f, -0.001393f, 0.372266f, 0.247266f, 0.034375f, -0.329085f, 0.036876f, 0.372266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.034375f, -0.329085f, 0.036876f, 0.252734f, 0.127734f, -0.034375f, -0.236697f, -0.001393f, 0.252734f, 0.247266f, -0.034375f, -0.209431f, 0.064434f, 0.372266f, 0.247266f, -0.034375f, -0.301819f, 0.102702f, 0.372266f, 0.127734f, -1.0f, 0.0f, -0.0f,
            -0.034375f, -0.329085f, 0.036876f, 0.252734f, 0.127734f, -0.034375f, -0.301819f, 0.102702f, 0.252734f, 0.247266f, 0.034375f, -0.301819f, 0.102702f, 0.372266f, 0.247266f, 0.034375f, -0.329085f, 0.036876f, 0.372266f, 0.127734f, -0.0f, -0.92388f, 0.38268f,
            -0.034375f, -0.209431f, 0.064434f, 0.252734f, 0.127734f, -0.034375f, -0.236697f, -0.001393f, 0.252734f, 0.247266f, 0.034375f, -0.236697f, -0.001393f, 0.372266f, 0.247266f, 0.034375f, -0.209431f, 0.064434f, 0.372266f, 0.127734f, 0.0f, 0.92388f, -0.38268f,
        };
    }

    // Bone 'skirt_waist' — 1 cubes, 6 quads
    public static final float[] SKIRT_WAIST = build_SKIRT_WAIST();
    private static float[] build_SKIRT_WAIST() {
        return new float[] {
            0.27875f, -0.05625f, -0.15875f, 0.002734f, 0.002734f, 0.27875f, 0.03125f, -0.15875f, 0.002734f, 0.122266f, -0.27875f, 0.03125f, -0.15875f, 0.122266f, 0.122266f, -0.27875f, -0.05625f, -0.15875f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.27875f, -0.05625f, 0.15875f, 0.002734f, 0.002734f, -0.27875f, 0.03125f, 0.15875f, 0.002734f, 0.122266f, 0.27875f, 0.03125f, 0.15875f, 0.122266f, 0.122266f, 0.27875f, -0.05625f, 0.15875f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.27875f, -0.05625f, 0.15875f, 0.002734f, 0.002734f, 0.27875f, 0.03125f, 0.15875f, 0.002734f, 0.122266f, 0.27875f, 0.03125f, -0.15875f, 0.122266f, 0.122266f, 0.27875f, -0.05625f, -0.15875f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.27875f, -0.05625f, -0.15875f, 0.002734f, 0.002734f, -0.27875f, 0.03125f, -0.15875f, 0.002734f, 0.122266f, -0.27875f, 0.03125f, 0.15875f, 0.122266f, 0.122266f, -0.27875f, -0.05625f, 0.15875f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.27875f, -0.05625f, -0.15875f, 0.002734f, 0.002734f, -0.27875f, -0.05625f, 0.15875f, 0.002734f, 0.122266f, 0.27875f, -0.05625f, 0.15875f, 0.122266f, 0.122266f, 0.27875f, -0.05625f, -0.15875f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.27875f, 0.03125f, 0.15875f, 0.002734f, 0.002734f, -0.27875f, 0.03125f, -0.15875f, 0.002734f, 0.122266f, 0.27875f, 0.03125f, -0.15875f, 0.122266f, 0.122266f, 0.27875f, 0.03125f, 0.15875f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'skirt_front' — 4 cubes, 24 quads
    public static final float[] SKIRT_FRONT = build_SKIRT_FRONT();
    private static float[] build_SKIRT_FRONT() {
        return new float[] {
            0.2925f, 0.0625f, -0.025625f, 0.127734f, 0.002734f, 0.2925f, 0.20625f, -0.025625f, 0.127734f, 0.122266f, -0.2925f, 0.20625f, -0.025625f, 0.247266f, 0.122266f, -0.2925f, 0.0625f, -0.025625f, 0.247266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.2925f, 0.0625f, 0.010625f, 0.127734f, 0.002734f, -0.2925f, 0.20625f, 0.010625f, 0.127734f, 0.122266f, 0.2925f, 0.20625f, 0.010625f, 0.247266f, 0.122266f, 0.2925f, 0.0625f, 0.010625f, 0.247266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.2925f, 0.0625f, 0.010625f, 0.127734f, 0.002734f, 0.2925f, 0.20625f, 0.010625f, 0.127734f, 0.122266f, 0.2925f, 0.20625f, -0.025625f, 0.247266f, 0.122266f, 0.2925f, 0.0625f, -0.025625f, 0.247266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.2925f, 0.0625f, -0.025625f, 0.127734f, 0.002734f, -0.2925f, 0.20625f, -0.025625f, 0.127734f, 0.122266f, -0.2925f, 0.20625f, 0.010625f, 0.247266f, 0.122266f, -0.2925f, 0.0625f, 0.010625f, 0.247266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.2925f, 0.0625f, -0.025625f, 0.127734f, 0.002734f, -0.2925f, 0.0625f, 0.010625f, 0.127734f, 0.122266f, 0.2925f, 0.0625f, 0.010625f, 0.247266f, 0.122266f, 0.2925f, 0.0625f, -0.025625f, 0.247266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.2925f, 0.20625f, 0.010625f, 0.127734f, 0.002734f, -0.2925f, 0.20625f, -0.025625f, 0.127734f, 0.122266f, 0.2925f, 0.20625f, -0.025625f, 0.247266f, 0.122266f, 0.2925f, 0.20625f, 0.010625f, 0.247266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.28f, -0.010302f, -0.016704f, 0.127734f, 0.002734f, 0.28f, 0.177361f, -0.094437f, 0.127734f, 0.122266f, -0.28f, 0.177361f, -0.094437f, 0.247266f, 0.122266f, -0.28f, -0.010302f, -0.016704f, 0.247266f, 0.002734f, -0.0f, -0.38268f, -0.92388f,
            -0.28f, 0.001179f, 0.011012f, 0.127734f, 0.002734f, -0.28f, 0.188842f, -0.06672f, 0.127734f, 0.122266f, 0.28f, 0.188842f, -0.06672f, 0.247266f, 0.122266f, 0.28f, 0.001179f, 0.011012f, 0.247266f, 0.002734f, -0.0f, 0.38268f, 0.92388f,
            0.28f, 0.001179f, 0.011012f, 0.127734f, 0.002734f, 0.28f, 0.188842f, -0.06672f, 0.127734f, 0.122266f, 0.28f, 0.177361f, -0.094437f, 0.247266f, 0.122266f, 0.28f, -0.010302f, -0.016704f, 0.247266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.28f, -0.010302f, -0.016704f, 0.127734f, 0.002734f, -0.28f, 0.177361f, -0.094437f, 0.127734f, 0.122266f, -0.28f, 0.188842f, -0.06672f, 0.247266f, 0.122266f, -0.28f, 0.001179f, 0.011012f, 0.247266f, 0.002734f, -1.0f, 0.0f, -0.0f,
            -0.28f, -0.010302f, -0.016704f, 0.127734f, 0.002734f, -0.28f, 0.001179f, 0.011012f, 0.127734f, 0.122266f, 0.28f, 0.001179f, 0.011012f, 0.247266f, 0.122266f, 0.28f, -0.010302f, -0.016704f, 0.247266f, 0.002734f, -0.0f, -0.92388f, 0.38268f,
            -0.28f, 0.188842f, -0.06672f, 0.127734f, 0.002734f, -0.28f, 0.177361f, -0.094437f, 0.127734f, 0.122266f, 0.28f, 0.177361f, -0.094437f, 0.247266f, 0.122266f, 0.28f, 0.188842f, -0.06672f, 0.247266f, 0.002734f, 0.0f, 0.92388f, -0.38268f,
            0.196875f, -0.015085f, -0.028253f, 0.127734f, 0.252734f, 0.196875f, 0.166804f, -0.103594f, 0.127734f, 0.372266f, -0.196875f, 0.166804f, -0.103594f, 0.247266f, 0.372266f, -0.196875f, -0.015085f, -0.028253f, 0.247266f, 0.252734f, -0.0f, -0.38268f, -0.92388f,
            -0.196875f, -0.005518f, -0.005156f, 0.127734f, 0.252734f, -0.196875f, 0.176371f, -0.080497f, 0.127734f, 0.372266f, 0.196875f, 0.176371f, -0.080497f, 0.247266f, 0.372266f, 0.196875f, -0.005518f, -0.005156f, 0.247266f, 0.252734f, -0.0f, 0.38268f, 0.92388f,
            0.196875f, -0.005518f, -0.005156f, 0.127734f, 0.252734f, 0.196875f, 0.176371f, -0.080497f, 0.127734f, 0.372266f, 0.196875f, 0.166804f, -0.103594f, 0.247266f, 0.372266f, 0.196875f, -0.015085f, -0.028253f, 0.247266f, 0.252734f, 1.0f, 0.0f, 0.0f,
            -0.196875f, -0.015085f, -0.028253f, 0.127734f, 0.252734f, -0.196875f, 0.166804f, -0.103594f, 0.127734f, 0.372266f, -0.196875f, 0.176371f, -0.080497f, 0.247266f, 0.372266f, -0.196875f, -0.005518f, -0.005156f, 0.247266f, 0.252734f, -1.0f, 0.0f, -0.0f,
            -0.196875f, -0.015085f, -0.028253f, 0.127734f, 0.252734f, -0.196875f, -0.005518f, -0.005156f, 0.127734f, 0.372266f, 0.196875f, -0.005518f, -0.005156f, 0.247266f, 0.372266f, 0.196875f, -0.015085f, -0.028253f, 0.247266f, 0.252734f, -0.0f, -0.92388f, 0.38268f,
            -0.196875f, 0.176371f, -0.080497f, 0.127734f, 0.252734f, -0.196875f, 0.166804f, -0.103594f, 0.127734f, 0.372266f, 0.196875f, 0.166804f, -0.103594f, 0.247266f, 0.372266f, 0.196875f, 0.176371f, -0.080497f, 0.247266f, 0.252734f, 0.0f, 0.92388f, -0.38268f,
            0.29f, 0.198125f, -0.029375f, 0.377734f, 0.002734f, 0.29f, 0.226875f, -0.029375f, 0.377734f, 0.122266f, -0.29f, 0.226875f, -0.029375f, 0.497266f, 0.122266f, -0.29f, 0.198125f, -0.029375f, 0.497266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.29f, 0.198125f, 0.005625f, 0.377734f, 0.002734f, -0.29f, 0.226875f, 0.005625f, 0.377734f, 0.122266f, 0.29f, 0.226875f, 0.005625f, 0.497266f, 0.122266f, 0.29f, 0.198125f, 0.005625f, 0.497266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.29f, 0.198125f, 0.005625f, 0.377734f, 0.002734f, 0.29f, 0.226875f, 0.005625f, 0.377734f, 0.122266f, 0.29f, 0.226875f, -0.029375f, 0.497266f, 0.122266f, 0.29f, 0.198125f, -0.029375f, 0.497266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.29f, 0.198125f, -0.029375f, 0.377734f, 0.002734f, -0.29f, 0.226875f, -0.029375f, 0.377734f, 0.122266f, -0.29f, 0.226875f, 0.005625f, 0.497266f, 0.122266f, -0.29f, 0.198125f, 0.005625f, 0.497266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.29f, 0.198125f, -0.029375f, 0.377734f, 0.002734f, -0.29f, 0.198125f, 0.005625f, 0.377734f, 0.122266f, 0.29f, 0.198125f, 0.005625f, 0.497266f, 0.122266f, 0.29f, 0.198125f, -0.029375f, 0.497266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.29f, 0.226875f, 0.005625f, 0.377734f, 0.002734f, -0.29f, 0.226875f, -0.029375f, 0.377734f, 0.122266f, 0.29f, 0.226875f, -0.029375f, 0.497266f, 0.122266f, 0.29f, 0.226875f, 0.005625f, 0.497266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'skirt_back' — 3 cubes, 18 quads
    public static final float[] SKIRT_BACK = build_SKIRT_BACK();
    private static float[] build_SKIRT_BACK() {
        return new float[] {
            0.2925f, 0.0625f, -0.010625f, 0.127734f, 0.002734f, 0.2925f, 0.20625f, -0.010625f, 0.127734f, 0.122266f, -0.2925f, 0.20625f, -0.010625f, 0.247266f, 0.122266f, -0.2925f, 0.0625f, -0.010625f, 0.247266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.2925f, 0.0625f, 0.025625f, 0.127734f, 0.002734f, -0.2925f, 0.20625f, 0.025625f, 0.127734f, 0.122266f, 0.2925f, 0.20625f, 0.025625f, 0.247266f, 0.122266f, 0.2925f, 0.0625f, 0.025625f, 0.247266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.2925f, 0.0625f, 0.025625f, 0.127734f, 0.002734f, 0.2925f, 0.20625f, 0.025625f, 0.127734f, 0.122266f, 0.2925f, 0.20625f, -0.010625f, 0.247266f, 0.122266f, 0.2925f, 0.0625f, -0.010625f, 0.247266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.2925f, 0.0625f, -0.010625f, 0.127734f, 0.002734f, -0.2925f, 0.20625f, -0.010625f, 0.127734f, 0.122266f, -0.2925f, 0.20625f, 0.025625f, 0.247266f, 0.122266f, -0.2925f, 0.0625f, 0.025625f, 0.247266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.2925f, 0.0625f, -0.010625f, 0.127734f, 0.002734f, -0.2925f, 0.0625f, 0.025625f, 0.127734f, 0.122266f, 0.2925f, 0.0625f, 0.025625f, 0.247266f, 0.122266f, 0.2925f, 0.0625f, -0.010625f, 0.247266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.2925f, 0.20625f, 0.025625f, 0.127734f, 0.002734f, -0.2925f, 0.20625f, -0.010625f, 0.127734f, 0.122266f, 0.2925f, 0.20625f, -0.010625f, 0.247266f, 0.122266f, 0.2925f, 0.20625f, 0.025625f, 0.247266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.28f, 0.001179f, -0.011012f, 0.127734f, 0.002734f, 0.28f, 0.188842f, 0.06672f, 0.127734f, 0.122266f, -0.28f, 0.188842f, 0.06672f, 0.247266f, 0.122266f, -0.28f, 0.001179f, -0.011012f, 0.247266f, 0.002734f, -0.0f, 0.38268f, -0.92388f,
            -0.28f, -0.010302f, 0.016704f, 0.127734f, 0.002734f, -0.28f, 0.177361f, 0.094437f, 0.127734f, 0.122266f, 0.28f, 0.177361f, 0.094437f, 0.247266f, 0.122266f, 0.28f, -0.010302f, 0.016704f, 0.247266f, 0.002734f, -0.0f, -0.38268f, 0.92388f,
            0.28f, -0.010302f, 0.016704f, 0.127734f, 0.002734f, 0.28f, 0.177361f, 0.094437f, 0.127734f, 0.122266f, 0.28f, 0.188842f, 0.06672f, 0.247266f, 0.122266f, 0.28f, 0.001179f, -0.011012f, 0.247266f, 0.002734f, 1.0f, -0.0f, -0.0f,
            -0.28f, 0.001179f, -0.011012f, 0.127734f, 0.002734f, -0.28f, 0.188842f, 0.06672f, 0.127734f, 0.122266f, -0.28f, 0.177361f, 0.094437f, 0.247266f, 0.122266f, -0.28f, -0.010302f, 0.016704f, 0.247266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.28f, 0.001179f, -0.011012f, 0.127734f, 0.002734f, -0.28f, -0.010302f, 0.016704f, 0.127734f, 0.122266f, 0.28f, -0.010302f, 0.016704f, 0.247266f, 0.122266f, 0.28f, 0.001179f, -0.011012f, 0.247266f, 0.002734f, -0.0f, -0.92388f, -0.38268f,
            -0.28f, 0.177361f, 0.094437f, 0.127734f, 0.002734f, -0.28f, 0.188842f, 0.06672f, 0.127734f, 0.122266f, 0.28f, 0.188842f, 0.06672f, 0.247266f, 0.122266f, 0.28f, 0.177361f, 0.094437f, 0.247266f, 0.002734f, -0.0f, 0.92388f, 0.38268f,
            0.29f, 0.198125f, -0.005625f, 0.377734f, 0.002734f, 0.29f, 0.226875f, -0.005625f, 0.377734f, 0.122266f, -0.29f, 0.226875f, -0.005625f, 0.497266f, 0.122266f, -0.29f, 0.198125f, -0.005625f, 0.497266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.29f, 0.198125f, 0.029375f, 0.377734f, 0.002734f, -0.29f, 0.226875f, 0.029375f, 0.377734f, 0.122266f, 0.29f, 0.226875f, 0.029375f, 0.497266f, 0.122266f, 0.29f, 0.198125f, 0.029375f, 0.497266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.29f, 0.198125f, 0.029375f, 0.377734f, 0.002734f, 0.29f, 0.226875f, 0.029375f, 0.377734f, 0.122266f, 0.29f, 0.226875f, -0.005625f, 0.497266f, 0.122266f, 0.29f, 0.198125f, -0.005625f, 0.497266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.29f, 0.198125f, -0.005625f, 0.377734f, 0.002734f, -0.29f, 0.226875f, -0.005625f, 0.377734f, 0.122266f, -0.29f, 0.226875f, 0.029375f, 0.497266f, 0.122266f, -0.29f, 0.198125f, 0.029375f, 0.497266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.29f, 0.198125f, -0.005625f, 0.377734f, 0.002734f, -0.29f, 0.198125f, 0.029375f, 0.377734f, 0.122266f, 0.29f, 0.198125f, 0.029375f, 0.497266f, 0.122266f, 0.29f, 0.198125f, -0.005625f, 0.497266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.29f, 0.226875f, 0.029375f, 0.377734f, 0.002734f, -0.29f, 0.226875f, -0.005625f, 0.377734f, 0.122266f, 0.29f, 0.226875f, -0.005625f, 0.497266f, 0.122266f, 0.29f, 0.226875f, 0.029375f, 0.497266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'skirt_left' — 3 cubes, 18 quads
    public static final float[] SKIRT_LEFT = build_SKIRT_LEFT();
    private static float[] build_SKIRT_LEFT() {
        return new float[] {
            0.029375f, 0.063125f, -0.17f, 0.127734f, 0.002734f, 0.029375f, 0.205625f, -0.17f, 0.127734f, 0.122266f, -0.005625f, 0.205625f, -0.17f, 0.247266f, 0.122266f, -0.005625f, 0.063125f, -0.17f, 0.247266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.005625f, 0.063125f, 0.17f, 0.127734f, 0.002734f, -0.005625f, 0.205625f, 0.17f, 0.127734f, 0.122266f, 0.029375f, 0.205625f, 0.17f, 0.247266f, 0.122266f, 0.029375f, 0.063125f, 0.17f, 0.247266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.029375f, 0.063125f, 0.17f, 0.127734f, 0.002734f, 0.029375f, 0.205625f, 0.17f, 0.127734f, 0.122266f, 0.029375f, 0.205625f, -0.17f, 0.247266f, 0.122266f, 0.029375f, 0.063125f, -0.17f, 0.247266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.005625f, 0.063125f, -0.17f, 0.127734f, 0.002734f, -0.005625f, 0.205625f, -0.17f, 0.127734f, 0.122266f, -0.005625f, 0.205625f, 0.17f, 0.247266f, 0.122266f, -0.005625f, 0.063125f, 0.17f, 0.247266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.005625f, 0.063125f, -0.17f, 0.127734f, 0.002734f, -0.005625f, 0.063125f, 0.17f, 0.127734f, 0.122266f, 0.029375f, 0.063125f, 0.17f, 0.247266f, 0.122266f, 0.029375f, 0.063125f, -0.17f, 0.247266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.005625f, 0.205625f, 0.17f, 0.127734f, 0.002734f, -0.005625f, 0.205625f, -0.17f, 0.127734f, 0.122266f, 0.029375f, 0.205625f, -0.17f, 0.247266f, 0.122266f, 0.029375f, 0.205625f, 0.17f, 0.247266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.016127f, -0.010062f, -0.1625f, 0.127734f, 0.002734f, 0.093859f, 0.177601f, -0.1625f, 0.127734f, 0.122266f, 0.064988f, 0.189559f, -0.1625f, 0.247266f, 0.122266f, -0.012744f, 0.001896f, -0.1625f, 0.247266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.012744f, 0.001896f, 0.1625f, 0.127734f, 0.002734f, 0.064988f, 0.189559f, 0.1625f, 0.127734f, 0.122266f, 0.093859f, 0.177601f, 0.1625f, 0.247266f, 0.122266f, 0.016127f, -0.010062f, 0.1625f, 0.247266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.016127f, -0.010062f, 0.1625f, 0.127734f, 0.002734f, 0.093859f, 0.177601f, 0.1625f, 0.127734f, 0.122266f, 0.093859f, 0.177601f, -0.1625f, 0.247266f, 0.122266f, 0.016127f, -0.010062f, -0.1625f, 0.247266f, 0.002734f, 0.92388f, -0.38268f, 0.0f,
            -0.012744f, 0.001896f, -0.1625f, 0.127734f, 0.002734f, 0.064988f, 0.189559f, -0.1625f, 0.127734f, 0.122266f, 0.064988f, 0.189559f, 0.1625f, 0.247266f, 0.122266f, -0.012744f, 0.001896f, 0.1625f, 0.247266f, 0.002734f, -0.92388f, 0.38268f, 0.0f,
            -0.012744f, 0.001896f, -0.1625f, 0.127734f, 0.002734f, -0.012744f, 0.001896f, 0.1625f, 0.127734f, 0.122266f, 0.016127f, -0.010062f, 0.1625f, 0.247266f, 0.122266f, 0.016127f, -0.010062f, -0.1625f, 0.247266f, 0.002734f, -0.38268f, -0.92388f, -0.0f,
            0.064988f, 0.189559f, 0.1625f, 0.127734f, 0.002734f, 0.064988f, 0.189559f, -0.1625f, 0.127734f, 0.122266f, 0.093859f, 0.177601f, -0.1625f, 0.247266f, 0.122266f, 0.093859f, 0.177601f, 0.1625f, 0.247266f, 0.002734f, 0.38268f, 0.92388f, -0.0f,
            0.026875f, 0.19875f, -0.17375f, 0.377734f, 0.002734f, 0.026875f, 0.22625f, -0.17375f, 0.377734f, 0.122266f, -0.004375f, 0.22625f, -0.17375f, 0.497266f, 0.122266f, -0.004375f, 0.19875f, -0.17375f, 0.497266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.004375f, 0.19875f, 0.17375f, 0.377734f, 0.002734f, -0.004375f, 0.22625f, 0.17375f, 0.377734f, 0.122266f, 0.026875f, 0.22625f, 0.17375f, 0.497266f, 0.122266f, 0.026875f, 0.19875f, 0.17375f, 0.497266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.026875f, 0.19875f, 0.17375f, 0.377734f, 0.002734f, 0.026875f, 0.22625f, 0.17375f, 0.377734f, 0.122266f, 0.026875f, 0.22625f, -0.17375f, 0.497266f, 0.122266f, 0.026875f, 0.19875f, -0.17375f, 0.497266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.004375f, 0.19875f, -0.17375f, 0.377734f, 0.002734f, -0.004375f, 0.22625f, -0.17375f, 0.377734f, 0.122266f, -0.004375f, 0.22625f, 0.17375f, 0.497266f, 0.122266f, -0.004375f, 0.19875f, 0.17375f, 0.497266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.004375f, 0.19875f, -0.17375f, 0.377734f, 0.002734f, -0.004375f, 0.19875f, 0.17375f, 0.377734f, 0.122266f, 0.026875f, 0.19875f, 0.17375f, 0.497266f, 0.122266f, 0.026875f, 0.19875f, -0.17375f, 0.497266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.004375f, 0.22625f, 0.17375f, 0.377734f, 0.002734f, -0.004375f, 0.22625f, -0.17375f, 0.377734f, 0.122266f, 0.026875f, 0.22625f, -0.17375f, 0.497266f, 0.122266f, 0.026875f, 0.22625f, 0.17375f, 0.497266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'skirt_right' — 3 cubes, 18 quads
    public static final float[] SKIRT_RIGHT = build_SKIRT_RIGHT();
    private static float[] build_SKIRT_RIGHT() {
        return new float[] {
            0.005625f, 0.063125f, -0.17f, 0.127734f, 0.002734f, 0.005625f, 0.205625f, -0.17f, 0.127734f, 0.122266f, -0.029375f, 0.205625f, -0.17f, 0.247266f, 0.122266f, -0.029375f, 0.063125f, -0.17f, 0.247266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.029375f, 0.063125f, 0.17f, 0.127734f, 0.002734f, -0.029375f, 0.205625f, 0.17f, 0.127734f, 0.122266f, 0.005625f, 0.205625f, 0.17f, 0.247266f, 0.122266f, 0.005625f, 0.063125f, 0.17f, 0.247266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.005625f, 0.063125f, 0.17f, 0.127734f, 0.002734f, 0.005625f, 0.205625f, 0.17f, 0.127734f, 0.122266f, 0.005625f, 0.205625f, -0.17f, 0.247266f, 0.122266f, 0.005625f, 0.063125f, -0.17f, 0.247266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.029375f, 0.063125f, -0.17f, 0.127734f, 0.002734f, -0.029375f, 0.205625f, -0.17f, 0.127734f, 0.122266f, -0.029375f, 0.205625f, 0.17f, 0.247266f, 0.122266f, -0.029375f, 0.063125f, 0.17f, 0.247266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.029375f, 0.063125f, -0.17f, 0.127734f, 0.002734f, -0.029375f, 0.063125f, 0.17f, 0.127734f, 0.122266f, 0.005625f, 0.063125f, 0.17f, 0.247266f, 0.122266f, 0.005625f, 0.063125f, -0.17f, 0.247266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.029375f, 0.205625f, 0.17f, 0.127734f, 0.002734f, -0.029375f, 0.205625f, -0.17f, 0.127734f, 0.122266f, 0.005625f, 0.205625f, -0.17f, 0.247266f, 0.122266f, 0.005625f, 0.205625f, 0.17f, 0.247266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.012744f, 0.001896f, -0.1625f, 0.127734f, 0.002734f, -0.064988f, 0.189559f, -0.1625f, 0.127734f, 0.122266f, -0.093859f, 0.177601f, -0.1625f, 0.247266f, 0.122266f, -0.016127f, -0.010062f, -0.1625f, 0.247266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.016127f, -0.010062f, 0.1625f, 0.127734f, 0.002734f, -0.093859f, 0.177601f, 0.1625f, 0.127734f, 0.122266f, -0.064988f, 0.189559f, 0.1625f, 0.247266f, 0.122266f, 0.012744f, 0.001896f, 0.1625f, 0.247266f, 0.002734f, -0.0f, -0.0f, 1.0f,
            0.012744f, 0.001896f, 0.1625f, 0.127734f, 0.002734f, -0.064988f, 0.189559f, 0.1625f, 0.127734f, 0.122266f, -0.064988f, 0.189559f, -0.1625f, 0.247266f, 0.122266f, 0.012744f, 0.001896f, -0.1625f, 0.247266f, 0.002734f, 0.92388f, 0.38268f, -0.0f,
            -0.016127f, -0.010062f, -0.1625f, 0.127734f, 0.002734f, -0.093859f, 0.177601f, -0.1625f, 0.127734f, 0.122266f, -0.093859f, 0.177601f, 0.1625f, 0.247266f, 0.122266f, -0.016127f, -0.010062f, 0.1625f, 0.247266f, 0.002734f, -0.92388f, -0.38268f, -0.0f,
            -0.016127f, -0.010062f, -0.1625f, 0.127734f, 0.002734f, -0.016127f, -0.010062f, 0.1625f, 0.127734f, 0.122266f, 0.012744f, 0.001896f, 0.1625f, 0.247266f, 0.122266f, 0.012744f, 0.001896f, -0.1625f, 0.247266f, 0.002734f, 0.38268f, -0.92388f, -0.0f,
            -0.093859f, 0.177601f, 0.1625f, 0.127734f, 0.002734f, -0.093859f, 0.177601f, -0.1625f, 0.127734f, 0.122266f, -0.064988f, 0.189559f, -0.1625f, 0.247266f, 0.122266f, -0.064988f, 0.189559f, 0.1625f, 0.247266f, 0.002734f, -0.38268f, 0.92388f, -0.0f,
            0.004375f, 0.19875f, -0.17375f, 0.377734f, 0.002734f, 0.004375f, 0.22625f, -0.17375f, 0.377734f, 0.122266f, -0.026875f, 0.22625f, -0.17375f, 0.497266f, 0.122266f, -0.026875f, 0.19875f, -0.17375f, 0.497266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.026875f, 0.19875f, 0.17375f, 0.377734f, 0.002734f, -0.026875f, 0.22625f, 0.17375f, 0.377734f, 0.122266f, 0.004375f, 0.22625f, 0.17375f, 0.497266f, 0.122266f, 0.004375f, 0.19875f, 0.17375f, 0.497266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.004375f, 0.19875f, 0.17375f, 0.377734f, 0.002734f, 0.004375f, 0.22625f, 0.17375f, 0.377734f, 0.122266f, 0.004375f, 0.22625f, -0.17375f, 0.497266f, 0.122266f, 0.004375f, 0.19875f, -0.17375f, 0.497266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.026875f, 0.19875f, -0.17375f, 0.377734f, 0.002734f, -0.026875f, 0.22625f, -0.17375f, 0.377734f, 0.122266f, -0.026875f, 0.22625f, 0.17375f, 0.497266f, 0.122266f, -0.026875f, 0.19875f, 0.17375f, 0.497266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.026875f, 0.19875f, -0.17375f, 0.377734f, 0.002734f, -0.026875f, 0.19875f, 0.17375f, 0.377734f, 0.122266f, 0.004375f, 0.19875f, 0.17375f, 0.497266f, 0.122266f, 0.004375f, 0.19875f, -0.17375f, 0.497266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.026875f, 0.22625f, 0.17375f, 0.377734f, 0.002734f, -0.026875f, 0.22625f, -0.17375f, 0.377734f, 0.122266f, 0.004375f, 0.22625f, -0.17375f, 0.497266f, 0.122266f, 0.004375f, 0.22625f, 0.17375f, 0.497266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'left_arm' — 4 cubes, 24 quads
    public static final float[] LEFT_ARM = build_LEFT_ARM();
    private static float[] build_LEFT_ARM() {
        return new float[] {
            0.15f, -0.145f, -0.14875f, 0.627734f, 0.002734f, 0.15f, 0.040625f, -0.14875f, 0.627734f, 0.122266f, -0.08375f, 0.040625f, -0.14875f, 0.747266f, 0.122266f, -0.08375f, -0.145f, -0.14875f, 0.747266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.08375f, -0.145f, 0.14875f, 0.627734f, 0.002734f, -0.08375f, 0.040625f, 0.14875f, 0.627734f, 0.122266f, 0.15f, 0.040625f, 0.14875f, 0.747266f, 0.122266f, 0.15f, -0.145f, 0.14875f, 0.747266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.15f, -0.145f, 0.14875f, 0.627734f, 0.002734f, 0.15f, 0.040625f, 0.14875f, 0.627734f, 0.122266f, 0.15f, 0.040625f, -0.14875f, 0.747266f, 0.122266f, 0.15f, -0.145f, -0.14875f, 0.747266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.08375f, -0.145f, -0.14875f, 0.627734f, 0.002734f, -0.08375f, 0.040625f, -0.14875f, 0.627734f, 0.122266f, -0.08375f, 0.040625f, 0.14875f, 0.747266f, 0.122266f, -0.08375f, -0.145f, 0.14875f, 0.747266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.08375f, -0.145f, -0.14875f, 0.002734f, 0.002734f, -0.08375f, -0.145f, 0.14875f, 0.002734f, 0.122266f, 0.15f, -0.145f, 0.14875f, 0.122266f, 0.122266f, 0.15f, -0.145f, -0.14875f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.08375f, 0.040625f, 0.14875f, 0.252734f, 0.002734f, -0.08375f, 0.040625f, -0.14875f, 0.252734f, 0.122266f, 0.15f, 0.040625f, -0.14875f, 0.372266f, 0.122266f, 0.15f, 0.040625f, 0.14875f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.1625f, -0.13f, -0.1525f, 0.627734f, 0.002734f, 0.1625f, 0.009375f, -0.1525f, 0.627734f, 0.122266f, 0.12375f, 0.009375f, -0.1525f, 0.747266f, 0.122266f, 0.12375f, -0.13f, -0.1525f, 0.747266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            0.12375f, -0.13f, 0.1525f, 0.627734f, 0.002734f, 0.12375f, 0.009375f, 0.1525f, 0.627734f, 0.122266f, 0.1625f, 0.009375f, 0.1525f, 0.747266f, 0.122266f, 0.1625f, -0.13f, 0.1525f, 0.747266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.1625f, -0.13f, 0.1525f, 0.627734f, 0.002734f, 0.1625f, 0.009375f, 0.1525f, 0.627734f, 0.122266f, 0.1625f, 0.009375f, -0.1525f, 0.747266f, 0.122266f, 0.1625f, -0.13f, -0.1525f, 0.747266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            0.12375f, -0.13f, -0.1525f, 0.627734f, 0.002734f, 0.12375f, 0.009375f, -0.1525f, 0.627734f, 0.122266f, 0.12375f, 0.009375f, 0.1525f, 0.747266f, 0.122266f, 0.12375f, -0.13f, 0.1525f, 0.747266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            0.12375f, -0.13f, -0.1525f, 0.002734f, 0.002734f, 0.12375f, -0.13f, 0.1525f, 0.002734f, 0.122266f, 0.1625f, -0.13f, 0.1525f, 0.122266f, 0.122266f, 0.1625f, -0.13f, -0.1525f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            0.12375f, 0.009375f, 0.1525f, 0.252734f, 0.002734f, 0.12375f, 0.009375f, -0.1525f, 0.252734f, 0.122266f, 0.1625f, 0.009375f, -0.1525f, 0.372266f, 0.122266f, 0.1625f, 0.009375f, 0.1525f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.15125f, 0.396875f, -0.15f, 0.752734f, 0.002734f, 0.15125f, 0.521875f, -0.15f, 0.752734f, 0.122266f, -0.08375f, 0.521875f, -0.15f, 0.872266f, 0.122266f, -0.08375f, 0.396875f, -0.15f, 0.872266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.08375f, 0.396875f, 0.15f, 0.752734f, 0.002734f, -0.08375f, 0.521875f, 0.15f, 0.752734f, 0.122266f, 0.15125f, 0.521875f, 0.15f, 0.872266f, 0.122266f, 0.15125f, 0.396875f, 0.15f, 0.872266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.15125f, 0.396875f, 0.15f, 0.752734f, 0.002734f, 0.15125f, 0.521875f, 0.15f, 0.752734f, 0.122266f, 0.15125f, 0.521875f, -0.15f, 0.872266f, 0.122266f, 0.15125f, 0.396875f, -0.15f, 0.872266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.08375f, 0.396875f, -0.15f, 0.752734f, 0.002734f, -0.08375f, 0.521875f, -0.15f, 0.752734f, 0.122266f, -0.08375f, 0.521875f, 0.15f, 0.872266f, 0.122266f, -0.08375f, 0.396875f, 0.15f, 0.872266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.08375f, 0.396875f, -0.15f, 0.252734f, 0.002734f, -0.08375f, 0.396875f, 0.15f, 0.252734f, 0.122266f, 0.15125f, 0.396875f, 0.15f, 0.372266f, 0.122266f, 0.15125f, 0.396875f, -0.15f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.08375f, 0.521875f, 0.15f, 0.002734f, 0.002734f, -0.08375f, 0.521875f, -0.15f, 0.002734f, 0.122266f, 0.15125f, 0.521875f, -0.15f, 0.122266f, 0.122266f, 0.15125f, 0.521875f, 0.15f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.16125f, 0.459375f, -0.1575f, 0.002734f, 0.002734f, 0.16125f, 0.528125f, -0.1575f, 0.002734f, 0.122266f, -0.08375f, 0.528125f, -0.1575f, 0.122266f, 0.122266f, -0.08375f, 0.459375f, -0.1575f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.08375f, 0.459375f, 0.1575f, 0.002734f, 0.002734f, -0.08375f, 0.528125f, 0.1575f, 0.002734f, 0.122266f, 0.16125f, 0.528125f, 0.1575f, 0.122266f, 0.122266f, 0.16125f, 0.459375f, 0.1575f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.16125f, 0.459375f, 0.1575f, 0.002734f, 0.002734f, 0.16125f, 0.528125f, 0.1575f, 0.002734f, 0.122266f, 0.16125f, 0.528125f, -0.1575f, 0.122266f, 0.122266f, 0.16125f, 0.459375f, -0.1575f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.08375f, 0.459375f, -0.1575f, 0.002734f, 0.002734f, -0.08375f, 0.528125f, -0.1575f, 0.002734f, 0.122266f, -0.08375f, 0.528125f, 0.1575f, 0.122266f, 0.122266f, -0.08375f, 0.459375f, 0.1575f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.08375f, 0.459375f, -0.1575f, 0.002734f, 0.002734f, -0.08375f, 0.459375f, 0.1575f, 0.002734f, 0.122266f, 0.16125f, 0.459375f, 0.1575f, 0.122266f, 0.122266f, 0.16125f, 0.459375f, -0.1575f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.08375f, 0.528125f, 0.1575f, 0.002734f, 0.002734f, -0.08375f, 0.528125f, -0.1575f, 0.002734f, 0.122266f, 0.16125f, 0.528125f, -0.1575f, 0.122266f, 0.122266f, 0.16125f, 0.528125f, 0.1575f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'right_arm' — 4 cubes, 24 quads
    public static final float[] RIGHT_ARM = build_RIGHT_ARM();
    private static float[] build_RIGHT_ARM() {
        return new float[] {
            0.08375f, -0.145f, -0.14875f, 0.627734f, 0.002734f, 0.08375f, 0.040625f, -0.14875f, 0.627734f, 0.122266f, -0.15f, 0.040625f, -0.14875f, 0.747266f, 0.122266f, -0.15f, -0.145f, -0.14875f, 0.747266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.15f, -0.145f, 0.14875f, 0.627734f, 0.002734f, -0.15f, 0.040625f, 0.14875f, 0.627734f, 0.122266f, 0.08375f, 0.040625f, 0.14875f, 0.747266f, 0.122266f, 0.08375f, -0.145f, 0.14875f, 0.747266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.08375f, -0.145f, 0.14875f, 0.627734f, 0.002734f, 0.08375f, 0.040625f, 0.14875f, 0.627734f, 0.122266f, 0.08375f, 0.040625f, -0.14875f, 0.747266f, 0.122266f, 0.08375f, -0.145f, -0.14875f, 0.747266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.15f, -0.145f, -0.14875f, 0.627734f, 0.002734f, -0.15f, 0.040625f, -0.14875f, 0.627734f, 0.122266f, -0.15f, 0.040625f, 0.14875f, 0.747266f, 0.122266f, -0.15f, -0.145f, 0.14875f, 0.747266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.15f, -0.145f, -0.14875f, 0.002734f, 0.002734f, -0.15f, -0.145f, 0.14875f, 0.002734f, 0.122266f, 0.08375f, -0.145f, 0.14875f, 0.122266f, 0.122266f, 0.08375f, -0.145f, -0.14875f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.15f, 0.040625f, 0.14875f, 0.252734f, 0.002734f, -0.15f, 0.040625f, -0.14875f, 0.252734f, 0.122266f, 0.08375f, 0.040625f, -0.14875f, 0.372266f, 0.122266f, 0.08375f, 0.040625f, 0.14875f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.12375f, -0.13f, -0.1525f, 0.627734f, 0.002734f, -0.12375f, 0.009375f, -0.1525f, 0.627734f, 0.122266f, -0.1625f, 0.009375f, -0.1525f, 0.747266f, 0.122266f, -0.1625f, -0.13f, -0.1525f, 0.747266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.1625f, -0.13f, 0.1525f, 0.627734f, 0.002734f, -0.1625f, 0.009375f, 0.1525f, 0.627734f, 0.122266f, -0.12375f, 0.009375f, 0.1525f, 0.747266f, 0.122266f, -0.12375f, -0.13f, 0.1525f, 0.747266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.12375f, -0.13f, 0.1525f, 0.627734f, 0.002734f, -0.12375f, 0.009375f, 0.1525f, 0.627734f, 0.122266f, -0.12375f, 0.009375f, -0.1525f, 0.747266f, 0.122266f, -0.12375f, -0.13f, -0.1525f, 0.747266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.1625f, -0.13f, -0.1525f, 0.627734f, 0.002734f, -0.1625f, 0.009375f, -0.1525f, 0.627734f, 0.122266f, -0.1625f, 0.009375f, 0.1525f, 0.747266f, 0.122266f, -0.1625f, -0.13f, 0.1525f, 0.747266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.1625f, -0.13f, -0.1525f, 0.002734f, 0.002734f, -0.1625f, -0.13f, 0.1525f, 0.002734f, 0.122266f, -0.12375f, -0.13f, 0.1525f, 0.122266f, 0.122266f, -0.12375f, -0.13f, -0.1525f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1625f, 0.009375f, 0.1525f, 0.252734f, 0.002734f, -0.1625f, 0.009375f, -0.1525f, 0.252734f, 0.122266f, -0.12375f, 0.009375f, -0.1525f, 0.372266f, 0.122266f, -0.12375f, 0.009375f, 0.1525f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.08375f, 0.396875f, -0.15f, 0.752734f, 0.002734f, 0.08375f, 0.521875f, -0.15f, 0.752734f, 0.122266f, -0.15125f, 0.521875f, -0.15f, 0.872266f, 0.122266f, -0.15125f, 0.396875f, -0.15f, 0.872266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.15125f, 0.396875f, 0.15f, 0.752734f, 0.002734f, -0.15125f, 0.521875f, 0.15f, 0.752734f, 0.122266f, 0.08375f, 0.521875f, 0.15f, 0.872266f, 0.122266f, 0.08375f, 0.396875f, 0.15f, 0.872266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.08375f, 0.396875f, 0.15f, 0.752734f, 0.002734f, 0.08375f, 0.521875f, 0.15f, 0.752734f, 0.122266f, 0.08375f, 0.521875f, -0.15f, 0.872266f, 0.122266f, 0.08375f, 0.396875f, -0.15f, 0.872266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.15125f, 0.396875f, -0.15f, 0.752734f, 0.002734f, -0.15125f, 0.521875f, -0.15f, 0.752734f, 0.122266f, -0.15125f, 0.521875f, 0.15f, 0.872266f, 0.122266f, -0.15125f, 0.396875f, 0.15f, 0.872266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.15125f, 0.396875f, -0.15f, 0.252734f, 0.002734f, -0.15125f, 0.396875f, 0.15f, 0.252734f, 0.122266f, 0.08375f, 0.396875f, 0.15f, 0.372266f, 0.122266f, 0.08375f, 0.396875f, -0.15f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.15125f, 0.521875f, 0.15f, 0.002734f, 0.002734f, -0.15125f, 0.521875f, -0.15f, 0.002734f, 0.122266f, 0.08375f, 0.521875f, -0.15f, 0.122266f, 0.122266f, 0.08375f, 0.521875f, 0.15f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.08375f, 0.459375f, -0.1575f, 0.002734f, 0.002734f, 0.08375f, 0.528125f, -0.1575f, 0.002734f, 0.122266f, -0.16125f, 0.528125f, -0.1575f, 0.122266f, 0.122266f, -0.16125f, 0.459375f, -0.1575f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.16125f, 0.459375f, 0.1575f, 0.002734f, 0.002734f, -0.16125f, 0.528125f, 0.1575f, 0.002734f, 0.122266f, 0.08375f, 0.528125f, 0.1575f, 0.122266f, 0.122266f, 0.08375f, 0.459375f, 0.1575f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.08375f, 0.459375f, 0.1575f, 0.002734f, 0.002734f, 0.08375f, 0.528125f, 0.1575f, 0.002734f, 0.122266f, 0.08375f, 0.528125f, -0.1575f, 0.122266f, 0.122266f, 0.08375f, 0.459375f, -0.1575f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.16125f, 0.459375f, -0.1575f, 0.002734f, 0.002734f, -0.16125f, 0.528125f, -0.1575f, 0.002734f, 0.122266f, -0.16125f, 0.528125f, 0.1575f, 0.122266f, 0.122266f, -0.16125f, 0.459375f, 0.1575f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.16125f, 0.459375f, -0.1575f, 0.002734f, 0.002734f, -0.16125f, 0.459375f, 0.1575f, 0.002734f, 0.122266f, 0.08375f, 0.459375f, 0.1575f, 0.122266f, 0.122266f, 0.08375f, 0.459375f, -0.1575f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.16125f, 0.528125f, 0.1575f, 0.002734f, 0.002734f, -0.16125f, 0.528125f, -0.1575f, 0.002734f, 0.122266f, 0.08375f, 0.528125f, -0.1575f, 0.122266f, 0.122266f, 0.08375f, 0.528125f, 0.1575f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'left_leg' — 7 cubes, 42 quads
    public static final float[] LEFT_LEG = build_LEFT_LEG();
    private static float[] build_LEFT_LEG() {
        return new float[] {
            0.155f, 0.253125f, -0.14875f, 0.502734f, 0.002734f, 0.155f, 0.5625f, -0.14875f, 0.502734f, 0.122266f, -0.1175f, 0.5625f, -0.14875f, 0.622266f, 0.122266f, -0.1175f, 0.253125f, -0.14875f, 0.622266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.1175f, 0.253125f, 0.1525f, 0.502734f, 0.002734f, -0.1175f, 0.5625f, 0.1525f, 0.502734f, 0.122266f, 0.155f, 0.5625f, 0.1525f, 0.622266f, 0.122266f, 0.155f, 0.253125f, 0.1525f, 0.622266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.155f, 0.253125f, 0.1525f, 0.502734f, 0.002734f, 0.155f, 0.5625f, 0.1525f, 0.502734f, 0.122266f, 0.155f, 0.5625f, -0.14875f, 0.622266f, 0.122266f, 0.155f, 0.253125f, -0.14875f, 0.622266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.1175f, 0.253125f, -0.14875f, 0.502734f, 0.002734f, -0.1175f, 0.5625f, -0.14875f, 0.502734f, 0.122266f, -0.1175f, 0.5625f, 0.1525f, 0.622266f, 0.122266f, -0.1175f, 0.253125f, 0.1525f, 0.622266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.1175f, 0.253125f, -0.14875f, 0.502734f, 0.002734f, -0.1175f, 0.253125f, 0.1525f, 0.502734f, 0.122266f, 0.155f, 0.253125f, 0.1525f, 0.622266f, 0.122266f, 0.155f, 0.253125f, -0.14875f, 0.622266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1175f, 0.5625f, 0.1525f, 0.502734f, 0.002734f, -0.1175f, 0.5625f, -0.14875f, 0.502734f, 0.122266f, 0.155f, 0.5625f, -0.14875f, 0.622266f, 0.122266f, 0.155f, 0.5625f, 0.1525f, 0.622266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.1575f, 0.245f, -0.15125f, 0.252734f, 0.002734f, 0.1575f, 0.278125f, -0.15125f, 0.252734f, 0.122266f, -0.1175f, 0.278125f, -0.15125f, 0.372266f, 0.122266f, -0.1175f, 0.245f, -0.15125f, 0.372266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.1175f, 0.245f, 0.155f, 0.252734f, 0.002734f, -0.1175f, 0.278125f, 0.155f, 0.252734f, 0.122266f, 0.1575f, 0.278125f, 0.155f, 0.372266f, 0.122266f, 0.1575f, 0.245f, 0.155f, 0.372266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.1575f, 0.245f, 0.155f, 0.252734f, 0.002734f, 0.1575f, 0.278125f, 0.155f, 0.252734f, 0.122266f, 0.1575f, 0.278125f, -0.15125f, 0.372266f, 0.122266f, 0.1575f, 0.245f, -0.15125f, 0.372266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.1175f, 0.245f, -0.15125f, 0.252734f, 0.002734f, -0.1175f, 0.278125f, -0.15125f, 0.252734f, 0.122266f, -0.1175f, 0.278125f, 0.155f, 0.372266f, 0.122266f, -0.1175f, 0.245f, 0.155f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.1175f, 0.245f, -0.15125f, 0.252734f, 0.002734f, -0.1175f, 0.245f, 0.155f, 0.252734f, 0.122266f, 0.1575f, 0.245f, 0.155f, 0.372266f, 0.122266f, 0.1575f, 0.245f, -0.15125f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1175f, 0.278125f, 0.155f, 0.252734f, 0.002734f, -0.1175f, 0.278125f, -0.15125f, 0.252734f, 0.122266f, 0.1575f, 0.278125f, -0.15125f, 0.372266f, 0.122266f, 0.1575f, 0.278125f, 0.155f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.15875f, 0.546875f, -0.16375f, 0.502734f, 0.127734f, 0.15875f, 0.76875f, -0.16375f, 0.502734f, 0.247266f, -0.1175f, 0.76875f, -0.16375f, 0.622266f, 0.247266f, -0.1175f, 0.546875f, -0.16375f, 0.622266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.1175f, 0.546875f, 0.1625f, 0.377734f, 0.127734f, -0.1175f, 0.76875f, 0.1625f, 0.377734f, 0.247266f, 0.15875f, 0.76875f, 0.1625f, 0.497266f, 0.247266f, 0.15875f, 0.546875f, 0.1625f, 0.497266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.15875f, 0.546875f, 0.1625f, 0.627734f, 0.127734f, 0.15875f, 0.76875f, 0.1625f, 0.627734f, 0.247266f, 0.15875f, 0.76875f, -0.16375f, 0.747266f, 0.247266f, 0.15875f, 0.546875f, -0.16375f, 0.747266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.1175f, 0.546875f, -0.16375f, 0.627734f, 0.127734f, -0.1175f, 0.76875f, -0.16375f, 0.627734f, 0.247266f, -0.1175f, 0.76875f, 0.1625f, 0.747266f, 0.247266f, -0.1175f, 0.546875f, 0.1625f, 0.747266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.1175f, 0.546875f, -0.16375f, 0.502734f, 0.002734f, -0.1175f, 0.546875f, 0.1625f, 0.502734f, 0.122266f, 0.15875f, 0.546875f, 0.1625f, 0.622266f, 0.122266f, 0.15875f, 0.546875f, -0.16375f, 0.622266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1175f, 0.76875f, 0.1625f, 0.002734f, 0.002734f, -0.1175f, 0.76875f, -0.16375f, 0.002734f, 0.122266f, 0.15875f, 0.76875f, -0.16375f, 0.122266f, 0.122266f, 0.15875f, 0.76875f, 0.1625f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.1475f, 0.659375f, -0.1775f, 0.377734f, 0.127734f, 0.1475f, 0.76875f, -0.1775f, 0.377734f, 0.247266f, -0.10625f, 0.76875f, -0.1775f, 0.497266f, 0.247266f, -0.10625f, 0.659375f, -0.1775f, 0.497266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.10625f, 0.659375f, -0.16f, 0.377734f, 0.127734f, -0.10625f, 0.76875f, -0.16f, 0.377734f, 0.247266f, 0.1475f, 0.76875f, -0.16f, 0.497266f, 0.247266f, 0.1475f, 0.659375f, -0.16f, 0.497266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.1475f, 0.659375f, -0.16f, 0.377734f, 0.127734f, 0.1475f, 0.76875f, -0.16f, 0.377734f, 0.247266f, 0.1475f, 0.76875f, -0.1775f, 0.497266f, 0.247266f, 0.1475f, 0.659375f, -0.1775f, 0.497266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.10625f, 0.659375f, -0.1775f, 0.377734f, 0.127734f, -0.10625f, 0.76875f, -0.1775f, 0.377734f, 0.247266f, -0.10625f, 0.76875f, -0.16f, 0.497266f, 0.247266f, -0.10625f, 0.659375f, -0.16f, 0.497266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.10625f, 0.659375f, -0.1775f, 0.377734f, 0.127734f, -0.10625f, 0.659375f, -0.16f, 0.377734f, 0.247266f, 0.1475f, 0.659375f, -0.16f, 0.497266f, 0.247266f, 0.1475f, 0.659375f, -0.1775f, 0.497266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.10625f, 0.76875f, -0.16f, 0.377734f, 0.127734f, -0.10625f, 0.76875f, -0.1775f, 0.377734f, 0.247266f, 0.1475f, 0.76875f, -0.1775f, 0.497266f, 0.247266f, 0.1475f, 0.76875f, -0.16f, 0.497266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            0.16f, 0.55375f, -0.17f, 0.002734f, 0.002734f, 0.16f, 0.5925f, -0.17f, 0.002734f, 0.122266f, -0.1175f, 0.5925f, -0.17f, 0.122266f, 0.122266f, -0.1175f, 0.55375f, -0.17f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.1175f, 0.55375f, -0.145f, 0.002734f, 0.002734f, -0.1175f, 0.5925f, -0.145f, 0.002734f, 0.122266f, 0.16f, 0.5925f, -0.145f, 0.122266f, 0.122266f, 0.16f, 0.55375f, -0.145f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.16f, 0.55375f, -0.145f, 0.002734f, 0.002734f, 0.16f, 0.5925f, -0.145f, 0.002734f, 0.122266f, 0.16f, 0.5925f, -0.17f, 0.122266f, 0.122266f, 0.16f, 0.55375f, -0.17f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.1175f, 0.55375f, -0.17f, 0.002734f, 0.002734f, -0.1175f, 0.5925f, -0.17f, 0.002734f, 0.122266f, -0.1175f, 0.5925f, -0.145f, 0.122266f, 0.122266f, -0.1175f, 0.55375f, -0.145f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.1175f, 0.55375f, -0.17f, 0.002734f, 0.002734f, -0.1175f, 0.55375f, -0.145f, 0.002734f, 0.122266f, 0.16f, 0.55375f, -0.145f, 0.122266f, 0.122266f, 0.16f, 0.55375f, -0.17f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1175f, 0.5925f, -0.145f, 0.002734f, 0.002734f, -0.1175f, 0.5925f, -0.17f, 0.002734f, 0.122266f, 0.16f, 0.5925f, -0.17f, 0.122266f, 0.122266f, 0.16f, 0.5925f, -0.145f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.115f, 0.2475f, -0.146875f, 0.502734f, 0.002734f, -0.115f, 0.559375f, -0.146875f, 0.502734f, 0.122266f, -0.146875f, 0.559375f, -0.146875f, 0.622266f, 0.122266f, -0.146875f, 0.2475f, -0.146875f, 0.622266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.146875f, 0.2475f, 0.150625f, 0.502734f, 0.002734f, -0.146875f, 0.559375f, 0.150625f, 0.502734f, 0.122266f, -0.115f, 0.559375f, 0.150625f, 0.622266f, 0.122266f, -0.115f, 0.2475f, 0.150625f, 0.622266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            -0.115f, 0.2475f, 0.150625f, 0.502734f, 0.002734f, -0.115f, 0.559375f, 0.150625f, 0.502734f, 0.122266f, -0.115f, 0.559375f, -0.146875f, 0.622266f, 0.122266f, -0.115f, 0.2475f, -0.146875f, 0.622266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.146875f, 0.2475f, -0.146875f, 0.502734f, 0.002734f, -0.146875f, 0.559375f, -0.146875f, 0.502734f, 0.122266f, -0.146875f, 0.559375f, 0.150625f, 0.622266f, 0.122266f, -0.146875f, 0.2475f, 0.150625f, 0.622266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.146875f, 0.2475f, -0.146875f, 0.252734f, 0.002734f, -0.146875f, 0.2475f, 0.150625f, 0.252734f, 0.122266f, -0.115f, 0.2475f, 0.150625f, 0.372266f, 0.122266f, -0.115f, 0.2475f, -0.146875f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.146875f, 0.559375f, 0.150625f, 0.502734f, 0.002734f, -0.146875f, 0.559375f, -0.146875f, 0.502734f, 0.122266f, -0.115f, 0.559375f, -0.146875f, 0.622266f, 0.122266f, -0.115f, 0.559375f, 0.150625f, 0.622266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            -0.115f, 0.55f, -0.160625f, 0.377734f, 0.127734f, -0.115f, 0.768125f, -0.160625f, 0.377734f, 0.247266f, -0.1475f, 0.768125f, -0.160625f, 0.497266f, 0.247266f, -0.1475f, 0.55f, -0.160625f, 0.497266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.1475f, 0.55f, 0.159375f, 0.377734f, 0.127734f, -0.1475f, 0.768125f, 0.159375f, 0.377734f, 0.247266f, -0.115f, 0.768125f, 0.159375f, 0.497266f, 0.247266f, -0.115f, 0.55f, 0.159375f, 0.497266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            -0.115f, 0.55f, 0.159375f, 0.627734f, 0.127734f, -0.115f, 0.768125f, 0.159375f, 0.627734f, 0.247266f, -0.115f, 0.768125f, -0.160625f, 0.747266f, 0.247266f, -0.115f, 0.55f, -0.160625f, 0.747266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.1475f, 0.55f, -0.160625f, 0.627734f, 0.127734f, -0.1475f, 0.768125f, -0.160625f, 0.627734f, 0.247266f, -0.1475f, 0.768125f, 0.159375f, 0.747266f, 0.247266f, -0.1475f, 0.55f, 0.159375f, 0.747266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.1475f, 0.55f, -0.160625f, 0.502734f, 0.002734f, -0.1475f, 0.55f, 0.159375f, 0.502734f, 0.122266f, -0.115f, 0.55f, 0.159375f, 0.622266f, 0.122266f, -0.115f, 0.55f, -0.160625f, 0.622266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1475f, 0.768125f, 0.159375f, 0.002734f, 0.002734f, -0.1475f, 0.768125f, -0.160625f, 0.002734f, 0.122266f, -0.115f, 0.768125f, -0.160625f, 0.122266f, 0.122266f, -0.115f, 0.768125f, 0.159375f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

    // Bone 'right_leg' — 7 cubes, 42 quads
    public static final float[] RIGHT_LEG = build_RIGHT_LEG();
    private static float[] build_RIGHT_LEG() {
        return new float[] {
            0.1175f, 0.253125f, -0.14875f, 0.502734f, 0.002734f, 0.1175f, 0.5625f, -0.14875f, 0.502734f, 0.122266f, -0.155f, 0.5625f, -0.14875f, 0.622266f, 0.122266f, -0.155f, 0.253125f, -0.14875f, 0.622266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.155f, 0.253125f, 0.1525f, 0.502734f, 0.002734f, -0.155f, 0.5625f, 0.1525f, 0.502734f, 0.122266f, 0.1175f, 0.5625f, 0.1525f, 0.622266f, 0.122266f, 0.1175f, 0.253125f, 0.1525f, 0.622266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.1175f, 0.253125f, 0.1525f, 0.502734f, 0.002734f, 0.1175f, 0.5625f, 0.1525f, 0.502734f, 0.122266f, 0.1175f, 0.5625f, -0.14875f, 0.622266f, 0.122266f, 0.1175f, 0.253125f, -0.14875f, 0.622266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.155f, 0.253125f, -0.14875f, 0.502734f, 0.002734f, -0.155f, 0.5625f, -0.14875f, 0.502734f, 0.122266f, -0.155f, 0.5625f, 0.1525f, 0.622266f, 0.122266f, -0.155f, 0.253125f, 0.1525f, 0.622266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.155f, 0.253125f, -0.14875f, 0.502734f, 0.002734f, -0.155f, 0.253125f, 0.1525f, 0.502734f, 0.122266f, 0.1175f, 0.253125f, 0.1525f, 0.622266f, 0.122266f, 0.1175f, 0.253125f, -0.14875f, 0.622266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.155f, 0.5625f, 0.1525f, 0.502734f, 0.002734f, -0.155f, 0.5625f, -0.14875f, 0.502734f, 0.122266f, 0.1175f, 0.5625f, -0.14875f, 0.622266f, 0.122266f, 0.1175f, 0.5625f, 0.1525f, 0.622266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.1175f, 0.245f, -0.15125f, 0.252734f, 0.002734f, 0.1175f, 0.278125f, -0.15125f, 0.252734f, 0.122266f, -0.1575f, 0.278125f, -0.15125f, 0.372266f, 0.122266f, -0.1575f, 0.245f, -0.15125f, 0.372266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.1575f, 0.245f, 0.155f, 0.252734f, 0.002734f, -0.1575f, 0.278125f, 0.155f, 0.252734f, 0.122266f, 0.1175f, 0.278125f, 0.155f, 0.372266f, 0.122266f, 0.1175f, 0.245f, 0.155f, 0.372266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.1175f, 0.245f, 0.155f, 0.252734f, 0.002734f, 0.1175f, 0.278125f, 0.155f, 0.252734f, 0.122266f, 0.1175f, 0.278125f, -0.15125f, 0.372266f, 0.122266f, 0.1175f, 0.245f, -0.15125f, 0.372266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.1575f, 0.245f, -0.15125f, 0.252734f, 0.002734f, -0.1575f, 0.278125f, -0.15125f, 0.252734f, 0.122266f, -0.1575f, 0.278125f, 0.155f, 0.372266f, 0.122266f, -0.1575f, 0.245f, 0.155f, 0.372266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.1575f, 0.245f, -0.15125f, 0.252734f, 0.002734f, -0.1575f, 0.245f, 0.155f, 0.252734f, 0.122266f, 0.1175f, 0.245f, 0.155f, 0.372266f, 0.122266f, 0.1175f, 0.245f, -0.15125f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.1575f, 0.278125f, 0.155f, 0.252734f, 0.002734f, -0.1575f, 0.278125f, -0.15125f, 0.252734f, 0.122266f, 0.1175f, 0.278125f, -0.15125f, 0.372266f, 0.122266f, 0.1175f, 0.278125f, 0.155f, 0.372266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.1175f, 0.546875f, -0.16375f, 0.502734f, 0.127734f, 0.1175f, 0.76875f, -0.16375f, 0.502734f, 0.247266f, -0.15875f, 0.76875f, -0.16375f, 0.622266f, 0.247266f, -0.15875f, 0.546875f, -0.16375f, 0.622266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.15875f, 0.546875f, 0.1625f, 0.377734f, 0.127734f, -0.15875f, 0.76875f, 0.1625f, 0.377734f, 0.247266f, 0.1175f, 0.76875f, 0.1625f, 0.497266f, 0.247266f, 0.1175f, 0.546875f, 0.1625f, 0.497266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.1175f, 0.546875f, 0.1625f, 0.627734f, 0.127734f, 0.1175f, 0.76875f, 0.1625f, 0.627734f, 0.247266f, 0.1175f, 0.76875f, -0.16375f, 0.747266f, 0.247266f, 0.1175f, 0.546875f, -0.16375f, 0.747266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.15875f, 0.546875f, -0.16375f, 0.627734f, 0.127734f, -0.15875f, 0.76875f, -0.16375f, 0.627734f, 0.247266f, -0.15875f, 0.76875f, 0.1625f, 0.747266f, 0.247266f, -0.15875f, 0.546875f, 0.1625f, 0.747266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.15875f, 0.546875f, -0.16375f, 0.502734f, 0.002734f, -0.15875f, 0.546875f, 0.1625f, 0.502734f, 0.122266f, 0.1175f, 0.546875f, 0.1625f, 0.622266f, 0.122266f, 0.1175f, 0.546875f, -0.16375f, 0.622266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.15875f, 0.76875f, 0.1625f, 0.002734f, 0.002734f, -0.15875f, 0.76875f, -0.16375f, 0.002734f, 0.122266f, 0.1175f, 0.76875f, -0.16375f, 0.122266f, 0.122266f, 0.1175f, 0.76875f, 0.1625f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.10625f, 0.659375f, -0.1775f, 0.377734f, 0.127734f, 0.10625f, 0.76875f, -0.1775f, 0.377734f, 0.247266f, -0.1475f, 0.76875f, -0.1775f, 0.497266f, 0.247266f, -0.1475f, 0.659375f, -0.1775f, 0.497266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            -0.1475f, 0.659375f, -0.16f, 0.377734f, 0.127734f, -0.1475f, 0.76875f, -0.16f, 0.377734f, 0.247266f, 0.10625f, 0.76875f, -0.16f, 0.497266f, 0.247266f, 0.10625f, 0.659375f, -0.16f, 0.497266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.10625f, 0.659375f, -0.16f, 0.377734f, 0.127734f, 0.10625f, 0.76875f, -0.16f, 0.377734f, 0.247266f, 0.10625f, 0.76875f, -0.1775f, 0.497266f, 0.247266f, 0.10625f, 0.659375f, -0.1775f, 0.497266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            -0.1475f, 0.659375f, -0.1775f, 0.377734f, 0.127734f, -0.1475f, 0.76875f, -0.1775f, 0.377734f, 0.247266f, -0.1475f, 0.76875f, -0.16f, 0.497266f, 0.247266f, -0.1475f, 0.659375f, -0.16f, 0.497266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            -0.1475f, 0.659375f, -0.1775f, 0.377734f, 0.127734f, -0.1475f, 0.659375f, -0.16f, 0.377734f, 0.247266f, 0.10625f, 0.659375f, -0.16f, 0.497266f, 0.247266f, 0.10625f, 0.659375f, -0.1775f, 0.497266f, 0.127734f, -0.0f, -1.0f, -0.0f,
            -0.1475f, 0.76875f, -0.16f, 0.377734f, 0.127734f, -0.1475f, 0.76875f, -0.1775f, 0.377734f, 0.247266f, 0.10625f, 0.76875f, -0.1775f, 0.497266f, 0.247266f, 0.10625f, 0.76875f, -0.16f, 0.497266f, 0.127734f, 0.0f, 1.0f, -0.0f,
            0.1175f, 0.55375f, -0.17f, 0.002734f, 0.002734f, 0.1175f, 0.5925f, -0.17f, 0.002734f, 0.122266f, -0.16f, 0.5925f, -0.17f, 0.122266f, 0.122266f, -0.16f, 0.55375f, -0.17f, 0.122266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            -0.16f, 0.55375f, -0.145f, 0.002734f, 0.002734f, -0.16f, 0.5925f, -0.145f, 0.002734f, 0.122266f, 0.1175f, 0.5925f, -0.145f, 0.122266f, 0.122266f, 0.1175f, 0.55375f, -0.145f, 0.122266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.1175f, 0.55375f, -0.145f, 0.002734f, 0.002734f, 0.1175f, 0.5925f, -0.145f, 0.002734f, 0.122266f, 0.1175f, 0.5925f, -0.17f, 0.122266f, 0.122266f, 0.1175f, 0.55375f, -0.17f, 0.122266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            -0.16f, 0.55375f, -0.17f, 0.002734f, 0.002734f, -0.16f, 0.5925f, -0.17f, 0.002734f, 0.122266f, -0.16f, 0.5925f, -0.145f, 0.122266f, 0.122266f, -0.16f, 0.55375f, -0.145f, 0.122266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            -0.16f, 0.55375f, -0.17f, 0.002734f, 0.002734f, -0.16f, 0.55375f, -0.145f, 0.002734f, 0.122266f, 0.1175f, 0.55375f, -0.145f, 0.122266f, 0.122266f, 0.1175f, 0.55375f, -0.17f, 0.122266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            -0.16f, 0.5925f, -0.145f, 0.002734f, 0.002734f, -0.16f, 0.5925f, -0.17f, 0.002734f, 0.122266f, 0.1175f, 0.5925f, -0.17f, 0.122266f, 0.122266f, 0.1175f, 0.5925f, -0.145f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.146875f, 0.2475f, -0.14625f, 0.502734f, 0.002734f, 0.146875f, 0.559375f, -0.14625f, 0.502734f, 0.122266f, 0.115f, 0.559375f, -0.14625f, 0.622266f, 0.122266f, 0.115f, 0.2475f, -0.14625f, 0.622266f, 0.002734f, -0.0f, 0.0f, -1.0f,
            0.115f, 0.2475f, 0.15f, 0.502734f, 0.002734f, 0.115f, 0.559375f, 0.15f, 0.502734f, 0.122266f, 0.146875f, 0.559375f, 0.15f, 0.622266f, 0.122266f, 0.146875f, 0.2475f, 0.15f, 0.622266f, 0.002734f, -0.0f, 0.0f, 1.0f,
            0.146875f, 0.2475f, 0.15f, 0.502734f, 0.002734f, 0.146875f, 0.559375f, 0.15f, 0.502734f, 0.122266f, 0.146875f, 0.559375f, -0.14625f, 0.622266f, 0.122266f, 0.146875f, 0.2475f, -0.14625f, 0.622266f, 0.002734f, 1.0f, 0.0f, 0.0f,
            0.115f, 0.2475f, -0.14625f, 0.502734f, 0.002734f, 0.115f, 0.559375f, -0.14625f, 0.502734f, 0.122266f, 0.115f, 0.559375f, 0.15f, 0.622266f, 0.122266f, 0.115f, 0.2475f, 0.15f, 0.622266f, 0.002734f, -1.0f, 0.0f, 0.0f,
            0.115f, 0.2475f, -0.14625f, 0.252734f, 0.002734f, 0.115f, 0.2475f, 0.15f, 0.252734f, 0.122266f, 0.146875f, 0.2475f, 0.15f, 0.372266f, 0.122266f, 0.146875f, 0.2475f, -0.14625f, 0.372266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            0.115f, 0.559375f, 0.15f, 0.502734f, 0.002734f, 0.115f, 0.559375f, -0.14625f, 0.502734f, 0.122266f, 0.146875f, 0.559375f, -0.14625f, 0.622266f, 0.122266f, 0.146875f, 0.559375f, 0.15f, 0.622266f, 0.002734f, 0.0f, 1.0f, -0.0f,
            0.1475f, 0.55f, -0.16f, 0.377734f, 0.127734f, 0.1475f, 0.768125f, -0.16f, 0.377734f, 0.247266f, 0.115f, 0.768125f, -0.16f, 0.497266f, 0.247266f, 0.115f, 0.55f, -0.16f, 0.497266f, 0.127734f, -0.0f, 0.0f, -1.0f,
            0.115f, 0.55f, 0.15875f, 0.377734f, 0.127734f, 0.115f, 0.768125f, 0.15875f, 0.377734f, 0.247266f, 0.1475f, 0.768125f, 0.15875f, 0.497266f, 0.247266f, 0.1475f, 0.55f, 0.15875f, 0.497266f, 0.127734f, -0.0f, 0.0f, 1.0f,
            0.1475f, 0.55f, 0.15875f, 0.627734f, 0.127734f, 0.1475f, 0.768125f, 0.15875f, 0.627734f, 0.247266f, 0.1475f, 0.768125f, -0.16f, 0.747266f, 0.247266f, 0.1475f, 0.55f, -0.16f, 0.747266f, 0.127734f, 1.0f, 0.0f, 0.0f,
            0.115f, 0.55f, -0.16f, 0.627734f, 0.127734f, 0.115f, 0.768125f, -0.16f, 0.627734f, 0.247266f, 0.115f, 0.768125f, 0.15875f, 0.747266f, 0.247266f, 0.115f, 0.55f, 0.15875f, 0.747266f, 0.127734f, -1.0f, 0.0f, 0.0f,
            0.115f, 0.55f, -0.16f, 0.502734f, 0.002734f, 0.115f, 0.55f, 0.15875f, 0.502734f, 0.122266f, 0.1475f, 0.55f, 0.15875f, 0.622266f, 0.122266f, 0.1475f, 0.55f, -0.16f, 0.622266f, 0.002734f, -0.0f, -1.0f, -0.0f,
            0.115f, 0.768125f, 0.15875f, 0.002734f, 0.002734f, 0.115f, 0.768125f, -0.16f, 0.002734f, 0.122266f, 0.1475f, 0.768125f, -0.16f, 0.122266f, 0.122266f, 0.1475f, 0.768125f, 0.15875f, 0.122266f, 0.002734f, 0.0f, 1.0f, -0.0f,
        };
    }

}
