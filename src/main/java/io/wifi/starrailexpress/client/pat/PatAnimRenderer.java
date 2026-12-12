package io.wifi.starrailexpress.client.pat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Iterator;
import java.util.Map;

/**
 * 头顶手部贴图渲染，效果参考 PatPat 1.3.1 的 PatFeatureRenderer：
 * 5 帧贴图、240ms、billboard 朝向相机、缩放 0.85。
 */
public final class PatAnimRenderer {
    private static final ResourceLocation TEXTURE = SRE.id("textures/pat/pat_hand.png");
    private static final RenderType LAYER = RenderType.entityCutoutNoCull(TEXTURE);

    private PatAnimRenderer() {
    }

    public static void render(WorldRenderContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || context.matrixStack() == null || context.consumers() == null) {
            return;
        }

        PoseStack poseStack = context.matrixStack();
        MultiBufferSource consumers = context.consumers();
        VertexConsumer vertices = consumers.getBuffer(LAYER);
        Vec3 camera = context.camera().getPosition();
        float tickDelta = 1.0F;
        boolean drew = false;

        Iterator<Map.Entry<Integer, Long>> iterator = PatAnimClient.startTimes().entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Long> entry = iterator.next();
            Entity entity = level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || living.isRemoved()) {
                iterator.remove();
                continue;
            }

            float progress = (Util.getMillis() - entry.getValue()) / (float) PatAnimClient.DURATION_MS;
            if (progress >= 1.0F) {
                iterator.remove();
                continue;
            }
            progress = Math.max(0.0F, progress);
            float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
            int frame = Mth.clamp((int) Math.floor(PatAnimClient.FRAME_COUNT * eased), 0,
                    PatAnimClient.FRAME_COUNT - 1);

            Vec3 pos = living.getPosition(tickDelta);
            // 与 PatPat 一致：手的高度取“目标身高 * 当前压缩比例 + 0.11”，
            // 而不是固定加一个大偏移；同时贴图 V 轴按 PatPat 的 v1=0/v2=1 映射。
            float range = PatAnimClient.PAT_WEIGHT / Math.max(0.1F, living.getBbHeight());
            float squash = 1.0F - range * (float) Math.sin(eased * Math.PI);
            float yOffset = living.getBbHeight() * squash + 0.11F;
            poseStack.pushPose();
            poseStack.translate(
                    pos.x - camera.x,
                    pos.y + yOffset - camera.y,
                    pos.z - camera.z);
            poseStack.mulPose(context.camera().rotation());
            poseStack.scale(0.85F, -0.85F, 0.85F);

            Matrix4f matrix = poseStack.last().pose();
            float u0 = frame / (float) PatAnimClient.FRAME_COUNT;
            float u1 = (frame + 1) / (float) PatAnimClient.FRAME_COUNT;
            vertex(vertices, matrix, -0.5F, -0.5F, u0, 0.0F);
            vertex(vertices, matrix, 0.5F, -0.5F, u1, 0.0F);
            vertex(vertices, matrix, 0.5F, 0.5F, u1, 1.0F);
            vertex(vertices, matrix, -0.5F, 0.5F, u0, 1.0F);

            poseStack.popPose();
            drew = true;
        }

        if (drew && consumers instanceof MultiBufferSource.BufferSource bufferSource) {
            bufferSource.endBatch(LAYER);
        }
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, float x, float y, float u, float v) {
        vertices.addVertex(matrix, x, y, 0.0F)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 0.0F, 1.0F);
    }
}
