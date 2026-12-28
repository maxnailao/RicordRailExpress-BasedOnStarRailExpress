package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

public final class CharaIntroDialogue {
    private int height, optionsTop;
    private float curX, curY;
    private long lastFrame;
    private boolean minimized;
    private long opened, started;
    private String scene;
    private String[] options;
    private int typed, hover = -1, left, top, width, turns;
    private float scale;
    private boolean scribbled;

    public void select(boolean selected) {
        if (!selected) {
            scale = 0;
            lastFrame = 0;
            minimized = false;
            scene = null;
            scribbled = false;
            turns = 0;
            options = null;
            return;
        }
        if (scene != null) return;
        opened = Util.getMillis();
        String greeting = CharaHud.inRound() ? (CharaHud.isHuman() ? "frisk" : "fallen")
                : CharaClientArchive.isSoulless() ? "soul" : CharaClientArchive.lastEraser() ? "eraser"
                : CharaClientArchive.killedChara() ? "killer" : CharaClientArchive.wasErased() ? "victim" : "new";
        enter("open." + greeting);
    }

    private void enter(String next) {
        scene = next;
        typed = 0;
        hover = -1;
        started = Util.getMillis();
        options = switch (scene) {
            case "peace" -> new String[]{"trust", "draw"};
            case "file" -> new String[]{"forget", "soul"};
            case "ink" -> new String[]{"erase", "keep"};
            case "trust", "draw", "forget", "soul", "erase", "keep" -> new String[]{"promise", "doubt"};
            case "promise", "doubt" -> new String[]{"again", "quiet"};
            case "quiet" -> new String[]{"again"};
            default -> new String[]{"peace", CharaClientArchive.isSoulless() ? "soul" : "file"};
        };
    }

    public int reserve(int available) {
        return 0;
    }

    public boolean isScribbled() {
        if (scene != null && Util.getMillis() - opened >= 4000) scribbled = true;
        return scribbled;
    }

    public void mark(GuiGraphics graphics, int column, int row, int lineWidth, int available) {
        if (!scribbled || scene == null) return;
        int length = Math.min(available - 2, lineWidth);
        for (int pixel = 0; pixel < length; pixel += 4) {
            int offset = row + 5 - pixel * 3 / Math.max(1, length) + pixel / 4 % 2;
            graphics.fill(column + pixel, offset, column + pixel + 4, offset + 2, 0xFFCD0924);
        }
    }

    public void margin(GuiGraphics graphics, int column, int row, int available) {
        CharaFont.fit(graphics, line("margin"), column + 2, row, available - 4, 0xFFFF3B4D, false);
    }

    private static String line(String key) {
        return CharaClientArchive.text("intro." + key).getString();
    }

    private int optionCount() {
        return options.length + (scribbled && options.length == 2 && !scene.equals("ink") ? 1 : 0);
    }

    private String choice(int index) { return index == options.length ? "ink" : options[index]; }

    private int hit(double mouseX, double mouseY) {
        if (scene == null || scale <= 0 || mouseX < left || mouseX >= left + width) return -1;
        double row = (mouseY - top) / scale - optionsTop;
        return row >= 0 && row < optionCount() * 12 ? (int) (row / 12) : -1;
    }

    public boolean click(double mouseX, double mouseY, int button) {
        if (scene == null || scale <= 0 || mouseX < left || mouseX >= left + width
                || mouseY < top || mouseY >= top + height) return false;
        if (button != 0) return true;
        if (minimized || mouseX >= left + width - 17 * scale && mouseY < top + 16 * scale) {
            minimized = !minimized;
            scale = 0;
            CharaClientArchive.sound(CharaSounds.UI_SELECT);
            return true;
        }
        int index = hit(mouseX, mouseY);
        if (index < 0) return true;
        String next = choice(index);
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
        scribbled = true;
        turns++;
        if (next.equals("again")) enter(turns >= 4 ? "open.persistent" : "open.again");
        else enter(next);
        if (next.equals("quiet")) {
            minimized = true;
            scale = 0;
        }
        return true;
    }

    public void render(GuiGraphics graphics, int column, int row, int available, int panelH,
                       int peaceRowY, int mouseX, int mouseY) {
        if (scene == null || panelH < 34 || available < 34) {
            scale = 0;
            return;
        }
        long now = Util.getMillis(), elapsed = now - started;
        int right = column + available - 8, bottom = row + panelH - 8;
        if (minimized) {
            scale = 1;
            width = height = 18;
            left = right - width;
            top = bottom - height;
            graphics.pose().pushPose();
            graphics.pose().translate(left, top, 110);
            box(graphics, 0, 0, width, height);
            HEART.draw(graphics, 0, 9, 9, .68F + .08F * (float) Math.sin(now / 180.0));
            graphics.pose().popPose();
            return;
        }
        var font = Minecraft.getInstance().font;
        var portrait = switch (scene) {
            case "erase", "open.eraser", "open.persistent" -> CHARA_LAUGH;
            case "open.soul" -> CHARA_WEIRD;
            default -> null;
        };
        int logical = Math.clamp(available * 58 / 100, 178, 224);
        int textX = portrait == null ? 9 : 39, textW = logical - textX - 19;
        String speech = line(scene);
        String plain = CharaFont.plain(speech);
        int speechH = font.wordWrapHeight(CharaFont.text(plain), textW);
        // 笑脸原图高 34 像素，放大后需给选项留出完整高度。
        optionsTop = Math.max(portrait == null ? 12 : 54, 8 + speechH + 6);
        int boxH = optionsTop + optionCount() * 12 + 8;
        scale = Math.min(1F, Math.min((available - 16F) / logical, (panelH - 16F) / boxH));
        width = Math.round(logical * scale);
        height = Math.round(boxH * scale);
        int targetY = bottom - height;
        if (scribbled && peaceRowY != Integer.MIN_VALUE
                && (turns < 2 || scene.equals("ink") || scene.equals("erase") || scene.equals("keep"))) {
            targetY = peaceRowY + 2 * (font.lineHeight + 2) + 1;
        } else if (turns >= 2) targetY = row + panelH / 3;
        float glide = 1F - (float) Math.exp((lastFrame - now) / 105.0);
        lastFrame = now;
        curX = Math.clamp(curX + (right - width - curX) * glide, column + 8, right - width);
        curY = Math.clamp(curY + (targetY - curY) * glide, row + 8, bottom - height);
        left = Math.round(curX);
        top = Math.round(curY);
        int hot = hit(mouseX, mouseY);
        if (hot != hover && hot >= 0) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        hover = hot;
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 110);
        graphics.pose().scale(scale, scale, 1);
        box(graphics, 0, 0, logical, boxH);
        graphics.drawString(font, "[-]", logical - 16, 5, -1, false);
        if (portrait != null) portrait.draw(graphics, (int) (elapsed / 115 % portrait.frames), 20, 28, 1.35F);
        int count = (int) Math.min(plain.length(), elapsed / 32);
        for (; typed < count; typed++) CharaDialogueOverlay.voice(plain.charAt(typed), CharaSounds.TXT_CHARA);
        graphics.drawWordWrap(font, CharaFont.rich(speech, count), textX, 8, textW, -1);
        for (int index = 0; index < optionCount(); index++) {
            int optionTop = optionsTop + index * 12;
            if (index == hot) HEART.draw(graphics, 0, 15, optionTop + 4, .5F);
            CharaFont.fit(graphics, line("ask." + choice(index)), 26, optionTop, logical - 34,
                    index == hot ? 0xFFFFFF00 : 0xFFFFA82E, false);
        }
        graphics.pose().popPose();
    }
}
