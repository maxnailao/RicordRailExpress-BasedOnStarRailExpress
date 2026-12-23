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
 * <b>午夜碎镜 · 左轮 × 引力奇点大厅主菜单 Skija 3× 超采样矢量雕塑库</b>。
 *
 * <p>
 * 负责离屏烘焙并缓存 6 发 Art-Deco 曜石黄铜左轮弹巢、实弹黄铜底火、物理抛飞弹壳、
 * 精密左轮准星、中心时间裂隙齿轮核、枪口星芒焰与碎镜镜面蚀刻暗金微纹。
 * 全程零每帧 Skija 栅格化开销、支持 F3+T 自动释放重建、Skija 不可用时静默安全降级。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class SalonSculptAssets {

    private static final int[] BRASS_RAMP = {
            0xFF5A3D1D, 0xFFC79239, 0xFFFCE4A4, 0xFF8B5A24, 0xFFEBC373, 0xFF64411E
    };
    private static final int[] STEEL_RAMP = {
            0xFF1D1A26, 0xFF393246, 0xFF231E2D, 0xFF110E18
    };

    public enum Art {
        REVOLVER_CYLINDER(120, 120, 3),
        BRASS_CARTRIDGE_BASE(32, 32, 3),
        BRASS_SHELL_CASING(40, 18, 3),
        CROSSHAIR_RETICLE(72, 72, 3),
        CENTER_RIFT_GEAR(128, 128, 3),
        MUZZLE_STAR(96, 96, 2),
        BLACK_HOLE_RING(128, 128, 2),
        SHARD_EMBLEM_CARDS(56, 56, 3),
        SHARD_EMBLEM_TRUNK(56, 56, 3),
        SHARD_EMBLEM_SHOP(56, 56, 3),
        SHARD_EMBLEM_LOTTERY(56, 56, 3),
        SHARD_EMBLEM_SKIN(56, 56, 3),
        SHARD_EMBLEM_MAIL(56, 56, 3),
        SHARD_EMBLEM_LOCK(48, 48, 3),
        SHARD_EMBLEM_DOOR(56, 56, 3);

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

    /** 在客户端初始化阶段注册资源重载监听，材质重载自动清理烘焙纹理。 */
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
            baked = CinemaUiBridge.bakeSkija("mirror/" + art.name().toLowerCase(Locale.ROOT),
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
            case REVOLVER_CYLINDER -> paintRevolverCylinder(c);
            case BRASS_CARTRIDGE_BASE -> paintCartridgeBase(c);
            case BRASS_SHELL_CASING -> paintShellCasing(c);
            case CROSSHAIR_RETICLE -> paintCrosshair(c);
            case CENTER_RIFT_GEAR -> paintCenterRiftGear(c);
            case MUZZLE_STAR -> paintMuzzleStar(c);
            case BLACK_HOLE_RING -> paintBlackHoleRing(c);
            case SHARD_EMBLEM_CARDS -> paintEmblemCards(c);
            case SHARD_EMBLEM_TRUNK -> paintEmblemTrunk(c);
            case SHARD_EMBLEM_SHOP -> paintEmblemShop(c);
            case SHARD_EMBLEM_LOTTERY -> paintEmblemLottery(c);
            case SHARD_EMBLEM_SKIN -> paintEmblemSkin(c);
            case SHARD_EMBLEM_MAIL -> paintEmblemMail(c);
            case SHARD_EMBLEM_LOCK -> paintEmblemLock(c);
            case SHARD_EMBLEM_DOOR -> paintEmblemDoor(c);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 6 发 Art-Deco 曜石黄铜左轮弹巢（带 6 道半圆减重铣槽与 6 孔真实镂空弹膛）
    // ══════════════════════════════════════════════════════════════════

    private static void paintRevolverCylinder(Canvas c) {
        float cx = 60F, cy = 60F;
        Path body;
        try (PathBuilder pb = new PathBuilder()) {
            pb.addCircle(cx, cy, 52F);
            body = pb.detach();
        }
        // 外圈 6 道半圆减重铣槽 + 6 个真实镂空弹膛孔
        Path cuts;
        try (PathBuilder cb = new PathBuilder()) {
            for (int i = 0; i < 6; i++) {
                float fluteA = (float) ((i * 60.0 + 30.0) * Math.PI / 180.0);
                cb.addCircle(cx + Mth.cos(fluteA) * 55.5F, cy + Mth.sin(fluteA) * 55.5F, 11.5F);
                float holeA = (float) ((i * 60.0 - 90.0) * Math.PI / 180.0);
                cb.addCircle(cx + Mth.cos(holeA) * 31.0F, cy + Mth.sin(holeA) * 31.0F, 11.2F);
            }
            cuts = cb.detach();
        }
        try (Path finalDrum = Path.makeCombining(body, cuts, PathOp.DIFFERENCE)) {
            body.close();
            cuts.close();
            if (finalDrum != null) {
                try (Paint fill = new Paint().setAntiAlias(true)
                        .setShader(Shader.makeLinearGradient(10, 10, 110, 110, STEEL_RAMP, null));
                     Paint rim = brassStroke(8, 8, 112, 112, 2.4F)) {
                    c.drawPath(finalDrum, fill);
                    c.drawPath(finalDrum, rim);
                }
            }
        }
        // 6 个弹膛黄铜倒角内圈
        try (Paint holeRim = brassStroke(18, 18, 102, 102, 1.5F)) {
            for (int i = 0; i < 6; i++) {
                float holeA = (float) ((i * 60.0 - 90.0) * Math.PI / 180.0);
                c.drawCircle(cx + Mth.cos(holeA) * 31.0F, cy + Mth.sin(holeA) * 31.0F, 11.5F, holeRim);
            }
        }
        // 中央星形棘轮退壳轴
        try (Paint hubFill = brassFill(44, 44, 76, 76);
             Paint darkCore = new Paint().setColor(0xFF100D16).setAntiAlias(true);
             Paint spoke = strokePaint(0xBB4B2E12, 1.3F)) {
            c.drawCircle(cx, cy, 12.5F, hubFill);
            c.drawCircle(cx, cy, 5.2F, darkCore);
            for (int i = 0; i < 6; i++) {
                float a = (float) (i * Math.PI / 3.0);
                c.drawLine(cx + Mth.cos(a) * 5.5F, cy + Mth.sin(a) * 5.5F,
                        cx + Mth.cos(a) * 12.2F, cy + Mth.sin(a) * 12.2F, spoke);
            }
        }
    }

    /** 未击发的实弹黄铜底火（填满对应弹膛孔）。 */
    private static void paintCartridgeBase(Canvas c) {
        float cx = 16F, cy = 16F;
        try (Paint rim = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx - 4F, cy - 4F, 16F,
                        new int[]{0xFFFFF5CE, 0xFFD9A441, 0xFF7B4E1E}, new float[]{0F, 0.58F, 1F}));
             Paint groove = strokePaint(0x9942280D, 1.2F);
             Paint primer = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeRadialGradient(cx - 1.5F, cy - 1.5F, 6F,
                             new int[]{0xFFFFBCA4, 0xFFC85840, 0xFF6B2218}, null))) {
            c.drawCircle(cx, cy, 12.5F, rim);
            c.drawCircle(cx, cy, 9.2F, groove);
            c.drawCircle(cx, cy, 4.6F, primer);
        }
    }

    /** 甩巢抛飞的侧视黄铜弹壳（带底部退壳槽与金属高光带）。 */
    private static void paintShellCasing(Canvas c) {
        try (Paint body = brassFill(6, 2, 36, 16);
             Paint rim = brassFill(2, 1, 7, 17);
             Paint hi = strokePaint(0xBBFFF7D6, 1.8F);
             Paint edge = strokePaint(0xAA4D3012, 1.0F)) {
            c.drawRRect(RRect.makeLTRB(8F, 3.2F, 37F, 14.8F, 1.5F), body);
            c.drawRRect(RRect.makeLTRB(2.5F, 1.8F, 6.8F, 16.2F, 1.5F), rim);
            c.drawRect(Rect.makeLTRB(6.6F, 4.4F, 8.6F, 13.6F), edge);
            c.drawLine(10F, 6.0F, 35F, 6.0F, hi);
            c.drawRRect(RRect.makeLTRB(8F, 3.2F, 37F, 14.8F, 1.5F), edge);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 午夜左轮准星、中心时间裂隙齿轮核、枪口星芒焰与黑洞吸积环
    // ══════════════════════════════════════════════════════════════════

    private static void paintCrosshair(Canvas c) {
        float cx = 36F, cy = 36F;
        try (Paint outer = brassStroke(8, 8, 64, 64, 1.6F);
             Paint fine = strokePaint(0xCCFCE39E, 1.1F)) {
            // 四段断开的精密弧环
            for (int i = 0; i < 4; i++) {
                c.drawArc(12F, 12F, 60F, 60F, i * 90F + 14F, 62F, false, outer);
            }
            // 四向十字狙击刻线
            c.drawLine(cx, 4F, cx, 18F, fine);
            c.drawLine(cx, 54F, cx, 68F, fine);
            c.drawLine(4F, cy, 18F, cy, fine);
            c.drawLine(54F, cy, 68F, cy, fine);
            // 中央菱形准点
            try (PathBuilder dia = new PathBuilder()) {
                dia.moveTo(cx, cy - 4F).lineTo(cx + 4F, cy).lineTo(cx, cy + 4F).lineTo(cx - 4F, cy).closePath();
                try (Path p = dia.detach()) {
                    c.drawPath(p, fine);
                }
            }
        }
    }

    private static void paintCenterRiftGear(Canvas c) {
        float cx = 64F, cy = 64F;
        try (Paint ring = brassStroke(12, 12, 116, 116, 2.6F);
             Paint inner = brassStroke(24, 24, 104, 104, 1.6F);
             Paint tooth = brassFill(10, 10, 118, 118)) {
            c.drawCircle(cx, cy, 46F, ring);
            c.drawCircle(cx, cy, 34F, inner);
            // 16 枚机械齿轮与罗马时钟短刻度
            for (int i = 0; i < 16; i++) {
                float a = (float) (i * Math.PI * 2.0 / 16.0);
                float cA = Mth.cos(a), sA = Mth.sin(a);
                float tA = -sA, tB = cA;
                float r0 = 46F, r1 = (i % 4 == 0) ? 56F : 52F;
                float hw = (i % 4 == 0) ? 3.5F : 2.3F;
                try (PathBuilder pb = new PathBuilder()) {
                    pb.moveTo(cx + cA * r0 - tA * hw, cy + sA * r0 - tB * hw)
                            .lineTo(cx + cA * r1 - tA * hw * 0.7F, cy + sA * r1 - tB * hw * 0.7F)
                            .lineTo(cx + cA * r1 + tA * hw * 0.7F, cy + sA * r1 + tB * hw * 0.7F)
                            .lineTo(cx + cA * r0 + tA * hw, cy + sA * r0 + tB * hw).closePath();
                    try (Path p = pb.detach()) {
                        c.drawPath(p, tooth);
                    }
                }
            }
            // 四向星盘十字轴
            for (int i = 0; i < 4; i++) {
                float a = (float) (i * Math.PI * 0.5);
                c.drawLine(cx + Mth.cos(a) * 14F, cy + Mth.sin(a) * 14F,
                        cx + Mth.cos(a) * 34F, cy + Mth.sin(a) * 34F, inner);
            }
        }
    }

    private static void paintMuzzleStar(Canvas c) {
        float cx = 48F, cy = 48F;
        try (Paint halo = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx, cy, 46F,
                        new int[]{0xFFFFFFFF, 0xEEFFE090, 0x88E87B3A, 0x00D94A30},
                        new float[]{0F, 0.25F, 0.62F, 1F}))) {
            c.drawCircle(cx, cy, 46F, halo);
        }
        try (PathBuilder star = new PathBuilder();
             Paint core = new Paint().setColor(0xFFFFFCEB).setAntiAlias(true)) {
            for (int i = 0; i < 16; i++) {
                float a = (float) (i * Math.PI / 8.0);
                float r = (i % 2 == 0) ? ((i % 4 == 0) ? 44F : 28F) : 7F;
                float px = cx + Mth.cos(a) * r;
                float py = cy + Mth.sin(a) * r;
                if (i == 0) star.moveTo(px, py);
                else star.lineTo(px, py);
            }
            star.closePath();
            try (Path p = star.detach()) {
                c.drawPath(p, core);
            }
        }
    }

    private static void paintBlackHoleRing(Canvas c) {
        float cx = 64F, cy = 64F;
        // 炽热吸积盘外晕
        try (Paint disk = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx, cy, 62F,
                        new int[]{0x00000000, 0xFF040308, 0xFFE8AE4A, 0xFFFFF4C8, 0x669E68D8, 0x00000000},
                        new float[]{0F, 0.34F, 0.44F, 0.50F, 0.72F, 1.0F}))) {
            c.drawCircle(cx, cy, 62F, disk);
        }
        // 纯黑事件视界核
        try (Paint hole = new Paint().setColor(0xFF030206).setAntiAlias(true)) {
            c.drawCircle(cx, cy, 22F, hole);
        }
        // 三条螺旋引力吸积臂
        try (Paint arm = strokePaint(0xCCF7DC98, 1.8F)) {
            for (int i = 0; i < 3; i++) {
                c.drawArc(18F, 18F, 110F, 110F, i * 120F, 72F, false, arm);
                c.drawArc(26F, 26F, 102F, 102F, i * 120F + 28F, 52F, false, arm);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 碎镜内嵌暗金蚀刻徽纹（无框极简线雕，融入镜面玻璃！）
    // ══════════════════════════════════════════════════════════════════

    private static void paintEmblemCards(Canvas c) {
        try (Paint p = brassStroke(8, 8, 48, 48, 2.0F);
             Paint thin = strokePaint(0x99F3CF83, 1.2F)) {
            c.save();
            c.translate(28F, 30F);
            c.rotate(-14F);
            c.drawRRect(RRect.makeLTRB(-13F, -19F, 11F, 17F, 3F), thin);
            c.rotate(28F);
            c.drawRRect(RRect.makeLTRB(-11F, -19F, 13F, 17F, 3F), thin);
            c.rotate(-14F);
            c.drawRRect(RRect.makeLTRB(-12F, -20F, 12F, 18F, 3F), p);
            c.drawCircle(0F, -2F, 5.5F, p);
            c.restore();
        }
    }

    private static void paintEmblemTrunk(Canvas c) {
        try (Paint p = brassStroke(8, 12, 48, 46, 2.1F)) {
            c.drawArc(20F, 8F, 36F, 22F, 180F, 180F, false, p);
            c.drawRRect(RRect.makeLTRB(9F, 18F, 47F, 45F, 4F), p);
            c.drawLine(9F, 28F, 47F, 28F, p);
            c.drawLine(19F, 18F, 19F, 45F, p);
            c.drawLine(37F, 18F, 37F, 45F, p);
            c.drawCircle(28F, 28F, 3.2F, p);
        }
    }

    private static void paintEmblemShop(Canvas c) {
        try (Paint p = brassStroke(8, 10, 48, 46, 2.1F)) {
            c.drawLine(24F, 12F, 32F, 12F, p);
            c.drawLine(28F, 12F, 28F, 18F, p);
            c.drawArc(12F, 18F, 44F, 50F, 180F, 180F, false, p);
            c.drawLine(10F, 36F, 46F, 36F, p);
            c.drawRRect(RRect.makeLTRB(8F, 36F, 48F, 43F, 2F), p);
        }
    }

    private static void paintEmblemLottery(Canvas c) {
        try (Paint p = brassStroke(10, 10, 46, 46, 2.0F);
             Paint thin = strokePaint(0xBBF3CF83, 1.3F)) {
            c.drawCircle(28F, 28F, 19F, p);
            c.drawCircle(28F, 28F, 8F, thin);
            for (int i = 0; i < 6; i++) {
                float a = (float) (i * Math.PI / 3.0);
                c.drawLine(28F + Mth.cos(a) * 8F, 28F + Mth.sin(a) * 8F,
                        28F + Mth.cos(a) * 19F, 28F + Mth.sin(a) * 19F, thin);
            }
        }
    }

    private static void paintEmblemSkin(Canvas c) {
        try (Paint p = brassStroke(10, 8, 46, 48, 2.0F);
             PathBuilder gem = new PathBuilder()) {
            gem.moveTo(28F, 8F).lineTo(44F, 24F).lineTo(28F, 48F).lineTo(12F, 24F).closePath();
            try (Path path = gem.detach()) {
                c.drawPath(path, p);
            }
            c.drawLine(12F, 24F, 44F, 24F, p);
            c.drawLine(28F, 8F, 22F, 24F, p);
            c.drawLine(28F, 8F, 34F, 24F, p);
            c.drawLine(22F, 24F, 28F, 48F, p);
            c.drawLine(34F, 24F, 28F, 48F, p);
        }
    }

    private static void paintEmblemMail(Canvas c) {
        try (Paint p = brassStroke(8, 14, 48, 44, 2.0F)) {
            c.drawRRect(RRect.makeLTRB(8F, 15F, 48F, 43F, 3F), p);
            c.drawLine(9F, 16F, 28F, 31F, p);
            c.drawLine(47F, 16F, 28F, 31F, p);
            c.drawCircle(28F, 31F, 4.0F, p);
        }
    }

    private static void paintEmblemLock(Canvas c) {
        try (Paint p = brassStroke(10, 8, 38, 42, 2.1F)) {
            c.drawArc(16F, 8F, 32F, 26F, 180F, 180F, false, p);
            c.drawRRect(RRect.makeLTRB(12F, 20F, 36F, 40F, 4F), p);
            c.drawCircle(24F, 29F, 2.8F, p);
            c.drawLine(24F, 31F, 24F, 36F, p);
        }
    }

    private static void paintEmblemDoor(Canvas c) {
        try (Paint p = brassStroke(12, 8, 44, 48, 2.1F)) {
            c.drawRRect(RRect.makeLTRB(14F, 9F, 42F, 47F, 3F), p);
            c.drawLine(28F, 9F, 28F, 47F, p);
            c.drawCircle(23F, 28F, 2.0F, p);
            c.drawCircle(33F, 28F, 2.0F, p);
        }
    }

    private static Paint brassFill(float x0, float y0, float x1, float y1) {
        return new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(x0, y0, x1, y1, BRASS_RAMP, null));
    }

    private static Paint brassStroke(float x0, float y0, float x1, float y1, float width) {
        return new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(width)
                .setShader(Shader.makeLinearGradient(x0, y0, x1, y1, BRASS_RAMP, null));
    }

    private static Paint strokePaint(int color, float width) {
        return new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(width).setColor(color);
    }
}
