package org.agmas.noellesroles.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.render.entity.BackFeatureRenderer;
import io.wifi.starrailexpress.client.render.entity.HatFeatureRenderer;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 复古列车 · 老式火车票质感 UI 主题与组件库。
 * <p>
 * 提供低饱和暖色陈旧纸面、黄铜轨道、呼吸菱形灯、车票齿孔、圆形邮戳纹样以及自定义复古按钮，
 * 供仓库界面、CSGO 风格开箱界面、连抽弹窗与自选职业卡界面统一复用。
 * </p>
 */
public final class VintageTrainTicketTheme {

    private VintageTrainTicketTheme() {
    }

    // ==================== 低饱和暖色陈旧纸 & 黄铜调色板 ====================

    /** 轻薄半透明暖色遮罩（后方世界清晰可见，仅微弱烘托居中的复古车票主体） */
    public static final int BACKDROP_TOP = 0x261B140E;
    public static final int BACKDROP_BOTTOM = 0x3C120D09;
    /** 车票撕口/齿孔凹槽色（适配透明背景，不出现生硬黑块） */
    public static final int NOTCH_FILL = 0xAA4A3520;

    /** 车票陈旧纸面色阶 */
    public static final int PAPER_BASE = 0xF7EFE3CA;
    public static final int PAPER_INNER = 0xFFE5D6B8;
    public static final int PAPER_WELL = 0xFFD9C7A5;
    public static final int PAPER_CARD = 0xFFF5EBD5;
    public static final int PAPER_CARD_HOVER = 0xFFFCF4E3;
    public static final int PAPER_CARD_SELECTED = 0xFFFFF8E6;
    public static final int PAPER_CARD_DISABLED = 0xFFCBBCA0;
    public static final int PAPER_SHADOW = 0x5522160D;
    public static final int PAPER_GRAIN = 0x128C6E44;
    public static final int PAPER_EDGE_STAIN = 0x2675542B;

    /** 墨水字色 */
    public static final int INK_DARK = 0xFF2B2016;
    public static final int INK_BODY = 0xFF4A3828;
    public static final int INK_MUTED = 0xFF7B6750;
    public static final int INK_FAINT = 0xFFA28E74;
    public static final int INK_CREAM = 0xFFF7ECD6;

    /** 黄铜与铁轨金属色 */
    public static final int BRASS_DARK = 0xFF5D4221;
    public static final int BRASS_MAIN = 0xFF9E7539;
    public static final int BRASS_LIGHT = 0xFFCFA75E;
    public static final int BRASS_BRIGHT = 0xFFE8CA89;
    public static final int RAIL_IRON = 0xFF3E2D1B;
    public static final int RAIL_SLEEPER = 0xFF6B5031;

    /** 菱形信号灯与印泥色 */
    public static final int LAMP_AMBER = 0xFFE7B34B;
    public static final int LAMP_AMBER_GLOW = 0x55E7B34B;
    public static final int LAMP_GREEN = 0xFF6FA87A;
    public static final int LAMP_RED = 0xFFC65A4B;
    public static final int STAMP_CRIMSON = 0xFF9C3E32;
    public static final int STAMP_CRIMSON_FAINT = 0x389C3E32;
    public static final int STAMP_GREEN = 0xFF3F6B4E;
    public static final int STAMP_BROWN = 0x456E5030;

    /** 低饱和复古品质色（0普通 ~ 6传承） */
    public static final int[] QUALITY_COLORS = {
            0xFF8C8274, // 0 普通 - 砾灰
            0xFF4F895B, // 1 罕见 - 列车松绿
            0xFF4C6F9E, // 2 稀有 - 钢青蓝
            0xFF825396, // 3 史诗 - 暮光紫
            0xFFC6862C, // 4 传说 - 琥珀金
            0xFFB83E35, // 5 神话 - 朱砂红
            0xFF9A7A2E, // 6 传承 - 古鎏金
    };

    public static final int[] QUALITY_GLOW = {
            0x288C8274,
            0x364F895B,
            0x404C6F9E,
            0x4A825396,
            0x58C6862C,
            0x66B83E35,
            0x5C9A7A2E,
    };

    public static final String[] QUALITY_NAMES = {
            "普通", "罕见", "稀有", "史诗", "传说", "神话", "传承"
    };

    public static int qualityColor(int q) {
        return QUALITY_COLORS[Mth.clamp(q, 0, QUALITY_COLORS.length - 1)];
    }

    public static int qualityGlow(int q) {
        return QUALITY_GLOW[Mth.clamp(q, 0, QUALITY_GLOW.length - 1)];
    }

    public static String qualityName(int q) {
        return QUALITY_NAMES[Mth.clamp(q, 0, QUALITY_NAMES.length - 1)];
    }

    public static int withAlpha(int rgbOrArgb, int alpha) {
        return ((Mth.clamp(alpha, 0, 255)) << 24) | (rgbOrArgb & 0x00FFFFFF);
    }

    public static float easeOutCubic(float t) {
        float inv = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - inv * inv * inv;
    }

    public static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1.0f;
        float x = Mth.clamp(t, 0.0f, 1.0f) - 1.0f;
        return 1.0f + c3 * x * x * x + c1 * x * x;
    }

    public static float timeSeconds() {
        return (System.currentTimeMillis() % 1000000L) / 1000.0f;
    }

    // ==================== 背景与飘浮微尘 ====================

    /** 绘制轻透暖色遮罩 + 柔和飘浮暖金微尘（保持后方游戏世界清晰可见） */
    public static void drawBackdrop(GuiGraphics g, int width, int height, float timeSec) {
        g.fillGradient(0, 0, width, height, BACKDROP_TOP, BACKDROP_BOTTOM);
        // 顶部与底部极淡的暖灯氛围晕染
        g.fillGradient(0, 0, width, Math.min(54, height / 4), 0x18C9964B, 0x00C9964B);
        g.fillGradient(0, Math.max(0, height - 48), width, height, 0x00000000, 0x24090604);

        // 柔和飘浮的暖色纸尘/车厢光点
        for (int i = 0; i < 14; i++) {
            float seed = i * 37.13f;
            float px = ((seed * 19.7f + timeSec * (6.0f + (i % 4) * 2.5f)) % (width + 20)) - 10;
            float py = ((seed * 11.3f + Mth.sin(timeSec * 0.7f + i) * 14.0f) % Math.max(1, height));
            if (py < 0) py += height;
            float pulse = 0.45f + 0.55f * Mth.sin(timeSec * 1.4f + i * 1.7f);
            int a = (int) (20 + pulse * 36);
            int sz = (i % 5 == 0) ? 2 : 1;
            g.fill((int) px, (int) py, (int) px + sz, (int) py + sz, withAlpha(BRASS_BRIGHT, a));
        }
    }

    // ==================== 车票主体外壳（陈旧纸 + 齿孔 + 黄铜轨道 + 菱形灯） ====================

    /**
     * 绘制居中老式火车票主面板。
     * 包含外阴影、陈旧纸纹、泛黄暗角、左右车票齿孔、上下双黄铜轨道、四角呼吸菱形灯与暗纹邮戳。
     */
    public static void drawTicketPanel(GuiGraphics g, Font font, int x, int y, int w, int h,
                                       float timeSec, boolean drawCornerPostmark) {
        // 1. 柔和投影
        g.fill(x + 4, y + 5, x + w + 5, y + h + 6, 0x600D0906);
        g.fill(x + 2, y + 3, x + w + 3, y + h + 4, 0x441A120B);

        // 2. 纸面主体
        g.fill(x, y, x + w, y + h, PAPER_BASE);
        // 顶部与底部陈旧泛黄渐变
        g.fillGradient(x, y, x + w, y + Math.min(28, h / 4), PAPER_EDGE_STAIN, 0x0075542B);
        g.fillGradient(x, y + h - Math.min(28, h / 4), x + w, y + h, 0x0075542B, PAPER_EDGE_STAIN);

        // 3. 细密横纹纸肌理
        for (int gy = y + 8; gy < y + h - 8; gy += 6) {
            g.fill(x + 6, gy, x + w - 6, gy + 1, PAPER_GRAIN);
        }

        // 4. 外围细暗铜框 & 内框线
        drawOutline(g, x, y, w, h, BRASS_DARK);
        drawOutline(g, x + 3, y + 3, w - 6, h - 6, BRASS_MAIN);

        // 5. 上下黄铜轨道装饰
        drawBrassRailHorizontal(g, x + 12, y + 6, w - 24, timeSec, false);
        drawBrassRailHorizontal(g, x + 12, y + h - 10, w - 24, timeSec, true);

        // 6. 左右边缘老式车票齿孔缺口
        drawEdgePerforationsVertical(g, x, y + 18, h - 36, true);
        drawEdgePerforationsVertical(g, x + w, y + 18, h - 36, false);

        // 7. 四角雕花黄铜护角 + 呼吸菱形灯
        drawBrassCornerFlourishes(g, x, y, w, h);
        float lampPulse = 0.65f + 0.35f * Mth.sin(timeSec * 2.2f);
        drawDiamondLamp(g, x + 9, y + 8, 4, LAMP_AMBER, lampPulse);
        drawDiamondLamp(g, x + w - 10, y + 8, 4, LAMP_AMBER, lampPulse);
        drawDiamondLamp(g, x + 9, y + h - 9, 3, LAMP_AMBER, lampPulse * 0.85f);
        drawDiamondLamp(g, x + w - 10, y + h - 9, 3, LAMP_AMBER, lampPulse * 0.85f);

        // 7.5 顶部与底部中央黄铜车厢铭钉装饰
        if (w >= 200) {
            int midX = x + w / 2;
            g.fill(midX - 24, y + 2, midX + 24, y + 3, BRASS_BRIGHT);
            g.fill(midX - 16, y + h - 3, midX + 16, y + h - 2, BRASS_LIGHT);
            drawDiamondLamp(g, midX, y + 7, 2, LAMP_AMBER, lampPulse * 0.9f);
        }

        // 8. 背景水印邮戳（低饱和不抢前景）
        if (drawCornerPostmark && w >= 260 && h >= 150) {
            drawPostmark(g, font, x + w - 52, y + h - 48, 25,
                    "RICORD", "NO.042", STAMP_BROWN, 1.0f);
        }
    }

    /** 四角雕花黄铜护角（老式车票与列车铜牌装饰） */
    public static void drawBrassCornerFlourishes(GuiGraphics g, int x, int y, int w, int h) {
        int len = Math.min(18, Math.min(w, h) / 6);
        if (len < 6) return;
        // 左上
        g.fill(x + 1, y + 1, x + 1 + len, y + 3, BRASS_LIGHT);
        g.fill(x + 1, y + 1, x + 3, y + 1 + len, BRASS_LIGHT);
        g.fill(x + 5, y + 5, x + 7, y + 7, BRASS_DARK);
        // 右上
        g.fill(x + w - 1 - len, y + 1, x + w - 1, y + 3, BRASS_LIGHT);
        g.fill(x + w - 3, y + 1, x + w - 1, y + 1 + len, BRASS_LIGHT);
        g.fill(x + w - 7, y + 5, x + w - 5, y + 7, BRASS_DARK);
        // 左下
        g.fill(x + 1, y + h - 3, x + 1 + len, y + h - 1, BRASS_MAIN);
        g.fill(x + 1, y + h - 1 - len, x + 3, y + h - 1, BRASS_MAIN);
        g.fill(x + 5, y + h - 7, x + 7, y + h - 5, BRASS_DARK);
        // 右下
        g.fill(x + w - 1 - len, y + h - 3, x + w - 1, y + h - 1, BRASS_MAIN);
        g.fill(x + w - 3, y + h - 1 - len, x + w - 1, y + h - 1, BRASS_MAIN);
        g.fill(x + w - 7, y + h - 7, x + w - 5, y + h - 5, BRASS_DARK);
    }

    /** 绘制复古车票分栏标签（带黄铜底座与激活呼吸菱形灯） */
    public static void drawBrassTab(GuiGraphics g, Font font, int x, int y, int w, int h,
                                    String label, boolean selected, boolean hovered, float timeSec) {
        int bg = selected ? PAPER_CARD_SELECTED : (hovered ? PAPER_CARD_HOVER : PAPER_INNER);
        g.fill(x, y, x + w, y + h, bg);
        int border = selected ? BRASS_MAIN : (hovered ? BRASS_LIGHT : 0x888C6E44);
        drawOutline(g, x, y, w, h, border);
        if (selected) {
            g.fill(x + 1, y, x + w - 1, y + 2, BRASS_BRIGHT);
            g.fill(x + 1, y + h - 2, x + w - 1, y + h, PAPER_CARD_SELECTED);
            float pulse = 0.75f + 0.25f * Mth.sin(timeSec * 3.8f);
            drawDiamondLamp(g, x + 7, y + h / 2, 2, LAMP_AMBER, pulse);
        }
        String text = clampText(font, label, w - (selected ? 16 : 8));
        int tx = x + (w - font.width(text)) / 2 + (selected ? 3 : 0);
        int ty = y + (h - font.lineHeight) / 2 + 1;
        g.drawString(font, text, tx, ty, selected ? INK_DARK : INK_BODY, false);
    }

    /** 绘制暖光展台框（用于右侧 3D 人物、职业卡大图、箱子、音乐盒与称号预览） */
    public static void drawStageFrame(GuiGraphics g, int x, int y, int w, int h, float timeSec) {
        // 暖色暗调展示舱
        g.fillGradient(x, y, x + w, y + h, 0xFF34271D, 0xFF1D1510);
        // 顶部柔和暖灯锥形光晕
        g.fillGradient(x + w / 5, y + 1, x + w - w / 5, y + Math.min(28, h / 3), 0x2AE8CA89, 0x00E8CA89);
        // 底部椭圆黄铜底座光晕
        int footY = y + h - 13;
        if (w > 34) {
            g.fill(x + 14, footY, x + w - 14, footY + 6, 0x3ECFA75E);
            g.fill(x + 22, footY + 1, x + w - 22, footY + 5, 0x55E8CA89);
        }
        drawOutline(g, x, y, w, h, BRASS_DARK);
        // 四角黄铜支架
        g.fill(x + 1, y + 1, x + 8, y + 2, BRASS_BRIGHT);
        g.fill(x + 1, y + 1, x + 2, y + 8, BRASS_BRIGHT);
        g.fill(x + w - 8, y + 1, x + w - 1, y + 2, BRASS_BRIGHT);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 8, BRASS_BRIGHT);
        g.fill(x + 1, y + h - 2, x + 8, y + h - 1, BRASS_MAIN);
        g.fill(x + 1, y + h - 8, x + 2, y + h - 1, BRASS_MAIN);
        g.fill(x + w - 8, y + h - 2, x + w - 1, y + h - 1, BRASS_MAIN);
        g.fill(x + w - 2, y + h - 8, x + w - 1, y + h - 1, BRASS_MAIN);

        // 极淡飘浮微光粒子
        int dotX = x + 10 + (int) (((timeSec * 14f) % Math.max(1, w - 20)));
        int dotY = y + 10 + (int) ((Mth.sin(timeSec * 1.9f) * 0.5f + 0.5f) * Math.max(1, h - 24));
        g.fill(dotX, dotY, dotX + 1, dotY + 1, 0x88FFF2C4);
    }

    /** 绘制复古黑胶唱片 + 试听动效声波（音乐盒预览大图） */
    public static void drawVintageMusicDisc(GuiGraphics g, int cx, int cy, int radius, float timeSec, boolean playing) {
        int r = Math.max(14, radius);
        // 外圈黑胶盘体
        for (int dy = -r; dy <= r; dy++) {
            int span = (int) Math.sqrt(r * r - dy * dy);
            int shade = ((Math.abs(dy) % 3 == 0) ? 0xFF231D19 : 0xFF171310);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, shade);
        }
        // 黄铜纹路环
        int rMid = Math.max(6, r * 2 / 3);
        for (int deg = 0; deg < 360; deg += 12) {
            double rad = Math.toRadians(deg + (playing ? timeSec * 110f : 0f));
            int gx = cx + (int) Math.round(Math.cos(rad) * rMid);
            int gy = cy + (int) Math.round(Math.sin(rad) * rMid);
            g.fill(gx, gy, gx + 1, gy + 1, 0x66CFA75E);
        }
        // 旋转高光反光扇区
        float angle = playing ? timeSec * 2.8f : 0.65f;
        for (int step = r / 2; step < r - 2; step += 2) {
            int hx = cx + (int) Math.round(Math.cos(angle) * step);
            int hy = cy + (int) Math.round(Math.sin(angle) * step);
            g.fill(hx, hy, hx + 2, hy + 2, 0x55FFF5D6);
        }
        // 中央复古红金标签
        int rCore = Math.max(5, r / 3);
        for (int dy = -rCore; dy <= rCore; dy++) {
            int span = (int) Math.sqrt(rCore * rCore - dy * dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1,
                    playing ? STAMP_GREEN : STAMP_CRIMSON);
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, BRASS_BRIGHT);
        g.fill(cx, cy, cx + 1, cy + 1, 0xFF1A130E);

        // 正在试听时底部跳动声波柱
        if (playing) {
            int barBaseY = cy + r + 8;
            for (int i = -3; i <= 3; i++) {
                float wave = 0.35f + 0.65f * Math.abs(Mth.sin(timeSec * 6.5f + i * 0.9f));
                int bh = Math.max(2, Math.round(wave * 8));
                int bx = cx + i * 4 - 1;
                g.fill(bx, barBaseY - bh, bx + 2, barBaseY, LAMP_AMBER);
            }
        }
    }

    /** 绘制复古铁路黄铜称号铭牌展示 */
    public static void drawVintageTitlePlaque(GuiGraphics g, Font font, int x, int y, int w, int h,
                                              String titleText, int titleRgb, float timeSec) {
        g.fillGradient(x, y, x + w, y + h, 0xFF3E2D1D, 0xFF281C12);
        drawOutline(g, x, y, w, h, BRASS_LIGHT);
        drawOutline(g, x + 2, y + 2, w - 4, h - 4, BRASS_DARK);
        // 左右菱形灯
        float pulse = 0.7f + 0.3f * Mth.sin(timeSec * 3.0f);
        drawDiamondLamp(g, x + 8, y + h / 2, 2, LAMP_AMBER, pulse);
        drawDiamondLamp(g, x + w - 9, y + h / 2, 2, LAMP_AMBER, pulse);

        String shown = clampText(font, titleText, w - 26);
        int col = (titleRgb & 0x00FFFFFF) | 0xFF000000;
        g.drawCenteredString(font, shown, x + w / 2, y + (h - font.lineHeight) / 2 + 1, col);
    }

    /**
     * 绘制特殊徽章称号大图展示框 + 下方「局内名牌」真实佩戴效果预览。
     * <p>
     * 复用 {@link io.wifi.starrailexpress.content.title.SpecialTitle#badge()} 位图字体字形，
     * 自动保持每枚特殊称号 PNG 的原始纵横比，后续新增特殊称号无需改任何 UI 代码。
     * </p>
     */
    public static void drawSpecialTitleShowcase(
            GuiGraphics g, Font font, int stageX, int stageY, int stageW, int stageH,
            io.wifi.starrailexpress.content.title.SpecialTitle special,
            String playerName, int floatY, float timeSec) {
        int cx = stageX + stageW / 2;
        int cy = stageY + stageH / 2;
        int pw = Math.max(54, stageW - 12);
        int ph = 32;
        int px = cx - pw / 2;
        int py = cy - ph / 2 - 12 + floatY / 2;

        int accent = (special.asTitle().rgb() & 0x00FFFFFF) | 0xFF000000;
        float pulse = 0.65f + 0.35f * Mth.sin(timeSec * 3.2f);

        // 1. 徽章大图复古展台框
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, withAlpha(accent, (int) (55 + pulse * 40)));
        g.fillGradient(px, py, px + pw, py + ph, 0xFF35261A, 0xFF1F160F);
        drawOutline(g, px, py, pw, ph, BRASS_BRIGHT);
        drawOutline(g, px + 2, py + 2, pw - 4, ph - 4, withAlpha(accent, 180));
        drawDiamondLamp(g, px + 7, py + ph / 2, 2, LAMP_AMBER, pulse);
        drawDiamondLamp(g, px + pw - 8, py + ph / 2, 2, LAMP_AMBER, pulse);

        Component badge = special.badge();
        int rawW = Math.max(1, font.width(badge));
        float maxScaleW = (pw - 22.0f) / rawW;
        float badgeScale = Mth.clamp(Math.min(2.0f, maxScaleW), 0.75f, 2.0f);
        float drawW = rawW * badgeScale;
        float drawH = font.lineHeight * badgeScale;

        g.pose().pushPose();
        g.pose().translate(cx - drawW / 2.0f, py + (ph - drawH) / 2.0f + 1.0f, 0.0f);
        g.pose().scale(badgeScale, badgeScale, 1.0f);
        g.drawString(font, badge, 0, 0, 0xFFFFFFFF, false);
        g.pose().popPose();

        // 2. 下方「局内头顶/聊天名牌」实装佩戴效果预览
        String safeName = (playerName != null && !playerName.isEmpty()) ? playerName : "乘客";
        Component namePreview = special.suffix()
                ? Component.literal(safeName).append(special.spacedBadge())
                : special.spacedBadge().append(Component.literal(safeName));

        int pillY = py + ph + 10;
        if (pillY + 18 <= stageY + stageH - 2) {
            int rawPreviewW = Math.max(1, font.width(namePreview));
            float pScale = Math.min(1.0f, (stageW - 18.0f) / rawPreviewW);
            int pillW = Math.min(stageW - 10, Math.round(rawPreviewW * pScale) + 12);
            int pillH = 16;
            int pillX = cx - pillW / 2;

            g.fill(pillX, pillY, pillX + pillW, pillY + pillH, 0xB8111116);
            drawOutline(g, pillX, pillY, pillW, pillH, 0x66CFA75E);

            g.pose().pushPose();
            g.pose().translate(cx - (rawPreviewW * pScale) / 2.0f,
                    pillY + (pillH - font.lineHeight * pScale) / 2.0f + 0.5f, 0.0f);
            g.pose().scale(pScale, pScale, 1.0f);
            g.drawString(font, namePreview, 0, 0, 0xFFFFFFFF, true);
            g.pose().popPose();

            if (pillY + pillH + 10 <= stageY + stageH) {
                g.pose().pushPose();
                g.pose().scale(0.75f, 0.75f, 1.0f);
                String hint = "✦ 局内名牌预览 · 特殊徽章";
                g.drawString(font, hint,
                        (int) ((cx - font.width(hint) * 0.375f) / 0.75f),
                        (int) ((pillY + pillH + 3) / 0.75f),
                        0xCCDFC89D, false);
                g.pose().popPose();
            }
        }
    }

    /**
     * 360° 鼠标可自由拖拽旋转的 3D 玩家实时预览渲染器。
     * <p>
     * 支持任意角度偏航（yawDeg 0~360° 无上限）与俯仰（pitchDeg -38°~+38°），
     * 临时替换主手皮肤物品或头顶帽子并在 finally 中完整还原玩家状态。
     * </p>
     */
    public static void renderDraggablePlayer3D(
            GuiGraphics g, int x1, int y1, int x2, int y2,
            int scale, float yawDeg, float pitchDeg,
            AbstractClientPlayer player,
            @Nullable ItemStack mainHandOverride,
            @Nullable String hatOverride) {
        renderDraggablePlayer3D(g, x1, y1, x2, y2, scale, yawDeg, pitchDeg,
                player, mainHandOverride, hatOverride, null);
    }

    public static void renderDraggablePlayer3D(
            GuiGraphics g, int x1, int y1, int x2, int y2,
            int scale, float yawDeg, float pitchDeg,
            AbstractClientPlayer player,
            @Nullable ItemStack mainHandOverride,
            @Nullable String hatOverride,
            @Nullable String backOverride) {
        if (player == null || x2 - x1 < 24 || y2 - y1 < 30) return;

        ItemStack savedMainHand = player.getMainHandItem().copy();
        ItemStack savedOffHand = player.getOffhandItem().copy();
        float savedBodyRot = player.yBodyRot;
        float savedBodyRotO = player.yBodyRotO;
        float savedYRot = player.getYRot();
        float savedYRotO = player.yRotO;
        float savedXRot = player.getXRot();
        float savedXRotO = player.xRotO;
        float savedHeadRot = player.yHeadRot;
        float savedHeadRotO = player.yHeadRotO;

        try {
            if (mainHandOverride != null) {
                player.setItemSlot(EquipmentSlot.MAINHAND, mainHandOverride);
                // 3D 武器皮肤预览期间清空副手，避免世界内副手杂物遮挡双手持枪姿势
                player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            }
            HatFeatureRenderer.setPreviewHat(hatOverride);
            BackFeatureRenderer.setPreviewBack(backOverride);

            // 锁定实体自身朝向为正对前方，由外层四元数实现无限制 360° 自由拖拽观测
            player.yBodyRot = 180.0F;
            player.yBodyRotO = 180.0F;
            player.setYRot(180.0F);
            player.yRotO = 180.0F;
            player.yHeadRot = 180.0F;
            player.yHeadRotO = 180.0F;
            player.setXRot(0.0F);
            player.xRotO = 0.0F;

            float clampedPitch = Mth.clamp(pitchDeg, -38.0F, 38.0F);
            Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
            Quaternionf camAngle = new Quaternionf().rotateX((float) Math.toRadians(clampedPitch));
            pose.mul(camAngle);
            pose.mul(new Quaternionf().rotateY((float) Math.toRadians(yawDeg)));

            float entityScale = Math.max(0.1F, player.getScale());
            Vector3f translation = new Vector3f(0.0F, player.getBbHeight() / 2.0F + 0.0625F * entityScale, 0.0F);

            g.enableScissor(x1, y1, x2, y2);
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 260.0F);
            InventoryScreen.renderEntityInInventory(
                    g, (x1 + x2) / 2.0F, (y1 + y2) / 2.0F,
                    (float) scale / entityScale,
                    translation, pose, camAngle, player);
            g.pose().popPose();
            g.disableScissor();
        } finally {
            player.setItemSlot(EquipmentSlot.MAINHAND, savedMainHand);
            player.setItemSlot(EquipmentSlot.OFFHAND, savedOffHand);
            player.yBodyRot = savedBodyRot;
            player.yBodyRotO = savedBodyRotO;
            player.setYRot(savedYRot);
            player.yRotO = savedYRotO;
            player.setXRot(savedXRot);
            player.xRotO = savedXRotO;
            player.yHeadRot = savedHeadRot;
            player.yHeadRotO = savedHeadRotO;
            HatFeatureRenderer.setPreviewHat(null);
            BackFeatureRenderer.setPreviewBack(null);
        }
    }

    /** 绘制内嵌凹陷纸盒区域（用于分类栏、网格区、预览舱） */
    public static void drawInsetWell(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PAPER_INNER);
        // 上左微暗内阴影，下右微亮折边
        g.fill(x, y, x + w, y + 1, 0x555D4221);
        g.fill(x, y, x + 1, y + h, 0x555D4221);
        g.fill(x, y + h - 1, x + w, y + h, 0x88FFF6E2);
        g.fill(x + w - 1, y, x + w, y + h, 0x88FFF6E2);
    }

    /** 绘制单张陈旧车票风格物品卡片 */
    public static void drawTicketCard(GuiGraphics g, int x, int y, int w, int h,
                                      int qualityColor, boolean hasQuality,
                                      boolean selected, boolean hovered, float hoverProgress) {
        int lift = Math.round(hoverProgress * 1.5f);
        int dy = y - lift;

        // 悬停或选中时的纸片投影
        if (selected || hoverProgress > 0.05f) {
            int sa = (int) (35 + hoverProgress * 35 + (selected ? 30 : 0));
            g.fill(x + 2, dy + 2, x + w + 2, dy + h + 2, withAlpha(0x001E130A, sa));
        }

        int bg = selected ? PAPER_CARD_SELECTED : (hovered ? PAPER_CARD_HOVER : PAPER_CARD);
        g.fill(x, dy, x + w, dy + h, bg);

        // 卡片四角微小齿孔点
        g.fill(x, dy, x + 2, dy + 2, PAPER_INNER);
        g.fill(x + w - 2, dy, x + w, dy + 2, PAPER_INNER);
        g.fill(x, dy + h - 2, x + 2, dy + h, PAPER_INNER);
        g.fill(x + w - 2, dy + h - 2, x + w, dy + h, PAPER_INNER);

        // 细边框
        int border = selected ? BRASS_MAIN : (hovered ? BRASS_LIGHT : 0x888E734B);
        drawOutline(g, x, dy, w, h, border);

        // 底部/顶部品质金属色条
        if (hasQuality) {
            g.fill(x + 2, dy + h - 3, x + w - 2, dy + h - 1, qualityColor);
            g.fill(x + 2, dy + 1, x + w - 2, dy + 2, withAlpha(qualityColor, 160));
        }

        // 选中时顶部黄铜双线 + 微小菱形灯
        if (selected) {
            g.fill(x + 1, dy, x + w - 1, dy + 2, BRASS_LIGHT);
            drawDiamondLamp(g, x + w / 2, dy + 1, 2, LAMP_AMBER, 1.0f);
        }
    }

    // ==================== 黄铜轨道装饰 ====================

    /** 水平黄铜双轨 + 枕木刻度 + 流动金属微光 */
    public static void drawBrassRailHorizontal(GuiGraphics g, int x, int y, int w, float timeSec, boolean reverse) {
        if (w <= 4) return;
        // 枕木
        for (int sx = x + 4; sx < x + w - 4; sx += 10) {
            g.fill(sx, y - 1, sx + 2, y + 5, 0x665D4221);
        }
        // 上下两条黄铜轨
        g.fill(x, y, x + w, y + 1, BRASS_MAIN);
        g.fill(x, y + 1, x + w, y + 2, BRASS_BRIGHT);
        g.fill(x, y + 3, x + w, y + 4, BRASS_DARK);

        // 沿轨道缓缓划过的黄铜光泽点
        float phase = (timeSec * 0.22f) % 1.0f;
        if (reverse) phase = 1.0f - phase;
        int glintX = x + (int) (phase * Math.max(1, w - 24));
        g.fill(glintX, y, glintX + 18, y + 1, 0x88FFF3CE);
        g.fill(glintX + 4, y + 1, glintX + 14, y + 2, 0xAAFFF7DF);
    }

    /** 垂直黄铜单轨 */
    public static void drawBrassRailVertical(GuiGraphics g, int x, int y, int h) {
        if (h <= 4) return;
        for (int sy = y + 6; sy < y + h - 6; sy += 10) {
            g.fill(x - 1, sy, x + 4, sy + 2, 0x555D4221);
        }
        g.fill(x, y, x + 1, y + h, BRASS_DARK);
        g.fill(x + 1, y, x + 2, y + h, BRASS_LIGHT);
        g.fill(x + 2, y, x + 3, y + h, BRASS_MAIN);
    }

    // ==================== 车票齿孔与撕票虚线 ====================

    /** 左右票边的半圆/锯齿车票齿孔 */
    public static void drawEdgePerforationsVertical(GuiGraphics g, int edgeX, int startY, int length, boolean leftEdge) {
        int step = 12;
        for (int py = startY; py < startY + length; py += step) {
            if (leftEdge) {
                g.fill(edgeX + 1, py, edgeX + 3, py + 4, NOTCH_FILL);
                g.fill(edgeX + 3, py + 1, edgeX + 4, py + 3, NOTCH_FILL);
                g.fill(edgeX + 3, py, edgeX + 4, py + 1, BRASS_DARK);
                g.fill(edgeX + 3, py + 3, edgeX + 4, py + 4, BRASS_DARK);
            } else {
                g.fill(edgeX - 3, py, edgeX - 1, py + 4, NOTCH_FILL);
                g.fill(edgeX - 4, py + 1, edgeX - 3, py + 3, NOTCH_FILL);
                g.fill(edgeX - 4, py, edgeX - 3, py + 1, BRASS_DARK);
                g.fill(edgeX - 4, py + 3, edgeX - 3, py + 4, BRASS_DARK);
            }
        }
    }

    /** 垂直撕票虚线（含上下两个半圆撕票缺口） */
    public static void drawPerforatedDividerVertical(GuiGraphics g, int x, int y, int h) {
        // 顶部半圆缺口
        g.fill(x - 2, y, x + 3, y + 3, NOTCH_FILL);
        g.fill(x - 1, y + 3, x + 2, y + 4, NOTCH_FILL);
        // 底部半圆缺口
        g.fill(x - 2, y + h - 3, x + 3, y + h, NOTCH_FILL);
        g.fill(x - 1, y + h - 4, x + 2, y + h - 3, NOTCH_FILL);
        // 中间虚线孔
        for (int py = y + 8; py < y + h - 8; py += 7) {
            g.fill(x, py, x + 1, Math.min(py + 3, y + h - 8), 0x886F5027);
            g.fill(x + 1, py, x + 2, Math.min(py + 3, y + h - 8), 0x55FFF8E6);
        }
    }

    /** 水平撕票虚线 */
    public static void drawPerforatedDividerHorizontal(GuiGraphics g, int x, int y, int w) {
        for (int px = x; px < x + w; px += 7) {
            g.fill(px, y, Math.min(px + 4, x + w), y + 1, 0x887A5B32);
        }
    }

    // ==================== 菱形信号灯 ====================

    /** 绘制带外晕呼吸发光的复古菱形灯 */
    public static void drawDiamondLamp(GuiGraphics g, int cx, int cy, int radius, int coreColor, float glowStrength) {
        int r = Math.max(2, radius);
        // 外晕
        int glowA = (int) (Mth.clamp(glowStrength, 0f, 1.5f) * 75);
        int glowCol = withAlpha(coreColor, glowA);
        for (int dy = -(r + 2); dy <= r + 2; dy++) {
            int span = (r + 2) - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, glowCol);
        }
        // 深铜灯座外框
        for (int dy = -r; dy <= r; dy++) {
            int span = r - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, BRASS_DARK);
        }
        // 灯芯
        int inner = Math.max(1, r - 1);
        for (int dy = -inner; dy <= inner; dy++) {
            int span = inner - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, coreColor);
        }
        // 中心高光点
        g.fill(cx, cy, cx + 1, cy + 1, 0xEEFFFDF2);
    }

    // ==================== 圆形铁路邮戳纹样 ====================

    /**
     * 绘制复古圆形铁路双环邮戳（外环、内环、右侧三道波浪销票线、中心文字）。
     * 支持缩放与透明度，用于静态水印及开箱/装备时的动态盖章特效。
     */
    public static void drawPostmark(GuiGraphics g, Font font, int cx, int cy, int radius,
                                    String topText, String bottomText, int argbColor, float scale) {
        int alpha = (argbColor >>> 24) & 0xFF;
        if (alpha <= 2) return;

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        if (scale != 1.0f) {
            g.pose().scale(scale, scale, 1.0f);
        }

        // 双同心圆环（像素化点绘，精致且无外部贴图依赖）
        drawPixelRing(g, 0, 0, radius, argbColor);
        drawPixelRing(g, 0, 0, radius - 4, withAlpha(argbColor, (int) (alpha * 0.78f)));

        // 中部两条横栏线
        int barHalf = Math.max(6, radius - 6);
        g.fill(-barHalf, -6, barHalf, -5, argbColor);
        g.fill(-barHalf, 6, barHalf, 7, argbColor);

        // 右侧三道波浪邮戳销票纹
        int waveColor = withAlpha(argbColor, (int) (alpha * 0.65f));
        for (int line = -1; line <= 1; line++) {
            int baseY = line * 6;
            for (int wx = radius + 3; wx < radius + 24; wx += 2) {
                int wy = baseY + (int) Math.round(Math.sin((wx - radius) * 0.55) * 1.6);
                g.fill(wx, wy, wx + 2, wy + 1, waveColor);
            }
        }

        // 邮戳中心文字（微缩 0.75x 显得更像真实钢印）
        g.pose().pushPose();
        g.pose().scale(0.75f, 0.75f, 1.0f);
        if (topText != null && !topText.isEmpty()) {
            g.drawString(font, topText, -font.width(topText) / 2, -4, argbColor, false);
        }
        if (bottomText != null && !bottomText.isEmpty()) {
            g.drawString(font, bottomText, -font.width(bottomText) / 2, 11,
                    withAlpha(argbColor, (int) (alpha * 0.85f)), false);
        }
        g.pose().popPose();

        g.pose().popPose();
    }

    private static void drawPixelRing(GuiGraphics g, int cx, int cy, int r, int color) {
        if (r <= 1) return;
        int steps = Math.max(32, r * 6);
        for (int i = 0; i < steps; i++) {
            double ang = (Math.PI * 2.0 * i) / steps;
            int px = cx + (int) Math.round(Math.cos(ang) * r);
            int py = cy + (int) Math.round(Math.sin(ang) * r);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    // ==================== 滚动条 & 边框工具 ====================

    /** 复古黄铜滚动条 */
    public static void drawBrassScrollbar(GuiGraphics g, int x, int top, int w, int h,
                                          int thumbY, int thumbH, boolean active) {
        g.fill(x, top, x + w, top + h, 0x554A3520);
        drawOutline(g, x, top, w, h, 0x667A5B32);
        int fill = active ? BRASS_BRIGHT : BRASS_LIGHT;
        g.fill(x + 1, thumbY, x + w - 1, thumbY + thumbH, fill);
        g.fill(x + 1, thumbY, x + w - 1, thumbY + 1, 0xBBFFF7DE);
        g.fill(x + 1, thumbY + thumbH - 1, x + w - 1, thumbY + thumbH, BRASS_DARK);
    }

    public static void drawOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** 截断超宽字符串 */
    public static String clampText(Font font, String text, int maxW) {
        if (text == null || text.isEmpty() || maxW <= 0) return "";
        if (font.width(text) <= maxW) return text;
        String ellipsis = "..";
        int ellW = font.width(ellipsis);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (font.width(sb.toString() + c) + ellW > maxW) break;
            sb.append(c);
        }
        return sb.append(ellipsis).toString();
    }

    // ==================== 复古黄铜车票按钮（子类避开 SreFlatButtonMixin） ====================

    public enum ButtonStyle {
        BRASS,    // 默认暖黄铜纸按钮
        PRIMARY,  // 强调古金/松绿按钮（开箱、装备）
        DANGER    // 复古朱砂印泥按钮（销毁、取消自选）
    }

    public static class TicketButton extends Button {
        private ButtonStyle style;
        private float hoverAnim = 0.0f;

        public TicketButton(int x, int y, int w, int h, Component msg, OnPress onPress, ButtonStyle style) {
            super(x, y, w, h, msg, onPress, DEFAULT_NARRATION);
            this.style = style;
        }

        public void setStyle(ButtonStyle style) {
            this.style = style;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hovered = this.active && this.isHoveredOrFocused();
            float target = hovered ? 1.0f : 0.0f;
            hoverAnim += (target - hoverAnim) * 0.25f;

            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();

            int fill;
            int border;
            int textColor;

            if (!this.active) {
                fill = PAPER_CARD_DISABLED;
                border = 0x88806E58;
                textColor = INK_MUTED;
            } else {
                switch (style) {
                    case PRIMARY -> {
                        fill = hovered ? 0xFF538262 : 0xFF3E684C;
                        border = hovered ? BRASS_BRIGHT : BRASS_LIGHT;
                        textColor = INK_CREAM;
                    }
                    case DANGER -> {
                        fill = hovered ? 0xFFB0493B : 0xFF8E392E;
                        border = hovered ? BRASS_BRIGHT : 0xFFC47A68;
                        textColor = INK_CREAM;
                    }
                    default -> {
                        fill = hovered ? 0xFFFBF1DA : 0xFFE9D9B8;
                        border = hovered ? BRASS_MAIN : BRASS_DARK;
                        textColor = INK_DARK;
                    }
                }
            }

            // 轻微投影
            g.fill(x + 1, y + 1, x + w + 1, y + h + 1, 0x3A24160B);
            g.fill(x, y, x + w, y + h, fill);
            // 顶部微高光
            if (this.active) {
                g.fill(x + 1, y + 1, x + w - 1, y + 2, withAlpha(0x00FFFFFF, hovered ? 75 : 42));
            }
            drawOutline(g, x, y, w, h, border);

            // 左右装饰小黄铜钉 / 悬停菱形微光
            int rivetCol = hovered ? LAMP_AMBER : BRASS_MAIN;
            g.fill(x + 3, y + h / 2, x + 5, y + h / 2 + 1, rivetCol);
            g.fill(x + w - 5, y + h / 2, x + w - 3, y + h / 2 + 1, rivetCol);

            if (hoverAnim > 0.08f && this.active) {
                int barW = (int) ((w - 8) * hoverAnim);
                int bx = x + (w - barW) / 2;
                g.fill(bx, y + h - 2, bx + barW, y + h - 1, BRASS_BRIGHT);
            }

            Font font = Minecraft.getInstance().font;
            String label = clampText(font, getMessage().getString(), w - 12);
            int ty = y + (h - font.lineHeight) / 2 + 1;
            g.drawString(font, label, x + (w - font.width(label)) / 2, ty, textColor, false);
        }
    }

    // ==================== 皮肤图标安全解析（防紫黑格 & 统一皮肤组件） ====================

    /**
     * 安全解析皮肤对应的展示 ItemStack：
     * <ul>
     *     <li>武器皮肤（刀/左轮/球棒/手雷/弓/弩）：挂载 {@link SREDataComponentTypes#SKIN} 组件，供 {@code GeneralModel} 切换真实皮肤模型；</li>
     *     <li>帽子皮肤：校验 {@link CS2SkinInfo#getIconStack(String)} 的烘焙模型是否有效（非 {@code missingModel}），
     *         未安装素材包或模型缺失时安全回退为皮革帽，杜绝紫黑格。</li>
     * </ul>
     */
    private static final java.util.Map<String, ItemStack> SAFE_SKIN_STACK_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /** 资源重载（F3+T / 切换资源包）时清空安全图标缓存，避免残留旧的缺失回退结果。 */
    public static void clearSafeSkinStackCache() {
        SAFE_SKIN_STACK_CACHE.clear();
    }

    public static boolean drawStickerReward(GuiGraphics g, String id, int x, int y, int size) {
        if (id == null || !id.startsWith("sticker/")) return false;
        var texture = io.wifi.starrailexpress.content.sticker.StickerCatalog.texture(id.substring("sticker/".length()));
        if (texture == null) return false;
        g.blit(texture, x, y, size, size, 0F, 0F, 64, 64, 64, 64);
        return true;
    }

    public static ItemStack resolveSafeSkinStack(String skinId) {
        if (skinId == null || skinId.isEmpty()) return null;
        ItemStack cached = SAFE_SKIN_STACK_CACHE.get(skinId);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }
        String[] parts = skinId.split("/", 2);
        String type = parts[0];
        String skinName = parts.length >= 2 ? parts[1] : "";

        ItemStack stack = switch (type) {
            case "knife" -> TMMItems.KNIFE.getDefaultInstance();
            case "revolver", "gun" -> TMMItems.REVOLVER.getDefaultInstance();
            case "bat" -> TMMItems.BAT.getDefaultInstance();
            case "grenade" -> TMMItems.GRENADE.getDefaultInstance();
            case "bow" -> TMMItems.BOW.getDefaultInstance();
            case "crossbow" -> TMMItems.CROSSBOW.getDefaultInstance();
            case "hat" -> {
                ItemStack icon = CS2SkinInfo.getIconStack(skinId);
                yield (icon != null && !icon.isEmpty() && hasValidItemModel(icon))
                        ? icon
                        : new ItemStack(Items.LEATHER_HELMET);
            }
            case "back" -> {
                ItemStack icon = CS2SkinInfo.getIconStack(skinId);
                yield (icon != null && !icon.isEmpty() && hasValidItemModel(icon))
                        ? icon
                        : new ItemStack(Items.ELYTRA);
            }
            default -> null;
        };

        if (stack != null && !"hat".equals(type) && !"back".equals(type) && !skinName.isEmpty()) {
            stack.set(SREDataComponentTypes.SKIN, skinName);
        }
        Minecraft mc = Minecraft.getInstance();
        boolean modelReady = mc != null && mc.getItemRenderer() != null && mc.getModelManager() != null;
        if (modelReady && SAFE_SKIN_STACK_CACHE.size() < 512) {
            SAFE_SKIN_STACK_CACHE.put(skinId, stack == null ? ItemStack.EMPTY : stack);
        }
        return stack;
    }

    /** 检查物品是否存在有效的非缺失烘焙模型及贴图（防止客户端渲染出紫黑格方块）。 */
    public static boolean hasValidItemModel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getItemRenderer() == null || mc.getModelManager() == null) {
            return false;
        }
        try {
            BakedModel model = mc.getItemRenderer().getModel(stack, null, null, 0);
            BakedModel missing = mc.getModelManager().getMissingModel();
            if (model == null || model == missing) {
                return false;
            }
            var particle = model.getParticleIcon();
            if (particle != null && net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation()
                    .equals(particle.contents().name())) {
                return false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ==================== 四种阵营职业卡 + 自选卡专属复古贴图 ====================

    public static final ResourceLocation CARD_TEX_KILLER =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/cards/card_killer.png");
    public static final ResourceLocation CARD_TEX_CIVILIAN =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/cards/card_civilian.png");
    public static final ResourceLocation CARD_TEX_NEUTRAL =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/cards/card_neutral.png");
    public static final ResourceLocation CARD_TEX_NEUTRAL_KILLER =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/cards/card_neutral_killer.png");
    public static final ResourceLocation CARD_TEX_SELFSELECT =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/cards/card_selfselect.png");

    public static ResourceLocation getFactionCardTexture(String questKey) {
        if (questKey == null) return CARD_TEX_SELFSELECT;
        return switch (questKey) {
            case "killer" -> CARD_TEX_KILLER;
            case "civilian" -> CARD_TEX_CIVILIAN;
            case "neutral" -> CARD_TEX_NEUTRAL;
            case "neutral_for_killer" -> CARD_TEX_NEUTRAL_KILLER;
            default -> CARD_TEX_SELFSELECT;
        };
    }

    /** 绘制 32x32 复古职业卡专属贴图（支持任意显示边长，带混合抗锯齿）。 */
    public static void drawCardTexture(GuiGraphics g, ResourceLocation tex, int x, int y, int size) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(tex, x, y, size, size, 0, 0, 32, 32, 32, 32);
        RenderSystem.disableBlend();
    }
}
