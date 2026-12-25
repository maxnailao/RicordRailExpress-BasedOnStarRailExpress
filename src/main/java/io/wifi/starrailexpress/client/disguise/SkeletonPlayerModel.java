package io.wifi.starrailexpress.client.disguise;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.disguise.EntityDisguiseState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartNames;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;

/**
 * 骷髅玩家模型（继承 {@link PlayerModel}），完整兼容原版 {@code PlayerRenderer}
 * 的所有持枪/持械动画、饰品层（帽子/背饰/手铐/C4）、武器皮肤与第一人称骨臂渲染。
 */
@Environment(EnvType.CLIENT)
public class SkeletonPlayerModel extends PlayerModel<AbstractClientPlayer> {

    public static final ResourceLocation SKELETON_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/skeleton/skeleton.png");

    private static SkeletonPlayerModel cachedInstance;

    /** 注册到 {@link PlayerModelOverride} 的骷髅外观实现。 */
    public static final PlayerModelOverride OVERRIDE = new PlayerModelOverride() {
        @Override
        public boolean matches(AbstractClientPlayer player) {
            if (ClientEntityDisguiseCache.isEmpty()) {
                return false;
            }
            EntityDisguiseState state = ClientEntityDisguiseCache.get(player.getUUID());
            return !state.isNone() && state.type() == EntityType.SKELETON;
        }

        @Override
        public PlayerModel<AbstractClientPlayer> getModel(AbstractClientPlayer player) {
            return getInstance();
        }

        @Override
        public ResourceLocation getTexture(AbstractClientPlayer player) {
            return SKELETON_TEXTURE;
        }

        @Override
        public void renderFirstPersonHand(AbstractClientPlayer player, boolean rightHand, PoseStack poseStack,
                MultiBufferSource bufferSource, int packedLight) {
            poseStack.pushPose();
            // 骷髅骨臂宽 2px、玩家手臂宽 4px，向中轴微调 1px 让第一人称骨臂视觉居中
            poseStack.translate(rightHand ? -1.0F / 16.0F : 1.0F / 16.0F, 0.0F, 0.0F);
            PlayerModelOverride.super.renderFirstPersonHand(player, rightHand, poseStack, bufferSource, packedLight);
            poseStack.popPose();
        }
    };

    public SkeletonPlayerModel(ModelPart root) {
        super(root, false);
    }

    public static SkeletonPlayerModel getInstance() {
        if (cachedInstance == null) {
            cachedInstance = new SkeletonPlayerModel(createBodyLayer().bakeRoot());
        }
        return cachedInstance;
    }

    /**
     * 使用原版骷髅 64×32 骨骼网格，并补齐 {@link PlayerModel} 必需的空外层部件
     * （空 cloak 同时自然隐藏原版玩家披风，避免披风穿模肋骨）。
     */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot();

        // 原版骷髅四肢（2×12×2 细骨）
        root.addOrReplaceChild(
                PartNames.RIGHT_ARM,
                CubeListBuilder.create().texOffs(40, 16).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild(
                PartNames.LEFT_ARM,
                CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-1.0F, -2.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild(
                PartNames.RIGHT_LEG,
                CubeListBuilder.create().texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(-2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild(
                PartNames.LEFT_LEG,
                CubeListBuilder.create().texOffs(0, 16).mirror().addBox(-1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(2.0F, 12.0F, 0.0F));

        // 玩家外层占位（空网格，防止 64×32 贴图重复渲染外层并满足 PlayerModel 构造要求）
        CubeListBuilder empty = CubeListBuilder.create();
        root.addOrReplaceChild(PartNames.HAT, empty, PartPose.ZERO);
        root.addOrReplaceChild("ear", empty, PartPose.ZERO);
        root.addOrReplaceChild("cloak", empty, PartPose.ZERO);
        root.addOrReplaceChild("left_sleeve", empty, PartPose.ZERO);
        root.addOrReplaceChild("right_sleeve", empty, PartPose.ZERO);
        root.addOrReplaceChild("left_pants", empty, PartPose.ZERO);
        root.addOrReplaceChild("right_pants", empty, PartPose.ZERO);
        root.addOrReplaceChild(PartNames.JACKET, empty, PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32);
    }

    /** 与原版 {@code SkeletonModel#translateToHand} 一致：±1px 使武器/道具居中握在 2px 骨手上。 */
    @Override
    public void translateToHand(HumanoidArm side, PoseStack poseStack) {
        float offset = side == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        ModelPart arm = this.getArm(side);
        arm.x += offset;
        arm.translateAndRotate(poseStack);
        arm.x -= offset;
    }
}
