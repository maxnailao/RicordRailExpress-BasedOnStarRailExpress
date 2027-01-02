package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

/** 两屏共享的纯正 UT×NMD 像素绘制工具与逐字旁白，绝不使用柔和光晕或矢量滤镜。 */
final class CharaEndingInk {
    static final int BLACK = 0xFF000000;
    static final int WHITE = 0xFFFFFFFF;
    static final int CRIMSON = 0xFFFF1832;
    static final int PURE_RED = 0xFFFF0019;
    static final int YELLOW = 0xFFFFFF00;

    static float ease(float x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    static int tint(int rgb, float opacity) {
        return (rgb & 0xFFFFFF) | (Math.clamp(Math.round(255 * opacity), 0, 255) << 24);
    }

    /** 硬边 2px 纯白内芯 + 1px 纯红外缘像素切线。 */
    static void cutLine(GuiGraphics g, int halfLength, boolean vertical) {
        if (halfLength <= 0) return;
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        int dx = vertical ? 1 : halfLength;
        int dy = vertical ? halfLength : 1;
        g.fill(x - dx - 1, y - dy - 1, x + dx + 1, y + dy + 1, PURE_RED);
        g.fill(x - dx, y - dy, x + dx, y + dy, WHITE);
    }

    /** 硬边 2px 像素框 + 纯黑内底（支持透明度与白/红边切换）。 */
    static void utBox(GuiGraphics g, int left, int top, int width, int height, int borderColor, float alpha) {
        if (width < 4 || height < 4 || alpha < 0.025F) return;
        int bg = tint(BLACK, alpha);
        int edge = tint(borderColor, alpha);
        g.fill(left, top, left + width, top + height, edge);
        g.fill(left + 2, top + 2, left + width - 2, top + height - 2, bg);
    }

    /** 原版 6 帧 SLICE + KNIFE_EDGE 三层像素大斩击（与 3D 世界斩击同源的红黑描边质感）。 */
    static void pixelSlash(GuiGraphics g, float cx, float cy, float progress, float scale, float angleDeg, float alpha) {
        if (progress < 0 || progress >= 1 || alpha < 0.025F || !SLICE.ensureReady()) return;
        int frame = Math.clamp((int) (progress * SLICE.frames), 0, SLICE.frames - 1);
        float flare = (progress < 0.35F ? 0.14F * (1F - progress / 0.35F) : 0F) * scale;
        float offset = Math.max(1.5F, scale * 1.4F);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angleDeg));
        try {
            g.setColor(0.82F, 0F, 0.12F, 0.88F * alpha);
            SLICE.draw(g, frame, -offset, 0, scale + flare);
            g.setColor(1F, 0.04F, 0.15F, 0.94F * alpha);
            SLICE.draw(g, frame, offset, 0, scale * 0.93F + flare);
            if (KNIFE_EDGE.ensureReady()) {
                g.setColor(1F, 1F, 1F, alpha);
                KNIFE_EDGE.draw(g, frame, 0, 0, scale * 0.88F);
            } else {
                g.setColor(1F, 1F, 1F, Math.max(0F, (1F - progress * 1.15F) * alpha));
                SLICE.draw(g, frame, 0, 0, scale * 0.82F);
            }
        } finally {
            g.setColor(1F, 1F, 1F, 1F);
            g.pose().popPose();
        }
    }

    /** 单独绘制 reality_tears.png 上半(999999999)或下半(ERASE)硬边像素裂隙，严防双条叠压。 */
    static void realityTear(GuiGraphics g, int x, int y, int w, int h, boolean eraseWord, float alpha) {
        if (w <= 4 || h <= 4 || alpha < 0.025F || !REALITY_TEARS.ensureReady()) return;
        // 源贴图单条为 256x64（4:1 宽高比），按目标区域保比例居中裁剪贴合。
        int drawW = w;
        int drawH = Math.max(8, Math.round(drawW * 0.25F));
        if (drawH > h) {
            drawH = h;
            drawW = Math.max(16, Math.min(w, drawH * 4));
        }
        int dx = x + (w - drawW) / 2;
        int dy = y + (h - drawH) / 2;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1F, 1F, 1F, alpha);
        try {
            g.blit(REALITY_TEARS.texture, dx, dy, drawW, drawH, 0, eraseWord ? 64 : 0, 256, 64, 256, 128);
        } finally {
            g.setColor(1F, 1F, 1F, 1F);
        }
    }

    /** 居中绘制整数倍或贴合宽度的 ut_pixel 文本，避免平滑字体与模糊插值。 */
    static void scaledUtText(GuiGraphics g, String text, float cx, float topY, float preferredScale, int maxWidth, int color) {
        if (text == null || text.isEmpty() || (color >>> 24) < 5) return;
        var font = Minecraft.getInstance().font;
        var comp = CharaFont.text(text);
        int baseW = Math.max(1, font.width(comp));
        float scale = preferredScale;
        if (maxWidth > 0 && baseW * scale > maxWidth) {
            float fit = maxWidth / (float) baseW;
            scale = fit >= 2F ? 2F : fit >= 1F ? 1F : Math.max(0.65F, fit);
        }
        g.pose().pushPose();
        g.pose().translate(cx, topY, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, comp, -baseW / 2, 0, color, false);
        g.pose().popPose();
    }

    static void fragments(GuiGraphics g, int x, int y, float t, int color) {
        if (t < 0 || t >= 1 || !CharaEraseTheater.full()) return;
        for (int i = 0; i < 16; i++) {
            int px = x + Math.round((i % 7 - 3) * (2 + 13 * t));
            int py = y + Math.round((i * 17 % 11 - 5) * (1 + 5 * t) + 30 * t * t);
            int size = t > 0.5F ? 1 : 2;
            g.fill(px, py, px + size, py + size, color);
        }
    }

    private static final class TypedLine {
        final String plain;
        final Component fullText;
        int visible = -1;
        int voiced = -1;
        int wrap = -1;
        int fullWrap = -1;
        int height;
        Component text;
        List<FormattedCharSequence> rows;

        TypedLine(String raw) {
            plain = CharaFont.plain(raw);
            fullText = CharaFont.rich(raw, -1);
        }
    }

    private final Map<String, TypedLine> lines = new HashMap<>();

    void clear() { lines.clear(); }

    int blockHeight(String raw, int wrap) {
        var line = lines.computeIfAbsent(raw, TypedLine::new);
        wrap = Math.max(24, wrap);
        if (line.fullWrap != wrap) {
            line.height = Math.max(1, Minecraft.getInstance().font.split(line.fullText, wrap).size()) * 12;
            line.fullWrap = wrap;
        }
        return line.height;
    }

    int type(GuiGraphics g, String raw, float elapsed, float duration, float alpha, int x, int y, int wrap, boolean narrator) {
        if (elapsed <= 0 || alpha < 0.025F) return y;
        var line = lines.computeIfAbsent(raw, TypedLine::new);
        String plain = line.plain;
        if (plain.isEmpty()) return y;
        int count = duration <= 0 ? plain.length() : Math.min(plain.length(), 1 + (int) (plain.length() * elapsed / duration));
        if (elapsed < duration && count != line.voiced) {
            CharaDialogueOverlay.voice(plain.charAt(count - 1), narrator ? TXT_NARRATOR : TXT_CHARA);
        }
        line.voiced = count;
        var f = Minecraft.getInstance().font;
        if (line.visible != count) {
            line.text = count == plain.length() ? line.fullText : CharaFont.rich(raw, count);
            line.visible = count;
            line.rows = null;
        }
        int color = tint(WHITE, alpha * ease(elapsed / 80F));
        if ((color >>> 24) < 5) return y;
        if (wrap == 0) {
            g.drawString(f, line.text, x - f.width(line.fullText) / 2, y, color, false);
            return y + 12;
        }
        if (line.rows == null || line.wrap != wrap) {
            line.rows = f.split(line.text, wrap);
            line.wrap = wrap;
        }
        for (var row : line.rows) {
            g.drawString(f, row, x, y, color, false);
            y += 12;
        }
        return y;
    }
}
