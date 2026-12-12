package io.wifi.starrailexpress.client.sticker;

import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 把贴纸画在道具的<b>朝向玩家那一面</b>上。
 *
 * <h2>画在哪</h2>
 * 在 {@code ItemRenderer.render} 的 {@code poseStack.popPose()} 之前插入：此刻 pose 已经做过
 * 物品展示变换与 {@code translate(-0.5,-0.5,-0.5)}，正好站在「顶点在 [0,1]³、居中的物品本地空间」里。
 * 贴纸平面放在模型最前面的 Z（2D 物品约 0.53125，3D 皮肤由
 * {@link io.wifi.starrailexpress.client.model.GeneralModel} 在烘焙时量出），再配合
 * Z-offset 渲染层，任何皮肤下都不会被模型盖住。
 *
 * <p>
 * 所有贴纸都画成<b>正对 +Z</b>的四边形 —— 在 GUI / 物品栏 / 工作台里 +Z 就是镜头方向；
 * 手持时武器模型的正面同样朝玩家，所以玩家永远看到贴纸的正面。渲染层关闭了背面剔除，
 * 从背后看也不会整张贴纸突然消失。
 *
 * <h2>编辑预览</h2>
 * 编辑界面需要在<b>不写物品组件</b>的前提下实时预览「还没保存」的贴纸，
 * 所以提供 {@link #beginPreview}/{@link #endPreview}：预览期间该 stack 的贴纸取自界面里的临时列表。
 * 预览只影响渲染，不会碰真实数据，也不会发包。
 */
@Environment(EnvType.CLIENT)
public final class StickerItemRenderer {

    /** 预览中的 stack（身份比较：界面传入的一定是玩家背包里的同一个对象）。 */
    @Nullable
    private static ItemStack previewStack;
    /** 预览中的贴纸列表。 */
    @Nullable
    private static List<StickerPlacement> previewStickers;

    private StickerItemRenderer() {
    }

    /** 开始预览某件道具 + 一组「未保存」的贴纸。 */
    public static void beginPreview(ItemStack stack, @Nullable List<StickerPlacement> stickers) {
        previewStack = stack;
        previewStickers = stickers == null ? List.of() : new ArrayList<>(stickers);
    }

    /** 结束预览（必须放在 try/finally 里调用，避免异常后污染别处的渲染）。 */
    public static void endPreview() {
        previewStack = null;
        previewStickers = null;
    }

    /** 当前该渲染哪些贴纸：预览命中就用临时列表，否则读物品组件。 */
    public static List<StickerPlacement> stickersFor(ItemStack stack) {
        if (stack != null && stack == previewStack && previewStickers != null) {
            return previewStickers;
        }
        return StickerHelper.get(stack);
    }

    /**
     * 物品渲染收尾阶段调用：把该 stack 的所有贴纸追加到当前 buffer。
     *
     * @param light   物品当前亮度（GUI 下是 0xF000F0）
     * @param overlay 物品 overlay（GUI / 正常物品是 {@link OverlayTexture#NO_OVERLAY}）
     */
    public static void render(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
            MultiBufferSource buffers, int light, int overlay) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        List<StickerPlacement> placements = stickersFor(stack);
        if (placements.isEmpty() || !StickerHelper.isStickerable(stack)) {
            return;
        }
        // 贴纸是贴在道具正面的「贴花」，用模型正面 Z 定位；Z-offset 渲染层保证不与表面 z-fighting
        float frontZ = io.wifi.starrailexpress.client.model.GeneralModel.peekStickerFrontZ();
        PoseStack.Pose pose = poseStack.last();
        for (StickerPlacement placement : placements) {
            ResourceLocation texture = StickerCatalog.texture(placement.id());
            if (texture == null) {
                continue;
            }
            VertexConsumer consumer = buffers.getBuffer(StickerRenderTypes.sticker(texture));
            emitSticker(consumer, pose, placement, frontZ, light, overlay);
        }
    }

    private static void emitSticker(VertexConsumer consumer, PoseStack.Pose pose, StickerPlacement placement,
            float frontZ, int light, int overlay) {
        float half = placement.size() * 0.5F;
        float radians = placement.rotation() * Mth.DEG_TO_RAD;
        float cos = Mth.cos(radians);
        float sin = Mth.sin(radians);
        // 模型坐标 [0,1] → 当前 pose 空间（已 translate(-0.5)）
        float centerX = placement.x() - 0.5F;
        float centerY = placement.y() - 0.5F;
        float centerZ = frontZ - 0.5F;

        // 左下 / 右下 / 右上 / 左上（从 +Z 看的逆时针），UV 的 V 轴与模型 Y 轴相反
        emitVertex(consumer, pose, centerX, centerY, centerZ, cos, sin, -half, -half, 0.0F, 1.0F, light,
                overlay);
        emitVertex(consumer, pose, centerX, centerY, centerZ, cos, sin, half, -half, 1.0F, 1.0F, light,
                overlay);
        emitVertex(consumer, pose, centerX, centerY, centerZ, cos, sin, half, half, 1.0F, 0.0F, light,
                overlay);
        emitVertex(consumer, pose, centerX, centerY, centerZ, cos, sin, -half, half, 0.0F, 0.0F, light,
                overlay);
    }

    /**
     * 一张贴纸的一个角。
     *
     * @param dx/dy 角点在贴纸本地坐标里的偏移（-half..half）
     * @param u/v   贴图坐标
     */
    private static void emitVertex(VertexConsumer consumer, PoseStack.Pose pose, float centerX, float centerY,
            float centerZ, float cos, float sin, float dx, float dy, float u, float v, int light,
            int overlay) {
        // 旋转：right=(cos,sin)，up=(-sin,cos)
        float x = centerX + cos * dx - sin * dy;
        float y = centerY + sin * dx + cos * dy;
        consumer.addVertex(pose, x, y, centerZ)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}
