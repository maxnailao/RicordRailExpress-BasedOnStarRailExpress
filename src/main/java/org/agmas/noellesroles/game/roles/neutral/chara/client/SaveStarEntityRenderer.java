package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.neutral.chara.SaveStarEntity;
import org.joml.Matrix4f;

public final class SaveStarEntityRenderer extends EntityRenderer<SaveStarEntity> {
    private static final int[] WIDTH = {7, 4, 3, 2, 1, 1, 1};

    public SaveStarEntityRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(SaveStarEntity star) {
        return ResourceLocation.withDefaultNamespace("textures/block/gold_block.png");
    }

    @Override public void render(SaveStarEntity star, float yaw, float partial, PoseStack poses,
                                 MultiBufferSource buffers, int light) {
        float age = star.tickCount + partial;
        poses.pushPose();
        poses.translate(0, .57 + Math.sin(age * .09) * .06, 0);
        poses.mulPose(Axis.YP.rotationDegrees(age * 2));
        poses.scale(.049F, .056F, .049F);
        var out = buffers.getBuffer(RenderType.lightning());
        Matrix4f matrix = poses.last().pose();
        if (entityRenderDispatcher.distanceToSqr(star) <= 25) {
            for (int i = 3; i > 0; i--) {
                float radius = 7 + i + (float) Math.sin(age * .12);
                for (int j = -(int) radius; j <= (int) radius; j++) {
                    float span = (float) Math.sqrt(radius * radius - j * j);
                    face(out, matrix, -span, j - .5F, span, j + .5F, 0, 0x0AFFBC1C);
                }
            }
        }
        for (int row = -6; row <= 6; row++) {
            float x = WIDTH[Math.abs(row)] - .5F;
            float y = row - .5F;
            for (int side = -1; side <= 1; side += 2) {
                float z = side * .85F;
                face(out, matrix, -x, y, x, y + 1, z, 0xFFFFBC13);
                if (x > 1) face(out, matrix, 1 - x, y, x - 1, y + 1, z * 1.02F, 0xFFFFFF9A);
                float edge = side * x;
                vertex(out, matrix, edge, y, -.85F, 0xFFEE8300);
                vertex(out, matrix, edge, y, .85F, 0xFFEE8300);
                vertex(out, matrix, edge, y + 1, .85F, 0xFFEE8300);
                vertex(out, matrix, edge, y + 1, -.85F, 0xFFEE8300);
                float top = y + (side + 1) * .5F;
                vertex(out, matrix, -x, top, -.85F, 0xFFFFD342);
                vertex(out, matrix, x, top, -.85F, 0xFFFFD342);
                vertex(out, matrix, x, top, .85F, 0xFFFFD342);
                vertex(out, matrix, -x, top, .85F, 0xFFFFD342);
            }
        }
        poses.popPose();
    }

    private static void face(VertexConsumer out, Matrix4f matrix, float x, float y, float right,
                             float top, float z, int color) {
        vertex(out, matrix, x, y, z, color);
        vertex(out, matrix, right, y, z, color);
        vertex(out, matrix, right, top, z, color);
        vertex(out, matrix, x, top, z, color);
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z, int color) {
        out.addVertex(matrix, x, y, z).setColor(color);
    }
}
