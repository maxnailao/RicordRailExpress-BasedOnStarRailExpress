package io.wifi.starrailexpress.client.gui.lobby;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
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
 * <b>午夜陀飞轮 · 瑞士高定镂空黄铜大怀表 Skija 3× 超采样雕塑库</b>。
 *
 * <p>
 * 离屏烘焙并缓存整套真实钟表工艺组件：镂空外圈刻度表壳、顶部发条表冠与吊环、
 * 5 枚不同齿数与辐条造型的黄铜/玫瑰金/烤蓝钢精密齿轮（24/18/12/16 齿与 15 齿擒纵轮）、
 * 宝玑式三臂陀飞轮旋转框架、镂空机芯桥板、以及红宝石轴承与宝玑指针。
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

    public enum Art {
        WATCH_BEZEL(320, 320, 2),
        WATCH_CROWN(108, 92, 3),
        WATCH_BRIDGE(280, 280, 2),
        GEAR_MAIN_24(144, 144, 3),
        GEAR_SECOND_18(116, 116, 3),
        GEAR_THIRD_12(88, 88, 3),
        GEAR_FOURTH_16(104, 104, 3),
        GEAR_ESCAPE_15(92, 92, 3),
        TOURBILLON_CAGE(128, 128, 3),
        HAND_HOUR(24, 120, 3),
        HAND_MINUTE(20, 152, 3),
        HAND_SECOND(16, 164, 3);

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
            baked = CinemaUiBridge.bakeSkija("tourbillon/" + art.name().toLowerCase(Locale.ROOT),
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
            case GEAR_MAIN_24 -> paintPrecisionGear(c, 144F, 24, 62F, 52F, 43F, 14F, 6, BRASS_RAMP, true);
            case GEAR_SECOND_18 -> paintPrecisionGear(c, 116F, 18, 50F, 41F, 33F, 11F, 5, ROSE_GOLD_RAMP, true);
            case GEAR_THIRD_12 -> paintPrecisionGear(c, 88F, 12, 37F, 29F, 22F, 8.5F, 4, BRASS_RAMP, false);
            case GEAR_FOURTH_16 -> paintPrecisionGear(c, 104F, 16, 44F, 36F, 28F, 10F, 5, BLUED_STEEL_RAMP, true);
            case GEAR_ESCAPE_15 -> paintEscapementWheel(c);
            case TOURBILLON_CAGE -> paintTourbillonCage(c);
            case HAND_HOUR -> paintBreguetHand(c, 24F, 120F, 44F, 12F, BRASS_RAMP, 3.6F);
            case HAND_MINUTE -> paintBreguetHand(c, 20F, 152F, 60F, 14F, BRASS_RAMP, 2.7F);
            case HAND_SECOND -> paintSecondHand(c);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 镂空大怀表精雕外圈表壳（中央完全镂空透出实时 3D 大厅！）
    // ══════════════════════════════════════════════════════════════════

    private static void paintWatchBezel(Canvas c) {
        float cx = 160F, cy = 160F;
        // 外圈暗曜石台阶表环（中央 R < 118 完全透明镂空！）
        try (Paint caseRing = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(26F)
                .setShader(Shader.makeLinearGradient(16, 16, 304, 304, CASE_DARK_RAMP, null));
             Paint outerBrass = brassStroke(8, 8, 312, 312, 3.6F, BRASS_RAMP);
             Paint midBrass = brassStroke(20, 20, 300, 300, 1.8F, BRASS_RAMP);
             Paint innerBrass = brassStroke(32, 32, 288, 288, 2.4F, BRASS_RAMP);
             Paint chapterTrack = strokePaint(0x66D9A441, 1.0F)) {
            c.drawCircle(cx, cy, 134F, caseRing);
            c.drawCircle(cx, cy, 148F, outerBrass);
            c.drawCircle(cx, cy, 143F, midBrass);
            c.drawCircle(cx, cy, 121F, innerBrass);
            c.drawCircle(cx, cy, 126F, chapterTrack);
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
        float cx = 54F;
        // 复古怀表椭圆黄铜吊环（Bow）
        try (Paint bow = brassStroke(12, 6, 96, 56, 5.8F, BRASS_RAMP);
             Paint bowHi = strokePaint(0x88FFF6D4, 1.5F)) {
            c.drawOval(Rect.makeLTRB(16F, 10F, 92F, 58F), bow);
            c.drawArc(18F, 12F, 90F, 56F, 205F, 130F, false, bowHi);
        }
        // 表冠颈柱
        try (Paint neck = brassFill(42, 56, 66, 90, BRASS_RAMP);
             Paint neckRim = strokePaint(0x9942270E, 1.2F)) {
            c.drawRRect(RRect.makeLTRB(43F, 56F, 65F, 88F, 3F), neck);
            c.drawRRect(RRect.makeLTRB(43F, 56F, 65F, 88F, 3F), neckRim);
        }
        // 滚花洋葱头黄铜发条旋钮（Onion Crown）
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
    // 3. 镂空机芯主夹板桥（Cotes de Geneve Art-Deco 弧桥 + 6 颗红宝石轴承）
    // ══════════════════════════════════════════════════════════════════

    private static void paintWatchBridge(Canvas c) {
        float cx = 140F, cy = 140F;
        // 优雅纤细的双弧机芯主夹板（大面积留空让 3D 大厅与咬合齿轮清晰可见！）
        try (Paint bridgeFill = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(9.5F)
                .setShader(Shader.makeLinearGradient(20, 20, 260, 260, CASE_DARK_RAMP, null));
             Paint bridgeRim = brassStroke(20, 20, 260, 260, 1.6F, BRASS_RAMP);
             Paint delicateArc = strokePaint(0x55D9A441, 1.1F)) {
            // 上下双弧桥
            c.drawArc(54F, 54F, 226F, 226F, 205F, 130F, false, bridgeFill);
            c.drawArc(54F, 54F, 226F, 226F, 205F, 130F, false, bridgeRim);
            c.drawArc(64F, 64F, 216F, 216F, 28F, 124F, false, bridgeFill);
            c.drawArc(64F, 64F, 216F, 216F, 28F, 124F, false, bridgeRim);
            // 水平居中陀飞轮横桥
            c.drawLine(28F, cy, 108F, cy, bridgeFill);
            c.drawLine(172F, cy, 252F, cy, bridgeFill);
            c.drawLine(28F, cy - 4.5F, 108F, cy - 4.5F, bridgeRim);
            c.drawLine(28F, cy + 4.5F, 108F, cy + 4.5F, bridgeRim);
            c.drawLine(172F, cy - 4.5F, 252F, cy - 4.5F, bridgeRim);
            c.drawLine(172F, cy + 4.5F, 252F, cy + 4.5F, bridgeRim);
            // 细星轨内环
            c.drawCircle(cx, cy, 34F, delicateArc);
            c.drawCircle(cx, cy, 94F, delicateArc);
        }
        // 蓝钢机芯螺丝与红宝石轴承
        drawRubyJewel(c, 42F, cy, 4.2F);
        drawRubyJewel(c, 238F, cy, 4.2F);
        drawRubyJewel(c, cx, 56F, 4.6F);
        drawRubyJewel(c, cx, 218F, 4.6F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 真实钟表渐开线镂空齿轮族 & 15 齿棘爪擒纵轮
    // ══════════════════════════════════════════════════════════════════

    private static void paintPrecisionGear(Canvas c, float size, int teeth, float outerR, float rootR,
                                           float innerRimR, float hubR, int spokes, int[] metalRamp, boolean rubyCenter) {
        float cx = size * 0.5F, cy = size * 0.5F;
        // 构造真实梯形外齿轮廓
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
        // 镂空内环，保留优雅的钟表纤细辐条！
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

        try (Path wheel = Path.makeCombining(gearOuter, cutouts, io.github.humbleui.skija.PathOp.DIFFERENCE)) {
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
        // 轮缘同心车削细环与中央红宝石轴承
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
        // 中央镂空三辐细圈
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
    // 5. 宝玑三臂陀飞轮旋转笼框与经典宝玑指针
    // ══════════════════════════════════════════════════════════════════

    private static void paintTourbillonCage(Canvas c) {
        float cx = 64F, cy = 64F;
        try (Paint outer = brassStroke(12, 12, 116, 116, 3.4F, BRASS_RAMP);
             Paint inner = brassStroke(26, 26, 102, 102, 1.5F, BLUED_STEEL_RAMP);
             Paint arm = brassStroke(16, 16, 112, 112, 2.8F, BRASS_RAMP);
             Paint screw = brassFill(10, 10, 118, 118, BRASS_RAMP)) {
            c.drawCircle(cx, cy, 48F, outer);
            c.drawCircle(cx, cy, 35F, inner);
            // 三臂宝玑曲线笼架 + 摆轮螺钉
            for (int i = 0; i < 3; i++) {
                float a = (float) (i * Math.PI * 2.0 / 3.0 - Math.PI * 0.5);
                c.drawLine(cx + Mth.cos(a) * 11F, cy + Mth.sin(a) * 11F,
                        cx + Mth.cos(a) * 48F, cy + Mth.sin(a) * 48F, arm);
                // 外缘配重金螺钉
                float sa = a + (float) (Math.PI / 3.0);
                c.drawCircle(cx + Mth.cos(sa) * 51.5F, cy + Mth.sin(sa) * 51.5F, 2.5F, screw);
            }
            // 内置烤蓝游丝螺旋（Hairspring）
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
            // 针尾配重与针干
            c.drawLine(cx, cy + tailLen, cx, cy - tipLen + 16F, stroke);
            // 标志性宝玑月牙镂空圆环（Breguet Moon Tip）
            c.drawCircle(cx, cy - tipLen + 11.5F, 4.4F, stroke);
            // 纤细针尖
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
