package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.neutral.chara.SaveStarEntity;
import org.joml.Matrix4f;

public final class SaveStarEntityRenderer extends EntityRenderer<SaveStarEntity> {
    public SaveStarEntityRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(SaveStarEntity star) {
        return CharaSprite.SAVEPOINT.texture;
    }

    @Override public void render(SaveStarEntity star, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        float age = star.tickCount + partial;
        poses.pushPose();
        poses.translate(0, .57 + Math.sin(age * .09) * .06, 0);
        poses.mulPose(entityRenderDispatcher.cameraOrientation());
        float start = (star.tickCount / 7 % 2) * .5F;
        var output = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(star)));
        Matrix4f matrix = poses.last().pose();
        vertex(output, matrix, -.42F, -.42F, start, 1);
        vertex(output, matrix, .42F, -.42F, start + .5F, 1);
        vertex(output, matrix, .42F, .42F, start + .5F, 0);
        vertex(output, matrix, -.42F, .42F, start, 0);
        poses.popPose();
    }

    private static void vertex(VertexConsumer output, Matrix4f matrix, float posX, float posY, float texU, float texV) {
        output.addVertex(matrix, posX, posY, 0).setColor(-1).setUv(texU, texV)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
    }
}
