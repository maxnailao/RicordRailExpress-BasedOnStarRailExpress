package io.wifi.starrailexpress.client.sticker;

import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import io.wifi.starrailexpress.client.model.GeneralModel;
import net.minecraft.client.resources.model.BakedModel;

@Environment(EnvType.CLIENT)
public final class StickerItemRenderer {
    private StickerItemRenderer() {}

    /** 原物品渲染已退出自己的矩阵栈。在同一父矩阵上重建模型变换，且只居中一次。 */
    public static void render(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poses,
            MultiBufferSource buffers, int light, int overlay, BakedModel model) {
        var placements = StickerHelper.get(stack);
        if (placements.isEmpty() || !StickerHelper.isStickerable(stack)) return;
        poses.pushPose();
        try {
            model.getTransforms().getTransform(context).apply(leftHand, poses);
            poses.translate(-0.5F, -0.5F, -0.5F);
            PoseStack.Pose pose = poses.last();
            var depth = GeneralModel.currentStickerDepth();
            for (int i = 0; i < placements.size(); i++) {
                StickerPlacement placement = placements.get(i);
                ResourceLocation texture = StickerCatalog.texture(placement.id());
                if (texture == null) continue;
                VertexConsumer consumer = buffers.getBuffer(StickerRenderTypes.sticker(texture));
                float offset = 0.002F + i * 0.0005F;
                if (placement.surface() != null && depth.mesh() != null) {
                    var anchor = depth.mesh().point(placement);
                    poses.pushPose();
                    try {
                        poses.translate(anchor.x, anchor.y, anchor.z);
                        poses.mulPose(StickerMesh.orientation(placement));
                        emitSticker(consumer, poses.last(), placement, offset, 1.0F, light, overlay, 0, 0);
                    } finally {
                        poses.popPose();
                    }
                    continue;
                }
                // 两面固定在模型空间。透视下法线的 Z 分量不能判断偏离屏幕中心的道具朝向。
                emitSticker(consumer, pose, placement, depth.front() + offset, 1.0F, light, overlay);
                emitSticker(consumer, pose, placement, depth.back() - offset, -1.0F, light, overlay);
            }
        } finally {
            poses.popPose();
        }
    }

    private static void emitSticker(VertexConsumer consumer, PoseStack.Pose pose, StickerPlacement placement,
            float z, float normalZ, int light, int overlay) {
        emitSticker(consumer, pose, placement, z, normalZ, light, overlay, placement.x(), placement.y());
    }

    private static void emitSticker(VertexConsumer consumer, PoseStack.Pose pose, StickerPlacement placement,
            float z, float normalZ, int light, int overlay, float x, float y) {
        float half = placement.size() * 0.5F;
        float radians = placement.rotation() * Mth.DEG_TO_RAD;
        float cos = Mth.cos(radians);
        float sin = Mth.sin(radians);
        // 背面反转顶点顺序，保持每个角的 UV 不变，避免透过透明区域看到另一张贴纸。
        for (int i = 0; i < 4; i++) {
            int corner = normalZ > 0 ? i : 3 - i;
            float u = corner == 1 || corner == 2 ? 1.0F : 0.0F;
            float v = corner < 2 ? 1.0F : 0.0F;
            emitVertex(consumer, pose, x, y, z, cos, sin,
                    u == 0 ? -half : half, v == 0 ? half : -half, u, v, normalZ, light, overlay);
        }
    }

    /**
     * 一张贴纸的一个角。
     *
     * @param dx/dy 角点在贴纸本地坐标里的偏移（-half..half）
     * @param u/v   贴图坐标
     */
    private static void emitVertex(VertexConsumer consumer, PoseStack.Pose pose, float centerX, float centerY,
            float centerZ, float cos, float sin, float dx, float dy, float u, float v, float normalZ, int light,
            int overlay) {
        // 旋转：right=(cos,sin)，up=(-sin,cos)
        float x = centerX + cos * dx - sin * dy;
        float y = centerY + sin * dx + cos * dy;
        consumer.addVertex(pose, x, y, centerZ)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0.0F, 0.0F, normalZ);
    }
}
