package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** 候车大厅的机械翻牌条。每格独立换页，整条共用一次咔哒声节流。 */
@Environment(EnvType.CLIENT)
public final class SolariFlapBoard {
    private static final float DURATION = 0.26F;
    private static final float STAGGER = 0.032F;
    private static final float CLICK_INTERVAL = 0.055F;
    private final Cell[] cells;
    private float clickCooldown;

    private static final class Cell {
        String label = "";
        String prevValue = "";
        String value;
        int accent = SRETheme.GILT;
        float progress = 1F;
    }

    /** 创建固定格数的翻牌条。 */
    public SolariFlapBoard(int cellCount) {
        cells = new Cell[cellCount];
        for (int i = 0; i < cellCount; i++) cells[i] = new Cell();
    }

    /** 首次从空白页翻入。仅改标签或状态色时保留当前翻页进度。 */
    public void setCells(String[] labels, String[] values, int[] accentColors, boolean motionEnabled) {
        for (int i = 0; i < cells.length; i++) {
            Cell cell = cells[i];
            cell.label = labels[i] == null ? "" : labels[i];
            cell.accent = accentColors[i];
            String next = values[i] == null ? "" : values[i];
            if (!next.equals(cell.value)) {
                cell.prevValue = cell.value == null ? "" : cell.value;
                cell.value = next;
                cell.progress = -i * STAGGER / DURATION;
            }
            if (!motionEnabled) cell.progress = 1F;
        }
    }

    /** 按秒推进。只在本帧越过铰链且已过静音间隔时请求播放一次声音。 */
    public boolean update(float dt) {
        if (dt <= 0F) return false;
        clickCooldown = Math.max(0F, clickCooldown - dt);
        boolean crossed = false;
        for (Cell cell : cells) {
            float before = cell.progress;
            if (before >= 1F) continue;
            cell.progress = Math.min(1F, before + dt / DURATION);
            if (before < 0.5F && cell.progress >= 0.5F) crossed = true;
        }
        if (!crossed || clickCooldown > 0F) return false;
        clickCooldown = CLICK_INTERVAL;
        return true;
    }

    /** 绘制上下黄铜导轨和独立翻牌，分格边界与主菜单等宽点击区对齐。 */
    public void render(GuiGraphics g, Font font, int x, int y, int width, int height, float alpha) {
        render(g, font, x, y, width, height, alpha, 0, 0);
    }

    /** 支持在外部 Pose 平移（如鸣笛震动）下将裁剪矩形精准对齐到屏幕坐标系。 */
    public void render(GuiGraphics g, Font font, int x, int y, int width, int height,
                       float alpha, int scissorOffsetX, int scissorOffsetY) {
        // 原版文字会把极低的透明度当作没有传入透明度，导致淡入首帧闪白。
        if (alpha < 0.03F || width <= 0 || height < 18 || cells.length == 0) return;
        int bottom = y + height;
        g.fill(x, y, x + width, bottom, SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, alpha));
        g.fill(x, y, x + width, y + 1, SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha));
        g.fill(x, bottom - 1, x + width, bottom, SRETheme.withAlpha(SRETheme.COPPER, alpha));

        int labelHeight = Mth.clamp(height / 3, 6, 9);
        float scale = (labelHeight - 1F) / font.lineHeight;
        int top = y + 2 + labelHeight;
        int end = bottom - 2;
        int hinge = (top + end) / 2;
        for (int i = 0; i < cells.length; i++) {
            Cell cell = cells[i];
            int left = x + width * i / cells.length + 2;
            int right = x + width * (i + 1) / cells.length - 2;
            int face = left + 3;
            int available = right - face - 8;
            if (available <= 0 || cell.value == null) continue;
            int center = (face + right) / 2;
            g.fill(left, y + 3, left + 2, end, SRETheme.withAlpha(cell.accent, alpha));
            String label = clip(font, cell.label, (int) (available / scale));
            g.pose().pushPose();
            g.pose().translate(center, y + 2, 0);
            g.pose().scale(scale, scale, 1F);
            g.drawString(font, label, -font.width(label) / 2, 0, SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
            g.pose().popPose();

            String value = clip(font, cell.value, available);
            float p = cell.progress;
            if (p <= 0F || p >= 1F) {
                metal(g, face, top, right, end, hinge, alpha);
                drawValue(g, font, p <= 0F ? clip(font, cell.prevValue, available) : value, center, hinge, alpha);
            } else {
                String old = clip(font, cell.prevValue, available);
                // 铰链背后的两张固定页分别露出新值上半部和旧值下半部。
                boolean folding = p < 0.5F;
                float stretch = Math.abs(Mth.cos(p * Mth.PI));
                int edge = hinge + Math.round((folding ? top - hinge : end - hinge) * stretch);
                drawLeaf(g, font, value, face, right, top, folding ? edge : hinge, hinge, 1F, alpha,
                        scissorOffsetX, scissorOffsetY);
                drawLeaf(g, font, old, face, right, folding ? hinge : edge, end, hinge, 1F, alpha,
                        scissorOffsetX, scissorOffsetY);
                drawLeaf(g, font, folding ? old : value, face, right, Math.min(edge, hinge),
                        Math.max(edge, hinge), hinge, stretch, alpha, scissorOffsetX, scissorOffsetY);
                float flash = Math.max(0F, 1F - Math.abs(p - 0.5F) * 7F);
                if (flash > 0F) {
                    g.fill(face, hinge - 1, right, hinge + 1, SRETheme.withAlpha(SRETheme.GILT, alpha * flash * 0.65F));
                }
            }
            g.fill(face, hinge, right, hinge + 1, SRETheme.withAlpha(SRETheme.BLACK, alpha * 0.40F));
            int pin = SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha);
            g.fill(face, hinge - 1, face + 2, hinge + 1, pin);
            g.fill(right - 2, hinge - 1, right, hinge + 1, pin);
        }
    }

    private static void metal(GuiGraphics g, int left, int top, int right, int bottom, int hinge, float alpha) {
        if (top < hinge) {
            g.fillGradient(left, top, right, Math.min(bottom, hinge),
                    SRETheme.withAlpha(0xFF37333A, alpha), SRETheme.withAlpha(0xFF242228, alpha));
        }
        if (bottom > hinge) {
            g.fillGradient(left, Math.max(top, hinge), right, bottom,
                    SRETheme.withAlpha(SRETheme.OBSIDIAN, alpha), SRETheme.withAlpha(0xFF211F24, alpha));
        }
    }

    private static void drawLeaf(GuiGraphics g, Font font, String text, int left, int right,
                                 int top, int bottom, int hinge, float stretch, float alpha,
                                 int scissorOffsetX, int scissorOffsetY) {
        if (bottom <= top) return;
        metal(g, left, top, right, bottom, hinge, alpha);
        g.enableScissor(left + scissorOffsetX, top + scissorOffsetY,
                right + scissorOffsetX, bottom + scissorOffsetY);
        g.pose().pushPose();
        try {
            // 缩放原点固定在铰链，裁剪框留在缩放前的屏幕坐标系。
            g.pose().translate(0, hinge, 0);
            g.pose().scale(1F, stretch, 1F);
            drawValue(g, font, text, (left + right) / 2, 0, alpha);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
        if (stretch < 1F) {
            g.fill(left, top, right, bottom, SRETheme.withAlpha(SRETheme.BLACK, (1F - stretch) * alpha * 0.55F));
        }
    }

    private static void drawValue(GuiGraphics g, Font font, String text, int center, int hinge, float alpha) {
        g.drawString(font, text, center - font.width(text) / 2, hinge - font.lineHeight / 2,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
    }

    private static String clip(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        int dots = font.width("..");
        return width < dots ? "" : font.plainSubstrByWidth(text, width - dots) + "..";
    }
}
