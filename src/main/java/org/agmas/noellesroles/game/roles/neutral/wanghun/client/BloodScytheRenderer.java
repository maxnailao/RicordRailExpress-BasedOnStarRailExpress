package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 镰刃共用模型与动作，第一人称手臂使用当前玩家皮肤。 */
public final class BloodScytheRenderer {
    private static final ModelPart[] ARMS = makeArms(false);
    private static final ModelPart[] SLIM_ARMS = makeArms(true);

    private BloodScytheRenderer() {}

    private static ModelPart[] makeArms(boolean slim) {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        float width = slim ? 3 : 4, x = -width / 2;
        root.addOrReplaceChild("right", CubeListBuilder.create().texOffs(40, 16).addBox(x, 0, -2, width, 12, 4), PartPose.ZERO);
        root.addOrReplaceChild("left", CubeListBuilder.create().texOffs(32, 48).addBox(x, 0, -2, width, 12, 4), PartPose.ZERO);
        root.addOrReplaceChild("rightSleeve", CubeListBuilder.create().texOffs(40, 32)
                .addBox(x, 0, -2, width, 12, 4, new CubeDeformation(.25F)), PartPose.ZERO);
        root.addOrReplaceChild("leftSleeve", CubeListBuilder.create().texOffs(48, 48)
                .addBox(x, 0, -2, width, 12, 4, new CubeDeformation(.25F)), PartPose.ZERO);
        var baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new ModelPart[] { baked.getChild("right"), baked.getChild("left"), baked.getChild("rightSleeve"), baked.getChild("leftSleeve") };
    }

    public static void firstPerson(AbstractClientPlayer player, float partial, PoseStack poses,
                                   MultiBufferSource buffers, int light) {
        var frame = BloodScytheClient.frame(player, partial);
        poses.pushPose();
        if (player.getMainArm() == HumanoidArm.LEFT) poses.scale(-1, 1, 1);
        poses.pushPose();
        poses.mulPose(frame.first());
        BloodScytheModel.render(poses, buffers, light);
        poses.popPose();
        if (!player.isInvisible()) {
            arm(player, poses, buffers, light, frame, 1);
            arm(player, poses, buffers, light, frame, -1);
        }
        poses.popPose();
    }

    private static void arm(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
                            int light, BloodScytheModel.Frame frame, int side) {
        float grip = side == 1 ? .42F : -.78F;
        var hand = frame.first().transformPosition(new Vector3f(side * .065F, grip, .025F));
        if (side == -1) hand.lerp(new Vector3f(-.48F, -.62F, -.40F), 1 - frame.left());
        var shoulder = new Vector3f(side * .43F, -.63F, -.08F);
        var direction = new Vector3f(hand).sub(shoulder);
        float length = direction.length();
        if (length < .001F) return;
        poses.pushPose();
        poses.translate(hand.x, hand.y, hand.z);
        // 原版模型的手腕在 +Y 端，先将手腕移至握把，再指向屏幕外肩膀。
        poses.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), direction.div(length)));
        poses.scale(1, length / .75F, 1);
        poses.translate(0, -.75F, 0);
        int index = side == 1 ? 0 : 1;
        if (player.getMainArm() == HumanoidArm.LEFT) index = 1 - index;
        var arms = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? SLIM_ARMS : ARMS;
        var consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().texture()));
        arms[index].render(poses, consumer,
                light, OverlayTexture.NO_OVERLAY);
        if (player.isModelPartShown(index == 0 ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE))
            arms[index + 2].render(poses, consumer, light, OverlayTexture.NO_OVERLAY);
        poses.popPose();
    }

    public static void thirdPerson(Player player, PoseStack poses, MultiBufferSource buffers, int light) {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        poses.pushPose();
        // 玩家层使用 Y 向下的模型空间，转到预览所用的脚底原点。
        poses.scale(player.getMainArm() == HumanoidArm.LEFT ? 1 : -1, -1, 1);
        poses.translate(0, -1.5F, 0);
        poses.mulPose(BloodScytheClient.frame(player, partial).third());
        BloodScytheModel.render(poses, buffers, light);
        poses.popPose();
    }

    /** 原版手臂跟随同一握点，保持第三人称双手握持和旋转时松开左手。 */
    public static void poseArms(PlayerModel<?> model, Player player, float partial) {
        var frame = BloodScytheClient.frame(player, partial);
        boolean mirror = player.getMainArm() == HumanoidArm.LEFT;
        setArm(mirror ? model.leftArm : model.rightArm, frame.third(), .42F, 1, 1, mirror);
        setArm(mirror ? model.rightArm : model.leftArm, frame.third(), -.78F, -1, frame.left(), mirror);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    private static void setArm(ModelPart arm, Matrix4f matrix, float grip, int side, float weight, boolean mirror) {
        var target = matrix.transformPosition(new Vector3f(side * .065F, grip, .025F));
        if (side == -1) target.lerp(new Vector3f(-.38F, .79F, -.02F), 1 - weight);
        target.set(target.x * (mirror ? 1 : -1), 1.5F - target.y, target.z);
        var delta = target.sub(arm.x / 16F, arm.y / 16F, arm.z / 16F);
        float distance = delta.length();
        arm.xRot = (float) Math.atan2(delta.z, delta.y);
        arm.yRot = 0;
        arm.zRot = (float) -Math.atan2(delta.x, Math.hypot(delta.y, delta.z));
        arm.yScale = Math.max(.1F, distance / .75F);
    }
}
