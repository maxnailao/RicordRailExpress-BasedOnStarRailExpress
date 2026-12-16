package io.wifi.starrailexpress.client.sticker;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 正反两张贴纸各自朝外，使用背面剔除。深度偏移在模型空间内完成。 */
@Environment(EnvType.CLIENT)
public final class StickerRenderTypes {

    private StickerRenderTypes() {
    }

    public static RenderType sticker(ResourceLocation texture) {
        return RenderType.entityCutout(texture);
    }
}
