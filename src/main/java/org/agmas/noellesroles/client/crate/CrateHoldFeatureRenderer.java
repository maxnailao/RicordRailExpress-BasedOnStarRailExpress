package org.agmas.noellesroles.client.crate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.cs2.crate.CrateRegistry;

/**
 * 玩家胸前捧持补给箱的第三人称渲染层。
 *
 * <p>当玩家在仓库选中补给箱或正在开箱时，在胸前双臂之间渲染对应的箱子方块模型，
 * 并跟随摆弄节奏微微晃动、受敲击时弹性下压、开箱出货时上弹膨胀。</p>
 */
@Environment(EnvType.CLIENT)
public class CrateHoldFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public CrateHoldFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> context) {
        super(context);
    }

    @Override
    public void render(PoseStack matrices, MultiBufferSource vertexConsumers, int light,
                       AbstractClientPlayer entity, float limbAngle, float limbDistance,
                       float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        String boxId = CrateShowcaseClient.getVisibleCrateBoxId(entity.getUUID());
        if (boxId.isEmpty()) {
            return;
        }

        ItemStack boxStack = CrateRegistry.boxIconStack(boxId);
        if (boxStack.isEmpty()) {
            return;
        }

        long now = Util.getMillis();
        float knock = CrateShowcaseClient.getKnockPulse(entity.getUUID(), now);
        float openBurst = CrateShowcaseClient.getOpenBurst(entity.getUUID(), now);
        float sway = Mth.sin(animationProgress * 0.10F);

        matrices.pushPose();
        // 跟随躯干坐标与朝向（支持潜行/转身）
        this.getParentModel().body.translateAndRotate(matrices);

        // 放置在胸前双手之间（PlayerModel 坐标系中 +Y 向下，-Z 向前）
        float bobY = sway * 0.018F + knock * 0.025F - openBurst * 0.065F;
        matrices.translate(0.0F, 0.44F + bobY, -0.44F);

        // 翻转 Y 轴使方块/箱子正向朝上，并加上端详摇晃与敲击倾斜
        matrices.mulPose(Axis.ZP.rotationDegrees(180.0F));
        matrices.mulPose(Axis.YP.rotationDegrees(sway * 7.0F));
        matrices.mulPose(Axis.XP.rotationDegrees(6.0F - knock * 9.0F - openBurst * 14.0F));
        matrices.mulPose(Axis.ZP.rotationDegrees(sway * 3.5F));

        // 敲击下压弹性 & 开箱瞬间的箱体膨胀回弹
        float baseScale = 0.56F;
        float sx = baseScale * (1.0F + knock * 0.07F + openBurst * 0.20F);
        float sy = baseScale * (1.0F - knock * 0.11F + openBurst * 0.10F);
        float sz = baseScale * (1.0F + knock * 0.07F + openBurst * 0.20F);
        matrices.scale(sx, sy, sz);

        Minecraft.getInstance().getItemRenderer().renderStatic(
                boxStack,
                ItemDisplayContext.FIXED,
                light,
                OverlayTexture.NO_OVERLAY,
                matrices,
                vertexConsumers,
                entity.level(),
                entity.getId());

        matrices.popPose();
    }
}
