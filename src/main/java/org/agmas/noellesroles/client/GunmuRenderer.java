package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public final class GunmuRenderer {
    private static final ResourceLocation FACE = Noellesroles.id("textures/role/gunmugunmu/face.png");

    private GunmuRenderer() {}

    public static void largeFace(PoseStack stack, MultiBufferSource buffers) {
        stack.pushPose();
        stack.translate(0, 1.25, 0);
        stack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        stack.scale(2.38f, -2.5f, 1);
        draw(stack, buffers, LightTexture.FULL_BRIGHT);
        stack.popPose();
    }

    public static void mask(PlayerModel<?> model, PoseStack stack, MultiBufferSource buffers, int light) {
        stack.pushPose();
        model.head.translateAndRotate(stack);
        // 头部宽高 8 像素，避开外层皮肤的 0.5 像素膨胀。
        stack.translate(0, -4 / 16f, -4.55f / 16f);
        stack.scale(0.51f, 0.51f, -1);
        draw(stack, buffers, light);
        stack.popPose();
    }

    private static void draw(PoseStack stack, MultiBufferSource buffers, int light) {
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(FACE));
        vertex(out, stack.last(), 0, 0, light);
        vertex(out, stack.last(), 0, 1, light);
        vertex(out, stack.last(), 1, 1, light);
        vertex(out, stack.last(), 1, 0, light);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float u, float v, int light) {
        out.addVertex(pose, u - 0.5f, v - 0.5f, 0).setColor(0xFFFFFFFF).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
    }
}
