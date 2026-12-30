package io.wifi.starrailexpress.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 企鹅身体背饰。网格以半个原版像素为单位，左右鳍、脚蹼共用各自的烘焙网格。 */
final class PenguinBodyModel {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "starrailexpress", "textures/item/skins/back/penguin_body.png");

    private static final ModelPart BODY = bake(CubeListBuilder.create()
            .texOffs(0, 0).addBox(-9F, -0.6F, -8.5F, 18F, 3F, 17F)
            .texOffs(71, 0).addBox(-10F, 2.4F, -9F, 20F, 6F, 18F)
            .texOffs(148, 0).addBox(-11F, 8.4F, -10.5F, 22F, 6F, 20F)
            .texOffs(0, 26).addBox(-12.5F, 14.4F, -12F, 25F, 6F, 23F)
            .texOffs(97, 26).addBox(-13.5F, 20.4F, -13F, 27F, 12F, 25F)
            .texOffs(0, 63).addBox(-13F, 32.4F, -12.5F, 26F, 6F, 24F)
            .texOffs(101, 63).addBox(-11F, 38.4F, -10.5F, 22F, 4F, 21F)
            .texOffs(0, 93).addBox(-9F, 42.4F, -8F, 18F, 2F, 16F));
    private static final ModelPart WING = bake(CubeListBuilder.create()
            .texOffs(69, 93).addBox(-2F, -2F, -3.5F, 4F, 3F, 7F)
            .texOffs(92, 93).addBox(-2.5F, 1F, -4.5F, 5F, 8F, 9F)
            .texOffs(121, 93).addBox(-2.3F, 9F, -3.5F, 5F, 8F, 8F)
            .texOffs(148, 93).addBox(-1.9F, 17F, -2F, 4F, 5F, 6F)
            .texOffs(169, 93).addBox(-1.4F, 22F, -0.9F, 3F, 3F, 4F));
    private static final ModelPart FOOT = bake(CubeListBuilder.create()
            .texOffs(184, 93).addBox(-3.5F, -2F, -3F, 7F, 4F, 7F)
            .texOffs(0, 111).addBox(-4.5F, 2F, -9F, 9F, 3F, 12F)
            .texOffs(43, 111).addBox(-5.5F, 3F, -11F, 11F, 2F, 2F)
            .texOffs(70, 111).addBox(-5.3F, 3F, -12F, 3F, 2F, 1F)
            .texOffs(79, 111).addBox(-1.5F, 3F, -13F, 3F, 2F, 2F)
            .texOffs(90, 111).addBox(2.3F, 3F, -12F, 3F, 2F, 1F));
    private static final ModelPart TAIL = bake(CubeListBuilder.create()
            .texOffs(99, 111).addBox(-5.5F, -2F, -2F, 11F, 6F, 6F)
            .texOffs(134, 111).addBox(-4.5F, -1.2F, 4F, 9F, 5F, 4F)
            .texOffs(161, 111).addBox(-3F, 0.2F, 8F, 6F, 3F, 3F));

    private PenguinBodyModel() {}

    private static ModelPart bake(CubeListBuilder boxes) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("part", boxes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 128).bakeRoot().getChild("part");
    }

    static void render(PoseStack stack, VertexConsumer out, int light, PlayerModel<?> player,
                       float age, float speed) {
        stack.pushPose();
        ModelPart torso = player.body;
        stack.translate(torso.x / 16F, torso.y / 16F, torso.z / 16F);
        stack.mulPose(Axis.YP.rotation(torso.yRot));
        // 潜行时缩短腹部并收住倾角，让脚蹼保持在地面。
        float tilt = Mth.clamp(torso.xRot * 0.48F, -0.48F, 0.48F);
        stack.mulPose(Axis.XP.rotation(tilt));
        float height = player.riding ? 0.75F : Mth.clamp((24F - torso.y) / (24F * Mth.cos(tilt)), 0.7F, 1.15F);
        stack.scale(0.5F, height * 0.5F, 0.5F);
        BODY.render(stack, out, light, OverlayTexture.NO_OVERLAY);
        float flap = 0.31F + Mth.sin(age * 0.096F) * 0.034F + 0.17F * Math.min(1F, speed);
        wing(stack, out, light, player.leftArm, 1, flap);
        wing(stack, out, light, player.rightArm, -1, flap);
        foot(stack, out, light, player.leftLeg, 1, tilt, player.riding);
        foot(stack, out, light, player.rightLeg, -1, tilt, player.riding);
        stack.translate(0, 17F / 8, 5F / 8);
        stack.mulPose(Axis.XP.rotation(-0.35F + 0.06F * Mth.sin(age * 0.14F)));
        TAIL.render(stack, out, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    private static void wing(PoseStack stack, VertexConsumer out, int light, ModelPart arm, int sign, float flap) {
        stack.pushPose();
        stack.translate(sign * 5.2F / 8, 3F / 8, 0);
        stack.mulPose(Axis.ZP.rotation(-sign * flap + arm.zRot * 0.3F));
        stack.mulPose(Axis.YP.rotation(arm.yRot * 0.7F));
        stack.mulPose(Axis.XP.rotation(arm.xRot * 0.8F + 0.05F));
        WING.render(stack, out, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    private static void foot(PoseStack stack, VertexConsumer out, int light, ModelPart leg,
                             int sign, float tilt, boolean riding) {
        stack.pushPose();
        float step = Mth.clamp(leg.xRot, -1F, 1F);
        float lift = riding ? 2F : Math.max(1.45F * -step, 2.25F * step);
        stack.translate(sign * 3F / 8, (21.5F - lift) / 8, (riding ? -5F : 2.2F * step) / 8);
        stack.mulPose(Axis.XP.rotation((riding ? -0.8F : 0.32F * step) - tilt));
        stack.mulPose(Axis.YP.rotation(-sign * 0.14F));
        FOOT.render(stack, out, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }
}
