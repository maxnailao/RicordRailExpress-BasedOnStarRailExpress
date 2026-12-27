package net.exmo.sre.loading;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Pixmap;
import io.github.humbleui.skija.Surface;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.mixin.client.texture.NativeImageAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL12C.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_T;

record CinemaTexture(ResourceLocation id, int width, int height, CinemaLayer layer) {
    static CinemaTexture bake(Minecraft client, String name, int width, int height, Consumer<Canvas> painter) {
        var info = new ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL);
        var image = new NativeImage(width, height, false);
        DynamicTexture texture = null;
        try {
            long nativePtr = ((NativeImageAccessor) (Object) image).sre$getPixels();
            ByteBuffer direct = MemoryUtil.memByteBuffer(nativePtr, width * height * 4)
                    .order(ByteOrder.LITTLE_ENDIAN);
            try (Surface surface = Surface.makeRasterN32Premul(width, height);
                 Pixmap pixmap = Pixmap.make(info, direct, width * 4)) {
                Canvas canvas = surface.getCanvas();
                canvas.clear(0);
                painter.accept(canvas);
                if (!surface.readPixels(pixmap, 0, 0)) {
                    throw new IllegalStateException("Cannot read cinema sprite " + name);
                }
            }
            ResourceLocation id = SRE.id("cinema/" + name);
            texture = new DynamicTexture(image);
            texture.bind();
            texture.setFilter(true, false);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            client.getTextureManager().register(id, texture);
            return new CinemaTexture(id, width, height, new CinemaLayer(id));
        } catch (RuntimeException | Error error) {
            if (texture == null) image.close();
            else texture.close();
            throw error;
        }
    }

    void draw(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        draw(graphics, x, y, w, h, color, false);
    }

    void draw(GuiGraphics graphics, int x, int y, int w, int h, int color, boolean mirrored) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        float u0 = mirrored ? 1.0F : 0.0F;
        float u1 = mirrored ? 0.0F : 1.0F;
        drawUv(graphics, x, y, x + w, y + h, u0, 0.0F, u1, 1.0F, color);
    }

    void drawUv(GuiGraphics graphics, float x0, float y0, float x1, float y1,
                float u0, float v0, float u1, float v1, int color) {
        if (x1 <= x0 || y1 <= y0 || (color >>> 24) == 0) return;
        VertexConsumer vc = graphics.bufferSource().getBuffer(layer);
        Matrix4f m = graphics.pose().last().pose();
        vc.addVertex(m, x0, y0, 0.0F).setUv(u0, v0).setColor(color);
        vc.addVertex(m, x0, y1, 0.0F).setUv(u0, v1).setColor(color);
        vc.addVertex(m, x1, y1, 0.0F).setUv(u1, v1).setColor(color);
        vc.addVertex(m, x1, y0, 0.0F).setUv(u1, v0).setColor(color);
    }

    /** 单次绑定同纹理，通过 UV 旋转在矩形四角批量写入 4 枚对称角花（零 Quaternionf 分配、零断批）。 */
    void drawFourRotatedCorners(GuiGraphics graphics, float x, float y, float w, float h,
                                float cornerSize, int color) {
        if (cornerSize <= 0.5F || (color >>> 24) == 0) return;
        VertexConsumer vc = graphics.bufferSource().getBuffer(layer);
        Matrix4f m = graphics.pose().last().pose();
        float xR = x + w;
        float yB = y + h;

        // Top-Left (0 deg)
        vc.addVertex(m, x, y, 0.0F).setUv(0.0F, 0.0F).setColor(color);
        vc.addVertex(m, x, y + cornerSize, 0.0F).setUv(0.0F, 1.0F).setColor(color);
        vc.addVertex(m, x + cornerSize, y + cornerSize, 0.0F).setUv(1.0F, 1.0F).setColor(color);
        vc.addVertex(m, x + cornerSize, y, 0.0F).setUv(1.0F, 0.0F).setColor(color);

        // Top-Right (90 deg CW)
        vc.addVertex(m, xR - cornerSize, y, 0.0F).setUv(0.0F, 1.0F).setColor(color);
        vc.addVertex(m, xR - cornerSize, y + cornerSize, 0.0F).setUv(1.0F, 1.0F).setColor(color);
        vc.addVertex(m, xR, y + cornerSize, 0.0F).setUv(1.0F, 0.0F).setColor(color);
        vc.addVertex(m, xR, y, 0.0F).setUv(0.0F, 0.0F).setColor(color);

        // Bottom-Right (180 deg)
        vc.addVertex(m, xR - cornerSize, yB - cornerSize, 0.0F).setUv(1.0F, 1.0F).setColor(color);
        vc.addVertex(m, xR - cornerSize, yB, 0.0F).setUv(1.0F, 0.0F).setColor(color);
        vc.addVertex(m, xR, yB, 0.0F).setUv(0.0F, 0.0F).setColor(color);
        vc.addVertex(m, xR, yB - cornerSize, 0.0F).setUv(0.0F, 1.0F).setColor(color);

        // Bottom-Left (270 deg CW)
        vc.addVertex(m, x, yB - cornerSize, 0.0F).setUv(1.0F, 0.0F).setColor(color);
        vc.addVertex(m, x, yB, 0.0F).setUv(0.0F, 0.0F).setColor(color);
        vc.addVertex(m, x + cornerSize, yB, 0.0F).setUv(0.0F, 1.0F).setColor(color);
        vc.addVertex(m, x + cornerSize, yB - cornerSize, 0.0F).setUv(1.0F, 1.0F).setColor(color);
    }

    void release(Minecraft client) {

        if (client != null) {
            client.getTextureManager().release(id);
        }
    }
}
