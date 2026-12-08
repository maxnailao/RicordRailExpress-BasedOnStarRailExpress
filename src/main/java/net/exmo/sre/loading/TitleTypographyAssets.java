package net.exmo.sre.loading;

import com.mojang.logging.LogUtils;
import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontEdging;
import io.github.humbleui.skija.FontMgr;
import io.github.humbleui.skija.FontVariation;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Typeface;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;

public final class TitleTypographyAssets {
    private static final int OVERSAMPLE = 3;
    private static final int CACHE_LIMIT = 128;
    private static final LinkedHashMap<Label, CinemaTexture> CACHE = new LinkedHashMap<>(32, 0.75F, true);
    private static final HashSet<Label> MISSING = new HashSet<>();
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
            public void onResourceManagerReload(ResourceManager manager) {
                dirty = true;
                CinemaVectorAssets.invalidateOnRender();
            }
        });
    }

    static void draw(GuiGraphics graphics, String input, int anchor, int top, int size,
                     int maxWidth, int color, boolean centered, boolean headline) {
        draw(graphics, input, anchor, top, size, maxWidth, color, centered ? 0.5F : 0, headline, headline);
    }

    static void tracked(GuiGraphics graphics, String input, int anchor, int top, int size,
                        int maxWidth, int color, boolean centered) {
        draw(graphics, input, anchor, top, size, maxWidth, color, centered ? 0.5F : 0, true, true);
    }

    static void glint(GuiGraphics graphics, String text, int center, int top, int size,
                      int width, float sweep, float alpha) {
        int band = Math.max(5, size * 2 / 3);
        int position = Math.round(center + (sweep - 0.5F) * (width + size * 2));
        int step = Math.max(1, size / 12);
        for (int y = 0; y < size; y += step) {
            int x = position + (size / 2 - y) / 2;
            graphics.enableScissor(x - band, top + y, x + band, top + Math.min(size, y + step));
            try {
                tracked(graphics, text, center, top, size, width, TrainLoadingPresentation.tint(0xFFFFC46B, alpha * 0.5F), true);
            } finally {
                graphics.disableScissor();
            }
        }
    }

    static void right(GuiGraphics graphics, String input, int anchor, int top, int size, int maxWidth, int color) {
        draw(graphics, input, anchor, top, size, maxWidth, color, 1, false, false);
    }

    static void percentage(GuiGraphics graphics, int value, int center, int top, int size, int color) {
        String text = value + "%";
        int advance = Math.max(3, Math.round(size * 0.56F));
        int start = center - (text.length() - 1) * advance / 2;
        for (int i = 0; i < text.length(); i++) {
            draw(graphics, String.valueOf(text.charAt(i)), start + i * advance, top, size, advance, color, true, true);
        }
    }

    private static void draw(GuiGraphics graphics, String input, int anchor, int top, int size, int maxWidth,
                             int color, float alignment, boolean headline, boolean tracked) {
        if (input.isBlank() || maxWidth <= 0 || (color >>> 24) < 5) return;
        String text = ChatFormatting.stripFormatting(input);
        if (text == null || text.isBlank()) return;
        Minecraft client = Minecraft.getInstance();
        refresh(client);
        if (regular != null || display != null || bold != null) {
            try {
                Label label = new Label(text, Math.max(5, size), headline, tracked);
                CinemaTexture raster = CACHE.get(label);
                if (raster == null && !MISSING.contains(label)) {
                    raster = bake(client, label);
                    if (raster == null) {
                        if (MISSING.size() >= CACHE_LIMIT) MISSING.clear();
                        MISSING.add(label);
                    } else {
                        CACHE.put(label, raster);
                        if (CACHE.size() > CACHE_LIMIT) CACHE.pollFirstEntry().getValue().release(client);
                    }
                }
                if (raster != null) {
                    int width = Math.min(maxWidth, Math.max(1, Math.round(raster.width() / (float) OVERSAMPLE)));
                    int height = Math.max(1, Math.round((float) raster.height() * width / raster.width()));
                    raster.draw(graphics, anchor - Math.round(width * alignment), top + (size - height) / 2,
                            width, height, color);
                    return;
                }
            } catch (RuntimeException | LinkageError error) {
                LogUtils.getLogger().warn("Unable to bake title typography", error);
                invalidate(client);
                attempted = true;
            }
        }
        int width = client.font.width(text);
        float scale = Math.min(size / 9F, maxWidth / (float) Math.max(1, width));
        graphics.pose().pushPose();
        graphics.pose().translate(anchor - width * scale * alignment, top + (size - 9 * scale) / 2, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(client.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static void refresh(Minecraft client) {
        if (dirty) invalidate(client);
        if (attempted) return;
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

    private static CinemaTexture bake(Minecraft client, Label label) {
        Typeface face = label.headline && label.text.chars().allMatch(character -> character < 128) ? display
                : label.headline ? bold : regular;
        if (face == null) face = regular;
        if (face == null) return null;
        try (Font font = new Font(face, label.size * OVERSAMPLE).setEdging(FontEdging.ANTI_ALIAS).setSubpixel(true);
             Paint paint = new Paint().setColor(0xFFFFFFFF).setAntiAlias(true)) {
            for (short glyph : font.getStringGlyphs(label.text)) if (glyph == 0) return null;
            var bounds = font.measureText(label.text);
            String[] parts = label.tracked ? label.text.codePoints().mapToObj(Character::toString).toArray(String[]::new)
                    : new String[]{label.text};
            float[] positions = new float[parts.length];
            float advance = 0;
            for (int i = 0; i < parts.length; i++) {
                positions[i] = advance;
                advance += font.measureTextWidth(parts[i]) + label.size * OVERSAMPLE * 0.10F;
            }
            float right = positions[parts.length - 1] + font.measureText(parts[parts.length - 1]).getRight();
            int width = Math.max(1, (int) Math.ceil(right - bounds.getLeft()) + 6);
            int height = Math.max(1, (int) Math.ceil(bounds.getHeight()) + 4);
            if (width > 4096 || height > 256) return null;
            return CinemaTexture.bake(client, "text/" + nextId++, width, height, canvas -> {
                for (int i = 0; i < parts.length; i++) {
                    canvas.drawString(parts[i], positions[i] + 3 - bounds.getLeft(), 2 - bounds.getTop(), font, paint);
                }
            });
        }
    }

    private static void invalidate(Minecraft client) {
        dirty = false;
        attempted = false;
        CACHE.values().forEach(texture -> texture.release(client));
        CACHE.clear();
        MISSING.clear();
        if (display != null) display.close();
        if (bold != null) bold.close();
        if (regular != null) regular.close();
        regular = bold = display = null;
    }

    private record Label(String text, int size, boolean headline, boolean tracked) { }
}
