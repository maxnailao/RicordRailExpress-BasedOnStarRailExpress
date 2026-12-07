package net.exmo.sre.loading;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import io.github.humbleui.skija.BlendMode;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontEdging;
import io.github.humbleui.skija.FontMgr;
import io.github.humbleui.skija.FontStyle;
import io.github.humbleui.skija.FontVariation;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.PaintStrokeCap;
import io.github.humbleui.skija.PaintStrokeJoin;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.PathEffect;
import io.github.humbleui.skija.Pixmap;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.skija.Typeface;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * High-DPI Skija vector asset baker for the reworked "Midnight Cabin Window x Detective Desk"
 * title screen.
 * <p>
 * Bakes crisp anti-aliased fonts, vintage brass railway arch window frames, walnut detective
 * desk surface, four layered interactive desk props (First-Class Ticket, Route Pass, 3-layer
 * Confidential Dossier with sliding silhouette card, Railway Telegraph), and 7 brass rail
 * nameplate pills once into OpenGL {@link DynamicTexture}s, then renders at full frame rate
 * with zero per-frame CPU rasterization.
 */
@Environment(EnvType.CLIENT)
final class CabinDeskAssets implements AutoCloseable {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static CabinDeskAssets shared;
    private static boolean reloadRegistered;
    private static volatile boolean invalidateRequested;

    record BakedLayer(ResourceLocation id, DynamicTexture texture, int width, int height) {
    }

    private final Minecraft client;
    private final Typeface textRegular;
    private final Typeface textMedium;
    private final Typeface textBold;
    private final Typeface displayFace;
    private final Map<String, BakedLayer> layers = new HashMap<>();
    private String bakedSignature = "";
    private boolean closed;

    private CabinDeskAssets(Minecraft client) {
        this.client = client;
        Typeface loadedReg = null;
        Typeface loadedMed = null;
        Typeface loadedBold = null;
        Typeface loadedDisplay = null;
        try (Typeface variable = loadTypeface(client, "endfieldcraft", "fonts/notosanssc.ttf")) {
            if (variable != null) {
                loadedReg = variable.makeClone(new FontVariation("wght", 450));
                loadedMed = variable.makeClone(new FontVariation("wght", 580));
                loadedBold = variable.makeClone(new FontVariation("wght", 760));
            }
        } catch (Throwable t) {
            LOGGER.warn("[SRE] Falling back to default text typeface for title cabin UI", t);
        }
        try {
            loadedDisplay = loadTypeface(client, "endfieldcraft", "fonts/rajdhani-semibold.ttf");
        } catch (Throwable t) {
            LOGGER.warn("[SRE] Falling back to default display typeface for title cabin UI", t);
        }
        this.textRegular = loadedReg != null ? loadedReg : FontMgr.getDefault().matchFamilyStyle(null, FontStyle.NORMAL);
        this.textMedium = loadedMed != null ? loadedMed : FontMgr.getDefault().matchFamilyStyle(null, FontStyle.NORMAL);
        this.textBold = loadedBold != null ? loadedBold : FontMgr.getDefault().matchFamilyStyle(null, FontStyle.BOLD);
        this.displayFace = loadedDisplay != null ? loadedDisplay : FontMgr.getDefault().matchFamilyStyle(null, FontStyle.BOLD);
    }

    static CabinDeskAssets acquire(Minecraft client) {
        registerReloadHook();
        if (invalidateRequested) {
            releaseShared();
            invalidateRequested = false;
        }
        if (shared == null || shared.closed) {
            shared = new CabinDeskAssets(client);
        }
        return shared;
    }

    static void releaseShared() {
        if (shared != null) {
            shared.close();
            shared = null;
        }
    }

    private static void registerReloadHook() {
        if (reloadRegistered) {
            return;
        }
        reloadRegistered = true;
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return ResourceLocation.fromNamespaceAndPath("starrailexpress", "cabin_desk_assets");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager manager) {
                        invalidateRequested = true;
                    }
                });
    }

    private static Typeface loadTypeface(Minecraft client, String namespace, String path) {
        try {
            Optional<Resource> res = client.getResourceManager()
                    .getResource(ResourceLocation.fromNamespaceAndPath(namespace, path));
            if (res.isEmpty()) {
                return null;
            }
            try (var in = res.get().open(); Data data = Data.makeFromBytes(in.readAllBytes())) {
                return FontMgr.getDefault().makeFromData(data);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Ensures all localized textures match current language/labels; rebuilds only when labels change.
     */
    void ensureBaked(String signature,
                     String badge, String brand, String subtitle,
                     String continueTitle, String continueSubtitle,
                     String multiplayerLabel, String singleplayerLabel,
                     String rolesLabel, String bulletinLabel,
                     String[] pillKeys, String[] pillLabels, boolean[] pillActive) {
        if (signature.equals(bakedSignature) && !layers.isEmpty()) {
            return;
        }
        releaseLayers();
        bakedSignature = signature;

        bake("cabin_frame", 1280, 720, this::paintCabinFrame);
        bake("desk_surface", 1280, 460, this::paintDeskSurface);
        bake("cover_brand", 980, 270, c -> paintCoverBrand(c, 980, 270, badge, brand, subtitle));
        bake("cover_prompt", 680, 124, c -> paintCoverPrompt(c, 680, 124, continueTitle, continueSubtitle));
        bake("hud_brand", 560, 118, c -> paintHudBrand(c, 560, 118, badge, brand));

        bake("prop_ticket", 540, 276, c -> paintFirstClassTicket(c, 540, 276, multiplayerLabel));
        bake("prop_mappass", 480, 286, c -> paintRoutePass(c, 480, 286, singleplayerLabel));
        bake("prop_dossier_back", 440, 320, c -> paintDossierBack(c, 440, 320));
        bake("prop_dossier_card", 330, 236, c -> paintDossierCard(c, 330, 236));
        bake("prop_dossier_front", 440, 320, c -> paintDossierFront(c, 440, 320, rolesLabel));
        bake("prop_telegram", 420, 294, c -> paintTelegram(c, 420, 294, bulletinLabel));

        for (int i = 0; i < pillKeys.length; i++) {
            final String key = pillKeys[i];
            final String label = pillLabels[i];
            final boolean active = pillActive[i];
            bake("pill_" + key, 256, 72, c -> paintBrassPill(c, 256, 72, key, label, active));
        }
    }

    BakedLayer get(String key) {
        return layers.get(key);
    }

    private void bake(String key, int width, int height, Consumer<Canvas> painter) {
        ImageInfo info = new ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL);
        ByteBuffer raster = ByteBuffer.allocateDirect(width * height * 4);
        try (Surface surface = Surface.makeRaster(info);
             Pixmap pixmap = Pixmap.make(info, raster, width * 4)) {
            Canvas canvas = surface.getCanvas();
            canvas.clear(0);
            painter.accept(canvas);
            if (!surface.readPixels(pixmap, 0, 0)) {
                throw new IllegalStateException("Failed to read Skija surface: " + key);
            }
            NativeImage image = new NativeImage(width, height, true);
            raster.rewind();
            byte[] bytes = new byte[width * height * 4];
            raster.get(bytes);
            int idx = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int r = bytes[idx++] & 0xFF;
                    int g = bytes[idx++] & 0xFF;
                    int b = bytes[idx++] & 0xFF;
                    int a = bytes[idx++] & 0xFF;
                    image.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
                }
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                    "starrailexpress", "cabin_title/" + key);
            DynamicTexture texture = new DynamicTexture(image);
            texture.setFilter(true, false);
            client.getTextureManager().register(id, texture);
            layers.put(key, new BakedLayer(id, texture, width, height));
        }
    }

    // =========================================================================
    // 1. Vintage Train Cabin Interior Frame & Arched Brass Window (1280 x 720)
    // =========================================================================

    private void paintCabinFrame(Canvas c) {
        float w = 1280, h = 720;
        float winL = 136, winR = w - 136, winT = 56, winB = 648;
        float archR = 72;

        // Mahogany wood wall base
        try (Paint p = aaFill();
             Shader s = Shader.makeLinearGradient(0, 0, 0, h,
                     new int[]{0xFF160E0A, 0xFF231610, 0xFF1A100B, 0xFF120B08},
                     new float[]{0.0F, 0.35F, 0.78F, 1.0F})) {
            p.setShader(s);
            c.drawRect(Rect.makeXYWH(0, 0, w, h), p);
        }

        // Subtle vertical wood paneling grooves on left & right walls
        try (Paint p = aaStroke(0x400A0503, 2.0F); Paint hl = aaStroke(0x16B3834E, 1.2F)) {
            for (float x = 22; x < winL - 12; x += 26) {
                c.drawLine(x, 0, x, h, p);
                c.drawLine(x + 2, 0, x + 2, h, hl);
            }
            for (float x = winR + 22; x < w - 8; x += 26) {
                c.drawLine(x, 0, x, h, p);
                c.drawLine(x + 2, 0, x + 2, h, hl);
            }
        }

        // Top crown molding trim
        try (Paint p = aaFill();
             Shader s = Shader.makeLinearGradient(0, 0, 0, 38,
                     new int[]{0xFF2D1D14, 0xFF160D09}, null)) {
            p.setShader(s);
            c.drawRect(Rect.makeXYWH(0, 0, w, 34), p);
        }
        try (Paint p = aaFill(0xAA8C6933)) {
            c.drawRect(Rect.makeXYWH(0, 33, w, 2.5F), p);
        }

        // Window opening path (arched top corners, flat bottom sill)
        try (Path winPath = buildArchedWindowPath(winL, winT, winR, winB, archR)) {
            // Cut clear transparent hole for exterior blizzard view
            try (Paint clear = new Paint().setAntiAlias(true).setBlendMode(BlendMode.CLEAR)) {
                c.drawPath(winPath, clear);
            }

            // Frosty condensation corners & subtle diagonal glass reflection INSIDE window
            int saved = c.save();
            c.clipPath(winPath, true);

            // Diagonal soft glass glare bands
            try (Paint glare = aaFill();
                 Shader s = Shader.makeLinearGradient(winL + 120, winT, winL + 520, winB,
                         new int[]{0x00FFFFFF, 0x0CDAE8FF, 0x00FFFFFF, 0x08FFE2B0, 0x00FFFFFF},
                         new float[]{0.0F, 0.24F, 0.42F, 0.72F, 1.0F})) {
                glare.setShader(s);
                c.drawRect(Rect.makeXYWH(winL, winT, winR - winL, winB - winT), glare);
            }

            // Frost mist along bottom-left & top-right corners of the window pane
            drawRadialWash(c, winL + 30, winT + 28, 200, 0x26BFD9FF, 0x00BFD9FF);
            drawRadialWash(c, winR - 30, winT + 28, 200, 0x24BFD9FF, 0x00BFD9FF);
            drawRadialWash(c, winL + 40, winB - 18, 220, 0x2ABFD9FF, 0x00BFD9FF);
            drawRadialWash(c, winR - 40, winB - 18, 220, 0x2ABFD9FF, 0x00BFD9FF);

            // Inner dark recessed frame bevel shadow
            try (Paint innerShadow = aaStroke(0xBB070506, 14.0F)) {
                c.drawPath(winPath, innerShadow);
            }
            c.restoreToCount(saved);

            // Outer recessed wood surround
            try (Paint woodRim = aaStroke(0xFF3A2519, 14.0F)) {
                c.drawPath(winPath, woodRim);
            }
            // Ornate double brass window frame
            try (Paint brassOuter = aaStroke(0xFF9F7A38, 6.0F);
                 Shader bs = Shader.makeLinearGradient(winL, winT, winR, winB,
                         new int[]{0xFFE6BE6F, 0xFF8C692F, 0xFFF0CB80, 0xFF7D5C27}, null)) {
                brassOuter.setShader(bs);
                c.drawPath(winPath, brassOuter);
            }
            try (Paint brassInner = aaStroke(0xCCFFE3A4, 1.6F)) {
                c.drawPath(winPath, brassInner);
            }
        }

        // Rivets along left, right, and top brass frame
        try (Paint rivetDark = aaFill(0xFF3A2812); Paint rivetLight = aaFill(0xFFEBD08A)) {
            for (float y = winT + archR + 24; y < winB - 24; y += 56) {
                drawRivet(c, winL - 12, y, 3.6F, rivetDark, rivetLight);
                drawRivet(c, winR + 12, y, 3.6F, rivetDark, rivetLight);
            }
            for (float x = winL + archR + 36; x < winR - archR - 20; x += 84) {
                drawRivet(c, x, winT - 10, 3.4F, rivetDark, rivetLight);
            }
        }

        // Decorative brass sill bar at bottom of window
        try (Paint sill = aaFill();
             Shader s = Shader.makeLinearGradient(0, winB - 2, 0, winB + 32,
                     new int[]{0xFF4B3222, 0xFF2B1B12, 0xFF140C08}, null)) {
            sill.setShader(s);
            c.drawRect(Rect.makeXYWH(winL - 36, winB - 2, (winR - winL) + 72, 34), sill);
        }
        try (Paint trim = aaFill();
             Shader s = Shader.makeLinearGradient(winL - 30, 0, winR + 30, 0,
                     new int[]{0xFF785826, 0xFFEBC573, 0xFF9B7635, 0xFFEBC573, 0xFF785826}, null)) {
            trim.setShader(s);
            c.drawRect(Rect.makeXYWH(winL - 32, winB - 3, (winR - winL) + 64, 4.0F), trim);
        }

        // Left & right Art-Deco wall sconces (fixtures only; warm animated glow layered live in OpenGL)
        paintWallSconce(c, 66, 250);
        paintWallSconce(c, w - 66, 250);
    }

    private void paintWallSconce(Canvas c, float cx, float cy) {
        // Brass wall mounting plate
        try (Paint plate = aaFill();
             Shader s = Shader.makeLinearGradient(cx - 18, cy - 36, cx + 18, cy + 52,
                     new int[]{0xFFD9AE58, 0xFF6B4D21, 0xFFC49744}, null)) {
            plate.setShader(s);
            c.drawRRect(RRect.makeXYWH(cx - 15, cy - 12, 30, 68, 12), plate);
        }
        try (Paint border = aaStroke(0xAAFFE5A6, 1.4F)) {
            c.drawRRect(RRect.makeXYWH(cx - 15, cy - 12, 30, 68, 12), border);
        }
        // Frosted amber glass tulip shade
        try (PathBuilder pb = new PathBuilder();
             Path shade = pb.moveTo(cx - 14, cy - 42)
                     .lineTo(cx + 14, cy - 42)
                     .lineTo(cx + 22, cy - 6)
                     .lineTo(cx - 22, cy - 6)
                     .closePath()
                     .detach()) {
            try (Paint glass = aaFill();
                 Shader gs = Shader.makeLinearGradient(cx, cy - 42, cx, cy - 6,
                         new int[]{0xFFFFF4D1, 0xFFFFCA66, 0xFFD9872C}, null)) {
                glass.setShader(gs);
                c.drawPath(shade, glass);
            }
            try (Paint rim = aaStroke(0xFFD9AE58, 2.2F)) {
                c.drawPath(shade, rim);
            }
        }
        // Decorative brass finial below sconce
        try (Paint fin = aaFill(0xFFD8AB52)) {
            c.drawCircle(cx, cy + 62, 5.5F, fin);
        }
    }

    private Path buildArchedWindowPath(float l, float t, float r, float b, float arch) {
        try (PathBuilder p = new PathBuilder()) {
            return p.moveTo(l, b)
                    .lineTo(l, t + arch)
                    .quadTo(l, t, l + arch, t)
                    .lineTo(r - arch, t)
                    .quadTo(r, t, r, t + arch)
                    .lineTo(r, b)
                    .closePath()
                    .detach();
        }
    }

    // =========================================================================
    // 2. Vintage Walnut Detective Desk Surface (1280 x 460)
    // =========================================================================

    private void paintDeskSurface(Canvas c) {
        float w = 1280, h = 460;

        // Top ambient shadow strip where desk meets cabin wall
        try (Paint topShadow = aaFill();
             Shader s = Shader.makeLinearGradient(0, 0, 0, 26,
                     new int[]{0x00000000, 0xD8080504}, null)) {
            topShadow.setShader(s);
            c.drawRect(Rect.makeXYWH(0, 0, w, 26), topShadow);
        }

        // Rich dark walnut desktop body
        try (Paint wood = aaFill();
             Shader s = Shader.makeLinearGradient(0, 18, 0, h,
                     new int[]{0xFF2E1E14, 0xFF23160E, 0xFF19100A, 0xFF120B07},
                     new float[]{0.0F, 0.35F, 0.75F, 1.0F})) {
            wood.setShader(s);
            c.drawRect(Rect.makeXYWH(0, 18, w, h - 18), wood);
        }

        // Subtle horizontal walnut grain streaks
        try (Paint grain = aaFill()) {
            for (int i = 0; i < 36; i++) {
                float gy = 26 + i * 11.8F;
                int col = (i % 3 == 0) ? 0x16090402 : 0x0E7B5030;
                grain.setColor(col);
                c.drawRect(Rect.makeXYWH(0, gy, w, 2.5F + (i % 4)), grain);
            }
        }

        // Top bevel & inlaid brass rail edge along rear of desk
        try (Paint bevel = aaFill();
             Shader s = Shader.makeLinearGradient(0, 18, w, 18,
                     new int[]{0xFF5E431E, 0xFFD9AE5A, 0xFF916E32, 0xFFD9AE5A, 0xFF5E431E}, null)) {
            bevel.setShader(s);
            c.drawRect(Rect.makeXYWH(0, 18, w, 4.0F), bevel);
        }

        // Recessed dark-emerald / slate-leather detective blotter mat in center (perspective trapezoid)
        float matTopL = 108, matTopR = w - 108, matTopY = 44;
        float matBotL = 62, matBotR = w - 62, matBotY = h - 78;
        try (PathBuilder pb = new PathBuilder();
             Path mat = pb.moveTo(matTopL, matTopY)
                     .lineTo(matTopR, matTopY)
                     .lineTo(matBotR, matBotY)
                     .lineTo(matBotL, matBotY)
                     .closePath()
                     .detach()) {

            // Soft drop shadow beneath blotter mat
            try (Paint sh = aaStroke(0x99050302, 8.0F)) {
                c.drawPath(mat, sh);
            }
            try (Paint leather = aaFill();
                 Shader ls = Shader.makeLinearGradient(0, matTopY, 0, matBotY,
                         new int[]{0xFF18221D, 0xFF121A17, 0xFF0E1412}, null)) {
                leather.setShader(ls);
                c.drawPath(mat, leather);
            }
            // Gold-tooled border line & subtle stitched inner line
            try (Paint goldEdge = aaStroke(0x99B68D44, 2.2F)) {
                c.drawPath(mat, goldEdge);
            }
        }
        try (PathBuilder pb = new PathBuilder();
             Path stitch = pb.moveTo(matTopL + 12, matTopY + 10)
                     .lineTo(matTopR - 12, matTopY + 10)
                     .lineTo(matBotR - 14, matBotY - 10)
                     .lineTo(matBotL + 14, matBotY - 10)
                     .closePath()
                     .detach();
             Paint sp = aaStroke(0x45D9B468, 1.2F);
             PathEffect dash = PathEffect.makeDash(new float[]{6.0F, 5.0F}, 0.0F)) {
            sp.setPathEffect(dash);
            c.drawPath(stitch, sp);
        }

        // Decorative brass blotter corner caps
        try (Paint cap = aaFill(0xFFB58C43)) {
            drawCornerTriangle(c, matTopL, matTopY, 26, 22, cap);
            drawCornerTriangle(c, matTopR, matTopY, -26, 22, cap);
            drawCornerTriangle(c, matBotL, matBotY, 28, -22, cap);
            drawCornerTriangle(c, matBotR, matBotY, -28, -22, cap);
        }

        // Subtle decorative antique brass compass watermark etched onto center-left leather
        try (Paint etch = aaStroke(0x14E5C072, 1.4F)) {
            float rx = w * 0.50F, ry = (matTopY + matBotY) * 0.50F;
            c.drawCircle(rx, ry, 76, etch);
            c.drawCircle(rx, ry, 68, etch);
            c.drawLine(rx - 94, ry, rx + 94, ry, etch);
            c.drawLine(rx, ry - 94, rx, ry + 94, etch);
        }

        // Bottom recessed brass-trimmed tray strip for the 7 quick-access brass nameplates
        float barY = h - 66;
        try (Paint barBg = aaFill();
             Shader bs = Shader.makeLinearGradient(0, barY, 0, h,
                     new int[]{0xE8130D09, 0xF50B0705}, null)) {
            barBg.setShader(bs);
            c.drawRect(Rect.makeXYWH(0, barY, w, h - barY), barBg);
        }
        try (Paint barRule = aaFill();
             Shader rs = Shader.makeLinearGradient(40, 0, w - 40, 0,
                     new int[]{0x00C49A48, 0x88D9AE59, 0xAAD9AE59, 0x88D9AE59, 0x00C49A48}, null)) {
            barRule.setShader(rs);
            c.drawRect(Rect.makeXYWH(40, barY, w - 80, 1.6F), barRule);
        }
    }

    private void drawCornerTriangle(Canvas c, float x, float y, float dx, float dy, Paint p) {
        try (PathBuilder pb = new PathBuilder();
             Path tri = pb.moveTo(x, y).lineTo(x + dx, y).lineTo(x, y + dy).closePath().detach()) {
            c.drawPath(tri, p);
        }
    }

    // =========================================================================
    // 3. Cover Brand, Prompt, & Seated HUD Brand
    // =========================================================================

    private void paintCoverBrand(Canvas c, float w, float h, String badge, String brand, String subtitle) {
        float cx = w * 0.5F;

        // Soft dark vignette halo behind title for crystal legibility against snowstorm
        drawRadialWash(c, cx, h * 0.52F, w * 0.48F, 0x99060810, 0x00060810);

        // Top brass route badge pill
        try (Font bf = font(textMedium, 20.0F)) {
            float bw = Math.min(w - 80, bf.measureTextWidth(badge) + 52);
            float bx = cx - bw * 0.5F, by = 18;
            try (Paint bg = aaFill(0xC814100E); Paint rim = aaStroke(0xCCD4A84E, 1.6F)) {
                c.drawRRect(RRect.makeXYWH(bx, by, bw, 36, 18), bg);
                c.drawRRect(RRect.makeXYWH(bx, by, bw, 36, 18), rim);
            }
            drawCenteredText(c, badge, cx, by + 18, bf, 0xFFF2CF84);
        }

        // Giant embossed golden display brand title
        try (Font tf = fitFont(displayFace, brand, 78.0F, w - 64)) {
            // Drop shadow
            drawCenteredText(c, brand, cx + 2, 128 + 4, tf, 0xCC04050A);
            // Metallic vertical brass gradient fill
            Rect bounds = tf.measureText(brand);
            float tx = cx - (bounds.getLeft() + bounds.getRight()) * 0.5F;
            float ty = 128 - (bounds.getTop() + bounds.getBottom()) * 0.5F;
            try (Paint p = aaFill();
                 Shader gs = Shader.makeLinearGradient(0, 88, 0, 166,
                         new int[]{0xFFFFF5D4, 0xFFF0C66E, 0xFFC79236, 0xFFF3D28A},
                         new float[]{0.0F, 0.42F, 0.78F, 1.0F})) {
                p.setShader(gs);
                c.drawString(brand, tx, ty, tf, p);
            }
        }

        // Ornamental brass double-wing rule + center diamond
        float ruleY = 186;
        try (Paint line = aaFill();
             Shader ls = Shader.makeLinearGradient(cx - 290, ruleY, cx + 290, ruleY,
                     new int[]{0x00D9A84C, 0xDDD9A84C, 0xFFFFEAB4, 0xDDD9A84C, 0x00D9A84C}, null)) {
            line.setShader(ls);
            c.drawRect(Rect.makeXYWH(cx - 290, ruleY - 1.0F, 580, 2.2F), line);
        }
        drawSkijaDiamond(c, cx, ruleY, 8.5F, 0xFF1A1410);
        drawSkijaDiamond(c, cx, ruleY, 5.8F, 0xFFFFE49E);

        // Subtitle
        try (Font sf = fitFont(textMedium, subtitle, 22.0F, w - 120)) {
            drawCenteredText(c, subtitle, cx + 1, 224 + 2, sf, 0xAA05060B);
            drawCenteredText(c, subtitle, cx, 224, sf, 0xFFE6D5B8);
        }
    }

    private void paintCoverPrompt(Canvas c, float w, float h, String title, String sub) {
        float x = 20, y = 14, pw = w - 40, ph = h - 28;
        try (Path ticket = buildNotchedTicketPath(x, y, pw, ph, 10, 13)) {
            try (Paint bg = aaFill();
                 Shader gs = Shader.makeLinearGradient(0, y, 0, y + ph,
                         new int[]{0xD81A1410, 0xE6100C0A}, null)) {
                bg.setShader(gs);
                c.drawPath(ticket, bg);
            }
            try (Paint rim = aaStroke(0xCCD9AB52, 2.0F)) {
                c.drawPath(ticket, rim);
            }
        }
        // Left & right perforation dashed lines
        try (Paint dash = aaStroke(0x55D9AB52, 1.5F);
             PathEffect ef = PathEffect.makeDash(new float[]{5, 5}, 0)) {
            dash.setPathEffect(ef);
            c.drawLine(x + 44, y + 10, x + 44, y + ph - 10, dash);
            c.drawLine(x + pw - 44, y + 10, x + pw - 44, y + ph - 10, dash);
        }
        try (Font tf = fitFont(textBold, title, 25.0F, pw - 116);
             Font sf = fitFont(textRegular, sub, 16.5F, pw - 116)) {
            drawCenteredText(c, title, w * 0.5F, y + ph * 0.38F, tf, 0xFFF7DF9F);
            drawCenteredText(c, sub, w * 0.5F, y + ph * 0.74F, sf, 0xFFD0BFA3);
        }
    }

    private void paintHudBrand(Canvas c, float w, float h, String badge, String brand) {
        try (Font bf = fitFont(textMedium, badge, 15.5F, w - 32);
             Font tf = fitFont(displayFace, brand, 40.0F, w - 32)) {
            c.drawString(badge, 16, 26, bf, aaFill(0xFFD9AE58));
            c.drawString(brand, 17, 74, tf, aaFill(0xBB05060B));
            try (Paint p = aaFill();
                 Shader gs = Shader.makeLinearGradient(0, 36, 0, 82,
                         new int[]{0xFFFFF3CF, 0xFFEBC066, 0xFFC58F34}, null)) {
                p.setShader(gs);
                c.drawString(brand, 16, 72, tf, p);
            }
        }
        try (Paint rule = aaFill();
             Shader rs = Shader.makeLinearGradient(16, 0, w - 32, 0,
                     new int[]{0xFFEBC066, 0x99C79640, 0x00C79640}, null)) {
            rule.setShader(rs);
            c.drawRect(Rect.makeXYWH(16, 86, w - 48, 2.0F), rule);
        }
    }

    // =========================================================================
    // 4. Desk Prop 1: First-Class Gold Boarding Ticket (Multiplayer) — 540x276
    // =========================================================================

    private void paintFirstClassTicket(Canvas c, float w, float h, String label) {
        float x = 22, y = 20, tw = w - 44, th = h - 40;
        float stubW = 128;

        try (Path ticket = buildNotchedTicketPath(x, y, tw, th, 10, 18)) {
            int saved = c.save();
            c.clipPath(ticket, true);

            // Ivory vintage paper body
            try (Paint paper = aaFill();
                 Shader ps = Shader.makeLinearGradient(x, y, x + tw, y + th,
                         new int[]{0xFFF4EAD4, 0xFFE8D8B8, 0xFFDCC69E}, null)) {
                paper.setShader(ps);
                c.drawRect(Rect.makeXYWH(x, y, tw, th), paper);
            }
            // Left deep burgundy & brass stub panel
            try (Paint stub = aaFill();
                 Shader ss = Shader.makeLinearGradient(x, y, x + stubW, y + th,
                         new int[]{0xFF4A181D, 0xFF2B0E12}, null)) {
                stub.setShader(ss);
                c.drawRect(Rect.makeXYWH(x, y, stubW, th), stub);
            }
            // Subtle watermark stripes on paper
            try (Paint wm = aaStroke(0x148B6914, 1.5F)) {
                for (float wy = y + 18; wy < y + th - 10; wy += 16) {
                    c.drawLine(x + stubW + 14, wy, x + tw - 16, wy, wm);
                }
            }
            // Top & bottom gold bands on main ticket face
            try (Paint band = aaFill(0xFF2A1D12)) {
                c.drawRect(Rect.makeXYWH(x + stubW, y, tw - stubW, 34), band);
            }
            try (Paint goldLine = aaFill(0xFFD4A446)) {
                c.drawRect(Rect.makeXYWH(x + stubW, y + 34, tw - stubW, 2.5F), goldLine);
                c.drawRect(Rect.makeXYWH(x + stubW + 14, y + th - 40, tw - stubW - 30, 1.6F), goldLine);
            }
            c.restoreToCount(saved);

            // Outer dark ink & gilded brass border
            try (Paint rim = aaStroke(0xFFC99B42, 3.0F)) {
                c.drawPath(ticket, rim);
            }
        }

        // Inner double-line decorative frame
        try (Paint inner = aaStroke(0x8899702C, 1.4F)) {
            c.drawRRect(RRect.makeXYWH(x + stubW + 10, y + 42, tw - stubW - 22, th - 52, 4), inner);
        }

        // Vertical tear perforation line between stub & main ticket
        try (Paint perf = aaStroke(0xBB967032, 2.0F);
             PathEffect dash = PathEffect.makeDash(new float[]{6, 6}, 0)) {
            perf.setPathEffect(dash);
            c.drawLine(x + stubW, y + 8, x + stubW, y + th - 8, perf);
        }

        // Stub markings (CLASS I / CAR 01 / play emblem)
        try (Font sf = font(displayFace, 24.0F); Font sm = font(displayFace, 16.0F)) {
            drawCenteredText(c, "CLASS I", x + stubW * 0.5F, y + 48, sf, 0xFFF3CF82);
            drawCenteredText(c, "NO. 001", x + stubW * 0.5F, y + 74, sm, 0xFFD2B27C);
            drawCenteredText(c, "EXPRESS", x + stubW * 0.5F, y + th - 30, sm, 0xFFD2B27C);
        }
        // Play triangle inside golden crest circle on stub
        float crestX = x + stubW * 0.5F, crestY = y + th * 0.55F;
        try (Paint ring = aaStroke(0xFFEBC26C, 2.4F); Paint tri = aaFill(0xFFF7DF9C);
             PathBuilder pb = new PathBuilder();
             Path p = pb.moveTo(crestX - 7, crestY - 11)
                     .lineTo(crestX + 12, crestY)
                     .lineTo(crestX - 7, crestY + 11)
                     .closePath()
                     .detach()) {
            c.drawCircle(crestX, crestY, 24, ring);
            c.drawPath(p, tri);
        }

        // Header strip text
        try (Font hf = font(displayFace, 16.5F)) {
            c.drawString("RICORD RAIL EXPRESS  ·  BOARDING PASS", x + stubW + 18, y + 23, hf, aaFill(0xFFF2CE80));
        }

        // Main title (Multiplayer)
        float bodyL = x + stubW + 22;
        float bodyW = tw - stubW - 44;
        try (Font mainF = fitFont(textBold, label, 34.0F, bodyW);
             Font subF = font(displayFace, 16.0F)) {
            c.drawString(label, bodyL, y + 106, mainF, aaFill(0xFF23160D));
            c.drawString("DEPARTURE · MULTIPLAYER CARRIAGE", bodyL, y + 136, subF, aaFill(0xFF7B5B2B));
        }

        // Fake barcode ticks at bottom-left of main face
        try (Paint bar = aaFill(0xAA2B1D12)) {
            float bx = bodyL;
            int[] widths = {3, 1, 4, 2, 1, 3, 2, 4, 1, 2, 3, 1, 4, 2, 2, 3, 1, 3};
            for (int bw : widths) {
                c.drawRect(Rect.makeXYWH(bx, y + th - 33, bw, 18), bar);
                bx += bw + 3.2F;
            }
        }

        // Tilted vintage red validation stamp on bottom-right
        int savedStamp = c.save();
        c.translate(x + tw - 76, y + th - 64);
        c.rotate(-14.0F);
        try (Paint sr = aaStroke(0xB8A62727, 2.5F); Paint sr2 = aaStroke(0x88A62727, 1.2F);
             Font stf = font(displayFace, 14.5F)) {
            c.drawCircle(0, 0, 32, sr);
            c.drawCircle(0, 0, 26, sr2);
            drawCenteredText(c, "VALID", 0, -4, stf, 0xC8A62727);
            drawCenteredText(c, "001", 0, 12, stf, 0xC8A62727);
        }
        c.restoreToCount(savedStamp);
    }

    // =========================================================================
    // 5. Desk Prop 2: Folded Railway Route Pass (Singleplayer) — 480x286
    // =========================================================================

    private void paintRoutePass(Canvas c, float w, float h, String label) {
        float x = 22, y = 20, pw = w - 44, ph = h - 40;
        float foldX = x + pw * 0.42F;

        // Left dark teal-bronze leather cover page
        try (Paint cover = aaFill();
             Shader cs = Shader.makeLinearGradient(x, y, foldX, y + ph,
                     new int[]{0xFF1E3235, 0xFF142225, 0xFF0E181B}, null)) {
            cover.setShader(cs);
            c.drawRRect(RRect.makeXYWH(x, y, foldX - x + 6, ph, 8), cover);
        }

        // Right parchment railway map page
        try (Paint mapBg = aaFill();
             Shader ms = Shader.makeLinearGradient(foldX, y, x + pw, y + ph,
                     new int[]{0xFFEADBC0, 0xFFDCC7A3, 0xFFCDB489}, null)) {
            mapBg.setShader(ms);
            c.drawRRect(RRect.makeXYWH(foldX, y + 4, x + pw - foldX, ph - 8, 6), mapBg);
        }

        // Center crease shadow
        try (Paint crease = aaFill();
             Shader s = Shader.makeLinearGradient(foldX - 6, 0, foldX + 14, 0,
                     new int[]{0x00000000, 0x66060504, 0x00000000}, null)) {
            crease.setShader(s);
            c.drawRect(Rect.makeXYWH(foldX - 6, y + 4, 20, ph - 8), crease);
        }

        // Cover brass border & compass rose emblem on left half
        try (Paint rim = aaStroke(0xFFCBA04A, 2.2F); Paint inner = aaStroke(0x66D9AE59, 1.2F)) {
            c.drawRRect(RRect.makeXYWH(x, y, pw, ph, 8), rim);
            c.drawRRect(RRect.makeXYWH(x + 10, y + 10, foldX - x - 18, ph - 20, 4), inner);
        }
        float ccx = (x + foldX) * 0.5F, ccy = y + ph * 0.44F;
        try (Paint cr = aaStroke(0xFFE7C272, 2.0F); Paint cr2 = aaStroke(0x77E7C272, 1.2F)) {
            c.drawCircle(ccx, ccy, 34, cr);
            c.drawCircle(ccx, ccy, 24, cr2);
            c.drawLine(ccx - 42, ccy, ccx + 42, ccy, cr2);
            c.drawLine(ccx, ccy - 42, ccx, ccy + 42, cr2);
        }
        drawSkijaDiamond(c, ccx, ccy, 11.0F, 0xFFEBC573);
        drawSkijaDiamond(c, ccx, ccy, 5.0F, 0xFF18282B);
        try (Font cf = font(displayFace, 15.5F)) {
            drawCenteredText(c, "ROUTE PASS", ccx, y + ph - 34, cf, 0xFFE6C173);
        }

        // Winding dashed railway route & 4 station circles on right parchment page
        float rx0 = foldX + 22, rx1 = x + pw - 22;
        try (PathBuilder pb = new PathBuilder();
             Path route = pb.moveTo(rx0, y + 66)
                     .cubicTo(rx0 + 55, y + 28, rx1 - 65, y + 128, rx1, y + 52)
                     .detach();
             Paint rp = aaStroke(0xFF5A3D1D, 3.0F);
             PathEffect dash = PathEffect.makeDash(new float[]{9, 5}, 0)) {
            rp.setPathEffect(dash);
            c.drawPath(route, rp);
        }
        float[][] stops = {{rx0, y + 66}, {rx0 + 68, y + 58}, {rx1 - 66, y + 92}, {rx1, y + 52}};
        try (Paint dotBg = aaFill(0xFF2D1E12); Paint dotGold = aaFill(0xFFD9A441)) {
            for (float[] st : stops) {
                c.drawCircle(st[0], st[1], 6.5F, dotBg);
                c.drawCircle(st[0], st[1], 3.8F, dotGold);
            }
        }

        // Right page title & subtitle
        float textAreaW = x + pw - foldX - 28;
        try (Font tf = fitFont(textBold, label, 30.0F, textAreaW);
             Font sf = font(displayFace, 15.0F)) {
            c.drawString(label, foldX + 18, y + ph - 58, tf, aaFill(0xFF21170E));
            c.drawString("SOLO EXPEDITION · MAP", foldX + 18, y + ph - 30, sf, aaFill(0xFF6B4F29));
        }
    }

    // =========================================================================
    // 6. Desk Prop 3 (3-Layer Sandwich!): Confidential Passenger Dossier (Roles)
    // =========================================================================

    private void paintDossierBack(Canvas c, float w, float h) {
        float x = 24, y = 44, dw = w - 48, dh = h - 64;
        // Folder back & top index tab
        try (PathBuilder pb = new PathBuilder();
             Path back = pb.moveTo(x, y + 16)
                     .lineTo(x + 12, y - 16)
                     .lineTo(x + 148, y - 16)
                     .lineTo(x + 164, y + 16)
                     .lineTo(x + dw, y + 16)
                     .lineTo(x + dw, y + dh)
                     .lineTo(x, y + dh)
                     .closePath()
                     .detach()) {
            try (Paint kraft = aaFill();
                 Shader ks = Shader.makeLinearGradient(x, y - 16, x, y + dh,
                         new int[]{0xFF8A6943, 0xFF694D2F}, null)) {
                kraft.setShader(ks);
                c.drawPath(back, kraft);
            }
            try (Paint rim = aaStroke(0xFF3E2B19, 2.0F)) {
                c.drawPath(back, rim);
            }
        }
        // Dark interior pocket recess
        try (Paint pocket = aaFill(0xCC21160E)) {
            c.drawRect(Rect.makeXYWH(x + 8, y + 20, dw - 16, 42), pocket);
        }
        try (Font tf = font(displayFace, 14.0F)) {
            c.drawString("FILE #042", x + 28, y + 5, tf, aaFill(0xFF2E1E10));
        }
    }

    private void paintDossierCard(Canvas c, float w, float h) {
        float x = 14, y = 12, cw = w - 28, ch = h - 24;
        // Cream-slate dossier profile card that slides out on hover!
        try (Paint card = aaFill();
             Shader cs = Shader.makeLinearGradient(x, y, x + cw, y + ch,
                     new int[]{0xFFF0E6D2, 0xFFDED0B4}, null)) {
            card.setShader(cs);
            c.drawRRect(RRect.makeXYWH(x, y, cw, ch, 6), card);
        }
        try (Paint rim = aaStroke(0xFF6D5333, 2.0F)) {
            c.drawRRect(RRect.makeXYWH(x, y, cw, ch, 6), rim);
        }

        // Left monochrome suspect portrait box with mysterious hatted silhouette
        float px = x + 18, py = y + 18, pw = 92, ph = 112;
        try (Paint pbg = aaFill(0xFF1F1D21); Paint prim = aaStroke(0xFF7D6544, 1.8F)) {
            c.drawRect(Rect.makeXYWH(px, py, pw, ph), pbg);
            c.drawRect(Rect.makeXYWH(px, py, pw, ph), prim);
        }
        float scx = px + pw * 0.5F;
        try (Paint sil = aaFill(0xFF0A090C); Paint glow = aaStroke(0x66EBC26C, 1.5F)) {
            // Fedora hat brim & crown
            c.drawRRect(RRect.makeXYWH(scx - 28, py + 32, 56, 7, 3), sil);
            c.drawRRect(RRect.makeXYWH(scx - 16, py + 15, 32, 20, 6), sil);
            // Head & coat shoulders
            c.drawCircle(scx, py + 49, 15, sil);
            try (PathBuilder pb = new PathBuilder();
                 Path coat = pb.moveTo(scx - 36, py + ph)
                         .quadTo(scx - 28, py + 68, scx, py + 66)
                         .quadTo(scx + 28, py + 68, scx + 36, py + ph)
                         .closePath()
                         .detach()) {
                c.drawPath(coat, sil);
            }
            // Faint mysterious golden monocle glint
            c.drawCircle(scx + 6, py + 48, 3.2F, glow);
        }

        // Right redacted dossier lines & red CLASSIFIED stamp
        float tx = px + pw + 18;
        try (Font hf = font(displayFace, 17.0F); Paint ink = aaFill(0xAA3A2B1D); Paint red = aaFill(0xCCB22727)) {
            c.drawString("PASSENGER PROFILE", tx, py + 18, hf, aaFill(0xFF2A1D12));
            c.drawRect(Rect.makeXYWH(tx, py + 28, cw - (tx - x) - 18, 2.0F), ink);
            c.drawRect(Rect.makeXYWH(tx, py + 42, 118, 7), ink);
            c.drawRect(Rect.makeXYWH(tx, py + 58, 92, 7), ink);
            c.drawRect(Rect.makeXYWH(tx, py + 74, 132, 7), ink);
            c.drawRRect(RRect.makeXYWH(tx, py + 92, 112, 24, 3), red);
            drawCenteredText(c, "CLASSIFIED", tx + 56, py + 104, hf, 0xFFFFF3DD);
        }
    }

    private void paintDossierFront(Canvas c, float w, float h, String label) {
        float x = 24, y = 78, dw = w - 48, dh = h - 98;

        // Front kraft envelope pocket with subtle notched top lip
        try (PathBuilder pb = new PathBuilder();
             Path front = pb.moveTo(x, y)
                     .lineTo(x + dw * 0.36F, y)
                     .quadTo(x + dw * 0.50F, y + 18, x + dw * 0.64F, y)
                     .lineTo(x + dw, y)
                     .lineTo(x + dw, y + dh)
                     .lineTo(x, y + dh)
                     .closePath()
                     .detach()) {

            try (Paint kraft = aaFill();
                 Shader ks = Shader.makeLinearGradient(x, y, x + dw, y + dh,
                         new int[]{0xFFB79263, 0xFF9E794B, 0xFF836038}, null)) {
                kraft.setShader(ks);
                c.drawPath(front, kraft);
            }
            try (Paint rim = aaStroke(0xFF47311B, 2.4F); Paint topHl = aaStroke(0x55FFF0CE, 1.5F)) {
                c.drawPath(front, rim);
                c.drawLine(x + 4, y + 2, x + dw * 0.35F, y + 2, topHl);
                c.drawLine(x + dw * 0.65F, y + 2, x + dw - 4, y + 2, topHl);
            }
        }

        // Vintage brass clasp string button
        float bx = x + dw * 0.5F, by = y + 32;
        try (Paint string = aaStroke(0xAA402614, 1.8F)) {
            c.drawLine(bx - 42, by + 6, bx + 42, by + 6, string);
        }
        try (Paint btn = aaFill(0xFFD9AE58); Paint br = aaStroke(0xFF563A17, 1.8F)) {
            c.drawCircle(bx, by, 10, btn);
            c.drawCircle(bx, by, 10, br);
            c.drawCircle(bx, by, 3.5F, br);
        }

        // Rich embossed crimson wax seal on lower-right
        float wx = x + dw - 62, wy = y + dh - 56;
        drawRadialWash(c, wx + 3, wy + 5, 34, 0x77050302, 0x00050302);
        try (Paint wax = aaFill();
             Shader ws = Shader.makeRadialGradient(wx - 6, wy - 8, 32,
                     new int[]{0xFFD93C3C, 0xFF9C1B1E, 0xFF630E11}, null)) {
            wax.setShader(ws);
            c.drawCircle(wx, wy, 26, wax);
        }
        try (Paint wr = aaStroke(0xAAFF9A9A, 1.6F); Paint wr2 = aaStroke(0xCC4B080A, 2.0F)) {
            c.drawCircle(wx, wy, 19, wr2);
            c.drawCircle(wx - 1, wy - 1, 18, wr);
        }
        drawSkijaDiamond(c, wx, wy, 7.5F, 0xFFF2C678);

        // Tilted TOP SECRET ink stamp
        int saved = c.save();
        c.translate(x + 88, y + 66);
        c.rotate(-10.0F);
        try (Paint sr = aaStroke(0xB89E1F1F, 2.2F); Font sf = font(displayFace, 16.0F)) {
            c.drawRRect(RRect.makeXYWH(-56, -14, 112, 28, 3), sr);
            drawCenteredText(c, "TOP SECRET", 0, 0, sf, 0xCC9E1F1F);
        }
        c.restoreToCount(saved);

        // Dark charcoal label strip with crisp gold title (Role Introduction)
        float lx = x + 18, ly = y + dh - 88, lw = dw - 108, lh = 64;
        try (Paint lbg = aaFill(0xEB191411); Paint lrim = aaStroke(0xCCD4A84E, 1.8F)) {
            c.drawRRect(RRect.makeXYWH(lx, ly, lw, lh, 5), lbg);
            c.drawRRect(RRect.makeXYWH(lx, ly, lw, lh, 5), lrim);
        }
        try (Font tf = fitFont(textBold, label, 28.0F, lw - 24);
             Font sub = font(displayFace, 13.5F)) {
            c.drawString(label, lx + 14, ly + 33, tf, aaFill(0xFFF6DF9E));
            c.drawString("PASSENGER DOSSIER", lx + 14, ly + 52, sub, aaFill(0xFFBFA16E));
        }
    }

    // =========================================================================
    // 7. Desk Prop 4: Folded Railway Telegraph / Bulletin (Changelog) — 420x294
    // =========================================================================

    private void paintTelegram(Canvas c, float w, float h, String label) {
        float x = 22, y = 20, nw = w - 44, nh = h - 40;
        float fold = 44;

        // Newsprint paper with folded top-right corner
        try (PathBuilder pb = new PathBuilder();
             Path page = pb.moveTo(x, y)
                     .lineTo(x + nw - fold, y)
                     .lineTo(x + nw, y + fold)
                     .lineTo(x + nw, y + nh)
                     .lineTo(x, y + nh)
                     .closePath()
                     .detach()) {

            try (Paint bg = aaFill();
                 Shader gs = Shader.makeLinearGradient(x, y, x + nw, y + nh,
                         new int[]{0xFFEFE4CE, 0xFFE0D0B0, 0xFFCDB992}, null)) {
                bg.setShader(gs);
                c.drawPath(page, bg);
            }
            try (Paint rim = aaStroke(0xFF7D6340, 2.2F)) {
                c.drawPath(page, rim);
            }
        }

        // Folded corner flap + drop shadow
        try (PathBuilder pb = new PathBuilder();
             Path flap = pb.moveTo(x + nw - fold, y)
                     .lineTo(x + nw - fold, y + fold)
                     .lineTo(x + nw, y + fold)
                     .closePath()
                     .detach()) {
            try (Paint sh = aaFill(0x44140D07)) {
                c.drawRect(Rect.makeXYWH(x + nw - fold - 4, y + fold, fold + 4, 6), sh);
            }
            try (Paint fp = aaFill(0xFFCBB68E); Paint fr = aaStroke(0xFF7D6340, 1.6F)) {
                c.drawPath(flap, fp);
                c.drawPath(flap, fr);
            }
        }

        // Vintage newspaper double masthead rule
        try (Paint ink = aaFill(0xFF241A11); Paint faint = aaFill(0x553B2B1C)) {
            c.drawRect(Rect.makeXYWH(x + 18, y + 20, nw - fold - 28, 3.2F), ink);
            c.drawRect(Rect.makeXYWH(x + 18, y + 26, nw - fold - 28, 1.2F), ink);
            c.drawRect(Rect.makeXYWH(x + 18, y + 66, nw - 36, 2.0F), ink);

            // Simulated two-column telegraph print lines
            float col1 = x + 20, col2 = x + nw * 0.52F, colW = nw * 0.42F - 14;
            for (int r = 0; r < 5; r++) {
                float ly = y + 128 + r * 17;
                c.drawRect(Rect.makeXYWH(col1, ly, colW * (r == 4 ? 0.65F : 0.96F), 5.5F), faint);
                c.drawRect(Rect.makeXYWH(col2, ly, colW * (r == 3 ? 0.72F : 0.94F), 5.5F), faint);
            }
        }

        try (Font mast = font(displayFace, 16.0F);
             Font tf = fitFont(textBold, label, 30.0F, nw - 44);
             Font sub = font(displayFace, 14.0F)) {
            c.drawString("RAILWAY TELEGRAPH", x + 20, y + 52, mast, aaFill(0xFF2A1D12));
            c.drawString(label, x + 20, y + 106, tf, aaFill(0xFF1D140D));
            c.drawString("CLICK TO OPEN DISPATCH", x + 20, y + nh - 18, sub, aaFill(0xFF7A592A));
        }
    }

    // =========================================================================
    // 8. Desk-Edge Brass Nameplate Pills (7 one-click utility buttons) — 256x72
    // =========================================================================

    private void paintBrassPill(Canvas c, float w, float h, String key, String label, boolean active) {
        float x = 8, y = 8, pw = w - 16, ph = h - 16;
        boolean quit = "quit".equals(key);

        try (Paint bg = aaFill();
             Shader bs = Shader.makeLinearGradient(x, y, x, y + ph,
                     new int[]{active ? 0xE6251C16 : 0xAA191513, active ? 0xF015100D : 0xAA110E0D}, null)) {
            bg.setShader(bs);
            c.drawRRect(RRect.makeXYWH(x, y, pw, ph, 9), bg);
        }
        int rimColor = !active ? 0x665E4D38 : (quit ? 0xCCD0665F : 0xCCD4A74E);
        try (Paint rim = aaStroke(rimColor, 2.0F); Paint inner = aaStroke(0x28FFF2CC, 1.0F)) {
            c.drawRRect(RRect.makeXYWH(x, y, pw, ph, 9), rim);
            c.drawRRect(RRect.makeXYWH(x + 2, y + 2, pw - 4, ph - 4, 7), inner);
        }

        // Vector icon on left
        int iconColor = !active ? 0xFF6F6355 : (quit ? 0xFFE6837C : 0xFFF0C978);
        paintUtilityIcon(c, key, x + 28, y + ph * 0.5F, 12.0F, iconColor);

        // Crisp anti-aliased label
        int textColor = !active ? 0xFF7B6F61 : (quit ? 0xFFF3C6C2 : 0xFFF3E2BE);
        try (Font lf = fitFont(textMedium, label, 21.0F, pw - 62)) {
            Rect b = lf.measureText(label);
            float ty = y + ph * 0.5F - (b.getTop() + b.getBottom()) * 0.5F;
            c.drawString(label, x + 50, ty, lf, aaFill(textColor));
        }
    }

    private void paintUtilityIcon(Canvas c, String key, float cx, float cy, float r, int color) {
        try (Paint st = aaStroke(color, 2.2F); Paint fl = aaFill(color)) {
            switch (key) {
                case "options" -> {
                    c.drawCircle(cx, cy, r * 0.55F, st);
                    for (int i = 0; i < 6; i++) {
                        float a = (float) (i * Math.PI / 3.0);
                        c.drawLine(cx + (float) Math.cos(a) * r * 0.65F, cy + (float) Math.sin(a) * r * 0.65F,
                                cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, st);
                    }
                }
                case "train_options" -> {
                    c.drawRRect(RRect.makeXYWH(cx - r * 0.72F, cy - r * 0.80F, r * 1.44F, r * 1.32F, 3.5F), st);
                    c.drawRect(Rect.makeXYWH(cx - r * 0.44F, cy - r * 0.52F, r * 0.88F, r * 0.44F), fl);
                    c.drawCircle(cx - r * 0.36F, cy + r * 0.20F, 1.8F, fl);
                    c.drawCircle(cx + r * 0.36F, cy + r * 0.20F, 1.8F, fl);
                    c.drawLine(cx - r * 0.55F, cy + r * 0.82F, cx - r * 0.25F, cy + r * 0.52F, st);
                    c.drawLine(cx + r * 0.55F, cy + r * 0.82F, cx + r * 0.25F, cy + r * 0.52F, st);
                }
                case "mod_config" -> {
                    c.drawRRect(RRect.makeXYWH(cx - r * 0.8F, cy - r * 0.8F, r * 0.68F, r * 0.68F, 2), st);
                    c.drawRRect(RRect.makeXYWH(cx + r * 0.12F, cy - r * 0.8F, r * 0.68F, r * 0.68F, 2), fl);
                    c.drawRRect(RRect.makeXYWH(cx - r * 0.8F, cy + r * 0.12F, r * 0.68F, r * 0.68F, 2), st);
                    c.drawRRect(RRect.makeXYWH(cx + r * 0.12F, cy + r * 0.12F, r * 0.68F, r * 0.68F, 2), st);
                }
                case "join_qq" -> {
                    c.drawRRect(RRect.makeXYWH(cx - r * 0.85F, cy - r * 0.70F, r * 1.7F, r * 1.15F, 5), st);
                    c.drawCircle(cx - r * 0.32F, cy - r * 0.12F, 1.7F, fl);
                    c.drawCircle(cx, cy - r * 0.12F, 1.7F, fl);
                    c.drawCircle(cx + r * 0.32F, cy - r * 0.12F, 1.7F, fl);
                    c.drawLine(cx - r * 0.35F, cy + r * 0.45F, cx - r * 0.58F, cy + r * 0.86F, st);
                }
                case "feedback" -> {
                    c.drawRRect(RRect.makeXYWH(cx - r * 0.88F, cy - r * 0.62F, r * 1.76F, r * 1.24F, 2.5F), st);
                    c.drawLine(cx - r * 0.82F, cy - r * 0.52F, cx, cy + r * 0.08F, st);
                    c.drawLine(cx + r * 0.82F, cy - r * 0.52F, cx, cy + r * 0.08F, st);
                }
                case "original" -> {
                    c.drawArc(cx - r * 0.78F, cy - r * 0.78F, cx + r * 0.78F, cy + r * 0.78F, -45, 250, false, st);
                    c.drawLine(cx - r * 0.78F, cy - r * 0.18F, cx - r * 0.42F, cy - r * 0.48F, st);
                    c.drawLine(cx - r * 0.78F, cy - r * 0.18F, cx - r * 0.34F, cy + r * 0.04F, st);
                }
                case "quit" -> {
                    c.drawArc(cx - r * 0.76F, cy - r * 0.76F, cx + r * 0.76F, cy + r * 0.76F, -55, 290, false, st);
                    c.drawLine(cx, cy - r * 0.92F, cx, cy - r * 0.12F, st);
                }
                default -> c.drawCircle(cx, cy, r * 0.6F, st);
            }
        }
    }

    // =========================================================================
    // Skija drawing utilities
    // =========================================================================

    private Path buildNotchedTicketPath(float x, float y, float w, float h, float corner, float notchR) {
        float midY = y + h * 0.5F;
        try (PathBuilder p = new PathBuilder()) {
            return p.moveTo(x + corner, y)
                    .lineTo(x + w - corner, y)
                    .lineTo(x + w, y + corner)
                    .lineTo(x + w, midY - notchR)
                    .arcTo(Rect.makeXYWH(x + w - notchR, midY - notchR, notchR * 2, notchR * 2), -90, -180, false)
                    .lineTo(x + w, y + h - corner)
                    .lineTo(x + w - corner, y + h)
                    .lineTo(x + corner, y + h)
                    .lineTo(x, y + h - corner)
                    .lineTo(x, midY + notchR)
                    .arcTo(Rect.makeXYWH(x - notchR, midY - notchR, notchR * 2, notchR * 2), 90, -180, false)
                    .lineTo(x, y + corner)
                    .closePath()
                    .detach();
        }
    }

    private void drawRivet(Canvas c, float cx, float cy, float r, Paint dark, Paint light) {
        c.drawCircle(cx + 0.8F, cy + 1.0F, r, dark);
        c.drawCircle(cx, cy, r, light);
    }

    private void drawRadialWash(Canvas c, float cx, float cy, float r, int centerColor, int edgeColor) {
        try (Paint p = aaFill();
             Shader s = Shader.makeRadialGradient(cx, cy, r, new int[]{centerColor, edgeColor}, null)) {
            p.setShader(s);
            c.drawCircle(cx, cy, r, p);
        }
    }

    private void drawSkijaDiamond(Canvas c, float cx, float cy, float r, int color) {
        try (PathBuilder pb = new PathBuilder();
             Path d = pb.moveTo(cx, cy - r)
                     .lineTo(cx + r, cy)
                     .lineTo(cx, cy + r)
                     .lineTo(cx - r, cy)
                     .closePath()
                     .detach();
             Paint p = aaFill(color)) {
            c.drawPath(d, p);
        }
    }

    private Font font(Typeface face, float size) {
        return new Font(face, size).setEdging(FontEdging.ANTI_ALIAS);
    }

    private Font fitFont(Typeface face, String text, float maxSize, float maxWidth) {
        Font f = font(face, maxSize);
        float w = f.measureTextWidth(text);
        if (w <= maxWidth || w <= 1.0F) {
            return f;
        }
        float scaled = Math.max(11.0F, maxSize * (maxWidth / w));
        f.close();
        return font(face, scaled);
    }

    private void drawCenteredText(Canvas c, String text, float cx, float cy, Font f, int color) {
        Rect b = f.measureText(text);
        float tx = cx - (b.getLeft() + b.getRight()) * 0.5F;
        float ty = cy - (b.getTop() + b.getBottom()) * 0.5F;
        c.drawString(text, tx, ty, f, aaFill(color));
    }

    private Paint aaFill() {
        return new Paint().setAntiAlias(true).setMode(PaintMode.FILL);
    }

    private Paint aaFill(int color) {
        return new Paint().setAntiAlias(true).setMode(PaintMode.FILL).setColor(color);
    }

    private Paint aaStroke(int color, float width) {
        return new Paint().setAntiAlias(true)
                .setMode(PaintMode.STROKE)
                .setStrokeWidth(width)
                .setStrokeCap(PaintStrokeCap.ROUND)
                .setStrokeJoin(PaintStrokeJoin.ROUND)
                .setColor(color);
    }

    private void releaseLayers() {
        for (BakedLayer layer : layers.values()) {
            client.getTextureManager().release(layer.id());
        }
        layers.clear();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        releaseLayers();
        textRegular.close();
        textMedium.close();
        textBold.close();
        displayFace.close();
    }
}
