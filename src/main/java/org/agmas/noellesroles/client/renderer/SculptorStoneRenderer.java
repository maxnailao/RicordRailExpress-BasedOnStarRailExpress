package org.agmas.noellesroles.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.content.entity.SculptorStoneEntity;

/**
 * 未雕刻石料的渲染器：上下叠两块原版石头模型，正好两格高。
 */
public class SculptorStoneRenderer extends EntityRenderer<SculptorStoneEntity> {

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    private final BlockRenderDispatcher blockRenderer;

    public SculptorStoneRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.5F;
    }

    @Override
    public void render(SculptorStoneEntity entity, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffer, int light) {
        pose.pushPose();
        // 方块模型以 (0,0,0) 为最小角，实体位置在脚底中心
        pose.translate(-0.5D, 0.0D, -0.5D);
        this.blockRenderer.renderSingleBlock(STONE, pose, buffer, light, OverlayTexture.NO_OVERLAY);
        pose.translate(0.0D, 1.0D, 0.0D);
        this.blockRenderer.renderSingleBlock(STONE, pose, buffer, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(SculptorStoneEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
