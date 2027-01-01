package org.agmas.noellesroles.client.kidnap;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.render.entity.CosmeticVisibility;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import org.agmas.noellesroles.content.item.TestKidnapRopeItem;

/**
 * 绑匪人质与测试绳子的 3D 三圈捆绑麻绳渲染层。
 * <p>
 * 触发条件（见 {@link TestKidnapRopeItem#isBoundVisual}）：
 * <ul>
 *   <li>绑匪绑住玩家并将其放下后（{@code KidnappedCCA.isKidnapped && KidnappedCCA.boundIdle}）；</li>
 *   <li>玩家在胸甲栏穿戴了 {@code noellesroles:test_kidnap_rope}（测试绳子）。</li>
 * </ul>
 * 属于玩法状态渲染层，不受仓库「饰品显示」隐藏设置影响；自动剥离 {@code OutlineBufferSource} 避免直觉描边噪点。
 */
@Environment(EnvType.CLIENT)
public class KidnapRopeFeatureRenderer
        extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public KidnapRopeFeatureRenderer(
            RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible() || !TestKidnapRopeItem.isBoundVisual(player)) {
            return;
        }
        poseStack.pushPose();
        this.getParentModel().body.translateAndRotate(poseStack);
        MultiBufferSource effectiveBuffer = CosmeticVisibility.unwrapOutlineBuffer(buffer);
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        KidnapRope3DModel.render(poseStack, effectiveBuffer, light, slim);
        poseStack.popPose();
    }
}
