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
 * <b>午夜大复杂怀表 · Calibre RRE-1924 Skija 3× 超采样雕塑库</b>。
 *
 * <p>
 * 离屏烘焙并缓存整套瑞士高定大复杂功能猎人怀表组件：镂空外圈刻度表壳、滚花发条表冠与吊环、
 * 3 点钟猎人怀表黄铜合页铰链、9 点钟三问报时滑栓与一对微缩音锤、8 点钟烤蓝钢止秒拨片、
 * 午夜珐琅月相星盘与双云金框遮罩、5 枚不同齿数/金属色泽精密镂空齿轮（24/18/12/16 齿与 15 齿擒纵轮）、
 * 宝玑三臂陀飞轮笼框、红宝石弧桥、宝玑指针、防误触黄铜安全锁盖、月牙合盖弹扣与制表师黄铜寸镜。
 * 渲染期零 Skija 栅格化开销，支持 F3+T 自动释放重建，Skija 不可用时静默安全降级。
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
        WATCH_BEZEL(320, 320, 2),
        WATCH_CROWN(108, 92, 3),
        WATCH_BRIDGE(280, 280, 2),
        WATCH_HINGE(42, 74, 3),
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
        SAFETY_GRILLE(132, 36, 3),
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

    public static boolean drawMirrored(GuiGraphics g, Art art, int x, int y, int w, int h, int color) {
        if (art == null || w <= 0 || h <= 0 || (color >>> 24) == 0) {
            return false;
        }
        BakedArt baked = get(art);
        if (baked == null) {
            return false;
        }
        baked.draw(g, x, y, w, h, color, true);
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
            baked = CinemaUiBridge.bakeSkija("tourbillon_v2/" + art.name().toLowerCase(Locale.ROOT),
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
            case WATCH_BEZEL -> paintWatchBezel(c);
            case WATCH_CROWN -> paintWatchCrown(c);
            case WATCH_BRIDGE -> paintWatchBridge(c);
            case WATCH_HINGE -> paintWatchHinge(c);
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
            case SAFETY_GRILLE -> paintSafetyGrille(c);
            case CLASP_BUTTON -> paintClaspButton(c);
            case LOUPE_RING -> paintLoupeRing(c);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 镂空大怀表精雕外圈表壳（含内圈烤蓝钢大教堂双音簧环）
    // ══════════════════════════════════════════════════════════════════

    private static void paintWatchBezel(Canvas c) {
        float cx = 160F, cy = 160F;
        // 外圈暗曜石台阶表环（中央 R < 118 完全透明镂空！）
        try (Paint caseRing = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(26F)
                .setShader(Shader.makeLinearGradient(16, 16, 304, 304, CASE_DARK_RAMP, null));
             Paint outerBrass = brassStroke(8, 8, 312, 312, 3.6F, BRASS_RAMP);
             Paint midBrass = brassStroke(20, 20, 300, 300, 1.8F, BRASS_RAMP);
             Paint innerBrass = brassStroke(32, 32, 288, 288, 2.4F, BRASS_RAMP);
             Paint gongSteel = brassStroke(38, 38, 282, 282, 1.7F, BLUED_STEEL_RAMP);
             Paint chapterTrack = strokePaint(0x66D9A441, 1.0F)) {
            c.drawCircle(cx, cy, 134F, caseRing);
            c.drawCircle(cx, cy, 148F, outerBrass);
            c.drawCircle(cx, cy, 143F, midBrass);
            c.drawCircle(cx, cy, 121F, innerBrass);
            c.drawCircle(cx, cy, 126F, chapterTrack);
            // 环绕表壳内壁的烤蓝钢大教堂双音簧（Cathedral Gongs，9 点音锤敲击于此）
            c.drawArc(43F, 43F, 277F, 277F, 155F, 305F, false, gongSteel);
        }
        // 60 枚精密火车轨式分钟分度刻度 + 12 枚主小时菱形时标
        try (Paint minorTick = strokePaint(0x88D9A441, 1.1F);
             Paint majorTick = brassStroke(24, 24, 296, 296, 2.6F, BRASS_RAMP);
             Paint jewelGold = brassFill(16, 16, 304, 304, BRASS_RAMP)) {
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
                    drawDiamondPath(c, cx + ca * 133F, cy + sa * 133F, 5.2F, jewelGold);
                } else if (hour) {
                    c.drawCircle(cx + ca * 133F, cy + sa * 133F, 2.3F, jewelGold);
                }
            }
        }
        // 内沿微弱水晶玻璃折光环
        try (Paint crystal = strokePaint(0x38E6F2FF, 2.2F)) {
            c.drawArc(42F, 42F, 278F, 278F, 200F, 68F, false, crystal);
            c.drawArc(42F, 42F, 278F, 278F, 22F, 44F, false, crystal);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 顶部实体滚花发条表冠与椭圆黄铜怀表吊环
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

    // ══════════════════════════════════════════════════════════════════
    // 3. 镂空机芯主夹板桥（Art-Deco 弧桥 + 红宝石轴承）
    // ══════════════════════════════════════════════════════════════════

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

    // ══════════════════════════════════════════════════════════════════
    // 4. 新增复杂机构：合页铰链 / 三问滑栓 / 音锤 / 止秒拨片 / 月相星盘
    // ══════════════════════════════════════════════════════════════════

    /** 3 点钟猎人怀表三段式滚筒黄铜合页铰链。 */
    private static void paintWatchHinge(Canvas c) {
        try (Paint plate = brassFill(4, 6, 38, 68, BRASS_RAMP);
             Paint darkSlot = new Paint().setAntiAlias(true).setColor(0xCC18121B);
             Paint rim = strokePaint(0xCCFCE5A6, 1.3F);
             Paint joint = strokePaint(0xAA47290F, 1.5F)) {
            // 左右合页基翼
            c.drawRRect(RRect.makeLTRB(3F, 14F, 17F, 60F, 3F), plate);
            c.drawRRect(RRect.makeLTRB(25F, 14F, 39F, 60F, 3F), plate);
            c.drawRRect(RRect.makeLTRB(3F, 14F, 17F, 60F, 3F), rim);
            c.drawRRect(RRect.makeLTRB(25F, 14F, 39F, 60F, 3F), rim);
            // 中央三节圆柱销轴筒
            c.drawRRect(RRect.makeLTRB(13F, 6F, 29F, 68F, 6F), darkSlot);
            c.drawRRect(RRect.makeLTRB(14F, 8F, 28F, 25F, 4F), plate);
            c.drawRRect(RRect.makeLTRB(14F, 28F, 28F, 46F, 4F), plate);
            c.drawRRect(RRect.makeLTRB(14F, 49F, 28F, 66F, 4F), plate);
            c.drawLine(14F, 26.5F, 28F, 26.5F, joint);
            c.drawLine(14F, 47.5F, 28F, 47.5F, joint);
            c.drawRRect(RRect.makeLTRB(14F, 8F, 28F, 66F, 4F), rim);
        }
        drawRubyJewel(c, 21F, 37F, 3.6F);
        drawBluedScrew(c, 10F, 22F, 2.3F);
        drawBluedScrew(c, 10F, 52F, 2.3F);
        drawBluedScrew(c, 32F, 22F, 2.3F);
        drawBluedScrew(c, 32F, 52F, 2.3F);
    }

    /** 9 点钟「三问报时推杆滑栓」（拉下松手驱动双音锤敲击大教堂音簧）。 */
    private static void paintRepeaterSlide(Canvas c) {
        try (Paint slotBg = new Paint().setAntiAlias(true).setColor(0xDD131018);
             Paint slotRim = brassStroke(8, 4, 30, 80, 1.6F, BRASS_RAMP);
             Paint body = brassFill(4, 14, 28, 70, BRASS_RAMP);
             Paint knurl = strokePaint(0xAA4E2F12, 1.5F);
             Paint hi = strokePaint(0xCCFFF4CE, 1.2F)) {
            // 暗铜滑轨底座
            c.drawRRect(RRect.makeLTRB(14F, 6F, 29F, 78F, 6F), slotBg);
            c.drawRRect(RRect.makeLTRB(14F, 6F, 29F, 78F, 6F), slotRim);
            // 凸出表壳的防滑波纹推钮
            RRect knob = RRect.makeLTRB(4F, 18F, 25F, 64F, 7F);
            c.drawRRect(knob, body);
            for (float y = 26F; y <= 56F; y += 5F) {
                c.drawLine(6F, y, 22F, y, knurl);
            }
            c.drawRRect(knob, hi);
        }
        drawRubyJewel(c, 14.5F, 41F, 3.4F);
    }

    /** 瑞士三问微缩音锤（围绕中心枢轴摆动，右端圆锤头敲击烤蓝钢音簧）。 */
    private static void paintRepeaterHammer(Canvas c) {
        try (Paint arm = brassFill(4, 6, 52, 30, BRASS_RAMP);
             Paint rim = strokePaint(0xCCFFF5CF, 1.1F);
             Paint tip = brassFill(38, 6, 54, 26, ROSE_GOLD_RAMP)) {
            // 锤柄（枢轴在中心 28, 18 偏左 18, 18，这里居中方便旋转）
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(10F, 18F).lineTo(28F, 14F).lineTo(42F, 11F)
                        .lineTo(44F, 21F).lineTo(28F, 22F).lineTo(10F, 21F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, arm);
                    c.drawPath(p, rim);
                }
            }
            // 玫瑰金敲击锤头
            c.drawRRect(RRect.makeLTRB(40F, 8F, 52F, 24F, 4F), tip);
            c.drawRRect(RRect.makeLTRB(40F, 8F, 52F, 24F, 4F), rim);
            // 尾部微配重圆盘
            c.drawCircle(11F, 19.5F, 4.5F, arm);
            c.drawCircle(11F, 19.5F, 4.5F, rim);
        }
        drawBluedScrew(c, 28F, 18F, 3.2F);
    }

    /** 8 点钟「烤蓝钢止秒拨片」（外端微翘指拨头 + 纤长蓝钢止秒顶杆）。 */
    private static void paintHackingLever(Canvas c) {
        try (Paint steel = brassFill(4, 6, 60, 28, BLUED_STEEL_RAMP);
             Paint steelHi = strokePaint(0xCCBEE0FF, 1.1F);
             Paint brassTab = brassFill(4, 8, 22, 26, BRASS_RAMP);
             Paint brassRim = strokePaint(0xCCFCE5A6, 1.1F)) {
            // 纤长蓝钢止秒杠杆臂（向右伸进表芯顶住摆轮）
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(16F, 15F).lineTo(58F, 13.5F).lineTo(60F, 17F)
                        .lineTo(58F, 20.5F).lineTo(16F, 19F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, steel);
                    c.drawPath(p, steelHi);
                }
            }
            // 外端黄铜指拨小柄
            c.drawRRect(RRect.makeLTRB(4F, 9F, 20F, 25F, 6F), brassTab);
            c.drawRRect(RRect.makeLTRB(4F, 9F, 20F, 25F, 6F), brassRim);
        }
        drawRubyJewel(c, 32F, 17F, 3.6F);
        drawBluedScrew(c, 12F, 17F, 2.2F);
    }

    /** 午夜珐琅月相星象盘（深邃蓝金星盘 + 对称两轮鎏金月亮，绕中心转动）。 */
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
            // 上下两轮对称鎏金明月（每转半圈完成一次盈亏周期）
            for (int sign : new int[]{-1, 1}) {
                float my = cy + sign * 24F;
                c.drawCircle(cx, my, 12.5F, moonGlow);
                c.drawCircle(cx, my, 10.2F, moonFill);
                // 精致月面微纹
                try (Paint crater = new Paint().setAntiAlias(true).setColor(0x337A4D1D)) {
                    c.drawCircle(cx - 2.6F, my - 2.0F, 2.6F, crater);
                    c.drawCircle(cx + 3.2F, my + 2.4F, 1.9F, crater);
                }
            }
            // 星辰微点（分布在左右夜空象限）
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

    /** 经典瑞士双云拱形月相镂空金框遮罩（露出上方月相，底部双云遮住下半圆）。 */
    private static void paintMoonphaseMask(Canvas c) {
        // 半月外框减去中间经典双云月相视口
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
        // 左右双云铆钉金点
        drawRubyJewel(c, 13F, 44F, 2.4F);
        drawRubyJewel(c, 91F, 44F, 2.4F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 真实钟表渐开线镂空齿轮族 & 15 齿棘爪擒纵轮
    // ══════════════════════════════════════════════════════════════════

    private static void paintPrecisionGear(Canvas c, float size, int teeth, float outerR, float rootR,
                                           float innerRimR, float hubR, int spokes, int[] metalRamp, boolean rubyCenter) {
        float cx = size * 0.5F, cy = size * 0.5F;
        Path gearOuter;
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
            gearOuter = pb.detach();
        }
        Path cutouts;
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
            cutouts = cb.detach();
        }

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

    /** 瑞士棘爪倾斜齿擒纵轮（15 齿锯齿斜棘）。 */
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

    // ══════════════════════════════════════════════════════════════════
    // 6. 宝玑三臂陀飞轮旋转笼框与经典宝玑指针
    // ══════════════════════════════════════════════════════════════════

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

    // ══════════════════════════════════════════════════════════════════
    // 7. 菜单机械外件：防误触黄铜安全锁盖 / 月牙合盖弹扣 / 制表师寸镜
    // ══════════════════════════════════════════════════════════════════

    /** 无管理员权限时盖在管理项上的半透明黄铜防误触栅格锁盖。 */
    private static void paintSafetyGrille(Canvas c) {
        try (Paint veil = new Paint().setAntiAlias(true).setColor(0x46130E16);
             Paint rim = brassStroke(4, 3, 128, 33, 1.8F, BRASS_RAMP);
             Paint bar = strokePaint(0x66C8933B, 1.4F);
             Paint clasp = brassFill(104, 8, 126, 28, BRASS_RAMP);
             Paint keyhole = new Paint().setAntiAlias(true).setColor(0xEE18111A)) {
            RRect box = RRect.makeLTRB(3F, 3F, 129F, 33F, 4F);
            c.drawRRect(box, veil);
            for (float x = 14F; x < 104F; x += 14F) {
                c.drawLine(x, 4F, x - 9F, 32F, bar);
            }
            c.drawRRect(box, rim);
            // 右侧锁扣与迷你钥匙孔
            c.drawRRect(RRect.makeLTRB(106F, 8F, 125F, 28F, 4F), clasp);
            c.drawCircle(115.5F, 16F, 2.8F, keyhole);
            c.drawRect(Rect.makeLTRB(114.4F, 17F, 116.6F, 23F), keyhole);
        }
        drawBluedScrew(c, 8F, 9F, 1.8F);
        drawBluedScrew(c, 8F, 27F, 1.8F);
    }

    /** 右下角「月牙合盖弹扣」（替代普通长方形返回按钮）。 */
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
            // 左侧黄铜月牙卡榫压片
            c.drawRRect(RRect.makeLTRB(8F, 7F, 28F, 29F, 10F), latch);
            c.drawLine(14F, 11F, 14F, 25F, knurl);
            c.drawLine(18F, 11F, 18F, 25F, knurl);
            c.drawLine(22F, 11F, 22F, 25F, knurl);
        }
        drawRubyJewel(c, 167F, 18F, 3.2F);
    }

    /** 右键「制表师黄铜寸镜」精雕镜圈（中央完全透明，带微米准星刻度与水晶反光）。 */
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
            // 精密微米十字准星（避让中心 14px，保持视野清晰）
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
            // 水晶镜片折光弧
            c.drawArc(18F, 18F, 110F, 110F, 210F, 55F, false, sheen);
        }
        drawRubyJewel(c, cx, 9F, 2.6F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 通用高光绘图工具
    // ══════════════════════════════════════════════════════════════════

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
