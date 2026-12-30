package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public final class CharaFont {
    public static final ResourceLocation UT_FONT = Noellesroles.id("ut_pixel");

    static final String DIRECTIONS = "↑↗→↘↓↙←↖";

    private CharaFont() {}

    public static MutableComponent text(String raw) {
        return Component.literal(raw).withStyle(style -> style.withFont(UT_FONT));
    }

    /** 按帧固定每个字形，保证测宽和绘制使用同一组乱码。 */
    public static void overwrite(GuiGraphics g, String from, String to, float progress, long age,
            int cx, int y, float scale, int color, boolean timer) {
        overwrite(g, from, to, progress, age, cx, y, scale, color, timer, g.guiWidth() - 28);
    }

    public static void overwrite(GuiGraphics g, String from, String to, float progress, long age,
            int cx, int y, float scale, int color, boolean timer, int maxWidth) {
        var font = Minecraft.getInstance().font;
        int length = Math.max(from.length(), to.length());
        var line = Component.empty();
        boolean full = CharaClientConfig.full();
        long frame = age / (full ? 47 : 95);
        for (int i = 0; i < length; i++) {
            int seed = (int) (frame * 137 + i * 73);
            seed = Integer.rotateLeft(seed * 0x45d9f3b, 13);
            float phase = progress * (length + 4) - i;
            boolean noisy = timer || phase > 0 && phase < 4;
            String source = phase > 2 ? to : from;
            char ch = i < source.length() ? source.charAt(i) : ' ';
            boolean corrupt = noisy && ch != ':' && (seed & (full ? 3 : 7)) == 0;
            if (corrupt) ch = timer ? '9' : "9=)".charAt(Math.floorMod(seed >> 4, 3));
            boolean pixel = noisy ? (seed & 8) != 0 : phase >= 4;
            if (i >= source.length() && !corrupt) continue;
            var part = pixel ? text(String.valueOf(ch)) : Component.literal(String.valueOf(ch));
            if (corrupt) part.withColor(0xff203b);
            line.append(part);
        }
        int width = font.width(line);
        scale = Math.min(scale, Math.max(16F, maxWidth) / Math.max(1, width));
        g.pose().pushPose();
        try {
            g.pose().translate(cx, y, 0);
            g.pose().scale(scale, scale, 1);
            if (full && (timer || progress < 1)) {
                int a = color >>> 24;
                if (a > 0) {
                    int ghostA = (a * 150 / 255) << 24;
                    g.drawString(font, line, -width / 2 + ((frame & 1) == 0 ? 1 : -1), 1,
                            ghostA | ((frame & 2) == 0 ? 0xff1030 : 0xffffff), false);
                }
            }
            g.drawString(font, line, -width / 2, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    public static String plain(String raw) {
        if (raw == null || raw.indexOf('{') < 0) return raw == null ? "" : raw;
        return raw.replace("{r}", "").replace("{/r}", "").replace("{y}", "").replace("{/y}", "");
    }

    public static MutableComponent rich(String raw, int visibleChars) {
        if (raw == null || raw.isEmpty() || visibleChars == 0) return text("");
        if (raw.indexOf('{') < 0) {
            return text(visibleChars < 0 || visibleChars >= raw.length() ? raw : raw.substring(0, visibleChars));
        }
        var root = Component.empty().withStyle(style -> style.withFont(UT_FONT));
        var chunk = new StringBuilder();
        int tone = 0; // 0=default, 1=crimson, 2=gold
        int shown = 0;
        for (int i = 0; i < raw.length(); ) {
            if (visibleChars >= 0 && shown >= visibleChars) break;
            if (raw.startsWith("{r}", i)) {
                flush(root, chunk, tone);
                tone = 1;
                i += 3;
            } else if (raw.startsWith("{y}", i)) {
                flush(root, chunk, tone);
                tone = 2;
                i += 3;
            } else if (raw.startsWith("{/r}", i) || raw.startsWith("{/y}", i)) {
                flush(root, chunk, tone);
                tone = 0;
                i += 4;
            } else {
                chunk.append(raw.charAt(i++));
                shown++;
            }
        }
        flush(root, chunk, tone);
        return root;
    }

    private static void flush(MutableComponent root, StringBuilder chunk, int tone) {
        if (chunk.isEmpty()) return;
        var part = Component.literal(chunk.toString()).withStyle(style -> {
            var styled = style.withFont(UT_FONT);
            return tone == 1 ? styled.withColor(0xFF2135) : tone == 2 ? styled.withColor(0xFFE44D) : styled;
        });
        root.append(part);
        chunk.setLength(0);
    }

    public static MutableComponent style(Component component) {
        var result = component.plainCopy().setStyle(component.getStyle().withFont(UT_FONT));
        for (var child : component.getSiblings()) result.append(style(child));
        return result;
    }

    public static void fit(GuiGraphics graphics, String raw, int left, int top, int width, int color, boolean right) {
        var font = Minecraft.getInstance().font;
        int direction = raw.startsWith("★") && raw.length() > 1 ? DIRECTIONS.indexOf(raw.charAt(1)) : -1;
        var line = text(direction < 0 ? raw : raw.substring(2));
        var star = text("★");
        int indent = direction < 0 ? 0 : font.width(star) + 9;
        int size = font.width(line) + indent;
        float scale = Math.min(1F, (float) width / Math.max(1, size));
        graphics.pose().pushPose();
        graphics.pose().translate(left + (right ? width - size * scale : 0), top + 4 * (1 - scale), 0);
        graphics.pose().scale(scale, scale, 1);
        if (direction >= 0) {
            graphics.drawString(font, star, 0, 0, color, false);
            arrow(graphics, indent - 5, 4, direction, color);
        }
        graphics.drawString(font, line, indent, 0, color, false);
        graphics.pose().popPose();
    }

    static void triangle(GuiGraphics graphics, int centerX, int centerY, boolean up, int color) {
        for (int row = -1; row <= 1; row++) {
            int radius = up ? 1 + row : 1 - row;
            graphics.fill(centerX - radius, centerY + row, centerX + radius + 1, centerY + row + 1, color);
        }
    }

    static void arrow(GuiGraphics graphics, int centerX, int centerY, int direction, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(centerX + .5F, centerY + .5F, 0);
        graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(direction / 2 * 90));
        graphics.pose().translate(-.5F, -.5F, 0);
        if (direction % 2 == 0) {
            graphics.fill(0, -3, 1, 4, color);
            for (int step = 1; step <= 2; step++) {
                graphics.fill(-step, step - 3, 1 - step, step - 2, color);
                graphics.fill(step, step - 3, step + 1, step - 2, color);
            }
        } else {
            for (int step = -2; step <= 2; step++) graphics.fill(step, -step, step + 1, 1 - step, color);
            graphics.fill(-1, -2, 3, -1, color);
            graphics.fill(2, -2, 3, 2, color);
        }
        graphics.pose().popPose();
    }
}
