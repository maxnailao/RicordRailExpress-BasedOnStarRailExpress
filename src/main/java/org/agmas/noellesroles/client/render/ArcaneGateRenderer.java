package org.agmas.noellesroles.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.content.entity.ArcaneGateEntity;

/** 空心双面圆环：赤红外焰、橙金内缘和沿切线飞出的火星。 */
public final class ArcaneGateRenderer extends EntityRenderer<ArcaneGateEntity> {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
    private static final float STEP = Mth.TWO_PI / 96;

    public ArcaneGateRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ArcaneGateEntity entity) {
        return WHITE;
    }

    @Override
    public void render(ArcaneGateEntity gate, float yaw, float delta, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        poses.pushPose();
        poses.translate(0, ArcaneGateEntity.RADIUS, 0);
        poses.mulPose(Axis.YP.rotationDegrees(-gate.getYRot()));
        var out = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        var pose = poses.last();
        float time = gate.tickCount + delta;
        float radius = ArcaneGateEntity.RADIUS;
        for (int i = 0; i < 96; i++) {
            float a = i * STEP + time * .032f;
            float b = a + STEP;
            float pulse = Mth.sin(i * 2.31f + time * .42f);
            arc(out, pose, a, b, radius - .15f, radius + .15f, 0x4FFF4107);
            arc(out, pose, a, b, radius, radius + .064f + pulse * .024f, 0xF5FF3C06);
            arc(out, pose, a, b, radius - .052f, radius, 0xFFFF8E13);
            arc(out, pose, a, b, radius - .07f, radius - .052f, 0xFFFFDA68);
            if (i % 3 == 0) {
                float c = i * STEP - time * .025f;
                arc(out, pose, c, c + STEP * 1.8f, radius - .126f, radius - .105f, 0xEFFF731B);
                float age = (time * .046f + i * .373f) % 1f;
                float r = radius + .04f + age * age * .32f;
                arc(out, pose, a + age * .38f, a + age * .38f + .083f, r, r + .019f,
                        ((int) (255 * (1 - age)) << 24) | 0xFFAD36);
            }
        }
        poses.popPose();
    }

    private static void arc(VertexConsumer out, PoseStack.Pose pose, float a, float b,
                            float inner, float outer, int color) {
        float x = Mth.cos(a), y = Mth.sin(a), x1 = Mth.cos(b), y1 = Mth.sin(b);
        vertex(out, pose, x * inner, y * inner, color);
        vertex(out, pose, x * outer, y * outer, color);
        vertex(out, pose, x1 * outer, y1 * outer, color);
        vertex(out, pose, x1 * inner, y1 * inner, color);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, int color) {
        out.addVertex(pose, x, y, 0).setColor(color).setUv(.5f, .5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
