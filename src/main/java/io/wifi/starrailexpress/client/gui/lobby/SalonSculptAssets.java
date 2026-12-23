package io.wifi.starrailexpress.client.gui.lobby;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.PathOp;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.ui.SRETheme;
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
 * <b>列车长午夜观景总控室 · Skija 3× 超采样实体器物矢量雕塑库</b>。
 *
 * <p>
 * 离屏烘焙并缓存全部主菜单专属高工艺 Art-Deco 曜石黄铜实体器物：
 * 观景车窗锻造黄铜拱角、绯红丝绒汽笛流苏、重型铁路道岔扳手底座与拉杆、
 * 头等乘车护照、六大桌面活体器物（塔罗牌匣/行李箱体与掀盖/沙龙桌铃/三轴命运盒/皮革画册/祈愿旗架）、
 * 酒店前台镂空单摆铜钥匙牌、管理员透明防误触保护翻盖、摩斯电报发报键与柔边蒸汽团。
 * 渲染期零 Skija 栅格化开销、支持 F3+T 资源重载自动释放，且 Skija 不可用时静默安全降级。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class SalonSculptAssets {

    private static final int[] BRASS_RAMP = {
            0xFF5A3D1D, 0xFFC79239, 0xFFF9E19E, 0xFF8B5A24, 0xFFEBC373, 0xFF664320
    };
    private static final int[] DARK_STEEL_RAMP = {
            0xFF1A1822, 0xFF332D3D, 0xFF1F1C28, 0xFF121018
    };
    private static final int[] CRIMSON_RAMP = {
            0xFF5C1119, 0xFFA4232E, 0xFFD94A52, 0xFF6D141D
    };

    public enum Art {
        WINDOW_ARCH_CORNER(96, 72, 3),
        WHISTLE_TASSEL(48, 84, 3),
        LEVER_BASE(84, 108, 3),
        LEVER_KNOB(44, 44, 3),
        PASSPORT_CREST(72, 72, 3),
        ARTIFACT_CARDS_BOX(96, 84, 3),
        ARTIFACT_TAROT_SLIP(44, 62, 3),
        ARTIFACT_TRUNK_BODY(96, 62, 3),
        ARTIFACT_TRUNK_LID(96, 36, 3),
        ARTIFACT_DESK_BELL(92, 82, 3),
        ARTIFACT_SLOT_FRAME(96, 82, 3),
        ARTIFACT_ALBUM_BASE(92, 82, 3),
        ARTIFACT_ALBUM_PAGE(84, 74, 3),
        ARTIFACT_FLAG_STAND(88, 86, 3),
        KEY_TAG_BRONZE(128, 60, 3),
        KEY_TAG_GOLD(128, 60, 3),
        KEY_SAFETY_COVER(124, 52, 3),
        TELEGRAPH_KEY_BASE(112, 64, 3),
        STEAM_PUFF(64, 64, 2);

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

    /** 注册客户端资源重载监听，确保材质重载时自动清理缓存纹理。 */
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

    /** 释放全部已烘焙动态纹理。 */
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
        return draw(g, art, x, y, w, h, color, false);
    }

    public static boolean draw(GuiGraphics g, Art art, int x, int y, int w, int h, int color, boolean mirrored) {
        if (art == null || w <= 0 || h <= 0 || (color >>> 24) == 0) {
            return false;
        }
        BakedArt baked = get(art);
        if (baked == null) {
            return false;
        }
        baked.draw(g, x, y, w, h, color, mirrored);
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
            baked = CinemaUiBridge.bakeSkija("salon/" + art.name().toLowerCase(Locale.ROOT),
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
            case WINDOW_ARCH_CORNER -> paintWindowArchCorner(c);
            case WHISTLE_TASSEL -> paintWhistleTassel(c);
            case LEVER_BASE -> paintLeverBase(c);
            case LEVER_KNOB -> paintLeverKnob(c);
            case PASSPORT_CREST -> paintPassportCrest(c);
            case ARTIFACT_CARDS_BOX -> paintArtifactCardsBox(c);
            case ARTIFACT_TAROT_SLIP -> paintArtifactTarotSlip(c);
            case ARTIFACT_TRUNK_BODY -> paintArtifactTrunkBody(c);
            case ARTIFACT_TRUNK_LID -> paintArtifactTrunkLid(c);
            case ARTIFACT_DESK_BELL -> paintArtifactDeskBell(c);
            case ARTIFACT_SLOT_FRAME -> paintArtifactSlotFrame(c);
            case ARTIFACT_ALBUM_BASE -> paintArtifactAlbumBase(c);
            case ARTIFACT_ALBUM_PAGE -> paintArtifactAlbumPage(c);
            case ARTIFACT_FLAG_STAND -> paintArtifactFlagStand(c);
            case KEY_TAG_BRONZE -> paintKeyTag(c, false);
            case KEY_TAG_GOLD -> paintKeyTag(c, true);
            case KEY_SAFETY_COVER -> paintKeySafetyCover(c);
            case TELEGRAPH_KEY_BASE -> paintTelegraphKeyBase(c);
            case STEAM_PUFF -> paintSteamPuff(c);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 观景车窗锻造黄铜拱角
    // ══════════════════════════════════════════════════════════════════

    private static void paintWindowArchCorner(Canvas c) {
        try (PathBuilder pb = new PathBuilder()) {
            pb.moveTo(0F, 0F).lineTo(96F, 0F).lineTo(96F, 12F)
                    .quadTo(34F, 14F, 14F, 72F).lineTo(0F, 72F).closePath();
            try (Path spandrel = pb.detach();
                 Paint fill = new Paint().setAntiAlias(true)
                         .setShader(Shader.makeLinearGradient(0, 0, 88, 68, DARK_STEEL_RAMP, null));
                 Paint stroke = brassStroke(0, 0, 96, 72, 2.0F)) {
                c.drawPath(spandrel, fill);
                c.drawPath(spandrel, stroke);
            }
        }
        // 内嵌放射状 Art-Deco 拱肋花纹
        try (Paint rib = brassStroke(0, 0, 80, 60, 1.25F);
             Paint inner = strokePaint(0x88F3CF83, 0.9F)) {
            try (PathBuilder arc = new PathBuilder()) {
                arc.moveTo(86F, 8F).quadTo(30F, 10F, 10F, 64F);
                try (Path p = arc.detach()) {
                    c.drawPath(p, rib);
                }
            }
            c.drawLine(6F, 6F, 34F, 26F, inner);
            c.drawLine(6F, 6F, 52F, 14F, inner);
            c.drawLine(6F, 6F, 18F, 42F, inner);
        }
        drawRivet(c, 12F, 12F, 3.0F);
        drawRivet(c, 34F, 8F, 2.1F);
        drawRivet(c, 8F, 32F, 2.1F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 绯红丝绒 × 黄铜流苏汽笛拉绳垂坠
    // ══════════════════════════════════════════════════════════════════

    private static void paintWhistleTassel(Canvas c) {
        float cx = 24F;
        // 顶部黄铜挂环
        try (Paint ring = brassStroke(14, 2, 34, 20, 2.6F)) {
            c.drawCircle(cx, 10F, 6.5F, ring);
        }
        // 上黄铜钟形束腰帽
        try (PathBuilder cap = new PathBuilder()) {
            cap.moveTo(cx - 7F, 16F).lineTo(cx + 7F, 16F)
                    .lineTo(cx + 10F, 30F).lineTo(cx - 10F, 30F).closePath();
            try (Path p = cap.detach();
                 Paint fill = brassFill(cx - 10, 16, cx + 10, 30);
                 Paint rim = strokePaint(0xCCFCE5A6, 1.0F)) {
                c.drawPath(p, fill);
                c.drawPath(p, rim);
            }
        }
        // 双环黄铜装饰箍
        try (Paint band = brassFill(cx - 11, 28, cx + 11, 34)) {
            c.drawRRect(RRect.makeLTRB(cx - 11F, 28.5F, cx + 11F, 33.5F, 2.5F), band);
        }
        // 丝绒流苏裙摆
        try (PathBuilder skirt = new PathBuilder()) {
            skirt.moveTo(cx - 9.5F, 33F).lineTo(cx + 9.5F, 33F)
                    .quadTo(cx + 15.5F, 58F, cx + 14.5F, 76F)
                    .quadTo(cx, 81F, cx - 14.5F, 76F)
                    .quadTo(cx - 15.5F, 58F, cx - 9.5F, 33F).closePath();
            try (Path p = skirt.detach();
                 Paint fill = new Paint().setAntiAlias(true)
                         .setShader(Shader.makeLinearGradient(cx - 14, 33, cx + 14, 78, CRIMSON_RAMP, null));
                 Paint edge = strokePaint(0xAA4A0B12, 1.1F)) {
                c.drawPath(p, fill);
                c.drawPath(p, edge);
            }
        }
        // 流苏垂直丝线高光纹理与底部金丝
        try (Paint strand = strokePaint(0x55F3CF83, 0.9F);
             Paint darkStrand = strokePaint(0x6634070D, 1.0F)) {
            for (int i = -4; i <= 4; i++) {
                float tx = cx + i * 2.0F;
                float bx = cx + i * 3.1F;
                c.drawLine(tx, 35F, bx, 75.5F, (i & 1) == 0 ? strand : darkStrand);
            }
        }
        // 底部黄铜收口珠与金线
        try (Paint bead = brassFill(cx - 13, 73, cx + 13, 78);
             Paint goldHem = strokePaint(0xFFEBC373, 1.5F)) {
            c.drawLine(cx - 12F, 75.5F, cx + 12F, 75.5F, goldHem);
            c.drawCircle(cx, 31F, 2.2F, bead);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 重型铁路道岔扳手底座 & 握把
    // ══════════════════════════════════════════════════════════════════

    private static void paintLeverBase(Canvas c) {
        // 重型铸铁弧形象限齿板
        try (PathBuilder base = new PathBuilder()) {
            base.moveTo(14F, 12F).lineTo(70F, 12F).lineTo(76F, 22F)
                    .lineTo(76F, 88F).lineTo(70F, 98F).lineTo(14F, 98F)
                    .lineTo(8F, 88F).lineTo(8F, 22F).closePath();
            try (Path p = base.detach();
                 Paint fill = new Paint().setAntiAlias(true)
                         .setShader(Shader.makeLinearGradient(8, 12, 76, 98, DARK_STEEL_RAMP, null));
                 Paint border = brassStroke(8, 12, 76, 98, 2.2F)) {
                c.drawPath(p, fill);
                c.drawPath(p, border);
            }
        }
        // 中央深邃滑轨槽
        try (Paint slotFill = new Paint().setColor(0xFF06050A).setAntiAlias(true);
             Paint slotRim = brassStroke(32, 20, 52, 90, 1.5F)) {
            RRect slot = RRect.makeLTRB(33F, 21F, 51F, 89F, 9F);
            c.drawRRect(slot, slotFill);
            c.drawRRect(slot, slotRim);
        }
        // 两侧精密机械限位齿刻度
        try (Paint tick = strokePaint(0xAAD9A441, 1.25F)) {
            for (int i = 0; i <= 6; i++) {
                float y = 26F + i * 9.5F;
                float len = (i == 0 || i == 3 || i == 6) ? 9F : 5F;
                c.drawLine(30F - len, y, 30F, y, tick);
                c.drawLine(54F, y, 54F + len, y, tick);
            }
        }
        drawRivet(c, 18F, 20F, 2.8F);
        drawRivet(c, 66F, 20F, 2.8F);
        drawRivet(c, 18F, 90F, 2.8F);
        drawRivet(c, 66F, 90F, 2.8F);
    }

    private static void paintLeverKnob(Canvas c) {
        float cx = 22F, cy = 22F;
        // 外环黄铜法兰
        try (Paint outer = brassFill(4, 4, 40, 40)) {
            c.drawCircle(cx, cy, 18F, outer);
        }
        // 内球体高光球头
        try (Paint core = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx - 5F, cy - 5F, 20F,
                        new int[]{0xFFFFF2C6, 0xFFD9A441, 0xFF6B4318}, new float[]{0.0F, 0.55F, 1.0F}));
             Paint rim = strokePaint(0xBB3B240E, 1.3F)) {
            c.drawCircle(cx, cy, 14.5F, core);
            c.drawCircle(cx, cy, 18F, rim);
        }
        // 中央星芒暗刻
        try (Paint star = strokePaint(0x88523314, 1.2F)) {
            c.drawCircle(cx, cy, 6.5F, star);
            c.drawLine(cx - 9F, cy, cx + 9F, cy, star);
            c.drawLine(cx, cy - 9F, cx, cy + 9F, star);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 头等乘车护照烫金飞轮纹章
    // ══════════════════════════════════════════════════════════════════

    private static void paintPassportCrest(Canvas c) {
        float cx = 36F, cy = 36F;
        try (Paint ring = brassStroke(8, 8, 64, 64, 1.8F);
             Paint thin = strokePaint(0x99F3CF83, 1.0F)) {
            c.drawCircle(cx, cy, 24F, ring);
            c.drawCircle(cx, cy, 18F, thin);
            // 翼纹
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < 3; i++) {
                    float y = cy - 6F + i * 6F;
                    float x0 = cx + side * 19F;
                    float x1 = cx + side * (33F - i * 3F);
                    c.drawLine(x0, y, x1, y - 2F, ring);
                }
            }
            // 车轮辐条
            for (int i = 0; i < 8; i++) {
                float a = (float) (i * Math.PI / 4.0);
                c.drawLine(cx + Mth.cos(a) * 5F, cy + Mth.sin(a) * 5F,
                        cx + Mth.cos(a) * 18F, cy + Mth.sin(a) * 18F, thin);
            }
        }
        drawRivet(c, cx, cy, 4.5F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 六大桌面活体实体器物
    // ══════════════════════════════════════════════════════════════════

    /** 器物 1：职业卡 —— 鎏金塔罗卡匣底座与独立弹射牌片。 */
    private static void paintArtifactCardsBox(Canvas c) {
        // 底部托匣主体
        try (Paint body = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(12, 34, 84, 78,
                        new int[]{0xFF2B202C, 0xFF17121C, 0xFF211A24}, null));
             Paint rim = brassStroke(12, 34, 84, 78, 2.0F)) {
            RRect box = RRect.makeLTRB(12F, 36F, 84F, 78F, 6F);
            c.drawRRect(box, body);
            c.drawRRect(box, rim);
        }
        // 中央半圆拇指取牌缺口装饰线
        try (Paint notch = new Paint().setColor(0xFF0A0810).setAntiAlias(true);
             Paint notchRim = brassStroke(36, 34, 60, 48, 1.4F)) {
            c.drawCircle(48F, 36F, 10F, notch);
            c.drawArc(38F, 26F, 58F, 46F, 0F, 180F, false, notchRim);
        }
        // 前面黄铜星辉菱纹牌
        try (PathBuilder diamond = new PathBuilder();
             Paint fill = brassFill(36, 48, 60, 68)) {
            diamond.moveTo(48F, 49F).lineTo(58F, 58F).lineTo(48F, 67F).lineTo(38F, 58F).closePath();
            try (Path p = diamond.detach()) {
                c.drawPath(p, fill);
            }
        }
        drawRivet(c, 19F, 43F, 2.0F);
        drawRivet(c, 77F, 43F, 2.0F);
        drawRivet(c, 19F, 71F, 2.0F);
        drawRivet(c, 77F, 71F, 2.0F);
    }

    private static void paintArtifactTarotSlip(Canvas c) {
        try (Paint cardBg = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(4, 4, 40, 58,
                        new int[]{0xFF332333, 0xFF1A1422, 0xFF2A1B26}, null));
             Paint gold = brassStroke(4, 4, 40, 58, 1.8F);
             Paint fine = strokePaint(0xBBF3CF83, 1.0F)) {
            RRect r = RRect.makeLTRB(4F, 4F, 40F, 58F, 4F);
            c.drawRRect(r, cardBg);
            c.drawRRect(r, gold);
            c.drawRRect(RRect.makeLTRB(8F, 8F, 36F, 54F, 2F), fine);
            // 中央星月图腾
            c.drawCircle(22F, 27F, 7F, fine);
            c.drawLine(22F, 15F, 22F, 39F, fine);
            c.drawLine(12F, 27F, 32F, 27F, fine);
        }
    }

    /** 器物 2：仓库 —— 曜石黄铜保险手提箱（箱体与独立掀盖分离，悬停真实掀盖冒金光！）。 */
    private static void paintArtifactTrunkBody(Canvas c) {
        try (Paint leather = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(8, 6, 88, 56,
                        new int[]{0xFF261E29, 0xFF14101A, 0xFF1E1722}, null));
             Paint brass = brassStroke(8, 6, 88, 56, 2.2F)) {
            RRect trunk = RRect.makeLTRB(8F, 6F, 88F, 56F, 5F);
            c.drawRRect(trunk, leather);
            c.drawRRect(trunk, brass);
        }
        // 两条垂直黄铜加固皮带
        try (Paint strap = brassFill(22, 6, 30, 56);
             Paint strapR = brassFill(66, 6, 74, 56)) {
            c.drawRect(Rect.makeLTRB(23F, 7F, 29F, 55F), strap);
            c.drawRect(Rect.makeLTRB(67F, 7F, 73F, 55F), strapR);
        }
        // 中央锁孔铜牌
        try (Paint plate = brassFill(41, 14, 55, 34);
             Paint keyhole = new Paint().setColor(0xFF0A080F).setAntiAlias(true)) {
            c.drawRRect(RRect.makeLTRB(41F, 14F, 55F, 34F, 3F), plate);
            c.drawCircle(48F, 22F, 3.0F, keyhole);
            c.drawRect(Rect.makeLTRB(46.7F, 23F, 49.3F, 30F), keyhole);
        }
        // 四角护铜包角
        drawCornerCap(c, 8F, 56F, true, false);
        drawCornerCap(c, 88F, 56F, false, false);
    }

    private static void paintArtifactTrunkLid(Canvas c) {
        // 提手弧柄
        try (Paint handle = brassStroke(32, 2, 64, 16, 3.2F)) {
            c.drawArc(34F, 3F, 62F, 21F, 180F, 180F, false, handle);
        }
        // 弧顶箱盖
        try (Paint lidFill = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(8, 12, 88, 34,
                        new int[]{0xFF332735, 0xFF1D1724, 0xFF28202D}, null));
             Paint rim = brassStroke(8, 12, 88, 34, 2.1F)) {
            RRect lid = RRect.makeLTRB(8F, 12F, 88F, 34F, 6F);
            c.drawRRect(lid, lidFill);
            c.drawRRect(lid, rim);
        }
        // 双扣金属锁舌
        try (Paint clasp = brassFill(21, 20, 31, 34);
             Paint claspR = brassFill(65, 20, 75, 34)) {
            c.drawRRect(RRect.makeLTRB(22F, 14F, 30F, 34F, 2F), clasp);
            c.drawRRect(RRect.makeLTRB(66F, 14F, 74F, 34F, 2F), claspR);
        }
    }

    /** 器物 3：商城 —— 头等沙龙黄铜前台桌铃。 */
    private static void paintArtifactDeskBell(Canvas c) {
        float cx = 46F;
        // 顶部按压铜钮
        try (Paint stem = brassFill(cx - 3, 12, cx + 3, 22);
             Paint cap = brassFill(cx - 10, 8, cx + 10, 15)) {
            c.drawRect(Rect.makeLTRB(cx - 2.8F, 13F, cx + 2.8F, 22F), stem);
            c.drawRRect(RRect.makeLTRB(cx - 9.5F, 8F, cx + 9.5F, 14.5F, 3F), cap);
        }
        // 金属抛光穹顶铃罩
        try (PathBuilder dome = new PathBuilder()) {
            dome.moveTo(14F, 60F).quadTo(14F, 20F, cx, 20F)
                    .quadTo(78F, 20F, 78F, 60F).closePath();
            try (Path p = dome.detach();
                 Paint fill = new Paint().setAntiAlias(true)
                         .setShader(Shader.makeRadialGradient(cx - 12F, 32F, 54F,
                                 new int[]{0xFFFFF5D1, 0xFFE3B452, 0xFF8B5B23, 0xFF472C12},
                                 new float[]{0.0F, 0.42F, 0.78F, 1.0F}));
                 Paint rim = strokePaint(0xCCF3CF83, 1.4F)) {
                c.drawPath(p, fill);
                c.drawPath(p, rim);
            }
        }
        // 高光新月反射带
        try (Paint glare = strokePaint(0x99FFF9E6, 2.4F)) {
            c.drawArc(22F, 26F, 64F, 58F, 205F, 58F, false, glare);
        }
        // 曜石与黄铜阶梯底座
        try (Paint baseDark = new Paint().setColor(0xFF14101A).setAntiAlias(true);
             Paint baseBrass = brassFill(8, 60, 84, 74);
             Paint baseEdge = brassStroke(8, 60, 84, 74, 1.6F)) {
            c.drawRRect(RRect.makeLTRB(10F, 59F, 82F, 67F, 3F), baseBrass);
            c.drawRRect(RRect.makeLTRB(7F, 66F, 85F, 75F, 4F), baseDark);
            c.drawRRect(RRect.makeLTRB(7F, 66F, 85F, 75F, 4F), baseEdge);
        }
    }

    /** 器物 4：抽奖 —— 微缩三轴黄铜命运机外壳（镂空三视窗，让底层飞转滚轮透出！）。 */
    private static void paintArtifactSlotFrame(Canvas c) {
        Path shell;
        try (PathBuilder body = new PathBuilder()) {
            body.addRRect(RRect.makeLTRB(10F, 10F, 82F, 74F, 8F));
            shell = body.detach();
        }
        Path cutouts;
        try (PathBuilder holes = new PathBuilder()) {
            holes.addRRect(RRect.makeLTRB(17F, 24F, 35F, 54F, 3F));
            holes.addRRect(RRect.makeLTRB(37F, 24F, 55F, 54F, 3F));
            holes.addRRect(RRect.makeLTRB(57F, 24F, 75F, 54F, 3F));
            cutouts = holes.detach();
        }
        try (Path finalShell = Path.makeCombining(shell, cutouts, PathOp.DIFFERENCE)) {
            shell.close();
            cutouts.close();
            if (finalShell != null) {
                try (Paint fill = new Paint().setAntiAlias(true)
                        .setShader(Shader.makeLinearGradient(10, 10, 82, 74,
                                new int[]{0xFF2D212F, 0xFF17121E, 0xFF231A26}, null));
                     Paint border = brassStroke(10, 10, 82, 74, 2.2F)) {
                    c.drawPath(finalShell, fill);
                    c.drawPath(finalShell, border);
                }
            }
        }
        // 三视窗黄铜细框
        try (Paint wRim = brassStroke(16, 23, 76, 55, 1.3F)) {
            c.drawRRect(RRect.makeLTRB(17F, 24F, 35F, 54F, 3F), wRim);
            c.drawRRect(RRect.makeLTRB(37F, 24F, 55F, 54F, 3F), wRim);
            c.drawRRect(RRect.makeLTRB(57F, 24F, 75F, 54F, 3F), wRim);
        }
        // 顶部拱形灯牌与右侧迷你拉杆
        try (Paint topBar = brassFill(26, 13, 66, 20);
             Paint leverArm = brassStroke(82, 22, 92, 52, 2.6F);
             Paint knob = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeRadialGradient(89F, 20F, 7F,
                             new int[]{0xFFFF868B, 0xFFB82430, 0xFF5D0D15}, null))) {
            c.drawRRect(RRect.makeLTRB(26F, 13.5F, 66F, 19.5F, 3F), topBar);
            c.drawLine(82F, 46F, 90F, 46F, leverArm);
            c.drawLine(90F, 46F, 90F, 23F, leverArm);
            c.drawCircle(90F, 21F, 5.0F, knob);
        }
        // 底部出币口
        try (Paint tray = new Paint().setColor(0xFF0A080F).setAntiAlias(true);
             Paint trayRim = brassStroke(24, 60, 68, 69, 1.2F)) {
            c.drawRRect(RRect.makeLTRB(24F, 60F, 68F, 68.5F, 3F), tray);
            c.drawRRect(RRect.makeLTRB(24F, 60F, 68F, 68.5F, 3F), trayRim);
        }
    }

    /** 器物 5：皮肤图鉴 —— 压花皮革装帧画册（底座与悬停翻翘页分离）。 */
    private static void paintArtifactAlbumBase(Canvas c) {
        // 书脊阴影与内页厚度
        try (Paint pages = new Paint().setColor(0xFFD9CDB6).setAntiAlias(true);
             Paint cover = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeLinearGradient(12, 8, 82, 74,
                             new int[]{0xFF3E1C26, 0xFF21121B, 0xFF2D1620}, null));
             Paint gold = brassStroke(12, 8, 82, 74, 2.0F)) {
            c.drawRRect(RRect.makeLTRB(16F, 12F, 84F, 74F, 4F), pages);
            c.drawRRect(RRect.makeLTRB(12F, 8F, 80F, 72F, 4F), cover);
            c.drawRRect(RRect.makeLTRB(12F, 8F, 80F, 72F, 4F), gold);
        }
        // 左侧书脊压纹
        try (Paint spine = brassFill(12, 8, 22, 72);
             Paint rib = strokePaint(0x883A220E, 1.2F)) {
            c.drawRRect(RRect.makeLTRB(12F, 8F, 21F, 72F, 3F), spine);
            for (float y = 18F; y <= 62F; y += 11F) {
                c.drawLine(13F, y, 20F, y, rib);
            }
        }
        // 封面菱形烫金徽框
        try (Paint frame = strokePaint(0xCCF3CF83, 1.3F)) {
            c.drawRRect(RRect.makeLTRB(26F, 14F, 74F, 66F, 2F), frame);
            try (PathBuilder dia = new PathBuilder()) {
                dia.moveTo(50F, 24F).lineTo(64F, 40F).lineTo(50F, 56F).lineTo(36F, 40F).closePath();
                try (Path p = dia.detach()) {
                    c.drawPath(p, frame);
                }
            }
        }
    }

    private static void paintArtifactAlbumPage(Canvas c) {
        // 翘起的一页羊皮纸金箔内页
        try (PathBuilder page = new PathBuilder()) {
            page.moveTo(18F, 10F).lineTo(74F, 6F).quadTo(78F, 36F, 72F, 68F)
                    .lineTo(18F, 66F).closePath();
            try (Path p = page.detach();
                 Paint fill = new Paint().setAntiAlias(true)
                         .setShader(Shader.makeLinearGradient(18, 6, 78, 68,
                                 new int[]{0xFFEDE2C8, 0xFFD2C1A1, 0xFFF5ECD8}, null));
                 Paint edge = strokePaint(0xBB9F7E4A, 1.2F)) {
                c.drawPath(p, fill);
                c.drawPath(p, edge);
            }
        }
        try (Paint ink = strokePaint(0x887A5930, 1.1F)) {
            c.drawCircle(48F, 32F, 12F, ink);
            c.drawLine(32F, 50F, 64F, 50F, ink);
            c.drawLine(36F, 56F, 60F, 56F, ink);
        }
    }

    /** 器物 6：概率 UP —— 迷你黄铜桌面祈愿旗架（正中挂实时风动 14×17 UP 职业实旗！）。 */
    private static void paintArtifactFlagStand(Canvas c) {
        float cx = 44F;
        // 阶梯底座
        try (Paint base = brassFill(20, 70, 68, 82);
             Paint dark = new Paint().setColor(0xFF15111B).setAntiAlias(true);
             Paint rim = brassStroke(20, 70, 68, 82, 1.4F)) {
            c.drawRRect(RRect.makeLTRB(26F, 69F, 62F, 75F, 3F), base);
            c.drawRRect(RRect.makeLTRB(18F, 74F, 70F, 82F, 3F), dark);
            c.drawRRect(RRect.makeLTRB(18F, 74F, 70F, 82F, 3F), rim);
        }
        // 中央细立杆与顶矛头
        try (Paint pole = brassFill(cx - 2.5F, 8, cx + 2.5F, 72);
             Paint bar = brassFill(14, 16, 74, 21)) {
            c.drawRect(Rect.makeLTRB(cx - 2.2F, 12F, cx + 2.2F, 70F), pole);
            c.drawRRect(RRect.makeLTRB(14F, 16.5F, 74F, 21.0F, 2F), bar);
        }
        drawRivet(c, cx, 10F, 4.0F);
        drawRivet(c, 14F, 18.7F, 3.0F);
        drawRivet(c, 74F, 18.7F, 3.0F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 6. 酒店前台物理单摆铜钥匙挂牌 & OP 防误触金属翻盖
    // ══════════════════════════════════════════════════════════════════

    private static void paintKeyTag(Canvas c, boolean highlighted) {
        float w = 128F, h = 60F;
        Path plate;
        try (PathBuilder pb = new PathBuilder()) {
            // Art-Deco 阶梯切角酒店黄铜钥匙挂牌轮廓
            pb.moveTo(14F, 8F).lineTo(w - 14F, 8F)
                    .lineTo(w - 6F, 16F).lineTo(w - 6F, h - 14F)
                    .lineTo(w - 14F, h - 6F).lineTo(14F, h - 6F)
                    .lineTo(6F, h - 14F).lineTo(6F, 16F).closePath();
            plate = pb.detach();
        }
        // 顶部中心真实镂空挂环圆孔！
        Path hole;
        try (PathBuilder hb = new PathBuilder()) {
            hb.addCircle(w * 0.5F, 13.5F, 3.2F);
            hole = hb.detach();
        }
        try (Path finalTag = Path.makeCombining(plate, hole, PathOp.DIFFERENCE)) {
            plate.close();
            hole.close();
            if (finalTag != null) {
                int[] bgColors = highlighted
                        ? new int[]{0xFF3A2922, 0xFF201824, 0xFF33231D}
                        : new int[]{0xFF1F1A26, 0xFF13101A, 0xFF1B1622};
                try (Paint fill = new Paint().setAntiAlias(true)
                        .setShader(Shader.makeLinearGradient(6, 8, w - 6, h - 6, bgColors, null));
                     Paint rim = highlighted
                             ? brassStroke(6, 8, w - 6, h - 6, 2.2F)
                             : strokePaint(0xBB7F5E34, 1.6F)) {
                    c.drawPath(finalTag, fill);
                    c.drawPath(finalTag, rim);
                }
            }
        }
        // 内框细饰线与顶部挂孔金属加固环
        try (Paint inner = strokePaint(highlighted ? 0xAAF7DC98 : 0x55B88E46, 1.0F)) {
            c.drawRRect(RRect.makeLTRB(11F, 18F, w - 11F, h - 10F, 3F), inner);
            c.drawCircle(w * 0.5F, 13.5F, 4.4F, inner);
        }
    }

    private static void paintKeySafetyCover(Canvas c) {
        float w = 124F, h = 52F;
        // 半透明暗烟玻璃护盖 + 黄铜铰链框 + 斜向安全警示暗纹
        try (Paint glass = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(4, 4, w - 4, h - 4,
                        new int[]{0x88382328, 0x661C141F, 0x882D1B22}, null));
             Paint rim = brassStroke(4, 4, w - 4, h - 4, 1.8F);
             Paint hatch = strokePaint(0x44D9A441, 1.1F)) {
            RRect rect = RRect.makeLTRB(4F, 4F, w - 4F, h - 4F, 5F);
            c.drawRRect(rect, glass);
            c.save();
            c.clipRRect(rect, ClipMode.INTERSECT, true);
            for (float x = -h; x < w + h; x += 12F) {
                c.drawLine(x, 4F, x + h * 0.7F, h - 4F, hatch);
            }
            c.restore();
            c.drawRRect(rect, rim);
        }
        // 顶部铰链双铜销
        try (Paint hinge = brassFill(18, 2, 34, 8);
             Paint hingeR = brassFill(w - 34, 2, w - 18, 8)) {
            c.drawRRect(RRect.makeLTRB(18F, 2F, 34F, 7.5F, 2F), hinge);
            c.drawRRect(RRect.makeLTRB(w - 34F, 2F, w - 18F, 7.5F, 2F), hingeR);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 7. 桌角复古黄铜摩斯发报电键 & 蒸汽云团
    // ══════════════════════════════════════════════════════════════════

    private static void paintTelegraphKeyBase(Canvas c) {
        // 曜石木纹底座
        try (Paint base = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(6, 26, 106, 58, DARK_STEEL_RAMP, null));
             Paint rim = brassStroke(6, 26, 106, 58, 1.8F)) {
            RRect r = RRect.makeLTRB(6F, 28F, 106F, 58F, 6F);
            c.drawRRect(r, base);
            c.drawRRect(r, rim);
        }
        // 中央支点座与接线端子螺母
        try (Paint post = brassFill(52, 16, 66, 44);
             Paint anvil = brassFill(22, 34, 34, 46)) {
            c.drawRRect(RRect.makeLTRB(54F, 18F, 64F, 44F, 2F), post);
            c.drawRRect(RRect.makeLTRB(23F, 36F, 33F, 45F, 2F), anvil);
        }
        drawRivet(c, 92F, 43F, 4.0F);
        drawRivet(c, 16F, 43F, 2.5F);
    }

    private static void paintSteamPuff(Canvas c) {
        try (Paint puff = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(30F, 29F, 30F,
                        new int[]{0xEEFFF9EC, 0x88E7DCC8, 0x22C8C2BA, 0x00C8C2BA},
                        new float[]{0.0F, 0.36F, 0.72F, 1.0F}))) {
            c.drawCircle(32F, 32F, 30F, puff);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 辅助绘图工具
    // ══════════════════════════════════════════════════════════════════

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

    private static void drawRivet(Canvas c, float cx, float cy, float r) {
        try (Paint p = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx - r * 0.35F, cy - r * 0.35F, r * 1.4F,
                        new int[]{0xFFFFF4D2, 0xFFD9A441, 0xFF5D3C19}, null))) {
            c.drawCircle(cx, cy, r, p);
        }
    }

    private static void drawCornerCap(Canvas c, float cornerX, float cornerY, boolean left, boolean top) {
        float dx = left ? 10F : -10F;
        float dy = top ? 10F : -10F;
        try (PathBuilder pb = new PathBuilder();
             Paint fill = brassFill(cornerX - 10, cornerY - 10, cornerX + 10, cornerY + 10)) {
            pb.moveTo(cornerX, cornerY).lineTo(cornerX + dx, cornerY).lineTo(cornerX, cornerY + dy).closePath();
            try (Path p = pb.detach()) {
                c.drawPath(p, fill);
            }
        }
    }
}
