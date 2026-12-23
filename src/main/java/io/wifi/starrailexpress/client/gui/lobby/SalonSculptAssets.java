package io.wifi.starrailexpress.client.gui.lobby;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.PathOp;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import io.wifi.starrailexpress.SRE;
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

import java.lang.ref.WeakReference;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;

/**
 * <b>午夜大复杂怀表 · 无限行星齿轮环 Skija 3× 超采样雕塑库</b>。
 *
 * <p>
 * 离屏烘焙并缓存全套瑞士天文怀表与行星功能齿轮零件：带外圈微啮合齿的镂空主表壳、
 * 12 点滚花表冠、9 点三问滑栓与双音锤、8 点烤蓝钢止秒拨片、午夜珐琅月相盘与双云金框遮罩、
 * 表芯 5 枚真齿比镂空齿轮、宝玑陀飞轮、宝玑指针与烤蓝钢双追针、3 种金属行星功能齿环、
 * 劳斯莱斯式水平静止悬浮轴心盖、烤蓝钢机械锁死销钉、月牙合盖弹扣与制表师寸镜。
 * 渲染期零 Skija 栅格化开销，支持 F3+T 自动释放重建。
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
            0xFF211C28, 0xFF110F17, 0xFF1C1724, 0xFF0C0A11
    };
    private static final int[] ENAMEL_NIGHT_RAMP = {
            0xFF090E1E, 0xFF132245, 0xFF1A3160, 0xFF0B1328
    };

    public enum Art {
        WATCH_DRIVE_RING(332, 332, 2),
        WATCH_BEZEL(332, 332, 2),
        WATCH_CROWN(108, 92, 3),
        WATCH_BRIDGE(280, 280, 2),
        REPEATER_SLIDE(34, 84, 3),
        REPEATER_HAMMER(56, 36, 3),
        HACKING_LEVER(64, 34, 3),
        MOONPHASE_DISC(96, 96, 3),
        MOONPHASE_MASK(104, 58, 3),
        GEAR_MAIN_24(144, 144, 3),
        GEAR_SECOND_18(116, 116, 3),
        GEAR_THIRD_12(88, 88, 3),
        GEAR_FOURTH_16(104, 104, 3),
        GEAR_ESCAPE_15(92, 92, 3),
        TOURBILLON_CAGE(128, 128, 3),
        HAND_HOUR(24, 120, 3),
        HAND_MINUTE(20, 152, 3),
        HAND_SECOND(16, 164, 3),
        HAND_RATTRAPANTE(24, 176, 3),
        SAT_GEAR_BRASS(140, 140, 3),
        SAT_GEAR_ROSE(140, 140, 3),
        SAT_GEAR_BLUE(140, 140, 3),
        SAT_HUB_CAP(112, 112, 3),
        SAT_LOCK_PIN(74, 36, 3),
        CLASP_BUTTON(184, 36, 3),
        LOUPE_RING(128, 128, 3);

        public final int width, height, oversample;

        Art(int width, int height, int oversample) {
            this.width = width;
            this.height = height;
            this.oversample = oversample;
        }
    }

    private static final EnumMap<Art, BakedArt> CACHE = new EnumMap<>(Art.class);
    private static final EnumSet<Art> FAILED = EnumSet.noneOf(Art.class);
    private static WeakReference<ResourceManager> cachedManager = new WeakReference<>(null);
    private static boolean lifecycleRegistered;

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
        CACHE.clear();
        FAILED.clear();
        cachedManager = new WeakReference<>(null);
    }

    public static boolean draw(GuiGraphics g, Art art, int x, int y, int w, int h, int color) {
        if (art == null || w <= 0 || h <= 0 || (color >>> 24) == 0) {
            return false;
        }
        BakedArt baked = get(art);
        if (baked == null) {
            return false;
        }
        baked.draw(g, x, y, w, h, color, false);
        return true;
    }

    public static boolean drawRotated(GuiGraphics g, Art art, float cx, float cy, float w, float h,
                                      float degrees, int color) {
        if (art == null || w <= 0.5F || h <= 0.5F || (color >>> 24) == 0) {
            return false;
        }
        BakedArt baked = get(art);
        if (baked == null) {
            return false;
        }
        baked.drawRotated(g, cx, cy, w, h, degrees, color);
        return true;
    }

    @Nullable
    private static BakedArt get(Art art) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return null;
        }
        ResourceManager mgr = client.getResourceManager();
        if (mgr != cachedManager.get()) {
            for (BakedArt b : CACHE.values()) {
                b.release(client);
            }
            CACHE.clear();
            FAILED.clear();
            cachedManager = new WeakReference<>(mgr);
        }
        if (FAILED.contains(art)) {
            return null;
        }
        BakedArt baked = CACHE.get(art);
        if (baked == null) {
            baked = CinemaUiBridge.bakeSkija("orrery_v3/" + art.name().toLowerCase(Locale.ROOT),
                    art.width, art.height, art.oversample, canvas -> paint(canvas, art));
            if (baked == null) {
                FAILED.add(art);
                return null;
            }
            CACHE.put(art, baked);
        }
        return baked;
    }

    private static void paint(Canvas c, Art art) {
        switch (art) {
            case WATCH_DRIVE_RING -> paintWatchDriveRing(c);
            case WATCH_BEZEL -> paintWatchBezel(c);
            case WATCH_CROWN -> paintWatchCrown(c);
            case WATCH_BRIDGE -> paintWatchBridge(c);
            case REPEATER_SLIDE -> paintRepeaterSlide(c);
            case REPEATER_HAMMER -> paintRepeaterHammer(c);
            case HACKING_LEVER -> paintHackingLever(c);
            case MOONPHASE_DISC -> paintMoonphaseDisc(c);
            case MOONPHASE_MASK -> paintMoonphaseMask(c);
            case GEAR_MAIN_24 -> paintPrecisionGear(c, 144F, 24, 62F, 52F, 43F, 14F, 6, BRASS_RAMP, true);
            case GEAR_SECOND_18 -> paintPrecisionGear(c, 116F, 18, 50F, 41F, 33F, 11F, 5, ROSE_GOLD_RAMP, true);
            case GEAR_THIRD_12 -> paintPrecisionGear(c, 88F, 12, 37F, 29F, 22F, 8.5F, 4, BRASS_RAMP, false);
            case GEAR_FOURTH_16 -> paintPrecisionGear(c, 104F, 16, 44F, 36F, 28F, 10F, 5, BLUED_STEEL_RAMP, true);
            case GEAR_ESCAPE_15 -> paintEscapementWheel(c);
            case TOURBILLON_CAGE -> paintTourbillonCage(c);
            case HAND_HOUR -> paintBreguetHand(c, 24F, 120F, 44F, 12F, BRASS_RAMP, 3.6F);
            case HAND_MINUTE -> paintBreguetHand(c, 20F, 152F, 60F, 14F, BRASS_RAMP, 2.7F);
            case HAND_SECOND -> paintSecondHand(c);
            case HAND_RATTRAPANTE -> paintRattrapanteHand(c);
            case SAT_GEAR_BRASS -> paintSatelliteGear(c, 20, 6, BRASS_RAMP);
            case SAT_GEAR_ROSE -> paintSatelliteGear(c, 18, 5, ROSE_GOLD_RAMP);
            case SAT_GEAR_BLUE -> paintSatelliteGear(c, 16, 5, BLUED_STEEL_RAMP);
            case SAT_HUB_CAP -> paintSatelliteHubCap(c);
            case SAT_LOCK_PIN -> paintSatelliteLockPin(c);
            case CLASP_BUTTON -> paintClaspButton(c);
            case LOUPE_RING -> paintLoupeRing(c);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 旋转 72 齿外啮合驱动齿环 & 固定正位镂空主表壳（刻度稳正、外齿真转！）
    // ══════════════════════════════════════════════════════════════════

    private static void paintWatchDriveRing(Canvas c) {
        float cx = 166F, cy = 166F;
        try (PathBuilder pb = new PathBuilder();
             Paint toothFill = brassFill(6, 6, 326, 326, BRASS_RAMP);
             Paint toothRim = strokePaint(0x99FFF4CE, 0.95F)) {
            int teeth = 72;
            double step = Math.PI * 2.0 / teeth;
            for (int i = 0; i < teeth; i++) {
                double a0 = i * step;
                double a1 = a0 + step * 0.22;
                double a2 = a0 + step * 0.44;
                double a3 = a0 + step * 0.66;
                float rIn = 152F, rOut = 161F;
                float x0 = cx + (float) Math.cos(a0) * rIn;
                float y0 = cy + (float) Math.sin(a0) * rIn;
                float x1 = cx + (float) Math.cos(a1) * rOut;
                float y1 = cy + (float) Math.sin(a1) * rOut;
                float x2 = cx + (float) Math.cos(a2) * rOut;
                float y2 = cy + (float) Math.sin(a2) * rOut;
                float x3 = cx + (float) Math.cos(a3) * rIn;
                float y3 = cy + (float) Math.sin(a3) * rIn;
                if (i == 0) pb.moveTo(x0, y0);
                else pb.lineTo(x0, y0);
                pb.lineTo(x1, y1).lineTo(x2, y2).lineTo(x3, y3);
            }
            pb.closePath();
            try (Path p = pb.detach();
                 Path hole = makeCirclePath(cx, cy, 144F);
                 Path ring = Path.makeCombining(p, hole, PathOp.DIFFERENCE)) {
                if (ring != null) {
                    c.drawPath(ring, toothFill);
                    c.drawPath(ring, toothRim);
                }
            }
        }
    }

    private static void paintWatchBezel(Canvas c) {
        float cx = 166F, cy = 166F;
        // 外圈暗曜石台阶表环（中央 R < 118 完全透明镂空！）
        try (Paint caseRing = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(26F)
                .setShader(Shader.makeLinearGradient(22, 22, 310, 310, CASE_DARK_RAMP, null));
             Paint outerBrass = brassStroke(14, 14, 318, 318, 3.4F, BRASS_RAMP);
             Paint midBrass = brassStroke(26, 26, 306, 306, 1.7F, BRASS_RAMP);
             Paint innerBrass = brassStroke(38, 38, 294, 294, 2.4F, BRASS_RAMP);
             Paint gongSteel = brassStroke(44, 44, 288, 288, 1.7F, BLUED_STEEL_RAMP);
             Paint chapterTrack = strokePaint(0x66D9A441, 1.0F)) {
            c.drawCircle(cx, cy, 134F, caseRing);
            c.drawCircle(cx, cy, 149F, outerBrass);
            c.drawCircle(cx, cy, 143F, midBrass);
            c.drawCircle(cx, cy, 121F, innerBrass);
            c.drawCircle(cx, cy, 126F, chapterTrack);
            c.drawArc(49F, 49F, 283F, 283F, 155F, 305F, false, gongSteel);
        }
        // 60 枚精密火车轨式分钟分度刻度 + 12 枚主小时菱形时标
        try (Paint minorTick = strokePaint(0x88D9A441, 1.1F);
             Paint majorTick = brassStroke(30, 30, 302, 302, 2.5F, BRASS_RAMP);
             Paint jewelGold = brassFill(22, 22, 310, 310, BRASS_RAMP)) {
            for (int i = 0; i < 60; i++) {
                float a = (float) (i * Math.PI * 2.0 / 60.0 - Math.PI * 0.5);
                float ca = Mth.cos(a), sa = Mth.sin(a);
                boolean quarter = (i % 15 == 0);
                boolean hour = (i % 5 == 0);
                float r0 = quarter ? 123F : (hour ? 125F : 129F);
                float r1 = 140F;
                c.drawLine(cx + ca * r0, cy + sa * r0, cx + ca * r1, cy + sa * r1,
                        hour ? majorTick : minorTick);
                if (quarter) {
                    drawDiamondPath(c, cx + ca * 133F, cy + sa * 133F, 5.0F, jewelGold);
                } else if (hour) {
                    c.drawCircle(cx + ca * 133F, cy + sa * 133F, 2.2F, jewelGold);
                }
            }
        }
        try (Paint crystal = strokePaint(0x38E6F2FF, 2.2F)) {
            c.drawArc(48F, 48F, 284F, 284F, 200F, 68F, false, crystal);
            c.drawArc(48F, 48F, 284F, 284F, 22F, 44F, false, crystal);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 顶部表冠 / 弧桥 / 三问滑栓 / 音锤 / 止秒拨片 / 月相窗
    // ══════════════════════════════════════════════════════════════════

    private static void paintWatchCrown(Canvas c) {
        try (Paint bow = brassStroke(12, 6, 96, 56, 5.8F, BRASS_RAMP);
             Paint bowHi = strokePaint(0x88FFF6D4, 1.5F)) {
            c.drawOval(Rect.makeLTRB(16F, 10F, 92F, 58F), bow);
            c.drawArc(18F, 12F, 90F, 56F, 205F, 130F, false, bowHi);
        }
        try (Paint neck = brassFill(42, 56, 66, 90, BRASS_RAMP);
             Paint neckRim = strokePaint(0x9942270E, 1.2F)) {
            c.drawRRect(RRect.makeLTRB(43F, 56F, 65F, 88F, 3F), neck);
            c.drawRRect(RRect.makeLTRB(43F, 56F, 65F, 88F, 3F), neckRim);
        }
        try (Paint crown = brassFill(28, 34, 80, 62, BRASS_RAMP);
             Paint knurl = strokePaint(0x884A2C11, 1.4F);
             Paint crownRim = strokePaint(0xCCFCE5A6, 1.2F)) {
            RRect knob = RRect.makeLTRB(30F, 36F, 78F, 60F, 9F);
            c.drawRRect(knob, crown);
            for (float kx = 36F; kx <= 72F; kx += 6F) {
                c.drawLine(kx, 37F, kx, 59F, knurl);
            }
            c.drawRRect(knob, crownRim);
        }
    }

    private static void paintWatchBridge(Canvas c) {
        float cx = 140F, cy = 140F;
        try (Paint bridgeFill = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(9.5F)
                .setShader(Shader.makeLinearGradient(20, 20, 260, 260, CASE_DARK_RAMP, null));
             Paint bridgeRim = brassStroke(20, 20, 260, 260, 1.6F, BRASS_RAMP);
             Paint delicateArc = strokePaint(0x55D9A441, 1.1F)) {
            c.drawArc(54F, 54F, 226F, 226F, 205F, 130F, false, bridgeFill);
            c.drawArc(54F, 54F, 226F, 226F, 205F, 130F, false, bridgeRim);
            c.drawArc(64F, 64F, 216F, 216F, 28F, 124F, false, bridgeFill);
            c.drawArc(64F, 64F, 216F, 216F, 28F, 124F, false, bridgeRim);
            c.drawLine(28F, cy, 108F, cy, bridgeFill);
            c.drawLine(172F, cy, 252F, cy, bridgeFill);
            c.drawLine(28F, cy - 4.5F, 108F, cy - 4.5F, bridgeRim);
            c.drawLine(28F, cy + 4.5F, 108F, cy + 4.5F, bridgeRim);
            c.drawLine(172F, cy - 4.5F, 252F, cy - 4.5F, bridgeRim);
            c.drawLine(172F, cy + 4.5F, 252F, cy + 4.5F, bridgeRim);
            c.drawCircle(cx, cy, 34F, delicateArc);
            c.drawCircle(cx, cy, 94F, delicateArc);
        }
        drawRubyJewel(c, 42F, cy, 4.2F);
        drawRubyJewel(c, 238F, cy, 4.2F);
        drawRubyJewel(c, cx, 56F, 4.6F);
        drawRubyJewel(c, cx, 218F, 4.6F);
    }

    private static void paintRepeaterSlide(Canvas c) {
        try (Paint slotBg = new Paint().setAntiAlias(true).setColor(0xDD131018);
             Paint slotRim = brassStroke(8, 4, 30, 80, 1.6F, BRASS_RAMP);
             Paint body = brassFill(4, 14, 28, 70, BRASS_RAMP);
             Paint knurl = strokePaint(0xAA4E2F12, 1.5F);
             Paint hi = strokePaint(0xCCFFF4CE, 1.2F)) {
            c.drawRRect(RRect.makeLTRB(14F, 6F, 29F, 78F, 6F), slotBg);
            c.drawRRect(RRect.makeLTRB(14F, 6F, 29F, 78F, 6F), slotRim);
            RRect knob = RRect.makeLTRB(4F, 18F, 25F, 64F, 7F);
            c.drawRRect(knob, body);
            for (float y = 26F; y <= 56F; y += 5F) {
                c.drawLine(6F, y, 22F, y, knurl);
            }
            c.drawRRect(knob, hi);
        }
        drawRubyJewel(c, 14.5F, 41F, 3.4F);
    }

    private static void paintRepeaterHammer(Canvas c) {
        try (Paint arm = brassFill(4, 6, 52, 30, BRASS_RAMP);
             Paint rim = strokePaint(0xCCFFF5CF, 1.1F);
             Paint tip = brassFill(38, 6, 54, 26, ROSE_GOLD_RAMP)) {
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(10F, 18F).lineTo(28F, 14F).lineTo(42F, 11F)
                        .lineTo(44F, 21F).lineTo(28F, 22F).lineTo(10F, 21F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, arm);
                    c.drawPath(p, rim);
                }
            }
            c.drawRRect(RRect.makeLTRB(40F, 8F, 52F, 24F, 4F), tip);
            c.drawRRect(RRect.makeLTRB(40F, 8F, 52F, 24F, 4F), rim);
            c.drawCircle(11F, 19.5F, 4.5F, arm);
            c.drawCircle(11F, 19.5F, 4.5F, rim);
        }
        drawBluedScrew(c, 28F, 18F, 3.2F);
    }

    private static void paintHackingLever(Canvas c) {
        try (Paint steel = brassFill(4, 6, 60, 28, BLUED_STEEL_RAMP);
             Paint steelHi = strokePaint(0xCCBEE0FF, 1.1F);
             Paint brassTab = brassFill(4, 8, 22, 26, BRASS_RAMP);
             Paint brassRim = strokePaint(0xCCFCE5A6, 1.1F)) {
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(16F, 15F).lineTo(58F, 13.5F).lineTo(60F, 17F)
                        .lineTo(58F, 20.5F).lineTo(16F, 19F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, steel);
                    c.drawPath(p, steelHi);
                }
            }
            c.drawRRect(RRect.makeLTRB(4F, 9F, 20F, 25F, 6F), brassTab);
            c.drawRRect(RRect.makeLTRB(4F, 9F, 20F, 25F, 6F), brassRim);
        }
        drawRubyJewel(c, 32F, 17F, 3.6F);
        drawBluedScrew(c, 12F, 17F, 2.2F);
    }

    private static void paintMoonphaseDisc(Canvas c) {
        float cx = 48F, cy = 48F;
        try (Paint enamel = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx, cy, 46F, ENAMEL_NIGHT_RAMP, new float[]{0F, 0.45F, 0.8F, 1F}));
             Paint goldRim = brassStroke(4, 4, 92, 92, 2.2F, BRASS_RAMP);
             Paint moonFill = brassFill(20, 10, 76, 86, BRASS_RAMP);
             Paint moonGlow = new Paint().setAntiAlias(true).setColor(0x55FCE6A8);
             Paint star = new Paint().setAntiAlias(true).setColor(0xEEFFF5CE);
             Paint starDim = new Paint().setAntiAlias(true).setColor(0x88B8D8FF)) {
            c.drawCircle(cx, cy, 44F, enamel);
            c.drawCircle(cx, cy, 44F, goldRim);
            for (int sign : new int[]{-1, 1}) {
                float my = cy + sign * 24F;
                c.drawCircle(cx, my, 12.5F, moonGlow);
                c.drawCircle(cx, my, 10.2F, moonFill);
                try (Paint crater = new Paint().setAntiAlias(true).setColor(0x337A4D1D)) {
                    c.drawCircle(cx - 2.6F, my - 2.0F, 2.6F, crater);
                    c.drawCircle(cx + 3.2F, my + 2.4F, 1.9F, crater);
                }
            }
            float[][] stars = {
                    {22, 34, 2.6F}, {28, 56, 1.8F}, {18, 48, 2.0F},
                    {74, 38, 2.5F}, {68, 58, 1.9F}, {78, 50, 1.7F},
                    {33, 24, 1.5F}, {63, 72, 1.5F}, {34, 70, 1.8F}, {64, 24, 1.8F}
            };
            for (int i = 0; i < stars.length; i++) {
                drawDiamondPath(c, stars[i][0], stars[i][1], stars[i][2], i % 2 == 0 ? star : starDim);
            }
        }
    }

    private static void paintMoonphaseMask(Canvas c) {
        Path outer;
        try (PathBuilder ob = new PathBuilder()) {
            ob.addOval(Rect.makeLTRB(4F, 4F, 100F, 100F));
            outer = ob.detach();
        }
        Path clipTop;
        try (PathBuilder tb = new PathBuilder()) {
            tb.addRect(Rect.makeLTRB(0F, 0F, 104F, 52F));
            clipTop = tb.detach();
        }
        Path window;
        try (PathBuilder wb = new PathBuilder()) {
            wb.addCircle(52F, 52F, 37F);
            window = wb.detach();
        }
        Path clouds;
        try (PathBuilder cb = new PathBuilder()) {
            cb.addCircle(32F, 56F, 19F);
            cb.addCircle(72F, 56F, 19F);
            cb.addRect(Rect.makeLTRB(0F, 50F, 104F, 60F));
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
                        .setShader(Shader.makeLinearGradient(6, 4, 98, 54, CASE_DARK_RAMP, null));
                     Paint goldEdge = brassStroke(6, 4, 98, 54, 1.8F, BRASS_RAMP)) {
                    c.drawPath(maskShape, darkPlate);
                    c.drawPath(maskShape, goldEdge);
                }
            }
            if (aperture != null) {
                try (Paint innerGold = brassStroke(14, 14, 90, 52, 1.4F, BRASS_RAMP)) {
                    c.drawPath(aperture, innerGold);
                }
            }
        }
        drawRubyJewel(c, 13F, 44F, 2.4F);
        drawRubyJewel(c, 91F, 44F, 2.4F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 表芯齿轮族、陀飞轮、宝玑指针与烤蓝钢双追针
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
                     Paint edge = strokePaint(0x99FFF2C6, 1.0F)) {
                    c.drawPath(wheel, fill);
                    c.drawPath(wheel, edge);
                }
            }
        }
        try (Paint groove = strokePaint(0x663B240E, 1.1F)) {
            c.drawCircle(cx, cy, (rootR + innerRimR) * 0.5F, groove);
        }
        if (rubyCenter) {
            drawRubyJewel(c, cx, cy, Math.max(4.0F, hubR * 0.42F));
        } else {
            try (Paint hole = new Paint().setColor(0xFF14101B).setAntiAlias(true)) {
                c.drawCircle(cx, cy, hubR * 0.36F, hole);
            }
        }
    }

    private static void paintEscapementWheel(Canvas c) {
        float cx = 46F, cy = 46F;
        int teeth = 15;
        try (PathBuilder pb = new PathBuilder();
             Paint fill = brassFill(8, 8, 84, 84, ROSE_GOLD_RAMP);
             Paint rim = strokePaint(0xBBFFE0C8, 1.0F)) {
            double step = Math.PI * 2.0 / teeth;
            for (int i = 0; i < teeth; i++) {
                double a0 = i * step;
                double aTip = a0 + step * 0.48;
                double aBack = a0 + step * 0.32;
                float x0 = cx + (float) Math.cos(a0) * 28F;
                float y0 = cy + (float) Math.sin(a0) * 28F;
                float xt = cx + (float) Math.cos(aTip) * 41F;
                float yt = cy + (float) Math.sin(aTip) * 41F;
                float xb = cx + (float) Math.cos(aBack) * 30F;
                float yb = cy + (float) Math.sin(aBack) * 30F;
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
        try (Paint ring = brassStroke(20, 20, 72, 72, 3.2F, ROSE_GOLD_RAMP);
             Paint clear = new Paint().setColor(0xFF12101A).setAntiAlias(true)) {
            c.drawCircle(cx, cy, 24F, clear);
            c.drawCircle(cx, cy, 24F, ring);
            for (int i = 0; i < 3; i++) {
                float a = (float) (i * Math.PI * 2.0 / 3.0);
                c.drawLine(cx, cy, cx + Mth.cos(a) * 24F, cy + Mth.sin(a) * 24F, ring);
            }
        }
        drawRubyJewel(c, cx, cy, 4.8F);
    }

    private static void paintTourbillonCage(Canvas c) {
        float cx = 64F, cy = 64F;
        try (Paint outer = brassStroke(12, 12, 116, 116, 3.4F, BRASS_RAMP);
             Paint inner = brassStroke(26, 26, 102, 102, 1.5F, BLUED_STEEL_RAMP);
             Paint arm = brassStroke(16, 16, 112, 112, 2.8F, BRASS_RAMP);
             Paint screw = brassFill(10, 10, 118, 118, BRASS_RAMP)) {
            c.drawCircle(cx, cy, 48F, outer);
            c.drawCircle(cx, cy, 35F, inner);
            for (int i = 0; i < 3; i++) {
                float a = (float) (i * Math.PI * 2.0 / 3.0 - Math.PI * 0.5);
                c.drawLine(cx + Mth.cos(a) * 11F, cy + Mth.sin(a) * 11F,
                        cx + Mth.cos(a) * 48F, cy + Mth.sin(a) * 48F, arm);
                float sa = a + (float) (Math.PI / 3.0);
                c.drawCircle(cx + Mth.cos(sa) * 51.5F, cy + Mth.sin(sa) * 51.5F, 2.5F, screw);
            }
            try (PathBuilder spiral = new PathBuilder()) {
                for (int k = 0; k <= 60; k++) {
                    float t = k / 60.0F;
                    float ang = t * Mth.TWO_PI * 2.6F;
                    float r = 9.0F + t * 22.0F;
                    float px = cx + Mth.cos(ang) * r;
                    float py = cy + Mth.sin(ang) * r;
                    if (k == 0) spiral.moveTo(px, py);
                    else spiral.lineTo(px, py);
                }
                try (Path p = spiral.detach()) {
                    c.drawPath(p, inner);
                }
            }
        }
        drawRubyJewel(c, cx, cy, 6.2F);
    }

    private static void paintBreguetHand(Canvas c, float w, float h, float tipLen, float tailLen,
                                         int[] ramp, float width) {
        float cx = w * 0.5F, cy = h * 0.5F;
        try (Paint fill = brassFill(cx - width, cy - tipLen, cx + width, cy + tailLen, ramp);
             Paint stroke = brassStroke(cx - width, cy - tipLen, cx + width, cy + tailLen, 1.8F, ramp)) {
            c.drawLine(cx, cy + tailLen, cx, cy - tipLen + 16F, stroke);
            c.drawCircle(cx, cy - tipLen + 11.5F, 4.4F, stroke);
            try (PathBuilder tip = new PathBuilder()) {
                tip.moveTo(cx, cy - tipLen).lineTo(cx + 2.2F, cy - tipLen + 7.5F)
                        .lineTo(cx - 2.2F, cy - tipLen + 7.5F).closePath();
                try (Path p = tip.detach()) {
                    c.drawPath(p, fill);
                }
            }
            c.drawCircle(cx, cy, 4.0F, fill);
        }
    }

    private static void paintSecondHand(Canvas c) {
        float cx = 8F, cy = 82F;
        try (Paint crimson = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE)
                .setStrokeWidth(1.5F).setColor(0xFFE05258);
             Paint gold = brassFill(4, 60, 12, 108, BRASS_RAMP)) {
            c.drawLine(cx, cy + 20F, cx, cy - 72F, crimson);
            drawDiamondPath(c, cx, cy + 16F, 3.8F, gold);
            c.drawCircle(cx, cy, 3.2F, gold);
        }
    }

    /** 烤蓝钢双追针（Rattrapante）：鼠标悬停任意行星功能齿轮时实时弹射瞄准！ */
    private static void paintRattrapanteHand(Canvas c) {
        float cx = 12F, cy = 88F;
        try (Paint shaft = brassStroke(8, 8, 16, 120, 2.2F, BLUED_STEEL_RAMP);
             Paint tipGold = brassFill(6, 4, 18, 28, BRASS_RAMP);
             Paint tailRing = brassStroke(7, 104, 17, 118, 1.8F, BLUED_STEEL_RAMP)) {
            c.drawLine(cx, cy + 20F, cx, cy - 72F, shaft);
            // 针尖镂空鎏金菱箭
            try (PathBuilder tip = new PathBuilder()) {
                tip.moveTo(cx, cy - 82F).lineTo(cx + 4.8F, cy - 68F)
                        .lineTo(cx, cy - 71.5F).lineTo(cx - 4.8F, cy - 68F).closePath();
                try (Path p = tip.detach()) {
                    c.drawPath(p, tipGold);
                }
            }
            // 尾部平衡圆环
            c.drawCircle(cx, cy + 24F, 4.5F, tailRing);
        }
        drawRubyJewel(c, cx, cy, 3.8F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 行星功能齿轮三件套：外啮合齿环 / 劳斯莱斯悬浮轴心盖 / 蓝钢锁死销钉
    // ══════════════════════════════════════════════════════════════════

    /** 行星功能齿轮外圈旋转齿环（中央镂空给水平静止悬浮轴心盖，露出精雕辐条与外齿！）。 */
    private static void paintSatelliteGear(Canvas c, int teeth, int spokes, int[] ramp) {
        float cx = 70F, cy = 70F;
        Path outer = buildGearOuterPath(cx, cy, teeth, 66F, 57F);
        Path cutouts = buildSpokeCutoutsPath(cx, cy, 48.5F, 30F, spokes);
        try (Path wheel = Path.makeCombining(outer, cutouts, PathOp.DIFFERENCE)) {
            outer.close();
            cutouts.close();
            if (wheel != null) {
                try (Paint fill = brassFill(6, 6, 134, 134, ramp);
                     Paint rim = strokePaint(0xBBFFF4CE, 1.2F)) {
                    c.drawPath(wheel, fill);
                    c.drawPath(wheel, rim);
                }
            }
        }
        // 外环精细同心车削亮环与齿根微槽
        try (Paint groove = strokePaint(0x7736200D, 1.3F);
             Paint innerHi = strokePaint(0x88FFF6D4, 1.0F)) {
            c.drawCircle(cx, cy, 52.8F, groove);
            c.drawCircle(cx, cy, 49.0F, innerHi);
        }
    }

    /** 劳斯莱斯悬浮式水平静止宝石轴心盖（居中压在旋转齿环上，保障中文名刀刻般清晰不晕眼！）。 */
    private static void paintSatelliteHubCap(Canvas c) {
        float cx = 56F, cy = 56F;
        try (Paint shadow = new Paint().setAntiAlias(true).setColor(0x8807060C);
             Paint dial = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeRadialGradient(cx - 8F, cy - 10F, 52F,
                             new int[]{0xF2241E2E, 0xF416121F, 0xF80D0A14}, new float[]{0F, 0.65F, 1F}));
             Paint outerBrass = brassStroke(8, 8, 104, 104, 3.0F, BRASS_RAMP);
             Paint innerHair = strokePaint(0x66D9A441, 1.0F);
             Paint gloss = strokePaint(0x30FFFFFF, 1.6F)) {
            c.drawCircle(cx, cy, 49.5F, shadow);
            c.drawCircle(cx, cy, 46.5F, dial);
            c.drawCircle(cx, cy, 46.5F, outerBrass);
            c.drawCircle(cx, cy, 41.0F, innerHair);
            c.drawArc(16F, 16F, 96F, 96F, 210F, 72F, false, gloss);
        }
        // 上下两颗微缩烤蓝钢定位螺钉
        drawBluedScrew(c, cx, 14.5F, 2.3F);
        drawBluedScrew(c, cx, 97.5F, 2.3F);
    }

    /** 无管理权限时楔入行星功能齿轮齿缝的「烤蓝钢机械锁死销钉」（齿牙被真实卡死不转！）。 */
    private static void paintSatelliteLockPin(Canvas c) {
        try (Paint pin = brassFill(6, 8, 66, 28, BLUED_STEEL_RAMP);
             Paint pinHi = strokePaint(0xCCBEE0FF, 1.2F);
             Paint collar = brassFill(38, 6, 56, 30, BRASS_RAMP);
             Paint collarRim = strokePaint(0xCCFFF4CE, 1.1F)) {
            // 左端楔入齿缝的尖楔插销
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(4F, 18F).lineTo(22F, 12F).lineTo(54F, 12F)
                        .lineTo(54F, 24F).lineTo(22F, 24F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, pin);
                    c.drawPath(p, pinHi);
                }
            }
            // 黄铜定位箍环与外端红宝石警戒拉头
            c.drawRRect(RRect.makeLTRB(40F, 8F, 54F, 28F, 3F), collar);
            c.drawRRect(RRect.makeLTRB(40F, 8F, 54F, 28F, 3F), collarRim);
            c.drawCircle(61F, 18F, 7.5F, collar);
            c.drawCircle(61F, 18F, 7.5F, collarRim);
        }
        drawRubyJewel(c, 61F, 18F, 4.6F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 月牙合盖弹扣 & 制表师黄铜寸镜
    // ══════════════════════════════════════════════════════════════════

    private static void paintClaspButton(Canvas c) {
        try (Paint base = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(4, 4, 180, 32, CASE_DARK_RAMP, null));
             Paint outerRim = brassStroke(3, 3, 181, 33, 2.0F, BRASS_RAMP);
             Paint innerRim = strokePaint(0x55D9A441, 1.0F);
             Paint latch = brassFill(6, 6, 30, 30, BRASS_RAMP);
             Paint knurl = strokePaint(0x884A2C11, 1.2F)) {
            RRect shell = RRect.makeLTRB(4F, 4F, 180F, 32F, 14F);
            c.drawRRect(shell, base);
            c.drawRRect(shell, outerRim);
            c.drawRRect(RRect.makeLTRB(8F, 7F, 176F, 29F, 11F), innerRim);
            c.drawRRect(RRect.makeLTRB(8F, 7F, 28F, 29F, 10F), latch);
            c.drawLine(14F, 11F, 14F, 25F, knurl);
            c.drawLine(18F, 11F, 18F, 25F, knurl);
            c.drawLine(22F, 11F, 22F, 25F, knurl);
        }
        drawRubyJewel(c, 167F, 18F, 3.2F);
    }

    private static void paintLoupeRing(Canvas c) {
        float cx = 64F, cy = 64F;
        try (Paint body = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(9.5F)
                .setShader(Shader.makeLinearGradient(8, 8, 120, 120, CASE_DARK_RAMP, null));
             Paint outerBrass = brassStroke(6, 6, 122, 122, 2.8F, BRASS_RAMP);
             Paint innerBrass = brassStroke(14, 14, 114, 114, 1.8F, BRASS_RAMP);
             Paint reticle = strokePaint(0x78FCE6A8, 1.0F);
             Paint sheen = strokePaint(0x50E8F4FF, 2.0F)) {
            c.drawCircle(cx, cy, 55F, body);
            c.drawCircle(cx, cy, 60F, outerBrass);
            c.drawCircle(cx, cy, 50F, innerBrass);
            c.drawLine(cx - 46F, cy, cx - 14F, cy, reticle);
            c.drawLine(cx + 14F, cy, cx + 46F, cy, reticle);
            c.drawLine(cx, cy - 46F, cx, cy - 14F, reticle);
            c.drawLine(cx, cy + 14F, cx, cy + 46F, reticle);
            for (int i = 0; i < 36; i++) {
                float a = i * Mth.TWO_PI / 36.0F;
                float r0 = (i % 9 == 0) ? 43F : 46.5F;
                c.drawLine(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * 49.5F, cy + Mth.sin(a) * 49.5F, reticle);
            }
            c.drawArc(18F, 18F, 110F, 110F, 210F, 55F, false, sheen);
        }
        drawRubyJewel(c, cx, 9F, 2.6F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 通用齿轮构造与高光工具
    // ══════════════════════════════════════════════════════════════════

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
        try (PathBuilder cb = new PathBuilder()) {
            double spokeStep = Math.PI * 2.0 / spokes;
            float halfSpokeAngle = Math.min(0.16F, 3.2F / Math.max(12F, innerRimR));
            for (int s = 0; s < spokes; s++) {
                double aStart = s * spokeStep + halfSpokeAngle;
                double aEnd = (s + 1) * spokeStep - halfSpokeAngle;
                if (aEnd <= aStart) continue;
                int segs = 10;
                for (int k = 0; k <= segs; k++) {
                    double a = aStart + (aEnd - aStart) * k / segs;
                    float px = cx + (float) Math.cos(a) * innerRimR;
                    float py = cy + (float) Math.sin(a) * innerRimR;
                    if (k == 0) cb.moveTo(px, py);
                    else cb.lineTo(px, py);
                }
                for (int k = segs; k >= 0; k--) {
                    double a = aStart + (aEnd - aStart) * k / segs;
                    float px = cx + (float) Math.cos(a) * hubR;
                    float py = cy + (float) Math.sin(a) * hubR;
                    cb.lineTo(px, py);
                }
                cb.closePath();
            }
            return cb.detach();
        }
    }

    private static Path makeCirclePath(float cx, float cy, float r) {
        try (PathBuilder pb = new PathBuilder()) {
            pb.addCircle(cx, cy, r);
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
        try (Paint head = brassFill(cx - r, cy - r, cx + r, cy + r, BLUED_STEEL_RAMP);
             Paint slot = strokePaint(0xBB0A1120, 1.0F)) {
            c.drawCircle(cx, cy, r, head);
            c.drawLine(cx - r * 0.65F, cy - r * 0.45F, cx + r * 0.65F, cy + r * 0.45F, slot);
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
