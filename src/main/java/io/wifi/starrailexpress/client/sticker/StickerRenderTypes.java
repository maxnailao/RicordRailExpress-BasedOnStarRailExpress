package io.wifi.starrailexpress.client.sticker;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * 贴纸专用的渲染层。
 *
 * <p>
 * 用 {@link RenderType#entityCutoutNoCullZOffset(ResourceLocation)}：
 * <ul>
 * <li><b>cutout</b>：PNG 的透明区域直接裁掉，贴纸是「镂空剪贴」的观感；</li>
 * <li><b>NoCull</b>：不剔除背面 —— 贴纸从背面看也不会整张消失（双面可见）；</li>
 * <li><b>ZOffset</b>：给贴纸加一点深度偏移，贴在物品正面上不会和表面 z-fighting 闪烁。</li>
 * </ul>
 *
 * <p>
 * 贴纸是<b>独立 PNG 纹理</b>（不进方块图集），每个 ID 一张，
 * 所以这里按纹理地址取渲染层即可；原版工厂方法本身带缓存，不用再包一层 Map。
 */
@Environment(EnvType.CLIENT)
public final class StickerRenderTypes {

    private StickerRenderTypes() {
    }

    public static RenderType sticker(ResourceLocation texture) {
        return RenderType.entityCutoutNoCullZOffset(texture);
    }
}
