/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.UUID;

/**
 * <b>月夜列车 · Art-Deco 曜石黄铜统一表面与剧场级控件绘制库（MidnightUiKit）</b>。
 *
 * <p>
 * 保持全项目既有 {@code UiSurface} 公开方法 100% 兼容，同时将全模组的面板、卡片与控件
 * 从扁平灰底金框升级为「半透明曜石玻璃 + Skija 3× Art-Deco 切角雕花 + 金属渐变细轨 + 怀表/火漆/肖像」工艺。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class UiSurface {

    public static final int RADIUS_CARD = 4;
    public static final int RADIUS_ROW = 3;
    public static final int RADIUS_CHIP = 2;
    public static final int CARD_PAD = 6;
    public static final int SWITCH_H = 10;
    public static final int SCROLL_WIDTH = 6;

    /** 火漆印风格。 */
    public enum SealStyle {
        CRIMSON(CinemaSculptAssets.Art.WAX_SEAL_CRIMSON, SRETheme.GILT),
        GOLD(CinemaSculptAssets.Art.WAX_SEAL_GOLD, 0xFF2B1907),
        SILVER(CinemaSculptAssets.Art.WAX_SEAL_SILVER, 0xFF151922);

        final CinemaSculptAssets.Art art;
        final int textColor;

        SealStyle(CinemaSculptAssets.Art art, int textColor) {
            this.art = art;
            this.textColor = textColor;
        }
    }

    private UiSurface() {
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 形状基元（兼容旧调用 + FakeGuiGraphics 批处理重载）
    // ══════════════════════════════════════════════════════════════════

    public static void roundRect(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        int h = y2 - y1;
        if (h <= 0 || x2 <= x1 || (color >>> 24) == 0) {
            return;
        }
        if (r <= 0) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        r = Math.min(r, Math.min(h / 2, (x2 - x1) / 2));
        for (int row = 0; row < h; row++) {
            if (row == r && h > 2 * r) {
                g.fill(x1, y1 + r, x2, y2 - r, color);
                row = h - r - 1;
                continue;
            }
            int inset = cornerInset(row, h, r);
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
        }
    }

    public static void roundBorder(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int thickness, int color) {
        int h = y2 - y1;
        int w = x2 - x1;
        if (h <= 0 || w <= 0 || thickness <= 0 || (color >>> 24) == 0) {
            return;
        }
        if (r <= 0) {
            for (int i = 0; i < thickness; i++) {
                g.renderOutline(x1 + i, y1 + i, w - i * 2, h - i * 2, color);
            }
            return;
        }
        r = Math.min(r, Math.min(h / 2, w / 2));
        for (int row = 0; row < h; row++) {
            int inset = cornerInset(row, h, r);
            int straight = Math.max(r + 1, thickness);
            int yy = y1 + row;
            int bottom = yy + 1;
            if (row == straight && h > 2 * straight) {
                bottom = y2 - straight;
                row = h - straight - 1;
            }
            int rowLeft = x1 + inset;
            int rowRight = x2 - inset;
            if (rowRight <= rowLeft) {
                continue;
            }
            if (row < thickness || row >= h - thickness) {
                g.fill(rowLeft, yy, rowRight, bottom, color);
            } else {
                int prevInset = cornerInset(row - 1, h, r);
                int nextInset = cornerInset(row + 1, h, r);
                int span = Math.max(thickness, Math.max(prevInset, nextInset) - inset);
                int leftEnd = Math.min(rowRight, rowLeft + span);
                int rightStart = Math.max(rowLeft, rowRight - span);
                g.fill(rowLeft, yy, leftEnd, bottom, color);
                if (rightStart > leftEnd) {
                    g.fill(rightStart, yy, rowRight, bottom, color);
                } else if (rightStart < rowRight) {
                    g.fill(leftEnd, yy, rowRight, bottom, color);
                }
            }
        }
    }

    public static void circle(GuiGraphics g, int cx, int cy, int radius, int color) {
        roundRect(g, cx - radius, cy - radius, cx + radius + 1, cy + radius + 1, radius, color);
    }

    public static void circleBox(GuiGraphics g, int x, int y, int diameter, int color) {
        if (diameter <= 0) {
            return;
        }
        roundRect(g, x, y, x + diameter, y + diameter, diameter / 2, color);
    }

    private static final int[][] CORNERS = new int[129][];

    private static int cornerInset(int row, int height, int r) {
        int edge = Math.min(row, height - 1 - row);
        if (edge >= r) return 0;
        int diameter = Math.min(height, r * 2);
        if (diameter >= CORNERS.length) return insetAt(edge, diameter);
        int[] table = CORNERS[diameter];
        if (table == null) {
            table = new int[r];
            for (int i = 0; i < r; i++) table[i] = insetAt(i, diameter);
            CORNERS[diameter] = table;
        }
        return table[edge];
    }

    private static int insetAt(int edge, int diameter) {
        double radius = diameter * 0.5;
        double dy = radius - edge - 0.5;
        return (int) Math.round(radius - Math.sqrt(radius * radius - dy * dy));
    }

    public static void card(FakeGuiGraphics g, int x, int y, int w, int h, int fill, int border, int radius) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int x2 = x + w;
        int y2 = y + h;
        if (fill != SRETheme.TRANSPARENT) {
            roundRect(g, x, y, x2, y2, radius, fill);
        }
        if (border != SRETheme.TRANSPARENT) {
            roundBorder(g, x, y, x2, y2, radius, 1, border);
        }
    }

    public static void roundRect(FakeGuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        int h = y2 - y1;
        if (h <= 0 || x2 <= x1) {
            return;
        }
        if (r <= 0) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        r = Math.min(r, Math.min(h / 2, (x2 - x1) / 2));
        for (int row = 0; row < h; row++) {
            if (row == r && h > 2 * r) {
                g.fill(x1, y1 + r, x2, y2 - r, color);
                row = h - r - 1;
                continue;
            }
            int inset = cornerInset(row, h, r);
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
        }
    }

    public static void roundBorder(FakeGuiGraphics g, int x1, int y1, int x2, int y2, int r, int thickness, int color) {
        int h = y2 - y1;
        int w = x2 - x1;
        if (h <= 0 || w <= 0 || thickness <= 0) {
            return;
        }
        if (r <= 0) {
            for (int i = 0; i < thickness; i++) {
                g.renderOutline(x1 + i, y1 + i, w - i * 2, h - i * 2, color);
            }
            return;
        }
        r = Math.min(r, Math.min(h / 2, w / 2));
        for (int row = 0; row < h; row++) {
            int inset = cornerInset(row, h, r);
            int straight = Math.max(r + 1, thickness);
            int yy = y1 + row;
            int bottom = yy + 1;
            if (row == straight && h > 2 * straight) {
                bottom = y2 - straight;
                row = h - straight - 1;
            }
            int rowLeft = x1 + inset;
            int rowRight = x2 - inset;
            if (rowRight <= rowLeft) {
                continue;
            }
            if (row < thickness || row >= h - thickness) {
                g.fill(rowLeft, yy, rowRight, bottom, color);
            } else {
                int prevInset = cornerInset(row - 1, h, r);
                int nextInset = cornerInset(row + 1, h, r);
                int span = Math.max(thickness, Math.max(prevInset, nextInset) - inset);
                int leftEnd = Math.min(rowRight, rowLeft + span);
                int rightStart = Math.max(rowLeft, rowRight - span);
                g.fill(rowLeft, yy, leftEnd, bottom, color);
                if (rightStart > leftEnd) {
                    g.fill(rightStart, yy, rowRight, bottom, color);
                } else if (rightStart < rowRight) {
                    g.fill(leftEnd, yy, rowRight, bottom, color);
                }
            }
        }
    }

    public static void divider(FakeGuiGraphics g, int x, int y, int w) {
        if (w <= 0) {
            return;
        }
        g.fill(x, y, x + w, y + 1, SRETheme.ROW_SEPARATOR);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. Art-Deco 曜石黄铜表面（全面取代灰底 1px 金框）
    // ══════════════════════════════════════════════════════════════════

    public static void card(GuiGraphics g, int x, int y, int w, int h) {
        card(g, x, y, w, h, SRETheme.CARD_BG, SRETheme.BORDER);
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        card(g, x, y, w, h, fill, border, RADIUS_CARD);
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border, int radius) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int x2 = x + w;
        int y2 = y + h;
        if (fill != SRETheme.TRANSPARENT) {
            if (fill == SRETheme.CARD_BG || fill == SRETheme.SURFACE_TOP) {
                g.fillGradient(x + 1, y + 1, x2 - 1, y2 - 1, SRETheme.CARD_BG_TOP, SRETheme.CARD_BG_BOTTOM);
                // 顶缘极细暖香槟微反光
                g.fill(x + 3, y + 1, x2 - 3, y + 2, 0x26F3CF83);
            } else {
                roundRect(g, x, y, x2, y2, radius, fill);
            }
        }
        if (border != SRETheme.TRANSPARENT) {
            roundBorder(g, x, y, x2, y2, radius, 1, border);
            // 大卡片自动升级 Art-Deco 四角雕花，让旧界面瞬间摆脱生硬方框
            if (w >= 96 && h >= 54 && (border == SRETheme.BORDER || border == SRETheme.GOLD)) {
                drawCornerFiligree(g, x, y, w, h, 14, SRETheme.withAlpha(SRETheme.GILT, 0.72F));
            }
        }
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (fill == SRETheme.SURFACE_TOP && border == SRETheme.BORDER) {
            obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
            return;
        }
        card(g, x, y, w, h, fill, border, RADIUS_CARD);
    }

    /**
     * <b>MidnightUiKit 旗舰曜石玻璃面板</b>：深曜石上下渐变 + 顶部微光细轨 + 金属细边 +
     * 四角 Skija 3× {@link CinemaSculptAssets.Art#PANEL_CORNER_DECO} 阶梯雕花切角。
     */
    public static void obsidianPanel(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        obsidianPanel(g, x, y, w, h, SRETheme.GOLD, alpha);
    }

    public static void obsidianPanel(GuiGraphics g, int x, int y, int w, int h, int accentColor, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.01F) {
            return;
        }
        int x2 = x + w;
        int y2 = y + h;
        int topFill = SRETheme.scaleAlpha(SRETheme.SURFACE_TOP, alpha);
        int botFill = SRETheme.scaleAlpha(SRETheme.SURFACE_BOTTOM, alpha);
        g.fillGradient(x + 1, y + 1, x2 - 1, y2 - 1, topFill, botFill);

        // 顶部柔和暖鎏金玻璃反光带
        int glowH = Math.min(26, h / 3);
        if (glowH > 2) {
            g.fillGradient(x + 2, y + 1, x2 - 2, y + 1 + glowH,
                    SRETheme.withAlpha(accentColor, 0.10F * alpha),
                    SRETheme.withAlpha(accentColor, 0.0F));
        }

        // 细暗铜外框 + 顶/底细亮边
        g.renderOutline(x, y, w, h, SRETheme.withAlpha(SRETheme.BORDER, 0.85F * alpha));
        if (w > 16) {
            g.fill(x + 6, y + 1, x2 - 6, y + 2, SRETheme.withAlpha(SRETheme.GILT, 0.34F * alpha));
            g.fill(x + 10, y2 - 2, x2 - 10, y2 - 1, SRETheme.withAlpha(accentColor, 0.22F * alpha));
        }

        // 四角 Skija 3× Art-Deco 阶梯角花
        if (w >= 44 && h >= 40) {
            int cornerSize = Mth.clamp(Math.min(w, h) / 5, 12, 24);
            int cornerColor = SRETheme.withAlpha(SRETheme.blendColors(SRETheme.GILT, accentColor, 0.35F), 0.90F * alpha);
            drawCornerFiligree(g, x, y, w, h, cornerSize, cornerColor);
        }
    }

    /** 利用对称旋转在矩形四角精确铺设 Skija 3× {@link CinemaSculptAssets.Art#PANEL_CORNER_DECO}。 */
    public static void drawCornerFiligree(GuiGraphics g, int x, int y, int w, int h, int cornerSize, int color) {
        if (cornerSize <= 4 || (color >>> 24) == 0) {
            return;
        }
        if (!CinemaUiBridge.fast()) {
            CinemaSculptAssets.corners(g, x - 0.5F, y - 0.5F, w + 1, h + 1, cornerSize, color);
        }
    }

    /**
     * <b>Art-Deco 交互按钮/控制卡</b>：曜石玻璃渐变底 + hover 暖铜升温 +
     * 底部从中心向两侧延展的鎏金光轨 + 精巧菱形金属铆钉。
     */
    public static void controlCard(GuiGraphics g, int x, int y, int w, int h,
                                   float hover, boolean selected, boolean active,
                                   int accentColor, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.01F) {
            return;
        }
        float hv = active ? Mth.clamp(hover, 0.0F, 1.0F) : 0.0F;
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        int x2 = x + w;
        int y2 = y + h;

        int topBg;
        int botBg;
        if (!active) {
            topBg = SRETheme.withAlpha(0xFF151319, 0.72F * alpha);
            botBg = SRETheme.withAlpha(0xFF0E0C12, 0.78F * alpha);
        } else if (selected) {
            topBg = SRETheme.scaleAlpha(SRETheme.blendColors(SRETheme.SELECTED_TOP, accent, 0.16F), alpha);
            botBg = SRETheme.scaleAlpha(SRETheme.SELECTED_BOTTOM, alpha);
        } else {
            topBg = SRETheme.scaleAlpha(SRETheme.blendColors(SRETheme.CARD_BG_TOP, SRETheme.CARD_BG_HOVER, hv), alpha);
            botBg = SRETheme.scaleAlpha(SRETheme.blendColors(SRETheme.CARD_BG_BOTTOM, SRETheme.CARD_BG_HOVER_BOTTOM, hv), alpha);
        }
        g.fillGradient(x + 1, y + 1, x2 - 1, y2 - 1, topBg, botBg);

        // 悬停或选中时的柔和暖辉光
        float glow = selected ? Math.max(0.55F, hv) : hv;
        if (glow > 0.03F && active) {
            g.fillGradient(x + 1, y + 1, x2 - 1, y + Math.max(4, h / 2),
                    SRETheme.withAlpha(accent, 0.18F * glow * alpha),
                    SRETheme.withAlpha(accent, 0.0F));
        }

        // 外框与顶沿微高光
        int border = !active ? SRETheme.withAlpha(SRETheme.CARD_BORDER, 0.70F * alpha)
                : (selected ? SRETheme.withAlpha(SRETheme.GILT, 0.92F * alpha)
                : SRETheme.withAlpha(SRETheme.blendColors(SRETheme.BORDER, accent, hv * 0.85F), 0.90F * alpha));
        g.renderOutline(x, y, w, h, border);

        if (active && w > 12) {
            g.fill(x + 2, y + 1, x2 - 2, y + 2,
                    SRETheme.withAlpha(SRETheme.GILT, (0.14F + 0.34F * glow) * alpha));
        }

        // 底部自中心展开的鎏金光轨（标志性月夜列车按钮动效）
        if (active && (glow > 0.04F || selected) && w > 10) {
            float barRatio = selected ? 1.0F : (0.28F + 0.72F * glow);
            int halfSpan = Math.max(2, Math.round((w - 6) * 0.5F * barRatio));
            int cx = x + w / 2;
            g.fill(cx - halfSpan, y2 - 2, cx + halfSpan, y2 - 1,
                    SRETheme.withAlpha(selected ? SRETheme.GILT : accent, (0.45F + 0.55F * glow) * alpha));
        }

        // 选中态左侧暖光柱
        if (selected && h > 8) {
            g.fill(x + 1, y + 3, x + 3, y2 - 3, SRETheme.withAlpha(SRETheme.GILT, 0.95F * alpha));
        }
    }

    /** 全屏午夜幕布：曜石渐变 + 柔和顶缘暖辉光 + 影院暗角 + 极细黄铜顶/底饰轨。 */
    public static void backdrop(GuiGraphics g, int width, int height) {
        if (height <= 0 || width <= 0) {
            return;
        }
        g.fillGradient(0, 0, width, height, SRETheme.SCREEN_TOP, SRETheme.SCREEN_BOTTOM);
        CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.14F,
                Math.max(160.0F, width * 0.44F), Math.max(90.0F, height * 0.28F),
                SRETheme.withAlpha(SRETheme.GOLD, 0.085F),
                SRETheme.withAlpha(SRETheme.GOLD, 0.0F), true);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.65F);
        g.fill(0, 0, width, 1, SRETheme.withAlpha(SRETheme.GOLD, 0.48F));
        g.fill(0, height - 1, width, height, SRETheme.withAlpha(SRETheme.BORDER, 0.55F));
    }

    /** 兼容别名的午夜剧场背景，带可选阵营/主题色顶光辉。 */
    public static void midnightBackdrop(GuiGraphics g, int width, int height, int accentColor) {
        if (height <= 0 || width <= 0) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        g.fillGradient(0, 0, width, height, SRETheme.SCREEN_TOP, SRETheme.SCREEN_BOTTOM);
        CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.16F,
                Math.max(180.0F, width * 0.46F), Math.max(96.0F, height * 0.30F),
                SRETheme.withAlpha(accent, 0.11F),
                SRETheme.withAlpha(accent, 0.0F), true);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.68F);
        g.fill(0, 0, width, 1, SRETheme.withAlpha(accent, 0.55F));
        g.fill(0, height - 1, width, height, SRETheme.withAlpha(SRETheme.BORDER, 0.52F));
    }

    /** Art-Deco 居中黄铜细轨分割线（两端渐隐 + 中央菱形信号铆钉）。 */
    public static void brassRailDivider(GuiGraphics g, int x, int y, int w, int accentColor, float alpha) {
        if (w <= 8 || alpha <= 0.01F) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        int cx = x + w / 2;
        int fade = Math.max(8, Math.min(48, w / 4));
        g.fill(x + fade, y, x + w - fade, y + 1, SRETheme.withAlpha(accent, 0.46F * alpha));
        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();
        int edge0 = SRETheme.withAlpha(accent, 0.0F);
        int edge1 = SRETheme.withAlpha(accent, 0.46F * alpha);
        CinemaUiBridge.putHGradient(buf, m, x, y, x + fade, y + 1, edge0, edge1);
        CinemaUiBridge.putHGradient(buf, m, x + w - fade, y, x + w, y + 1, edge1, edge0);
        CinemaUiBridge.drawDiamond(g, cx, y, 2, SRETheme.withAlpha(SRETheme.GILT, 0.92F * alpha));
    }

    /** Art-Deco 曜石黄铜顶栏（渐变玻璃底 + 顶沿反光 + 底部黄铜分割轨 + 标题与右侧状态标签）。 */
    public static void brassHeader(GuiGraphics g, Font font, int x, int y, int w, int h,
                                   Component title, @Nullable Component rightStatus, int accentColor) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        g.fillGradient(x, y, x + w, y + h,
                SRETheme.withAlpha(0xFF1A1622, 0.95F),
                SRETheme.withAlpha(0xFF100E16, 0.96F));
        g.fill(x + 2, y + 1, x + w - 2, y + 2, SRETheme.withAlpha(SRETheme.GILT, 0.28F));
        brassRailDivider(g, x + 4, y + h - 1, Math.max(12, w - 8), accent, 1.0F);
        if (font != null) {
            int textY = y + Math.max(4, (h - font.lineHeight) / 2);
            int rightReserve = 12;
            if (rightStatus != null && !rightStatus.getString().isEmpty()) {
                int sw = font.width(rightStatus);
                g.drawString(font, rightStatus, x + w - sw - 12, textY, SRETheme.MUTED, false);
                rightReserve = sw + 22;
            }
            if (title != null && !title.getString().isEmpty()) {
                CinemaUiBridge.drawDiamond(g, x + 12, textY + 4, 3, SRETheme.GILT);
                int maxTitleW = Math.max(24, w - 24 - rightReserve);
                String raw = title.getString();
                String shown = font.width(raw) > maxTitleW
                        ? font.plainSubstrByWidth(raw, Math.max(8, maxTitleW - 6)) + "..."
                        : raw;
                g.drawString(font, shown, x + 21, textY, SRETheme.TITLE, true);
            }
        }
    }

    /** 小节标题行：菱形铆钉 + 鎏金标题 + 向右延展的渐隐细铜轨。 */
    public static void sectionTitle(GuiGraphics g, Font font, int x, int y, int w, Component title, int accentColor) {
        if (w <= 12 || font == null) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        CinemaUiBridge.drawDiamond(g, x + 4, y + 4, 2, SRETheme.GILT);
        String txt = title == null ? "" : title.getString();
        g.drawString(font, txt, x + 11, y, SRETheme.GILT, false);
        int lineStart = x + 16 + font.width(txt);
        int lineEnd = x + w;
        if (lineEnd > lineStart + 10) {
            var buf = CinemaUiBridge.quads(g, false);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putHGradient(buf, m, lineStart, y + 4, lineEnd, y + 5,
                    SRETheme.withAlpha(accent, 0.42F), SRETheme.withAlpha(accent, 0.0F));
        }
    }

    /** Art-Deco 曜石进度轨（凹槽底 + 渐变发光条 + 末端鎏金高光点）。 */
    public static void progressRail(GuiGraphics g, int x, int y, int w, int h, float progress, int accentColor) {
        if (w <= 2 || h <= 2) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        float p = Mth.clamp(progress, 0.0F, 1.0F);
        int r = Math.min(3, h / 2);
        roundRect(g, x, y, x + w, y + h, r, 0xCC0A090F);
        roundBorder(g, x, y, x + w, y + h, r, 1, SRETheme.BORDER);
        int innerW = Math.max(0, w - 2);
        int fillW = Math.round(innerW * p);
        if (fillW > 0) {
            int topC = SRETheme.blendColors(accent, SRETheme.GILT, 0.35F);
            int botC = SRETheme.blendColors(accent, SRETheme.OBSIDIAN, 0.25F);
            g.fillGradient(x + 1, y + 1, x + 1 + fillW, y + h - 1, topC, botC);
            if (fillW >= 3) {
                g.fill(x + fillW, y + 1, x + fillW + 1, y + h - 1, SRETheme.GILT);
            }
        }
    }

    /** 紧凑曜石黄铜状态徽章胶囊，返回绘制占用宽度便于横向连排。 */
    public static int badgeChip(GuiGraphics g, Font font, int x, int y, int h, Component text, int accentColor) {
        if (font == null || text == null || text.getString().isEmpty()) {
            return 0;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        int w = font.width(text) + 12;
        roundRect(g, x, y, x + w, y + h, RADIUS_CHIP, SRETheme.blendColors(SRETheme.OBSIDIAN, accent, 0.18F));
        roundBorder(g, x, y, x + w, y + h, RADIUS_CHIP, 1, SRETheme.withAlpha(accent, 0.72F));
        g.drawString(font, text, x + 6, y + Math.max(1, (h - font.lineHeight) / 2),
                SRETheme.blendColors(SRETheme.IVORY, accent, 0.28F), false);
        return w;
    }

    /**
     * <b>紧凑弹窗统一曜石黄铜框架</b>（用于对局内职业技能、模式弹窗与确认面板）：
     * 柔和外投影 + Skija 3× Art-Deco 雕花曜石底板 + 居中菱形黄铜标题轨。
     */
    public static void modalFrame(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  @Nullable Component title, @Nullable Component subtitle, int accentColor) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        // 柔和投影
        g.fill(x + 4, y + 5, x + w + 4, y + h + 5, 0x55000000);
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x44000000);
        obsidianPanel(g, x, y, w, h, accent, 1.0F);
        if (font != null && title != null && !title.getString().isEmpty()) {
            int titleY = y + 10;
            g.drawCenteredString(font, title, x + w / 2, titleY, SRETheme.TITLE);
            int railY = titleY + font.lineHeight + 5;
            if (subtitle != null && !subtitle.getString().isEmpty()) {
                g.drawCenteredString(font, subtitle, x + w / 2, railY, SRETheme.MUTED);
                railY += font.lineHeight + 4;
            }
            brassRailDivider(g, x + 14, railY, Math.max(16, w - 28), accent, 0.90F);
        }
    }

    /** 指标陈列铜牌卡片（用于战绩/记录/通行证总览指标）。 */
    public static void statPlaque(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  Component label, String value, int accentColor) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int accent = accentColor == 0 ? SRETheme.GOLD : accentColor;
        card(g, x, y, w, h, SRETheme.CARD_BG, SRETheme.BORDER, RADIUS_ROW);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, SRETheme.withAlpha(accent, 0.65F));
        if (font != null) {
            int cx = x + w / 2;
            String lbl = label == null ? "" : label.getString();
            String clipLbl = font.width(lbl) > w - 8 ? font.plainSubstrByWidth(lbl, Math.max(8, w - 12)) + "..." : lbl;
            g.drawCenteredString(font, clipLbl, cx, y + 6, SRETheme.MUTED);
            String val = value == null ? "-" : value;
            g.drawCenteredString(font, val, cx, y + h - font.lineHeight - 6,
                    SRETheme.blendColors(SRETheme.IVORY, accent, 0.25F));
        }
    }

    /** ModernUI {@code Z=+0.03F} 深度安全贴图绘制：防止底层阴影文字在贴图上“穿洞叠字”。 */
    public static void safeBlit(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h,
                                float u, float v, int regionW, int regionH, int texW, int texH) {
        if (texture == null || w <= 0 || h <= 0) {
            return;
        }
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            g.blit(texture, x, y, w, h, u, v, regionW, regionH, texW, texH);
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    /** ModernUI 深度安全精灵绘制。 */
    public static void safeBlitSprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        if (sprite == null || w <= 0 || h <= 0) {
            return;
        }
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            g.blitSprite(sprite, x, y, w, h);
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 剧场级实体小组件：怀表倒计时 / 滴蜡火漆印 / 玩家肖像
    // ══════════════════════════════════════════════════════════════════

    /**
     * <b>实时走针复古黄铜怀表倒计时</b>（Skija 3× 表盘 + OpenGL 发光进度弧 + 实时秒针 + ≤10s 绯红脉冲）。
     */
    public static void drawPocketWatch(GuiGraphics g, Font font, float cx, float cy, int size,
                                       float remainingSeconds, float maxSeconds, float alpha) {
        if (size <= 16 || alpha <= 0.01F) {
            return;
        }
        float clampedMax = Math.max(1.0F, maxSeconds);
        float clampedRem = Math.max(0.0F, remainingSeconds);
        float progress = Mth.clamp(clampedRem / clampedMax, 0.0F, 1.0F);
        boolean urgent = clampedRem <= 10.0F && clampedRem > 0.0F;
        float pulse = urgent ? (0.55F + 0.45F * Mth.sin(CinemaUiBridge.continuousSeconds() * 7.2F)) : 0.0F;

        int ringColor = urgent ? SRETheme.blendColors(SRETheme.GOLD, SRETheme.SIGNAL, 0.62F + 0.35F * pulse)
                : SRETheme.GILT;
        if (urgent) {
            CinemaUiBridge.fillRadialGlow(g, cx, cy, size * 0.78F, size * 0.78F,
                    SRETheme.withAlpha(SRETheme.SIGNAL, (0.20F + 0.16F * pulse) * alpha),
                    SRETheme.withAlpha(SRETheme.SIGNAL, 0.0F), true);
        }

        // Skija 3× 复古怀表表盘
        int x = Math.round(cx - size * 0.5F);
        int y = Math.round(cy - size * 0.5F);
        boolean drew = CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.POCKET_WATCH_DIAL,
                x, y, size, size, SRETheme.withAlpha(0xFFFFFFFF, alpha));
        float dialCy = cy + size * (4.0F / 84.0F);
        float dialR = size * (34.0F / 84.0F);
        if (!drew) {
            circle(g, Math.round(cx), Math.round(dialCy), Math.round(dialR),
                    SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, alpha * 0.92F));
        }

        // OpenGL 剩余时间发光弧环 + 走针
        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();
        if (progress > 0.005F) {
            CinemaUiBridge.putArc(buf, m, cx, dialCy, dialR * 0.74F, dialR * 0.87F,
                    -90.0F, progress * 360.0F, SRETheme.withAlpha(ringColor, 0.88F * alpha), 44);
        }
        float handAngle = (-90.0F + (1.0F - progress) * 360.0F) * Mth.DEG_TO_RAD;
        float handLen = dialR * 0.62F;
        CinemaUiBridge.putStrokeSegment(buf, m, cx, dialCy,
                cx + Mth.cos(handAngle) * handLen, dialCy + Mth.sin(handAngle) * handLen,
                Math.max(1.2F, size * 0.028F), SRETheme.withAlpha(urgent ? SRETheme.EMBER : SRETheme.GILT, alpha));
        CinemaUiBridge.putDiamond(buf, m, cx, dialCy, Math.max(1.8F, size * 0.042F),
                SRETheme.withAlpha(SRETheme.SIGNAL, alpha));

        // 表盘居中清晰剩余秒数
        if (font != null) {
            String secText = Math.max(0, (int) Math.ceil(clampedRem)) + "s";
            int textColor = SRETheme.withAlpha(urgent ? 0xFFFFD8D8 : SRETheme.IVORY, alpha);
            g.drawCenteredString(font, secText, Math.round(cx), Math.round(dialCy - 4), textColor);
        }
    }

    /**
     * <b>立体不规则熔融滴蜡火漆印章</b>（Skija 3× 印体 + 微倾压印感 + 居中浮雕铭文）。
     */
    public static void drawWaxSeal(GuiGraphics g, Font font, float cx, float cy, float size,
                                   @Nullable String label, SealStyle style, float scale, float alpha) {
        if (size <= 8.0F || scale <= 0.05F || alpha <= 0.01F) {
            return;
        }
        SealStyle resolved = style == null ? SealStyle.CRIMSON : style;
        float drawSize = size * scale;
        float tiltDeg = -7.5F;

        boolean drew = CinemaSculptAssets.drawRotated(g, resolved.art, cx, cy, drawSize, drawSize,
                tiltDeg, SRETheme.withAlpha(0xFFFFFFFF, alpha));
        if (!drew) {
            int rad = Math.max(4, Math.round(drawSize * 0.42F));
            circle(g, Math.round(cx), Math.round(cy), rad, SRETheme.withAlpha(SRETheme.WAX, alpha));
        }

        if (font != null && label != null && !label.isBlank()) {
            var pose = g.pose();
            pose.pushPose();
            pose.translate(cx, cy, 0.0F);
            pose.mulPose(new Quaternionf().rotationZ(tiltDeg * Mth.DEG_TO_RAD));
            float textScale = Mth.clamp(drawSize / 64.0F, 0.65F, 1.35F);
            int maxW = Math.max(18, Math.round(drawSize * 0.56F / textScale));
            String clipped = label;
            if (font.width(clipped) > maxW) {
                clipped = font.plainSubstrByWidth(clipped, Math.max(8, maxW));
            }
            pose.scale(textScale, textScale, 1.0F);
            int tw = font.width(clipped);
            g.drawString(font, clipped, -tw / 2, -4, SRETheme.withAlpha(resolved.textColor, alpha), false);
            pose.popPose();
        }
    }

    /**
     * <b>安全玩家肖像绘制</b>（自动兼容联机名单、{@link ClientSkinCache}、本地玩家自绘与默认皮肤；
     * 阵亡态呈冷调复古旧照 + 右上角斜向绯红印痕）。
     */
    public static void drawPlayerAvatar(GuiGraphics g, @Nullable UUID uuid, int x, int y, int size,
                                        float alpha, boolean dead) {
        drawPlayerAvatarTexture(g, resolvePlayerSkin(uuid), x, y, size, alpha, dead);
    }

    public static void drawPlayerAvatarTexture(GuiGraphics g, ResourceLocation skin, int x, int y, int size,
                                               float alpha, boolean dead) {
        if (size <= 0 || alpha <= 0.01F) {
            return;
        }
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (dead) {
            RenderSystem.setShaderColor(0.55F, 0.60F, 0.70F, Mth.clamp(alpha * 0.88F, 0.0F, 1.0F));
        } else {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Mth.clamp(alpha, 0.0F, 1.0F));
        }
        try {
            g.blit(skin, x, y, size, size, 8.0F, 8.0F, 8, 8, 64, 64);
            g.blit(skin, x, y, size, size, 40.0F, 8.0F, 8, 8, 64, 64);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.enableDepthTest();
        }

        if (dead) {
            g.fill(x, y, x + size, y + size, SRETheme.withAlpha(0xFF141822, 0.28F * alpha));
            var buf = CinemaUiBridge.quads(g, false);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putStrokeSegment(buf, m, x + 2, y + size - 2, x + size - 2, y + 2,
                    Math.max(1.25F, size * 0.075F), SRETheme.withAlpha(SRETheme.SIGNAL, 0.82F * alpha));
        }
    }

    public static ResourceLocation resolvePlayerSkin(@Nullable UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        if (uuid != null && mc != null) {
            if (mc.getConnection() != null) {
                PlayerInfo live = mc.getConnection().getPlayerInfo(uuid);
                var skin = live != null ? live.getSkin() : null;
                if (skin != null && skin.texture() != null) {
                    return skin.texture();
                }
            }
            PlayerInfo cached = ClientSkinCache.getCachedPlayerInfo(uuid);
            var cachedSkin = cached != null ? cached.getSkin() : null;
            if (cachedSkin != null && cachedSkin.texture() != null) {
                return cachedSkin.texture();
            }
            if (mc.player != null && uuid.equals(mc.player.getUUID())) {
                var skin = mc.player.getSkin();
                if (skin != null && skin.texture() != null) {
                    return skin.texture();
                }
            }
        }
        return DefaultPlayerSkin.get(uuid != null ? uuid : new UUID(0L, 0L)).texture();
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 行态 / 胶囊开关 / 滚动条（保持 100% 兼容并同步曜石黄铜质感）
    // ══════════════════════════════════════════════════════════════════

    public static void divider(GuiGraphics g, int x, int y, int w) {
        if (w <= 0) {
            return;
        }
        g.fill(x, y, x + w, y + 1, SRETheme.ROW_SEPARATOR);
    }

    public static void rowHighlight(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hover) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (selected) {
            controlCard(g, x, y, w, h, 0.8F, true, true, SRETheme.GOLD, 1.0F);
            return;
        }
        if (hover) {
            roundRect(g, x, y, x + w, y + h, RADIUS_ROW, SRETheme.ROW_HOVER);
            g.fill(x + 2, y + h - 1, x + w - 2, y + h, SRETheme.withAlpha(SRETheme.GOLD, 0.45F));
        }
    }

    public static void switchTrack(GuiGraphics g, int x, int y, int w, int h, boolean on, float knob, boolean hover) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = h / 2;
        int x2 = x + w;
        int y2 = y + h;
        int track = on
                ? (hover ? SRETheme.SWITCH_TRACK_ON_HOVER : SRETheme.SWITCH_TRACK_ON)
                : (hover ? SRETheme.SWITCH_TRACK_OFF_HOVER : SRETheme.SWITCH_TRACK_OFF);
        int edge = on ? SRETheme.SWITCH_TRACK_ON_EDGE : SRETheme.SWITCH_TRACK_OFF_EDGE;
        roundRect(g, x, y, x2, y2, r, track);
        roundBorder(g, x, y, x2, y2, r, 1, edge);

        int inset = h >= 10 ? 2 : 1;
        int knobSize = Math.max(4, h - inset * 2);
        int travel = Math.max(0, w - inset * 2 - knobSize);
        int knobX = x + inset + Math.round(Mth.clamp(knob, 0.0F, 1.0F) * travel);
        int knobY = y + (h - knobSize) / 2;

        circleBox(g, knobX, knobY, knobSize, SRETheme.SWITCH_KNOB);

        int topInset = cornerInset(0, knobSize, knobSize / 2);
        int hlStart = knobX + topInset;
        int hlEnd = knobX + knobSize - topInset;
        if (hlEnd > hlStart) {
            g.fill(hlStart, knobY, hlEnd, knobY + 1, SRETheme.SWITCH_KNOB_HIGHLIGHT);
        }
    }

    public static void scrollbar(GuiGraphics g, int x, int y, int height, int thumbY, int thumbH, boolean hover) {
        if (height <= 0 || thumbH <= 0) {
            return;
        }
        roundRect(g, x, y, x + SCROLL_WIDTH, y + height, RADIUS_ROW, SRETheme.SCROLL_TRACK);
        roundRect(g, x, thumbY, x + SCROLL_WIDTH, thumbY + thumbH, RADIUS_ROW,
                hover ? SRETheme.SCROLL_THUMB_HOVER : SRETheme.SCROLL_THUMB);
        if (thumbH > 6) {
            g.fill(x + 1, thumbY + 1, x + SCROLL_WIDTH - 1, thumbY + 2,
                    hover ? SRETheme.SCROLL_THUMB_HOVER_LIGHT : SRETheme.SCROLL_THUMB_LIGHT);
        }
    }
}
