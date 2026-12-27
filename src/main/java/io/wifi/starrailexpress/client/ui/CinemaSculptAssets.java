package io.wifi.starrailexpress.client.ui;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.Rect;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.BakedArt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.EnumMap;
import java.util.EnumSet;

/**
 * <b>午夜特快 · Skija 3× 超采样 Art-Deco 矢量雕塑资产库</b>。
 *
 * <p>
 * 彻底告别 1px 粗糙像素黑框：所有核心视觉载体（硬卡车票与真月牙咬口打孔、不规则熔融滴蜡火漆印、
 * 燕尾丝绒黄铜挂旗、复古怀表表盘、Art-Deco 面板雕花切角、7 大零贴图地图气象车站纹章、
 * MVP 雕花肖像画框与 3 枚高光铜勋章）全部由 Skija 以 3× 超采样离屏烘焙并缓存，
 * 渲染零 GC、支持资源重载自动释放、且 Skija 不可用时静默降级。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class CinemaSculptAssets {

    private static final int[] METAL_RAMP = {
            0xFF5A3E1F, 0xFFC8943C, 0xFFF7DC98, 0xFF8C5B26, 0xFFEBC373, 0xFF6B4823
    };
    private static final int[] SILVER_RAMP = {
            0xFF565D6A, 0xFFBAC4D4, 0xFFF2F6FC, 0xFF7B8596, 0xFFD9E1EE
    };

    public enum Art {
        TICKET_CARD(360, 136, 3),
        TICKET_CARD_PUNCHED(360, 136, 3),
        WAX_SEAL_CRIMSON(96, 96, 3),
        WAX_SEAL_GOLD(96, 96, 3),
        WAX_SEAL_SILVER(96, 96, 3),
        VELVET_PENNANT(96, 144, 3),
        POCKET_WATCH_DIAL(84, 84, 3),
        MVP_PORTRAIT_FRAME(132, 132, 3),
        PANEL_CORNER_DECO(48, 48, 3),
        MAP_CREST_SNOW(110, 110, 3),
        MAP_CREST_SAND(110, 110, 3),
        MAP_CREST_OCEAN(110, 110, 3),
        MAP_CREST_CRASH(110, 110, 3),
        MAP_CREST_GRAVITY(110, 110, 3),
        MAP_CREST_EXPRESS(110, 110, 3),
        MAP_CREST_RANDOM(110, 110, 3),
        MEDAL_HUNTER(64, 64, 3),
        MEDAL_PASSENGER(64, 64, 3),
        MEDAL_SURVIVOR(64, 64, 3),
        TICKET_PUNCHER_JAW(96, 68, 3),
        FROST_CORNER(120, 120, 3),
        MODE_EMBLEM_MURDER(144, 144, 3),
        MODE_EMBLEM_ROTATION(144, 144, 3),
        MODE_EMBLEM_REVOLVER(144, 144, 3),
        MODE_EMBLEM_WHEEL(144, 144, 3),
        BRASS_PAPERCLIP(36, 64, 3),
        PASS_SLOT_BEZEL(156, 46, 3);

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

    private CinemaSculptAssets() {
    }

    /** 响应客户端资源重载（F3+T），显式释放已烘焙动态纹理并清空失败缓存。 */
    public static void invalidate() {
        io.wifi.starrailexpress.content.vote.client.OpeningRolePassDrawer.invalidatePeek();
        Minecraft client = Minecraft.getInstance();
        for (BakedArt b : CACHE.values()) {
            b.release(client);
        }
        CACHE.clear();
        FAILED.clear();
        cachedManager = new WeakReference<>(null);
    }

    @Nullable
    public static ResourceLocation textureId(@Nullable Art art) {
        if (art == null) {
            return null;
        }
        BakedArt baked = get(art);
        return baked != null ? baked.textureId() : null;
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
    static void corners(GuiGraphics g, float x, float y, float w, float h, int size, int color) {
        BakedArt art = get(Art.PANEL_CORNER_DECO);
        if (art != null) CinemaUiBridge.corners(art, g, x, y, w, h, size, color);
    }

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
            baked = CinemaUiBridge.bakeSkija("sculpt/" + art.name().toLowerCase(java.util.Locale.ROOT),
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
            case TICKET_CARD -> paintTicket(c, false);
            case TICKET_CARD_PUNCHED -> paintTicket(c, true);
            case WAX_SEAL_CRIMSON -> paintWaxSeal(c, 0xFFB82430, 0xFF6B0F17, 0xFFE35A60, 0xFFF3CF83);
            case WAX_SEAL_GOLD -> paintWaxSeal(c, 0xFFD9A441, 0xFF7A511B, 0xFFFCE2A6, 0xFF3E260C);
            case WAX_SEAL_SILVER -> paintWaxSeal(c, 0xFF8C97AA, 0xFF3E4554, 0xFFE1E8F4, 0xFF1E242E);
            case VELVET_PENNANT -> paintVelvetPennant(c);
            case POCKET_WATCH_DIAL -> paintPocketWatch(c);
            case MVP_PORTRAIT_FRAME -> paintMvpFrame(c);
            case PANEL_CORNER_DECO -> paintPanelCornerDeco(c);
            case MAP_CREST_SNOW -> paintMapCrest(c, 0);
            case MAP_CREST_SAND -> paintMapCrest(c, 1);
            case MAP_CREST_OCEAN -> paintMapCrest(c, 2);
            case MAP_CREST_CRASH -> paintMapCrest(c, 3);
            case MAP_CREST_GRAVITY -> paintMapCrest(c, 4);
            case MAP_CREST_EXPRESS -> paintMapCrest(c, 5);
            case MAP_CREST_RANDOM -> paintMapCrest(c, 6);
            case MEDAL_HUNTER -> paintMedal(c, 0);
            case MEDAL_PASSENGER -> paintMedal(c, 1);
            case MEDAL_SURVIVOR -> paintMedal(c, 2);
            case TICKET_PUNCHER_JAW -> paintTicketPuncher(c);
            case FROST_CORNER -> paintFrostCorner(c);
            case MODE_EMBLEM_MURDER -> paintModeEmblemMurder(c);
            case MODE_EMBLEM_ROTATION -> paintModeEmblemRotation(c);
            case MODE_EMBLEM_REVOLVER -> paintModeEmblemRevolver(c);
            case MODE_EMBLEM_WHEEL -> paintModeEmblemWheel(c);
            case BRASS_PAPERCLIP -> paintBrassPaperclip(c);
            case PASS_SLOT_BEZEL -> paintPassSlotBezel(c);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 头等硬卡车票（真实锯齿撕口 + Art-Deco 浮雕铜框 + 可穿透月牙检票咬口）
    // ══════════════════════════════════════════════════════════════════

    private static void paintTicket(Canvas c, boolean punched) {
        float w = 360F, h = 136F;
        float pad = 6F;
        c.save();

        // 构造带左右锯齿齿孔的车票真实外轮廓
        try (Path ticketShape = buildTicketContour(pad, pad, w - pad, h - pad, punched)) {
            // 外软阴影
            try (Paint shadow = new Paint().setColor(0x66050408).setAntiAlias(true)) {
                c.save();
                c.translate(2.5F, 3.5F);
                c.drawPath(ticketShape, shadow);
                c.restore();
            }

            c.clipPath(ticketShape, ClipMode.INTERSECT, true);

            // 深曜石暖炭纤维底板
            try (Paint bg = new Paint().setAntiAlias(true)
                    .setShader(Shader.makeLinearGradient(0, pad, w, h - pad,
                            new int[]{0xFF211C24, 0xFF141118, 0xFF1C161D}, null))) {
                c.drawRect(Rect.makeLTRB(0, 0, w, h), bg);
            }

            // 精致斜向暗纹 Guilloché 防伪网线
            try (Paint grain = strokePaint(0x16D9A441, 0.7F)) {
                for (float x = -h; x < w + h; x += 14F) {
                    c.drawLine(x, pad, x + h * 0.65F, h - pad, grain);
                }
            }

            // 中央巨幅暗纹指南针星盘水印
            drawSubtleWatermarkDial(c, 226F, h * 0.5F, 52F);

            // 左侧存根区微暗区分 + 虚线撕票轨（x = 96）
            try (Paint stub = new Paint().setColor(0x3608070C).setAntiAlias(true)) {
                c.drawRect(Rect.makeLTRB(pad, pad, 96F, h - pad), stub);
            }
            try (Paint perf = strokePaint(0x88B88A40, 1.15F)) {
                for (float py = pad + 8F; py < h - pad - 8F; py += 7.5F) {
                    c.drawLine(96F, py, 96F, Math.min(h - pad - 8F, py + 3.8F), perf);
                }
            }
            // 撕票线上下半圆缺口凹槽
            try (Paint notch = new Paint().setColor(0xCC09080D).setAntiAlias(true)) {
                c.drawCircle(96F, pad, 4.5F, notch);
                c.drawCircle(96F, h - pad, 4.5F, notch);
            }

            // 双层 Art-Deco 金属压边内框（四内切拱角）
            drawArtDecoInnerFrame(c, pad + 8F, pad + 7F, w - pad - 8F, h - pad - 7F);

            // 上下极细黄铜装饰双轨
            try (Paint metalLine = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(1.3F)
                    .setShader(Shader.makeLinearGradient(pad, 0, w - pad, 0, METAL_RAMP, null))) {
                c.drawLine(108F, pad + 17F, w - pad - 18F, pad + 17F, metalLine);
                c.drawLine(108F, h - pad - 17F, w - pad - 18F, h - pad - 17F, metalLine);
            }

            // 若已检票打孔：在右侧真实咬口边缘绘制金属反光压痕
            if (punched) {
                try (Paint rim = strokePaint(0xCCF3CF83, 1.4F)) {
                    c.drawCircle(w - pad + 1.5F, h * 0.5F, 14.5F, rim);
                }
            }
        }

        // 外沿一圈金属渐层描边（确保咬口和齿孔都有清晰金属亮沿）
        try (Path outline = buildTicketContour(pad, pad, w - pad, h - pad, punched);
             Paint stroke = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(1.45F)
                     .setShader(Shader.makeLinearGradient(pad, pad, w - pad, h - pad, METAL_RAMP, null))) {
            c.drawPath(outline, stroke);
        }

        c.restore();
    }

    private static Path buildTicketContour(float l, float t, float r, float b, boolean punched) {
        Path base;
        try (PathBuilder pb = new PathBuilder()) {
            float cut = 7F;
            pb.moveTo(l + cut, t);
            pb.lineTo(r - cut, t);
            pb.lineTo(r, t + cut);
            pb.lineTo(r, b - cut);
            pb.lineTo(r - cut, b);
            pb.lineTo(l + cut, b);
            pb.lineTo(l, b - cut);
            pb.lineTo(l, t + cut);
            pb.closePath();
            base = pb.detach();
        }
        // 左右车票半圆锯齿孔（真正镂空穿透！）
        try (PathBuilder holes = new PathBuilder()) {
            for (float py = t + 20F; py <= b - 20F; py += 16F) {
                holes.addCircle(l, py, 3.6F);
                if (!punched || Math.abs(py - (t + b) * 0.5F) > 19F) {
                    holes.addCircle(r, py, 3.6F);
                }
            }
            if (punched) {
                // 真实检票钳咬出的大月牙缺口
                holes.addCircle(r + 1.5F, (t + b) * 0.5F, 14.0F);
            }
            try (Path holePath = holes.detach()) {
                Path result = Path.makeCombining(base, holePath, io.github.humbleui.skija.PathOp.DIFFERENCE);
                base.close();
                return result != null ? result : buildFallbackRectPath(l, t, r, b);
            }
        }
    }

    private static Path buildFallbackRectPath(float l, float t, float r, float b) {
        try (PathBuilder pb = new PathBuilder()) {
            pb.addRect(Rect.makeLTRB(l, t, r, b));
            return pb.detach();
        }
    }

    private static void drawSubtleWatermarkDial(Canvas c, float cx, float cy, float r) {
        try (Paint p = strokePaint(0x1BD9A441, 0.9F)) {
            c.drawCircle(cx, cy, r, p);
            c.drawCircle(cx, cy, r * 0.78F, p);
            for (int i = 0; i < 24; i++) {
                float a = (float) (i * Math.PI * 2.0 / 24.0);
                float r0 = i % 6 == 0 ? r * 0.62F : r * 0.78F;
                c.drawLine(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, p);
            }
        }
    }

    private static void drawArtDecoInnerFrame(Canvas c, float l, float t, float r, float b) {
        float cut = 9F;
        try (PathBuilder pb = new PathBuilder();
             Paint p = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(1.0F)
                     .setShader(Shader.makeLinearGradient(l, t, r, b, METAL_RAMP, null))) {
            pb.moveTo(l + cut, t).lineTo(r - cut, t).quadTo(r - cut, t + cut, r, t + cut)
                    .lineTo(r, b - cut).quadTo(r - cut, b - cut, r - cut, b)
                    .lineTo(l + cut, b).quadTo(l + cut, b - cut, l, b - cut)
                    .lineTo(l, t + cut).quadTo(l + cut, t + cut, l + cut, t).closePath();
            try (Path path = pb.detach()) {
                c.drawPath(path, p);
            }
        }
        // 四角黄铜小铆钉
        try (Paint rivet = new Paint().setColor(0xFFEBC373).setAntiAlias(true)) {
            c.drawCircle(l + 4.5F, t + 4.5F, 1.5F, rivet);
            c.drawCircle(r - 4.5F, t + 4.5F, 1.5F, rivet);
            c.drawCircle(l + 4.5F, b - 4.5F, 1.5F, rivet);
            c.drawCircle(r - 4.5F, b - 4.5F, 1.5F, rivet);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 真实 12 瓣不规则熔融滴蜡立体火漆印章
    // ══════════════════════════════════════════════════════════════════

    private static void paintWaxSeal(Canvas c, int midCol, int darkCol, int hiCol, int emblemCol) {
        float cx = 48F, cy = 48F;
        try (Path blob = buildWaxBlobPath(cx, cy, 40F)) {
            // 柔和底投影
            try (Paint sh = new Paint().setColor(0x66050307).setAntiAlias(true)) {
                c.save();
                c.translate(2F, 3F);
                c.drawPath(blob, sh);
                c.restore();
            }
            // 立体滴蜡径向渐变填充
            try (Paint fill = new Paint().setAntiAlias(true)
                    .setShader(Shader.makeRadialGradient(cx - 10F, cy - 11F, 52F,
                            new int[]{hiCol, midCol, darkCol}, new float[]{0.0F, 0.56F, 1.0F}))) {
                c.drawPath(blob, fill);
            }
            // 滴蜡外缘压厚高光弧
            try (Paint rim = strokePaint(SRETheme.withAlpha(hiCol, 0.55F), 1.6F)) {
                c.drawPath(blob, rim);
            }
        }

        // 内凹浮雕印盘
        try (Paint well = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(cx - 26F, cy - 26F, cx + 26F, cy + 26F,
                        new int[]{darkCol, midCol, SRETheme.blendColors(midCol, hiCol, 0.35F)}, null))) {
            c.drawCircle(cx, cy, 27.5F, well);
        }
        try (Paint ringOuter = strokePaint(SRETheme.withAlpha(hiCol, 0.85F), 2.1F);
             Paint ringInner = strokePaint(SRETheme.withAlpha(emblemCol, 0.72F), 1.05F)) {
            c.drawCircle(cx, cy, 27.5F, ringOuter);
            c.drawCircle(cx, cy, 22.8F, ringInner);
        }

        // 中央浮雕八芒铁路星辉纹章
        try (PathBuilder star = new PathBuilder();
             Paint emblem = new Paint().setColor(SRETheme.withAlpha(emblemCol, 0.60F)).setAntiAlias(true)) {
            for (int i = 0; i < 16; i++) {
                float a = (float) (i * Math.PI / 8.0 - Math.PI / 2.0);
                float r = (i % 2 == 0) ? (i % 4 == 0 ? 15.5F : 11.0F) : 4.2F;
                float px = cx + Mth.cos(a) * r;
                float py = cy + Mth.sin(a) * r;
                if (i == 0) star.moveTo(px, py);
                else star.lineTo(px, py);
            }
            star.closePath();
            try (Path starPath = star.detach()) {
                c.drawPath(starPath, emblem);
            }
        }
    }

    private static Path buildWaxBlobPath(float cx, float cy, float baseR) {
        int pts = 48;
        try (PathBuilder pb = new PathBuilder()) {
            for (int i = 0; i < pts; i++) {
                float a = (float) (i * Math.PI * 2.0 / pts);
                float wobble = 1.0F
                        + 0.068F * Mth.sin(a * 5.0F + 0.4F)
                        + 0.044F * Mth.cos(a * 9.0F - 1.1F)
                        + 0.025F * Mth.sin(a * 13.0F + 2.2F);
                float r = baseR * wobble;
                float px = cx + Mth.cos(a) * r;
                float py = cy + Mth.sin(a) * r;
                if (i == 0) pb.moveTo(px, py);
                else pb.lineTo(px, py);
            }
            pb.closePath();
            return pb.detach();
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. Art-Deco 燕尾丝绒黄铜挂旗（为 14×17 角色专属旗帜量身定做的艺术装帧）
    // ══════════════════════════════════════════════════════════════════

    private static void paintVelvetPennant(Canvas c) {
        float w = 96F, h = 144F, cx = w * 0.5F;

        // 吊绳（从顶部居中吊环连到横杆两端）
        try (Paint cord = strokePaint(0xFFC8963E, 1.4F)) {
            c.drawLine(cx, 5F, 18F, 18F, cord);
            c.drawLine(cx, 5F, w - 18F, 18F, cord);
        }
        try (Paint ring = strokePaint(0xFFF3CF83, 1.6F)) {
            c.drawCircle(cx, 5.5F, 3.2F, ring);
        }

        // 燕尾丝绒旗面轮廓
        try (PathBuilder pb = new PathBuilder()) {
            pb.moveTo(15F, 19F)
                    .lineTo(w - 15F, 19F)
                    .lineTo(w - 15F, 108F)
                    .lineTo(cx, 136F)
                    .lineTo(15F, 108F)
                    .closePath();
            try (Path cloth = pb.detach()) {
                // 投影
                try (Paint sh = new Paint().setColor(0x66050408).setAntiAlias(true)) {
                    c.save();
                    c.translate(2F, 3F);
                    c.drawPath(cloth, sh);
                    c.restore();
                }
                // 深曜石丝绒暗色渐变（纯白乘色时自动呈现高级曜石，也可按阵营色微染）
                try (Paint fill = new Paint().setAntiAlias(true)
                        .setShader(Shader.makeLinearGradient(15F, 19F, w - 15F, 136F,
                                new int[]{0xFF28222C, 0xFF15121B, 0xFF1D1722}, null))) {
                    c.drawPath(cloth, fill);
                }
                // 织金内缘边框
                try (Paint trim = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(1.5F)
                        .setShader(Shader.makeLinearGradient(15F, 19F, w - 15F, 136F, METAL_RAMP, null))) {
                    c.drawPath(cloth, trim);
                }
            }
        }

        // 内嵌织金第二层细边与底部 V 形金穗纹
        try (PathBuilder inner = new PathBuilder();
             Paint p = strokePaint(0x99EBC373, 0.9F)) {
            inner.moveTo(20F, 24F).lineTo(w - 20F, 24F)
                    .lineTo(w - 20F, 105F).lineTo(cx, 129F).lineTo(20F, 105F).closePath();
            try (Path innerPath = inner.detach()) {
                c.drawPath(innerPath, p);
            }
        }

        // 顶部雕花黄铜横杆 + 两端圆球饰头
        try (Paint rod = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(8F, 16F, w - 8F, 22F, METAL_RAMP, null))) {
            c.drawRRect(io.github.humbleui.types.RRect.makeLTRB(9F, 16.5F, w - 9F, 21.5F, 2.5F), rod);
            c.drawCircle(8.5F, 19F, 4.0F, rod);
            c.drawCircle(w - 8.5F, 19F, 4.0F, rod);
        }
        // 底部中央菱形流苏金坠
        drawDiamondShape(c, cx, 138F, 3.2F, 4.8F, 0xFFF3CF83);
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 黄铜复古怀表表盘（用于倒计时实时走针）
    // ══════════════════════════════════════════════════════════════════

    private static void paintPocketWatch(Canvas c) {
        float cx = 42F, cy = 46F, r = 34F;

        // 顶部怀表提环与表冠
        try (Paint metal = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.4F)
                .setShader(Shader.makeLinearGradient(30F, 2F, 54F, 16F, METAL_RAMP, null))) {
            c.drawCircle(cx, 8.5F, 5.5F, metal);
        }
        try (Paint crown = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(36F, 10F, 48F, 15F, METAL_RAMP, null))) {
            c.drawRect(Rect.makeLTRB(37.5F, 11F, 46.5F, 15.5F), crown);
        }

        // 深曜石表盘底
        try (Paint face = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx, cy - 4F, r,
                        new int[]{0xFF231E29, 0xFF110E16, 0xFF0A080E}, new float[]{0.0F, 0.72F, 1.0F}))) {
            c.drawCircle(cx, cy, r, face);
        }

        // 多层金属渐变表圈
        try (Paint bezel = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(3.0F)
                .setShader(Shader.makeLinearGradient(cx - r, cy - r, cx + r, cy + r, METAL_RAMP, null))) {
            c.drawCircle(cx, cy, r, bezel);
        }
        try (Paint innerRing = strokePaint(0x88C8963E, 0.9F)) {
            c.drawCircle(cx, cy, r - 4.2F, innerRing);
            c.drawCircle(cx, cy, r - 10.5F, innerRing);
        }

        // 60 格精细秒刻度与 12 枚主刻度
        try (Paint minor = strokePaint(0x66AA9474, 0.75F);
             Paint major = strokePaint(0xFFF3CF83, 1.35F)) {
            for (int i = 0; i < 60; i++) {
                float a = (float) (i * Math.PI * 2.0 / 60.0 - Math.PI / 2.0);
                boolean isMajor = (i % 5 == 0);
                float r0 = isMajor ? r - 9.5F : r - 6.8F;
                float r1 = r - 4.4F;
                c.drawLine(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * r1, cy + Mth.sin(a) * r1, isMajor ? major : minor);
            }
        }
        // 12 / 3 / 6 / 9 四点菱形主星
        for (int i = 0; i < 4; i++) {
            float a = (float) (i * Math.PI / 2.0 - Math.PI / 2.0);
            drawDiamondShape(c, cx + Mth.cos(a) * (r - 8F), cy + Mth.sin(a) * (r - 8F), 1.8F, 2.5F, 0xFFF7DC98);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. MVP Art-Deco 雕花肖像画框
    // ══════════════════════════════════════════════════════════════════

    private static void paintMvpFrame(Canvas c) {
        float s = 132F, cx = s * 0.5F, cut = 18F;
        // 顶部小冠冕三菱饰件
        drawDiamondShape(c, cx, 8F, 4.5F, 6.5F, 0xFFF7DC98);
        drawDiamondShape(c, cx - 12F, 11F, 2.8F, 4.0F, 0xFFD9A441);
        drawDiamondShape(c, cx + 12F, 11F, 2.8F, 4.0F, 0xFFD9A441);

        try (Path outer = octagonPath(10F, 16F, s - 10F, s - 6F, cut);
             Path inner = octagonPath(16F, 22F, s - 16F, s - 12F, cut - 4F);
             Paint metalStroke = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.6F)
                     .setShader(Shader.makeLinearGradient(10F, 16F, s - 10F, s - 6F, METAL_RAMP, null));
             Paint fineStroke = strokePaint(0xCCF3CF83, 1.0F)) {
            c.drawPath(outer, metalStroke);
            c.drawPath(inner, fineStroke);
        }

        // 四角星芒装饰
        drawDiamondShape(c, 18F, 24F, 2.4F, 2.4F, 0xFFF7DC98);
        drawDiamondShape(c, s - 18F, 24F, 2.4F, 2.4F, 0xFFF7DC98);
        drawDiamondShape(c, 18F, s - 14F, 2.4F, 2.4F, 0xFFF7DC98);
        drawDiamondShape(c, s - 18F, s - 14F, 2.4F, 2.4F, 0xFFF7DC98);
    }

    // ══════════════════════════════════════════════════════════════════
    // 6. MidnightUiKit 通用 9-Slice Art-Deco 面板雕花切角（左上基准，镜像复用四角）
    // ══════════════════════════════════════════════════════════════════

    private static void paintPanelCornerDeco(Canvas c) {
        // 48x48 左上角 Art-Deco 金属阶梯角花（不挡内部内容，外沿锐利抗锯齿）
        try (Paint metal = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.0F)
                .setShader(Shader.makeLinearGradient(0, 0, 44, 44, METAL_RAMP, null));
             Paint fine = strokePaint(0xBBF3CF83, 0.95F)) {
            // 外 L 主金属边 + 阶梯斜切
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(2F, 44F).lineTo(2F, 10F).lineTo(10F, 2F).lineTo(44F, 2F);
                try (Path p = pb.detach()) {
                    c.drawPath(p, metal);
                }
            }
            // 内阶梯装饰线
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(6F, 28F).lineTo(6F, 12F).lineTo(12F, 6F).lineTo(28F, 6F);
                try (Path p = pb.detach()) {
                    c.drawPath(p, fine);
                }
            }
        }
        drawDiamondShape(c, 10.5F, 10.5F, 2.6F, 2.6F, 0xFFF7DC98);
    }

    // ══════════════════════════════════════════════════════════════════
    // 7. 7 大零贴图程序化地图专属车站纹章（按 MapDisplayInfo 自动匹配）
    // ══════════════════════════════════════════════════════════════════

    private static void paintMapCrest(Canvas c, int kind) {
        float cx = 55F, cy = 55F;

        // 统一双环复古铜徽底座
        try (Paint disc = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx, cy - 6F, 48F,
                        new int[]{0xDD221D28, 0xEE120F17, 0xFF0A080F}, new float[]{0, 0.7F, 1F}))) {
            c.drawCircle(cx, cy, 46F, disc);
        }
        try (Paint outer = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.2F)
                .setShader(Shader.makeLinearGradient(8, 8, 102, 102, METAL_RAMP, null));
             Paint mid = strokePaint(0x99D9A441, 1.0F)) {
            c.drawCircle(cx, cy, 46F, outer);
            c.drawCircle(cx, cy, 39F, mid);
        }
        // 四个主方位菱形角星
        for (int i = 0; i < 4; i++) {
            float a = (float) (i * Math.PI / 2.0);
            drawDiamondShape(c, cx + Mth.cos(a) * 46F, cy + Mth.sin(a) * 46F, 3.2F, 4.2F, 0xFFF7DC98);
        }

        // 中心专属地貌图标
        try (Paint icon = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.2F)
                .setShader(Shader.makeLinearGradient(25, 25, 85, 85, METAL_RAMP, null));
             Paint soft = strokePaint(0xBBF3CF83, 1.25F)) {
            switch (kind) {
                case 0 -> { // SNOW: 六角冰晶星芒
                    for (int i = 0; i < 6; i++) {
                        float a = (float) (i * Math.PI / 3.0);
                        float ex = cx + Mth.cos(a) * 24F, ey = cy + Mth.sin(a) * 24F;
                        c.drawLine(cx, cy, ex, ey, icon);
                        float bx = cx + Mth.cos(a) * 15F, by = cy + Mth.sin(a) * 15F;
                        c.drawLine(bx, by, bx + Mth.cos(a + 0.7F) * 7F, by + Mth.sin(a + 0.7F) * 7F, soft);
                        c.drawLine(bx, by, bx + Mth.cos(a - 0.7F) * 7F, by + Mth.sin(a - 0.7F) * 7F, soft);
                    }
                    drawDiamondShape(c, cx, cy, 5F, 5F, 0xFFF7DC98);
                }
                case 1 -> { // SAND: 荒漠沙漏 + 太阳弧
                    try (PathBuilder pb = new PathBuilder()) {
                        pb.moveTo(cx - 16F, cy - 20F).lineTo(cx + 16F, cy - 20F)
                                .lineTo(cx - 16F, cy + 20F).lineTo(cx + 16F, cy + 20F).closePath();
                        try (Path p = pb.detach()) {
                            c.drawPath(p, icon);
                        }
                    }
                    c.drawLine(cx - 19F, cy - 20F, cx + 19F, cy - 20F, icon);
                    c.drawLine(cx - 19F, cy + 20F, cx + 19F, cy + 20F, icon);
                    drawDiamondShape(c, cx, cy + 12F, 6F, 4F, 0xFFEBC373);
                }
                case 2 -> { // OCEAN: 复古铁锚 + 波浪
                    c.drawLine(cx, cy - 20F, cx, cy + 19F, icon);
                    c.drawLine(cx - 12F, cy - 11F, cx + 12F, cy - 11F, icon);
                    c.drawCircle(cx, cy - 23F, 4.2F, soft);
                    try (PathBuilder arc = new PathBuilder()) {
                        arc.moveTo(cx - 18F, cy + 5F).quadTo(cx, cy + 28F, cx + 18F, cy + 5F);
                        try (Path p = arc.detach()) {
                            c.drawPath(p, icon);
                        }
                    }
                    drawDiamondShape(c, cx - 18F, cy + 5F, 3.2F, 3.2F, 0xFFF7DC98);
                    drawDiamondShape(c, cx + 18F, cy + 5F, 3.2F, 3.2F, 0xFFF7DC98);
                }
                case 3 -> { // CRASH: 警示雷达 + 断裂翼影
                    c.drawCircle(cx, cy, 24F, soft);
                    c.drawCircle(cx, cy, 13F, soft);
                    c.drawLine(cx - 26F, cy, cx + 26F, cy, soft);
                    c.drawLine(cx, cy - 26F, cx, cy + 26F, soft);
                    try (PathBuilder wing = new PathBuilder()) {
                        wing.moveTo(cx - 18F, cy + 10F).lineTo(cx + 18F, cy - 14F)
                                .lineTo(cx + 6F, cy + 6F).lineTo(cx + 16F, cy + 16F).lineTo(cx - 3F, cy + 7F).closePath();
                        try (Path p = wing.detach(); Paint fill = new Paint().setColor(0xDDDF4B52).setAntiAlias(true)) {
                            c.drawPath(p, fill);
                        }
                    }
                }
                case 4 -> { // GRAVITY: 双斜交星轨环 + 核心星辰
                    c.save();
                    c.translate(cx, cy);
                    c.rotate(-28F);
                    c.drawOval(Rect.makeLTRB(-26F, -10F, 26F, 10F), icon);
                    c.rotate(56F);
                    c.drawOval(Rect.makeLTRB(-26F, -10F, 26F, 10F), soft);
                    c.restore();
                    drawDiamondShape(c, cx, cy, 6.5F, 6.5F, 0xFFF7DC98);
                }
                case 5 -> { // EXPRESS: 经典飞翼铁道轮徽
                    c.drawCircle(cx, cy, 13F, icon);
                    for (int i = 0; i < 6; i++) {
                        float a = (float) (i * Math.PI / 3.0);
                        c.drawLine(cx, cy, cx + Mth.cos(a) * 13F, cy + Mth.sin(a) * 13F, soft);
                    }
                    for (int dir = -1; dir <= 1; dir += 2) {
                        for (int k = 0; k < 3; k++) {
                            float y = cy - 6F + k * 6F;
                            c.drawLine(cx + dir * 15F, y, cx + dir * (31F - k * 3.5F), y - 2F, icon);
                        }
                    }
                    drawDiamondShape(c, cx, cy, 3.5F, 3.5F, 0xFFF7DC98);
                }
                default -> { // RANDOM: 八芒罗盘星
                    for (int i = 0; i < 8; i++) {
                        float a = (float) (i * Math.PI / 4.0);
                        float len = (i % 2 == 0) ? 26F : 16F;
                        c.drawLine(cx, cy, cx + Mth.cos(a) * len, cy + Mth.sin(a) * len, i % 2 == 0 ? icon : soft);
                    }
                    drawDiamondShape(c, cx, cy, 6F, 6F, 0xFFF7DC98);
                }
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 8. 3 枚结算高光铜勋章
    // ══════════════════════════════════════════════════════════════════

    private static void paintMedal(Canvas c, int kind) {
        float cx = 32F, cy = 32F;
        try (Path oct = octagonPath(6F, 6F, 58F, 58F, 12F);
             Paint bg = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeRadialGradient(cx, cy - 4F, 28F,
                             new int[]{0xFF2E2428, 0xFF161119}, null));
             Paint rim = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.0F)
                     .setShader(Shader.makeLinearGradient(6, 6, 58, 58,
                             kind == 2 ? SILVER_RAMP : METAL_RAMP, null))) {
            c.drawPath(oct, bg);
            c.drawPath(oct, rim);
        }
        try (Paint sym = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.0F)
                .setColor(kind == 0 ? 0xFFE85A5F : (kind == 1 ? 0xFFF3CF83 : 0xFF8CD5F0))) {
            switch (kind) {
                case 0 -> { // 交叉利刃
                    c.drawLine(19F, 45F, 45F, 19F, sym);
                    c.drawLine(19F, 19F, 45F, 45F, sym);
                    drawDiamondShape(c, cx, cy, 4F, 4F, 0xFFF7DC98);
                }
                case 1 -> { // 齿轮星盘
                    c.drawCircle(cx, cy, 11F, sym);
                    for (int i = 0; i < 8; i++) {
                        float a = (float) (i * Math.PI / 4.0);
                        c.drawLine(cx + Mth.cos(a) * 11F, cy + Mth.sin(a) * 11F,
                                cx + Mth.cos(a) * 16F, cy + Mth.sin(a) * 16F, sym);
                    }
                    drawDiamondShape(c, cx, cy, 3.5F, 3.5F, 0xFFF7DC98);
                }
                default -> { // 生还者盾徽
                    try (PathBuilder shield = new PathBuilder()) {
                        shield.moveTo(cx, 17F).lineTo(45F, 23F).lineTo(43F, 37F)
                                .quadTo(cx, 48F, 21F, 37F).lineTo(19F, 23F).closePath();
                        try (Path p = shield.detach()) {
                            c.drawPath(p, sym);
                        }
                    }
                    drawDiamondShape(c, cx, 31F, 3.5F, 4.5F, 0xFFF2F6FC);
                }
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 9. V4 实体道具雕塑：黄铜检票钳、冰晶霜花、四大模式机械徽记、回形针与卡槽
    // ══════════════════════════════════════════════════════════════════

    private static void paintTicketPuncher(Canvas c) {
        // 复古双颚黄铜检票钳（钳口朝左，握柄朝右）
        try (Paint body = new Paint().setAntiAlias(true)
                .setShader(Shader.makeLinearGradient(8, 8, 92, 62, METAL_RAMP, null));
             Paint darkMetal = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeLinearGradient(10, 14, 88, 56,
                             new int[]{0xFF3E2A15, 0xFF8C622B, 0xFF4A3219}, null));
             Paint edge = strokePaint(0xFFF7DC98, 1.4F);
             Paint inner = new Paint().setAntiAlias(true).setColor(0xFF141016)) {
            // 下颚与下柄
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(10F, 37F).lineTo(44F, 37F).quadTo(64F, 43F, 90F, 58F)
                        .lineTo(86F, 64F).quadTo(58F, 51F, 38F, 46F).lineTo(10F, 46F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, darkMetal);
                    c.drawPath(p, edge);
                }
            }
            // 上颚与上柄（带月牙咬齿）
            try (PathBuilder pb = new PathBuilder()) {
                pb.moveTo(10F, 22F).lineTo(38F, 22F).quadTo(58F, 17F, 86F, 4F)
                        .lineTo(90F, 10F).quadTo(64F, 25F, 44F, 31F).lineTo(22F, 31F)
                        .quadTo(16F, 36F, 10F, 31F).closePath();
                try (Path p = pb.detach()) {
                    c.drawPath(p, body);
                    c.drawPath(p, edge);
                }
            }
            // 中心黄铜铆钉轴
            c.drawCircle(42F, 34F, 7.5F, body);
            c.drawCircle(42F, 34F, 7.5F, edge);
            c.drawCircle(42F, 34F, 3.0F, inner);
            // 月牙冲针高亮刃
            c.drawRect(Rect.makeLTRB(13F, 31F, 18F, 37F), edge);
        }
    }

    private static void paintFrostCorner(Canvas c) {
        // 暴风雪观星窗角半透明冰晶霜花（锚定左上角，绘制时可通过镜像复用四角）
        try (Paint veil = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(0F, 0F, 118F,
                        new int[]{0x88D8F3FF, 0x389AD9FF, 0x009AD9FF}, new float[]{0.0F, 0.48F, 1.0F}));
             Paint mainCrystal = strokePaint(0xCCDFF6FF, 1.6F);
             Paint branch = strokePaint(0x99A8E3FF, 1.0F);
             Paint fine = strokePaint(0x66FFFFFF, 0.7F)) {
            c.drawCircle(0F, 0F, 118F, veil);
            float[] angles = {0.14F, 0.42F, 0.76F, 1.12F, 1.42F};
            float[] lengths = {104F, 86F, 98F, 82F, 102F};
            for (int i = 0; i < angles.length; i++) {
                float a = angles[i];
                float len = lengths[i];
                float ex = Mth.cos(a) * len;
                float ey = Mth.sin(a) * len;
                c.drawLine(2F, 2F, ex, ey, mainCrystal);
                for (int s = 1; s <= 4; s++) {
                    float f = s * 0.21F;
                    float bx = Mth.cos(a) * len * f;
                    float by = Mth.sin(a) * len * f;
                    float bl = (1.0F - f * 0.55F) * 20F;
                    c.drawLine(bx, by, bx + Mth.cos(a + 0.62F) * bl, by + Mth.sin(a + 0.62F) * bl, branch);
                    c.drawLine(bx, by, bx + Mth.cos(a - 0.62F) * bl, by + Mth.sin(a - 0.62F) * bl, branch);
                    if (s == 2 || s == 3) {
                        float mx = bx + Mth.cos(a + 0.62F) * bl * 0.55F;
                        float my = by + Mth.sin(a + 0.62F) * bl * 0.55F;
                        c.drawLine(mx, my, mx + Mth.cos(a + 0.12F) * 8F, my + Mth.sin(a + 0.12F) * 8F, fine);
                    }
                }
                drawDiamondShape(c, ex * 0.82F, ey * 0.82F, 2.5F, 2.5F, 0xCCFFFFFF);
            }
        }
    }

    private static void paintModeEmblemMurder(Canvas c) {
        float cx = 72F, cy = 72F;
        try (Paint metal = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.4F)
                .setShader(Shader.makeLinearGradient(14, 14, 130, 130, METAL_RAMP, null));
             Paint soft = strokePaint(0x77D9A441, 1.1F);
             Paint crimson = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeLinearGradient(44, 24, 96, 118,
                             new int[]{0xFFE86167, 0xFF9C1D28, 0xFFF3CF83}, null))) {
            // 外圈精密侦探瞄准刻度环
            c.drawCircle(cx, cy, 58F, metal);
            c.drawCircle(cx, cy, 48F, soft);
            for (int i = 0; i < 24; i++) {
                float a = i * (Mth.TWO_PI / 24.0F);
                float r0 = (i % 6 == 0) ? 43F : 52F;
                c.drawLine(cx + Mth.cos(a) * r0, cy + Mth.sin(a) * r0,
                        cx + Mth.cos(a) * 58F, cy + Mth.sin(a) * 58F, i % 6 == 0 ? metal : soft);
            }
            // 同心指纹螺旋弧
            for (int r = 14; r <= 34; r += 6) {
                c.drawArc(cx - r, cy - r, cx + r, cy + r, -40F + r * 3F, 130F, false, soft);
                c.drawArc(cx - r, cy - r, cx + r, cy + r, 140F + r * 2F, 120F, false, soft);
            }
            // 居中暗红鎏金双刃细匕首
            try (PathBuilder dagger = new PathBuilder()) {
                dagger.moveTo(cx, 24F).lineTo(cx + 8F, 82F).lineTo(cx, 90F).lineTo(cx - 8F, 82F).closePath();
                try (Path p = dagger.detach()) {
                    c.drawPath(p, crimson);
                    c.drawPath(p, strokePaint(0xFFF7DC98, 1.0F));
                }
            }
            c.drawLine(cx - 18F, 88F, cx + 18F, 88F, metal);
            c.drawLine(cx, 88F, cx, 116F, metal);
            drawDiamondShape(c, cx, 118F, 5F, 5F, 0xFFF7DC98);
        }
    }

    private static void paintModeEmblemRotation(Canvas c) {
        float cx = 72F, cy = 72F;
        try (Paint rim = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.6F)
                .setShader(Shader.makeLinearGradient(12, 12, 132, 132, METAL_RAMP, null));
             Paint fill = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeLinearGradient(20, 20, 124, 124, METAL_RAMP, null));
             Paint soft = strokePaint(0x88EBC373, 1.2F)) {
            // 外层 16 齿黄铜机芯大齿轮
            c.drawCircle(cx, cy, 52F, rim);
            c.drawCircle(cx, cy, 38F, soft);
            c.drawCircle(cx, cy, 20F, rim);
            for (int i = 0; i < 16; i++) {
                float a = i * (Mth.TWO_PI / 16.0F);
                c.save();
                c.translate(cx + Mth.cos(a) * 57F, cy + Mth.sin(a) * 57F);
                c.rotate(a * Mth.RAD_TO_DEG);
                c.drawRect(Rect.makeLTRB(-5F, -4.5F, 5F, 4.5F), fill);
                c.restore();
            }
            for (int i = 0; i < 6; i++) {
                float a = i * (Mth.TWO_PI / 6.0F);
                c.drawLine(cx + Mth.cos(a) * 20F, cy + Mth.sin(a) * 20F,
                        cx + Mth.cos(a) * 50F, cy + Mth.sin(a) * 50F, rim);
                drawDiamondShape(c, cx + Mth.cos(a) * 38F, cy + Mth.sin(a) * 38F, 4.0F, 4.0F, 0xFFF7DC98);
            }
            drawDiamondShape(c, cx, cy, 7.5F, 7.5F, 0xFFF7DC98);
        }
    }

    private static void paintModeEmblemRevolver(Canvas c) {
        float cx = 72F, cy = 72F;
        try (Paint disk = new Paint().setAntiAlias(true)
                .setShader(Shader.makeRadialGradient(cx - 10F, cy - 12F, 64F,
                        new int[]{0xFF3A2C22, 0xFF1D161A, 0xFF0E0B10}, null));
             Paint metal = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.6F)
                     .setShader(Shader.makeLinearGradient(14, 14, 130, 130, METAL_RAMP, null));
             Paint hole = new Paint().setAntiAlias(true).setColor(0xFF07060A);
             Paint brassCore = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeRadialGradient(cx, cy, 12F,
                             new int[]{0xFFFCE2A6, 0xFF9E6E2B}, null))) {
            c.drawCircle(cx, cy, 56F, disk);
            c.drawCircle(cx, cy, 56F, metal);
            c.drawCircle(cx, cy, 48F, strokePaint(0x66D9A441, 1.0F));
            // 6 孔精密左轮弹巢（其中 1 孔装填绯红黄铜底火）
            for (int i = 0; i < 6; i++) {
                float a = i * (Mth.TWO_PI / 6.0F) - Mth.HALF_PI;
                float hx = cx + Mth.cos(a) * 31F;
                float hy = cy + Mth.sin(a) * 31F;
                c.drawCircle(hx, hy, 12.5F, hole);
                c.drawCircle(hx, hy, 12.5F, metal);
                if (i == 0 || i == 3) {
                    c.drawCircle(hx, hy, 6.2F, strokePaint(0xFFE5555B, 1.8F));
                    drawDiamondShape(c, hx, hy, 3.0F, 3.0F, 0xFFF7DC98);
                }
            }
            // 6 个外缘凹槽装饰
            for (int i = 0; i < 6; i++) {
                float a = (i + 0.5F) * (Mth.TWO_PI / 6.0F) - Mth.HALF_PI;
                drawDiamondShape(c, cx + Mth.cos(a) * 53F, cy + Mth.sin(a) * 53F, 3.5F, 3.5F, 0xFF6B4823);
            }
            c.drawCircle(cx, cy, 9.5F, brassCore);
            c.drawCircle(cx, cy, 9.5F, strokePaint(0xFFF7DC98, 1.2F));
        }
    }

    private static void paintModeEmblemWheel(Canvas c) {
        float cx = 72F, cy = 72F;
        try (Paint metal = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.6F)
                .setShader(Shader.makeLinearGradient(10, 14, 134, 130, METAL_RAMP, null));
             Paint soft = strokePaint(0x88F3CF83, 1.2F);
             Paint weight = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeLinearGradient(44, 86, 100, 124, METAL_RAMP, null))) {
            // 机车动轮配重块与双圈轮毂
            c.drawArc(cx - 42F, cy - 42F, cx + 42F, cy + 42F, 45F, 90F, true, weight);
            c.drawCircle(cx, cy, 46F, metal);
            c.drawCircle(cx, cy, 39F, soft);
            c.drawCircle(cx, cy, 13F, metal);
            for (int i = 0; i < 12; i++) {
                float a = i * (Mth.TWO_PI / 12.0F);
                c.drawLine(cx + Mth.cos(a) * 13F, cy + Mth.sin(a) * 13F,
                        cx + Mth.cos(a) * 44F, cy + Mth.sin(a) * 44F, i % 2 == 0 ? metal : soft);
            }
            // 左右飞翼速度饰羽
            for (int dir = -1; dir <= 1; dir += 2) {
                for (int k = 0; k < 3; k++) {
                    float y = cy - 12F + k * 10F;
                    c.drawLine(cx + dir * 48F, y, cx + dir * (69F - k * 5.5F), y - 5F, metal);
                }
            }
            drawDiamondShape(c, cx, cy, 5.5F, 5.5F, 0xFFF7DC98);
        }
    }

    private static void paintBrassPaperclip(Canvas c) {
        // 复古黄铜线弯折回形针（别住斜置号外剪报与职业旗）
        try (Paint wire = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(3.2F)
                .setShader(Shader.makeLinearGradient(6, 4, 30, 60, METAL_RAMP, null));
             Paint hi = strokePaint(0xBBFFF4D4, 1.0F);
             PathBuilder pb = new PathBuilder()) {
            pb.moveTo(14F, 50F).lineTo(14F, 14F)
                    .quadTo(14F, 5F, 22F, 5F).quadTo(30F, 5F, 30F, 14F)
                    .lineTo(30F, 48F)
                    .quadTo(30F, 59F, 19F, 59F).quadTo(8F, 59F, 8F, 48F)
                    .lineTo(8F, 20F)
                    .quadTo(8F, 12F, 16F, 12F).quadTo(23F, 12F, 23F, 20F)
                    .lineTo(23F, 44F);
            try (Path p = pb.detach()) {
                c.drawPath(p, wire);
                c.drawPath(p, hi);
            }
        }
    }

    private static void paintPassSlotBezel(Canvas c) {
        // 列车长控制台黄铜检票插槽外壳（含铆钉与凹陷插卡黑绒口）
        float w = 156F, h = 46F;
        try (Path outer = octagonPath(2F, 2F, w - 2F, h - 2F, 7F);
             Paint body = new Paint().setAntiAlias(true)
                     .setShader(Shader.makeLinearGradient(0, 2, 0, h - 2,
                             new int[]{0xFF2B211B, 0xFF161115, 0xFF231A15}, null));
             Paint rim = new Paint().setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(2.0F)
                     .setShader(Shader.makeLinearGradient(2, 2, w - 2, h - 2, METAL_RAMP, null));
             Paint mouth = new Paint().setAntiAlias(true).setColor(0xFF060508);
             Paint innerLine = strokePaint(0xAA8C6B37, 1.0F)) {
            c.drawPath(outer, body);
            c.drawPath(outer, rim);
            // 中央细长凹陷检票插口
            c.drawRRect(io.github.humbleui.types.RRect.makeLTRB(16F, 8F, w - 16F, 15F, 3.0F), mouth);
            c.drawRRect(io.github.humbleui.types.RRect.makeLTRB(16F, 8F, w - 16F, 15F, 3.0F), innerLine);
            // 四角实感黄铜铆钉
            float[][] rivets = {{10F, 10F}, {w - 10F, 10F}, {10F, h - 10F}, {w - 10F, h - 10F}};
            for (float[] rv : rivets) {
                drawDiamondShape(c, rv[0], rv[1], 2.6F, 2.6F, 0xFFF3CF83);
            }
        }
    }

    // ==================== Skija 几何辅助 ====================

    private static Paint strokePaint(int color, float width) {
        return new Paint().setColor(color).setAntiAlias(true).setMode(PaintMode.STROKE).setStrokeWidth(width);
    }

    private static void drawDiamondShape(Canvas c, float cx, float cy, float rx, float ry, int color) {
        try (PathBuilder pb = new PathBuilder();
             Paint p = new Paint().setColor(color).setAntiAlias(true)) {
            pb.moveTo(cx, cy - ry).lineTo(cx + rx, cy).lineTo(cx, cy + ry).lineTo(cx - rx, cy).closePath();
            try (Path path = pb.detach()) {
                c.drawPath(path, p);
            }
        }
    }

    private static Path octagonPath(float l, float t, float r, float b, float cut) {
        try (PathBuilder pb = new PathBuilder()) {
            pb.moveTo(l + cut, t).lineTo(r - cut, t).lineTo(r, t + cut).lineTo(r, b - cut)
                    .lineTo(r - cut, b).lineTo(l + cut, b).lineTo(l, b - cut).lineTo(l, t + cut).closePath();
            return pb.detach();
        }
    }
}
