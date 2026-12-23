package net.exmo.sre.loading;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Pixmap;
import io.github.humbleui.skija.Surface;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteOrder;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL32C.*;

record CinemaTexture(ResourceLocation id, int width, int height) {
    static CinemaTexture bake(Minecraft client, String name, int width, int height, Consumer<Canvas> painter) {
        var info = new ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL);
        var pixels = MemoryUtil.memAlloc(width * height * 4).order(ByteOrder.LITTLE_ENDIAN);
        try (Surface surface = Surface.makeRasterN32Premul(width, height);
             Pixmap pixmap = Pixmap.make(info, pixels, width * 4)) {
            Canvas canvas = surface.getCanvas();
            canvas.clear(0);
            painter.accept(canvas);
            if (!surface.readPixels(pixmap, 0, 0)) throw new IllegalStateException("Cannot read cinema sprite " + name);
            var rgba = pixels.asIntBuffer();
            var image = new NativeImage(width, height, false);
            for (int y = 0, index = 0; y < height; y++) {
                for (int x = 0; x < width; x++, index++) {
                    image.setPixelRGBA(x, y, rgba.get(index));
                }
            }
            ResourceLocation id = SRE.id("cinema/" + name);
            DynamicTexture texture = null;
            try {
                texture = new DynamicTexture(image);
                texture.setFilter(true, false);
                client.getTextureManager().register(id, texture);
            } catch (RuntimeException | LinkageError error) {
                if (texture == null) image.close();
                else texture.close();
                throw error;
            }
            return new CinemaTexture(id, width, height);
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    void draw(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        draw(graphics, x, y, w, h, color, false);
    }

    @SuppressWarnings("deprecation")
    void draw(GuiGraphics graphics, int x, int y, int w, int h, int color, boolean mirrored) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        // 先刷空 GuiGraphics 缓冲并关闭深度测试，避免 ModernUI 阴影文字(Z=+0.03)在同平面深度裁切穿洞
        graphics.flush();
        float[] rgba = RenderSystem.getShaderColor();
        float r = rgba[0], g = rgba[1], b = rgba[2], a = rgba[3];
        boolean blend = glIsEnabled(GL_BLEND);
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.defaultBlendFunc();
        graphics.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                (color & 255) / 255F, (color >>> 24) / 255F);
        try {
            graphics.blit(id, x, y, w, h, mirrored ? width : 0F, 0F, mirrored ? -width : width, height, width, height);
        } finally {
            graphics.setColor(r, g, b, a);
            GlStateManager._blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            if (!blend) RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest();
        }
    }

    void release(Minecraft client) {
        client.getTextureManager().release(id);
    }
}
