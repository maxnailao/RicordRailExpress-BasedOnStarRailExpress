package net.exmo.sre.loading;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontEdging;
import io.github.humbleui.skija.FontMgr;
import io.github.humbleui.skija.FontVariation;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Pixmap;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.skija.Typeface;
import io.github.humbleui.types.Rect;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.BufferUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL32C.*;

public final class TitleTypographyAssets {
    private static final int OVERSAMPLE = 3;
    private static final int CACHE_LIMIT = 128;
    private static final LinkedHashMap<Label, Raster> CACHE = new LinkedHashMap<>(32, 0.75F, true);
    private static final Label BULLETIN = new Label("", 9, false);
    private static Typeface regular, bold, display;
    private static long nextId;
    private static volatile boolean dirty;
    private static boolean attempted;

    private TitleTypographyAssets() { }

    public static void registerReloadHook() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() { return SRE.id("title_typography"); }

            @Override
            public void onResourceManagerReload(ResourceManager manager) { dirty = true; }
        });
    }

    static void draw(GuiGraphics graphics, String input, int anchor, int top, int size,
                     int maxWidth, int color, boolean centered, boolean headline) {
        if (input.isBlank() || maxWidth <= 0 || (color >>> 24) < 5) return;
        String text = ChatFormatting.stripFormatting(input);
        Minecraft client = Minecraft.getInstance();
        if (dirty) invalidate(client);
        if (!attempted) prepare(client);
        if (regular != null || display != null || bold != null) {
            try {
                Label label = new Label(text, Math.max(5, size), headline);
                Raster raster = CACHE.get(label);
                if (raster == null) {
                    raster = bake(client, label);
                    if (raster != null) cache(client, label, raster);
                }
                if (raster != null) {
                    int width = Math.min(maxWidth, Math.max(1, Math.round(raster.width / (float) OVERSAMPLE)));
                    int height = Math.max(1, Math.round((float) raster.height * width / raster.width));
                    blit(graphics, raster, centered ? anchor - width / 2 : anchor, top + (size - height) / 2,
                            width, height, color);
                    return;
                }
            } catch (RuntimeException | LinkageError error) {
                LogUtils.getLogger().warn("Unable to bake title typography", error);
                invalidate(client);
                attempted = true;
            }
        }
        float scale = Math.min(size / 9F, maxWidth / (float) Math.max(1, client.font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(centered ? anchor - client.font.width(text) * scale / 2 : anchor,
                top + (size - 9 * scale) / 2, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(client.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    static void bulletinIcon(GuiGraphics graphics, int x, int y, int color) {
        if (regular != null || display != null) {
            try {
                Raster raster = CACHE.get(BULLETIN);
                if (raster == null) {
                    Minecraft client = Minecraft.getInstance();
                    raster = bakeRaster(client, 27, 27, canvas -> {
                        try (Paint paint = new Paint().setColor(0xFFFFFFFF)) {
                            canvas.drawRect(Rect.makeLTRB(0, 0, 27, 3), paint);
                            canvas.drawRect(Rect.makeLTRB(0, 24, 27, 27), paint);
                            canvas.drawRect(Rect.makeLTRB(0, 3, 3, 24), paint);
                            canvas.drawRect(Rect.makeLTRB(24, 3, 27, 24), paint);
                            canvas.drawRect(Rect.makeLTRB(6, 9, 21, 12), paint);
                            canvas.drawRect(Rect.makeLTRB(6, 15, 18, 18), paint);
                        }
                    });
                    if (raster != null) cache(client, BULLETIN, raster);
                }
                if (raster != null) {
                    blit(graphics, raster, x, y, 9, 9, color);
                    return;
                }
            } catch (RuntimeException | LinkageError error) {
                invalidate(Minecraft.getInstance());
                attempted = true;
            }
        }
        graphics.renderOutline(x, y, 9, 9, color);
        graphics.fill(x + 2, y + 3, x + 7, y + 4, color);
        graphics.fill(x + 2, y + 5, x + 6, y + 6, color);
    }

    private static void cache(Minecraft client, Label key, Raster raster) {
        CACHE.put(key, raster);
        if (CACHE.size() > CACHE_LIMIT) client.getTextureManager().release(CACHE.pollFirstEntry().getValue().id);
    }

    private static void blit(GuiGraphics graphics, Raster raster, int x, int y, int width, int height, int color) {
        float[] previous = RenderSystem.getShaderColor().clone();
        boolean blend = glIsEnabled(GL_BLEND);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                (color & 255) / 255F, (color >>> 24) / 255F);
        try {
            graphics.blit(raster.id, x, y, width, height, 0F, 0F, raster.width, raster.height, raster.width, raster.height);
        } finally {
            graphics.setColor(previous[0], previous[1], previous[2], previous[3]);
            GlStateManager._blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            if (!blend) RenderSystem.disableBlend();
        }
    }

    private static void prepare(Minecraft client) {
        attempted = true;
        try (Typeface variable = load(client, "notosanssc.ttf")) {
            if (variable != null) {
                regular = variable.makeClone(new FontVariation("wght", 510));
                bold = variable.makeClone(new FontVariation("wght", 740));
            }
            display = load(client, "rajdhani-semibold.ttf");
        } catch (IOException | RuntimeException | LinkageError error) {
            LogUtils.getLogger().warn("Title fonts unavailable; using available typography", error);
        }
    }

    private static Typeface load(Minecraft client, String name) throws IOException {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("endfieldcraft", "fonts/" + name);
        var resource = client.getResourceManager().getResource(id);
        try (InputStream stream = resource.isPresent() ? resource.get().open()
                : TitleTypographyAssets.class.getResourceAsStream("/assets/endfieldcraft/fonts/" + name)) {
            if (stream == null) return null;
            try (Data data = Data.makeFromBytes(stream.readAllBytes())) {
                return FontMgr.getDefault().makeFromData(data);
            }
        }
    }

    private static Raster bake(Minecraft client, Label label) {
        Typeface face = label.headline ? (label.text.chars().allMatch(character -> character < 128) && display != null ? display : bold) : regular;
        if (face == null) face = regular;
        if (face == null) return null;
        try (Font font = new Font(face, label.size * OVERSAMPLE).setEdging(FontEdging.ANTI_ALIAS).setSubpixel(true);
             Paint paint = new Paint().setColor(0xFFFFFFFF).setAntiAlias(true)) {
            for (short glyph : font.getStringGlyphs(label.text)) if (glyph == 0) return null;
            var bounds = font.measureText(label.text);
            int width = Math.max(1, (int) Math.ceil(bounds.getWidth()) + 6);
            int height = Math.max(1, (int) Math.ceil(bounds.getHeight()) + 4);
            if (width > 4096 || height > 256) return null;
            return bakeRaster(client, width, height, canvas ->
                    canvas.drawString(label.text, 3 - bounds.getLeft(), 2 - bounds.getTop(), font, paint));
        }
    }

    private static Raster bakeRaster(Minecraft client, int width, int height, Consumer<Canvas> painter) {
        ImageInfo info = new ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL);
        var raster = BufferUtils.createByteBuffer(width * height * 4);
        try (Surface surface = Surface.makeRasterN32Premul(width, height);
             Pixmap pixmap = Pixmap.make(info, raster, width * 4)) {
            surface.getCanvas().clear(0);
            painter.accept(surface.getCanvas());
            if (!surface.readPixels(pixmap, 0, 0)) return null;
            NativeImage image = new NativeImage(width, height, true);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int alpha = raster.get((y * width + x) * 4 + 3) & 255;
                    image.setPixelRGBA(x, y, (alpha << 24) | 0xFFFFFF);
                }
            }
            ResourceLocation id = SRE.id("title_typography/" + nextId++);
            DynamicTexture texture = new DynamicTexture(image);
            texture.setFilter(true, false);
            client.getTextureManager().register(id, texture);
            return new Raster(id, width, height);
        }
    }

    private static void invalidate(Minecraft client) {
        dirty = false;
        attempted = false;
        CACHE.values().forEach(raster -> client.getTextureManager().release(raster.id));
        CACHE.clear();
        if (display != null) display.close();
        if (bold != null) bold.close();
        if (regular != null) regular.close();
        regular = bold = display = null;
    }

    private record Label(String text, int size, boolean headline) { }
    private record Raster(ResourceLocation id, int width, int height) { }
}
