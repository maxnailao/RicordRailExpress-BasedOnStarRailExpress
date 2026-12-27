package io.wifi.starrailexpress.client.gui.lobby;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontEdging;
import io.github.humbleui.skija.FontMgr;
import io.github.humbleui.skija.FontStyle;
import io.github.humbleui.skija.FontVariation;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.PathOp;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Typeface;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.MenuEntrySpec;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.MetalTone;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.BakedArt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * <b>午夜天文深井巨轮（Grand Horologium 2.5D）Skija 3× 超采样雕塑与高清矢量铭牌烘焙库</b>。
 *
 * <p>
 * 离屏烘焙整座 6 层景深瑞士天文大复杂机芯与透视铭牌：
 * <ul>
 *     <li>午夜大明火珐琅星穹井底（日内瓦太阳纹 + 暗金星轨）、96 段透视圆柱黄铜内影壁（Rehaut）与外侧钱币纹表壁；</li>
 *     <li>5 枚超大尺寸深井真齿比咬合齿轮（36T / 24T / 18T / 16T / 15T 擒纵轮）、双层同心悬浮陀飞轮与呼吸蓝钢游丝；</li>
 *     <li>雕塑级十字镂空主弧桥、三座复杂子表盘、月相盘与云框、精雕表壳外圈、12 点表冠、10:30 烤蓝钢止秒拨杆、1:30 报时推栓、6 点月牙合盖返回弧；</li>
 *     <li>使用 {@code NotoSansSC} + {@code Rajdhani} 离屏烘焙 2.5D 透视左主翼与右弧铭砖，杜绝 8px 像素小字与 ModernUI 穿字。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class SalonSculptAssets {

    private static final int[] BRASS_RAMP = {
            0xFF5D3E1C, 0xFFC8933B, 0xFFFCE6A8, 0xFF8C5B24, 0xFFECC474, 0xFF694520
    };
    private static final int[] ROSE_GOLD_RAMP = {
            0xFF61332A, 0xFFC57B63, 0xFFF7C9B4, 0xFF8C493A, 0xFFE3A088, 0xFF5A2C24
    };
    private static final int[] BLUED_STEEL_RAMP = {
            0xFF1F2B44, 0xFF4F6F9E, 0xFF9AC2F5, 0xFF2B3F66, 0xFF698EC4, 0xFF1A2438
    };
    private static final int[] CASE_DARK_RAMP = {
            0xFF241E2D, 0xFF12101A, 0xFF1D1826, 0xFF0B0911
    };
    private static final int[] ENAMEL_NIGHT_RAMP = {
            0xFF0A1228, 0xFF122349, 0xFF193262, 0xFF080E1E
    };

    public enum Art {
        WELL_FLOOR_ENAMEL(840, 840, 1),
        WALL_INNER_REHAUT(1024, 160, 1),
        WALL_OUTER_CASE(1024, 128, 1),
        WATCH_BEZEL_GRAND(980, 980, 1),
        WATCH_CROSS_BRIDGE(820, 820, 1),
        WATCH_CROWN(148, 112, 2),
        REPEATER_PUSHER(96, 64, 2),
        HACKING_LEVER(108, 56, 2),
        RESUME_ARC_CLASP(360, 96, 2),
        SUBDIAL_FRAME(230, 230, 1),
        MOONPHASE_DISC(180, 180, 1),
        MOONPHASE_MASK(260, 144, 1),
        GEAR_MAIN_36(340, 340, 1),
        GEAR_SECOND_24(260, 260, 1),
        GEAR_THIRD_18(200, 200, 1),
        GEAR_FOURTH_16(230, 230, 1),
        GEAR_ESCAPE_15(190, 190, 1),
        TOURBILLON_OUTER(240, 240, 1),
        TOURBILLON_BALANCE(180, 180, 1),
        HAND_HOUR(40, 260, 1),
        HAND_MINUTE(34, 340, 1),
        HAND_SECOND(24, 370, 1),
        HAND_RATTRAPANTE(36, 400, 1),
        LOCK_CLASP(220, 136, 1),
        LEAVE_BUTTON(104, 104, 2),
        LOUPE_RING(148, 148, 2),
        FLAG_MINI_FRAME(44, 52, 2),
        SWITCH_TRACK_ON(56, 24, 2),
        SWITCH_TRACK_OFF(56, 24, 2),
        SWITCH_KNOB(20, 20, 2),
        BADGE(64, 24, 2);

        public final int width, height, oversample;

        Art(int width, int height, int oversample) {
            this.width = width;
            this.height = height;
            this.oversample = oversample;
        }
    }

    record Part(ResourceLocation id, float u0, float v0, float u1, float v1) {}
    private static final EnumMap<Art, Part> PARTS = new EnumMap<>(Art.class);
    private static final int ATLAS_HEIGHT = 940;
    private static BakedArt mechanism;
    private static boolean attemptedAtlas;

    static Part part(Art art) {
        checkResourceManager();
        if (!attemptedAtlas) {
            attemptedAtlas = true;
            mechanism = CinemaUiBridge.bakeSkija("horologium_v5/mechanism", 1024, ATLAS_HEIGHT, 1, canvas -> {
                place(canvas, Art.HAND_RATTRAPANTE, 2, 2);
                place(canvas, Art.HAND_SECOND, 42, 2);
                place(canvas, Art.GEAR_MAIN_36, 70, 2);
                place(canvas, Art.HAND_MINUTE, 414, 2);
                place(canvas, Art.GEAR_SECOND_24, 452, 2);
                place(canvas, Art.HAND_HOUR, 716, 2);
                place(canvas, Art.TOURBILLON_OUTER, 760, 2);
                place(canvas, Art.SUBDIAL_FRAME, 2, 406);
                place(canvas, Art.GEAR_FOURTH_16, 236, 406);
                place(canvas, Art.WATCH_CROWN, 470, 406);
                place(canvas, Art.GEAR_THIRD_18, 770, 406);
                place(canvas, Art.GEAR_ESCAPE_15, 2, 640);
                place(canvas, Art.TOURBILLON_BALANCE, 196, 640);
                place(canvas, Art.LOCK_CLASP, 380, 640);
                place(canvas, Art.REPEATER_PUSHER, 604, 640);
                place(canvas, Art.HACKING_LEVER, 800, 640);
                place(canvas, Art.FLAG_MINI_FRAME, 2, 834);
                place(canvas, Art.SWITCH_TRACK_ON, 94, 834);
                place(canvas, Art.SWITCH_TRACK_OFF, 210, 834);
                place(canvas, Art.BADGE, 380, 834);
                place(canvas, Art.SWITCH_KNOB, 326, 834);
            });
            if (mechanism == null) PARTS.clear();
        }
        return PARTS.get(art);
    }

    private static void place(Canvas canvas, Art art, int x, int y) {
        int w = art.width * art.oversample, h = art.height * art.oversample;
        canvas.save();
        canvas.translate(x, y);
        canvas.clipRect(Rect.makeWH(w, h));
        canvas.scale(art.oversample, art.oversample);
        paint(canvas, art);
        canvas.restore();
        PARTS.put(art, new Part(SRE.id("cinema/horologium_v5/mechanism"),
                x / 1024F, y / (float) ATLAS_HEIGHT, (x + w) / 1024F, (y + h) / (float) ATLAS_HEIGHT));
    }

    private static final EnumMap<Art, BakedArt> CACHE = new EnumMap<>(Art.class);
    private static final EnumSet<Art> FAILED = EnumSet.noneOf(Art.class);
    private static final Map<String, BakedArt> DYNAMIC_CACHE = new HashMap<>();
    private static final Set<String> DYNAMIC_FAILED = new HashSet<>();
    private static WeakReference<ResourceManager> cachedManager = new WeakReference<>(null);
    private static boolean lifecycleRegistered;

    @Nullable
    private static Typeface cjkRegular;
    @Nullable
    private static Typeface cjkBold;
    @Nullable
    private static Typeface displayFont;
    private static boolean fontsLoaded;

    private SalonSculptAssets() {
    }

    /** 注册客户端资源重载监听，材质重载自动清理烘焙缓存。 */
    public static void registerLifecycle() {
        if (lifecycleRegistered) {
            return;
        }
        lifecycleRegistered = true;
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return SRE.id("lobby_salon_assets");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager resourceManager) {
                        invalidate();
                    }
                });
    }

    public static void invalidate() {
        Minecraft client = Minecraft.getInstance();
        for (BakedArt art : CACHE.values()) {
            art.release(client);
        }
        if (mechanism != null) mechanism.release(client);
        mechanism = null;
        attemptedAtlas = false;
        PARTS.clear();
        CACHE.clear();
        FAILED.clear();
        for (BakedArt art : DYNAMIC_CACHE.values()) {
            art.release(client);
        }
        DYNAMIC_CACHE.clear();
        DYNAMIC_FAILED.clear();
        Typeface oldRegular = cjkRegular;
        Typeface oldBold = cjkBold;
        Typeface oldDisplay = displayFont;
        cjkRegular = null;
        cjkBold = null;
        displayFont = null;
        closeTypeface(oldRegular);
        if (oldBold != oldRegular) closeTypeface(oldBold);
        if (oldDisplay != oldRegular && oldDisplay != oldBold) closeTypeface(oldDisplay);
        fontsLoaded = false;
        cachedManager = new WeakReference<>(null);
    }

    private static void closeTypeface(@Nullable Typeface tf) {
        if (tf != null) {
            try {
                tf.close();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void checkResourceManager() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        ResourceManager mgr = client.getResourceManager();
        if (mgr != cachedManager.get()) {
            invalidate();
            cachedManager = new WeakReference<>(mgr);
        }
    }

    private static void ensureFonts() {
        if (fontsLoaded) return;
        fontsLoaded = true;
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        try {
            try (Typeface var = loadTypeface(client, "notosanssc.ttf")) {
                if (var != null) {
                    cjkRegular = var.makeClone(new FontVariation("wght", 520));
                    cjkBold = var.makeClone(new FontVariation("wght", 760));
                }
            }
            displayFont = loadTypeface(client, "rajdhani-semibold.ttf");
        } catch (IOException | RuntimeException | LinkageError ignored) {
        }
        if (cjkRegular == null) {
            cjkRegular = FontMgr.getDefault().matchFamilyStyle("Microsoft YaHei", FontStyle.NORMAL);
        }
        if (cjkBold == null) {
            cjkBold = FontMgr.getDefault().matchFamilyStyle("Microsoft YaHei", FontStyle.BOLD);
        }
        if (displayFont == null) {
            displayFont = cjkBold != null ? cjkBold : FontMgr.getDefault().matchFamilyStyle(null, FontStyle.BOLD);
        }
    }

    @Nullable
    private static Typeface loadTypeface(Minecraft client, String name) throws IOException {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("endfieldcraft", "fonts/" + name);
        var res = client.getResourceManager().getResource(id);
        try (InputStream stream = res.isPresent() ? res.get().open()
                : SalonSculptAssets.class.getResourceAsStream("/assets/endfieldcraft/fonts/" + name)) {
            if (stream == null) return null;
            try (Data data = Data.makeFromBytes(stream.readAllBytes())) {
                return FontMgr.getDefault().makeFromData(data);
            }
        }
    }

    @Nullable
    public static ResourceLocation textureId(Art art) {
        BakedArt baked = get(art);
        return baked != null ? baked.textureId() : null;
    }

    public static boolean draw(GuiGraphics g, Art art, int x, int y, int w, int h, int color) {
        if (art == null || w <= 0 || h <= 0 || (color >>> 24) == 0) return false;
        BakedArt baked = get(art);
        if (baked == null) return false;
        baked.draw(g, x, y, w, h, color, false);
        return true;
    }

    @Nullable
    private static BakedArt get(Art art) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return null;
        checkResourceManager();
        if (FAILED.contains(art)) return null;
        BakedArt baked = CACHE.get(art);
        if (baked == null) {
            baked = CinemaUiBridge.bakeSkija("horologium_v5/" + art.name().toLowerCase(Locale.ROOT),
                    art.width, art.height, art.oversample, canvas -> paint(canvas, art));
            if (baked == null) {
                FAILED.add(art);
                return null;
            }
            CACHE.put(art, baked);
        }
        return baked;
    }

    // ══════════════════════════════════════════════════════════════════
    // 动态高清矢量铭牌烘焙（单状态烘焙 + GPU 悬停提亮，零首悬停烘焙卡顿）
    // ══════════════════════════════════════════════════════════════════

    @Nullable
    public static ResourceLocation primaryWingTexture(MenuEntrySpec spec) {
        String key = "pwing:" + spec.id();
        return getDynamic(key, 344, 134, 2, c -> paintPrimaryWing(c, spec));
    }

    @Nullable
    public static ResourceLocation secondaryTileTexture(MenuEntrySpec spec, boolean locked) {
        String key = "stile:" + spec.id() + ":" + locked;
        return getDynamic(key, 204, 124, 2, c -> paintSecondaryTile(c, spec, locked));
    }

    @Nullable
    public static ResourceLocation profilePlaqueTexture(String playerName) {
        String key = "profile:" + playerName;
        return getDynamic(key, 368, 114, 2, c -> paintProfilePlaque(c, playerName));
    }

    @Nullable
    private static ResourceLocation getDynamic(String key, int w, int h, int oversample,
                                               java.util.function.Consumer<Canvas> painter) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return null;
        checkResourceManager();
        if (DYNAMIC_FAILED.contains(key)) return null;
        BakedArt baked = DYNAMIC_CACHE.get(key);
        if (baked == null) {
            if (DYNAMIC_CACHE.size() > 64) {
                for (BakedArt old : DYNAMIC_CACHE.values()) {
                    old.release(client);
                }
                DYNAMIC_CACHE.clear();
            }
            String safeName = "horologium_v5/dyn_" + Integer.toHexString(key.hashCode());
            baked = CinemaUiBridge.bakeSkija(safeName, w, h, oversample, painter);
            if (baked == null) {
                DYNAMIC_FAILED.add(key);
                return null;
            }
            DYNAMIC_CACHE.put(key, baked);
        }
        return baked.textureId();
    }

    private static void paintPrimaryWing(Canvas c, MenuEntrySpec spec) {
        ensureFonts();
        float w = 344F, h = 134F;
        int[] ramp = rampFor(spec.tone());

        // 建筑感斜切右侧边（顺应中央巨轮圆弧呼应）
        Path shell = buildChamferedBox(4F, 4F, w - 4F, h - 4F, 14F, 26F, 26F, 14F);
        Path inner = buildChamferedBox(10F, 10F, w - 10F, h - 10F, 10F, 20F, 20F, 10F);
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(0, 0, w, h,
                new int[]{0xEC221B2B, 0xEE15121F, 0xF20F0C17}, null));
             Paint border = brassStroke(4, 4, w - 4, h - 4, 2.5F, ramp);
             Paint innerLine = strokePaint(0x6AD9A441, 1.2F);
             Paint accentBar = brassFill(14, 24, 22, h - 24, ramp);
             Paint sheen = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(
                     0, 0, w * 0.72F, h,
                     new int[]{0x20FCE6A8, 0x00FCE6A8}, null))) {
            c.drawPath(shell, bg);
            c.drawPath(shell, sheen);
            c.drawPath(shell, border);
            c.drawPath(inner, innerLine);
            c.drawRRect(RRect.makeLTRB(16F, 22F, 22F, h - 22F, 3F), accentBar);
        } finally {
            shell.close();
            inner.close();
        }
        // 右侧双铆钉与红宝石微饰
        drawRubyJewel(c, w - 26F, 26F, 4.6F);
        drawBluedScrew(c, w - 26F, h - 26F, 3.6F);

        // 高清矢量排版：顶部英文编号 + 40px 粗体中文主标题 + 副标
        drawSkijaText(c, spec.code() + "  ·  " + spec.englishTag(), 38F, 36F, 18F, displayFont,
                0xE6E8BC68, false);
        drawSkijaText(c, spec.title(), 36F, 82F, 40F, cjkBold, 0xFFFFF8EC, false);
    }

    private static void paintSecondaryTile(Canvas c, MenuEntrySpec spec, boolean locked) {
        ensureFonts();
        float w = 204F, h = 124F;
        int[] ramp = locked ? BLUED_STEEL_RAMP : rampFor(spec.tone());

        Path shell = buildChamferedBox(4F, 4F, w - 4F, h - 4F, 16F, 10F, 16F, 10F);
        Path inner = buildChamferedBox(10F, 10F, w - 10F, h - 10F, 12F, 7F, 12F, 7F);
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(0, 0, w, h,
                locked ? new int[]{0xEC181E2E, 0xF00F121D}
                        : new int[]{0xEC221B2B, 0xF0120F1B}, null));
             Paint border = brassStroke(4, 4, w - 4, h - 4, 2.3F, ramp);
             Paint innerLine = strokePaint(0x5AD9A441, 1.1F);
             Paint topAccent = brassFill(24, 9, w - 24, 13, ramp)) {
            c.drawPath(shell, bg);
            c.drawPath(shell, border);
            c.drawPath(inner, innerLine);
            c.drawRRect(RRect.makeLTRB(26F, 10F, w - 26F, 13.5F, 2F), topAccent);
        } finally {
            shell.close();
            inner.close();
        }
        drawBluedScrew(c, 18F, 18F, 2.8F);
        drawBluedScrew(c, w - 18F, h - 18F, 2.8F);

        drawSkijaText(c, spec.code(), 22F, 38F, 16F, displayFont,
                locked ? 0xFF8AA8D4 : 0xDDE8BC68, false);
        drawSkijaText(c, spec.title(), 22F, 78F, 30F, cjkBold,
                locked ? 0xFFB5C1D6 : 0xFFFFF7EA, false);
        drawSkijaText(c, spec.englishTag(), 22F, 104F, 14F, displayFont,
                locked ? 0xAA8AA8D4 : 0xAAC8B69F, false);
    }

    private static void paintProfilePlaque(Canvas c, String playerName) {
        ensureFonts();
        float w = 368F, h = 114F;
        Path shell = buildChamferedBox(4F, 4F, w - 4F, h - 4F, 14F, 20F, 14F, 14F);
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(0, 0, w, h,
                new int[]{0xEA201A28, 0xEE120F1A}, null));
             Paint border = brassStroke(4, 4, w - 4, h - 4, 2.2F, BRASS_RAMP);
             Paint avatarFrame = brassStroke(18, 18, 96, 96, 2.4F, BRASS_RAMP)) {
            c.drawPath(shell, bg);
            c.drawPath(shell, border);
            c.drawRRect(RRect.makeLTRB(19F, 19F, 95F, 95F, 10F), avatarFrame);
        } finally {
            shell.close();
        }
        drawRubyJewel(c, w - 22F, 22F, 4.0F);
        drawSkijaText(c, "PASSENGER DOSSIER", 112F, 34F, 14F, displayFont, 0xDDE8BC68, false);
        drawSkijaText(c, trimLabel(playerName, 12), 112F, 68F, 28F, cjkBold, 0xFFFFF7EA, false);
    }

    private static void drawSkijaText(Canvas c, String text, float x, float baselineY, float size,
                                      @Nullable Typeface tf, int color, boolean centered) {
        if (text == null || text.isEmpty() || tf == null) return;
        try (Font f = new Font(tf, size);
             Paint p = new Paint().setAntiAlias(true).setColor(color)) {
            f.setEdging(FontEdging.ANTI_ALIAS);
            f.setSubpixel(true);
            float drawX = centered ? (x - f.measureTextWidth(text) * 0.5F) : x;
            c.drawString(text, drawX, baselineY, f, p);
        }
    }

    private static String trimLabel(String s, int maxChars) {
        if (s == null) return "";
        return s.length() <= maxChars ? s : (s.substring(0, Math.max(1, maxChars - 1)) + "..");
    }

    // ══════════════════════════════════════════════════════════════════
    // 静态深井天文巨轮雕塑绘制分发
    // ══════════════════════════════════════════════════════════════════

    private static void paint(Canvas c, Art art) {
        switch (art) {
            case WELL_FLOOR_ENAMEL -> paintWellFloorEnamel(c);
            case WALL_INNER_REHAUT -> paintWallInnerRehaut(c);
            case WALL_OUTER_CASE -> paintWallOuterCase(c);
            case WATCH_BEZEL_GRAND -> paintWatchBezelGrand(c);
            case WATCH_CROSS_BRIDGE -> paintWatchCrossBridge(c);
            case WATCH_CROWN -> paintWatchCrown(c);
            case REPEATER_PUSHER -> paintRepeaterPusher(c);
            case HACKING_LEVER -> paintHackingLever(c);
            case RESUME_ARC_CLASP -> paintResumeArcClasp(c);
            case SUBDIAL_FRAME -> paintSubdialFrame(c);
            case MOONPHASE_DISC -> paintMoonphaseDisc(c);
            case MOONPHASE_MASK -> paintMoonphaseMask(c);
            case GEAR_MAIN_36 -> paintPrecisionGear(c, 340F, 36, 154F, 136F, 114F, 34F, 6, BRASS_RAMP, true);
            case GEAR_SECOND_24 -> paintPrecisionGear(c, 260F, 24, 118F, 101F, 82F, 25F, 5, ROSE_GOLD_RAMP, true);
            case GEAR_THIRD_18 -> paintPrecisionGear(c, 200F, 18, 89F, 74F, 58F, 19F, 5, BRASS_RAMP, false);
            case GEAR_FOURTH_16 -> paintPrecisionGear(c, 230F, 16, 102F, 86F, 68F, 22F, 5, BLUED_STEEL_RAMP, true);
            case GEAR_ESCAPE_15 -> paintEscapementWheel(c);
            case TOURBILLON_OUTER -> paintTourbillonOuter(c);
            case TOURBILLON_BALANCE -> paintTourbillonBalance(c);
            case HAND_HOUR -> paintBreguetHand(c, 40F, 260F, 96F, 26F, BRASS_RAMP, 6.2F);
            case HAND_MINUTE -> paintBreguetHand(c, 34F, 340F, 140F, 30F, BRASS_RAMP, 4.6F);
            case HAND_SECOND -> paintSecondHand(c);
            case HAND_RATTRAPANTE -> paintRattrapanteHand(c);
            case LOCK_CLASP -> paintLockClasp(c);
            case LEAVE_BUTTON -> paintLeaveButton(c);
            case LOUPE_RING -> paintLoupeRing(c);
            case FLAG_MINI_FRAME -> paintFlagMiniFrame(c);
            case BADGE -> {
                try (Paint fill = new Paint().setAntiAlias(true).setColor(0xFFFFFFFF)) {
                    c.drawRRect(RRect.makeLTRB(0, 0, 64, 24, 12), fill);
                }
            }
            case SWITCH_TRACK_ON -> paintSwitchTrack(c, true);
            case SWITCH_TRACK_OFF -> paintSwitchTrack(c, false);
            case SWITCH_KNOB -> paintSwitchKnob(c);
        }
    }

    /** 第 1 层：深邃午夜大明火珐琅星穹井底 + 日内瓦 72 线太阳机刻纹 + 暗金星轨。 */
    private static void paintWellFloorEnamel(Canvas c) {
        ensureFonts();
        float cx = 420F, cy = 420F, r = 408F;
        try (Paint enamel = new Paint().setAntiAlias(true).setShader(Shader.makeRadialGradient(
                cx - 40F, cy - 60F, r * 1.15F,
                new int[]{0xFF192B56, 0xFF101C3A, 0xFF0A1125, 0xFF060914},
                new float[]{0.0F, 0.42F, 0.78F, 1.0F}));
             Paint guilloche = strokePaint(0x1EE8C272, 1.0F);
             Paint orbitLine = strokePaint(0x3CD9A441, 1.3F);
             Paint orbitFine = strokePaint(0x26A8C8F4, 1.0F);
             Paint rimShadow = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(34F)
                     .setColor(0x9904050B);
             Paint starDot = new Paint().setAntiAlias(true).setColor(0xBBFFF2C6);
             Paint starBlue = new Paint().setAntiAlias(true).setColor(0x88A6CEFA)) {
            c.drawCircle(cx, cy, r, enamel);
            // 72 束同心日内瓦机刻太阳放射纹
            for (int i = 0; i < 72; i++) {
                float a = i * Mth.TWO_PI / 72.0F;
                c.drawLine(cx + Mth.cos(a) * 56F, cy + Mth.sin(a) * 56F,
                        cx + Mth.cos(a) * (r - 12F), cy + Mth.sin(a) * (r - 12F), guilloche);
            }
            // 同心天文赤经与黄道暗金环
            c.drawCircle(cx, cy, 130F, orbitLine);
            c.drawCircle(cx, cy, 248F, orbitLine);
            c.drawCircle(cx, cy, 344F, orbitLine);
            c.drawCircle(cx, cy - 34F, 266F, orbitFine);
            c.drawCircle(cx, cy + 28F, 212F, orbitFine);

            // 精致星图星座连线与微星点
            float[][] stars = {
                    {195, 220}, {248, 178}, {312, 194}, {284, 262},
                    {565, 206}, {622, 248}, {648, 314}, {582, 294},
                    {174, 520}, {228, 578}, {290, 542},
                    {592, 544}, {654, 588}, {616, 650},
                    {368, 702}, {440, 728}, {496, 692}
            };
            try (Paint constLine = strokePaint(0x28FCE6A8, 1.0F)) {
                int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {4, 5}, {5, 6}, {6, 7}, {8, 9}, {9, 10}, {11, 12}, {12, 13}, {14, 15}, {15, 16}};
                for (int[] e : edges) {
                    c.drawLine(stars[e[0]][0], stars[e[0]][1], stars[e[1]][0], stars[e[1]][1], constLine);
                }
            }
            for (int i = 0; i < stars.length; i++) {
                drawDiamondPath(c, stars[i][0], stars[i][1], (i % 3 == 0) ? 4.2F : 2.8F,
                        (i % 2 == 0) ? starDot : starBlue);
            }
            // 表井四周自然深凹内阴影
            c.drawCircle(cx, cy, r - 15F, rimShadow);
        }
        drawSkijaText(c, "CALIBRE HOROLOGIUM · RRE-1924", cx, cy + 292F, 18F, displayFont, 0x66FCE6A8, true);
    }

    /** 第 2 层：96 段透视圆柱黄铜内影壁（Rehaut），带 60 格精细竖向车削分度线与上下亮金倒角。 */
    private static void paintWallInnerRehaut(Canvas c) {
        float w = 1024F, h = 160F;
        try (Paint body = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(
                0, 0, 0, h,
                new int[]{0xFF2E221D, 0xFF191522, 0xFF110E19, 0xFF07070E},
                new float[]{0.0F, 0.25F, 0.72F, 1.0F}));
             Paint metallicSweep = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(
                     0, 0, w, 0,
                     new int[]{0x18FCE6A8, 0x42FCE6A8, 0x10FCE6A8, 0x389AC2F5, 0x18FCE6A8},
                     new float[]{0.0F, 0.24F, 0.52F, 0.78F, 1.0F}));
             Paint topLip = brassFill(0, 0, w, 14, BRASS_RAMP);
             Paint botLip = brassFill(0, h - 10, w, h, BRASS_RAMP);
             Paint flute = strokePaint(0x4AD9A441, 1.6F);
             Paint majorFlute = strokePaint(0x99FCE6A8, 2.8F);
             Paint midBand = strokePaint(0x36FCE6A8, 1.2F)) {
            c.drawRect(Rect.makeLTRB(0, 0, w, h), body);
            c.drawRect(Rect.makeLTRB(0, 0, w, h), metallicSweep);
            c.drawRect(Rect.makeLTRB(0, 0, w, 12F), topLip);
            c.drawRect(Rect.makeLTRB(0, h - 8F, w, h), botLip);
            c.drawLine(0, 44F, w, 44F, midBand);
            c.drawLine(0, h - 36F, w, h - 36F, midBand);
            // 60 枚精密内壁分度刻线（每 5 格加粗）
            for (int i = 0; i < 60; i++) {
                float x = (i / 60.0F) * w;
                boolean major = (i % 5 == 0);
                c.drawLine(x, 14F, x, major ? h - 12F : 72F, major ? majorFlute : flute);
            }
        }
    }

    /** 96 段表壳外侧宝玑钱币纹滚花黄铜壁。 */
    private static void paintWallOuterCase(Canvas c) {
        float w = 1024F, h = 128F;
        try (Paint base = brassFill(0, 0, 0, h, new int[]{0xFF8C5B24, 0xFFE6BE6A, 0xFF5D3E1C, 0xFF2D1E12});
             Paint ridge = strokePaint(0x66341D0A, 2.2F);
             Paint hi = strokePaint(0x66FFF4CE, 1.4F);
             Paint topRim = brassFill(0, 0, w, 12, BRASS_RAMP)) {
            c.drawRect(Rect.makeLTRB(0, 0, w, h), base);
            for (int i = 0; i < 120; i++) {
                float x = (i / 120.0F) * w;
                c.drawLine(x, 12F, x, h - 8F, ridge);
                c.drawLine(x + 2.2F, 12F, x + 2.2F, h - 8F, hi);
            }
            c.drawRect(Rect.makeLTRB(0, 0, w, 12F), topRim);
        }
    }

    /** 第 6 层：巨型外圈刻度表壳（含 60 分度火车轨 + 12 枚立雕菱标 + 烤蓝钢音簧圈）。 */
    private static void paintWatchBezelGrand(Canvas c) {
        ensureFonts();
        float cx = 490F, cy = 490F;
        try (Paint caseRing = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(62F)
                .setShader(Shader.makeLinearGradient(40, 40, 940, 940, CASE_DARK_RAMP, null));
             Paint outerBrass = brassStroke(24, 24, 956, 956, 8.5F, BRASS_RAMP);
             Paint midBrass = brassStroke(52, 52, 928, 928, 3.6F, BRASS_RAMP);
             Paint innerBrass = brassStroke(86, 86, 894, 894, 6.0F, BRASS_RAMP);
             Paint gongSteel = brassStroke(98, 98, 882, 882, 3.8F, BLUED_STEEL_RAMP);
             Paint track = strokePaint(0x66D9A441, 2.0F)) {
            c.drawCircle(cx, cy, 434F, caseRing);
            c.drawCircle(cx, cy, 466F, outerBrass);
            c.drawCircle(cx, cy, 454F, midBrass);
            c.drawCircle(cx, cy, 403F, innerBrass);
            c.drawCircle(cx, cy, 415F, track);
            c.drawArc(98F, 98F, 882F, 882F, 152F, 306F, false, gongSteel);
        }
        try (Paint minor = strokePaint(0x88D9A441, 2.2F);
             Paint major = brassStroke(60, 60, 920, 920, 5.2F, BRASS_RAMP);
             Paint jewel = brassFill(40, 40, 940, 940, BRASS_RAMP)) {
            for (int i = 0; i < 60; i++) {
                float a = (float) (i * Math.PI * 2.0 / 60.0 - Math.PI * 0.5);
                float ca = Mth.cos(a), sa = Mth.sin(a);
                boolean quarter = (i % 15 == 0);
                boolean hour = (i % 5 == 0);
                float r0 = quarter ? 409F : (hour ? 414F : 424F);
                float r1 = 448F;
                c.drawLine(cx + ca * r0, cy + sa * r0, cx + ca * r1, cy + sa * r1, hour ? major : minor);
                if (quarter) {
                    drawDiamondPath(c, cx + ca * 432F, cy + sa * 432F, 11.0F, jewel);
                } else if (hour) {
                    drawDiamondPath(c, cx + ca * 432F, cy + sa * 432F, 6.0F, jewel);
                }
            }
        }
        // 蓝宝石镜面极细双弧高光
        try (Paint crystal = strokePaint(0x3CE6F2FF, 5.0F)) {
            c.drawArc(114F, 114F, 866F, 866F, 202F, 64F, false, crystal);
            c.drawArc(114F, 114F, 866F, 866F, 20F, 42F, false, crystal);
        }
    }

    /** 第 5 层：雕塑级十字镂空主弧桥 + 4 颗金托红宝石轴承 + 烤蓝钢螺钉。 */
    private static void paintWatchCrossBridge(Canvas c) {
        float cx = 410F, cy = 410F;
        try (Paint fill = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(26F)
                .setShader(Shader.makeLinearGradient(30, 30, 790, 790, CASE_DARK_RAMP, null));
             Paint rim = brassStroke(30, 30, 790, 790, 3.6F, BRASS_RAMP);
             Paint thin = strokePaint(0x66D9A441, 2.2F)) {
            // 上下雕塑弧桥
            c.drawArc(120F, 120F, 700F, 700F, 206F, 128F, false, fill);
            c.drawArc(120F, 120F, 700F, 700F, 206F, 128F, false, rim);
            c.drawArc(142F, 142F, 678F, 678F, 26F, 128F, false, fill);
            c.drawArc(142F, 142F, 678F, 678F, 26F, 128F, false, rim);
            // 水平主横桥（托起中央双轴悬浮陀飞轮）
            c.drawLine(34F, cy, 296F, cy, fill);
            c.drawLine(524F, cy, 786F, cy, fill);
            c.drawLine(34F, cy - 12F, 296F, cy - 12F, rim);
            c.drawLine(34F, cy + 12F, 296F, cy + 12F, rim);
            c.drawLine(524F, cy - 12F, 786F, cy - 12F, rim);
            c.drawLine(524F, cy + 12F, 786F, cy + 12F, rim);
            // 中央陀飞轮精雕承托环
            c.drawCircle(cx, cy, 114F, fill);
            c.drawCircle(cx, cy, 127F, rim);
            c.drawCircle(cx, cy, 101F, rim);
            c.drawCircle(cx, cy, 296F, thin);
        }
        drawRubyJewel(c, 82F, cy, 11.0F);
        drawRubyJewel(c, 738F, cy, 11.0F);
        drawRubyJewel(c, cx, 122F, 11.5F);
        drawRubyJewel(c, cx, 678F, 11.5F);
        drawBluedScrew(c, 160F, cy, 6.5F);
        drawBluedScrew(c, 660F, cy, 6.5F);
        drawBluedScrew(c, 266F, cy, 6.0F);
        drawBluedScrew(c, 554F, cy, 6.0F);
    }

    private static void paintWatchCrown(Canvas c) {
        try (Paint bow = brassStroke(16, 8, 132, 72, 8.0F, BRASS_RAMP);
             Paint bowHi = strokePaint(0x99FFF6D4, 2.2F)) {
            c.drawOval(Rect.makeLTRB(22F, 12F, 126F, 72F), bow);
            c.drawArc(24F, 14F, 124F, 70F, 205F, 130F, false, bowHi);
        }
        try (Paint neck = brassFill(56, 68, 92, 110, BRASS_RAMP);
             Paint neckRim = strokePaint(0xAA42270E, 1.8F)) {
            c.drawRRect(RRect.makeLTRB(58F, 68F, 90F, 108F, 4F), neck);
            c.drawRRect(RRect.makeLTRB(58F, 68F, 90F, 108F, 4F), neckRim);
        }
        try (Paint crown = brassFill(36, 42, 112, 76, BRASS_RAMP);
             Paint knurl = strokePaint(0x994A2C11, 2.0F);
             Paint crownRim = strokePaint(0xDDFCE5A6, 1.8F)) {
            RRect knob = RRect.makeLTRB(38F, 44F, 110F, 74F, 11F);
            c.drawRRect(knob, crown);
            for (float kx = 46F; kx <= 102F; kx += 8F) {
                c.drawLine(kx, 45F, kx, 73F, knurl);
            }
            c.drawRRect(knob, crownRim);
        }
    }

    private static void paintRepeaterPusher(Canvas c) {
        try (Paint collar = brassFill(12, 12, 46, 52, BLUED_STEEL_RAMP);
             Paint body = brassFill(38, 8, 88, 56, BRASS_RAMP);
             Paint knurl = strokePaint(0x994E2F12, 2.0F);
             Paint hi = strokePaint(0xDDFFF4CE, 1.6F)) {
            c.drawRRect(RRect.makeLTRB(12F, 14F, 48F, 50F, 6F), collar);
            RRect cap = RRect.makeLTRB(38F, 8F, 88F, 56F, 12F);
            c.drawRRect(cap, body);
            for (float y = 16F; y <= 48F; y += 7F) {
                c.drawLine(44F, y, 82F, y, knurl);
            }
            c.drawRRect(cap, hi);
        }
        drawRubyJewel(c, 63F, 32F, 5.5F);
    }

    private static void paintHackingLever(Canvas c) {
        try (Paint steel = brassFill(8, 10, 100, 46, BLUED_STEEL_RAMP);
             Paint steelHi = strokePaint(0xDDCEE6FF, 1.8F);
             Paint brassTab = brassFill(6, 12, 36, 44, BRASS_RAMP);
             Paint brassRim = strokePaint(0xDDFCE5A6, 1.6F)) {
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(28F, 23F).lineTo(98F, 20F).lineTo(102F, 28F)
                        .lineTo(98F, 36F).lineTo(28F, 33F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, steel);
                    c.drawPath(p, steelHi);
                }
            }
            c.drawRRect(RRect.makeLTRB(6F, 12F, 34F, 44F, 10F), brassTab);
            c.drawRRect(RRect.makeLTRB(6F, 12F, 34F, 44F, 10F), brassRim);
        }
        drawRubyJewel(c, 54F, 28F, 5.8F);
        drawBluedScrew(c, 20F, 28F, 3.6F);
    }

    /** 6 点内沿一体月牙合盖返回弧（Resume Arc Clasp）。 */
    private static void paintResumeArcClasp(Canvas c) {
        ensureFonts();
        float w = 360F, h = 96F;
        try (PathBuilder pb = new PathBuilder()) {
            pb.moveTo(22F, 18F)
                    .quadTo(w * 0.5F, 38F, w - 22F, 18F)
                    .lineTo(w - 6F, 52F)
                    .quadTo(w * 0.5F, 92F, 6F, 52F)
                    .closePath();
            try (Path p = pb.detach();
                 Paint fill = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(
                         0, 14, 0, h, new int[]{0xEC261E2C, 0xF2120E18}, null));
                 Paint rim = brassStroke(8, 12, w - 8, h - 6, 3.0F, BRASS_RAMP);
                 Paint inner = strokePaint(0x66FCE6A8, 1.3F)) {
                c.drawPath(p, fill);
                c.drawPath(p, rim);
                c.drawArc(38F, -24F, w - 38F, 76F, 24F, 132F, false, inner);
            }
        }
        drawRubyJewel(c, 42F, 48F, 5.2F);
        drawRubyJewel(c, w - 42F, 48F, 5.2F);
        drawSkijaText(c, "合盖返回  [E]", w * 0.5F, 62F, 26F, cjkBold, 0xFFFFF4D2, true);
    }

    /** 高奢复杂子表盘底座框（8 点动储 & 4 点悬停活体视窗共用）。 */
    private static void paintSubdialFrame(Canvas c) {
        float cx = 115F, cy = 115F;
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeRadialGradient(
                cx - 12F, cy - 16F, 108F,
                new int[]{0xEA182038, 0xEE0F1322, 0xF4080A14}, new float[]{0F, 0.65F, 1F}));
             Paint outerBrass = brassStroke(10, 10, 220, 220, 4.8F, BRASS_RAMP);
             Paint innerRing = strokePaint(0x66D9A441, 1.5F);
             Paint tick = strokePaint(0x77FCE6A8, 1.4F)) {
            c.drawCircle(cx, cy, 102F, bg);
            c.drawCircle(cx, cy, 102F, outerBrass);
            c.drawCircle(cx, cy, 90F, innerRing);
            for (int i = 0; i < 24; i++) {
                float a = i * Mth.TWO_PI / 24.0F;
                float r0 = (i % 6 == 0) ? 84F : 88F;
                c.drawLine(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * 96F, cy + Mth.sin(a) * 96F, tick);
            }
        }
        drawBluedScrew(c, cx, 19F, 3.2F);
        drawBluedScrew(c, cx, 211F, 3.2F);
    }

    private static void paintMoonphaseDisc(Canvas c) {
        float cx = 90F, cy = 90F;
        try (Paint enamel = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx, cy, 86F, ENAMEL_NIGHT_RAMP, new float[]{0F, 0.45F, 0.8F, 1F}));
             Paint goldRim = brassStroke(6, 6, 174, 174, 3.6F, BRASS_RAMP);
             Paint moonFill = brassFill(36, 18, 144, 162, BRASS_RAMP);
             Paint moonGlow = new Paint().setAntiAlias(true).setColor(0x55FCE6A8);
             Paint star = new Paint().setAntiAlias(true).setColor(0xEEFFF5CE);
             Paint starDim = new Paint().setAntiAlias(true).setColor(0x88B8D8FF)) {
            c.drawCircle(cx, cy, 84F, enamel);
            c.drawCircle(cx, cy, 84F, goldRim);
            for (int sign : new int[]{-1, 1}) {
                float my = cy + sign * 44F;
                c.drawCircle(cx, my, 23F, moonGlow);
                c.drawCircle(cx, my, 19F, moonFill);
                try (Paint crater = new Paint().setAntiAlias(true).setColor(0x367A4D1D)) {
                    c.drawCircle(cx - 5F, my - 4F, 4.8F, crater);
                    c.drawCircle(cx + 6F, my + 4.5F, 3.4F, crater);
                }
            }
            float[][] stars = {
                    {40, 62, 4.5F}, {52, 106, 3.2F}, {34, 90, 3.6F},
                    {140, 70, 4.4F}, {128, 108, 3.2F}, {146, 94, 3.0F},
                    {62, 44, 2.8F}, {118, 134, 2.8F}, {64, 132, 3.2F}, {120, 44, 3.2F}
            };
            for (int i = 0; i < stars.length; i++) {
                drawDiamondPath(c, stars[i][0], stars[i][1], stars[i][2], i % 2 == 0 ? star : starDim);
            }
        }
    }

    private static void paintMoonphaseMask(Canvas c) {
        Path outer;
        try (PathBuilder ob = new PathBuilder()) {
            ob.addOval(Rect.makeLTRB(10F, 10F, 250F, 250F));
            outer = ob.detach();
        }
        Path clipTop;
        try (PathBuilder tb = new PathBuilder()) {
            tb.addRect(Rect.makeLTRB(0F, 0F, 260F, 130F));
            clipTop = tb.detach();
        }
        Path window;
        try (PathBuilder wb = new PathBuilder()) {
            wb.addCircle(130F, 130F, 92F);
            window = wb.detach();
        }
        Path clouds;
        try (PathBuilder cb = new PathBuilder()) {
            cb.addCircle(80F, 138F, 46F);
            cb.addCircle(180F, 138F, 46F);
            cb.addRect(Rect.makeLTRB(0F, 124F, 260F, 144F));
            clouds = cb.detach();
        }
        try (Path halfBody = Path.makeCombining(outer, clipTop, PathOp.INTERSECT);
             Path aperture = Path.makeCombining(window, clouds, PathOp.DIFFERENCE);
             Path maskShape = (halfBody != null && aperture != null)
                     ? Path.makeCombining(halfBody, aperture, PathOp.DIFFERENCE) : null) {
            outer.close();
            clipTop.close();
            window.close();
            clouds.close();
            if (maskShape != null) {
                try (Paint darkPlate = new Paint().setAntiAlias(true)
                        .setShader(Shader.makeLinearGradient(12, 10, 248, 134, CASE_DARK_RAMP, null));
                     Paint goldEdge = brassStroke(12, 10, 248, 134, 3.6F, BRASS_RAMP)) {
                    c.drawPath(maskShape, darkPlate);
                    c.drawPath(maskShape, goldEdge);
                }
            }
            if (aperture != null) {
                try (Paint innerGold = brassStroke(32, 32, 228, 128, 2.8F, BRASS_RAMP)) {
                    c.drawPath(aperture, innerGold);
                }
            }
        }
        drawRubyJewel(c, 32F, 110F, 5.2F);
        drawRubyJewel(c, 228F, 110F, 5.2F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 深井主轮系、双轴悬浮陀飞轮与宝玑指针
    // ══════════════════════════════════════════════════════════════════

    private static void paintPrecisionGear(Canvas c, float size, int teeth, float outerR, float rootR,
                                           float innerRimR, float hubR, int spokes, int[] metalRamp, boolean rubyCenter) {
        float cx = size * 0.5F, cy = size * 0.5F;
        Path gearOuter = buildGearOuterPath(cx, cy, teeth, outerR, rootR);
        Path cutouts = buildSpokeCutoutsPath(cx, cy, innerRimR, hubR, spokes);
        try (Path wheel = Path.makeCombining(gearOuter, cutouts, PathOp.DIFFERENCE)) {
            gearOuter.close();
            cutouts.close();
            if (wheel != null) {
                try (Paint fill = brassFill(cx - outerR, cy - outerR, cx + outerR, cy + outerR, metalRamp);
                     Paint edge = strokePaint(0xBBFFF4CE, 1.8F)) {
                    c.drawPath(wheel, fill);
                    c.drawPath(wheel, edge);
                }
            }
        }
        try (Paint groove = strokePaint(0x773B240E, 2.0F)) {
            c.drawCircle(cx, cy, (rootR + innerRimR) * 0.5F, groove);
        }
        if (rubyCenter) {
            drawRubyJewel(c, cx, cy, Math.max(8.0F, hubR * 0.44F));
        } else {
            try (Paint hole = new Paint().setColor(0xFF0E0B16).setAntiAlias(true)) {
                c.drawCircle(cx, cy, hubR * 0.36F, hole);
            }
        }
    }

    private static void paintEscapementWheel(Canvas c) {
        float cx = 95F, cy = 95F;
        int teeth = 15;
        try (PathBuilder pb = new PathBuilder();
             Paint fill = brassFill(12, 12, 178, 178, ROSE_GOLD_RAMP);
             Paint rim = strokePaint(0xCCFFE4CC, 1.8F)) {
            double step = Math.PI * 2.0 / teeth;
            for (int i = 0; i < teeth; i++) {
                double a0 = i * step;
                double aTip = a0 + step * 0.48;
                double aBack = a0 + step * 0.32;
                float x0 = cx + (float) Math.cos(a0) * 58F;
                float y0 = cy + (float) Math.sin(a0) * 58F;
                float xt = cx + (float) Math.cos(aTip) * 85F;
                float yt = cy + (float) Math.sin(aTip) * 85F;
                float xb = cx + (float) Math.cos(aBack) * 62F;
                float yb = cy + (float) Math.sin(aBack) * 62F;
                if (i == 0) pb.moveTo(x0, y0);
                else pb.lineTo(x0, y0);
                pb.lineTo(xt, yt).lineTo(xb, yb);
            }
            pb.closePath();
            try (Path p = pb.detach()) {
                c.drawPath(p, fill);
                c.drawPath(p, rim);
            }
        }
        try (Paint ring = brassStroke(42, 42, 148, 148, 6.0F, ROSE_GOLD_RAMP);
             Paint clear = new Paint().setColor(0xFF0F162C).setAntiAlias(true)) {
            c.drawCircle(cx, cy, 48F, clear);
            c.drawCircle(cx, cy, 48F, ring);
            for (int i = 0; i < 3; i++) {
                float a = (float) (i * Math.PI * 2.0 / 3.0);
                c.drawLine(cx, cy, cx + Mth.cos(a) * 48F, cy + Mth.sin(a) * 48F, ring);
            }
        }
        drawRubyJewel(c, cx, cy, 9.5F);
    }

    /** 双轴悬浮陀飞轮外旋转笼框（匀速公转）。 */
    private static void paintTourbillonOuter(Canvas c) {
        float cx = 120F, cy = 120F;
        try (Paint outer = brassStroke(16, 16, 224, 224, 7.0F, BRASS_RAMP);
             Paint arm = brassStroke(24, 24, 216, 216, 5.2F, BRASS_RAMP);
             Paint screw = brassFill(14, 14, 226, 226, BRASS_RAMP)) {
            c.drawCircle(cx, cy, 96F, outer);
            for (int i = 0; i < 3; i++) {
                float a = (float) (i * Math.PI * 2.0 / 3.0 - Math.PI * 0.5);
                c.drawLine(cx + Mth.cos(a) * 20F, cy + Mth.sin(a) * 20F,
                        cx + Mth.cos(a) * 96F, cy + Mth.sin(a) * 96F, arm);
                float sa = a + (float) (Math.PI / 3.0);
                c.drawCircle(cx + Mth.cos(sa) * 102F, cy + Mth.sin(sa) * 102F, 5.2F, screw);
            }
        }
        drawRubyJewel(c, cx, cy, 11.5F);
    }

    /** 双轴悬浮陀飞轮内高频振荡摆轮 + 烤蓝钢阿基米德游丝（4Hz 真实往复振荡！）。 */
    private static void paintTourbillonBalance(Canvas c) {
        float cx = 90F, cy = 90F;
        try (Paint rim = brassStroke(16, 16, 164, 164, 4.4F, ROSE_GOLD_RAMP);
             Paint spiralPaint = brassStroke(32, 32, 148, 148, 2.8F, BLUED_STEEL_RAMP);
             Paint weight = brassFill(12, 12, 168, 168, BRASS_RAMP)) {
            c.drawCircle(cx, cy, 68F, rim);
            c.drawLine(cx - 68F, cy, cx + 68F, cy, rim);
            for (int i = 0; i < 12; i++) {
                float a = i * Mth.TWO_PI / 12.0F;
                c.drawCircle(cx + Mth.cos(a) * 73F, cy + Mth.sin(a) * 73F, 3.0F, weight);
            }
            try (PathBuilder sp = new PathBuilder()) {
                for (int k = 0; k <= 72; k++) {
                    float t = k / 72.0F;
                    float ang = t * Mth.TWO_PI * 3.0F;
                    float r = 14.0F + t * 40.0F;
                    float px = cx + Mth.cos(ang) * r;
                    float py = cy + Mth.sin(ang) * r;
                    if (k == 0) sp.moveTo(px, py);
                    else sp.lineTo(px, py);
                }
                try (Path p = sp.detach()) {
                    c.drawPath(p, spiralPaint);
                }
            }
        }
    }

    private static void paintBreguetHand(Canvas c, float w, float h, float tipLen, float tailLen,
                                         int[] ramp, float width) {
        float cx = w * 0.5F, cy = h * 0.5F;
        try (Paint fill = brassFill(cx - width, cy - tipLen, cx + width, cy + tailLen, ramp);
             Paint stroke = brassStroke(cx - width, cy - tipLen, cx + width, cy + tailLen, 3.6F, ramp)) {
            c.drawLine(cx, cy + tailLen, cx, cy - tipLen + 32F, stroke);
            c.drawCircle(cx, cy - tipLen + 23F, 8.8F, stroke);
            try (PathBuilder tip = new PathBuilder()) {
                tip.moveTo(cx, cy - tipLen).lineTo(cx + 4.4F, cy - tipLen + 15F)
                        .lineTo(cx - 4.4F, cy - tipLen + 15F).closePath();
                try (Path p = tip.detach()) {
                    c.drawPath(p, fill);
                }
            }
            c.drawCircle(cx, cy, 8.0F, fill);
        }
    }

    private static void paintSecondHand(Canvas c) {
        float cx = 12F, cy = 185F;
        try (Paint crimson = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE)
                .setStrokeWidth(2.6F).setColor(0xFFE6545C);
             Paint gold = brassFill(5, 130, 19, 235, BRASS_RAMP)) {
            c.drawLine(cx, cy + 44F, cx, cy - 162F, crimson);
            drawDiamondPath(c, cx, cy + 34F, 7.2F, gold);
            c.drawCircle(cx, cy, 6.0F, gold);
        }
    }

    private static void paintRattrapanteHand(Canvas c) {
        float cx = 18F, cy = 200F;
        try (Paint shaft = brassStroke(12, 16, 24, 260, 4.0F, BLUED_STEEL_RAMP);
             Paint tipGold = brassFill(8, 8, 28, 56, BRASS_RAMP);
             Paint tailRing = brassStroke(10, 230, 26, 260, 3.2F, BLUED_STEEL_RAMP)) {
            c.drawLine(cx, cy + 42F, cx, cy - 166F, shaft);
            try (PathBuilder tip = new PathBuilder()) {
                tip.moveTo(cx, cy - 188F).lineTo(cx + 9.2F, cy - 158F)
                        .lineTo(cx, cy - 165F).lineTo(cx - 9.2F, cy - 158F).closePath();
                try (Path p = tip.detach()) {
                    c.drawPath(p, tipGold);
                }
            }
            c.drawCircle(cx, cy + 52F, 9.0F, tailRing);
        }
        drawRubyJewel(c, cx, cy, 7.2F);
    }

    /** 无管理权限时横锁在右弧铭砖上的烤蓝钢防误触锁扣。 */
    private static void paintLockClasp(Canvas c) {
        float w = 220F, h = 136F;
        try (Paint bar = brassFill(10, 48, w - 10, 88, BLUED_STEEL_RAMP);
             Paint barHi = strokePaint(0xDDCEE6FF, 1.8F);
             Paint collar = brassFill(76, 38, 144, 98, BRASS_RAMP);
             Paint collarRim = strokePaint(0xDDFFF4CE, 1.6F)) {
            // 横向蓝钢锁梁
            c.drawRRect(RRect.makeLTRB(8F, 58F, w - 8F, 78F, 6F), bar);
            c.drawRRect(RRect.makeLTRB(8F, 58F, w - 8F, 78F, 6F), barHi);
            // 中央锁芯黄铜护壳
            c.drawRRect(RRect.makeLTRB(86F, 46F, 134F, 90F, 10F), collar);
            c.drawRRect(RRect.makeLTRB(86F, 46F, 134F, 90F, 10F), collarRim);
        }
        drawRubyJewel(c, w * 0.5F, h * 0.5F, 8.5F);
        drawBluedScrew(c, 22F, h * 0.5F, 4.2F);
        drawBluedScrew(c, w - 22F, h * 0.5F, 4.2F);
    }

    /** 左下红漆八角释放开关（离开大厅）。 */
    private static void paintLeaveButton(Canvas c) {
        ensureFonts();
        float w = 104F, h = 104F;
        Path oct = buildChamferedBox(8F, 8F, w - 8F, h - 8F, 22F, 22F, 22F, 22F);
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeRadialGradient(
                w * 0.5F, h * 0.42F, 52F,
                new int[]{0xEE5E1D29, 0xF02B1018, 0xF4160A10}, new float[]{0F, 0.65F, 1F}));
             Paint rim = brassStroke(8, 8, w - 8, h - 8, 3.0F, ROSE_GOLD_RAMP);
             Paint icon = strokePaint(0xFFFFD8DE, 3.6F)) {
            c.drawPath(oct, bg);
            c.drawPath(oct, rim);
            // 简洁电源释放符
            c.drawArc(32F, 26F, 72F, 66F, -52F, 284F, false, icon);
            c.drawLine(52F, 20F, 52F, 42F, icon);
        } finally {
            oct.close();
        }
        drawSkijaText(c, "离开", w * 0.5F, 86F, 16F, cjkBold, 0xFFF2D2D8, true);
    }

    private static void paintLoupeRing(Canvas c) {
        float cx = 74F, cy = 74F;
        try (Paint body = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(11F)
                .setShader(Shader.makeLinearGradient(8, 8, 140, 140, CASE_DARK_RAMP, null));
             Paint outerBrass = brassStroke(6, 6, 142, 142, 3.2F, BRASS_RAMP);
             Paint innerBrass = brassStroke(16, 16, 132, 132, 2.0F, BRASS_RAMP);
             Paint reticle = strokePaint(0x88FCE6A8, 1.2F);
             Paint sheen = strokePaint(0x50E8F4FF, 2.4F)) {
            c.drawCircle(cx, cy, 63F, body);
            c.drawCircle(cx, cy, 69F, outerBrass);
            c.drawCircle(cx, cy, 57F, innerBrass);
            c.drawLine(cx - 52F, cy, cx - 16F, cy, reticle);
            c.drawLine(cx + 16F, cy, cx + 52F, cy, reticle);
            c.drawLine(cx, cy - 52F, cx, cy - 16F, reticle);
            c.drawLine(cx, cy + 16F, cx, cy + 52F, reticle);
            for (int i = 0; i < 36; i++) {
                float a = i * Mth.TWO_PI / 36.0F;
                float r0 = (i % 9 == 0) ? 49F : 53F;
                c.drawLine(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * 56.5F, cy + Mth.sin(a) * 56.5F, reticle);
            }
            c.drawArc(20F, 20F, 128F, 128F, 210F, 55F, false, sheen);
        }
        drawRubyJewel(c, cx, 10F, 3.2F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 通用几何与高光工具
    // ══════════════════════════════════════════════════════════════════

    private static int[] rampFor(MetalTone tone) {
        return switch (tone) {
            case BRASS -> BRASS_RAMP;
            case ROSE_GOLD -> ROSE_GOLD_RAMP;
            case BLUED_STEEL -> BLUED_STEEL_RAMP;
        };
    }

    private static Path buildChamferedBox(float x0, float y0, float x1, float y1,
                                          float tl, float tr, float br, float bl) {
        try (PathBuilder pb = new PathBuilder()) {
            pb.moveTo(x0 + tl, y0)
                    .lineTo(x1 - tr, y0)
                    .lineTo(x1, y0 + tr)
                    .lineTo(x1, y1 - br)
                    .lineTo(x1 - br, y1)
                    .lineTo(x0 + bl, y1)
                    .lineTo(x0, y1 - bl)
                    .lineTo(x0, y0 + tl)
                    .closePath();
            return pb.detach();
        }
    }

    private static Path buildGearOuterPath(float cx, float cy, int teeth, float outerR, float rootR) {
        try (PathBuilder pb = new PathBuilder()) {
            double step = Math.PI * 2.0 / teeth;
            for (int i = 0; i < teeth; i++) {
                double a0 = i * step;
                double a1 = a0 + step * 0.16;
                double a2 = a0 + step * 0.34;
                double a3 = a0 + step * 0.52;
                double a4 = a0 + step * 0.72;
                float x0 = cx + (float) Math.cos(a0) * rootR;
                float y0 = cy + (float) Math.sin(a0) * rootR;
                float x1 = cx + (float) Math.cos(a1) * outerR;
                float y1 = cy + (float) Math.sin(a1) * outerR;
                float x2 = cx + (float) Math.cos(a2) * outerR;
                float y2 = cy + (float) Math.sin(a2) * outerR;
                float x3 = cx + (float) Math.cos(a3) * rootR;
                float y3 = cy + (float) Math.sin(a3) * rootR;
                float x4 = cx + (float) Math.cos(a4) * rootR;
                float y4 = cy + (float) Math.sin(a4) * rootR;
                if (i == 0) pb.moveTo(x0, y0);
                else pb.lineTo(x0, y0);
                pb.lineTo(x1, y1).lineTo(x2, y2).lineTo(x3, y3).lineTo(x4, y4);
            }
            pb.closePath();
            return pb.detach();
        }
    }

    private static Path buildSpokeCutoutsPath(float cx, float cy, float innerRimR, float hubR, int spokes) {
        try (PathBuilder pb = new PathBuilder()) {
            double step = Math.PI * 2.0 / spokes;
            double halfSpoke = Math.min(0.24, step * 0.17);
            for (int i = 0; i < spokes; i++) {
                double a0 = i * step + halfSpoke;
                double a1 = (i + 1) * step - halfSpoke;
                int arcSteps = 8;
                for (int k = 0; k <= arcSteps; k++) {
                    double a = a0 + (a1 - a0) * k / arcSteps;
                    float px = cx + (float) Math.cos(a) * innerRimR;
                    float py = cy + (float) Math.sin(a) * innerRimR;
                    if (k == 0) pb.moveTo(px, py);
                    else pb.lineTo(px, py);
                }
                for (int k = arcSteps; k >= 0; k--) {
                    double a = a0 + (a1 - a0) * k / arcSteps;
                    pb.lineTo(cx + (float) Math.cos(a) * hubR, cy + (float) Math.sin(a) * hubR);
                }
                pb.closePath();
            }
            return pb.detach();
        }
    }

    private static void drawRubyJewel(Canvas c, float cx, float cy, float r) {
        try (Paint setting = brassFill(cx - r * 1.4F, cy - r * 1.4F, cx + r * 1.4F, cy + r * 1.4F, BRASS_RAMP);
             Paint ruby = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeRadialGradient(cx - r * 0.3F, cy - r * 0.3F, r * 1.3F,
                             new int[]{0xFFFF9CA8, 0xFFC8243E, 0xFF5A0A1B}, new float[]{0F, 0.55F, 1F}));
             Paint spec = new Paint().setColor(0xCCFFFFFF).setAntiAlias(true)) {
            c.drawCircle(cx, cy, r * 1.35F, setting);
            c.drawCircle(cx, cy, r, ruby);
            c.drawCircle(cx - r * 0.28F, cy - r * 0.28F, r * 0.28F, spec);
        }
    }

    private static void drawBluedScrew(Canvas c, float cx, float cy, float r) {
        try (Paint head = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx - r * 0.3F, cy - r * 0.3F, r * 1.35F,
                        new int[]{0xFFB8DCFF, 0xFF3E6299, 0xFF17243D}, new float[]{0F, 0.58F, 1F}));
             Paint slot = strokePaint(0xCC0C1220, Math.max(1.0F, r * 0.34F))) {
            c.drawCircle(cx, cy, r, head);
            c.drawLine(cx - r * 0.72F, cy - r * 0.32F, cx + r * 0.72F, cy + r * 0.32F, slot);
        }
    }

    private static void drawDiamondPath(Canvas c, float cx, float cy, float r, Paint paint) {
        try (PathBuilder pb = new PathBuilder()) {
            pb.moveTo(cx, cy - r).lineTo(cx + r, cy).lineTo(cx, cy + r).lineTo(cx - r, cy).closePath();
            try (Path p = pb.detach()) {
                c.drawPath(p, paint);
            }
        }
    }

    private static void paintFlagMiniFrame(Canvas c) {
        float w = 44F, h = 52F;
        RRect outer = RRect.makeLTRB(2F, 2F, w - 2F, h - 2F, 5F);
        RRect inner = RRect.makeLTRB(4.5F, 4.5F, w - 4.5F, h - 4.5F, 3.5F);
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(0, 0, 0, h,
                new int[]{0xEC1B1726, 0xF20D0B14}, null));
             Paint border = brassStroke(2F, 2F, w - 2F, h - 2F, 2.0F, BRASS_RAMP);
             Paint innerRim = strokePaint(0x55FCE6A8, 1.0F);
             Paint topGlow = new Paint().setAntiAlias(true).setColor(0x99FCE6A8)) {
            c.drawRRect(outer, bg);
            c.drawRRect(outer, border);
            c.drawRRect(inner, innerRim);
            c.drawLine(7F, 4F, w - 7F, 4F, topGlow);
        }
    }

    private static void paintSwitchTrack(Canvas c, boolean on) {
        float w = 56F, h = 24F;
        float r = (h - 4F) * 0.5F;
        RRect track = RRect.makeLTRB(2F, 2F, w - 2F, h - 2F, r);
        RRect recess = RRect.makeLTRB(4.5F, 4.5F, w - 4.5F, h - 4.5F, r - 2.5F);
        int[] fillColors = on
                ? new int[]{0xFF1F5D46, 0xFF2B8461, 0xFF1D543F}
                : new int[]{0xFF14111D, 0xFF1C1726, 0xFF100D17};
        int edgeColor = on ? 0xFFE3C172 : 0xFF6B5946;
        try (Paint bg = new Paint().setAntiAlias(true).setShader(Shader.makeLinearGradient(0, 2F, 0, h - 2F,
                fillColors, null));
             Paint border = strokePaint(edgeColor, 1.8F);
             Paint innerShadow = strokePaint(on ? 0x44FCE6A8 : 0x4406050A, 1.1F)) {
            c.drawRRect(track, bg);
            c.drawRRect(recess, innerShadow);
            c.drawRRect(track, border);
        }
    }

    private static void paintSwitchKnob(Canvas c) {
        float cx = 10F, cy = 10F, r = 8.2F;
        try (Paint shadow = new Paint().setAntiAlias(true).setColor(0x66050408);
             Paint body = new Paint().setAntiAlias(true).setShader(Shader.makeRadialGradient(
                     cx - 2.2F, cy - 2.4F, r * 1.45F,
                     new int[]{0xFFFFFBF0, 0xFFF2DFB5, 0xFFB88D48},
                     new float[]{0.0F, 0.58F, 1.0F}));
             Paint rim = strokePaint(0xAA785525, 1.0F);
             Paint spec = new Paint().setAntiAlias(true).setColor(0xCCFFFFFF)) {
            c.drawCircle(cx, cy + 0.9F, r, shadow);
            c.drawCircle(cx, cy, r, body);
            c.drawCircle(cx, cy, r - 0.5F, rim);
            c.drawCircle(cx - 2.3F, cy - 2.5F, 2.2F, spec);
        }
    }

    private static Paint brassFill(float x0, float y0, float x1, float y1, int[] ramp) {
        return new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(x0, y0, x1, y1, ramp, null));
    }

    private static Paint brassStroke(float x0, float y0, float x1, float y1, float width, int[] ramp) {
        return new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(width)
                .setShader(Shader.makeLinearGradient(x0, y0, x1, y1, ramp, null));
    }

    private static Paint strokePaint(int color, float width) {
        return new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(width).setColor(color);
    }
}
