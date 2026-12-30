package org.agmas.noellesroles.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.content.entity.SkyFlareEntity;
import org.joml.Vector3f;

/** 全亮白色球体，飞行时仍可辨认轨迹。 */
public final class SkyFlareRenderer extends EntityRenderer<SkyFlareEntity> {
    private static final ResourceLocation WHITE = SRE.id("textures/block/white.png");
    private static final int RINGS = 10, SIDES = 16;
    private static final Vector3f[][] SPHERE = new Vector3f[RINGS + 1][SIDES + 1];

    static {
        for (int i = 0; i <= RINGS; i++) {
            double phi = Math.PI * i / RINGS;
            for (int j = 0; j <= SIDES; j++) {
                double theta = 2 * Math.PI * j / SIDES;
                SPHERE[i][j] = new Vector3f((float) (Math.sin(phi) * Math.cos(theta)),
                        (float) Math.cos(phi), (float) (Math.sin(phi) * Math.sin(theta)));
            }
        }
    }

    public SkyFlareRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SkyFlareEntity entity, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        for (int i = 0; i < RINGS; i++) {
            for (int j = 0; j < SIDES; j++) {
                vertex(vertices, poses.last(), SPHERE[i][j]);
                vertex(vertices, poses.last(), SPHERE[i][j + 1]);
                vertex(vertices, poses.last(), SPHERE[i + 1][j + 1]);
                vertex(vertices, poses.last(), SPHERE[i + 1][j]);
            }
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vector3f v) {
        out.addVertex(pose.pose(), v.x * 0.3F, v.y * 0.3F, v.z * 0.3F)
                .setColor(0xFFFFFFFF).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, v.x, v.y, v.z);
    }

    @Override
    public ResourceLocation getTextureLocation(SkyFlareEntity entity) {
        return WHITE;
    }
}
